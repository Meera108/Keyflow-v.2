package com.example.domain

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.example.BuildConfig
import com.example.data.remote.GitHubReleaseInfo
import com.example.data.remote.RemoteControlConfig
import com.example.ime.BackgroundPlaybackService
import com.example.overlay.FloatingControlService

data class RemoteBlockDecision(
    val isBlocked: Boolean,
    val title: String,
    val message: String,
    val isMaintenance: Boolean = false,
    val targetVersionName: String = "",
    val updateUrl: String = ""
)

object VersionGate {

    const val CURRENT_VERSION_CODE = 2
    const val CURRENT_VERSION_NAME = "1.2"
    const val MIN_SUPPORTED_VERSION_CODE = 2
    const val DEVELOPER_PANEL_SECRET_CODE = "7999151872.Poison"

    const val BLOCKED_TITLE = "Old Version Banned"
    const val BLOCKED_MESSAGE =
        "Yeh purana version band kar diya gaya hai. Kripya naya version update karein."

    private const val PREFS_NAME = "keyflow_remote_gate_prefs"
    private const val KEY_MIN_VER_CODE = "min_ver_code"
    private const val KEY_MIN_VER_NAME = "min_ver_name"
    private const val KEY_FORCE_BAN_ALL = "force_ban_all"
    private const val KEY_MAINTENANCE = "maintenance_mode"
    private const val KEY_BLOCKED_TITLE = "blocked_title"
    private const val KEY_BLOCKED_MESSAGE = "blocked_message"
    private const val KEY_ALLOW_FLOATING = "allow_floating_bar"
    private const val KEY_ALLOW_BG_PLAY = "allow_bg_playback"
    private const val KEY_ANNOUNCEMENT = "announcement_banner"
    private const val KEY_GITHUB_RELEASE_URL = "github_release_url"

    private const val KEY_GH_SOURCE_URL = "gh_source_url"
    private const val KEY_GH_TAG = "gh_tag"
    private const val KEY_GH_VERSION = "gh_version"
    private const val KEY_GH_ASSET_NAME = "gh_asset_name"
    private const val KEY_GH_SIZE_BYTES = "gh_size_bytes"
    private const val KEY_GH_HTML_URL = "gh_html_url"
    private const val KEY_GH_DOWNLOAD_URL = "gh_download_url"
    private const val KEY_GH_NOTES = "gh_notes"

    private const val KEY_HAS_LOCAL_OVERRIDE = "has_local_override"
    private const val KEY_LOCAL_MIN_CODE = "local_min_code"
    private const val KEY_LOCAL_MIN_NAME = "local_min_name"
    private const val KEY_LOCAL_BAN_ALL = "local_ban_all"
    private const val KEY_LOCAL_MAINT = "local_maint"
    private const val KEY_LOCAL_TITLE = "local_title"
    private const val KEY_LOCAL_MSG = "local_msg"
    private const val KEY_LOCAL_FLOATING = "local_floating"
    private const val KEY_LOCAL_BG_PLAY = "local_bg_play"
    private const val KEY_LOCAL_BANNER = "local_banner"
    private const val KEY_LOCAL_GH_URL = "local_gh_url"

    fun isVersionBanned(versionCode: Int, versionName: String = ""): Boolean {
        if (versionCode < MIN_SUPPORTED_VERSION_CODE) return true
        val parsed = parseMajorMinor(versionName)
        if (parsed != null) {
            val (major, minor) = parsed
            if (major < 1 || (major == 1 && minor < 2)) {
                return true
            }
        }
        return false
    }

    private fun parseMajorMinor(versionName: String): Pair<Int, Int>? {
        val trimmed = versionName.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split('.')
        val major = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val minor = parts.getOrNull(1)?.takeWhile { it.isDigit() }?.toIntOrNull() ?: 0
        return major to minor
    }

    fun resolveInstalledVersion(context: Context): Pair<Int, String> {
        return runCatching {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
            val name = info.versionName ?: BuildConfig.VERSION_NAME
            code to name
        }.getOrElse {
            BuildConfig.VERSION_CODE to BuildConfig.VERSION_NAME
        }
    }

    fun evaluateRemoteBlock(
        installedCode: Int,
        installedName: String,
        config: RemoteControlConfig,
        adminBypass: Boolean = false
    ): RemoteBlockDecision {
        val releaseUrl = config.githubReleaseUrl.trim()
        if (isVersionBanned(installedCode, installedName)) {
            return RemoteBlockDecision(
                isBlocked = true,
                title = BLOCKED_TITLE,
                message = BLOCKED_MESSAGE,
                targetVersionName = config.minRequiredVersionName,
                updateUrl = releaseUrl
            )
        }
        if (adminBypass) {
            return RemoteBlockDecision(
                isBlocked = false,
                title = config.blockedTitle,
                message = config.blockedMessage,
                targetVersionName = config.minRequiredVersionName,
                updateUrl = releaseUrl
            )
        }
        if (config.forceBanAll) {
            return RemoteBlockDecision(
                isBlocked = true,
                title = config.blockedTitle.ifBlank { "App Disabled By Developer" },
                message = config.blockedMessage.ifBlank {
                    "Developer ne yeh app temporarily band kar diya hai."
                },
                targetVersionName = config.minRequiredVersionName,
                updateUrl = releaseUrl
            )
        }
        if (config.maintenanceMode) {
            return RemoteBlockDecision(
                isBlocked = true,
                title = "Maintenance Mode",
                message = config.blockedMessage.ifBlank {
                    "KeyFlow par maintenance chal raha hai. Kripya baad me try karein."
                },
                isMaintenance = true,
                targetVersionName = config.minRequiredVersionName,
                updateUrl = releaseUrl
            )
        }
        val minRequired = config.minRequiredVersionCode.coerceAtLeast(MIN_SUPPORTED_VERSION_CODE.toLong())
        if (installedCode.toLong() < minRequired) {
            val targetName = config.minRequiredVersionName.ifBlank { "New Version" }
            val defaultMsg =
                "Version $installedName ban kar diya gaya hai. Kripya naya Version $targetName update karein."
            return RemoteBlockDecision(
                isBlocked = true,
                title = config.blockedTitle.ifBlank { BLOCKED_TITLE },
                message = if (config.blockedMessage.isBlank() || config.blockedMessage == BLOCKED_MESSAGE) {
                    defaultMsg
                } else {
                    config.blockedMessage
                },
                targetVersionName = targetName,
                updateUrl = releaseUrl
            )
        }
        return RemoteBlockDecision(
            isBlocked = false,
            title = config.blockedTitle,
            message = config.blockedMessage,
            targetVersionName = config.minRequiredVersionName,
            updateUrl = releaseUrl
        )
    }

    fun evaluateCurrentStatus(
        context: Context,
        liveConfig: RemoteControlConfig? = null,
        adminBypass: Boolean = false
    ): RemoteBlockDecision {
        val (code, name) = resolveInstalledVersion(context)
        val effective = liveConfig ?: loadCachedRemoteConfig(context)
        return evaluateRemoteBlock(code, name, effective, adminBypass)
    }

    fun isCurrentAppBanned(context: Context): Boolean {
        return evaluateCurrentStatus(context).isBlocked
    }

    fun isFloatingBarRemotelyAllowed(context: Context): Boolean {
        return loadCachedRemoteConfig(context).allowFloatingBar
    }

    fun isBackgroundPlaybackRemotelyAllowed(context: Context): Boolean {
        return loadCachedRemoteConfig(context).allowBackgroundPlayback
    }

    fun saveCachedRemoteConfig(context: Context, config: RemoteControlConfig) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putLong(KEY_MIN_VER_CODE, config.minRequiredVersionCode)
                .putString(KEY_MIN_VER_NAME, config.minRequiredVersionName)
                .putBoolean(KEY_FORCE_BAN_ALL, config.forceBanAll)
                .putBoolean(KEY_MAINTENANCE, config.maintenanceMode)
                .putString(KEY_BLOCKED_TITLE, config.blockedTitle)
                .putString(KEY_BLOCKED_MESSAGE, config.blockedMessage)
                .putBoolean(KEY_ALLOW_FLOATING, config.allowFloatingBar)
                .putBoolean(KEY_ALLOW_BG_PLAY, config.allowBackgroundPlayback)
                .putString(KEY_ANNOUNCEMENT, config.announcementBanner)
                .putString(KEY_GITHUB_RELEASE_URL, config.githubReleaseUrl)
                .apply()
        }
    }

    fun loadCachedRemoteConfig(context: Context): RemoteControlConfig {
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            RemoteControlConfig(
                minRequiredVersionCode = prefs.getLong(KEY_MIN_VER_CODE, CURRENT_VERSION_CODE.toLong()),
                minRequiredVersionName = prefs.getString(KEY_MIN_VER_NAME, CURRENT_VERSION_NAME)
                    ?: CURRENT_VERSION_NAME,
                forceBanAll = prefs.getBoolean(KEY_FORCE_BAN_ALL, false),
                maintenanceMode = prefs.getBoolean(KEY_MAINTENANCE, false),
                blockedTitle = prefs.getString(KEY_BLOCKED_TITLE, BLOCKED_TITLE) ?: BLOCKED_TITLE,
                blockedMessage = prefs.getString(KEY_BLOCKED_MESSAGE, BLOCKED_MESSAGE) ?: BLOCKED_MESSAGE,
                allowFloatingBar = prefs.getBoolean(KEY_ALLOW_FLOATING, true),
                allowBackgroundPlayback = prefs.getBoolean(KEY_ALLOW_BG_PLAY, true),
                announcementBanner = prefs.getString(KEY_ANNOUNCEMENT, "") ?: "",
                githubReleaseUrl = prefs.getString(KEY_GITHUB_RELEASE_URL, "") ?: ""
            )
        }.getOrElse { RemoteControlConfig() }
    }

    fun saveGitHubReleaseUrl(context: Context, url: String) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_GITHUB_RELEASE_URL, url.trim()).apply()
        }
    }

    fun loadGitHubReleaseUrl(context: Context): String {
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.getString(KEY_GITHUB_RELEASE_URL, "") ?: ""
        }.getOrDefault("")
    }

    fun saveCachedGitHubRelease(context: Context, info: GitHubReleaseInfo?) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (info == null) {
                prefs.edit()
                    .remove(KEY_GH_SOURCE_URL)
                    .remove(KEY_GH_TAG)
                    .remove(KEY_GH_VERSION)
                    .remove(KEY_GH_ASSET_NAME)
                    .remove(KEY_GH_SIZE_BYTES)
                    .remove(KEY_GH_HTML_URL)
                    .remove(KEY_GH_DOWNLOAD_URL)
                    .remove(KEY_GH_NOTES)
                    .apply()
            } else {
                prefs.edit()
                    .putString(KEY_GH_SOURCE_URL, info.sourceUrl)
                    .putString(KEY_GH_TAG, info.tagName)
                    .putString(KEY_GH_VERSION, info.versionName)
                    .putString(KEY_GH_ASSET_NAME, info.apkAssetName)
                    .putLong(KEY_GH_SIZE_BYTES, info.apkSizeBytes)
                    .putString(KEY_GH_HTML_URL, info.releaseHtmlUrl)
                    .putString(KEY_GH_DOWNLOAD_URL, info.apkDownloadUrl)
                    .putString(KEY_GH_NOTES, info.releaseNotes)
                    .apply()
            }
        }
    }

    fun loadCachedGitHubRelease(context: Context): GitHubReleaseInfo? {
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val sourceUrl = prefs.getString(KEY_GH_SOURCE_URL, "") ?: ""
            if (sourceUrl.isBlank()) return null
            GitHubReleaseInfo(
                sourceUrl = sourceUrl,
                tagName = prefs.getString(KEY_GH_TAG, "Latest") ?: "Latest",
                versionName = prefs.getString(KEY_GH_VERSION, "") ?: "",
                apkAssetName = prefs.getString(KEY_GH_ASSET_NAME, "GitHub Release") ?: "GitHub Release",
                apkSizeBytes = prefs.getLong(KEY_GH_SIZE_BYTES, 0L),
                releaseHtmlUrl = prefs.getString(KEY_GH_HTML_URL, sourceUrl) ?: sourceUrl,
                apkDownloadUrl = prefs.getString(KEY_GH_DOWNLOAD_URL, sourceUrl) ?: sourceUrl,
                releaseNotes = prefs.getString(KEY_GH_NOTES, "") ?: ""
            )
        }.getOrNull()
    }

    fun mergeStricter(primary: RemoteControlConfig, secondary: RemoteControlConfig?): RemoteControlConfig {
        if (secondary == null) return primary
        val useSecondaryVersion = secondary.minRequiredVersionCode > primary.minRequiredVersionCode
        return RemoteControlConfig(
            minRequiredVersionCode = maxOf(primary.minRequiredVersionCode, secondary.minRequiredVersionCode),
            minRequiredVersionName = if (useSecondaryVersion) {
                secondary.minRequiredVersionName.ifBlank { primary.minRequiredVersionName }
            } else {
                primary.minRequiredVersionName.ifBlank { secondary.minRequiredVersionName }
            },
            forceBanAll = primary.forceBanAll || secondary.forceBanAll,
            maintenanceMode = primary.maintenanceMode || secondary.maintenanceMode,
            blockedTitle = when {
                secondary.forceBanAll && !primary.forceBanAll -> secondary.blockedTitle
                useSecondaryVersion -> secondary.blockedTitle
                else -> primary.blockedTitle
            }.ifBlank { BLOCKED_TITLE },
            blockedMessage = when {
                secondary.forceBanAll && !primary.forceBanAll -> secondary.blockedMessage
                useSecondaryVersion -> secondary.blockedMessage
                else -> primary.blockedMessage
            }.ifBlank { BLOCKED_MESSAGE },
            allowFloatingBar = primary.allowFloatingBar && secondary.allowFloatingBar,
            allowBackgroundPlayback = primary.allowBackgroundPlayback && secondary.allowBackgroundPlayback,
            announcementBanner = primary.announcementBanner.ifBlank { secondary.announcementBanner },
            githubReleaseUrl = primary.githubReleaseUrl.ifBlank { secondary.githubReleaseUrl },
            updatedAt = primary.updatedAt ?: secondary.updatedAt
        )
    }

    fun saveLocalPanelOverride(context: Context, config: RemoteControlConfig?) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (config == null) {
                prefs.edit().putBoolean(KEY_HAS_LOCAL_OVERRIDE, false).apply()
            } else {
                prefs.edit()
                    .putBoolean(KEY_HAS_LOCAL_OVERRIDE, true)
                    .putLong(KEY_LOCAL_MIN_CODE, config.minRequiredVersionCode)
                    .putString(KEY_LOCAL_MIN_NAME, config.minRequiredVersionName)
                    .putBoolean(KEY_LOCAL_BAN_ALL, config.forceBanAll)
                    .putBoolean(KEY_LOCAL_MAINT, config.maintenanceMode)
                    .putString(KEY_LOCAL_TITLE, config.blockedTitle)
                    .putString(KEY_LOCAL_MSG, config.blockedMessage)
                    .putBoolean(KEY_LOCAL_FLOATING, config.allowFloatingBar)
                    .putBoolean(KEY_LOCAL_BG_PLAY, config.allowBackgroundPlayback)
                    .putString(KEY_LOCAL_BANNER, config.announcementBanner)
                    .putString(KEY_LOCAL_GH_URL, config.githubReleaseUrl)
                    .apply()
            }
        }
    }

    fun loadLocalPanelOverride(context: Context): RemoteControlConfig? {
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_HAS_LOCAL_OVERRIDE, false)) return null
            RemoteControlConfig(
                minRequiredVersionCode = prefs.getLong(KEY_LOCAL_MIN_CODE, CURRENT_VERSION_CODE.toLong()),
                minRequiredVersionName = prefs.getString(KEY_LOCAL_MIN_NAME, CURRENT_VERSION_NAME)
                    ?: CURRENT_VERSION_NAME,
                forceBanAll = prefs.getBoolean(KEY_LOCAL_BAN_ALL, false),
                maintenanceMode = prefs.getBoolean(KEY_LOCAL_MAINT, false),
                blockedTitle = prefs.getString(KEY_LOCAL_TITLE, BLOCKED_TITLE) ?: BLOCKED_TITLE,
                blockedMessage = prefs.getString(KEY_LOCAL_MSG, BLOCKED_MESSAGE) ?: BLOCKED_MESSAGE,
                allowFloatingBar = prefs.getBoolean(KEY_LOCAL_FLOATING, true),
                allowBackgroundPlayback = prefs.getBoolean(KEY_LOCAL_BG_PLAY, true),
                announcementBanner = prefs.getString(KEY_LOCAL_BANNER, "") ?: "",
                githubReleaseUrl = prefs.getString(KEY_LOCAL_GH_URL, "") ?: ""
            )
        }.getOrNull()
    }

    fun forceExitBlockedApp(activity: Activity) {
        runCatching { activity.stopService(Intent(activity, BackgroundPlaybackService::class.java)) }
        runCatching { activity.stopService(Intent(activity, FloatingControlService::class.java)) }
        runCatching { activity.moveTaskToBack(true) }
        runCatching { activity.finishAndRemoveTask() }
        runCatching { activity.finishAffinity() }
        android.os.Process.killProcess(android.os.Process.myPid())
        kotlin.system.exitProcess(0)
    }
}
