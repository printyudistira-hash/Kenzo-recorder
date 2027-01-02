package com.example.recorder

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.QuickRecordActivity
import com.example.R
import com.example.RekamLayarApp
import com.example.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class RecordTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        val holder = (application as RekamLayarApp).container.sessionStateHolder
        stateJob?.cancel()
        stateJob = scope.launch {
            holder.state.collect { state ->
                updateTileUI(state)
            }
        }
    }

    override fun onStopListening() {
        stateJob?.cancel()
        stateJob = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val holder = (application as RekamLayarApp).container.sessionStateHolder
        when (holder.state.value.phase) {
            RecordingPhase.RECORDING, RecordingPhase.PAUSED -> {
                ScreenRecordService.sendAction(this, ScreenRecordService.ACTION_STOP)
                CameraRecordService.sendStop(this)
            }
            else -> {
                // QuickRecordActivity reliably collapses the Quick Settings panel on all Android versions:
                // if overlay permission is granted it opens the real floating Glass Popup 1 and finishes immediately;
                // otherwise it renders Popup 1 inline over a translucent window.
                val intent = Intent(this, QuickRecordActivity::class.java).apply {
                    action = ACTION_QUICK_RECORD
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(QuickRecordActivity.EXTRA_SHOW_POPUP1, true)
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        val pendingIntent = PendingIntent.getActivity(
                            this,
                            901,
                            intent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        startActivityAndCollapse(pendingIntent)
                    } else {
                        @Suppress("DEPRECATION")
                        startActivityAndCollapse(intent)
                    }
                } catch (_: Exception) {
                    try {
                        startActivity(intent)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private fun updateTileUI(session: RecordingSessionState) {
        val tile = qsTile ?: return
        when (session.phase) {
            RecordingPhase.RECORDING -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = getString(R.string.qs_tile_stop_label)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "${Formatters.formatDuration(session.elapsedMs)} • ${getString(R.string.status_recording)}"
                }
            }
            RecordingPhase.PAUSED -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = getString(R.string.qs_tile_stop_label)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "${Formatters.formatDuration(session.elapsedMs)} • ${getString(R.string.status_paused)}"
                }
            }
            RecordingPhase.COUNTDOWN -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = getString(R.string.status_countdown)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "${session.countdownRemaining} dtk"
                }
            }
            RecordingPhase.SAVING -> {
                tile.state = Tile.STATE_UNAVAILABLE
                tile.label = getString(R.string.status_saving)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = null
                }
            }
            RecordingPhase.IDLE -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.qs_tile_label)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.qs_tile_subtitle_idle)
                }
            }
        }
        try {
            tile.updateTile()
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        stateJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_QUICK_RECORD = "com.example.ACTION_QUICK_RECORD"
    }
}
