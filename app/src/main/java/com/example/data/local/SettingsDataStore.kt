package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "iptv_settings")

enum class AppLanguage(val code: String) {
    ARABIC("ar"),
    ENGLISH("en");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ARABIC
    }
}

enum class AppThemeMode(val id: String) {
    DARK("dark"),
    AMOLED("amoled"),
    LIGHT("light");

    companion object {
        fun fromId(id: String?): AppThemeMode =
            entries.firstOrNull { it.id == id } ?: DARK
    }
}

enum class VideoQualityPref(val id: String, val maxHeight: Int) {
    AUTO("auto", Int.MAX_VALUE),
    FHD_1080("1080p", 1080),
    HD_720("720p", 720),
    SD_480("480p", 480);

    companion object {
        fun fromId(id: String?): VideoQualityPref =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class AspectRatioMode(val id: String) {
    FIT("fit"),
    FILL("fill"),
    ZOOM("zoom"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3");

    companion object {
        fun fromId(id: String?): AspectRatioMode =
            entries.firstOrNull { it.id == id } ?: FIT
    }
}

enum class BufferProfile(val id: String, val minBufferMs: Int, val maxBufferMs: Int, val playbackStartMs: Int) {
    LOW_LATENCY("low_latency", 2_500, 15_000, 1_000),
    BALANCED("balanced", 8_000, 35_000, 2_000),
    HIGH_STABILITY("high_stability", 15_000, 60_000, 3_500);

    companion object {
        fun fromId(id: String?): BufferProfile =
            entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

enum class ChannelViewMode(val id: String) {
    LIST("list"),
    GRID("grid");

    companion object {
        fun fromId(id: String?): ChannelViewMode =
            entries.firstOrNull { it.id == id } ?: LIST
    }
}

enum class ChannelSortMode(val id: String) {
    DEFAULT("default"),
    NAME_ASC("name_asc"),
    NAME_DESC("name_desc"),
    FAVORITES_FIRST("favorites_first"),
    RECENT("recent");

    companion object {
        fun fromId(id: String?): ChannelSortMode =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

@JsonClass(generateAdapter = true)
data class AppSettings(
    val language: String = AppLanguage.ARABIC.code,
    val themeMode: String = AppThemeMode.DARK.id,
    val defaultQuality: String = VideoQualityPref.AUTO.id,
    val defaultAspectRatio: String = AspectRatioMode.FIT.id,
    val bufferProfile: String = BufferProfile.BALANCED.id,
    val autoReconnect: Boolean = true,
    val backgroundPlayback: Boolean = true,
    val hardwareDecoding: Boolean = true,
    val epgAutoRefreshHours: Int = 12,
    val epgTimeOffsetMinutes: Int = 0,
    val customEpgUrl: String = "",
    val channelViewMode: String = ChannelViewMode.LIST.id,
    val channelSortMode: String = ChannelSortMode.DEFAULT.id,
    val lastPlayedChannelId: Long = -1L,
    val activeSubscriptionId: Long = -1L
)

@JsonClass(generateAdapter = true)
data class SettingsBackupPayload(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val settings: AppSettings,
    val subscriptionSummaries: List<BackupSubscriptionEntry> = emptyList()
)

@JsonClass(generateAdapter = true)
data class BackupSubscriptionEntry(
    val name: String,
    val type: String,
    val epgUrl: String = "",
    val isActive: Boolean = true
)

class SettingsDataStore(private val context: Context) {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val backupAdapter = moshi.adapter(SettingsBackupPayload::class.java).indent("  ")

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            language = prefs[KEY_LANGUAGE] ?: AppLanguage.ARABIC.code,
            themeMode = prefs[KEY_THEME_MODE] ?: AppThemeMode.DARK.id,
            defaultQuality = prefs[KEY_QUALITY] ?: VideoQualityPref.AUTO.id,
            defaultAspectRatio = prefs[KEY_ASPECT_RATIO] ?: AspectRatioMode.FIT.id,
            bufferProfile = prefs[KEY_BUFFER_PROFILE] ?: BufferProfile.BALANCED.id,
            autoReconnect = prefs[KEY_AUTO_RECONNECT] ?: true,
            backgroundPlayback = prefs[KEY_BG_PLAYBACK] ?: true,
            hardwareDecoding = prefs[KEY_HW_DECODING] ?: true,
            epgAutoRefreshHours = prefs[KEY_EPG_REFRESH_HOURS] ?: 12,
            epgTimeOffsetMinutes = prefs[KEY_EPG_OFFSET_MINUTES] ?: 0,
            customEpgUrl = prefs[KEY_CUSTOM_EPG_URL] ?: "",
            channelViewMode = prefs[KEY_CHANNEL_VIEW_MODE] ?: ChannelViewMode.LIST.id,
            channelSortMode = prefs[KEY_CHANNEL_SORT_MODE] ?: ChannelSortMode.DEFAULT.id,
            lastPlayedChannelId = prefs[KEY_LAST_CHANNEL_ID] ?: -1L,
            activeSubscriptionId = prefs[KEY_ACTIVE_SUB_ID] ?: -1L
        )
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(getCurrentSettings())
        applySettings(updated)
    }

    suspend fun applySettings(settings: AppSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_LANGUAGE] = AppLanguage.fromCode(settings.language).code
            prefs[KEY_THEME_MODE] = AppThemeMode.fromId(settings.themeMode).id
            prefs[KEY_QUALITY] = VideoQualityPref.fromId(settings.defaultQuality).id
            prefs[KEY_ASPECT_RATIO] = AspectRatioMode.fromId(settings.defaultAspectRatio).id
            prefs[KEY_BUFFER_PROFILE] = BufferProfile.fromId(settings.bufferProfile).id
            prefs[KEY_AUTO_RECONNECT] = settings.autoReconnect
            prefs[KEY_BG_PLAYBACK] = settings.backgroundPlayback
            prefs[KEY_HW_DECODING] = settings.hardwareDecoding
            prefs[KEY_EPG_REFRESH_HOURS] = settings.epgAutoRefreshHours.coerceIn(1, 72)
            prefs[KEY_EPG_OFFSET_MINUTES] = settings.epgTimeOffsetMinutes.coerceIn(-720, 720)
            prefs[KEY_CUSTOM_EPG_URL] = settings.customEpgUrl.trim()
            prefs[KEY_CHANNEL_VIEW_MODE] = ChannelViewMode.fromId(settings.channelViewMode).id
            prefs[KEY_CHANNEL_SORT_MODE] = ChannelSortMode.fromId(settings.channelSortMode).id
            prefs[KEY_LAST_CHANNEL_ID] = settings.lastPlayedChannelId
            prefs[KEY_ACTIVE_SUB_ID] = settings.activeSubscriptionId
        }
    }

    /**
     * Exports app settings (without plaintext passwords) as JSON for local backup.
     */
    suspend fun exportBackupJson(subscriptions: List<SubscriptionEntity>): String {
        val current = getCurrentSettings()
        val payload = SettingsBackupPayload(
            version = 1,
            exportedAt = System.currentTimeMillis(),
            settings = current,
            subscriptionSummaries = subscriptions.map {
                BackupSubscriptionEntry(
                    name = it.name,
                    type = it.type,
                    epgUrl = it.epgUrl,
                    isActive = it.isActive
                )
            }
        )
        return backupAdapter.toJson(payload)
    }

    /**
     * Restores app settings from a local backup JSON document.
     */
    suspend fun importBackupJson(json: String): Result<SettingsBackupPayload> {
        return runCatching {
            val payload = backupAdapter.fromJson(json)
                ?: throw IllegalArgumentException("Invalid backup file format")
            applySettings(payload.settings)
            payload
        }
    }

    companion object {
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_QUALITY = stringPreferencesKey("default_quality")
        private val KEY_ASPECT_RATIO = stringPreferencesKey("default_aspect_ratio")
        private val KEY_BUFFER_PROFILE = stringPreferencesKey("buffer_profile")
        private val KEY_AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        private val KEY_BG_PLAYBACK = booleanPreferencesKey("background_playback")
        private val KEY_HW_DECODING = booleanPreferencesKey("hardware_decoding")
        private val KEY_EPG_REFRESH_HOURS = intPreferencesKey("epg_refresh_hours")
        private val KEY_EPG_OFFSET_MINUTES = intPreferencesKey("epg_offset_minutes")
        private val KEY_CUSTOM_EPG_URL = stringPreferencesKey("custom_epg_url")
        private val KEY_CHANNEL_VIEW_MODE = stringPreferencesKey("channel_view_mode")
        private val KEY_CHANNEL_SORT_MODE = stringPreferencesKey("channel_sort_mode")
        private val KEY_LAST_CHANNEL_ID = longPreferencesKey("last_played_channel_id")
        private val KEY_ACTIVE_SUB_ID = longPreferencesKey("active_subscription_id")
    }
}
