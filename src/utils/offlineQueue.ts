// ─── Offline Change Queue ───
// Stores changes made while offline and syncs them when connection is restored.

import { loadFromCloudViaRest, saveToCloudViaRest } from './cloudSyncRest';

const QUEUE_KEY = 'diabetes-app-offline-queue';

export interface QueueItem {
  id: string;
  type: 'glucose' | 'profile' | 'medication' | 'reminder' | 'foodlog';
  action: 'create' | 'update' | 'delete';
  data: Record<string, unknown>;
  timestamp: number;
  /** ISO timestamp del cambio local. Se usa para last-write-wins en el replay. */
  updatedAt: string;
  synced: boolean;
}

/** Colección de Firestore asociada a cada tipo de cambio encolado. */
const COLLECTION_BY_TYPE: Record<QueueItem['type'], string> = {
  glucose: 'glucose',
  profile: 'profile',
  medication: 'medications',
  reminder: 'reminders',
  foodlog: 'foodlog',
};

function writeQueue(queue: QueueItem[]): void {
  try {
    localStorage.setItem(QUEUE_KEY, JSON.stringify(queue));
  } catch {
    // Almacenamiento no disponible: la cola es best-effort.
  }
}

export function getOfflineQueue(): QueueItem[] {
  try {
    const raw = localStorage.getItem(QUEUE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw) as QueueItem[];
    if (!Array.isArray(parsed)) return [];
    // Migración: los items antiguos no tenían `updatedAt`.
    return parsed.map(item => ({
      ...item,
      updatedAt: item.updatedAt || new Date(item.timestamp).toISOString(),
    }));
  } catch {
    return [];
  }
}

export function addToQueue(
  item: Omit<QueueItem, 'id' | 'timestamp' | 'synced' | 'updatedAt'> & { updatedAt?: string }
): QueueItem[] {
  const queue = getOfflineQueue();
  const now = Date.now();
  const newItem: QueueItem = {
    ...item,
    id: crypto.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(36).slice(2, 9)}`,
    timestamp: now,
    updatedAt: item.updatedAt ?? new Date(now).toISOString(),
    synced: false,
  };
  queue.push(newItem);
  writeQueue(queue);
  return queue;
}

export function markAsSynced(id: string): QueueItem[] {
  const queue = getOfflineQueue().map(item =>
    item.id === id ? { ...item, synced: true } : item
  );
  writeQueue(queue);
  return queue;
}

function markManyAsSynced(ids: string[]): void {
  if (ids.length === 0) return;
  const idSet = new Set(ids);
  writeQueue(getOfflineQueue().map(item =>
    idSet.has(item.id) ? { ...item, synced: true } : item
  ));
}

export function clearSyncedItems(): QueueItem[] {
  const queue = getOfflineQueue().filter(item => !item.synced);
  writeQueue(queue);
  return queue;
}

export function getPendingCount(): number {
  return getOfflineQueue().filter(item => !item.synced).length;
}

export function clearAllQueue(): void {
  try {
    localStorage.removeItem(QUEUE_KEY);
  } catch {
    // Almacenamiento no disponible.
  }
}

/** Aplica un cambio encolado a los items del documento de la nube. */
function applyChange(
  items: Record<string, unknown>[],
  change: QueueItem,
  collectionName: string
): Record<string, unknown>[] {
  const id = change.data.id;

  if (change.action === 'delete') {
    return id === undefined ? items : items.filter(item => item.id !== id);
  }

  if (change.action === 'create') {
    if (id !== undefined && items.some(item => item.id === id)) {
      return items.map(item => item.id === id ? { ...item, ...change.data } : item);
    }
    return [change.data, ...items];
  }

  // `update`
  if (id !== undefined && items.some(item => item.id === id)) {
    return items.map(item => item.id === id ? { ...item, ...change.data } : item);
  }
  // `profile` es un documento singleton: reemplazamos su único item.
  if (collectionName === 'profile') return [change.data];
  return [change.data, ...items];
}

export interface ReplayResult {
  synced: number;
  /** Cambios descartados porque la nube tenía una versión más reciente. */
  skipped: number;
  failed: number;
}

/**
 * Reprocesa la cola con LAST-WRITE-WINS.
 *
 * Regla: cada cambio encolado lleva su propio `updatedAt`. Al replay,
 * comparamos esa marca con el `updatedAt` del documento en la nube. Solo se
 * aplican cambios estrictamente más nuevos; si la nube es más reciente
 * (otro dispositivo escribió después), el cambio local se descarta y se marca
 * como sincronizado para no sobrescribir datos válidos. Tras aplicar todos
 * los cambios de una colección se guarda una sola vez con el `updatedAt` más
 * reciente aceptado. No se altera la forma de los datos que consume la app:
 * la cola sigue siendo `QueueItem[]` y la nube `CloudData<T>`.
 */
export async function replayOfflineQueue(uid: string): Promise<ReplayResult> {
  const result: ReplayResult = { synced: 0, skipped: 0, failed: 0 };
  const pending = getOfflineQueue().filter(item => !item.synced);
  if (pending.length === 0) return result;

  // Agrupar por colección para hacer una sola lectura/escritura por documento.
  const groups = new Map<string, QueueItem[]>();
  for (const item of pending) {
    const collectionName = COLLECTION_BY_TYPE[item.type];
    const group = groups.get(collectionName) ?? [];
    group.push(item);
    groups.set(collectionName, group);
  }

  for (const [collectionName, items] of groups) {
    const cloud = await loadFromCloudViaRest<Record<string, unknown>>(uid, collectionName);
    const cloudUpdatedAt = Date.parse(cloud?.updatedAt ?? '') || 0;

    let localItems: Record<string, unknown>[] = Array.isArray(cloud?.items)
      ? [...cloud.items]
      : [];
    let lastAccepted = cloudUpdatedAt;
    const applied: QueueItem[] = [];
    const discarded: string[] = [];

    // Los cambios más antiguos primero; el más reciente gana en caso de empate.
    const ordered = [...items].sort(
      (a, b) => Date.parse(a.updatedAt) - Date.parse(b.updatedAt)
    );

    for (const change of ordered) {
      const changeTime = Date.parse(change.updatedAt);
      if (!Number.isFinite(changeTime) || changeTime <= lastAccepted) {
        // LAST-WRITE-WINS: la nube o un cambio más reciente ya ganó.
        discarded.push(change.id);
        result.skipped += 1;
        continue;
      }
      localItems = applyChange(localItems, change, collectionName);
      lastAccepted = changeTime;
      applied.push(change);
    }

    markManyAsSynced(discarded);

    if (applied.length === 0) continue;

    const acceptedAt = new Date(lastAccepted).toISOString();
    const saved = await saveToCloudViaRest(uid, collectionName, localItems, acceptedAt);
    if (saved) {
      markManyAsSynced(applied.map(change => change.id));
      result.synced += applied.length;
    } else {
      // Se dejan sin sincronizar para reintentar en la siguiente conexión.
      result.failed += applied.length;
    }
  }

  return result;
}
