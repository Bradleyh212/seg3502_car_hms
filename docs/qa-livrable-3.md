# Recette finale du livrable 3

Base publiée `c03b0cd`. Correctifs sur `feature/d3-final-qa`. Les observations navigateur portent sur le déploiement déjà ouvert à `http://localhost:8080`. Les essais des fournisseurs portent sur leurs services publics. Les vérifications du code corrigé et celles qui nécessitent de reconstruire les conteneurs sont indiquées séparément.

## Défauts reproduits et correctifs

| Défaut | Cause et preuve | Correctif |
| --- | --- | --- |
| L’actualisation CCN échoue | L’appel exact à la couche 1 renvoie une erreur ArcGIS 400 avec `Invalid field: NCC_PRIVATE`. La liste `fields` de la couche publique ne contient plus ce champ. L’erreur peut se trouver dans le JSON d’une réponse HTTP réussie. | `6cbf6e2` interroge la couche publique avec `HIKING = 'Y'`, vérifie cette valeur dans chaque entité et enlève le champ obsolète des projections. Les journaux distinguent l’étape et le type d’échec avec le code fournisseur, sans copier d’URL, de paramètres ou de corps de réponse. |
| Difficulté maximale mal interprétée | Le domaine ArcGIS publie le code `Most Difficult / Très difficile`, absent de la conversion précédente. | `6cbf6e2` reconnaît le code existant tout en conservant l’alias historique. |
| Les traces Playwright risquent de contenir le mot de passe de démonstration | Les traces capturent les valeurs remplies et les requêtes de connexion lorsque la collecte est activée. | `d293f24` désactive cette collecte et lit exclusivement le mot de passe configuré. Ajoute des assertions de sécurité et de cartographie sur le déploiement réel. |

La consultation réelle de la couche indique des polylignes dans le référentiel source EPSG:32189 et accepte la sortie EPSG:4326. Le filtre corrigé a retourné 876 identifiants uniques lors du contrôle. Les neuf lots de 100 identifiants au plus ont livré les 876 géométries en WGS84, sans lot tronqué ni identifiant manquant. Le nombre peut évoluer avec la publication de la CCN. Le segment `NCC-1` correspond au Sentier de la Ceinture-de-Verdure Ouest. Le test de régression PostgreSQL vérifie la conservation des géométries, du nombre de segments et de la dernière actualisation réussie après une panne de connexion, une fois exécuté.

Le détail de la randonnée historique de démonstration appelle `/api/hikes/834e8710-2f00-3bd5-a819-e23d71c08bfb/map`. Le corps observé était `{"geography":null,"meetingPoint":null}`. La page affiche « Tracé ou point de rencontre indisponible ». Cette randonnée pointe vers un sentier de démonstration. Créer une randonnée sur un segment CCN après l’import pour vérifier le tracé et le point de rencontre.

## Traçabilité des douze cas d’utilisation

La numérotation suit les exigences initiales CAR-HMS. Le statut concerne la recette du déploiement par navigateur. La suite de secours Kotlin inclut les contrats Cucumber existants, dont le scénario de création avec point de rencontre.

| Nº | Cas d’utilisation | Statut navigateur | Vérification restante |
| --- | --- | --- | --- |
| 1 | Parcourir les randonnées | Réussi | Accueil, liste publique, filtres par sentier, date et difficulté, résultat vide, réinitialisation et détail. |
| 2 | Enregistrer un randonneur | À vérifier | Invitation valide, invalide et réutilisée. |
| 3 | Se connecter | Partiel | Le mot de passe invalide est rejeté. Vérifier les trois rôles et la restauration de session. |
| 4 | Se déconnecter | À vérifier | Recharger une route privée après la déconnexion. |
| 5 | S’inscrire à une randonnée | À vérifier | Confirmation, doublon, liste d’attente, adhésion et certification. |
| 6 | Annuler une inscription | À vérifier | Annulation du titulaire et promotion dans l’ordre. |
| 7 | Mettre à jour un randonneur | À vérifier | Profil personnel, adhésion et certification par l’administration. |
| 8 | Fermer une randonnée | À vérifier | Déclenchement automatique, manuel administrateur et heure civile de Toronto. |
| 9 | Envoyer un rappel | À vérifier | Automatique, manuel, météo et déduplication, puis livraison. |
| 10 | Créer une randonnée | À vérifier | Dates et capacité, choix du sentier CCN, sélection et conservation du point. |
| 11 | Annuler une randonnée | À vérifier | Organisateur propriétaire et administrateur autorisés, autre organisateur refusé. |
| 12 | Générer un rapport d’utilisation de sentier | À vérifier | Filtrer la période et contrôler les agrégats. |

## Résultats par couche

| Vérification | Résultat |
| --- | --- |
| Déploiement existant | L’accueil et l’API publique répondent via Nginx. L’équipe a confirmé le build Docker, les trois services sains et la migration de V2 à V5 avant cette recette. Le nouvel état Docker et la durabilité restent à vérifier. |
| Sécurité via Nginx | Une route administrateur côté Angular redirige un visiteur vers la connexion. L’API administrateur publique répond `UNAUTHENTICATED`. Les deux objets du catalogue public contrôlés ne contenaient aucun des champs privés recherchés (courriel, mot de passe, téléphone, adresse, date de naissance, contact d’urgence). Connexion valide, configuration du cookie, CSRF, droits d’accès aux ressources et données malformées restent à vérifier sur le déploiement. |
| Affichage | Le bureau présente un bandeau compact, cinq contrôles de filtre de 44 px et aucun débordement sur la largeur mesurée de 1013 px. Le rendu mobile à 390 px et les vues authentifiées restent à vérifier. |
| Cartographie | Affichage de secours et contrat Cucumber avec point de rencontre vérifiés. Le tracé réel dans Leaflet, les tuiles OSM, le cadrage, l’attribution, les interactions et les coordonnées après redémarrage restent à valider. |
| Météo | Open-Meteo public a renvoyé une prévision quotidienne pour le 3 décembre 2026 sur une coordonnée du tracé `NCC-1` à Ottawa. Les tests d’adaptateur couvrent l’indisponibilité. L’appel depuis le conteneur, la panne réseau et le rappel réellement livré sans météo restent à valider. |
| Courriel et planificateur | Mailpit, reprise SMTP, livraison avec et sans météo, déduplication et ordonnancement automatique restent à vérifier contre Compose. |
| Backend | 110 tests réussis via JUnit Platform et le cache local, aucun échec ni test ignoré dans ce sous-ensemble. Contrats Cucumber, sécurité MVC en mémoire et adaptateurs. Gradle s’arrête sur la permission du socket de verrouillage. Testcontainers et la compilation de l’adaptateur SMTP sont hors de ce sous-ensemble. Les 110 résultats de la phase 2 étaient une exécution distincte. |
| Frontend | 7 tests Vitest réussis, compilation Angular TypeScript et templates stricte réussie. Le build de production tenté dans cette session s’est interrompu avant de produire un bundle (code 134). L’installation propre et les deux audits npm ont échoué à la résolution du registre. |
| Playwright | Quatre parcours détectés. Le parcours public lancé localement s’arrête avant toute navigation, au lancement de Chromium (permission Mach-port refusée). La suite complète reste à lancer sur une base isolée. |
| Compose | Les configurations principale, Mailpit et développement passent `docker compose config --quiet`. Le socket Docker est inaccessible à la session de vérification. |

Les captures Playwright prévues couvrent l’accueil, le mobile, les commandes d’administration, la création sur un tracé réel et le détail avec le point enregistré. Capturer en plus la boîte Mailpit après la validation SMTP.

## Commandes sur le Mac avec Docker Desktop

Partir d’un checkout propre de la branche QA. Utiliser une base dédiée et des identifiants générés pour ce projet. Le port de la démonstration existante et son volume restent disponibles. L’option `!override` requiert Compose 2.24.4 ou plus récent.

```sh
qa_override="$(mktemp)"
cat > "$qa_override" <<'YAML'
services:
  mailpit:
    ports: !override
      - "127.0.0.1:18025:8025"
YAML

dc() { docker compose -p cairn-qa -f compose.yaml -f "$qa_override" "$@"; }
export CAR_HMS_PROFILE=demo CAR_HMS_HTTP_PORT=18080 CAR_HMS_SECURE_COOKIES=false
export CAR_HMS_DB_PASSWORD="$(openssl rand -hex 16)"
export CAR_HMS_DEMO_PASSWORD="$(openssl rand -hex 16)"
export CAR_HMS_NCC_IMPORT_ON_START=true CAR_HMS_SCHEDULER_ENABLED=false
export CAR_HMS_MAIL_DELIVERY_ENABLED=true CAR_HMS_SMTP_HOST=mailpit CAR_HMS_SMTP_PORT=1025
export CAR_HMS_SMTP_AUTH=false CAR_HMS_SMTP_STARTTLS=false
dc --profile mailpit up -d --wait --build
dc --profile mailpit ps
dc port postgres 5432
curl -fsS http://localhost:18080/healthz
curl -fsS -o /dev/null http://localhost:18080/api/hikes
./gradlew clean test --no-daemon

(
  cd frontend
  npm ci
  npm test
  npm run build
  npm audit
  npm audit --omit=dev
  npx playwright install chromium
  CAR_HMS_E2E_BASE_URL=http://localhost:18080 npm run e2e
)
```

Faire le parcours une fois par base vierge ou choisir une autre invitation inutilisée via `CAR_HMS_E2E_INVITATION`. Conserver la même valeur du mot de passe dans le shell pour les redémarrages du projet QA. Le navigateur s’ouvre sur [Cairn QA](http://localhost:18080) et [Mailpit QA](http://localhost:18025).

**Instantané CCN et point de rencontre.** Après le parcours Playwright, ouvrir le détail de la randonnée « QA tracé CCN » et conserver son URL. Exécuter la requête suivante avant et après le redémarrage et rouvrir le détail via Nginx.

```sh
dc exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' <<'SQL'
SELECT count(*) AS segments, count(geometry) AS geometries
  FROM trails WHERE source = 'NCC' AND allows_hiking;
SELECT last_success_at, feature_count FROM trail_replication WHERE source = 'NCC';
SELECT id, title, meeting_latitude, meeting_longitude
  FROM hikes WHERE title LIKE 'QA tracé CCN %';
SQL
dc stop backend postgres
dc up -d --wait postgres backend
dc restart frontend
```

Pour contrôler la connectivité depuis le backend et la conservation de l’instantané, exécuter d’abord la requête suivante. Puis recréer uniquement le backend avec l’URL inaccessible, redémarrer Nginx et demander une actualisation dans **Rapports**. Comparer l’horodatage et les comptes PostgreSQL avant et après l’échec. Rétablir ensuite l’URL normale.

```sh
dc exec -T backend curl -fsS --get   'https://services2.arcgis.com/WLyMuW006nKOfa5Z/arcgis/rest/services/NCC_Paths_and_Trails/FeatureServer/1/query'   --data-urlencode "where=HIKING = 'Y'"   --data-urlencode 'returnCountOnly=true' --data-urlencode 'f=json'
CAR_HMS_NCC_LAYER_URL=http://127.0.0.1:9 dc up -d --wait --no-deps --force-recreate backend
dc restart frontend
dc logs --tail 60 backend
dc up -d --wait --no-deps --force-recreate backend
dc restart frontend
```

**Mailpit et météo.** Vérifier les messages de confirmation, d’annulation, de promotion et de rappel de la suite et du parcours vidéo. Pour la panne SMTP, arrêter Mailpit, faire une nouvelle inscription admissible et constater qu’elle reste confirmée. Une fois une notification passée à `RETRY`, redémarrer Mailpit. Vérifier que la même notification passe à `SENT` et qu’un seul message apparaît pour ce destinataire fictif. Tenir compte de la valeur `available_at` et de l’intervalle du worker.

```sh
dc stop mailpit
# Faire une nouvelle inscription depuis le navigateur, puis relever les lignes.
dc exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' <<'SQL'
SELECT dedup_key, subject, status, attempts, available_at
  FROM notification_outbox ORDER BY id DESC LIMIT 20;
SQL
dc start mailpit
```

Pour une vraie panne météo, préparer une nouvelle randonnée de rappel sur un sentier CCN réel, puis recréer le backend avec `CAR_HMS_WEATHER_BASE_URL=http://127.0.0.1:9 dc up -d --wait --no-deps --force-recreate backend` et redémarrer Nginx avec `dc restart frontend`. Utiliser le bouton normal **Envoyer les rappels**, puis vérifier la livraison sans météo et l’absence de doublon. Refaire avec le fournisseur rétabli et une autre randonnée cartographiée dans l’horizon de prévision. Pour l’exécution automatique, recréer le backend avec `CAR_HMS_SCHEDULER_ENABLED=true CAR_HMS_SCHEDULER_INTERVAL=PT15S dc up -d --wait --no-deps --force-recreate backend`, redémarrer Nginx et préparer les randonnées de démonstration. Observer la fermeture et le rappel sans action manuelle, puis vérifier le refus des commandes manuelles avec un compte randonneur.

En fin d’essai, utiliser `dc --profile mailpit down` pour libérer les ports en conservant le volume QA.

## Assistance IA

ChatGPT Codex a comparé le code et les réponses publiques CCN, préparé les correctifs et leurs régressions, exécuté les vérifications locales et consigné les résultats et procédures de recette. La validation de livraison sur les conteneurs reconstruits demeure une étape d’acceptation.

## Recette des sorties CCN de démonstration

L’équipe a confirmé dans Docker que les sentiers importés sont proposés et que Leaflet affiche un tracé réel. L’initialisation QA propose désormais six créneaux stables à partir du dernier instantané réussi, avec un point issu de la géométrie de chaque sentier. Une ancienne sortie fictive générée reste en base si elle a une inscription, une transition de plus que la création ou d’autres indices de modification ou d’utilisation. Son sentier est désactivé pour les nouvelles sorties.

Sur la copie QA, la compilation Kotlin de secours réussit avec les dépendances en cache, hors adaptateur SMTP. Les 110 tests du sous-ensemble passent, dont 100 scénarios Cucumber et leurs 567 étapes. Les sept tests Vitest, la compilation stricte Angular et la vérification TypeScript du fichier Playwright passent. Le build Angular de production s’interrompt avec le code 134 et Gradle ne peut pas ouvrir son socket de verrouillage. Docker Desktop refuse l’accès au socket. Les nouvelles régressions PostgreSQL et la vérification après `docker compose down` et `docker compose up -d` restent à exécuter avec la [procédure de persistance](demonstration-livrable-3.md#vérifier-la-persistance-après-un-arrêt-complet).
