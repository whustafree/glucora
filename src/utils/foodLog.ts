import type { FoodLogEntry } from '../types';
import { generateId } from './helpers';
import { getFirebaseAuth, isFirebaseConfigured } from '../firebase/config';
import { saveToCloud } from './cloudSync';
import { addToQueue, type QueueItem } from './offlineQueue';

const STORAGE_KEY = 'diabetes-app-food-log';
/** Misma subcolección que usa la app nativa: users/{uid}/foodlog/all. */
const COLLECTION = 'foodlog';

type FoodChangeAction = QueueItem['action'];

/** UID actual, o null en modo demo / sin sesión (la sync es un no-op seguro). */
function currentUid(): string | null {
  if (!isFirebaseConfigured()) return null;
  try {
    return getFirebaseAuth().currentUser?.uid ?? null;
  } catch {
    return null;
  }
}

function isOffline(): boolean {
  return typeof navigator !== 'undefined' && navigator.onLine === false;
}

function enqueueChange(action: FoodChangeAction, entry: FoodLogEntry): void {
  try {
    addToQueue({
      type: 'foodlog',
      action,
      data: entry as unknown as Record<string, unknown>,
    });
  } catch {
    // La cola es best-effort: el cambio ya quedó guardado en local.
  }
}

// Serializamos las escrituras en la nube para que una respuesta tardía no
// sobrescriba un array más reciente (cada save envía el array completo).
let pendingSync: Promise<void> = Promise.resolve();

/**
 * Sincroniza un cambio local ya guardado. Las firmas públicas siguen siendo
 * síncronas: la subida a la nube ocurre en segundo plano y nunca bloquea la UI.
 *
 * - Online: saves del array completo, igual que las entradas de glucosa.
 * - Offline (o si la nube rechaza la escritura): se encola el cambio para que
 *   `replayOfflineQueue()` lo aplique con last-write-wins al reconectar.
 */
function syncFoodLogChange(
  action: FoodChangeAction,
  entries: FoodLogEntry[],
  entry: FoodLogEntry
): void {
  const uid = currentUid();
  if (!uid) return;

  const snapshot = [...entries];
  pendingSync = pendingSync
    .then(async () => {
      if (isOffline()) {
        enqueueChange(action, entry);
        return;
      }
      const saved = await saveToCloud(uid, COLLECTION, snapshot);
      if (!saved) enqueueChange(action, entry);
    })
    .catch(() => {
      // Un rechazo inesperado también debe encolarse: la escritura local ya
      // se realizó y no queremos perder el cambio al reconectar.
      enqueueChange(action, entry);
    });
}

export function loadFoodLog(): FoodLogEntry[] {
  try {
    const data = localStorage.getItem(STORAGE_KEY);
    return data ? JSON.parse(data) : [];
  } catch {
    return [];
  }
}

export function saveFoodLog(entries: FoodLogEntry[]): void {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(entries));
}

export function addFoodEntry(entry: Omit<FoodLogEntry, 'id' | 'createdAt'>): FoodLogEntry[] {
  const entries = loadFoodLog();
  const newEntry: FoodLogEntry = {
    ...entry,
    id: generateId(),
    createdAt: new Date().toISOString(),
  };
  entries.unshift(newEntry);
  saveFoodLog(entries);
  syncFoodLogChange('create', entries, newEntry);
  return entries;
}

export function deleteFoodEntry(id: string): FoodLogEntry[] {
  const all = loadFoodLog();
  const removed = all.find(e => e.id === id);
  const entries = all.filter(e => e.id !== id);
  saveFoodLog(entries);
  if (removed) syncFoodLogChange('delete', entries, removed);
  return entries;
}

export function updateFoodEntry(id: string, updates: Partial<FoodLogEntry>): FoodLogEntry[] {
  const changed: { entry?: FoodLogEntry } = {};
  const entries = loadFoodLog().map(e => {
    if (e.id !== id) return e;
    changed.entry = { ...e, ...updates };
    return changed.entry;
  });
  saveFoodLog(entries);
  if (changed.entry) syncFoodLogChange('update', entries, changed.entry);
  return entries;
}

export function getTodayFoodLog(): FoodLogEntry[] {
  const today = new Date().toISOString().split('T')[0];
  return loadFoodLog().filter(e => e.date.startsWith(today));
}

export function getWeekFoodLog(): FoodLogEntry[] {
  const weekAgo = new Date();
  weekAgo.setDate(weekAgo.getDate() - 7);
  return loadFoodLog().filter(e => new Date(e.date) >= weekAgo);
}

export function getFoodLogStats(entries: FoodLogEntry[]): {
  totalMeals: number;
  totalCarbs: number;
  totalCalories: number;
  averageCarbsPerMeal: number;
  averageCaloriesPerMeal: number;
  mealsByType: Record<string, number>;
} {
  const mealsByType: Record<string, number> = {};
  let totalCarbs = 0;
  let totalCalories = 0;
  let mealsWithCarbs = 0;
  let mealsWithCalories = 0;

  entries.forEach(e => {
    mealsByType[e.mealType] = (mealsByType[e.mealType] || 0) + 1;
    if (e.carbs !== undefined) {
      totalCarbs += e.carbs;
      mealsWithCarbs++;
    }
    if (e.calories !== undefined) {
      totalCalories += e.calories;
      mealsWithCalories++;
    }
  });

  return {
    totalMeals: entries.length,
    totalCarbs,
    totalCalories,
    averageCarbsPerMeal: mealsWithCarbs > 0 ? Math.round(totalCarbs / mealsWithCarbs) : 0,
    averageCaloriesPerMeal: mealsWithCalories > 0 ? Math.round(totalCalories / mealsWithCalories) : 0,
    mealsByType,
  };
}
