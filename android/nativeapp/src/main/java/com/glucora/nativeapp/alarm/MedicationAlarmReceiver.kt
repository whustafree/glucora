package com.glucora.nativeapp.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class MedicationAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        MedicationAlarmScheduler.ensureChannel(context)
        val name = intent.getStringExtra("med_name") ?: "Medicamento"
        val dosage = intent.getStringExtra("med_dosage").orEmpty()
        val id = intent.getIntExtra("notification_id", 1)

        val notification = NotificationCompat.Builder(context, MedicationAlarmScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("💊 $name")
            .setContentText(if (dosage.isBlank()) "Es hora de tu dosis" else "Toma $dosage")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS was not granted; the dose is still recorded in the UI.
        }
    }
}
