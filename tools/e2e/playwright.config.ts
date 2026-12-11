import { defineConfig } from '@playwright/test';

// Läuft im Netzwerk-Namensraum des Web-Containers: http://localhost:8480 ist dort der Eingangspunkt.
export default defineConfig({
  testDir: '.',
  timeout: 60_000,
  workers: 1,
  reporter: [['list'], ['junit', { outputFile: 'test-results/e2e-junit.xml' }]],
  use: {
    baseURL: process.env.TP_E2E_BASE_URL ?? 'http://localhost:8480',
    viewport: { width: 1440, height: 900 },
    locale: 'de-CH',
    timezoneId: 'Europe/Zurich',
  },
});
