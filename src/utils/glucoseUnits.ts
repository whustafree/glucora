/**
 * Conversión de unidades de glucosa solo para la interfaz.
 * Los datos guardados (localStorage / nube) SIEMPRE se mantienen en mg/dL.
 */

export type GlucoseUnit = 'mg/dL' | 'mmol/L';

export const DEFAULT_GLUCOSE_UNIT: GlucoseUnit = 'mg/dL';
export const GLUCOSE_UNIT_STORAGE_KEY = 'diabetes-app-glucose-unit';

export function isGlucoseUnit(value: unknown): value is GlucoseUnit {
  return value === 'mg/dL' || value === 'mmol/L';
}

/** mg/dL → mmol/L (división por 18, convención clínica habitual). */
export function toMmol(value: number): number {
  return value / 18;
}

/** Convierte un valor almacenado en mg/dL a la unidad elegida para mostrar. */
export function convertGlucose(value: number, unit: GlucoseUnit): number {
  return unit === 'mmol/L' ? toMmol(value) : value;
}

/**
 * Formatea un valor guardado en mg/dL para mostrarlo en la unidad elegida.
 * mmol/L se muestra con un decimal; mg/dL redondeado a entero.
 */
export function formatGlucose(value: number, unit: GlucoseUnit, includeUnit = true): string {
  if (!Number.isFinite(value)) return '—';
  const converted = convertGlucose(value, unit);
  const text = unit === 'mmol/L'
    ? (Math.round(converted * 10) / 10).toFixed(1)
    : String(Math.round(converted));
  return includeUnit ? `${text} ${unit}` : text;
}

/** Rango listo para mostrar, p. ej. `4.4–7.2 mmol/L`. */
export function formatGlucoseRange(min: number, max: number, unit: GlucoseUnit): string {
  return `${formatGlucose(min, unit, false)}–${formatGlucose(max, unit, false)} ${unit}`;
}

export function loadGlucoseUnit(): GlucoseUnit {
  try {
    const raw = localStorage.getItem(GLUCOSE_UNIT_STORAGE_KEY);
    return isGlucoseUnit(raw) ? raw : DEFAULT_GLUCOSE_UNIT;
  } catch {
    return DEFAULT_GLUCOSE_UNIT;
  }
}

export function saveGlucoseUnit(unit: GlucoseUnit): void {
  try {
    localStorage.setItem(GLUCOSE_UNIT_STORAGE_KEY, unit);
  } catch {
    /* almacenamiento no disponible: la preferencia se mantiene en memoria */
  }
}
