package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.remote.GitHubReleaseInfo
import com.example.data.remote.GoogleAdminAuthHelper
import com.example.data.remote.UpdateProgressState
import com.example.domain.VersionGate
import com.example.ime.ImeUtils
import com.example.ui.components.DeveloperRemoteDialog
import com.example.ui.screens.DeveloperPanelScreen
import com.example.ui.screens.MacrosScreen
import com.example.ui.screens.SpeedSettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.EmeraldPlay
import com.example.ui.theme.KeyFlowTheme
import com.example.ui.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    STUDIO("Studio", Icons.Filled.Keyboard, Icons.Outlined.Keyboard),
    MACROS("Macros", Icons.Filled.Bookmarks, Icons.Outlined.Bookmarks),
    SPEED("Speed", Icons.Filled.Speed, Icons.Outlined.Speed)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KeyFlowTheme(darkTheme = true, dynamicColor = false) {
                KeyFlowRootScreen()
            }
        }
    }
}

@Composable
fun KeyFlowRootScreen(
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val remoteConfig by viewModel.remoteConfig.collectAsStateWithLifecycle()
    val hasLocalOverride by viewModel.hasLocalPanelOverride.collectAsStateWithLifecycle()
    val githubReleaseUrl by viewModel.githubReleaseUrl.collectAsStateWithLifecycle()
    val githubReleaseInfo by viewModel.githubReleaseInfo.collectAsStateWithLifecycle()
    val updateProgressState by viewModel.updateProgressState.collectAsStateWithLifecycle()
    val isRemoteSaving by viewModel.isRemoteSaving.collectAsStateWithLifecycle()
    val remoteStatusMessage by viewModel.remoteStatusMessage.collectAsStateWithLifecycle()

    var currentAdminUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val authListener = FirebaseAuth.AuthStateListener { auth ->
            currentAdminUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(authListener)
        onDispose { Firebase.auth.removeAuthStateListener(authListener) }
    }

    var isPanelBypassed by rememberSaveable { mutableStateOf(false) }
    var isDeveloperPanelOpen by rememberSaveable { mutableStateOf(false) }
    var showDeveloperRemoteDialog by rememberSaveable { mutableStateOf(false) }
    var currentTab by rememberSaveable { mutableStateOf(AppTab.STUDIO) }

    val openReleaseInBrowser: (String) -> Unit = { url ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    val blockDecision = VersionGate.evaluateCurrentStatus(
        context = context,
        liveConfig = remoteConfig,
        adminBypass = GoogleAdminAuthHelper.isVerifiedDeveloperAdmin(currentAdminUser) ||
            isPanelBypassed ||
            isDeveloperPanelOpen
    )

    if (showDeveloperRemoteDialog) {
        DeveloperRemoteDialog(
            currentConfig = remoteConfig,
            githubReleaseUrl = githubReleaseUrl,
            githubReleaseInfo = githubReleaseInfo,
            currentUser = currentAdminUser,
            isSaving = isRemoteSaving,
            statusMessage = remoteStatusMessage,
            onUnlockWithPin = {
                isPanelBypassed = true
                isDeveloperPanelOpen = true
                viewModel.resetLocalPanelOverride()
            },
            onSyncGitHubReleaseUrl = viewModel::syncGitHubReleaseUrl,
            onRefreshNow = viewModel::refreshRemoteConfig,
            onPushFirestoreConfig = viewModel::pushFirestoreRemoteConfig,
            onDismiss = {
                viewModel.clearRemoteStatusMessage()
                showDeveloperRemoteDialog = false
            }
        )
    }

    if (blockDecision.isBlocked) {
        BannedOldVersionGate(
            title = blockDecision.title,
            message = blockDecision.message,
            targetVersionName = blockDecision.targetVersionName,
            githubReleaseInfo = githubReleaseInfo,
            updateProgressState = updateProgressState,
            onUpdateClick = {
                viewModel.startGitHubUpdate(onOpenReleaseUrl = openReleaseInBrowser)
            },
            onConfirmExit = {
                val activity = context as? android.app.Activity
                if (activity != null) {
                    VersionGate.forceExitBlockedApp(activity)
                }
            },
            onSecretAdminTrigger = { showDeveloperRemoteDialog = true }
        )
        return
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    val macros by viewModel.macros.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val imeStatus by viewModel.imeStatus.collectAsStateWithLifecycle()
    val isFloatingBarRunning by viewModel.isFloatingBarRunning.collectAsStateWithLifecycle()
    val hasOverlayPermission by viewModel.hasOverlayPermission.collectAsStateWithLifecycle()
    val studioRecording by viewModel.studioRecording.collectAsStateWithLifecycle()
    val studioPlayback by viewModel.studioPlayback.collectAsStateWithLifecycle()
    val testPadText by viewModel.testPadText.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val selectedMacroForDetail by viewModel.selectedMacroForDetail.collectAsStateWithLifecycle()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.toggleFloatingBar()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.setCustomKeyboardPhoto(uri)
        }
    }

    val launchThemePhotoPicker: () -> Unit = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val handleToggleFloatingBar: () -> Unit = {
        if (!isFloatingBarRunning && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.toggleFloatingBar()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshImeStatus()
                viewModel.refreshRemoteConfig()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    BackHandler(enabled = !isDeveloperPanelOpen && currentTab != AppTab.STUDIO) {
        currentTab = AppTab.STUDIO
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail && !isDeveloperPanelOpen) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        macroCount = macros.size
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !isDeveloperPanelOpen) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        macroCount = macros.size
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                if (isDeveloperPanelOpen) {
                    DeveloperPanelScreen(
                        currentConfig = remoteConfig,
                        hasLocalOverride = hasLocalOverride,
                        githubReleaseUrl = githubReleaseUrl,
                        githubReleaseInfo = githubReleaseInfo,
                        currentAdminUser = currentAdminUser,
                        isSaving = isRemoteSaving,
                        statusMessage = remoteStatusMessage,
                        onApplyLocalConfig = viewModel::applyLocalPanelConfig,
                        onResetLocalOverride = viewModel::resetLocalPanelOverride,
                        onSyncGitHubReleaseUrl = viewModel::syncGitHubReleaseUrl,
                        onRefreshNow = viewModel::refreshRemoteConfig,
                        onPushFirestoreConfig = viewModel::pushFirestoreRemoteConfig,
                        onClosePanel = {
                            isDeveloperPanelOpen = false
                            viewModel.clearRemoteStatusMessage()
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    when (currentTab) {
                        AppTab.STUDIO -> StudioScreen(
                            imeStatus = imeStatus,
                            isFloatingBarRunning = isFloatingBarRunning,
                            hasOverlayPermission = hasOverlayPermission,
                            macros = macros,
                            settings = settings,
                            recordingStatus = studioRecording,
                            playbackState = studioPlayback,
                            testPadText = testPadText,
                            announcementBanner = remoteConfig.announcementBanner,
                            githubReleaseInfo = githubReleaseInfo,
                            updateProgressState = updateProgressState,
                            onStartUpdate = {
                                viewModel.startGitHubUpdate(onOpenReleaseUrl = openReleaseInBrowser)
                            },
                            onEnableIme = { ImeUtils.openInputMethodSettings(context) },
                        onSelectIme = { ImeUtils.showInputMethodPicker(context) },
                        onToggleFloatingBar = handleToggleFloatingBar,
                        onStartRecording = viewModel::startStudioRecording,
                        onTogglePauseRecording = viewModel::togglePauseStudioRecording,
                        onStopAndSaveRecording = viewModel::stopAndSaveStudioRecording,
                        onCancelRecording = viewModel::cancelStudioRecording,
                        onTestPadTextChange = viewModel::onTestPadTextChanged,
                        onVirtualChar = viewModel::onStudioVirtualChar,
                        onVirtualSpace = viewModel::onStudioVirtualSpace,
                        onVirtualEnter = viewModel::onStudioVirtualEnter,
                        onVirtualBackspace = viewModel::onStudioVirtualBackspace,
                        onClearTestPad = viewModel::clearTestPad,
                        onPlayMacro = { macro -> viewModel.playMacroInTestPad(macro) },
                        onTogglePausePlayback = viewModel::togglePauseStudioPlayback,
                        onStopPlayback = viewModel::stopStudioPlayback,
                        onSpeedMultiplierChange = viewModel::updateSpeedMultiplier,
                        onSpeedModeChange = viewModel::updateSpeedMode,
                        onFixedCpsChange = viewModel::updateFixedCps,
                        onPickThemePhoto = launchThemePhotoPicker,
                        onResetThemePhoto = viewModel::resetCustomKeyboardPhoto,
                        onThemeDimAlphaChange = viewModel::updateCustomThemeDimAlpha,
                        onThemeKeyOpacityChange = viewModel::updateCustomThemeKeyOpacity,
                        onToggleCapitalizeEveryWord = {
                            viewModel.updateCapitalizeEveryWord(!settings.capitalizeEveryWord)
                        },
                        onToggleDoneSendsMessage = {
                            viewModel.updateDoneSendsMessage(!settings.doneSendsMessage)
                        },
                        onToggleContinuousLoop = {
                            viewModel.updateContinuousLoop(!settings.continuousLoop)
                        },
                        onToggleQuietBackgroundMode = {
                            viewModel.updateQuietBackgroundMode(!settings.quietBackgroundMode)
                        },
                        onApplySuggestion = viewModel::onStudioApplySuggestion,
                        onDetachKeyboard = { viewModel.updateKeyboardDetached(true) },
                        onAttachKeyboard = { viewModel.updateKeyboardDetached(false) },
                        onDetachedOffsetChange = viewModel::updateDetachedOffsetYFraction,
                        modifier = Modifier.weight(1f)
                    )

                    AppTab.MACROS -> MacrosScreen(
                        macros = macros,
                        settings = settings,
                        selectedMacroForDetail = selectedMacroForDetail,
                        onOpenDetail = viewModel::openMacroDetail,
                        onCloseDetail = viewModel::closeMacroDetail,
                        onPlayInTestPad = { macro ->
                            currentTab = AppTab.STUDIO
                            viewModel.playMacroInTestPad(macro, clearFirst = true)
                        },
                        onTogglePin = viewModel::togglePin,
                        onDuplicate = viewModel::duplicateMacro,
                        onDelete = viewModel::deleteMacro,
                        onUpdateMacro = viewModel::updateMacro,
                        onCreateFromText = viewModel::createMacroFromText,
                        onGoToStudio = { currentTab = AppTab.STUDIO },
                        onSecretDeveloperTrigger = {
                            isDeveloperPanelOpen = true
                        },
                        modifier = Modifier.weight(1f)
                    )

                    AppTab.SPEED -> SpeedSettingsScreen(
                        imeStatus = imeStatus,
                        isFloatingBarRunning = isFloatingBarRunning,
                        hasOverlayPermission = hasOverlayPermission,
                        settings = settings,
                        onEnableIme = { ImeUtils.openInputMethodSettings(context) },
                        onSelectIme = { ImeUtils.showInputMethodPicker(context) },
                        onToggleFloatingBar = handleToggleFloatingBar,
                        onSpeedMultiplierChange = viewModel::updateSpeedMultiplier,
                        onSpeedModeChange = viewModel::updateSpeedMode,
                        onFixedCpsChange = viewModel::updateFixedCps,
                        onHumanizeChange = viewModel::updateHumanizeJitter,
                        onDefaultRepeatChange = viewModel::updateDefaultRepeat,
                        onStartDelayChange = viewModel::updateStartDelay,
                        onMaxPauseCapChange = viewModel::updateMaxPauseCap,
                        onHapticChange = viewModel::updateHapticFeedback,
                        onVibrationStrengthChange = viewModel::updateVibrationStrengthMs,
                        onPickThemePhoto = launchThemePhotoPicker,
                        onResetThemePhoto = viewModel::resetCustomKeyboardPhoto,
                        onThemeDimAlphaChange = viewModel::updateCustomThemeDimAlpha,
                        onThemeKeyOpacityChange = viewModel::updateCustomThemeKeyOpacity,
                        onCapitalizeEveryWordChange = viewModel::updateCapitalizeEveryWord,
                        onDoneSendsMessageChange = viewModel::updateDoneSendsMessage,
                        onWordSuggestionsChange = viewModel::updateWordSuggestionsEnabled,
                        onBackgroundPlaybackChange = viewModel::updateBackgroundPlaybackEnabled,
                        onQuietBackgroundModeChange = viewModel::updateQuietBackgroundMode,
                        onContinuousLoopChange = viewModel::updateContinuousLoop,
                        onAttachKeyboard = { viewModel.updateKeyboardDetached(false) },
                        modifier = Modifier.weight(1f)
                    )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: AppTab,
    selected: Boolean,
    macroCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab == AppTab.MACROS && macroCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (macroCount > 99) "99+" else macroCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BannedOldVersionGate(
    title: String,
    message: String,
    targetVersionName: String,
    githubReleaseInfo: GitHubReleaseInfo?,
    updateProgressState: UpdateProgressState,
    onUpdateClick: () -> Unit,
    onConfirmExit: () -> Unit,
    onSecretAdminTrigger: () -> Unit
) {
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    val displayVersion = githubReleaseInfo?.displayVersion?.takeIf { it.isNotBlank() }
        ?: targetVersionName.ifBlank { VersionGate.CURRENT_VERSION_NAME }
    val sizeText = when (updateProgressState) {
        is UpdateProgressState.Preparing -> updateProgressState.totalSizeMb
        is UpdateProgressState.ReadyToInstall -> updateProgressState.totalSizeMb
        else -> githubReleaseInfo?.sizeMbText.orEmpty()
    }
    val isPreparing = updateProgressState is UpdateProgressState.Preparing

    BackHandler(enabled = true) {
        onConfirmExit()
    }
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        title = {
            Text(
                text = title,
                modifier = Modifier.combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onLongClick = onSecretAdminTrigger,
                    onClick = {
                        val now = System.currentTimeMillis()
                        if (now - lastTapMs > 3000L) {
                            tapCount = 1
                        } else {
                            tapCount += 1
                        }
                        lastTapMs = now
                        if (tapCount >= 5) {
                            tapCount = 0
                            onSecretAdminTrigger()
                        }
                    }
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = message)

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, EmeraldPlay.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SystemUpdate,
                                contentDescription = null,
                                tint = EmeraldPlay,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (sizeText.isNotBlank()) {
                                    "New Update: v$displayVersion • $sizeText"
                                } else {
                                    "New Update: v$displayVersion"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldPlay,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        when (updateProgressState) {
                            is UpdateProgressState.Preparing -> {
                                LinearProgressIndicator(
                                    progress = { updateProgressState.percent.coerceIn(0, 100) / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("banned_update_progress_bar")
                                )
                                Text(
                                    text = if (updateProgressState.totalSizeMb.isNotBlank()) {
                                        "${updateProgressState.percent}% • ${updateProgressState.totalSizeMb}"
                                    } else {
                                        "${updateProgressState.percent}%"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            is UpdateProgressState.ReadyToInstall -> {
                                LinearProgressIndicator(
                                    progress = { 1f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("banned_update_progress_bar")
                                )
                                Text(
                                    text = if (updateProgressState.totalSizeMb.isNotBlank()) {
                                        "100% • ${updateProgressState.versionLabel} (${updateProgressState.totalSizeMb})"
                                    } else {
                                        "100% • ${updateProgressState.versionLabel}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldPlay
                                )
                            }
                            is UpdateProgressState.Error -> {
                                Text(
                                    text = updateProgressState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CoralAccent
                                )
                            }
                            UpdateProgressState.Idle -> Unit
                        }
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onConfirmExit,
                modifier = Modifier.testTag("banned_version_ok_button")
            ) {
                Text("OK")
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdateClick,
                enabled = !isPreparing,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPlay),
                modifier = Modifier.testTag("banned_version_update_button")
            ) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isPreparing) "Updating..." else "Update")
            }
        }
    )
}
