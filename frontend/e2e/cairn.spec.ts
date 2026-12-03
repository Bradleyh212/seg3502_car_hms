import { expect, test, type Page } from '@playwright/test';
import { civilDate } from '../src/app/core/time';

const password = process.env['CAR_HMS_DEMO_PASSWORD'] ?? 'Cairn-local-demo-2026';
const invitation = process.env['CAR_HMS_E2E_INVITATION'] ?? 'CAIRN-DEMO-001';

async function login(page: Page, email: string, secret = password) {
  await page.goto('/connexion');
  await page.getByLabel('Courriel').fill(email);
  await page.getByLabel('Mot de passe').fill(secret);
  await page.getByRole('button', { name: 'Se connecter', exact: true }).click();
  await expect(page.getByRole('button', { name: 'Se déconnecter' })).toBeVisible();
}

async function logout(page: Page) {
  await page.getByRole('button', { name: 'Se déconnecter' }).click();
  await expect(page.getByRole('link', { name: 'Se connecter', exact: true })).toBeVisible();
}

test('consultation publique, filtres, détails et redirection de session', async ({ page }, info) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Randonnées ouvertes' })).toBeVisible();
  await expect(page.getByRole('button', { name: /Randonnée en forêt/ })).toBeVisible();
  await page.getByLabel('Sentier', { exact: true }).fill('forêt');
  await page.getByRole('button', { name: 'Filtrer', exact: true }).click();
  await expect(page.getByRole('button', { name: /Sortie au bord de la rivière/ })).toHaveCount(0);
  await page.getByRole('button', { name: /Randonnée en forêt/ }).click();
  await expect(page.getByRole('heading', { name: 'Randonnée en forêt' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Se connecter pour s’inscrire' })).toBeVisible();
  await page.screenshot({ path: info.outputPath('cairn-accueil.png'), fullPage: true });
  await page.setViewportSize({ width: 390, height: 844 });
  await page.screenshot({ path: info.outputPath('cairn-mobile.png'), fullPage: true });
  await page.goto('/mes-inscriptions');
  await expect(page).toHaveURL(/\/connexion\?retour=/);
});

test('invitation, sessions, randonnée, liste d’attente, administration et rapport', async ({ page }) => {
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
  await expect(page.getByLabel('Sentier').locator('option[value="DEMO-FORET"]')).toBeAttached();
  await page.getByLabel('Sentier').selectOption('DEMO-FORET');
  await page.getByLabel('Capacité').fill('1');
  await page.getByRole('button', { name: 'Publier la randonnée' }).click();
  await expect(page.getByRole('heading', { name: title })).toBeVisible();
  const details = new URL(page.url()).pathname;
  await logout(page);

  await login(page, 'randonneur@cairn.example');
  await page.goto(details);
  await page.getByRole('button', { name: 'M’inscrire', exact: true }).click();
  await expect(page.getByText('Votre inscription est confirmée.')).toBeVisible();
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
  await page.getByLabel('Sentier').selectOption('DEMO-FORET');
  await page.getByLabel('Date de début').fill(date);
  await page.getByLabel('Date de fin').fill(date);
  await page.getByRole('button', { name: 'Générer le rapport' }).click();
  await expect(page.getByRole('heading', { name: 'Boucle de la forêt' })).toBeVisible();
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
