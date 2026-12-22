package com.melihgurlek.ticket.data

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import com.melihgurlek.ticket.core.Kind
import com.melihgurlek.ticket.core.Listing
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

// titles, seasons and episodes are a copy of TMDB and can be fetched again.
// entries and watches are the user's own data: a refresh never touches them.

@Entity(tableName = "titles", indices = [Index("source", "kind", "sourceId", unique = true)])
data class TitleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: String,
    val kind: Kind,
    val sourceId: Int,
    val isAnime: Boolean,
    val name: String,
    val year: Int?,
    val poster: String?,
    val ended: Boolean,
    val runtime: Int?,
    val fetchedAt: Long,
    val tint: Int? = null,
    /** A movie's release, or the day a show starts. */
    val released: LocalDate? = null,
    val overview: String? = null,
)

@Entity(tableName = "seasons", primaryKeys = ["titleId", "number"])
data class SeasonEntity(val titleId: Long, val number: Int, val name: String)

@Entity(tableName = "episodes", primaryKeys = ["titleId", "episodeId"])
data class EpisodeEntity(
    val titleId: Long,
    val episodeId: Int,
    val season: Int,
    val number: Int,
    val name: String,
    val airDate: LocalDate?,
)

@Entity(tableName = "entries")
data class EntryEntity(
    @PrimaryKey val titleId: Long,
    val listing: Listing,
    val rating: Int? = null,
    val note: String? = null,
    val addedAt: Long,
    /** Last time it was worked on; orders Continue. */
    val activeAt: Long,
)

/** A movie has one watch, with episodeId 0. Season and number are kept in case TMDB changes its ids. */
@Entity(tableName = "watches", primaryKeys = ["titleId", "episodeId"])
data class WatchEntity(
    val titleId: Long,
    val episodeId: Int,
    val season: Int,
    val number: Int,
    val watchedAt: Long,
)

class Converters {
    @TypeConverter fun toDay(d: LocalDate?): Long? = d?.toEpochDay()
    @TypeConverter fun fromDay(v: Long?): LocalDate? = v?.let(LocalDate::ofEpochDay)
}

@Dao
interface TicketDao {
    @Query("SELECT * FROM titles") fun titles(): Flow<List<TitleEntity>>
    @Query("SELECT * FROM seasons") fun seasons(): Flow<List<SeasonEntity>>
    @Query("SELECT * FROM episodes") fun episodes(): Flow<List<EpisodeEntity>>
    @Query("SELECT * FROM entries") fun entries(): Flow<List<EntryEntity>>
    @Query("SELECT * FROM watches") fun watches(): Flow<List<WatchEntity>>

    @Query("SELECT * FROM titles WHERE source = :source AND kind = :kind AND sourceId = :sourceId")
    suspend fun find(source: String, kind: Kind, sourceId: Int): TitleEntity?
    @Query("SELECT * FROM titles WHERE id IN (SELECT titleId FROM entries) ORDER BY name") suspend fun listed(): List<TitleEntity>
    @Query("SELECT * FROM seasons WHERE titleId = :id ORDER BY number") suspend fun seasonsOf(id: Long): List<SeasonEntity>
    @Query("SELECT * FROM episodes WHERE titleId = :id ORDER BY season, number") suspend fun episodesOf(id: Long): List<EpisodeEntity>
    @Query("SELECT * FROM entries WHERE titleId = :id") suspend fun entry(id: Long): EntryEntity?
    @Query("SELECT * FROM watches WHERE titleId = :id") suspend fun watchesOf(id: Long): List<WatchEntity>

    @Insert suspend fun insert(t: TitleEntity): Long
    @Update suspend fun update(t: TitleEntity)
    @Query("UPDATE titles SET tint = :tint WHERE id = :id") suspend fun setTint(id: Long, tint: Int)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSeasons(s: List<SeasonEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putEpisodes(e: List<EpisodeEntity>)
    @Query("DELETE FROM seasons WHERE titleId = :id") suspend fun clearSeasons(id: Long)
    @Query("DELETE FROM episodes WHERE titleId = :id") suspend fun clearEpisodes(id: Long)

    @Upsert suspend fun put(e: EntryEntity)
    @Upsert suspend fun putWatches(w: List<WatchEntity>)
    @Query("DELETE FROM watches WHERE titleId = :id AND episodeId IN (:episodes)")
    suspend fun unwatch(id: Long, episodes: List<Int>)
    @Query("DELETE FROM entries WHERE titleId = :id") suspend fun deleteEntry(id: Long)

    @Query("UPDATE entries SET rating = :rating WHERE titleId = :id") suspend fun rate(id: Long, rating: Int?)
    @Query("UPDATE entries SET note = :note WHERE titleId = :id") suspend fun note(id: Long, note: String?)

    /** Titles that were looked at in search but never added. */
    @Query("DELETE FROM titles WHERE fetchedAt < :before AND id NOT IN (SELECT titleId FROM entries)")
    suspend fun dropUnused(before: Long)
    @Query("DELETE FROM episodes WHERE titleId NOT IN (SELECT id FROM titles)") suspend fun dropLooseEpisodes()
    @Query("DELETE FROM seasons WHERE titleId NOT IN (SELECT id FROM titles)") suspend fun dropLooseSeasons()
}

/** Version 2 added facts from TMDB, so every title is due for a refresh. */
class FetchAgain : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) = db.execSQL("UPDATE titles SET fetchedAt = 0")
}

@Database(
    entities = [TitleEntity::class, SeasonEntity::class, EpisodeEntity::class, EntryEntity::class, WatchEntity::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2, spec = FetchAgain::class)],
)
@TypeConverters(Converters::class)
abstract class Db : RoomDatabase() {
    abstract fun dao(): TicketDao
}
