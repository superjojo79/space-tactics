# Architecture — Space Tactics

## Vue d'ensemble

Space Tactics est une application Android native en Kotlin, organisée en deux modules Gradle :

- `:core` : bibliothèque Kotlin/JVM pure contenant tout le domaine du jeu (modèles, règles de bataille, génération procédurale, IA, campagne, recherche, économie). Aucune dépendance Android, testable sur JVM.
- `:app` : application Android (une `Activity`, des vues programmatiques, un rendu Canvas custom, la persistance locale). Elle consomme `:core` et ne contient aucune règle de jeu.

```text
┌───────────────────────────────────────────────────────────────┐
│                        :app (Android)                         │
│  MainActivity ── cycle de vie / navigation / persistance      │
│       ├── ui/screens/* ── un écran ou onglet par fichier       │
│       ├── BattleScreen ── ui/battle/* ── TacticalMapView       │
│       │        │                    └── ui/map/* (renderers)   │
│       │        ├── boucle IA asynchrone (Handler)             │
│       │        └── GuideUi (aide en superposition)            │
│       ├── res/values/strings.xml ── textes d'interface :app   │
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

Types (data classes) et énumérations : `Pos`, `Tile`, `GameMap`, `Unit`, `Weapon`, `Objective`, `MissionRequest`, `GeneratedMission`, `UnitReport`, `ActionResult`, `BattleState`, ainsi que `Faction` (Arche humaine, Essaim du Voile, Légion Cendrée), `UnitClass` (12 classes) et `EnemyArchetype` (14 archétypes). L'extension partagée `EnemyArchetype.isBoss` identifie les trois boss de faction : Colosse du Voile, Goliath de l'Arche et Seigneur des Cendres. `Faction` porte ses libellés d'interface (nom, doctrine, base, laboratoire).

- `DeterministicRng` : générateur xorshift64* à état explicite, sans dépendance système. Toute génération ou tout tirage passe par une graine dérivée, ce qui rend les parties reproductibles.
- `GameMap.tileAt`/`get` encapsule l'accès aux tuiles ; `coverBonus(target, attacker)` retourne 0, 20 ou 35 selon le type de couvert et l'orientation de l'attaque.
- **Modèle de mutation uniforme** : `Unit` et `Objective` sont des entités explicitement mutables possédées par `BattleState`. Leurs champs `var` (PV, PA, postures, charges, `kills`, `hp`/`destroyed` d'objectif) sont mutés en place par `BattleEngine` : les références conservées par les appelants restent valides et aucune mise à jour par `copy()` + remplacement n'est nécessaire. Les copies de `BattleEngine.create` servent uniquement à isoler l'état de bataille de la mission et de l'escouade d'origine.

### BattleEngine

Le moteur est un objet sans état global :

```kotlin
// Composition recommandée : l'IA concrète est injectée depuis core.ai.
val engine = EnemyAi.createEngine(mission, squad, doctrine)
// Équivalent explicite : BattleEngine.create(mission, squad, doctrine, enemyActions = EnemyAi)
```

`BattleState` contient la carte, les unités, les objectifs, la zone d'extraction, le tour, la phase, le journal borné (80 entrées), la graine et la raison de fin. L'API publique couvre :

- consultation : `unit`, `unitAt`, `livingUnits`, `reports`, `hitChance`, `hitChanceFrom`, `canShootAt`, `coverFor`, `hasLineOfSight`, `consumeShotEvents` (file chronologique des `ShotEvent` pour les animations) ;
- déplacement : `reachableTiles` (Dijkstra borné par le budget de PA et la mobilité), `moveUnit`, `endUnitTurn` ;
- combat : `shoot`, `shootObjective`, `overwatch`, `hunker`, `hide`, `useAbility`, `interact`, `interactionTarget` (cible de piratage/sabotage à portée : terminal non piraté prioritaire, sinon relais actif ; sert de source unique au moteur et à l'interface) ;
- tour ennemi : `endPlayerTurn`, `nextEnemy`, `runNextEnemyAction`, `resolveEnemyTurn` ; le moteur ne connaît qu'un `EnemyActionProvider` injecté et retourne null sans muter l'état si aucun fournisseur n'est configuré ;
- environnement : `damageTile`, explosions en chaîne (rayon 2, profondeur maximale 10), propagation aux barils, unités et relais ;
- instantané/restauration : `BattleEngine(state, restoredRngState, enemyActions)` réinjecte la position exacte du générateur capturée par `rngState()` (délégant à `DeterministicRng.snapshotState()`/`restoreState()`), sans dépendance Android ni JSON. `BattleState` reste une donnée pure sérialisable par `:app`.

Règles structurantes :

- 2 PA par tour ; un tir par tour ; tirer consomme le reste des PA et lève les postures ;
- bornes de chances de toucher : `clampInt(total, 5, 95)` ;
- cible cachée : chance nulle au-delà de 2 cases ;
- un tir manqué endommage le meilleur couvert destructible adjacent côté attaquant ;
- grenade : portée 5, rayon 1 (3×3) ou 2 (5×5) après recherche, 4 dégâts + bonus de doctrine, armure de la cible réduite de 1, bouclier adaptatif appliqué au premier coup ; toutes les unités vivantes du rayon sont touchées sauf le lanceur, alliés compris, mais seules les éliminations hostiles sont créditées ; décor et relais endommagés sans ligne de vue ;
- visée stable : +25 au prochain tir, y compris `shootObjective`, puis consommation ; nano-réparation : refus explicite si l'allié est déjà au maximum de ses PV, sans consommer charge ni PA ;
- objectif `SABOTAGE` : victoire seulement si au moins un relais existe et que tous sont détruits ;
- `EXTRACTION` : terminal piraté puis toute l'escouade vivante dans la zone ;
- `SURVIVE` : nombre de tours configuré ;
- `ELIMINATE` : plus aucun hostile vivant.

Les résultats d'action sont des `ActionResult(success, message)` en français, destinés à l'interface.

Chaque tir résolu (`shoot`, `shootObjective` ou tir d'alerte déclenché par `moveUnit` / `runNextEnemyAction`) ajoute un `ShotEvent` à une `ArrayDeque`. `consumeShotEvents()` retourne tous les tirs dans l'ordre chronologique puis vide la file : identifiant et camp du tireur, positions de départ et de cible, touche, critique, dégâts, cible éliminée, coup absorbé par un bouclier et cible d'objectif (relais). Plusieurs réactions d'Overwatch pendant un même déplacement sont donc toutes conservées. L'événement est un simple compte rendu de présentation : il ne modifie aucune règle et l'état est déjà à jour quand l'interface le consomme.

### MissionGenerator

- `seedFor(runSeed, missionIndex, attempt)` dérive une graine stable par mission et par tentative.
- `generate(request)` construit une carte selon le biome (station, colonie, ruche), vérifie la connexité par BFS 4 directions, réserve des zones de déploiement 3×3, place les ennemis dans la moitié droite à distance minimale de l'escouade, les objectifs côté adverse, les couverts destructibles et les barils.
- Les objectifs dépendent du type de mission : relais destructibles, terminaux non destructibles, zone d'extraction, tours de survie.
- Les spawns ennemis respectent la faction, la densité, la difficulté et les contraintes d'archétype : chaque faction possède son propre boss (Colosse du Voile, Goliath de l'Arche ou Seigneur des Cendres), unique et jamais promu élite ; Spectres et Ombres de l'Arche sont cachés ; aucun mélange inter-factions. `UnitCatalog.enemyUnit` unifie le traitement des trois boss via `isBoss` (`eliteActive = elite && !boss`).
- La génération est déterministe : même `MissionRequest` ⇒ même `GeneratedMission`.

### EnemyAi

`EnemyAi` implémente `EnemyActionProvider` (`core.battle`) et `takeAction(engine, unit)` lit l'état réel du moteur et retourne une action exécutée. Le cycle de packages est ainsi coupé : `core.ai` importe `core.battle`, jamais l'inverse ; `EnemyAi.createEngine(...)` est le point de composition qui injecte l'IA dans le moteur. La planification :

1. énumère les cases atteignables avec le budget de PA et de mobilité ;
2. pour chaque case, évalue les cibles tirables (chances, dégâts moyens, bonus d'élimination, rôle, PV, distance) ;
3. évalue la survie (couverture, exposition aux lignes de vue adverses, barils proches) et l'accès aux objectifs ;
4. choisit le meilleur couple action/déplacement, en découpant le trajet en au plus deux tronçons ;
5. gère les cas particuliers : grenade des trois boss avec rayon réel (`isBoss`), sans jamais inclure un allié dans la zone, sabotage des relais, pas de piratage du terminal d'extraction, Spectre ou Ombre de l'Arche blessés qui se cachent (`isStealthArchetype`), Overwatch si couverture ≥ 20, accroupi sous 35 % de PV, sinon fin de tour.

L'IA est encapsulée dans un `try/catch` de sécurité : une erreur inattendue retombe sur `endUnitTurn` plutôt que de bloquer la partie. Elle est déterministe et n'accède à aucune information cachée au joueur.

### Campagne (`campaign/`)

- `CampaignContent` : 24 définitions de missions (8 par faction, chapitres `[0,0,0,1,1,1,2,2]`), exposées par `missionsFor(faction)`. Chaque campagne possède ses titres, briefings, objectifs, biomes, adversaires et sa fin propre (`endingTitle`, `endingText`, `endingReportSummary`). Aucune campagne n'oppose une faction à elle-même.
- `ResearchCatalog` : 30 technologies (10 par faction) avec prérequis, coûts, résumés et `ResearchDef.faction`/`bonuses`. `forFaction(faction)` retourne l'arbre jouable, `byId` l'index global.
- `UnitCatalog` : 12 classes réparties par faction via `classesFor(faction)` (4 classes par faction), avec statistiques, armes, capacités et charges (`doubleChargeClasses`). Les pools de noms de recrutement sont propres à chaque faction.
- `CampaignEngine` : machine d'état de campagne. Méthodes principales : `newCampaign(seed, difficulty, faction)`, `currentMission`, `missionRequest`, `buildSquad`, `doctrine`, `equipmentTier`, `upgradeCost`/`canUpgrade`/`upgradeModule`, `isResearchAvailable`/`canResearch`/`startResearch`, `canRecruit`/`recruit`, `missionRewardPreview`, `completeMission`, `failMission`.
- La doctrine agrège les bonus d'atelier et les technologies recherchées de la faction uniquement (`if (def.faction != state.faction) continue`) ; le multiplicateur de récompenses combine QG et technologie de récompense de la faction.
- La recherche et le recrutement refusent toute technologie ou classe étrangère. Les ressources de départ varient par faction et difficulté (`startingResources`).
- `completeMission` distribue l'XP (25 par élimination + 40 par victoire), calcule les montées de niveau, retire les morts du roster, avance l'index de mission et crédite les récompenses modulées par les modules, la doctrine, la difficulté et la technologie de récompense de la faction.
- `failMission` incrémente `failedAttempts`, conserve l'escouade et permet un nouvel assaut avec un hostile de moins et un nouveau terrain.
- **Sélection de l'escouade déployée** : `CampaignState.selectedSquad: List<Long>` (ids de roster, liste ordonnée, au plus 4, vide = tri par défaut). `toggleSquadSelection(rosterId)` n'accepte que des ids présents dans le roster, plafonne à 4 et renvoie un nouvel état ; `clearSquadSelection()` revient à la sélection automatique. `buildSquad()` déploie les opérateurs sélectionnés valides dans l'ordre de sélection, puis complète avec les meilleurs restants (niveau, XP, éliminations, id) jusqu'à 4 ; sans sélection valide, il prend les 4 meilleurs. La sélection est conservée à travers recrutement, améliorations, recherche, fin de mission et défaite ; un id devenu inconnu (opérateur mort) est ignoré à la construction de l'escouade.
- L'état complet est sérialisable en JSON (voir `CampaignCodec`).

## Module `:app`

### Découpage de l'interface

Les vues programmatiques sont réparties par responsabilité :

- `ui/screens/` contient `MainMenuScreen`, `GuideScreen`, `CampaignSetupScreen`, `BaseHqScreen`, `OperationsTabScreen`, `BaseModulesTabScreen`, `ResearchTabScreen`, `SquadTabScreen`, `BriefingScreen`, `SkirmishSetupScreen`, `CampaignReportScreen` et `SkirmishReportScreen`. Chaque classe construit son écran ou son onglet et reçoit l'activité pour la navigation ; les règles restent dans `:core`.
- `ui/battle/` contient les composants de combat : `ActionTile` (tuile d'action et états), `BattleHud` (fiche, objectif, journal et barre d'actions) et `BattleOverlays` (guide, résultat et abandon). `BattleScreen` reste le coordinateur du moteur, de la carte, des modes de ciblage et de la boucle ennemie.
- `ui/map/` contient les renderers persistants de `TacticalMapView` : `TileRenderer`, `ObjectiveRenderer`, `UnitRenderer`, `TargetRenderer`, `ShotRenderer` et les utilitaires `MapDrawUtils`. Aucun renderer ne lit de ressource Android pendant le dessin.
- `res/values/strings.xml` externalise tous les textes d'interface de `:app`, avec sections commentées et préfixes `app_`, `menu_`, `setup_`, `base_`, `briefing_`, `skirmish_`, `report_`, `battle_`, `guide_` et `common_`. Les gabarits utilisent `%1$s`, `%1$d`, etc. Les messages de `:core`, les clés de persistance, les identifiants techniques et les tags E2E restent hors de ce fichier.

### MainActivity

Activité unique en `sensorLandscape`, plein écran immersif. Elle conserve le cycle de vie, la navigation entre écrans, la persistance, l'état d'instance et les scénarios E2E de debug ; la construction des écrans est déléguée à `ui/screens/`. Elle pilote une navigation interne par écrans :

- menu principal (continuer la campagne sauvegardée avec sa faction, nouvelle campagne, escarmouche, tutoriel & légende, effacer la sauvegarde) ;
- guide « TUTORIEL & LÉGENDE » : `showGuide()` empile bouton retour `‹ MENU` et `ScrollView` construit par `GuideContent.build()` (`ui/GuideUi.kt`) ;
- création de campagne compacte (choix parmi les 3 factions, 3 difficultés, graine optionnelle) ;
- quartier général à 4 onglets : Opérations, Base, Recherche, Escouade, avec titres, localisation, arbre technologique et classes adaptés à la faction. Chaque onglet de gestion explique ses règles : panneau COMPRENDRE LES RESSOURCES et cartes de modules (niveau actuel, niveau suivant, coût, raison de blocage, libellé de bouton contextuel) dans Base ; panneau COMMENT RECHERCHER et ligne de statut par technologie dans Recherche ; panneau RECRUTEMENT, rôle des classes recrutables et fiches d'opérateurs dans Escouade. L'onglet Escouade présente l'escouade qui sera déployée (ordre et complétion éventuelle), un bouton `btn_squad_select_auto` pour revenir à la sélection automatique et, sur chaque fiche opérateur, un bouton de sélection `btn_squad_select_<rosterId>` (état sélectionné/déployé/auto distinct, refus au-delà de 4 avec message, persistance immédiate via `persistCampaign()`). Toutes les règles de sélection restent dans `CampaignEngine` ; l'UI ne fait qu'appeler `toggleSquadSelection`, `clearSquadSelection` et `buildSquad` ;
- briefing de mission ;
- bataille (délègue à `BattleScreen`) ;
- rapport de campagne (victoire, défaite, campagne accomplie) ;
- configuration d'escarmouche et rapport d'escarmouche.

Les vues sont construites programmatiquement via `UiKit` (palette sombre, boutons `HudButton`, panneaux, titres, libellés, champ de graine, `classAccent`/`enemyAccent`). Des tags de test stables (`btn_*`, `tab_*`, `difficulty_*`, `faction_*`, `campaign_seed`) permettent les tests instrumentés sans dépendre des libellés.

La configuration d'escarmouche propose les trois factions ennemies (`Faction.values()`) ; l'escouade jouée en escarmouche reste humaine MK I (`launchSkirmish`).

**État d'instance et sauvegarde de bataille.** `onSaveInstanceState` persiste l'écran courant, l'onglet du QG, la configuration d'escarmouche en cours et le dernier rapport de campagne/escarmouche (y compris la description de la `MissionRequest`), puis `onCreate` restaure cet état d'instance. Une bataille en cours (campagne ou escarmouche) est sauvegardée dans `BattleStore` à chaque action, à la fin du tour, dans `onStop` et dans `onSaveInstanceState` ; au démarrage sans état d'instance, `MainActivity` restaure la bataille (état complet, position du RNG, titre et contexte de mission) et affiche « Bataille en cours restaurée. ». Une sauvegarde de bataille illisible, de version inconnue ou dont la mission ne correspond plus à la campagne est effacée et l'écran de repli (briefing ou QG) est affiché. La sauvegarde est effacée à la fin de la bataille (victoire, défaite), à l'abandon, au retour au menu, à la création d'une nouvelle campagne ou à l'effacement de la sauvegarde. En build debug, les scénarios E2E (`EXTRA_E2E_SCENARIO`) ignorent et effacent toute sauvegarde de bataille (contexte de bataille nul) : aucun état parasite n'est restauré.

### BattleScreen

Écran de combat complet et coordinateur moteur/carte. `BattleHud` construit la fiche et les commandes, `BattleOverlays` gère les surcouches et `ActionTile` rend les tuiles d'action :

- colonne gauche : carte `TacticalMapView`, bouton « ? AIDE » (`btn_battle_guide`) en surimpression, puis barre d'action (`actionDock`) de six tuiles `ActionTile` : tir (`btn_attack`), capacité (`btn_ability`), alerte (`btn_overwatch`), à couvert (`btn_hunker`), camouflage (`btn_hide`), passer (`btn_pass`) ; une septième tuile contextuelle `btn_interact` (PIRATER / SABOTER) n'apparaît que lorsque l'opérateur sélectionné a un terminal non piraté ou un relais actif à portée d'interaction, et appelle `engine.interact(unitId)` ; panneau d'action de 286 dp à droite (fiche d'unité avec nom `battle_unit_name`, rappel contextuel `battle_hint`, objectif `battle_objective`, phase `battle_phase`, bandeau de message `battle_message`, panneau REPÈRES DE COMBAT, journal `battle_log`, FIN DE TOUR, QUITTER) ;
- modes d'interaction : déplacement, ciblage, grenade/capacité de zone, réparation, marquage ; un appui sur n'importe quel opérateur vivant le sélectionne directement ; en mode déplacement, un appui sur la case du terminal ou du relais à portée déclenche la même interaction que la tuile `btn_interact` (via `handleCellTap` et `engine.interact`), avant toute tentative de déplacement ;
- mise en surbrillance des cases accessibles, des cibles avec badges de pourcentage, des zones d'effet, et de l'objectif interactif à portée (`TacticalMapView.interactObjectivePos` : halo ambre, cadre pointillé et badge PIRATER / SABOTER) ; le rappel contextuel indique l'action possible (« Terminal à portée : pirater », « Relais à portée : saboter ») et l'objectif EXTRACTION affiche le terminal piraté puis le nombre d'opérateurs dans la zone ;
- confirmation en deux appuis pour les capacités de zone ;
- chaque tuile affiche l'effet chiffré de l'action ou, si elle est indisponible, la raison exacte ; la tuile active devient ANNULER ;
- boucle ennemie asynchrone : délai initial de 520 ms, 430 ms par action, chaque action appelant `runNextEnemyAction`, qui délègue au fournisseur `EnemyAi` injecté à la construction ;
- after-action : `afterActionResult` consomme `engine.consumeShotEvents()` ; si des tirs existent, `shotAnimating` verrouille les tuiles (« Tir en cours… »), `mapView.animateShots(shots)` enchaîne chaque animation de 650 ms dans l'ordre puis la suite (boucle ennemie ou résultat) reprend. Les tirs ennemis suivent la même séquence avant `ENEMY_SHOT_PAUSE_MS` ; `dispose()` et `showOutcome()` vident la file et annulent l'animation en cours ;
- overlay d'aide de combat (`showBattleGuide`) : même contenu `GuideContent.build()` que le guide du menu, bouton `btn_guide_close`, disponible uniquement pendant le tour du joueur ;
- overlays de victoire/défaite et de confirmation d'abandon (toute animation résiduelle est annulée dans `showOutcome`) ;
- restauration : `BattleScreen` accepte `restoredState`, `restoredRngState` et `restoredSelectedUnitId` ; `start()` reprend la phase sauvegardée (tour du joueur avec message « Bataille restaurée — tour N, à vous d'agir. », boucle ennemie relancée, ou écran de résultat si la bataille était terminée) ;
- rappel `onStateChanged` déclenché après chaque action joueur, chaque action ennemie et chaque fin de tour pour réécrire l'instantané ;
- nettoyage des callbacks `Handler` et de l'animation de tir à la destruction de la vue.

Point d'entrée de test : en build debug uniquement, un extra d'Intent `e2e_scenario` (`MainActivity.EXTRA_E2E_SCENARIO`) ouvre directement une bataille déterministe et réduite, sans modifier le parcours normal :

- `extraction` (`MainActivity.E2E_SCENARIO_EXTRACTION`) : carte 8×6 sans hostile, terminal adjacent au premier opérateur, relais actif adjacent au second, zone d'extraction à deux pas. Le test instrumenté `extractionHackTerminalSabotageRelayAndVictory` l'utilise pour exercer le piratage par appui tactile réel sur le plateau (`onCellTap`), le sabotage via la tuile `btn_interact`, puis la victoire EXTRACTION (`btn_battle_report`).
- `combat` (`MainActivity.E2E_SCENARIO_COMBAT`) : carte 8×6 en objectif ÉLIMINATION, Sgt. Rook (1,2) et Ombre 7 (1,4) face à une unique Larve du Voile (4 PV en difficulté Recrue) en (4,2), sans couvert ni ligne de vue bloquée. Avec la graine fixe, le premier tir de Sgt. Rook depuis (2,2) touche et élimine la cible. Le test instrumenté `combatSelectMoveAttackTargetAndVictory` l'utilise pour exercer la sélection d'unité par appui sur le plateau (fiche unité `battle_unit_name`), le déplacement, le mode ciblage via `btn_attack`, le choix de la cible sur le Canvas, puis la victoire ÉLIMINATION (`btn_battle_report`).

### TacticalMapView

Vue Canvas custom qui coordonne les renderers persistants de `ui/map/` :

- `TileRenderer` dessine le fond spatial, les tuiles et les couverts ; `ObjectiveRenderer`, `UnitRenderer`, `TargetRenderer` et `ShotRenderer` dessinent respectivement les objectifs/zone d'extraction, les unités, les surbrillances/badges et les tirs ;
- les libellés de la carte sont résolus une fois dans `TacticalMapView` puis passés aux renderers via la vue : aucun `getString` n'est exécuté dans `onDraw()` ;
- les contraintes d'allocation du dessin sont conservées : `LinearGradient` et `DashPathEffect` mis en cache, `RectF` réutilisés, tampons de texte et palettes/listes précalculés ;
- calcule la géométrie à partir des dimensions de la vue et de la carte ;
- gère les appuis tactiles et remonte `onCellTap(Pos)` ; les appuis sont ignorés pendant l'animation de tir ;
- affiche la légende, les badges de chances de toucher (y compris pour une cible cachée ciblable à courte portée), la zone de grenade et le centre de capacité ;
- `animateShot(ShotEvent, onFinished)` : `ValueAnimator` de 650 ms (interpolateur linéaire) ; `animateShots(List<ShotEvent>, onFinished)` enchaîne les tirs dans l'ordre chronologique, notamment plusieurs Overwatch ; `drawShot` trace le flash de bouche (p < 0,22), le trait lumineux du tireur vers la cible, l'onde de choc et les éclats d'impact, puis le libellé de résultat (RATÉ, BOUCLIER, ÉLIMINÉ, CRITIQUE -X, -X PV, RELAIS -X, RELAIS DÉTRUIT) ; `cancelShotAnimation()` interrompt proprement l'animation (détachement, fin de bataille, abandon). Le rayon de rendu de tous les boss est partagé via `isBoss` (0,39 contre 0,31/0,35 pour les autres unités).

### Persistance (`data/CampaignStore.kt`, `data/BattleStore.kt`)

- `CampaignCodec.encode(state)` produit un JSON versionné (`version = 2`, avec les champs `faction` et `selectedSquad`).
- `CampaignCodec.decode(raw)` accepte la v1 (sans faction, migrée vers `HUMAN_ARCHIVE`) et la v2 ; il rejette les versions 0, 3 ou futures. Il valide la faction, filtre les technologies étrangères ou inconnues, rejette un roster contenant une classe hors `UnitCatalog.classesFor(faction)`, borne les entiers (dont `missionIndex` 0..8) ; toute anomalie retourne `null` sans exception. Le champ optionnel `selectedSquad` est rétrocompatible : les sauvegardes v1 et les v2 existantes sans ce champ décodent une liste vide ; les ids inconnus ou hors roster sont ignorés, les doublons éliminés et la liste bornée à `CampaignEngine.MAX_SQUAD_SIZE` (4).
- `CampaignStore` lit et écrit une chaîne unique dans `SharedPreferences` (`space_tactics_save_v1`, clé `campaign`), format de stockage inchangé.
- `BattleStore` range la bataille en cours dans le même fichier `SharedPreferences` sous la clé `battle`. `BattleSaveCodec` (version 1) sérialise un `BattleSave` : type (`CAMPAIGN` ou `SKIRMISH`), titre de mission, index de mission de campagne ou `MissionRequest` complète d'escarmouche, `BattleState` intégral (mission, carte et tuiles, unités avec arme/capacités/rosterId/bouclier, objectifs, zone d'extraction, type d'objectif, tours, phase, doctrine, graine, journal, raison de fin) et `rngState` (état du générateur). Le décodage est défensif : version, type, cohérence des champs obligatoires, unités non vides, tour ≥ 1, phase et classes connues ; toute anomalie retourne `null` et la sauvegarde est purgée. La sauvegarde de campagne est déclenchée après création de campagne, amélioration, recherche, recrutement, sélection d'escouade et fin de bataille ; la sauvegarde de bataille aux moments clés décrits plus haut.

## Flux d'une bataille de campagne

1. `CampaignEngine.missionRequest()` construit la `MissionRequest` (graine dérivée, difficulté, effectif, faction, biome, carte).
2. `MainActivity.launchCampaignBattle()` appelle `MissionGenerator.generate(request)` et `CampaignEngine.buildSquad()`.
3. `BattleScreen` crée `EnemyAi.createEngine(mission, squad, doctrine)` (ou `BattleEngine(state, rngState, enemyActions = EnemyAi)` en restauration) : l'IA est injectée sans que `core.battle` ne dépende de `core.ai`.
4. Le joueur agit ; chaque action mute `BattleState`, rafraîchit l'UI et réécrit l'instantané de bataille.
5. `FIN DE TOUR` appelle `engine.endPlayerTurn()` puis la boucle asynchrone exécute les actions ennemies une par une, chaque étape mettant à jour l'instantané ; `onStop` et `onSaveInstanceState` le réécrivent également.
6. En victoire, `BattleEngine.reports()` est transmis à `CampaignEngine.completeMission` ; en défaite, `failMission` ; la campagne est persistée, la sauvegarde de bataille effacée et le rapport affiché.
7. En abandon, la sauvegarde de bataille est effacée et le briefing est réaffiché sans modifier la progression sauvegardée.
8. Au redémarrage de l'activité (process kill ou recréation), la bataille sauvegardée est restaurée avec son état de RNG et son contexte ; en campagne, la victoire ou la défaite perçoit ensuite normalement les récompenses ou incrémente les tentatives.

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
- **Sauvegarde de bataille complète** : plutôt qu'un report, l'état intégral de `BattleState` et la position du RNG sont sérialisés en JSON par `:app` (`BattleSaveCodec`) ; `:core` reste pur (aucune dépendance Android/JSON) et expose seulement `rngState()` et le constructeur de restauration.
- **Densité UI via le `Context`** : `UiKit.roundedBg` est une extension `Context.roundedBg(...)` qui lit `resources.displayMetrics.density` du contexte appelant ; aucun appel à `Resources.getSystem()` dans `app/src/main`. Les espacements utilisent `android.widget.Space` via `hSpace`/`vSpace` (aucune classe interne `Space`).
- **Textes externalisés** : toutes les chaînes utilisateur de `:app` vivent dans `res/values/strings.xml` ; les libellés dynamiques utilisent des gabarits formatés. Les textes de `:core` restent dans `:core` et les tags E2E restent des constantes techniques.
- **Tags de test** : les tests E2E s'appuient sur des tags stables plutôt que sur les textes, ce qui limite la fragilité.

## Sécurité de l'exécution

- Aucune permission déclarée dans le manifeste.
- `usesCleartextTraffic="false"`, `allowBackup="false"`.
- Aucune donnée utilisateur quittant l'appareil.
- Lecture défensive de la sauvegarde : une sauvegarde corrompue, d'une version inconnue ou incohérente avec la faction (classe étrangère, faction inconnue) est ignorée et le menu propose une nouvelle campagne. Il en va de même de la sauvegarde de bataille (version, type, champs obligatoires, unités, phase) : elle est effacée et jamais restaurée dans un scénario E2E.
- Release avec minification R8 et réduction des ressources ; règles ProGuard fournies.
