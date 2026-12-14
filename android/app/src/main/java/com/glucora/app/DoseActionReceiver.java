package com.glucora.app;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Destinatario de la accion "Tomada" de la notificacion persistente de dosis.
 *
 * Trabaja en el proceso de la app (no es directBootAware): cancela la
 * notificacion, guarda la marca de tiempo y, si el web layer esta vivo,
 * reenvia el evento "doseTaken" a traves del plugin NativeUi. No toca la
 * programacion de alarmas de @capacitor/local-notifications.
 */
public class DoseActionReceiver extends BroadcastReceiver {

    private static final String TAG = "GlucoraDoseAction";

    public static final String ACTION_DOSE_TAKEN = "com.glucora.app.DOSE_TAKEN";
    public static final String EXTRA_NOTIFICATION_ID = "notificationId";
    public static final String PREFS_NAME = "GlucoraDosePrefs";
    public static final String KEY_LAST_DOSE_TAKEN_AT = "lastDoseTakenAt";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null || !ACTION_DOSE_TAKEN.equals(intent.getAction())) {
            return;
        }
        int id = intent.getIntExtra(EXTRA_NOTIFICATION_ID,
                NativeUiPlugin.DEFAULT_DOSE_NOTIFICATION_ID);
        try {
            NotificationManager manager =
                    (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) manager.cancel(id);

            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putLong(KEY_LAST_DOSE_TAKEN_AT, System.currentTimeMillis())
                    .apply();

            NativeUiPlugin.notifyDoseTaken(id);
            Log.i(TAG, "Dose marked as taken from notification (id=" + id + ")");
        } catch (Exception error) {
            // Nunca dejar que una accion de notificacion tumbe el proceso.
            Log.w(TAG, "Could not complete 'Tomada' action", error);
        }
    }
}
