package com.example.ime

import android.animation.LayoutTransition
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.data.model.MacroItem
import com.example.data.model.SpeedMode
import com.example.data.model.TypingSettings
import com.example.domain.PlaybackState
import com.example.domain.RecordingStatus
import com.example.domain.SuggestionCaseMode
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class KeyboardLayer {
    ALPHA,
    SYMBOLS_1,
    SYMBOLS_2
}

private enum class ShiftState {
    OFF,
    ONCE,
    LOCKED
}

class ImeKeyboardViewController(
    private val context: Context,
    private val onChar: (String) -> Unit,
    private val onSpace: () -> Unit,
    private val onBackspace: () -> Unit,
    private val onEnter: () -> Unit,
    private val onPickSuggestion: (prefixLength: Int, suggestion: String) -> Unit,
    private val onStartOrEndRecord: () -> Unit,
    private val onTogglePauseRecord: () -> Unit,
    private val onCancelRecord: () -> Unit,
    private val onPlayMacro: (MacroItem) -> Unit,
    private val onCycleSpeed: () -> Unit,
    private val onToggleTitleCase: () -> Unit,
    private val isAtWordStart: () -> Boolean,
    private val onTogglePausePlayback: () -> Unit,
    private val onStopPlayback: () -> Unit,
    private val onSwitchIme: () -> Unit,
    private val onOpenApp: () -> Unit,
    private val onDetachKeyboard: () -> Unit = {},
    private val onAttachKeyboard: () -> Unit = {},
    private val onDetachedPositionChanged: (Float) -> Unit = {}
) {
    private val density = context.resources.displayMetrics.density
    private val mainHandler = Handler(Looper.getMainLooper())

    private var currentLayer = KeyboardLayer.ALPHA
    private var shiftState = ShiftState.LOCKED
    private var capitalizeEveryWord = false
    private var wordSuggestionsEnabled = true
    private var quietBackgroundMode = false
    private var hapticEnabled = true
    private var vibrationStrengthMs = 20
    private var enterLabel = "↵"
    private var activeSuggestionPrefixLen = 0

    private lateinit var imeWindowRoot: FrameLayout
    private lateinit var rootLayout: LinearLayout
    private lateinit var detachedDragHandleBar: LinearLayout
    private lateinit var topBarLayout: LinearLayout
    private lateinit var recordButton: TextView
    private lateinit var pauseRecordButton: TextView
    private lateinit var cancelRecordButton: TextView
    private lateinit var caseModeButton: TextView
    private lateinit var speedButton: TextView
    private lateinit var macroStripContainer: LinearLayout
    private lateinit var playbackBar: LinearLayout
    private lateinit var playbackLabel: TextView
    private lateinit var playbackLiveTicker: TextView
    private lateinit var playbackProgress: ProgressBar
    private lateinit var pauseResumeButton: TextView
    private lateinit var stopPlaybackButton: TextView
    private lateinit var keysContainer: LinearLayout
    private lateinit var macroDrawerPanel: LinearLayout
    private lateinit var macroDrawerListContainer: LinearLayout
    private lateinit var allMacrosToggleBtn: TextView
    private lateinit var statusBanner: TextView
    private lateinit var suggestionBar: LinearLayout

    private var showMacroDrawer = false
    private var cachedMacros: List<MacroItem> = emptyList()

    private var isKeyboardDetached = false
    private var detachedOffsetYFraction = 0.22f
    private var currentBottomMarginPx = 0
    private var safeTopInsetPx = 0
    private var safeBottomInsetPx = 0
    private var isDraggingDetached = false

    private val detachHoldDurationMs = 10_000L
    private var holdActive = false
    private var holdTriggered = false
    private var holdDownX = 0f
    private var holdDownY = 0f
    private var holdTriggerRunnable: Runnable? = null

    private val keyViewMap = mutableMapOf<String, Pair<TextView, Int>>()
    private val alphaCharKeys = mutableListOf<Pair<TextView, String>>()
    private var shiftKeyView: TextView? = null
    private var spaceKeyView: TextView? = null
    private var lastHighlightedKeyTag: String? = null

    private val pressInterpolator = DecelerateInterpolator()
    private val releaseInterpolator = OvershootInterpolator(1.35f)

    private var loadedThemePath: String? = null
    private var loadedThemeBitmap: Bitmap? = null
    private var themeDimAlpha: Float = 0.40f
    private var themeKeyOpacity: Float = 0.65f
    private val hasCustomPhoto: Boolean
        get() = loadedThemeBitmap != null

    private val repeatHandler = Handler(Looper.getMainLooper())
    private var backspaceRunnable: Runnable? = null

    private val bgColor = "#1B1B1F".toColorInt()
    private val toolbarBg = "#1B1B1F".toColorInt()
    private val keyBg = "#33353A".toColorInt()
    private val keyPressedBg = "#484B52".toColorInt()
    private val keySpecialBg = "#27292E".toColorInt()
    private val keyShadowBg = "#121215".toColorInt()
    private val cyanColor = "#A8C7FA".toColorInt()
    private val cyanDarkBg = "#A8C7FA".toColorInt()
    private val gboardOnAccent = "#062E6F".toColorInt()
    private val coralColor = "#FF5A5F".toColorInt()
    private val coralDarkBg = "#5C1920".toColorInt()
    private val emeraldColor = "#10B981".toColorInt()
    private val emeraldDarkBg = "#064E3B".toColorInt()
    private val amberColor = "#F59E0B".toColorInt()
    private val textPrimary = "#E3E3E3".toColorInt()
    private val textSecondary = "#C4C7C5".toColorInt()
    private val borderStroke = "#3D4047".toColorInt()

    fun createView(): View {
        imeWindowRoot = FrameLayout(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            clipChildren = false
            clipToPadding = false
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        ViewCompat.setOnApplyWindowInsetsListener(imeWindowRoot) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            safeTopInsetPx = bars.top.coerceAtLeast(dp(24))
            safeBottomInsetPx = bars.bottom
            if (isKeyboardDetached) {
                imeWindowRoot.setPadding(0, safeTopInsetPx, 0, safeBottomInsetPx)
                applyDetachedBottomMargin()
            }
            insets
        }

        rootLayout = object : LinearLayout(context) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (isKeyboardDetached) {
                    cancelHoldToDetachTimer()
                    return super.dispatchTouchEvent(ev)
                }
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (ev.pointerCount == 1) {
                            startHoldToDetachTimer(ev.rawX, ev.rawY)
                        } else {
                            cancelHoldToDetachTimer()
                        }
                    }
                    MotionEvent.ACTION_POINTER_DOWN -> {
                        cancelHoldToDetachTimer()
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (holdTriggered) {
                            return true
                        }
                        if (holdActive) {
                            val slop = dp(22).toFloat()
                            if (abs(ev.rawX - holdDownX) > slop || abs(ev.rawY - holdDownY) > slop) {
                                cancelHoldToDetachTimer()
                            }
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val wasTriggered = holdTriggered
                        cancelHoldToDetachTimer()
                        if (wasTriggered) {
                            holdTriggered = false
                            return true
                        }
                    }
                }
                return super.dispatchTouchEvent(ev)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
            setPadding(dp(4), dp(6), dp(4), dp(10))
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val radius = if (isKeyboardDetached) dp(18).toFloat() else 0f
                    outline.setRoundRect(0, 0, view.width, view.height, radius)
                }
            }
            layoutTransition = LayoutTransition().apply {
                setDuration(110L)
                enableTransitionType(LayoutTransition.CHANGING)
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            )
        }

        rootLayout.addView(buildDetachedDragHandleBar())
        rootLayout.addView(buildTopControlBar())
        rootLayout.addView(buildMacroStrip())
        rootLayout.addView(buildPlaybackBar())
        rootLayout.addView(buildStatusBanner())
        rootLayout.addView(buildSuggestionBar())

        keysContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        rootLayout.addView(keysContainer)
        rootLayout.addView(buildMacroDrawerPanel())
        renderKeys()

        imeWindowRoot.addView(rootLayout)
        imeWindowRoot.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (isKeyboardDetached && !isDraggingDetached) {
                applyDetachedBottomMargin()
            }
        }
        rootLayout.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (isKeyboardDetached && !isDraggingDetached) {
                applyDetachedBottomMargin()
            }
        }

        return imeWindowRoot
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildDetachedDragHandleBar(): View {
        detachedDragHandleBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            background = roundedBg("#252832".toColorInt(), dp(12).toFloat(), cyanColor)
            setPadding(dp(10), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(2), 0, dp(2), dp(6))
            }
        }

        val gripLabel = TextView(context).apply {
            text = "⠿  Drag up / down"
            setTextColor(cyanColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        detachedDragHandleBar.addView(gripLabel)

        val attachBtn = createToolbarPill("⬇ Attach", gboardOnAccent, cyanColor) {
            performTapHaptic(it)
            onAttachKeyboard()
        }.apply {
            (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = 0
        }
        detachedDragHandleBar.addView(attachBtn)

        var startRawY = 0f
        var startBottomMargin = 0
        detachedDragHandleBar.setOnTouchListener { _, event ->
            if (!isKeyboardDetached) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    isDraggingDetached = true
                    startRawY = event.rawY
                    startBottomMargin = currentBottomMarginPx
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaY = (startRawY - event.rawY).toInt()
                    val maxMargin = computeMaxBottomMarginPx()
                    val clamped = (startBottomMargin + deltaY).coerceIn(0, maxMargin)
                    currentBottomMarginPx = clamped
                    val lp = rootLayout.layoutParams as FrameLayout.LayoutParams
                    if (lp.bottomMargin != clamped) {
                        lp.bottomMargin = clamped
                        rootLayout.layoutParams = lp
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isDraggingDetached = false
                    val maxMargin = computeMaxBottomMarginPx()
                    val fraction = if (maxMargin > 0) {
                        (currentBottomMarginPx.toFloat() / maxMargin.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    detachedOffsetYFraction = fraction
                    onDetachedPositionChanged(fraction)
                    true
                }
                else -> false
            }
        }

        return detachedDragHandleBar
    }

    private fun startHoldToDetachTimer(rawX: Float, rawY: Float) {
        cancelHoldToDetachTimer()
        holdActive = true
        holdTriggered = false
        holdDownX = rawX
        holdDownY = rawY

        val trigger = Runnable {
            if (!holdActive || isKeyboardDetached) return@Runnable
            holdActive = false
            holdTriggered = true
            stopBackspaceRepeat()
            val now = SystemClock.uptimeMillis()
            val cancelEvent = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
            rootLayout.dispatchTouchEvent(cancelEvent)
            cancelEvent.recycle()

            KeyboardHaptics.vibrateKey(context, rootLayout, true, 45)
            onDetachKeyboard()
        }
        holdTriggerRunnable = trigger
        mainHandler.postDelayed(trigger, detachHoldDurationMs)
    }

    private fun cancelHoldToDetachTimer() {
        holdActive = false
        holdTriggerRunnable?.let { mainHandler.removeCallbacks(it) }
        holdTriggerRunnable = null
    }

    private fun computeMaxBottomMarginPx(): Int {
        if (!::imeWindowRoot.isInitialized || !::rootLayout.isInitialized) return 0
        val rootAvailH = (imeWindowRoot.height - imeWindowRoot.paddingTop - imeWindowRoot.paddingBottom)
            .takeIf { it > 0 }
            ?: (context.resources.displayMetrics.heightPixels - safeTopInsetPx - safeBottomInsetPx)
        val cardH = rootLayout.height.takeIf { it > 0 } ?: dp(310)
        return (rootAvailH - cardH).coerceAtLeast(0)
    }

    private fun applyDetachedBottomMargin() {
        if (!::rootLayout.isInitialized || !isKeyboardDetached) return
        val maxMargin = computeMaxBottomMarginPx()
        val target = (detachedOffsetYFraction.coerceIn(0f, 1f) * maxMargin).roundToInt().coerceIn(0, maxMargin)
        currentBottomMarginPx = target
        val lp = rootLayout.layoutParams as FrameLayout.LayoutParams
        if (lp.bottomMargin != target) {
            lp.bottomMargin = target
            rootLayout.layoutParams = lp
        }
    }

    fun setDetachedState(detached: Boolean, offsetYFraction: Float) {
        val stateChanged = isKeyboardDetached != detached
        isKeyboardDetached = detached
        detachedOffsetYFraction = offsetYFraction.coerceIn(0f, 1f)
        if (!::imeWindowRoot.isInitialized || !::rootLayout.isInitialized) return

        cancelHoldToDetachTimer()
        detachedDragHandleBar.visibility = if (detached) View.VISIBLE else View.GONE

        imeWindowRoot.layoutParams = (imeWindowRoot.layoutParams ?: ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )).apply {
            width = ViewGroup.LayoutParams.MATCH_PARENT
            height = if (detached) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        }

        if (detached) {
            val topPad = safeTopInsetPx.coerceAtLeast(dp(24))
            imeWindowRoot.setPadding(0, topPad, 0, safeBottomInsetPx)
        } else {
            imeWindowRoot.setPadding(0, 0, 0, 0)
        }

        val lp = rootLayout.layoutParams as FrameLayout.LayoutParams
        if (detached) {
            lp.leftMargin = dp(8)
            lp.rightMargin = dp(8)
            lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            rootLayout.elevation = dp(12).toFloat()
            rootLayout.clipToOutline = true
            rootLayout.layoutParams = lp
            applyDetachedBottomMargin()
        } else {
            currentBottomMarginPx = 0
            lp.leftMargin = 0
            lp.rightMargin = 0
            lp.bottomMargin = 0
            lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            rootLayout.elevation = 0f
            rootLayout.clipToOutline = false
            rootLayout.layoutParams = lp
        }

        applyKeyboardTheme(reRenderKeys = false)
        if (stateChanged) {
            imeWindowRoot.requestLayout()
            imeWindowRoot.post {
                if (isKeyboardDetached) {
                    applyDetachedBottomMargin()
                }
            }
        }
    }

    fun getKeyboardCardBoundsInWindow(outRect: Rect): Boolean {
        if (!::rootLayout.isInitialized || rootLayout.width == 0 || rootLayout.height == 0) {
            return false
        }
        val loc = IntArray(2)
        rootLayout.getLocationInWindow(loc)
        outRect.set(
            loc[0],
            loc[1],
            loc[0] + rootLayout.width,
            loc[1] + rootLayout.height
        )
        return true
    }

    fun getRootBottomInWindow(): Int {
        if (!::imeWindowRoot.isInitialized || imeWindowRoot.height == 0) {
            return context.resources.displayMetrics.heightPixels
        }
        val loc = IntArray(2)
        imeWindowRoot.getLocationInWindow(loc)
        return loc[1] + imeWindowRoot.height
    }

    private fun buildTopControlBar(): View {
        topBarLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(4))
            background = roundedBg(toolbarBg, dp(12).toFloat(), borderStroke)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(2), 0, dp(2), dp(5))
            }
            layoutParams = lp

            recordButton = createToolbarPill("● REC", coralColor, "#25141A".toColorInt()) {
                performTapHaptic(it)
                onStartOrEndRecord()
            }
            addView(recordButton)

            pauseRecordButton = createToolbarPill("⏸ Pause", amberColor, "#2A200D".toColorInt()) {
                performTapHaptic(it)
                onTogglePauseRecord()
            }.apply {
                visibility = View.GONE
            }
            addView(pauseRecordButton)

            cancelRecordButton = createToolbarPill("✕", textSecondary, keySpecialBg) {
                performTapHaptic(it)
                onCancelRecord()
            }.apply {
                visibility = View.GONE
            }
            addView(cancelRecordButton)

            val spacer = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            }
            addView(spacer)

            caseModeButton = createToolbarPill("AA", textSecondary, keySpecialBg) {
                performTapHaptic(it)
                onToggleTitleCase()
            }
            addView(caseModeButton)

            speedButton = createToolbarPill("⚡ 1.0x", amberColor, "#2A200D".toColorInt()) {
                performTapHaptic(it)
                onCycleSpeed()
            }
            addView(speedButton)

            allMacrosToggleBtn = createToolbarPill("☰ 0", textPrimary, keySpecialBg) {
                performTapHaptic(it)
                showMacroDrawer = !showMacroDrawer
                syncDrawerVisibility()
            }
            addView(allMacrosToggleBtn)

            val switchImeBtn = createToolbarPill("⌨", textPrimary, keySpecialBg) {
                performTapHaptic(it)
                onSwitchIme()
            }
            addView(switchImeBtn)

            val openAppBtn = createToolbarPill("Studio", gboardOnAccent, cyanColor) {
                performTapHaptic(it)
                onOpenApp()
            }
            addView(openAppBtn)
        }
        return topBarLayout
    }

    private fun buildMacroStrip(): View {
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(2), 0, dp(2), dp(5))
            }
        }
        macroStripContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        scroll.addView(macroStripContainer)
        return scroll
    }

    private fun buildPlaybackBar(): View {
        playbackBar = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(emeraldDarkBg, dp(12).toFloat(), emeraldColor)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(2), 0, dp(2), dp(6))
            }
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        playbackLabel = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        topRow.addView(playbackLabel)

        pauseResumeButton = createToolbarPill("Pause", Color.WHITE, "#047857".toColorInt()) {
            performTapHaptic(it)
            onTogglePausePlayback()
        }
        topRow.addView(pauseResumeButton)

        stopPlaybackButton = createToolbarPill("Stop", Color.WHITE, coralDarkBg) {
            performTapHaptic(it)
            onStopPlayback()
        }
        topRow.addView(stopPlaybackButton)

        playbackBar.addView(topRow)

        playbackLiveTicker = TextView(context).apply {
            setTextColor("#A7F3D0".toColorInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
            setPadding(0, dp(3), 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        playbackBar.addView(playbackLiveTicker)

        playbackProgress = ProgressBar(
            context,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(4)
            ).apply {
                topMargin = dp(4)
            }
        }
        playbackBar.addView(playbackProgress)

        return playbackBar
    }

    private fun buildStatusBanner(): View {
        statusBanner = TextView(context).apply {
            setTextColor(cyanColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = roundedBg("#0E2433".toColorInt(), dp(8).toFloat(), cyanDarkBg)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(4), 0, dp(4), dp(4))
            }
        }
        return statusBanner
    }

    private fun buildSuggestionBar(): View {
        suggestionBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            background = roundedBg(keySpecialBg, dp(10).toFloat(), borderStroke)
            setPadding(dp(4), dp(2), dp(4), dp(2))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(34)
            ).apply {
                setMargins(dp(3), 0, dp(3), dp(4))
            }
        }
        return suggestionBar
    }

    fun currentSuggestionCaseMode(): SuggestionCaseMode {
        return when {
            !capitalizeEveryWord && shiftState == ShiftState.LOCKED -> SuggestionCaseMode.ALL_CAPS
            capitalizeEveryWord -> SuggestionCaseMode.TITLE_CASE
            shiftState != ShiftState.OFF -> SuggestionCaseMode.TITLE_CASE
            else -> SuggestionCaseMode.LOWERCASE
        }
    }

    fun updateSuggestions(prefix: String, suggestions: List<String>) {
        if (!::suggestionBar.isInitialized) return
        if (!wordSuggestionsEnabled || prefix.isEmpty() || suggestions.isEmpty()) {
            activeSuggestionPrefixLen = 0
            suggestionBar.removeAllViews()
            suggestionBar.visibility = View.GONE
            return
        }
        activeSuggestionPrefixLen = prefix.length
        suggestionBar.removeAllViews()
        suggestionBar.visibility = View.VISIBLE

        val barAlpha = if (hasCustomPhoto) (themeKeyOpacity * 255).toInt().coerceIn(80, 235) else 255
        val barBg = if (hasCustomPhoto) ColorUtils.setAlphaComponent(keySpecialBg, barAlpha) else keySpecialBg
        suggestionBar.background = roundedBg(barBg, dp(10).toFloat(), ColorUtils.setAlphaComponent(borderStroke, 180))

        suggestions.forEachIndexed { index, word ->
            if (index > 0) {
                suggestionBar.addView(View(context).apply {
                    setBackgroundColor(ColorUtils.setAlphaComponent(borderStroke, 190))
                    layoutParams = LinearLayout.LayoutParams(dp(1), dp(18))
                })
            }
            val chip = TextView(context).apply {
                text = word
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = if (index == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (index == 0) cyanColor else textPrimary)
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1f
                )
                setOnClickListener {
                    performTapHaptic(it)
                    onPickSuggestion(activeSuggestionPrefixLen, word)
                }
            }
            suggestionBar.addView(chip)
        }
    }

    private var bannerHideRunnable: Runnable? = null

    fun showTransientMessage(message: String) {
        if (!::statusBanner.isInitialized) return
        statusBanner.text = message
        statusBanner.visibility = View.VISIBLE
        bannerHideRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            if (::statusBanner.isInitialized) {
                statusBanner.visibility = View.GONE
            }
        }
        bannerHideRunnable = runnable
        mainHandler.postDelayed(runnable, 2200L)
    }

    fun updateMacros(macros: List<MacroItem>) {
        cachedMacros = macros
        if (::allMacrosToggleBtn.isInitialized) {
            allMacrosToggleBtn.text = if (showMacroDrawer) "⌨ Keys" else "☰ ${macros.size}"
        }
        renderMacroDrawerList()
        if (!::macroStripContainer.isInitialized) return
        macroStripContainer.removeAllViews()
        if (macros.isEmpty()) {
            val emptyHint = TextView(context).apply {
                text = "Tap ● REC above to record your first typing macro"
                setTextColor(textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(8), dp(6), dp(8), dp(6))
            }
            macroStripContainer.addView(emptyHint)
            return
        }

        macros.forEach { macro ->
            val prefix = if (macro.isPinned) "★ " else "▶ "
            val chip = TextView(context).apply {
                text = "$prefix${macro.title}"
                setTextColor(textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(170)
                background = roundedBg(
                    if (macro.isPinned) "#132B3A".toColorInt() else keySpecialBg,
                    dp(16).toFloat(),
                    if (macro.isPinned) cyanDarkBg else borderStroke
                )
                setPadding(dp(12), dp(7), dp(12), dp(7))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = dp(6)
                }
                setOnClickListener {
                    performTapHaptic(it)
                    onPlayMacro(macro)
                }
            }
            macroStripContainer.addView(chip)
        }
    }

    private fun buildMacroDrawerPanel(): View {
        macroDrawerPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(210)
            )
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val scroll = android.widget.ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }
        macroDrawerListContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(macroDrawerListContainer)
        macroDrawerPanel.addView(scroll)
        return macroDrawerPanel
    }

    private fun syncDrawerVisibility() {
        if (!::keysContainer.isInitialized || !::macroDrawerPanel.isInitialized) return
        if (showMacroDrawer) {
            keysContainer.visibility = View.GONE
            macroDrawerPanel.visibility = View.VISIBLE
            allMacrosToggleBtn.text = "⌨ Keys"
        } else {
            macroDrawerPanel.visibility = View.GONE
            keysContainer.visibility = View.VISIBLE
            allMacrosToggleBtn.text = "☰ ${cachedMacros.size}"
        }
    }

    private fun renderMacroDrawerList() {
        if (!::macroDrawerListContainer.isInitialized) return
        macroDrawerListContainer.removeAllViews()
        if (cachedMacros.isEmpty()) {
            val emptyTv = TextView(context).apply {
                text = "No saved recordings yet. Tap ● REC to start recording."
                setTextColor(textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setPadding(dp(12), dp(16), dp(12), dp(16))
            }
            macroDrawerListContainer.addView(emptyTv)
            return
        }
        cachedMacros.forEach { macro ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBg(keySpecialBg, dp(10).toFloat(), borderStroke)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(6)
                }
            }
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val titleTv = TextView(context).apply {
                text = (if (macro.isPinned) "★ " else "") + macro.title
                setTextColor(textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val subTv = TextView(context).apply {
                text = "${macro.keyCount} keys • ${macro.previewText.replace("\n", " ")}"
                setTextColor(textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            col.addView(titleTv)
            col.addView(subTv)
            row.addView(col)

            val playBtn = createToolbarPill("▶ Play", Color.WHITE, emeraldDarkBg) {
                performTapHaptic(it)
                showMacroDrawer = false
                syncDrawerVisibility()
                onPlayMacro(macro)
            }
            row.addView(playBtn)
            macroDrawerListContainer.addView(row)
        }
    }

    fun updateRecordingStatus(status: RecordingStatus) {
        if (!::recordButton.isInitialized) return
        if (status.isRecording) {
            recordButton.text = "■ End (${status.keyCount})"
            recordButton.setTextColor(Color.WHITE)
            recordButton.background = roundedBg(coralColor, dp(14).toFloat(), coralColor)
            pauseRecordButton.visibility = View.VISIBLE
            if (status.isPaused) {
                pauseRecordButton.text = "▶ Resume"
                pauseRecordButton.setTextColor(Color.WHITE)
                pauseRecordButton.background = roundedBg(emeraldDarkBg, dp(14).toFloat(), emeraldColor)
            } else {
                pauseRecordButton.text = "⏸ Pause"
                pauseRecordButton.setTextColor(amberColor)
                pauseRecordButton.background = roundedBg("#2A200D".toColorInt(), dp(14).toFloat(), amberColor)
            }
            cancelRecordButton.visibility = View.VISIBLE
        } else {
            recordButton.text = "● REC"
            recordButton.setTextColor(coralColor)
            recordButton.background = roundedBg("#25141A".toColorInt(), dp(14).toFloat(), coralDarkBg)
            pauseRecordButton.visibility = View.GONE
            cancelRecordButton.visibility = View.GONE
        }
    }

    fun updateSettings(settings: TypingSettings) {
        hapticEnabled = settings.hapticFeedback
        vibrationStrengthMs = settings.vibrationStrengthMs
        wordSuggestionsEnabled = settings.wordSuggestionsEnabled
        quietBackgroundMode = settings.quietBackgroundMode
        if (!wordSuggestionsEnabled && ::suggestionBar.isInitialized) {
            suggestionBar.visibility = View.GONE
        }
        if (quietBackgroundMode && ::playbackBar.isInitialized) {
            playbackBar.visibility = View.GONE
        }

        val titleCaseChanged = capitalizeEveryWord != settings.capitalizeEveryWord
        capitalizeEveryWord = settings.capitalizeEveryWord
        if (::caseModeButton.isInitialized) {
            if (capitalizeEveryWord) {
                caseModeButton.text = "Aa"
                caseModeButton.setTextColor(gboardOnAccent)
                caseModeButton.background = roundedBg(cyanColor, dp(14).toFloat(), cyanColor)
            } else {
                caseModeButton.text = "AA"
                caseModeButton.setTextColor(textSecondary)
                caseModeButton.background = roundedBg(keySpecialBg, dp(14).toFloat(), borderStroke)
            }
        }
        if (titleCaseChanged) {
            shiftState = if (capitalizeEveryWord) {
                if (isAtWordStart()) ShiftState.ONCE else ShiftState.OFF
            } else {
                ShiftState.LOCKED
            }
            if (::keysContainer.isInitialized) {
                renderKeys()
            }
        }

        val pathChanged = loadedThemePath != settings.customThemeImagePath
        val dimChanged = kotlin.math.abs(themeDimAlpha - settings.customThemeDimAlpha) > 0.01f
        val opacityChanged = kotlin.math.abs(themeKeyOpacity - settings.customThemeKeyOpacity) > 0.01f

        if (pathChanged) {
            val prevBmp = loadedThemeBitmap
            loadedThemePath = settings.customThemeImagePath
            loadedThemeBitmap = KeyboardThemeStorage.loadBitmap(loadedThemePath)
            if (prevBmp != null && prevBmp != loadedThemeBitmap) {
                // Keep old bitmap until background is swapped
                themeDimAlpha = settings.customThemeDimAlpha
                themeKeyOpacity = settings.customThemeKeyOpacity
                applyKeyboardTheme(reRenderKeys = true)
                prevBmp.recycle()
            } else {
                themeDimAlpha = settings.customThemeDimAlpha
                themeKeyOpacity = settings.customThemeKeyOpacity
                applyKeyboardTheme(reRenderKeys = true)
            }
        } else if (dimChanged || opacityChanged) {
            themeDimAlpha = settings.customThemeDimAlpha
            themeKeyOpacity = settings.customThemeKeyOpacity
            applyKeyboardTheme(reRenderKeys = opacityChanged)
        }

        if (!::speedButton.isInitialized) return
        speedButton.text = when (settings.speedMode) {
            SpeedMode.INSTANT -> "⚡ Instant"
            SpeedMode.FIXED_CPS -> "⚡ ${settings.fixedCps}cps"
            SpeedMode.RHYTHM -> {
                val formatted = if (settings.speedMultiplier % 1f == 0f) {
                    "${settings.speedMultiplier.toInt()}x"
                } else {
                    String.format("%.2gx", settings.speedMultiplier)
                }
                "⚡ $formatted"
            }
        }
    }

    fun syncTitleCaseShift() {
        if (!capitalizeEveryWord || shiftState == ShiftState.LOCKED) return
        val targetState = if (isAtWordStart()) ShiftState.ONCE else ShiftState.OFF
        if (shiftState != targetState) {
            shiftState = targetState
            if (::keysContainer.isInitialized) {
                syncAlphaCaseLabels()
            }
        }
    }

    private fun applyKeyboardTheme(reRenderKeys: Boolean) {
        if (!::rootLayout.isInitialized) return
        val bmp = loadedThemeBitmap
        if (bmp != null) {
            rootLayout.background = CenterCropThemeDrawable(bmp, themeDimAlpha)
            if (::topBarLayout.isInitialized) {
                val barAlpha = (themeKeyOpacity * 255).toInt().coerceIn(80, 235)
                topBarLayout.background = roundedBg(
                    ColorUtils.setAlphaComponent(toolbarBg, barAlpha),
                    dp(12).toFloat(),
                    ColorUtils.setAlphaComponent(borderStroke, 170)
                )
            }
        } else {
            if (isKeyboardDetached) {
                rootLayout.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(18).toFloat()
                    setColor(bgColor)
                    setStroke(dp(1.5f), cyanColor)
                }
            } else {
                rootLayout.setBackgroundColor(bgColor)
            }
            if (::topBarLayout.isInitialized) {
                topBarLayout.background = roundedBg(toolbarBg, dp(12).toFloat(), borderStroke)
            }
        }
        if (reRenderKeys && ::keysContainer.isInitialized) {
            renderKeys()
        }
    }

    fun updatePlaybackState(state: PlaybackState) {
        if (!::playbackBar.isInitialized) return
        if (!state.isPlaying) {
            playbackBar.visibility = View.GONE
            clearKeyHighlight()
            return
        }
        if (quietBackgroundMode) {
            playbackBar.visibility = View.GONE
            if (state.countdownSeconds == 0 && !state.isPaused) {
                highlightKey(state.activeKeyLabel)
            } else {
                clearKeyHighlight()
            }
            return
        }
        playbackBar.visibility = View.VISIBLE
        if (state.countdownSeconds > 0) {
            playbackLabel.text = "Starting \"${state.macroTitle}\" in ${state.countdownSeconds}s…"
            playbackLiveTicker.text = "Get ready…"
            playbackProgress.progress = 0
            clearKeyHighlight()
        } else {
            val loopInfo = when {
                state.totalLoops == 0 -> " [∞ Loop ${state.currentLoop}]"
                state.totalLoops > 1 -> " [Loop ${state.currentLoop}/${state.totalLoops}]"
                else -> ""
            }
            playbackLabel.text = if (state.isWaitingForTargetApp) {
                "Paused (switch back to chat)$loopInfo"
            } else {
                "Typing \"${state.macroTitle}\"$loopInfo (${state.currentStep}/${state.totalSteps})"
            }
            val keyBadge = when (state.activeKeyLabel) {
                "SPACE" -> "␣"
                "ENTER" -> "↵"
                "BACKSPACE" -> "⌫"
                "" -> "…"
                else -> state.activeKeyLabel
            }
            val wordPart = state.currentWord.ifEmpty { "…" }
            val tail = state.typedSoFar.replace("\n", "↵ ").takeLast(32)
            playbackLiveTicker.text = "[$keyBadge] Word: $wordPart  |  $tail"
            playbackProgress.progress = (state.progress * 100).toInt()
            highlightKey(state.activeKeyLabel)
        }
        pauseResumeButton.text = if (state.isPaused) "Resume" else "Pause"
    }

    private fun clearKeyHighlight() {
        val prevTag = lastHighlightedKeyTag ?: return
        val radius = dp(if (prevTag == "ENTER") 24f else 8f).toFloat()
        keyViewMap[prevTag]?.let { (tv, defaultBg) ->
            tv.background = keyCapBg(defaultBg, radius, borderStroke)
            tv.animate().cancel()
            tv.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(85L)
                .setInterpolator(pressInterpolator)
                .start()
        }
        lastHighlightedKeyTag = null
    }

    private fun highlightKey(activeKeyLabel: String) {
        clearKeyHighlight()
        if (activeKeyLabel.isEmpty()) return
        val normalized = when (activeKeyLabel) {
            "SPACE", "ENTER", "BACKSPACE" -> activeKeyLabel
            else -> activeKeyLabel.lowercase()
        }
        val radius = dp(if (normalized == "ENTER") 24f else 8f).toFloat()
        keyViewMap[normalized]?.let { (tv, _) ->
            tv.background = keyCapBg(emeraldDarkBg, radius, emeraldColor)
            tv.animate().cancel()
            tv.animate()
                .scaleX(1.06f)
                .scaleY(1.06f)
                .setDuration(55L)
                .setInterpolator(pressInterpolator)
                .start()
            lastHighlightedKeyTag = normalized
        }
    }

    fun updateEnterLabel(label: String) {
        if (enterLabel != label) {
            enterLabel = label
            if (::keysContainer.isInitialized) {
                renderKeys()
            }
        }
    }

    private fun syncAlphaCaseLabels() {
        if (currentLayer != KeyboardLayer.ALPHA || alphaCharKeys.isEmpty()) {
            renderKeys()
            return
        }
        val upper = shiftState != ShiftState.OFF
        alphaCharKeys.forEach { (tv, baseLower) ->
            val display = if (upper) baseLower.uppercase() else baseLower
            if (tv.text?.toString() != display) {
                tv.text = display
            }
            keyViewMap[baseLower] = tv to keyBg
        }
        shiftKeyView?.let { sv ->
            sv.text = when (shiftState) {
                ShiftState.OFF -> "⇧"
                ShiftState.ONCE -> "⬆"
                ShiftState.LOCKED -> "⇪ CAPS"
            }
            val shiftBg = if (shiftState == ShiftState.OFF) keySpecialBg else cyanDarkBg
            val shiftFg = if (shiftState == ShiftState.OFF) textSecondary else gboardOnAccent
            sv.setTextColor(shiftFg)
            sv.background = keyCapBg(shiftBg, dp(8f).toFloat(), borderStroke)
        }
        spaceKeyView?.text = when {
            shiftState == ShiftState.LOCKED -> "English (CAPS)"
            capitalizeEveryWord -> "English (Aa)"
            else -> "English"
        }
    }

    private fun renderKeys() {
        lastHighlightedKeyTag = null
        keyViewMap.clear()
        alphaCharKeys.clear()
        shiftKeyView = null
        spaceKeyView = null
        keysContainer.removeAllViews()
        when (currentLayer) {
            KeyboardLayer.ALPHA -> renderAlphaLayer()
            KeyboardLayer.SYMBOLS_1 -> renderSymbols1Layer()
            KeyboardLayer.SYMBOLS_2 -> renderSymbols2Layer()
        }
    }

    private fun renderAlphaLayer() {
        val upper = shiftState != ShiftState.OFF
        val row1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
            .map { if (upper) it.uppercase() else it }
        val row2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
            .map { if (upper) it.uppercase() else it }
        val row3 = listOf("z", "x", "c", "v", "b", "n", "m")
            .map { if (upper) it.uppercase() else it }

        keysContainer.addView(buildCharRow(row1))
        keysContainer.addView(buildCharRow(row2, sideWeight = 0.5f))

        val r3 = createKeyRow()
        val shiftLabel = when (shiftState) {
            ShiftState.OFF -> "⇧"
            ShiftState.ONCE -> "⬆"
            ShiftState.LOCKED -> "⇪ CAPS"
        }
        val shiftBg = if (shiftState == ShiftState.OFF) keySpecialBg else cyanDarkBg
        val shiftFg = if (shiftState == ShiftState.OFF) textSecondary else gboardOnAccent
        val shiftBtn = createActionKey(shiftLabel, 1.45f, shiftBg, shiftFg) {
            shiftState = if (capitalizeEveryWord) {
                when (shiftState) {
                    ShiftState.OFF -> ShiftState.ONCE
                    ShiftState.ONCE -> ShiftState.LOCKED
                    ShiftState.LOCKED -> ShiftState.OFF
                }
            } else {
                when (shiftState) {
                    ShiftState.LOCKED -> ShiftState.OFF
                    ShiftState.OFF -> ShiftState.LOCKED
                    ShiftState.ONCE -> ShiftState.LOCKED
                }
            }
            syncAlphaCaseLabels()
        } as TextView
        shiftKeyView = shiftBtn
        r3.addView(shiftBtn)
        row3.forEach { ch ->
            r3.addView(createCharKey(ch, 1f))
        }
        r3.addView(createBackspaceKey(1.45f))
        keysContainer.addView(r3)

        keysContainer.addView(buildBottomRow("?123") {
            currentLayer = KeyboardLayer.SYMBOLS_1
            renderKeys()
        })
    }

    private fun renderSymbols1Layer() {
        val row1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        val row2 = listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")
        val row3 = listOf("*", "\"", "'", ":", ";", "!", "?")

        keysContainer.addView(buildCharRow(row1))
        keysContainer.addView(buildCharRow(row2))

        val r3 = createKeyRow()
        r3.addView(createActionKey("=\\<", 1.45f, keySpecialBg, textSecondary) {
            currentLayer = KeyboardLayer.SYMBOLS_2
            renderKeys()
        })
        row3.forEach { ch -> r3.addView(createCharKey(ch, 1f)) }
        r3.addView(createBackspaceKey(1.45f))
        keysContainer.addView(r3)

        keysContainer.addView(buildBottomRow("ABC") {
            currentLayer = KeyboardLayer.ALPHA
            renderKeys()
        })
    }

    private fun renderSymbols2Layer() {
        val row1 = listOf("~", "`", "|", "^", "°", "=", "{", "}", "\\", "%")
        val row2 = listOf("₹", "€", "£", "¥", "•", "[", "]", "<", ">", "_")
        val row3 = listOf("©", "®", "™", "✓", "¿", "¡", "—")

        keysContainer.addView(buildCharRow(row1))
        keysContainer.addView(buildCharRow(row2))

        val r3 = createKeyRow()
        r3.addView(createActionKey("123", 1.45f, keySpecialBg, textSecondary) {
            currentLayer = KeyboardLayer.SYMBOLS_1
            renderKeys()
        })
        row3.forEach { ch -> r3.addView(createCharKey(ch, 1f)) }
        r3.addView(createBackspaceKey(1.45f))
        keysContainer.addView(r3)

        keysContainer.addView(buildBottomRow("ABC") {
            currentLayer = KeyboardLayer.ALPHA
            renderKeys()
        })
    }

    private fun buildBottomRow(layerLabel: String, onLayerSwitch: () -> Unit): LinearLayout {
        val row = createKeyRow()
        row.addView(createActionKey(layerLabel, 1.5f, keySpecialBg, textSecondary, cornerRadiusDp = 24f, onLayerSwitch))
        row.addView(createCharKey(",", 0.9f, bgColor = keySpecialBg))
        val spaceLabel = when {
            shiftState == ShiftState.LOCKED -> "English (CAPS)"
            capitalizeEveryWord -> "English (Aa)"
            else -> "English"
        }
        val spaceKey = createActionKey(spaceLabel, 4.2f, keyBg, textSecondary) {
            onSpace()
            if (capitalizeEveryWord && shiftState != ShiftState.LOCKED) {
                shiftState = ShiftState.ONCE
                syncAlphaCaseLabels()
            }
        } as TextView
        spaceKey.typeface = Typeface.DEFAULT
        spaceKey.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        spaceKeyView = spaceKey
        keyViewMap["SPACE"] = spaceKey to keyBg
        row.addView(spaceKey)
        row.addView(createCharKey(".", 0.9f, bgColor = keySpecialBg))
        val enterKey = createActionKey(enterLabel, 1.7f, cyanDarkBg, gboardOnAccent, cornerRadiusDp = 24f) {
            onEnter()
            if (capitalizeEveryWord && shiftState != ShiftState.LOCKED) {
                shiftState = ShiftState.ONCE
                syncAlphaCaseLabels()
            }
        } as TextView
        keyViewMap["ENTER"] = enterKey to cyanDarkBg
        row.addView(enterKey)
        return row
    }

    private fun buildCharRow(chars: List<String>, sideWeight: Float = 0f): LinearLayout {
        val row = createKeyRow()
        if (sideWeight > 0f) {
            row.addView(View(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(46), sideWeight)
            })
        }
        chars.forEach { ch ->
            row.addView(createCharKey(ch, 1f))
        }
        if (sideWeight > 0f) {
            row.addView(View(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(46), sideWeight)
            })
        }
        return row
    }

    private fun createKeyRow(): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(5)
            }
        }
    }

    private fun animateKeyDown(v: View) {
        v.animate().cancel()
        v.animate()
            .scaleX(0.92f)
            .scaleY(0.92f)
            .alpha(0.94f)
            .setDuration(35L)
            .setInterpolator(pressInterpolator)
            .start()
    }

    private fun animateKeyUp(v: View) {
        v.animate().cancel()
        v.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(110L)
            .setInterpolator(releaseInterpolator)
            .start()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createCharKey(charLabel: String, weight: Float, bgColor: Int = keyBg): View {
        val baseLower = charLabel.lowercase()
        return TextView(context).apply {
            text = charLabel
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT
            gravity = Gravity.CENTER
            background = keyCapBg(bgColor, dp(8).toFloat(), borderStroke)
            layoutParams = LinearLayout.LayoutParams(0, dp(47), weight).apply {
                setMargins(dp(2.5f), 0, dp(2.5f), 0)
            }
            keyViewMap[baseLower] = this to bgColor
            if (currentLayer == KeyboardLayer.ALPHA && charLabel.length == 1 && charLabel[0].isLetter()) {
                alphaCharKeys.add(this to baseLower)
            }
            var isKeyPressed = false
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        isKeyPressed = true
                        v.background = roundedBg(keyPressedBg, dp(8).toFloat(), cyanColor)
                        animateKeyDown(v)
                        performTapHaptic(v)
                    }
                    MotionEvent.ACTION_UP -> {
                        v.background = keyCapBg(bgColor, dp(8).toFloat(), borderStroke)
                        animateKeyUp(v)
                        if (!isKeyPressed) return@setOnTouchListener true
                        isKeyPressed = false
                        val activeChar = (v as? TextView)?.text?.toString() ?: charLabel
                        onChar(activeChar)
                        if (capitalizeEveryWord && shiftState != ShiftState.LOCKED) {
                            if (activeChar.isNotEmpty() && activeChar[0].isLetter() && shiftState == ShiftState.ONCE) {
                                shiftState = ShiftState.OFF
                                syncAlphaCaseLabels()
                            } else if (activeChar == "(" || activeChar == "\"" || activeChar == "/") {
                                shiftState = ShiftState.ONCE
                                syncAlphaCaseLabels()
                            }
                        } else if (shiftState == ShiftState.ONCE) {
                            shiftState = ShiftState.OFF
                            syncAlphaCaseLabels()
                        }
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        isKeyPressed = false
                        v.background = keyCapBg(bgColor, dp(8).toFloat(), borderStroke)
                        animateKeyUp(v)
                    }
                }
                true
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createActionKey(
        label: String,
        weight: Float,
        bg: Int,
        fg: Int,
        cornerRadiusDp: Float = 8f,
        onClick: () -> Unit
    ): View {
        return TextView(context).apply {
            text = label
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (label.length > 2) 11.5f else 17f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = keyCapBg(bg, dp(cornerRadiusDp).toFloat(), borderStroke)
            layoutParams = LinearLayout.LayoutParams(0, dp(47), weight).apply {
                setMargins(dp(2.5f), 0, dp(2.5f), 0)
            }
            var isKeyPressed = false
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        isKeyPressed = true
                        v.background = roundedBg(keyPressedBg, dp(cornerRadiusDp).toFloat(), cyanColor)
                        animateKeyDown(v)
                        performTapHaptic(v)
                    }
                    MotionEvent.ACTION_UP -> {
                        v.background = keyCapBg(bg, dp(cornerRadiusDp).toFloat(), borderStroke)
                        animateKeyUp(v)
                        if (!isKeyPressed) return@setOnTouchListener true
                        isKeyPressed = false
                        onClick()
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        isKeyPressed = false
                        v.background = keyCapBg(bg, dp(cornerRadiusDp).toFloat(), borderStroke)
                        animateKeyUp(v)
                    }
                }
                true
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createBackspaceKey(weight: Float): View {
        return TextView(context).apply {
            text = "⌫"
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            gravity = Gravity.CENTER
            background = keyCapBg(keySpecialBg, dp(8).toFloat(), borderStroke)
            layoutParams = LinearLayout.LayoutParams(0, dp(47), weight).apply {
                setMargins(dp(2.5f), 0, dp(2.5f), 0)
            }
            keyViewMap["BACKSPACE"] = this to keySpecialBg
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.background = roundedBg(keyPressedBg, dp(8).toFloat(), coralColor)
                        animateKeyDown(v)
                        performTapHaptic(v)
                        onBackspace()
                        startBackspaceRepeat(v)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.background = keyCapBg(keySpecialBg, dp(8).toFloat(), borderStroke)
                        animateKeyUp(v)
                        stopBackspaceRepeat()
                        syncTitleCaseShift()
                    }
                }
                true
            }
        }
    }

    private fun startBackspaceRepeat(view: View) {
        stopBackspaceRepeat()
        val runnable = object : Runnable {
            override fun run() {
                performTapHaptic(view)
                onBackspace()
                syncTitleCaseShift()
                repeatHandler.postDelayed(this, 65L)
            }
        }
        backspaceRunnable = runnable
        repeatHandler.postDelayed(runnable, 380L)
    }

    private fun stopBackspaceRepeat() {
        backspaceRunnable?.let { repeatHandler.removeCallbacks(it) }
        backspaceRunnable = null
    }

    private fun createToolbarPill(
        label: String,
        fg: Int,
        bg: Int,
        onClick: (View) -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            background = roundedBg(bg, dp(14).toFloat(), borderStroke)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(5)
            }
            setOnClickListener { onClick(it) }
        }
    }

    private fun performTapHaptic(view: View) {
        KeyboardHaptics.vibrateKey(context, view, hapticEnabled, vibrationStrengthMs)
    }

    private fun roundedBg(fillColor: Int, radiusPx: Float, strokeColor: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            setStroke(dp(1), strokeColor)
        }
    }

    private fun keyCapBg(fillColor: Int, radiusPx: Float, strokeColor: Int): Drawable {
        if (hasCustomPhoto) {
            val alphaInt = (themeKeyOpacity * 255).toInt().coerceIn(55, 245)
            return GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(ColorUtils.setAlphaComponent(fillColor, alphaInt))
            }
        }
        val shadow = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(keyShadowBg)
        }
        val face = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
        }
        return LayerDrawable(arrayOf(shadow, face)).apply {
            setLayerInset(1, 0, 0, 0, dp(1.5f))
        }
    }

    private fun dp(value: Int): Int = (value * density).toInt()
    private fun dp(value: Float): Int = (value * density).toInt()

    private class CenterCropThemeDrawable(
        private val bitmap: Bitmap,
        private val dimAlpha: Float
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val scrimPaint = Paint()
        private val dstRect = RectF()

        override fun draw(canvas: Canvas) {
            if (bitmap.isRecycled) return
            val bw = bitmap.width.toFloat()
            val bh = bitmap.height.toFloat()
            val vw = bounds.width().toFloat()
            val vh = bounds.height().toFloat()
            if (bw <= 0f || bh <= 0f || vw <= 0f || vh <= 0f) return

            val scale = maxOf(vw / bw, vh / bh)
            val scaledW = bw * scale
            val scaledH = bh * scale
            val left = bounds.left + (vw - scaledW) / 2f
            val top = bounds.top + (vh - scaledH) / 2f
            dstRect.set(left, top, left + scaledW, top + scaledH)

            canvas.save()
            canvas.clipRect(bounds)
            canvas.drawBitmap(bitmap, null, dstRect, paint)
            if (dimAlpha > 0f) {
                scrimPaint.color = Color.argb(
                    (dimAlpha.coerceIn(0f, 0.92f) * 255).toInt(),
                    8,
                    6,
                    18
                )
                canvas.drawRect(bounds, scrimPaint)
            }
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
