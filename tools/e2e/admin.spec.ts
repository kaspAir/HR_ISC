import { expect, test, type Page } from '@playwright/test';

/**
 * End-to-End-Test der Administrationsoberfläche gegen die laufende lokale Umgebung
 * (Keycloak, Backend, PostgreSQL, synthetische Testdaten). Erzeugt zugleich die Screenshots
 * für den Inkrementbericht (docs/screenshots).
 */
const PASSWORD = process.env.TP_DEV_USER_PASSWORD ?? '';
const OUT = process.env.TP_SCREENSHOT_DIR ?? 'screenshots';

async function shot(page: Page, name: string) {
  await page.screenshot({ path: `${OUT}/${name}.png`, fullPage: false });
}

async function login(page: Page, username: string, capture = false) {
  await page.goto('/');
  await expect(page.getByRole('button', { name: 'Anmelden' })).toBeVisible();
  if (capture) await shot(page, '01-anmeldung');
  await page.getByRole('button', { name: 'Anmelden' }).click();
  await page.locator('#username').fill(username);
  await page.locator('#password').fill(PASSWORD);
  if (capture) await shot(page, '02-identity-provider');
  await page.locator('#kc-login').click();
  await expect(page.locator('.topbar')).toBeVisible();
}

test.beforeAll(() => {
  expect(PASSWORD, 'TP_DEV_USER_PASSWORD muss gesetzt sein').not.toBe('');
});

test('Organisationsadministration: Struktur, Typen, Benutzer, Rollen, Audit', async ({ page }) => {
  await login(page, 'admin', true);

  // Struktur
  await expect(page.getByRole('heading', { name: 'Organisation', level: 1 })).toBeVisible();
  await expect(page.getByText('Beispielorganisation (synthetisch)')).toBeVisible();
  await page.getByRole('button', { name: /Team Atlas/ }).click();
  await expect(page.getByRole('heading', { name: 'Team Atlas' })).toBeVisible();
  await shot(page, '03-organisation');

  // Neue Einheit anlegen (eindeutiger Name, damit der Test wiederholbar ist)
  const teamName = `Team Nova ${Date.now().toString(36).slice(-4)}`;
  await page.getByRole('button', { name: /VS Register/ }).click();
  await page.getByRole('button', { name: '+ Untereinheit' }).click();
  await page.getByLabel('Name').fill(teamName);
  await page.getByLabel('Typ').selectOption({ label: 'Team' });
  await page.getByLabel(/Grössenband/).selectOption('5-9');
  await page.getByLabel(/Begründung/).fill('Neues Team (E2E-Test)');
  await page.getByRole('button', { name: 'Speichern' }).click();
  await expect(page.getByText(`«${teamName}» wurde angelegt.`)).toBeVisible();

  // Verschieben mit künftigem Stichtag
  await page.getByRole('button', { name: teamName }).click();
  await page.getByRole('button', { name: 'Verschieben' }).click();
  await page.getByLabel('Neue übergeordnete Einheit').selectOption({ label: '    VS Zahlungsverkehr' }).catch(async () => {
    const opt = page.locator('select option', { hasText: 'VS Zahlungsverkehr' }).first();
    await page.getByLabel('Neue übergeordnete Einheit').selectOption(await opt.getAttribute('value') ?? '');
  });
  const future = new Date(Date.now() + 30 * 864e5).toISOString().slice(0, 10);
  await page.getByLabel(/Gültig ab/).fill(future);
  await page.getByLabel(/Begründung/).fill('Reorganisation (E2E-Test)');
  await shot(page, '04-verschieben-mit-stichtag');
  await page.getByRole('button', { name: 'Speichern' }).click();
  await expect(page.getByText(/wurde verschoben/)).toBeVisible();
  await expect(page.locator('.timeline li')).toHaveCount(2);
  await shot(page, '05-historie-nach-verschiebung');

  // Zyklus wird verhindert: Bereich Entwicklung unter VS Zahlungsverkehr
  await page.getByRole('button', { name: /Bereich Entwicklung/ }).click();
  await page.getByRole('button', { name: 'Verschieben' }).click();
  const select = page.getByLabel('Neue übergeordnete Einheit');
  const options = await select.locator('option').allTextContents();
  expect(options.some((o) => o.includes('VS Zahlungsverkehr'))).toBe(false); // Nachfahren ausgeschlossen
  await page.getByRole('button', { name: 'Abbrechen' }).click();

  // Archivieren mit aktiven Untereinheiten wird abgelehnt
  await page.getByRole('button', { name: /^Stab/ }).click();
  await page.getByRole('button', { name: 'Archivieren' }).click();
  await page.locator('.dialog').getByRole('button', { name: 'Archivieren' }).click();
  await expect(page.locator('.dialog .notice-error')).toContainText('Aktive Einheiten');
  await shot(page, '06-archivieren-abgelehnt');
  await page.getByRole('button', { name: 'Abbrechen' }).click();

  // Einheitstypen
  await page.getByRole('link', { name: 'Einheitstypen' }).click();
  await expect(page.getByRole('cell', { name: 'Value Stream' }).first()).toBeVisible();
  await shot(page, '07-einheitstypen');

  // Benutzer & Berechtigungen
  await page.getByRole('link', { name: 'Benutzer & Berechtigungen' }).click();
  await page.getByRole('button', { name: /Führung VS Zahlungsverkehr/ }).click();
  await expect(page.getByRole('cell', { name: /VS Zahlungsverkehr inkl. Untereinheiten/ })).toBeVisible();
  await shot(page, '08-benutzer-zuweisungen');

  // SoD: Rechteausweitung wird abgelehnt (Organisationsadministration besitzt z. B. kein RESULT_READ)
  await page.getByRole('button', { name: '+ Rolle zuweisen' }).click();
  await page.locator('.dialog select').first().selectOption({ label: 'Teamleitung' });
  await page.locator('.dialog').getByRole('button', { name: 'Zuweisen', exact: true }).click();
  await expect(page.locator('.dialog .notice-error')).toContainText('das Sie im gewählten Bereich nicht besitzen');
  await shot(page, '09-rechteausweitung-abgelehnt');
  await page.getByRole('button', { name: 'Abbrechen' }).click();

  // Rollen
  await page.getByRole('link', { name: 'Rollen' }).click();
  await expect(page.getByText('Token-Verteilung')).toBeVisible();
  await shot(page, '10-rollen');

  // Audit
  await page.getByRole('link', { name: 'Audit-Protokoll' }).click();
  await page.getByRole('button', { name: 'Kette prüfen' }).click();
  await expect(page.getByText(/Kette intakt/)).toBeVisible();
  await shot(page, '11-audit-protokoll');
});

test('Führungsperson sieht nur ihren Bereich und kann nichts ändern', async ({ page }) => {
  await login(page, 'fuehrung.zahlungsverkehr');
  await expect(page.getByRole('button', { name: /VS Zahlungsverkehr/ })).toBeVisible();
  await expect(page.getByText('Bereich Betrieb')).toHaveCount(0);
  await expect(page.getByText('Beispielorganisation (synthetisch)')).toHaveCount(0);
  await expect(page.getByRole('link', { name: 'Benutzer & Berechtigungen' })).toHaveCount(0);
  await page.getByRole('button', { name: /Team Cirrus/ }).click();
  await expect(page.getByRole('button', { name: 'Bearbeiten' })).toHaveCount(0);
  await expect(page.getByText(/Nur lesend/)).toBeVisible();
  await shot(page, '12-fuehrung-eingeschraenkte-sicht');
});

test('Bereichsadministration verwaltet nur ihren Teilbaum', async ({ page }) => {
  await login(page, 'orgadmin.entwicklung');
  await expect(page.getByText('Bereich Entwicklung')).toBeVisible();
  await expect(page.getByText('Bereich Betrieb')).toHaveCount(0);
  await expect(page.getByRole('button', { name: '+ Oberste Einheit' })).toHaveCount(0);
  await page.getByRole('button', { name: /Team Gaia/ }).click();
  await expect(page.getByRole('button', { name: 'Bearbeiten' })).toBeVisible();
});

test('Technische Administration hat keinen fachlichen Zugriff', async ({ page }) => {
  await login(page, 'technik');
  await expect(page.getByText('Ihrem Konto sind keine administrativen Funktionen zugewiesen.')).toBeVisible();
  const status = await page.evaluate(async () => {
    const raw = sessionStorage.getItem(Object.keys(sessionStorage).find((k) => k.startsWith('oidc.user')) ?? '');
    const token = raw ? JSON.parse(raw).access_token : '';
    const r = await fetch('/api/org/units', { headers: { Authorization: `Bearer ${token}` } });
    return r.status;
  });
  expect(status).toBe(403);
  await shot(page, '13-technik-ohne-fachzugriff');
});

test('B-001: Bereichsadministration sieht und verwaltet nur Konten ihres Bereichs', async ({ page }) => {
  await login(page, 'orgadmin.entwicklung');
  await page.getByRole('link', { name: 'Benutzer & Berechtigungen' }).click();
  await expect(page.getByRole('button', { name: /Führung VS Zahlungsverkehr/ })).toBeVisible();
  await expect(page.getByRole('button', { name: /Token-Verteilung Betrieb/ })).toHaveCount(0);
  await expect(page.getByRole('button', { name: /Technische Administration/ })).toHaveCount(0);
  await expect(page.getByRole('button', { name: /Datenschutzverantwortung/ })).toHaveCount(0);
  // Fremdes Konto nur über exakten Benutzernamen, sichtbar aber nicht verwaltbar
  await page.getByPlaceholder('benutzername').fill('tokenverteilung.betrieb');
  await page.getByRole('button', { name: 'Suchen', exact: true }).click();
  await expect(page.getByRole('heading', { name: /Token-Verteilung Betrieb/ })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Deaktivieren' })).toHaveCount(0);
  await expect(page.getByText(/ausserhalb Ihres Bereichs/)).toBeVisible();
  await shot(page, '14-bereichsadmin-fremdes-konto');
});

async function apiAs(page: Page, method: string, path: string, body?: unknown): Promise<number> {
  return page.evaluate(
    async ({ method, path, body }) => {
      const raw = sessionStorage.getItem(Object.keys(sessionStorage).find((k) => k.startsWith('oidc.user')) ?? '');
      const token = raw ? JSON.parse(raw).access_token : '';
      const r = await fetch(path, {
        method,
        headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
        body: body ? JSON.stringify(body) : undefined,
      });
      return r.status;
    },
    { method, path, body },
  );
}

test('E-30: Bereichsadministration kann Konten weder deaktivieren noch E-Mail ändern (direkter API-Aufruf)', async ({ page }) => {
  await login(page, 'orgadmin.entwicklung');
  const lookup = await page.evaluate(async () => {
    const raw = sessionStorage.getItem(Object.keys(sessionStorage).find((k) => k.startsWith('oidc.user')) ?? '');
    const token = raw ? JSON.parse(raw).access_token : '';
    const r = await fetch('/api/iam/users/lookup?username=teamleitung.atlas', { headers: { Authorization: `Bearer ${token}` } });
    return { status: r.status, body: await r.json() };
  });
  expect(lookup.status).toBe(200);
  expect(Object.keys(lookup.body).sort()).toEqual(['displayName', 'id', 'username']);
  expect(await apiAs(page, 'PUT', `/api/iam/users/${lookup.body.id}`, { status: 'DISABLED' })).toBe(403);
  expect(await apiAs(page, 'PUT', `/api/iam/users/${lookup.body.id}`, { email: 'x@teampulse.invalid' })).toBe(403);
  expect(await apiAs(page, 'GET', '/api/iam/users/lookup?username=team%25')).toBe(400);
});

test('E-30a: Benutzeradministration verwaltet Konten, vergibt aber keine Rollen', async ({ page }) => {
  await login(page, 'benutzerverwaltung');
  await expect(page.getByRole('link', { name: 'Rollen' })).toHaveCount(0);
  await page.getByRole('link', { name: 'Benutzer & Berechtigungen' }).click();
  await page.getByRole('button', { name: /Token-Verteilung Betrieb/ }).click();
  await expect(page.getByRole('button', { name: 'Deaktivieren' })).toBeVisible();
  await expect(page.getByRole('button', { name: '+ Rolle zuweisen' })).toHaveCount(0);
  await shot(page, '15-benutzeradministration');
  const roleStatus = await apiAs(page, 'GET', '/api/iam/roles');
  expect(roleStatus).toBe(403);
});
