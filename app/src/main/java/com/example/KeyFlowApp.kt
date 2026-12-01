package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import com.example.data.local.KeyFlowDatabase
import com.example.data.model.MacroItem
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.MacroRepository
import com.example.domain.MacroPlaybackEngine
import com.example.domain.MacroRecorder
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

class AppContainer(context: Context) {
    private val crashShield = CoroutineExceptionHandler { _, _ -> }
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + crashShield)

    private val database: KeyFlowDatabase by lazy {
        KeyFlowDatabase.getInstance(context)
    }
    val macroRepository: MacroRepository by lazy {
        MacroRepository(database.macroDao())
    }
    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(context)
    }
    val remoteControlRepository: com.example.data.remote.RemoteControlRepository by lazy {
        com.example.data.remote.RemoteControlRepository(context)
    }
    val imeRecorder: MacroRecorder by lazy {
        MacroRecorder()
    }
    val imePlaybackEngine: MacroPlaybackEngine by lazy {
        MacroPlaybackEngine()
    }
    val studioPlaybackEngine: MacroPlaybackEngine by lazy {
        MacroPlaybackEngine()
    }

    val isFloatingBarRunning = MutableStateFlow(false)
    val isImeWindowVisible = MutableStateFlow(false)
    val playMacroRequests = MutableSharedFlow<MacroItem>(extraBufferCapacity = 4)

    fun requestPlayMacro(macro: MacroItem) {
        playMacroRequests.tryEmit(macro)
    }
}

class KeyFlowApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            // Swallow non-fatal background thread exceptions so the keyboard never crashes unexpectedly.
            if (thread !== Looper.getMainLooper().thread) {
                return@setDefaultUncaughtExceptionHandler
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }
}
