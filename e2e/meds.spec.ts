import { expect, test, type Page } from '@playwright/test';
import {
  STORAGE_KEYS,
  dismissOnboarding,
  readStoredJson,
  resetAppState,
} from './helpers/storage';
import { clockInHours, fillFirstVisible, openApp } from './helpers/ui';

interface StoredMedication {
  id: string;
  name: string;
  dosage: string;
  scheduleMode?: 'interval' | 'fixed';
  times?: string[];
  enabled: boolean;
}

async function openMedications(page: Page): Promise<void> {
  await page
    .getByRole('navigation')
    .getByRole('button', { name: /^medicamentos$|^medications$/i, exact: true })
    .first()
    .click();
  await expect(
    page.getByRole('heading', { name: /^medicamentos$|^medications$/i }).first(),
  ).toBeVisible();
}

test.describe('Medication flow (local/demo mode)', () => {
  test.beforeEach(async ({ page }) => {
    await resetAppState(page);
  });

  test('adds a medication with fixed times, shows the next dose, and persists it', async ({ page }) => {
    const name = 'Metformina E2E';
    const firstTime = clockInHours(2);
    const secondTime = clockInHours(6);

    await openApp(page);
    await openMedications(page);

    await page
      .getByRole('button', { name: /agregar medicamento|add medication/i })
      .first()
      .click();
    await expect(
      page.getByRole('heading', { name: /nuevo medicamento|new medication/i }).first(),
    ).toBeVisible();

    await fillFirstVisible(
      [
        page.getByRole('textbox', { name: /nombre del medicamento|medication name/i }),
        page.getByPlaceholder(/metformina|insulina/i),
      ],
      name,
    );

    // Default dosage (500 mg) is fine; choose explicit clock times.
    await clickFixedTimes(page);
    const timeInputs = page.locator('input[type="time"]');
    await expect(timeInputs).toHaveCount(2);
    await timeInputs.nth(0).fill(firstTime);
    await timeInputs.nth(1).fill(secondTime);

    await page
      .getByRole('button', { name: /guardar medicamento|save medication/i })
      .first()
      .click();

    // Both the summary card and the medication row surface the next dose.
    await expect(page.getByText(name).first()).toBeVisible();
    await expect(
      page.getByText(/próxima dosis|next dose|hora de tomar|time to take/i).first(),
    ).toBeVisible();
    // The configured times are rendered in the medication card.
    await expect(page.getByText(new RegExp(`\\b${escapeRegExp(firstTime)}\\b`)).first()).toBeVisible();

    const stored = await readStoredJson<StoredMedication[]>(page, STORAGE_KEYS.medications);
    const saved = stored?.find((med) => med.name === name);
    expect(saved, 'medication should be written to localStorage').toBeDefined();
    expect(saved?.scheduleMode).toBe('fixed');
    expect(saved?.times).toEqual([firstTime, secondTime]);
    expect(saved?.enabled).toBe(true);

    // Full reload: the section resets to the dashboard, so navigate back.
    await page.reload();
    await dismissOnboarding(page);
    await openMedications(page);
    await expect(page.getByText(name).first()).toBeVisible();
    await expect(
      page.getByText(/próxima dosis|next dose|hora de tomar|time to take/i).first(),
    ).toBeVisible();
  });
});

async function clickFixedTimes(page: Page): Promise<void> {
  await page
    .getByRole('button', { name: /horarios fijos|fixed times/i })
    .first()
    .click();
}

function escapeRegExp(value: string): string {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}
