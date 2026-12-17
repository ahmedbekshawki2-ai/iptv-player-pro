package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.data.local.ChannelEntity
import com.example.data.local.ChannelSortMode
import com.example.data.local.ChannelViewMode
import com.example.data.local.EpgProgramEntity
import com.example.data.local.SubscriptionEntity
import com.example.ui.LiveFilterState
import com.example.ui.components.ChannelLogoBox
import com.example.ui.components.FilterChipRow
import com.example.ui.components.HeroWelcomeEmptyState
import com.example.ui.components.SearchFieldBar
import com.example.ui.components.formatClockTime
import com.example.ui.components.tvFocusableBorder
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ElectricSapphire
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.RoyalViolet

@Composable
fun LiveTvScreen(
    channels: List<ChannelEntity>,
    allVisibleChannels: List<ChannelEntity>,
    subscriptions: List<SubscriptionEntity>,
    epgMap: Map<String, List<EpgProgramEntity>>,
    filterState: LiveFilterState,
    settings: AppSettings,
    onQueryChange: (String) -> Unit,
    onCountryChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onSelectSubscription: (Long) -> Unit,
    onToggleViewMode: () -> Unit,
    onSelectSortMode: (ChannelSortMode) -> Unit,
    onPlayChannel: (ChannelEntity) -> Unit,
    onResumeLastChannel: () -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    onHideChannel: (ChannelEntity) -> Unit,
    onMoveChannel: (ChannelEntity, Boolean) -> Unit,
    onOpenEpg: (ChannelEntity) -> Unit,
    onOpenHiddenChannels: () -> Unit,
    onAddSubscription: () -> Unit
) {
    val strings = LocalAppStrings.current
    val countries = remember(allVisibleChannels) {
        allVisibleChannels.map { it.country }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val categories = remember(allVisibleChannels, filterState.selectedCountry) {
        allVisibleChannels
            .filter { filterState.selectedCountry.isEmpty() || it.country == filterState.selectedCountry }
            .map { it.category }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }
    val lastChannel = remember(allVisibleChannels, settings.lastPlayedChannelId) {
        allVisibleChannels.firstOrNull { it.id == settings.lastPlayedChannelId }
    }
    val viewMode = ChannelViewMode.fromId(settings.channelViewMode)
    val sortMode = ChannelSortMode.fromId(settings.channelSortMode)

    var showSortMenu by remember { mutableStateOf(false) }
    var showSubMenu by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.liveTv,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                if (subscriptions.isNotEmpty()) {
                    val activeSubName = subscriptions.firstOrNull { it.id == settings.activeSubscriptionId }?.name
                        ?: strings.allSubscriptions
                    Box {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showSubMenu = true }
                                .padding(vertical = 2.dp)
                                .testTag("live_subscription_switcher")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Subscriptions,
                                contentDescription = strings.switchSubscription,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$activeSubName (${channels.size})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        DropdownMenu(
                            expanded = showSubMenu,
                            onDismissRequest = { showSubMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.allSubscriptions) },
                                onClick = {
                                    onSelectSubscription(-1L)
                                    showSubMenu = false
                                }
                            )
                            subscriptions.filter { it.isActive }.forEach { sub ->
                                DropdownMenuItem(
                                    text = { Text("${sub.name} (${sub.channelCount})") },
                                    onClick = {
                                        onSelectSubscription(sub.id)
                                        showSubMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            IconButton(
                onClick = onToggleViewMode,
                modifier = Modifier.testTag("live_view_mode_toggle")
            ) {
                Icon(
                    imageVector = if (viewMode == ChannelViewMode.LIST) Icons.Filled.GridView else Icons.AutoMirrored.Filled.ViewList,
                    contentDescription = if (viewMode == ChannelViewMode.LIST) strings.gridView else strings.listView
                )
            }

            Box {
                IconButton(
                    onClick = { showSortMenu = true },
                    modifier = Modifier.testTag("live_sort_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = strings.sort)
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false }
                ) {
                    val sortOptions = listOf(
                        ChannelSortMode.DEFAULT to strings.sortDefault,
                        ChannelSortMode.NAME_ASC to strings.sortNameAsc,
                        ChannelSortMode.NAME_DESC to strings.sortNameDesc,
                        ChannelSortMode.FAVORITES_FIRST to strings.sortFavoritesFirst,
                        ChannelSortMode.RECENT to strings.sortRecent
                    )
                    sortOptions.forEach { (mode, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    fontWeight = if (sortMode == mode) FontWeight.Bold else FontWeight.Normal,
                                    color = if (sortMode == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                onSelectSortMode(mode)
                                showSortMenu = false
                            }
                        )
                    }
                }
            }

            IconButton(
                onClick = onOpenHiddenChannels,
                modifier = Modifier.testTag("live_hidden_channels_button")
            ) {
                Icon(Icons.Filled.VisibilityOff, contentDescription = strings.hiddenChannels)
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
            return
        }

        SearchFieldBar(
            query = filterState.query,
            onQueryChange = onQueryChange,
            placeholder = strings.searchChannels,
            testTag = "live_search_input",
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        if (lastChannel != null && filterState.query.isBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onResumeLastChannel)
                    .tvFocusableBorder(RoundedCornerShape(14.dp))
                    .testTag("resume_last_channel_banner"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(
                    1.dp,
                    Brush.horizontalGradient(listOf(ElectricSapphire.copy(alpha = 0.6f), RoyalViolet.copy(alpha = 0.5f)))
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = strings.continueLastChannel,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.continueLastChannel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = lastChannel.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = LivePulseRed
                    ) {
                        Text(
                            text = strings.liveBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        if (countries.size > 1) {
            FilterChipRow(
                items = countries,
                selectedItem = filterState.selectedCountry,
                allLabel = strings.allCountries,
                onSelect = onCountryChange
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        if (categories.size > 1) {
            FilterChipRow(
                items = categories,
                selectedItem = filterState.selectedCategory,
                allLabel = strings.allCategories,
                onSelect = onCategoryChange
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        if (channels.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.noChannelsFound,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (viewMode == ChannelViewMode.LIST) {
            val now = System.currentTimeMillis()
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("live_channels_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(channels, key = { it.id }) { channel ->
                    val currentProgram = remember(epgMap, channel.epgChannelId) {
                        findCurrentProgram(epgMap, channel.epgChannelId, now)
                    }
                    ChannelListCard(
                        channel = channel,
                        currentProgram = currentProgram,
                        canReorder = sortMode == ChannelSortMode.DEFAULT && filterState.query.isBlank(),
                        onPlay = { onPlayChannel(channel) },
                        onToggleFavorite = { onToggleFavorite(channel) },
                        onHide = { onHideChannel(channel) },
                        onMoveUp = { onMoveChannel(channel, true) },
                        onMoveDown = { onMoveChannel(channel, false) },
                        onOpenEpg = { onOpenEpg(channel) }
                    )
                }
            }
        } else {
            val now = System.currentTimeMillis()
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 152.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("live_channels_grid"),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(channels, key = { it.id }) { channel ->
                    val currentProgram = remember(epgMap, channel.epgChannelId) {
                        findCurrentProgram(epgMap, channel.epgChannelId, now)
                    }
                    ChannelGridCard(
                        channel = channel,
                        currentProgram = currentProgram,
                        onPlay = { onPlayChannel(channel) },
                        onToggleFavorite = { onToggleFavorite(channel) },
                        onOpenEpg = { onOpenEpg(channel) }
                    )
                }
            }
        }
    }
}

private fun findCurrentProgram(
    epgMap: Map<String, List<EpgProgramEntity>>,
    epgChannelId: String,
    now: Long
): EpgProgramEntity? {
    if (epgChannelId.isBlank()) return null
    val list = epgMap[epgChannelId.lowercase()] ?: return null
    return list.firstOrNull { now in it.startTimeMillis..it.endTimeMillis }
        ?: list.firstOrNull { it.startTimeMillis > now }
}

@Composable
private fun ChannelListCard(
    channel: ChannelEntity,
    currentProgram: EpgProgramEntity?,
    canReorder: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onHide: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onOpenEpg: () -> Unit
) {
    val strings = LocalAppStrings.current
    var showMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onPlay)
            .tvFocusableBorder(RoundedCornerShape(16.dp))
            .testTag("channel_item_${channel.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChannelLogoBox(
                logoUrl = channel.logoUrl,
                contentDescription = channel.name,
                size = 52.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${channel.category} • ${channel.country}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (currentProgram != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    val now = System.currentTimeMillis()
                    val progress = ((now - currentProgram.startTimeMillis).toFloat() /
                        (currentProgram.endTimeMillis - currentProgram.startTimeMillis).coerceAtLeast(1L))
                        .coerceIn(0f, 1f)
                    Text(
                        text = "${formatClockTime(currentProgram.startTimeMillis)} ${currentProgram.title}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (channel.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = strings.favorites,
                    tint = if (channel.isFavorite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = strings.settings)
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(strings.epgGuide) },
                        leadingIcon = { Icon(Icons.Filled.Schedule, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            onOpenEpg()
                        }
                    )
                    if (canReorder) {
                        DropdownMenuItem(
                            text = { Text(strings.moveUp) },
                            leadingIcon = { Icon(Icons.Filled.ArrowUpward, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onMoveUp()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.moveDown) },
                            leadingIcon = { Icon(Icons.Filled.ArrowDownward, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onMoveDown()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(strings.hideChannel) },
                        leadingIcon = { Icon(Icons.Filled.VisibilityOff, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            onHide()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelGridCard(
    channel: ChannelEntity,
    currentProgram: EpgProgramEntity?,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenEpg: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onPlay)
            .tvFocusableBorder(RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onOpenEpg) {
                    Icon(
                        Icons.Filled.Schedule,
                        contentDescription = strings.epgGuide,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (channel.isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = strings.favorites,
                        modifier = Modifier.size(20.dp),
                        tint = if (channel.isFavorite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            ChannelLogoBox(
                logoUrl = channel.logoUrl,
                contentDescription = channel.name,
                size = 64.dp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = channel.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = currentProgram?.title ?: channel.country,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ChannelEpgDialog(
    channel: ChannelEntity,
    programs: List<EpgProgramEntity>,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val now = System.currentTimeMillis()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChannelLogoBox(logoUrl = channel.logoUrl, contentDescription = channel.name, size = 36.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(channel.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(strings.epgGuide, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        text = {
            if (programs.isEmpty()) {
                Text(
                    text = strings.noEpgData,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier.height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(programs, key = { it.id }) { prog ->
                        val isLiveNow = now in prog.startTimeMillis..prog.endTimeMillis
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isLiveNow) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${formatClockTime(prog.startTimeMillis)} - ${formatClockTime(prog.endTimeMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (isLiveNow) {
                                        Text(
                                            text = strings.nowPlaying,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LivePulseRed,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = prog.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (prog.description.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = prog.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenChannelsScreen(
    hiddenChannels: List<ChannelEntity>,
    onUnhide: (ChannelEntity) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.hiddenChannels) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        if (hiddenChannels.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.noHiddenChannels,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(hiddenChannels, key = { it.id }) { channel ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ChannelLogoBox(logoUrl = channel.logoUrl, contentDescription = channel.name, size = 44.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(channel.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(channel.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onUnhide(channel) }) {
                                Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.unhideChannel)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                }
            }
        }
    }
}
