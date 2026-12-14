package com.glucora.nativeapp.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.glucora.nativeapp.AppContainer
import com.glucora.nativeapp.auth.AuthRepository
import com.glucora.nativeapp.util.nowIso
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Firestore sync using the same document layout as the web app:
 * users/{uid}/{collection}/all -> { items: [...], updatedAt: ISO }
 * Last write wins, comparing the ISO `updatedAt` strings.
 */
class SyncEngine(
    private val db: GlucoraDatabase,
    private val auth: AuthRepository,
    private val context: Context,
) {
    private val repo = GlucoraRepository(db, context)
    private val gson = Gson()

    /** In demo/local mode there is no uid, so sync is a successful no-op. */
    suspend fun syncNow(): Boolean {
        val uid = auth.currentUserId() ?: return true
        return withContext(Dispatchers.IO) {
            runCatching {
                syncCollection(
                    name = "glucose",
                    path = "glucose",
                    uid = uid,
                    items = repo.allGlucose(),
                    entityClass = GlucoseEntryEntity::class.java,
                    stamp = { it.updatedAt.orEmpty() },
                    applyRemote = { repo.replaceGlucose(it) },
                )
                syncCollection(
                    name = "medications",
                    path = "medications",
                    uid = uid,
                    items = repo.allMedications(),
                    entityClass = MedicationEntity::class.java,
                    stamp = { it.updatedAt.orEmpty() },
                    applyRemote = { repo.replaceMedications(it) },
                )
                syncCollection(
                    name = "foodlog",
                    path = "foodlog",
                    uid = uid,
                    items = repo.allFood(),
                    entityClass = FoodLogEntryEntity::class.java,
                    stamp = { it.updatedAt.orEmpty() },
                    applyRemote = { repo.replaceFood(it) },
                )
                syncCollection(
                    name = "profile",
                    path = "profile",
                    uid = uid,
                    items = listOfNotNull(repoProfile()),
                    entityClass = UserProfileEntity::class.java,
                    stamp = { it.updatedAt.orEmpty() },
                    applyRemote = { items -> items.firstOrNull()?.let { repo.saveProfileFromSync(it) } },
                )
                syncCollection(
                    name = "reminders",
                    path = "reminders",
                    uid = uid,
                    items = repo.allReminders(),
                    entityClass = ReminderEntity::class.java,
                    stamp = { it.updatedAt.orEmpty() },
                    applyRemote = { repo.replaceReminders(it) },
                )
                true
            }.getOrDefault(false)
        }
    }

    private suspend fun repoProfile(): UserProfileEntity? {
        val profile = db.dao().profileOnce()
        return profile ?: UserProfileEntity(updatedAt = "")
    }

    private suspend fun <T : Any> syncCollection(
        name: String,
        path: String,
        uid: String,
        items: List<T>,
        entityClass: Class<T>,
        stamp: (T) -> String,
        applyRemote: suspend (List<T>) -> Unit,
    ) {
        val fallback = repo.syncStamp(name)
        val localStamp = items.map(stamp).filter { it.isNotBlank() }.maxOrNull() ?: fallback
        val ref = FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid)
            .collection(path)
            .document("all")

        val snapshot = Tasks.await(ref.get())
        val remoteStamp = snapshot.getString("updatedAt").orEmpty()

        if (remoteStamp > localStamp && snapshot.contains("items")) {
            val raw = snapshot.get("items") as? List<*> ?: emptyList<Any?>()
            val parsed = raw.mapNotNull { value ->
                gson.fromJson(gson.toJson(value), entityClass)
            }
            applyRemote(parsed)
            repo.setSyncState(name, remoteStamp)
        } else {
            val pushStamp = if (localStamp.isBlank()) nowIso() else localStamp
            @Suppress("UNCHECKED_CAST")
            val maps: List<Map<String, Any?>> = items.map { item ->
                gson.fromJson(gson.toJson(item), Map::class.java) as Map<String, Any?>
            }
            val payload: Map<String, Any?> = mapOf("items" to maps, "updatedAt" to pushStamp)
            Tasks.await(ref.set(payload))
            repo.setSyncState(name, pushStamp)
        }
    }
}

/** WorkManager entry point for both one-shot and periodic sync. */
class SyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = try {
        val ok = AppContainer.syncEngine.syncNow()
        if (ok) Result.success() else Result.retry()
    } catch (e: Exception) {
        Result.retry()
    }
}

/** Avoids triggering a sync notification when applying remote data. */
private suspend fun GlucoraRepository.saveProfileFromSync(profile: UserProfileEntity) {
    // Upsert through a raw state update is not exposed; profile saves are cheap
    // and the extra sync request is deduplicated by WorkManager constraints.
    saveProfile(profile)
}
