import { Capacitor } from '@capacitor/core';
import { LocalNotifications, type LocalNotificationSchema } from '@capacitor/local-notifications';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Medication } from '../types';
import { formatDoseTime } from '../types';
import {
  alarmsHandledByOS,
  requestMedicationAlarmPermission,
  scheduleMedicationAlarms,
} from './medicationAlarms';

vi.mock('@capacitor/core', () => ({
  Capacitor: { isNativePlatform: vi.fn() },
}));

vi.mock('@capacitor/local-notifications', () => ({
  LocalNotifications: {
    checkPermissions: vi.fn(),
    requestPermissions: vi.fn(),
    cancel: vi.fn(),
    schedule: vi.fn(),
  },
}));

const IDS_KEY = 'diabetes-app-medication-alarm-ids';
const NOW = new Date(2026, 11, 13, 7, 0, 0);
const store = new Map<string, string>();

function med(overrides: Partial<Medication> = {}): Medication {
  return {
    id: 'med-1',
    name: 'Metformina',
    dosage: '500 mg',
    frequencyHours: 8,
    startTime: '08:00',
    enabled: true,
    createdAt: '2026-12-01T00:00:00.000Z',
    ...overrides,
  };
}

function scheduledAt(notification: LocalNotificationSchema): Date {
  const at = notification.schedule?.at;
  if (!at) throw new Error('notification has no schedule.at');
  return at;
}

function scheduledNotifications(): LocalNotificationSchema[] {
  const calls = vi.mocked(LocalNotifications.schedule).mock.calls;
  expect(calls.length).toBe(1);
  return calls[0][0].notifications;
}

beforeEach(() => {
  vi.resetAllMocks();
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(NOW);
  store.clear();
  vi.stubGlobal('localStorage', {
    getItem: (key: string) => store.get(key) ?? null,
    setItem: (key: string, value: string) => { store.set(key, value); },
    removeItem: (key: string) => { store.delete(key); },
  });
  vi.mocked(Capacitor.isNativePlatform).mockReturnValue(true);
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('alarmsHandledByOS', () => {
  it('mirrors the platform reported by Capacitor', () => {
    expect(alarmsHandledByOS()).toBe(true);
    vi.mocked(Capacitor.isNativePlatform).mockReturnValue(false);
    expect(alarmsHandledByOS()).toBe(false);
  });
});

describe('requestMedicationAlarmPermission', () => {
  it('returns true when permission is already granted', async () => {
    vi.mocked(LocalNotifications.checkPermissions).mockResolvedValue({ display: 'granted' });

    await expect(requestMedicationAlarmPermission()).resolves.toBe(true);
    expect(LocalNotifications.requestPermissions).not.toHaveBeenCalled();
  });

  it('requests permission when it is not granted yet', async () => {
    vi.mocked(LocalNotifications.checkPermissions).mockResolvedValue({ display: 'prompt' });
    vi.mocked(LocalNotifications.requestPermissions).mockResolvedValue({ display: 'granted' });

    await expect(requestMedicationAlarmPermission()).resolves.toBe(true);
    expect(LocalNotifications.requestPermissions).toHaveBeenCalledOnce();
  });

  it('returns false when the user denies permission', async () => {
    vi.mocked(LocalNotifications.checkPermissions).mockResolvedValue({ display: 'denied' });
    vi.mocked(LocalNotifications.requestPermissions).mockResolvedValue({ display: 'denied' });

    await expect(requestMedicationAlarmPermission()).resolves.toBe(false);
  });

  it('returns false if the permission check fails', async () => {
    vi.mocked(LocalNotifications.checkPermissions).mockRejectedValue(new Error('unavailable'));

    await expect(requestMedicationAlarmPermission()).resolves.toBe(false);
  });
});

describe('scheduleMedicationAlarms (native)', () => {
  it('expands an interval schedule into 28 upcoming doses', async () => {
    await scheduleMedicationAlarms([med()]);

    const notifications = scheduledNotifications();
    expect(notifications).toHaveLength(28);
    expect(notifications[0].title).toBe('💊 Metformina');
    expect(notifications[0].body).toBe('Toma 500 mg');
    expect(notifications[0].sound).toBe('default');
    expect(scheduledAt(notifications[0]).getTime()).toBe(new Date(2026, 11, 13, 8, 0).getTime());
    expect(formatDoseTime(scheduledAt(notifications[1]))).toBe('16:00');
    expect(LocalNotifications.cancel).not.toHaveBeenCalled();
  });

  it('uses fixed times rather than the interval when a fixed schedule is configured', async () => {
    await scheduleMedicationAlarms([
      med({ scheduleMode: 'fixed', times: ['08:00', '20:00'], frequencyHours: 99 }),
    ]);

    const notifications = scheduledNotifications();
    expect(notifications).toHaveLength(28);
    expect(formatDoseTime(scheduledAt(notifications[0]))).toBe('08:00');
    expect(formatDoseTime(scheduledAt(notifications[1]))).toBe('20:00');
    expect(notifications.every(notification =>
      ['08:00', '20:00'].includes(formatDoseTime(scheduledAt(notification))))).toBe(true);
  });

  it('appends notes to the notification body', async () => {
    await scheduleMedicationAlarms([med({ notes: 'con alimentos' })]);

    expect(scheduledNotifications()[0].body).toBe('Toma 500 mg — con alimentos');
  });

  it('skips disabled medications', async () => {
    await scheduleMedicationAlarms([
      med({ id: 'on', name: 'Activa' }),
      med({ id: 'off', name: 'Inactiva', enabled: false }),
    ]);

    const notifications = scheduledNotifications();
    expect(notifications).toHaveLength(28);
    expect(notifications.every(notification => notification.title === '💊 Activa')).toBe(true);
  });

  it('does not schedule anything when no medication is enabled', async () => {
    store.set(IDS_KEY, '[1000,1001]');

    await scheduleMedicationAlarms([med({ enabled: false })]);

    expect(LocalNotifications.schedule).not.toHaveBeenCalled();
    expect(LocalNotifications.cancel).toHaveBeenCalledWith({
      notifications: [{ id: 1000 }, { id: 1001 }],
    });
    expect(JSON.parse(store.get(IDS_KEY) ?? 'null')).toEqual([]);
  });

  it('derives stable ids and cancels the previous ids when rescheduling', async () => {
    await scheduleMedicationAlarms([med()]);
    const firstIds = scheduledNotifications().map(notification => notification.id);
    expect(new Set(firstIds).size).toBe(28);
    expect(JSON.parse(store.get(IDS_KEY) ?? 'null')).toEqual(firstIds);

    vi.mocked(LocalNotifications.schedule).mockClear();
    await scheduleMedicationAlarms([med()]);

    expect(LocalNotifications.cancel).toHaveBeenCalledWith({
      notifications: firstIds.map(id => ({ id })),
    });
    expect(scheduledNotifications().map(notification => notification.id)).toEqual(firstIds);
  });

  it('swallows scheduling failures instead of rejecting', async () => {
    // A WebView always has window; the web fallback then finds no Notification API.
    vi.stubGlobal('window', {});
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});
    vi.mocked(LocalNotifications.schedule).mockRejectedValue(new Error('native error'));

    await expect(scheduleMedicationAlarms([med()])).resolves.toBeUndefined();
    expect(warn).toHaveBeenCalledOnce();
  });
});
