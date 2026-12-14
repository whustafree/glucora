/**
 * Utilidades de zona horaria para notificaciones (lado cliente).
 *
 * La Cloud Function (functions/src/index.ts) lee `timezone` desde
 * `users/{uid}/profile/all`. Este módulo resuelve esa zona en el cliente,
 * la valida y permite calcular la hora local del usuario con Intl, sin
 * dependencias nuevas.
 */

import { loadFromCloud, saveToCloud } from './cloudSync';

const PROFILE_KEY = 'diabetes-app-profile';
const COLLECTION = 'profile';

/** UTC es el valor por defecto documentado cuando no hay zona válida. */
export const DEFAULT_NOTIFICATION_TIMEZONE = 'UTC';

export interface ZonedLocalTime {
  time: string;    // HH:mm en la zona indicada
  day: number;     // 0=Dom ... 6=Sáb
  dateStr: string; // YYYY-MM-DD en la zona indicada
  timezone: string;
}

const WEEKDAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

/** Valida una zona IANA usando únicamente Intl. */
export function isValidTimezone(timezone: unknown): timezone is string {
  if (typeof timezone !== 'string' || timezone.length === 0) return false;
  try {
    new Intl.DateTimeFormat('en-US', { timeZone: timezone });
    return true;
  } catch {
    return false;
  }
}

/** Zona detectada en el navegador, con fallback a UTC. */
export function getBrowserTimezone(): string {
  try {
    const zone = Intl.DateTimeFormat().resolvedOptions().timeZone;
    return isValidTimezone(zone) ? zone : DEFAULT_NOTIFICATION_TIMEZONE;
  } catch {
    return DEFAULT_NOTIFICATION_TIMEZONE;
  }
}

/**
 * Zona efectiva del usuario: perfil local (`diabetes-app-profile.timezone`),
 * luego la del navegador y finalmente UTC.
 */
export function getUserTimezone(): string {
  try {
    const raw = localStorage.getItem(PROFILE_KEY);
    if (raw) {
      const profile = JSON.parse(raw) as Record<string, unknown>;
      if (isValidTimezone(profile.timezone)) return profile.timezone;
    }
  } catch {
    // Perfil ausente o corrupto: usar la zona del navegador.
  }
  return getBrowserTimezone();
}

/** Devuelve hora, día y fecha en la zona del usuario (para programaciones). */
export function getZonedLocalTime(
  date: Date = new Date(),
  timezone: string = getUserTimezone()
): ZonedLocalTime {
  const zone = isValidTimezone(timezone) ? timezone : DEFAULT_NOTIFICATION_TIMEZONE;
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: zone,
    weekday: 'short',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).formatToParts(date);

  const part = (type: Intl.DateTimeFormatPartTypes): string =>
    parts.find(p => p.type === type)?.value ?? '';
  const hour = part('hour') === '24' ? '00' : part('hour').padStart(2, '0');

  return {
    time: `${hour}:${part('minute').padStart(2, '0')}`,
    day: Math.max(0, WEEKDAYS.indexOf(part('weekday'))),
    dateStr: `${part('year')}-${part('month')}-${part('day')}`,
    timezone: zone,
  };
}

/** Copia un perfil añadiendo el campo `timezone` que consume la Function. */
export function attachUserTimezone<T extends object>(
  profile: T,
  timezone: string = getUserTimezone()
): T & { timezone: string } {
  return { ...profile, timezone };
}

/**
 * Persiste la zona en el documento de perfil de la nube, conservando el resto
 * del perfil. No crea el documento si aún no existe: el flujo normal de guardado
 * de perfil es quien lo crea (evita perfiles incompletos).
 */
export async function syncUserTimezoneToCloud(
  uid: string,
  timezone: string = getUserTimezone()
): Promise<boolean> {
  try {
    const cloud = await loadFromCloud<Record<string, unknown>>(uid, COLLECTION);
    if (!cloud || cloud.items.length === 0) return false;
    const items = cloud.items.map(item => ({ ...item, timezone }));
    return await saveToCloud(uid, COLLECTION, items);
  } catch {
    return false;
  }
}
