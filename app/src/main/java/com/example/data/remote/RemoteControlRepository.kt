package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.domain.VersionGate
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class RemoteControlRepository(
    private val db: FirebaseFirestore,
    private val appContext: Context
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        appContext = context.applicationContext
    )

    companion object {
        private const val COLLECTION_APP_CONFIG = "app_config"
        private const val DOC_REMOTE_CONTROL = "remote_control"
        private const val PATH_REMOTE_CONTROL = "$COLLECTION_APP_CONFIG/$DOC_REMOTE_CONTROL"
    }

    private fun remoteDocRef() = db.collection(COLLECTION_APP_CONFIG).document(DOC_REMOTE_CONTROL)

    fun observeRemoteConfig(): Flow<RemoteControlConfig> =
        remoteDocRef()
            .snapshots()
            .map { snapshot ->
                val parsed = if (snapshot.exists()) {
                    snapshot.toObject(
                        RemoteControlConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: RemoteControlConfig()
                } else {
                    VersionGate.loadCachedRemoteConfig(appContext)
                }
                if (parsed.githubReleaseUrl.isNotBlank()) {
                    VersionGate.saveGitHubReleaseUrl(appContext, parsed.githubReleaseUrl)
                }
                VersionGate.saveCachedRemoteConfig(appContext, parsed)
                parsed
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null) {
                    handleFirestoreError(exceptionToLog, OperationType.GET, PATH_REMOTE_CONTROL)
                }
                emit(VersionGate.loadCachedRemoteConfig(appContext))
            }

    suspend fun fetchRemoteAndGitHubRelease(): Pair<RemoteControlConfig, GitHubReleaseInfo?> {
        val firestoreConfig = try {
            val snap = remoteDocRef().get().await()
            if (snap.exists()) {
                snap.toObject(
                    RemoteControlConfig::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: VersionGate.loadCachedRemoteConfig(appContext)
            } else {
                VersionGate.loadCachedRemoteConfig(appContext)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, PATH_REMOTE_CONTROL)
            VersionGate.loadCachedRemoteConfig(appContext)
        }

        val effectiveReleaseUrl = firestoreConfig.githubReleaseUrl
            .ifBlank { VersionGate.loadGitHubReleaseUrl(appContext) }
            .trim()

        val releaseInfo = if (effectiveReleaseUrl.isNotBlank()) {
            GitHubReleaseClient.fetchReleaseInfo(effectiveReleaseUrl).getOrNull()?.also {
                VersionGate.saveCachedGitHubRelease(appContext, it)
            } ?: VersionGate.loadCachedGitHubRelease(appContext)
        } else {
            VersionGate.loadCachedGitHubRelease(appContext)
        }

        val merged = firestoreConfig.copy(githubReleaseUrl = effectiveReleaseUrl)
        if (effectiveReleaseUrl.isNotBlank()) {
            VersionGate.saveGitHubReleaseUrl(appContext, effectiveReleaseUrl)
        }
        VersionGate.saveCachedRemoteConfig(appContext, merged)
        return merged to releaseInfo
    }

    suspend fun syncGitHubReleaseUrlNow(url: String): Result<GitHubReleaseInfo?> {
        val trimmed = url.trim().take(300)
        VersionGate.saveGitHubReleaseUrl(appContext, trimmed)
        val cachedConfig = VersionGate.loadCachedRemoteConfig(appContext)
        VersionGate.saveCachedRemoteConfig(appContext, cachedConfig.copy(githubReleaseUrl = trimmed))

        if (trimmed.isEmpty()) {
            VersionGate.saveCachedGitHubRelease(appContext, null)
            return Result.success(null)
        }
        return GitHubReleaseClient.fetchReleaseInfo(trimmed).onSuccess { info ->
            VersionGate.saveCachedGitHubRelease(appContext, info)
        }
    }

    suspend fun saveRemoteConfig(config: RemoteControlConfig): Result<Unit> {
        return try {
            val currentUser = Firebase.auth.currentUser
                ?: throw IllegalStateException("Developer must sign in with Google first.")
            check(GoogleAdminAuthHelper.isVerifiedDeveloperAdmin(currentUser)) {
                "Only verified developer account (${GoogleAdminAuthHelper.ADMIN_EMAIL}) can update remote control."
            }

            val minCode = config.minRequiredVersionCode.coerceIn(1L, 100000L)
            val minName = config.minRequiredVersionName.trim().ifBlank { VersionGate.CURRENT_VERSION_NAME }.take(20)
            val title = config.blockedTitle.trim().ifBlank { VersionGate.BLOCKED_TITLE }.take(80)
            val message = config.blockedMessage.trim().ifBlank { VersionGate.BLOCKED_MESSAGE }.take(500)
            val banner = config.announcementBanner.trim().take(300)
            val ghUrl = config.githubReleaseUrl.trim().take(300)

            val docRef = remoteDocRef()
            val payload = mapOf<String, Any>(
                "minRequiredVersionCode" to minCode,
                "minRequiredVersionName" to minName,
                "forceBanAll" to config.forceBanAll,
                "maintenanceMode" to config.maintenanceMode,
                "blockedTitle" to title,
                "blockedMessage" to message,
                "allowFloatingBar" to config.allowFloatingBar,
                "allowBackgroundPlayback" to config.allowBackgroundPlayback,
                "announcementBanner" to banner,
                "githubReleaseUrl" to ghUrl,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(payload).await()
            } else {
                docRef.set(payload).await()
            }

            val savedLocal = config.copy(
                minRequiredVersionCode = minCode,
                minRequiredVersionName = minName,
                blockedTitle = title,
                blockedMessage = message,
                announcementBanner = banner,
                githubReleaseUrl = ghUrl
            )
            if (ghUrl.isNotBlank()) {
                VersionGate.saveGitHubReleaseUrl(appContext, ghUrl)
            }
            VersionGate.saveCachedRemoteConfig(appContext, savedLocal)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, PATH_REMOTE_CONTROL)
            Result.failure(e)
        }
    }
}
