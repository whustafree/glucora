package com.glucora.nativeapp.data

import android.content.Context
import android.util.Base64
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonNull
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.google.gson.reflect.TypeToken
import com.glucora.nativeapp.util.nowIso
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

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
    private val settings = SettingsRepository(context)

    /**
     * Web-only keys have no native table. Their last imported value is kept
     * verbatim so a native export can round-trip them to the web app without
     * overwriting settings with empty placeholders.
     */
    private val webPrefs = context.getSharedPreferences("glucora_web_settings", Context.MODE_PRIVATE)

    companion object {
        /** Mirrors the web activity log cap in src/utils/activityLog.ts. */
        private const val MAX_ACTIVITY_EVENTS = 50

        /** Mirrors src/utils/dataExport.ts STORAGE_KEYS (authoritative web set). */
        private val OPAQUE_KEYS = listOf(
            "diabetes-app-notifications",
            "diabetes-app-activity-log",
            "diabetes-app-user-role",
            "diabetes-app-role-changed",
            "fcm-push-enabled",
            "diabetes-app-notif-preferences",
            "diabetes-app-app-lock-pin",
            "diabetes-app-offline-queue",
        )
    }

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
    val notificationEvents: Flow<List<NotificationEventEntity>> = dao.observeNotificationEvents()
    val activityEvents: Flow<List<ActivityEventEntity>> = dao.observeActivityEvents()
    val reminderStatuses: Flow<List<ReminderStatusEntity>> = dao.observeReminderStatuses()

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

    // ── Local notification / activity history (no cloud sync) ──

    /** Records an in-app notification event for the Notifications screen. */
    suspend fun recordNotification(title: String, body: String) {
        dao.upsertNotificationEvent(
            NotificationEventEntity(
                id = UUID.randomUUID().toString(),
                title = title,
                body = body,
                timestamp = nowIso(),
                read = false,
            )
        )
    }

    /**
     * Convenience hook for the dose alarm path: other screens/receivers can call
     * this whenever a dose reminder is shown so it also appears in the in-app list.
     */
    suspend fun recordDoseNotification(medName: String, dosage: String) {
        val body = if (dosage.isBlank()) "Es hora de tu dosis" else "Toma $dosage"
        recordNotification("💊 $medName", body)
    }

    suspend fun markAllNotificationsRead() = dao.markAllNotificationsRead()

    suspend fun clearNotifications() = dao.clearNotifications()

    /** Adds an activity event, keeping at most 50 rows like the web app. */
    suspend fun addActivity(type: String, label: String, detail: String? = null) {
        dao.upsertActivityEvent(
            ActivityEventEntity(
                id = UUID.randomUUID().toString(),
                type = type,
                label = label,
                detail = detail,
                timestamp = nowIso(),
            )
        )
        val overflow = dao.allActivityEvents().drop(MAX_ACTIVITY_EVENTS)
        overflow.forEach { dao.deleteActivityEvent(it) }
    }

    suspend fun clearActivity() = dao.clearActivityEvents()

    /** Local calendar day key used by the reminder "done today" toggle. */
    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    fun isReminderDoneToday(status: ReminderStatusEntity): Boolean = status.doneOn == todayKey()

    suspend fun setReminderDone(reminderId: String, done: Boolean) {
        val current = dao.reminderStatus(reminderId) ?: ReminderStatusEntity(reminderId)
        dao.upsertReminderStatus(
            current.copy(doneOn = if (done) todayKey() else null, updatedAt = nowIso())
        )
    }

    suspend fun markReminderFired(reminderId: String) {
        val current = dao.reminderStatus(reminderId) ?: ReminderStatusEntity(reminderId)
        dao.upsertReminderStatus(current.copy(lastFiredAt = nowIso(), updatedAt = nowIso()))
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

    /** Reads a scalar web setting, tolerating JSON strings/numbers/booleans. */
    private fun primitiveText(element: JsonElement?): String? =
        element?.takeIf { it.isJsonPrimitive }?.asString

    /** Emits a remembered web value, or a shape-valid neutral default. */
    private fun JsonObject.addStoredOr(key: String, fallback: JsonElement) {
        val stored = webPrefs.getString(key, null)
        if (!stored.isNullOrBlank()) {
            val parsed = runCatching { JsonParser.parseString(stored) }.getOrNull()
            if (parsed != null && !parsed.isJsonNull) {
                add(key, parsed)
                return
            }
        }
        add(key, fallback)
    }

    /** Converts a locally cached meal photo into the web `photo` data URL. */
    private fun foodForExport(entry: FoodLogEntryEntity): JsonObject {
        val obj = gson.toJsonTree(entry).asJsonObject
        val path = entry.photoPath
        if (!path.isNullOrBlank()) {
            try {
                val file = File(path)
                if (file.exists() && file.length() > 0) {
                    val encoded = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                    obj.addProperty("photo", "data:image/jpeg;base64,$encoded")
                }
            } catch (_: Exception) {
                // A missing/unreadable cached photo must not break the export.
            }
        }
        return obj
    }

    /** Writes an imported `photo` data URL into cacheDir/meal_photos. */
    private fun photoPathFromDataUrl(dataUrl: String): String? {
        if (!dataUrl.startsWith("data:image/")) return null
        val comma = dataUrl.indexOf(',')
        if (comma < 0) return null
        val bytes = try {
            Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (bytes.isEmpty()) return null
        return try {
            val dir = File(context.cacheDir, "meal_photos").apply { if (!exists()) mkdirs() }
            val file = File(dir, "meal_${UUID.randomUUID()}.jpg")
            file.writeBytes(bytes)
            file.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    suspend fun exportJson(): String {
        val foodArray = JsonArray()
        dao.allFood().forEach { foodArray.add(foodForExport(it)) }

        val data = JsonObject().apply {
            add("diabetes-app-entries", gson.toJsonTree(dao.allGlucose()))
            add("diabetes-app-medications", gson.toJsonTree(dao.allMedications()))
            add("diabetes-app-food-log", foodArray)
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

            // Native equivalents of web UI settings (web value shapes).
            addProperty("diabetes-app-theme", settings.theme.first())
            addProperty("diabetes-app-language", settings.language.first())
            addProperty(
                "diabetes-app-glucose-unit",
                if (settings.unit.first() == "mmol") "mmol/L" else "mg/dL",
            )
            addProperty("diabetes-app-biometric-lock", if (settings.biometricLock.first()) "1" else "")

            // Web-only keys: preserve an earlier imported value, otherwise emit
            // a neutral value with the shape expected by the web importer.
            addStoredOr("diabetes-app-app-lock-pin", JsonPrimitive(""))
            addStoredOr("diabetes-app-offline-queue", JsonArray())
            addStoredOr("diabetes-app-notifications", JsonArray())
            addStoredOr("diabetes-app-activity-log", JsonArray())
            addStoredOr("diabetes-app-user-role", JsonPrimitive(""))
            addStoredOr("diabetes-app-role-changed", JsonPrimitive(0))
            addStoredOr("fcm-push-enabled", JsonPrimitive(false))
            addStoredOr("diabetes-app-notif-preferences", JsonObject())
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

    /**
     * Restores known web keys as a MERGE: rows are upserted by id and nothing is
     * cleared, so a partial export never deletes local data.
     */
    suspend fun importJson(json: String): Result<Int> = runCatching {
        val root = JsonParser.parseString(json).asJsonObject
        val data = root.getAsJsonObject("data")
            ?: throw IllegalArgumentException("El archivo no es un export válido de Glucora.")
        var restored = 0

        data.get("diabetes-app-entries")?.takeIf { it.isJsonArray }?.let { element ->
            val type = object : TypeToken<List<GlucoseEntryEntity>>() {}.type
            val items: List<GlucoseEntryEntity> = gson.fromJson(element, type)
            items.forEach { dao.upsertGlucose(it.copy(updatedAt = it.updatedAt ?: nowIso())) }
            restored++
        }
        data.get("diabetes-app-medications")?.takeIf { it.isJsonArray }?.let { element ->
            val type = object : TypeToken<List<MedicationEntity>>() {}.type
            val items: List<MedicationEntity> = gson.fromJson(element, type)
            items.forEach { dao.upsertMedication(it.copy(updatedAt = it.updatedAt ?: nowIso())) }
            restored++
        }
        data.get("diabetes-app-food-log")?.takeIf { it.isJsonArray }?.let { element ->
            val array = element.asJsonArray
            val type = object : TypeToken<MutableList<FoodLogEntryEntity>>() {}.type
            val items: MutableList<FoodLogEntryEntity> = gson.fromJson(array, type)
            array.forEachIndexed { index, jsonElement ->
                if (index >= items.size || !jsonElement.isJsonObject) return@forEachIndexed
                val dataUrl = primitiveText(jsonElement.asJsonObject.get("photo"))
                if (!dataUrl.isNullOrBlank()) {
                    photoPathFromDataUrl(dataUrl)?.let { path ->
                        items[index] = items[index].copy(photoPath = path)
                    }
                }
            }
            items.forEach { dao.upsertFood(it.copy(updatedAt = it.updatedAt ?: nowIso())) }
            restored++
        }
        data.get("diabetes-app-reminders")?.takeIf { it.isJsonArray }?.let { element ->
            val type = object : TypeToken<List<ReminderEntity>>() {}.type
            val items: List<ReminderEntity> = gson.fromJson(element, type)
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

        primitiveText(data.get("diabetes-app-theme"))?.let { value ->
            if (value in setOf("system", "light", "dark", "contrast")) {
                settings.setTheme(value)
                restored++
            }
        }
        primitiveText(data.get("diabetes-app-language"))?.let { value ->
            if (value in setOf("es", "en")) {
                settings.setLanguage(value)
                restored++
            }
        }
        primitiveText(data.get("diabetes-app-glucose-unit"))?.let { value ->
            val normalized = when (value) {
                "mmol", "mmol/L" -> "mmol"
                "mgdl", "mg/dL" -> "mgdl"
                else -> null
            }
            if (normalized != null) {
                settings.setUnit(normalized)
                restored++
            }
        }
        primitiveText(data.get("diabetes-app-biometric-lock"))?.let { value ->
            settings.setBiometricLock(value == "1" || value.equals("true", ignoreCase = true))
            restored++
        }

        OPAQUE_KEYS.forEach { key ->
            data.get(key)?.let { element ->
                if (!element.isJsonNull) {
                    webPrefs.edit().putString(key, element.toString()).apply()
                    restored++
                }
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
