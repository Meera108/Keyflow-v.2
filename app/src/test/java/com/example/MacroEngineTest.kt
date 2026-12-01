package com.example

import com.example.data.model.KeyAction
import com.example.data.model.KeyActionType
import com.example.data.model.SpeedMode
import com.example.data.model.TypingSettings
import com.example.data.repository.KeyActionCodec
import com.example.domain.MacroPlaybackEngine
import com.example.domain.MacroRecorder
import com.example.domain.PlaybackTarget
import com.example.domain.VersionGate
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MacroEngineTest {

    @Test
    fun recorder_captures_keystrokes_and_exact_delays() {
        var now = 1000L
        val recorder = MacroRecorder(clockMs = { now })

        recorder.start()
        now = 1100L
        recorder.recordText("H")
        now = 1250L
        recorder.recordText("i")
        now = 1400L
        recorder.recordSpace()
        now = 1600L
        recorder.recordText("!")
        now = 1750L
        recorder.recordBackspace()
        now = 1900L
        recorder.recordText("?")

        val actions = recorder.stop()
        assertEquals(6, actions.size)
        assertEquals(0L, actions[0].delayMs)
        assertEquals(150L, actions[1].delayMs)
        assertEquals(150L, actions[2].delayMs)
        assertEquals(200L, actions[3].delayMs)
        assertEquals(150L, actions[4].delayMs)
        assertEquals(150L, actions[5].delayMs)

        assertEquals("Hi ?", KeyActionCodec.simulateOutputText(actions))
    }

    @Test
    fun recorder_pause_ignores_keys_and_resume_continues() {
        var now = 1000L
        val recorder = MacroRecorder(clockMs = { now })

        recorder.start()
        now = 1100L
        recorder.recordText("A")
        now = 1200L
        recorder.pause()
        assertTrue(recorder.status.value.isPaused)

        // Typed while paused - must be ignored
        now = 3000L
        recorder.recordText("X")
        recorder.recordSpace()

        // Resume much later - should not insert 3000ms gap
        now = 5000L
        recorder.resume()
        now = 5050L
        recorder.recordText("B")

        val actions = recorder.stop()
        assertEquals(2, actions.size)
        assertEquals("AB", KeyActionCodec.simulateOutputText(actions))
        assertEquals(80L, actions[1].delayMs)
    }

    @Test
    fun codec_round_trips_actions_to_json() {
        val original = listOf(
            KeyAction(KeyActionType.TEXT, "a", 0L),
            KeyAction(KeyActionType.SPACE, " ", 120L),
            KeyAction(KeyActionType.ENTER, "\n", 240L),
            KeyAction(KeyActionType.BACKSPACE, "", 80L)
        )
        val json = KeyActionCodec.encode(original)
        val decoded = KeyActionCodec.decode(json)
        assertEquals(original, decoded)
    }

    @Test
    fun playback_delay_scales_by_speed_multiplier_and_caps_pauses() {
        val settings2x = TypingSettings(
            speedMultiplier = 2.0f,
            speedMode = SpeedMode.RHYTHM,
            maxPauseCapMs = 1000L
        )
        // 5000ms pause capped to 1000ms, then divided by 2.0x = 500ms
        val delay = MacroPlaybackEngine.computeDelayMs(
            rawDelayMs = 5000L,
            isFirstOfLoop = false,
            settings = settings2x,
            customMultiplier = null
        )
        assertEquals(500L, delay)

        // First key has zero delay
        assertEquals(
            0L,
            MacroPlaybackEngine.computeDelayMs(
                rawDelayMs = 500L,
                isFirstOfLoop = true,
                settings = settings2x,
                customMultiplier = null
            )
        )

        // Instant burst mode
        val instant = settings2x.copy(speedMode = SpeedMode.INSTANT)
        assertEquals(
            2L,
            MacroPlaybackEngine.computeDelayMs(
                rawDelayMs = 500L,
                isFirstOfLoop = false,
                settings = instant,
                customMultiplier = null
            )
        )
    }

    @Test
    fun playback_engine_types_sequence_and_repeats() = runTest {
        val recordedDelays = mutableListOf<Long>()
        val engine = MacroPlaybackEngine(
            delayFn = { ms -> recordedDelays.add(ms) },
            dispatchOnMain = false,
            playbackDispatcher = StandardTestDispatcher(testScheduler)
        )
        val output = StringBuilder()
        val target = object : PlaybackTarget {
            override fun commitText(text: String) {
                output.append(text)
            }

            override fun backspace() {
                if (output.isNotEmpty()) output.deleteCharAt(output.length - 1)
            }

            override fun enter() {
                output.append('\n')
            }
        }

        val actions = listOf(
            KeyAction(KeyActionType.TEXT, "O", 0L),
            KeyAction(KeyActionType.TEXT, "K", 100L)
        )
        val settings = TypingSettings(speedMultiplier = 2.0f, speedMode = SpeedMode.RHYTHM)

        engine.startPlayback(
            scope = this,
            macroId = 1L,
            macroTitle = "Test",
            actions = actions,
            customSpeedMultiplier = null,
            repeatCount = 2,
            settingsProvider = { settings },
            target = target
        )

        testScheduler.advanceUntilIdle()
        assertEquals("OKOK", output.toString())
        assertTrue(recordedDelays.contains(50L))
    }

    @Test
    fun extract_current_word_tracks_live_words() {
        assertEquals("", MacroPlaybackEngine.extractCurrentWord(""))
        assertEquals("Hello", MacroPlaybackEngine.extractCurrentWord("Hello"))
        assertEquals("Hello", MacroPlaybackEngine.extractCurrentWord("Hello "))
        assertEquals("wor", MacroPlaybackEngine.extractCurrentWord("Hello wor"))
        assertEquals("world", MacroPlaybackEngine.extractCurrentWord("Hello\nworld"))
    }

    @Test
    fun playback_app_switch_pause_and_resume_preserves_state() = runTest {
        val engine = MacroPlaybackEngine(
            delayFn = { ms -> kotlinx.coroutines.delay(ms) },
            dispatchOnMain = false,
            playbackDispatcher = StandardTestDispatcher(testScheduler)
        )
        val output = StringBuilder()
        val target = object : PlaybackTarget {
            override fun commitText(text: String) { output.append(text) }
            override fun backspace() {}
            override fun enter() {}
        }
        val actions = listOf(
            KeyAction(KeyActionType.TEXT, "A", 0L),
            KeyAction(KeyActionType.TEXT, "B", 100L),
            KeyAction(KeyActionType.TEXT, "C", 100L)
        )
        val settings = TypingSettings(speedMultiplier = 1.0f, speedMode = SpeedMode.RHYTHM)

        engine.startPlayback(
            scope = this,
            macroId = 1L,
            macroTitle = "BgTest",
            actions = actions,
            customSpeedMultiplier = null,
            repeatCount = 1,
            settingsProvider = { settings },
            target = target
        )

        testScheduler.advanceTimeBy(10L)
        engine.pauseForAppSwitch()
        testScheduler.advanceTimeBy(200L)
        assertTrue(engine.state.value.isPaused)
        assertTrue(engine.state.value.isWaitingForTargetApp)
        assertEquals("A", output.toString())

        engine.resumeFromAppSwitch()
        testScheduler.advanceUntilIdle()
        assertEquals("ABC", output.toString())
    }

    @Test
    fun playback_infinite_loop_repeats_until_stopped() = runTest {
        val engine = MacroPlaybackEngine(
            delayFn = { ms -> kotlinx.coroutines.delay(ms) },
            dispatchOnMain = false,
            playbackDispatcher = StandardTestDispatcher(testScheduler)
        )
        val output = StringBuilder()
        val target = object : PlaybackTarget {
            override fun commitText(text: String) { output.append(text) }
            override fun backspace() {}
            override fun enter() {}
        }
        val actions = listOf(KeyAction(KeyActionType.TEXT, "X", 0L))
        val settings = TypingSettings(speedMultiplier = 1.0f, speedMode = SpeedMode.INSTANT)

        engine.startPlayback(
            scope = this,
            macroId = 2L,
            macroTitle = "LoopTest",
            actions = actions,
            customSpeedMultiplier = null,
            repeatCount = 1,
            settingsProvider = { settings },
            target = target,
            infiniteLoop = true
        )

        testScheduler.advanceTimeBy(700L)
        assertTrue(output.length >= 2)
        assertTrue(engine.state.value.isInfinite)
        engine.stop()
        assertTrue(!engine.state.value.isPlaying)
    }

    @Test
    fun playback_survives_target_exceptions_without_crashing() = runTest {
        val engine = MacroPlaybackEngine(
            delayFn = { ms -> kotlinx.coroutines.delay(ms) },
            dispatchOnMain = false,
            playbackDispatcher = StandardTestDispatcher(testScheduler)
        )
        val output = StringBuilder()
        var attempts = 0
        val flakyTarget = object : PlaybackTarget {
            override fun commitText(text: String) {
                attempts++
                if (attempts == 1) {
                    throw IllegalStateException("Detached input connection")
                }
                output.append(text)
            }

            override fun backspace() {}
            override fun enter() {}
        }

        val actions = listOf(
            KeyAction(KeyActionType.TEXT, "A", 0L),
            KeyAction(KeyActionType.TEXT, "B", 10L)
        )
        engine.startPlayback(
            scope = this,
            macroId = 99L,
            macroTitle = "Resilient",
            actions = actions,
            customSpeedMultiplier = null,
            repeatCount = 1,
            settingsProvider = { TypingSettings(speedMode = SpeedMode.INSTANT) },
            target = flakyTarget
        )

        testScheduler.advanceUntilIdle()
        assertEquals("B", output.toString())
    }

    @Test
    fun version_gate_bans_old_versions_and_allows_version_1_2() {
        assertTrue(VersionGate.isVersionBanned(1, "1.0"))
        assertTrue(VersionGate.isVersionBanned(1, "1.1"))
        assertTrue(VersionGate.isVersionBanned(2, "1.1"))
        assertFalse(VersionGate.isVersionBanned(2, "1.2"))
        assertFalse(VersionGate.isVersionBanned(3, "1.3"))
        assertEquals("1.2", VersionGate.CURRENT_VERSION_NAME)
        assertEquals(2, VersionGate.CURRENT_VERSION_CODE)
    }
}
