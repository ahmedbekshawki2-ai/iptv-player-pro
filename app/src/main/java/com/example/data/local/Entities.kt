package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class SubscriptionType {
    M3U_URL,
    M3U_FILE,
    XTREAM
}

enum class ContentType {
    LIVE,
    MOVIE,
    EPISODE
}

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val type: String, // SubscriptionType.name
    val m3uUrlEncrypted: String = "",
    val serverUrlEncrypted: String = "",
    val usernameEncrypted: String = "",
    val passwordEncrypted: String = "",
    val epgUrl: String = "",
    val isActive: Boolean = true,
    val status: String = "Active",
    val expirationDateMillis: Long? = null,
    val activeConnections: Int? = null,
    val maxConnections: Int? = null,
    val channelCount: Int = 0,
    val movieCount: Int = 0,
    val seriesCount: Int = 0,
    val lastSyncedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "channels",
    foreignKeys = [
        ForeignKey(
            entity = SubscriptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["subscriptionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("subscriptionId"),
        Index("category"),
        Index("country"),
        Index("epgChannelId"),
        Index("isFavorite"),
        Index("isHidden")
    ]
)
data class ChannelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val subscriptionId: Long,
    val streamId: String = "",
    val name: String,
    val logoUrl: String = "",
    val streamUrl: String,
    val category: String = "General",
    val country: String = "International",
    val epgChannelId: String = "",
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val sortOrder: Int = 0,
    val lastWatchedAt: Long = 0L
)

@Entity(
    tableName = "movies",
    foreignKeys = [
        ForeignKey(
            entity = SubscriptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["subscriptionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("subscriptionId"),
        Index("category"),
        Index("genre"),
        Index("isFavorite")
    ]
)
data class MovieEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val subscriptionId: Long,
    val streamId: String = "",
    val name: String,
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val streamUrl: String,
    val containerExtension: String = "mp4",
    val category: String = "Movies",
    val genre: String = "",
    val year: String = "",
    val rating: String = "",
    val plot: String = "",
    val cast: String = "",
    val director: String = "",
    val duration: String = "",
    val isFavorite: Boolean = false,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "series",
    foreignKeys = [
        ForeignKey(
            entity = SubscriptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["subscriptionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("subscriptionId"),
        Index("category"),
        Index("genre"),
        Index("seriesId"),
        Index("isFavorite")
    ]
)
data class SeriesEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val subscriptionId: Long,
    val seriesId: String,
    val name: String,
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val category: String = "Series",
    val genre: String = "",
    val year: String = "",
    val rating: String = "",
    val plot: String = "",
    val cast: String = "",
    val director: String = "",
    val isFavorite: Boolean = false,
    val lastModified: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "episodes",
    foreignKeys = [
        ForeignKey(
            entity = SubscriptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["subscriptionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("subscriptionId"),
        Index("seriesId"),
        Index("seasonNumber")
    ]
)
data class EpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val subscriptionId: Long,
    val seriesId: String,
    val episodeStreamId: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val overview: String = "",
    val streamUrl: String,
    val containerExtension: String = "mp4",
    val duration: String = "",
    val stillUrl: String = ""
)

@Entity(
    tableName = "epg_programs",
    foreignKeys = [
        ForeignKey(
            entity = SubscriptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["subscriptionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("subscriptionId"),
        Index("channelEpgId"),
        Index("startTimeMillis"),
        Index("endTimeMillis")
    ]
)
data class EpgProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val subscriptionId: Long,
    val channelEpgId: String,
    val title: String,
    val description: String = "",
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val category: String = ""
)

@Entity(
    tableName = "watch_progress",
    indices = [Index("updatedAt"), Index("contentType")]
)
data class WatchProgressEntity(
    @PrimaryKey val contentKey: String,
    val subscriptionId: Long,
    val contentType: String, // ContentType.name
    val itemId: Long,
    val title: String,
    val subtitle: String = "",
    val imageUrl: String = "",
    val streamUrl: String,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)
