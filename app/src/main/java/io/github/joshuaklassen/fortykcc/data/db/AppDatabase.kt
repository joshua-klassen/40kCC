package io.github.joshuaklassen.fortykcc.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.joshuaklassen.fortykcc.data.db.dao.GameDao
import io.github.joshuaklassen.fortykcc.data.db.dao.PredictionDao
import io.github.joshuaklassen.fortykcc.data.db.dao.RosterDao
import io.github.joshuaklassen.fortykcc.data.db.dao.TournamentDao
import io.github.joshuaklassen.fortykcc.data.db.entity.GameEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.PlayerEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.PlayerTeamCrossRef
import io.github.joshuaklassen.fortykcc.data.db.entity.PredictionChangeEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.PredictionEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.RoundEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.TeamEntity
import io.github.joshuaklassen.fortykcc.data.db.entity.TournamentEntity
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate

@Database(
    entities = [
        PlayerEntity::class,
        TeamEntity::class,
        PlayerTeamCrossRef::class,
        TournamentEntity::class,
        RoundEntity::class,
        PredictionEntity::class,
        GameEntity::class,
        PredictionChangeEntity::class,
    ],
    // Pre-release: bumped so debug installs reset (no migrations until the first release).
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun rosterDao(): RosterDao
    abstract fun tournamentDao(): TournamentDao
    abstract fun gameDao(): GameDao
    abstract fun predictionDao(): PredictionDao

    companion object {
        const val NAME = "fortykcc.db"
    }
}

class Converters {
    @TypeConverter
    fun localDateToString(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun stringToLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter
    fun instantToEpochMillis(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun epochMillisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun stringListToJson(value: List<String>): String = Json.encodeToString(ListSerializer(String.serializer()), value)

    @TypeConverter
    fun jsonToStringList(value: String): List<String> =
        if (value.isBlank()) emptyList() else Json.decodeFromString(ListSerializer(String.serializer()), value)
}

/** The default prediction bands, inserted synchronously when the database is first created. */
object PredictionSeed {
    data class Band(val name: String, val color: Int, val min: Int, val max: Int)

    val bands = listOf(
        Band("Guaranteed", 0xFF1E88E5.toInt(), 16, 20),
        Band("Advantage", 0xFF43A047.toInt(), 12, 15),
        Band("Close Game", 0xFFFDD835.toInt(), 9, 11),
        Band("Disadvantage", 0xFFFB8C00.toInt(), 5, 8),
        Band("Volatile/Unsure", 0xFFE53935.toInt(), 0, 4),
    )

    val callback = object : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            seed(db)
        }
    }

    fun seed(db: SupportSQLiteDatabase) {
        bands.forEach { band ->
            db.insert(
                "prediction",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("name", band.name)
                    put("color", band.color)
                    put("min_points", band.min)
                    put("max_points", band.max)
                },
            )
        }
    }
}
