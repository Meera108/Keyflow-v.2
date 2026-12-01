package com.example.domain

import android.os.SystemClock
import com.example.data.model.KeyAction
import com.example.data.model.KeyActionType
import com.example.data.repository.KeyActionCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RecordingStatus(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val keyCount: Int = 0,
    val elapsedMs: Long = 0L,
    val previewText: String = "",
    val actions: List<KeyAction> = emptyList()
)

class MacroRecorder(
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private val recorded = mutableListOf<KeyAction>()
    private var segmentStartTimeMs: Long = 0L
    private var accumulatedElapsedMs: Long = 0L
    private var lastEventTimeMs: Long = 0L
    private var active: Boolean = false
    private var paused: Boolean = false
    private var resumedAfterPause: Boolean = false

    private val _status = MutableStateFlow(RecordingStatus())
    val status: StateFlow<RecordingStatus> = _status.asStateFlow()

    @Synchronized
    fun start() {
        recorded.clear()
        val now = clockMs()
        segmentStartTimeMs = now
        accumulatedElapsedMs = 0L
        lastEventTimeMs = now
        active = true
        paused = false
        resumedAfterPause = false
        publish()
    }

    @Synchronized
    fun pause() {
        if (!active || paused) return
        val now = clockMs()
        accumulatedElapsedMs += (now - segmentStartTimeMs).coerceAtLeast(0L)
        paused = true
        publish()
    }

    @Synchronized
    fun resume() {
        if (!active || !paused) return
        val now = clockMs()
        segmentStartTimeMs = now
        lastEventTimeMs = now
        paused = false
        resumedAfterPause = true
        publish()
    }

    @Synchronized
    fun togglePause() {
        if (!active) return
        if (paused) resume() else pause()
    }

    @Synchronized
    fun recordText(text: String) {
        if (!active || paused || text.isEmpty()) return
        for (ch in text) {
            when (ch) {
                ' ' -> appendAction(KeyActionType.SPACE, " ")
                '\n' -> appendAction(KeyActionType.ENTER, "\n")
                else -> appendAction(KeyActionType.TEXT, ch.toString())
            }
        }
        publish()
    }

    @Synchronized
    fun recordSpace() {
        if (!active || paused) return
        appendAction(KeyActionType.SPACE, " ")
        publish()
    }

    @Synchronized
    fun recordEnter() {
        if (!active || paused) return
        appendAction(KeyActionType.ENTER, "\n")
        publish()
    }

    @Synchronized
    fun recordBackspace() {
        if (!active || paused) return
        appendAction(KeyActionType.BACKSPACE, "")
        publish()
    }

    /**
     * Captures diffs when typing directly into a Compose TextField using any keyboard.
     */
    @Synchronized
    fun recordTextDiff(oldText: String, newText: String) {
        if (!active || paused || oldText == newText) return
        var prefixLen = 0
        val minLen = minOf(oldText.length, newText.length)
        while (prefixLen < minLen && oldText[prefixLen] == newText[prefixLen]) {
            prefixLen++
        }
        var oldSuffix = oldText.length
        var newSuffix = newText.length
        while (oldSuffix > prefixLen && newSuffix > prefixLen &&
            oldText[oldSuffix - 1] == newText[newSuffix - 1]
        ) {
            oldSuffix--
            newSuffix--
        }
        val deletedCount = oldSuffix - prefixLen
        val inserted = newText.substring(prefixLen, newSuffix)
        repeat(deletedCount) {
            appendAction(KeyActionType.BACKSPACE, "")
        }
        for (ch in inserted) {
            when (ch) {
                ' ' -> appendAction(KeyActionType.SPACE, " ")
                '\n' -> appendAction(KeyActionType.ENTER, "\n")
                else -> appendAction(KeyActionType.TEXT, ch.toString())
            }
        }
        publish()
    }

    @Synchronized
    fun stop(): List<KeyAction> {
        active = false
        paused = false
        resumedAfterPause = false
        accumulatedElapsedMs = 0L
        val copy = recorded.toList()
        recorded.clear()
        _status.value = RecordingStatus()
        return copy
    }

    @Synchronized
    fun cancel() {
        active = false
        paused = false
        resumedAfterPause = false
        accumulatedElapsedMs = 0L
        recorded.clear()
        _status.value = RecordingStatus()
    }

    private fun appendAction(type: KeyActionType, value: String) {
        val now = clockMs()
        val delay = when {
            recorded.isEmpty() -> 0L
            resumedAfterPause -> {
                resumedAfterPause = false
                80L
            }
            else -> (now - lastEventTimeMs).coerceAtLeast(0L)
        }
        lastEventTimeMs = now
        recorded.add(KeyAction(type = type, value = value, delayMs = delay))
    }

    private fun publish() {
        val elapsed = when {
            !active -> 0L
            paused -> accumulatedElapsedMs
            else -> accumulatedElapsedMs + (clockMs() - segmentStartTimeMs).coerceAtLeast(0L)
        }
        val snapshot = recorded.toList()
        _status.value = RecordingStatus(
            isRecording = active,
            isPaused = paused,
            keyCount = snapshot.size,
            elapsedMs = elapsed,
            previewText = KeyActionCodec.simulateOutputText(snapshot),
            actions = snapshot
        )
    }
}
