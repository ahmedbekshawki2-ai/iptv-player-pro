package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions WHERE isActive = 1 ORDER BY createdAt DESC")
    fun observeActive(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions WHERE id = :id")
    suspend fun getById(id: Long): SubscriptionEntity?

    @Query("SELECT * FROM subscriptions")
    suspend fun getAllOnce(): List<SubscriptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SubscriptionEntity): Long

    @Update
    suspend fun update(entity: SubscriptionEntity)

    @Query("UPDATE subscriptions SET isActive = :active WHERE id = :id")
    suspend fun setActive(id: Long, active: Boolean)

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ChannelDao {
    @Query(
        """
        SELECT c.* FROM channels c
        INNER JOIN subscriptions s ON c.subscriptionId = s.id
        WHERE s.isActive = 1
          AND c.isHidden = 0
          AND (:subscriptionId = -1 OR c.subscriptionId = :subscriptionId)
        ORDER BY c.sortOrder ASC, c.name ASC
        """
    )
    fun observeVisibleChannels(subscriptionId: Long): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT c.* FROM channels c
        INNER JOIN subscriptions s ON c.subscriptionId = s.id
        WHERE s.isActive = 1 AND c.isHidden = 1
        ORDER BY c.name ASC
        """
    )
    fun observeHiddenChannels(): Flow<List<ChannelEntity>>

    @Query(
        """
        SELECT c.* FROM channels c
        INNER JOIN subscriptions s ON c.subscriptionId = s.id
        WHERE s.isActive = 1 AND c.isFavorite = 1 AND c.isHidden = 0
        ORDER BY c.sortOrder ASC, c.name ASC
        """
    )
    fun observeFavoriteChannels(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE id = :id")
    suspend fun getById(id: Long): ChannelEntity?

    @Query("SELECT * FROM channels WHERE subscriptionId = :subscriptionId")
    suspend fun getBySubscription(subscriptionId: Long): List<ChannelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(channels: List<ChannelEntity>)

    @Query("DELETE FROM channels WHERE subscriptionId = :subscriptionId")
    suspend fun deleteBySubscription(subscriptionId: Long)

    @Query("UPDATE channels SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE channels SET isHidden = :hidden WHERE id = :id")
    suspend fun setHidden(id: Long, hidden: Boolean)

    @Query("UPDATE channels SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Query("UPDATE channels SET lastWatchedAt = :timestamp WHERE id = :id")
    suspend fun updateLastWatched(id: Long, timestamp: Long)

    @Query("SELECT COUNT(*) FROM channels WHERE subscriptionId = :subscriptionId")
    suspend fun countBySubscription(subscriptionId: Long): Int
}

@Dao
interface MovieDao {
    @Query(
        """
        SELECT m.* FROM movies m
        INNER JOIN subscriptions s ON m.subscriptionId = s.id
        WHERE s.isActive = 1
          AND (:subscriptionId = -1 OR m.subscriptionId = :subscriptionId)
        ORDER BY m.addedAt DESC, m.name ASC
        """
    )
    fun observeMovies(subscriptionId: Long): Flow<List<MovieEntity>>

    @Query(
        """
        SELECT m.* FROM movies m
        INNER JOIN subscriptions s ON m.subscriptionId = s.id
        WHERE s.isActive = 1 AND m.isFavorite = 1
        ORDER BY m.name ASC
        """
    )
    fun observeFavoriteMovies(): Flow<List<MovieEntity>>

    @Query("SELECT * FROM movies WHERE id = :id")
    suspend fun getById(id: Long): MovieEntity?

    @Query("SELECT streamId FROM movies WHERE subscriptionId = :subscriptionId AND isFavorite = 1")
    suspend fun getFavoriteStreamIds(subscriptionId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(movies: List<MovieEntity>)

    @Update
    suspend fun update(movie: MovieEntity)

    @Query("UPDATE movies SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM movies WHERE subscriptionId = :subscriptionId")
    suspend fun deleteBySubscription(subscriptionId: Long)
}

@Dao
interface SeriesDao {
    @Query(
        """
        SELECT sr.* FROM series sr
        INNER JOIN subscriptions s ON sr.subscriptionId = s.id
        WHERE s.isActive = 1
          AND (:subscriptionId = -1 OR sr.subscriptionId = :subscriptionId)
        ORDER BY sr.lastModified DESC, sr.name ASC
        """
    )
    fun observeSeries(subscriptionId: Long): Flow<List<SeriesEntity>>

    @Query(
        """
        SELECT sr.* FROM series sr
        INNER JOIN subscriptions s ON sr.subscriptionId = s.id
        WHERE s.isActive = 1 AND sr.isFavorite = 1
        ORDER BY sr.name ASC
        """
    )
    fun observeFavoriteSeries(): Flow<List<SeriesEntity>>

    @Query("SELECT * FROM series WHERE id = :id")
    suspend fun getById(id: Long): SeriesEntity?

    @Query("SELECT seriesId FROM series WHERE subscriptionId = :subscriptionId AND isFavorite = 1")
    suspend fun getFavoriteSeriesIds(subscriptionId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<SeriesEntity>)

    @Update
    suspend fun update(series: SeriesEntity)

    @Query("UPDATE series SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM series WHERE subscriptionId = :subscriptionId")
    suspend fun deleteBySubscription(subscriptionId: Long)
}

@Dao
interface EpisodeDao {
    @Query(
        """
        SELECT * FROM episodes
        WHERE subscriptionId = :subscriptionId AND seriesId = :seriesId
        ORDER BY seasonNumber ASC, episodeNumber ASC
        """
    )
    fun observeEpisodes(subscriptionId: Long, seriesId: String): Flow<List<EpisodeEntity>>

    @Query("DELETE FROM episodes WHERE subscriptionId = :subscriptionId AND seriesId = :seriesId")
    suspend fun deleteForSeries(subscriptionId: Long, seriesId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(episodes: List<EpisodeEntity>)
}

@Dao
interface EpgDao {
    @Query(
        """
        SELECT * FROM epg_programs
        WHERE endTimeMillis >= :windowStart AND startTimeMillis <= :windowEnd
        ORDER BY startTimeMillis ASC
        """
    )
    fun observeProgramsInWindow(windowStart: Long, windowEnd: Long): Flow<List<EpgProgramEntity>>

    @Query(
        """
        SELECT * FROM epg_programs
        WHERE LOWER(channelEpgId) = LOWER(:epgId) AND endTimeMillis >= :nowMillis
        ORDER BY startTimeMillis ASC
        LIMIT 24
        """
    )
    fun observeChannelSchedule(epgId: String, nowMillis: Long): Flow<List<EpgProgramEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(programs: List<EpgProgramEntity>)

    @Query("DELETE FROM epg_programs WHERE subscriptionId = :subscriptionId")
    suspend fun deleteBySubscription(subscriptionId: Long)

    @Query("DELETE FROM epg_programs WHERE endTimeMillis < :cutoffMillis")
    suspend fun deleteExpired(cutoffMillis: Long)

    @Query("DELETE FROM epg_programs")
    suspend fun clearAll()
}

@Dao
interface WatchProgressDao {
    @Query("SELECT * FROM watch_progress ORDER BY updatedAt DESC LIMIT 100")
    fun observeHistory(): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE contentKey = :key")
    suspend fun getByKey(key: String): WatchProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: WatchProgressEntity)

    @Query("DELETE FROM watch_progress WHERE contentKey = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM watch_progress")
    suspend fun clearAll()
}
