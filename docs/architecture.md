# Comment Kira est construit

Cette page s'adresse à qui veut modifier le code. Elle explique où se trouve chaque chose, et les règles à respecter pour ne rien casser.

- [Vue d'ensemble](#vue-densemble)
- [Le déroulement d'une partie](#le-déroulement-dune-partie)
- [Une seule règle sur les threads](#une-seule-règle-sur-les-threads)
- [Écrire une stratégie](#écrire-une-stratégie)
- [L'apprentissage](#lapprentissage)
- [Le choix du mode suivant](#le-choix-du-mode-suivant)
- [Les kits du Blitz](#les-kits-du-blitz)
- [Le Bow Spleef](#le-bow-spleef)
- [La salle d'attente](#la-salle-dattente)
- [La cadence des clics](#la-cadence-des-clics)
- [Bloquer à l'épée](#bloquer-à-lépée)
- [L'interface](#linterface)
- [La caméra cinématique](#la-caméra-cinématique)
- [Les mouvements de tête](#les-mouvements-de-tête)
- [Ajouter un réglage](#ajouter-un-réglage)
- [Les fichiers](#les-fichiers)
- [Les duels enregistrés](#les-duels-enregistrés)
- [Les tests](#les-tests)
- [La compilation](#la-compilation)

## Vue d'ensemble

```mermaid
flowchart LR
    game["Minecraft et Forge"] -->|évènements, chat, paquets| bot[Bot]
    bot --> flow["MatchFlow<br>où en est la partie"]
    bot --> strategy["Strategy<br>le combat en cours"]
    bot --> queue["QueueController, ModeRotation,<br>AutoStop, LobbyReturn, Reconnector<br>entre deux parties"]
    tuner["Tuner<br>réglages appris"] --> strategy
    strategy --> player["bot.player<br>regard, clics, touches"]
    player -->|touches enfoncées| game
```

`Bot` est le seul à écouter le jeu pour le bot. Il ne contient aucune façon de se battre : il suit la partie, et confie chaque combat à une stratégie créée pour lui.

| Paquet | Rôle |
|---|---|
| `bot` | `Bot`, le suivi de la partie et ce qu'il faut pour écrire une stratégie |
| `bot.bots` | Les onze stratégies, et les réglages de chacune |
| `bot.features` | Les gestes communs à plusieurs modes : canne, arc, potions, pas de côté, parade, esquive des flèches, poursuite, défense à la canne |
| `bot.player` | Ce qui agit sur le joueur : regard, clics, touches, inventaire |
| `bot.control` | Ce qui se passe entre deux combats, comme le choix du mode suivant ou le retour au lobby, et les options qui s'ajoutent à toutes les stratégies |
| `bot.chat` | La lecture des messages du serveur |
| `bot.tuning` | L'apprentissage |
| `core` | Réglages, raccourcis, journal, diagnostic, caméra cinématique, regard fluide et épée de la 1.7 |
| `gui` | Le menu et l'affichage en jeu |
| `stats` | Résultats et historique |
| `monitor` | L'état du bot et ses duels, écrits dans des fichiers |
| `utils` | Horloge, tâches différées, écriture des fichiers, textes |

## Le déroulement d'une partie

1. `ChatParser` traduit chaque ligne du chat en `ChatEvent`. Il reconnaît d'abord les messages des joueurs : un adversaire qui écrit « WINNER! » ne trompe pas le bot.
2. `MatchFlow` en déduit où en est la partie : lobby, salle d'attente ou combat.
3. Au début du combat, `Bot` crée un `Match`, qui retient ce qu'on sait du duel, puis la stratégie du mode avec les réglages choisis par l'apprentissage.
4. À chaque tick, la stratégie décide, et `bot.player` tient les touches. Elle est appelée deux fois par tick, au début et à la fin. `Inventory` retient l'objet que le bot a choisi et le reprend à la fin du tick si une touche, la molette, le serveur ou un autre mod en a mis un autre en main : pour changer d'objet, toujours passer par lui.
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

    override fun onHitLanded() = zTap()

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
param("fightDistance", 22, 40, 1, 32)
```

`ParamLearner` met en concurrence la valeur d'origine et quelques autres réparties entre les bornes. Avant chaque partie, chacune tire une note plausible d'après ses résultats passés, et la meilleure est jouée (échantillonnage de Thompson). Une valeur jamais essayée part de la moyenne du mode, moins une pénalité si elle est loin de l'origine : on ne s'éloigne des réglages faits à la main que si les résultats le justifient.

La note d'une partie va de 0 à 1 : le résultat compte pour 70 %, la part des coups donnés pour 30 %. Une seule partie ne dit presque rien, il en faut plusieurs centaines pour confirmer un réglage. La page « Apprentissage » affiche cette certitude.

La visée à l'arc s'apprend autrement, car chaque flèche en dit long. `ArrowWatch` refait le vol de chaque flèche du bot et note où elle est passée par rapport à l'adversaire. `BowCalibration` en déduit de combien il aurait fallu viser plus haut et plus en avant, et fait la moyenne des flèches tirées à peu près d'aussi loin. Cette correction s'ajoute au calcul de `Projectile`, dans tous les modes.

## Le choix du mode suivant

Quand le joueur a choisi plusieurs modes, `ModeRotation` décide duquel jouer, entre deux parties. « À tour de rôle » les prend dans l'ordre. « Intelligent » cherche à gagner le plus souvent possible :

1. Après une victoire, il garde le mode.
2. Après une défaite, il prend celui qui a la meilleure note dans `WinChances`.
3. Un mode laissé de côté trop longtemps (dix parties par autre mode choisi) passe devant, le temps d'une partie. S'il la gagne, il est gardé.
4. Une file d'attente sans adversaire est évitée pendant dix minutes, puis vingt, puis quarante.

La note d'un mode est une part de victoires. Elle part de ses vingt dernières parties des sessions passées, qui ne pèsent pas plus que trois parties, et s'ajuste avec celles de la session. À chaque partie jouée, dans n'importe quel mode, les précédentes comptent 5 % de moins : un mode qui a mal commencé retrouve donc sa chance, et un mode qui cesse de réussir est vite quitté. Un petit bonus sur la note de départ fait passer devant, à résultats égaux, le mode le moins essayé.

Ces nombres viennent de sessions simulées, avec deux à huit modes dont les chances de gagner changent en cours de route. Autour de ces valeurs, le résultat ne change presque pas.

## Les kits du Blitz

`BlitzKit` connaît les 42 kits, relevés dans le menu du serveur : leur nom anglais, celui de la version française, et les objets et l'armure qui les distinguent. Trois choses en dépendent :

1. **Choisir.** Dans la salle d'attente, si le joueur a coché des kits, `KitChoice` les classe : même règle que pour les modes, avec la même note `WinChances`, calculée cette fois par kit. Sans kit coché, le bot ne touche à rien. Si `randomBlitzKit` est activé, l'ordre est tiré au hasard parmi `randomKits` et `KitChoice` ne sert pas. Les kits cochés (`blitzKits`) et les kits exclus du hasard (`excludedBlitzKits`) sont enregistrés à part : passer de l'un à l'autre ne perd rien.
2. **Prendre.** `KitPicker` cherche dans la barre un objet dont le nom contient « kit », clique avec, puis clique sur le kit dans le coffre qui s'ouvre, en tournant les pages au besoin. Tout se cherche par le nom, car la place des kits peut changer. Si le menu dit que le kit est déjà choisi, il le referme sans cliquer. Ce qui manque est écrit dans le journal, avec ce que le bot a vu. Un kit demandé deux fois sans être obtenu n'est plus demandé.
3. **Reconnaître.** Au début du combat, `BlitzKit.recognize` compare les objets du joueur à ceux de chaque kit. Le plus ressemblant est retenu s'il sort du lot, même s'il manque un objet. La partie est ensuite enregistrée avec son kit.

Chaque kit a sa stratégie, écrite dans `BlitzPlan` et notée dans le journal au début du combat : la distance où il se renforce, s'il vide d'abord son carquois, s'il peut se battre à côté de sa TNT. `KitItems` dit à quoi sert chaque objet des 42 kits, même ceux qui ne servent à rien ; un test vérifie qu'aucun n'est oublié, et un objet inconnu est signalé dans le journal. Les distances viennent du simulateur, qui connaît les objets de 25 kits.

Dans le combat, `Blitz` reconnaît chaque objet à ce qu'il fait. L'arme est la plus forte de la barre (`Weapon`), et chaque potion est reconnue à ses effets. Celles qui soignent se jettent dès qu'elles ne débordent plus, quatre points pour un soin I et huit pour un soin II, et que l'adversaire est à plus de 4,3 blocs, jamais au contact. Celles qui renforcent se jettent entre 11 et 26 blocs : plus près, il faudrait tourner le dos à l'adversaire pour les jeter. La vitesse II attend un adversaire qui ne vient pas, car en plein échange elle fait perdre ses distances au bot. Celles qui affaiblissent partent entre 6 et 18 blocs : `FlaskThrow` essaie chaque hauteur de regard, compte le délai du serveur et la course de l'adversaire, et ne garde qu'un lancer qui tombe sur lui sans toucher le bot. Rien ne part derrière des planches, en l'air ou pendant un recul, ni tant que les volutes de l'adversaire montrent encore le même effet. Les potions du Laitier portent un effet de soin mais contiennent du lait : elles ne servent qu'à enlever un effet, un poison ou une cécité pour le bot, la force ou la résistance pour l'adversaire. Le briquet et les boules de feu attendent un adversaire arrêté : il faut une demi-seconde dans les flammes pour prendre feu. La TNT du Dompteur de creepers se pose devant lui à l'approche, car son plastron le protège ; les autres kits la posent au pied d'un adversaire arrêté, puis fuient. Si le serveur ne l'allume pas, le bot n'insiste pas.

L'arc sert tant que les flèches ne se comptent pas : dès 14 blocs, et dès 9 sur un adversaire arrêté, qui pose ses planches ou mange. Une potion à boire qui renforce se boit à plus de 14 blocs, le temps de la finir. Une potion qui mêle le bon et le mauvais, comme la force et la lenteur du Démoniste, ne se jette jamais sur l'adversaire. Les œufs se posent tous dès le départ, et seulement ceux dont le monstre se bat ; un kit à arc tire d'abord. Les boules de neige et les œufs de poule repoussent l'adversaire qui approche.

Le bot s'adapte aussi au kit d'en face. `PotionSwirls` lit ses potions à la couleur des volutes qui tournent autour de lui, et `KitPicker.armorOf` son armure. `Evasion` fait courir le bot tant que cela rapporte : quand l'adversaire est plein de force, empoisonné par le bot, ou suivi de creepers ou de slimes (`Beasts`), plus lents que le bot. `Flight` choisit par où. Contre les loups, les araignées, les blazes et les squelettes, courir faisait perdre plus de duels en simulation : le bot va droit sur leur maître. Un adversaire invisible qui porte encore son armure reste une cible.

Le Dompteur d'ânes se sert de sa bête : `Mount` la fait sortir de son œuf dès le départ, lui met sa selle dans la fenêtre qui s'ouvre, monte, et va dessus à la rencontre de l'adversaire. Il en descend à 13 blocs, ou dès que l'adversaire sort un arc. Se battre en selle ne gagne que 2 à 10 % des duels simulés, contre 24 à 56 % à pied : aucun coup ne repousse le cavalier, mais il ne peut plus reculer, et c'est le serveur qui fait avancer la bête, avec tout le retard de la connexion. L'approche seule ne change pas le nombre de victoires contre un adversaire à l'épée : elle est là pour le style, et `rideDonkey` la coupe. Une bête sauvage est laissée sur place, car l'apprivoiser prend plus de temps que l'adversaire n'en met à arriver. Le journal dit dans quel état le serveur donne la bête, et le duel enregistré le note par `en-selle` ou `sans-monture`.

L'ordre des kits et les trois conseillés viennent de simulations : chacun des 42 kits, joué par Kira, contre chacun des 42. Les objets de chaque kit sont ceux du serveur. Un vrai joueur peut faire mieux ou moins bien que l'adversaire simulé, et le classement propre à chaque utilisateur se fait ensuite dans ses vrais duels.

Les potions de soin se jettent ici plus vite qu'en NoDebuff (`isHasty`) : le bot en a trois ou quatre petites, et leur part perdue coûte moins cher que le temps passé dos tourné.

## Le Bow Spleef

Le sol est en TNT, et chaque flèche enflammée en enlève. Le premier tombé dans le vide a perdu. Cinq classes de `bot.features` font les calculs, sans dépendre de Minecraft :

- `SpleefFloor` est le sol d'un tick. Il sait aussi quels blocs une flèche en vol va enlever, et quand. Le sol sous un mur n'y compte pas comme de la place.
- `SpleefWalk` essaie chaque façon de marcher, de sauter ou de se diriger en l'air, et garde celle qui laisse le plus de sol autour du joueur. Les murs l'y arrêtent comme dans le jeu : sans eux, le bot croyait traverser, et restait à pousser au fond d'un coin. Elle est calculée deux fois, avec et sans l'arc bandé, car il empêche presque de se diriger : le bot ne tire que s'il n'y perd pas trop.
- `SpleefShot` prévoit où l'adversaire posera les pieds, et vise le coin de quatre blocs le plus proche de cet endroit. La flèche part quand le regard connu du serveur l'y enverrait.
- `SpleefLeap` prévoit où mène un double saut, et choisit vers où regarder.
- `ServerDelay` mesure le retard du serveur, entre une flèche lâchée et la disparition de son bloc.

`DoubleJump` rattrape une chute que plus rien n'arrête. Il attend d'être au niveau du sol, car plus haut un double saut ne ferait que la retarder, et lève d'abord les yeux, car le serveur lance le joueur là où il regarde. `SpleefLeap` choisit le cap qui retombe là où il reste du sol, et compte le temps de s'y tourner et de relever les yeux, souvent baissés vers l'adversaire : le geste commence d'autant plus tôt, et le saut ne part pas avant. Le bot vise de préférence loin devant ; déjà sous le sol, il saute plus droit pour ne pas en cogner le bord, et lâche les touches en attendant. Deux façons de le demander : appuyer deux fois sur « sauter », si le serveur le permet, ou cliquer avec la plume. La première qui marche est gardée. Le triple tir est un clic gauche avec l'arc, la répulsion une pression sur « s'accroupir » : la provocation est donc coupée dans ce mode. Le serveur n'y permet aucun coup : le bot ne cherche pas le contact, et garde son triple tir tant que l'adversaire est à portée de bras, car ce clic gauche le frapperait.

## La salle d'attente

En attendant le combat, `Stroll` choisit au hasard des virages et des sauts, et `LobbyMovement` les transforme en touches. Le regard change de vitesse peu à peu : les virages s'enchaînent sans à-coup.

Avant de prendre un virage ou de sauter, `Stroll` l'essaie avec `Walk`, qui refait la marche d'un joueur tick par tick. Il ne le garde que si le joueur a ensuite la place de tourner en rond, loin du vide, des murs et de l'eau. Une issue existe donc toujours. S'il n'y a pas la place, il va le plus loin possible, s'arrête et se retourne.

Sur un grand terrain, il compare dix virages et prend celui qui laisse le plus de place devant et autour. Il part donc tout droit, puis reste loin des murs et des coins.

`LobbyWalk` donne deux façons de patienter : de larges virages en sautant sans arrêt sur un grand terrain, des virages serrés et quelques sauts sur la plateforme de Sumo.

## La cadence des clics

`ClickCadence` décide une fois par tick s'il faut cliquer. Il ne dépend pas de Minecraft : on lui donne l'heure, et si une attaque est possible.

- **L'élan**, de 0 à 1, monte pendant l'attaque et redescend le reste du temps. `CadenceCurve` en déduit la cadence : `départ + (cible − départ) × (1 − (1 − élan)^1,5)`.
- **Les clics** partent quand l'intégrale de la cadence atteint 1. La moyenne est donc juste, alors que le jeu n'agit que tous les 50 ms. Le retard n'est jamais rattrapé : au plus un clic par tick.
- **L'avance.** Quand l'adversaire est au bout de l'épée et n'est plus protégé, le clic part tout de suite, sans attendre la cadence, et recommence à chaque tick jusqu'à ce que le coup porte. `ClickReserve` compte ces clics : au plus trois d'avance, et la moyenne reste à la cadence réglée. Avec une cadence de départ de 1, c'est le plus gros gain trouvé en simulation : 79 % de victoires au lieu de 74 % contre les vrais adversaires rejoués en UHC, et 7 à 16 points de plus dans les autres modes, contre des adversaires inventés.

Avant de décider, `Mouse` redemande au jeu ce que le bot vise (`EntityRenderer.getMouseOver`), comme le jeu le fait lui-même avant de traiter les clics d'un joueur. Sinon, le bot se fierait à la dernière image affichée, donc à des places un peu anciennes : en simulation, cela lui coûtait 1,5 point de victoires en UHC à soixante images par seconde, et près de 3 à trente.

`Aim` prépare ce clic : il vise le point du corps le plus proche des yeux (`HitPoint`), car c'est là que l'épée porte le plus loin, et compte le pas que chacun fera d'ici au prochain tick, le bot compris. Sans ce pas, un coup possible sur cinq passait à côté ou trop loin ; avec lui, un sur sept.

`Mouse` se sert de `ClickCadence` si le réglage « Accélération progressive » est activé et si `Simulation.isActive`, c'est-à-dire dès que le joueur est connecté à un monde, en solo comme sur n'importe quel serveur. Sinon, il garde la cadence sans accélération.

## Z-tap et choix des coups

En 1.8, un coup donné en courant repousse presque deux fois plus loin, mais le serveur coupe alors la course de l'attaquant. Le jeu du joueur n'en sait rien : tant qu'il n'a pas lâché « avancer », les coups suivants ne repoussent plus.

- **`Strategy.zTap`** attend 100 ms après l'annonce du coup, lâche « avancer » 50 ms, puis réappuie. En Combo, un seul tick et sans attendre, car les coups s'enchaînent. En NoDebuff et en Bow, jamais : repousser l'adversaire l'aide plus que le bot. Le réglage `wTapChance` dit combien de fois sur cent il a lieu.
- **`HitSelect`** connaît la protection de l'adversaire et garde les clics utiles : ceux qui arrivent après elle ou un peu avant (elle dure parfois huit ticks au lieu de dix, et mieux vaut trop tôt que trop tard), ceux qui la traversent, et ceux qui font moins reculer le bot (en 1.8, frapper en courant réduit la vitesse à 60 %).
- **Un coup qui traverse la protection** (un critique après un coup normal, ou l'épée après la canne) blesse sans repousser et sans que le serveur l'annonce, mais il coupe la course. `HitSelect.onClick` le devine, et `Strategy.onSprintLost` relance aussitôt.

## Bloquer à l'épée

`HitBlock` lève l'épée après un coup donné, dans tous les modes qui en ont une. « Au hasard » et « Par coups » bloquent un court instant après un coup qui a touché. « Prédiction » lève l'épée un tick après le coup et décide à chaque tick s'il faut la baisser, avec trois classes :

- **`SwordGuard`** connaît le temps. Un joueur touché ne craint plus rien pendant 500 ms : avant, frapper ou parer ne sert à rien. L'épée monte un tick après le clic, sans attendre la réponse du serveur : l'adversaire rend souvent le coup avant de savoir qu'il est repoussé. Pas dans le même tick : lever l'épée arrête la course, et le coup y perd son élan. Dans de vrais duels, 10 % des coups le gardaient alors, contre 77 % quand l'épée ne montait pas dans le même tick. Elle se baisse au bout de 250 ms (600 ms si l'adversaire a rendu le coup, car il enchaîne), dès que le bot est touché, ou quand c'est de nouveau à lui de frapper. La baisser un tick plus tôt fait donner un peu plus de coups, mais ne fait pas gagner plus de duels : 73,4 et 73,5 % sur 17 280 duels simulés pour chacun. Après un coup reçu, elle peut remonter 100 ms avant la fin de la protection : dans les duels enregistrés sur un vrai serveur, l'adversaire qui enchaîne frappe à ce moment précis, et l'épée levée pile à l'heure arrivait un ou deux ticks trop tard. NoDebuff garde les temps courts : on s'y écarte sans cesse pour se soigner, et bloquer plus longtemps y fait perdre.
- **`GuardSight`** connaît l'espace. L'adversaire voit le bot avec quelques ticks de retard, et le bot aussi : elle calcule la distance que l'adversaire a sous les yeux. Un coup donné à un adversaire qui ne peut pas riposter n'est pas suivi d'un blocage.
- **`HitDelay`** mesure le temps que met un coup à revenir du serveur, car tout le reste en dépend.

L'attitude « Parer sans frapper » (`idleGuard`) utilise les mêmes classes, mais lève l'épée dès que l'adversaire peut toucher, même si le bot n'a pas frappé. Elle ne dépend pas du « Hit & Block » et elle est coupée au départ : elle fait gagner plus de duels simulés, mais le bot bloque alors deux fois plus souvent.

Un joueur qui bloque va cinq fois moins vite et ne frappe pas : l'épée ne reste levée que le nécessaire, et la baisser relance le sprint à la place d'un Z-tap. En Combo, les coups s'enchaînent sans protection et la prédiction ne bloque donc jamais, et la parade non plus. Une stratégie qui a besoin des mains le dit avec `areHandsFree`.

Les durées et les distances viennent de duels simulés, avec un aller-retour de 50 à 300 ms. Sans latence simulée, le blocage paraît meilleur qu'il n'est.

## La lave au sol

Quatre classes s'en occupent. `FireAvoidance` corrige les touches à chaque passage : il essaie chaque façon de marcher sur une demi-seconde et garde celle qui brûle le moins. En UHC, il garde aussi de la place avec la lave, là où marche le bot et là où un coup le pousserait. Il ne voit pas plus loin : devant une barrière de lave, il ne saurait que s'arrêter. Déjà dans la lave, une demi-seconde ne suffit pas non plus, car on y avance cinq fois moins vite : `LavaExit` cherche alors la marche qui en sort le plus tôt, sur plusieurs secondes, même si elle tourne le dos à l'adversaire.

`Detour` prend donc le relais quand la lave coupe le chemin vers l'adversaire. `LavaMap` cherche le trajet le moins cher sur les cases alentour, sans dépendre de Minecraft. Une case où la lave va s'étaler compte déjà comme de la lave : son niveau dit jusqu'où elle ira. Un saut au-dessus de la lave coûte plus cher qu'un petit détour, et une case qui longe la lave plus cher qu'une autre. Avant de sauter, `Detour` refait la course et le saut avec `Walk`, et ne s'élance que s'il retombe de l'autre côté sans la toucher.

La lave du bot, elle, sert à attaquer. `Buckets` la verse sous un adversaire qui mange, ou contre le mur où il est collé, et l'y laisse trois secondes au moins : l'adversaire y avance à peine, et le bot a déjà repris l'épée. Il ne la reprend qu'une fois l'adversaire loin ou repoussé. `Buckets.poured` retient tout ce qui est au sol, car il doit parfois s'éteindre avant d'avoir repris sa lave. Si le combat l'entraîne ailleurs, il ne revient pas la chercher : dans les duels simulés, il en reprend une sur cinq, et garde le deuxième seau du kit. La reprendre aussitôt contre un mur fait perdre le gain. Versée par un trou dans des planches ou pour un piège, elle est reprise tout de suite si besoin, car elle coulerait jusqu'au bot. Essayé contre les fantômes, sans rien gagner : verser sur un adversaire qui bande son arc, qui pare, qui vient d'être touché ou qui a l'épée ou la canne en main. Le geste laisse le bot une demi-seconde sans frapper, et l'eau de l'adversaire éteint vite le feu.

## La bordure du monde

Elle se resserre en fin de duel, et certains serveurs enlèvent un cœur par seconde à celui qui la touche. `SafeZone` est le rectangle où rester : la bordure telle qu'elle sera dans deux secondes, moins une marge. `WorldUtils.roomTowards` la compte comme un mur d'un bloc d'épaisseur, donc toutes les classes qui cherchent de la place la voient. `BorderGuard` passe après la stratégie et `FireAvoidance` : il refait la marche des six prochains ticks, et si elle sort de cette zone, garde les touches qui mènent le plus près de là où la stratégie voulait aller. La marge est de deux blocs et demi, car un coup fait reculer de trois. Elle tombe à un bloc quand l'adversaire est du côté de la bordure, pour pouvoir l'y coincer. Quand le joueur est près de la bordure ou dehors, le jeu rend des blocs de pierre invisibles à la place de tout ce qui est dehors : `WorldUtils.collisions` les écarte, sinon le bot poussé dehors se croirait muré de tous côtés et resterait sur place.

## Les blocs de l'adversaire

En UHC et en Blitz, `Detour` fait aussi le tour d'un mur ou d'un escalier, avec la même carte : tout ce qui oblige à sauter y compte comme un mur. L'eau s'y traverse, mais chaque bloc coûte quatre fois plus cher. `WaterHop` saute juste avant d'y entrer, dans tous les modes, puis garde la touche enfoncée pour flotter : à contre-courant, c'est presque deux fois plus rapide que d'y marcher. `OpponentSources` retient les sources que l'adversaire verse, et `Buckets.cover` y pose une planche quand il ne peut pas frapper : il ne les reprendra plus. Il suit ce chemin jusqu'à l'adversaire, même s'il le voit déjà dépasser du mur : foncer droit dessus le ferait buter contre le coin. Il va jusqu'à une place d'où rien ne cache l'adversaire : arrêté à deux blocs de lui, mais derrière le mur, il ne ferait que pousser dessus. Seulement si l'adversaire est enfermé, il va au pied de son mur. À moins de six blocs, il marche sans le quitter des yeux et lance sa canne dès qu'il le voit, car l'adversaire l'attend souvent à la sortie avec la sienne. Sous les hameçons, `Chase.sway` décale ce chemin d'un côté puis de l'autre, là où le terrain est libre : suivi tout droit, il laissait un adversaire campé derrière son eau repousser le bot sans fin. `LavaMap` y compte aussi l'eau bien plus cher, car chaque hameçon renvoie le bot dans le courant. `RodBowFighter.shootsCamper` tire sur ce campeur, qui bouge à peine, car un hameçon ne détend pas la corde. `WaterBridge` assèche ses sources une par une, de plus près que d'habitude et même sous les hameçons : entre plusieurs flaques, il n'y a pas de tour à faire. `Breach` ne casse un bloc que si aucun tour assez court n'existe, en UHC seulement des planches, car la hache ne cède presque rien du terrain, et s'arrête dès que l'adversaire peut frapper. `DigWatch` lui fait laisser un bloc qui ne cède pas dans le temps voulu pour l'objet en main, ou un bras qui ne bouge pas : le jeu ne casse alors rien. L'adversaire juste derrière un mur, il commence par le bloc du bas : par ce trou, `LegStrike` recule d'un pas et frappe ses jambes, alors que l'adversaire, serré dans son abri, ne peut pas baisser assez les yeux pour rendre les coups. Il verse aussi sa lave dans l'abri par ce trou. Contre un adversaire collé à un mur, `Buckets.wallBehind` la pose sur ce mur, à hauteur de ses yeux : un seau vise les blocs à travers les joueurs. De loin, `WaterBridge` traverse au sec l'eau versée en plein milieu, planche après planche, et pose la dernière sur la source : si elle est presque sur la ligne droite, `Detour` lui laisse cette eau au lieu d'en faire le tour. Tombé dans un trou du terrain trop profond pour un saut, `HoleClimb` empile des planches sous ses pieds jusqu'à pouvoir sauter dehors : seulement si tout ce qu'il peut rejoindre tient en vingt cases fermées par du vrai terrain, car un mur de planches se casse, et le mur de l'arène ne se franchit pas. Contre un adversaire perché sur ses planches, `Standoff` tient d'abord le bot à distance : il tire quand il voit son corps. Sans flèche, ou si les blocs le cachent trois secondes, le bot vient au pied de la tour et l'en fait tomber à la canne. `HookPath` suit d'avance le vol de l'hameçon pour trouver la place et l'angle d'où il passe au-dessus du bord, et `Aim.heldShot` impose cet angle au regard. Si rien ne peut l'atteindre, ou s'il vise à l'arc pendant que le bot est encore loin, il attend, et s'approche de temps en temps pour lui donner envie de descendre. En Blitz, c'est pareil, mais peu de kits ont une canne ou des flèches : `Standoff.flees` éloigne d'abord le bot, en courant en zigzag, d'un archer perché à moins de seize blocs. Il s'arrête à vingt-quatre blocs, ou dès qu'un mur l'empêche de gagner du terrain. `Cover` monte alors son mur dès la première flèche et y reste jusqu'à trois secondes après que l'arc est rangé, car sortir entre deux flèches ne mène à rien. Contre un archer simulé qui ne descend qu'à court de flèches, et dont deux flèches tuent, le bot passe de 0 à 68 % de victoires s'il commence au pied de la tour, et à 84 % de loin ; ressortir entre deux flèches, comme face à un archer au sol, n'en gagne que 35 %. Tenter de le rejoindre en montant sur ses propres planches est exclu : sa canne ou ses flèches en feraient tomber le bot. Derrière son propre mur (`Cover`), le bot pose la troisième planche en sautant, au début du tir suivant : par-dessus deux planches, une flèche tirée en plein saut touche encore la tête. `Corner` reconnaît l'adversaire arrêté dans un coin de deux murs, et `Buckets.trap` l'y enferme : la planche du côté le plus loin d'abord, sinon la lave le ferait sortir, puis la lave sur sa tête, l'autre planche, l'eau au-dessus, qui change la lave en obsidienne, et une planche à la place de cette eau, par où il sortirait à la nage. `Breach` ne touche plus à ses planches ensuite. `LowGround` décide si `StepJump` peut monter sur un bloc près de l'adversaire : d'ordinaire non, car l'avantage est à celui qui est dessous. Resté bloqué au pied, le bot finit par monter ; tant qu'un bloc à casser le sépare de l'adversaire, il attend bien plus longtemps, le temps d'ouvrir un passage à sa hauteur. Un bloc qui résiste est réessayé au bout d'une demi-seconde, puis de plus en plus tard : l'adversaire a pu le reposer.

## L'interface

Le menu ne dépend ni de Minecraft ni d'OpenGL jusqu'au tout dernier moment, ce qui permet de le tester et d'en faire des images sans lancer le jeu.

1. Une page (`gui.menu`) décrit ce qu'elle montre, à chaque image, avec les éléments de `gui.ui`. Il n'y a pas d'objet « bouton » à créer ni à tenir à jour : `if (ui.button(…)) action()`.
2. `Canvas` transforme cette description en rectangles et les range dans une `DrawList`.
3. Les lettres, les icônes et les coins arrondis sont dessinés une seule fois, à la bonne taille, dans l'`Atlas`.
4. `GlRenderer` envoie le tout à la carte graphique. Dans les tests, `SoftwareRenderer` fait la même chose dans une image.

Les couleurs et les tailles sont toutes dans `Theme`. Le rouge est réservé à ce qui est actif ou à l'action principale.

Kira n'affiche rien dans le chat de lui-même : sa ligne couperait en deux le texte du serveur. `Chat.reply` et `Chat.warn` ne servent qu'à répondre au joueur, par exemple à une commande `/kira`. L'état du bot se lit dans l'affichage en jeu (`HudPanel`), et le détail de ce qu'il fait dans la page « Diagnostic » (`KiraLog`).

Les polices sont préparées par `tools/fonts/build_fonts.py`, qui les réduit aux caractères utiles. Pour ajouter une icône : une ligne dans ce script, une dans `Icon.kt`, puis relancer le script.

## La caméra cinématique

`CameraDirector` décide d'où filmer, image après image. Il ne connaît pas Minecraft : on lui dit où sont les deux joueurs, combien de temps a passé, et s'il y a un bloc à un endroit donné. Ses tests filment donc des combats entiers sans lancer le jeu.

`CameraController` applique sa réponse à l'image, tant que le bot joue. Il retire aussi le viseur, la barre d'objets et le nom de l'objet pris, l'expérience, l'armure, la faim et l'air. Le regard du joueur, lui, ne change pas : le bot vise de la même façon, et rien de plus ne part au serveur.

Les cœurs du jeu sont remplacés par ceux de Kira. `LifeHud` lit la vie du joueur, `LifeMotion` l'anime sans connaître Minecraft, et `LifeBar` la dessine. L'aperçu `build/previews/hearts.png` montre chaque état : coup reçu, absorption, danger, poison, Wither et régénération.

## Les mouvements de tête

`Aim` tourne la tête du bot deux fois par tick. Montré tel quel, son regard avancerait par saccades. Dans la vue normale, `LookSmoother` le remplace donc par celui de `SmoothLook`, plus doux, juste le temps de dessiner chaque image, puis remet le vrai. La visée, les coups et ce qui part au serveur n'en dépendent pas : le viseur affiché a seulement un léger retard.

Deux choses changent vraiment les mouvements du bot. `SlowTurn` ralentit son demi-tour quand l'adversaire se téléporte hors du champ de vision.

`SideShot` fait tirer en saut de côté dans les modes où l'adversaire a aussi une épée : bander l'arc ralentit cinq fois, sauf en l'air. Face à un archer, dès 10 blocs. Face à un adversaire qui accourt sans arc, le saut ne ferait que retarder la flèche : dès 20 blocs seulement, sauf en UHC, où il ne coûte rien.

`ArrowDefence` protège des flèches de l'adversaire dans ces mêmes modes. À moins de 14 blocs, le bot avance en zigzag tant que l'arc se bande, et change de côté au hasard toutes les 0,4 à 0,8 seconde. La flèche arrive deux ou trois ticks après son départ : il n'aurait pas le temps de réagir, et la parade viendrait trop tard. Il fonçait auparavant tout droit quand il pensait arriver avant le tir, puis bloquait en sautant. Mais un archer recule en tirant, et le rattraper prenait trop longtemps : dans un vrai duel d'OP, 14 flèches sur 19 l'ont touché, la plupart ainsi. Contre un adversaire simulé qui joue comme celui-là, le zigzag fait passer de 72 à 36 % les flèches qui touchent entre 4,5 et 10 blocs, et gagne environ un point et demi de victoires, sur 4 200 duels par version. En UHC et en Classic, il ne change pas les victoires. La parade s'arrête dès que la flèche est passée : tenue jusqu'à la suivante, elle clouait le bot sur place jusqu'à 1,5 seconde, et dans un vrai duel d'UHC les quatre dernières flèches l'ont touché ainsi. Essayé sans rien gagner : parer dès 0,8 seconde à moins de sept blocs, sauter de côté en parant, zigzaguer jusqu'à 3,5 blocs, lancer la canne en zigzaguant.

`RodCaster` rend l'épée dès que l'adversaire est à portée, même si l'hameçon vole encore, et `Mouse` ne clique jamais la canne en main : ce coup ne blesse pas, et protège l'adversaire du suivant.

`FullTurn` fait faire un tour complet au bot pendant qu'il bande son arc. `BowShooter` le demande de temps en temps. `Aim` ne le commence que si l'adversaire est à plus de 25 blocs, et y renonce s'il arrive à moins de 15 blocs ou si un cap est imposé, par exemple pour esquiver une flèche. Le tour finit bien avant la pleine charge : il reste environ une demi-seconde pour viser.

`Flair` réunit les autres gestes faits pour le style : le salut, les coups dans le vide à main nue, le tour complet en sautant. Il ne les commence que si le bot a les mains libres et si l'adversaire est loin. Pendant ce tour, `Movement.keepCourse` change de touches à mesure que le regard tourne : le bot continue de courir tout droit. Les tours d'après victoire sont dans `Celebration`. `Whim` tire au sort si le bot en a envie : aucun de ces gestes n'a lieu à chaque occasion.

À main nue, il reste de deux à cinq secondes : il attend un peu, tape, souffle, recommence. L'arme revient dans le tick où le combat en a besoin : adversaire à 11 blocs, arc ou flèche en face, canne, arc ou repas à sortir. Il ne commence que s'il a environ deux secondes devant lui, d'après la vitesse à laquelle les deux joueurs se rapprochent. `Inventory.putAway` dit que l'arme est rangée exprès : les stratégies qui la reprennent à chaque tick demandent `Inventory.lacksSword`.

## Ajouter un réglage

1. Une propriété dans `Settings`, et sa valeur d'origine dans `DefaultSettings`.
2. Sa place dans `kira.toml` : une ligne dans `Config`. Une clé existante ne change jamais de nom, le joueur y perdrait sa valeur.
3. Une ligne dans `SettingsCatalog`, qui dit où et comment il se règle. Un réglage sans effet pour l'instant peut être caché.
4. Son nom et son explication (`kira.setting.<nom>` et `.info`) dans les deux fichiers de langue.

Les tests vérifient qu'aucune de ces étapes n'est oubliée.

## Les fichiers

`SafeFiles` écrit toujours à côté, puis remplace : si le jeu se ferme au mauvais moment, l'ancienne version reste intacte. Un fichier illisible est mis de côté, jamais écrasé.

`TomlFile` garde tel quel ce qu'il ne connaît pas : les commentaires, et les réglages d'une autre version. Revenir à la version 1 reste donc possible.

## Les duels enregistrés

`DuelRecorder` note chaque duel du bot, une ligne par tick, dans `config/Kira/duels`. Il regarde sans rien changer au combat, et une erreur chez lui n'arrête que l'enregistrement. `DuelTape` écrit toutes les deux secondes, met le résultat dans le nom du fichier et efface les plus anciens, au-delà de 100 duels ou de 50 Mo.

Les coups et les places se lisent dans le jeu, mais pas les intentions : chaque stratégie donne donc le nom de ses gestes en cours dans `gestures()`. Un nouveau geste de `bot.features` doit y être ajouté, sinon la relecture ne saura pas dire pourquoi le bot regardait ailleurs.

`tools/duels/relire.py` relit ces fichiers : un résumé avec les moments suspects, puis le détail avec `--de` et `--a`.

## Les duels simulés

`tools/simulateur` fait jouer des duels entiers au vrai code du bot, sans Minecraft : cinq à quinze par seconde et par cœur. Il sert à comparer deux façons de jouer, car un vrai duel dépend trop du hasard. Des classes de remplacement imitent la partie du jeu que le bot utilise, avec l'épée, la canne, l'arc, les pommes et les têtes en or, et en UHC les planches, la hache, l'eau et la lave, qui coulent, brûlent et se reprennent.

```bash
tools/simulateur/construire.sh /tmp/sim                       # compile le bot et le simulateur, avec le Kotlin livré dans Gradle
tools/simulateur/lancer.sh /tmp/sim 96 fantomes 0             # un duel contre chacun des 96 vrais adversaires d'UHC
tools/simulateur/lancer.sh /tmp/sim 100 canne,fonceur,normal  # 100 duels contre chacun de ces adversaires inventés
```

### Les fantômes

Les adversaires inventés ne jouent pas comme de vrais joueurs : contre eux, le bot gagnait presque tout, et un réglage qui y rapportait dix points pouvait ne rien valoir en ligne. Les `fantomes` rejouent donc les 96 adversaires des duels d'UHC enregistrés par le bot.

- `tools/duels/fantomes.py` relit un duel du côté de l'adversaire : ce qu'il voyait à chaque tick, et ce qu'il faisait de ses touches, de sa souris et de ses objets. Les touches n'y sont pas notées : elles se déduisent de ses pas. `tools/duels/terrains.py` refait le terrain à partir des cases où les joueurs ont marché.
- `GhostRival` cherche à chaque instant, dans ces duels, le moment qui ressemble le plus à ce qu'il voit : distance, vitesses, coups récents, objets en main, vies. Il refait alors les gestes qui ont suivi, puis cherche de nouveau quand la suite ne se ressemble plus. Il préfère son propre duel, et prend dans ceux des autres ce qui lui manque.
- Un réflexe trop bref pour se retrouver ainsi est écrit à la main : manger une tête, éteindre son feu, verser sa lave sous les pieds du bot, contourner une lave par terre, viser à l'arc, relancer sa course avant un coup.
- Les gestes ne disent pas tout du niveau. Chaque fantôme inflige et encaisse donc autant de dégâts, par rapport aux autres, que dans son vrai duel.

Les fantômes se trouvent dans `fantomes-uhc.gz`, sans aucun nom de joueur. Pour en refaire avec d'autres duels : `python3 tools/duels/fantomes.py fantomes.gz duels/*UHC_*.csv`, puis `-Dghosts=fantomes.gz`. `-Dstyle=ghost=12` rejoue toujours le même.

Le bot a toujours repris sa lave aussitôt dans les duels enregistrés : rien n'y dit ce que feraient les adversaires d'une lave laissée par terre. Ils la contournent donc tous, sauf avec `-Dcareful=0`, et `-Dthieves=0.05` leur donne une chance sur vingt, à chaque tick, de la prendre s'ils ont un seau vide.

`tools/duels/comparer.py` met côte à côte les vrais duels et les simulés, pour savoir si l'on peut croire le simulateur :

| | 96 vrais duels | 192 duels simulés |
|---|---|---|
| Duels gagnés par le bot | 68 % | 71 % |
| Durée | 85 s | 84 s |
| Vie perdue par le bot, par minute | 45 | 47 |
| Vie perdue par l'adversaire, par minute | 54 | 53 |
| Lancers de canne de l'adversaire, par minute | 28 | 31 |
| Hameçons reçus par le bot, par minute | 14 | 14 |

Deux différences restent : les fantômes touchent un peu moins souvent à l'épée, mais plus fort, et ils reçoivent plus d'hameçons, car le bot lance sa canne plus souvent qu'au moment des duels enregistrés.

#### En Classic et en OP

Ces modes n'ont que douze et huit duels enregistrés. Leurs adversaires sont dans `fantomes-classic.gz` et `fantomes-op.gz`, faits avec le même `fantomes.py`. Un duel simulé sur deux se joue contre l'un d'eux, ou tous avec `-Dlocals=1` ; les autres, contre un adversaire d'UHC qui reçoit l'équipement et le terrain du mode. De près, chacun puise d'abord dans les gestes des joueurs du mode. Quatre réflexes viennent de ces duels et s'écrivent à la main :

- en Classic, quatre joueurs sur six attendent le bot l'arc bandé, entre deux échanges, et lâchent la flèche quand il arrive sur eux. Elle touche quatre fois sur cinq, et les flèches coûtent ainsi plus d'un quart de la vie que perd le bot ;
- hors de l'UHC, près d'un joueur sur deux s'écarte en voyant partir une flèche ;
- en OP, l'adversaire mange quatre ou cinq pommes en or, vers neuf points de vie, dès que le bot est un peu loin. Ses potions agissent toutes seules. Un adversaire sur deux pose aussi du feu devant le bot avec son briquet. Celui du bot n'atteint qu'un adversaire sur deux, parce que les gestes rejoués ne savent pas l'éviter ;
- en OP, deux adversaires sur huit enchaînent les flèches dès que le bot est à plus de cinq blocs, en reculant. Chacune est bandée à fond, une seconde ou un peu plus, et la suivante s'encoche aussitôt. `-Dspammers=1` leur donne à tous cette habitude, `-Dspammers=0` à aucun. En UHC, aucun ne le fait sans cette option, et ils tirent alors plus vite, toutes les 0,8 seconde environ.

Comparés aux vrais, et toujours par minute :

| | 12 vrais Classic | 120 simulés | 8 vrais OP | 90 simulés |
|---|---|---|---|---|
| Duels gagnés par le bot | 92 % | 87 % | 75 % | 71 % |
| Durée | 22 s | 27 s | 72 s | 63 s |
| Vie perdue par le bot | 29 | 26 | 40 | 47 |
| Vie perdue par l'adversaire | 54 | 46 | 55 | 60 |
| Coups d'épée reçus par le bot | 9 | 6 | 18 | 15 |
| Flèches reçues par le bot | 4,5 | 3,7 | 3,6 | 2,7 |
| Hameçons reçus par le bot | 7 | 9 | 14 | 11 |
| Brûlures reçues par le bot | 0 | 0 | 5 | 2 |
| Coups d'épée reçus par l'adversaire | 17 | 16 | 26 | 31 |
| Hameçons reçus par l'adversaire | 7 | 13 | 9 | 12 |

Le Classic est crédible. L'OP se joue ici avec `-Dstyle=strength=1.8`, qui donne à ces adversaires la force des vrais. Huit duels restent peu : n'y croire que les écarts nets, et les vérifier avec plusieurs valeurs de `strength`.

### Les options

- **Les adversaires inventés** sont dans `Styles` : `canne`, `normal`, `fuyard`, `fonceur`, `archer`, `mitrailleur`, qui enchaîne les flèches de près, `esquiveur`, qui refuse le contact, `planches`, qui se cache derrière les siennes, `campeur`, qui lance sa canne derrière son eau sans avancer (`-Dstyle=pools=4` verse quatre autres sources autour), `tour`, qui attend perché, et `guetteur`, qui tire du bord de sa tour et n'en descend qu'à court de flèches (en Blitz, avec `-Drivalkit=RANGER`, et `-Dbow=25` pour un arc très puissant). `-Dstart=4` fait commencer le bot à quatre blocs du milieu. `-Dhole=2` fait commencer le bot au fond d'un trou de deux blocs. `-Dstyle=strength=1.4` rend leurs coups plus forts, et `toughness=1.2` les rend plus résistants. Pour comparer, il faut des duels serrés : quand le bot gagne presque tout, aucune différence ne se voit.
- **Les réglages du bot** : `-Dset=recoilJump=false,headHealth=15` change des réglages du menu ou de l'apprentissage. Les autres gardent leur valeur d'origine.
- **Une constante du bot** : dans une copie de ses sources, remplacer par exemple `0.7` par `simulateur.Changes.knob("hauteur", 0.7)`, compiler avec `construire.sh /tmp/sim /tmp/copie`, puis jouer avec `-Dset=hauteur=0.9`.
- **Beaucoup de réglages à la fois** : `-Dplan=plan.txt` tire au hasard, à chaque duel, une valeur pour chaque ligne du plan, puis `tools/duels/juger.py` dit laquelle fait gagner. Dix mille duels jugent ainsi 76 réglages d'un coup, à deux ou trois points près. Les meilleurs se rejouent ensuite seuls : avec autant d'essais, quelques-uns brillent par chance.
- **Le mode** se choisit avec `-Dmode=CLASSIC_V2`, parmi UHC, OP, les deux Classic, Combo, Boxing, Sumo, NoDebuff et Blitz. Du Combo au Blitz, il n'y a ni potions ni perles : seul le combat à l'épée s'y compare. `-Drod=true` donne une canne au Blitz. `-Ddelay=50` change le délai de la connexion, et `-Drecord=<dossier>` enregistre les duels, pour les relire comme les vrais.
- **Les situations** : `-Dterrain=plat` ou `vrai` choisit le terrain : chaque fantôme joue d'habitude sur le sien, les autres sur un terrain plat. `-Dplanks=false` et `-Dbuckets=false` enlèvent les planches et les seaux, `-Darrows=0` les flèches. `-Dhalf=20` rétrécit le terrain plat à 40 blocs, `-Dminutes=3` arrête plus tôt un duel sans fin, et `-Dharm=0.001` empêche de mourir. Dans `-Dstyle`, `flee=1` fait fuir l'adversaire avant ses pommes, et `tower=9,reach=1` le perche à neuf blocs de haut sur une tour de trois blocs de large. Avec `-Dkit=DONKEYTAMER`, `-Ddonkey=ready`, `bare` ou `wild` donne un âne déjà sellé, sans selle ou sauvage, et `-Dpace=` fixe sa vitesse.

### Ce que les vrais duels ont appris au simulateur

Les dégâts, le recul, le délai et ces règles viennent des duels enregistrés :

- Un coup d'épée perd l'élan de la course si elle s'arrête dans le même tick. Sans cette règle, le simulateur ne voyait pas ce que coûte une épée levée en même temps que le coup.
- Un joueur touché reste protégé huit ou neuf ticks, pas dix.
- Le coup qui suit un hameçon soulève presque deux fois moins : le serveur garde la vitesse de chute du premier recul. Après un coup d'épée, il la remet comme avant.
- Un hameçon accroche trois fois sur quatre quand sa ligne passe à moins de 0,3 bloc du corps, et presque jamais un demi-bloc plus loin.
- À la canne, un joueur vise devant le bot, et davantage quand le bot court du même côté depuis longtemps.
- En Classic et en OP, un point de vie revient aux deux joueurs au même instant, toutes les huit secondes. En UHC, jamais.
- En OP, traverser la flamme d'un briquet enflamme en quatre ticks au plus, trois fois sur trois dans les vrais duels, et non en dix. Le joueur brûle huit secondes et perd près de cinq points de vie. `-Dignition=10` remet la règle du jeu, `-Dseen=0` fait brûler tous les adversaires, et `-Darsonists=1` leur donne à tous un briquet.
- Classic : épée en fer, armure en fer Protection II, arc sans enchantement ; un coup enlève 2 points de vie, une flèche bandée à fond 3. OP : épée Tranchant V, et le double de protection de l'UHC ; un coup enlève 1,6 point.

Il faut au moins mille duels par variante, et trois mille pour croire un écart de moins de quatre points.

## Les tests

| | Ce qui est vérifié | Où |
|---|---|---|
| **Tests automatiques** | Tout ce qui ne dépend pas du jeu : chat, file d'attente, apprentissage, trajectoires, fichiers, menu, textes | `src/test`, avec `./gradlew test` |
| **Images du menu** | Chaque page est dessinée dans `build/previews` | `PreviewTest` |
| **Essai en jeu** | Le mod dans un vrai Minecraft 1.8.9 avec Forge | `src/gameTest`, à chaque changement sur `main` ou dans une pull request |

L'essai en jeu installe un second mod, `kira-essai`, jamais livré. Sur le serveur intégré du jeu, ce mod répond aux commandes du bot et reproduit les messages attendus dans le chat. `Rival` est l'adversaire. `RemoteServer` est un serveur distant qui coupe la connexion, annonce un redémarrage ou bannit le joueur, pour vérifier que le bot revient, ou qu'il s'arrête. `Scenario` se sert de Kira comme un joueur, avec un vrai clavier et une vraie souris, joue un duel dans chaque mode, et compare le menu affiché par la carte graphique à celui attendu. Une `Scene` provoque une situation précise, comme une marche à franchir, des flèches à esquiver, du feu au sol ou un adversaire qui refuse le contact. En ligne, l'essai est découpé en dix-neuf parties qui tournent en même temps, chacune dans son propre Minecraft.

Un combat n'est jamais deux fois le même : un chapitre raté est rejoué une fois, seul, dans un jeu tout neuf. S'il réussit alors, l'essai passe, mais le chapitre est signalé comme **instable** dans le résumé de l'exécution et par un avertissement, avec ce qui avait échoué. Une erreur de Kira, un plantage ou un échec du chargement ou du bilan ne sont jamais rejoués : ils ne doivent rien au hasard.

Cet essai ne reproduit pas toutes les conditions d'une partie en ligne. L'adversaire est simple, sauf dans la partie `canne` : `Rodder` y presse le joueur à la canne comme ceux qui ont battu Kira sur un vrai serveur, et `Lag` retarde chaque paquet comme une vraie connexion. Le système anti-triche n'est simulé nulle part.

L'épée de la 1.7 est comparée à la vraie : `epee-1.7.10.txt` contient la place exacte où un Minecraft 1.7.10 la dessine à chaque moment d'un coup, relevée par `tools/epee-1.7`.

## La compilation

- Gradle tourne avec un JDK 17, mais compile et teste le mod avec Java 8, comme le jeu. Avec une version plus récente, le code peut appeler des fonctions que le jeu n'a pas : tout compile, puis Minecraft se ferme dès le premier appel.
- La version du mod n'est écrite que dans `build.gradle.kts`.
- Le `.jar` contient tout ce qu'il lui faut. La bibliothèque standard de Kotlin y est renommée, pour ne pas se mélanger à celle d'un autre mod. Mixin garde son nom : Forge doit le trouver.
- `MixinModList` retire Kira de la liste des mods envoyée au serveur. Les autres mixins ne changent que l'image, pour l'épée de la 1.7 (`OldSword`) et la caméra cinématique (`CameraController`) : si un autre mod a déjà changé ce code, ils s'effacent au lieu d'empêcher le jeu de démarrer.
