# Livrable 3 · Cairn, système complet de gestion des randonnées

SEG3502 · Université d’Ottawa · Groupe 14

## Membres et responsabilités

Bradley-Hans Desmornes et Mathew Al-Frenn. Le rapport architectural de l’équipe répartit la rédaction, l’implémentation et l’enregistrement de la vidéo entre les deux membres. Le [journal phase 1](livrable-3-phase-1.md) et le [journal phase 2](livrable-3-phase-2.md) détaillent les versions précédentes du système.

## Architecture et déploiement

```mermaid
flowchart LR
    browser["Navigateur du membre"]
    nginx["Frontend · Nginx et Angular"]
    spring["Backend · Spring et planificateur"]
    pg["PostgreSQL · volume persistant"]
    providers["CCN · Open-Meteo · SMTP"]
    browser --> nginx
    nginx -->|"/api"| spring
    spring --> pg
    spring --> providers
```

Angular traite la présentation et le routage. Nginx conserve une origine commune pour la SPA et l’API. Spring Security valide la session et le CSRF avant les contrôleurs. La couche applicative contient les commandes, les règles de dates, la sélection des destinataires et les ports indépendants des fournisseurs. JPA et JDBC utilisent PostgreSQL et la même transaction pour les opérations métier et l’écriture des intentions de notification. Flyway versionne l’évolution du schéma.

| Attribut | Mécanisme |
| --- | --- |
| Confidentialité | Sessions côté serveur, BCrypt, cookies HttpOnly et Secure en HTTPS, contrôle des rôles et droits sur la ressource, réponses API sans cache dans Nginx |
| Intégrité et concurrence | Verrou existant sur la randonnée, transactions métier, contraintes sur les coordonnées, clés d’unicité et historique de transitions |
| Résilience CCN | Lecture d’un instantané paginé par identifiants, contrôle de complétude puis transaction de remplacement. Les opérations lisent la copie locale et les références historiques restent valides. |
| Résilience météo | Requête Open-Meteo bornée et date civile de Toronto. Retour absent sur indisponibilité, timeout ou réponse invalide. Le rappel ne dépend pas de la réponse du fournisseur. |
| Résilience SMTP | Outbox transactionnelle, leases PostgreSQL atomiques, six tentatives au maximum et backoff plafonné à quinze minutes. Aucune connexion SMTP pendant la transaction métier. |
| Observabilité | Santé PostgreSQL contrôlée via le backend, date de dernière réplication, statut et nombre de tentatives du courriel, et résultat des déclencheurs de démonstration |
| Maintenabilité | Adaptateurs CCN, météo, Mail, planification et Leaflet distincts. Tests de contrats conservés et cas cartographique ajouté. |

## Sentiers et changements applicatifs

La couche ArcGIS 1 publie des polylignes en EPSG 32189. Elle est interrogée avec `outSR=4326`. La copie conserve les lignes et leurs sommets WGS84, le nom, la difficulté, la surface, la saison, le secteur, le portefeuille et le stationnement lorsque fournis. `OBJECTID` est l’identifiant de la couche publiée, préfixé par `NCC-` pour conserver une identité stable pendant les actualisations de cette couche. Le service ne déclare pas de GlobalID pour ces objets. Une republication avec réattribution des identifiants nécessitera une migration explicite de correspondance. L’étiquette « Segment CCN » et l’identifiant servent uniquement à distinguer un segment sans nom publié. Le champ Zone n’est pas publié séparément. Le portefeuille CCN est la subdivision plus large conservée pour cette version.

Les dates de saison et la difficulté peuvent être absentes. Un sentier sans difficulté ou sans période d’ouverture déterminable reste cartographiable et consultable pour les rapports. Les organisateurs voient les sentiers dont la période est déterminable, à l’année ou à partir de dates enregistrées, et dont la difficulté correspond à leur certification. Le système ne convertit pas une saison nominale en dates d’ouverture fictives. Un segment retraité par la source reste référencé par ses randonnées et cesse d’accepter de nouvelles créations ou inscriptions.

Sources officielles : [Portail du gouvernement ouvert](https://open.canada.ca/data/en/dataset/bbe5770e-a82c-4a8f-a344-0e895f3e2c40) · [Métadonnées ArcGIS CCN](https://services2.arcgis.com/WLyMuW006nKOfa5Z/arcgis/rest/services/NCC_Paths_and_Trails/FeatureServer/1) · [Open-Meteo](https://open-meteo.com/en/docs) · [Politique des tuiles OSM](https://operations.osmfoundation.org/policies/tiles/).

## Planification et notifications

La fermeture est attribuée à `system@cairn.invalid` et revalide l’état sous verrou via la commande existante. Le rappel sélectionne les randonnées commençant le lendemain civil à Toronto, puis la commande revalide l’état et les participants confirmés. La clé `reminder:{randonnée}:{date}:{destinataire}` est unique. Les traitements répétés ou concurrents convergent vers une seule intention par rappel et destinataire.

La livraison SMTP prend un lease par message, puis enregistre le résultat par jeton de lease. Les tentatives échouées sont bornées et espacées. Une livraison ambiguë, par exemple une rupture de connexion après acceptation par SMTP, peut être effectuée deux fois lors de la reprise. Tous les déclencheurs manuels exigent une session administrateur et le profil `demo` sans profil `prod` ou `production`.

## Fonctionnalité bonus · Carte de randonnée

- **Application** — `GeoPoint` impose les plages latitude et longitude. `TrailGeometryReader` et la représentation WGS84 permettent de lire les tracés indépendamment du fournisseur. `CreateHikeRequest` et `HikeRecord` transportent le point choisi.
- **Infrastructure** — Flyway V3 stocke les tracés dans PostgreSQL et V5 stocke les deux coordonnées du point dans la randonnée, avec une contrainte d’intégrité. Les randonnées historiques gardent un point nul et leur départ textuel. Le rappel choisit le point de rencontre lorsqu’il existe.
- **Web** — La carte est publique pour une randonnée ouverte. Pour les autres états, les règles de consultation de la randonnée continuent de s’appliquer. La carte d’un sentier du formulaire de gestion est accessible aux organisateurs et administrateurs.
- **Frontend** — Leaflet 1.9.4 centre le tracé réel, permet de sélectionner ou déplacer le point en cliquant et permet sa réinitialisation. Le fond OpenStreetMap affiche son attribution. Le détail et les rapports disposent d’un repli textuel.
- **Contrats** — Le nouveau scénario Cucumber conserve les coordonnées sélectionnées. Les tests d’adaptateur vérifient les plages, le format des tracés et le refus d’une page CCN incomplète.

## Vérification et limites

Le travail a été rebasé sur le dernier commit Phase 2 publié, `08efcde`, identifié par l’API GitHub et importé depuis la copie synchronisée du Mac. Le hash du fichier de verrouillage publié correspond à celui du dépôt de départ. La seule modification d’arbre de dépendances demandée ensuite ajoute Leaflet 1.9.4, à partir du hash d’intégrité du registre. Le lockfile distingue 10 entrées utilisées en production et 571 entrées réservées au développement. L’accès à l’API d’audit npm et à sa variante de production a échoué au DNS. Les 10 alertes modérées et l’alerte haute remontées précédemment doivent être réexaminées avant toute mise à jour ciblée.

| Vérification | Résultat |
| --- | --- |
| Base backend sur le Mac de l’équipe | 110 réussites rapportées pour la phase précédente, avant les nouveaux changements |
| Contrats, sécurité MVC en mémoire et adaptateurs | 108 tests réussis via JUnit Platform et les bibliothèques en cache. L’adaptateur SMTP Spring Mail a été exclu de cette compilation de secours. |
| TypeScript, templates et tests Angular | Compilation stricte réussie avec Angular 21.2.27. Les 7 tests Vitest passent. Le contrôle `npm ci --dry-run --offline` accepte le lockfile. |
| Docker Compose | Configurations principale, Mailpit et développement validées par `docker compose config --quiet` |
| Gradle complet et Testcontainers finaux | Gradle bloqué par les permissions du socket local. Docker Desktop inaccessible à cette session. Les scénarios PostgreSQL finaux sont écrits, mais restent à exécuter. |
| Build frontend et E2E déployés | Dépendance Leaflet inaccessible dans cette session et accès réseau local/Docker indisponible. Playwright détecte trois parcours. Le build de production, leur exécution sur l’API réelle, les captures et le redémarrage conteneurisé restent à vérifier. |
| Fournisseurs réels | Métadonnées et contrats HTTP consultés. Import CCN opérationnel, météo et livraison SMTP à valider sur la machine de démonstration. |

Voir le [README](../README.md) pour les commandes de validation, l’utilisation de Mailpit, les variables de configuration et la vérification de la persistance après redémarrage. La publication de la branche finale a échoué sur la résolution DNS Git et GitHub a refusé la création de la référence via son intégration (HTTP 403).

Pour appliquer les seuls commits d’intégration, télécharger le fichier `seg3502-d3-final-integration.mbox` dans `Downloads`, puis utiliser une copie de travail propre :

```sh
git fetch origin
git switch -c feature/d3-final-integration 08efcde
git am "$HOME/Downloads/seg3502-d3-final-integration.mbox"
```

## Déclaration relative à l’IA

ChatGPT Codex (GPT-6, Codex Desktop 26.1120.50957) a assisté la lecture du contrat, des métadonnées et de la configuration existante, l’implémentation des adaptateurs et de l’interface, la construction des tests, la vérification statique et la rédaction de ce rapport et du guide vidéo. Les versions, limites et résultats d’exécution sont distingués ci-dessus. Revoir les écrans, le rapport et le parcours complet avec le déploiement de l’équipe avant soumission.

[Lien vidéo et déroulement](demonstration-livrable-3.md).

## Recette finale sur la base publiée

Le déploiement de l’équipe à partir de `c03b0cd` a démarré sur Docker avec les trois services sains et les migrations V1 à V5 validées. La recette a ensuite reproduit le défaut de schéma CCN et vérifié les requêtes corrigées sur la couche publique. Le [journal de QA](qa-livrable-3.md) consigne les correctifs, les exécutions, la couverture des douze cas et les étapes de recette restantes.
