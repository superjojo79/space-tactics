# Space Tactics

Jeu Android de tactique au tour par tour en paysage, dans l'esprit de XCOM : escouades humaines, couverture destructible, camouflage, IA ennemie opportuniste, campagne en 8 opérations, base évolutive, recherche scientifique et mode escarmouche entièrement paramétrable.

L'univers est sombre et cohérent : l'humanité tient quelques colonies au bord du gouffre, l'Arche orbitale est votre quartier général, et deux menaces se disputent les cendres du Voile — l'Essaim du Voile et la Légion Cendrée, une faction humaine renégate.

Interface intégralement en français, jeu hors-ligne, sans publicité, sans traqueur et sans aucune permission Android.

![Menu principal](docs/screenshots/menu.png)
![Bataille tactique](docs/screenshots/battle.png)

## Sommaire

- [Fonctionnalités](#fonctionnalités)
- [Règles de bataille](#règles-de-bataille)
- [Campagne, base et recherche](#campagne-base-et-recherche)
- [Escarmouche et générateur procédural](#escarmouche-et-générateur-procédural)
- [Commandes](#commandes)
- [Architecture](#architecture)
- [Compiler et installer](#compiler-et-installer)
- [Tests et qualité](#tests-et-qualité)
- [Intégration continue et sécurité](#intégration-continue-et-sécurité)
- [Limites connues](#limites-connues)
- [Licence](#licence)

## Fonctionnalités

### Campagne scénarisée

- 8 missions réparties en 3 chapitres, des stations orbitales aux ruines de la Ruche.
- 4 types d'objectifs : élimination, sabotage de relais, extraction après piratage d'un terminal, survie en siège.
- 3 biomes générés procéduralement : station orbitale, colonie, ruche xénobiotique.
- 3 difficultés (Recrue, Vétéran, Cauchemar) qui modulent ressources de départ, nombre d'hostiles et puissance ennemie.
- 2 factions adverses : Essaim du Voile (créatures et troupes du vide) et Légion Cendrée (mercenaires humains, lourds, snipers).
- 8 archétypes ennemis dont un colosse unique par mission et des Spectres camouflés.
- Rapport de mission détaillé par opérateur (survie, éliminations, XP, montée de niveau).
- En cas de défaite, l'escouade est conservée et l'assaut suivant bénéficie d'un renseignement affiné (un hostile en moins, nouveau terrain).
- Sauvegarde automatique après chaque bataille et chaque action de base.

### Base, ressources et développement

- 4 ressources : crédits (CR), alliages (AL), xénon (XE), science (SC).
- 4 modules de base améliorables sur 3 niveaux : Quartier général, Caserne, Atelier, Laboratoire.
  - Le QG plafonne le niveau des autres modules et augmente les récompenses de mission de 10 % par niveau au-delà du premier.
  - La Caserne augmente la capacité de l'escouade (4, 6 puis 8 opérateurs).
  - L'Atelier améliore les armes et protections de toute l'escouade (+1 dégât à distance et +1 armure par niveau au-delà du premier).
  - Le Laboratoire augmente la science gagnée de 25 % par niveau au-delà du premier.
- 10 technologies aux effets concrets en bataille : dégâts, visée, armure, PV, mobilité, soin, grenades, bouclier adaptatif, ciblage distribué, récompenses.
- Recrutement d'opérateurs dans les 4 classes historiques (Assaut, Tireur d'élite, Technicien, Éclaireur).
- Progression des opérateurs par XP : éliminations et victoires font monter les niveaux et les statistiques.

### Bataille tactique

- Plateau en Canvas custom, lisible en paysage sur téléphone et tablette.
- Couverture partielle (+20 défense) et totale (+35), postures accroupi (+20), camouflage, vue en alerte (Overwatch, −10 au tir).
- 4 classes jouables avec capacité active :
  - Assaut — grenade frag (rayon 2, dégâts de zone, détruit le décor et déclenche les barils).
  - Tireur d'élite — Visée stable (+25 au prochain tir).
  - Technicien — Nano-réparation sur allié à portée.
  - Éclaireur — Marquage de cible (+20 au tir, bonus de doctrine).
- Interaction complète avec l'environnement : murs, couverts destructibles, caisses explosives à chaîne (rayon 2, profondeur limitée), débris, relais et terminaux.
- Un tir manqué peut endommager le couvert destructible voisin de la cible : le terrain se dégrade réellement au fil de la bataille.
- Ligne de vue et portée calculées finement ; les cibles camouflées ne sont ciblables qu'à 2 cases.
- 2 points d'action par tour, un seul tir par tour, déplacement scindable, confirmation en deux appuis pour les capacités de zone.
- Journal de combat compact, bandeau d'état, retour visuel sur les cases accessibles, les chances de toucher et les zones d'effet.

### IA ennemie

L'IA n'est pas un script de patrouille : chaque hostile planifie son tour à partir de l'état réel du plateau.

- Évaluation des cibles : chances de toucher, dégâts attendus, bonus d'élimination, rôle de l'unité, PV, distance.
- Choix du meilleur emplacement parmi les cases atteignables : couverture, exposition aux lignes de vue, proximité des barils, accès aux objectifs.
- Déplacement en un ou deux tronçons sans dépasser la mobilité.
- Comportements spécialisés : sabotage des relais, grenades du Colosse avec rayon réel, Spectre blessé qui se cache, Overwatch quand la couverture est suffisante, posture accroupie sous 35 % de PV.
- Aucune triche : l'IA utilise les mêmes règles de portée, de couverture et de ligne de vue que le joueur.
- Déterministe pour une graine donnée, ce qui rend les parties reproductibles et testables.

### Ergonomie

- Mode paysage verrouillé, plein écran immersif, thème sombre spatial à fort contraste.
- Cibles tactiles généreuses, textes lisibles, aucune dépendance à une résolution précise.
- Aucune permission, aucun compte, aucune connexion réseau : le jeu fonctionne en avion.
- Sauvegarde locale versionnée et validée défensivement à la lecture.

## Règles de bataille

| Élément | Règle |
|---|---|
| Points d'action | 2 par tour et par unité |
| Tir | 1 tir par tour et par unité, consomme toute l'action de tir |
| Couverture partielle | +20 défense |
| Couverture totale | +35 défense |
| Accroupi (Hunker) | +20 défense, lève camouflage et Overwatch, coûte 1 PA |
| Overwatch | Réaction au premier déplacement ennemi à vue ; −10 au tir ; consomme le tir |
| Camouflage | Cible non ciblable au-delà de 2 cases ; révélé par un tir ou certaines actions |
| Visée stable | +25 au tir suivant |
| Marquage | +20 au tir (plus bonus de doctrine) pendant 2 rounds |
| Grenade frag | Portée 5, rayon 2, 4 dégâts, détruit le décor, pas besoin de ligne de vue |
| Baril explosif | Explose au contact des dégâts, rayon 2, dégâts aux unités, au décor et aux relais, chaînes plafonnées |
| Bornes de toucher | Toujours entre 5 % et 95 % |
| Victoire SABOTAGE | Tous les relais détruits (au moins un relais présent) |
| Victoire EXTRACTION | Terminal piraté, puis toute l'escouade vivante dans la zone d'extraction |
| Victoire SURVIVE | Tenir le nombre de rounds indiqué |
| Victoire ÉLIMINATION | Tous les hostiles à terre |

Les valeurs chiffrées sont centralisées dans `BattleEngine.kt`, `UnitCatalog.kt` et `CampaignEngine.kt`, puis verrouillées par les tests unitaires et les tests de mutation.

## Campagne, base et recherche

### Les 8 opérations

| # | Mission | Objectif | Biome | Faction | Difficulté de base |
|---|---|---|---|---|---|
| 1 | Le signal fantôme | Élimination | Station | Essaim du Voile | Faible |
| 2 | Cendres de K-17 | Sabotage | Colonie | Essaim du Voile | Modérée |
| 3 | Relais Occam | Extraction | Station | Essaim du Voile | Modérée |
| 4 | Sept nuits de siège | Survie | Colonie | Essaim du Voile | Élevée |
| 5 | Les chiens de Mars | Élimination | Colonie | Légion Cendrée | Élevée |
| 6 | Trahison en orbite | Sabotage | Station | Légion Cendrée | Très élevée |
| 7 | La gueule de la Ruche | Extraction | Ruche | Essaim du Voile | Critique |
| 8 | L'aube noire | Élimination | Ruche | Essaim du Voile | Apocalyptique |

Chaque mission a une graine dérivée de la graine de campagne, de l'index de mission et du nombre de tentatives : le terrain change après une défaite, tout en restant rejouable si la graine de campagne est conservée.

### Modules de base

| Module | Coût niveau 2 (CR / AL / XE) | Coût niveau 3 (CR / AL / XE) | Effet |
|---|---|---|---|
| Quartier général | 140 / 50 / 15 | 260 / 100 / 50 | Autorise le niveau supérieur des autres modules ; +10 % de récompenses de mission par niveau au-delà du premier |
| Caserne | 110 / 40 / 10 | 220 / 90 / 40 | Capacité d'escouade 4 → 6 → 8 |
| Atelier | 130 / 60 / 20 | 250 / 120 / 55 | +1 dégât à distance et +1 armure par niveau au-delà du premier |
| Laboratoire | 120 / 35 / 15 | 240 / 80 / 45 | +25 % de science gagnée par niveau au-delà du premier |

### Technologies

| Technologie | Effet | Prérequis |
|---|---|---|
| Balistique avancée | +1 dégât à distance | — |
| Optiques prédictives | +8 visée | Balistique avancée |
| Alliages réactifs | +1 armure | — |
| Blindage réactif | +3 PV max, +1 armure | Alliages réactifs |
| Fluides cinétiques | +1 mobilité | — |
| Nano-réparation | +3 au soin | Optiques prédictives |
| Explosifs à plasma | Rayon de grenade +1, dégâts +1 | Fluides cinétiques |
| Bouclier adaptatif | Absorbe 2 dégâts du premier coup reçu par bataille | Alliages réactifs |
| Ciblage distribué | +15 visée en Overwatch, +8 au bonus de Marquage | Optiques prédictives |
| Logistique orbitale | +15 % de récompenses | Balistique avancée |

![Base et opérations](docs/screenshots/base.png)
![Recherche scientifique](docs/screenshots/research.png)
![Briefing de mission](docs/screenshots/briefing.png)

## Escarmouche et générateur procédural

Le mode escarmouche est un laboratoire de bataille libre. Il se paramètre avant lancement :

- objectif : élimination, sabotage, extraction ou survie ;
- biome : station, colonie ou ruche ;
- faction ennemie : Essaim du Voile ou Légion Cendrée ;
- difficulté : Recrue, Vétéran ou Cauchemar ;
- taille d'escouade : 2 à 4 opérateurs ;
- taille de carte : petite, moyenne ou grande ;
- densité ennemie : faible, normale ou élevée ;
- graine : vide pour une nouvelle opération, ou valeur numérique pour rejouer exactement le même terrain et le même effectif.

Le générateur `MissionGenerator` repose sur un RNG déterministe (xorshift64*) et garantit :

- une carte connexe (parcours en largeur à 4 directions) ;
- des zones de déploiement joueur dégagées sur 3×3 ;
- des positions ennemies dans la moitié droite, à distance minimale de Chebyshev de l'escouade ;
- des relais ou terminaux placés côté adverse selon l'objectif ;
- une zone d'extraction de 3×3 pour les missions d'extraction ;
- des couverts destructibles, des barils explosifs et un décor varié selon le biome ;
- des Spectres camouflés uniquement quand l'archétype le prévoit ;
- un unique Colosse au maximum par mission.

Deux parties avec la même graine sont identiques ; deux graines différentes produisent un terrain, des hostiles et un briefing différents.

![Grenade et zone d'effet](docs/screenshots/grenade.png)

## Commandes

Interface tactile, pensée pour être jouée à deux mains en paysage.

| Action | Geste |
|---|---|
| Sélectionner une unité | Appui sur l'unité ou sur son marqueur |
| Déplacer | Appui sur une case accessible en surbrillance |
| Attaquer | Bouton ATTAQUER, puis appui sur un hostile avec badge de chances |
| Grenade / capacité de zone | Bouton CAPACITÉ, appui sur la zone cible, second appui pour confirmer |
| Capacité sur allié | Bouton CAPACITÉ, appui sur l'allié à portée (Nano-réparation) |
| Overwatch | Bouton OVERWATCH (exige aucun tir effectué) |
| Se mettre à couvert | Bouton À COUVERT |
| Se cacher | Bouton SE CACHER |
| Passer l'unité | Bouton PASSER |
| Finir le tour | Bouton FIN DE TOUR ; l'IA joue ensuite ses actions |
| Interagir | Appui sur un relais, un terminal ou la zone d'extraction selon l'objectif |
| Quitter la mission | Bouton QUITTER puis confirmation ; en campagne, retour au briefing sans perte de la progression sauvegardée |

## Architecture

Projet Gradle multi-modules, Kotlin natif sans Compose, 100 % hors-ligne.

```text
SpaceTactic/
├── core/                              # Kotlin/JVM pur — aucune dépendance Android
│   └── src/main/kotlin/com/spacetactics/core/
│       ├── model/Models.kt            # types du domaine, RNG déterministe
│       ├── model/UnitCatalog.kt       # statistiques, armes, niveaux, coûts
│       ├── battle/BattleEngine.kt     # règles de bataille et mutations d'état
│       ├── generation/MissionGenerator.kt
│       ├── ai/EnemyAi.kt              # planification tactique ennemie
│       └── campaign/                  # campagne, modules, recherches, sauvegarde
├── app/                               # Android natif (Activity + Views + Canvas)
│   └── src/main/java/com/spacetactics/app/
│       ├── MainActivity.kt            # menu, QG, briefing, escarmouche, rapports
│       ├── data/CampaignStore.kt      # codec JSON v1 + SharedPreferences
│       └── ui/                        # UiKit, TacticalMapView, BattleScreen
├── scripts/mutation-test.py           # tests de mutation ciblés sur :core
├── docs/                              # architecture et game design
└── .github/workflows/                 # CI, sécurité, Dependabot
```

Principes directeurs :

- Toute la logique de jeu vit dans `:core`, testable sur JVM sans émulateur.
- `:app` ne fait que de la présentation et de la persistance ; aucun calcul de règle n'y est dupliqué.
- L'état de bataille est une structure de données sérialisable et déterministe pour une graine donnée.
- Le codec de sauvegarde est versionné, valide les types, borne les valeurs numériques et rejette les données corrompues sans planter.

Voir [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) et [docs/GAME_DESIGN.md](docs/GAME_DESIGN.md) pour les détails.

## Compiler et installer

### Prérequis

- JDK 17 ou supérieur (le projet est développé et testé sur JDK 25 et Java 21 en CI).
- Android SDK avec API 36 et build-tools 36.
- Gradle n'est pas nécessaire : le wrapper 9.9.4 est fourni.

Le wrapper utilise la version de Gradle 9.9.4 et le plugin Android Gradle 9.5.1. Définir `ANDROID_HOME` ou créer `local.properties` avec `sdk.dir=...`.

### Commandes utiles

```bash
# Compiler l'APK de debug
./gradlew :app:assembleDebug

# Tests unitaires JVM (moteur, génération, IA, campagne, codec)
./gradlew :core:test :app:testDebugUnitTest

# Lint Android
./gradlew :app:lintDebug

# Tests instrumentés E2E sur un émulateur ou appareil connecté (paysage)
./gradlew :app:connectedDebugAndroidTest

# Tests de mutation du moteur
python scripts/mutation-test.py
```

Sous Windows, utiliser `gradlew.bat` (le script de mutation le détecte automatiquement).

L'APK de debug est produit dans `app/build/outputs/apk/debug/app-debug.apk`. Le package de debug est `com.spacetactics.app.debug` afin de cohabiter avec une future version de production.

Installation manuelle :

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell monkey -p com.spacetactics.app.debug -c android.intent.category.LAUNCHER 1
```

L'émulateur doit être en paysage (ou en rotation automatique) ; l'activité impose `sensorLandscape`.

## Tests et qualité

| Niveau | Ce qui est couvert | Volume |
|---|---|---|
| Unitaires `:core` | Règles de bataille, couverture, tirs, overwatch, camouflage, capacités, explosions en chaîne, objectifs, génération, IA, campagne, recherches, économie | 121 tests |
| Intégration `:core` | Parcours complet des 8 missions avec génération et IA réelles, reprise après défaite, effet des améliorations et recherches, escarmouche paramétrée | 4 tests |
| Unitaires `:app` | Codec de sauvegarde JSON : aller-retour, version, données invalides, bornage, collisions d'identifiants | 8 tests |
| Instrumentés E2E `:app` | Parcours campagne réel (menu → QG → onglets → briefing → bataille → tour ennemi → abandon → persistance après relance) et lancement/abandon d'escarmouche | 2 tests |
| Mutation `:core` | 11 régressions volontaires sur couverts, visée, camouflage, grenades, explosions, XP, coûts, caserne et génération | 11 mutants |

Les tests de mutation sont déterministes, restaurés systématiquement (`finally`) et produisent `build/reports/mutation/mutation-report.{json,md}`. La CI échoue si un mutant survit ou si une cible de mutation a disparu.

## Intégration continue et sécurité

La CI GitHub Actions exécute à chaque push et pull request :

- compilation et tests unitaires `:core` et `:app` ;
- génération de l'APK de debug et publication en artefact ;
- lint Android ;
- tests instrumentés E2E sur émulateur API 36 ;
- tests de mutation du moteur ;
- analyse statique de sécurité CodeQL (Java/Kotlin, requêtes étendues) ;
- validation du wrapper Gradle ;
- Dependabot pour Gradle et GitHub Actions.

Mesures de sécurité appliquées :

- aucune permission Android déclarée, aucun accès réseau, `usesCleartextTraffic="false"` ;
- sauvegardes et extraction de données désactivées (`allowBackup="false"`) ;
- aucune donnée personnelle collectée ou transmise ;
- minification R8 et réduction des ressources en release ;
- lecture défensive de la sauvegarde locale (validation de version, de types et de bornes) ;
- workflows à permissions minimales (`contents: read`), actions épinglées par SHA de commit, credentials non persistés ;
- analyse CodeQL et validation du wrapper Gradle.

Voir [SECURITY.md](SECURITY.md) et [PRIVACY.md](PRIVACY.md).

## Limites connues

Cette version 1.0.0 est complète et jouable de bout en bout, mais elle reste un premier jalon : les limites ci-dessous sont connues et assumées.

### Distribution et plateforme

- L'APK fourni est un APK de debug auto-signé (`com.spacetactics.app.debug`), débuggable et destiné aux tests ou à l'installation directe. Il ne doit pas être distribué comme build de production.
- Aucune release signée, aucun bundle AAB et aucun pipeline de publication Play Store ne sont fournis ; il faudra créer un keystore de release conservé hors dépôt, configurer la signature et renseigner la fiche de confidentialité du store.
- Le jeu cible Android 8.0 (API 26) et les versions ultérieures, avec compilation et ciblage API 36. Il est validé sur un émulateur API 36 en CI, mais n'a pas fait l'objet d'une campagne de tests sur une matrice d'appareils physiques et de surcouches constructeurs (Samsung, Xiaomi, etc.).
- L'expérience est tactile et verrouillée en paysage (`sensorLandscape`) : pas de mode portrait, pas de manette ni de prise en charge clavier, et aucun test d'ergonomie sur écrans pliables ou tablettes.

### Contenu et game design

- Une seule campagne scénarisée de 8 opérations est incluse ; il n'y a ni campagne supplémentaire, ni éditeur de niveaux, ni contenu téléchargeable. La rejouabilité repose sur les graines, les objectifs et les paramètres d'escarmouche.
- Le générateur procédural produit 3 biomes, 4 objectifs, 2 factions et jusqu'à 14 hostiles. Il garantit la connectivité et la jouabilité des cartes, mais ne cherche pas à produire des mises en scène narratives ou des cartes uniques à la main.
- L'escarmouche se limite à 2–4 opérateurs et à une seule sauvegarde de campagne locale : pas de sauvegarde de plusieurs escarmouches en cours, pas de classement et pas de progression méta persistante hors campagne.
- L'IA est une IA tactique heuristique, déterministe et sans triche, suffisante pour rendre chaque tour intéressant ; elle n'apprend pas entre les parties et ne s'adapte pas statistiquement au style du joueur.
- Le jeu est strictement solo et hors-ligne : pas de multijoueur, pas de coopération, pas de tour par tour asynchrone et aucun service en ligne.

### Sauvegarde et données

- La progression tient dans une unique sauvegarde `SharedPreferences` au format JSON v1, stockée dans le bac à sable de l'application. Il n'y a ni sauvegarde cloud, ni synchronisation multi-appareils, ni export/import de sauvegarde.
- Désinstaller l'application ou effacer ses données supprime la campagne ; aucune corbeille ni restauration automatique n'est prévue.
- La sauvegarde locale n'est pas chiffrée au niveau applicatif : elle est protégée par l'isolation du système Android, ce qui la rend lisible sur un appareil rooté ou via `run-as` sur la build de debug. Le codec valide la version, les types et les bornes pour éviter les plantages sur données corrompues, sans garantir l'intégrité cryptographique.
- Le format de sauvegarde est versionné mais aucune migration automatique entre versions futures n'est encore implémentée ; une évolution du format devra prévoir une conversion explicite.

### Interface et accessibilité

- L'interface est exclusivement en français et les textes sont pour l'essentiel intégrés au code Kotlin ; ils ne sont pas encore externalisés dans `strings.xml`. L'architecture permet l'internationalisation, mais aucune traduction n'est fournie à ce jour.
- Il n'y a ni musique, ni bruitages, ni doublage : l'ambiance repose uniquement sur la direction artistique, la palette sombre, les effets visuels et les textes.
- L'accessibilité est limitée au confort visuel de base (contrastes, cibles tactiles généreuses, taille de texte lisible) : pas de mode daltonisme dédié, pas de remappage des commandes, pas de retour haptique avancé ni d'audiodescription.
- Aucun tutoriel interactif séparé n'est proposé ; la prise en main s'appuie sur le briefing de mission et les indications contextuelles de l'interface de bataille.

### Qualité, tests et performance

- La couverture automatisée comprend 121 tests unitaires `:core`, 4 tests d'intégration de campagne, 8 tests unitaires `:app`, 2 parcours E2E instrumentés et 11 mutants ciblés. Les tests de mutation ne couvrent qu'un échantillon volontaire du moteur, pas l'ensemble du code.
- Les E2E tournent sur un émulateur API 36 sans interface et couvrent deux parcours critiques (campagne et escarmouche), pas chaque écran ni chaque objectif de mission. Sur cet environnement, les clics sont appliqués directement aux vues afin d'éviter que SystemUI (barre des tâches, volet) ne capte l'injection tactile ; l'ergonomie réelle des gestes et la précision tactile ne sont donc pas validées par la CI.
- Aucun test de performance, de consommation batterie, de mémoire ou de tenue sur session longue (plusieurs heures) n'est automatisé ; le jeu n'a pas été profilé sur une large gamme d'appareils bas de gamme.
- Le contrôle qualité continu repose sur la CI, le lint, les tests et CodeQL ; aucun audit de sécurité externe ni test d'intrusion n'a été réalisé.

### Sécurité et vie privée

- L'APK de debug est débuggable et auto-signé : il expose davantage de surface de diagnostic qu'une build de release et ne doit pas être utilisé pour une diffusion publique.
- Aucune donnée n'est collectée ou transmise et aucune permission Android n'est demandée ; en contrepartie, il n'existe ni compte, ni télémétrie, ni mécanisme de secours ou de restauration à distance en cas de perte de l'appareil.
- Les protections contre la triche ne sont pas un objectif de cette version solo hors-ligne ; la sauvegarde locale peut être modifiée par un utilisateur disposant d'un accès privilégié à l'appareil.

## Licence

MIT — voir [LICENSE](LICENSE).
