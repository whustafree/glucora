package com.glucora.nativeapp.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonNull
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.glucora.nativeapp.util.nowIso
import kotlinx.coroutines.flow.Flow

/**
 * Single entry point for local data. Every write refreshes `updatedAt` and
 * asks WorkManager for a network sync; the app remains fully usable offline
 * and in demo mode.
 */
class GlucoraRepository(
    private val db: GlucoraDatabase,
    private val context: Context,
) {
    private val dao = db.dao()
    private val gson = Gson()

    val glucoseEntries: Flow<List<GlucoseEntryEntity>> = dao.observeGlucose()
    val latestGlucose: Flow<GlucoseEntryEntity?> = dao.observeLatestGlucose()
    val medications: Flow<List<MedicationEntity>> = dao.observeMedications()
    val foodLog: Flow<List<FoodLogEntryEntity>> = dao.observeFoodLog()
    val reminders: Flow<List<ReminderEntity>> = dao.observeReminders()
    val profile: Flow<UserProfileEntity?> = dao.observeProfile()
    val targets: Flow<GlucoseTargetsEntity?> = dao.observeTargets()
    val adherence: Flow<List<DoseAdherenceEntity>> = dao.observeAdherence()
    val syncState: Flow<List<SyncStateEntity>> = dao.observeSyncState()
    val mealPlan: Flow<List<MealPlanEntity>> = dao.observeMealPlan()

    // ── User writes ──
    suspend fun saveGlucose(entry: GlucoseEntryEntity) {
        dao.upsertGlucose(entry.copy(updatedAt = nowIso()))
        afterWrite()
    }

    suspend fun deleteGlucose(entry: GlucoseEntryEntity) {
        dao.deleteGlucose(entry)
        afterWrite()
    }

    suspend fun saveMedication(med: MedicationEntity) {
        dao.upsertMedication(med.copy(updatedAt = nowIso()))
        afterWrite()
    }

    suspend fun deleteMedication(med: MedicationEntity) {
        dao.deleteMedication(med)
        afterWrite()
    }

    suspend fun saveFood(entry: FoodLogEntryEntity) {
        dao.upsertFood(entry.copy(updatedAt = nowIso()))
        afterWrite()
    }

    suspend fun deleteFood(entry: FoodLogEntryEntity) {
        dao.deleteFood(entry)
        afterWrite()
    }

    suspend fun saveReminder(rem: ReminderEntity) {
        dao.upsertReminder(rem.copy(updatedAt = nowIso()))
        afterWrite()
    }

    suspend fun deleteReminder(rem: ReminderEntity) {
        dao.deleteReminder(rem)
        afterWrite()
    }

    suspend fun saveProfile(value: UserProfileEntity) {
        dao.upsertProfile(value.copy(id = "profile", updatedAt = nowIso()))
        afterWrite()
    }

    suspend fun saveTargets(value: GlucoseTargetsEntity) {
        val min = value.fastingMin.coerceIn(40, 120)
        val max = value.fastingMax.coerceIn(90, 250).coerceAtLeast(min + 1)
        dao.upsertTargets(
            value.copy(
                id = "targets",
                fastingMin = min,
                fastingMax = max,
                afterMealMax = value.afterMealMax.coerceIn(100, 400),
                updatedAt = nowIso(),
            )
        )
        afterWrite()
    }

    /** Adherence is local-only; it does not trigger a cloud sync. */
    suspend fun markDose(key: String, status: String) {
        dao.upsertAdherence(DoseAdherenceEntity(doseKey = key, status = status, at = nowIso()))
    }

    /** The weekly meal plan is local-only and does not trigger a cloud sync. */
    suspend fun saveMealPlan(entry: MealPlanEntity) {
        dao.upsertMealPlan(entry.copy(updatedAt = nowIso()))
    }

    // ── Sync-facing helpers (no side effects) ──
    suspend fun allGlucose(): List<GlucoseEntryEntity> = dao.allGlucose()
    suspend fun allMedications(): List<MedicationEntity> = dao.allMedications()
    suspend fun allFood(): List<FoodLogEntryEntity> = dao.allFood()
    suspend fun allReminders(): List<ReminderEntity> = dao.allReminders()
    suspend fun allMealPlan(): List<MealPlanEntity> = dao.allMealPlan()
    suspend fun targetsOnce(): GlucoseTargetsEntity? = dao.targetsOnce()
    suspend fun syncStamp(name: String): String = dao.syncState(name)?.lastSyncedAt.orEmpty()

    suspend fun setSyncState(name: String, at: String) {
        dao.upsertSyncState(SyncStateEntity(name, at))
    }

    suspend fun replaceGlucose(items: List<GlucoseEntryEntity>) {
        dao.clearGlucose()
        items.forEach { dao.upsertGlucose(it) }
    }

    suspend fun replaceMedications(items: List<MedicationEntity>) {
        dao.clearMedications()
        items.forEach { dao.upsertMedication(it) }
    }

    suspend fun replaceFood(items: List<FoodLogEntryEntity>) {
        dao.clearFood()
        items.forEach { dao.upsertFood(it) }
    }

    suspend fun replaceReminders(items: List<ReminderEntity>) {
        dao.clearReminders()
        items.forEach { dao.upsertReminder(it) }
    }

    // ── Import / export (same top-level keys as the web app) ──
    suspend fun exportJson(): String {
        val data = JsonObject().apply {
            add("diabetes-app-entries", gson.toJsonTree(dao.allGlucose()))
            add("diabetes-app-medications", gson.toJsonTree(dao.allMedications()))
            add("diabetes-app-food-log", gson.toJsonTree(dao.allFood()))
            val profileValue = dao.profileOnce()
            add("diabetes-app-profile", if (profileValue == null) JsonNull.INSTANCE else gson.toJsonTree(profileValue))
            add("diabetes-app-reminders", gson.toJsonTree(dao.allReminders()))
            add("glucora-glucose-targets", gson.toJsonTree(dao.targetsOnce() ?: GlucoseTargetsEntity()))
            val adherenceMap = JsonObject()
            dao.allAdherence().forEach { value ->
                adherenceMap.add(
                    value.doseKey,
                    gson.toJsonTree(mapOf("status" to value.status, "at" to value.at)),
                )
            }
            add("diabetes-app-med-adherence", adherenceMap)
        }

        val email = try {
            FirebaseAuth.getInstance().currentUser?.email
        } catch (e: Exception) {
            null
        }
        return JsonObject().apply {
            addProperty("version", "1.0.0")
            addProperty("exportedAt", nowIso())
            if (email == null) add("userEmail", JsonNull.INSTANCE) else addProperty("userEmail", email)
            add("data", data)
        }.toString()
    }

    /** Restores the known web keys and returns how many were applied. */
    suspend fun importJson(json: String): Result<Int> = runCatching {
        val root = JsonParser.parseString(json).asJsonObject
        val data = root.getAsJsonObject("data")
            ?: throw IllegalArgumentException("El archivo no es un export válido de Glucora.")
        var restored = 0

        data.get("diabetes-app-entries")?.let { element ->
            val type = object : TypeToken<List<GlucoseEntryEntity>>() {}.type
            val items: List<GlucoseEntryEntity> = gson.fromJson(element, type)
            dao.clearGlucose()
            items.forEach { dao.upsertGlucose(it.copy(updatedAt = it.updatedAt ?: nowIso())) }
            restored++
        }
        data.get("diabetes-app-medications")?.let { element ->
            val type = object : TypeToken<List<MedicationEntity>>() {}.type
            val items: List<MedicationEntity> = gson.fromJson(element, type)
            dao.clearMedications()
            items.forEach { dao.upsertMedication(it.copy(updatedAt = it.updatedAt ?: nowIso())) }
            restored++
        }
        data.get("diabetes-app-food-log")?.let { element ->
            val type = object : TypeToken<List<FoodLogEntryEntity>>() {}.type
            val items: List<FoodLogEntryEntity> = gson.fromJson(element, type)
            dao.clearFood()
            items.forEach { dao.upsertFood(it.copy(updatedAt = it.updatedAt ?: nowIso())) }
            restored++
        }
        data.get("diabetes-app-reminders")?.let { element ->
            val type = object : TypeToken<List<ReminderEntity>>() {}.type
            val items: List<ReminderEntity> = gson.fromJson(element, type)
            dao.clearReminders()
            items.forEach { dao.upsertReminder(it.copy(updatedAt = it.updatedAt ?: nowIso())) }
            restored++
        }
        data.get("diabetes-app-profile")?.let { element ->
            if (!element.isJsonNull) {
                val value: UserProfileEntity = gson.fromJson(element, UserProfileEntity::class.java)
                dao.upsertProfile(value.copy(id = "profile", updatedAt = value.updatedAt ?: nowIso()))
                restored++
            }
        }
        data.get("glucora-glucose-targets")?.let { element ->
            if (!element.isJsonNull) {
                val value: GlucoseTargetsEntity = gson.fromJson(element, GlucoseTargetsEntity::class.java)
                dao.upsertTargets(value.copy(id = "targets", updatedAt = value.updatedAt ?: nowIso()))
                restored++
            }
        }
        data.get("diabetes-app-med-adherence")?.let { element ->
            if (element.isJsonObject) {
                val type = object : TypeToken<Map<String, AdherenceValue>>() {}.type
                val values: Map<String, AdherenceValue> = gson.fromJson(element, type)
                dao.clearAdherence()
                values.forEach { (key, value) ->
                    dao.upsertAdherence(
                        DoseAdherenceEntity(
                            doseKey = key,
                            status = value.status,
                            at = value.at,
                            updatedAt = value.at,
                        )
                    )
                }
                restored++
            }
        }

        if (restored == 0) throw IllegalArgumentException("El export no contiene datos de Glucora.")
        afterWrite()
        restored
    }

    private suspend fun afterWrite() {
        scheduleSync()
    }

    private fun scheduleSync() {
        try {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueue(request)
        } catch (e: Exception) {
            // Local mode must keep working if WorkManager cannot be reached.
        }
    }
}
