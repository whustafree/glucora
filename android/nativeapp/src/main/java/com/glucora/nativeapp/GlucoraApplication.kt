package com.glucora.nativeapp

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.glucora.nativeapp.data.SyncWorker
import com.glucora.nativeapp.messaging.GlucoraMessagingService
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import java.util.concurrent.TimeUnit

class GlucoraApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        initFirebase()
        GlucoraMessagingService.ensureChannel(this)
        schedulePeriodicSync()
    }

    /** There is no google-services.json: Firebase is configured from BuildConfig values. */
    private fun initFirebase() {
        if (FirebaseApp.getApps(this).isNotEmpty()) return
        val options = FirebaseOptions.Builder()
            .setApiKey(BuildConfig.FIREBASE_API_KEY)
            .setApplicationId(BuildConfig.FIREBASE_APP_ID)
            .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
            .setStorageBucket(BuildConfig.FIREBASE_STORAGE_BUCKET)
            .setGcmSenderId(BuildConfig.FIREBASE_MESSAGING_SENDER_ID)
            .build()
        FirebaseApp.initializeApp(this, options)
    }

    private fun schedulePeriodicSync() {
        try {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "glucora-sync",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        } catch (e: Exception) {
            // WorkManager may be unavailable in restricted environments; local mode still works.
        }
    }
}
