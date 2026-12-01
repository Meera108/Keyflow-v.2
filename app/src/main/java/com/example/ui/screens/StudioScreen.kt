package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.MacroItem
import com.example.data.model.SpeedMode
import com.example.data.model.TypingSettings
import com.example.data.remote.GitHubReleaseClient
import com.example.data.remote.GitHubReleaseInfo
import com.example.data.remote.UpdateProgressState
import com.example.domain.PlaybackState
import com.example.domain.RecordingStatus
import com.example.domain.VersionGate
import com.example.ime.ImeSetupStatus
import com.example.ui.components.ComposeMiniKeyboard
import com.example.ui.components.CustomThemeCard
import com.example.ui.components.FloatingBarToggleCard
import com.example.ui.components.ImeSetupBannerCard
import com.example.ui.theme.AmberSpeed
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.EmeraldPlay
import com.example.ui.theme.KbdAccent
import com.example.ui.theme.KbdAccentContainer
import com.example.ui.theme.KbdOnAccent
import com.example.ime.KeyboardHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StudioScreen(
    imeStatus: ImeSetupStatus,
    isFloatingBarRunning: Boolean,
    hasOverlayPermission: Boolean,
    macros: List<MacroItem>,
    settings: TypingSettings,
    recordingStatus: RecordingStatus,
    playbackState: PlaybackState,
    testPadText: String,
    announcementBanner: String = "",
    githubReleaseInfo: GitHubReleaseInfo? = null,
    updateProgressState: UpdateProgressState = UpdateProgressState.Idle,
    onStartUpdate: () -> Unit = {},
    onEnableIme: () -> Unit,
    onSelectIme: () -> Unit,
    onToggleFloatingBar: () -> Unit,
    onStartRecording: () -> Unit,
    onTogglePauseRecording: () -> Unit,
    onStopAndSaveRecording: (String) -> Unit,
    onCancelRecording: () -> Unit,
    onTestPadTextChange: (String) -> Unit,
    onVirtualChar: (String) -> Unit,
    onVirtualSpace: () -> Unit,
    onVirtualEnter: () -> Unit,
    onVirtualBackspace: () -> Unit,
    onClearTestPad: () -> Unit,
    onPlayMacro: (MacroItem) -> Unit,
    onTogglePausePlayback: () -> Unit,
    onStopPlayback: () -> Unit,
    onSpeedMultiplierChange: (Float) -> Unit,
    onSpeedModeChange: (SpeedMode) -> Unit,
    onFixedCpsChange: (Int) -> Unit,
    onPickThemePhoto: () -> Unit,
    onResetThemePhoto: () -> Unit,
    onThemeDimAlphaChange: (Float) -> Unit,
    onThemeKeyOpacityChange: (Float) -> Unit,
    onToggleCapitalizeEveryWord: () -> Unit,
    onToggleDoneSendsMessage: () -> Unit,
    onToggleContinuousLoop: () -> Unit,
    onToggleQuietBackgroundMode: () -> Unit,
    onApplySuggestion: (Int, String) -> Unit,
    onDetachKeyboard: () -> Unit = {},
    onAttachKeyboard: () -> Unit = {},
    onDetachedOffsetChange: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var liveElapsedMs by remember { mutableLongStateOf(recordingStatus.elapsedMs) }
    var showThemeDialog by remember { mutableStateOf(false) }

    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var containerHeightPx by remember { mutableIntStateOf(0) }
    var keyboardCardHeightPx by remember { mutableIntStateOf(0) }
    var localDetachedFraction by remember(settings.detachedOffsetYFraction) {
        mutableFloatStateOf(settings.detachedOffsetYFraction.coerceIn(0f, 1f))
    }

    val latestOnDetach by rememberUpdatedState(onDetachKeyboard)
    val latestOnAttach by rememberUpdatedState(onAttachKeyboard)
    val latestOnOffsetChange by rememberUpdatedState(onDetachedOffsetChange)

    LaunchedEffect(recordingStatus.isRecording, recordingStatus.isPaused, recordingStatus.keyCount) {
        if (recordingStatus.isRecording && !recordingStatus.isPaused) {
            val baseElapsed = recordingStatus.elapsedMs
            val startedAt = System.currentTimeMillis()
            while (true) {
                liveElapsedMs = baseElapsed + (System.currentTimeMillis() - startedAt)
                delay(100L)
            }
        } else {
            liveElapsedMs = recordingStatus.elapsedMs
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .onSizeChanged { containerHeightPx = it.height }
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // Upper area: IME setup prompt + Quick Speed + Saved Macros to tap & replay
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = 14.dp,
                            end = 14.dp,
                            top = 10.dp,
                            bottom = if (settings.isKeyboardDetached) 120.dp else 10.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                if (announcementBanner.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = KbdAccentContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, KbdAccent.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("remote_announcement_banner")
                    ) {
                        Text(
                            text = announcementBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = KbdOnAccent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                val isNewerReleaseAvailable = githubReleaseInfo != null &&
                    GitHubReleaseClient.isNewerVersion(
                        githubReleaseInfo.displayVersion,
                        VersionGate.CURRENT_VERSION_NAME
                    )
                if (isNewerReleaseAvailable && githubReleaseInfo != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, EmeraldPlay.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_github_update_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "New Update: v${githubReleaseInfo.displayVersion}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = EmeraldPlay,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (githubReleaseInfo.sizeMbText.isNotBlank()) {
                                        Text(
                                            text = "Size: ${githubReleaseInfo.sizeMbText}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Button(
                                    onClick = onStartUpdate,
                                    enabled = updateProgressState !is UpdateProgressState.Preparing,
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPlay),
                                    modifier = Modifier.testTag("studio_update_button")
                                ) {
                                    Text("Update")
                                }
                            }
                            if (updateProgressState is UpdateProgressState.Preparing) {
                                androidx.compose.material3.LinearProgressIndicator(
                                    progress = { updateProgressState.percent.coerceIn(0, 100) / 100f },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = if (updateProgressState.totalSizeMb.isNotBlank()) {
                                        "${updateProgressState.percent}% • ${updateProgressState.totalSizeMb}"
                                    } else {
                                        "${updateProgressState.percent}%"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (updateProgressState is UpdateProgressState.Error) {
                                Text(
                                    text = updateProgressState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CoralAccent
                                )
                            }
                        }
                    }
                }

                if (!imeStatus.isEnabled || !imeStatus.isSelected) {
                    ImeSetupBannerCard(
                        status = imeStatus,
                        onEnableClick = onEnableIme,
                        onSelectClick = onSelectIme
                    )
                }

                FloatingBarToggleCard(
                    isRunning = isFloatingBarRunning,
                    hasOverlayPermission = hasOverlayPermission,
                    onToggle = onToggleFloatingBar
                )

                QuickSpeedStrip(
                    settings = settings,
                    onSpeedMultiplierChange = onSpeedMultiplierChange,
                    onSpeedModeChange = onSpeedModeChange,
                    onOpenThemeDialog = { showThemeDialog = true },
                    onToggleCapitalizeEveryWord = onToggleCapitalizeEveryWord,
                    onToggleDoneSendsMessage = onToggleDoneSendsMessage,
                    onToggleContinuousLoop = onToggleContinuousLoop,
                    onToggleQuietBackgroundMode = onToggleQuietBackgroundMode
                )

                // Saved Macros Replay Strip
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (macros.isEmpty()) {
                            "Saved Macros"
                        } else {
                            "Tap a Macro to Play on Keyboard (${macros.size})"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (macros.isEmpty()) {
                        Text(
                            text = "Tap Start Recording below and type on the keyboard. When you tap End, your macro appears here for 1-tap replay.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            macros.forEach { macro ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (macro.isPinned) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(
                                        1.dp,
                                        if (macro.isPinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                        else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(enabled = !recordingStatus.isRecording) {
                                            onPlayMacro(macro)
                                        }
                                        .testTag("quick_play_chip_${macro.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (macro.isPinned) Icons.Default.Star else Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = EmeraldPlay,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = macro.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

                if (!settings.isKeyboardDetached) {
                    StudioKeyboardDockSurface(
                        settings = settings,
                        recordingStatus = recordingStatus,
                        playbackState = playbackState,
                        liveElapsedMs = liveElapsedMs,
                        testPadText = testPadText,
                        isDetached = false,
                        maxTravelPx = 0,
                        onLocalFractionDelta = {},
                        onDragSettled = {},
                        onAttachKeyboard = latestOnAttach,
                        onStartRecording = onStartRecording,
                        onTogglePauseRecording = onTogglePauseRecording,
                        onStopAndSaveRecording = onStopAndSaveRecording,
                        onCancelRecording = onCancelRecording,
                        onTogglePausePlayback = onTogglePausePlayback,
                        onStopPlayback = onStopPlayback,
                        onVirtualChar = onVirtualChar,
                        onVirtualSpace = onVirtualSpace,
                        onVirtualBackspace = onVirtualBackspace,
                        onVirtualEnter = onVirtualEnter,
                        onClearTestPad = onClearTestPad,
                        onApplySuggestion = onApplySuggestion,
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(settings.isKeyboardDetached) {
                                val slopPx = with(density) { 22.dp.toPx() }
                                awaitEachGesture {
                                    val down = awaitFirstDown(
                                        requireUnconsumed = false,
                                        pass = PointerEventPass.Initial
                                    )
                                    val startPos = down.position
                                    var triggered = false
                                    val holdJob = scope.launch {
                                        delay(10_000L)
                                        triggered = true
                                        KeyboardHaptics.vibrateKey(view.context, view, true, 45)
                                        latestOnDetach()
                                    }
                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            if (triggered) {
                                                event.changes.forEach { it.consume() }
                                            }
                                            val active = event.changes.firstOrNull { it.id == down.id }
                                            if (active == null || !active.pressed || event.changes.size > 1) {
                                                break
                                            }
                                            val dist = hypot(
                                                active.position.x - startPos.x,
                                                active.position.y - startPos.y
                                            )
                                            if (!triggered && dist > slopPx) {
                                                holdJob.cancel()
                                            }
                                        }
                                    } finally {
                                        holdJob.cancel()
                                    }
                                }
                            }
                    )
                }
            }

            if (settings.isKeyboardDetached) {
                val maxTravelPx = (containerHeightPx - keyboardCardHeightPx).coerceAtLeast(0)
                val offsetY = -(localDetachedFraction.coerceIn(0f, 1f) * maxTravelPx).roundToInt()
                StudioKeyboardDockSurface(
                    settings = settings,
                    recordingStatus = recordingStatus,
                    playbackState = playbackState,
                    liveElapsedMs = liveElapsedMs,
                    testPadText = testPadText,
                    isDetached = true,
                    maxTravelPx = maxTravelPx,
                    onLocalFractionDelta = { deltaFrac ->
                        localDetachedFraction = (localDetachedFraction + deltaFrac).coerceIn(0f, 1f)
                    },
                    onDragSettled = {
                        latestOnOffsetChange(localDetachedFraction)
                    },
                    onAttachKeyboard = latestOnAttach,
                    onStartRecording = onStartRecording,
                    onTogglePauseRecording = onTogglePauseRecording,
                    onStopAndSaveRecording = onStopAndSaveRecording,
                    onCancelRecording = onCancelRecording,
                    onTogglePausePlayback = onTogglePausePlayback,
                    onStopPlayback = onStopPlayback,
                    onVirtualChar = onVirtualChar,
                    onVirtualSpace = onVirtualSpace,
                    onVirtualBackspace = onVirtualBackspace,
                    onVirtualEnter = onVirtualEnter,
                    onClearTestPad = onClearTestPad,
                    onApplySuggestion = onApplySuggestion,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .offset { IntOffset(0, offsetY) }
                        .onSizeChanged { keyboardCardHeightPx = it.height }
                )
            }
        }
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Keyboard Photo Theme") },
            text = {
                CustomThemeCard(
                    settings = settings,
                    onPickPhoto = onPickThemePhoto,
                    onResetPhoto = onResetThemePhoto,
                    onDimAlphaChange = onThemeDimAlphaChange,
                    onKeyOpacityChange = onThemeKeyOpacityChange
                )
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("Done")
                }
            }
        )
    }
}

@Composable
private fun StudioRecorderControlBar(
    recordingStatus: RecordingStatus,
    liveElapsedMs: Long,
    onStartRecording: () -> Unit,
    onTogglePauseRecording: () -> Unit,
    onStopAndSaveRecording: () -> Unit,
    onCancelRecording: () -> Unit
) {
    if (!recordingStatus.isRecording) {
        Button(
            onClick = onStartRecording,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("start_recording_button")
        ) {
            Icon(
                imageVector = Icons.Default.FiberManualRecord,
                contentDescription = null,
                tint = CoralAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("Start Recording Typing", fontWeight = FontWeight.Bold)
        }
    } else {
        val pulseTransition = rememberInfiniteTransition(label = "rec_dot")
        val dotAlpha by pulseTransition.animateFloat(
            initialValue = 0.3f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(550),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot_alpha"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (recordingStatus.isPaused) AmberSpeed.copy(alpha = 0.16f)
                        else CoralAccent.copy(alpha = 0.16f)
                    )
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .alpha(if (recordingStatus.isPaused) 1f else dotAlpha)
                        .clip(CircleShape)
                        .background(if (recordingStatus.isPaused) AmberSpeed else CoralAccent)
                )
                Text(
                    text = String.format(
                        "%s %d • %.1fs",
                        if (recordingStatus.isPaused) "PAUSED" else "REC",
                        recordingStatus.keyCount,
                        liveElapsedMs / 1000.0
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (recordingStatus.isPaused) AmberSpeed else CoralAccent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FilledTonalButton(
                onClick = onTogglePauseRecording,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (recordingStatus.isPaused) {
                        EmeraldPlay.copy(alpha = 0.22f)
                    } else {
                        AmberSpeed.copy(alpha = 0.22f)
                    },
                    contentColor = if (recordingStatus.isPaused) EmeraldPlay else AmberSpeed
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                modifier = Modifier.testTag("pause_resume_recording_button")
            ) {
                Icon(
                    imageVector = if (recordingStatus.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    contentDescription = if (recordingStatus.isPaused) "Resume recording" else "Pause recording",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(if (recordingStatus.isPaused) "Resume" else "Pause")
            }

            Button(
                onClick = onStopAndSaveRecording,
                colors = ButtonDefaults.buttonColors(containerColor = CoralAccent),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                modifier = Modifier.testTag("stop_save_recording_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("End")
            }

            IconButton(
                onClick = onCancelRecording,
                modifier = Modifier
                    .size(38.dp)
                    .testTag("cancel_recording_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Discard recording",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickSpeedStrip(
    settings: TypingSettings,
    onSpeedMultiplierChange: (Float) -> Unit,
    onSpeedModeChange: (SpeedMode) -> Unit,
    onOpenThemeDialog: () -> Unit,
    onToggleCapitalizeEveryWord: () -> Unit,
    onToggleDoneSendsMessage: () -> Unit,
    onToggleContinuousLoop: () -> Unit,
    onToggleQuietBackgroundMode: () -> Unit
) {
    val presets = listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 5.0f)
    val hasPhoto = settings.customThemeImagePath != null
    val isTitleCase = settings.capitalizeEveryWord
    val isDoneSends = settings.doneSendsMessage
    val isContinuous = settings.continuousLoop
    val isQuietBg = settings.quietBackgroundMode
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isContinuous) KbdAccentContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (isContinuous) KbdAccent else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleContinuousLoop)
                .testTag("studio_loop_chip")
        ) {
            Text(
                text = if (isContinuous) "∞ Loop ON" else "1x Loop",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isContinuous) KbdOnAccent else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isQuietBg) KbdAccentContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (isQuietBg) KbdAccent else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleQuietBackgroundMode)
                .testTag("studio_quiet_bg_chip")
        ) {
            Text(
                text = if (isQuietBg) "Quiet BG ON" else "Quiet BG",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isQuietBg) KbdOnAccent else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isDoneSends) KbdAccentContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (isDoneSends) KbdAccent else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleDoneSendsMessage)
                .testTag("studio_done_sends_chip")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (isDoneSends) "Done→Send" else "Enter ↵",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDoneSends) KbdOnAccent else MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isTitleCase) KbdAccentContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (isTitleCase) KbdAccent else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onToggleCapitalizeEveryWord)
                .testTag("studio_title_case_chip")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (isTitleCase) "Aa Title" else "AA Caps",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isTitleCase) KbdOnAccent else MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (hasPhoto) KbdAccentContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (hasPhoto) KbdAccent else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenThemeDialog)
                .testTag("studio_photo_theme_chip")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = "Custom keyboard photo theme",
                    tint = if (hasPhoto) KbdOnAccent else KbdAccent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (hasPhoto) "Photo ON" else "Theme",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (hasPhoto) KbdOnAccent else MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Icon(
            imageVector = Icons.Default.Speed,
            contentDescription = "Speed",
            tint = AmberSpeed,
            modifier = Modifier.size(18.dp)
        )
        presets.forEach { preset ->
            val selected = settings.speedMode == SpeedMode.RHYTHM &&
                kotlin.math.abs(settings.speedMultiplier - preset) < 0.05f
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) AmberSpeed.copy(alpha = 0.22f)
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    1.dp,
                    if (selected) AmberSpeed else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        onSpeedModeChange(SpeedMode.RHYTHM)
                        onSpeedMultiplierChange(preset)
                    }
                    .testTag("quick_speed_${preset}x")
            ) {
                Text(
                    text = "${preset}x",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) AmberSpeed else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        val isInstant = settings.speedMode == SpeedMode.INSTANT
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isInstant) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (isInstant) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { onSpeedModeChange(SpeedMode.INSTANT) }
                .testTag("quick_speed_instant")
        ) {
            Text(
                text = "⚡ Instant",
                style = MaterialTheme.typography.labelMedium,
                color = if (isInstant) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun StudioKeyboardDockSurface(
    settings: TypingSettings,
    recordingStatus: RecordingStatus,
    playbackState: PlaybackState,
    liveElapsedMs: Long,
    testPadText: String,
    isDetached: Boolean,
    maxTravelPx: Int,
    onLocalFractionDelta: (Float) -> Unit,
    onDragSettled: () -> Unit,
    onAttachKeyboard: () -> Unit,
    onStartRecording: () -> Unit,
    onTogglePauseRecording: () -> Unit,
    onStopAndSaveRecording: (String) -> Unit,
    onCancelRecording: () -> Unit,
    onTogglePausePlayback: () -> Unit,
    onStopPlayback: () -> Unit,
    onVirtualChar: (String) -> Unit,
    onVirtualSpace: () -> Unit,
    onVirtualBackspace: () -> Unit,
    onVirtualEnter: () -> Unit,
    onClearTestPad: () -> Unit,
    onApplySuggestion: (Int, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestMaxTravel by rememberUpdatedState(maxTravelPx)
    Surface(
        tonalElevation = if (isDetached) 10.dp else 4.dp,
        shadowElevation = if (isDetached) 12.dp else 0.dp,
        shape = if (isDetached) RoundedCornerShape(20.dp) else RoundedCornerShape(0.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            if (isDetached) 1.5.dp else 1.dp,
            if (isDetached) KbdAccent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isDetached) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, KbdAccent.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = { onDragSettled() },
                                onDragCancel = { onDragSettled() },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    val travel = latestMaxTravel
                                    if (travel > 0) {
                                        onLocalFractionDelta(-dragAmount / travel.toFloat())
                                    }
                                }
                            )
                        }
                        .testTag("studio_detached_drag_handle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DragHandle,
                            contentDescription = "Drag keyboard up or down",
                            tint = KbdAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Drag up / down",
                            style = MaterialTheme.typography.labelLarge,
                            color = KbdAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = onAttachKeyboard,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("studio_attach_keyboard_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Attach keyboard back to bottom",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Attach", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            if (playbackState.isPlaying) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val loopSuffix = when {
                        playbackState.totalLoops == 0 -> " (∞ #${playbackState.currentLoop})"
                        playbackState.totalLoops > 1 -> " (${playbackState.currentLoop}/${playbackState.totalLoops})"
                        else -> ""
                    }
                    Text(
                        text = "Playing: ${playbackState.macroTitle}$loopSuffix",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldPlay,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = onTogglePausePlayback,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("studio_pause_playback")
                    ) {
                        Icon(
                            imageVector = if (playbackState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (playbackState.isPaused) "Resume playback" else "Pause playback",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (playbackState.isPaused) "Resume" else "Pause")
                    }
                    OutlinedButton(
                        onClick = onStopPlayback,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("studio_stop_playback")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop playback",
                            tint = CoralAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Stop")
                    }
                }
            } else {
                StudioRecorderControlBar(
                    recordingStatus = recordingStatus,
                    liveElapsedMs = liveElapsedMs,
                    onStartRecording = onStartRecording,
                    onTogglePauseRecording = onTogglePauseRecording,
                    onStopAndSaveRecording = { onStopAndSaveRecording("") },
                    onCancelRecording = onCancelRecording
                )
            }

            ComposeMiniKeyboard(
                onChar = onVirtualChar,
                onSpace = onVirtualSpace,
                onBackspace = onVirtualBackspace,
                onEnter = onVirtualEnter,
                hapticEnabled = settings.hapticFeedback,
                vibrationStrengthMs = settings.vibrationStrengthMs,
                liveTypedText = testPadText,
                onClearTypedText = onClearTestPad,
                isRecording = recordingStatus.isRecording,
                isRecordingPaused = recordingStatus.isPaused,
                playbackState = playbackState,
                customThemeImagePath = settings.customThemeImagePath,
                customThemeDimAlpha = settings.customThemeDimAlpha,
                customThemeKeyOpacity = settings.customThemeKeyOpacity,
                capitalizeEveryWord = settings.capitalizeEveryWord,
                doneSendsMessage = settings.doneSendsMessage,
                wordSuggestionsEnabled = settings.wordSuggestionsEnabled,
                onApplySuggestion = onApplySuggestion
            )

            Text(
                text = stringResource(R.string.credits_footer),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .testTag("homepage_credits_footer")
            )
        }
    }
}

