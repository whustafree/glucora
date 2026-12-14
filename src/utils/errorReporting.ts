/**
 * Reporte de errores 100% local y anónimo.
 *
 * Los reportes NUNCA se envían a ningún servidor: solo se guardan en
 * localStorage para que el usuario pueda exportarlos manualmente con
 * `drainReports()`. Antes de guardar se eliminan tokens, correos, URLs,
 * identificadores de usuario y cualquier número (que podría ser una
 * medición de glucosa, peso, dosis, etc.). Solo se conservan metadatos
 * técnicos mínimos: tipo de error, código (p. ej. `auth/wrong-password`)
 * y un mensaje sanitizado.
 */

const STORAGE_KEY = 'glucora-error-reports';
const MAX_REPORTS = 50;
const MAX_TEXT = 300;

/** Contexto permitido. Cualquier otra clave se descarta. */
const ALLOWED_CONTEXT_KEYS = ['operation', 'component', 'code', 'phase', 'tag'] as const;

export interface ErrorReport {
  id: string;
  at: string;
  name: string;
  code: string | null;
  message: string;
  context: Record<string, string>;
}

function cleanToken(value: unknown, max = 60): string | null {
  if (typeof value !== 'string') return null;
  const cleaned = value.replace(/[^A-Za-z0-9_./:-]/g, '').slice(0, max);
  return cleaned || null;
}

function sanitizeMessage(raw: string): string {
  return raw
    // URLs completas (pueden contener tokens en la query string).
    .replace(/https?:\/\/\S+/gi, '[url]')
    // Correos electrónicos.
    .replace(/\b[\w.+-]+@[\w-]+\.[\w.-]+\b/g, '[email]')
    // Tokens Bearer /Authorization.
    .replace(/Bearer\s+[\w.-]+/gi, 'Bearer [redacted]')
    // UUIDs estándar.
    .replace(/\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\b/gi, '[id]')
    // Firebase UID (28 chars), tokens y otros identificadores opacos.
    .replace(/\b[A-Za-z0-9_-]{24,}\b/g, '[redacted]')
    // Cualquier número: podría ser una medición de salud.
    .replace(/\b\d+(?:[.,]\d+)?\b/g, '[n]')
    .replace(/\s+/g, ' ')
    .slice(0, MAX_TEXT);
}

function describe(error: unknown): { name: string; code: string | null; message: string } {
  if (error instanceof Error) {
    const withCode = error as Error & { code?: unknown };
    return {
      name: cleanToken(error.name, 40) ?? 'Error',
      code: cleanToken(withCode.code, 60),
      message: sanitizeMessage(error.message || ''),
    };
  }

  const e = error as { name?: unknown; code?: unknown; message?: unknown } | null | undefined;
  return {
    name: cleanToken(e?.name, 40) ?? 'Error',
    code: cleanToken(e?.code, 60),
    message: sanitizeMessage(typeof e?.message === 'string' ? e.message : String(error ?? '')),
  };
}

function readReports(): ErrorReport[] {
  const raw = localStorage.getItem(STORAGE_KEY);
  if (!raw) return [];
  try {
    const parsed: unknown = JSON.parse(raw);
    return Array.isArray(parsed) ? (parsed as ErrorReport[]) : [];
  } catch {
    return [];
  }
}

/**
 * Registra un error de forma segura. Nunca lanza: el reporte es best-effort
 * y no debe interrumpir el flujo de la aplicación.
 */
export function reportError(error: unknown, context?: Record<string, unknown>): void {
  if (typeof localStorage === 'undefined') return;
  try {
    const info = describe(error);
    const safeContext: Record<string, string> = {};
    if (context) {
      for (const key of ALLOWED_CONTEXT_KEYS) {
        const value = cleanToken(context[key]);
        if (value) safeContext[key] = value;
      }
    }

    const report: ErrorReport = {
      id: crypto.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(36).slice(2, 9)}`,
      at: new Date().toISOString(),
      name: info.name,
      code: info.code,
      message: info.message,
      context: safeContext,
    };

    const reports = readReports();
    reports.unshift(report);
    localStorage.setItem(STORAGE_KEY, JSON.stringify(reports.slice(0, MAX_REPORTS)));
  } catch {
    // localStorage bloqueado o lleno: no hacer nada.
  }
}

/**
 * Devuelve todos los reportes acumulados y limpia el almacenamiento.
 * Úsalo solo desde una acción explícita del usuario (exportación manual).
 */
export function drainReports(): ErrorReport[] {
  if (typeof localStorage === 'undefined') return [];
  try {
    const reports = readReports();
    localStorage.removeItem(STORAGE_KEY);
    return reports;
  } catch {
    return [];
  }
}
