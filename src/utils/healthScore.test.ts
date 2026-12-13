import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { GlucoseEntry } from '../types';
import { calculateHealthScore, getWeeklyTrend } from './healthScore';

const DAY = 24 * 60 * 60 * 1000;
// Local noon keeps the UTC day string and the local day in sync.
const NOW = new Date(2026, 11, 13, 12, 0, 0);

function reading(value: number, daysAgo: number, id: string): GlucoseEntry {
  const date = new Date(NOW.getTime() - daysAgo * DAY);
  return { id, date: date.toISOString(), value, createdAt: date.toISOString() };
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(NOW);
});

afterEach(() => {
  vi.useRealTimers();
});

describe('calculateHealthScore', () => {
  it('returns an empty result for no entries', () => {
    expect(calculateHealthScore([])).toEqual({
      score: 0,
      label: 'Sin datos',
      color: 'text-gray-400',
      emoji: '📊',
      details: {
        daysInRange: 0,
        totalDays: 0,
        inRangePercentage: 0,
        averageGlucose: 0,
        consistency: 'regular',
        trend: 'estable',
        readingsPerDay: 0,
      },
    });
  });

  it('gives a perfect score to frequent, stable, in-range readings near the ideal value', () => {
    const entries = [
      reading(90, 0, 'a1'), reading(90, 0, 'a2'), reading(90, 0, 'a3'),
      reading(90, 1, 'b1'), reading(90, 1, 'b2'), reading(90, 1, 'b3'),
      reading(90, 2, 'c1'), reading(90, 2, 'c2'), reading(90, 2, 'c3'),
    ];

    const result = calculateHealthScore(entries);

    expect(result.score).toBe(100);
    expect(result.label).toBe('Excelente');
    expect(result.color).toBe('text-green-500');
    expect(result.emoji).toBe('🏆');
    expect(result.details).toEqual({
      daysInRange: 9,
      totalDays: 9,
      inRangePercentage: 100,
      averageGlucose: 90,
      consistency: 'excelente',
      trend: 'estable',
      readingsPerDay: 3,
    });
  });

  it('treats 70 and 140 as in range but 69 and 141 as out of range', () => {
    const result = calculateHealthScore([
      reading(70, 0, 'low-edge'),
      reading(140, 0, 'high-edge'),
      reading(69, 0, 'just-below'),
      reading(141, 0, 'just-above'),
    ]);

    expect(result.details.daysInRange).toBe(2);
    expect(result.details.totalDays).toBe(4);
    expect(result.details.inRangePercentage).toBe(50);
  });

  it('drops the score when no reading is in range', () => {
    const result = calculateHealthScore([
      reading(300, 0, 'high-1'),
      reading(320, 0, 'high-2'),
      reading(280, 1, 'high-3'),
    ]);

    expect(result.details.inRangePercentage).toBe(0);
    expect(result.details.daysInRange).toBe(0);
    expect(result.score).toBeLessThan(40);
    expect(result.score).toBeGreaterThanOrEqual(0);
  });

  it('ignores entries older than two weeks', () => {
    const result = calculateHealthScore([reading(90, 15, 'old'), reading(300, 20, 'older')]);

    expect(result.details.totalDays).toBe(0);
    expect(result.details.inRangePercentage).toBe(0);
    expect(result.score).toBeLessThan(20);
  });

  it('reports "mejorando" when this week is at least 5 mg/dL lower than last week', () => {
    const result = calculateHealthScore([
      reading(100, 0, 'c1'), reading(100, 1, 'c2'),
      reading(120, 8, 'p1'), reading(120, 9, 'p2'),
    ]);

    expect(result.details.trend).toBe('mejorando');
  });

  it('reports "empeorando" when this week is at least 5 mg/dL higher than last week', () => {
    const result = calculateHealthScore([
      reading(140, 0, 'c1'), reading(140, 1, 'c2'),
      reading(100, 8, 'p1'), reading(100, 9, 'p2'),
    ]);

    expect(result.details.trend).toBe('empeorando');
  });

  it('uses the 5 mg/dL trend boundary and stays stable without a previous week', () => {
    const boundary = calculateHealthScore([
      reading(105, 0, 'c'), reading(100, 8, 'p'),
    ]);
    const underBoundary = calculateHealthScore([
      reading(104, 0, 'c'), reading(100, 8, 'p'),
    ]);
    const noPreviousWeek = calculateHealthScore([reading(200, 0, 'only')]);

    expect(boundary.details.trend).toBe('empeorando');
    expect(underBoundary.details.trend).toBe('estable');
    expect(noPreviousWeek.details.trend).toBe('estable');
  });

  it('always clamps the score between 0 and 100 for extreme values', () => {
    const extreme = calculateHealthScore([reading(1, 0, 'min'), reading(10000, 0, 'max')]);

    expect(extreme.score).toBeGreaterThanOrEqual(0);
    expect(extreme.score).toBeLessThanOrEqual(100);
  });
});

describe('getWeeklyTrend', () => {
  it('returns seven zeroed points for empty input', () => {
    const trend = getWeeklyTrend([]);

    expect(trend).toHaveLength(7);
    expect(trend[6].date).toBe(NOW.toISOString().split('T')[0]);
    expect(trend[0].date).toBe(new Date(NOW.getTime() - 6 * DAY).toISOString().split('T')[0]);
    for (const point of trend) {
      expect(point).toMatchObject({ average: 0, min: 0, max: 0, entries: 0 });
      expect(point.label.length).toBeGreaterThan(0);
    }
    expect(new Set(trend.map(point => point.label)).size).toBe(7);
  });

  it('aggregates readings of the same day and ignores older ones', () => {
    const trend = getWeeklyTrend([
      reading(80, 0, 'today-low'),
      reading(120, 0, 'today-high'),
      reading(100, 1, 'yesterday'),
      reading(300, 10, 'too-old'),
    ]);

    expect(trend[6]).toMatchObject({
      date: NOW.toISOString().split('T')[0],
      entries: 2,
      average: 100,
      min: 80,
      max: 120,
    });
    expect(trend[5]).toMatchObject({
      date: new Date(NOW.getTime() - DAY).toISOString().split('T')[0],
      entries: 1,
      average: 100,
      min: 100,
      max: 100,
    });
    expect(trend.reduce((total, point) => total + point.entries, 0)).toBe(3);
  });
});
