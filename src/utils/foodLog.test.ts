import { describe, expect, it } from 'vitest';
import type { FoodLogEntry } from '../types';
import { getFoodLogStats } from './foodLog';

// Only the pure stats helper is covered here; the rest of the module uses localStorage.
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
