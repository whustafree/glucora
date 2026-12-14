/**
 * Adherencia a medicamentos: estado por dosis concreta, guardado en localStorage.
 * Solo información personal; no sustituye el consejo médico.
 */
import { getUpcomingDoses, type Medication } from '../types';

export const ADHERENCE_STORAGE_KEY = 'diabetes-app-med-adherence';

export type DoseStatus = 'pending' | 'taken' | 'skipped';

export interface DoseAdherence {
  status: 'taken' | 'skipped';
  at: string;
}

export type AdherenceMap = Record<string, DoseAdherence>;

export interface UpcomingDose {
  /** Clave estable para identificar la dosis (id del medicamento + fecha ISO). */
  key: string;
  medId: string;
  medName: string;
  dosage: string;
  dose: Date;
  status: DoseStatus;
}

function toIso(value: Date | string): string {
  const date = value instanceof Date ? value : new Date(value);
  return Number.isFinite(date.getTime()) ? date.toISOString() : String(value);
}

/** Identificador estable de una dosis concreta. */
export function doseKey(medId: string, dose: Date | string): string {
  return `${medId}@${toIso(dose)}`;
}

export function loadAdherence(): AdherenceMap {
  try {
    const raw = localStorage.getItem(ADHERENCE_STORAGE_KEY);
    if (!raw) return {};
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return {};
    const result: AdherenceMap = {};
    for (const [key, value] of Object.entries(parsed as Record<string, unknown>)) {
      if (!value || typeof value !== 'object') continue;
      const entry = value as Partial<DoseAdherence>;
      if (entry.status === 'taken' || entry.status === 'skipped') {
        result[key] = { status: entry.status, at: typeof entry.at === 'string' ? entry.at : '' };
      }
    }
    return result;
  } catch {
    return {};
  }
}

function saveAdherence(map: AdherenceMap): void {
  try {
    localStorage.setItem(ADHERENCE_STORAGE_KEY, JSON.stringify(map));
  } catch {
    /* almacenamiento no disponible (modo privado / cuota llena) */
  }
}

export function getDoseStatus(medId: string, dose: Date | string): DoseStatus {
  return loadAdherence()[doseKey(medId, dose)]?.status ?? 'pending';
}

function setStatus(medId: string, dose: Date | string, status: 'taken' | 'skipped'): AdherenceMap {
  const map = loadAdherence();
  map[doseKey(medId, dose)] = { status, at: new Date().toISOString() };
  saveAdherence(map);
  return map;
}

export function markTaken(medId: string, dose: Date | string): AdherenceMap {
  return setStatus(medId, dose, 'taken');
}

export function markSkipped(medId: string, dose: Date | string): AdherenceMap {
  return setStatus(medId, dose, 'skipped');
}

export function clearDoseStatus(medId: string, dose: Date | string): AdherenceMap {
  const map = loadAdherence();
  delete map[doseKey(medId, dose)];
  saveAdherence(map);
  return map;
}

/**
 * Próximas dosis de todos los medicamentos activos, con su estado de adherencia.
 * `count` limita el total de dosis devueltas (cronológicamente).
 */
export function getUpcomingDosesWithStatus(
  medications: Medication[],
  count = 5,
): UpcomingDose[] {
  const map = loadAdherence();
  const all: UpcomingDose[] = [];

  for (const med of medications) {
    if (!med.enabled) continue;
    for (const dose of getUpcomingDoses(med, count)) {
      const key = doseKey(med.id, dose);
      all.push({
        key,
        medId: med.id,
        medName: med.name,
        dosage: med.dosage,
        dose,
        status: map[key]?.status ?? 'pending',
      });
    }
  }

  return all.sort((a, b) => a.dose.getTime() - b.dose.getTime()).slice(0, count);
}
