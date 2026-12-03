import { defineConfig, devices } from '@playwright/test';

const deployed = process.env['CAR_HMS_E2E_BASE_URL'];

export default defineConfig({
  testDir: './e2e',
  workers: 1,
  retries: 0,
  timeout: 120_000,
  use: {
    baseURL: deployed ?? 'http://localhost:4200',
    // Playwright traces include form inputs and request bodies, including the demo password.
    trace: 'off',
    screenshot: 'only-on-failure',
    ...devices['Desktop Chrome'],
  },
  webServer: deployed ? undefined : {
    command: 'npm start',
    url: 'http://localhost:4200',
    reuseExistingServer: !process.env['CI'],
    timeout: 120_000,
  },
});
