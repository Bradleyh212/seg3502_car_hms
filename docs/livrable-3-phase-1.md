# Livrable 3 · Phase 1 — Fondation du backend

SEG3502 · Groupe 14 · CAR-HMS

## Audit initial

La copie locale, au commit `080ff32`, contenait les interfaces des cas d’utilisation, les DTO, les fichiers Gherkin et les diagrammes de séquence. La pointe de `main` sur GitHub, `fd35c2f`, ajoutait neuf handlers, le port `HmsRepository`, les ports de services, le lanceur Cucumber et les doubles. Cette révision sert de base aux changements. Le package `domain` décrit les sous-domaines. Le modèle exécutable de ce jalon est représenté par les enregistrements et les règles applicatives du livrable 2. La seule fabrique concrète trouvée, `StubFactories`, construit des fixtures Gherkin. La création de profil et de randonnée est déjà effectuée par les handlers.

Le [workflow de référence](https://github.com/Bradleyh212/seg3502_car_hms/actions/runs/46588196162) a exécuté `./gradlew test` avec succès au commit applicatif `747b1f6`. Le commit suivant `fd35c2f` modifie seulement la documentation du livrable 2. Une tentative locale avant toute modification a rencontré un échec d’écriture du cache Gradle. Avec un cache local au workspace, la tentative a échoué au téléchargement de Gradle 8.14.3.

Les doubles stockaient les enregistrements en mémoire et simulaient le rollback. Les transactions applicatives couvraient plusieurs écritures, mais certaines décisions reposaient sur des lectures faites avant la transaction. Avec deux requêtes concurrentes, une inscription pouvait ainsi utiliser un état ou une échéance devenu obsolète.

## Structure et dépendances

Le backend reste à la racine. `CarHmsApplication.kt` démarre Spring Boot et `infrastructure/config` compose les neuf interfaces de cas d’utilisation. `infrastructure/persistence` contient l’adaptateur PostgreSQL, les entités JPA et les requêtes Spring Data. `infrastructure/services` fournit les branchements de phase 1. Les dossiers `infrastructure/web`, `security`, `scheduling` et `frontend/` sont réservés aux phases suivantes. La migration se trouve sous `src/main/resources/db/migration/`. Compose lance PostgreSQL 16 avec un volume nommé.

L’infrastructure dépend des ports de l’application. Les records, DTO et handlers demeurent utilisables avec l’infrastructure Spring ou les doubles Cucumber. Les annotations, la configuration et les requêtes SQL résident dans l’infrastructure.

## Persistance et concurrence

| Données | Représentation |
| --- | --- |
| Randonneur | Courriel normalisé comme clé, profil et certification facultative dans `hikers` |
| Identifiants et invitation | `credentials` et `invitations` référencent le profil. Une contrainte sur `password_hash` exige le format BCrypt produit par l’encodeur. |
| Sentier | `trails` contient le profil du sentier, sa disponibilité, la source, l’horodatage de mise à jour amont s’il est fourni et l’horodatage de la réplication locale. |
| Randonnée | UUID, références au sentier et à l’organisateur, capacité, échéance, durée et état |
| Inscription | Clé composée `(hike_id, hiker_email)`. Une réinscription autorisée réutilise la ligne annulée et prend une nouvelle position. |
| Historique | Un déclencheur SQL enregistre la création et chaque changement d’état de la randonnée avec l’acteur, le motif et l’horodatage, dans la même transaction que la modification. |

PostgreSQL conserve les instants en `timestamptz` à la précision de la microseconde. Les mappings conservent également le décalage d’origine des dates-heures et la précision de la durée. Les inscriptions sont ordonnées par instant, puis par séquence en cas d’égalité. Une promotion ou une annulation conserve cette séquence.

L’adaptateur exécute le port transactionnel avec `TransactionTemplate` en isolation `READ COMMITTED`. Une lecture de randonnée dans une transaction d’écriture acquiert un verrou pessimiste. Les handlers d’inscription, d’annulation et de fermeture lisent alors l’état actuel avant de décider. La capacité et la promotion sont calculées sous ce verrou. Les lectures de consultation se font sans verrou de ligne.

La création d’un compte verrouille d’abord le courriel normalisé via un verrou consultatif transactionnel PostgreSQL, y compris avant l’existence du profil. Elle verrouille ensuite la ligne de l’invitation. Le profil, l’empreinte BCrypt et l’invitation consommée sont écrits dans la même transaction. La préparation de l’empreinte est dans la transaction pour conserver l’ordre des validations. Les modifications de profil utilisent le même verrou par courriel pour éviter d’écraser une modification concurrente d’un autre champ.

## Ajustements des handlers

- `RegisterHiker`, `CreateHike`, `SignUpForHike`, `CancelSignUp`, `CancelHike`, `CloseHike` et `UpdateHiker` valident et écrivent à partir des lectures effectuées dans leur transaction.
- L’annulation et la fermeture publient leurs événements à partir de la transition réellement exécutée. L’annulation d’une inscription départage les entrées ayant le même instant avec l’ordre stable fourni par le dépôt.
- La consultation, la saison des sentiers, la date civile d’inscription d’un randonneur et les rappels utilisent le fuseau `America/Toronto`. Le `Clock` injecté fournit l’instant courant. Les échéances comparent des instants.
- Les signatures des interfaces publiques, le projet de domaine, les scénarios Gherkin, leurs étapes et leurs doubles sont conservés.

## Publication

La branche de travail locale est `feature/d3-infrastructure-foundation`. Elle a été créée dans une copie de travail autorisée à partir des fichiers de `main` à `fd35c2f`. Le dossier source fourni était accessible en lecture. La création de la branche distante a reçu un refus GitHub HTTP 403 et l’accès Git direct a échoué à la résolution de `github.com`. Les commits de la phase peuvent être appliqués sur une branche issue du vrai `origin/main` au moyen de `git am`.

## Branchements et étapes suivantes

Le démarrage fournit un encodeur BCrypt utilisable par le futur adaptateur de sécurité. Le résolveur d’identité temporaire renvoie une identité absente et des rôles vides. L’adaptateur météo temporaire indique l’absence de prévision. L’adaptateur de courriel journalise son indisponibilité sans destinataire ni contenu. Le port d’événements utilise le bus Spring en mémoire. L’historique de randonnée est durable indépendamment de ce bus.

1. Exposer les cas d’utilisation par une API REST à base de DTO. Les contrôleurs appellent leurs interfaces.
2. Configurer Spring Security avec des sessions HTTP côté serveur, un cookie HttpOnly, la protection CSRF et l’encodeur BCrypt. Tirer l’identité et les rôles de la session. Prévoir un mécanisme explicite pour l’identité des tâches internes.
3. Créer la SPA Angular dans `frontend/`. Servir les fichiers avec Nginx et transmettre les requêtes `/api` au backend. Étendre Compose à trois conteneurs principaux et conserver le volume PostgreSQL.
4. Répliquer les sentiers CCN avec les métadonnées prévues et utiliser la copie locale lorsque la source amont est indisponible. Ajouter la météo, le courriel avec reprise durable après commit, le rapport d’utilisation et les cartes.
5. Exécuter les tâches planifiées dans Spring Boot. Restreindre leurs déclencheurs manuels à un environnement de démonstration. Conserver l’envoi des rappels sans alerte lors d’une indisponibilité météo.

## Vérification et déclaration IA

| Vérification | État |
| --- | --- |
| Contrats de référence | Workflow GitHub réussi au commit applicatif du livrable 2, avant les changements |
| Compilation locale de l’application et de la configuration | Vérification auxiliaire avec le compilateur Kotlin 1.9 et les bibliothèques Spring en cache |
| Scénario de contrôle local des handlers | Inscription par invitation, gestion du statut, confirmation, attente, promotion, annulation et fermeture vérifiées avec les doubles existants |
| `docker compose config --quiet` | Réussi avec un mot de passe de validation |
| Suite Gradle après changement, test PostgreSQL, démarrage et redémarrage | Non exécutés. Le téléchargement de Gradle 8.14.3 échoue avec `UnknownHostException`. Le moteur Docker est indisponible. Un serveur PostgreSQL 16 local de secours est bloqué par l’interdiction de créer un segment de mémoire partagée. |

`PostgresInfrastructureTest` couvre le démarrage et le redémarrage du contexte Spring, la reconstruction des records et l’historique, la restauration des écritures et de l’historique après rollback, le rejet du texte clair par la base, la concurrence sur les invitations et les courriels, la capacité, la promotion, et la relecture d’une annulation après attente du verrou. Les tests existants n’ont pas été désactivés.

ChatGPT Codex (GPT-6, application Codex Desktop 26.1120.50957) a assisté l’audit, l’implémentation Kotlin/JPA et SQL, l’ajustement des transactions, les tests et la documentation. Les vérifications réalisées et les vérifications bloquées figurent ci-dessus. L’équipe doit relire cette déclaration avec le rapport final du livrable 3.

## Validation après publication

Les rapports XML de la branche publiée confirment 107 tests réussis, dont six sur un PostgreSQL 16.16 démarré par Testcontainers. Les résultats des essais de la phase 2 sont documentés dans le [journal API et sessions](livrable-3-phase-2.md).
