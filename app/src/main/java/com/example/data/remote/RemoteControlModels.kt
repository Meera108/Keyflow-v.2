package com.example.data.remote

import androidx.annotation.Keep
import com.example.domain.VersionGate
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class RemoteControlConfig(
    @DocumentId val id: String = "",
    val minRequiredVersionCode: Long = VersionGate.CURRENT_VERSION_CODE.toLong(),
    val minRequiredVersionName: String = VersionGate.CURRENT_VERSION_NAME,
    val forceBanAll: Boolean = false,
    val maintenanceMode: Boolean = false,
    val blockedTitle: String = VersionGate.BLOCKED_TITLE,
    val blockedMessage: String = VersionGate.BLOCKED_MESSAGE,
    val allowFloatingBar: Boolean = true,
    val allowBackgroundPlayback: Boolean = true,
    val announcementBanner: String = "",
    val githubReleaseUrl: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class GitHubReleaseInfo(
    val sourceUrl: String,
    val tagName: String,
    val versionName: String,
    val apkAssetName: String,
    val apkSizeBytes: Long,
    val releaseHtmlUrl: String,
    val apkDownloadUrl: String,
    val releaseNotes: String = ""
) {
    val sizeMbText: String
        get() = GitHubReleaseClient.formatSizeMb(apkSizeBytes)

    val displayVersion: String
        get() = versionName.ifBlank { tagName.removePrefix("v").removePrefix("V") }.ifBlank { "Latest" }
}

sealed interface UpdateProgressState {
    data object Idle : UpdateProgressState
    data class Preparing(
        val percent: Int,
        val totalSizeMb: String,
        val statusText: String
    ) : UpdateProgressState

    data class ReadyToInstall(
        val versionLabel: String,
        val totalSizeMb: String,
        val downloadUrl: String
    ) : UpdateProgressState

    data class Error(val message: String) : UpdateProgressState
}

sealed interface RemoteSyncState {
    data object Connecting : RemoteSyncState
    data class Live(val sourceLabel: String) : RemoteSyncState
    data class Cached(val detail: String) : RemoteSyncState
}
