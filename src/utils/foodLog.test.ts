import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { FoodLogEntry } from '../types';
import {
  addFoodEntry,
  deleteFoodEntry,
  getFoodLogStats,
  getTodayFoodLog,
  getWeekFoodLog,
  loadFoodLog,
  saveFoodLog,
  updateFoodEntry,
} from './foodLog';

// Cloud/firebase collaborators are mocked so we can exercise every sync branch
// without touching a real account or the network.
const cloud = vi.hoisted(() => ({
  isFirebaseConfigured: vi.fn(),
  getFirebaseAuth: vi.fn(),
  saveToCloud: vi.fn(),
  addToQueue: vi.fn(),
}));

vi.mock('../firebase/config', () => ({
  isFirebaseConfigured: cloud.isFirebaseConfigured,
  getFirebaseAuth: cloud.getFirebaseAuth,
}));
vi.mock('./cloudSync', () => ({ saveToCloud: cloud.saveToCloud }));
vi.mock('./offlineQueue', () => ({ addToQueue: cloud.addToQueue }));

const STORAGE_KEY = 'diabetes-app-food-log';
const UID = 'user-123';
const DAY = 24 * 60 * 60 * 1000;

function food(overrides: Partial<FoodLogEntry> = {}): FoodLogEntry {
  return {
    id: 'f1',
    date: '2026-12-13T12:00:00.000Z',
    mealType: 'desayuno',
    foods: 'Avena con frutos rojos',
    carbs: 30,
    calories: 200,
    createdAt: '2026-12-13T12:00:00.000Z',
    ...overrides,
  };
}

function newFoodInput(): Omit<FoodLogEntry, 'id' | 'createdAt'> {
  return {
    date: '2026-12-14T12:00:00.000Z',
    mealType: 'almuerzo',
    foods: 'Ensalada con pollo',
    carbs: 25,
    calories: 300,
  };
}

/** Sign in a configured Firebase user so food changes go to the cloud. */
function signIn(uid: string = UID): void {
  cloud.isFirebaseConfigured.mockReturnValue(true);
  cloud.getFirebaseAuth.mockReturnValue({ currentUser: { uid } });
}

/** Let the fire-and-forget `pendingSync` promise chain settle. */
async function settleSync(): Promise<void> {
  await new Promise<void>(resolve => setTimeout(resolve, 0));
}

let store: Map<string, string>;

beforeEach(() => {
  vi.clearAllMocks();
  store = new Map<string, string>();
  vi.stubGlobal('localStorage', {
    getItem: (key: string) => store.get(key) ?? null,
    setItem: (key: string, value: string) => { store.set(key, String(value)); },
    removeItem: (key: string) => { store.delete(key); },
  });
  // Default: demo mode (Firebase not configured), online, successful cloud writes.
  cloud.isFirebaseConfigured.mockReturnValue(false);
  cloud.getFirebaseAuth.mockReturnValue({ currentUser: undefined });
  cloud.saveToCloud.mockResolvedValue(true);
  cloud.addToQueue.mockReturnValue([]);
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

describe('getFoodLogStats', () => {
  it('returns zeroed stats for an empty food log', () => {
    expect(getFoodLogStats([])).toEqual({
      totalMeals: 0,
      totalCarbs: 0,
      totalCalories: 0,
      averageCarbsPerMeal: 0,
      averageCaloriesPerMeal: 0,
      mealsByType: {},
    });
  });

  it('totals carbs and calories and counts meals by type', () => {
    const stats = getFoodLogStats([
      food({ id: 'a', mealType: 'desayuno', carbs: 30, calories: 200 }),
      food({ id: 'b', mealType: 'almuerzo', carbs: 50, calories: 400 }),
      food({ id: 'c', mealType: 'desayuno', carbs: 20, calories: 100 }),
    ]);

    expect(stats.totalMeals).toBe(3);
    expect(stats.totalCarbs).toBe(100);
    expect(stats.totalCalories).toBe(700);
    expect(stats.mealsByType).toEqual({ desayuno: 2, almuerzo: 1 });
  });

  it('excludes meals without carbs or calories from the corresponding averages', () => {
    const stats = getFoodLogStats([
      food({ id: 'a', carbs: 30, calories: 200 }),
      food({ id: 'b', carbs: undefined, calories: undefined }),
    ]);

    expect(stats.totalMeals).toBe(2);
    expect(stats.averageCarbsPerMeal).toBe(30);
    expect(stats.averageCaloriesPerMeal).toBe(200);
    expect(stats.mealsByType).toEqual({ desayuno: 2 });
  });

  it('counts zero grams/calories as present values', () => {
    const stats = getFoodLogStats([
      food({ id: 'a', carbs: 0, calories: 0 }),
      food({ id: 'b', carbs: 10, calories: 100 }),
    ]);

    expect(stats.averageCarbsPerMeal).toBe(5);
    expect(stats.averageCaloriesPerMeal).toBe(50);
  });

  it('rounds averages to the nearest integer', () => {
    const stats = getFoodLogStats([
      food({ id: 'a', carbs: 10, calories: 100 }),
      food({ id: 'b', carbs: 11, calories: 101 }),
    ]);

    expect(stats.averageCarbsPerMeal).toBe(11);
    expect(stats.averageCaloriesPerMeal).toBe(101);
  });
});

describe('local storage helpers', () => {
  it('loadFoodLog returns an empty array when nothing is stored', () => {
    expect(loadFoodLog()).toEqual([]);
  });

  it('loadFoodLog returns the parsed entries', () => {
    const entries = [food()];
    saveFoodLog(entries);

    expect(store.get(STORAGE_KEY)).toBe(JSON.stringify(entries));
    expect(loadFoodLog()).toEqual(entries);
  });

  it('loadFoodLog falls back to an empty array for corrupt or unreadable data', () => {
    store.set(STORAGE_KEY, '{not json');
    expect(loadFoodLog()).toEqual([]);

    vi.stubGlobal('localStorage', {
      getItem: () => { throw new Error('storage blocked'); },
    });
    expect(loadFoodLog()).toEqual([]);
  });
});

describe('local-only mode (Firebase not configured)', () => {
  it('addFoodEntry stores the entry locally and never calls cloud helpers', async () => {
    const result = addFoodEntry(newFoodInput());
    await settleSync();

    expect(result).toHaveLength(1);
    expect(result[0]).toMatchObject(newFoodInput());
    expect(result[0].id).toEqual(expect.any(String));
    expect(result[0].createdAt).toEqual(expect.any(String));
    expect(loadFoodLog()).toEqual(result);
    expect(cloud.isFirebaseConfigured).toHaveBeenCalled();
    expect(cloud.getFirebaseAuth).not.toHaveBeenCalled();
    expect(cloud.saveToCloud).not.toHaveBeenCalled();
    expect(cloud.addToQueue).not.toHaveBeenCalled();
  });

  it('updateFoodEntry updates locally without syncing', async () => {
    saveFoodLog([food({ id: 'f1' }), food({ id: 'f2' })]);

    const result = updateFoodEntry('f1', { foods: 'Cambio', carbs: 40 });
    await settleSync();

    expect(result.map(e => e.id)).toEqual(['f1', 'f2']);
    expect(result[0]).toMatchObject({ foods: 'Cambio', carbs: 40 });
    expect(loadFoodLog()).toEqual(result);
    expect(cloud.saveToCloud).not.toHaveBeenCalled();
    expect(cloud.addToQueue).not.toHaveBeenCalled();
  });

  it('deleteFoodEntry removes locally without syncing', async () => {
    saveFoodLog([food({ id: 'f1' }), food({ id: 'f2' })]);

    const result = deleteFoodEntry('f1');
    await settleSync();

    expect(result.map(e => e.id)).toEqual(['f2']);
    expect(loadFoodLog()).toEqual(result);
    expect(cloud.saveToCloud).not.toHaveBeenCalled();
    expect(cloud.addToQueue).not.toHaveBeenCalled();
  });

  it('does not sync when a signed-in user exists but Firebase is not configured', async () => {
    cloud.getFirebaseAuth.mockReturnValue({ currentUser: { uid: UID } });

    addFoodEntry(newFoodInput());
    await settleSync();

    expect(cloud.getFirebaseAuth).not.toHaveBeenCalled();
    expect(cloud.saveToCloud).not.toHaveBeenCalled();
  });
});

describe('cloud-save mode (configured and signed in)', () => {
  beforeEach(() => {
    signIn();
  });

  it('saves the full array for an added entry when saveToCloud succeeds', async () => {
    const result = addFoodEntry(newFoodInput());
    await settleSync();

    expect(cloud.saveToCloud).toHaveBeenCalledWith(UID, 'foodlog', result);
    expect(cloud.addToQueue).not.toHaveBeenCalled();
  });

  it('saves the full array for an updated entry when saveToCloud succeeds', async () => {
    saveFoodLog([food({ id: 'f1' }), food({ id: 'f2' })]);

    const result = updateFoodEntry('f1', { carbs: 55 });
    await settleSync();

    expect(cloud.saveToCloud).toHaveBeenCalledWith(UID, 'foodlog', result);
    expect(cloud.addToQueue).not.toHaveBeenCalled();
  });

  it('saves the full array for a deleted entry when saveToCloud succeeds', async () => {
    saveFoodLog([food({ id: 'f1' }), food({ id: 'f2' })]);

    const result = deleteFoodEntry('f1');
    await settleSync();

    expect(cloud.saveToCloud).toHaveBeenCalledWith(UID, 'foodlog', result);
    expect(cloud.addToQueue).not.toHaveBeenCalled();
  });

  it('uses the signed-in uid from auth for the cloud write', async () => {
    signIn('otro-usuario');

    addFoodEntry(newFoodInput());
    await settleSync();

    expect(cloud.saveToCloud).toHaveBeenCalledWith('otro-usuario', 'foodlog', expect.any(Array));
  });
});

describe('offline / failed-save queueing', () => {
  beforeEach(() => {
    signIn();
  });

  it('queues a create change with type foodlog and the new entry as payload when offline', async () => {
    vi.stubGlobal('navigator', { onLine: false });

    const result = addFoodEntry(newFoodInput());
    await settleSync();

    expect(cloud.saveToCloud).not.toHaveBeenCalled();
    expect(cloud.addToQueue).toHaveBeenCalledTimes(1);
    expect(cloud.addToQueue).toHaveBeenCalledWith({
      type: 'foodlog',
      action: 'create',
      data: result[0],
    });
  });

  it('queues an update change with the updated entry as payload when offline', async () => {
    vi.stubGlobal('navigator', { onLine: false });
    saveFoodLog([food({ id: 'f1' })]);

    const result = updateFoodEntry('f1', { foods: 'Actualizado' });
    await settleSync();

    expect(cloud.addToQueue).toHaveBeenCalledWith({
      type: 'foodlog',
      action: 'update',
      data: result[0],
    });
    expect(cloud.saveToCloud).not.toHaveBeenCalled();
  });

  it('queues a delete change with the removed entry as payload when offline', async () => {
    vi.stubGlobal('navigator', { onLine: false });
    const original = food({ id: 'f1' });
    saveFoodLog([original]);

    deleteFoodEntry('f1');
    await settleSync();

    expect(cloud.addToQueue).toHaveBeenCalledWith({
      type: 'foodlog',
      action: 'delete',
      data: original,
    });
    expect(cloud.saveToCloud).not.toHaveBeenCalled();
  });

  it('queues the change when the cloud save reports failure', async () => {
    cloud.saveToCloud.mockResolvedValue(false);

    const result = addFoodEntry(newFoodInput());
    await settleSync();

    expect(cloud.saveToCloud).toHaveBeenCalledWith(UID, 'foodlog', result);
    expect(cloud.addToQueue).toHaveBeenCalledWith({
      type: 'foodlog',
      action: 'create',
      data: result[0],
    });
  });

  it('swallows queue failures because the local write already succeeded', async () => {
    vi.stubGlobal('navigator', { onLine: false });
    cloud.addToQueue.mockImplementation(() => { throw new Error('storage unavailable'); });

    const result = addFoodEntry(newFoodInput());
    await expect(settleSync()).resolves.toBeUndefined();

    expect(cloud.addToQueue).toHaveBeenCalledTimes(1);
    expect(loadFoodLog()).toEqual(result);
  });

  it('treats a missing navigator as online and attempts the cloud save', async () => {
    vi.stubGlobal('navigator', undefined);

    addFoodEntry(newFoodInput());
    await settleSync();

    expect(cloud.saveToCloud).toHaveBeenCalledTimes(1);
    expect(cloud.addToQueue).not.toHaveBeenCalled();
  });

  it('treats navigator.onLine true as online and attempts the cloud save', async () => {
    vi.stubGlobal('navigator', { onLine: true });

    addFoodEntry(newFoodInput());
    await settleSync();

    expect(cloud.saveToCloud).toHaveBeenCalledTimes(1);
    expect(cloud.addToQueue).not.toHaveBeenCalled();
  });
});

describe('sync guards and error handling', () => {
  it('does not sync when a configured user has no active session', async () => {
    cloud.isFirebaseConfigured.mockReturnValue(true);
    cloud.getFirebaseAuth.mockReturnValue({ currentUser: undefined });

    addFoodEntry(newFoodInput());
    await settleSync();

    expect(cloud.getFirebaseAuth).toHaveBeenCalled();
    expect(cloud.saveToCloud).not.toHaveBeenCalled();
    expect(cloud.addToQueue).not.toHaveBeenCalled();
  });

  it('does not sync when reading auth throws (demo/invalid session)', async () => {
    cloud.isFirebaseConfigured.mockReturnValue(true);
    cloud.getFirebaseAuth.mockImplementation(() => { throw new Error('auth unavailable'); });

    addFoodEntry(newFoodInput());
    await settleSync();

    expect(cloud.saveToCloud).not.toHaveBeenCalled();
    expect(cloud.addToQueue).not.toHaveBeenCalled();
  });

  it('queues cloud rejections and keeps the serialized sync chain usable', async () => {
    signIn();
    cloud.saveToCloud.mockRejectedValue(new Error('network down'));

    addFoodEntry(newFoodInput());
    addFoodEntry(newFoodInput());
    await expect(settleSync()).resolves.toBeUndefined();

    expect(cloud.saveToCloud).toHaveBeenCalledTimes(2);
    expect(cloud.addToQueue).toHaveBeenCalledTimes(2);
  });

  it('skips syncing a delete when no entry matched the id', async () => {
    signIn();
    saveFoodLog([food({ id: 'f1' })]);

    const result = deleteFoodEntry('no-existe');
    await settleSync();

    expect(result.map(e => e.id)).toEqual(['f1']);
    expect(cloud.saveToCloud).not.toHaveBeenCalled();
    expect(cloud.addToQueue).not.toHaveBeenCalled();
  });

  it('skips syncing an update when no entry matched the id', async () => {
    signIn();
    saveFoodLog([food({ id: 'f1' })]);

    const result = updateFoodEntry('no-existe', { carbs: 99 });
    await settleSync();

    expect(result).toEqual([food({ id: 'f1' })]);
    expect(cloud.saveToCloud).not.toHaveBeenCalled();
    expect(cloud.addToQueue).not.toHaveBeenCalled();
  });
});

describe('date-based food log selectors', () => {
  it('getTodayFoodLog only returns entries dated today', () => {
    const today = new Date().toISOString();
    const yesterday = new Date(Date.now() - DAY).toISOString();
    saveFoodLog([
      food({ id: 'today', date: today }),
      food({ id: 'yesterday', date: yesterday }),
    ]);

    expect(getTodayFoodLog().map(e => e.id)).toEqual(['today']);
  });

  it('getWeekFoodLog only returns entries from the last seven days', () => {
    const recent = new Date(Date.now() - 2 * DAY).toISOString();
    const old = new Date(Date.now() - 8 * DAY).toISOString();
    saveFoodLog([
      food({ id: 'recent', date: recent }),
      food({ id: 'old', date: old }),
    ]);

    expect(getWeekFoodLog().map(e => e.id)).toEqual(['recent']);
  });
});
