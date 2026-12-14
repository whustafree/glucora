import { defineConfig, devices } from '@playwright/test';

/**
 * End-to-end configuration.
 *
 * The app runs without Firebase credentials in this checkout, so every spec
 * exercises the local/demo mode backed by localStorage — no backend needed.
 */
export default defineConfig({
  testDir: './e2e',
  fullyParallel: true,
  reporter: 'list',
  use: {
    baseURL: 'http://127.0.0.1:4173',
    // Keep a trace only when something actually goes wrong on a retry.
    trace: 'on-first-retry',
  },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'] },
    },
  ],
  webServer: {
    command: 'npm run dev -- --host 127.0.0.1 --port 4173',
    url: 'http://127.0.0.1:4173',
    // Reuse a server started by a developer or another agent instead of
    // fighting over the port.
    reuseExistingServer: true,
    timeout: 120_000,
  },
});
