package com.glucora.app;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import android.widget.DatePicker;
import android.widget.TimePicker;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.util.Calendar;
import java.util.Locale;

/**
 * Puente nativo de UI para Glucora (NW-1..NW-5).
 *
 * No sustituye al flujo de @capacitor/local-notifications: es una UI companion
 * opcional que la capa web puede usar para (1) publicar datos en el widget,
 * (2) mantener una notificacion persistente con accion "Tomada", (3) pedir
 * fechas/horas con los pickers del sistema y (4) exponer dimens de
 * tablet/landscape como variables CSS.
 */
@CapacitorPlugin(name = "NativeUi")
public class NativeUiPlugin extends Plugin {

    private static final String TAG = "GlucoraNativeUi";

    private static final String CHANNEL_ID = "glucora_dose";
    private static final String DOSE_TAKEN_EVENT = "doseTaken";

    public static final int DEFAULT_DOSE_NOTIFICATION_ID = 2001;

    /** Instancia viva para reenviar el evento de la accion "Tomada" al web layer. */
    private static volatile NativeUiPlugin activeInstance;

    @Override
    public void load() {
        super.load();
        activeInstance = this;
    }

    @Override
    protected void handleOnDestroy() {
        activeInstance = null;
        super.handleOnDestroy();
    }

    /* ------------------------------------------------------------------ */
    /* NW-1: widget de pantalla principal                                  */
    /* ------------------------------------------------------------------ */

    /**
     * Escribe "ultima glucosa" y "proxima dosis" en SharedPreferences y pide
     * repintar todas las instancias del widget. Sin red y sin dependencias.
     */
    @PluginMethod
    public void updateWidget(PluginCall call) {
        String glucose = call.getString("glucose", "");
        String nextDose = call.getString("nextDose", "");
        try {
            Context context = getContext();
            context.getSharedPreferences(GlucoraWidgetProvider.PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(GlucoraWidgetProvider.KEY_LAST_GLUCOSE, safe(glucose))
                    .putString(GlucoraWidgetProvider.KEY_NEXT_DOSE, safe(nextDose))
                    .apply();
            GlucoraWidgetProvider.updateAllWidgets(context);
            JSObject ret = new JSObject();
            ret.put("ok", true);
            call.resolve(ret);
        } catch (Exception error) {
            Log.w(TAG, "Could not persist widget data", error);
            call.reject("WIDGET_UPDATE_FAILED", error.getMessage());
        }
    }

    /* ------------------------------------------------------------------ */
    /* NW-2: notificacion persistente con accion "Tomada"                  */
    /* ------------------------------------------------------------------ */

    /** Muestra (o actualiza, al repetir el mismo id) la notificacion de dosis. */
    @PluginMethod
    public void showDoseNotification(PluginCall call) {
        if (!canPostNotifications()) {
            call.reject("POST_NOTIFICATIONS_DENIED",
                    "El usuario no ha concedido permiso de notificaciones");
            return;
        }

        Context context = getContext();
        int id = call.getInt("notificationId", DEFAULT_DOSE_NOTIFICATION_ID);
        String title = call.getString("title", context.getString(R.string.notification_dose_title));
        String dose = safe(call.getString("dose", ""));
        String body = call.getString("body",
                dose.isEmpty() ? context.getString(R.string.notification_dose_body) : dose);
        final int notificationId = id;

        try {
            createDoseChannel(context);

            Intent open = new Intent(context, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent contentIntent = PendingIntent.getActivity(
                    context,
                    notificationId,
                    open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Intent taken = new Intent(context, DoseActionReceiver.class);
            taken.setAction(DoseActionReceiver.ACTION_DOSE_TAKEN);
            taken.putExtra(DoseActionReceiver.EXTRA_NOTIFICATION_ID, notificationId);
            PendingIntent takenIntent = PendingIntent.getBroadcast(
                    context,
                    notificationId,
                    taken,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            NotificationCompat.Action action = new NotificationCompat.Action.Builder(
                    R.drawable.ic_glucora_notification,
                    context.getString(R.string.notification_action_taken),
                    takenIntent)
                    .build();

            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_glucora_notification)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                    .setContentIntent(contentIntent)
                    .addAction(action)
                    .setOngoing(true)
                    .setAutoCancel(false)
                    .setOnlyAlertOnce(true)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setPriority(NotificationCompat.PRIORITY_LOW);

            NotificationManagerCompat.from(context).notify(notificationId, builder.build());
            JSObject ret = new JSObject();
            ret.put("ok", true);
            ret.put("notificationId", notificationId);
            call.resolve(ret);
        } catch (Exception error) {
            Log.w(TAG, "Could not show dose notification", error);
            call.reject("NOTIFICATION_FAILED", error.getMessage());
        }
    }

    /** Retira la notificacion de dosis (id por defecto si no se indica). */
    @PluginMethod
    public void dismissDoseNotification(PluginCall call) {
        try {
            int id = call.getInt("notificationId", DEFAULT_DOSE_NOTIFICATION_ID);
            NotificationManagerCompat.from(getContext()).cancel(id);
            JSObject ret = new JSObject();
            ret.put("ok", true);
            call.resolve(ret);
        } catch (Exception error) {
            Log.w(TAG, "Could not dismiss dose notification", error);
            call.reject("NOTIFICATION_DISMISS_FAILED", error.getMessage());
        }
    }

    /** Reenvia el evento JS cuando el usuario pulsa "Tomada" en la notificacion. */
    static void notifyDoseTaken(int notificationId) {
        NativeUiPlugin plugin = activeInstance;
        if (plugin == null) return;
        try {
            JSObject data = new JSObject();
            data.put("notificationId", notificationId);
            plugin.notifyListeners(DOSE_TAKEN_EVENT, data);
        } catch (Exception ignored) {
            // La app puede estar cerrada; no hay nada que notificar al web layer.
        }
    }

    private boolean canPostNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true;
        return ContextCompat.checkSelfPermission(getContext(), Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void createDoseChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_dose),
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(context.getString(R.string.notification_channel_dose_description));
        manager.createNotificationChannel(channel);
    }

    /* ------------------------------------------------------------------ */
    /* NW-4: pickers nativos de fecha/hora                                 */
    /* ------------------------------------------------------------------ */

    /** Abre DatePickerDialog y resuelve con ISO "yyyy-MM-dd" (o rechaza si cancela). */
    @PluginMethod
    public void pickDate(PluginCall call) {
        Calendar now = Calendar.getInstance();
        int year = call.getInt("year", now.get(Calendar.YEAR));
        int month = call.getInt("month", now.get(Calendar.MONTH) + 1); // JS: 1..12
        int day = call.getInt("day", now.get(Calendar.DAY_OF_MONTH));

        final int fYear = year;
        final int fMonth = Math.max(1, Math.min(12, month)) - 1; // Android: 0..11
        Calendar probe = Calendar.getInstance();
        probe.set(fYear, fMonth, 1);
        final int fDay = Math.max(1, Math.min(day, probe.getActualMaximum(Calendar.DAY_OF_MONTH)));

        if (getActivity() == null) {
            call.reject("NO_ACTIVITY", "El selector requiere la actividad en primer plano");
            return;
        }
        call.setKeepAlive(true);
        getActivity().runOnUiThread(() -> {
            try {
                DatePickerDialog dialog = new DatePickerDialog(
                        getActivity(),
                        (DatePicker view, int y, int m, int d) -> {
                            String iso = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d);
                            JSObject ret = new JSObject();
                            ret.put("value", iso);
                            call.resolve(ret);
                        },
                        fYear,
                        fMonth,
                        fDay);
                dialog.setOnCancelListener(d -> call.reject("CANCELLED", "Selector cancelado"));
                dialog.show();
            } catch (Exception error) {
                call.reject("DATE_PICKER_FAILED", error.getMessage());
            }
        });
    }

    /** Abre TimePickerDialog y resuelve con ISO "HH:mm" (o rechaza si cancela). */
    @PluginMethod
    public void pickTime(PluginCall call) {
        Calendar now = Calendar.getInstance();
        int hour = Math.max(0, Math.min(23, call.getInt("hour", now.get(Calendar.HOUR_OF_DAY))));
        int minute = Math.max(0, Math.min(59, call.getInt("minute", now.get(Calendar.MINUTE))));
        final boolean is24Hour = call.getBoolean("is24Hour", true);

        if (getActivity() == null) {
            call.reject("NO_ACTIVITY", "El selector requiere la actividad en primer plano");
            return;
        }
        call.setKeepAlive(true);
        getActivity().runOnUiThread(() -> {
            try {
                TimePickerDialog dialog = new TimePickerDialog(
                        getActivity(),
                        (TimePicker view, int h, int m) -> {
                            String iso = String.format(Locale.US, "%02d:%02d", h, m);
                            JSObject ret = new JSObject();
                            ret.put("value", iso);
                            call.resolve(ret);
                        },
                        hour,
                        minute,
                        is24Hour);
                dialog.setOnCancelListener(d -> call.reject("CANCELLED", "Selector cancelado"));
                dialog.show();
            } catch (Exception error) {
                call.reject("TIME_PICKER_FAILED", error.getMessage());
            }
        });
    }

    /* ------------------------------------------------------------------ */
    /* NW-5: dimens de tablet / landscape -> CSS custom properties         */
    /* ------------------------------------------------------------------ */

    /**
     * Devuelve los dimens de res/values/, res/values-sw600dp y res/values-land
     * ya seleccionados por Android, en unidades CSS px (1dp ~ 1css px). La capa
     * web los inyecta como variables --glucora-*; ver nativeUi.ts.
     */
    @PluginMethod
    public void getLayoutDimens(PluginCall call) {
        try {
            Context context = getContext();
            float density = context.getResources().getDisplayMetrics().density;
            if (density <= 0f) density = 1f;
            JSObject ret = new JSObject();
            ret.put("contentPadding", toCssPx(context.getResources()
                    .getDimension(R.dimen.glucora_content_padding), density));
            ret.put("cardGap", toCssPx(context.getResources()
                    .getDimension(R.dimen.glucora_card_gap), density));
            ret.put("maxContentWidth", toCssPx(context.getResources()
                    .getDimension(R.dimen.glucora_max_content_width), density));
            call.resolve(ret);
        } catch (Exception error) {
            Log.w(TAG, "Could not read layout dimens", error);
            call.reject("LAYOUT_DIMENS_FAILED", error.getMessage());
        }
    }

    private static String toCssPx(float px, float density) {
        return String.format(Locale.US, "%.0fpx", px / density);
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
