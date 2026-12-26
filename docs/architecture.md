# Comment Kira est construit

Cette page s'adresse à qui veut modifier le code. Elle explique où se trouve chaque chose, et les règles à respecter pour ne rien casser.

- [Vue d'ensemble](#vue-densemble)
- [Le déroulement d'une partie](#le-déroulement-dune-partie)
- [Une seule règle sur les threads](#une-seule-règle-sur-les-threads)
- [Écrire une stratégie](#écrire-une-stratégie)
- [L'apprentissage](#lapprentissage)
- [La cadence des clics](#la-cadence-des-clics)
- [L'interface](#linterface)
- [Ajouter un réglage](#ajouter-un-réglage)
- [Les fichiers](#les-fichiers)
- [Les tests](#les-tests)
- [La compilation](#la-compilation)

## Vue d'ensemble

```mermaid
flowchart LR
    game["Minecraft et Forge"] -->|évènements, chat, paquets| bot[Bot]
    bot --> flow["MatchFlow<br>où en est la partie"]
    bot --> strategy["Strategy<br>le combat en cours"]
    bot --> queue["QueueController, ModeRotation,<br>AutoStop, Reconnector<br>entre deux parties"]
    tuner["Tuner<br>réglages appris"] --> strategy
    strategy --> player["bot.player<br>regard, clics, touches"]
    player -->|touches enfoncées| game
```

`Bot` est le seul à écouter le jeu pour le bot. Il ne contient aucune façon de se battre : il suit la partie, et confie chaque combat à une stratégie créée pour lui.

| Paquet | Rôle |
|---|---|
| `bot` | `Bot`, le suivi de la partie et ce qu'il faut pour écrire une stratégie |
| `bot.bots` | Les huit stratégies, et les réglages de chacune |
| `bot.features` | Les gestes communs à plusieurs modes : canne, arc, potions, pas de côté, parade, esquive des flèches |
| `bot.player` | Ce qui agit sur le joueur : regard, clics, touches, inventaire |
| `bot.control` | Ce qui se passe entre deux combats, et les options qui s'ajoutent à toutes les stratégies |
| `bot.chat` | La lecture des messages d'Hypixel |
| `bot.tuning` | L'apprentissage |
| `core` | Réglages, raccourcis, journal, diagnostic, caméra et épée de la 1.7 |
| `gui` | Le menu et l'affichage en jeu |
| `stats` | Résultats et historique |
| `utils` | Horloge, tâches différées, écriture des fichiers, textes |

## Le déroulement d'une partie

1. `ChatParser` traduit chaque ligne du chat en `ChatEvent`. Il reconnaît d'abord les messages des joueurs : un adversaire qui écrit « WINNER! » ne trompe pas le bot.
2. `MatchFlow` en déduit où en est la partie : lobby, salle d'attente ou combat.
3. Au début du combat, `Bot` crée un `Match`, qui retient ce qu'on sait du duel, puis la stratégie du mode avec les réglages choisis par l'apprentissage.
4. À chaque tick, la stratégie décide, et `bot.player` tient les touches. Elle est appelée deux fois par tick, au début et à la fin.
5. À la fin, tout ce qui était prévu est abandonné, le résultat est enregistré et l'apprentissage en tient compte. `QueueController` cherche la partie suivante.

La stratégie et le `Match` sont neufs à chaque partie. Aucun compteur, aucun verrou ne peut donc déborder d'un combat sur le suivant.

## Une seule règle sur les threads

**Tout ce qui touche au jeu se passe sur le thread du jeu.** Pour faire quelque chose plus tard, on ne crée pas de thread : on ajoute une tâche à l'une des trois files de `Tasks`, que le jeu vide lui-même à chaque image.

| File | Abandonnée |
|---|---|
| `Tasks.match` | à la fin du combat, au changement de monde, à l'arrêt du bot |
| `Tasks.session` | à l'arrêt du bot |
| `Tasks.client` | jamais |

Un paquet du serveur arrive sur un autre thread : il revient sur celui du jeu avec `Tasks.client.post`. Les fichiers sont lus et écrits par `Background`, un seul thread qui traite les demandes dans l'ordre : le jeu n'attend jamais le disque.

## Écrire une stratégie

Une stratégie hérite de `Strategy`. `onTick` est la seule méthode obligatoire.

```kotlin
class MonMode(match: Match, values: ParamValues) : Strategy(match) {

    private val jumpDistance = values["jumpDistance"].toFloat()
    private val pearl = Script()

    override fun onStart() {
        Aim.start()
        Mouse.startClicking()
        Movement.startForward()
    }

    override fun onHitLanded() = Movement.wTap(100)

    override fun onTick(player: EntityPlayer, opponent: EntityPlayer, distance: Float) {
        if (distance > jumpDistance) Movement.startJumping() else Movement.stopJumping()
        if (distance > 20 && !pearl.isRunning) pearl.run {
            Inventory.select("pearl")
            pause(80..120)
            Mouse.rightClick(100)
            waitUntil(1000) { !Mouse.isRightDown }
            Inventory.select("sword")
        }
    }
}
```

Un geste en plusieurs temps s'écrit de haut en bas dans un `Script`, sans variable d'état. `pause` et `waitUntil` attendent sans bloquer le jeu.

Pour ajouter un mode :

1. une entrée dans `BotMode`, **à la fin** : c'est la position du mode qui est enregistrée dans `kira.toml` ;
2. la stratégie et ses réglages dans `bot.bots`, déclarés dans `Playbook.kt` ;
3. une icône dans `ModeIcon.kt` ;
4. le nom de chaque réglage appris (`kira.param.<nom>`) dans les deux fichiers de langue.

## L'apprentissage

Chaque mode déclare ses réglages, un par ligne : nom, minimum, maximum, pas et valeur d'origine.

```kotlin
param("fightDistance", 14, 34, 1, 24)
```

`ParamLearner` met en concurrence la valeur d'origine et quelques autres réparties entre les bornes. Avant chaque partie, chacune tire une note plausible d'après ses résultats passés, et la meilleure est jouée (échantillonnage de Thompson). Une valeur jamais essayée part de la moyenne du mode, moins une pénalité si elle est loin de l'origine : on ne s'éloigne des réglages faits à la main que si les résultats le justifient.

La note d'une partie va de 0 à 1 : le résultat compte pour 70 %, la part des coups donnés pour 30 %. Une seule partie ne dit presque rien, il en faut plusieurs centaines pour confirmer un réglage. La page « Apprentissage » affiche cette certitude.

La visée à l'arc s'apprend autrement, car chaque flèche en dit long. `ArrowWatch` refait le vol de chaque flèche du bot et note où elle est passée par rapport à l'adversaire. `BowCalibration` en déduit de combien il aurait fallu viser plus haut et plus en avant, et fait la moyenne des flèches tirées à peu près d'aussi loin. Cette correction s'ajoute au calcul de `Projectile`, dans tous les modes.

## La cadence des clics

`ClickCadence` décide une fois par tick s'il faut cliquer. Il ne dépend pas de Minecraft : on lui donne l'heure, et si une attaque est possible.

- **L'élan**, de 0 à 1, monte pendant l'attaque et redescend le reste du temps. `CadenceCurve` en déduit la cadence : `départ + (cible − départ) × (1 − (1 − élan)^1,5)`.
- **Les clics** partent quand l'intégrale de la cadence atteint 1. La moyenne est donc juste, alors que le jeu n'agit que tous les 50 ms. Le retard n'est jamais rattrapé : au plus un clic par tick.

`Mouse` s'en sert si le réglage « Accélération progressive » est activé et si `Simulation.isActive`, c'est-à-dire dès que le joueur est connecté à un monde, en solo comme sur n'importe quel serveur. Sinon, il garde la cadence sans accélération.

## L'interface

Le menu ne dépend ni de Minecraft ni d'OpenGL jusqu'au tout dernier moment, ce qui permet de le tester et d'en faire des images sans lancer le jeu.

1. Une page (`gui.menu`) décrit ce qu'elle montre, à chaque image, avec les éléments de `gui.ui`. Il n'y a pas d'objet « bouton » à créer ni à tenir à jour : `if (ui.button(…)) action()`.
2. `Canvas` transforme cette description en rectangles et les range dans une `DrawList`.
3. Les lettres, les icônes et les coins arrondis sont dessinés une seule fois, à la bonne taille, dans l'`Atlas`.
4. `GlRenderer` envoie le tout à la carte graphique. Dans les tests, `SoftwareRenderer` fait la même chose dans une image.

Les couleurs et les tailles sont toutes dans `Theme`. Le rouge est réservé à ce qui est actif ou à l'action principale.

Les polices sont préparées par `tools/fonts/build_fonts.py`, qui les réduit aux caractères utiles. Pour ajouter une icône : une ligne dans ce script, une dans `Icon.kt`, puis relancer le script.

## Ajouter un réglage

1. Une propriété dans `Settings`, et sa valeur d'origine dans `DefaultSettings`.
2. Sa place dans `kira.toml` : une ligne dans `Config`. Une clé existante ne change jamais de nom, le joueur y perdrait sa valeur.
3. Une ligne dans `SettingsCatalog`, qui dit où et comment il se règle. Un réglage sans effet pour l'instant peut être caché.
4. Son nom et son explication (`kira.setting.<nom>` et `.info`) dans les deux fichiers de langue.

Les tests vérifient qu'aucune de ces étapes n'est oubliée.

## Les fichiers

`SafeFiles` écrit toujours à côté, puis remplace : si le jeu se ferme au mauvais moment, l'ancienne version reste intacte. Un fichier illisible est mis de côté, jamais écrasé.

`TomlFile` garde tel quel ce qu'il ne connaît pas : les commentaires, et les réglages d'une autre version. Revenir à la version 1 reste donc possible.

## Les tests

| | Ce qui est vérifié | Où |
|---|---|---|
| **Tests automatiques** | Tout ce qui ne dépend pas du jeu : chat, file d'attente, apprentissage, trajectoires, fichiers, menu, textes | `src/test`, avec `./gradlew test` |
| **Images du menu** | Chaque page est dessinée dans `build/previews` | `PreviewTest` |
| **Essai en jeu** | Le mod dans un vrai Minecraft 1.8.9 avec Forge | `src/gameTest`, à chaque changement sur `main` ou dans une pull request |

L'essai en jeu installe un second mod, `kira-essai`, jamais livré. `FakeHypixel` répond aux mêmes commandes qu'Hypixel sur le serveur intégré du jeu, avec les mêmes phrases dans le chat. `Rival` est l'adversaire. `RemoteServer` est un serveur distant qui coupe la connexion, annonce un redémarrage ou bannit le joueur, pour vérifier que le bot revient, ou qu'il s'arrête. `Scenario` se sert de Kira comme un joueur, avec un vrai clavier et une vraie souris, joue un duel dans chaque mode, et compare le menu affiché par la carte graphique à celui attendu. Une `Scene` provoque une situation précise, comme une marche à franchir, des flèches à esquiver ou du feu au sol. En ligne, l'essai est découpé en onze parties qui tournent en même temps, chacune dans son propre Minecraft.

Il ne remplace pas une partie sur Hypixel : l'adversaire est simple, il n'y a pas de latence, et rien n'y imite l'anti-triche.

L'épée de la 1.7 est comparée à la vraie : `epee-1.7.10.txt` contient la place exacte où un Minecraft 1.7.10 la dessine à chaque moment d'un coup, relevée par `tools/epee-1.7`.

## La compilation

- Gradle tourne avec un JDK 17, mais compile et teste le mod avec Java 8, comme le jeu. Avec une version plus récente, le code peut appeler des fonctions que le jeu n'a pas : tout compile, puis Minecraft se ferme dès le premier appel.
- La version du mod n'est écrite que dans `build.gradle.kts`.
- Le `.jar` contient tout ce qu'il lui faut. La bibliothèque standard de Kotlin y est renommée, pour ne pas se mélanger à celle d'un autre mod. Mixin garde son nom : Forge doit le trouver.
- `MixinModList` retire Kira de la liste des mods envoyée au serveur. Les autres mixins ne servent qu'à dessiner l'épée de la 1.7 (`OldSword`) : si un autre mod a déjà changé ce code, ils s'effacent au lieu d'empêcher le jeu de démarrer.
