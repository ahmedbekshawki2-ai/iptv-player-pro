package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AppLanguage
import com.example.data.local.AppSettings
import com.example.data.local.AppThemeMode
import com.example.data.local.AspectRatioMode
import com.example.data.local.BufferProfile
import com.example.data.local.VideoQualityPref
import com.example.ui.i18n.LocalAppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRefreshAllPlaylists: () -> Unit,
    onSyncEpgNow: () -> Unit,
    onImportXmltvFile: (Uri) -> Unit,
    onClearCache: () -> Unit,
    onExportBackupJson: suspend () -> String,
    onImportBackupJson: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var customEpgInput by remember(settings.customEpgUrl) { mutableStateOf(settings.customEpgUrl) }

    val xmltvPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportXmltvFile(uri)
    }

    val backupExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = onExportBackupJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        }
                    }
                }.onSuccess {
                    onNotify(strings.backupSaved)
                }.onFailure {
                    onNotify(it.message ?: "Backup failed")
                }
            }
        }
    }

    val backupImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: error("Empty file")
                    }
                }.onSuccess { json ->
                    onImportBackupJson(json)
                }.onFailure {
                    onNotify(it.message ?: "Restore failed")
                }
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = strings.settings,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            // Language & Theme
            SettingsSectionCard(title = strings.languageTitle, icon = Icons.Filled.Language) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = settings.language == AppLanguage.ARABIC.code,
                        onClick = { onUpdateSettings { it.copy(language = AppLanguage.ARABIC.code) } },
                        label = { Text(strings.arabic) },
                        modifier = Modifier.testTag("lang_ar_chip")
                    )
                    FilterChip(
                        selected = settings.language == AppLanguage.ENGLISH.code,
                        onClick = { onUpdateSettings { it.copy(language = AppLanguage.ENGLISH.code) } },
                        label = { Text(strings.english) },
                        modifier = Modifier.testTag("lang_en_chip")
                    )
                }
            }

            SettingsSectionCard(title = strings.themeTitle, icon = Icons.Filled.Palette) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.themeMode == AppThemeMode.DARK.id,
                        onClick = { onUpdateSettings { it.copy(themeMode = AppThemeMode.DARK.id) } },
                        label = { Text(strings.darkTheme) }
                    )
                    FilterChip(
                        selected = settings.themeMode == AppThemeMode.AMOLED.id,
                        onClick = { onUpdateSettings { it.copy(themeMode = AppThemeMode.AMOLED.id) } },
                        label = { Text(strings.amoledTheme) }
                    )
                    FilterChip(
                        selected = settings.themeMode == AppThemeMode.LIGHT.id,
                        onClick = { onUpdateSettings { it.copy(themeMode = AppThemeMode.LIGHT.id) } },
                        label = { Text(strings.lightTheme) }
                    )
                }
            }

            // Video Player Settings
            SettingsSectionCard(title = strings.playbackSettings, icon = Icons.Filled.PlayCircle) {
                Text(strings.defaultQuality, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoQualityPref.entries.forEach { q ->
                        FilterChip(
                            selected = settings.defaultQuality == q.id,
                            onClick = { onUpdateSettings { it.copy(defaultQuality = q.id) } },
                            label = { Text(if (q == VideoQualityPref.AUTO) strings.autoQuality else q.id) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(strings.aspectRatio, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AspectRatioMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.defaultAspectRatio == mode.id,
                            onClick = { onUpdateSettings { it.copy(defaultAspectRatio = mode.id) } },
                            label = { Text(mode.id.uppercase()) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(strings.bufferProfile, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        BufferProfile.LOW_LATENCY to strings.bufferLowLatency,
                        BufferProfile.BALANCED to strings.bufferBalanced,
                        BufferProfile.HIGH_STABILITY to strings.bufferHighStability
                    ).forEach { (profile, label) ->
                        FilterChip(
                            selected = settings.bufferProfile == profile.id,
                            onClick = { onUpdateSettings { it.copy(bufferProfile = profile.id) } },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                SettingsToggleRow(
                    title = strings.autoReconnectTitle,
                    subtitle = strings.autoReconnectDesc,
                    checked = settings.autoReconnect,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(autoReconnect = v) } }
                )
                SettingsToggleRow(
                    title = strings.backgroundPlaybackTitle,
                    subtitle = strings.backgroundPlaybackDesc,
                    checked = settings.backgroundPlayback,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(backgroundPlayback = v) } }
                )
                SettingsToggleRow(
                    title = strings.hardwareDecodingTitle,
                    subtitle = strings.hardwareDecodingDesc,
                    checked = settings.hardwareDecoding,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(hardwareDecoding = v) } }
                )
            }

            // EPG Settings
            SettingsSectionCard(title = strings.epgSettings, icon = Icons.Filled.Schedule) {
                OutlinedTextField(
                    value = customEpgInput,
                    onValueChange = { customEpgInput = it },
                    label = { Text(strings.customEpgUrlLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${strings.epgTimeOffset}: ${settings.epgTimeOffsetMinutes}m",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row {
                        IconButton(
                            onClick = {
                                onUpdateSettings { it.copy(epgTimeOffsetMinutes = (it.epgTimeOffsetMinutes - 30).coerceAtLeast(-720)) }
                            }
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "-30m")
                        }
                        IconButton(
                            onClick = {
                                onUpdateSettings { it.copy(epgTimeOffsetMinutes = (it.epgTimeOffsetMinutes + 30).coerceAtMost(720)) }
                            }
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "+30m")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            onUpdateSettings { it.copy(customEpgUrl = customEpgInput.trim()) }
                            onSyncEpgNow()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.syncEpgNow, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { xmltvPicker.launch(arrayOf("*/*")) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.importXmltvFile, maxLines = 1)
                    }
                }
            }

            // Data, Cache & Backup
            SettingsSectionCard(title = strings.dataAndMaintenance, icon = Icons.Filled.Backup) {
                OutlinedButton(
                    onClick = onRefreshAllPlaylists,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.refreshAllPlaylists)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onClearCache,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("clear_cache_button")
                ) {
                    Icon(Icons.Filled.CleaningServices, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.clearCache)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.clearCacheDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { backupExporter.launch("iptv_player_pro_backup.json") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("backup_export_button")
                    ) {
                        Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.backupSettings, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { backupImporter.launch(arrayOf("application/json", "*/*")) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("backup_restore_button")
                    ) {
                        Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.restoreSettings, maxLines = 1)
                    }
                }
            }

            // Security & Privacy Info Card
            SettingsSectionCard(title = strings.securityPrivacyTitle, icon = Icons.Filled.Security) {
                Text(
                    text = strings.securityPrivacyDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
