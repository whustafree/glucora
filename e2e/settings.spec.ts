import { expect, test, type Locator, type Page } from '@playwright/test';
import {
  STORAGE_KEYS,
  readStoredValue,
  resetAppState,
  seedLocalStorage,
} from './helpers/storage';
import { firstVisible, openApp, retryOnNavigation, waitVisible } from './helpers/ui';

const SETTINGS_HEADING = /configuración de cuenta|account settings/i;

async function openSettings(page: Page): Promise<void> {
  const settingsHeading = page.getByRole('heading', { name: SETTINGS_HEADING }).first();

  // Fast path in case the section is already open.
  if (await waitVisible(settingsHeading, 400)) return;

  // 1) Some builds expose "Ajustes / Settings" in the primary navigation.
  const navSettings = page
    .getByRole('navigation')
    .getByRole('button', { name: /^ajustes$|^settings$/i })
    .first();
  if (await waitVisible(navSettings, 600)) {
    await navSettings.click();
  } else {
    // 2) Current demo-mode path: the dashboard's "Ajustar metas / Adjust
    //    targets" link. The dashboard shows a short lazy-load skeleton, so
    //    wait for the button instead of probing `isVisible()` once (the old
    //    race fell through to the user-menu branch).
    const adjustTargets = page
      .getByRole('button', { name: /ajustar metas|adjust targets/i })
      .first();
    if (await waitVisible(adjustTargets, 5000)) {
      await adjustTargets.click();
    } else {
      // 3) Authenticated builds hide settings behind the user menu. Only take
      //    this route when that menu actually exists (it never does in
      //    local/demo mode) — clicking a missing button just times out.
      const userMenu = page
        .getByRole('button', { name: /menú de usuario|user menu|profile menu/i })
        .first();
      if (await waitVisible(userMenu, 1000)) {
        await userMenu.click();
        const accountSettings = page.getByRole('button', { name: SETTINGS_HEADING }).first();
        await accountSettings.click();
      }
    }
  }

  await expect(settingsHeading).toBeVisible();
}

async function isDarkTheme(page: Page): Promise<boolean> {
  return retryOnNavigation(page, () =>
    page.evaluate(() => document.documentElement.classList.contains('dark')),
  );
}

test.describe('Settings preferences (defensive: controls added concurrently)', () => {
  test.beforeEach(async ({ page }) => {
    await resetAppState(page);
    // Start from a known preference state once, before the app boots. One
    // glucose reading is seeded so the dashboard exposes "Ajustar metas",
    // the demo-mode entry point to settings.
    await seedLocalStorage(page, {
      [STORAGE_KEYS.theme]: 'dark',
      [STORAGE_KEYS.language]: 'es',
      [STORAGE_KEYS.glucose]: JSON.stringify([
        {
          id: 'e2e-seed-reading',
          date: new Date().toISOString(),
          value: 110,
          createdAt: new Date().toISOString(),
        },
      ]),
    });
  });

  test('opens the settings screen', async ({ page }) => {
    await openApp(page);
    await openSettings(page);

    // The Account tab hosts the theme / language / unit preference groups.
    // Match their accessible names in both Spanish and English.
    const themeGroup = page.getByRole('group', { name: /^tema$|^theme$/i }).first();
    const languageGroup = page.getByRole('group', { name: /^idioma$|^language$/i }).first();
    const unitGroup = page
      .getByRole('group', { name: /^unidad de glucosa$|^glucose unit$/i })
      .first();

    await expect(themeGroup).toBeVisible();
    await expect(languageGroup).toBeVisible();
    await expect(unitGroup).toBeVisible();

    // Each group exposes real, labelled buttons (not just an unlabelled div).
    await expect(
      themeGroup
        .getByRole('button', { name: /^claro$|^light$|^oscuro$|^dark$/i })
        .first(),
    ).toBeVisible();
    await expect(
      languageGroup.getByRole('button', { name: /^español$|^english$/i }).first(),
    ).toBeVisible();
    await expect(
      unitGroup.getByRole('button', { name: /^mg\/dl$|^mmol\/l$/i }).first(),
    ).toBeVisible();
  });

  test('toggles the theme when the preference control exists', async ({ page }) => {
    await openApp(page);
    await openSettings(page);

    const currentlyDark = await isDarkTheme(page);
    const candidates: Locator[] = [
      page.getByRole('switch', { name: /tema|theme/i }),
      ...(currentlyDark
        ? [page.getByRole('button', { name: /^claro$|^light$/i })]
        : [page.getByRole('button', { name: /^oscuro$|^dark$/i })]),
    ];
    const control = await firstVisible(candidates, 5000);
    if (!control) throw new Error('The theme preference control was not rendered in Settings');

    const role = await control.getAttribute('role');
    await control.click();

    await expect
      .poll(async () => isDarkTheme(page), { message: 'document should switch color theme' })
      .toBe(!currentlyDark);
    expect.soft(await readStoredValue(page, STORAGE_KEYS.theme)).toBe(
      currentlyDark ? 'light' : 'dark',
    );
    // The control itself should reflect the change when it exposes state.
    if (role === 'switch') {
      await expect(control).toHaveAttribute('aria-checked', String(!currentlyDark));
    } else if ((await control.getAttribute('aria-pressed')) !== null) {
      await expect(control).toHaveAttribute('aria-pressed', 'true');
    }
  });

  test('switches the language when the preference control exists', async ({ page }) => {
    await openApp(page);
    await openSettings(page);

    const control = await firstVisible(
      [
        page
          .getByRole('group', { name: /^idioma$|^language$/i })
          .getByRole('button', { name: /^english$/i }),
        page.getByRole('button', { name: /english|inglés|ingles/i }),
        page.getByRole('switch', { name: /idioma|language/i }),
        page.getByRole('combobox', { name: /idioma|language/i }),
      ],
      5000,
    );
    if (!control) throw new Error('The language preference control was not rendered in Settings');

    if ((await control.evaluate((el) => el.tagName)) === 'SELECT') {
      await control.selectOption('en');
    } else {
      await control.click();
    }

    await expect
      .poll(async () => page.evaluate(() => document.documentElement.lang), {
        message: 'document language should follow the selected preference',
      })
      .toBe('en');
    expect.soft(await readStoredValue(page, STORAGE_KEYS.language)).toBe('en');
  });
});
