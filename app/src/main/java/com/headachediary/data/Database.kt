package com.headachediary.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

@Dao
interface AttackDao {
    @Insert
    suspend fun insert(attack: Attack): Long

    @Insert
    suspend fun insertAll(attacks: List<Attack>)

    @Update
    suspend fun update(attack: Attack): Int

    @Query("UPDATE attacks SET relief = :relief WHERE id = :id AND relief IS NULL AND medications != '[]'")
    suspend fun answerRelief(id: Long, relief: String): Int

    @Query("DELETE FROM attacks WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM attacks WHERE epochDay = :day")
    suspend fun deleteDay(day: Long)

    @Query("DELETE FROM attacks")
    suspend fun deleteAll()

    @Query("SELECT * FROM attacks WHERE id = :id")
    suspend fun get(id: Long): Attack?

    @Query("SELECT * FROM attacks ORDER BY timeMillis")
    suspend fun all(): List<Attack>

    @Query("SELECT timeMillis / 60000 FROM attacks")
    suspend fun recordedMinutes(): List<Long>

    @Query("SELECT COUNT(DISTINCT epochDay) FROM attacks WHERE epochDay BETWEEN :from AND :to")
    suspend fun painDays(from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM attacks WHERE epochDay = :day")
    suspend fun countForDay(day: Long): Int

    @Query("SELECT * FROM attacks WHERE epochDay = :day ORDER BY timeMillis")
    fun observeDay(day: Long): Flow<List<Attack>>

    @Query("SELECT * FROM attacks WHERE epochDay BETWEEN :from AND :to ORDER BY timeMillis")
    fun observeRange(from: Long, to: Long): Flow<List<Attack>>

    @Query("SELECT * FROM attacks WHERE epochDay BETWEEN :from AND :to ORDER BY timeMillis")
    suspend fun range(from: Long, to: Long): List<Attack>

    @Query("SELECT MIN(epochDay) FROM attacks")
    suspend fun firstDay(): Long?

    @Query("SELECT * FROM attacks WHERE epochDay <= :through ORDER BY timeMillis DESC, id DESC LIMIT 1")
    suspend fun latestEntry(through: Long): Attack?

    @Query("SELECT * FROM attacks WHERE timeMillis >= :since ORDER BY timeMillis DESC LIMIT 1")
    suspend fun latestSince(since: Long): Attack?

    @Query("SELECT * FROM attacks WHERE quick = 0 ORDER BY timeMillis DESC LIMIT 1")
    fun observeLatestFilled(): Flow<Attack?>

    @Query("SELECT * FROM attacks WHERE quick = 0 ORDER BY timeMillis DESC LIMIT 1")
    suspend fun latestFilled(): Attack?

    @Query("SELECT * FROM attacks WHERE medications != '[]' ORDER BY timeMillis")
    suspend fun withMedications(): List<Attack>
}

@Dao
interface MedicationDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(medication: Medication)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(medications: List<Medication>)

    @Query("SELECT name FROM medications ORDER BY name COLLATE NOCASE")
    suspend fun names(): List<String>

    @Query("DELETE FROM medications WHERE name = :name")
    suspend fun delete(name: String)

    @Query("DELETE FROM medications")
    suspend fun deleteAll()
}

@Dao
interface TestDao {
    @Insert
    suspend fun insert(result: TestResult): Long

    @Insert
    suspend fun insertAll(results: List<TestResult>)

    @Query("SELECT * FROM test_results ORDER BY timeMillis DESC")
    fun observeAll(): Flow<List<TestResult>>

    @Query("SELECT * FROM test_results ORDER BY timeMillis DESC")
    suspend fun all(): List<TestResult>

    @Query("DELETE FROM test_results WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM test_results")
    suspend fun deleteAll()
}

@Dao
interface CourseDao {
    @Insert
    suspend fun insert(course: Course): Long

    @Insert
    suspend fun insertAll(courses: List<Course>)

    @Update
    suspend fun update(course: Course)

    @Query("SELECT * FROM courses ORDER BY startDay DESC")
    fun observeAll(): Flow<List<Course>>

    @Query("SELECT * FROM courses ORDER BY startDay DESC")
    suspend fun all(): List<Course>

    @Query("DELETE FROM courses WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM courses")
    suspend fun deleteAll()
}

class Converters {
    @TypeConverter
    fun stringsToJson(value: List<String>): String = JSONArray(value).toString()

    @TypeConverter
    fun jsonToStrings(json: String): List<String> {
        val array = JSONArray(json)
        return List(array.length()) { array.getString(it) }
    }

    @TypeConverter
    fun medsToJson(value: List<MedIntake>): String = medsToJsonArray(value).toString()

    @TypeConverter
    fun jsonToMeds(json: String): List<MedIntake> = jsonArrayToMeds(JSONArray(json))

    companion object {
        fun medsToJsonArray(value: List<MedIntake>): JSONArray = JSONArray().apply {
            value.forEach { m ->
                put(JSONObject().put("name", m.name).apply { m.amount?.let { put("amount", it) } })
            }
        }

        fun jsonArrayToMeds(array: JSONArray): List<MedIntake> = List(array.length()) { i ->
            val o = array.getJSONObject(i)
            MedIntake(
                name = o.getString("name"),
                amount = if (o.has("amount") && !o.isNull("amount")) o.getString("amount") else null,
            )
        }
    }
}

/** v1 → v2: несколько лекарств с количеством и вопросы расширенного режима. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `attacks_new` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `epochDay` INTEGER NOT NULL,
                `timeMillis` INTEGER NOT NULL,
                `quick` INTEGER NOT NULL,
                `mode` TEXT NOT NULL,
                `medications` TEXT NOT NULL,
                `relief` TEXT,
                `intensity` INTEGER,
                `scaleMax` INTEGER,
                `note` TEXT,
                `locations` TEXT NOT NULL,
                `painTypes` TEXT NOT NULL,
                `symptoms` TEXT NOT NULL,
                `triggers` TEXT NOT NULL,
                `duration` TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT INTO `attacks_new` (`id`, `epochDay`, `timeMillis`, `quick`, `mode`, `medications`,
                `relief`, `intensity`, `scaleMax`, `note`, `locations`, `painTypes`, `symptoms`,
                `triggers`, `duration`)
            SELECT `id`, `epochDay`, `timeMillis`, `quick`, `mode`,
                CASE WHEN `medication` IS NULL THEN '[]'
                     ELSE '[{"name":"' || replace(replace(`medication`, '\', '\\'), '"', '\"') || '"}]'
                END,
                `relief`, `intensity`, `scaleMax`, `note`, '[]', '[]', '[]', '[]', NULL
            FROM `attacks`
            """.trimIndent()
        )
        db.execSQL("DROP TABLE `attacks`")
        db.execSQL("ALTER TABLE `attacks_new` RENAME TO `attacks`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_attacks_epochDay` ON `attacks` (`epochDay`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_attacks_timeMillis` ON `attacks` (`timeMillis`)")
    }
}

/** v2 → v3: результаты тестов MIDAS/HIT-6 и профилактические курсы. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `test_results` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`type` TEXT NOT NULL, `timeMillis` INTEGER NOT NULL, `score` INTEGER NOT NULL, `answers` TEXT NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `courses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `dose` TEXT, `startDay` INTEGER NOT NULL, `endDay` INTEGER)"
        )
    }
}

@Database(
    entities = [Attack::class, Medication::class, TestResult::class, Course::class],
    version = 3,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class DiaryDatabase : RoomDatabase() {
    abstract fun attacks(): AttackDao
    abstract fun medications(): MedicationDao
    abstract fun tests(): TestDao
    abstract fun courses(): CourseDao

    companion object {
        @Volatile
        private var instance: DiaryDatabase? = null

        fun get(context: Context): DiaryDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DiaryDatabase::class.java,
                    "diary.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
    }
}
