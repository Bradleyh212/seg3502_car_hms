# Cairn · CAR-HMS

Gestion des randonnées du club Cairn. Le backend Spring Boot et PostgreSQL exposent l’API à l’interface Angular via Nginx. Voir le [rapport de livraison](docs/livrable-3.md), le [contrat API de phase 2](docs/livrable-3-phase-2.md) et le [guide de démonstration](docs/demonstration-livrable-3.md).

## Démarrage avec Docker Compose

1. Sur une machine équipée de Docker et du plugin Compose, copiez `.env.example` vers `.env`. Remplissez `CAR_HMS_DB_PASSWORD` et choisissez `CAR_HMS_DEMO_PASSWORD` (12 caractères au minimum, 72 octets au maximum). Si vous réutilisez le volume de la phase précédente, gardez le nom de projet Compose ainsi que les identifiants PostgreSQL existants. L’image PostgreSQL applique ses paramètres de création seulement à un volume vierge.
2. Démarrez les trois services.

   ```sh
   docker compose up --build
   ```

3. Ouvrez [http://localhost:8080](http://localhost:8080). Si le serveur de développement Spring occupe déjà le port 8080, arrêtez-le ou changez `CAR_HMS_HTTP_PORT` dans `.env`. Nginx dessert Angular et transmet `/api` au backend. PostgreSQL utilise le volume `car_hms_data` et un réseau interne. Flyway conserve V1 et V2 et applique V3 à V5.

Le profil `demo` crée les comptes fictifs à la première exécution. Le mot de passe configuré sert uniquement à leur création. Les comptes et invitations existants sont préservés aux redémarrages.

| Rôle | Compte de démonstration |
| --- | --- |
| Administrateur | `admin@cairn.example` |
| Organisateur | `organisateur@cairn.example` |
| Randonneur | `randonneur@cairn.example` |

Codes à usage unique de la base de démonstration : `CAIRN-DEMO-001`, `CAIRN-DEMO-002`, `CAIRN-DEMO-003`. Le profil de démonstration et ses données doivent utiliser une base distincte de la production.

Au démarrage du profil `demo`, Cairn utilise le dernier instantané CCN réussi pour créer jusqu’à six sorties sur des sentiers admissibles, avec des dates et des capacités variées et un point pris sur chaque tracé. Une actualisation CCN réussie depuis **Rapports** remplit aussi les créneaux manquants. Les identifiants des six créneaux sont stables et les randonnées existantes gardent leurs dates, modifications et inscriptions. En l’absence d’instantané, l’application démarre avec les comptes et les invitations de démonstration. Les anciennes sorties fictives encore intactes et sans dépendance sont retirées uniquement en profil `demo`. Les sorties utilisées ou modifiées sont conservées. Leurs anciens sentiers sont retirés de la sélection de nouvelles sorties. Le journal du backend indique les anciens sentiers conservés.

Préparer la recette sur une base dédiée avec le [rapport de QA et les commandes reproductibles](docs/qa-livrable-3.md).

## Déploiement et configuration

La copie `.env.example` configure l’accès HTTP local avec `CAR_HMS_SECURE_COOKIES=false`. Pour un déploiement en HTTPS, configurez `CAR_HMS_PROFILE=prod`, `CAR_HMS_SECURE_COOKIES=true` et placez un proxy TLS devant l’écoute Nginx. Gardez le frontend et l’API sur la même origine. Le flux de connexion utilise le cookie de session HttpOnly et le jeton XSRF lu par Angular. Nginx désactive la mise en cache des réponses API.

| Variables | Utilisation |
| --- | --- |
| `CAR_HMS_HTTP_PORT`, `CAR_HMS_PROFILE`, `CAR_HMS_SECURE_COOKIES` | Port publié, profil Spring et politique de cookies |
| `CAR_HMS_DB_NAME`, `CAR_HMS_DB_USER`, `CAR_HMS_DB_PASSWORD` | Base et identifiants PostgreSQL. Compose construit l’URL avec le nom de service `postgres`. |
| `CAR_HMS_DB_URL`, `CAR_HMS_DB_PORT` | Remplacement de l’URL hors conteneur et port local du fichier Compose de développement |
| `CAR_HMS_DEMO_PASSWORD` | Mot de passe initial des comptes fictifs. Requis dans le profil `demo`. |
| `CAR_HMS_NCC_IMPORT_ON_START`, `CAR_HMS_NCC_LAYER_URL` | Import au démarrage et URL de la couche. L’import initial est activé par défaut dans Compose. |
| `CAR_HMS_NCC_CONNECT_TIMEOUT`, `CAR_HMS_NCC_REQUEST_TIMEOUT` | Délais CCN, valeurs par défaut `3s` et `15s` |
| `CAR_HMS_WEATHER_BASE_URL`, `CAR_HMS_WEATHER_CONNECT_TIMEOUT`, `CAR_HMS_WEATHER_REQUEST_TIMEOUT` | URL Open-Meteo et délais, valeurs par défaut `2s` et `4s` |
| `CAR_HMS_SCHEDULER_ENABLED`, `CAR_HMS_SCHEDULER_INTERVAL` | Tâches automatiques et intervalle par défaut `PT1M` |
| `CAR_HMS_MAIL_DELIVERY_ENABLED`, `CAR_HMS_MAIL_INTERVAL`, `CAR_HMS_MAIL_FROM` | Démarrage du worker, fréquence `PT15S` et adresse d’expédition |
| `CAR_HMS_SMTP_HOST`, `CAR_HMS_SMTP_PORT`, `CAR_HMS_SMTP_USER`, `CAR_HMS_SMTP_PASSWORD`, `CAR_HMS_SMTP_AUTH`, `CAR_HMS_SMTP_STARTTLS` | Paramètres SMTP. Utilisez l’authentification et le mode STARTTLS selon votre fournisseur. |
| `CAR_HMS_SMTP_CONNECT_TIMEOUT_MS`, `CAR_HMS_SMTP_READ_TIMEOUT_MS`, `CAR_HMS_SMTP_WRITE_TIMEOUT_MS` | Délais SMTP en millisecondes. La livraison poursuit ses tentatives selon la politique du journal de notifications. |

Provisionnez les comptes administrateurs de production par un processus opérationnel contrôlé. Les comptes fictifs sont réservés au profil de démonstration. Ne commitez pas le fichier `.env`.

### CCN, cartographie et météo

Dans **Rapports → Actualiser les sentiers CCN**, un administrateur lance la mise à jour manuelle (`POST /api/admin/trails/refresh`). Le téléchargement se fait par lot d’identifiants. Un instantané incomplet échoue avant le remplacement. Les références de randonnées sont conservées lors de la disparition d’un segment, lequel cesse d’accepter de nouvelles créations et inscriptions. La source et la dernière actualisation réussie sont conservées dans PostgreSQL.

L’organisateur sélectionne la date et un sentier admissible puis clique sur la carte pour poser ou déplacer le point de rencontre. Il peut le réinitialiser avant la publication. Le tracé CCN et le point apparaissent dans le détail, avec des informations textuelles si la carte est indisponible. Le tracé provient du [jeu de données CCN](https://open.canada.ca/data/en/dataset/bbe5770e-a82c-4a8f-a344-0e895f3e2c40) et le fond cartographique d’[OpenStreetMap](https://www.openstreetmap.org/copyright).

Dans **Rapports → Démonstration du planificateur**, préparez les deux randonnées, puis déclenchez la fermeture ou le rappel. Le bouton **Envoyer les rappels sans météo** simule l’indisponibilité pour cette exécution. Pour provoquer une panne réseau réelle, configurez `CAR_HMS_WEATHER_BASE_URL=http://127.0.0.1:9` et recréez le backend. Préparez de nouvelles randonnées pour comparer les messages, car les rappels déjà enregistrés ne sont pas recréés.

### Mailpit facultatif

Dans `.env`, configurez `CAR_HMS_MAIL_DELIVERY_ENABLED=true`, `CAR_HMS_SMTP_HOST=mailpit`, `CAR_HMS_SMTP_PORT=1025` et laissez l’authentification et STARTTLS désactivés pour Mailpit. Pour contrôler les déclenchements en vidéo, configurez `CAR_HMS_SCHEDULER_ENABLED=false` et utilisez les boutons de démonstration.

```sh
docker compose --profile mailpit up --build
```

Ouvrez [http://localhost:8025](http://localhost:8025). Une panne SMTP laisse les opérations de randonnée en place. Le worker peut reprendre les envois selon le délai de retry une fois Mailpit relancé. SMTP peut accepter un message avant qu’une erreur ambiguë soit signalée au client, ce qui peut entraîner une livraison en double.

## Développement et tests

Backend local avec JDK 21. Utilisez un port HTTP local différent de celui de Nginx si vous lancez les deux.

```sh
docker compose -f compose.yaml -f compose.dev.yaml up -d postgres
export CAR_HMS_DB_PASSWORD='mot-de-passe-de-la-base-locale'
export CAR_HMS_DEMO_PASSWORD='mot-de-passe-de-demonstration'
export CAR_HMS_SECURE_COOKIES=false
./gradlew bootRun --args='--spring.profiles.active=demo'
```

Frontend avec Node.js 24, dans un autre terminal :

```sh
cd frontend
npm ci
npm start
```

Ouvrez [http://localhost:4200](http://localhost:4200). Angular transmet `/api` au backend sur le port 8080.

```sh
# Racine du dépôt, Docker démarré
./gradlew clean test --no-daemon

# Depuis frontend/
npm audit
npm audit --omit=dev
npm test
npm run build
npx playwright install chromium
CAR_HMS_E2E_BASE_URL=http://localhost:8080 npm run e2e
```

Le dernier exemple exécute Playwright sur Nginx. Désactivez les tâches automatiques pour le parcours des déclencheurs manuels. Omettez `CAR_HMS_E2E_BASE_URL` pour tester avec le serveur Angular local et un backend sur le port 8080. Utilisez une base de démonstration et un code non consommé. Consultez le [README frontend](frontend/README.md) pour les variables Playwright.

Pour vérifier la persistance après un arrêt complet de Compose, suivez la [procédure de démonstration](docs/demonstration-livrable-3.md#vérifier-la-persistance-après-un-arrêt-complet). Utilisez le même projet Compose et conservez son volume PostgreSQL.

## Auteurs

Bradley-Hans Desmornes · Mathew Al-Frenn
