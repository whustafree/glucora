// Claves reales de localStorage usadas por la app. Solo se exportan/importan
// estas claves conocidas: nunca se escribe una clave arbitraria del archivo.
const STORAGE_KEYS = [
  'diabetes-app-entries',        // Glucosa
  'diabetes-app-profile',         // Perfil de usuario
  'diabetes-app-medications',     // Medicamentos
  'diabetes-app-reminders',       // Recordatorios
  'diabetes-app-theme',           // Tema (claro/oscuro/contraste)
  'diabetes-app-notifications',   // Notificaciones
  'diabetes-app-activity-log',    // Registro de actividad
  'diabetes-app-user-role',       // Rol de usuario
  'diabetes-app-role-changed',    // Último cambio de rol
  'fcm-push-enabled',             // Push habilitado
  'diabetes-app-notif-preferences', // Preferencias de notificación
  'diabetes-app-food-log',        // Registro de comidas
  'glucora-glucose-targets',      // Metas de glucosa
  'diabetes-app-med-adherence',   // Adherencia a medicamentos
  'diabetes-app-biometric-lock',  // Bloqueo biométrico (solo nativo)
  'diabetes-app-glucose-unit',    // Unidad de glucosa
  'diabetes-app-language',        // Idioma de la interfaz
  'diabetes-app-app-lock-pin',    // Hash del PIN de bloqueo
  'diabetes-app-offline-queue',   // Cola de cambios pendientes de sincronizar
] as const;

type StorageKey = (typeof STORAGE_KEYS)[number];

/**
 * Forma esperada del valor guardado en cada clave. Se usa al importar para
 * rechazar datos corruptos en lugar de volcarlos en localStorage.
 * `scalar` cubre los valores que se guardan como texto (o como número/booleano
 * tras JSON.parse, p. ej. el timestamp del cambio de rol o el flag de push).
 */
type ValueShape = 'array' | 'object' | 'scalar';

const KEY_SHAPES: Record<StorageKey, ValueShape> = {
  'diabetes-app-entries': 'array',
  'diabetes-app-profile': 'object',
  'diabetes-app-medications': 'array',
  'diabetes-app-reminders': 'array',
  'diabetes-app-theme': 'scalar',
  'diabetes-app-notifications': 'array',
  'diabetes-app-activity-log': 'array',
  'diabetes-app-user-role': 'scalar',
  'diabetes-app-role-changed': 'scalar',
  'fcm-push-enabled': 'scalar',
  'diabetes-app-notif-preferences': 'object',
  'diabetes-app-food-log': 'array',
  'glucora-glucose-targets': 'object',
  'diabetes-app-med-adherence': 'object',
  'diabetes-app-biometric-lock': 'scalar',
  'diabetes-app-glucose-unit': 'scalar',
  'diabetes-app-language': 'scalar',
  'diabetes-app-app-lock-pin': 'scalar',
  'diabetes-app-offline-queue': 'array',
};

function isValidValue(key: StorageKey, value: unknown): boolean {
  if (value === null || value === undefined) return false;
  switch (KEY_SHAPES[key]) {
    case 'array':
      return Array.isArray(value);
    case 'object':
      return typeof value === 'object' && !Array.isArray(value);
    case 'scalar':
      return typeof value === 'string' || typeof value === 'number' || typeof value === 'boolean';
  }
}

/** Serializa respetando el formato en que la app lee cada clave. */
function serializeValue(key: StorageKey, value: unknown): string {
  if (KEY_SHAPES[key] === 'scalar') {
    return typeof value === 'string' ? value : String(value);
  }
  return JSON.stringify(value);
}

const isStorageKey = (key: string): key is StorageKey =>
  (STORAGE_KEYS as readonly string[]).includes(key);

export interface ExportData {
  version: string;
  exportedAt: string;
  userEmail: string | null;
  data: Record<string, unknown>;
}

export function collectAllData(userEmail?: string | null): ExportData {
  const data: Record<string, unknown> = {};

  for (const key of STORAGE_KEYS) {
    try {
      const raw = localStorage.getItem(key);
      if (raw !== null) {
        try {
          data[key] = JSON.parse(raw);
        } catch {
          data[key] = raw;
        }
      }
    } catch {
      // skip keys that fail
    }
  }

  return {
    version: '1.0.0',
    exportedAt: new Date().toISOString(),
    userEmail: userEmail || null,
    data,
  };
}

export interface ImportResult {
  ok: boolean;
  restored: string[];
  skipped: string[];
  error?: string;
}

/**
 * Restaura un export de Glucora. Sólo se escriben claves conocidas y se
 * fusionan con los datos actuales (nunca se borra nada). Los valores que ya
 * eran texto se guardan tal cual; el resto se vuelve a serializar como JSON.
 * Los valores con una forma incompatible con la clave se omiten (skipped).
 */
export function importData(json: string): ImportResult {
  const restored: string[] = [];
  const skipped: string[] = [];
  try {
    const parsed = JSON.parse(json) as { version?: string; data?: Record<string, unknown> };
    if (
      !parsed ||
      typeof parsed !== 'object' ||
      typeof parsed.data !== 'object' ||
      parsed.data === null ||
      Array.isArray(parsed.data)
    ) {
      return { ok: false, restored, skipped, error: 'El archivo no es un export válido de Glucora.' };
    }
    for (const key of Object.keys(parsed.data)) {
      if (!isStorageKey(key)) continue; // ignorar claves desconocidas
      const value = parsed.data[key];
      if (!isValidValue(key, value)) {
        skipped.push(key);
        continue;
      }
      try {
        localStorage.setItem(key, serializeValue(key, value));
        restored.push(key);
      } catch {
        skipped.push(key);
      }
    }
    return { ok: restored.length > 0, restored, skipped };
  } catch (err) {
    return {
      ok: false,
      restored,
      skipped,
      error: err instanceof Error ? err.message : 'No se pudo leer el archivo.',
    };
  }
}

export function downloadJson(data: ExportData, filename?: string): void {
  const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename || `glucora-export-${new Date().toISOString().split('T')[0]}.json`;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}

export function getExportStats(): { key: string; size: number }[] {
  return STORAGE_KEYS.map(key => {
    try {
      const raw = localStorage.getItem(key);
      return { key, size: raw ? new Blob([raw]).size : 0 };
    } catch {
      return { key, size: 0 };
    }
  }).filter(s => s.size > 0);
}
