# Démonstration · dix minutes

**Lien vidéo de l’équipe** — À ajouter après l’enregistrement.

Avant l’enregistrement, suivre la [recette finale](qa-livrable-3.md) et confirmer qu’un tracé issu de la dernière actualisation CCN s’affiche. Préparer une base de démonstration distincte et choisir des codes d’invitation inutilisés. Démarrer Nginx, le backend, PostgreSQL et Mailpit selon le README. Désactiver les tâches automatiques pour la vidéo et activer le worker SMTP. Garder un sentier CCN admissible avec géométrie et un itinéraire de démonstration de capacité 1. Ouvrir des fenêtres séparées pour le visiteur, l’organisateur et l’administrateur si nécessaire.

| Temps | Parcours | À montrer |
| --- | --- | --- |
| 0:00–0:45 | Parcourir les randonnées | Visiteur, filtres de sentier, date et difficulté. Le détail montre les places et le tracé, sans coordonnées privées du compte organisateur. |
| 0:45–1:30 | Enregistrer un randonneur | Utiliser un code d’invitation et accepter la décharge. Montrer que le code est à usage unique. |
| 1:30–2:10 | Se connecter | Essayer un mauvais mot de passe puis le bon. Actualiser la page et constater la restauration de la session. |
| 2:10–3:20 | Créer une randonnée et bonus | Connecter l’organisateur, choisir un sentier admissible, fixer une capacité de 1, sélectionner puis déplacer le point sur la carte. Publier et montrer le point enregistré dans le détail. |
| 3:20–4:20 | S’inscrire à une randonnée | Confirmer l’inscription du premier randonneur et placer le second en attente. Ouvrir les deux messages Mailpit. |
| 4:20–5:10 | Annuler une inscription | Annuler la première inscription, constater la promotion, puis ouvrir le message de confirmation. |
| 5:10–6:10 | Mettre à jour un randonneur | Modifier un profil, puis utiliser la session administrateur pour changer une adhésion et enregistrer une certification. |
| 6:10–6:55 | Générer un rapport d’utilisation | Choisir le sentier et la période, relever randonnées, participants et annulations. |
| 6:55–7:30 | Annuler une randonnée | Saisir un motif, vérifier le changement d’état et le courriel. |
| 7:30–8:15 | Fermer une randonnée | Dans **Rapports**, préparer les fixtures puis déclencher la fermeture. Rouvrir le lien de la randonnée à fermer et montrer l’état fermé. |
| 8:15–9:30 | Envoyer un rappel, météo indisponible | Envoyer le rappel sans météo. Vérifier le message dans Mailpit, redéclencher et vérifier l’absence d’un second rappel pour la même randonnée et le même destinataire. Pour tester une panne HTTP, préparer une seconde fixture, démarrer avec une URL météo invalide et utiliser le déclencheur normal. |
| 9:30–10:00 | Se déconnecter | Se déconnecter et recharger une route privée. Montrer le retour à la connexion. |

Pour la vérification hors vidéo, faire une demande protégée sans en-tête CSRF via Nginx et vérifier le refus. Une panne SMTP se vérifie en arrêtant Mailpit après le démarrage, en inscrivant un randonneur et en constatant l’opération déjà validée. Relancer Mailpit et attendre la reprise. Pour la durabilité, redémarrer PostgreSQL et le backend avec le même volume, puis ouvrir à nouveau le détail d’une randonnée cartographiée.
