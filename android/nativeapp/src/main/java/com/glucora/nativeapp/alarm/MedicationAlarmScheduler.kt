package com.glucora.nativeapp.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.glucora.nativeapp.AppContainer
import com.glucora.nativeapp.util.isoOf
import com.glucora.nativeapp.util.safeRequestCode
import com.glucora.nativeapp.util.upcomingDoses
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

object MedicationAlarmScheduler {

    const val CHANNEL_ID = "glucora_dose"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Recordatorios de medicamentos",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = "Avisos de dosis de medicamentos" }
        manager.createNotificationChannel(channel)
    }

    /** Re-arms the rolling dose window from the Room database. */
    suspend fun reschedule(context: Context) = withContext(Dispatchers.IO) {
        ensureChannel(context)
        val meds = AppContainer.database.dao().observeMedications().first()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return@withContext

        meds.forEach { med ->
            upcomingDoses(med, 28).forEachIndexed { index, dose ->
                val intent = Intent(context, MedicationAlarmReceiver::class.java).apply {
                    putExtra("med_name", med.name)
                    putExtra("med_dosage", med.dosage)
                    putExtra("dose_key", dose.key)
                    putExtra("notification_id", safeRequestCode(med.id, index))
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    safeRequestCode(med.id, index),
                    intent,
                    flags,
                )
                try {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        dose.doseAt,
                        pendingIntent,
                    )
                } catch (_: Exception) {
                    // Some OEMs block exact alarms; skip this dose.
                }
            }
        }
        // Keep the most recent window start visible for diagnostics.
        android.util.Log.d("GlucoraAlarms", "Window refreshed at ${isoOf(System.currentTimeMillis())} (${meds.size} meds)")
    }
}
