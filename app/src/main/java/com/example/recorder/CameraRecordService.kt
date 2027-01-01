package com.example.recorder

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.PostRecordPopupActivity
import com.example.R
import com.example.RekamLayarApp
import com.example.data.local.StorageVolumeHelper
import com.example.data.model.AudioSourceOption
import com.example.data.model.CaptureOrientation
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

/**
 * Native Camera2 + MediaRecorder foreground service for "Cam Only" mode.
 * Auto-saves the finished clip (single copy to Gallery or SAF) and triggers Popup 2.
 */
class CameraRecordService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null

    private var isRecording = false
    private var isStopping = false
    private var startElapsedRealtime = 0L
    private var activeWidth = 1280
    private var activeHeight = 720
    private var activeFps = 30
    private var activeAudio: AudioSourceOption = AudioSourceOption.MIC

    private fun appContainer() = (application as RekamLayarApp).container

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val res = intent.getStringExtra(ScreenRecordService.EXTRA_RESOLUTION)?.let { n ->
                    VideoResolution.entries.firstOrNull { it.name == n }
                } ?: VideoResolution.P1080
                val fps = intent.getIntExtra(ScreenRecordService.EXTRA_FPS, 30).let { v ->
                    VideoFps.entries.firstOrNull { it.value == v }
                } ?: VideoFps.FPS_30
                val bitrate = intent.getStringExtra(ScreenRecordService.EXTRA_BITRATE)?.let { n ->
                    VideoBitrate.entries.firstOrNull { it.name == n }
                } ?: VideoBitrate.AUTO
                val audio = intent.getStringExtra(ScreenRecordService.EXTRA_AUDIO_SOURCE)?.let { n ->
                    AudioSourceOption.entries.firstOrNull { it.name == n }
                } ?: AudioSourceOption.MIC
                val orientation = intent.getStringExtra(ScreenRecordService.EXTRA_ORIENTATION)?.let { n ->
                    CaptureOrientation.entries.firstOrNull { it.name == n }
                } ?: CaptureOrientation.AUTO
                startCameraRecording(res, fps, bitrate, audio, orientation)
            }
            ACTION_STOP -> stopAndSave()
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startCameraRecording(
        resolution: VideoResolution,
        fps: VideoFps,
        bitrateOption: VideoBitrate,
        requestedAudio: AudioSourceOption,
        orientation: CaptureOrientation
    ) {
        if (isRecording) return
        val camGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!camGranted) {
            appContainer().sessionStateHolder.emitError(getString(R.string.msg_camera_permission_needed))
            stopSelf()
            return
        }

        val micGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val recordMic = requestedAudio.requiresMicPermission && micGranted
        activeAudio = if (recordMic) AudioSourceOption.MIC else AudioSourceOption.NONE

        FloatingBubbleService.hideImmediately(this)
        startForegroundCompat(0L, recordMic)

        try {
            val manager = getSystemService(CameraManager::class.java)
            val cameraId = manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
            } ?: manager.cameraIdList.firstOrNull()
                ?: throw IllegalStateException(getString(R.string.msg_camera_unavailable))

            val (rawW, rawH) = when (resolution) {
                VideoResolution.P480 -> 854 to 480
                VideoResolution.P720 -> 1280 to 720
                else -> 1280 to 720
            }
            val (w, h) = when (orientation) {
                CaptureOrientation.PORTRAIT -> rawW to rawH // sensor landscape + 270 hint yields portrait playback
                else -> rawW to rawH
            }
            activeWidth = if (orientation == CaptureOrientation.PORTRAIT) h else w
            activeHeight = if (orientation == CaptureOrientation.PORTRAIT) w else h
            activeFps = fps.value.coerceAtMost(30)
            val bitrate = bitrateOption.bitsPerSecond ?: Formatters.computeAdaptiveBitrate(w, h, activeFps)

            val file = appContainer().recordingsRepository.createNewOutputFile()
            outputFile = file

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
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
                setVideoSize(w, h)
                setVideoFrameRate(activeFps)
                setVideoEncodingBitRate(bitrate)
                if (orientation == CaptureOrientation.PORTRAIT) {
                    setOrientationHint(270)
                } else if (orientation == CaptureOrientation.LANDSCAPE) {
                    setOrientationHint(0)
                }
                if (recordMic) {
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioSamplingRate(44_100)
                    setAudioEncodingBitRate(128_000)
                }
                prepare()
            }
            mediaRecorder = recorder

            cameraThread = HandlerThread("KenzoCamRecord").apply { start() }
            cameraHandler = Handler(cameraThread!!.looper)

            manager.openCamera(
                cameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        cameraDevice = camera
                        startCaptureSession(camera, recorder)
                    }
                    override fun onDisconnected(camera: CameraDevice) {
                        camera.close()
                        cameraDevice = null
                        if (isRecording && !isStopping) stopAndSave()
                    }
                    override fun onError(camera: CameraDevice, error: Int) {
                        camera.close()
                        cameraDevice = null
                        failAndStop(getString(R.string.msg_camera_unavailable))
                    }
                },
                cameraHandler
            )
        } catch (e: Exception) {
            failAndStop(e.localizedMessage ?: getString(R.string.msg_camera_unavailable))
        }
    }

    @Suppress("DEPRECATION")
    private fun startCaptureSession(camera: CameraDevice, recorder: MediaRecorder) {
        try {
            val recSurface = recorder.surface
            val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                addTarget(recSurface)
            }
            camera.createCaptureSession(
                listOf(recSurface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        captureSession = session
                        try {
                            session.setRepeatingRequest(req.build(), null, cameraHandler)
                            recorder.start()
                            isRecording = true
                            isStopping = false
                            startElapsedRealtime = SystemClock.elapsedRealtime()
                            appContainer().sessionStateHolder.markRecordingStarted(
                                width = activeWidth,
                                height = activeHeight,
                                fps = activeFps,
                                audioSource = activeAudio
                            )
                            startTimerLoop()
                        } catch (e: Exception) {
                            failAndStop(e.localizedMessage ?: "Gagal merekam kamera")
                        }
                    }
                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        failAndStop("Konfigurasi kamera gagal")
                    }
                },
                cameraHandler
            )
        } catch (e: Exception) {
            failAndStop(e.localizedMessage ?: "Gagal memulai kamera")
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && isRecording) {
                val elapsed = (SystemClock.elapsedRealtime() - startElapsedRealtime).coerceAtLeast(0L)
                appContainer().sessionStateHolder.updateElapsed(elapsed)
                updateNotification(elapsed)
                delay(500L)
            }
        }
    }

    private fun stopAndSave() {
        if (isStopping) return
        isStopping = true
        timerJob?.cancel()
        val elapsedMs = if (startElapsedRealtime > 0L) {
            (SystemClock.elapsedRealtime() - startElapsedRealtime).coerceAtLeast(0L)
        } else 0L
        isRecording = false
        appContainer().sessionStateHolder.updatePhase(RecordingPhase.SAVING)

        val fileToSave = outputFile
        outputFile = null
        val savedW = activeWidth
        val savedH = activeHeight
        val savedFps = activeFps
        val savedAudio = activeAudio.label

        scope.launch(Dispatchers.IO) {
            cleanup()
            val cfg = try {
                appContainer().settingsRepository.settings.first()
            } catch (_: Exception) {
                null
            }
            val activeVolume = StorageVolumeHelper.resolveActiveVolume(
                this@CameraRecordService,
                cfg?.storageVolumeId ?: StorageVolumeHelper.DEFAULT_VOLUME_ID,
                cfg?.customStorageTreeUri
            )

            if (fileToSave != null && fileToSave.exists() && fileToSave.length() > 0L) {
                val savedEntity = appContainer().recordingsRepository.registerCompletedRecording(
                    file = fileToSave,
                    width = savedW,
                    height = savedH,
                    fps = savedFps,
                    audioSource = savedAudio,
                    fallbackDurationMs = elapsedMs,
                    autoExportToGallery = cfg?.autoExportToGallery ?: true,
                    targetVolume = activeVolume
                )
                if (savedEntity != null) {
                    val holder = appContainer().sessionStateHolder
                    holder.setLastSavedRecording(savedEntity)
                    holder.emitSaved(savedEntity)
                    mainHandler.post {
                        if (!holder.isMainActivityVisible) {
                            if (FloatingBubbleService.canDrawOverlays(this@CameraRecordService)) {
                                FloatingBubbleService.showPostRecordPopup(this@CameraRecordService, savedEntity.id)
                            } else {
                                val popupIntent = Intent(this@CameraRecordService, PostRecordPopupActivity::class.java).apply {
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
                    appContainer().sessionStateHolder.emitError(getString(R.string.msg_recording_error, "File kosong"))
                }
            } else {
                fileToSave?.delete()
                appContainer().sessionStateHolder.emitError(getString(R.string.msg_recording_error, "Tidak ada data video"))
            }

            appContainer().sessionStateHolder.markIdle()
            mainHandler.post {
                ServiceCompat.stopForeground(this@CameraRecordService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun failAndStop(message: String) {
        cleanup()
        outputFile?.delete()
        outputFile = null
        appContainer().sessionStateHolder.markIdle()
        appContainer().sessionStateHolder.emitError(message)
        mainHandler.post {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun cleanup() {
        try {
            captureSession?.close()
        } catch (_: Exception) {
        }
        captureSession = null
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
        try {
            cameraDevice?.close()
        } catch (_: Exception) {
        }
        cameraDevice = null
        try {
            cameraThread?.quitSafely()
        } catch (_: Exception) {
        }
        cameraThread = null
        cameraHandler = null
    }

    private fun startForegroundCompat(elapsedMs: Long, includeMic: Boolean) {
        val notification = buildNotification(elapsedMs)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val type = if (includeMic) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun updateNotification(elapsedMs: Long) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(elapsedMs))
    }

    private fun buildNotification(elapsedMs: Long): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            701,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPending = PendingIntent.getService(
            this,
            702,
            Intent(this, CameraRecordService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_record)
            .setContentTitle(getString(R.string.mode_cam_only))
            .setContentText("${Formatters.formatTimecodeFull(elapsedMs)} • ${getString(R.string.notif_text_tap_open)}")
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.action_stop_record), stopPending)
            .build()
    }

    override fun onDestroy() {
        timerJob?.cancel()
        if (!isStopping) cleanup()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "kenzo_camera_record_channel"
        private const val NOTIFICATION_ID = 4204
        const val ACTION_START = "com.example.recorder.ACTION_CAMERA_START"
        const val ACTION_STOP = "com.example.recorder.ACTION_CAMERA_STOP"

        fun sendStop(context: Context) {
            try {
                context.startService(
                    Intent(context, CameraRecordService::class.java).apply { action = ACTION_STOP }
                )
            } catch (_: Exception) {
            }
        }
    }
}
