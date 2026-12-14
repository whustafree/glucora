import { expect, test } from '@playwright/test';
import {
  STORAGE_KEYS,
  dismissOnboarding,
  readStoredJson,
  resetAppState,
} from './helpers/storage';
import { fillFirstVisible, openApp } from './helpers/ui';

interface GlucoseEntry {
  id: string;
  date: string;
  value: number;
  meal?: string;
  insulin?: number;
  notes?: string;
}

const READING = 123;

async function openHistory(page: import('@playwright/test').Page): Promise<void> {
  await page
    .getByRole('button', { name: /^historial$|^history$/i })
    .first()
    .click();
}

test.describe('Glucose reading flow (local/demo mode)', () => {
  test.beforeEach(async ({ page }) => {
    await resetAppState(page);
  });

  test('adds a reading and shows it in the dashboard history', async ({ page }) => {
    await openApp(page);

    await expect(
      page.getByRole('heading', { name: /monitoreo de glucosa|glucose monitoring/i }).first(),
    ).toBeVisible();

    // The collapsed "Nueva Medición" control is the primary quick-add button.
    await page
      .getByRole('button', { name: /nueva medición|new (glucose )?reading/i })
      .first()
      .click();

    // Labels in the form are not associated with their inputs in every build,
    // so fall back to the placeholder / the numeric field inside the form.
    await fillFirstVisible(
      [
        page.getByRole('spinbutton', { name: /glucosa|glucose/i }),
        page.getByPlaceholder(/ej:?\s*110|e\.g\.?\s*110/i),
        page.locator('form input[type="number"]').first(),
      ],
      String(READING),
    );

    await page
      .getByRole('button', {
        name: /registrar medición|save (glucose )?reading/i,
      })
      .first()
      .click();

    // The form collapses after a successful submit.
    await expect(
      page.getByRole('button', { name: /nueva medición|new (glucose )?reading/i }).first(),
    ).toBeVisible();

    await openHistory(page);

    // The history row renders both a value badge and "123 mg/dL".
    await expect(page.getByText(new RegExp(`^${READING}(?:\\s*mg/dL)?$`, 'i')).first()).toBeVisible();

    const entries = await readStoredJson<GlucoseEntry[]>(page, STORAGE_KEYS.glucose);
    expect(entries?.some((entry) => entry.value === READING)).toBe(true);

    // The new reading is still present after a full reload.
    await page.reload();
    await dismissOnboarding(page);
    await openHistory(page);
    await expect(page.getByText(new RegExp(`^${READING}(?:\\s*mg/dL)?$`, 'i')).first()).toBeVisible();
  });
});
