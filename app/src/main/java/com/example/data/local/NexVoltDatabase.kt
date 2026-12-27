package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.domain.model.GeoPoint
import com.example.domain.model.PlaceSuggestion
import com.example.domain.model.RawRoute
import com.example.domain.model.TurnInstruction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "route_cache")
data class RouteCacheEntity(
    @PrimaryKey val cacheKey: String,
    val routesJson: String,
    val isLiveApi: Boolean,
    val savedAtMs: Long,
)

@Entity(tableName = "place_cache")
data class PlaceCacheEntity(
    @PrimaryKey val queryKey: String,
    val placeId: String,
    val primaryText: String,
    val secondaryText: String,
    val lat: Double?,
    val lng: Double?,
    val savedAtMs: Long,
)

@Entity(tableName = "recent_station")
data class RecentStationEntity(
    @PrimaryKey val stationId: String,
    val viewedAtMs: Long,
)

@Dao
interface CacheDao {
    @Query("SELECT * FROM route_cache WHERE cacheKey = :key LIMIT 1")
    suspend fun getRouteCache(key: String): RouteCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveRouteCache(entry: RouteCacheEntity)

    @Query("SELECT * FROM place_cache WHERE queryKey = :queryKey ORDER BY savedAtMs DESC LIMIT 8")
    suspend fun getPlaceCache(queryKey: String): List<PlaceCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePlaces(entries: List<PlaceCacheEntity>)

    @Query("SELECT stationId FROM recent_station ORDER BY viewedAtMs DESC LIMIT 10")
    fun observeRecentStationIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordRecentStation(entry: RecentStationEntity)
}

@Database(
    entities = [RouteCacheEntity::class, PlaceCacheEntity::class, RecentStationEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class NexVoltDatabase : RoomDatabase() {
    abstract fun cacheDao(): CacheDao

    companion object {
        @Volatile
        private var INSTANCE: NexVoltDatabase? = null

        fun getInstance(context: Context): NexVoltDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NexVoltDatabase::class.java,
                    "nexvolt_cache.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

fun PlaceCacheEntity.toDomain(): PlaceSuggestion = PlaceSuggestion(
    placeId = placeId,
    primaryText = primaryText,
    secondaryText = secondaryText,
    location = if (lat != null && lng != null) GeoPoint(lat, lng) else null,
    fromOfflineCatalog = false,
)

fun RawRoute.encodeCompact(): String {
    val pts = points.joinToString(";") { "${it.latitude},${it.longitude}" }
    val steps = instructions.joinToString("||") { "${it.instruction.replace("|", " ")}::${it.distanceText}::${it.maneuver}" }
    return listOf(id, label, summary, distanceKm.toString(), durationMinutes.toString(), pts, steps, fromLiveApi.toString())
        .joinToString("\t")
}

fun decodeRawRoute(raw: String): RawRoute? {
    val parts = raw.split("\t")
    if (parts.size < 8) return null
    val pts = parts[5].split(";").mapNotNull {
        val xy = it.split(",")
        if (xy.size == 2) GeoPoint(xy[0].toDoubleOrNull() ?: return@mapNotNull null, xy[1].toDoubleOrNull() ?: return@mapNotNull null) else null
    }
    val steps = if (parts[6].isBlank()) emptyList() else parts[6].split("||").mapNotNull {
        val sp = it.split("::")
        if (sp.size >= 3) TurnInstruction(sp[0], sp[1], sp[2]) else null
    }
    return RawRoute(
        id = parts[0],
        label = parts[1],
        summary = parts[2],
        distanceKm = parts[3].toDoubleOrNull() ?: 0.0,
        durationMinutes = parts[4].toIntOrNull() ?: 0,
        points = pts,
        instructions = steps,
        fromLiveApi = parts[7].toBooleanStrictOrNull() ?: false,
    )
}
