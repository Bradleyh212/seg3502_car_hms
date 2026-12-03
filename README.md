# CAR-HMS

Backend Kotlin et Spring Boot du Cairn Hiking Event Management System. La phase 1 du livrable 3 met en place la base PostgreSQL et l’injection des cas d’utilisation.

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

Flyway applique les migrations dès le démarrage. Hibernate valide les mappings contre le schéma. Le backend utilise le contexte Spring sans serveur HTTP pendant cette phase. Gradle peut donc rendre la main après l’initialisation. La vérification de démarrage et de redémarrage se trouve également dans les tests d’intégration.

| Variable | Valeur par défaut | Usage |
| --- | --- | --- |
| `CAR_HMS_DB_PASSWORD` | Obligatoire | Mot de passe PostgreSQL partagé entre Compose et le backend |
| `CAR_HMS_DB_USER` | `car_hms` | Utilisateur PostgreSQL |
| `CAR_HMS_DB_NAME` | `car_hms` | Nom de la base |
| `CAR_HMS_DB_PORT` | `5432` | Port publié sur la boucle locale |
| `CAR_HMS_DB_URL` | `jdbc:postgresql://localhost:5432/car_hms` | URL JDBC du backend. La valeur calculée tient compte du port et du nom configurés. |

Le volume `car_hms_data` conserve les données après `docker compose down`. Les paramètres utilisateur, mot de passe et nom de base de l’image PostgreSQL s’appliquent à la création du volume. Le schéma démarre sans comptes, invitations ou données CCN de démonstration.

## Tests

```sh
./gradlew test
```

La suite exécute les contrats Cucumber avec leurs doubles existants et les tests d’intégration avec un PostgreSQL 16 isolé créé par Testcontainers. Docker doit être accessible au processus Gradle. La base de développement et ses variables d’environnement sont facultatives pour les tests.

Le rapport des tests est généré dans `build/reports/tests/test/index.html`. Les décisions d’architecture et l’état des validations figurent dans le [journal d’implémentation](docs/livrable-3-phase-1.md).

## Auteurs

Bradley-Hans Desmornes

Mathew Al-Frenn
