# Livrable 3 · Phase 2 — API et sessions

## Base de travail et audit

La branche `feature/d3-web-security-frontend` part du commit publié `10cd83a` sur `feature/d3-infrastructure-foundation`. Au moment de la vérification, cette branche est trois commits en avance sur `main` (`fd35c2f`). Le dépôt fourni était propre. Aucun fichier Kotlin ou Gradle dupliqué de type `* 2.kt` ou `* 2.kts` n’a été trouvé. Les workflows CI existants sont conservés.

Les rapports XML de la phase 1 confirment 107 tests réussis, sans échec ni test ignoré. Les 99 scénarios Cucumber et deux autres tests de contrats précèdent les six tests d’infrastructure. Le journal Testcontainers confirme un conteneur `postgres:16-alpine`, une connexion JDBC à PostgreSQL 16.16 et l'application de Flyway. Une réexécution locale de la suite sur la base de travail échoue avant la compilation, lors de l’ouverture du socket du service interne de verrouillage de Gradle.

## Structure

- `application/usecases` contient les opérations de session et les nouvelles requêtes de consultation. Les handlers existants assurent les commandes et les règles de gestion.
- `infrastructure/web` contient les contrôleurs MVC, les DTO Web, la validation des champs et les erreurs JSON.
- `infrastructure/security` adapte les ports d’identité et de session à Spring Security.
- `infrastructure/persistence` résout le répertoire des randonneurs et les administrateurs. La migration `V2` ajoute une table d’administrateurs qui référence les identifiants.
- `infrastructure/config/DemoData.kt` prépare les comptes et sentiers fictifs avec le profil explicite `demo`.
- `src/test/.../infrastructure/web` contient un test MVC avec les doubles existants et deux scénarios MVC avec PostgreSQL.
- `frontend/` est réservé à Angular. Le point de contrôle PostgreSQL de cette phase reste à valider avant cette intégration.

## Contrat API

Toutes les routes sont préfixées par `/api`. Les corps et réponses utilisent JSON. Les dates utilisent ISO 8601, les heures incluent leur décalage UTC et les durées utilisent l’écriture ISO, par exemple `PT2H`. Les champs de rôle et d’identité de l’acteur sont déterminés côté serveur.

| Méthode et route | Entrée | Réponse | Accès |
| --- | --- | --- | --- |
| `GET /hikes` | Filtres facultatifs `trail`, `date`, `difficulty`, `personalized` | 200, tableau de randonnées ouvertes et nom de l’organisateur | Public. L’option personnalisée exige un compte randonneur. |
| `GET /auth/csrf` | — | 204, cookie `XSRF-TOKEN` | Public |
| `POST /auth/login` | `email`, `password` | 200, `{email, roles}` | Public avec CSRF |
| `GET /auth/me` | — | 200, `{email, roles}` | Authentifié |
| `POST /auth/logout` | — | 204 | Authentifié avec CSRF |
| `POST /hikers` | `email`, `password`, `invitationCode`, `details`, `liabilityWaiverAccepted`, `legalGuardianName` facultatif | 201 | Public avec CSRF |
| `GET /hikes/available` | — | 200, randonnées ouvertes ou complètes qui acceptent encore des inscriptions | Randonneur ou organisateur |
| `GET /hikes/{id}` | UUID | 200, détail avec état et inscription du demandeur, si présente | Randonneur ou organisateur. Les randonnées fermées ou annulées sont réservées à leurs inscrits, à leur organisateur ou à l’administrateur. |
| `POST /hikes/{id}/registration` | UUID | 201, `{status, waitlistPosition}` | Randonneur ou organisateur |
| `DELETE /hikes/{id}/registration` | UUID | 204 | Randonneur ou organisateur, pour sa propre inscription |
| `GET /me/registrations` | — | 200, tableau des inscriptions du compte | Randonneur ou organisateur |
| `GET /me/profile` | — | 200, profil, adhésion et certification du compte | Randonneur ou organisateur |
| `PUT /me/profile` | Objet `details` décrit ci-dessous, envoyé directement | 204 | Randonneur ou organisateur |
| `GET /manage/hikes` | — | 200, tableau des randonnées gérées | Organisateur pour ses randonnées, administrateur pour l’ensemble |
| `GET /manage/trails` | `date` | 200, sentiers admissibles pour la certification de la personne connectée | Organisateur |
| `GET /manage/organizers` | `trailId`, `date` | 200, noms et niveaux admissibles | Organisateur ou administrateur |
| `POST /hikes` | `title`, `description`, `trailId`, `startsAt`, `expectedDuration`, `registrationDeadline`, `capacity` | 201, `{hikeId}` et en-tête `Location` | Organisateur |
| `POST /hikes/{id}/cancellation` | `reason` | 204 | Organisateur responsable ou administrateur |
| `GET /admin/hikers` | — | 200, liste sommaire des comptes de randonneur | Administrateur |
| `GET /admin/hikers/{email}` | Courriel encodé dans l’URL | 200, profil privé | Administrateur |
| `PUT /admin/hikers/{email}/membership` | `membershipStatus` | 204 | Administrateur |
| `PUT /admin/hikers/{email}/certification` | `certificateNumber`, `issuedOn`, `expiresOn`, `organizerLevel` | 204 | Administrateur |
| `GET /admin/trails` | — | 200, liste de sentiers | Administrateur |
| `GET /admin/trail-usage` | `trailId`, `from`, `to` | 200, sentier, période inclusive, nombre de randonnées, de participants confirmés et d’annulations | Administrateur |

Le corps de profil contient `name`, `phoneNumber`, `homeAddress`, `dateOfBirth`, `emergencyContact` (`name`, `phoneNumber`) et `skillLevel`. Le rapport compte les randonnées de la période selon le calendrier de Toronto. Les participants correspondent aux inscriptions confirmées des randonnées non annulées, sans dédoublonnage entre deux randonnées.

Les réponses d’erreur utilisent `{code, message}` pour le JSON invalide, les refus d’accès, les ressources introuvables et les règles métier rejetées. Les corps mal formés déclenchent un 400, les demandes sans session ou les identifiants invalides un 401, les permissions et le CSRF un 403, les ressources introuvables un 404, et les conflits métier un 409. L'inscription publique fournit un message générique afin de protéger les comptes et invitations existants. Les chercheurs de randonnées publiques reçoivent uniquement les champs nécessaires à la consultation.

## Sessions et permissions

Spring Security charge les identifiants BCrypt de PostgreSQL. L’identifiant de session change à l’authentification lorsque le client possède déjà une session. Le contexte authentifié est enregistré en session côté serveur et détruit à la déconnexion. Le cookie de session est HttpOnly, SameSite=Lax et Secure par défaut. Le port applicatif d’identité interroge le contexte Spring. L’organisateur reçoit aussi le rôle randonneur. Le rôle administratif provient d’une table distincte. Une certification nouvellement enregistrée prend effet à la prochaine connexion.

Le client initialise le CSRF avec `GET /api/auth/csrf`, puis recopie le cookie `XSRF-TOKEN` dans l’en-tête `X-XSRF-TOKEN` pour les mutations, y compris connexion, inscription publique et déconnexion. Une nouvelle initialisation est nécessaire après connexion et déconnexion. Le cookie CSRF est lisible par Angular. Les contrôles de rôle sont appliqués côté HTTP, et les handlers contrôlent l’identité et la propriété de la ressource.

## Vérifications

| Vérification | Résultat |
| --- | --- |
| Rapports de référence de la phase 1 | 107 réussis, dont 6 sur PostgreSQL 16.16 |
| Compilation de tous les fichiers Kotlin de la phase 2 et des tests | Réussie avec Kotlin 2.2.21 et les bibliothèques disponibles en cache. Spring MVC et Security ont été compilés contre les versions locales 6.1.10 et 6.3.1. |
| Tests de contrats et test `ApiSecurityTest` | 102 réussis via le lanceur JUnit Platform, dont 99 scénarios Cucumber. MockMvc utilise la chaîne Spring Security réelle et le dépôt en mémoire. |
| Suite `./gradlew clean test` | Bloquée avant compilation par `SocketException: Operation not permitted` dans le service de verrouillage Gradle. |
| Test `ApiPostgresTest` et démarrage Spring Boot avec PostgreSQL | Tests écrits et compilés. Leur exécution dépend du moteur Docker, dont l’accès est refusé dans cette session. |
| Angular et bout en bout navigateur | En attente du point de contrôle backend. |

Codex (GPT-6, application Codex Desktop) a aidé à vérifier les rapports de la phase 1, à implémenter les adaptations MVC/Security et les opérations applicatives, à écrire les scénarios de vérification et à documenter l’API. Les tests réellement exécutés figurent dans le tableau.

## Travaux à poursuivre

Valider la suite PostgreSQL et démarrer Spring Boot en mode Web. Construire ensuite la SPA Angular avec les maquettes françaises du rapport, utiliser `/api` via le proxy de développement et vérifier le parcours de bout en bout. L’import CCN, la météo, le courriel, les déclencheurs planifiés et le déploiement Nginx complet restent pour la phase suivante.

## Reprise de la branche

Le dossier source était accessible en lecture. Le travail est dans une copie de la branche publiée. GitHub a refusé la création de la référence distante avec HTTP 403, et Git ne résout pas le nom de l’hôte GitHub dans cette session. Le fichier `seg3502-d3-phase-2-backend.mbox` contient uniquement les commits de cette phase. À partir du dépôt d’origine, avec un arbre de travail propre et le fichier téléchargé dans `~/Downloads` :

```sh
git fetch origin
git switch -c feature/d3-web-security-frontend origin/feature/d3-infrastructure-foundation
git am "$HOME/Downloads/seg3502-d3-phase-2-backend.mbox"
./gradlew clean test
```
