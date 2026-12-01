package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.SpeedMode
import com.example.data.model.TypingSettings
import com.example.ime.ImeSetupStatus
import com.example.ime.KeyboardHaptics
import com.example.ui.components.CustomThemeCard
import com.example.ui.components.FloatingBarToggleCard
import com.example.ui.components.ImeSetupBannerCard
import com.example.ui.components.SpeedControlDeck
import kotlin.math.roundToInt

@Composable
fun SpeedSettingsScreen(
    imeStatus: ImeSetupStatus,
    isFloatingBarRunning: Boolean,
    hasOverlayPermission: Boolean,
    settings: TypingSettings,
    onEnableIme: () -> Unit,
    onSelectIme: () -> Unit,
    onToggleFloatingBar: () -> Unit,
    onSpeedMultiplierChange: (Float) -> Unit,
    onSpeedModeChange: (SpeedMode) -> Unit,
    onFixedCpsChange: (Int) -> Unit,
    onHumanizeChange: (Boolean) -> Unit,
    onDefaultRepeatChange: (Int) -> Unit,
    onStartDelayChange: (Int) -> Unit,
    onMaxPauseCapChange: (Long) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onVibrationStrengthChange: (Int) -> Unit,
    onPickThemePhoto: () -> Unit,
    onResetThemePhoto: () -> Unit,
    onThemeDimAlphaChange: (Float) -> Unit,
    onThemeKeyOpacityChange: (Float) -> Unit,
    onCapitalizeEveryWordChange: (Boolean) -> Unit,
    onDoneSendsMessageChange: (Boolean) -> Unit,
    onWordSuggestionsChange: (Boolean) -> Unit,
    onBackgroundPlaybackChange: (Boolean) -> Unit,
    onQuietBackgroundModeChange: (Boolean) -> Unit,
    onContinuousLoopChange: (Boolean) -> Unit,
    onAttachKeyboard: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Speed & Keyboard Settings",
                    style = MaterialTheme.typography.headlineSmall
                )
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "v${com.example.domain.VersionGate.CURRENT_VERSION_NAME}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("app_version_badge")
                    )
                }
            }

            SpeedControlDeck(
                settings = settings,
                onMultiplierChange = onSpeedMultiplierChange,
                onModeChange = onSpeedModeChange,
                onFixedCpsChange = onFixedCpsChange
            )

            CustomThemeCard(
                settings = settings,
                onPickPhoto = onPickThemePhoto,
                onResetPhoto = onResetThemePhoto,
                onDimAlphaChange = onThemeDimAlphaChange,
                onKeyOpacityChange = onThemeKeyOpacityChange
            )

            // Rhythm & Timing Calibration
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Timing & Repeat Controls",
                        style = MaterialTheme.typography.titleMedium
                    )

                    // iPhone-style Capitalize Every Word (Title Case)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.TextFields, contentDescription = null)
                            Column {
                                Text(
                                    text = "iPhone Style: Capitalize Every Word (Aa)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Automatically capitalizes the first letter of each word (e.g., Cow Is A Animal)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.capitalizeEveryWord,
                            onCheckedChange = onCapitalizeEveryWordChange,
                            modifier = Modifier.testTag("capitalize_every_word_switch")
                        )
                    }

                    // Done Key Sends Message
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                            Column {
                                Text(
                                    text = "Done Key Sends Message",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Tapping the Done / Send key sends messages in chat apps instead of adding a new line",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.doneSendsMessage,
                            onCheckedChange = onDoneSendsMessageChange,
                            modifier = Modifier.testTag("done_sends_message_switch")
                        )
                    }

                    // Word Suggestions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Spellcheck, contentDescription = null)
                            Column {
                                Text(
                                    text = "Word Suggestions",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Show compact word completions above the keyboard while typing",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.wordSuggestionsEnabled,
                            onCheckedChange = onWordSuggestionsChange,
                            modifier = Modifier.testTag("word_suggestions_switch")
                        )
                    }

                    // Background Playback & Smart Resume
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Replay, contentDescription = null)
                            Column {
                                Text(
                                    text = "Background Playback & Smart Resume",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Keeps playback alive in a silent foreground service; pauses safely if you switch apps and auto-resumes back in chat",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.backgroundPlaybackEnabled,
                            onCheckedChange = onBackgroundPlaybackChange,
                            modifier = Modifier.testTag("background_playback_switch")
                        )
                    }

                    // Quiet Mode (Non-intrusive)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.NotificationsOff, contentDescription = null)
                            Column {
                                Text(
                                    text = "Quiet Background Mode (No Popups)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Minimizes floating & keyboard bars while playing so nothing disturbs your screen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.quietBackgroundMode,
                            onCheckedChange = onQuietBackgroundModeChange,
                            modifier = Modifier.testTag("quiet_bg_switch")
                        )
                    }

                    // Continuous Loop
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.AllInclusive, contentDescription = null)
                            Column {
                                Text(
                                    text = "Continuous Loop (∞ Repeat)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Repeats the recording continuously until you tap Stop",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = settings.continuousLoop,
                            onCheckedChange = onContinuousLoopChange,
                            modifier = Modifier.testTag("continuous_loop_switch")
                        )
                    }

                    // Detached Keyboard Status & Manual Re-attach
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.OpenWith, contentDescription = null)
                            Column {
                                Text(
                                    text = if (settings.isKeyboardDetached) {
                                        "Floating Keyboard: Detached"
                                    } else {
                                        "Floating Keyboard: Docked"
                                    },
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (settings.isKeyboardDetached) {
                                        "Drag the top bar on the keyboard anywhere up or down. Tap Attach to dock back."
                                    } else {
                                        "Hold anywhere on the keyboard for 10 seconds to detach and move it freely."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (settings.isKeyboardDetached) {
                            OutlinedButton(
                                onClick = onAttachKeyboard,
                                modifier = Modifier.testTag("settings_attach_keyboard_button")
                            ) {
                                Text("Attach")
                            }
                        }
                    }

                    // Pause Cap
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Max Pause Cap (trims long thinking pauses)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        val capOptions = listOf(
                            0L to "No Cap",
                            800L to "0.8s",
                            1500L to "1.5s",
                            3000L to "3.0s"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            capOptions.forEach { (ms, label) ->
                                FilterChip(
                                    selected = settings.maxPauseCapMs == ms,
                                    onClick = { onMaxPauseCapChange(ms) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    // Humanize Jitter
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Humanize Timing (±15%)",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Adds subtle natural variation between keystrokes",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.humanizeJitter,
                            onCheckedChange = onHumanizeChange,
                            modifier = Modifier.testTag("humanize_switch")
                        )
                    }

                    // Default Repeat Loops
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Replay, contentDescription = null)
                            Column {
                                Text("Default Repeat Count", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "How many times a macro repeats",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (settings.defaultRepeatCount > 1) {
                                        onDefaultRepeatChange(settings.defaultRepeatCount - 1)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) { Text("-") }
                            Text(
                                text = "${settings.defaultRepeatCount}x",
                                style = MaterialTheme.typography.labelLarge
                            )
                            OutlinedButton(
                                onClick = {
                                    if (settings.defaultRepeatCount < 20) {
                                        onDefaultRepeatChange(settings.defaultRepeatCount + 1)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) { Text("+") }
                        }
                    }

                    // Start Countdown
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Timer, contentDescription = null)
                            Column {
                                Text("Start Countdown", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Delay before auto-typing begins",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (settings.startDelaySeconds > 0) {
                                        onStartDelayChange(settings.startDelaySeconds - 1)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) { Text("-") }
                            Text(
                                text = "${settings.startDelaySeconds}s",
                                style = MaterialTheme.typography.labelLarge
                            )
                            OutlinedButton(
                                onClick = {
                                    if (settings.startDelaySeconds < 5) {
                                        onStartDelayChange(settings.startDelaySeconds + 1)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) { Text("+") }
                        }
                    }

                    // Keyboard Vibration & Intensity
                    val effectiveVibrationMs = if (settings.hapticFeedback) settings.vibrationStrengthMs else 0
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Vibration, contentDescription = null)
                                Column {
                                    Text("Keyboard Vibration", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = when {
                                            effectiveVibrationMs <= 0 -> "Off (no vibration on key tap)"
                                            effectiveVibrationMs <= 14 -> "Light (${effectiveVibrationMs} ms)"
                                            effectiveVibrationMs <= 32 -> "Medium (${effectiveVibrationMs} ms)"
                                            else -> "Strong (${effectiveVibrationMs} ms)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = settings.hapticFeedback && settings.vibrationStrengthMs > 0,
                                onCheckedChange = { enabled ->
                                    onHapticChange(enabled)
                                    if (enabled) {
                                        val previewMs = if (settings.vibrationStrengthMs > 0) settings.vibrationStrengthMs else 20
                                        KeyboardHaptics.vibrateKey(view.context, view, true, previewMs)
                                    }
                                },
                                modifier = Modifier.testTag("haptic_switch")
                            )
                        }

                        Slider(
                            value = effectiveVibrationMs.toFloat(),
                            onValueChange = { raw ->
                                val ms = raw.roundToInt().coerceIn(0, 60)
                                onVibrationStrengthChange(ms)
                            },
                            onValueChangeFinished = {
                                if (effectiveVibrationMs > 0) {
                                    KeyboardHaptics.vibrateKey(view.context, view, true, effectiveVibrationMs)
                                }
                            },
                            valueRange = 0f..60f,
                            modifier = Modifier.testTag("vibration_strength_slider")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val vibrationPresets = listOf(
                                0 to "Off",
                                10 to "Light",
                                22 to "Medium",
                                45 to "Strong"
                            )
                            vibrationPresets.forEach { (ms, label) ->
                                val selected = when (ms) {
                                    0 -> effectiveVibrationMs == 0
                                    10 -> effectiveVibrationMs in 1..14
                                    22 -> effectiveVibrationMs in 15..32
                                    else -> effectiveVibrationMs >= 33
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        onVibrationStrengthChange(ms)
                                        if (ms > 0) {
                                            KeyboardHaptics.vibrateKey(view.context, view, true, ms)
                                        }
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("vibration_preset_${label.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            FloatingBarToggleCard(
                isRunning = isFloatingBarRunning,
                hasOverlayPermission = hasOverlayPermission,
                onToggle = onToggleFloatingBar
            )

            ImeSetupBannerCard(
                status = imeStatus,
                onEnableClick = onEnableIme,
                onSelectClick = onSelectIme
            )

            // Quick Guide Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "How to Use KeyFlow in Other Apps",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        text = "1. Enable \"KeyFlow Macro Keyboard\" and switch to it.\n" +
                            "2. Open WhatsApp, Notes, Chrome, or any app and tap a text box.\n" +
                            "3. Tap ● REC on the keyboard bar (or floating bar), type normally, then tap ■ END.\n" +
                            "4. Anytime later, tap your saved macro chip on the keyboard bar to auto-type it, and tap ⚡ to change speed on the fly.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
