# Livrable 3 — Infrastructure et système complet

**Groupe 14 — Cairn Hiking Event Management System (CAR-HMS)**

SEG3502 — Architecture et conception de logiciels, automne 2026
Université d’Ottawa — Professeur Dr Kalonji Kalala
9 décembre 2026

| Membre | Nom d’utilisateur GitHub | Numéro étudiant |
| --- | --- | --- |
| Mathew Al-Frenn | MathewAlfrenn | 300356097 |
| Bradley-Hans Desmornes | Bradleyh212 | 300363947 |

## 2. Résumé

Ce document présente au professeur et aux auxiliaires la conception de l’infrastructure de Cairn pour la consultation et la gestion des randonnées. Il décrit les choix d’architecture, les parcours de l’interface et les vérifications prévues pour la démonstration du système complet.

## 3. Équipe et rôles

| Membre | Nom d’utilisateur GitHub | Contributions au livrable 3 |
| --- | --- | --- |
| Mathew Al-Frenn | MathewAlfrenn | Rédaction du rapport, développement et préparation de la vidéo (50 %). |
| Bradley-Hans Desmornes | Bradleyh212 | Rédaction du rapport, développement et préparation de la vidéo (50 %). |

## 4. Hypothèses et changements réalisés

- **H1. Inscription par invitation.** La consultation des randonnées ouvertes et la connexion sont accessibles sans session. La création d’un compte est également accessible sans session si la personne fournit un code d’invitation valide et inutilisé. Le code est consommé lors de la création réussie du compte. Le nouveau randonneur doit ensuite se connecter pour accéder aux fonctions protégées.
- **H2. Date et heure.** Les horaires affichés et les échéances calculées à partir d’une date civile utilisent le fuseau `America/Toronto`. Une horloge injectable permet de vérifier les rappels et les fermetures à des instants déterministes.
- **H3. Sentiers.** Cairn utilise une copie locale des données publiées par la Commission de la capitale nationale (CCN). L’import conserve la source et la date de mise à jour pour identifier le dernier jeu de données valide.
- **H4. Environnement de démonstration.** Les comptes et invitations de test utilisent des données fictives. La configuration de démonstration permet de diriger la météo vers une adresse invalide et de déclencher les tâches planifiées à la demande.

### Changements réalisés et justification

- **Connexion et déconnexion.** La couche applicative expose les opérations d’ouverture et de fermeture de session. L’adaptateur Spring Security les relie à la session HTTP pour couvrir ces deux cas sans introduire de dépendance à Spring dans le domaine.
- **Rapport d’utilisation des sentiers.** Une requête applicative réservée à l’administrateur agrège les randonnées, les participants confirmés et les annulations pour un sentier et une période. Cette projection couvre le nouveau cas de consultation sans modifier les données.
- **Tâches planifiées.** Les tâches du backend sélectionnent les randonnées admissibles à une fermeture ou à un rappel, puis appellent les commandes existantes avec une identité système. Les rappels concernent les participants confirmés des randonnées du lendemain à Toronto. Une clé unique évite de mettre deux fois le même rappel en file.
- **Adaptateurs.** L’infrastructure implémente les ports de persistance, d’authentification et de services externes. L’ajout d’une représentation de coordonnées et d’un point de rencontre facultatif permet la cartographie tout en isolant Leaflet et le fournisseur de tuiles.

## 5. Justification architecturale

### Architecture propre

Angular appelle l’API REST. Les contrôleurs des cas d’utilisation délèguent aux commandes et aux requêtes de la couche applicative. Spring injecte les adaptateurs qui implémentent les interfaces de persistance et de services externes. Le domaine et la couche applicative restent indépendants de Spring et de SQL.

### Attributs de qualité

**Authentification et autorisation.** Spring Security gère les sessions et les rôles. Les commandes vérifient les droits sur la ressource. Les mots de passe sont hachés avec BCrypt, le cookie est HttpOnly et Secure en HTTPS, et les écritures sont protégées contre les requêtes CSRF.

**Confidentialité.** L’API publique exclut les coordonnées personnelles. L’accès aux profils est contrôlé et Nginx désactive le cache des réponses API.

**Indisponibilité des services externes.** Si la CCN est indisponible, Cairn garde la dernière copie valide des sentiers. Sans prévision météo, le rappel est mis en file sans alerte. Si SMTP échoue, les notifications sont retentées sans annuler les opérations déjà enregistrées.

**Observabilité.** Le backend expose un point de contrôle de santé. L’état de réplication des sentiers, le statut et les tentatives des notifications ainsi que les résultats des déclencheurs de démonstration aident à identifier les pannes.

### Concurrence et déploiement

L’application monopage (SPA) Angular gère la navigation et les formulaires sans recharger la page entière. Spring Boot centralise la validation des opérations concurrentes. PostgreSQL verrouille la randonnée pendant l’inscription pour éviter de confirmer deux personnes pour la dernière place.

Docker Compose lance Angular avec Nginx, Spring Boot et PostgreSQL. Le fichier `.env.example` active le profil Mailpit pour les essais de courriel.

```mermaid
flowchart TD
    U["Navigateur"]
    subgraph C["Réseau Docker Compose"]
        F["frontend · Angular et Nginx"]
        B["backend · API Spring Boot et planificateur"]
        D["postgres · PostgreSQL et volume persistant"]
        M["Mailpit · facultatif"]
        F -->|Proxy /api| B
        B -->|JDBC| D
        B -. Test SMTP .-> M
    end
    U -->|HTTP| F
    U -->|Tuiles HTTPS| T["OpenStreetMap"]
    B --> X["Services externes · CCN, Open-Meteo et SMTP"]
```

### Vérifications du déploiement

Les principaux parcours ont été vérifiés sous Docker, dont la création de compte, l’inscription, l’annulation et le rapport administrateur. L’équipe a confirmé l’affichage d’un tracé réel de la CCN dans Leaflet et la réception du rappel sans météo dans Mailpit. Un test automatisé couvre la mise en file de ce rappel. Voir le [journal de QA](qa-livrable-3.md).

## 6. Conception de l’expérience utilisateur

### Maquette filaire

La page d’accueil présente les filtres et la liste des randonnées ouvertes. Le panneau de détail affiche l’heure, la difficulté et les places disponibles. Les actions sont adaptées au rôle et à l’état de la session. Les données de la maquette sont fictives.

![Maquette filaire de la consultation des randonnées ouvertes](diagrams/livrable-3/maquette-cairn.png)

### Storyboards

#### Connexion

```mermaid
flowchart LR
    A["Accueil public"] --> B["Formulaire de connexion"]
    B -->|Identifiants acceptés| C["Accueil ou page demandée"]
    B -->|Identifiants refusés| D["Formulaire avec erreur"]
    D --> B
```

#### Déconnexion

```mermaid
flowchart LR
    A["Navigation du compte"] --> B["Se déconnecter"]
    B --> C["Session invalidée"]
    C --> D["Accueil public"]
```

#### Créer une randonnée

```mermaid
flowchart LR
    A["Mes randonnées"] --> B["Formulaire de création"]
    B -->|Données valides| C["Détail de la randonnée créée"]
    B -->|Règle enfreinte| D["Formulaire avec motif du refus"]
    D --> B
```

#### S’inscrire à une randonnée

```mermaid
flowchart LR
    A["Liste des randonnées"] --> B["Détail et confirmation"]
    B -->|Place disponible| C["Inscription confirmée"]
    B -->|Randonnée complète| D["Mise en attente"]
    B -->|Inscription refusée| E["Détail avec motif du refus"]
```

### Fonctionnalité bonus — Carte de randonnée

Le formulaire de création affiche le tracé CCN dans Leaflet sur un fond OpenStreetMap. L’organisateur choisit un point de rencontre en cliquant sur la carte. Le détail de la randonnée affiche le tracé et le point enregistré. Les renseignements textuels restent accessibles si le tracé ou le point est absent.

| Modification | Justification |
| --- | --- |
| Le domaine et la commande `createHike` acceptent un point de rencontre en latitude et longitude. Le contrat Cucumber vérifie sa conservation. | L’organisateur peut enregistrer le lieu de rendez-vous choisi sur la carte. Le point reste facultatif, notamment pour les randonnées existantes. |
| Le port `TrailGeometryReader` fournit le tracé en WGS84. Les migrations V3 et V5 stockent le tracé et le point de rencontre dans PostgreSQL. | Le détail peut réafficher les coordonnées après un redémarrage et la couche applicative peut lire le tracé sans dépendre de son fournisseur. |
| L’adaptateur Leaflet gère le fond OpenStreetMap et son attribution. | Un changement de fournisseur de tuiles se fait dans l’adaptateur frontend. |

## 7. Déclaration relative à l’IA générative

ChatGPT et Codex ont aidé à structurer et réviser le rapport, à préparer la maquette et les storyboards, ainsi qu’à implémenter et vérifier certaines parties du code et des tests. Les limites des vérifications sont indiquées dans le rapport et le journal de QA.

## 8. Démonstration

[Voir la vidéo de démonstration sur YouTube](https://youtu.be/9Q_hbRnWfbY)

| Début | Section |
| --- | --- |
| 0:00 | Parcourir les randonnées |
| 1:38 | Enregistrer un randonneur |
| 2:39 | Se connecter |
| 3:00 | Créer une randonnée et tester la carte |
| 4:27 | S’inscrire à une randonnée |
| 5:54 | Annuler une inscription |
| 6:41 | Mettre à jour un randonneur |
| 8:15 | Générer un rapport d’utilisation |
| 8:54 | Annuler une randonnée |
| 9:39 | Fermer une randonnée |
| 10:16 | Envoyer un rappel sans météo |
| 10:47 | Se déconnecter |

## 9. Références

- SEG3502 — Énoncé du livrable 3, « Infrastructure et système complet ».
- CAR-Req-01 — Cahier des charges de Cairn.
- [Dépôt Cairn et livrable 2 du groupe 14](https://github.com/Bradleyh212/seg3502_car_hms/tree/fd35c2fb2eee7121677a9bf7c758f289136206ec).
- [Exemple d’infrastructure du cours — Système d’enchères Spring MVC](https://github.com/SEG3102-Fall2026/auction-system-spring-mvc).
- [Dépôt Cairn, état du code revu au commit 5439a19](https://github.com/Bradleyh212/seg3502_car_hms/tree/5439a199c806ac1009a8f19693156785830d6309).
- [Données de sentiers de la CCN](https://open.canada.ca/data/en/dataset/bbe5770e-a82c-4a8f-a344-0e895f3e2c40), [Open-Meteo](https://open-meteo.com/en/docs) et [OpenStreetMap](https://www.openstreetmap.org/copyright).
