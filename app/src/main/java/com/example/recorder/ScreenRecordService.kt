package com.example.recorder

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.PostRecordPopupActivity
import com.example.R
import com.example.RekamLayarApp
import com.example.data.local.RecordingEntity
import com.example.data.local.StorageVolumeHelper
import com.example.data.model.AudioSourceOption
import com.example.data.model.CaptureOrientation
import com.example.data.model.RecordingMode
import com.example.data.model.VideoBitrate
import com.example.data.model.VideoFps
import com.example.data.model.VideoResolution
import com.example.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class ScreenRecordService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var codecRecorder: MediaCodecAudioVideoRecorder? = null
    private var cameraPipOverlay: CameraPipOverlay? = null
    private var outputFile: File? = null

    private var isRecording = false
    private var isPaused = false
    private var activeStartElapsedRealtime = 0L
    private var accumulatedElapsedMs = 0L
    private var activeWidth = 0
    private var activeHeight = 0
    private var activeFps = 30
    private var activeAudioSource: AudioSourceOption = AudioSourceOption.MIC
    private var activeMode: RecordingMode = RecordingMode.SCREEN_ONLY
    private var isStopping = false

    private val mainHandler = Handler(Looper.getMainLooper())

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            if (isRecording && !isStopping) {
                stopRecordingAndFinalize()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val projectionData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                val resolution = intent.getStringExtra(EXTRA_RESOLUTION)?.let { name ->
                    VideoResolution.entries.firstOrNull { it.name == name }
                } ?: VideoResolution.P1080
                val fps = intent.getIntExtra(EXTRA_FPS, 30).let { v ->
                    VideoFps.entries.firstOrNull { it.value == v }
                } ?: VideoFps.FPS_30
                val bitrate = intent.getStringExtra(EXTRA_BITRATE)?.let { name ->
                    VideoBitrate.entries.firstOrNull { it.name == name }
                } ?: VideoBitrate.AUTO
                val audio = intent.getStringExtra(EXTRA_AUDIO_SOURCE)?.let { name ->
                    AudioSourceOption.entries.firstOrNull { it.name == name }
                } ?: AudioSourceOption.MIC
                val orientation = intent.getStringExtra(EXTRA_ORIENTATION)?.let { name ->
                    CaptureOrientation.entries.firstOrNull { it.name == name }
                } ?: CaptureOrientation.AUTO
                val mode = intent.getStringExtra(EXTRA_RECORDING_MODE)?.let { name ->
                    RecordingMode.entries.firstOrNull { it.name == name }
                } ?: RecordingMode.SCREEN_ONLY

                if (resultCode != Activity.RESULT_OK || projectionData == null) {
                    appContainer().sessionStateHolder.emitError(getString(R.string.msg_projection_denied))
                    stopSelf()
                    return START_NOT_STICKY
                }

                startRecordingSession(resultCode, projectionData, resolution, fps, bitrate, audio, orientation, mode)
            }
            ACTION_PAUSE -> pauseRecording()
            ACTION_RESUME -> resumeRecording()
            ACTION_STOP -> stopRecordingAndFinalize()
        }
        return START_NOT_STICKY
    }

    private fun appContainer() = (application as RekamLayarApp).container

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun startRecordingSession(
        resultCode: Int,
        projectionData: Intent,
        resolution: VideoResolution,
        fps: VideoFps,
        bitrateOption: VideoBitrate,
        requestedAudio: AudioSourceOption,
        orientation: CaptureOrientation,
        mode: RecordingMode
    ) {
        if (isRecording) return

        val micGranted = hasRecordAudioPermission()
        val camGranted = hasCameraPermission()
        val useCameraPip = mode == RecordingMode.SCREEN_AND_CAM && camGranted && FloatingBubbleService.canDrawOverlays(this)

        var effectiveAudio = requestedAudio
        if (effectiveAudio.requiresMicPermission && !micGranted) {
            effectiveAudio = if (effectiveAudio == AudioSourceOption.BOTH && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appContainer().sessionStateHolder.emitNotice(getString(R.string.msg_permission_mic_denied))
                AudioSourceOption.INTERNAL
            } else {
                appContainer().sessionStateHolder.emitNotice(getString(R.string.msg_permission_mic_denied))
                AudioSourceOption.NONE
            }
        }
        if (effectiveAudio.requiresInternalCapture && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            appContainer().sessionStateHolder.emitNotice(getString(R.string.msg_internal_audio_fallback))
            effectiveAudio = if (micGranted) AudioSourceOption.MIC else AudioSourceOption.NONE
        }

        // Ensure floating bubble & popups are completely detached before any screen frame is captured
        FloatingBubbleService.hideImmediately(this)

        val useMicFgs = effectiveAudio.usesMicrophoneServiceType && micGranted
        startServiceInForeground(
            paused = false,
            elapsedMs = 0L,
            includeMicrophoneType = useMicFgs,
            includeCameraType = useCameraPip
        )

        try {
            val metrics = getRealDisplayMetrics()
            val forcePortrait = when (orientation) {
                CaptureOrientation.PORTRAIT -> true
                CaptureOrientation.LANDSCAPE -> false
                CaptureOrientation.AUTO -> null
            }
            val (width, height) = Formatters.computeSafeDimensions(
                rawWidth = metrics.widthPixels,
                rawHeight = metrics.heightPixels,
                maxShortSide = resolution.maxShortSide,
                forcePortrait = forcePortrait
            )
            val bitrate = bitrateOption.bitsPerSecond
                ?: Formatters.computeAdaptiveBitrate(width, height, fps.value)

            val file = appContainer().recordingsRepository.createNewOutputFile()
            outputFile = file
            activeWidth = width
            activeHeight = height
            activeFps = fps.value
            activeAudioSource = effectiveAudio
            activeMode = mode

            val projectionManager = getSystemService(MediaProjectionManager::class.java)
            val projection = projectionManager.getMediaProjection(resultCode, projectionData)
                ?: throw IllegalStateException("MediaProjection tidak tersedia.")
            mediaProjection = projection
            projection.registerCallback(projectionCallback, mainHandler)

            val targetSurface = if (effectiveAudio.requiresInternalCapture && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val recorder = MediaCodecAudioVideoRecorder(
                    outputFile = file,
                    width = width,
                    height = height,
                    fps = fps.value,
                    videoBitrate = bitrate,
                    mediaProjection = projection,
                    includeInternalAudio = true,
                    includeMicAudio = effectiveAudio == AudioSourceOption.BOTH && micGranted
                )
                recorder.prepareAndStart()
                codecRecorder = recorder
                recorder.inputSurface ?: throw IllegalStateException("Surface encoder tidak tersedia.")
            } else {
                val recorder = createMediaRecorder(
                    file = file,
                    width = width,
                    height = height,
                    fps = fps.value,
                    bitrate = bitrate,
                    recordMic = effectiveAudio == AudioSourceOption.MIC && micGranted
                )
                recorder.prepare()
                mediaRecorder = recorder
                recorder.surface
            }

            virtualDisplay = projection.createVirtualDisplay(
                "RekamLayarDisplay",
                width,
                height,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                targetSurface,
                null,
                mainHandler
            )

            mediaRecorder?.start()

            if (useCameraPip) {
                mainHandler.post {
                    val pip = CameraPipOverlay(this@ScreenRecordService)
                    pip.show()
                    cameraPipOverlay = pip
                }
            }

            isRecording = true
            isPaused = false
            isStopping = false
            accumulatedElapsedMs = 0L
            activeStartElapsedRealtime = SystemClock.elapsedRealtime()

            appContainer().sessionStateHolder.markRecordingStarted(
                width = width,
                height = height,
                fps = fps.value,
                audioSource = effectiveAudio
            )
            startTimerLoop()
        } catch (e: Exception) {
            cleanupCaptureObjects()
            outputFile?.delete()
            outputFile = null
            appContainer().sessionStateHolder.markIdle()
            appContainer().sessionStateHolder.emitError(
                getString(R.string.msg_recording_error, e.localizedMessage ?: "Unknown error")
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    @Suppress("DEPRECATION")
    private fun createMediaRecorder(
        file: File,
        width: Int,
        height: Int,
        fps: Int,
        bitrate: Int,
        recordMic: Boolean
    ): MediaRecorder {
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            MediaRecorder()
        }
        recorder.apply {
            if (recordMic) {
                setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setOutputFile(file.absolutePath)
            setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            setVideoSize(width, height)
            setVideoFrameRate(fps)
            setVideoEncodingBitRate(bitrate)
            if (recordMic) {
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44_100)
                setAudioEncodingBitRate(128_000)
            }
        }
        return recorder
    }

    private fun pauseRecording() {
        if (!isRecording || isPaused || isStopping) return
        try {
            mediaRecorder?.pause()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                codecRecorder?.pause()
            }
            accumulatedElapsedMs += (SystemClock.elapsedRealtime() - activeStartElapsedRealtime).coerceAtLeast(0L)
            isPaused = true
            appContainer().sessionStateHolder.updatePhase(RecordingPhase.PAUSED)
            appContainer().sessionStateHolder.updateElapsed(accumulatedElapsedMs)
            updateNotification(paused = true, elapsedMs = accumulatedElapsedMs)
        } catch (_: Exception) {
        }
    }

    private fun resumeRecording() {
        if (!isRecording || !isPaused || isStopping) return
        try {
            mediaRecorder?.resume()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                codecRecorder?.resume()
            }
            activeStartElapsedRealtime = SystemClock.elapsedRealtime()
            isPaused = false
            appContainer().sessionStateHolder.updatePhase(RecordingPhase.RECORDING)
            updateNotification(paused = false, elapsedMs = accumulatedElapsedMs)
        } catch (_: Exception) {
        }
    }

    private fun stopRecordingAndFinalize() {
        if (isStopping) return
        isStopping = true
        timerJob?.cancel()

        val finalElapsedMs = if (isPaused) {
            accumulatedElapsedMs
        } else {
            accumulatedElapsedMs + (SystemClock.elapsedRealtime() - activeStartElapsedRealtime).coerceAtLeast(0L)
        }

        isRecording = false
        isPaused = false
        appContainer().sessionStateHolder.updatePhase(RecordingPhase.SAVING)

        val fileToSave = outputFile
        outputFile = null
        val savedWidth = activeWidth
        val savedHeight = activeHeight
        val savedFps = activeFps
        val savedAudio = activeAudioSource.label

        serviceScope.launch(Dispatchers.IO) {
            cleanupCaptureObjects()

            val currentSettings = try {
                appContainer().settingsRepository.settings.first()
            } catch (_: Exception) {
                null
            }
            val autoExport = currentSettings?.autoExportToGallery ?: true
            val activeVolume = StorageVolumeHelper.resolveActiveVolume(
                context = this@ScreenRecordService,
                selectedVolumeId = currentSettings?.storageVolumeId ?: StorageVolumeHelper.DEFAULT_VOLUME_ID,
                savedSafUri = currentSettings?.customStorageTreeUri
            )

            if (fileToSave != null && fileToSave.exists() && fileToSave.length() > 0L) {
                // Auto-save single authoritative copy FIRST so Popup 2 displays 100% real
                // thumbnail, duration, filename, and file size from the saved video.
                val savedEntity = appContainer().recordingsRepository.registerCompletedRecording(
                    file = fileToSave,
                    width = savedWidth,
                    height = savedHeight,
                    fps = savedFps,
                    audioSource = savedAudio,
                    fallbackDurationMs = finalElapsedMs.coerceAtLeast(1000L),
                    autoExportToGallery = autoExport,
                    targetVolume = activeVolume
                )

                val holder = appContainer().sessionStateHolder
                if (savedEntity != null) {
                    holder.setLastSavedRecording(savedEntity)
                    holder.emitSaved(savedEntity)

                    if (!holder.isMainActivityVisible) {
                        showCompletedPopupNotification(savedEntity)
                        mainHandler.post {
                            if (FloatingBubbleService.canDrawOverlays(this@ScreenRecordService)) {
                                FloatingBubbleService.showPostRecordPopup(this@ScreenRecordService, savedEntity.id)
                            } else {
                                val popupIntent = Intent(this@ScreenRecordService, PostRecordPopupActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                    putExtra(PostRecordPopupActivity.EXTRA_SAVED_RECORDING_ID, savedEntity.id)
                                }
                                try {
                                    startActivity(popupIntent)
                                } catch (_: Exception) {
                                }
                            }
                        }
                    }
                } else {
                    holder.emitError(getString(R.string.msg_recording_error, "Gagal menyimpan file"))
                }
            } else {
                fileToSave?.delete()
                appContainer().sessionStateHolder.emitError(getString(R.string.msg_recording_error, "Tidak ada data video"))
            }

            appContainer().sessionStateHolder.markIdle()
            mainHandler.post {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun cleanupCaptureObjects() {
        val pip = cameraPipOverlay
        cameraPipOverlay = null
        if (pip != null) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                pip.hide()
            } else {
                mainHandler.post { pip.hide() }
            }
        }

        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null

        try {
            mediaRecorder?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (_: Exception) {
        }
        mediaRecorder = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                codecRecorder?.stopAndRelease()
            } catch (_: Exception) {
            }
            codecRecorder = null
        }

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (isActive && isRecording) {
                val currentElapsed = if (isPaused) {
                    accumulatedElapsedMs
                } else {
                    accumulatedElapsedMs + (SystemClock.elapsedRealtime() - activeStartElapsedRealtime).coerceAtLeast(0L)
                }
                appContainer().sessionStateHolder.updateElapsed(currentElapsed)
                updateNotification(paused = isPaused, elapsedMs = currentElapsed)
                delay(500L)
            }
        }
    }

    private fun getRealDisplayMetrics(): DisplayMetrics {
        val metrics = DisplayMetrics()
        val displayManager = getSystemService(DisplayManager::class.java)
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        val rotation = display?.rotation ?: Surface.ROTATION_0
        val isRotated = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = getSystemService(WindowManager::class.java)
            val bounds = wm.maximumWindowMetrics.bounds
            metrics.widthPixels = bounds.width()
            metrics.heightPixels = bounds.height()
            metrics.densityDpi = resources.configuration.densityDpi
        } else {
            @Suppress("DEPRECATION")
            display?.getRealMetrics(metrics)
            if (metrics.widthPixels <= 0 || metrics.heightPixels <= 0) {
                metrics.setTo(resources.displayMetrics)
            }
        }

        if (isRotated && metrics.heightPixels > metrics.widthPixels) {
            val tmp = metrics.widthPixels
            metrics.widthPixels = metrics.heightPixels
            metrics.heightPixels = tmp
        }
        return metrics
    }

    private fun startServiceInForeground(
        paused: Boolean,
        elapsedMs: Long,
        includeMicrophoneType: Boolean,
        includeCameraType: Boolean
    ) {
        val notification = buildNotification(paused, elapsedMs)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (includeMicrophoneType) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            if (includeCameraType) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            startForeground(NOTIFICATION_ID, notification, type)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)

            val completedChannel = NotificationChannel(
                CHANNEL_COMPLETED_ID,
                getString(R.string.notif_completed_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.notif_completed_channel_desc)
                setShowBadge(true)
            }
            manager.createNotificationChannel(completedChannel)
        }
    }

    private fun showCompletedPopupNotification(saved: RecordingEntity) {
        val openPopupIntent = Intent(this, PostRecordPopupActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(PostRecordPopupActivity.EXTRA_SAVED_RECORDING_ID, saved.id)
        }
        val openPopupPending = PendingIntent.getActivity(
            this,
            601,
            openPopupIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val editPending = PendingIntent.getActivity(
            this,
            602,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_EDIT_RECORDING_ID, saved.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sharePending = PendingIntent.getActivity(
            this,
            603,
            Intent(this, PostRecordPopupActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(PostRecordPopupActivity.EXTRA_SAVED_RECORDING_ID, saved.id)
                putExtra(PostRecordPopupActivity.EXTRA_AUTO_ACTION, PostRecordPopupActivity.ACTION_MODE_SHARE)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val galleryPending = PendingIntent.getActivity(
            this,
            604,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_TAB, "recordings")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_COMPLETED_ID)
            .setSmallIcon(R.drawable.ic_notif_record)
            .setContentTitle(getString(R.string.popup2_title))
            .setContentText("${saved.displayName} • ${Formatters.formatDuration(saved.durationMs)} • ${Formatters.formatFileSize(saved.fileSizeBytes)}")
            .setContentIntent(openPopupPending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND)
            .addAction(0, getString(R.string.popup_action_edit), editPending)
            .addAction(0, getString(R.string.popup_action_share), sharePending)
            .addAction(0, getString(R.string.popup2_action_open_gallery), galleryPending)
            .build()

        try {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID_COMPLETED, notification)
        } catch (_: Exception) {
        }
    }

    private fun updateNotification(paused: Boolean, elapsedMs: Long) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(paused, elapsedMs))
    }

    private fun buildNotification(paused: Boolean, elapsedMs: Long): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, ScreenRecordService::class.java).apply {
            action = if (paused) ACTION_RESUME else ACTION_PAUSE
        }
        val togglePending = PendingIntent.getService(
            this,
            101,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ScreenRecordService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (paused) getString(R.string.notif_title_paused) else getString(R.string.notif_title_recording)
        val timeText = Formatters.formatTimecodeFull(elapsedMs)
        val toggleLabel = if (paused) getString(R.string.action_resume_record) else getString(R.string.action_pause_record)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_record)
            .setContentTitle(title)
            .setContentText("$timeText • ${getString(R.string.notif_text_tap_open)}")
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, toggleLabel, togglePending)
            .addAction(0, getString(R.string.action_stop_record), stopPending)
            .build()
    }

    override fun onDestroy() {
        timerJob?.cancel()
        if (!isStopping) {
            cleanupCaptureObjects()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "rekamlayar_recording_channel"
        private const val CHANNEL_COMPLETED_ID = "kenzo_completed_channel"
        private const val NOTIFICATION_ID = 4201
        const val NOTIFICATION_ID_COMPLETED = 4203

        const val ACTION_START = "com.example.recorder.ACTION_START"
        const val ACTION_PAUSE = "com.example.recorder.ACTION_PAUSE"
        const val ACTION_RESUME = "com.example.recorder.ACTION_RESUME"
        const val ACTION_STOP = "com.example.recorder.ACTION_STOP"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_RESOLUTION = "extra_resolution"
        const val EXTRA_FPS = "extra_fps"
        const val EXTRA_BITRATE = "extra_bitrate"
        const val EXTRA_AUDIO_SOURCE = "extra_audio_source"
        const val EXTRA_ORIENTATION = "extra_orientation"
        const val EXTRA_RECORDING_MODE = "extra_recording_mode"

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, ScreenRecordService::class.java).apply {
                this.action = action
            }
            context.startService(intent)
        }
    }
}
