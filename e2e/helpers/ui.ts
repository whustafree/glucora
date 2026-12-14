import type { Locator, Page } from '@playwright/test';
import { dismissOnboarding } from './storage';

/**
 * Navigate to the app and wait until the document has settled.
 *
 * The app has an inline pre-paint theme script, lazy-loaded sections and a
 * service worker (in production/dev builds that expose one). Any of those can
 * swap the execution context right after `goto` resolves, so wait for both the
 * DOM and the network to quiesce before running `page.evaluate` against it.
 */
export async function gotoStable(page: Page): Promise<void> {
  await page.goto('/', { waitUntil: 'domcontentloaded' });
  // A SW `controllerchange` reload or Vite HMR can arrive just after load.
  // `networkidle` ignores WebSockets, so this also works with the dev server.
  await page.waitForLoadState('networkidle').catch(() => {});
  // If a reload was triggered while we were waiting, make sure the final
  // document is also settled before callers start evaluating in it.
  await page.waitForLoadState('domcontentloaded').catch(() => {});
}

/** Open the app at the configured baseURL and clear any first-run overlay. */
export async function openApp(page: Page): Promise<void> {
  await gotoStable(page);
  await dismissOnboarding(page);
}

/**
 * Re-run an evaluation when the browser swaps the JS execution context under
 * us (service-worker reload / HMR navigation). Locators and `page.evaluate`
 * callbacks are safe to re-run: they re-resolve against the new document.
 */
export async function retryOnNavigation<T>(
  page: Page,
  action: () => Promise<T>,
  attempts = 3,
): Promise<T> {
  let lastError: unknown;
  for (let attempt = 0; attempt < attempts; attempt += 1) {
    try {
      return await action();
    } catch (error) {
      lastError = error;
      const message = error instanceof Error ? error.message : String(error);
      const navigationRace =
        /execution context was destroyed|navigation|frame (was )?detached|context was destroyed/i.test(
          message,
        );
      if (attempt === attempts - 1 || !navigationRace) throw error;
      await page.waitForLoadState('domcontentloaded').catch(() => {});
      await page.waitForLoadState('networkidle').catch(() => {});
    }
  }
  throw lastError;
}

/** Wait briefly for a locator to become visible; never throws on timeout. */
export async function waitVisible(locator: Locator, timeout = 2000): Promise<boolean> {
  try {
    await locator.waitFor({ state: 'visible', timeout });
    return true;
  } catch {
    return false;
  }
}

/**
 * Navigate through the primary navigation.
 *
 * The UI is being translated concurrently, so each section is looked up by
 * both its Spanish and English label. Desktop and mobile navs are checked in
 * turn; only the visible one is clickable.
 */
export async function goToSection(page: Page, labels: RegExp[]): Promise<void> {
  for (const label of labels) {
    const navButton = page
      .getByRole('navigation')
      .getByRole('button', { name: label, exact: true })
      .first();
    if (await waitVisible(navButton, 1500)) {
      await navButton.click();
      return;
    }
    const anyButton = page.getByRole('button', { name: label, exact: true }).first();
    if (await waitVisible(anyButton, 1500)) {
      await anyButton.click();
      return;
    }
  }
  throw new Error(`No visible navigation button matched: ${labels.map(String).join(', ')}`);
}

/**
 * Return the first visible locator from a list of alternative locators.
 *
 * Polls briefly so controls rendered behind a Suspense/lazy-loading fallback
 * (or a first-run skeleton) can still be found without weakening callers.
 */
export async function firstVisible(options: Locator[], timeout = 3000): Promise<Locator | null> {
  const deadline = Date.now() + timeout;
  do {
    for (const option of options) {
      const count = await option.count().catch(() => 0);
      for (let index = 0; index < count; index += 1) {
        const candidate = option.nth(index);
        if (await candidate.isVisible().catch(() => false)) return candidate;
      }
    }
    if (Date.now() >= deadline) break;
    await new Promise((resolve) => setTimeout(resolve, 100));
  } while (Date.now() < deadline);
  return null;
}

/** Fill the first visible field from a list of alternative locators. */
export async function fillFirstVisible(options: Locator[], value: string): Promise<Locator> {
  const field = await firstVisible(options);
  if (!field) throw new Error('No visible input matched the provided alternatives');
  await field.fill(value);
  return field;
}

/** Click the first visible button from a list of alternative locators. */
export async function clickFirstVisible(options: Locator[]): Promise<Locator> {
  const button = await firstVisible(options);
  if (!button) throw new Error('No visible button matched the provided alternatives');
  await button.click();
  return button;
}

/** Current local clock time, HH:mm, offset by the given number of hours. */
export function clockInHours(offsetHours: number): string {
  const date = new Date(Date.now() + offsetHours * 60 * 60 * 1000);
  return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`;
}
