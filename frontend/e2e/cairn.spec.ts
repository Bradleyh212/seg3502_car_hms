import { expect, test, type Page } from '@playwright/test';
import { civilDate } from '../src/app/core/time';
import type { Hike, HikeMap, Trail } from '../src/app/core/models';

const password = process.env['CAR_HMS_DEMO_PASSWORD'] ?? '';
const invitation = process.env['CAR_HMS_E2E_INVITATION'] ?? 'CAIRN-DEMO-001';

async function login(page: Page, email: string, secret = password) {
  if (!secret) throw new Error('CAR_HMS_DEMO_PASSWORD doit être fourni à Playwright.');
  await page.goto('/connexion');
  await page.getByLabel('Courriel').fill(email);
  await page.getByLabel('Mot de passe').fill(secret);
  await page.getByRole('button', { name: 'Se connecter', exact: true }).click();
  await expect(page.getByRole('button', { name: 'Se déconnecter' })).toBeVisible();
  const session = (await page.context().cookies()).find(cookie => cookie.name === 'JSESSIONID');
  expect(session).toMatchObject({ httpOnly: true, sameSite: 'Lax' });
}

async function csrfHeaders(page: Page) {
  expect((await page.request.get('/api/auth/csrf')).status()).toBe(204);
  const csrf = (await page.context().cookies()).find(cookie => cookie.name === 'XSRF-TOKEN');
  if (!csrf) throw new Error('Le cookie CSRF est absent.');
  return { 'X-XSRF-TOKEN': csrf.value };
}

async function selectEasyCcnTrail(page: Page, date: string) {
  const response = await page.request.get('/api/manage/trails', { params: { date } });
  expect(response.ok()).toBe(true);
  const trails: Trail[] = await response.json();
  for (const trail of trails) {
    if (!trail.trailId.startsWith('NCC-') || trail.difficulty !== 'EASY') continue;
    const mapResponse = await page.request.get(`/api/manage/trails/${encodeURIComponent(trail.trailId)}/geometry`);
    expect(mapResponse.ok()).toBe(true);
    const map: HikeMap = await mapResponse.json();
    if (!map.geography?.lines.length) continue;
    await page.getByLabel('Sentier').selectOption(trail.trailId);
    return trail;
  }
  throw new Error('Aucun sentier CCN facile et admissible avec tracé.');
}

async function logout(page: Page) {
  await page.getByRole('button', { name: 'Se déconnecter' }).click();
  await expect(page.getByRole('link', { name: 'Se connecter', exact: true })).toBeVisible();
}

test('consultation publique, filtres, détails et redirection de session', async ({ page }, info) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Randonnées ouvertes' })).toBeVisible();
  const publicHikes: Hike[] = await (await page.request.get('/api/hikes')).json();
  const selected = publicHikes.find(hike => hike.trail.trailId.startsWith('NCC-'));
  if (!selected) throw new Error('Aucune randonnée publique sur un sentier CCN.');
  const card = page.getByRole('button').filter({ has: page.getByText(selected.title, { exact: true }) }).first();
  await expect(card).toBeVisible();
  await page.getByLabel('Sentier', { exact: true }).fill('QA-sentier-inexistant');
  await page.getByRole('button', { name: 'Filtrer', exact: true }).click();
  await expect(card).toHaveCount(0);
  await page.getByRole('button', { name: 'Réinitialiser', exact: true }).click();
  await card.click();
  await expect(page.getByRole('heading', { name: selected.title })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Se connecter pour s’inscrire' })).toBeVisible();
  await page.screenshot({ path: info.outputPath('cairn-accueil.png'), fullPage: true });
  await page.setViewportSize({ width: 390, height: 844 });
  await page.screenshot({ path: info.outputPath('cairn-mobile.png'), fullPage: true });
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth)).toBe(true);
  expect((await page.request.get('/api/admin/trails')).status()).toBe(401);
  expect(JSON.stringify(publicHikes)).not.toMatch(/"(email|password|phoneNumber|homeAddress|emergencyContact|dateOfBirth)"\s*:/i);
  await page.goto('/mes-inscriptions');
  await expect(page).toHaveURL(/\/connexion\?retour=/);
});

test('invitation, sessions, randonnée, liste d’attente, administration et rapport', async ({ page }) => {
  if (!password) throw new Error('CAR_HMS_DEMO_PASSWORD doit être fourni à Playwright.');
  const guest = `essai-${Date.now()}@cairn.example`;
  const title = `Randonnée de vérification ${Date.now()}`;
  const now = new Date();
  const date = civilDate(new Date(now.getTime() + 5 * 86_400_000));
  const deadline = civilDate(new Date(now.getTime() + 4 * 86_400_000));

  await page.goto('/inscription');
  await page.getByLabel('Courriel').fill(guest);
  await page.getByLabel('Code d’invitation').fill(invitation);
  await page.getByLabel('Mot de passe').fill(password);
  await page.getByLabel('Nom complet').fill('Camille Essai');
  await page.getByLabel('Téléphone', { exact: true }).fill('613-555-0104');
  await page.getByLabel('Adresse', { exact: true }).fill('Ottawa');
  await page.getByLabel('Date de naissance').fill('1995-01-01');
  await page.getByLabel('Nom du contact').fill('Jo Essai');
  await page.getByLabel('Téléphone du contact').fill('613-555-0105');
  await page.getByRole('checkbox').check();
  await page.getByRole('button', { name: 'Créer mon compte' }).click();
  await expect(page.getByText('Votre compte est prêt.')).toBeVisible();
  const rejectedAccount = {
    email: `rejete-${Date.now()}@cairn.example`,
    password,
    invitationCode: invitation,
    liabilityWaiverAccepted: true,
    details: {
      name: 'Camille Essai', phoneNumber: '613-555-0104', homeAddress: 'Ottawa',
      dateOfBirth: '1995-01-01', emergencyContact: { name: 'Jo Essai', phoneNumber: '613-555-0105' },
      skillLevel: 'BEGINNER',
    },
  };
  const invitationHeaders = await csrfHeaders(page);
  for (const code of [invitation, 'QA-INVALID-INVITATION']) {
    const rejected = await page.request.post('/api/hikers', {
      headers: invitationHeaders,
      data: { ...rejectedAccount, invitationCode: code },
    });
    expect(rejected.status()).toBe(400);
    expect((await rejected.json()).message).toContain('Inscription refusée');
  }

  await page.getByLabel('Courriel').fill(guest);
  await page.getByLabel('Mot de passe').fill('invalide');
  await page.getByRole('button', { name: 'Se connecter', exact: true }).click();
  await expect(page.getByRole('alert')).toContainText('Courriel ou mot de passe invalide');
  await login(page, guest);
  await page.reload();
  await expect(page.getByRole('link', { name: 'Mon profil' })).toBeVisible();
  await page.goto('/administration/rapports');
  await expect(page.getByRole('heading', { name: 'Accès refusé' })).toBeVisible();
  await page.goto('/profil');
  await page.getByLabel('Nom complet').fill('Camille Essai modifié');
  await page.getByRole('button', { name: 'Enregistrer le profil' }).click();
  await expect(page.getByRole('status')).toContainText('profil a été mis à jour');
  await logout(page);
  expect((await page.request.get('/api/auth/me')).status()).toBe(401);

  await login(page, 'organisateur@cairn.example');
  await page.goto('/gestion/randonnees/nouvelle');
  await page.getByLabel('Titre').fill(title);
  await page.getByLabel('Description').fill('Parcours de vérification du club');
  await page.getByLabel('Départ').fill(`${date}T10:00`);
  await page.getByLabel('Date limite d’inscription').fill(`${deadline}T17:00`);
  const trail = await selectEasyCcnTrail(page, date);
  await page.getByLabel('Capacité').fill('1');
  await page.getByRole('button', { name: 'Publier la randonnée' }).click();
  await expect(page.getByRole('heading', { name: title })).toBeVisible();
  await expect(page.getByText('Aucun point de rencontre indiqué.')).toBeVisible();
  const details = new URL(page.url()).pathname;
  await logout(page);

  await login(page, 'randonneur@cairn.example');
  await page.goto(details);
  await page.getByRole('button', { name: 'M’inscrire', exact: true }).click();
  await expect(page.getByText('Votre inscription est confirmée.')).toBeVisible();
  const hikeId = details.split('/').at(-1);
  expect((await page.request.post(`/api/hikes/${hikeId}/registration`, { headers: await csrfHeaders(page) })).status()).toBe(409);
  expect((await page.request.post('/api/admin/demo/scheduler/close', { headers: await csrfHeaders(page) })).status()).toBe(403);
  await logout(page);

  await login(page, guest);
  await page.goto(details);
  await page.getByRole('button', { name: 'Rejoindre la liste d’attente' }).click();
  await expect(page.getByText('Vous êtes en position 1 sur la liste d’attente.')).toBeVisible();
  await logout(page);

  await login(page, 'randonneur@cairn.example');
  await page.goto('/mes-inscriptions');
  const registration = page.getByRole('article').filter({ hasText: title });
  await registration.getByRole('button', { name: 'Annuler l’inscription' }).click();
  await registration.getByRole('button', { name: 'Confirmer l’annulation' }).click();
  await expect(registration.getByText('Annulée', { exact: true })).toBeVisible();
  await logout(page);

  await login(page, guest);
  await page.goto('/mes-inscriptions');
  await expect(page.getByRole('article').filter({ hasText: title }).getByText('Confirmée')).toBeVisible();
  await logout(page);

  await login(page, 'admin@cairn.example');
  await page.goto('/administration/randonneurs');
  expect((await page.request.post('/api/admin/trails/refresh')).status()).toBe(403);
  await page.getByLabel('Rechercher un randonneur').fill(guest);
  await page.getByRole('button', { name: /Camille Essai modifié/ }).click();
  await page.getByLabel('Statut de l’adhésion').selectOption('SUSPENDED');
  await page.getByRole('button', { name: 'Enregistrer l’adhésion' }).click();
  await expect(page.getByText('L’adhésion a été mise à jour.')).toBeVisible();
  await page.getByLabel('Numéro du certificat').fill('E2E-TEST');
  await page.getByLabel('Date de délivrance').fill(deadline);
  await page.getByLabel('Date d’expiration').fill(date);
  await page.getByRole('button', { name: 'Enregistrer la certification' }).click();
  await expect(page.getByText('La certification a été enregistrée.')).toBeVisible();

  await page.goto('/gestion/randonnees');
  const hike = page.getByRole('article').filter({ hasText: title });
  await hike.getByRole('button', { name: 'Annuler la randonnée' }).click();
  await hike.getByLabel('Motif d’annulation').fill('Vérification du parcours administrateur');
  await hike.getByRole('button', { name: 'Confirmer l’annulation' }).click();
  await expect(hike.getByText('Annulée', { exact: true })).toBeVisible();

  await page.goto('/administration/rapports');
  await page.getByLabel('Sentier').selectOption(trail.trailId);
  await page.getByLabel('Date de début').fill(date);
  await page.getByLabel('Date de fin').fill(date);
  await page.getByRole('button', { name: 'Générer le rapport' }).click();
  await expect(page.getByRole('heading', { name: trail.name })).toBeVisible();
  await expect(page.getByText('Randonnées annulées', { exact: true })).toBeVisible();
  await logout(page);
});

test('fermeture et rappel sans météo via les commandes du profil demo', async ({ page }) => {
  await login(page, 'admin@cairn.example');
  await page.goto('/administration/rapports');
  await page.getByRole('button', { name: 'Préparer la démonstration' }).click();
  await expect(page.getByText('Les deux randonnées de démonstration sont prêtes.')).toBeVisible();

  await page.getByRole('button', { name: 'Fermer les randonnées arrivées à échéance' }).click();
  await expect(page.getByText(/^[1-9]\d* randonnée\(s\) traitée\(s\), 0 échec/)).toBeVisible();
  await page.getByRole('link', { name: 'Randonnée à fermer' }).click();
  await expect(page.getByRole('heading', { name: 'Démo · Fermeture' })).toBeVisible();
  await expect(page.getByText('Fermée', { exact: true })).toBeVisible();

  await page.goto('/administration/rapports');
  const remind = page.getByRole('button', { name: 'Envoyer les rappels sans météo' });
  await remind.click();
  await expect(page.getByText(/^[1-9]\d* randonnée\(s\) traitée\(s\), 0 échec/)).toBeVisible();
  await remind.click();
  await expect(page.getByText('0 randonnée(s) traitée(s), 0 échec(s).')).toBeVisible();
});

test('actualisation CCN et création sur un tracé réel avec point de rencontre', async ({ page }, info) => {
  await login(page, 'admin@cairn.example');
  await page.goto('/administration/rapports');
  const refresh = page.waitForResponse(response => response.url().endsWith('/api/admin/trails/refresh')
    && response.request().method() === 'POST');
  await page.getByRole('button', { name: 'Actualiser les sentiers CCN' }).click();
  const result = await refresh;
  expect(result.status()).toBe(200);
  const imported = await result.json();
  expect(imported.updated).toBe(true);
  expect(imported.count).toBeGreaterThan(0);
  expect(Date.parse(imported.lastSuccessAt)).not.toBeNaN();
  await expect(page.getByText(/segments CCN actualisés/)).toBeVisible();
  await info.attach('cairn-administration.png', { body: await page.screenshot({ fullPage: true }), contentType: 'image/png' });
  await logout(page);

  await login(page, 'organisateur@cairn.example');
  expect((await page.request.post('/api/hikes', { data: {} })).status()).toBe(403);
  const headers = await csrfHeaders(page);
  expect((await page.request.post('/api/hikes', { headers, data: {} })).status()).toBe(400);
  await page.goto('/gestion/randonnees/nouvelle');
  const publish = page.getByRole('button', { name: 'Publier la randonnée' });
  await expect(publish).toBeDisabled();
  const now = new Date();
  const start = civilDate(new Date(now.getTime() + 5 * 86_400_000));
  const deadline = civilDate(new Date(now.getTime() + 4 * 86_400_000));
  const title = `QA tracé CCN ${Date.now()}`;
  await page.getByLabel('Titre').fill(title);
  await page.getByLabel('Description').fill('Vérification isolée du tracé et du point de rencontre.');
  await page.getByLabel('Départ').fill(`${start}T10:00`);
  await page.getByLabel('Date limite d’inscription').fill(`${deadline}T17:00`);
  await selectEasyCcnTrail(page, start);
  await expect(page.getByRole('group', { name: 'Point de rencontre (facultatif)' })).toBeVisible();
  await expect(page.getByText('Aucun point de rencontre sélectionné.')).toBeVisible();
  await page.getByLabel('Capacité').fill('0');
  await expect(publish).toBeDisabled();
  await page.getByLabel('Capacité').fill('2');
  const map = page.locator('.map-canvas');
  const path = map.locator('.leaflet-overlay-pane path').first();
  await expect(path).toBeVisible();
  await expect.poll(async () => map.locator('img.leaflet-tile-loaded').evaluateAll(images =>
    images.some(image => (image as HTMLImageElement).naturalWidth > 0)), { timeout: 20_000 }).toBe(true);
  await expect(map.getByRole('link', { name: 'OpenStreetMap' })).toBeVisible();
  await expect.poll(async () => {
    const [container, line] = await Promise.all([map.boundingBox(), path.boundingBox()]);
    return Boolean(container && line &&
      line.x >= container.x - 2 && line.y >= container.y - 2 &&
      line.x + line.width <= container.x + container.width + 2 &&
      line.y + line.height <= container.y + container.height + 2);
  }).toBe(true);
  await map.click({ position: { x: 100, y: 100 } });
  const coordinates = page.getByText(/^Point de rencontre ·/);
  const firstPoint = await coordinates.innerText();
  await map.click({ position: { x: 150, y: 130 } });
  await expect(coordinates).not.toHaveText(firstPoint);
  await page.getByRole('button', { name: 'Retirer le point' }).click();
  await expect(coordinates).toHaveCount(0);
  await expect(page.getByText('Aucun point de rencontre sélectionné.')).toBeVisible();
  await map.click({ position: { x: 150, y: 130 } });
  const selected = await coordinates.innerText();
  await info.attach('cairn-organisateur.png', { body: await page.screenshot({ fullPage: true }), contentType: 'image/png' });

  await publish.click();
  await expect(page.getByRole('heading', { name: title })).toBeVisible();
  await expect(coordinates).toHaveText(selected);
  const hikeId = new URL(page.url()).pathname.split('/').at(-1);
  const response = await page.request.get(`/api/hikes/${hikeId}/map`);
  expect(response.status()).toBe(200);
  const persisted = await response.json();
  expect(persisted.geography.lines.length).toBeGreaterThan(0);
  const { latitude, longitude } = persisted.meetingPoint;
  expect(latitude).toBeGreaterThanOrEqual(-90);
  expect(latitude).toBeLessThanOrEqual(90);
  expect(longitude).toBeGreaterThanOrEqual(-180);
  expect(longitude).toBeLessThanOrEqual(180);
  expect(selected).toContain(`${latitude.toFixed(5)}, ${longitude.toFixed(5)}`);
  await page.reload();
  await expect(coordinates).toHaveText(selected);
  await info.attach('cairn-point-enregistre.png', { body: await page.screenshot({ fullPage: true }), contentType: 'image/png' });
});
