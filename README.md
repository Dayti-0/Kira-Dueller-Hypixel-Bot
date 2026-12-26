<div align="center">
  <img src="kira.png" alt="" width="200">
  <h1>Kira Dueller</h1>
  <p>Un bot pour les duels d'Hypixel, sous forme de mod Forge pour Minecraft 1.8.9.</p>
  <p>
    <a href="https://github.com/Dayti-0/Kira-Dueller-Hypixel-Bot/releases"><img src="https://img.shields.io/github/v/release/Dayti-0/Kira-Dueller-Hypixel-Bot?label=version&color=e5303c" alt="Dernière version"></a>
    <img src="https://img.shields.io/badge/Minecraft-1.8.9-2b2e48" alt="Minecraft 1.8.9">
    <img src="https://img.shields.io/badge/Forge-11.15.1.2318-2b2e48" alt="Forge 11.15.1.2318">
  </p>
</div>

![Page d'accueil du menu, avec des résultats d'exemple](docs/images/accueil.png)

> [!WARNING]
> **Hypixel interdit ce que fait ce mod.** Ses règles excluent tout ce qui joue à la place du joueur, comme les clics automatiques, les macros ou l'aide à la visée ([règles sur les mods](https://support.hypixel.net/hc/en-us/articles/6472550754962/)). S'en servir là-bas peut faire bannir votre compte, et aucun réglage ne vous en protège. C'est à vos risques.

## Ce que Kira sait faire

Kira joue huit modes, chacun avec sa propre façon de combattre.

| Mode | Comment il joue |
|---|---|
| **Classic** | Fonce dès le début. Canne à pêche à moyenne distance, arc de loin, épée au contact. |
| **ClassicV2** | Même équipement, plus prudent : attend que la partie soit bien lancée, et n'approche en sautant que de loin. |
| **OP** | Jette ses potions en courant, mange dès que sa vie baisse, et tire sur un adversaire occupé à manger ou à boire. |
| **Combo** | Relance sa course à chaque coup pour garder l'adversaire en l'air. Projeté en l'air à son tour, il revient avec une perle. |
| **Sumo** | Relance son sprint à chaque coup pour projeter plus loin, et revient vers le centre dès que le vide approche. |
| **Boxing** | Court droit sur l'adversaire, relance sa course à chaque coup et reste collé tant que les coups s'enchaînent. |
| **Bow** | Court et saute entre ses tirs, garde ses distances, et contourne les murs pour trouver une ligne de tir. |
| **Blitz** | Se sert de ce que contient le kit choisi : potions, pommes, canne ou arc. |

Quel que soit le mode, il esquive les flèches tirées de loin, évite le feu au sol, saute les marches, et corrige lui-même sa visée à l'arc d'après les flèches qu'il a déjà tirées.

Entre deux combats, il peut aussi :

- **enchaîner les parties**, changer de mode au bout de quelques duels, et se reconnecter si le serveur redémarre ;
- **s'arrêter tout seul** après un nombre de parties, un temps de jeu ou 15 défaites de suite ;
- **apprendre** : à chaque partie il essaie des réglages proches de ceux d'origine, et revient plus souvent à ceux qui gagnent ;
- **compter les résultats**, y compris ceux de vos propres duels si vous le demandez.

Que vous jouiez ou que ce soit le bot, l'épée s'anime comme en 1.7, avec son « block hit » : elle finit son coup même en parant. Seule l'image change, et la page « Affichage » permet de revenir à l'épée de la 1.8.

## Installation

1. Installez [Forge 11.15.1.2318 pour Minecraft 1.8.9](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.8.9.html).
2. Téléchargez le `.jar` de la [dernière version](https://github.com/Dayti-0/Kira-Dueller-Hypixel-Bot/releases) et placez-le dans le dossier `mods`.
3. Lancez le jeu.

Depuis la version 2.0, aucun autre mod n'est nécessaire.

**Pour passer de la version 1 à la version 2**, retirez l'ancien `.jar` et mettez le nouveau à sa place. Vos réglages, vos statistiques et votre historique sont repris. Ce que l'ancien apprentissage avait retenu compte encore, mais peu : il notait une partie d'après le bilan de toute la session. Le [journal des versions](CHANGELOG.md) liste tout ce qui change.

## Premiers pas

| | |
|---|---|
| <kbd>Maj droite</kbd> ou `/kira` | Ouvre le menu |
| <kbd>;</kbd>, ou <kbd>$</kbd> sur un clavier AZERTY sous Windows | Démarre ou arrête le bot |
| `/kira mode Sumo` | Choisit le mode |
| `/kira stats` | Résultats de la session et au total |
| `/kira hud` | Déplace l'affichage en jeu |
| `/kira rapport` | Copie un rapport de diagnostic |

Les deux touches se changent dans les commandes de Minecraft, catégorie « ! Kira Dueller ».

Connectez-vous à Hypixel, choisissez un mode, puis démarrez le bot : il cherche une partie tout seul. Il joue avec vos touches, donc chacune doit être attribuée : avancer, reculer, gauche, droite, sauter, sprinter, s'accroupir, attaquer et utiliser. La page « Diagnostic » le vérifie.

## Le menu

<table>
  <tr>
    <td width="50%"><img src="docs/images/combat.png" alt="Page Combat"></td>
    <td width="50%"><img src="docs/images/statistiques.png" alt="Page Statistiques"></td>
  </tr>
  <tr>
    <td>Chaque réglage est expliqué. Une flèche apparaît à côté de ceux que vous avez changés, pour revenir à la valeur d'origine.</td>
    <td>Les résultats de la session ou depuis le début, mode par mode, avec l'historique des parties.</td>
  </tr>
  <tr>
    <td><img src="docs/images/apprentissage.png" alt="Page Apprentissage"></td>
    <td><img src="docs/images/affichage-en-jeu.png" alt="Affichage en jeu"></td>
  </tr>
  <tr>
    <td>Ce que le bot préfère désormais aux réglages d'origine, et à quel point il en est sûr.</td>
    <td>Le panneau affiché pendant les combats. Il se place où vous voulez et peut n'afficher que l'essentiel.</td>
  </tr>
</table>

Le menu est en français ou en anglais, selon la langue de Minecraft. Ces images sont dessinées par les tests, avec des résultats d'exemple.

## Vos fichiers

Tout est dans `.minecraft/config/Kira`. La page « Diagnostic » a un bouton qui ouvre ce dossier.

| Fichier | Contenu |
|---|---|
| `kira.toml` | Les réglages |
| `stats.json` | Les totaux par mode |
| `history.csv` | Une ligne par partie, à ouvrir avec Excel ou LibreOffice |
| `Tuner/` | Ce que le bot a appris : un fichier par mode, et `bow_aim.json` pour la visée à l'arc |

Un fichier devenu illisible n'est jamais effacé : il est mis de côté sous un nom qui contient `_corrupt_`, et le mod repart sur un fichier neuf.

Avec l'option « Suivi externe », l'état du bot est aussi écrit dans `.minecraft/kira/kira_status.json`, pour un script ou un autre écran.

## En cas de problème

Ouvrez la page « Diagnostic » : elle signale les touches manquantes, les raccourcis en double et les erreurs. Le bouton « Copier le rapport » rassemble de quoi [décrire un problème](https://github.com/Dayti-0/Kira-Dueller-Hypixel-Bot/issues). Votre nom d'utilisateur Windows en est retiré.

## Développement

Il faut un JDK 17 pour lancer Gradle. Le mod, lui, est compilé et testé avec Java 8, la version du jeu : Gradle le trouve sur l'ordinateur, ou le télécharge.

```bash
./gradlew test    # les tests seuls ; les images du menu arrivent dans build/previews
./gradlew build   # les tests, puis le mod dans build/libs
```

Chaque changement, sur `main` ou dans une pull request, est compilé et testé en ligne, puis essayé dans un vrai Minecraft 1.8.9 : un second mod y joue le rôle d'Hypixel et de l'adversaire, et vérifie ce que fait le bot. Le `.jar` et les captures d'écran sont joints à chaque exécution, dans l'onglet [Actions](https://github.com/Dayti-0/Kira-Dueller-Hypixel-Bot/actions).

[docs/architecture.md](docs/architecture.md) explique comment le code est organisé, et comment ajouter un mode ou un réglage.

## Crédits

Kira est développé par [Nix](https://github.com/Dayti-0), à partir de Duck Dueller, créé par [HumanDuck23](https://github.com/HumanDuck23).

Le menu utilise la police [Inter](https://rsms.me/inter/) (licence OFL) et les icônes [Phosphor](https://phosphoricons.com/) (licence MIT). Leurs licences sont dans le `.jar`, avec les polices.
