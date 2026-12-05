package com.stridepulse.tracker.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "run_sessions")
data class RunSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val c25kId: String,
    val c25kTitle: String,
    val totalDistanceMeters: Double,
    val movingTimeSec: Long,
    val elapsedTimeSec: Long,
    val avgPaceSecPerKm: Long,
    val avgCadenceSpm: Int,
    val totalSteps: Int,
    val caloriesKcal: Int,
    val elevationGainMeters: Double,
    val shoeName: String = "Default Running Shoes"
)

@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(
            entity = RunSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val timestampMs: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double,
    val accuracyMeters: Float,
    val speedMps: Float,
    val phaseName: String,
    val cadenceSpm: Int
)

@Dao
interface RunDao {
    @Insert
    suspend fun insertSession(session: RunSessionEntity): Long

    @Insert
    suspend fun insertTrackPoints(points: List<TrackPointEntity>)

    @Query("SELECT * FROM run_sessions ORDER BY startTimeMs DESC")
    fun observeAllSessions(): Flow<List<RunSessionEntity>>

    @Query("SELECT * FROM run_sessions WHERE id = :id")
    suspend fun getSessionById(id: Long): RunSessionEntity?

    @Query("SELECT * FROM track_points WHERE sessionId = :sessionId ORDER BY timestampMs ASC")
    suspend fun getTrackPointsForSession(sessionId: Long): List<TrackPointEntity>

    @Query("DELETE FROM run_sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)
}

@Database(entities = [RunSessionEntity::class, TrackPointEntity::class], version = 1, exportSchema = false)
abstract class StrideDatabase : RoomDatabase() {
    abstract fun runDao(): RunDao

    companion object {
        @Volatile
        private var INSTANCE: StrideDatabase? = null

        fun getInstance(context: android.content.Context): StrideDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StrideDatabase::class.java,
                    "stridepulse_offline.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
