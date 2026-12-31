# Architecture — Space Tactics

## Vue d'ensemble

Space Tactics est une application Android native en Kotlin, organisée en deux modules Gradle :

- `:core` : bibliothèque Kotlin/JVM pure contenant tout le domaine du jeu (modèles, règles de bataille, génération procédurale, IA, campagne, recherche, économie). Aucune dépendance Android, testable sur JVM.
- `:app` : application Android (une `Activity`, des vues programmatiques, un rendu Canvas custom, la persistance locale). Elle consomme `:core` et ne contient aucune règle de jeu.

```text
┌───────────────────────────────────────────────────────────────┐
│                        :app (Android)                         │
│  MainActivity ── Menu / QG / Briefing / Escarmouche / Rapports │
│       │                                                        │
│       ├── BattleScreen ── TacticalMapView (Canvas)            │
│       │        │                                              │
│       │        └── boucle IA asynchrone (Handler)             │
│       └── CampaignStore ── CampaignCodec (JSON) ── SharedPrefs │
└───────────────────────────┬───────────────────────────────────┘
                            │ API de :core
┌───────────────────────────▼───────────────────────────────────┐
│                        :core (JVM)                             │
│  model/Models.kt        types, RNG déterministe                │
│  model/UnitCatalog.kt   statistiques, armes, XP, coûts         │
│  battle/BattleEngine.kt règles et mutations de BattleState     │
│  generation/MissionGenerator.kt  cartes et objectifs procéduraux│
│  ai/EnemyAi.kt          planification tactique                 │
│  campaign/CampaignEngine.kt  progression, base, recherche      │
└───────────────────────────────────────────────────────────────┘
```

## Module `:core`

### Modèles (`model/Models.kt`)

Types immuables (data classes) et énumérations : `Pos`, `Tile`, `GameMap`, `Unit`, `Weapon`, `Objective`, `MissionRequest`, `GeneratedMission`, `UnitReport`, `ActionResult`, `BattleState`.

- `DeterministicRng` : générateur xorshift64* à état explicite, sans dépendance système. Toute génération ou tout tirage passe par une graine dérivée, ce qui rend les parties reproductibles.
- `GameMap.tileAt`/`get` encapsule l'accès aux tuiles ; `coverBonus(target, attacker)` retourne 0, 20 ou 35 selon le type de couvert et l'orientation de l'attaque.
- Les champs mutables d'une unité (PV, PA, postures, charges) sont portés par `Unit` ; les valeurs `kills` et `hp` d'objectif sont des `val` remplacées par copie dans la liste d'état, ce qui force le moteur à rester maître des mutations.

### BattleEngine

Le moteur est un objet sans état global :

```kotlin
val engine = BattleEngine.create(mission, squad, doctrine)
```

`BattleState` contient la carte, les unités, les objectifs, la zone d'extraction, le tour, la phase, le journal borné (80 entrées), la graine et la raison de fin. L'API publique couvre :

- consultation : `unit`, `unitAt`, `livingUnits`, `reports`, `hitChance`, `hitChanceFrom`, `canShootAt`, `coverFor`, `hasLineOfSight` ;
- déplacement : `reachableTiles` (Dijkstra borné par le budget de PA et la mobilité), `moveUnit`, `endUnitTurn` ;
- combat : `shoot`, `shootObjective`, `overwatch`, `hunker`, `hide`, `useAbility`, `interact` ;
- tour ennemi : `endPlayerTurn`, `nextEnemy`, `runNextEnemyAction`, `resolveEnemyTurn` ;
- environnement : `damageTile`, explosions en chaîne (rayon 2, profondeur maximale 10), propagation aux barils, unités et relais.

Règles structurantes :

- 2 PA par tour ; un tir par tour ; tirer consomme le reste des PA et lève les postures ;
- bornes de chances de toucher : `clampInt(total, 5, 95)` ;
- cible cachée : chance nulle au-delà de 2 cases ;
- un tir manqué endommage le meilleur couvert destructible adjacent côté attaquant ;
- objectif `SABOTAGE` : victoire seulement si au moins un relais existe et que tous sont détruits ;
- `EXTRACTION` : terminal piraté puis toute l'escouade vivante dans la zone ;
- `SURVIVE` : nombre de tours configuré ;
- `ELIMINATE` : plus aucun hostile vivant.

Les résultats d'action sont des `ActionResult(success, message)` en français, destinés à l'interface.

### MissionGenerator

- `seedFor(runSeed, missionIndex, attempt)` dérive une graine stable par mission et par tentative.
- `generate(request)` construit une carte selon le biome (station, colonie, ruche), vérifie la connexité par BFS 4 directions, réserve des zones de déploiement 3×3, place les ennemis dans la moitié droite à distance minimale de l'escouade, les objectifs côté adverse, les couverts destructibles et les barils.
- Les objectifs dépendent du type de mission : relais destructibles, terminaux non destructibles, zone d'extraction, tours de survie.
- Les spawns ennemis respectent la faction, la densité, la difficulté et les contraintes d'archétype (Colosse unique, Spectres cachés).
- La génération est déterministe : même `MissionRequest` ⇒ même `GeneratedMission`.

### EnemyAi

`EnemyAi.takeAction(engine, unit)` lit l'état réel du moteur et retourne une action exécutée. La planification :

1. énumère les cases atteignables avec le budget de PA et de mobilité ;
2. pour chaque case, évalue les cibles tirables (chances, dégâts moyens, bonus d'élimination, rôle, PV, distance) ;
3. évalue la survie (couverture, exposition aux lignes de vue adverses, barils proches) et l'accès aux objectifs ;
4. choisit le meilleur couple action/déplacement, en découpant le trajet en au plus deux tronçons ;
5. gère les cas particuliers : grenade du Colosse avec rayon réel, sabotage des relais, pas de piratage du terminal d'extraction, Spectre blessé qui se cache, Overwatch si couverture ≥ 20, accroupi sous 35 % de PV, sinon fin de tour.

L'IA est encapsulée dans un `try/catch` de sécurité : une erreur inattendue retombe sur `endUnitTurn` plutôt que de bloquer la partie. Elle est déterministe et n'accède à aucune information cachée au joueur.

### Campagne (`campaign/`)

- `CampaignContent` : 8 définitions de missions (chapitre, titre, briefing, objectif, biome, faction, difficulté, carte, effectif de base, récompense, indicateur de menace).
- `ResearchCatalog` : 10 technologies avec prérequis, coûts et résumés d'effet.
- `CampaignEngine` : machine d'état de campagne. Méthodes principales : `newCampaign`, `currentMission`, `missionRequest`, `buildSquad`, `doctrine`, `equipmentTier`, `upgradeCost`/`canUpgrade`/`upgradeModule`, `isResearchAvailable`/`canResearch`/`startResearch`, `canRecruit`/`recruit`, `missionRewardPreview`, `completeMission`, `failMission`.
- `completeMission` distribue l'XP (25 par élimination + 40 par victoire), calcule les montées de niveau, retire les morts du roster, avance l'index de mission et crédite les récompenses modulées par les modules, la doctrine, la difficulté et la technologie Logistique orbitale.
- `failMission` incrémente `failedAttempts`, conserve l'escouade et permet un nouvel assaut avec un hostile de moins et un nouveau terrain.
- L'état complet est sérialisable en JSON (voir `CampaignCodec`).

## Module `:app`

### MainActivity

Activité unique en `sensorLandscape`, plein écran immersif. Elle pilote une navigation interne par écrans :

- menu principal (continuer, nouvelle campagne, escarmouche, effacer la sauvegarde) ;
- création de campagne (3 difficultés, graine optionnelle) ;
- quartier général à 4 onglets : Opérations, Base, Recherche, Escouade ;
- briefing de mission ;
- bataille (délègue à `BattleScreen`) ;
- rapport de campagne (victoire, défaite, campagne accomplie) ;
- configuration d'escarmouche et rapport d'escarmouche.

Les vues sont construites programmatiquement via `UiKit` (palette sombre, boutons `HudButton`, panneaux, titres, libellés, champ de graine). Des tags de test stables (`btn_*`, `tab_*`, `difficulty_*`) permettent les tests instrumentés sans dépendre des libellés.

### BattleScreen

Écran de combat complet :

- carte `TacticalMapView` à gauche, panneau d'action de 286 dp à droite ;
- modes d'interaction : déplacement, ciblage, grenade/capacité de zone, réparation, marquage ;
- mise en surbrillance des cases accessibles, des cibles avec badges de pourcentage, des zones d'effet ;
- confirmation en deux appuis pour les capacités de zone ;
- boutons ATTAQUER, CAPACITÉ, OVERWATCH, À COUVERT, SE CACHER, PASSER, FIN DE TOUR, QUITTER ;
- boucle ennemie asynchrone : délai initial de 520 ms puis 430 ms par action, chaque action appelant `EnemyAi.takeAction` via `runNextEnemyAction` ;
- overlays de victoire/défaite et de confirmation d'abandon ;
- nettoyage des callbacks `Handler` à la destruction de la vue.

### TacticalMapView

Vue Canvas custom :

- dessine le fond spatial, les tuiles, les couverts et leur état de dégradation, les unités, les objectifs et la zone d'extraction ;
- calcule la géométrie à partir des dimensions de la vue et de la carte ;
- gère les appuis tactiles et remonte `onCellTap(Pos)` ;
- affiche la légende, les badges de chances de toucher (y compris pour une cible cachée ciblable à courte portée), la zone de grenade et le centre de capacité.

### Persistance (`data/CampaignStore.kt`)

- `CampaignCodec.encode(state)` produit un JSON versionné (`version = 1`).
- `CampaignCodec.decode(raw)` valide la version, les types, les énumérations et borne les entiers ; toute anomalie retourne `null` sans exception.
- `CampaignStore` lit et écrit une chaîne unique dans `SharedPreferences` (`space_tactics_save_v1`, clé `campaign`).
- La sauvegarde est déclenchée après création de campagne, amélioration, recherche, recrutement et fin de bataille.

## Flux d'une bataille de campagne

1. `CampaignEngine.missionRequest()` construit la `MissionRequest` (graine dérivée, difficulté, effectif, faction, biome, carte).
2. `MainActivity.launchCampaignBattle()` appelle `MissionGenerator.generate(request)` et `CampaignEngine.buildSquad()`.
3. `BattleScreen` crée `BattleEngine.create(mission, squad, engine.doctrine())`.
4. Le joueur agit ; chaque action mute `BattleState` et rafraîchit l'UI.
5. `FIN DE TOUR` appelle `engine.endPlayerTurn()` puis la boucle asynchrone exécute les actions ennemies une par une.
6. En victoire, `BattleEngine.reports()` est transmis à `CampaignEngine.completeMission` ; en défaite, `failMission` ; la campagne est persistée et le rapport affiché.
7. En abandon, le briefing est réaffiché sans modifier la progression sauvegardée.

## Déterminisme et reproductibilité

- Toute l'aléatoire de bataille utilise `DeterministicRng` initialisé avec la graine de la mission.
- La génération de carte est indépendante de l'ordre d'itération des collections non ordonnées.
- Les tests d'intégration vérifient qu'une même requête produit une mission identique et qu'une variante de paramètres produit une mission différente.
- Les tests de mutation vérifient que les constantes et branches critiques sont réellement couvertes par les assertions.

## Choix techniques

- **Kotlin/JVM pur pour `:core`** : tests rapides sans Android, réutilisation possible sur desktop ou en serveur de simulation.
- **Vues programmatiques + Canvas** : pas de Compose, empreinte minimale, contrôle total du rendu sombre et du paysage, compatibilité API 26+.
- **Aucune dépendance réseau** : pas de bibliothèque HTTP, pas de publicité, pas d'analytics.
- **SharedPreferences + JSON maison** : format lisible, versionnable, sans dépendance de sérialisation supplémentaire.
- **Tags de test** : les tests E2E s'appuient sur des tags stables plutôt que sur les textes, ce qui limite la fragilité.

## Sécurité de l'exécution

- Aucune permission déclarée dans le manifeste.
- `usesCleartextTraffic="false"`, `allowBackup="false"`.
- Aucune donnée utilisateur quittant l'appareil.
- Lecture défensive de la sauvegarde : une sauvegarde corrompue ou d'une version inconnue est ignorée et le menu propose une nouvelle campagne.
- Release avec minification R8 et réduction des ressources ; règles ProGuard fournies.
