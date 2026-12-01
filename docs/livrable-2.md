# Groupe 14 · Cairn (CAR-HMS)

## Livrable 2 — Domaine

SEG 3502 · Architecture et conception de logiciels · Automne 2026  
Université d’Ottawa · Dr Kalonji Kalala  
4 décembre 2026

| Membre | GitHub | Numéro étudiant |
| --- | --- | --- |
| Mathew Al-Frenn | MathewAlfrenn | 300356097 |
| Bradley-Hans Desmornes | Bradleyh212 | 300363947 |

## 2. Sommaire exécutif

Ce document présente au professeur et aux auxiliaires la conception tactique de Cairn, le système de gestion des randonnées du club. Il décrit les agrégats, les réalisations des cas d’utilisation et les décisions qui guident l’implémentation des contrats Cucumber.

## 3. Équipe et rôles

| Membre | Tâches réalisées au livrable 2 |
| --- | --- |
| Mathew Al-Frenn | À confirmer avec l’équipe |
| Bradley-Hans Desmornes | À confirmer avec l’équipe |

## 4. Hypothèses et décisions de conception

- **H1, H11.** L’inscription au club et la création des invitations sont externes. L’enregistrement d’un randonneur consomme une invitation valide et inutilisée. Pour un mineur, la décharge enregistre le nom du tuteur qui l’a acceptée.
- **H2, H3.** Les quatre niveaux d’habileté correspondent aux quatre difficultés de sentier. Une inscription accepte au plus un échelon au-dessus de l’habileté. Un organisateur doit atteindre au moins le niveau de difficulté du sentier.
- **H4–H6.** Un organisateur est un randonneur qui détient une certification valide à la date de la sortie. Les comptes administrateurs sont provisionnés à part. Les commandes comparent le courriel fourni à l’identité authentifiée.
- **H7.** Le catalogue garde la dernière copie connue des sentiers de la CCN. Un sentier doit être situé dans la région de la capitale nationale, permettre la randonnée et être ouvert à la date de la sortie.
- **H8.** La fermeture est autorisée dès que l’échéance est atteinte et est attribuée au système. Les commandes d’inscription et d’annulation la vérifient aussi directement.
- **H9, H10.** Le rappel est envoyé aux inscrits confirmés la veille, selon la date locale d’Ottawa. Le service météo signale l’indisponibilité de la prévision et le service de courriel envoie alors le rappel sans avertissement.
- **D1.** Les sous-domaines Randonnées et Inscriptions partagent l’agrégat Hike. La capacité, la liste d’attente et le statut sont ainsi mis à jour ensemble. Une inscription a son propre identifiant et référence le randonneur par son courriel. Un participant peut se réinscrire après une annulation, tout en conservant son historique.
- **D2.** L’ordre d’insertion des inscriptions départage les entrées qui ont le même horodatage. Lors d’une annulation, la promotion utilise le premier inscrit encore en attente.
- **D3.** Les dates de certification incluent les deux bornes. La date limite est strictement avant le départ et au plus 14 jours calendaires avant celui-ci en heure d’Ottawa. Les dates de la saison sont évaluées dans ce même fuseau.
- **D4.** Le courriel normalisé identifie le randonneur. Le CU2 reçoit le mot de passe et en confie le traitement à l’authentification. L’enregistrement coordonne la création du profil et des identifiants de connexion avec la consommation de l’invitation.
- **D5.** Les lectures de formulaire et les recherches ne changent aucun état. Une recherche combine les filtres fournis. La personnalisation indique, pour chaque résultat, la compatibilité d’habileté.
- **D6.** Les notifications sont envoyées après les changements d’état. Les événements décrivent les changements enregistrés. Le port d’envoi du courriel et le port d’émission des événements sont exercés par des stubs en mémoire.
- **Autorisation du CU7.** Un randonneur modifie son propre profil. Un administrateur autorisé peut modifier le profil personnel, l’adhésion et la certification d’un randonneur. La commande de profil reçoit séparément le courriel de l’acteur et celui du randonneur cible.
- **D7.** Les rapports utilisent des projections par identifiant de sentier et par période. Le cas d’utilisation de génération du rapport est exclu des réalisations demandées.

## 5. Modèle du domaine

Les diagrammes présentent les concepts, les agrégats et leurs références pour chacun des huit sous-domaines.

### Randonnées

Les références `organizerEmail` et `trailId` désignent les racines `Hiker` et `Trail` de leurs agrégats respectifs. Le statut courant et l’historique des transitions appartiennent à la randonnée.

```mermaid
classDiagram
    class Hike {
        <<racine>>
        UUID id
        String organizerEmail
        String trailId
        HikeStatus status
        String cancellationReason
    }
    class HikeDetails {
        <<objet-valeur>>
        String title
        String description
        OffsetDateTime startsAt
        Duration expectedDuration
        OffsetDateTime registrationDeadline
        int capacity
    }
    class HikeTransition {
        <<objet-valeur>>
        HikeStatus status
        String actorId
        OffsetDateTime occurredAt
    }
    Hike "1" o-- "1" HikeDetails
    Hike "1" o-- "1..*" HikeTransition
```

### Inscriptions

Les inscriptions appartiennent à l’agrégat Randonnée. Chaque inscription référence le randonneur par `hikerEmail`.

```mermaid
classDiagram
    class Hike {
        <<racine>>
        UUID id
    }
    class Registration {
        <<entite>>
        UUID id
        String hikerEmail
        OffsetDateTime registeredAt
        RegistrationState status
    }
    Hike "1" o-- "0..*" Registration : ordre d’arrivée
```

### Admissibilité

La politique vérifie la compatibilité avec la difficulté du sentier et le statut d’adhésion du randonneur.

```mermaid
classDiagram
    class EligibilityFacade {
        <<service>>
        matches(skill, difficulty) Boolean
        requireEligible(skill, difficulty, membership)
    }
    class HikingSkill {
        <<objet-valeur>>
        BEGINNER
        INTERMEDIATE
        ADVANCED
        EXPERT
    }
    class Difficulty {
        <<objet-valeur>>
        EASY
        MODERATE
        DIFFICULT
        VERY_DIFFICULT
    }
    class Membership {
        <<objet-valeur>>
        ACTIVE
        EXPIRED
        SUSPENDED
    }
    EligibilityFacade ..> HikingSkill
    EligibilityFacade ..> Difficulty
    EligibilityFacade ..> Membership
```

### Randonneurs et certifications

L’invitation consommée référence le randonneur associé par son courriel.

```mermaid
classDiagram
    class Hiker {
        <<racine>>
        String email
        Membership membership
    }
    class Invitation {
        <<racine>>
        String code
        String usedByEmail
    }
    class Profile {
        <<objet-valeur>>
        String name
        String phoneNumber
        String homeAddress
        LocalDate dateOfBirth
        HikingSkill skill
    }
    class EmergencyContact {
        <<objet-valeur>>
        String name
        String phoneNumber
    }
    class Waiver {
        <<objet-valeur>>
        LocalDate acceptedOn
        String guardianName
    }
    class Certification {
        <<objet-valeur>>
        String number
        LocalDate issuedOn
        LocalDate expiresOn
        Difficulty level
    }
    Hiker "1" o-- "1" Profile
    Hiker "1" o-- "1" Waiver
    Hiker "1" o-- "0..1" Certification
    Profile "1" o-- "1" EmergencyContact
```

### Sentiers

```mermaid
classDiagram
    class Trail {
        <<racine>>
        String id
        String name
        Difficulty difficulty
        String startLocation
        Boolean inCapitalRegion
        Boolean hikingAllowed
    }
    class OpeningSeason {
        <<objet-valeur>>
        MonthDay from
        MonthDay through
    }
    Trail "1" o-- "1" OpeningSeason
```

### Notifications et rappels

Le destinataire est identifié par son adresse de courriel.

```mermaid
classDiagram
    class Notification {
        <<objet-valeur>>
        String recipient
        String subject
        String body
    }
    class NotificationFacade {
        <<service>>
        signUp(recipient, position) Notification
        promotion(recipient) Notification
        cancellation(recipient, reason) Notification
        reminder(recipient, hike, trail, forecast) Notification
    }
    NotificationFacade ..> Notification
```

### Authentification et autorisation

Le principal authentifié identifie l’utilisateur par courriel ou représente le système.

```mermaid
classDiagram
    class Actor {
        <<objet-valeur>>
        String email
        ActorRole role
    }
    class ActorRole {
        <<objet-valeur>>
        HIKER
        ADMINISTRATOR
        SYSTEM
    }
    class AuthorizationFacade {
        <<service>>
        requireSelf(email)
        requireAdministrator(email)
        requireSystem()
    }
    Actor "1" o-- "1" ActorRole
    AuthorizationFacade ..> Actor
```

### Rapports d’utilisation

Le rapport présente les trois compteurs du CU12 pour un sentier et une période.

```mermaid
classDiagram
    class TrailUsage {
        <<objet-valeur>>
        String trailId
        int hikeCount
        int participantCount
        int cancelledHikeCount
    }
    class ReportPeriod {
        <<objet-valeur>>
        LocalDate from
        LocalDate through
    }
    TrailUsage "1" o-- "1" ReportPeriod
```

## 6. Réalisations de cas d’utilisation

Le niveau 1 montre les échanges du cas d’utilisation avec les façades et les services externes. Le niveau 2 montre les opérations de domaine, les fabriques, les dépôts et l’émission des événements. Les CU3, CU4 et CU12 sont exclus de cette section.

Les diagrammes présentent le chemin nominal et, lorsque le résultat change, les principales variantes. Un échec de validation interrompt la commande avant toute écriture. Les événements produits lors d’une opération sont publiés après l’enregistrement.

### CU1. Parcourir les randonnées

- **Niveau 1 :** [CU1-niveau-1.mmd](diagrams/sequences/CU1-niveau-1.mmd)
- **Niveau 2 :** [CU1-niveau-2.mmd](diagrams/sequences/CU1-niveau-2.mmd)

### CU2. Enregistrer un randonneur

- **Niveau 1 :** [CU2-niveau-1.mmd](diagrams/sequences/CU2-niveau-1.mmd)
- **Niveau 2 :** [CU2-niveau-2.mmd](diagrams/sequences/CU2-niveau-2.mmd)

### CU5. S’inscrire à une randonnée

- **Niveau 1 :** [CU5-niveau-1.mmd](diagrams/sequences/CU5-niveau-1.mmd)
- **Niveau 2 :** [CU5-niveau-2.mmd](diagrams/sequences/CU5-niveau-2.mmd)

### CU6. Annuler une inscription

- **Niveau 1 :** [CU6-niveau-1.mmd](diagrams/sequences/CU6-niveau-1.mmd)
- **Niveau 2 :** [CU6-niveau-2.mmd](diagrams/sequences/CU6-niveau-2.mmd)

### CU7. Mettre à jour un randonneur

- **Niveau 1 :** [CU7-niveau-1.mmd](diagrams/sequences/CU7-niveau-1.mmd)
- **Niveau 2 :** [CU7-niveau-2.mmd](diagrams/sequences/CU7-niveau-2.mmd)

### CU8. Fermer une randonnée

- **Niveau 1 :** [CU8-niveau-1.mmd](diagrams/sequences/CU8-niveau-1.mmd)
- **Niveau 2 :** [CU8-niveau-2.mmd](diagrams/sequences/CU8-niveau-2.mmd)

### CU9. Envoyer un rappel de randonnée

- **Niveau 1 :** [CU9-niveau-1.mmd](diagrams/sequences/CU9-niveau-1.mmd)
- **Niveau 2 :** [CU9-niveau-2.mmd](diagrams/sequences/CU9-niveau-2.mmd)

### CU10. Créer une randonnée

- **Niveau 1 :** [CU10-niveau-1.mmd](diagrams/sequences/CU10-niveau-1.mmd)
- **Niveau 2 :** [CU10-niveau-2.mmd](diagrams/sequences/CU10-niveau-2.mmd)

### CU11. Annuler une randonnée

- **Niveau 1 :** [CU11-niveau-1.mmd](diagrams/sequences/CU11-niveau-1.mmd)
- **Niveau 2 :** [CU11-niveau-2.mmd](diagrams/sequences/CU11-niveau-2.mmd)

## 7. Déclaration d’utilisation de l’IA générative

ChatGPT (Codex) a été utilisé pour restructurer le brouillon, proposer des décisions et des diagrammes de conception et préparer la configuration initiale des contrats Cucumber. L’équipe précisera l’usage final après la revue du document et du code.

## 8. Références

- Document des exigences initiales du CAR-HMS (CAR-Req-01), automne 2026.
- Groupe 14, SEG 3502. Dépôt du projet Cairn et contrats Cucumber du livrable 1.
- SEG 3502. Énoncé du livrable 2, automne 2026.

### Bonus — Intégration continue

- [Phase rouge — 99 scénarios Cucumber échouent sur les commandes `TODO()`](https://github.com/Bradleyh212/seg3502_car_hms/actions/runs/46583637729)
- [Phase verte — les scénarios Cucumber passent](https://github.com/Bradleyh212/seg3502_car_hms/actions/runs/46588196162)
