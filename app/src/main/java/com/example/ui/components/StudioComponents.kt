package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SpeedMode
import com.example.data.model.TypingSettings
import com.example.domain.SuggestionCaseMode
import com.example.domain.WordSuggestionEngine
import com.example.ime.ImeSetupStatus
import com.example.ime.KeyboardThemeStorage
import com.example.ui.theme.AmberSpeed
import com.example.ui.theme.EmeraldPlay
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.KbdAccent
import com.example.ui.theme.KbdAccentContainer
import com.example.ui.theme.KbdBg
import com.example.ui.theme.KbdKeyBorder
import com.example.ui.theme.KbdKeyCap
import com.example.ui.theme.KbdKeyShadow
import com.example.ui.theme.KbdKeySpecial
import com.example.ui.theme.KbdKeyText
import com.example.ui.theme.KbdKeyTextMuted
import com.example.ui.theme.KbdOnAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun ImeSetupBannerCard(
    status: ImeSetupStatus,
    onEnableClick: () -> Unit,
    onSelectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allReady = status.isEnabled && status.isSelected
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (allReady) {
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        border = BorderStroke(
            1.dp,
            if (allReady) EmeraldPlay.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (allReady) EmeraldPlay.copy(alpha = 0.2f)
                            else MaterialTheme.colorScheme.primaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (allReady) Icons.Default.CheckCircle else Icons.Default.Keyboard,
                        contentDescription = "Keyboard status",
                        tint = if (allReady) EmeraldPlay else MaterialTheme.colorScheme.primary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            allReady -> "KeyFlow Keyboard Active"
                            status.isEnabled -> "Step 2: Select KeyFlow Keyboard"
                            else -> "Use KeyFlow in Any App"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            allReady -> "Ready to record & auto-type in WhatsApp, Notes, Chrome & more."
                            status.isEnabled -> "KeyFlow is enabled! Switch your active keyboard to start typing."
                            else -> "Enable KeyFlow in Android Keyboard Settings to record & replay everywhere."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!status.isEnabled) {
                    Button(
                        onClick = onEnableClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("enable_ime_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("1. Enable Keyboard")
                    }
                } else {
                    OutlinedButton(
                        onClick = onEnableClick,
                        modifier = Modifier.testTag("ime_settings_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Keyboard settings",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onSelectClick,
                    enabled = status.isEnabled,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("switch_ime_button"),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (allReady) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (status.isSelected) "Switch Keyboard" else "2. Select Keyboard")
                }
            }
        }
    }
}

@Composable
fun FloatingBarToggleCard(
    isRunning: Boolean,
    hasOverlayPermission: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (isRunning) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        border = BorderStroke(
            1.dp,
            if (isRunning) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isRunning) "Floating Control Bar Active" else "Floating Control Bar (Any App)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when {
                        isRunning -> "Visible in every app: Start/Pause/End recording, play & view full list."
                        hasOverlayPermission -> "Turn on to keep a mini bar over WhatsApp, Chrome & all apps."
                        else -> "Allows a compact control bar & recordings list to float over any app."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = onToggle,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.primary,
                    contentColor = if (isRunning) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.testTag("toggle_floating_bar_button")
            ) {
                Text(
                    text = when {
                        isRunning -> "Turn Off"
                        hasOverlayPermission -> "Show Bar"
                        else -> "Enable Bar"
                    }
                )
            }
        }
    }
}

@Composable
fun SpeedControlDeck(
    settings: TypingSettings,
    onMultiplierChange: (Float) -> Unit,
    onModeChange: (SpeedMode) -> Unit,
    onFixedCpsChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val speedPresets = listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 5.0f)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Speed,
                        contentDescription = null,
                        tint = AmberSpeed
                    )
                    Text(
                        text = "Playback Speed Control",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AmberSpeed.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, AmberSpeed.copy(alpha = 0.45f))
                ) {
                    val badgeText = when (settings.speedMode) {
                        SpeedMode.INSTANT -> "INSTANT"
                        SpeedMode.FIXED_CPS -> "${settings.fixedCps} CPS"
                        SpeedMode.RHYTHM -> String.format("%.2fx", settings.speedMultiplier)
                    }
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberSpeed,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpeedMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.speedMode == mode,
                        onClick = { onModeChange(mode) },
                        label = { Text(mode.label) },
                        leadingIcon = if (mode == SpeedMode.INSTANT) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("speed_mode_${mode.name.lowercase()}")
                    )
                }
            }

            AnimatedVisibility(visible = settings.speedMode == SpeedMode.RHYTHM) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "0.25x Slow-Mo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "10x Turbo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Slider(
                        value = settings.speedMultiplier,
                        onValueChange = { raw ->
                            val snapped = (raw * 4f).roundToInt() / 4f
                            onMultiplierChange(snapped.coerceIn(0.25f, 10.0f))
                        },
                        valueRange = 0.25f..10.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = AmberSpeed,
                            activeTrackColor = AmberSpeed
                        ),
                        modifier = Modifier.testTag("speed_multiplier_slider")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        speedPresets.forEach { preset ->
                            val selected = kotlin.math.abs(settings.speedMultiplier - preset) < 0.05f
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
                                    .clickable { onMultiplierChange(preset) }
                                    .testTag("speed_preset_${preset}x")
                            ) {
                                Text(
                                    text = "${preset}x",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) AmberSpeed else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = settings.speedMode == SpeedMode.FIXED_CPS) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val estWpm = settings.fixedCps * 12
                    Text(
                        text = "${settings.fixedCps} chars/sec (~$estWpm WPM)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Slider(
                        value = settings.fixedCps.toFloat(),
                        onValueChange = { onFixedCpsChange(it.roundToInt()) },
                        valueRange = 2f..80f,
                        modifier = Modifier.testTag("fixed_cps_slider")
                    )
                }
            }

            AnimatedVisibility(visible = settings.speedMode == SpeedMode.INSTANT) {
                Text(
                    text = "Types all recorded keystrokes at maximum speed (~2ms per key).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun CustomThemeCard(
    settings: TypingSettings,
    onPickPhoto: () -> Unit,
    onResetPhoto: () -> Unit,
    onDimAlphaChange: (Float) -> Unit,
    onKeyOpacityChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val previewBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        settings.customThemeImagePath
    ) {
        value = withContext(Dispatchers.IO) {
            KeyboardThemeStorage.loadBitmap(settings.customThemeImagePath)?.asImageBitmap()
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(
            1.dp,
            if (previewBitmap != null) KbdAccent.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(KbdBg)
                        .border(1.dp, KbdKeyBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "Selected keyboard background",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = KbdAccent,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Custom Keyboard Theme",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (previewBitmap != null) {
                            "Custom photo active on your keyboard"
                        } else {
                            "Upload any photo from gallery as keyboard background"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPickPhoto,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("upload_theme_photo_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (previewBitmap != null) "Change Photo" else "Upload Photo")
                }

                if (settings.customThemeImagePath != null) {
                    OutlinedButton(
                        onClick = onResetPhoto,
                        modifier = Modifier.testTag("reset_theme_photo_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset theme",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Default")
                    }
                }
            }

            AnimatedVisibility(visible = settings.customThemeImagePath != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Photo Darkness",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = "${(settings.customThemeDimAlpha * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.customThemeDimAlpha,
                            onValueChange = onDimAlphaChange,
                            valueRange = 0.10f..0.85f,
                            modifier = Modifier.testTag("theme_dim_slider")
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Key Transparency",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = "${(settings.customThemeKeyOpacity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.customThemeKeyOpacity,
                            onValueChange = onKeyOpacityChange,
                            valueRange = 0.25f..0.95f,
                            modifier = Modifier.testTag("theme_key_opacity_slider")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ComposeMiniKeyboard(
    onChar: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    hapticEnabled: Boolean,
    vibrationStrengthMs: Int = 20,
    liveTypedText: String = "",
    onClearTypedText: () -> Unit = {},
    isRecording: Boolean = false,
    isRecordingPaused: Boolean = false,
    playbackState: com.example.domain.PlaybackState = com.example.domain.PlaybackState(),
    capitalizeEveryWord: Boolean = false,
    doneSendsMessage: Boolean = true,
    wordSuggestionsEnabled: Boolean = true,
    onApplySuggestion: (prefixLength: Int, suggestion: String) -> Unit = { _, _ -> },
    customThemeImagePath: String? = null,
    customThemeDimAlpha: Float = 0.40f,
    customThemeKeyOpacity: Float = 0.65f,
    modifier: Modifier = Modifier
) {
    var capsLocked by remember { mutableStateOf(!capitalizeEveryWord) }
    var wordStartShift by remember { mutableStateOf(capitalizeEveryWord) }
    var symbols by remember { mutableStateOf(false) }
    val view = LocalView.current

    fun isWordStartChar(text: String): Boolean {
        if (text.isEmpty()) return true
        val last = text.last()
        return last.isWhitespace() || last == '(' || last == '"' || last == '/'
    }

    LaunchedEffect(capitalizeEveryWord) {
        if (capitalizeEveryWord) {
            capsLocked = false
            wordStartShift = isWordStartChar(liveTypedText)
        } else {
            capsLocked = true
            wordStartShift = false
        }
    }

    LaunchedEffect(liveTypedText, capitalizeEveryWord) {
        if (capitalizeEveryWord && !capsLocked) {
            wordStartShift = isWordStartChar(liveTypedText)
        }
    }

    val themeBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        customThemeImagePath
    ) {
        value = withContext(Dispatchers.IO) {
            KeyboardThemeStorage.loadBitmap(customThemeImagePath)?.asImageBitmap()
        }
    }
    val hasCustomPhoto = themeBitmap != null
    val keyAlpha = if (hasCustomPhoto) customThemeKeyOpacity.coerceIn(0.25f, 0.95f) else 1f
    val isUpper = capsLocked || wordStartShift

    val activeKey = if (playbackState.isPlaying && playbackState.countdownSeconds == 0) {
        playbackState.activeKeyLabel
    } else {
        ""
    }

    val currentWordPrefix = remember(liveTypedText) {
        liveTypedText.takeLastWhile { it.isLetter() || it == '\'' }
    }
    val suggestionCaseMode = when {
        capsLocked -> SuggestionCaseMode.ALL_CAPS
        capitalizeEveryWord -> SuggestionCaseMode.TITLE_CASE
        wordStartShift -> SuggestionCaseMode.TITLE_CASE
        else -> SuggestionCaseMode.LOWERCASE
    }
    val wordSuggestions = remember(currentWordPrefix, suggestionCaseMode, wordSuggestionsEnabled, playbackState.isPlaying) {
        if (!wordSuggestionsEnabled || playbackState.isPlaying || currentWordPrefix.isEmpty()) {
            emptyList()
        } else {
            WordSuggestionEngine.suggest(currentWordPrefix, suggestionCaseMode, maxResults = 3)
        }
    }

    fun tapHaptic() {
        com.example.ime.KeyboardHaptics.vibrateKey(
            context = view.context,
            view = view,
            enabled = hapticEnabled,
            strengthMs = vibrationStrengthMs
        )
    }

    val row1 = if (symbols) {
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    } else {
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p").map { if (isUpper) it.uppercase() else it }
    }
    val row2 = if (symbols) {
        listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")
    } else {
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l").map { if (isUpper) it.uppercase() else it }
    }
    val row3 = if (symbols) {
        listOf("*", "\"", "'", ":", ";", "!", "?")
    } else {
        listOf("z", "x", "c", "v", "b", "n", "m").map { if (isUpper) it.uppercase() else it }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(KbdBg)
            .border(
                1.5.dp,
                when {
                    playbackState.isPlaying -> EmeraldPlay.copy(alpha = 0.8f)
                    isRecording && !isRecordingPaused -> MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
                    isRecording && isRecordingPaused -> AmberSpeed.copy(alpha = 0.8f)
                    else -> KbdKeyBorder
                },
                RoundedCornerShape(18.dp)
            )
    ) {
        val bgPhoto = themeBitmap
        if (bgPhoto != null) {
            Image(
                bitmap = bgPhoto,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(KbdKeyShadow.copy(alpha = customThemeDimAlpha.coerceIn(0.10f, 0.85f)))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
        // Integrated Keyboard Display Line (shown only during active playback or live typed preview)
        if (playbackState.isPlaying || liveTypedText.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (playbackState.isPlaying) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = EmeraldPlay
                    ) {
                        val keyBadge = when (activeKey) {
                            "SPACE" -> "␣"
                            "ENTER" -> "↵"
                            "BACKSPACE" -> "⌫"
                            "" -> "…"
                            else -> activeKey
                        }
                        Text(
                            text = keyBadge,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    val displayLine = buildString {
                        if (playbackState.countdownSeconds > 0) {
                            append("Starting in ${playbackState.countdownSeconds}s…")
                        } else {
                            val word = playbackState.currentWord.ifEmpty { "…" }
                            val tail = playbackState.typedSoFar.replace("\n", "↵ ").takeLast(32)
                            append(word)
                            if (tail.isNotEmpty() && tail != word) {
                                append("  •  ")
                                append(tail)
                            }
                        }
                    }
                    Text(
                        text = displayLine,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = EmeraldPlay,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${playbackState.currentStep}/${playbackState.totalSteps}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val preview = liveTypedText.replace("\n", "↵ ").takeLast(42)
                    Text(
                        text = "$preview|",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onClearTypedText() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("clear_keyboard_line")
                    )
                }
            }
        }

        if (wordSuggestions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(KbdKeySpecial.copy(alpha = keyAlpha))
                    .border(
                        width = 0.8.dp,
                        color = KbdKeyBorder.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 4.dp)
                    .testTag("studio_suggestion_bar"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                wordSuggestions.forEachIndexed { index, suggestion ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(18.dp)
                                .background(KbdKeyBorder.copy(alpha = 0.7f))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                tapHaptic()
                                onApplySuggestion(currentWordPrefix.length, suggestion)
                                if (capitalizeEveryWord && !capsLocked) {
                                    wordStartShift = true
                                }
                            }
                            .testTag("studio_suggestion_$index"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = suggestion,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 13.sp,
                            fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (index == 0) KbdAccent else KbdKeyText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            row1.forEach { key ->
                KeyCap(
                    label = key,
                    isPlaybackGlow = activeKey.isNotEmpty() && activeKey.equals(key, ignoreCase = true),
                    keyAlpha = keyAlpha,
                    hasPhotoBg = hasCustomPhoto,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        tapHaptic()
                        onChar(key)
                        if (capitalizeEveryWord && !capsLocked && wordStartShift) {
                            wordStartShift = false
                        }
                    }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!symbols) Spacer(Modifier.weight(0.45f))
            row2.forEach { key ->
                KeyCap(
                    label = key,
                    isPlaybackGlow = activeKey.isNotEmpty() && activeKey.equals(key, ignoreCase = true),
                    keyAlpha = keyAlpha,
                    hasPhotoBg = hasCustomPhoto,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        tapHaptic()
                        onChar(key)
                        if (capitalizeEveryWord && !capsLocked && wordStartShift) {
                            wordStartShift = false
                        }
                    }
                )
            }
            if (!symbols) Spacer(Modifier.weight(0.45f))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            KeyCap(
                label = when {
                    symbols -> "ABC"
                    capsLocked -> "⇪ CAPS"
                    wordStartShift -> "⬆"
                    else -> "⇧"
                },
                isSpecial = true,
                isActive = (capsLocked || wordStartShift) && !symbols,
                keyAlpha = keyAlpha,
                hasPhotoBg = hasCustomPhoto,
                modifier = Modifier.weight(1.45f),
                onClick = {
                    tapHaptic()
                    if (symbols) {
                        symbols = false
                    } else if (capitalizeEveryWord) {
                        when {
                            wordStartShift && !capsLocked -> {
                                wordStartShift = false
                                capsLocked = true
                            }
                            capsLocked -> {
                                capsLocked = false
                                wordStartShift = false
                            }
                            else -> wordStartShift = true
                        }
                    } else {
                        capsLocked = !capsLocked
                    }
                }
            )
            row3.forEach { key ->
                KeyCap(
                    label = key,
                    isPlaybackGlow = activeKey.isNotEmpty() && activeKey.equals(key, ignoreCase = true),
                    keyAlpha = keyAlpha,
                    hasPhotoBg = hasCustomPhoto,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        tapHaptic()
                        onChar(key)
                        if (capitalizeEveryWord && !capsLocked && wordStartShift) {
                            wordStartShift = false
                        }
                    }
                )
            }
            val backspaceGlow = activeKey == "BACKSPACE"
            Box(
                modifier = Modifier
                    .weight(1.45f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (hasCustomPhoto) Color.Transparent else KbdKeyShadow)
                    .padding(bottom = if (hasCustomPhoto) 0.dp else 1.5.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (backspaceGlow) EmeraldPlay.copy(alpha = 0.45f)
                        else KbdKeySpecial.copy(alpha = keyAlpha)
                    )
                    .then(
                        if (backspaceGlow) {
                            Modifier.border(1.5.dp, EmeraldPlay, RoundedCornerShape(8.dp))
                        } else {
                            Modifier
                        }
                    )
                    .clickable {
                        tapHaptic()
                        onBackspace()
                    }
                    .testTag("studio_key_backspace"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    tint = if (backspaceGlow) EmeraldPlay else KbdKeyText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            KeyCap(
                label = if (symbols) "ABC" else "?123",
                isSpecial = true,
                keyAlpha = keyAlpha,
                hasPhotoBg = hasCustomPhoto,
                isPill = true,
                modifier = Modifier.weight(1.4f),
                onClick = {
                    tapHaptic()
                    symbols = !symbols
                }
            )
            KeyCap(
                label = ",",
                isSpecial = true,
                isPlaybackGlow = activeKey == ",",
                keyAlpha = keyAlpha,
                hasPhotoBg = hasCustomPhoto,
                modifier = Modifier.weight(0.9f),
                onClick = {
                    tapHaptic()
                    onChar(",")
                }
            )
            val spaceGlow = activeKey == "SPACE"
            Box(
                modifier = Modifier
                    .weight(4.2f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (hasCustomPhoto) Color.Transparent else KbdKeyShadow)
                    .padding(bottom = if (hasCustomPhoto) 0.dp else 1.5.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (spaceGlow) EmeraldPlay.copy(alpha = 0.45f)
                        else KbdKeyCap.copy(alpha = keyAlpha)
                    )
                    .then(
                        if (spaceGlow) {
                            Modifier.border(1.5.dp, EmeraldPlay, RoundedCornerShape(8.dp))
                        } else {
                            Modifier
                        }
                    )
                    .clickable {
                        tapHaptic()
                        onSpace()
                        if (capitalizeEveryWord && !capsLocked) {
                            wordStartShift = true
                        }
                    }
                    .testTag("studio_key_space"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when {
                        capsLocked -> "English (CAPS)"
                        capitalizeEveryWord -> "English (Aa)"
                        else -> "English"
                    },
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.sp,
                    color = if (spaceGlow) EmeraldPlay else KbdKeyTextMuted
                )
            }
            KeyCap(
                label = ".",
                isSpecial = true,
                isPlaybackGlow = activeKey == ".",
                keyAlpha = keyAlpha,
                hasPhotoBg = hasCustomPhoto,
                modifier = Modifier.weight(0.9f),
                onClick = {
                    tapHaptic()
                    onChar(".")
                }
            )
            val enterGlow = activeKey == "ENTER"
            Box(
                modifier = Modifier
                    .weight(1.6f)
                    .height(46.dp)
                    .clip(CircleShape)
                    .background(if (hasCustomPhoto) Color.Transparent else KbdKeyShadow)
                    .padding(bottom = if (hasCustomPhoto) 0.dp else 1.5.dp)
                    .clip(CircleShape)
                    .background(
                        if (enterGlow) EmeraldPlay.copy(alpha = 0.45f)
                        else KbdAccentContainer.copy(alpha = if (hasCustomPhoto) (keyAlpha + 0.2f).coerceAtMost(0.95f) else 1f)
                    )
                    .then(
                        if (enterGlow) {
                            Modifier.border(1.5.dp, EmeraldPlay, CircleShape)
                        } else {
                            Modifier
                        }
                    )
                    .clickable {
                        tapHaptic()
                        onEnter()
                        if (capitalizeEveryWord && !capsLocked) {
                            wordStartShift = true
                        }
                    }
                    .testTag("studio_key_enter"),
                contentAlignment = Alignment.Center
            ) {
                if (doneSendsMessage) {
                    Text(
                        text = "Send",
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (enterGlow) EmeraldPlay else KbdOnAccent
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                        contentDescription = "Enter",
                        tint = if (enterGlow) EmeraldPlay else KbdOnAccent,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun KeyCap(
    label: String,
    modifier: Modifier = Modifier,
    isSpecial: Boolean = false,
    isActive: Boolean = false,
    isPlaybackGlow: Boolean = false,
    keyAlpha: Float = 1f,
    hasPhotoBg: Boolean = false,
    isPill: Boolean = false,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.92f
            isPlaybackGlow -> 1.05f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "key_cap_scale"
    )
    val shape = if (isPill) CircleShape else RoundedCornerShape(8.dp)
    val bgColor = when {
        isPlaybackGlow -> EmeraldPlay.copy(alpha = 0.45f)
        isActive -> KbdAccentContainer.copy(alpha = if (hasPhotoBg) (keyAlpha + 0.2f).coerceAtMost(0.95f) else 1f)
        isSpecial -> KbdKeySpecial.copy(alpha = keyAlpha)
        else -> KbdKeyCap.copy(alpha = keyAlpha)
    }
    Box(
        modifier = modifier
            .height(46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (hasPhotoBg) Color.Transparent else KbdKeyShadow)
            .padding(bottom = if (hasPhotoBg) 0.dp else 1.5.dp)
            .clip(shape)
            .background(bgColor)
            .then(
                if (isPlaybackGlow) {
                    Modifier.border(1.5.dp, EmeraldPlay, shape)
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true),
                onClick = onClick
            )
            .testTag("studio_key_$label"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.SansSerif,
            fontSize = if (label.length > 2) 11.sp else if (label.length > 1) 13.sp else 19.sp,
            fontWeight = if (isSpecial || isPlaybackGlow) FontWeight.Medium else FontWeight.Normal,
            color = when {
                isPlaybackGlow -> EmeraldPlay
                isActive -> KbdOnAccent
                isSpecial -> KbdKeyTextMuted
                else -> KbdKeyText
            },
            textAlign = TextAlign.Center
        )
    }
}
