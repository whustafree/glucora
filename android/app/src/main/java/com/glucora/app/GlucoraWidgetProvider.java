package com.glucora.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;
import android.widget.RemoteViews;

/**
 * Inicio de Glucora en la pantalla principal del dispositivo.
 *
 * El widget es puramente declarativo: no hace red ni consulta la base de datos.
 * La capa web escribe los dos textos en SharedPreferences a traves del plugin
 * nativo (NativeUiPlugin.updateWidget) y este proveedor solo los pinta cuando
 * el sistema (o el propio plugin) pide una actualizacion.
 */
public class GlucoraWidgetProvider extends AppWidgetProvider {

    private static final String TAG = "GlucoraWidget";

    /** Debe coincidir con NativeUiPlugin.PREFS_NAME. */
    public static final String PREFS_NAME = "GlucoraWidgetPrefs";
    public static final String KEY_LAST_GLUCOSE = "last_glucose";
    public static final String KEY_NEXT_DOSE = "next_dose";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        super.onUpdate(context, appWidgetManager, appWidgetIds);
        updateAllWidgets(context);
    }

    /**
     * Repinta todas las instancias del widget. Lo llama el plugin justo despues
     * de guardar los valores para que el cambio sea inmediato (updatePeriodMillis
     * es 0: no queremos sondeos periodicos del sistema).
     */
    public static void updateAllWidgets(Context context) {
        if (context == null) return;
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            if (manager == null) return;
            int[] ids = manager.getAppWidgetIds(
                    new ComponentName(context, GlucoraWidgetProvider.class));
            if (ids == null || ids.length == 0) return;
            manager.updateAppWidget(ids, buildViews(context));
        } catch (Exception error) {
            // Un widget nunca debe tumbar la app: simplemente se queda con el
            // ultimo estado pintado y se reintentara en el proximo evento.
            Log.w(TAG, "Could not update Glucora widget", error);
        }
    }

    private static RemoteViews buildViews(Context context) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_glucora);

        String placeholder = context.getString(R.string.widget_placeholder);
        views.setTextViewText(R.id.widget_glucose_value,
                readValue(context, KEY_LAST_GLUCOSE, placeholder));
        views.setTextViewText(R.id.widget_next_dose_value,
                readValue(context, KEY_NEXT_DOSE, placeholder));

        // Tocar el widget abre la app; FLAG_IMMUTABLE es obligatorio desde API 23+/31.
        Intent open = new Intent(context, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending = PendingIntent.getActivity(
                context,
                0,
                open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, pending);
        return views;
    }

    private static String readValue(Context context, String key, String placeholder) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String value = prefs.getString(key, "");
            if (value == null || value.trim().isEmpty()) return placeholder;
            return value;
        } catch (Exception ignored) {
            return placeholder;
        }
    }
}
