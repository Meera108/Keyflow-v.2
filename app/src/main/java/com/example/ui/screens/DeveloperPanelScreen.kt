package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.remote.DeveloperGoogleSignInButton
import com.example.data.remote.GitHubReleaseClient
import com.example.data.remote.GitHubReleaseInfo
import com.example.data.remote.GoogleAdminAuthHelper
import com.example.data.remote.RemoteControlConfig
import com.example.domain.VersionGate
import com.example.ui.theme.AmberSpeed
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.EmeraldPlay
import com.google.firebase.auth.FirebaseUser

@Composable
fun DeveloperPanelScreen(
    currentConfig: RemoteControlConfig,
    hasLocalOverride: Boolean,
    githubReleaseUrl: String,
    githubReleaseInfo: GitHubReleaseInfo?,
    currentAdminUser: FirebaseUser?,
    isSaving: Boolean,
    statusMessage: String?,
    onApplyLocalConfig: (RemoteControlConfig) -> Unit,
    onResetLocalOverride: () -> Unit,
    onSyncGitHubReleaseUrl: (String) -> Unit,
    onRefreshNow: () -> Unit,
    onPushFirestoreConfig: (RemoteControlConfig) -> Unit,
    onClosePanel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClosePanel)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var minVersionCode by remember(currentConfig) { mutableLongStateOf(currentConfig.minRequiredVersionCode) }
    var minVersionName by remember(currentConfig) { mutableStateOf(currentConfig.minRequiredVersionName) }
    var forceBanAll by remember(currentConfig) { mutableStateOf(currentConfig.forceBanAll) }
    var maintenanceMode by remember(currentConfig) { mutableStateOf(currentConfig.maintenanceMode) }
    var allowFloatingBar by remember(currentConfig) { mutableStateOf(currentConfig.allowFloatingBar) }
    var allowBgPlayback by remember(currentConfig) { mutableStateOf(currentConfig.allowBackgroundPlayback) }
    var blockedTitle by remember(currentConfig) { mutableStateOf(currentConfig.blockedTitle) }
    var blockedMessage by remember(currentConfig) { mutableStateOf(currentConfig.blockedMessage) }
    var announcement by remember(currentConfig) { mutableStateOf(currentConfig.announcementBanner) }

    var releaseUrlDraft by remember(githubReleaseUrl) { mutableStateOf(githubReleaseUrl) }
    var authError by remember { mutableStateOf<String?>(null) }
    var showPreviewBanDialog by remember { mutableStateOf(false) }

    val draftConfig = remember(
        minVersionCode,
        minVersionName,
        forceBanAll,
        maintenanceMode,
        blockedTitle,
        blockedMessage,
        allowFloatingBar,
        allowBgPlayback,
        announcement,
        releaseUrlDraft
    ) {
        RemoteControlConfig(
            minRequiredVersionCode = minVersionCode,
            minRequiredVersionName = minVersionName.ifBlank { VersionGate.CURRENT_VERSION_NAME },
            forceBanAll = forceBanAll,
            maintenanceMode = maintenanceMode,
            blockedTitle = blockedTitle.ifBlank { VersionGate.BLOCKED_TITLE },
            blockedMessage = blockedMessage.ifBlank { VersionGate.BLOCKED_MESSAGE },
            allowFloatingBar = allowFloatingBar,
            allowBackgroundPlayback = allowBgPlayback,
            announcementBanner = announcement,
            githubReleaseUrl = releaseUrlDraft.trim()
        )
    }

    val isVerifiedGoogleAdmin = GoogleAdminAuthHelper.isVerifiedDeveloperAdmin(currentAdminUser)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Status Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = null,
                                tint = AmberSpeed
                            )
                            Text(
                                text = "Developer Control Panel",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = onClosePanel,
                            modifier = Modifier.testTag("panel_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Developer Panel"
                            )
                        }
                    }

                    Text(
                        text = "Installed: v${VersionGate.CURRENT_VERSION_NAME} (code ${VersionGate.CURRENT_VERSION_CODE}) • Active Min: v${currentConfig.minRequiredVersionName} (code ${currentConfig.minRequiredVersionCode})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = buildString {
                            append(if (hasLocalOverride) "Mode: Local Panel Active" else "Mode: GitHub / Cloud Sync")
                            append(" • BanAll=${currentConfig.forceBanAll}")
                            append(" • Maint=${currentConfig.maintenanceMode}")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (currentConfig.forceBanAll || currentConfig.maintenanceMode) CoralAccent else EmeraldPlay,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (!statusMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldPlay.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldPlay,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Section 1: GitHub Release Update Link (No JSON Needed!)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = EmeraldPlay
                        )
                        Text(
                            text = "1. GitHub Release Update Link",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = releaseUrlDraft,
                        onValueChange = { releaseUrlDraft = it },
                        label = { Text("GitHub Release URL (https://github.com/...)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("panel_github_url_input")
                    )

                    if (githubReleaseInfo != null) {
                        val isNewer = GitHubReleaseClient.isNewerVersion(
                            githubReleaseInfo.displayVersion,
                            VersionGate.CURRENT_VERSION_NAME
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, EmeraldPlay.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = buildString {
                                        append("Release: ${githubReleaseInfo.tagName} (v${githubReleaseInfo.displayVersion})")
                                        if (githubReleaseInfo.sizeMbText.isNotBlank()) {
                                            append(" • ${githubReleaseInfo.sizeMbText}")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldPlay,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Asset: ${githubReleaseInfo.apkAssetName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isNewer) {
                                        "Status: Naya update available (v${VersionGate.CURRENT_VERSION_NAME} → v${githubReleaseInfo.displayVersion})"
                                    } else {
                                        "Status: Current version v${VersionGate.CURRENT_VERSION_NAME}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSyncGitHubReleaseUrl(releaseUrlDraft) },
                            enabled = !isSaving,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("panel_sync_github_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Fetch Release")
                            }
                        }
                        FilledTonalButton(
                            onClick = onRefreshNow,
                            enabled = !isSaving
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Refresh")
                        }
                    }
                }
            }

            // Section 2: Direct In-App Controls
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "2. Version & Feature Controls",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Min Version Code:",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { if (minVersionCode > 1L) minVersionCode -= 1L },
                            modifier = Modifier.testTag("panel_min_ver_dec")
                        ) { Text("-") }
                        Text(
                            text = minVersionCode.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(
                            onClick = { minVersionCode += 1L },
                            modifier = Modifier.testTag("panel_min_ver_inc")
                        ) { Text("+") }
                    }

                    OutlinedTextField(
                        value = minVersionName,
                        onValueChange = { minVersionName = it },
                        label = { Text("Min Version Name (e.g. 1.2 or 1.3)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    PanelSwitchRow(
                        label = "Global Kill-Switch (Ban All Users)",
                        checked = forceBanAll,
                        onCheckedChange = { forceBanAll = it }
                    )
                    PanelSwitchRow(
                        label = "Maintenance Mode",
                        checked = maintenanceMode,
                        onCheckedChange = { maintenanceMode = it }
                    )
                    PanelSwitchRow(
                        label = "Allow Floating Control Bar",
                        checked = allowFloatingBar,
                        onCheckedChange = { allowFloatingBar = it }
                    )
                    PanelSwitchRow(
                        label = "Allow Background Playback",
                        checked = allowBgPlayback,
                        onCheckedChange = { allowBgPlayback = it }
                    )

                    OutlinedTextField(
                        value = blockedTitle,
                        onValueChange = { blockedTitle = it },
                        label = { Text("Ban Popup Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = blockedMessage,
                        onValueChange = { blockedMessage = it },
                        label = { Text("Ban Popup Message") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = announcement,
                        onValueChange = { announcement = it },
                        label = { Text("Homepage Announcement Banner") },
                        maxLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("panel_announcement_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onApplyLocalConfig(draftConfig) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPlay),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("panel_apply_local_button")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Apply Now")
                        }
                        FilledTonalButton(
                            onClick = { showPreviewBanDialog = true },
                            modifier = Modifier.testTag("panel_preview_ban_button")
                        ) {
                            Icon(Icons.Default.Preview, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Preview Ban")
                        }
                    }

                    if (hasLocalOverride) {
                        OutlinedButton(
                            onClick = onResetLocalOverride,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reset Local Override")
                        }
                    }
                }
            }

            // Section 3: Optional Cloud Push
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "3. Optional Firebase Sync",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    if (isVerifiedGoogleAdmin) {
                        Text(
                            text = "Firebase Admin Ready: ${currentAdminUser?.email}",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldPlay,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onPushFirestoreConfig(draftConfig) },
                                enabled = !isSaving,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Push to Firebase")
                                }
                            }
                            OutlinedButton(
                                onClick = { GoogleAdminAuthHelper.signOut(credentialManager, scope) }
                            ) {
                                Text("Sign Out")
                            }
                        }
                    } else {
                        Text(
                            text = "Optional: Google Admin sign in karke GitHub Release link aur rules seedhe Firebase par push kar sakte hain:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        DeveloperGoogleSignInButton(
                            onAuthSuccess = { authError = null },
                            onAuthError = { err -> authError = err }
                        )
                        if (!authError.isNullOrBlank()) {
                            Text(
                                text = authError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = CoralAccent
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPreviewBanDialog) {
        val sizeText = githubReleaseInfo?.sizeMbText.orEmpty()
        val verText = githubReleaseInfo?.displayVersion?.let { "v$it" }
            ?: "v${draftConfig.minRequiredVersionName}"
        AlertDialog(
            onDismissRequest = { showPreviewBanDialog = false },
            title = { Text(draftConfig.blockedTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(draftConfig.blockedMessage)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = if (sizeText.isNotBlank()) "New Update: $verText • $sizeText" else "New Update: $verText",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showPreviewBanDialog = false }) {
                    Text("OK")
                }
            },
            confirmButton = {
                Button(onClick = { showPreviewBanDialog = false }) {
                    Text("Update")
                }
            }
        )
    }
}

@Composable
private fun PanelSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
