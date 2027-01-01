package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.data.local.DetectedStorageVolume
import com.example.data.local.StorageInfo
import com.example.data.local.StorageKind
import com.example.data.model.AudioSourceOption
import com.example.data.model.CaptureOrientation
import com.example.data.model.RecorderSettings
import com.example.data.model.VideoBitrate
import com.example.data.model.VideoFps
import com.example.data.model.VideoResolution
import com.example.ui.theme.AmberPause
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SignalCrimson
import com.example.util.Formatters

private enum class SettingsPicker {
    NONE, RESOLUTION, FPS, BITRATE, ORIENTATION, AUDIO, COUNTDOWN, BUBBLE_OPACITY
}

@Composable
fun SettingsScreen(
    settings: RecorderSettings,
    storageInfo: StorageInfo,
    availableVolumes: List<DetectedStorageVolume>,
    totalRecordingsCount: Int,
    onSelectResolution: (VideoResolution) -> Unit,
    onSelectFps: (VideoFps) -> Unit,
    onSelectBitrate: (VideoBitrate) -> Unit,
    onSelectOrientation: (CaptureOrientation) -> Unit,
    onSelectAudio: (AudioSourceOption) -> Unit,
    onSelectCountdown: (Int) -> Unit,
    onToggleAutoExport: (Boolean) -> Unit,
    onToggleEditBeforeSave: (Boolean) -> Unit,
    onToggleFloatingBubble: (Boolean) -> Unit,
    onSelectFloatingBubbleAlpha: (Float) -> Unit,
    onRequestAddQsTile: () -> Unit,
    onSelectStorageVolume: (DetectedStorageVolume) -> Unit,
    onPickCustomSafFolder: () -> Unit,
    onRefreshStorageVolumes: () -> Unit,
    onClearAllRecordings: () -> Unit,
    contentPadding: PaddingValues
) {
    var activePicker by remember { mutableStateOf(SettingsPicker.NONE) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(contentPadding),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Video Quality Group
            SettingsGroup(title = stringResource(R.string.settings_section_video)) {
                SettingsValueRow(
                    icon = Icons.Filled.AspectRatio,
                    iconTint = SignalCrimson,
                    title = stringResource(R.string.label_resolution),
                    value = settings.resolution.label,
                    testTag = "setting_resolution",
                    onClick = { activePicker = SettingsPicker.RESOLUTION }
                )
                SettingsDivider()
                SettingsValueRow(
                    icon = Icons.Filled.Speed,
                    iconTint = ElectricCyan,
                    title = stringResource(R.string.label_fps),
                    value = settings.fps.label,
                    testTag = "setting_fps",
                    onClick = { activePicker = SettingsPicker.FPS }
                )
                SettingsDivider()
                SettingsValueRow(
                    icon = Icons.Filled.HighQuality,
                    iconTint = ElectricCyan,
                    title = stringResource(R.string.label_bitrate),
                    value = settings.bitrate.label,
                    testTag = "setting_bitrate",
                    onClick = { activePicker = SettingsPicker.BITRATE }
                )
                SettingsDivider()
                SettingsValueRow(
                    icon = Icons.Filled.ScreenRotation,
                    iconTint = AmberPause,
                    title = stringResource(R.string.label_orientation),
                    value = settings.orientation.label,
                    testTag = "setting_orientation",
                    onClick = { activePicker = SettingsPicker.ORIENTATION }
                )
            }

            // Audio & Capture Group
            SettingsGroup(title = stringResource(R.string.settings_section_audio)) {
                SettingsValueRow(
                    icon = Icons.Filled.Mic,
                    iconTint = ElectricCyan,
                    title = stringResource(R.string.label_audio),
                    value = settings.audioSource.label,
                    subtitle = stringResource(R.string.audio_internal_note),
                    testTag = "setting_audio",
                    onClick = { activePicker = SettingsPicker.AUDIO }
                )
                SettingsDivider()
                SettingsValueRow(
                    icon = Icons.Filled.Timer,
                    iconTint = AmberPause,
                    title = stringResource(R.string.label_countdown),
                    value = if (settings.countdownSeconds == 0) "Mati" else "${settings.countdownSeconds} detik",
                    testTag = "setting_countdown",
                    onClick = { activePicker = SettingsPicker.COUNTDOWN }
                )
                SettingsDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleEditBeforeSave(!settings.editBeforeSave) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("setting_edit_before_save"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SettingsIconBox(icon = Icons.Filled.ContentCut, tint = SignalCrimson)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_edit_before_save),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_edit_before_save_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.editBeforeSave,
                        onCheckedChange = onToggleEditBeforeSave,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.background,
                            checkedTrackColor = ElectricCyan
                        )
                    )
                }
                SettingsDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleAutoExport(!settings.autoExportToGallery) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("setting_auto_gallery"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SettingsIconBox(icon = Icons.Filled.SaveAlt, tint = ElectricCyan)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_auto_gallery),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_auto_gallery_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.autoExportToGallery,
                        onCheckedChange = onToggleAutoExport,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.background,
                            checkedTrackColor = ElectricCyan
                        )
                    )
                }
            }

            // Quick Settings Panel Integration Group
            SettingsGroup(title = stringResource(R.string.settings_quick_panel_title)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SettingsIconBox(icon = Icons.Filled.DashboardCustomize, tint = ElectricCyan)
                        Text(
                            text = stringResource(R.string.settings_quick_panel_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = onRequestAddQsTile,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("setting_add_qs_tile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DashboardCustomize,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.action_add_qs_tile),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
                SettingsDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleFloatingBubble(!settings.floatingBubbleEnabled) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("setting_floating_bubble_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SettingsIconBox(icon = Icons.Filled.RadioButtonChecked, tint = SignalCrimson)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.floating_bubble_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.floating_bubble_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.floatingBubbleEnabled,
                        onCheckedChange = onToggleFloatingBubble,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.background,
                            checkedTrackColor = ElectricCyan
                        )
                    )
                }
                if (settings.floatingBubbleEnabled) {
                    SettingsDivider()
                    val opacityText = when {
                        settings.floatingBubbleAlpha <= 0.35f -> stringResource(R.string.floating_bubble_opacity_30)
                        settings.floatingBubbleAlpha >= 0.65f -> stringResource(R.string.floating_bubble_opacity_75)
                        else -> stringResource(R.string.floating_bubble_opacity_50)
                    }
                    SettingsValueRow(
                        icon = Icons.Filled.Opacity,
                        iconTint = AmberPause,
                        title = stringResource(R.string.floating_bubble_opacity_title),
                        value = opacityText,
                        testTag = "setting_floating_bubble_opacity",
                        onClick = { activePicker = SettingsPicker.BUBBLE_OPACITY }
                    )
                }
            }

            // Storage Location Selector Group
            SettingsGroup(title = stringResource(R.string.storage_location_title)) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.storage_location_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onRefreshStorageVolumes,
                            modifier = Modifier.testTag("storage_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.storage_refresh),
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(
                                text = stringResource(R.string.storage_refresh),
                                color = ElectricCyan,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    availableVolumes.forEach { volume ->
                        val isSelected = volume.id == settings.storageVolumeId
                        val icon = when (volume.kind) {
                            StorageKind.INTERNAL -> Icons.Filled.PhoneAndroid
                            StorageKind.SD_CARD -> Icons.Filled.SdStorage
                            StorageKind.EXTERNAL_USB -> Icons.Filled.Usb
                            StorageKind.CUSTOM_SAF -> Icons.Filled.FolderOpen
                        }
                        SettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (volume.directoryPath == null && volume.treeUri == null) {
                                        onPickCustomSafFolder()
                                    } else {
                                        onSelectStorageVolume(volume)
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("storage_volume_${volume.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            SettingsIconBox(
                                icon = icon,
                                tint = if (isSelected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = volume.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isSelected) ElectricCyan else MaterialTheme.colorScheme.onSurface
                                )
                                val spaceText = if (volume.totalBytes > 0L) {
                                    "Tersedia ${Formatters.formatFileSize(volume.freeBytes)} / ${Formatters.formatFileSize(volume.totalBytes)}"
                                } else {
                                    volume.subtitle
                                }
                                Text(
                                    text = spaceText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Dipilih",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    SettingsDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onPickCustomSafFolder)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("storage_pick_saf_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SettingsIconBox(icon = Icons.Filled.FolderOpen, tint = AmberPause)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.storage_pick_custom_folder),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.storage_pick_custom_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Storage Group
            SettingsGroup(title = stringResource(R.string.settings_section_storage)) {
                SettingsInfoRow(
                    icon = Icons.Filled.Storage,
                    iconTint = ElectricCyan,
                    title = stringResource(R.string.settings_storage_free),
                    value = Formatters.formatFileSize(storageInfo.freeBytes)
                )
                SettingsDivider()
                SettingsInfoRow(
                    icon = Icons.Filled.Storage,
                    iconTint = SignalCrimson,
                    title = stringResource(R.string.settings_storage_used),
                    value = "${Formatters.formatFileSize(storageInfo.usedByRecordingsBytes)} ($totalRecordingsCount video)"
                )
                if (totalRecordingsCount > 0) {
                    SettingsDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showClearAllDialog = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("setting_clear_all_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SettingsIconBox(icon = Icons.Filled.DeleteSweep, tint = SignalCrimson)
                        Text(
                            text = stringResource(R.string.settings_clear_all),
                            style = MaterialTheme.typography.titleMedium,
                            color = SignalCrimson,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // About Group
            SettingsGroup(title = stringResource(R.string.settings_section_about)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val logoPreview = if (LocalInspectionMode.current) {
                        painterResource(R.drawable.ic_kenzo_logo)
                    } else null
                    AsyncImage(
                        model = R.drawable.ic_kenzo_logo,
                        contentDescription = stringResource(R.string.app_name),
                        placeholder = logoPreview,
                        error = logoPreview,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${stringResource(R.string.app_name)} v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_app_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    when (activePicker) {
        SettingsPicker.RESOLUTION -> SingleChoiceDialog(
            title = stringResource(R.string.label_resolution),
            options = VideoResolution.entries,
            selected = settings.resolution,
            labelProvider = { it.label },
            onSelect = {
                onSelectResolution(it)
                activePicker = SettingsPicker.NONE
            },
            onDismiss = { activePicker = SettingsPicker.NONE }
        )
        SettingsPicker.FPS -> SingleChoiceDialog(
            title = stringResource(R.string.label_fps),
            options = VideoFps.entries,
            selected = settings.fps,
            labelProvider = { it.label },
            onSelect = {
                onSelectFps(it)
                activePicker = SettingsPicker.NONE
            },
            onDismiss = { activePicker = SettingsPicker.NONE }
        )
        SettingsPicker.BITRATE -> SingleChoiceDialog(
            title = stringResource(R.string.label_bitrate),
            options = VideoBitrate.entries,
            selected = settings.bitrate,
            labelProvider = { it.label },
            onSelect = {
                onSelectBitrate(it)
                activePicker = SettingsPicker.NONE
            },
            onDismiss = { activePicker = SettingsPicker.NONE }
        )
        SettingsPicker.ORIENTATION -> SingleChoiceDialog(
            title = stringResource(R.string.label_orientation),
            options = CaptureOrientation.entries,
            selected = settings.orientation,
            labelProvider = { it.label },
            onSelect = {
                onSelectOrientation(it)
                activePicker = SettingsPicker.NONE
            },
            onDismiss = { activePicker = SettingsPicker.NONE }
        )
        SettingsPicker.AUDIO -> SingleChoiceDialog(
            title = stringResource(R.string.label_audio),
            options = AudioSourceOption.entries,
            selected = settings.audioSource,
            labelProvider = { it.label },
            subtitle = stringResource(R.string.audio_internal_note),
            onSelect = {
                onSelectAudio(it)
                activePicker = SettingsPicker.NONE
            },
            onDismiss = { activePicker = SettingsPicker.NONE }
        )
        SettingsPicker.COUNTDOWN -> SingleChoiceDialog(
            title = stringResource(R.string.label_countdown),
            options = listOf(0, 3, 5, 10),
            selected = settings.countdownSeconds,
            labelProvider = { if (it == 0) "Tanpa hitung mundur" else "$it detik" },
            onSelect = {
                onSelectCountdown(it)
                activePicker = SettingsPicker.NONE
            },
            onDismiss = { activePicker = SettingsPicker.NONE }
        )
        SettingsPicker.BUBBLE_OPACITY -> {
            val opacityOptions = listOf(0.3f, 0.5f, 0.75f)
            val currentNearest = opacityOptions.minByOrNull { kotlin.math.abs(it - settings.floatingBubbleAlpha) } ?: 0.5f
            SingleChoiceDialog(
                title = stringResource(R.string.floating_bubble_opacity_title),
                options = opacityOptions,
                selected = currentNearest,
                labelProvider = { value ->
                    when {
                        value <= 0.35f -> "30% (Sangat Transparan)"
                        value >= 0.65f -> "75% (Cukup Jelas)"
                        else -> "50% (Semi-Transparan)"
                    }
                },
                onSelect = {
                    onSelectFloatingBubbleAlpha(it)
                    activePicker = SettingsPicker.NONE
                },
                onDismiss = { activePicker = SettingsPicker.NONE }
            )
        }
        SettingsPicker.NONE -> Unit
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text(stringResource(R.string.dialog_clear_all_title)) },
            text = { Text(stringResource(R.string.dialog_clear_all_desc, totalRecordingsCount)) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAllDialog = false
                        onClearAllRecordings()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalCrimson)
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = ElectricCyan,
            modifier = Modifier.padding(start = 4.dp)
        )
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
        ) {
            Column { content() }
        }
    }
}

@Composable
private fun SettingsValueRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    value: String,
    testTag: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsIconBox(icon = icon, tint = iconTint)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = ElectricCyan
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsInfoRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsIconBox(icon = icon, tint = iconTint)
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsIconBox(icon: ImageVector, tint: Color) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        thickness = 1.dp,
        modifier = Modifier.padding(start = 66.dp)
    )
}
