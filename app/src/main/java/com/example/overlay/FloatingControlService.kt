package com.example.overlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.graphics.toColorInt
import com.example.KeyFlowApp
import com.example.MainActivity
import com.example.R
import com.example.data.model.MacroItem
import com.example.data.model.SpeedMode
import com.example.data.model.TypingSettings
import com.example.data.repository.MacroRepository
import com.example.domain.PlaybackState
import com.example.domain.RecordingStatus
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingControlService : Service() {

    companion object {
        const val ACTION_START = "com.example.action.START_FLOATING_BAR"
        const val ACTION_STOP = "com.example.action.STOP_FLOATING_BAR"
        private const val CHANNEL_ID = "keyflow_floating_bar_channel"
        private const val NOTIFICATION_ID = 4107
    }

    private val crashShield = CoroutineExceptionHandler { _, _ -> }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + crashShield)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private lateinit var layoutParams: WindowManager.LayoutParams

    private val appContainer by lazy { (application as KeyFlowApp).container }
    private var latestMacros: List<MacroItem> = emptyList()
    private var latestSettings: TypingSettings = TypingSettings()
    private var latestRecording: RecordingStatus = RecordingStatus()
    private var latestPlayback: PlaybackState = PlaybackState()

    private var isCollapsed = false
    private var isListExpanded = false

    private lateinit var expandedBarContainer: LinearLayout
    private lateinit var collapsedPill: TextView
    private lateinit var recordBtn: TextView
    private lateinit var pauseRecBtn: TextView
    private lateinit var cancelRecBtn: TextView
    private lateinit var speedBtn: TextView
    private lateinit var listToggleBtn: TextView
    private lateinit var playbackStrip: LinearLayout
    private lateinit var playbackStatusText: TextView
    private lateinit var playbackPauseBtn: TextView
    private lateinit var playbackStopBtn: TextView
    private lateinit var listPanel: LinearLayout
    private lateinit var listItemsContainer: LinearLayout
    private lateinit var hintTextView: TextView

    private var hintHideRunnable: Runnable? = null

    private val density by lazy { resources.displayMetrics.density }
    private val surfaceBg = "#0F172A".toColorInt()
    private val cardBg = "#1E293B".toColorInt()
    private val strokeColor = "#334155".toColorInt()
    private val cyanColor = "#22D3EE".toColorInt()
    private val cyanBg = "#084C5C".toColorInt()
    private val coralColor = "#FF5A5F".toColorInt()
    private val coralBg = "#4A1820".toColorInt()
    private val emeraldColor = "#10B981".toColorInt()
    private val emeraldBg = "#064E3B".toColorInt()
    private val amberColor = "#F59E0B".toColorInt()
    private val amberBg = "#3A280A".toColorInt()
    private val textPrimary = "#F8FAFC".toColorInt()
    private val textSecondary = "#94A3B8".toColorInt()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (com.example.domain.VersionGate.isCurrentAppBanned(this) ||
            !com.example.domain.VersionGate.isFloatingBarRemotelyAllowed(this)
        ) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground()
        if (overlayView == null) {
            createAndAttachOverlay()
            observeAppState()
        }
        appContainer.isFloatingBarRunning.value = true
        return START_STICKY
    }

    private fun startAsForeground() {
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "KeyFlow Floating Control Bar",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows quick macro record and playback controls across apps"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, FloatingControlService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("KeyFlow Floating Control Bar")
            .setContentText("Tap controls on screen to record or replay typing")
            .setContentIntent(openIntent)
            .addAction(0, "Open Studio", openIntent)
            .addAction(0, "Hide Bar", stopIntent)
            .setOngoing(true)
            .build()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createAndAttachOverlay() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(96)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(surfaceBg, dp(16).toFloat(), strokeColor)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            elevation = dp(8).toFloat()
        }

        // Collapsed mini pill (shown when minimized)
        collapsedPill = TextView(this).apply {
            text = "⌨ KeyFlow"
            setTextColor(cyanColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(5), dp(8), dp(5))
            visibility = View.GONE
            setOnClickListener {
                isCollapsed = false
                syncVisibilityState()
            }
        }
        attachDragListener(collapsedPill)
        root.addView(collapsedPill)

        expandedBarContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Compact Top Control Bar
        val barRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val dragGrip = TextView(this).apply {
            text = "⠿"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(dp(4), dp(4), dp(8), dp(4))
        }
        attachDragListener(dragGrip)
        barRow.addView(dragGrip)

        recordBtn = createPill("● REC", coralColor, coralBg) {
            handleRecordStartOrEnd()
        }
        barRow.addView(recordBtn)

        pauseRecBtn = createPill("⏸", amberColor, amberBg) {
            appContainer.imeRecorder.togglePause()
            val paused = appContainer.imeRecorder.status.value.isPaused
            showHint(if (paused) "Recording paused" else "Recording resumed")
        }.apply { visibility = View.GONE }
        barRow.addView(pauseRecBtn)

        cancelRecBtn = createPill("✕", textSecondary, cardBg) {
            appContainer.imeRecorder.cancel()
            showHint("Recording discarded")
        }.apply { visibility = View.GONE }
        barRow.addView(cancelRecBtn)

        speedBtn = createPill("⚡1x", amberColor, amberBg) {
            serviceScope.launch {
                val updated = appContainer.settingsRepository.cycleQuickSpeed(latestSettings)
                latestSettings = updated
                renderSettings()
            }
        }
        barRow.addView(speedBtn)

        listToggleBtn = createPill("☰ 0", cyanColor, cyanBg) {
            isListExpanded = !isListExpanded
            syncVisibilityState()
        }
        barRow.addView(listToggleBtn)

        val collapseBtn = createPill("—", textSecondary, cardBg) {
            isCollapsed = true
            isListExpanded = false
            syncVisibilityState()
        }
        barRow.addView(collapseBtn)

        val closeBtn = createPill("✕", textSecondary, cardBg) {
            stopSelf()
        }.apply {
            (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = 0
        }
        barRow.addView(closeBtn)

        expandedBarContainer.addView(barRow)

        // Live Playback Strip (shown when playing)
        playbackStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(emeraldBg, dp(10).toFloat(), emeraldColor)
            setPadding(dp(8), dp(5), dp(8), dp(5))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(5)
            }
        }
        playbackStatusText = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        playbackStrip.addView(playbackStatusText)

        playbackPauseBtn = createPill("Pause", Color.WHITE, "#047857".toColorInt()) {
            appContainer.imePlaybackEngine.togglePause()
        }
        playbackStrip.addView(playbackPauseBtn)

        playbackStopBtn = createPill("Stop", Color.WHITE, coralBg) {
            appContainer.imePlaybackEngine.stop()
        }.apply {
            (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = 0
        }
        playbackStrip.addView(playbackStopBtn)
        expandedBarContainer.addView(playbackStrip)

        // Transient Hint Strip
        hintTextView = TextView(this).apply {
            setTextColor(cyanColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(4), dp(4), dp(4), dp(2))
            visibility = View.GONE
        }
        expandedBarContainer.addView(hintTextView)

        // Expandable All Recordings List Panel
        listPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#090F1D".toColorInt(), dp(12).toFloat(), strokeColor)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                dp(290),
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(6)
            }
        }

        val listHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(2), dp(6))
        }
        val listTitle = TextView(this).apply {
            text = "All Saved Recordings"
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        listHeader.addView(listTitle)

        val openAppBtn = createPill("Open App", cyanColor, cyanBg) {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(intent)
        }.apply {
            (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = 0
        }
        listHeader.addView(openAppBtn)
        listPanel.addView(listHeader)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(210)
            )
        }
        listItemsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(listItemsContainer)
        listPanel.addView(scroll)

        expandedBarContainer.addView(listPanel)
        root.addView(expandedBarContainer)

        overlayView = root
        windowManager?.addView(root, layoutParams)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragListener(target: View) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        target.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 6 || abs(dy) > 6) moved = true
                    layoutParams.x = initialX + dx
                    layoutParams.y = initialY + dy
                    overlayView?.let { windowManager?.updateViewLayout(it, layoutParams) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved && v === collapsedPill) {
                        v.performClick()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun observeAppState() {
        serviceScope.launch {
            appContainer.macroRepository.macros.collectLatest { macros ->
                latestMacros = macros
                renderMacroList()
            }
        }
        serviceScope.launch {
            appContainer.settingsRepository.settingsFlow.collectLatest { settings ->
                latestSettings = settings
                renderSettings()
            }
        }
        serviceScope.launch {
            appContainer.imeRecorder.status.collectLatest { status ->
                latestRecording = status
                renderRecordingStatus()
            }
        }
        serviceScope.launch {
            appContainer.imePlaybackEngine.state.collectLatest { playback ->
                latestPlayback = playback
                renderPlaybackStatus()
            }
        }
    }

    private fun handleRecordStartOrEnd() {
        val recorder = appContainer.imeRecorder
        if (!recorder.status.value.isRecording) {
            appContainer.imePlaybackEngine.stop()
            recorder.start()
            showHint("Recording started — type on KeyFlow keyboard")
        } else {
            val actions = recorder.stop()
            if (actions.isEmpty()) {
                showHint("Nothing typed yet")
                return
            }
            serviceScope.launch {
                val preview = com.example.data.repository.KeyActionCodec.simulateOutputText(actions)
                val title = MacroRepository.suggestTitle(preview, actions.size)
                appContainer.macroRepository.saveRecordedMacro(title = title, actions = actions)
                showHint("Saved \"$title\" (${actions.size} keys)")
            }
        }
    }

    private fun handlePlayMacro(macro: MacroItem) {
        if (latestRecording.isRecording) {
            showHint("End or discard recording before playing")
            return
        }
        isListExpanded = false
        if (latestSettings.quietBackgroundMode) {
            isCollapsed = true
        }
        syncVisibilityState()
        appContainer.requestPlayMacro(macro)
        if (!appContainer.isImeWindowVisible.value && !latestSettings.quietBackgroundMode) {
            showHint("Playing \"${macro.title}\" (make sure a text box & KeyFlow keyboard are active)")
        }
    }

    private fun renderRecordingStatus() {
        if (!::recordBtn.isInitialized) return
        if (latestRecording.isRecording) {
            recordBtn.text = "■ End (${latestRecording.keyCount})"
            recordBtn.setTextColor(Color.WHITE)
            recordBtn.background = roundedBg(coralColor, dp(12).toFloat(), coralColor)
            pauseRecBtn.visibility = View.VISIBLE
            if (latestRecording.isPaused) {
                pauseRecBtn.text = "▶"
                pauseRecBtn.setTextColor(Color.WHITE)
                pauseRecBtn.background = roundedBg(emeraldBg, dp(12).toFloat(), emeraldColor)
            } else {
                pauseRecBtn.text = "⏸"
                pauseRecBtn.setTextColor(amberColor)
                pauseRecBtn.background = roundedBg(amberBg, dp(12).toFloat(), amberColor)
            }
            cancelRecBtn.visibility = View.VISIBLE
        } else {
            recordBtn.text = "● REC"
            recordBtn.setTextColor(coralColor)
            recordBtn.background = roundedBg(coralBg, dp(12).toFloat(), coralColor)
            pauseRecBtn.visibility = View.GONE
            cancelRecBtn.visibility = View.GONE
        }
    }

    private fun renderSettings() {
        if (!::speedBtn.isInitialized) return
        speedBtn.text = when (latestSettings.speedMode) {
            SpeedMode.INSTANT -> "⚡Max"
            SpeedMode.FIXED_CPS -> "⚡${latestSettings.fixedCps}"
            SpeedMode.RHYTHM -> {
                val f = if (latestSettings.speedMultiplier % 1f == 0f) {
                    "${latestSettings.speedMultiplier.toInt()}x"
                } else {
                    String.format("%.2gx", latestSettings.speedMultiplier)
                }
                "⚡$f"
            }
        }
    }

    private fun renderPlaybackStatus() {
        if (!::playbackStrip.isInitialized) return
        if (!latestPlayback.isPlaying) {
            playbackStrip.visibility = View.GONE
            return
        }
        if (latestSettings.quietBackgroundMode && !isCollapsed) {
            isCollapsed = true
            isListExpanded = false
            syncVisibilityState()
        }
        playbackStrip.visibility = View.VISIBLE
        playbackStatusText.text = when {
            latestPlayback.isWaitingForTargetApp -> "⏸ Waiting for chat…"
            latestPlayback.countdownSeconds > 0 -> "Starting in ${latestPlayback.countdownSeconds}s…"
            else -> {
                val loopTag = if (latestPlayback.totalLoops == 0) "∞${latestPlayback.currentLoop} " else ""
                val word = latestPlayback.currentWord.ifEmpty { "…" }
                "▶ $loopTag$word (${latestPlayback.currentStep}/${latestPlayback.totalSteps})"
            }
        }
        playbackPauseBtn.text = if (latestPlayback.isPaused) "Resume" else "Pause"
    }

    private fun renderMacroList() {
        if (!::listToggleBtn.isInitialized || !::listItemsContainer.isInitialized) return
        listToggleBtn.text = "☰ ${latestMacros.size}"
        listItemsContainer.removeAllViews()

        if (latestMacros.isEmpty()) {
            val emptyTv = TextView(this).apply {
                text = "No recordings yet. Tap ● REC to record typing."
                setTextColor(textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(6), dp(12), dp(6), dp(12))
            }
            listItemsContainer.addView(emptyTv)
            return
        }

        latestMacros.forEach { macro ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBg(cardBg, dp(10).toFloat(), strokeColor)
                setPadding(dp(8), dp(7), dp(8), dp(7))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(6)
                }
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val titleTv = TextView(this).apply {
                val star = if (macro.isPinned) "★ " else ""
                text = "$star${macro.title}"
                setTextColor(textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val metaTv = TextView(this).apply {
                text = "${macro.keyCount} keys • ${macro.previewText.replace("\n", " ")}"
                setTextColor(textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            textCol.addView(titleTv)
            textCol.addView(metaTv)
            row.addView(textCol)

            val playBtn = createPill("▶ Play", Color.WHITE, emeraldBg) {
                handlePlayMacro(macro)
            }.apply {
                (layoutParams as? LinearLayout.LayoutParams)?.marginEnd = 0
                (layoutParams as? LinearLayout.LayoutParams)?.marginStart = dp(6)
            }
            row.addView(playBtn)

            listItemsContainer.addView(row)
        }
    }

    private fun syncVisibilityState() {
        if (!::expandedBarContainer.isInitialized) return
        if (isCollapsed) {
            expandedBarContainer.visibility = View.GONE
            collapsedPill.visibility = View.VISIBLE
        } else {
            collapsedPill.visibility = View.GONE
            expandedBarContainer.visibility = View.VISIBLE
            listPanel.visibility = if (isListExpanded) View.VISIBLE else View.GONE
        }
    }

    private fun showHint(message: String) {
        if (!::hintTextView.isInitialized) return
        hintTextView.text = message
        hintTextView.visibility = View.VISIBLE
        hintHideRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            if (::hintTextView.isInitialized) {
                hintTextView.visibility = View.GONE
            }
        }
        hintHideRunnable = r
        mainHandler.postDelayed(r, 2600L)
    }

    private fun createPill(
        label: String,
        fg: Int,
        bg: Int,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            background = roundedBg(bg, dp(12).toFloat(), strokeColor)
            setPadding(dp(8), dp(5), dp(8), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(5)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun roundedBg(fillColor: Int, radiusPx: Float, stroke: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            setStroke(dp(1), stroke)
        }
    }

    private fun dp(value: Int): Int = (value * density).toInt()

    override fun onDestroy() {
        appContainer.isFloatingBarRunning.value = false
        hintHideRunnable?.let { mainHandler.removeCallbacks(it) }
        overlayView?.let {
            runCatching { windowManager?.removeView(it) }
        }
        overlayView = null
        serviceScope.cancel()
        super.onDestroy()
    }
}
