package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SubscriptionEntity
import com.example.data.local.SubscriptionType
import com.example.data.repository.DecryptedSubscriptionForm
import com.example.ui.components.HeroWelcomeEmptyState
import com.example.ui.components.formatShortDate
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ElectricSapphire
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.RoyalViolet

@Composable
fun SubscriptionsScreen(
    subscriptions: List<SubscriptionEntity>,
    activeFilterId: Long,
    isBusy: Boolean,
    onAddSubscription: () -> Unit,
    onEditSubscription: (Long) -> Unit,
    onRefreshSubscription: (Long) -> Unit,
    onToggleActive: (Long, Boolean) -> Unit,
    onDeleteSubscription: (Long) -> Unit,
    onSelectFilter: (Long) -> Unit
) {
    val strings = LocalAppStrings.current
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.subscriptions,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                }
            }

            if (subscriptions.isEmpty()) {
                HeroWelcomeEmptyState(
                    title = strings.noSubscriptionsTitle,
                    subtitle = strings.noSubscriptionsSubtitle,
                    actionLabel = strings.addFirstSubscription,
                    onActionClick = onAddSubscription,
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("subscriptions_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(subscriptions, key = { it.id }) { sub ->
                        SubscriptionCard(
                            sub = sub,
                            isSelectedFilter = activeFilterId == sub.id,
                            onSelect = { onSelectFilter(if (activeFilterId == sub.id) -1L else sub.id) },
                            onToggleActive = { onToggleActive(sub.id, it) },
                            onRefresh = { onRefreshSubscription(sub.id) },
                            onEdit = { onEditSubscription(sub.id) },
                            onDelete = { pendingDeleteId = sub.id }
                        )
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = onAddSubscription,
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(strings.addSubscription) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_subscription_fab")
        )
    }

    pendingDeleteId?.let { idToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text(strings.confirmDeleteTitle) },
            text = { Text(strings.confirmDeleteMessage) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSubscription(idToDelete)
                        pendingDeleteId = null
                    }
                ) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun SubscriptionCard(
    sub: SubscriptionEntity,
    isSelectedFilter: Boolean,
    onSelect: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    val typeLabel = when (runCatching { SubscriptionType.valueOf(sub.type) }.getOrDefault(SubscriptionType.M3U_URL)) {
        SubscriptionType.M3U_URL -> strings.m3uUrlTab
        SubscriptionType.M3U_FILE -> strings.m3uFileTab
        SubscriptionType.XTREAM -> strings.xtreamTab
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subscription_card_${sub.id}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (isSelectedFilter) 1.8.dp else 1.dp,
            color = if (isSelectedFilter) ElectricSapphire else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = sub.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RoyalViolet.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = typeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${sub.channelCount} ${strings.channelsCount} • ${sub.movieCount} ${strings.moviesCount} • ${sub.seriesCount} ${strings.seriesCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = sub.isActive,
                    onCheckedChange = onToggleActive
                )
            }

            if (sub.expirationDateMillis != null || sub.maxConnections != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    sub.expirationDateMillis?.let { exp ->
                        Text(
                            text = "${strings.expiresOn}: ${formatShortDate(exp)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldOnline
                        )
                    }
                    if (sub.activeConnections != null && sub.maxConnections != null) {
                        Text(
                            text = "${strings.connections}: ${sub.activeConnections}/${sub.maxConnections}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = isSelectedFilter,
                    onClick = onSelect,
                    label = { Text(if (isSelectedFilter) strings.active else strings.switchSubscription) },
                    leadingIcon = if (isSelectedFilter) {
                        { Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null
                )

                Row {
                    if (sub.type != SubscriptionType.M3U_FILE.name) {
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Filled.Refresh, contentDescription = strings.refresh, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = strings.edit)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionEditorScreen(
    initialForm: DecryptedSubscriptionForm,
    isBusy: Boolean,
    onSaveM3uUrl: (Long, String, String, String) -> Unit,
    onImportM3uFile: (String, Uri, String) -> Unit,
    onSaveXtream: (Long, String, String, String, String, String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    BackHandler(onBack = onBack)

    val isEdit = initialForm.id > 0L
    var selectedType by remember { mutableStateOf(initialForm.type) }
    var name by remember { mutableStateOf(initialForm.name) }
    var m3uUrl by remember { mutableStateOf(initialForm.m3uUrl) }
    var serverUrl by remember { mutableStateOf(initialForm.serverUrl) }
    var username by remember { mutableStateOf(initialForm.username) }
    var password by remember { mutableStateOf(initialForm.password) }
    var passwordVisible by remember { mutableStateOf(false) }
    var epgUrl by remember { mutableStateOf(initialForm.epgUrl) }
    var pickedFileUri by remember { mutableStateOf<Uri?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedFileUri = uri
            if (name.isBlank()) {
                name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "M3U Playlist"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isEdit) strings.editSubscription else strings.addSubscription) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.cancel)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!isEdit) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedType == SubscriptionType.M3U_URL,
                            onClick = { selectedType = SubscriptionType.M3U_URL },
                            label = { Text(strings.m3uUrlTab) },
                            leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("tab_m3u_url")
                        )
                        FilterChip(
                            selected = selectedType == SubscriptionType.M3U_FILE,
                            onClick = { selectedType = SubscriptionType.M3U_FILE },
                            label = { Text(strings.m3uFileTab) },
                            leadingIcon = { Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("tab_m3u_file")
                        )
                        FilterChip(
                            selected = selectedType == SubscriptionType.XTREAM,
                            onClick = { selectedType = SubscriptionType.XTREAM },
                            label = { Text(strings.xtreamTab) },
                            leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("tab_xtream")
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.subscriptionName) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sub_name_input")
                )

                when (selectedType) {
                    SubscriptionType.M3U_URL -> {
                        OutlinedTextField(
                            value = m3uUrl,
                            onValueChange = { m3uUrl = it },
                            label = { Text(strings.m3uUrlLabel) },
                            placeholder = { Text("https://example.com/playlist.m3u8") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sub_m3u_url_input")
                        )
                    }

                    SubscriptionType.M3U_FILE -> {
                        OutlinedButton(
                            onClick = {
                                filePickerLauncher.launch(arrayOf("*/*"))
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("sub_pick_m3u_file_button")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (pickedFileUri != null) strings.selectedFile else strings.selectM3uFile
                            )
                        }
                    }

                    SubscriptionType.XTREAM -> {
                        OutlinedTextField(
                            value = serverUrl,
                            onValueChange = { serverUrl = it },
                            label = { Text(strings.serverUrlLabel) },
                            placeholder = { Text("http://panel.provider.com:8080") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sub_xtream_server_input")
                        )
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text(strings.usernameLabel) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sub_xtream_username_input")
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(strings.passwordLabel) },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = strings.passwordLabel
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sub_xtream_password_input")
                        )
                    }
                }

                OutlinedTextField(
                    value = epgUrl,
                    onValueChange = { epgUrl = it },
                    label = { Text(strings.optionalEpgUrl) },
                    placeholder = { Text("https://example.com/epg.xml.gz") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sub_epg_url_input")
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = strings.securityPrivacyDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = {
                        when (selectedType) {
                            SubscriptionType.M3U_URL -> onSaveM3uUrl(initialForm.id, name, m3uUrl, epgUrl)
                            SubscriptionType.M3U_FILE -> pickedFileUri?.let { uri ->
                                onImportM3uFile(name, uri, epgUrl)
                            }
                            SubscriptionType.XTREAM -> onSaveXtream(initialForm.id, name, serverUrl, username, password, epgUrl)
                        }
                    },
                    enabled = !isBusy && name.isNotBlank() && when (selectedType) {
                        SubscriptionType.M3U_URL -> m3uUrl.isNotBlank()
                        SubscriptionType.M3U_FILE -> pickedFileUri != null
                        SubscriptionType.XTREAM -> serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("sub_save_sync_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(strings.syncInProgress)
                    } else {
                        Text(strings.saveAndSync, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}
