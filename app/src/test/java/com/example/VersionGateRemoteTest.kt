package com.example

import com.example.data.remote.ExternalJsonConfigFetcher
import com.example.data.remote.GitHubReleaseClient
import com.example.data.remote.RemoteControlConfig
import com.example.domain.VersionGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionGateRemoteTest {

    @Test
    fun oldVersionBelow12AlwaysBlocked() {
        assertTrue(VersionGate.isVersionBanned(1, "1.0"))
        assertTrue(VersionGate.isVersionBanned(1, "1.1"))
        assertFalse(VersionGate.isVersionBanned(2, "1.2"))
    }

    @Test
    fun remoteMinVersionCodeBlocksCurrent12WhenBumpedExternally() {
        val remote = RemoteControlConfig(
            minRequiredVersionCode = 3L,
            minRequiredVersionName = "1.3",
            blockedTitle = "Version Closed",
            blockedMessage = "Update removed. Download v1.3.",
            githubReleaseUrl = "https://github.com/poison-inc/keyflow/releases/latest"
        )
        val decision = VersionGate.evaluateRemoteBlock(
            installedCode = 2,
            installedName = "1.2",
            config = remote
        )
        assertTrue(decision.isBlocked)
        assertEquals("Version Closed", decision.title)
        assertEquals("Update removed. Download v1.3.", decision.message)
        assertEquals("1.3", decision.targetVersionName)
        assertEquals("https://github.com/poison-inc/keyflow/releases/latest", decision.updateUrl)
    }

    @Test
    fun forceBanAllAndMaintenanceLockNonAdminsButAllowVerifiedAdminBypass() {
        val remote = RemoteControlConfig(
            minRequiredVersionCode = 2L,
            forceBanAll = true,
            blockedTitle = "App Stopped"
        )
        val normalUser = VersionGate.evaluateRemoteBlock(2, "1.2", remote, adminBypass = false)
        assertTrue(normalUser.isBlocked)

        val adminUser = VersionGate.evaluateRemoteBlock(2, "1.2", remote, adminBypass = true)
        assertFalse(adminUser.isBlocked)
    }

    @Test
    fun mergeStricterPreservesGitHubReleaseUrlAndHigherMinVersion() {
        val firestore = RemoteControlConfig(
            minRequiredVersionCode = 2L,
            minRequiredVersionName = "1.2",
            forceBanAll = false,
            allowFloatingBar = true,
            githubReleaseUrl = "https://github.com/poison-inc/keyflow/releases/latest"
        )
        val secondary = RemoteControlConfig(
            minRequiredVersionCode = 4L,
            minRequiredVersionName = "1.4",
            forceBanAll = true,
            allowFloatingBar = false
        )
        val merged = VersionGate.mergeStricter(firestore, secondary)
        assertEquals(4L, merged.minRequiredVersionCode)
        assertEquals("1.4", merged.minRequiredVersionName)
        assertTrue(merged.forceBanAll)
        assertFalse(merged.allowFloatingBar)
        assertEquals("https://github.com/poison-inc/keyflow/releases/latest", merged.githubReleaseUrl)
    }

    @Test
    fun externalJsonParserSupportsFlexibleKeys() {
        val raw = """
            {
              "minVersionCode": 5,
              "minVersionName": "1.5",
              "killSwitch": true,
              "maintenance": false,
              "title": "Blocked Externally",
              "message": "Controlled externally",
              "allowFloatingBar": false,
              "allowBackgroundPlayback": false,
              "announcement": "Notice!",
              "githubReleaseUrl": "https://github.com/poison-inc/keyflow/releases/tag/v1.5"
            }
        """.trimIndent()
        val parsed = ExternalJsonConfigFetcher.parseJson(raw)
        assertEquals(5L, parsed.minRequiredVersionCode)
        assertEquals("1.5", parsed.minRequiredVersionName)
        assertTrue(parsed.forceBanAll)
        assertFalse(parsed.maintenanceMode)
        assertEquals("Blocked Externally", parsed.blockedTitle)
        assertEquals("Controlled externally", parsed.blockedMessage)
        assertFalse(parsed.allowFloatingBar)
        assertFalse(parsed.allowBackgroundPlayback)
        assertEquals("Notice!", parsed.announcementBanner)
        assertEquals("https://github.com/poison-inc/keyflow/releases/tag/v1.5", parsed.githubReleaseUrl)
    }

    @Test
    fun githubReleaseClientParsesUrlsAndBuildsApiEndpoints() {
        val latest = GitHubReleaseClient.parseGitHubReleaseUrl("https://github.com/poison/keyflow/releases/latest")
        assertNotNull(latest)
        assertEquals(
            "https://api.github.com/repos/poison/keyflow/releases/latest",
            GitHubReleaseClient.buildApiEndpoint(latest!!)
        )

        val tagged = GitHubReleaseClient.parseGitHubReleaseUrl("https://github.com/poison/keyflow/releases/tag/v1.3")
        assertNotNull(tagged)
        assertEquals(
            "https://api.github.com/repos/poison/keyflow/releases/tags/v1.3",
            GitHubReleaseClient.buildApiEndpoint(tagged!!)
        )

        val directApk = GitHubReleaseClient.parseGitHubReleaseUrl(
            "https://github.com/poison/keyflow/releases/download/v1.4/KeyFlow-v1.4.apk"
        )
        assertNotNull(directApk)
        assertEquals(
            "https://api.github.com/repos/poison/keyflow/releases/tags/v1.4",
            GitHubReleaseClient.buildApiEndpoint(directApk!!)
        )
    }

    @Test
    fun githubReleaseClientExtractsApkSizeMbAndComparesVersions() {
        val sampleApiJson = """
            {
              "tag_name": "v1.3",
              "name": "KeyFlow v1.3 Smooth Update",
              "html_url": "https://github.com/poison/keyflow/releases/tag/v1.3",
              "body": "Smoothness improvements",
              "assets": [
                {
                  "name": "checksums.txt",
                  "size": 120,
                  "browser_download_url": "https://github.com/poison/keyflow/releases/download/v1.3/checksums.txt"
                },
                {
                  "name": "KeyFlow-v1.3-release.apk",
                  "size": 15309209,
                  "browser_download_url": "https://github.com/poison/keyflow/releases/download/v1.3/KeyFlow-v1.3-release.apk"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubReleaseClient.parseGitHubReleaseJson(
            rawJson = sampleApiJson,
            sourceUrl = "https://github.com/poison/keyflow/releases/latest"
        )
        assertEquals("v1.3", info.tagName)
        assertEquals("1.3", info.displayVersion)
        assertEquals("KeyFlow-v1.3-release.apk", info.apkAssetName)
        assertEquals(15309209L, info.apkSizeBytes)
        assertEquals("14.6 MB", info.sizeMbText)
        assertEquals(
            "https://github.com/poison/keyflow/releases/download/v1.3/KeyFlow-v1.3-release.apk",
            info.apkDownloadUrl
        )
        assertTrue(GitHubReleaseClient.isNewerVersion(info.displayVersion, "1.2"))
        assertFalse(GitHubReleaseClient.isNewerVersion("1.2", "1.2"))
    }

    @Test
    fun developerPanelSecretCodeMatchesExpected() {
        assertEquals("7999151872.Poison", VersionGate.DEVELOPER_PANEL_SECRET_CODE)
    }
}
