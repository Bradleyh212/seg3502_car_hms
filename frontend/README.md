# Cairn · Application Angular

L’application utilise Angular 21.2, TypeScript 5.9 et un Node.js compatible (20.19+, 22.12+ ou 24.x dans les branches prises en charge par Angular 21). Elle communique avec le serveur Spring Boot en utilisant des URL relatives `/api`.

Démarrez PostgreSQL et le backend selon le [README du projet](../README.md). Pour le profil local `demo`, laissez Spring écouter sur le port 8080 et utilisez `CAR_HMS_SECURE_COOKIES=false`. Dans un autre terminal :

```bash
cd frontend
npm install
npm start
```

Ouvrez [http://localhost:4200](http://localhost:4200). Le proxy de développement transmet les requêtes `/api` au serveur Spring Boot. Les comptes, le mot de passe de démonstration configuré et les invitations sont décrits dans le README du projet.

## Vérifications

```bash
npm test
npm run build
npx playwright install chromium
npm run e2e
```

Playwright démarre Angular ou réutilise un serveur Angular local. Démarrez le backend avec le profil `demo` avant l’exécution. Utilisez une base de démonstration dédiée : le parcours consomme une invitation et écrit de vrais comptes et randonnées. Exportez `CAR_HMS_DEMO_PASSWORD` avec le mot de passe configuré pour la base de démonstration, et `CAR_HMS_E2E_INVITATION` pour sélectionner un autre code encore inutilisé. Définissez `CAR_HMS_E2E_BASE_URL` pour utiliser Nginx sur un projet Docker isolé. Le parcours cartographique requiert l’accès à ArcGIS et aux tuiles OpenStreetMap. Le [guide de recette](../docs/qa-livrable-3.md) donne les commandes et les ports du projet isolé. Le parcours public génère une capture bureau et une capture mobile dans le répertoire de résultats de Playwright.

Le backend identifie le compte à partir du cookie de session HttpOnly. Angular initialise `XSRF-TOKEN` avant une mutation, l’envoie dans `X-XSRF-TOKEN` et renouvelle le jeton après connexion ou déconnexion. La restauration sur actualisation passe par `GET /api/auth/me`.
