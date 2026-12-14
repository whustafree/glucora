import {
  Capacitor,
  registerPlugin,
  type Plugin,
  type PluginListenerHandle,
} from '@capacitor/core';
import { Haptics, ImpactStyle, NotificationType } from '@capacitor/haptics';

/**
 * Puente JS del plugin nativo `NativeUi`
 * (android/app/src/main/java/com/glucora/app/NativeUiPlugin.java).
 *
 * Todo es best-effort: en web las funciones devuelven valores vacíos/false/null
 * y la UI sigue funcionando con los fallbacks CSS.
 *
 * WIRING DEL PADRE (no se edita CSS aquí):
 *   - Widget: al guardar una glucosa o una dosis, llamar
 *       void updateNativeWidget(glucoseLabel, nextDoseLabel)
 *     (p. ej. desde App.tsx cuando cambian `readings`/`medications`).
 *   - Notificación: al calcular la próxima dosis,
 *       void updateDoseNotification({ title, body, dose, notificationId })
 *     y al marcarla como tomada desde la web, void dismissDoseNotification(id).
 *     El botón nativo «Tomada» dispara `doseTaken`; suscribirse con
 *       const off = await onDoseTaken(id => marcarDosis(id));
 *   - Haptics: void hapticSuccess() / void hapticFailure() junto al feedback
 *     visual de guardado/error.
 *   - Fecha/hora: las funciones pickNativeDate / pickNativeTime devuelven
 *     'yyyy-MM-dd' / 'HH:mm' o null si se cancela o estamos en web.
 *   - Layout: void applyNativeLayoutVariables() una vez al arrancar en nativo.
 *     El CSS padre DEBE añadir (src/index.css):
 *       :root {
 *         --glucora-content-padding: 16px;
 *         --glucora-card-gap: 12px;
 *         --glucora-max-content-width: 640px;
 *       }
 *       .glucora-page { padding: var(--glucora-content-padding);
 *                       max-width: var(--glucora-max-content-width);
 *                       margin: 0 auto; }
 *       .glucora-card-list { display: grid; gap: var(--glucora-card-gap); }
 *     Los valores iniciales coinciden con res/values/dimens.xml; en tablet
 *     (values-sw600dp) y landscape (values-land) se sobreescriben desde Java.
 */

interface NativeUiPlugin extends Plugin {
  updateWidget(options: { glucose: string; nextDose: string }): Promise<{ ok: boolean }>;
  showDoseNotification(options: {
    title?: string;
    body?: string;
    dose?: string;
    notificationId?: number;
  }): Promise<{ ok: boolean; notificationId: number }>;
  dismissDoseNotification(options?: { notificationId?: number }): Promise<{ ok: boolean }>;
  pickDate(options?: NativeDateOptions): Promise<{ value: string }>;
  pickTime(options?: NativeTimeOptions): Promise<{ value: string }>;
  getLayoutDimens(): Promise<NativeLayoutDimens>;
}

export interface NativeDateOptions {
  /** Año; por defecto el actual. */
  year?: number;
  /** Mes 1-12 (Java lo convierte a 0-11 para Android); por defecto el actual. */
  month?: number;
  /** Día 1-31; por defecto el actual. */
  day?: number;
}

export interface NativeTimeOptions {
  /** Hora 0-23; por defecto la actual. */
  hour?: number;
  /** Minuto 0-59; por defecto el actual. */
  minute?: number;
  /** Reloj de 24 h (true por defecto). */
  is24Hour?: boolean;
}

export interface DoseNotificationOptions {
  title?: string;
  body?: string;
  /** Texto de la dosis; se usa como cuerpo si no se da `body`. */
  dose?: string;
  /** Misma id => se actualiza la notificación existente. */
  notificationId?: number;
}

interface NativeLayoutDimens {
  contentPadding: string;
  cardGap: string;
  maxContentWidth: string;
}

const NativeUi = registerPlugin<NativeUiPlugin>('NativeUi');
export const DEFAULT_DOSE_NOTIFICATION_ID = 2001;
const DOSE_TAKEN_EVENT = 'doseTaken';

function isNative(): boolean {
  try {
    return Capacitor.isNativePlatform();
  } catch {
    return false;
  }
}

/* -------------------------------------------------------------------------- */
/* NW-1: widget                                                               */
/* -------------------------------------------------------------------------- */

/** Publica los dos textos del widget. Devuelve false en web o si falla. */
export async function updateNativeWidget(glucose: string, nextDose: string): Promise<boolean> {
  if (!isNative()) return false;
  try {
    const result = await NativeUi.updateWidget({ glucose, nextDose });
    return result?.ok === true;
  } catch {
    return false;
  }
}

/* -------------------------------------------------------------------------- */
/* NW-2: notificación persistente de dosis                                    */
/* -------------------------------------------------------------------------- */

/** Muestra la notificación (o la crea si aún no existe). */
export async function showDoseNotification(options: DoseNotificationOptions = {}): Promise<boolean> {
  if (!isNative()) return false;
  try {
    const result = await NativeUi.showDoseNotification(options);
    return result?.ok === true;
  } catch {
    return false;
  }
}

/** Actualiza el contenido de la notificación reutilizando el mismo id. */
export async function updateDoseNotification(options: DoseNotificationOptions = {}): Promise<boolean> {
  return showDoseNotification(options);
}

/** Retira la notificación; usar la misma id con la que se mostró. */
export async function dismissDoseNotification(
  notificationId: number = DEFAULT_DOSE_NOTIFICATION_ID
): Promise<boolean> {
  if (!isNative()) return false;
  try {
    const result = await NativeUi.dismissDoseNotification({ notificationId });
    return result?.ok === true;
  } catch {
    return false;
  }
}

/** Evento nativo «Tomada». Devuelve una función para desuscribirse. */
export async function onDoseTaken(
  callback: (notificationId: number) => void
): Promise<() => void> {
  if (!isNative()) return () => {};
  try {
    const handle: PluginListenerHandle = await NativeUi.addListener(
      DOSE_TAKEN_EVENT,
      (data: { notificationId?: number }) => {
        callback(data?.notificationId ?? DEFAULT_DOSE_NOTIFICATION_ID);
      }
    );
    return () => {
      void handle.remove();
    };
  } catch {
    return () => {};
  }
}

/* -------------------------------------------------------------------------- */
/* NW-3: haptics (@capacitor/haptics)                                         */
/* -------------------------------------------------------------------------- */

/** Feedback táctil ligero tras guardar con éxito (impact Light). */
export async function hapticSuccess(): Promise<void> {
  if (!isNative()) return;
  try {
    await Haptics.impact({ style: ImpactStyle.Light });
  } catch {
    // Dispositivo sin vibrador o plugin no enlazado: fallo silencioso.
  }
}

/** Feedback táctil de error (notification Error). */
export async function hapticFailure(): Promise<void> {
  if (!isNative()) return;
  try {
    await Haptics.notification({ type: NotificationType.Error });
  } catch {
    // Véase hapticSuccess().
  }
}

/* -------------------------------------------------------------------------- */
/* NW-4: pickers nativos                                                      */
/* -------------------------------------------------------------------------- */

/** Abre el DatePickerDialog. Devuelve 'yyyy-MM-dd' o null (web/cancelado). */
export async function pickNativeDate(options: NativeDateOptions = {}): Promise<string | null> {
  if (!isNative()) return null;
  try {
    const result = await NativeUi.pickDate(options);
    return result?.value ?? null;
  } catch {
    return null;
  }
}

/** Abre el TimePickerDialog. Devuelve 'HH:mm' o null (web/cancelado). */
export async function pickNativeTime(options: NativeTimeOptions = {}): Promise<string | null> {
  if (!isNative()) return null;
  try {
    const result = await NativeUi.pickTime(options);
    return result?.value ?? null;
  } catch {
    return null;
  }
}

/* -------------------------------------------------------------------------- */
/* NW-5: dimens -> CSS custom properties                                      */
/* -------------------------------------------------------------------------- */

/**
 * Inyecta en :root los dimens que Android haya elegido (base / sw600dp / land).
 * En web no hace nada: los valores por defecto viven en el CSS del padre.
 */
export async function applyNativeLayoutVariables(): Promise<boolean> {
  if (!isNative() || typeof document === 'undefined') return false;
  try {
    const dimens = await NativeUi.getLayoutDimens();
    if (!dimens) return false;
    const root = document.documentElement;
    root.style.setProperty('--glucora-content-padding', dimens.contentPadding);
    root.style.setProperty('--glucora-card-gap', dimens.cardGap);
    root.style.setProperty('--glucora-max-content-width', dimens.maxContentWidth);
    return true;
  } catch {
    return false;
  }
}
