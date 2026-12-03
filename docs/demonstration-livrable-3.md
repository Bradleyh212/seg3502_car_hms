# Démonstration · dix minutes

**Lien vidéo de l’équipe** — À ajouter après l’enregistrement.

Avant l’enregistrement, suivre la [recette finale](qa-livrable-3.md) et confirmer qu’un tracé issu de la dernière actualisation CCN s’affiche. Préparer une base de démonstration distincte et choisir des codes d’invitation inutilisés. Démarrer Nginx, le backend, PostgreSQL et Mailpit selon le README. Désactiver les tâches automatiques pour la vidéo et activer le worker SMTP. Vérifier les sorties proposées par le profil `demo` après l’import CCN. Choisir une sortie de capacité 1 ou en publier une sur un sentier CCN admissible. Ouvrir des fenêtres séparées pour le visiteur, l’organisateur et l’administrateur si nécessaire.

| Temps | Parcours | À montrer |
| --- | --- | --- |
| 0:00–0:45 | Parcourir les randonnées | Visiteur, filtres de sentier, date et difficulté. Le détail montre les places et le tracé, sans coordonnées privées du compte organisateur. |
| 0:45–1:30 | Enregistrer un randonneur | Utiliser un code d’invitation et accepter la décharge. Montrer que le code est à usage unique. |
| 1:30–2:10 | Se connecter | Essayer un mauvais mot de passe puis le bon. Actualiser la page et constater la restauration de la session. |
| 2:10–3:20 | Créer une randonnée et bonus | Connecter l’organisateur, choisir un sentier admissible, fixer une capacité de 1, sélectionner puis déplacer le point sur la carte. Le bouton « Retirer le point » permet de publier sans marqueur. Sélectionner de nouveau un point, publier et montrer les coordonnées enregistrées dans le détail. |
| 3:20–4:20 | S’inscrire à une randonnée | Confirmer l’inscription du premier randonneur et placer le second en attente. Ouvrir les deux messages Mailpit. |
| 4:20–5:10 | Annuler une inscription | Annuler la première inscription, constater la promotion, puis ouvrir le message de confirmation. |
| 5:10–6:10 | Mettre à jour un randonneur | Modifier un profil, puis utiliser la session administrateur pour changer une adhésion et enregistrer une certification. |
| 6:10–6:55 | Générer un rapport d’utilisation | Choisir le sentier et la période, relever randonnées, participants et annulations. |
| 6:55–7:30 | Annuler une randonnée | Saisir un motif, vérifier le changement d’état et le courriel. |
| 7:30–8:15 | Fermer une randonnée | Dans **Rapports**, préparer les fixtures puis déclencher la fermeture. Rouvrir le lien de la randonnée à fermer et montrer l’état fermé. |
| 8:15–9:30 | Envoyer un rappel, météo indisponible | Envoyer le rappel sans météo. Vérifier le message dans Mailpit, redéclencher et vérifier l’absence d’un second rappel pour la même randonnée et le même destinataire. Pour tester une panne HTTP, préparer une seconde fixture, démarrer avec une URL météo invalide et utiliser le déclencheur normal. |
| 9:30–10:00 | Se déconnecter | Se déconnecter et recharger une route privée. Montrer le retour à la connexion. |

Pour la vérification hors vidéo, faire une demande protégée sans en-tête CSRF via Nginx et vérifier le refus. Une panne SMTP se vérifie en arrêtant Mailpit après le démarrage, en inscrivant un randonneur et en constatant l’opération déjà validée. Relancer Mailpit et attendre la reprise.


## Vérifier la persistance après un arrêt complet

Depuis la racine du même projet Compose, déployer les images à jour avec `docker compose up -d --build --wait`. Se connecter avec le compte organisateur de démonstration, publier une randonnée à venir sur un sentier CCN avec un point sélectionné, puis y inscrire le compte randonneur de démonstration. Copier l’identifiant de la randonnée depuis son URL. Relever le titre, le tracé, le marqueur, les coordonnées et l’état de l’inscription.

Avec le même fichier `.env` et le même nom de projet, comparer la randonnée, son inscription, ses comptes et l’instantané avant et après l’arrêt complet. Remplacer le port et l’identifiant si nécessaire. La seconde commande de démarrage désactive la réimportation automatique pour que la comparaison porte sur les données déjà persistées. Si Mailpit faisait partie du projet, ajouter `--profile mailpit` aux commandes d’arrêt et de démarrage.

```sh
hike_id='UUID-de-la-randonnée-publiée'
base_url='http://localhost:8080'
capture() {
  curl -fsS "$base_url/api/hikes/$hike_id/map" &&
  docker compose exec -T postgres sh -c \
    'exec psql -XAt -v ON_ERROR_STOP=1 -v hike_id="$1" -U "$POSTGRES_USER" -d "$POSTGRES_DB"' sh "$hike_id" <<'SQL'
SELECT row_to_json(h) FROM hikes h WHERE h.id = :'hike_id'::uuid;
SELECT r.hiker_email, r.status FROM hike_registrations r
  WHERE r.hike_id = :'hike_id'::uuid ORDER BY r.hiker_email;
SELECT h.email FROM hikers h
  WHERE h.email IN ('admin@cairn.example', 'organisateur@cairn.example', 'randonneur@cairn.example')
  ORDER BY h.email;
SELECT feature_count, last_success_at FROM trail_replication WHERE source = 'NCC';
SELECT count(*), count(geometry) FROM trails WHERE source = 'NCC' AND allows_hiking;
SQL
}

before="$(mktemp)"
after="$(mktemp)"
capture > "$before" &&
docker compose down &&
CAR_HMS_NCC_IMPORT_ON_START=false docker compose up -d --wait &&
capture > "$after" &&
diff -u "$before" "$after"
```

Un diff vide confirme que les données relevées sont identiques. Vérifier ensuite le détail, le tracé et le marqueur dans le navigateur et se reconnecter pour retrouver l’inscription. Le volume reste en place pendant l’arrêt.
