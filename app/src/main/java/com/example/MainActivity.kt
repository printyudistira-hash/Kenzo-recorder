package com.example

import android.Manifest
import android.app.Activity
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.RecordingEntity
import com.example.data.model.RecordingMode
import com.example.recorder.FloatingBubbleService
import com.example.recorder.RecordTileService
import com.example.recorder.RecordingPhase
import com.example.ui.MainViewModel
import com.example.ui.PendingProjection
import com.example.ui.components.FuturisticSplashScreen
import com.example.ui.components.PermissionsOnboardingDialog
import com.example.ui.components.PostRecordGlassPopup
import com.example.ui.components.checkAppPermissionsStatus
import com.example.ui.components.rememberCrossWindowBlurEnabled
import com.example.ui.screens.PreSaveEditScreen
import com.example.ui.screens.RecordingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.SignalCrimson

enum class AppTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    STUDIO(
        route = "studio",
        labelRes = R.string.nav_studio,
        selectedIcon = Icons.Filled.FiberManualRecord,
        unselectedIcon = Icons.Outlined.RadioButtonChecked
    ),
    RECORDINGS(
        route = "recordings",
        labelRes = R.string.nav_recordings,
        selectedIcon = Icons.Filled.VideoLibrary,
        unselectedIcon = Icons.Outlined.VideoLibrary
    ),
    SETTINGS(
        route = "settings",
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )
}

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_QUICK_RECORD = "com.example.ACTION_QUICK_RECORD"
        const val EXTRA_OPEN_TAB = "extra_open_tab"
        const val EXTRA_EDIT_RECORDING_ID = "extra_edit_recording_id"
        const val EXTRA_PLAY_RECORDING_ID = "extra_play_recording_id"
    }

    private var quickRecordTrigger = mutableIntStateOf(0)
    private var openTabRequest = mutableStateOf<String?>(null)
    private var editRecordingRequest = mutableStateOf<Long?>(null)
    private var playRecordingRequest = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        setContent {
            MyApplicationTheme {
                RekamLayarRoot(
                    quickRecordTrigger = quickRecordTrigger.intValue,
                    openTabRequest = openTabRequest.value,
                    onConsumeOpenTab = { openTabRequest.value = null },
                    editRecordingRequest = editRecordingRequest.value,
                    onConsumeEditRequest = { editRecordingRequest.value = null },
                    playRecordingRequest = playRecordingRequest.value,
                    onConsumePlayRequest = { playRecordingRequest.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == ACTION_QUICK_RECORD) {
            quickRecordTrigger.intValue += 1
        }
        intent.getStringExtra(EXTRA_OPEN_TAB)?.let {
            openTabRequest.value = it
            intent.removeExtra(EXTRA_OPEN_TAB)
        }
        val editId = intent.getLongExtra(EXTRA_EDIT_RECORDING_ID, -1L)
        if (editId > 0L) {
            editRecordingRequest.value = editId
            intent.removeExtra(EXTRA_EDIT_RECORDING_ID)
        }
        val playId = intent.getLongExtra(EXTRA_PLAY_RECORDING_ID, -1L)
        if (playId > 0L) {
            playRecordingRequest.value = playId
            intent.removeExtra(EXTRA_PLAY_RECORDING_ID)
        }
    }
}

@Composable
private fun RekamLayarRoot(
    quickRecordTrigger: Int,
    openTabRequest: String?,
    onConsumeOpenTab: () -> Unit,
    editRecordingRequest: Long?,
    onConsumeEditRequest: () -> Unit,
    playRecordingRequest: Long?,
    onConsumePlayRequest: () -> Unit,
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val pendingDraft by viewModel.pendingDraft.collectAsStateWithLifecycle()
    val lastSavedRecording by viewModel.lastSavedRecording.collectAsStateWithLifecycle()
    val isSavingDraft by viewModel.isSavingDraft.collectAsStateWithLifecycle()
    val allRecordings by viewModel.allRecordings.collectAsStateWithLifecycle()
    val filteredRecordings by viewModel.filteredRecordings.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val selectedSort by viewModel.selectedSort.collectAsStateWithLifecycle()
    val storageInfo by viewModel.storageInfo.collectAsStateWithLifecycle()
    val availableVolumes by viewModel.availableVolumes.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppTab.STUDIO) }
    var playingRecordingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val playingRecording = remember(playingRecordingId, allRecordings) {
        playingRecordingId?.let { id -> allRecordings.firstOrNull { it.id == id } }
    }
    var showQsHelpDialog by remember { mutableStateOf(false) }

    val launchedFromDeepLink = quickRecordTrigger > 0 ||
        openTabRequest != null ||
        editRecordingRequest != null ||
        playRecordingRequest != null
    var showSplash by rememberSaveable { mutableStateOf(!launchedFromDeepLink) }
    var studioEntranceReady by rememberSaveable { mutableStateOf(launchedFromDeepLink) }
    var showPermissionsDialog by rememberSaveable { mutableStateOf(false) }
    var permissionRefreshTick by remember { mutableIntStateOf(0) }
    val osBlurActive = rememberCrossWindowBlurEnabled()
    val prefs = remember(context) {
        context.getSharedPreferences("kenzo_prefs", Context.MODE_PRIVATE)
    }
    val permissionsStatus = remember(context, permissionRefreshTick) {
        checkAppPermissionsStatus(context)
    }

    LaunchedEffect(showSplash, launchedFromDeepLink) {
        if (!showSplash && !launchedFromDeepLink) {
            val alreadyPrompted = prefs.getBoolean("permissions_prompted_v1", false)
            val currentStatus = checkAppPermissionsStatus(context)
            permissionRefreshTick += 1
            if (!alreadyPrompted && !currentStatus.allGranted) {
                showPermissionsDialog = true
            }
        }
    }

    LaunchedEffect(permissionsStatus.allGranted, showPermissionsDialog) {
        if (showPermissionsDialog && permissionsStatus.allGranted) {
            prefs.edit().putBoolean("permissions_prompted_v1", true).apply()
            showPermissionsDialog = false
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Handle deep-link extras from Popup 1, Popup 2, and completion notifications
    LaunchedEffect(openTabRequest) {
        when (openTabRequest) {
            "recordings" -> {
                currentTab = AppTab.RECORDINGS
                onConsumeOpenTab()
            }
            "settings" -> {
                currentTab = AppTab.SETTINGS
                onConsumeOpenTab()
            }
            "studio" -> {
                currentTab = AppTab.STUDIO
                onConsumeOpenTab()
            }
        }
    }

    LaunchedEffect(editRecordingRequest, allRecordings) {
        val targetId = editRecordingRequest ?: return@LaunchedEffect
        val item = allRecordings.firstOrNull { it.id == targetId }
        if (item != null) {
            viewModel.clearLastSavedRecording()
            viewModel.openEditorForRecording(item)
            onConsumeEditRequest()
        }
    }

    LaunchedEffect(playRecordingRequest, allRecordings) {
        val targetId = playRecordingRequest ?: return@LaunchedEffect
        val item = allRecordings.firstOrNull { it.id == targetId }
        if (item != null) {
            viewModel.clearLastSavedRecording()
            playingRecordingId = item.id
            onConsumePlayRequest()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.setMainActivityVisible(true)
                    viewModel.refreshLibraryAndStorage()
                    viewModel.syncFloatingBubbleState()
                    permissionRefreshTick += 1
                }
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.setMainActivityVisible(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.setMainActivityVisible(false)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(settings.floatingBubbleEnabled) {
        if (settings.floatingBubbleEnabled) {
            viewModel.syncFloatingBubbleState()
        }
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startWithCountdownAndLaunchService(
                PendingProjection(resultCode = result.resultCode, data = data)
            )
        } else {
            viewModel.notifyMessage(context.getString(R.string.msg_projection_denied))
        }
    }

    fun launchScreenCapturePrompt() {
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        projectionLauncher.launch(manager.createScreenCaptureIntent())
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val needsMic = settings.audioSource.requiresMicPermission
        if (needsMic && grants[Manifest.permission.RECORD_AUDIO] == false) {
            viewModel.notifyMessage(context.getString(R.string.msg_permission_mic_denied))
        }
        val needsCam = settings.recordingMode == RecordingMode.CAMERA_ONLY ||
            settings.recordingMode == RecordingMode.SCREEN_AND_CAM
        if (needsCam && grants[Manifest.permission.CAMERA] == false) {
            viewModel.notifyMessage(context.getString(R.string.msg_camera_permission_needed))
            if (settings.recordingMode == RecordingMode.CAMERA_ONLY) {
                return@rememberLauncherForActivityResult
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            grants[Manifest.permission.POST_NOTIFICATIONS] == false
        ) {
            viewModel.notifyMessage(context.getString(R.string.msg_permission_notif_hint))
        }
        if (settings.recordingMode == RecordingMode.CAMERA_ONLY) {
            viewModel.startCameraOnlyWithCountdown()
        } else {
            launchScreenCapturePrompt()
        }
    }

    fun requestStartRecording() {
        val needed = mutableListOf<String>()
        if (settings.audioSource.requiresMicPermission &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        val needsCam = settings.recordingMode == RecordingMode.CAMERA_ONLY ||
            settings.recordingMode == RecordingMode.SCREEN_AND_CAM
        if (needsCam &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.CAMERA)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        } else if (settings.recordingMode == RecordingMode.CAMERA_ONLY) {
            viewModel.startCameraOnlyWithCountdown()
        } else {
            launchScreenCapturePrompt()
        }
    }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
                viewModel.setCustomSafFolder(treeUri.toString())
            } catch (_: Exception) {
                viewModel.notifyMessage(context.getString(R.string.msg_storage_saf_error))
            }
        }
    }

    var pendingOpenPopupAfterOverlay by remember { mutableStateOf(false) }
    var pendingOnboardingOverlayAfterRuntime by remember { mutableStateOf(false) }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        permissionRefreshTick += 1
        if (FloatingBubbleService.canDrawOverlays(context)) {
            if (pendingOpenPopupAfterOverlay) {
                pendingOpenPopupAfterOverlay = false
                FloatingBubbleService.showPreRecordPopup(context)
            } else if (!showPermissionsDialog) {
                viewModel.setFloatingBubbleEnabled(true)
            }
        } else {
            pendingOpenPopupAfterOverlay = false
            if (!showPermissionsDialog) {
                viewModel.setFloatingBubbleEnabled(false)
            }
            viewModel.notifyMessage(context.getString(R.string.msg_overlay_permission_needed))
        }
    }

    fun launchOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        try {
            overlayPermissionLauncher.launch(intent)
        } catch (_: Exception) {
            pendingOpenPopupAfterOverlay = false
        }
    }

    val onboardingPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionRefreshTick += 1
        val followWithOverlay = pendingOnboardingOverlayAfterRuntime
        pendingOnboardingOverlayAfterRuntime = false
        if (followWithOverlay && !FloatingBubbleService.canDrawOverlays(context)) {
            launchOverlayPermissionSettings()
        }
    }

    fun openFloatingPopup1() {
        if (FloatingBubbleService.canDrawOverlays(context)) {
            FloatingBubbleService.showPreRecordPopup(context)
        } else {
            pendingOpenPopupAfterOverlay = true
            viewModel.notifyMessage(context.getString(R.string.msg_overlay_permission_needed))
            launchOverlayPermissionSettings()
        }
    }

    fun toggleFloatingBubble(enabled: Boolean) {
        if (!enabled) {
            viewModel.setFloatingBubbleEnabled(false)
            return
        }
        if (FloatingBubbleService.canDrawOverlays(context)) {
            viewModel.setFloatingBubbleEnabled(true)
        } else {
            pendingOpenPopupAfterOverlay = false
            viewModel.notifyMessage(context.getString(R.string.msg_overlay_permission_needed))
            launchOverlayPermissionSettings()
        }
    }

    LaunchedEffect(quickRecordTrigger) {
        if (quickRecordTrigger > 0 && sessionState.phase == RecordingPhase.IDLE && pendingDraft == null) {
            currentTab = AppTab.STUDIO
            requestStartRecording()
        }
    }

    fun requestAddQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val statusBarManager = context.getSystemService(StatusBarManager::class.java)
            if (statusBarManager != null) {
                val component = ComponentName(context, RecordTileService::class.java)
                statusBarManager.requestAddTileService(
                    component,
                    context.getString(R.string.qs_tile_label),
                    Icon.createWithResource(context, R.drawable.ic_notif_record),
                    ContextCompat.getMainExecutor(context)
                ) { resultCode ->
                    when (resultCode) {
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> {
                            viewModel.notifyMessage(context.getString(R.string.msg_qs_tile_added))
                        }
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> {
                            viewModel.notifyMessage(context.getString(R.string.msg_qs_tile_exists))
                        }
                        else -> Unit
                    }
                }
                return
            }
        }
        showQsHelpDialog = true
    }

    fun shareRecording(item: RecordingEntity) {
        val uri = viewModel.getShareUri(item)
        if (uri == null) {
            viewModel.notifyMessage(context.getString(R.string.msg_file_missing))
            return
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, item.displayName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.action_share)))
        } catch (_: Exception) {
            viewModel.notifyMessage(context.getString(R.string.msg_share_error))
        }
    }

    // Priority Overlay 1: Edit / Trim Editor
    val activeDraft = pendingDraft
    if (activeDraft != null) {
        PreSaveEditScreen(
            draft = activeDraft,
            initialCopyToGallery = settings.autoExportToGallery,
            isSaving = isSavingDraft,
            onSave = { desiredName, startMs, endMs, removeAudio, copyToGallery ->
                viewModel.saveEditedDraft(
                    draft = activeDraft,
                    desiredName = desiredName,
                    trimStartMs = startMs,
                    trimEndMs = endMs,
                    removeAudio = removeAudio,
                    copyToGallery = copyToGallery
                )
            },
            onDiscard = { viewModel.discardDraft(activeDraft) }
        )
        return
    }

    // Priority Overlay 2: Fullscreen Video Player
    if (playingRecording != null) {
        VideoPlayerScreen(
            recording = playingRecording,
            onBack = { playingRecordingId = null },
            onEdit = { item ->
                playingRecordingId = null
                viewModel.openEditorForRecording(item)
            },
            onShare = ::shareRecording,
            onExport = { viewModel.exportToGallery(it) },
            onRename = { item, newName -> viewModel.renameRecording(item, newName) },
            onDelete = { item ->
                viewModel.deleteRecording(item)
                playingRecordingId = null
            }
        )
        return
    }

    BackHandler(enabled = currentTab != AppTab.STUDIO) {
        currentTab = AppTab.STUDIO
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = Color(0xFF0D1116),
                        tonalElevation = 0.dp
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = if (tab == AppTab.STUDIO) SignalCrimson else ElectricCyan,
                                    selectedTextColor = if (tab == AppTab.STUDIO) SignalCrimson else ElectricCyan,
                                    indicatorColor = if (tab == AppTab.STUDIO) {
                                        SignalCrimson.copy(alpha = 0.16f)
                                    } else {
                                        ElectricCyan.copy(alpha = 0.16f)
                                    },
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (useRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = Color(0xFF0D1116),
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = if (tab == AppTab.STUDIO) SignalCrimson else ElectricCyan,
                                    selectedTextColor = if (tab == AppTab.STUDIO) SignalCrimson else ElectricCyan,
                                    indicatorColor = if (tab == AppTab.STUDIO) {
                                        SignalCrimson.copy(alpha = 0.16f)
                                    } else {
                                        ElectricCyan.copy(alpha = 0.16f)
                                    }
                                ),
                                modifier = Modifier.testTag("rail_${tab.route}")
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        TabContent(
                            currentTab = currentTab,
                            settings = settings,
                            sessionState = sessionState,
                            allRecordings = allRecordings,
                            filteredRecordings = filteredRecordings,
                            searchQuery = searchQuery,
                            selectedFilter = selectedFilter,
                            selectedSort = selectedSort,
                            storageInfo = storageInfo,
                            availableVolumes = availableVolumes,
                            viewModel = viewModel,
                            onStartRecord = ::requestStartRecording,
                            onOpenFloatingPopup = ::openFloatingPopup1,
                            onToggleFloatingBubble = ::toggleFloatingBubble,
                            onRequestAddQsTile = ::requestAddQuickSettingsTile,
                            onPickCustomSafFolder = { safFolderLauncher.launch(null) },
                            onShareRecording = ::shareRecording,
                            onPlayRecording = { playingRecordingId = it.id },
                            onEditRecording = viewModel::openEditorForRecording,
                            onSwitchTab = { currentTab = it },
                            studioEntranceReady = studioEntranceReady,
                            contentPadding = PaddingValues(0.dp)
                        )
                    }
                }
            } else {
                TabContent(
                    currentTab = currentTab,
                    settings = settings,
                    sessionState = sessionState,
                    allRecordings = allRecordings,
                    filteredRecordings = filteredRecordings,
                    searchQuery = searchQuery,
                    selectedFilter = selectedFilter,
                    selectedSort = selectedSort,
                    storageInfo = storageInfo,
                    availableVolumes = availableVolumes,
                    viewModel = viewModel,
                    onStartRecord = ::requestStartRecording,
                    onOpenFloatingPopup = ::openFloatingPopup1,
                    onToggleFloatingBubble = ::toggleFloatingBubble,
                    onRequestAddQsTile = ::requestAddQuickSettingsTile,
                    onPickCustomSafFolder = { safFolderLauncher.launch(null) },
                    onShareRecording = ::shareRecording,
                    onPlayRecording = { playingRecordingId = it.id },
                    onEditRecording = viewModel::openEditorForRecording,
                    onSwitchTab = { currentTab = it },
                    studioEntranceReady = studioEntranceReady,
                    contentPadding = innerPadding
                )
            }
        }
    }

    // Inline Glassmorphism Popup 2 when recording finishes while app is in foreground
    val savedPopup = lastSavedRecording
    if (savedPopup != null && activeDraft == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 30.dp),
            contentAlignment = Alignment.Center
        ) {
            PostRecordGlassPopup(
                recording = savedPopup,
                visible = true,
                useTranslucentGlass = true,
                osBlurActive = osBlurActive,
                onPlay = {
                    viewModel.clearLastSavedRecording()
                    playingRecordingId = savedPopup.id
                },
                onEdit = {
                    viewModel.clearLastSavedRecording()
                    viewModel.openEditorForRecording(savedPopup)
                },
                onShare = {
                    // Keep Popup 2 open until user taps X
                    shareRecording(savedPopup)
                },
                onOpenGallery = {
                    viewModel.clearLastSavedRecording()
                    currentTab = AppTab.RECORDINGS
                },
                onDismiss = viewModel::clearLastSavedRecording
            )
        }
    }

    // First-launch all-permissions modal shown right after splash finishes
    if (showPermissionsDialog && !showSplash) {
        PermissionsOnboardingDialog(
            status = permissionsStatus,
            osBlurActive = osBlurActive,
            onGrantAll = {
                val missingRuntime = permissionsStatus.missingRuntimePermissions
                if (missingRuntime.isNotEmpty()) {
                    pendingOnboardingOverlayAfterRuntime = !permissionsStatus.overlayGranted
                    onboardingPermissionsLauncher.launch(missingRuntime.toTypedArray())
                } else if (!permissionsStatus.overlayGranted) {
                    launchOverlayPermissionSettings()
                } else {
                    prefs.edit().putBoolean("permissions_prompted_v1", true).apply()
                    showPermissionsDialog = false
                }
            },
            onGrantMic = {
                pendingOnboardingOverlayAfterRuntime = false
                onboardingPermissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            },
            onGrantCamera = {
                pendingOnboardingOverlayAfterRuntime = false
                onboardingPermissionsLauncher.launch(arrayOf(Manifest.permission.CAMERA))
            },
            onGrantNotifications = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pendingOnboardingOverlayAfterRuntime = false
                    onboardingPermissionsLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                }
            },
            onGrantOverlay = {
                launchOverlayPermissionSettings()
            },
            onSkip = {
                prefs.edit().putBoolean("permissions_prompted_v1", true).apply()
                showPermissionsDialog = false
            }
        )
    }

    // Non-blocking futuristic startup splash animation (auto-skipped for shortcuts/deep-links; tap to skip)
    if (showSplash) {
        FuturisticSplashScreen(
            onFinished = {
                showSplash = false
                studioEntranceReady = true
            }
        )
    }

    if (showQsHelpDialog) {
        AlertDialog(
            onDismissRequest = { showQsHelpDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text(stringResource(R.string.settings_quick_panel_title)) },
            text = { Text(stringResource(R.string.msg_qs_tile_manual)) },
            confirmButton = {
                TextButton(onClick = { showQsHelpDialog = false }) {
                    Text(stringResource(R.string.action_close), color = ElectricCyan)
                }
            }
        )
    }
}

@Composable
private fun TabContent(
    currentTab: AppTab,
    settings: com.example.data.model.RecorderSettings,
    sessionState: com.example.recorder.RecordingSessionState,
    allRecordings: List<RecordingEntity>,
    filteredRecordings: List<RecordingEntity>,
    searchQuery: String,
    selectedFilter: com.example.ui.RecordingFilter,
    selectedSort: com.example.ui.RecordingSort,
    storageInfo: com.example.data.local.StorageInfo,
    availableVolumes: List<com.example.data.local.DetectedStorageVolume>,
    viewModel: MainViewModel,
    onStartRecord: () -> Unit,
    onOpenFloatingPopup: () -> Unit,
    onToggleFloatingBubble: (Boolean) -> Unit,
    onRequestAddQsTile: () -> Unit,
    onPickCustomSafFolder: () -> Unit,
    onShareRecording: (RecordingEntity) -> Unit,
    onPlayRecording: (RecordingEntity) -> Unit,
    onEditRecording: (RecordingEntity) -> Unit,
    onSwitchTab: (AppTab) -> Unit,
    studioEntranceReady: Boolean,
    contentPadding: PaddingValues
) {
    when (currentTab) {
        AppTab.STUDIO -> StudioScreen(
            settings = settings,
            sessionState = sessionState,
            latestRecording = allRecordings.firstOrNull(),
            totalRecordingsCount = allRecordings.size,
            storageInfo = storageInfo,
            entranceReady = studioEntranceReady,
            onStartRecord = onStartRecord,
            onPauseResume = viewModel::togglePauseResume,
            onStopRecord = viewModel::stopRecording,
            onCancelCountdown = viewModel::cancelCountdown,
            onSelectMode = viewModel::setRecordingMode,
            onSelectOrientation = viewModel::setOrientation,
            onToggleMic = viewModel::toggleMicQuick,
            onSelectAudio = viewModel::setAudioSource,
            onSelectResolution = viewModel::setResolution,
            onSelectFps = viewModel::setFps,
            onSelectCountdown = viewModel::setCountdownSeconds,
            onOpenFloatingPopup = onOpenFloatingPopup,
            onRequestAddQsTile = onRequestAddQsTile,
            onOpenRecording = onPlayRecording,
            onNavigateToRecordings = { onSwitchTab(AppTab.RECORDINGS) },
            contentPadding = contentPadding
        )
        AppTab.RECORDINGS -> RecordingsScreen(
            recordings = filteredRecordings,
            totalCount = allRecordings.size,
            searchQuery = searchQuery,
            selectedFilter = selectedFilter,
            selectedSort = selectedSort,
            onSearchQueryChange = viewModel::onSearchQueryChange,
            onFilterChange = viewModel::onFilterChange,
            onSortChange = viewModel::onSortChange,
            onPlayRecording = onPlayRecording,
            onEditRecording = onEditRecording,
            onShareRecording = onShareRecording,
            onExportRecording = viewModel::exportToGallery,
            onRenameRecording = viewModel::renameRecording,
            onDeleteRecording = viewModel::deleteRecording,
            onNavigateToStudio = { onSwitchTab(AppTab.STUDIO) },
            contentPadding = contentPadding
        )
        AppTab.SETTINGS -> SettingsScreen(
            settings = settings,
            storageInfo = storageInfo,
            availableVolumes = availableVolumes,
            totalRecordingsCount = allRecordings.size,
            onSelectResolution = viewModel::setResolution,
            onSelectFps = viewModel::setFps,
            onSelectBitrate = viewModel::setBitrate,
            onSelectOrientation = viewModel::setOrientation,
            onSelectAudio = viewModel::setAudioSource,
            onSelectCountdown = viewModel::setCountdownSeconds,
            onToggleAutoExport = viewModel::setAutoExportToGallery,
            onToggleEditBeforeSave = viewModel::setEditBeforeSave,
            onToggleFloatingBubble = onToggleFloatingBubble,
            onSelectFloatingBubbleAlpha = viewModel::setFloatingBubbleAlpha,
            onRequestAddQsTile = onRequestAddQsTile,
            onSelectStorageVolume = viewModel::selectStorageVolume,
            onPickCustomSafFolder = onPickCustomSafFolder,
            onRefreshStorageVolumes = viewModel::refreshStorage,
            onClearAllRecordings = viewModel::deleteAllRecordings,
            contentPadding = contentPadding
        )
    }
}
