package com.example.ime

import android.content.Intent
import android.graphics.Rect
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import com.example.KeyFlowApp
import com.example.MainActivity
import com.example.data.model.MacroItem
import com.example.data.model.TypingSettings
import com.example.data.repository.MacroRepository
import com.example.domain.PlaybackTarget
import com.example.domain.SuggestionCaseMode
import com.example.domain.WordSuggestionEngine
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class KeyFlowImeService : InputMethodService() {

    private val crashShield = CoroutineExceptionHandler { _, _ -> }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + crashShield)
    private var viewController: ImeKeyboardViewController? = null
    private var latestSettings: TypingSettings = TypingSettings()
    private var playbackTargetPackage: String? = null
    private var autoPausedForAppSwitch: Boolean = false

    private val appContainer by lazy {
        (application as KeyFlowApp).container
    }

    override fun onCreate() {
        super.onCreate()
        val (cachedDetached, cachedFraction) = appContainer.settingsRepository.getCachedDetachedState()
        latestSettings = latestSettings.copy(
            isKeyboardDetached = cachedDetached,
            detachedOffsetYFraction = cachedFraction
        )
        observeState()
    }

    private fun observeState() {
        serviceScope.launch {
            appContainer.macroRepository.macros.collectLatest { macros ->
                macros.forEach { WordSuggestionEngine.learnFromText(it.previewText) }
                viewController?.updateMacros(macros)
            }
        }
        serviceScope.launch {
            appContainer.settingsRepository.settingsFlow.collectLatest { settings ->
                val detachChanged = latestSettings.isKeyboardDetached != settings.isKeyboardDetached
                val fractionChanged = kotlin.math.abs(
                    latestSettings.detachedOffsetYFraction - settings.detachedOffsetYFraction
                ) > 0.001f
                latestSettings = settings
                viewController?.updateSettings(settings)
                if (detachChanged || fractionChanged) {
                    viewController?.setDetachedState(
                        detached = settings.isKeyboardDetached,
                        offsetYFraction = settings.detachedOffsetYFraction
                    )
                    if (detachChanged) {
                        applyImeWindowMode(settings.isKeyboardDetached)
                    }
                }
                viewController?.updateEnterLabel(computeEnterLabel(currentInputEditorInfo))
                refreshWordSuggestions()
            }
        }
        serviceScope.launch {
            appContainer.imeRecorder.status.collectLatest { status ->
                viewController?.updateRecordingStatus(status)
            }
        }
        serviceScope.launch {
            appContainer.imePlaybackEngine.state.collectLatest { playback ->
                viewController?.updatePlaybackState(playback)
            }
        }
        serviceScope.launch {
            appContainer.playMacroRequests.collect { macro ->
                if (currentInputConnection != null && appContainer.isImeWindowVisible.value) {
                    handlePlayMacro(macro)
                }
            }
        }
    }

    override fun onCreateInputView(): View {
        if (com.example.domain.VersionGate.isCurrentAppBanned(this)) {
            return android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                setBackgroundColor(android.graphics.Color.parseColor("#1B1B1F"))
                setPadding(48, 56, 48, 56)
                addView(android.widget.TextView(context).apply {
                    text = "${com.example.domain.VersionGate.BLOCKED_TITLE}\n\n${com.example.domain.VersionGate.BLOCKED_MESSAGE}"
                    setTextColor(android.graphics.Color.WHITE)
                    gravity = android.view.Gravity.CENTER
                    textSize = 14f
                })
                addView(android.widget.Button(context).apply {
                    text = "OK"
                    setOnClickListener {
                        requestHideSelf(0)
                        stopSelf()
                        android.os.Process.killProcess(android.os.Process.myPid())
                        kotlin.system.exitProcess(0)
                    }
                })
            }
        }
        val controller = ImeKeyboardViewController(
            context = this,
            onChar = { ch ->
                runCatching { currentInputConnection?.commitText(ch, 1) }
                appContainer.imeRecorder.recordText(ch)
                refreshWordSuggestions()
            },
            onSpace = {
                learnWordBeforeCursor()
                runCatching { currentInputConnection?.commitText(" ", 1) }
                appContainer.imeRecorder.recordSpace()
                viewController?.updateSuggestions("", emptyList())
            },
            onBackspace = {
                performBackspaceOnConnection()
                appContainer.imeRecorder.recordBackspace()
                refreshWordSuggestions()
            },
            onEnter = {
                learnWordBeforeCursor()
                performEnterOnConnection()
                appContainer.imeRecorder.recordEnter()
                viewController?.updateSuggestions("", emptyList())
            },
            onPickSuggestion = { prefixLength, suggestion ->
                applyWordSuggestion(prefixLength, suggestion)
            },
            onStartOrEndRecord = { handleToggleRecord() },
            onTogglePauseRecord = { handleTogglePauseRecord() },
            onCancelRecord = {
                appContainer.imeRecorder.cancel()
                viewController?.showTransientMessage("Recording discarded")
            },
            onPlayMacro = { macro -> handlePlayMacro(macro) },
            onCycleSpeed = {
                serviceScope.launch {
                    val updated = appContainer.settingsRepository.cycleQuickSpeed(latestSettings)
                    latestSettings = updated
                    viewController?.updateSettings(updated)
                }
            },
            onToggleTitleCase = {
                serviceScope.launch {
                    val next = !latestSettings.capitalizeEveryWord
                    appContainer.settingsRepository.updateCapitalizeEveryWord(next)
                    viewController?.showTransientMessage(
                        if (next) "iPhone Title Case ON (Aa): Cow Is A Animal"
                        else "Title Case OFF: Always Capital ON"
                    )
                }
            },
            isAtWordStart = { checkAtWordStart() },
            onTogglePausePlayback = {
                appContainer.imePlaybackEngine.togglePause()
            },
            onStopPlayback = {
                appContainer.imePlaybackEngine.stop()
            },
            onSwitchIme = { switchKeyboard() },
            onOpenApp = { openStudioApp() },
            onDetachKeyboard = {
                latestSettings = latestSettings.copy(isKeyboardDetached = true)
                viewController?.setDetachedState(
                    detached = true,
                    offsetYFraction = latestSettings.detachedOffsetYFraction
                )
                applyImeWindowMode(true)
                viewController?.showTransientMessage("Keyboard detached — drag top bar anywhere")
                appContainer.appScope.launch {
                    appContainer.settingsRepository.updateKeyboardDetached(true)
                }
            },
            onAttachKeyboard = {
                latestSettings = latestSettings.copy(isKeyboardDetached = false)
                viewController?.setDetachedState(
                    detached = false,
                    offsetYFraction = latestSettings.detachedOffsetYFraction
                )
                applyImeWindowMode(false)
                viewController?.showTransientMessage("Keyboard attached")
                appContainer.appScope.launch {
                    appContainer.settingsRepository.updateKeyboardDetached(false)
                }
            },
            onDetachedPositionChanged = { fraction ->
                latestSettings = latestSettings.copy(detachedOffsetYFraction = fraction)
                appContainer.appScope.launch {
                    appContainer.settingsRepository.updateDetachedOffsetYFraction(fraction)
                }
            }
        )
        viewController = controller
        val view = controller.createView()
        controller.updateSettings(latestSettings)
        controller.setDetachedState(
            detached = latestSettings.isKeyboardDetached,
            offsetYFraction = latestSettings.detachedOffsetYFraction
        )
        controller.updateRecordingStatus(appContainer.imeRecorder.status.value)
        controller.updatePlaybackState(appContainer.imePlaybackEngine.state.value)
        return view
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onConfigureWindow(win: Window?, isFullscreen: Boolean, isCandidatesOnly: Boolean) {
        super.onConfigureWindow(win, isFullscreen, isCandidatesOnly)
        if (latestSettings.isKeyboardDetached && !isFullscreen) {
            win?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            win?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
    }

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val controller = viewController ?: return
        if (!latestSettings.isKeyboardDetached) return
        val cardBounds = Rect()
        if (controller.getKeyboardCardBoundsInWindow(cardBounds)) {
            val rootBottom = controller.getRootBottomInWindow()
            outInsets.contentTopInsets = rootBottom
            outInsets.visibleTopInsets = rootBottom
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
            outInsets.touchableRegion.set(cardBounds)
        }
    }

    private fun applyImeWindowMode(detached: Boolean) {
        val win = window?.window ?: return
        if (detached) {
            win.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        } else {
            win.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        handleInputFocusTransition(attribute?.packageName)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        appContainer.isImeWindowVisible.value = true
        handleInputFocusTransition(info?.packageName)
        viewController?.updateEnterLabel(computeEnterLabel(info))
        viewController?.syncTitleCaseShift()
        refreshWordSuggestions()
    }

    private fun handleInputFocusTransition(newPackage: String?) {
        val state = appContainer.imePlaybackEngine.state.value
        if (!state.isPlaying || !latestSettings.backgroundPlaybackEnabled) return
        val targetPkg = playbackTargetPackage ?: return

        if (newPackage != null && newPackage != targetPkg) {
            autoPausedForAppSwitch = true
            appContainer.imePlaybackEngine.pauseForAppSwitch()
        } else if (newPackage == targetPkg && autoPausedForAppSwitch && currentInputConnection != null) {
            autoPausedForAppSwitch = false
            appContainer.imePlaybackEngine.resumeFromAppSwitch()
        }
    }

    private fun computeEnterLabel(info: EditorInfo?): String {
        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        return when (action) {
            EditorInfo.IME_ACTION_SEARCH -> "Search"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_DONE -> if (latestSettings.doneSendsMessage) "Send" else "Done"
            else -> if (latestSettings.doneSendsMessage) "Send" else "↵"
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        appContainer.isImeWindowVisible.value = false
        if (latestSettings.backgroundPlaybackEnabled && appContainer.imePlaybackEngine.state.value.isPlaying) {
            autoPausedForAppSwitch = true
            appContainer.imePlaybackEngine.pauseForAppSwitch()
        } else {
            appContainer.imePlaybackEngine.stop()
        }
    }

    override fun onDestroy() {
        appContainer.isImeWindowVisible.value = false
        if (!latestSettings.backgroundPlaybackEnabled) {
            appContainer.imePlaybackEngine.stop()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun handleToggleRecord() {
        val recorder = appContainer.imeRecorder
        if (!recorder.status.value.isRecording) {
            appContainer.imePlaybackEngine.stop()
            recorder.start()
            viewController?.showTransientMessage("Recording started — Pause or End anytime")
        } else {
            val actions = recorder.stop()
            if (actions.isEmpty()) {
                viewController?.showTransientMessage("Nothing typed — recording empty")
                return
            }
            serviceScope.launch {
                val preview = com.example.data.repository.KeyActionCodec.simulateOutputText(actions)
                val title = MacroRepository.suggestTitle(preview, actions.size)
                appContainer.macroRepository.saveRecordedMacro(
                    title = title,
                    actions = actions
                )
                viewController?.showTransientMessage("Saved \"$title\" (${actions.size} keys)")
            }
        }
    }

    private fun handleTogglePauseRecord() {
        val recorder = appContainer.imeRecorder
        if (!recorder.status.value.isRecording) return
        recorder.togglePause()
        val nowPaused = recorder.status.value.isPaused
        viewController?.showTransientMessage(
            if (nowPaused) "Recording paused — tap Resume to continue"
            else "Recording resumed"
        )
    }

    private fun handlePlayMacro(macro: MacroItem) {
        if (appContainer.imeRecorder.status.value.isRecording) {
            viewController?.showTransientMessage("Stop recording before playing a macro")
            return
        }
        playbackTargetPackage = currentInputEditorInfo?.packageName
        autoPausedForAppSwitch = false
        if (latestSettings.backgroundPlaybackEnabled) {
            BackgroundPlaybackService.start(this)
        }

        val target = object : PlaybackTarget {
            private fun isTargetFocused(): Boolean {
                if (currentInputConnection == null) return false
                val targetPkg = playbackTargetPackage ?: return true
                val activePkg = currentInputEditorInfo?.packageName
                return activePkg == null || activePkg == targetPkg
            }

            override fun commitText(text: String) {
                if (isTargetFocused()) {
                    runCatching { currentInputConnection?.commitText(text, 1) }
                }
            }

            override fun backspace() {
                if (isTargetFocused()) {
                    performBackspaceOnConnection()
                }
            }

            override fun enter() {
                if (isTargetFocused()) {
                    performEnterOnConnection()
                }
            }
        }

        appContainer.imePlaybackEngine.startPlayback(
            scope = appContainer.appScope,
            macroId = macro.id,
            macroTitle = macro.title,
            actions = macro.actions,
            customSpeedMultiplier = macro.customSpeedMultiplier,
            repeatCount = macro.repeatCount.coerceAtLeast(latestSettings.defaultRepeatCount),
            settingsProvider = { latestSettings },
            target = target,
            infiniteLoop = latestSettings.continuousLoop,
            onCompleted = {
                appContainer.appScope.launch {
                    appContainer.macroRepository.incrementUsage(macro.id)
                }
            }
        )
    }

    private fun checkAtWordStart(): Boolean {
        return runCatching {
            val ic = currentInputConnection ?: return@runCatching true
            val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: return@runCatching true
            if (before.isEmpty()) return@runCatching true
            val last = before.last()
            last.isWhitespace() || last == '(' || last == '"' || last == '/'
        }.getOrDefault(true)
    }

    private fun learnWordBeforeCursor() {
        runCatching {
            val ic = currentInputConnection ?: return@runCatching
            val before = ic.getTextBeforeCursor(32, 0)?.toString().orEmpty()
            val word = before.takeLastWhile { it.isLetter() || it == '\'' }
            if (word.length >= 2) {
                WordSuggestionEngine.learnFromText(word)
            }
        }
    }

    private fun refreshWordSuggestions() {
        runCatching {
            if (!latestSettings.wordSuggestionsEnabled) {
                viewController?.updateSuggestions("", emptyList())
                return@runCatching
            }
            val ic = currentInputConnection
            if (ic == null) {
                viewController?.updateSuggestions("", emptyList())
                return@runCatching
            }
            val before = ic.getTextBeforeCursor(32, 0)?.toString().orEmpty()
            val prefix = before.takeLastWhile { it.isLetter() || it == '\'' }
            if (prefix.isEmpty()) {
                viewController?.updateSuggestions("", emptyList())
                return@runCatching
            }
            val caseMode = viewController?.currentSuggestionCaseMode() ?: when {
                latestSettings.capitalizeEveryWord -> SuggestionCaseMode.TITLE_CASE
                else -> SuggestionCaseMode.ALL_CAPS
            }
            val suggestions = WordSuggestionEngine.suggest(prefix, caseMode, maxResults = 3)
            viewController?.updateSuggestions(prefix, suggestions)
        }
    }

    private fun applyWordSuggestion(prefixLength: Int, suggestion: String) {
        runCatching {
            val ic = currentInputConnection ?: return@runCatching
            val deleteLen = prefixLength.coerceAtLeast(0)
            if (deleteLen > 0) {
                ic.deleteSurroundingText(deleteLen, 0)
            }
            ic.commitText("$suggestion ", 1)
            WordSuggestionEngine.learnFromText(suggestion)
            if (appContainer.imeRecorder.status.value.isRecording) {
                repeat(deleteLen) { appContainer.imeRecorder.recordBackspace() }
                appContainer.imeRecorder.recordText(suggestion)
                appContainer.imeRecorder.recordSpace()
            }
            viewController?.syncTitleCaseShift()
            viewController?.updateSuggestions("", emptyList())
        }
    }

    private fun performBackspaceOnConnection() {
        runCatching {
            val ic = currentInputConnection ?: return@runCatching
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                ic.commitText("", 1)
            } else {
                ic.deleteSurroundingText(1, 0)
            }
        }
    }

    private fun readEditorSnapshot(ic: InputConnection): String {
        return runCatching {
            val before = ic.getTextBeforeCursor(80, 0)?.toString().orEmpty()
            val after = ic.getTextAfterCursor(80, 0)?.toString().orEmpty()
            before + after
        }.getOrDefault("")
    }

    private fun sendEnterKeyEvent(ic: InputConnection) {
        runCatching {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    private fun performEnterOnConnection() {
        runCatching {
            val ic = currentInputConnection ?: return@runCatching
            val info = currentInputEditorInfo
            val imeOptions = info?.imeOptions ?: 0
            val action = imeOptions and EditorInfo.IME_MASK_ACTION
            val noEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
            val isMultiLine = ((info?.inputType ?: 0) and EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0

            if (latestSettings.doneSendsMessage) {
                when (action) {
                    EditorInfo.IME_ACTION_SEARCH,
                    EditorInfo.IME_ACTION_GO,
                    EditorInfo.IME_ACTION_NEXT,
                    EditorInfo.IME_ACTION_PREVIOUS -> {
                        if (ic.performEditorAction(action)) return@runCatching
                    }
                    EditorInfo.IME_ACTION_SEND -> {
                        val beforeSnapshot = readEditorSnapshot(ic)
                        val handled = ic.performEditorAction(EditorInfo.IME_ACTION_SEND)
                        if (handled) {
                            if (beforeSnapshot.isEmpty()) return@runCatching
                            serviceScope.launch {
                                delay(80L)
                                val current = currentInputConnection ?: return@launch
                                if (readEditorSnapshot(current) == beforeSnapshot) {
                                    sendEnterKeyEvent(current)
                                }
                            }
                            return@runCatching
                        }
                    }
                    EditorInfo.IME_ACTION_DONE -> {
                        val beforeSnapshot = readEditorSnapshot(ic)
                        if (beforeSnapshot.isEmpty()) {
                            if (ic.performEditorAction(EditorInfo.IME_ACTION_DONE)) return@runCatching
                        } else {
                            ic.performEditorAction(EditorInfo.IME_ACTION_SEND)
                            serviceScope.launch {
                                delay(70L)
                                val current = currentInputConnection ?: return@launch
                                if (readEditorSnapshot(current) == beforeSnapshot) {
                                    if (!current.performEditorAction(EditorInfo.IME_ACTION_DONE)) {
                                        sendEnterKeyEvent(current)
                                    }
                                }
                            }
                            return@runCatching
                        }
                    }
                    else -> {
                        val beforeSnapshot = readEditorSnapshot(ic)
                        if (beforeSnapshot.isNotEmpty()) {
                            ic.performEditorAction(EditorInfo.IME_ACTION_SEND)
                            serviceScope.launch {
                                delay(70L)
                                val current = currentInputConnection ?: return@launch
                                if (readEditorSnapshot(current) == beforeSnapshot) {
                                    sendEnterKeyEvent(current)
                                }
                            }
                            return@runCatching
                        }
                    }
                }
                sendEnterKeyEvent(ic)
                return@runCatching
            }

            if (!noEnterAction && (
                    action == EditorInfo.IME_ACTION_SEND ||
                        action == EditorInfo.IME_ACTION_SEARCH ||
                        action == EditorInfo.IME_ACTION_GO ||
                        action == EditorInfo.IME_ACTION_NEXT
                    )
            ) {
                if (ic.performEditorAction(action)) return@runCatching
            }
            if (!noEnterAction && !isMultiLine && action == EditorInfo.IME_ACTION_DONE) {
                if (ic.performEditorAction(action)) return@runCatching
            }
            sendEnterKeyEvent(ic)
        }
    }

    private fun switchKeyboard() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                if (!switchToNextInputMethod(false)) {
                    val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showInputMethodPicker()
                }
            } else {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showInputMethodPicker()
            }
        }
    }

    private fun openStudioApp() {
        runCatching {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(intent)
        }
    }
}
