package com.example.overlay

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.RavanApplication
import com.example.core.CommandParser
import com.example.screen.ScreenShareStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

object OverlayStateHolder {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _lastWidthFraction = MutableStateFlow(0.94f)
    val lastWidthFraction: StateFlow<Float> = _lastWidthFraction.asStateFlow()

    private val _lastHeightDp = MutableStateFlow(275)
    val lastHeightDp: StateFlow<Int> = _lastHeightDp.asStateFlow()

    private val _statusMessage = MutableStateFlow("")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    fun setRunning(running: Boolean, message: String = "") {
        _isRunning.value = running
        if (message.isNotBlank()) _statusMessage.value = message
    }

    fun updateSize(widthFraction: Float, heightDp: Int) {
        _lastWidthFraction.value = widthFraction.coerceIn(0.68f, 1.0f)
        _lastHeightDp.value = heightDp.coerceIn(200, 620)
    }
}

/**
 * Real system-level resizable Floating RAVAN Panel (WindowManager overlay).
 * - Appears over other apps ONLY after explicit user grant ("Display over other apps").
 * - Runs on-device wake-phrase detection (default: "hey dude") inside a visible microphone
 *   foreground service with a persistent Stop notification.
 * - Auto-stops immediately when screen turns off.
 * - Strictly zero-network and NEVER shows saved chats, memory, or documents over other apps.
 * - Supports dragging to move, dragging the top bar to resize height, dragging the bottom-right
 *   grip to resize both width & height, and quick S / M / L size presets.
 */
class RavanOverlayService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var panelView: View? = null
    private var bubbleView: View? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var statusTextView: TextView? = null
    private var liveScreenStatusView: TextView? = null
    private var chatScrollView: ScrollView? = null
    private var chatContainer: LinearLayout? = null
    private var inputEditText: EditText? = null
    private var shareActionLabel: TextView? = null
    private var isExpanded = false
    private var isFocusableForKeyboard = false

    private var wakePhrase: String = "hey dude"
    private var panelWidthPx: Int = 0
    private var panelHeightPx: Int = 0
    private var screenOffRegistered = false
    private var isStopping = false
    private var overlayScope: CoroutineScope? = null
    private val liveChatEntries = ArrayDeque<Pair<Boolean, String>>()

    private var speechRecognizer: SpeechRecognizer? = null
    private var wakeLoopActive = false
    private var restartScheduled = false
    private var consecutiveFailures = 0
    private var manualStop = false
    private var wakeTriggered = false
    private var wakeChimePlayed = false
    private var commandRetries = 0

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                stopAllAndSelf("Overlay & wake mic stopped because screen turned off.")
            }
        }
    }

    private val restartWakeRunnable = Runnable {
        restartScheduled = false
        if (wakeLoopActive && !isExpanded && !manualStop) {
            startSingleWakeListen()
        }
    }

    private val autoCommandListenRunnable = Runnable {
        if (isExpanded && !manualStop) {
            commandRetries = 0
            startSingleCommandListen()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        val dm = resources.displayMetrics
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedWidthFrac = prefs.getFloat(KEY_WIDTH_FRAC, 0.94f).coerceIn(0.68f, 1.0f)
        val savedHeightDp = prefs.getInt(KEY_HEIGHT_DP, 275).coerceIn(210, 560)
        panelWidthPx = (dm.widthPixels * savedWidthFrac).toInt().coerceIn(dp(260), dm.widthPixels - dp(12))
        panelHeightPx = dp(savedHeightDp).coerceIn(dp(210), (dm.heightPixels * 0.78f).toInt())
        OverlayStateHolder.updateSize(savedWidthFrac, savedHeightDp)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopAllAndSelf("Floating panel stopped.")
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_STOP -> {
                stopAllAndSelf("Floating panel stopped.")
                return START_NOT_STICKY
            }
            ACTION_EXPAND -> {
                if (panelView != null || bubbleView != null) {
                    expandPanel("Panel opened")
                } else {
                    stopAllAndSelf("Floating panel stopped.")
                }
                return START_NOT_STICKY
            }
            ACTION_UPDATE_WAKE -> {
                intent.getStringExtra(EXTRA_WAKE_PHRASE)?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let {
                    wakePhrase = it
                }
                updateStatusLabel(if (wakeLoopActive) "Listening for \"$wakePhrase\"" else "Standby")
                return START_NOT_STICKY
            }
            ACTION_START -> {
                isStopping = false
                intent.getStringExtra(EXTRA_WAKE_PHRASE)?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let {
                    wakePhrase = it
                }
                val startExpanded = intent.getBooleanExtra(EXTRA_START_EXPANDED, true)
                val hasOverlayPerm = Settings.canDrawOverlays(this)
                val hasMicPerm = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED

                if (!hasOverlayPerm) {
                    OverlayStateHolder.setRunning(false, "Allow 'Display over other apps' first.")
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                if (!hasMicPerm) {
                    OverlayStateHolder.setRunning(false, "Allow Microphone permission first.")
                    stopSelf(startId)
                    return START_NOT_STICKY
                }

                startForegroundSafe()
                registerScreenOffWatcher()
                ensureOverlayViews()
                startObservingLiveScreen()
                OverlayStateHolder.setRunning(true, "Floating panel active for \"$wakePhrase\".")

                manualStop = false
                if (startExpanded) {
                    expandPanel("Standby • Say \"$wakePhrase\" when minimized")
                } else {
                    collapseToBubble(resumeWake = true)
                }
            }
            else -> {
                stopAllAndSelf("Floating panel stopped.")
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopAllAndSelf("Floating panel paused due to Android background limit.")
    }

    private fun startForegroundSafe() {
        ensureNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

    private fun ensureOverlayViews() {
        if (bubbleView == null) {
            bubbleView = buildBubbleView()
            val dm = resources.displayMetrics
            bubbleParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = dm.widthPixels - dp(160)
                y = dp(180)
            }
        }

        if (panelView == null) {
            panelView = buildPanelView()
            val dm = resources.displayMetrics
            panelParams = WindowManager.LayoutParams(
                panelWidthPx,
                panelHeightPx,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = ((dm.widthPixels - panelWidthPx) / 2).coerceAtLeast(dp(6))
                y = (dm.heightPixels - panelHeightPx - dp(72)).coerceAtLeast(dp(48))
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            }
        }
    }

    private fun buildBubbleView(): View {
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = roundedRect(
                fillColor = Color.parseColor("#E60D1930"),
                strokeColor = Color.parseColor("#FF22DCFF"),
                strokeWidthPx = dp(1.5f),
                radiusPx = dp(28).toFloat()
            )
            elevation = dp(8).toFloat()
        }

        val dot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(8) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF34D399"))
            }
        }
        val label = TextView(this).apply {
            text = "RAVAN"
            setTextColor(Color.parseColor("#FFF8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
        }
        pill.addView(dot)
        pill.addView(label)

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false

        pill.setOnTouchListener { _, event ->
            val lp = bubbleParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) moved = true
                    lp.x = startX + dx
                    lp.y = startY + dy
                    safeUpdateViewLayout(pill, lp)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        expandPanel("Standby")
                    }
                    true
                }
                else -> false
            }
        }
        return pill
    }

    private fun buildPanelView(): View {
        val root = FrameLayout(this).apply {
            background = roundedRect(
                fillColor = Color.parseColor("#F50A1426"),
                strokeColor = Color.parseColor("#CC22DCFF"),
                strokeWidthPx = dp(1.5f),
                radiusPx = dp(24).toFloat()
            )
            elevation = dp(12).toFloat()
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(dp(14), dp(8), dp(14), dp(10))
        }

        // 1. Top drag handle for vertical height resizing
        val topHandleHit = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(22)
            )
            contentDescription = "Drag to resize panel height"
        }
        val handleBar = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(44), dp(4), Gravity.CENTER)
            background = roundedRect(
                fillColor = Color.parseColor("#9922DCFF"),
                strokeColor = Color.TRANSPARENT,
                strokeWidthPx = 0,
                radiusPx = dp(4).toFloat()
            )
        }
        topHandleHit.addView(handleBar)
        attachTopResizeHandle(topHandleHit)
        column.addView(topHandleHit)

        // 2. Draggable header bar with S / M / L size presets + Minimize + Close
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val titleText = TextView(this).apply {
            text = "✦ RAVAN • \"$wakePhrase\""
            setTextColor(Color.parseColor("#FFF8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            maxLines = 1
        }
        header.addView(titleText)

        header.addView(makeSizeChip("S") { applyPresetSize(0.76f, 225) })
        header.addView(makeSizeChip("M") { applyPresetSize(0.94f, 275) })
        header.addView(makeSizeChip("L") { applyPresetSize(1.0f, 430) })

        val minBtn = TextView(this).apply {
            text = "—"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FF60CEFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            contentDescription = "Minimize panel"
            setOnClickListener {
                collapseToBubble()
                beginWakeLoop()
            }
        }
        val closeBtn = TextView(this).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FFCBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            contentDescription = "Stop floating panel"
            setOnClickListener { stopAllAndSelf("Floating panel closed.") }
        }
        header.addView(minBtn)
        header.addView(closeBtn)
        attachHeaderMoveHandle(header)
        column.addView(header)

        // 3. Status pill + privacy line
        val statusPill = TextView(this).apply {
            text = "● Standby"
            setTextColor(Color.parseColor("#FF34D399"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = roundedRect(
                fillColor = Color.parseColor("#FF0F2638"),
                strokeColor = Color.parseColor("#6634D399"),
                strokeWidthPx = dp(1),
                radiusPx = dp(14).toFloat()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        statusTextView = statusPill
        column.addView(statusPill)

        val liveScreenBadge = TextView(this).apply {
            text = "○ Screen share off • tap Share to enable"
            setTextColor(Color.parseColor("#FF94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = roundedRect(
                fillColor = Color.parseColor("#FF0B1C33"),
                strokeColor = Color.parseColor("#3322DCFF"),
                strokeWidthPx = dp(1),
                radiusPx = dp(10).toFloat()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
            setOnClickListener {
                if (ScreenShareStateHolder.state.value.isSharing) {
                    ScreenShareStateHolder.requestSnapshotCapture()
                    updateStatusLabel("Scanning live screen…")
                } else {
                    openMainApp(route = "live_view")
                }
            }
        }
        liveScreenStatusView = liveScreenBadge
        column.addView(liveScreenBadge)

        // Scrollable in-panel Live Screen Chat (in-memory only; never exposes locked vault chats)
        val chatList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        chatContainer = chatList
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply { topMargin = dp(8) }
            addView(chatList)
        }
        chatScrollView = scroll
        column.addView(scroll)
        renderLiveChatPlaceholder()

        // 4. Ask RAVAN input row
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val edit = EditText(this).apply {
            hint = "Ask RAVAN…"
            setHintTextColor(Color.parseColor("#FF94A3B8"))
            setTextColor(Color.parseColor("#FFF8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            maxLines = 2
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = roundedRect(
                fillColor = Color.parseColor("#FF132442"),
                strokeColor = Color.parseColor("#FF28426D"),
                strokeWidthPx = dp(1),
                radiusPx = dp(16).toFloat()
            )
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener { enablePanelKeyboardFocus() }
            setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) enablePanelKeyboardFocus()
            }
            setOnEditorActionListener { _, actionId, event ->
                val isEnter = actionId == EditorInfo.IME_ACTION_SEND ||
                    (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
                if (isEnter) {
                    sendQueryFromOverlay()
                    true
                } else false
            }
        }
        inputEditText = edit

        val sendBtn = TextView(this).apply {
            text = "➤"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF38BDF8"))
            }
            contentDescription = "Send prompt to RAVAN"
            setOnClickListener { sendQueryFromOverlay() }
        }
        inputRow.addView(edit)
        inputRow.addView(sendBtn)
        column.addView(inputRow)

        // 5. Action row matching in-app panel (Mic, Share, Stop, Full App)
        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        actionsRow.addView(makeActionChip("🎙", "Mic", "#FF22DCFF") {
            manualStop = false
            disablePanelKeyboardFocus()
            stopWakeLoop()
            startSingleCommandListen()
        })
        val shareChip = makeActionChip("▣", "Share", "#FF60CEFF") {
            if (ScreenShareStateHolder.state.value.isSharing) {
                ScreenShareStateHolder.requestSnapshotCapture()
                updateStatusLabel("Scanning live screen…")
            } else {
                openMainApp(route = "live_view")
            }
        }
        shareActionLabel = (shareChip as? LinearLayout)?.getChildAt(1) as? TextView
        actionsRow.addView(shareChip)
        actionsRow.addView(makeActionChip("■", "Stop", "#FFF87171") {
            manualStop = true
            mainHandler.removeCallbacks(autoCommandListenRunnable)
            stopWakeLoop()
            updateStatusLabel("Stopped — tap Mic to resume")
        })
        actionsRow.addView(makeActionChip("⤢", "Full App", "#FFF8FAFC") {
            openMainApp(route = "home")
        })
        column.addView(actionsRow)

        root.addView(column)

        // 6. Bottom-right diagonal resize grip (width + height)
        val resizeGrip = TextView(this).apply {
            text = "◢"
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#CC22DCFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            layoutParams = FrameLayout.LayoutParams(dp(28), dp(28), Gravity.BOTTOM or Gravity.END)
            contentDescription = "Drag corner to resize panel"
        }
        attachCornerResizeHandle(resizeGrip)
        root.addView(resizeGrip)

        return root
    }

    private fun makeSizeChip(label: String, onClick: () -> Unit): View {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FF22DCFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(7), dp(3), dp(7), dp(3))
            background = roundedRect(
                fillColor = Color.parseColor("#FF1A3158"),
                strokeColor = Color.parseColor("#6622DCFF"),
                strokeWidthPx = dp(1),
                radiusPx = dp(10).toFloat()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(4) }
            setOnClickListener { onClick() }
        }
    }

    private fun makeActionChip(symbol: String, label: String, colorHex: String, onClick: () -> Unit): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(dp(4), dp(6), dp(4), dp(4))
            setOnClickListener { onClick() }
            addView(TextView(this@RavanOverlayService).apply {
                text = symbol
                setTextColor(Color.parseColor(colorHex))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                gravity = Gravity.CENTER
            })
            addView(TextView(this@RavanOverlayService).apply {
                text = label
                setTextColor(Color.parseColor("#FFCBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                gravity = Gravity.CENTER
            })
        }
    }

    private fun attachHeaderMoveHandle(handle: View) {
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        handle.setOnTouchListener { _, event ->
            val lp = panelParams ?: return@setOnTouchListener false
            val pv = panelView ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dm = resources.displayMetrics
                    lp.x = (startX + (event.rawX - downX).toInt()).coerceIn(dp(4), (dm.widthPixels - lp.width - dp(4)).coerceAtLeast(dp(4)))
                    lp.y = (startY + (event.rawY - downY).toInt()).coerceIn(dp(24), (dm.heightPixels - lp.height - dp(16)).coerceAtLeast(dp(24)))
                    safeUpdateViewLayout(pv, lp)
                    true
                }
                else -> false
            }
        }
    }

    private fun attachTopResizeHandle(handle: View) {
        var downY = 0f
        var startY = 0
        var startHeight = 0
        handle.setOnTouchListener { _, event ->
            val lp = panelParams ?: return@setOnTouchListener false
            val pv = panelView ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downY = event.rawY
                    startY = lp.y
                    startHeight = lp.height
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dm = resources.displayMetrics
                    val minH = dp(215)
                    val maxH = (dm.heightPixels * 0.78f).toInt()
                    val deltaY = (event.rawY - downY).toInt()
                    val newH = (startHeight - deltaY).coerceIn(minH, maxH)
                    val actualDelta = startHeight - newH
                    lp.y = (startY + actualDelta).coerceAtLeast(dp(24))
                    lp.height = newH
                    panelHeightPx = newH
                    safeUpdateViewLayout(pv, lp)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    persistCurrentSize()
                    true
                }
                else -> false
            }
        }
    }

    private fun attachCornerResizeHandle(grip: View) {
        var downX = 0f
        var downY = 0f
        var startW = 0
        var startH = 0
        grip.setOnTouchListener { _, event ->
            val lp = panelParams ?: return@setOnTouchListener false
            val pv = panelView ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startW = lp.width
                    startH = lp.height
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dm = resources.displayMetrics
                    val minW = dp(260)
                    val maxW = dm.widthPixels - dp(12)
                    val minH = dp(215)
                    val maxH = (dm.heightPixels * 0.78f).toInt()
                    val newW = (startW + (event.rawX - downX).toInt()).coerceIn(minW, maxW)
                    val newH = (startH + (event.rawY - downY).toInt()).coerceIn(minH, maxH)
                    lp.width = newW
                    lp.height = newH
                    panelWidthPx = newW
                    panelHeightPx = newH
                    safeUpdateViewLayout(pv, lp)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    persistCurrentSize()
                    true
                }
                else -> false
            }
        }
    }

    private fun applyPresetSize(widthFraction: Float, heightDp: Int) {
        val dm = resources.displayMetrics
        val lp = panelParams ?: return
        val pv = panelView ?: return
        val targetW = (dm.widthPixels * widthFraction).toInt().coerceIn(dp(260), dm.widthPixels - dp(12))
        val targetH = dp(heightDp).coerceIn(dp(215), (dm.heightPixels * 0.78f).toInt())
        panelWidthPx = targetW
        panelHeightPx = targetH
        lp.width = targetW
        lp.height = targetH
        lp.x = ((dm.widthPixels - targetW) / 2).coerceAtLeast(dp(6))
        lp.y = lp.y.coerceIn(dp(24), (dm.heightPixels - targetH - dp(24)).coerceAtLeast(dp(24)))
        safeUpdateViewLayout(pv, lp)
        persistCurrentSize()
    }

    private fun persistCurrentSize() {
        val dm = resources.displayMetrics
        val widthFrac = (panelWidthPx.toFloat() / dm.widthPixels.coerceAtLeast(1)).coerceIn(0.68f, 1.0f)
        val heightDp = (panelHeightPx / dm.density).toInt().coerceIn(200, 620)
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putFloat(KEY_WIDTH_FRAC, widthFrac)
            .putInt(KEY_HEIGHT_DP, heightDp)
            .apply()
        OverlayStateHolder.updateSize(widthFrac, heightDp)
    }

    private fun expandPanel(status: String, autoListen: Boolean = false) {
        mainHandler.post {
            mainHandler.removeCallbacks(autoCommandListenRunnable)
            stopWakeLoop()
            removeViewSafe(bubbleView)
            val pv = panelView ?: return@post
            val lp = panelParams ?: return@post
            if (pv.parent == null) {
                try {
                    windowManager?.addView(pv, lp)
                } catch (_: Exception) {
                }
            }
            isExpanded = true
            updateStatusLabel(status)
            if (autoListen && !manualStop) {
                // Brief pause lets the wake recognizer release the mic hardware cleanly.
                mainHandler.postDelayed(autoCommandListenRunnable, 240L)
            }
        }
    }

    private fun collapseToBubble(resumeWake: Boolean = !manualStop) {
        mainHandler.post {
            mainHandler.removeCallbacks(autoCommandListenRunnable)
            disablePanelKeyboardFocus()
            destroyRecognizer()
            removeViewSafe(panelView)
            val bv = bubbleView ?: return@post
            val lp = bubbleParams ?: return@post
            if (bv.parent == null) {
                try {
                    windowManager?.addView(bv, lp)
                } catch (_: Exception) {
                }
            }
            isExpanded = false
            if (resumeWake && !manualStop) {
                mainHandler.postDelayed({
                    if (!isExpanded && !manualStop && !isStopping) {
                        beginWakeLoop()
                    }
                }, 350L)
            }
        }
    }

    private fun enablePanelKeyboardFocus() {
        val lp = panelParams ?: return
        val pv = panelView ?: return
        if (!isFocusableForKeyboard) {
            lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            safeUpdateViewLayout(pv, lp)
            isFocusableForKeyboard = true
        }
        inputEditText?.post {
            inputEditText?.requestFocus()
            val imm = getSystemService(InputMethodManager::class.java)
            imm?.showSoftInput(inputEditText, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun disablePanelKeyboardFocus() {
        val lp = panelParams ?: return
        val pv = panelView ?: return
        val imm = getSystemService(InputMethodManager::class.java)
        inputEditText?.windowToken?.let { imm?.hideSoftInputFromWindow(it, 0) }
        if (isFocusableForKeyboard) {
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            safeUpdateViewLayout(pv, lp)
            isFocusableForKeyboard = false
        }
    }

    private fun startObservingLiveScreen() {
        if (overlayScope != null) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        overlayScope = scope
        scope.launch {
            ScreenShareStateHolder.state.collect { shareState ->
                val shortTags = com.example.screen.OfflineImageLabeler.formatShortTags(
                    shareState.lastImageLabels,
                    maxTags = 3
                )
                val text = when {
                    shareState.isSharing && shareState.isOcrRunning ->
                        "● Live Screen active • scanning text + objects…"
                    shareState.isSharing && shareState.lastOcrError != null && shortTags.isBlank() ->
                        "● Live Screen active • scan unavailable"
                    shareState.isSharing && (shareState.lastOcrText.isNotBlank() || shortTags.isNotBlank()) ->
                        buildString {
                            append("● Live Screen ready")
                            if (shareState.lastOcrText.isNotBlank()) append(" • ${shareState.lastOcrText.length} chars")
                            if (shortTags.isNotBlank()) append(" • $shortTags")
                            append(" (tap to scan)")
                        }
                    shareState.isSharing ->
                        "● Live Screen active • waiting for frame (tap to scan)"
                    else ->
                        "○ Screen share off • tap Share to enable live chat"
                }
                liveScreenStatusView?.text = text
                liveScreenStatusView?.setTextColor(
                    Color.parseColor(if (shareState.isSharing) "#FF22DCFF" else "#FF94A3B8")
                )
                shareActionLabel?.text = if (shareState.isSharing) "Scan" else "Share"
            }
        }
    }

    private fun renderLiveChatPlaceholder() {
        val list = chatContainer ?: return
        if (liveChatEntries.isNotEmpty()) return
        list.removeAllViews()
        list.addView(
            TextView(this).apply {
                text = "Start Live Screen Share to ask RAVAN about what's on your screen right here—without leaving your app."
                setTextColor(Color.parseColor("#FF94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(4), dp(4), dp(4), dp(4))
            }
        )
    }

    private fun appendLiveChatBubble(isUser: Boolean, message: String) {
        mainHandler.post {
            val list = chatContainer ?: return@post
            if (liveChatEntries.isEmpty()) list.removeAllViews()
            liveChatEntries.addLast(isUser to message)
            while (liveChatEntries.size > 12) {
                liveChatEntries.removeFirst()
                if (list.childCount > 0) list.removeViewAt(0)
            }
            val bubble = TextView(this).apply {
                text = if (isUser) "You: $message" else "RAVAN: $message"
                setTextColor(Color.parseColor(if (isUser) "#FFE0F2FE" else "#FFF8FAFC"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(10), dp(7), dp(10), dp(7))
                background = roundedRect(
                    fillColor = Color.parseColor(if (isUser) "#FF1A3A64" else "#FF0E223A"),
                    strokeColor = Color.parseColor(if (isUser) "#5538BDF8" else "#4422DCFF"),
                    strokeWidthPx = dp(1),
                    radiusPx = dp(12).toFloat()
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(5) }
            }
            list.addView(bubble)
            chatScrollView?.post { chatScrollView?.fullScroll(View.FOCUS_DOWN) }
        }
    }

    private fun sendQueryFromOverlay() {
        val query = inputEditText?.text?.toString()?.trim().orEmpty()
        if (query.isBlank()) return
        inputEditText?.setText("")
        disablePanelKeyboardFocus()

        val shareState = ScreenShareStateHolder.state.value
        appendLiveChatBubble(isUser = true, message = query)
        val screenContext = if (shareState.isSharing) shareState.combinedScreenContext() else ""
        if (shareState.isSharing) {
            updateStatusLabel("Analyzing live screen…")
            if (screenContext.isBlank()) {
                ScreenShareStateHolder.requestSnapshotCapture()
            }
        } else {
            updateStatusLabel("Thinking…")
        }
        val scope = overlayScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also {
            overlayScope = it
        }
        scope.launch {
            val aiRepo = (application as? RavanApplication)?.container?.aiRepository
            if (aiRepo == null) {
                updateStatusLabel("Engine unavailable")
                return@launch
            }
            val reply = withContext(Dispatchers.Default) {
                if (shareState.isSharing) {
                    aiRepo.explainScreen(
                        descriptionOrTitle = "Live Shared Screen",
                        extractedText = screenContext,
                        question = query,
                        watchOnly = false,
                        formAssistMode = false,
                        language = com.example.core.RavanLanguage.AUTO
                    )
                } else {
                    aiRepo.chatReply(
                        prompt = query,
                        language = com.example.core.RavanLanguage.AUTO,
                        memoryMatches = emptyList(),
                        customAnswerMatch = null,
                        activeProject = null,
                        activeTaskCount = 0
                    )
                }
            }
            appendLiveChatBubble(isUser = false, message = reply.text.take(650))
            updateStatusLabel(
                when {
                    shareState.isSharing && screenContext.isNotBlank() ->
                        if (shareState.lastImageLabels.isNotEmpty()) "Answered with OCR + ML Kit"
                        else "Answered with live screen"
                    shareState.isSharing -> "Waiting for screen frame — tap Scan"
                    else -> "Ready • say \"$wakePhrase\" when minimized"
                }
            )
        }
    }

    private fun openMainApp(route: String, query: String? = null) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_ROUTE, route)
            if (!query.isNullOrBlank()) putExtra(EXTRA_OVERLAY_QUERY, query)
        }
        startActivity(intent)
        collapseToBubble()
    }

    private fun updateStatusLabel(label: String) {
        mainHandler.post {
            statusTextView?.text = "● $label"
        }
    }

    private fun playWakeChime() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
            mainHandler.postDelayed({ runCatching { tone.release() } }, 180L)
        }
    }

    // ---- On-device Siri-style wake-phrase loop (works for ANY custom saved wake phrase) ----
    private fun beginWakeLoop() {
        mainHandler.post {
            if (wakeLoopActive || isExpanded || manualStop || isStopping) return@post
            wakeLoopActive = true
            wakeTriggered = false
            wakeChimePlayed = false
            consecutiveFailures = 0
            startSingleWakeListen()
        }
    }

    private fun stopWakeLoop() {
        wakeLoopActive = false
        restartScheduled = false
        wakeChimePlayed = false
        mainHandler.removeCallbacks(restartWakeRunnable)
        destroyRecognizer()
    }

    private fun scheduleWakeRestart(delayMs: Long) {
        if (!wakeLoopActive || isExpanded || manualStop || restartScheduled) return
        restartScheduled = true
        mainHandler.postDelayed(restartWakeRunnable, delayMs)
    }

    private fun isStopPhrase(rawLower: String, wakeMatchTrailing: String): Boolean {
        val trailing = wakeMatchTrailing.lowercase().trim()
        return rawLower == "stop" ||
            rawLower == "ruk jao" ||
            rawLower == "ruko" ||
            trailing == "stop" ||
            trailing == "ruk jao" ||
            trailing == "ruko"
    }

    private fun startSingleWakeListen() {
        if (!wakeLoopActive || isExpanded || manualStop) return
        val useOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        if (!useOnDevice && !SpeechRecognizer.isRecognitionAvailable(this)) {
            wakeLoopActive = false
            updateStatusLabel("Download offline speech pack in Settings")
            return
        }
        wakeTriggered = false
        wakeChimePlayed = false
        destroyRecognizer()
        try {
            val recognizer = if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else {
                SpeechRecognizer.createSpeechRecognizer(this)
            }
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}

                override fun onPartialResults(partialResults: Bundle?) {
                    if (wakeTriggered || manualStop) return
                    val raw = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    val lower = raw.lowercase().trim()
                    val wakeMatch = CommandParser.extractWakeCommand(raw, wakePhrase)
                    if (isStopPhrase(lower, if (wakeMatch.matched) wakeMatch.trailingCommand else "")) {
                        wakeTriggered = true
                        manualStop = true
                        stopWakeLoop()
                        updateStatusLabel("Stopped")
                    } else if (wakeMatch.matched) {
                        // Do NOT kill the recognizer mid-sentence! Play a soft chime once and
                        // let onResults deliver the complete "<wake> <command>" utterance.
                        if (!wakeChimePlayed) {
                            wakeChimePlayed = true
                            playWakeChime()
                        }
                        val preview = wakeMatch.trailingCommand
                        updateStatusLabel(
                            if (preview.isNotBlank()) "Heard: $preview"
                            else "Heard \"$wakePhrase\" — listening…"
                        )
                    }
                }

                override fun onResults(results: Bundle?) {
                    if (wakeTriggered || manualStop) return
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty().trim()
                    val lower = text.lowercase()
                    consecutiveFailures = 0
                    val wakeMatch = CommandParser.extractWakeCommand(text, wakePhrase)
                    if (isStopPhrase(lower, if (wakeMatch.matched) wakeMatch.trailingCommand else "")) {
                        manualStop = true
                        stopWakeLoop()
                        updateStatusLabel("Stopped")
                    } else if (wakeMatch.matched) {
                        wakeTriggered = true
                        val trailing = wakeMatch.trailingCommand
                        if (trailing.isNotBlank()) {
                            stopWakeLoop()
                            if (!wakeChimePlayed) playWakeChime()
                            expandPanel("Sending \"$trailing\"…", autoListen = false)
                            inputEditText?.setText(trailing)
                            mainHandler.postDelayed({ sendQueryFromOverlay() }, 120L)
                        } else {
                            if (!wakeChimePlayed) playWakeChime()
                            expandPanel("Heard \"$wakePhrase\" — listening…", autoListen = true)
                        }
                    } else {
                        scheduleWakeRestart(300L)
                    }
                }

                override fun onError(error: Int) {
                    if (wakeTriggered || manualStop) return
                    if (error == SpeechRecognizer.ERROR_NETWORK ||
                        error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                    ) {
                        wakeLoopActive = false
                        updateStatusLabel("Install offline speech pack in Settings")
                        return
                    }
                    consecutiveFailures++
                    val backoff = if (consecutiveFailures >= 5) 2200L else 450L
                    scheduleWakeRestart(backoff)
                }
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            }
            speechRecognizer = recognizer
            recognizer.startListening(intent)
        } catch (_: Exception) {
            scheduleWakeRestart(1800L)
        }
    }

    private fun startSingleCommandListen() {
        val useOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        if (!useOnDevice && !SpeechRecognizer.isRecognitionAvailable(this)) {
            updateStatusLabel("Download offline speech pack in Settings")
            return
        }
        destroyRecognizer()
        updateStatusLabel("Listening… speak now")
        try {
            val recognizer = if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else {
                SpeechRecognizer.createSpeechRecognizer(this)
            }
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    updateStatusLabel("Listening… speak now")
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    updateStatusLabel("Sending…")
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onPartialResults(partialResults: Bundle?) {
                    val best = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    if (best.isNotBlank()) inputEditText?.setText(best)
                }
                override fun onResults(results: Bundle?) {
                    val raw = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty().trim()
                    val wakeMatch = CommandParser.extractWakeCommand(raw, wakePhrase)
                    val best = if (wakeMatch.matched) wakeMatch.trailingCommand else raw
                    val lower = best.lowercase().trim()
                    destroyRecognizer()
                    commandRetries = 0
                    when {
                        isStopPhrase(raw.lowercase().trim(), if (wakeMatch.matched) wakeMatch.trailingCommand else "") -> {
                            manualStop = true
                            updateStatusLabel("Stopped — tap Mic to resume")
                        }
                        lower.contains("share my screen") || lower == "share screen" -> {
                            openMainApp(route = "live_view")
                        }
                        best.isNotBlank() -> {
                            inputEditText?.setText(best)
                            updateStatusLabel("Sending…")
                            sendQueryFromOverlay()
                        }
                        else -> {
                            updateStatusLabel("Didn't catch that — tap Mic or minimize")
                        }
                    }
                }
                override fun onError(error: Int) {
                    destroyRecognizer()
                    if ((error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == SpeechRecognizer.ERROR_NO_MATCH) &&
                        commandRetries < 1 && isExpanded && !manualStop
                    ) {
                        commandRetries++
                        updateStatusLabel("Listening again… speak now")
                        mainHandler.postDelayed({
                            if (isExpanded && !manualStop) startSingleCommandListen()
                        }, 250L)
                        return
                    }
                    commandRetries = 0
                    val msg = if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                        "Install offline speech pack in Settings"
                    } else {
                        "Tap Mic again or type"
                    }
                    updateStatusLabel(msg)
                }
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }
            speechRecognizer = recognizer
            recognizer.startListening(intent)
        } catch (_: Exception) {
            updateStatusLabel("Mic busy — tap Mic again")
        }
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    private fun registerScreenOffWatcher() {
        if (screenOffRegistered) return
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenOffReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenOffReceiver, filter)
        }
        screenOffRegistered = true
    }

    private fun stopAllAndSelf(reason: String, callStopSelf: Boolean = true) {
        if (isStopping) return
        isStopping = true
        overlayScope?.cancel()
        overlayScope = null
        liveChatEntries.clear()
        stopWakeLoop()
        disablePanelKeyboardFocus()
        removeViewSafe(panelView)
        removeViewSafe(bubbleView)
        panelView = null
        bubbleView = null
        liveScreenStatusView = null
        chatScrollView = null
        chatContainer = null
        shareActionLabel = null
        if (screenOffRegistered) {
            try {
                unregisterReceiver(screenOffReceiver)
            } catch (_: Exception) {
            }
            screenOffRegistered = false
        }
        OverlayStateHolder.setRunning(false, reason)
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (callStopSelf) stopSelf()
    }

    override fun onDestroy() {
        stopAllAndSelf("Floating panel stopped.", callStopSelf = false)
        super.onDestroy()
    }

    private fun removeViewSafe(v: View?) {
        if (v != null && v.parent != null) {
            try {
                windowManager?.removeView(v)
            } catch (_: Exception) {
            }
        }
    }

    private fun safeUpdateViewLayout(v: View, lp: WindowManager.LayoutParams) {
        if (v.parent != null) {
            try {
                windowManager?.updateViewLayout(v, lp)
            } catch (_: Exception) {
            }
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "RAVAN Floating Panel",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active while the resizable RAVAN floating panel & wake listener run"
            }
            mgr?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val showIntent = Intent(this, RavanOverlayService::class.java).apply { action = ACTION_EXPAND }
        val showPending = PendingIntent.getService(
            this, 20, showIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = Intent(this, RavanOverlayService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this, 21, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("RAVAN Panel ready (\"$wakePhrase\")")
            .setContentText("Zero-network local overlay • Stops on screen off or Stop")
            .setOngoing(true)
            .setContentIntent(showPending)
            .addAction(0, "Show Panel", showPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    private fun roundedRect(fillColor: Int, strokeColor: Int, strokeWidthPx: Int, radiusPx: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            if (strokeWidthPx > 0) setStroke(strokeWidthPx, strokeColor)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val CHANNEL_ID = "ravan_overlay_channel"
        private const val NOTIFICATION_ID = 4409
        private const val PREFS_NAME = "ravan_overlay_size"
        private const val KEY_WIDTH_FRAC = "width_fraction"
        private const val KEY_HEIGHT_DP = "height_dp"

        const val ACTION_START = "com.example.overlay.ACTION_START"
        const val ACTION_STOP = "com.example.overlay.ACTION_STOP"
        const val ACTION_EXPAND = "com.example.overlay.ACTION_EXPAND"
        const val ACTION_UPDATE_WAKE = "com.example.overlay.ACTION_UPDATE_WAKE"

        const val EXTRA_WAKE_PHRASE = "extra_wake_phrase"
        const val EXTRA_START_EXPANDED = "extra_start_expanded"
        const val EXTRA_OPEN_ROUTE = "extra_open_route"
        const val EXTRA_OVERLAY_QUERY = "extra_overlay_query"

        fun start(context: Context, wakePhrase: String, startExpanded: Boolean = true) {
            val intent = Intent(context, RavanOverlayService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_WAKE_PHRASE, wakePhrase)
                putExtra(EXTRA_START_EXPANDED, startExpanded)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, RavanOverlayService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun updateWakePhrase(context: Context, wakePhrase: String) {
            if (!OverlayStateHolder.isRunning.value) return
            val intent = Intent(context, RavanOverlayService::class.java).apply {
                action = ACTION_UPDATE_WAKE
                putExtra(EXTRA_WAKE_PHRASE, wakePhrase)
            }
            context.startService(intent)
        }
    }
}
