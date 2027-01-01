package com.example.recorder

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.QuickRecordActivity
import com.example.R
import com.example.RekamLayarApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Floating semi-transparent quick-record control that automatically detaches
 * itself from WindowManager the moment countdown or recording starts, so it
 * never appears in the recorded video.
 */
class FloatingBubbleService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null
    private var settingsJob: Job? = null
    private var reshowJob: Job? = null
    private var snapAnimator: ValueAnimator? = null

    private lateinit var windowManager: WindowManager
    private var overlayRoot: LinearLayout? = null
    private var bubbleView: FrameLayout? = null
    private var menuView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var isAttached = false
    private var isMenuExpanded = false
    private var isBubbleOnRight = true
    private var idleAlpha = 0.5f
    private var activePhase: RecordingPhase = RecordingPhase.IDLE
    private var bubbleEnabled = true

    private val mainHandler = Handler(Looper.getMainLooper())

    private fun appContainer() = (application as RekamLayarApp).container

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        instance = this
        createNotificationChannel()
        observeAppState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE_AND_DISABLE -> {
                scope.launch {
                    appContainer().settingsRepository.setFloatingBubbleEnabled(false)
                }
                detachOverlayImmediate()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TEMP_HIDE -> {
                detachOverlayImmediate()
                return START_NOT_STICKY
            }
            ACTION_SHOW, null -> {
                if (!canDrawOverlays(this)) {
                    scope.launch {
                        appContainer().settingsRepository.setFloatingBubbleEnabled(false)
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat()
                bubbleEnabled = true
                if (activePhase == RecordingPhase.IDLE) {
                    attachOverlayIfNeeded()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun observeAppState() {
        stateJob?.cancel()
        stateJob = scope.launch {
            appContainer().sessionStateHolder.state.collect { state ->
                activePhase = state.phase
                if (state.phase != RecordingPhase.IDLE) {
                    reshowJob?.cancel()
                    isMenuExpanded = false
                    detachOverlayImmediate()
                } else if (bubbleEnabled && canDrawOverlays(this@FloatingBubbleService)) {
                    reshowJob?.cancel()
                    reshowJob = scope.launch {
                        delay(420L)
                        if (activePhase == RecordingPhase.IDLE && bubbleEnabled && canDrawOverlays(this@FloatingBubbleService)) {
                            attachOverlayIfNeeded()
                        }
                    }
                }
            }
        }

        settingsJob?.cancel()
        settingsJob = scope.launch {
            appContainer().settingsRepository.settings.collect { cfg ->
                bubbleEnabled = cfg.floatingBubbleEnabled
                idleAlpha = cfg.floatingBubbleAlpha.coerceIn(0.2f, 0.9f)
                overlayRoot?.alpha = if (isMenuExpanded) 0.94f else idleAlpha
                if (!cfg.floatingBubbleEnabled) {
                    detachOverlayImmediate()
                    stopForegroundCompat()
                    stopSelf()
                }
            }
        }
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.floating_bubble_channel_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = getString(R.string.floating_bubble_channel_desc)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            510,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hideIntent = Intent(this, FloatingBubbleService::class.java).apply {
            action = ACTION_HIDE_AND_DISABLE
        }
        val hidePending = PendingIntent.getService(
            this,
            511,
            hideIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_record)
            .setContentTitle(getString(R.string.floating_bubble_notif_title))
            .setContentText(getString(R.string.floating_bubble_notif_text))
            .setContentIntent(openPending)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .addAction(0, getString(R.string.floating_bubble_action_hide), hidePending)
            .build()
    }

    private fun buildOverlayIfNeeded() {
        if (overlayRoot != null) return

        val screen = getUsableScreenSize()
        val bubbleSizePx = dp(52)
        val marginPx = dp(12)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            alpha = idleAlpha
        }

        val bubble = createBubbleView(bubbleSizePx)
        val menu = createMenuPillView().apply {
            visibility = View.GONE
        }

        bubbleView = bubble
        menuView = menu
        overlayRoot = root

        rebuildRowOrder(root, bubble, menu)

        @Suppress("DEPRECATION")
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screen.first - bubbleSizePx - marginPx).coerceAtLeast(0)
            y = (screen.second * 0.42f).toInt().coerceAtLeast(dp(64))
        }
        layoutParams = params

        attachDragAndTapListener(bubble, params)
    }

    private fun rebuildRowOrder(root: LinearLayout, bubble: View, menu: View) {
        root.removeAllViews()
        val menuLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            if (isBubbleOnRight) {
                marginEnd = dp(8)
            } else {
                marginStart = dp(8)
            }
        }
        if (isBubbleOnRight) {
            root.addView(menu, menuLp)
            root.addView(bubble)
        } else {
            root.addView(bubble)
            root.addView(menu, menuLp)
        }
    }

    private fun createBubbleView(sizePx: Int): FrameLayout {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#CC16181F"))
            setStroke(dp(1.5f), Color.parseColor("#CC00E5FF"))
        }

        val ring = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(dp(1.5f), Color.parseColor("#CCFF3B5C"))
            }
        }

        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FFFF3B5C"))
            }
        }

        return FrameLayout(this).apply {
            background = bg
            contentDescription = getString(R.string.floating_bubble_title)
            elevation = dp(6).toFloat()
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)

            addView(
                ring,
                FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER)
            )
            addView(
                dot,
                FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER)
            )
        }
    }

    private fun createMenuPillView(): LinearLayout {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(26).toFloat()
            setColor(Color.parseColor("#E616181F"))
            setStroke(dp(1), Color.parseColor("#6600E5FF"))
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            elevation = dp(6).toFloat()
            setPadding(dp(8), dp(2), dp(8), dp(2))

            addView(
                createMenuAction(
                    label = getString(R.string.floating_bubble_menu_record),
                    accentColor = Color.parseColor("#FFFF3B5C"),
                    isRecordDot = true
                ) {
                    toggleMenu(false)
                    detachOverlayImmediate()
                    launchQuickRecord()
                }
            )

            addView(createMenuDivider())

            addView(
                createMenuAction(
                    label = getString(R.string.floating_bubble_menu_open),
                    accentColor = Color.parseColor("#FF00E5FF"),
                    iconRes = R.drawable.ic_notif_record
                ) {
                    toggleMenu(false)
                    openMainApp()
                }
            )

            addView(createMenuDivider())

            addView(
                createMenuAction(
                    label = getString(R.string.floating_bubble_menu_close),
                    accentColor = Color.parseColor("#FFB4BCCB"),
                    iconRes = android.R.drawable.ic_menu_close_clear_cancel
                ) {
                    toggleMenu(false)
                    scope.launch {
                        appContainer().settingsRepository.setFloatingBubbleEnabled(false)
                    }
                    detachOverlayImmediate()
                    stopForegroundCompat()
                    stopSelf()
                }
            )
        }
    }

    private fun createMenuDivider(): View {
        return View(this).apply {
            setBackgroundColor(Color.parseColor("#33FFFFFF"))
            layoutParams = LinearLayout.LayoutParams(dp(1), dp(24)).apply {
                marginStart = dp(2)
                marginEnd = dp(2)
            }
        }
    }

    private fun createMenuAction(
        label: String,
        accentColor: Int,
        isRecordDot: Boolean = false,
        iconRes: Int = 0,
        onClick: () -> Unit
    ): LinearLayout {
        val button = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

        if (isRecordDot) {
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(accentColor)
                }
            }
            button.addView(
                dot,
                LinearLayout.LayoutParams(dp(12), dp(12)).apply {
                    marginEnd = dp(6)
                }
            )
        } else if (iconRes != 0) {
            val icon = ImageView(this).apply {
                setImageResource(iconRes)
                setColorFilter(accentColor)
            }
            button.addView(
                icon,
                LinearLayout.LayoutParams(dp(16), dp(16)).apply {
                    marginEnd = dp(5)
                }
            )
        }

        val text = TextView(this).apply {
            this.text = label
            setTextColor(accentColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            isSingleLine = true
        }
        button.addView(text)
        return button
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragAndTapListener(view: View, params: WindowManager.LayoutParams) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var dragging = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragging = false
                    overlayRoot?.animate()?.alpha(0.95f)?.setDuration(120L)?.start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragging = true
                        if (isMenuExpanded) {
                            toggleMenu(false)
                        }
                    }
                    if (dragging && isAttached) {
                        val screen = getUsableScreenSize()
                        val w = overlayRoot?.width?.takeIf { it > 0 } ?: dp(52)
                        val h = overlayRoot?.height?.takeIf { it > 0 } ?: dp(52)
                        params.x = (startX + dx).coerceIn(0, (screen.first - w).coerceAtLeast(0))
                        params.y = (startY + dy).coerceIn(dp(24), (screen.second - h - dp(24)).coerceAtLeast(dp(24)))
                        safeUpdateLayout(params)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        snapToNearestEdge(params)
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        toggleMenu(!isMenuExpanded)
                    }
                    if (!isMenuExpanded) {
                        overlayRoot?.animate()?.alpha(idleAlpha)?.setDuration(260L)?.start()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun toggleMenu(expand: Boolean) {
        val root = overlayRoot ?: return
        val bubble = bubbleView ?: return
        val menu = menuView ?: return
        val params = layoutParams ?: return
        if (isMenuExpanded == expand) return

        val screen = getUsableScreenSize()
        val bubbleSize = dp(52)
        val marginPx = dp(12)

        isMenuExpanded = expand
        rebuildRowOrder(root, bubble, menu)
        menu.visibility = if (expand) View.VISIBLE else View.GONE
        root.alpha = if (expand) 0.94f else idleAlpha

        if (isAttached) {
            // Re-anchor cleanly to edge after width change
            root.measure(
                View.MeasureSpec.makeMeasureSpec(screen.first, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(screen.second, View.MeasureSpec.AT_MOST)
            )
            val targetWidth = root.measuredWidth.coerceAtLeast(bubbleSize)
            params.x = if (isBubbleOnRight) {
                (screen.first - targetWidth - marginPx).coerceAtLeast(0)
            } else {
                marginPx
            }
            safeUpdateLayout(params)
        }
    }

    private fun snapToNearestEdge(params: WindowManager.LayoutParams) {
        val screen = getUsableScreenSize()
        val w = overlayRoot?.width?.takeIf { it > 0 } ?: dp(52)
        val marginPx = dp(12)
        val centerX = params.x + w / 2
        isBubbleOnRight = centerX >= screen.first / 2
        val targetX = if (isBubbleOnRight) {
            (screen.first - w - marginPx).coerceAtLeast(0)
        } else {
            marginPx
        }
        val fromX = params.x
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(fromX, targetX).apply {
            duration = 180L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                if (!isAttached) return@addUpdateListener
                params.x = anim.animatedValue as Int
                safeUpdateLayout(params)
            }
            start()
        }
    }

    private fun safeUpdateLayout(params: WindowManager.LayoutParams) {
        val root = overlayRoot ?: return
        if (!isAttached) return
        try {
            windowManager.updateViewLayout(root, params)
        } catch (_: Exception) {
        }
    }

    private fun attachOverlayIfNeeded() {
        if (isAttached || !canDrawOverlays(this)) return
        buildOverlayIfNeeded()
        val root = overlayRoot ?: return
        val params = layoutParams ?: return
        try {
            root.alpha = if (isMenuExpanded) 0.94f else idleAlpha
            windowManager.addView(root, params)
            isAttached = true
        } catch (_: Exception) {
            isAttached = false
        }
    }

    fun detachOverlayImmediate() {
        snapAnimator?.cancel()
        isMenuExpanded = false
        menuView?.visibility = View.GONE
        val root = overlayRoot ?: return
        if (!isAttached) return
        try {
            windowManager.removeViewImmediate(root)
        } catch (_: Exception) {
            try {
                windowManager.removeView(root)
            } catch (_: Exception) {
            }
        } finally {
            isAttached = false
        }
    }

    private fun launchQuickRecord() {
        val intent = Intent(this, QuickRecordActivity::class.java).apply {
            action = MainActivity.ACTION_QUICK_RECORD
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun openMainApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val params = layoutParams ?: return
        if (!isAttached) return
        val screen = getUsableScreenSize()
        val bubbleSize = dp(52)
        val marginPx = dp(12)
        val rootW = overlayRoot?.width?.takeIf { it > 0 } ?: bubbleSize
        val rootH = overlayRoot?.height?.takeIf { it > 0 } ?: bubbleSize
        params.x = if (isBubbleOnRight) {
            (screen.first - rootW - marginPx).coerceAtLeast(0)
        } else {
            marginPx
        }
        params.y = params.y.coerceIn(dp(24), (screen.second - rootH - dp(24)).coerceAtLeast(dp(24)))
        safeUpdateLayout(params)
    }

    private fun getUsableScreenSize(): Pair<Int, Int> {
        val dm = resources.displayMetrics
        return dm.widthPixels.coerceAtLeast(320) to dm.heightPixels.coerceAtLeast(480)
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun dp(value: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            resources.displayMetrics
        ).toInt()
    }

    override fun onDestroy() {
        reshowJob?.cancel()
        stateJob?.cancel()
        settingsJob?.cancel()
        detachOverlayImmediate()
        if (instance === this) instance = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "kenzo_floating_bubble_channel"
        private const val NOTIFICATION_ID = 4202

        const val ACTION_SHOW = "com.example.recorder.ACTION_BUBBLE_SHOW"
        const val ACTION_TEMP_HIDE = "com.example.recorder.ACTION_BUBBLE_TEMP_HIDE"
        const val ACTION_HIDE_AND_DISABLE = "com.example.recorder.ACTION_BUBBLE_HIDE_DISABLE"

        @Volatile
        private var instance: FloatingBubbleService? = null

        fun canDrawOverlays(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
        }

        fun show(context: Context) {
            if (!canDrawOverlays(context)) return
            val intent = Intent(context, FloatingBubbleService::class.java).apply {
                action = ACTION_SHOW
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, FloatingBubbleService::class.java))
            } catch (_: Exception) {
            }
        }

        /**
         * Synchronously detaches the overlay window right before MediaProjection starts
         * capturing frames so zero pixels of the floating button appear in the video.
         */
        fun hideImmediately(context: Context) {
            val active = instance ?: return
            if (Looper.myLooper() == Looper.getMainLooper()) {
                active.detachOverlayImmediate()
            } else {
                active.mainHandler.post { active.detachOverlayImmediate() }
            }
            val intent = Intent(context, FloatingBubbleService::class.java).apply {
                action = ACTION_TEMP_HIDE
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
