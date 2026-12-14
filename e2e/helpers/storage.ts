import type { Page } from '@playwright/test';

/** localStorage keys used by the app's local/demo mode. */
export const STORAGE_KEYS = {
  glucose: 'diabetes-app-entries',
  medications: 'diabetes-app-medications',
  theme: 'diabetes-app-theme',
  language: 'diabetes-app-language',
  unit: 'diabetes-app-glucose-unit',
  demoUser: 'diabetes-app-demo-user',
} as const;

const APP_KEYS = Object.values(STORAGE_KEYS);

/**
 * Clear app state before the first page load of a test.
 *
 * The init script is guarded by a sessionStorage marker, so a later
 * `page.reload()` does not wipe data the test just created — important for
 * the persistence checks.
 */
export async function resetAppState(page: Page): Promise<void> {
  await page.addInitScript((keys: string[]) => {
    const marker = '__e2e_app_state_reset__';
    if (sessionStorage.getItem(marker)) return;
    keys.forEach((key) => localStorage.removeItem(key));
    sessionStorage.setItem(marker, '1');
  }, [...APP_KEYS]);
}

/**
 * Seed raw localStorage values once (before the app boots). Values are
 * written verbatim, so callers pass JSON.stringify(...) for structured data
 * and plain strings for settings such as theme/language.
 */
export async function seedLocalStorage(
  page: Page,
  values: Record<string, string>,
): Promise<void> {
  const marker = `__e2e_seed_${Object.keys(values).join('_')}__`;
  await page.addInitScript(
    ({ seed, seedMarker }: { seed: Record<string, string>; seedMarker: string }) => {
      if (sessionStorage.getItem(seedMarker)) return;
      Object.entries(seed).forEach(([key, value]) => localStorage.setItem(key, value));
      sessionStorage.setItem(seedMarker, '1');
    },
    { seed: values, seedMarker: marker },
  );
}

export async function readStoredValue(page: Page, key: string): Promise<string | null> {
  return page.evaluate((storageKey) => localStorage.getItem(storageKey), key);
}

export async function readStoredJson<T>(page: Page, key: string): Promise<T | null> {
  const raw = await readStoredValue(page, key);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as T;
  } catch {
    return null;
  }
}

/** Some builds show a first-run onboarding hint; dismiss it if present. */
export async function dismissOnboarding(page: Page): Promise<void> {
  const gotIt = page.getByRole('button', { name: /entendido|got it|descartar|dismiss/i }).first();
  try {
    // The hint is rendered outside the lazy-loaded section, but still wait for
    // it so a slow first paint cannot hide it from a non-waiting isVisible().
    await gotIt.waitFor({ state: 'visible', timeout: 1500 });
    await gotIt.click();
  } catch {
    // No onboarding hint in this build/state — nothing to dismiss.
  }
}
