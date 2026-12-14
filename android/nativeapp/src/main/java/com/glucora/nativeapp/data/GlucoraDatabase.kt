package com.glucora.nativeapp.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface GlucoraDao {

    // ── Observable queries ──
    @Query("SELECT * FROM glucose_entries ORDER BY date DESC")
    fun observeGlucose(): Flow<List<GlucoseEntryEntity>>

    @Query("SELECT * FROM glucose_entries ORDER BY date DESC LIMIT 1")
    fun observeLatestGlucose(): Flow<GlucoseEntryEntity?>

    @Query("SELECT * FROM medications ORDER BY createdAt ASC")
    fun observeMedications(): Flow<List<MedicationEntity>>

    @Query("SELECT * FROM food_log ORDER BY date DESC")
    fun observeFoodLog(): Flow<List<FoodLogEntryEntity>>

    @Query("SELECT * FROM reminders ORDER BY createdAt ASC")
    fun observeReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM user_profile WHERE id = 'profile'")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM glucose_targets WHERE id = 'targets'")
    fun observeTargets(): Flow<GlucoseTargetsEntity?>

    @Query("SELECT * FROM dose_adherence")
    fun observeAdherence(): Flow<List<DoseAdherenceEntity>>

    @Query("SELECT * FROM sync_state")
    fun observeSyncState(): Flow<List<SyncStateEntity>>

    @Query("SELECT * FROM meal_plan ORDER BY dayIndex ASC, slot ASC")
    fun observeMealPlan(): Flow<List<MealPlanEntity>>

    // ── One-shot reads (sync + export) ──
    @Query("SELECT * FROM glucose_entries")
    suspend fun allGlucose(): List<GlucoseEntryEntity>

    @Query("SELECT * FROM medications")
    suspend fun allMedications(): List<MedicationEntity>

    @Query("SELECT * FROM food_log")
    suspend fun allFood(): List<FoodLogEntryEntity>

    @Query("SELECT * FROM reminders")
    suspend fun allReminders(): List<ReminderEntity>

    @Query("SELECT * FROM user_profile WHERE id = 'profile'")
    suspend fun profileOnce(): UserProfileEntity?

    @Query("SELECT * FROM glucose_targets WHERE id = 'targets'")
    suspend fun targetsOnce(): GlucoseTargetsEntity?

    @Query("SELECT * FROM dose_adherence")
    suspend fun allAdherence(): List<DoseAdherenceEntity>

    @Query("SELECT * FROM sync_state WHERE collection = :name")
    suspend fun syncState(name: String): SyncStateEntity?

    @Query("SELECT * FROM meal_plan ORDER BY dayIndex ASC, slot ASC")
    suspend fun allMealPlan(): List<MealPlanEntity>

    // ── Writes ──
    @Upsert
    suspend fun upsertGlucose(entry: GlucoseEntryEntity)

    @Upsert
    suspend fun upsertMedication(med: MedicationEntity)

    @Upsert
    suspend fun upsertFood(entry: FoodLogEntryEntity)

    @Upsert
    suspend fun upsertReminder(rem: ReminderEntity)

    @Upsert
    suspend fun upsertProfile(profile: UserProfileEntity)

    @Upsert
    suspend fun upsertTargets(targets: GlucoseTargetsEntity)

    @Upsert
    suspend fun upsertAdherence(value: DoseAdherenceEntity)

    @Upsert
    suspend fun upsertSyncState(value: SyncStateEntity)

    @Upsert
    suspend fun upsertMealPlan(entry: MealPlanEntity)

    @Delete
    suspend fun deleteGlucose(entry: GlucoseEntryEntity)

    @Delete
    suspend fun deleteMedication(med: MedicationEntity)

    @Delete
    suspend fun deleteFood(entry: FoodLogEntryEntity)

    @Delete
    suspend fun deleteReminder(rem: ReminderEntity)

    @Query("DELETE FROM glucose_entries")
    suspend fun clearGlucose()

    @Query("DELETE FROM medications")
    suspend fun clearMedications()

    @Query("DELETE FROM food_log")
    suspend fun clearFood()

    @Query("DELETE FROM reminders")
    suspend fun clearReminders()

    @Query("DELETE FROM dose_adherence")
    suspend fun clearAdherence()
}

@Database(
    entities = [
        GlucoseEntryEntity::class,
        MedicationEntity::class,
        FoodLogEntryEntity::class,
        ReminderEntity::class,
        UserProfileEntity::class,
        GlucoseTargetsEntity::class,
        DoseAdherenceEntity::class,
        SyncStateEntity::class,
        MealPlanEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class GlucoraDatabase : RoomDatabase() {

    abstract fun dao(): GlucoraDao

    companion object {
        /** v3 adds the nullable profile timezone without dropping existing rows. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN timezone TEXT")
            }
        }

        @Volatile
        private var INSTANCE: GlucoraDatabase? = null

        fun getInstance(context: Context): GlucoraDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GlucoraDatabase::class.java,
                    "glucora.db",
                )
                    .addMigrations(MIGRATION_2_3)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
