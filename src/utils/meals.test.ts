import { describe, expect, it } from 'vitest';
import type { MealSlot } from '../types';
import {
  generateWeeklyMealPlan,
  getAllRecipes,
  getMealSuggestionForGlucose,
  getRecipeById,
  getRecipesByMealSlot,
  searchRecipes,
} from './meals';

const SLOTS: MealSlot[] = ['desayuno', 'snack_am', 'almuerzo', 'snack_pm', 'cena'];

describe('recipe lookups', () => {
  it('exposes unique, diabetic-friendly recipes with positive nutrition', () => {
    const recipes = getAllRecipes();

    expect(recipes.length).toBeGreaterThan(0);
    expect(new Set(recipes.map(recipe => recipe.id)).size).toBe(recipes.length);
    expect(recipes.every(recipe => recipe.diabeticFriendly && recipe.glycemicIndex === 'bajo')).toBe(true);
    expect(recipes.every(recipe => recipe.nutrition.calories > 0 && recipe.nutrition.carbs >= 0)).toBe(true);
  });

  it('filters every meal slot without empty results', () => {
    for (const slot of SLOTS) {
      const recipes = getRecipesByMealSlot(slot);

      expect(recipes.length).toBeGreaterThan(0);
      expect(recipes.every(recipe => recipe.mealSlot === slot)).toBe(true);
    }
  });

  it('finds a recipe by id and returns undefined for an unknown id', () => {
    expect(getRecipeById('break-01')?.name).toBe('Omelette de claras con espinacas y champiñones');
    expect(getRecipeById('does-not-exist')).toBeUndefined();
  });
});

describe('searchRecipes', () => {
  it('returns every recipe for an empty query', () => {
    expect(searchRecipes('')).toHaveLength(getAllRecipes().length);
  });

  it('matches names case-insensitively', () => {
    const results = searchRecipes('OMELETTE');

    expect(results.length).toBeGreaterThan(0);
    expect(results.every(recipe => recipe.name.toLowerCase().includes('omelette'))).toBe(true);
  });

  it('matches tags and descriptions', () => {
    expect(searchRecipes('alto_proteina').every(recipe =>
      recipe.tags.includes('alto_proteina'))).toBe(true);
    expect(searchRecipes('overnight').map(recipe => recipe.id)).toEqual(['break-02']);
  });

  it('returns no results for a query that matches nothing', () => {
    expect(searchRecipes('zzz-no-existe')).toEqual([]);
  });
});

describe('generateWeeklyMealPlan', () => {
  it('builds seven ordered days with five meals and summed nutrition', () => {
    const plan = generateWeeklyMealPlan();

    expect(plan.map(day => day.day)).toEqual([
      'Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo',
    ]);
    for (const day of plan) {
      expect(day.meals.map(meal => meal.slot)).toEqual(SLOTS);
      expect(day.meals.every(meal => meal.recipe.mealSlot === meal.slot)).toBe(true);
      expect(day.meals.every(meal => meal.portion === '1 porción')).toBe(true);
      expect(day.totalNutrition.calories).toBe(
        day.meals.reduce((total, meal) => total + meal.recipe.nutrition.calories, 0));
      expect(day.totalNutrition.protein).toBe(
        Math.round(day.meals.reduce((total, meal) => total + meal.recipe.nutrition.protein, 0) * 10) / 10);
    }
  });

  it('is deterministic and varies recipes across days', () => {
    const plan = generateWeeklyMealPlan();

    expect(generateWeeklyMealPlan()).toEqual(plan);
    expect(new Set(plan.map(day => day.meals[0].recipe.id)).size).toBeGreaterThan(1);
  });
});

describe('getMealSuggestionForGlucose', () => {
  it.each([
    [69, '⚠️ Glucosa baja'],
    [70, '✅ Glucosa normal'],
    [100, '✅ Glucosa normal'],
    [101, '📈 Glucosa ligeramente elevada'],
    [140, '📈 Glucosa ligeramente elevada'],
    [141, '🔴 Glucosa alta'],
    [200, '🔴 Glucosa alta'],
    [201, '🚨 ¡Glucosa peligrosamente alta!'],
  ])('gives a usable suggestion at %i mg/dL', (value, titlePrefix) => {
    const suggestion = getMealSuggestionForGlucose(value);

    expect(suggestion.title.startsWith(titlePrefix)).toBe(true);
    expect(suggestion.suggestion.length).toBeGreaterThan(0);
    expect(suggestion.foods.length).toBeGreaterThan(0);
    expect(suggestion.avoid.length).toBeGreaterThan(0);
  });

  it('returns five distinct recommendations for the five glucose ranges', () => {
    const titles = [69, 100, 140, 200, 201].map(value => getMealSuggestionForGlucose(value).title);

    expect(new Set(titles).size).toBe(5);
  });
});
