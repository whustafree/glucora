import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { GlucoseEntry } from '../types';
import {
  formatDate,
  formatTime,
  generateId,
  getDailyStats,
  getGlucoseStatus,
  getLast7DaysEntries,
} from './helpers';

// Only the pure helpers are covered here; storage-backed helpers are left out.
const DAY = 24 * 60 * 60 * 1000;
const NOW = new Date(2026, 11, 13, 12, 0, 0);

function reading(value: number, daysAgo: number, id: string): GlucoseEntry {
  const date = new Date(NOW.getTime() - daysAgo * DAY);
  return { id, date: date.toISOString(), value, createdAt: date.toISOString() };
}

describe('getGlucoseStatus', () => {
  it.each([
    [69, 'Bajo'],
    [0, 'Bajo'],
    [70, 'Normal'],
    [100, 'Normal'],
    [101, 'Elevado'],
    [140, 'Elevado'],
    [141, 'Alto'],
    [200, 'Alto'],
    [201, 'Peligroso'],
    [500, 'Peligroso'],
  ])('classifies %i mg/dL as %s', (value, label) => {
    expect(getGlucoseStatus(value).label).toBe(label);
  });

  it('returns the expected label, color and emoji at category boundaries', () => {
    expect(getGlucoseStatus(69)).toEqual({ label: 'Bajo', color: 'text-blue-500', emoji: '⚠️' });
    expect(getGlucoseStatus(90)).toEqual({ label: 'Normal', color: 'text-green-500', emoji: '✅' });
    expect(getGlucoseStatus(140)).toEqual({ label: 'Elevado', color: 'text-yellow-500', emoji: '📈' });
    expect(getGlucoseStatus(200)).toEqual({ label: 'Alto', color: 'text-orange-500', emoji: '🔴' });
    expect(getGlucoseStatus(201)).toEqual({ label: 'Peligroso', color: 'text-red-600', emoji: '🚨' });
  });
});

describe('formatDate / formatTime', () => {
  it('formats an ISO date with day, month and year in Spanish', () => {
    const formatted = formatDate(new Date(2026, 11, 13, 12, 0).toISOString());

    expect(formatted).toContain('13');
    expect(formatted.toLowerCase()).toContain('dic');
    expect(formatted).toContain('2026');
  });

  it('formats an ISO date with two-digit hours and minutes', () => {
    const formatted = formatTime(new Date(2026, 11, 13, 7, 5).toISOString());

    expect(formatted).toMatch(/07:05/);
  });
});

describe('getDailyStats', () => {
  it('returns zeroed stats and today for empty input', () => {
    expect(getDailyStats([])).toEqual({
      date: new Date().toISOString().split('T')[0],
      average: 0,
      min: 0,
      max: 0,
      entries: 0,
    });
  });

  it('computes average, min, max and count', () => {
    const stats = getDailyStats([reading(100, 0, 'a'), reading(110, 0, 'b'), reading(90, 0, 'c')]);

    expect(stats).toMatchObject({ average: 100, min: 90, max: 110, entries: 3 });
    expect(stats.date).toBe(new Date().toISOString().split('T')[0]);
  });

  it('rounds the average to the nearest integer', () => {
    expect(getDailyStats([reading(100, 0, 'a'), reading(101, 0, 'b')]).average).toBe(101);
  });
});

describe('getLast7DaysEntries', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(NOW);
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('keeps entries within the last seven days, including the boundary', () => {
    const recent = reading(100, 1, 'recent');
    const boundary = reading(90, 7, 'boundary');
    const old = reading(80, 8, 'old');

    expect(getLast7DaysEntries([recent, boundary, old]).map(entry => entry.id)).toEqual([
      'recent',
      'boundary',
    ]);
  });

  it('returns an empty array when every entry is older than a week', () => {
    expect(getLast7DaysEntries([reading(100, 8, 'old'), reading(90, 30, 'older')])).toEqual([]);
  });
});

describe('generateId', () => {
  it('returns a non-empty, unique string on each call', () => {
    const first = generateId();
    const second = generateId();

    expect(typeof first).toBe('string');
    expect(first.length).toBeGreaterThan(0);
    expect(second).not.toBe(first);
  });
});
