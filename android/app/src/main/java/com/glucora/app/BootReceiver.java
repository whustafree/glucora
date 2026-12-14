package com.glucora.app;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.UserManager;
import android.util.Log;

/**
 * Reboot safety net for medication alarms.
 *
 * IMPORTANT — what is and is not possible from native code here:
 *  - The medication alarm *definitions* live in WebView localStorage
 *    (see src/utils/medicationAlarms.ts, key "diabetes-app-medications" and
 *    "diabetes-app-medication-alarm-ids"). A plain Android BroadcastReceiver
 *    cannot read WebView localStorage and cannot import TypeScript, so it
 *    cannot recompute the rolling 28-day dose window itself.
 *  - What IS persisted natively is the Capacitor LocalNotifications schedule,
 *    in SharedPreferences "NOTIFICATION_STORE". The plugin's own
 *    LocalNotificationRestoreReceiver already re-arms those exact alarms on
 *    BOOT_COMPLETED / LOCKED_BOOT_COMPLETED. That is the primary mechanism.
 *  - This receiver reads that persisted store and, only when it contains
 *    alarms, asks the web layer to refresh the schedule by bringing the app
 *    forward. On app start, initNotificationScheduler() (src/utils/
 *    notificationScheduler.ts) calls scheduleMedicationAlarms() so a fresh
 *    28-day window is computed from localStorage. This is best-effort:
 *    Android 10+ may block activity launches from the background, in which
 *    case the plugin restore still covers the already-persisted alarms and
 *    the next normal app open performs the refresh.
 *
 * Deliberately NOT directBootAware: before the first unlock localStorage is
 * unavailable, so there is nothing useful the web layer could do yet.
 */
public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "GlucoraBootReceiver";
    /** SharedPreferences file used by @capacitor/local-notifications. */
    private static final String PLUGIN_STORE = "NOTIFICATION_STORE";
    private static final int REFRESH_REQUEST_CODE = 1001;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;

        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !"android.intent.action.QUICKBOOT_POWERON".equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }

        try {
            UserManager userManager =
                    (UserManager) context.getSystemService(Context.USER_SERVICE);
            if (userManager != null && !userManager.isUserUnlocked()) return;

            // Read the persisted alarm data (the plugin's saved notifications).
            // If there are none, there is nothing to refresh — avoid opening the UI.
            boolean hasPersistedAlarms = false;
            try {
                hasPersistedAlarms = !context
                        .getSharedPreferences(PLUGIN_STORE, Context.MODE_PRIVATE)
                        .getAll()
                        .isEmpty();
            } catch (Exception ignored) {
                hasPersistedAlarms = false;
            }
            if (!hasPersistedAlarms) return;

            Intent launch = new Intent(context, MainActivity.class);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pending = PendingIntent.getActivity(
                    context,
                    REFRESH_REQUEST_CODE,
                    launch,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            pending.send();
            Log.i(TAG, "Persisted alarms found; requested web-layer schedule refresh.");
        } catch (Exception error) {
            // Background activity launch restrictions can reject this on some
            // Android versions. Never crash the boot path; the plugin restore
            // and the next app open remain as fallbacks.
            Log.w(TAG, "Could not request alarm refresh after boot", error);
        }
    }
}
