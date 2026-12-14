import { expect, test } from '@playwright/test';
import { gotoStable, retryOnNavigation } from './helpers/ui';

test.describe('PWA metadata and service worker', () => {
  test('exposes a manifest link and icon links', async ({ page }) => {
    // Wait for the document to settle: the inline pre-paint theme script and a
    // possible service-worker-driven reload can otherwise destroy the JS
    // execution context between `goto` and `evaluateAll` below.
    await gotoStable(page);

    const manifestHrefs = await retryOnNavigation(page, () =>
      page
        .locator('link[rel="manifest"]')
        .evaluateAll((elements) =>
          elements.map((element) => element.getAttribute('href') ?? ''),
        ),
    );
    expect(manifestHrefs.some((href) => /manifest\.webmanifest/.test(href))).toBe(true);

    // <link rel="icon"> and <link rel="apple-touch-icon"> both match here.
    const iconHrefs = await retryOnNavigation(page, () =>
      page
        .locator('link[rel~="icon"]')
        .evaluateAll((elements) =>
          elements.map((element) => element.getAttribute('href') ?? ''),
        ),
    );
    expect(iconHrefs.some((href) => /\.(png|svg|ico)(?:\?|$)/i.test(href))).toBe(true);

    // vite-plugin-pwa only emits the manifest asset in a production build.
    // Vite's dev fallback answers unknown paths with index.html, so verify the
    // content type before trying to parse JSON.
    const manifestResponse = await page.request.get('/manifest.webmanifest');
    if (
      manifestResponse.ok() &&
      /application\/(?:manifest\+)?json/.test(manifestResponse.headers()['content-type'] ?? '')
    ) {
      const manifest = (await manifestResponse.json()) as {
        short_name?: string;
        icons?: unknown[];
      };
      expect(manifest.short_name).toBe('Glucora');
      expect(manifest.icons?.length).toBeGreaterThan(0);
    } else {
      test.info().annotations.push({
        type: 'note',
        description:
          'Dev server does not emit a real /manifest.webmanifest (vite-plugin-pwa build-time asset); only the link tag is verifiable here.',
      });
    }
  });

  test('registers a service worker when the server exposes one', async ({ page }) => {
    await gotoStable(page);

    const supported = await retryOnNavigation(page, () =>
      page.evaluate(() => 'serviceWorker' in navigator),
    );
    expect(supported, 'Chromium should expose navigator.serviceWorker').toBe(true);

    const expectedScope = new URL('/', page.url()).href;
    const existingScopes = await retryOnNavigation(page, () =>
      page.evaluate(() =>
        navigator.serviceWorker.getRegistrations().then((registrations) =>
          registrations.map((registration) => registration.scope),
        ),
      ),
    );
    if (existingScopes.some((scope) => scope.startsWith(expectedScope))) {
      // Already registered (e.g. by the app's auto-update registration).
      return;
    }

    const swResponse = await page.request.get('/sw.js');
    const swContentType = swResponse.headers()['content-type'] ?? '';
    // In dev, Vite's SPA fallback returns index.html (HTML, not JavaScript)
    // for the missing /sw.js — registering it would throw a SecurityError.
    if (!swResponse.ok() || !/javascript/.test(swContentType)) {
      test.skip(
        true,
        'Vite dev server does not generate a real /sw.js (vite-plugin-pwa devOptions are disabled); run this spec against a production preview to exercise registration.',
      );
      return;
    }

    const scope = await retryOnNavigation(page, () =>
      page.evaluate(async () => {
        const registration = await navigator.serviceWorker.register('/sw.js');
        await navigator.serviceWorker.ready;
        return registration.scope;
      }),
    );
    expect(scope).toContain(expectedScope);
  });
});
