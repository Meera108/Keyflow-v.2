package com.example.data.model

enum class KeyActionType {
    TEXT,
    BACKSPACE,
    ENTER,
    SPACE
}

data class KeyAction(
    val type: KeyActionType,
    val value: String = "",
    val delayMs: Long = 0L
) {
    fun displayLabel(): String = when (type) {
        KeyActionType.TEXT -> value
        KeyActionType.BACKSPACE -> "⌫"
        KeyActionType.ENTER -> "↵"
        KeyActionType.SPACE -> "␣"
    }
}

enum class SpeedMode(val label: String, val subtitle: String) {
    RHYTHM("Original Rhythm", "Keeps your natural pauses scaled by speed"),
    FIXED_CPS("Steady Pace", "Constant characters per second"),
    INSTANT("Instant Burst", "Zero-delay ultra-fast typing")
}

data class TypingSettings(
    val speedMultiplier: Float = 1.0f,
    val speedMode: SpeedMode = SpeedMode.RHYTHM,
    val fixedCps: Int = 18,
    val humanizeJitter: Boolean = false,
    val defaultRepeatCount: Int = 1,
    val startDelaySeconds: Int = 0,
    val maxPauseCapMs: Long = 1500L,
    val hapticFeedback: Boolean = true,
    val vibrationStrengthMs: Int = 20,
    val capitalizeEveryWord: Boolean = false,
    val doneSendsMessage: Boolean = true,
    val wordSuggestionsEnabled: Boolean = true,
    val backgroundPlaybackEnabled: Boolean = true,
    val quietBackgroundMode: Boolean = false,
    val continuousLoop: Boolean = false,
    val customThemeImagePath: String? = null,
    val customThemeDimAlpha: Float = 0.40f,
    val customThemeKeyOpacity: Float = 0.65f,
    val isKeyboardDetached: Boolean = false,
    val detachedOffsetYFraction: Float = 0.22f
)

data class MacroItem(
    val id: Long = 0L,
    val title: String,
    val actions: List<KeyAction>,
    val previewText: String,
    val totalDurationMs: Long,
    val customSpeedMultiplier: Float? = null,
    val repeatCount: Int = 1,
    val isPinned: Boolean = false,
    val usageCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val keyCount: Int get() = actions.size

    fun effectiveMultiplier(globalSettings: TypingSettings): Float {
        return customSpeedMultiplier ?: globalSettings.speedMultiplier
    }

    fun estimatedDurationMs(settings: TypingSettings): Long {
        if (actions.isEmpty()) return 0L
        val singleRunMs = when (settings.speedMode) {
            SpeedMode.INSTANT -> (actions.size * 2L)
            SpeedMode.FIXED_CPS -> {
                val perCharMs = (1000.0 / settings.fixedCps.coerceAtLeast(1)).toLong()
                actions.size * perCharMs
            }
            SpeedMode.RHYTHM -> {
                val mult = effectiveMultiplier(settings).coerceAtLeast(0.1f)
                actions.sumOf { action ->
                    val capped = if (settings.maxPauseCapMs > 0L) {
                        action.delayMs.coerceAtMost(settings.maxPauseCapMs)
                    } else {
                        action.delayMs
                    }
                    (capped / mult).toLong()
                }
            }
        }
        return singleRunMs * repeatCount.coerceAtLeast(1)
    }
}
