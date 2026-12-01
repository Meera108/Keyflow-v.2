package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.remote.DeveloperGoogleSignInButton
import com.example.data.remote.GitHubReleaseInfo
import com.example.data.remote.GoogleAdminAuthHelper
import com.example.data.remote.RemoteControlConfig
import com.example.domain.VersionGate
import com.example.ui.theme.AmberSpeed
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.EmeraldPlay
import com.google.firebase.auth.FirebaseUser

@Composable
fun DeveloperRemoteDialog(
    currentConfig: RemoteControlConfig,
    githubReleaseUrl: String,
    githubReleaseInfo: GitHubReleaseInfo?,
    currentUser: FirebaseUser?,
    isSaving: Boolean,
    statusMessage: String?,
    onUnlockWithPin: () -> Unit = {},
    onSyncGitHubReleaseUrl: (String) -> Unit,
    onRefreshNow: () -> Unit,
    onPushFirestoreConfig: (RemoteControlConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val databaseId = remember(context) {
        runCatching { context.getString(R.string.firestore_database_id) }.getOrDefault("")
    }
    val isVerifiedAdmin = GoogleAdminAuthHelper.isVerifiedDeveloperAdmin(currentUser)

    var urlDraft by remember(githubReleaseUrl) { mutableStateOf(githubReleaseUrl) }
    var authError by remember { mutableStateOf<String?>(null) }

    var minVersionCode by remember(currentConfig) { mutableLongStateOf(currentConfig.minRequiredVersionCode) }
    var minVersionName by remember(currentConfig) { mutableStateOf(currentConfig.minRequiredVersionName) }
    var forceBanAll by remember(currentConfig) { mutableStateOf(currentConfig.forceBanAll) }
    var maintenanceMode by remember(currentConfig) { mutableStateOf(currentConfig.maintenanceMode) }
    var allowFloatingBar by remember(currentConfig) { mutableStateOf(currentConfig.allowFloatingBar) }
    var allowBgPlayback by remember(currentConfig) { mutableStateOf(currentConfig.allowBackgroundPlayback) }
    var blockedTitle by remember(currentConfig) { mutableStateOf(currentConfig.blockedTitle) }
    var blockedMessage by remember(currentConfig) { mutableStateOf(currentConfig.blockedMessage) }
    var announcement by remember(currentConfig) { mutableStateOf(currentConfig.announcementBanner) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = AmberSpeed
                )
                Text("Developer Remote Control")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Installed: v${VersionGate.CURRENT_VERSION_NAME} (code ${VersionGate.CURRENT_VERSION_CODE})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Live Remote Min: code ${currentConfig.minRequiredVersionCode} (v${currentConfig.minRequiredVersionName}) • BanAll=${currentConfig.forceBanAll} • Maint=${currentConfig.maintenanceMode}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (githubReleaseInfo != null) {
                            Text(
                                text = "GitHub Release: ${githubReleaseInfo.tagName} (${githubReleaseInfo.sizeMbText})",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldPlay,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        FilledTonalButton(
                            onClick = onRefreshNow,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Check Updates Now")
                        }
                    }
                }

                Button(
                    onClick = {
                        onUnlockWithPin()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_open_panel_button")
                ) {
                    Text("Open Developer Panel")
                }

                if (!statusMessage.isNullOrBlank()) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldPlay,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Section 1: GitHub Release Link (No JSON Needed)
                Text(
                    text = "1. GitHub Release Update Link (No JSON)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Firebase Path: $databaseId / app_config / remote_control",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                        OutlinedTextField(
                            value = urlDraft,
                            onValueChange = { urlDraft = it },
                            label = { Text("https://github.com/user/repo/releases/latest") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("github_release_url_input")
                        )
                        Button(
                            onClick = { onSyncGitHubReleaseUrl(urlDraft) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync_github_release_button")
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Fetch & Save GitHub Link")
                        }
                    }
                }

                HorizontalDivider()

                // Section 2: Direct Push From This Phone (Optional Hidden Admin Auth)
                Text(
                    text = "2. Direct Push From Phone (Admin Only)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                if (currentUser == null) {
                    Text(
                        text = "Normal users never see login. Sign in here ONLY if you want to push Firestore version bans from your own phone:",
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
                } else if (!isVerifiedAdmin) {
                    Text(
                        text = "Signed in as ${currentUser.email ?: "unknown"} — access denied. Only ${GoogleAdminAuthHelper.ADMIN_EMAIL} can write remote config.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralAccent
                    )
                    OutlinedButton(
                        onClick = { GoogleAdminAuthHelper.signOut(credentialManager, scope) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sign Out")
                    }
                } else {
                    Text(
                        text = "Admin Verified: ${currentUser.email}",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldPlay,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Min Version Code:", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = { if (minVersionCode > 1L) minVersionCode -= 1L }) { Text("-") }
                        Text(minVersionCode.toString(), fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = { minVersionCode += 1L }) { Text("+") }
                    }

                    OutlinedTextField(
                        value = minVersionName,
                        onValueChange = { minVersionName = it },
                        label = { Text("Min Version Name (e.g. 1.2 or 1.3)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    AdminSwitchRow(
                        label = "Global Kill-Switch (Ban All Users)",
                        checked = forceBanAll,
                        onCheckedChange = { forceBanAll = it }
                    )
                    AdminSwitchRow(
                        label = "Maintenance Mode",
                        checked = maintenanceMode,
                        onCheckedChange = { maintenanceMode = it }
                    )
                    AdminSwitchRow(
                        label = "Allow Floating Control Bar",
                        checked = allowFloatingBar,
                        onCheckedChange = { allowFloatingBar = it }
                    )
                    AdminSwitchRow(
                        label = "Allow Background Playback",
                        checked = allowBgPlayback,
                        onCheckedChange = { allowBgPlayback = it }
                    )

                    OutlinedTextField(
                        value = blockedTitle,
                        onValueChange = { blockedTitle = it },
                        label = { Text("Blocked Dialog Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = blockedMessage,
                        onValueChange = { blockedMessage = it },
                        label = { Text("Blocked Dialog Message") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = announcement,
                        onValueChange = { announcement = it },
                        label = { Text("Studio Announcement Banner (Optional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            onPushFirestoreConfig(
                                RemoteControlConfig(
                                    minRequiredVersionCode = minVersionCode,
                                    minRequiredVersionName = minVersionName,
                                    forceBanAll = forceBanAll,
                                    maintenanceMode = maintenanceMode,
                                    blockedTitle = blockedTitle,
                                    blockedMessage = blockedMessage,
                                    allowFloatingBar = allowFloatingBar,
                                    allowBackgroundPlayback = allowBgPlayback,
                                    announcementBanner = announcement,
                                    githubReleaseUrl = urlDraft.trim()
                                )
                            )
                        },
                        enabled = !isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPlay),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("push_remote_config_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Push Live to All Devices")
                        }
                    }

                    OutlinedButton(
                        onClick = { GoogleAdminAuthHelper.signOut(credentialManager, scope) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sign Out Admin")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun AdminSwitchRow(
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
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
