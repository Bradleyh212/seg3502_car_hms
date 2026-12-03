# CAR-HMS

Backend Kotlin et Spring Boot du Cairn Hiking Event Management System. Le livrable 3 met en place la persistance PostgreSQL, les cas d’utilisation, leur API Web sécurisée et l’interface Angular.

## Prérequis

- JDK 21
- Docker avec le plugin Compose et le moteur démarré
- Accès aux dépôts de Gradle et Maven lors du premier build

## Démarrage local

Dans un terminal à la racine du dépôt, définissez un mot de passe de développement puis démarrez la base.

```sh
export CAR_HMS_DB_PASSWORD='remplacez-ce-mot-de-passe-local'
docker compose up -d --wait postgres
./gradlew bootRun
```

Flyway applique les migrations dès le démarrage et Hibernate valide les mappings. Le serveur Web démarre sur le port 8080. L’API se trouve sous `/api`. Pour une session locale sur HTTP, définissez `CAR_HMS_SECURE_COOKIES=false` avant le démarrage. Conservez la valeur par défaut pour HTTPS.

| Variable | Valeur par défaut | Usage |
| --- | --- | --- |
| `CAR_HMS_DB_PASSWORD` | Obligatoire | Mot de passe PostgreSQL partagé entre Compose et le backend |
| `CAR_HMS_DB_USER` | `car_hms` | Utilisateur PostgreSQL |
| `CAR_HMS_DB_NAME` | `car_hms` | Nom de la base |
| `CAR_HMS_DB_PORT` | `5432` | Port publié sur la boucle locale |
| `CAR_HMS_SECURE_COOKIES` | `true` | Cookies Secure. Utiliser `false` uniquement pour un environnement HTTP local. |
| `CAR_HMS_DEMO_PASSWORD` | Obligatoire en profil `demo` | Mot de passe des comptes fictifs à la création du jeu de données |
| `CAR_HMS_DB_URL` | `jdbc:postgresql://localhost:5432/car_hms` | URL JDBC du backend. La valeur calculée tient compte du port et du nom configurés. |

Le volume `car_hms_data` conserve les données après `docker compose down`. Les paramètres utilisateur, mot de passe et nom de base de l’image PostgreSQL s’appliquent à la création du volume. Le schéma démarre sans comptes, invitations ou données CCN de démonstration.

## Démonstration

Utilisez une base dédiée. Démarrez PostgreSQL comme indiqué ci-dessus, puis activez le profil de démonstration.

```sh
export CAR_HMS_SECURE_COOKIES=false
export CAR_HMS_DEMO_PASSWORD='Cairn-local-demo-2026'
./gradlew bootRun --args='--spring.profiles.active=demo'
```

| Rôle | Compte |
| --- | --- |
| Administrateur | `admin@cairn.example` |
| Organisateur | `organisateur@cairn.example` |
| Randonneur | `randonneur@cairn.example` |

Tous les comptes utilisent la valeur de `CAR_HMS_DEMO_PASSWORD` au premier démarrage de cette base. Les codes à usage unique sont `CAIRN-DEMO-001`, `CAIRN-DEMO-002` et `CAIRN-DEMO-003`. Les sentiers de cette démonstration sont fictifs. Les données existantes, y compris les invitations consommées, sont préservées au redémarrage. Le profil `demo` est désactivé avec `prod` ou `production`.

## API et sécurité

Consultez le [contrat REST et la matrice des permissions](docs/livrable-3-phase-2.md#contrat-api). Pour les requêtes avec mutation, initialisez `/api/auth/csrf` et transmettez la valeur du cookie `XSRF-TOKEN` dans `X-XSRF-TOKEN`. Réinitialisez le jeton après connexion et déconnexion.

## Interface Angular

Avec Node.js 20.19+, 22.12+ ou 24.x, démarrez le backend et PostgreSQL, puis ouvrez un deuxième terminal.

```sh
cd frontend
npm install
npm start
```

Ouvrez [http://localhost:4200](http://localhost:4200). Le proxy Angular transmet `/api` à Spring Boot sur le port 8080. En mode démonstration local, utilisez `CAR_HMS_SECURE_COOKIES=false` côté backend pour autoriser les cookies sur HTTP.

Exécutez `npm test` pour les tests unitaires, `npm run build` pour la construction et `npm run e2e` pour les parcours navigateur. Le [README du frontend](frontend/README.md) explique la préparation de Chromium et de la base de démonstration.

## Tests

```sh
./gradlew clean test
```

La suite exécute les contrats Cucumber avec leurs doubles existants et les tests d’intégration avec un PostgreSQL 16 isolé créé par Testcontainers. Docker doit être accessible au processus Gradle. La base de développement et ses variables d’environnement sont facultatives pour les tests.

Le rapport des tests est généré dans `build/reports/tests/test/index.html`. Les décisions d’architecture et l’état des validations figurent dans le [journal d’implémentation](docs/livrable-3-phase-1.md).

## Auteurs

Bradley-Hans Desmornes

Mathew Al-Frenn
