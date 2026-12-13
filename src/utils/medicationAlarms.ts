/**
 * Alarmas de medicamentos.
 *
 * En Android usa notificaciones locales del sistema (AlarmManager), así que
 * funcionan aunque la app esté cerrada. En navegador usa un fallback con la
 * Notification API mientras la pestaña siga abierta.
 */
import { Capacitor } from '@capacitor/core';
import { LocalNotifications, type LocalNotificationSchema } from '@capacitor/local-notifications';
import { getUpcomingDoses, type Medication } from '../types';

const IDS_KEY = 'diabetes-app-medication-alarm-ids';
let webTimers: ReturnType<typeof setTimeout>[] = [];

export function alarmsHandledByOS(): boolean {
  return Capacitor.isNativePlatform();
}

function loadAlarmIds(): number[] {
  try {
    const data = localStorage.getItem(IDS_KEY);
    const parsed = data ? JSON.parse(data) : [];
    return Array.isArray(parsed) ? parsed.filter(id => Number.isInteger(id)) : [];
  } catch {
    return [];
  }
}

function saveAlarmIds(ids: number[]): void {
  try {
    localStorage.setItem(IDS_KEY, JSON.stringify(ids));
  } catch {
    /* almacenamiento no disponible */
  }
}

/** Hash estable para derivar IDs numéricos a partir del id del medicamento. */
function idBase(id: string): number {
  let hash = 2166136261;
  for (let i = 0; i < id.length; i += 1) {
    hash = Math.imul(hash ^ id.charCodeAt(i), 16777619);
  }
  return (Math.abs(hash % 9000) + 1) * 1000;
}

export async function requestMedicationAlarmPermission(): Promise<boolean> {
  try {
    if (Capacitor.isNativePlatform()) {
      const current = await LocalNotifications.checkPermissions();
      if (current.display === 'granted') return true;
      const result = await LocalNotifications.requestPermissions();
      return result.display === 'granted';
    }
    if (typeof window !== 'undefined' && 'Notification' in window) {
      if (Notification.permission === 'granted') return true;
      return (await Notification.requestPermission()) === 'granted';
    }
    return false;
  } catch {
    return false;
  }
}

function clearWebTimers(): void {
  for (const timer of webTimers) clearTimeout(timer);
  webTimers = [];
}

/** Programa (o reprograma) todas las alarmas activas. */
export async function scheduleMedicationAlarms(medications: Medication[]): Promise<void> {
  clearWebTimers();
  const active = medications.filter(med => med.enabled);

  if (Capacitor.isNativePlatform()) {
    try {
      const previous = loadAlarmIds();
      if (previous.length > 0) {
        await LocalNotifications.cancel({ notifications: previous.map(id => ({ id })) });
      }

      const notifications: LocalNotificationSchema[] = [];
      const ids: number[] = [];
      for (const med of active) {
        const base = idBase(med.id);
        getUpcomingDoses(med, 28).forEach((at, index) => {
          notifications.push({
            id: base + index,
            title: `💊 ${med.name}`,
            body: `Toma ${med.dosage}${med.notes ? ` — ${med.notes}` : ''}`,
            schedule: { at },
            sound: 'default',
          });
          ids.push(base + index);
        });
      }
      if (notifications.length > 0) await LocalNotifications.schedule({ notifications });
      saveAlarmIds(ids);
      return;
    } catch (err) {
      console.warn('[Alarmas] No se pudieron programar notificaciones nativas:', err);
      // No caer al fallback web: en un WebView nativo podría duplicar alarmas,
      // y fuera del navegador `window` no existe.
      return;
    }
  }

  // Fallback web: solo mientras la pestaña esté abierta.
  if (typeof window !== 'undefined' && 'Notification' in window && Notification.permission === 'granted') {
    for (const med of active) {
      const next = getUpcomingDoses(med, 1)[0];
      if (!next) continue;
      const delay = next.getTime() - Date.now();
      if (delay < 0 || delay > 2_147_483_647) continue;
      webTimers.push(setTimeout(() => {
        new Notification(`💊 ${med.name}`, {
          body: `Toma ${med.dosage}`,
          icon: '/icon-192x192.png',
          tag: `med-web-${med.id}`,
        });
      }, delay));
    }
  }
}
