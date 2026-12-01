package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.SpeedMode
import com.example.data.model.TypingSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.typingSettingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "keyflow_typing_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SPEED_MULTIPLIER = floatPreferencesKey("speed_multiplier")
        val SPEED_MODE = stringPreferencesKey("speed_mode")
        val FIXED_CPS = intPreferencesKey("fixed_cps")
        val HUMANIZE_JITTER = booleanPreferencesKey("humanize_jitter")
        val DEFAULT_REPEAT = intPreferencesKey("default_repeat_count")
        val START_DELAY_SECONDS = intPreferencesKey("start_delay_seconds")
        val MAX_PAUSE_CAP_MS = longPreferencesKey("max_pause_cap_ms")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val VIBRATION_STRENGTH_MS = intPreferencesKey("vibration_strength_ms")
        val CAPITALIZE_EVERY_WORD = booleanPreferencesKey("capitalize_every_word")
        val DONE_SENDS_MESSAGE = booleanPreferencesKey("done_sends_message")
        val WORD_SUGGESTIONS_ENABLED = booleanPreferencesKey("word_suggestions_enabled")
        val BACKGROUND_PLAYBACK_ENABLED = booleanPreferencesKey("background_playback_enabled")
        val QUIET_BACKGROUND_MODE = booleanPreferencesKey("quiet_background_mode")
        val CONTINUOUS_LOOP = booleanPreferencesKey("continuous_loop")
        val CUSTOM_THEME_IMAGE_PATH = stringPreferencesKey("custom_theme_image_path")
        val CUSTOM_THEME_DIM_ALPHA = floatPreferencesKey("custom_theme_dim_alpha")
        val CUSTOM_THEME_KEY_OPACITY = floatPreferencesKey("custom_theme_key_opacity")
        val IS_KEYBOARD_DETACHED = booleanPreferencesKey("is_keyboard_detached")
        val DETACHED_OFFSET_Y_FRACTION = floatPreferencesKey("detached_offset_y_fraction")
    }

    private val syncPrefs by lazy {
        context.applicationContext.getSharedPreferences("keyflow_detach_sync", Context.MODE_PRIVATE)
    }

    fun getCachedDetachedState(): Pair<Boolean, Float> {
        val detached = syncPrefs.getBoolean("is_detached", false)
        val fraction = syncPrefs.getFloat("offset_y_fraction", 0.22f).coerceIn(0f, 1f)
        return detached to fraction
    }

    val settingsFlow: Flow<TypingSettings> = context.typingSettingsStore.data.map { prefs ->
        val modeName = prefs[Keys.SPEED_MODE] ?: SpeedMode.RHYTHM.name
        val mode = runCatching { SpeedMode.valueOf(modeName) }.getOrDefault(SpeedMode.RHYTHM)
        TypingSettings(
            speedMultiplier = (prefs[Keys.SPEED_MULTIPLIER] ?: 1.0f).coerceIn(0.25f, 10.0f),
            speedMode = mode,
            fixedCps = (prefs[Keys.FIXED_CPS] ?: 18).coerceIn(2, 100),
            humanizeJitter = prefs[Keys.HUMANIZE_JITTER] ?: false,
            defaultRepeatCount = (prefs[Keys.DEFAULT_REPEAT] ?: 1).coerceIn(1, 20),
            startDelaySeconds = (prefs[Keys.START_DELAY_SECONDS] ?: 0).coerceIn(0, 5),
            maxPauseCapMs = prefs[Keys.MAX_PAUSE_CAP_MS] ?: 1500L,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            vibrationStrengthMs = (prefs[Keys.VIBRATION_STRENGTH_MS] ?: 20).coerceIn(0, 60),
            capitalizeEveryWord = prefs[Keys.CAPITALIZE_EVERY_WORD] ?: false,
            doneSendsMessage = prefs[Keys.DONE_SENDS_MESSAGE] ?: true,
            wordSuggestionsEnabled = prefs[Keys.WORD_SUGGESTIONS_ENABLED] ?: true,
            backgroundPlaybackEnabled = prefs[Keys.BACKGROUND_PLAYBACK_ENABLED] ?: true,
            quietBackgroundMode = prefs[Keys.QUIET_BACKGROUND_MODE] ?: false,
            continuousLoop = prefs[Keys.CONTINUOUS_LOOP] ?: false,
            customThemeImagePath = prefs[Keys.CUSTOM_THEME_IMAGE_PATH]?.takeIf { it.isNotBlank() },
            customThemeDimAlpha = (prefs[Keys.CUSTOM_THEME_DIM_ALPHA] ?: 0.40f).coerceIn(0.10f, 0.85f),
            customThemeKeyOpacity = (prefs[Keys.CUSTOM_THEME_KEY_OPACITY] ?: 0.65f).coerceIn(0.25f, 0.95f),
            isKeyboardDetached = prefs[Keys.IS_KEYBOARD_DETACHED] ?: false,
            detachedOffsetYFraction = (prefs[Keys.DETACHED_OFFSET_Y_FRACTION] ?: 0.22f).coerceIn(0f, 1f)
        )
    }

    suspend fun updateSpeedMultiplier(multiplier: Float) {
        context.typingSettingsStore.edit {
            it[Keys.SPEED_MULTIPLIER] = multiplier.coerceIn(0.25f, 10.0f)
        }
    }

    suspend fun updateSpeedMode(mode: SpeedMode) {
        context.typingSettingsStore.edit { it[Keys.SPEED_MODE] = mode.name }
    }

    suspend fun updateFixedCps(cps: Int) {
        context.typingSettingsStore.edit { it[Keys.FIXED_CPS] = cps.coerceIn(2, 100) }
    }

    suspend fun updateHumanizeJitter(enabled: Boolean) {
        context.typingSettingsStore.edit { it[Keys.HUMANIZE_JITTER] = enabled }
    }

    suspend fun updateDefaultRepeat(repeat: Int) {
        context.typingSettingsStore.edit { it[Keys.DEFAULT_REPEAT] = repeat.coerceIn(1, 20) }
    }

    suspend fun updateStartDelay(seconds: Int) {
        context.typingSettingsStore.edit { it[Keys.START_DELAY_SECONDS] = seconds.coerceIn(0, 5) }
    }

    suspend fun updateMaxPauseCap(capMs: Long) {
        context.typingSettingsStore.edit { it[Keys.MAX_PAUSE_CAP_MS] = capMs }
    }

    suspend fun updateHapticFeedback(enabled: Boolean) {
        context.typingSettingsStore.edit {
            it[Keys.HAPTIC_FEEDBACK] = enabled
            if (enabled && (it[Keys.VIBRATION_STRENGTH_MS] ?: 20) <= 0) {
                it[Keys.VIBRATION_STRENGTH_MS] = 20
            }
        }
    }

    suspend fun updateVibrationStrengthMs(strengthMs: Int) {
        val clamped = strengthMs.coerceIn(0, 60)
        context.typingSettingsStore.edit {
            it[Keys.VIBRATION_STRENGTH_MS] = clamped
            it[Keys.HAPTIC_FEEDBACK] = clamped > 0
        }
    }

    suspend fun updateCapitalizeEveryWord(enabled: Boolean) {
        context.typingSettingsStore.edit { it[Keys.CAPITALIZE_EVERY_WORD] = enabled }
    }

    suspend fun updateDoneSendsMessage(enabled: Boolean) {
        context.typingSettingsStore.edit { it[Keys.DONE_SENDS_MESSAGE] = enabled }
    }

    suspend fun updateWordSuggestionsEnabled(enabled: Boolean) {
        context.typingSettingsStore.edit { it[Keys.WORD_SUGGESTIONS_ENABLED] = enabled }
    }

    suspend fun updateBackgroundPlaybackEnabled(enabled: Boolean) {
        context.typingSettingsStore.edit { it[Keys.BACKGROUND_PLAYBACK_ENABLED] = enabled }
    }

    suspend fun updateQuietBackgroundMode(enabled: Boolean) {
        context.typingSettingsStore.edit { it[Keys.QUIET_BACKGROUND_MODE] = enabled }
    }

    suspend fun updateContinuousLoop(enabled: Boolean) {
        context.typingSettingsStore.edit { it[Keys.CONTINUOUS_LOOP] = enabled }
    }

    suspend fun updateCustomThemeImagePath(path: String?) {
        context.typingSettingsStore.edit {
            if (path.isNullOrBlank()) {
                it.remove(Keys.CUSTOM_THEME_IMAGE_PATH)
            } else {
                it[Keys.CUSTOM_THEME_IMAGE_PATH] = path
            }
        }
    }

    suspend fun updateCustomThemeDimAlpha(alpha: Float) {
        context.typingSettingsStore.edit {
            it[Keys.CUSTOM_THEME_DIM_ALPHA] = alpha.coerceIn(0.10f, 0.85f)
        }
    }

    suspend fun updateCustomThemeKeyOpacity(opacity: Float) {
        context.typingSettingsStore.edit {
            it[Keys.CUSTOM_THEME_KEY_OPACITY] = opacity.coerceIn(0.25f, 0.95f)
        }
    }

    suspend fun updateKeyboardDetached(detached: Boolean) {
        syncPrefs.edit().putBoolean("is_detached", detached).apply()
        context.typingSettingsStore.edit {
            it[Keys.IS_KEYBOARD_DETACHED] = detached
        }
    }

    suspend fun updateDetachedOffsetYFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        syncPrefs.edit().putFloat("offset_y_fraction", clamped).apply()
        context.typingSettingsStore.edit {
            it[Keys.DETACHED_OFFSET_Y_FRACTION] = clamped
        }
    }

    suspend fun cycleQuickSpeed(current: TypingSettings): TypingSettings {
        val next = when {
            current.speedMode == SpeedMode.INSTANT -> {
                updateSpeedMode(SpeedMode.RHYTHM)
                updateSpeedMultiplier(0.5f)
                current.copy(speedMode = SpeedMode.RHYTHM, speedMultiplier = 0.5f)
            }
            current.speedMultiplier < 0.9f -> {
                updateSpeedMultiplier(1.0f)
                current.copy(speedMultiplier = 1.0f)
            }
            current.speedMultiplier < 1.4f -> {
                updateSpeedMultiplier(1.5f)
                current.copy(speedMultiplier = 1.5f)
            }
            current.speedMultiplier < 1.9f -> {
                updateSpeedMultiplier(2.0f)
                current.copy(speedMultiplier = 2.0f)
            }
            current.speedMultiplier < 2.9f -> {
                updateSpeedMultiplier(3.0f)
                current.copy(speedMultiplier = 3.0f)
            }
            current.speedMultiplier < 4.9f -> {
                updateSpeedMultiplier(5.0f)
                current.copy(speedMultiplier = 5.0f)
            }
            else -> {
                updateSpeedMode(SpeedMode.INSTANT)
                current.copy(speedMode = SpeedMode.INSTANT)
            }
        }
        return next
    }
}
