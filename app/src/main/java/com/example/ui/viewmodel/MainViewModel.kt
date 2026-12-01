package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.KeyFlowApp
import com.example.data.model.MacroItem
import com.example.data.model.SpeedMode
import com.example.data.model.TypingSettings
import com.example.data.repository.KeyActionCodec
import com.example.data.repository.MacroRepository
import com.example.data.remote.GitHubReleaseClient
import com.example.data.remote.GitHubReleaseInfo
import com.example.data.remote.RemoteControlConfig
import com.example.data.remote.UpdateProgressState
import com.example.domain.MacroPlaybackEngine
import com.example.domain.MacroRecorder
import com.example.domain.PlaybackState
import com.example.domain.PlaybackTarget
import com.example.domain.RecordingStatus
import com.example.domain.VersionGate
import com.example.ime.BackgroundPlaybackService
import com.example.ime.ImeSetupStatus
import com.example.ime.ImeUtils
import com.example.ime.KeyboardThemeStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as KeyFlowApp).container
    private val macroRepository = container.macroRepository
    private val settingsRepository = container.settingsRepository
    private val remoteControlRepository = container.remoteControlRepository

    private val studioRecorder = container.imeRecorder
    private val studioPlaybackEngine = container.studioPlaybackEngine

    val macros: StateFlow<List<MacroItem>> = macroRepository.macros.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val settings: StateFlow<TypingSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TypingSettings()
    )

    val studioRecording: StateFlow<RecordingStatus> = studioRecorder.status
    val studioPlayback: StateFlow<PlaybackState> = studioPlaybackEngine.state
    val isFloatingBarRunning: StateFlow<Boolean> = container.isFloatingBarRunning

    private val _imeStatus = MutableStateFlow(ImeUtils.getSetupStatus(application))
    val imeStatus: StateFlow<ImeSetupStatus> = _imeStatus.asStateFlow()

    private val _hasOverlayPermission = MutableStateFlow(ImeUtils.canDrawOverlays(application))
    val hasOverlayPermission: StateFlow<Boolean> = _hasOverlayPermission.asStateFlow()

    private var pendingStartFloatingBar = false

    private val _testPadText = MutableStateFlow("")
    val testPadText: StateFlow<String> = _testPadText.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _localPanelConfig = MutableStateFlow<RemoteControlConfig?>(
        VersionGate.loadLocalPanelOverride(application)
    )
    private val _hasLocalPanelOverride = MutableStateFlow(_localPanelConfig.value != null)
    val hasLocalPanelOverride: StateFlow<Boolean> = _hasLocalPanelOverride.asStateFlow()

    private val _githubReleaseUrl = MutableStateFlow(VersionGate.loadGitHubReleaseUrl(application))
    val githubReleaseUrl: StateFlow<String> = _githubReleaseUrl.asStateFlow()

    private val _githubReleaseInfo = MutableStateFlow(VersionGate.loadCachedGitHubRelease(application))
    val githubReleaseInfo: StateFlow<GitHubReleaseInfo?> = _githubReleaseInfo.asStateFlow()

    private val _updateProgressState = MutableStateFlow<UpdateProgressState>(UpdateProgressState.Idle)
    val updateProgressState: StateFlow<UpdateProgressState> = _updateProgressState.asStateFlow()

    val remoteConfig: StateFlow<RemoteControlConfig> = combine(
        remoteControlRepository.observeRemoteConfig(),
        _localPanelConfig,
        _githubReleaseUrl
    ) { firestoreCfg, localCfg, localGhUrl ->
        val base = if (localCfg != null) {
            VersionGate.mergeStricter(localCfg, firestoreCfg)
        } else {
            firestoreCfg
        }
        val effective = if (base.githubReleaseUrl.isBlank() && localGhUrl.isNotBlank()) {
            base.copy(githubReleaseUrl = localGhUrl)
        } else {
            base
        }
        VersionGate.saveCachedRemoteConfig(application, effective)
        effective
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = VersionGate.loadLocalPanelOverride(application)
            ?: VersionGate.loadCachedRemoteConfig(application)
    )

    private val _isRemoteSaving = MutableStateFlow(false)
    val isRemoteSaving: StateFlow<Boolean> = _isRemoteSaving.asStateFlow()

    private val _remoteStatusMessage = MutableStateFlow<String?>(null)
    val remoteStatusMessage: StateFlow<String?> = _remoteStatusMessage.asStateFlow()

    private val _selectedMacroForDetail = MutableStateFlow<MacroItem?>(null)
    val selectedMacroForDetail: StateFlow<MacroItem?> = _selectedMacroForDetail.asStateFlow()

    private var suppressNextDiff = false

    init {
        refreshRemoteConfig()
        viewModelScope.launch {
            remoteConfig.collect { cfg ->
                if (!cfg.allowFloatingBar && container.isFloatingBarRunning.value) {
                    ImeUtils.stopFloatingBar(application)
                }
                if (cfg.githubReleaseUrl.isNotBlank() && cfg.githubReleaseUrl != _githubReleaseUrl.value) {
                    _githubReleaseUrl.value = cfg.githubReleaseUrl
                    VersionGate.saveGitHubReleaseUrl(application, cfg.githubReleaseUrl)
                }
            }
        }
        viewModelScope.launch {
            macroRepository.macros.collect { list ->
                list.forEach { macro ->
                    com.example.domain.WordSuggestionEngine.learnFromText(macro.previewText)
                }
            }
        }
        viewModelScope.launch {
            container.playMacroRequests.collect { macro ->
                if (!container.isImeWindowVisible.value) {
                    playMacroInTestPad(macro, clearFirst = true)
                }
            }
        }
    }

    fun refreshRemoteConfig() {
        viewModelScope.launch {
            try {
                val (cfg, releaseInfo) = remoteControlRepository.fetchRemoteAndGitHubRelease()
                if (cfg.githubReleaseUrl.isNotBlank()) {
                    _githubReleaseUrl.value = cfg.githubReleaseUrl
                }
                if (releaseInfo != null) {
                    _githubReleaseInfo.value = releaseInfo
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    fun syncGitHubReleaseUrl(url: String) {
        val trimmed = url.trim().take(300)
        _githubReleaseUrl.value = trimmed
        _remoteStatusMessage.value = null
        val app = getApplication<Application>()
        _localPanelConfig.value?.let { local ->
            val updated = local.copy(githubReleaseUrl = trimmed)
            VersionGate.saveLocalPanelOverride(app, updated)
            _localPanelConfig.value = updated
        }

        viewModelScope.launch {
            _isRemoteSaving.value = true
            try {
                val result = remoteControlRepository.syncGitHubReleaseUrlNow(trimmed)
                result.fold(
                    onSuccess = { info ->
                        _githubReleaseInfo.value = info
                        _remoteStatusMessage.value = if (info == null) {
                            "GitHub Release link cleared"
                        } else {
                            "GitHub Release Found: ${info.tagName} (${info.sizeMbText})"
                        }
                    },
                    onFailure = { err ->
                        _remoteStatusMessage.value =
                            "Release fetch failed: ${err.localizedMessage ?: "Invalid GitHub Release URL"}"
                    }
                )
            } finally {
                _isRemoteSaving.value = false
            }
        }
    }

    fun startGitHubUpdate(onOpenReleaseUrl: (String) -> Unit) {
        if (_updateProgressState.value is UpdateProgressState.Preparing) return
        val configuredUrl = remoteConfig.value.githubReleaseUrl
            .ifBlank { _githubReleaseUrl.value }
            .trim()
        val cached = _githubReleaseInfo.value

        viewModelScope.launch {
            val result = GitHubReleaseClient.prepareCompliantReleaseUpdate(
                configuredUrl = configuredUrl,
                cachedRelease = cached,
                onProgress = { progress ->
                    _updateProgressState.value = progress
                }
            )
            result.fold(
                onSuccess = { info ->
                    val app = getApplication<Application>()
                    VersionGate.saveCachedGitHubRelease(app, info)
                    _githubReleaseInfo.value = info
                    val targetUrl = info.apkDownloadUrl.ifBlank { info.releaseHtmlUrl }
                    _updateProgressState.value = UpdateProgressState.ReadyToInstall(
                        versionLabel = "v${info.displayVersion}",
                        totalSizeMb = info.sizeMbText,
                        downloadUrl = targetUrl
                    )
                    onOpenReleaseUrl(targetUrl)
                },
                onFailure = { err ->
                    _updateProgressState.value = UpdateProgressState.Error(
                        err.localizedMessage ?: "GitHub Release load nahi ho paya. Link check karein."
                    )
                }
            )
        }
    }

    fun resetUpdateProgress() {
        _updateProgressState.value = UpdateProgressState.Idle
    }

    fun pushFirestoreRemoteConfig(config: RemoteControlConfig) {
        _remoteStatusMessage.value = null
        viewModelScope.launch {
            _isRemoteSaving.value = true
            try {
                val effective = if (config.githubReleaseUrl.isBlank()) {
                    config.copy(githubReleaseUrl = _githubReleaseUrl.value)
                } else {
                    config
                }
                val result = remoteControlRepository.saveRemoteConfig(effective)
                result.fold(
                    onSuccess = {
                        _remoteStatusMessage.value = "Remote config pushed live to all devices!"
                    },
                    onFailure = { err ->
                        _remoteStatusMessage.value = "Push failed: ${err.localizedMessage ?: "Permission denied"}"
                    }
                )
            } finally {
                _isRemoteSaving.value = false
            }
        }
    }

    fun clearRemoteStatusMessage() {
        _remoteStatusMessage.value = null
    }

    fun applyLocalPanelConfig(config: RemoteControlConfig) {
        val ghUrl = config.githubReleaseUrl.trim().ifBlank { _githubReleaseUrl.value }.take(300)
        val sanitized = config.copy(
            minRequiredVersionCode = config.minRequiredVersionCode.coerceIn(1L, 100000L),
            minRequiredVersionName = config.minRequiredVersionName.trim()
                .ifBlank { VersionGate.CURRENT_VERSION_NAME }.take(20),
            blockedTitle = config.blockedTitle.trim()
                .ifBlank { VersionGate.BLOCKED_TITLE }.take(80),
            blockedMessage = config.blockedMessage.trim()
                .ifBlank { VersionGate.BLOCKED_MESSAGE }.take(500),
            announcementBanner = config.announcementBanner.trim().take(300),
            githubReleaseUrl = ghUrl
        )
        val app = getApplication<Application>()
        if (ghUrl.isNotBlank()) {
            _githubReleaseUrl.value = ghUrl
            VersionGate.saveGitHubReleaseUrl(app, ghUrl)
        }
        VersionGate.saveLocalPanelOverride(app, sanitized)
        VersionGate.saveCachedRemoteConfig(app, sanitized)
        _localPanelConfig.value = sanitized
        _hasLocalPanelOverride.value = true
        _remoteStatusMessage.value =
            "Applied! (MinCode=${sanitized.minRequiredVersionCode}, BanAll=${sanitized.forceBanAll}, Maint=${sanitized.maintenanceMode})"
    }

    fun resetLocalPanelOverride() {
        val app = getApplication<Application>()
        VersionGate.saveLocalPanelOverride(app, null)
        _localPanelConfig.value = null
        _hasLocalPanelOverride.value = false
        _remoteStatusMessage.value = "Local override cleared — back to GitHub/cloud rules"
        refreshRemoteConfig()
    }

    fun refreshImeStatus() {
        val app = getApplication<Application>()
        _imeStatus.value = ImeUtils.getSetupStatus(app)
        val canOverlay = ImeUtils.canDrawOverlays(app)
        _hasOverlayPermission.value = canOverlay
        if (pendingStartFloatingBar && canOverlay) {
            pendingStartFloatingBar = false
            ImeUtils.startFloatingBar(app)
            _snackbarMessage.value = "Floating Control Bar enabled across all apps"
        }
    }

    fun toggleFloatingBar() {
        val app = getApplication<Application>()
        if (container.isFloatingBarRunning.value) {
            ImeUtils.stopFloatingBar(app)
            pendingStartFloatingBar = false
        } else {
            if (!remoteConfig.value.allowFloatingBar) {
                _snackbarMessage.value = "Floating Control Bar is disabled by developer"
                return
            }
            if (ImeUtils.canDrawOverlays(app)) {
                ImeUtils.startFloatingBar(app)
                _snackbarMessage.value = "Floating Control Bar active on screen"
            } else {
                pendingStartFloatingBar = true
                ImeUtils.openOverlayPermissionSettings(app)
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun openMacroDetail(macro: MacroItem) {
        _selectedMacroForDetail.value = macro
    }

    fun closeMacroDetail() {
        _selectedMacroForDetail.value = null
    }

    fun startStudioRecording() {
        studioPlaybackEngine.stop()
        _testPadText.value = ""
        studioRecorder.start()
    }

    fun togglePauseStudioRecording() {
        studioRecorder.togglePause()
    }

    fun stopAndSaveStudioRecording(customTitle: String = "") {
        val actions = studioRecorder.stop()
        if (actions.isEmpty()) {
            _snackbarMessage.value = "Nothing typed yet — tap keys before ending"
            return
        }
        viewModelScope.launch {
            val preview = KeyActionCodec.simulateOutputText(actions)
            val title = customTitle.trim().ifBlank {
                MacroRepository.suggestTitle(preview, actions.size)
            }
            macroRepository.saveRecordedMacro(title = title, actions = actions)
            _snackbarMessage.value = "Saved \"$title\" (${actions.size} keys)"
        }
    }

    fun cancelStudioRecording() {
        studioRecorder.cancel()
        _snackbarMessage.value = "Recording discarded"
    }

    fun onTestPadTextChanged(newText: String) {
        if (suppressNextDiff) {
            suppressNextDiff = false
            _testPadText.value = newText
            return
        }
        val oldText = _testPadText.value
        _testPadText.value = newText
        if (studioRecorder.status.value.isRecording) {
            studioRecorder.recordTextDiff(oldText, newText)
        }
    }

    fun onStudioVirtualChar(ch: String) {
        suppressNextDiff = false
        _testPadText.value += ch
        if (studioRecorder.status.value.isRecording) {
            studioRecorder.recordText(ch)
        }
    }

    fun onStudioVirtualSpace() {
        _testPadText.value += " "
        if (studioRecorder.status.value.isRecording) {
            studioRecorder.recordSpace()
        }
    }

    fun onStudioVirtualEnter() {
        _testPadText.value += "\n"
        if (studioRecorder.status.value.isRecording) {
            studioRecorder.recordEnter()
        }
    }

    fun onStudioVirtualBackspace() {
        val current = _testPadText.value
        if (current.isNotEmpty()) {
            _testPadText.value = current.dropLast(1)
        }
        if (studioRecorder.status.value.isRecording) {
            studioRecorder.recordBackspace()
        }
    }

    fun onStudioApplySuggestion(prefixLength: Int, suggestion: String) {
        val current = _testPadText.value
        val dropCount = prefixLength.coerceIn(0, current.length)
        val completed = "$suggestion "
        _testPadText.value = current.dropLast(dropCount) + completed
        com.example.domain.WordSuggestionEngine.learnFromText(suggestion)
        if (studioRecorder.status.value.isRecording) {
            repeat(dropCount) { studioRecorder.recordBackspace() }
            studioRecorder.recordText(suggestion)
            studioRecorder.recordSpace()
        }
    }

    fun clearTestPad() {
        studioPlaybackEngine.stop()
        _testPadText.value = ""
    }

    fun playMacroInTestPad(macro: MacroItem, clearFirst: Boolean = false) {
        if (studioRecorder.status.value.isRecording) {
            _snackbarMessage.value = "Stop recording first before playing a macro"
            return
        }
        if (clearFirst) {
            _testPadText.value = ""
        } else if (_testPadText.value.isNotEmpty() && !_testPadText.value.endsWith("\n")) {
            _testPadText.value += "\n"
        }

        val target = object : PlaybackTarget {
            override fun commitText(text: String) {
                _testPadText.value += text
            }

            override fun backspace() {
                val cur = _testPadText.value
                if (cur.isNotEmpty()) {
                    _testPadText.value = cur.dropLast(1)
                }
            }

            override fun enter() {
                _testPadText.value += "\n"
            }
        }

        if (settings.value.backgroundPlaybackEnabled && remoteConfig.value.allowBackgroundPlayback) {
            BackgroundPlaybackService.start(getApplication())
        }

        studioPlaybackEngine.startPlayback(
            scope = container.appScope,
            macroId = macro.id,
            macroTitle = macro.title,
            actions = macro.actions,
            customSpeedMultiplier = macro.customSpeedMultiplier,
            repeatCount = macro.repeatCount.coerceAtLeast(settings.value.defaultRepeatCount),
            settingsProvider = { settings.value },
            target = target,
            infiniteLoop = settings.value.continuousLoop,
            onCompleted = {
                container.appScope.launch {
                    macroRepository.incrementUsage(macro.id)
                }
            }
        )
    }

    fun togglePauseStudioPlayback() {
        studioPlaybackEngine.togglePause()
    }

    fun stopStudioPlayback() {
        studioPlaybackEngine.stop()
    }

    fun createMacroFromText(title: String, text: String, perKeyDelayMs: Long = 55L) {
        if (text.isEmpty()) return
        val actions = KeyActionCodec.actionsFromPlainText(text, perKeyDelayMs)
        viewModelScope.launch {
            macroRepository.saveRecordedMacro(title = title, actions = actions)
            _snackbarMessage.value = "Created macro (${actions.size} keys)"
        }
    }

    fun updateMacro(item: MacroItem) {
        viewModelScope.launch {
            macroRepository.updateMacro(item)
            if (_selectedMacroForDetail.value?.id == item.id) {
                _selectedMacroForDetail.value = item
            }
            _snackbarMessage.value = "Macro updated"
        }
    }

    fun deleteMacro(id: Long) {
        viewModelScope.launch {
            macroRepository.deleteById(id)
            if (_selectedMacroForDetail.value?.id == id) {
                _selectedMacroForDetail.value = null
            }
            _snackbarMessage.value = "Macro deleted"
        }
    }

    fun duplicateMacro(item: MacroItem) {
        viewModelScope.launch {
            macroRepository.duplicateMacro(item)
            _snackbarMessage.value = "Duplicated \"${item.title}\""
        }
    }

    fun togglePin(item: MacroItem) {
        viewModelScope.launch {
            macroRepository.setPinned(item.id, !item.isPinned)
        }
    }

    fun updateSpeedMultiplier(multiplier: Float) {
        viewModelScope.launch { settingsRepository.updateSpeedMultiplier(multiplier) }
    }

    fun updateSpeedMode(mode: SpeedMode) {
        viewModelScope.launch { settingsRepository.updateSpeedMode(mode) }
    }

    fun updateFixedCps(cps: Int) {
        viewModelScope.launch { settingsRepository.updateFixedCps(cps) }
    }

    fun updateHumanizeJitter(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateHumanizeJitter(enabled) }
    }

    fun updateDefaultRepeat(repeat: Int) {
        viewModelScope.launch { settingsRepository.updateDefaultRepeat(repeat) }
    }

    fun updateStartDelay(seconds: Int) {
        viewModelScope.launch { settingsRepository.updateStartDelay(seconds) }
    }

    fun updateMaxPauseCap(capMs: Long) {
        viewModelScope.launch { settingsRepository.updateMaxPauseCap(capMs) }
    }

    fun updateHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateHapticFeedback(enabled) }
    }

    fun updateVibrationStrengthMs(strengthMs: Int) {
        viewModelScope.launch { settingsRepository.updateVibrationStrengthMs(strengthMs) }
    }

    fun updateCapitalizeEveryWord(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateCapitalizeEveryWord(enabled) }
    }

    fun updateDoneSendsMessage(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateDoneSendsMessage(enabled) }
    }

    fun updateWordSuggestionsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateWordSuggestionsEnabled(enabled) }
    }

    fun updateBackgroundPlaybackEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateBackgroundPlaybackEnabled(enabled) }
    }

    fun updateQuietBackgroundMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateQuietBackgroundMode(enabled) }
    }

    fun updateContinuousLoop(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.updateContinuousLoop(enabled) }
    }

    fun setCustomKeyboardPhoto(uri: Uri) {
        val app = getApplication<Application>()
        val previousPath = settings.value.customThemeImagePath
        viewModelScope.launch {
            val savedPath = KeyboardThemeStorage.savePickedPhoto(app, uri, previousPath)
            if (savedPath != null) {
                settingsRepository.updateCustomThemeImagePath(savedPath)
                _snackbarMessage.value = "Custom keyboard photo theme applied"
            } else {
                _snackbarMessage.value = "Could not load selected photo"
            }
        }
    }

    fun resetCustomKeyboardPhoto() {
        val previousPath = settings.value.customThemeImagePath
        viewModelScope.launch {
            settingsRepository.updateCustomThemeImagePath(null)
            KeyboardThemeStorage.deleteThemePhoto(previousPath)
            _snackbarMessage.value = "Reset to Carbon Violet keyboard theme"
        }
    }

    fun updateCustomThemeDimAlpha(alpha: Float) {
        viewModelScope.launch { settingsRepository.updateCustomThemeDimAlpha(alpha) }
    }

    fun updateCustomThemeKeyOpacity(opacity: Float) {
        viewModelScope.launch { settingsRepository.updateCustomThemeKeyOpacity(opacity) }
    }

    fun updateKeyboardDetached(detached: Boolean) {
        viewModelScope.launch { settingsRepository.updateKeyboardDetached(detached) }
    }

    fun updateDetachedOffsetYFraction(fraction: Float) {
        viewModelScope.launch { settingsRepository.updateDetachedOffsetYFraction(fraction) }
    }

    override fun onCleared() {
        if (!settings.value.backgroundPlaybackEnabled) {
            studioPlaybackEngine.stop()
        }
        super.onCleared()
    }
}
