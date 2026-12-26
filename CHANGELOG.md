# Journal des versions

## 2.0.0 (pas encore publiée)

Le mod est réécrit : nouveau menu, nouveau moteur de combat, nouvel apprentissage.

### Mise à jour

- Retirez l'ancien `.jar` et mettez le nouveau à sa place. Réglages, statistiques et historique sont repris.
- Kira n'a plus besoin d'Essential, et ne télécharge plus rien au premier lancement.
- Revenir à la version 1 reste possible : le fichier de réglages garde tout ce qu'elle y avait mis.

### Nouveau

- **Menu.** Sept pages au lieu de trois onglets, avec une recherche, une explication pour chaque réglage et un bouton pour revenir à la valeur d'origine. Net à toutes les tailles d'écran.
- **Statistiques.** Évolution du taux de victoire, résultats par mode et historique, pour la session ou depuis le début. Vos propres duels peuvent être comptés à part.
- **Apprentissage.** Une page montre ce que le bot préfère désormais aux réglages d'origine, et à quel point il en est sûr.
- **Visée à l'arc.** Le bot regarde où passent ses flèches et corrige tout seul sa visée, selon la distance. Ce qu'il apprend dans un mode sert dans tous les autres.
- **Accélération progressive.** En solo comme sur tous les serveurs, les clics commencent doucement puis atteignent la cadence réglée. Une courte pause garde une partie de la vitesse. La page « Combat » en montre la courbe et permet de désactiver cette accélération.
- **Diagnostic.** Le mod vérifie ce qui empêche le plus souvent le bot de marcher, et prépare un rapport à copier.
- **Affichage en jeu.** Il se déplace à la souris, change de taille et peut n'afficher que l'essentiel.
- **Commande `/kira`.** Elle sait aussi démarrer ou arrêter le bot, choisir un mode et donner les résultats.
- **Rotation.** Autant de modes que voulu, dans l'ordre choisi, au lieu de trois.
- **Pause entre deux parties.** Réglable après une victoire et après une défaite.
- **Prédiction.** Tous les réglages de ce mode du « Hit & Block » sont maintenant dans le menu.
- **Épée comme en 1.7.** Le « block hit » est de retour : l'épée finit son coup même en parant, et se tient dans la main comme avant la 1.8. Seule l'image change, et la page « Affichage » permet de revenir à l'épée de la 1.8.

### Combat

- La canne, l'arc et les perles suivent la trajectoire calculée par Minecraft et visent là où l'adversaire sera. Avant, un lancer de canne sur deux était perdu, et les flèches tombaient trop court au-delà de 27 blocs environ.
- Les flèches ne passent plus sous les pieds d'un adversaire qui saute.
- De loin, le bot esquive les flèches : il se tourne sur le côté, saute en courant, puis revient sur l'adversaire. Avant, il parait en se décalant à peine. À moins de 14 blocs, il ne se détourne pas.
- Le bot saute les marches dans tous les modes, même quand l'adversaire n'est pas encore visible. Il restait bloqué devant.
- Le bot évite le feu allumé au briquet, dans tous les modes : il le contourne, saute par-dessus ou en sort. Il ne sautait qu'en OP, et souvent trop tôt.
- Quand l'adversaire s'éloigne pour se soigner, le bot le nargue parfois en s'accroupissant. Se coupe dans le menu.
- La relance du sprint après un coup (W-tap) a enfin lieu. Elle était annulée au tick suivant.
- De près, le bot court droit sur l'adversaire. Il se décalait sans arrêt, ce qui lui faisait rater des coups.
- **OP** : la seconde potion de régénération est gardée pour quand la vie baisse. Le bot ne reste plus immobile quand l'adversaire mange.
- **Combo** : projeté en l'air, le bot revient au contact avec une perle, même en début de partie. Ces perles étaient souvent gaspillées. Il remplace aussi son armure cassée.
- **Sumo** : le regard ne se fige plus et le bot continue d'avancer en sautant.
- **Boxing** : la distance se règle dans le bon sens. Les murs sont vraiment détectés, au lieu d'être devinés.
- **Bow** : le bot court et saute entre ses tirs. Il restait presque sur place à bander son arc, surtout quand l'adversaire était loin. Il garde ses distances, et contourne les murs pour trouver une ligne de tir. Il ne jette plus ses perles : elles coûtent 2,5 cœurs et faisaient perdre plus de duels qu'elles n'en sauvaient.
- **Blitz** : se sert vraiment du kit. Il n'utilisait ni ses potions ni son arc, et écrivait sans arrêt dans le chat.

### Corrigé

- Une victoire sous un pseudo d'emprunt (`/nick`) était comptée comme une défaite.
- Le bot pouvait rester bloqué en « combat » après la fin d'une partie.
- Un message de l'adversaire comme « WINNER! » suffisait à tromper le bot.
- Une erreur d'Hypixel pendant une relance pouvait envoyer deux commandes à la suite.
- Le bot ne se reconnectait pas quand le serveur coupait la connexion sans donner de raison.
- Le jeu pouvait se figer quand l'arrêt automatique quittait un monde solo.
- Des gestes prévus pendant un combat se poursuivaient dans le suivant.
- Des réglages pouvaient se perdre si le jeu se fermait pendant leur enregistrement.
- L'apprentissage notait une partie d'après le bilan de toute la session. Chaque partie compte maintenant pour elle-même.

### Changé

- « Relance de la recherche » et les deux minutes sans adversaire durent le temps annoncé. Avant, ce temps passait deux fois trop vite : 30 secondes en duraient 15.
- Les limites d'arrêt automatique se comptent depuis la mise en marche du bot.
- Le bot abandonne après dix essais de reconnexion, au lieu d'insister sans fin.
- Dans une nouvelle installation, le « Hit & Block » bloque une fois sur deux quand il est activé. La chance de départ était de 0 %, il ne faisait donc rien.
- Une valeur écrite à la main dans `kira.toml` et hors des limites est ramenée à la plus proche.

### Retiré

- Les réglages qui n'avaient aucun effet : clé d'API, esquive de joueurs, webhook Discord, défaites volontaires et « Auto Requeue Delay », remplacé par les deux pauses réglables.
- Les réglages d'apprentissage qui ne changeaient rien, ou que le bot calcule maintenant lui-même.

## Versions précédentes

Elles sont décrites sur la page des [versions publiées](https://github.com/Dayti-0/Kira-Dueller-Hypixel-Bot/releases).
