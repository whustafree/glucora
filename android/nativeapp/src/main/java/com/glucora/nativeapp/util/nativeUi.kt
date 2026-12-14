package com.glucora.nativeapp.util

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.glucora.nativeapp.AppContainer
import com.glucora.nativeapp.alarm.MedicationAlarmScheduler
import com.glucora.nativeapp.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Kotlin companion of the web `utils/nativeUi.ts` bridge for the standalone
 * Compose app. Everything is best-effort: a missing widget, denied notification
 * permission or uninitialised container never breaks the UI.
 */

const val DEFAULT_DOSE_NOTIFICATION_ID = 2001

private const val WIDGET_PREFS = "GlucoraWidgetPrefs"
private const val KEY_LAST_GLUCOSE = "last_glucose"
private const val KEY_NEXT_DOSE = "next_dose"
private const val ACTION_DOSE_TAKEN = "com.glucora.native.DOSE_TAKEN"
private const val EXTRA_DOSE_KEY = "dose_key"
private const val EXTRA_NOTIFICATION_ID = "notification_id"

/** Publishes the two widget lines. Blank values are passed through verbatim. */
fun updateNativeWidget(glucose: String, nextDose: String) {
    runCatching {
        val context = AppContainer.appContext
        context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAST_GLUCOSE, glucose)
            .putString(KEY_NEXT_DOSE, nextDose)
            .apply()
    }
}

/** Shows (or refreshes, for the same id) the persistent dose notification. */
fun updateDoseNotification(
    title: String,
    body: String,
    dose: String,
    doseKey: String? = null,
    notificationId: Int = DEFAULT_DOSE_NOTIFICATION_ID,
) {
    val context = runCatching { AppContainer.appContext }.getOrNull() ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        return
    }

    runCatching {
        MedicationAlarmScheduler.ensureChannel(context)
        registerDoseTakenReceiver(context)

        val taken = Intent(ACTION_DOSE_TAKEN).setPackage(context.packageName).apply {
            if (!doseKey.isNullOrBlank()) putExtra(EXTRA_DOSE_KEY, doseKey)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val takenIntent = PendingIntent.getBroadcast(context, notificationId, taken, flags)

        val open = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val openIntent = PendingIntent.getActivity(context, notificationId, open, flags)

        val text = if (body.isBlank()) dose else body
        val notification = NotificationCompat.Builder(context, MedicationAlarmScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_save, "Tomada", takenIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}

private object DoseUiLock

@Volatile
private var doseReceiverRegistered = false

/** Dynamic receiver keeps the "Tomada" action reachable without manifest changes. */
private fun registerDoseTakenReceiver(context: Context) {
    if (doseReceiverRegistered) return
    synchronized(DoseUiLock) {
        if (doseReceiverRegistered) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val key = intent.getStringExtra(EXTRA_DOSE_KEY)
                if (!key.isNullOrBlank()) {
                    CoroutineScope(Dispatchers.IO).launch {
                        runCatching { AppContainer.repository.markDose(key, "taken") }
                    }
                }
                runCatching {
                    NotificationManagerCompat.from(ctx).cancel(
                        intent.getIntExtra(EXTRA_NOTIFICATION_ID, DEFAULT_DOSE_NOTIFICATION_ID)
                    )
                }
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                context.applicationContext,
                receiver,
                IntentFilter(ACTION_DOSE_TAKEN),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            doseReceiverRegistered = true
        }
    }
}
