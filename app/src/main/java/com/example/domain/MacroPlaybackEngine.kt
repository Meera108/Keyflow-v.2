package com.example.domain

import com.example.data.model.KeyAction
import com.example.data.model.KeyActionType
import com.example.data.model.SpeedMode
import com.example.data.model.TypingSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

interface PlaybackTarget {
    fun commitText(text: String)
    fun backspace()
    fun enter()
}

data class PlaybackState(
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val isWaitingForTargetApp: Boolean = false,
    val countdownSeconds: Int = 0,
    val macroId: Long = 0L,
    val macroTitle: String = "",
    val currentStep: Int = 0,
    val totalSteps: Int = 0,
    val currentLoop: Int = 1,
    val totalLoops: Int = 1,
    val activeKeyLabel: String = "",
    val typedSoFar: String = "",
    val currentWord: String = ""
) {
    val isInfinite: Boolean get() = totalLoops == 0

    val progress: Float
        get() = if (totalSteps <= 0) 0f else (currentStep.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
}

class MacroPlaybackEngine(
    private val delayFn: suspend (Long) -> Unit = { ms -> if (ms > 0L) delay(ms) },
    private val dispatchOnMain: Boolean = true,
    private val playbackDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var job: Job? = null
    @Volatile
    private var paused: Boolean = false
    @Volatile
    private var autoPausedForAppSwitch: Boolean = false

    fun startPlayback(
        scope: CoroutineScope,
        macroId: Long,
        macroTitle: String,
        actions: List<KeyAction>,
        customSpeedMultiplier: Float?,
        repeatCount: Int,
        settingsProvider: () -> TypingSettings,
        target: PlaybackTarget,
        infiniteLoop: Boolean = false,
        onCompleted: (() -> Unit)? = null
    ) {
        stop()
        if (actions.isEmpty()) return

        paused = false
        autoPausedForAppSwitch = false
        val loops = if (infiniteLoop) 0 else repeatCount.coerceIn(1, 50)
        val totalAllSteps = if (infiniteLoop) actions.size else actions.size * loops

        job = scope.launch(playbackDispatcher) {
            try {
                val initialSettings = settingsProvider()
                val startDelay = initialSettings.startDelaySeconds
                for (sec in startDelay downTo 1) {
                    if (!isActive) return@launch
                    _state.value = PlaybackState(
                        isPlaying = true,
                        isPaused = false,
                        isWaitingForTargetApp = false,
                        countdownSeconds = sec,
                        macroId = macroId,
                        macroTitle = macroTitle,
                        currentStep = 0,
                        totalSteps = totalAllSteps,
                        currentLoop = 1,
                        totalLoops = loops
                    )
                    delayFn(1000L)
                }

                var completedSteps = 0
                val liveBuffer = StringBuilder()
                var loopIndex = 1

                while (isActive && (infiniteLoop || loopIndex <= loops)) {
                    if (loopIndex > 1) {
                        liveBuffer.clear()
                        if (infiniteLoop) {
                            completedSteps = 0
                        }
                    }
                    for (actionIndex in actions.indices) {
                        if (!isActive) return@launch

                        while (paused && isActive) {
                            _state.value = _state.value.copy(
                                isPaused = true,
                                isWaitingForTargetApp = autoPausedForAppSwitch
                            )
                            delayFn(60L)
                        }
                        if (!isActive) return@launch

                        val action = actions[actionIndex]
                        val settings = settingsProvider()
                        val stepDelay = computeDelayMs(
                            rawDelayMs = action.delayMs,
                            isFirstOfLoop = (loopIndex == 1 && actionIndex == 0),
                            settings = settings,
                            customMultiplier = customSpeedMultiplier
                        )

                        if (stepDelay > 0L) {
                            delayFn(stepDelay)
                        }

                        while (paused && isActive) {
                            _state.value = _state.value.copy(
                                isPaused = true,
                                isWaitingForTargetApp = autoPausedForAppSwitch
                            )
                            delayFn(60L)
                        }
                        if (!isActive) return@launch

                        if (dispatchOnMain) {
                            withContext(Dispatchers.Main) {
                                dispatchAction(target, action)
                            }
                        } else {
                            dispatchAction(target, action)
                        }

                        val keyTag = updateBufferAndKeyTag(liveBuffer, action)
                        val typed = liveBuffer.toString()
                        val word = extractCurrentWord(typed)

                        completedSteps++
                        _state.value = PlaybackState(
                            isPlaying = true,
                            isPaused = false,
                            isWaitingForTargetApp = false,
                            countdownSeconds = 0,
                            macroId = macroId,
                            macroTitle = macroTitle,
                            currentStep = completedSteps,
                            totalSteps = totalAllSteps,
                            currentLoop = loopIndex,
                            totalLoops = loops,
                            activeKeyLabel = keyTag,
                            typedSoFar = typed,
                            currentWord = word
                        )
                    }

                    if (infiniteLoop || loopIndex < loops) {
                        delayFn(260L)
                    }
                    loopIndex++
                }
                onCompleted?.invoke()
            } finally {
                paused = false
                autoPausedForAppSwitch = false
                _state.value = PlaybackState()
            }
        }
    }

    fun togglePause() {
        if (!_state.value.isPlaying) return
        autoPausedForAppSwitch = false
        paused = !paused
        _state.value = _state.value.copy(
            isPaused = paused,
            isWaitingForTargetApp = false
        )
    }

    fun pauseForAppSwitch() {
        if (!_state.value.isPlaying || paused) return
        autoPausedForAppSwitch = true
        paused = true
        _state.value = _state.value.copy(
            isPaused = true,
            isWaitingForTargetApp = true
        )
    }

    fun resumeFromAppSwitch() {
        if (!_state.value.isPlaying || !autoPausedForAppSwitch) return
        autoPausedForAppSwitch = false
        paused = false
        _state.value = _state.value.copy(
            isPaused = false,
            isWaitingForTargetApp = false
        )
    }

    fun stop() {
        paused = false
        autoPausedForAppSwitch = false
        job?.cancel()
        job = null
        _state.value = PlaybackState()
    }

    private fun dispatchAction(target: PlaybackTarget, action: KeyAction) {
        try {
            when (action.type) {
                KeyActionType.TEXT -> target.commitText(action.value)
                KeyActionType.SPACE -> target.commitText(" ")
                KeyActionType.ENTER -> target.enter()
                KeyActionType.BACKSPACE -> target.backspace()
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Keep keyboard & playback resilient if target app editor temporarily detaches
        }
    }

    private fun updateBufferAndKeyTag(buffer: StringBuilder, action: KeyAction): String {
        return when (action.type) {
            KeyActionType.TEXT -> {
                buffer.append(action.value)
                action.value
            }
            KeyActionType.SPACE -> {
                buffer.append(' ')
                "SPACE"
            }
            KeyActionType.ENTER -> {
                buffer.append('\n')
                "ENTER"
            }
            KeyActionType.BACKSPACE -> {
                if (buffer.isNotEmpty()) buffer.deleteCharAt(buffer.length - 1)
                "BACKSPACE"
            }
        }
    }

    companion object {
        fun extractCurrentWord(text: String): String {
            if (text.isEmpty()) return ""
            val trimmedEnd = text.trimEnd()
            if (trimmedEnd.isEmpty()) return "␣"
            val lastWs = trimmedEnd.lastIndexOfAny(charArrayOf(' ', '\n', '\t'))
            return if (lastWs == -1) trimmedEnd else trimmedEnd.substring(lastWs + 1)
        }

        fun computeDelayMs(
            rawDelayMs: Long,
            isFirstOfLoop: Boolean,
            settings: TypingSettings,
            customMultiplier: Float?,
            random: Random = Random.Default
        ): Long {
            if (isFirstOfLoop) return 0L
            val baseDelay = when (settings.speedMode) {
                SpeedMode.INSTANT -> 2L
                SpeedMode.FIXED_CPS -> {
                    val cps = settings.fixedCps.coerceIn(2, 100)
                    (1000.0 / cps).toLong().coerceAtLeast(5L)
                }
                SpeedMode.RHYTHM -> {
                    val capped = if (settings.maxPauseCapMs > 0L) {
                        rawDelayMs.coerceAtMost(settings.maxPauseCapMs)
                    } else {
                        rawDelayMs
                    }
                    val mult = (customMultiplier ?: settings.speedMultiplier).coerceIn(0.25f, 10.0f)
                    (capped / mult).toLong()
                }
            }

            if (settings.humanizeJitter && settings.speedMode != SpeedMode.INSTANT && baseDelay > 12L) {
                val factor = 0.85 + random.nextDouble() * 0.30
                return (baseDelay * factor).toLong().coerceAtLeast(4L)
            }
            return baseDelay.coerceAtLeast(0L)
        }
    }
}
