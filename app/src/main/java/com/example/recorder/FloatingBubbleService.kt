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
import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.QuickRecordActivity
import com.example.R
import com.example.RekamLayarApp
import com.example.data.local.RecordingEntity
import com.example.data.model.AudioSourceOption
import com.example.ui.components.PostRecordGlassPopup
import com.example.ui.components.PreRecordGlassPopup
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Real Android WindowManager floating overlay host managing:
 * 1) Semi-transparent auto-hiding floating bubble.
 * 2) Popup 1 — Dark glassmorphism Pre-Record floating panel with native Android 12+ blur-behind.
 * 3) Popup 2 — Dark glassmorphism Post-Record completion popup with real saved metadata.
 *
 * Every overlay detaches immediately before screen/camera capture starts so zero overlay
 * pixels ever appear in the recorded video.
 */
class FloatingBubbleService : Service() {

    private enum class OverlayMode {
        HIDDEN,
        BUBBLE,
        PRE_RECORD,
        POST_RECORD
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null
    private var settingsJob: Job? = null
    private var reshowJob: Job? = null
    private var snapAnimator: ValueAnimator? = null

    private lateinit var windowManager: WindowManager

    // Floating bubble view
    private var bubbleView: FrameLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var isBubbleAttached = false
    private var isBubbleOnRight = true

    // Compose glass popup overlay wrapped in raw-coordinate drag container
    private var popupWrapperView: DraggableOverlayLayout? = null
    private var popupComposeView: ComposeView? = null
    private var popupLifecycleOwner: OverlayLifecycleOwner? = null
    private var popupParams: WindowManager.LayoutParams? = null
    private var isPopupAttached = false

    private var overlayMode: OverlayMode = OverlayMode.HIDDEN
    private val popupVisibleState = mutableStateOf(false)
    private val postRecordEntityState = mutableStateOf<RecordingEntity?>(null)

    private var idleAlpha = 0.5f
    private var activePhase: RecordingPhase = RecordingPhase.IDLE
    private var bubbleEnabled = false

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
                detachAllOverlaysImmediate()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TEMP_HIDE -> {
                detachAllOverlaysImmediate()
                return START_NOT_STICKY
            }
            ACTION_SHOW_PRE_RECORD -> {
                if (!canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat()
                showPreRecordOverlay()
                return START_STICKY
            }
            ACTION_SHOW_POST_RECORD -> {
                if (!canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val recordingId = intent.getLongExtra(EXTRA_RECORDING_ID, -1L)
                startForegroundCompat()
                scope.launch {
                    val entity = resolveRecordingEntity(recordingId)
                    if (entity != null) {
                        showPostRecordOverlay(entity)
                    } else {
                        maybeStopIfIdleAndBubbleOff()
                    }
                }
                return START_STICKY
            }
            ACTION_SHOW -> {
                if (!canDrawOverlays(this)) {
                    scope.launch {
                        appContainer().settingsRepository.setFloatingBubbleEnabled(false)
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat()
                bubbleEnabled = true
                if (activePhase == RecordingPhase.IDLE &&
                    overlayMode != OverlayMode.PRE_RECORD &&
                    overlayMode != OverlayMode.POST_RECORD
                ) {
                    showBubbleOverlay()
                }
                return START_STICKY
            }
            null -> {
                if (!canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (overlayMode == OverlayMode.PRE_RECORD || overlayMode == OverlayMode.POST_RECORD) {
                    startForegroundCompat()
                    return START_STICKY
                }
                if (bubbleEnabled) {
                    startForegroundCompat()
                    if (activePhase == RecordingPhase.IDLE) {
                        showBubbleOverlay()
                    }
                    return START_STICKY
                }
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun resolveRecordingEntity(recordingId: Long): RecordingEntity? {
        val last = appContainer().sessionStateHolder.lastSavedRecording.value
        if (last != null && (recordingId <= 0L || last.id == recordingId)) {
            return last
        }
        if (recordingId > 0L) {
            return withContext(Dispatchers.IO) {
                appContainer().recordingsRepository.getRecordingById(recordingId)
            }
        }
        return last
    }

    private fun observeAppState() {
        stateJob?.cancel()
        stateJob = scope.launch {
            appContainer().sessionStateHolder.state.collect { state ->
                activePhase = state.phase
                if (state.phase != RecordingPhase.IDLE) {
                    reshowJob?.cancel()
                    detachAllOverlaysImmediate()
                } else if (bubbleEnabled &&
                    overlayMode != OverlayMode.PRE_RECORD &&
                    overlayMode != OverlayMode.POST_RECORD &&
                    canDrawOverlays(this@FloatingBubbleService)
                ) {
                    reshowJob?.cancel()
                    reshowJob = scope.launch {
                        delay(420L)
                        if (activePhase == RecordingPhase.IDLE &&
                            bubbleEnabled &&
                            overlayMode != OverlayMode.PRE_RECORD &&
                            overlayMode != OverlayMode.POST_RECORD &&
                            canDrawOverlays(this@FloatingBubbleService)
                        ) {
                            showBubbleOverlay()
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
                bubbleView?.alpha = idleAlpha
                if (!cfg.floatingBubbleEnabled &&
                    (overlayMode == OverlayMode.BUBBLE || overlayMode == OverlayMode.HIDDEN)
                ) {
                    detachBubbleImmediate()
                    if (!isPopupAttached) {
                        stopForegroundCompat()
                        stopSelf()
                    }
                }
            }
        }
    }

    private fun showBubbleOverlay() {
        if (!canDrawOverlays(this)) return
        detachPopupImmediate()
        overlayMode = OverlayMode.BUBBLE
        if (isBubbleAttached) return
        buildBubbleIfNeeded()
        val view = bubbleView ?: return
        val params = bubbleParams ?: return
        try {
            view.alpha = idleAlpha
            windowManager.addView(view, params)
            isBubbleAttached = true
        } catch (_: Exception) {
            isBubbleAttached = false
        }
    }

    private fun showPreRecordOverlay() {
        if (!canDrawOverlays(this)) return
        detachBubbleImmediate()
        detachPopupImmediate()
        overlayMode = OverlayMode.PRE_RECORD
        postRecordEntityState.value = null
        attachGlassPopupWindow(isPostRecord = false)
    }

    private fun showPostRecordOverlay(entity: RecordingEntity) {
        if (!canDrawOverlays(this)) return
        detachBubbleImmediate()
        detachPopupImmediate()
        overlayMode = OverlayMode.POST_RECORD
        postRecordEntityState.value = entity
        attachGlassPopupWindow(isPostRecord = true)
    }

    private fun attachGlassPopupWindow(isPostRecord: Boolean) {
        val screen = getUsableScreenSize()
        val cardWidth = ((screen.first - dp(36)) * 0.85f).toInt().coerceIn(dp(268), dp(324))
        val targetWidth = cardWidth + dp(28) // Extra 14dp on each side so soft neon bloom never clips

        @Suppress("DEPRECATION")
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }

        // Do NOT set FLAG_BLUR_BEHIND on TYPE_APPLICATION_OVERLAY: OEM compositors (e.g. One UI)
        // draw a dark rectangular box extending outside rounded corners while leaving wallpaper text sharp.
        val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE

        val params = WindowManager.LayoutParams(
            targetWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ((screen.first - targetWidth) / 2).coerceIn(0, (screen.first - targetWidth).coerceAtLeast(0))
            y = (screen.second * if (isPostRecord) 0.25f else 0.18f).toInt().coerceAtLeast(0)
            dimAmount = 0f
        }
        popupParams = params

        val owner = OverlayLifecycleOwner().also { it.onCreate() }
        popupLifecycleOwner = owner

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setPadding(0, 0, 0, 0)
            clipChildren = false
            clipToPadding = false
            setContent {
                MyApplicationTheme {
                    val settings by appContainer().settingsRepository.settings.collectAsState(
                        initial = com.example.data.model.RecorderSettings()
                    )
                    val visible by popupVisibleState
                    val savedEntity by postRecordEntityState
                    val osBlurActive = com.example.ui.components.rememberCrossWindowBlurEnabled()

                    if (!isPostRecord) {
                        PreRecordGlassPopup(
                            settings = settings,
                            visible = visible,
                            useTranslucentGlass = true,
                            osBlurActive = osBlurActive,
                            onSelectMode = { mode ->
                                scope.launch {
                                    appContainer().settingsRepository.setRecordingMode(mode)
                                }
                            },
                            onSelectOrientation = { orientation ->
                                scope.launch {
                                    appContainer().settingsRepository.setOrientation(orientation)
                                }
                            },
                            onSelectResolution = { res ->
                                scope.launch {
                                    appContainer().settingsRepository.setResolution(res)
                                }
                            },
                            onSelectFps = { fps ->
                                scope.launch {
                                    appContainer().settingsRepository.setFps(fps)
                                }
                            },
                            onSelectAudio = { audio ->
                                scope.launch {
                                    appContainer().settingsRepository.setAudioSource(audio)
                                }
                            },
                            onToggleMic = {
                                scope.launch {
                                    val next = when (settings.audioSource) {
                                        AudioSourceOption.NONE -> AudioSourceOption.MIC
                                        AudioSourceOption.INTERNAL -> AudioSourceOption.BOTH
                                        AudioSourceOption.MIC -> AudioSourceOption.NONE
                                        AudioSourceOption.BOTH -> AudioSourceOption.INTERNAL
                                    }
                                    appContainer().settingsRepository.setAudioSource(next)
                                }
                            },
                            onStartRecording = {
                                dismissPopupWithAnimation {
                                    overlayMode = OverlayMode.HIDDEN
                                    detachAllOverlaysImmediate()
                                    launchQuickRecord(skipPopup = true)
                                }
                            },
                            onMinimize = {
                                dismissPopupWithAnimation {
                                    if (bubbleEnabled && canDrawOverlays(this@FloatingBubbleService)) {
                                        showBubbleOverlay()
                                    } else {
                                        overlayMode = OverlayMode.HIDDEN
                                        maybeStopIfIdleAndBubbleOff()
                                    }
                                }
                            },
                            onOpenSettings = {
                                dismissPopupWithAnimation {
                                    openMainTab("settings")
                                    afterPopupDismissed()
                                }
                            },
                            onClose = {
                                dismissPopupWithAnimation {
                                    afterPopupDismissed()
                                }
                            }
                        )
                    } else {
                        val currentEntity = savedEntity
                        if (currentEntity != null) {
                            PostRecordGlassPopup(
                                recording = currentEntity,
                                visible = visible,
                                useTranslucentGlass = true,
                                osBlurActive = osBlurActive,
                                onPlay = {
                                    dismissPopupWithAnimation {
                                        appContainer().sessionStateHolder.setLastSavedRecording(null)
                                        openMainWithAction(playRecordingId = currentEntity.id)
                                        afterPopupDismissed()
                                    }
                                },
                                onEdit = {
                                    dismissPopupWithAnimation {
                                        appContainer().sessionStateHolder.setLastSavedRecording(null)
                                        openMainWithAction(editRecordingId = currentEntity.id)
                                        afterPopupDismissed()
                                    }
                                },
                                onShare = {
                                    // Keep Popup 2 pinned until user explicitly closes with X
                                    shareRecording(currentEntity)
                                },
                                onOpenGallery = {
                                    dismissPopupWithAnimation {
                                        appContainer().sessionStateHolder.setLastSavedRecording(null)
                                        openMainTab("recordings")
                                        afterPopupDismissed()
                                    }
                                },
                                onDismiss = {
                                    dismissPopupWithAnimation {
                                        appContainer().sessionStateHolder.setLastSavedRecording(null)
                                        afterPopupDismissed()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        val wrapper = DraggableOverlayLayout(
            context = this,
            onDragMove = ::updatePopupPosition,
            getCurrentWindowPos = {
                val p = popupParams
                if (p != null) p.x to p.y else 0 to 0
            }
        ).apply {
            // CRITICAL: WindowRecomposer looks up ViewTree owners from the WindowManager root view
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            clipChildren = false
            clipToPadding = false
            addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        popupComposeView = composeView
        popupWrapperView = wrapper
        popupVisibleState.value = false

        try {
            windowManager.addView(wrapper, params)
            isPopupAttached = true
            mainHandler.post { popupVisibleState.value = true }
        } catch (_: Exception) {
            isPopupAttached = false
            popupLifecycleOwner?.onDestroy()
            popupLifecycleOwner = null
            popupComposeView = null
            popupWrapperView = null
        }
    }

    private fun updatePopupPosition(newX: Int, newY: Int) {
        val params = popupParams ?: return
        val wrapper = popupWrapperView ?: return
        if (!isPopupAttached) return
        val screen = getUsableScreenSize()
        val w = wrapper.width.takeIf { it > 0 } ?: params.width
        val h = wrapper.height.takeIf { it > 0 } ?: dp(260)
        // Allow dragging smoothly to ALL 4 sides & corners while keeping window reachable
        params.x = newX.coerceIn(0, (screen.first - w).coerceAtLeast(0))
        params.y = newY.coerceIn(0, (screen.second - h).coerceAtLeast(0))
        try {
            windowManager.updateViewLayout(wrapper, params)
        } catch (_: Exception) {
        }
    }

    private fun dismissPopupWithAnimation(onFinished: () -> Unit) {
        popupVisibleState.value = false
        scope.launch {
            delay(180L)
            detachPopupImmediate()
            onFinished()
        }
    }

    private fun afterPopupDismissed() {
        overlayMode = OverlayMode.HIDDEN
        if (bubbleEnabled && activePhase == RecordingPhase.IDLE && canDrawOverlays(this)) {
            showBubbleOverlay()
        } else {
            maybeStopIfIdleAndBubbleOff()
        }
    }

    private fun maybeStopIfIdleAndBubbleOff() {
        if (!bubbleEnabled && !isPopupAttached && activePhase == RecordingPhase.IDLE) {
            overlayMode = OverlayMode.HIDDEN
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun shareRecording(entity: RecordingEntity) {
        val shareUri = appContainer().recordingsRepository.getShareUri(entity)
        if (shareUri == null) {
            Toast.makeText(this, getString(R.string.msg_file_missing), Toast.LENGTH_SHORT).show()
            return
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_TITLE, entity.displayName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, getString(R.string.action_share)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(chooser)
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.msg_share_error), Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildBubbleIfNeeded() {
        if (bubbleView != null) return

        val screen = getUsableScreenSize()
        val bubbleSizePx = dp(52)
        val marginPx = dp(12)

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#B8101418"))
            setStroke(dp(1.5f), Color.parseColor("#CC00D5E8"))
        }

        val ring = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(dp(1.5f), Color.parseColor("#CCFF3045"))
            }
        }

        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FFFF3045"))
            }
        }

        val bubble = FrameLayout(this).apply {
            background = bg
            contentDescription = getString(R.string.floating_bubble_title)
            elevation = dp(8).toFloat()
            alpha = idleAlpha
            addView(ring, FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
            addView(dot, FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER))
        }
        bubbleView = bubble

        @Suppress("DEPRECATION")
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            bubbleSizePx,
            bubbleSizePx,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screen.first - bubbleSizePx - marginPx).coerceAtLeast(0)
            y = (screen.second * 0.42f).toInt().coerceAtLeast(dp(64))
        }
        bubbleParams = params

        attachBubbleDragAndTapListener(bubble, params)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachBubbleDragAndTapListener(view: View, params: WindowManager.LayoutParams) {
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
                    view.animate().alpha(0.95f).setDuration(120L).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragging = true
                    }
                    if (dragging && isBubbleAttached) {
                        val screen = getUsableScreenSize()
                        val w = params.width.coerceAtLeast(dp(52))
                        val h = params.height.coerceAtLeast(dp(52))
                        params.x = (startX + dx).coerceIn(0, (screen.first - w).coerceAtLeast(0))
                        params.y = (startY + dy).coerceIn(dp(24), (screen.second - h - dp(24)).coerceAtLeast(dp(24)))
                        safeUpdateBubbleLayout(params)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        snapBubbleToEdge(params)
                        view.animate().alpha(idleAlpha).setDuration(240L).start()
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        // Tapping the floating bubble opens Glassmorphism Popup 1 directly over other apps
                        showPreRecordOverlay()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun snapBubbleToEdge(params: WindowManager.LayoutParams) {
        val screen = getUsableScreenSize()
        val w = params.width.coerceAtLeast(dp(52))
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
                if (!isBubbleAttached) return@addUpdateListener
                params.x = anim.animatedValue as Int
                safeUpdateBubbleLayout(params)
            }
            start()
        }
    }

    private fun safeUpdateBubbleLayout(params: WindowManager.LayoutParams) {
        val view = bubbleView ?: return
        if (!isBubbleAttached) return
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Exception) {
        }
    }

    private fun detachBubbleImmediate() {
        snapAnimator?.cancel()
        val view = bubbleView ?: return
        if (!isBubbleAttached) return
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: Exception) {
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
            }
        } finally {
            isBubbleAttached = false
        }
    }

    private fun detachPopupImmediate() {
        popupVisibleState.value = false
        val wrapper = popupWrapperView
        if (wrapper != null && isPopupAttached) {
            try {
                windowManager.removeViewImmediate(wrapper)
            } catch (_: Exception) {
                try {
                    windowManager.removeView(wrapper)
                } catch (_: Exception) {
                }
            }
        }
        isPopupAttached = false
        popupWrapperView = null
        popupComposeView = null
        popupLifecycleOwner?.onDestroy()
        popupLifecycleOwner = null
        popupParams = null
    }

    fun detachAllOverlaysImmediate() {
        detachPopupImmediate()
        detachBubbleImmediate()
        overlayMode = OverlayMode.HIDDEN
    }

    private fun launchQuickRecord(skipPopup: Boolean) {
        val intent = Intent(this, QuickRecordActivity::class.java).apply {
            action = MainActivity.ACTION_QUICK_RECORD
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(QuickRecordActivity.EXTRA_SKIP_POPUP, skipPopup)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun openMainTab(tab: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, tab)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun openMainWithAction(
        editRecordingId: Long? = null,
        playRecordingId: Long? = null
    ) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            editRecordingId?.let { putExtra(MainActivity.EXTRA_EDIT_RECORDING_ID, it) }
            playRecordingId?.let { putExtra(MainActivity.EXTRA_PLAY_RECORDING_ID, it) }
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        try {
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
        } catch (_: Exception) {
            // Avoid fatal ForegroundServiceStartNotAllowedException / SecurityException on strict OEM ROMs
        }
    }

    private fun stopForegroundCompat() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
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

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val screen = getUsableScreenSize()
        bubbleParams?.let { params ->
            if (isBubbleAttached) {
                val bubbleSize = dp(52)
                val marginPx = dp(12)
                params.x = if (isBubbleOnRight) {
                    (screen.first - bubbleSize - marginPx).coerceAtLeast(0)
                } else {
                    marginPx
                }
                params.y = params.y.coerceIn(dp(24), (screen.second - bubbleSize - dp(24)).coerceAtLeast(dp(24)))
                safeUpdateBubbleLayout(params)
            }
        }
        popupParams?.let { params ->
            val wrapper = popupWrapperView
            if (isPopupAttached && wrapper != null) {
                val cardWidth = ((screen.first - dp(36)) * 0.85f).toInt().coerceIn(dp(268), dp(324))
                val targetWidth = cardWidth + dp(28)
                params.width = targetWidth
                params.x = params.x.coerceIn(0, (screen.first - targetWidth).coerceAtLeast(0))
                val h = wrapper.height.takeIf { it > 0 } ?: dp(260)
                params.y = params.y.coerceIn(0, (screen.second - h).coerceAtLeast(0))
                try {
                    windowManager.updateViewLayout(wrapper, params)
                } catch (_: Exception) {
                }
            }
        }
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
        detachAllOverlaysImmediate()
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
        const val ACTION_SHOW_PRE_RECORD = "com.example.recorder.ACTION_SHOW_PRE_RECORD"
        const val ACTION_SHOW_POST_RECORD = "com.example.recorder.ACTION_SHOW_POST_RECORD"
        const val EXTRA_RECORDING_ID = "extra_recording_id"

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

        fun showPreRecordPopup(context: Context): Boolean {
            if (!canDrawOverlays(context)) return false
            val active = instance
            if (active != null) {
                active.mainHandler.post {
                    active.startForegroundCompat()
                    active.showPreRecordOverlay()
                }
                return true
            }
            val intent = Intent(context, FloatingBubbleService::class.java).apply {
                action = ACTION_SHOW_PRE_RECORD
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (_: Exception) {
                try {
                    context.startService(intent)
                    true
                } catch (_: Exception) {
                    false
                }
            }
        }

        fun showPostRecordPopup(context: Context, recordingId: Long): Boolean {
            if (!canDrawOverlays(context)) return false
            val intent = Intent(context, FloatingBubbleService::class.java).apply {
                action = ACTION_SHOW_POST_RECORD
                putExtra(EXTRA_RECORDING_ID, recordingId)
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (_: Exception) {
                try {
                    context.startService(intent)
                    true
                } catch (_: Exception) {
                    false
                }
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, FloatingBubbleService::class.java))
            } catch (_: Exception) {
            }
        }

        /**
         * Synchronously detaches all overlay windows (bubble & glass popups) right before
         * capture starts so zero overlay pixels appear in the recorded video.
         */
        fun hideImmediately(context: Context) {
            val active = instance ?: return
            if (Looper.myLooper() == Looper.getMainLooper()) {
                active.detachAllOverlaysImmediate()
            } else {
                active.mainHandler.post { active.detachAllOverlaysImmediate() }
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
