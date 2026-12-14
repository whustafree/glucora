/**
 * Firebase Cloud Function para enviar notificaciones push programadas.
 *
 * ## Cómo desplegar:
 * 1. Instalar Firebase CLI: npm install -g firebase-tools
 * 2. Conectar: firebase login
 * 3. Ir al directorio: cd functions
 * 4. Compilar: npm run build
 * 5. Desplegar: firebase deploy --only functions
 *
 * ## Funcionamiento:
 * - `checkScheduledNotifications` se ejecuta cada minuto via cron (pubsub)
 *   en UTC (zona incompatible con horarios de verano, para que el cron sea
 *   estable). La hora local de cada usuario se calcula con Intl a partir de
 *   `users/{uid}/profile/all.items[0].timezone` (forma que escribe la web),
 *   con fallback al campo raíz `timezone` de versiones anteriores.
 * - Lee la subcolección users/{uid}/scheduledNotifications
 * - Filtra las notificaciones cuya hora local coincida con la programada
 * - Envía FCM push a todos los tokens en users/{uid}/fcmTokens
 */

import * as functions from 'firebase-functions';
import * as admin from 'firebase-admin';

admin.initializeApp();

const db = admin.firestore();

/**
 * Zona por defecto documentada: UTC. Se usa cuando el perfil no define
 * `timezone` o cuando el valor no es una zona IANA válida. Como último
 * recurso se respeta el campo `timezone` del propio recordatorio.
 */
const DEFAULT_TIMEZONE = 'UTC';

interface ScheduledNotification {
  type: 'glucose' | 'medication' | 'meal' | 'exercise' | 'water' | 'custom';
  title: string;
  body?: string;
  time: string;       // HH:mm (hora local del usuario)
  days: number[];     // 0=Dom, 1=Lun ... 6=Sáb (hora local del usuario)
  timezone: string;   // Ej: "America/Mexico_City" (fallback del perfil)
  enabled: boolean;
  sourceId?: string;
  lastFiredDate?: string; // YYYY-MM-DD en la zona local del usuario
}

interface ZonedTime {
  time: string;   // HH:mm en la zona del usuario
  day: number;    // 0=Dom ... 6=Sáb en la zona del usuario
  dateStr: string; // YYYY-MM-DD en la zona del usuario
  timezone: string;
}

const WEEKDAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

/** Valida una zona IANA usando solo Intl (sin dependencias nuevas). */
function isValidTimeZone(timezone: unknown): timezone is string {
  if (typeof timezone !== 'string' || timezone.length === 0) return false;
  try {
    new Intl.DateTimeFormat('en-US', { timeZone: timezone });
    return true;
  } catch {
    return false;
  }
}

/**
 * Convierte un instante en la hora/día locales de la zona indicada.
 * `formatToParts` evita depender de la zona del servidor y garantiza que el
 * día y la fecha coincidan con lo que ve el usuario.
 */
function getZonedTime(now: Date, timezone: string): ZonedTime {
  const zone = isValidTimeZone(timezone) ? timezone : DEFAULT_TIMEZONE;
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: zone,
    weekday: 'short',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).formatToParts(now);

  const part = (type: Intl.DateTimeFormatPartTypes): string =>
    parts.find(p => p.type === type)?.value ?? '';

  // Algunas versiones de Node devuelven "24" para medianoche con hour12:false.
  const hour = part('hour') === '24' ? '00' : part('hour').padStart(2, '0');
  const minute = part('minute').padStart(2, '0');
  const weekdayIndex = Math.max(0, WEEKDAYS.indexOf(part('weekday')));

  return {
    time: `${hour}:${minute}`,
    day: weekdayIndex,
    dateStr: `${part('year')}-${part('month')}-${part('day')}`,
    timezone: zone,
  };
}

/**
 * Lee la zona horaria del perfil en `users/{uid}/profile/all`.
 * La web guarda `{ items: [profile], updatedAt }`, así que la zona vive en
 * `items[0].timezone`; se conserva el campo raíz `timezone` como fallback para
 * documentos antiguos o escritos por otra plataforma. Devuelve null si no es
 * una zona IANA válida.
 */
async function getUserTimezone(uid: string): Promise<string | null> {
  try {
    const snapshot = await db
      .collection('users')
      .doc(uid)
      .collection('profile')
      .doc('all')
      .get();
    const data = snapshot.data();
    const items: unknown = data?.items;
    const first: unknown = Array.isArray(items) ? items[0] : undefined;
    const fromItems: unknown =
      first !== null && typeof first === 'object' && !Array.isArray(first)
        ? (first as Record<string, unknown>).timezone
        : undefined;
    const timezone: unknown = fromItems ?? data?.timezone;
    return isValidTimeZone(timezone) ? timezone : null;
  } catch (error) {
    functions.logger.warn(`No se pudo leer la zona horaria del usuario ${uid}:`, error);
    return null;
  }
}

/**
 * Cloud Function programada que se ejecuta cada minuto.
 * El cron se evalúa en UTC; cada usuario se evalúa en su propia zona.
 */
export const checkScheduledNotifications = functions.pubsub
  .schedule('* * * * *')
  .timeZone('UTC')
  .onRun(async (context) => {
    const parsed = Date.parse(context.timestamp);
    const now = Number.isFinite(parsed) ? new Date(parsed) : new Date();

    try {
      // Obtener todos los usuarios
      const usersSnapshot = await db.collection('users').listDocuments();

      for (const userDoc of usersSnapshot) {
        const uid = userDoc.id;

        const profileTimezone = await getUserTimezone(uid);

        // Leer notificaciones programadas del usuario
        const notifsSnapshot = await db
          .collection('users')
          .doc(uid)
          .collection('scheduledNotifications')
          .where('enabled', '==', true)
          .get();

        if (notifsSnapshot.empty) continue;

        for (const doc of notifsSnapshot.docs) {
          const data = doc.data() as ScheduledNotification;

          // Perfil > zona del recordatorio > UTC (documentado arriba).
          const timezone = profileTimezone ?? data.timezone ?? DEFAULT_TIMEZONE;
          const local = getZonedTime(now, timezone);

          functions.logger.info(
            `Checking notification ${doc.id} for user ${uid} at ${local.time} ` +
            `(day ${local.day}, ${local.dateStr}, tz ${local.timezone})`
          );

          // Verificar hora y día en la zona del usuario
          if (data.time !== local.time) continue;
          if (!Array.isArray(data.days) || !data.days.includes(local.day)) continue;
          if (data.lastFiredDate === local.dateStr) continue; // Ya se disparó hoy

          // Obtener tokens FCM del usuario
          const tokensSnapshot = await db
            .collection('users')
            .doc(uid)
            .collection('fcmTokens')
            .get();

          const tokens: string[] = [];
          tokensSnapshot.forEach(t => {
            const token: unknown = t.data().token;
            if (typeof token === 'string' && token.length > 0) tokens.push(token);
          });

          if (tokens.length === 0) continue;

          // Enviar notificación push
          const message: admin.messaging.MulticastMessage = {
            tokens,
            notification: {
              title: data.title,
              body: data.body || 'Recordatorio de Diabetes Control',
            },
            data: {
              type: data.type,
              sourceId: data.sourceId || '',
              scheduled: 'true',
            },
            webpush: {
              fcmOptions: {
                link: '/',
              },
            },
          };

          const response = await admin.messaging().sendEachForMulticast(message);
          functions.logger.info(
            `Sent ${response.successCount} / ${tokens.length} notifications for user ${uid}`
          );

          // Marcar como disparada hoy, usando la fecha LOCAL del usuario.
          await doc.ref.update({ lastFiredDate: local.dateStr });

          // Registrar envío en Firestore para trazabilidad
          await db
            .collection('users')
            .doc(uid)
            .collection('notificationLogs')
            .add({
              scheduledId: doc.id,
              title: data.title,
              type: data.type,
              sentAt: admin.firestore.FieldValue.serverTimestamp(),
              successCount: response.successCount,
              failureCount: response.failureCount,
              timezone: local.timezone,
            });
        }
      }
    } catch (error) {
      functions.logger.error('Error checking scheduled notifications:', error);
    }
  });
