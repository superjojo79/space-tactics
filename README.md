# Space Tactics

Jeu Android de tactique au tour par tour en paysage, dans l'esprit de XCOM : couverture destructible, camouflage, IA ennemie opportuniste, trois campagnes jouables par faction, base évolutive, recherche scientifique et mode escarmouche entièrement paramétrable.

L'univers est sombre et cohérent : l'humanité tient quelques colonies au bord du gouffre autour de l'Arche orbitale, l'Essaim du Voile pullule dans les ruches et la Légion Cendrée, faction humaine renégate, vend ses canons au plus offrant. Prenez la tête de l'Arche humaine, de l'Essaim du Voile ou de la Légion Cendrée : chaque faction a sa propre campagne de 8 opérations, ses 4 classes, son arbre de 10 technologies, sa doctrine et ses ressources de départ.

Interface intégralement en français, jeu hors-ligne, sans publicité, sans traqueur et sans aucune permission Android.

![Menu principal](docs/screenshots/menu.png)
![Bataille tactique](docs/screenshots/battle.png)
![Tutoriel et légende](docs/screenshots/guide.png)
![Tir animé sur le plateau](docs/screenshots/shot.png)

## Résumé de la version 1.2.0

Cette mise à jour rend le jeu plus clair à prendre en main et plus lisible en combat : on comprend ce que fait chaque action, chaque achat et chaque ressource, et chaque tir se voit sur le plateau. Les sauvegardes de la version 1.1.0 sont conservées telles quelles.

- **Un tutoriel et une légende complets** : l'écran « TUTORIEL & LÉGENDE » du menu principal, rouvert en un appui par le bouton « ? AIDE » pendant une bataille, réunit six fiches : « Objectif et déroulement », « Légende du plateau », « Actions de combat », « Base, ressources et achats », « Campagne et escarmouche » et « Conseils tactiques ».
- **Des actions de combat expliquées** : la barre d'action sous le plateau devient six grandes tuiles (TIRER, capacité de classe, ALERTE, À COUVERT, CAMOUFLAGE, PASSER). Chaque tuile annonce son effet chiffré, ou la raison exacte pour laquelle elle est indisponible (déjà tiré ce tour, plus de PA, action terminée, tour ennemi, en vue adverse, impossible de se cacher…).
- **Des tirs que l'on voit** : chaque tir, allié comme ennemi, est joué sur le plateau (trait de tir, flash de bouche, impact) avec son résultat affiché en clair : RATÉ, BOUCLIER, ÉLIMINÉ, CRITIQUE, points de vie perdus, relais détruit.
- **Des achats sans ambiguïté** : la base explique à quoi sert chaque ressource (CR, AL, XE, SC) et affiche, pour chaque module, le niveau actuel, le niveau suivant, le coût et la raison d'un éventuel blocage ; la recherche indique l'effet actif, la technologie à débloquer ou la science manquante ; l'escouade présente le rôle des classes recrutables avant l'engagement.
- **Une sélection plus directe** : un appui sur un opérateur le sélectionne immédiatement, et la tuile TIRER (ou la capacité) arme le ciblage puis devient ANNULER pour en sortir.

## Résumé de la version 1.1.0

Cette mise à jour transforme Space Tactics en trois campagnes distinctes dans un même univers sombre. Choisissez votre camp, développez votre base et imposez votre doctrine au système.

- **Trois campagnes complètes** : Arche humaine, Essaim du Voile ou Légion Cendrée. Chacune propose 8 opérations, 4 classes jouables, 10 technologies, une base et un laboratoire à son nom, une doctrine propre et sa fin scénarisée.
- **Trois façons de jouer** : l'Arche humaine est polyvalente et équilibrée. L'Essaim du Voile privilégie la science et le xénon : en Recrue et en Vétéran, il peut financer une technologie racine dès le départ. La Légion Cendrée accumule crédits et alliages, mais doit gagner une première mission avant sa première recherche. En Recrue, l'Arche humaine peut aussi financer sa technologie racine la moins chère immédiatement.
- **De nouveaux adversaires** : les forces de l'Arche humaine peuvent désormais être combattues, avec cinq archétypes humains inédits. Chaque faction adverse possède son propre boss : Colosse du Voile, Goliath de l'Arche ou Seigneur des Cendres, un commandant lourd équipé de grenades.
- **Un arsenal élargi** : 12 classes jouables, 30 technologies et 14 archétypes ennemis répartis sur 3 factions. Chaque escouade ne recrute que les classes de sa faction et ne recherche que ses propres technologies.
- **Escarmouche enrichie** : choisissez l'Arche humaine, l'Essaim du Voile ou la Légion Cendrée comme faction ennemie.
- **Sauvegardes conservées** : les parties de la version 1.0.0 sont converties automatiquement au chargement.

## Sommaire

- [Résumé de la version 1.2.0](#résumé-de-la-version-120)
- [Résumé de la version 1.1.0](#résumé-de-la-version-110)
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

### Trois campagnes par faction

- 3 campagnes jouables et indépendantes, sélectionnables à la création : Arche humaine, Essaim du Voile, Légion Cendrée.
- 8 missions scénarisées par campagne, soit 24 opérations, réparties en 3 chapitres propres à chaque faction (des stations orbitales aux ruches, en passant par les colonies).
- 4 types d'objectifs : élimination, sabotage de relais, extraction après piratage d'un terminal, survie en siège.
- 3 biomes générés procéduralement : station orbitale, colonie, ruche xénobiotique.
- 3 difficultés (Recrue, Vétéran, Cauchemar) qui modulent ressources de départ, nombre d'hostiles et puissance ennemie.
- 3 factions adverses : Arche humaine (soldats, lourds, snipers, ombres et commandant Goliath), Essaim du Voile (créatures, troupes du vide et Colosse) et Légion Cendrée (mercenaires, lourds, snipers et Seigneur des Cendres). Une campagne n'oppose jamais une faction à elle-même.
- 14 archétypes ennemis, dont un boss propre à chaque faction — Colosse du Voile, Goliath de l'Arche ou Seigneur des Cendres — pouvant apparaître en unique par mission, et des unités furtives camouflées (Spectre, Ombre de l'Arche).
- Rapport de mission détaillé par opérateur (survie, éliminations, XP, montée de niveau).
- En cas de défaite, l'escouade est conservée et l'assaut suivant bénéficie d'un renseignement affiné (un hostile en moins, nouveau terrain).
- Sauvegarde automatique après chaque bataille et chaque action de base ; fin de campagne et rapport de victoire propres à chaque faction.

### Base, ressources et développement

- 4 ressources : crédits (CR), alliages (AL), xénon (XE), science (SC). Leur répartition de départ et les récompenses de mission changent selon la faction.
- 4 modules de base améliorables sur 3 niveaux : Quartier général, Caserne, Atelier, Laboratoire, avec un nom d'installation propre à chaque faction (Arche orbitale, Ruche-mère, Forge des Cendres, etc.).
  - Le QG plafonne le niveau des autres modules et augmente les récompenses de mission de 10 % par niveau au-delà du premier.
  - La Caserne augmente la capacité de l'escouade (4, 6 puis 8 opérateurs).
  - L'Atelier améliore les armes et protections de toute l'escouade (+1 dégât à distance et +1 armure par niveau au-delà du premier).
  - Le Laboratoire augmente la science gagnée de 25 % par niveau au-delà du premier.
- 3 arbres de 10 technologies (30 au total), un par faction, aux effets concrets en bataille : dégâts, visée, armure, PV, mobilité, soin, grenades, bouclier adaptatif, ciblage distribué, récompenses. Une campagne ne peut rechercher que les technologies de sa faction.
- Recrutement d'opérateurs dans les 4 classes de sa faction (12 classes jouables au total), avec des noms et des fiches de stats propres à chaque faction.
- Sélection de l'escouade déployée depuis l'onglet Escouade : jusqu'à 4 opérateurs choisis dans l'ordre pour partir en mission ; l'escouade affichée indique l'ordre de déploiement et la complétion éventuelle avec les meilleurs opérateurs restants. Une sélection vide (ou un bouton « sélection automatique ») déploie les 4 meilleurs ; la sélection est enregistrée avec la campagne (sauvegardes v1 et v2 existantes compatibles).
- Progression des opérateurs par XP : éliminations et victoires font monter les niveaux et les statistiques.

### Bataille tactique

- Plateau en Canvas custom, lisible en paysage sur téléphone et tablette.
- Couverture partielle (+20 défense) et totale (+35), postures accroupi (+20), camouflage, vue en alerte (Overwatch, −10 au tir).
- 12 classes jouables, 4 par faction, chacune avec une capacité active :
  - Arche humaine : Assaut (grenade frag), Tireur (Visée stable), Technicien (Nano-réparation), Éclaireur (Marquage).
  - Essaim du Voile : Ravageur (grenade frag), Cracheur (Visée stable), Tisseur (Nano-réparation), Traqueur (Marquage).
  - Légion Cendrée : Briseur (grenade frag), Longue-vue (Visée stable), Sapeur (Nano-réparation), Pillard (Marquage).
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
- Comportements spécialisés : sabotage des relais, grenade de zone des trois boss (Colosse du Voile, Goliath de l'Arche, Seigneur des Cendres) avec rayon réel et exclusion des zones incluant un allié, Spectre ou Ombre blessée qui se cache, Overwatch quand la couverture est suffisante, posture accroupie sous 35 % de PV.
- Priorisation des rôles de soutien et de désignation, y compris les classes xeno et cendrées (Tisseur, Sapeur, Traqueur, Pillard).
- Aucune triche : l'IA utilise les mêmes règles de portée, de couverture et de ligne de vue que le joueur.
- Déterministe pour une graine donnée, ce qui rend les parties reproductibles et testables.

### Ergonomie et aide en jeu

- Mode paysage verrouillé, plein écran immersif, thème sombre spatial à fort contraste.
- Écran de création de campagne compact : 3 cartes de faction (doctrine, atouts, base et laboratoire), 3 difficultés avec ressources de départ affichées, champ graine.
- Écran TUTORIEL & LÉGENDE accessible depuis le menu, en six sections : « Objectif et déroulement », « Légende du plateau », « Actions de combat », « Base, ressources et achats », « Campagne et escarmouche » et « Conseils tactiques ». Le bouton « ? AIDE » rouvre cette fiche en superposition pendant la bataille.
- Barre d'action en six tuiles sous le plateau (TIRER, capacité de classe, ALERTE, À COUVERT, CAMOUFLAGE, PASSER) : chaque tuile affiche l'effet chiffré de l'action et, si elle est indisponible, la raison exacte du blocage.
- Fiche d'unité permanente (PV, armure, visée, mobilité, niveau, arme, capacité), panneau REPÈRES DE COMBAT et journal de combat ; un appui sélectionne directement l'opérateur, le mode ciblage s'arme et s'annule avec la même tuile.
- Tirs animés sur le plateau : trait de tir, flash de bouche, onde d'impact et libellé de résultat (RATÉ, BOUCLIER, ÉLIMINÉ, CRITIQUE, dégâts, relais détruit), pour les opérateurs comme pour les hostiles.
- Explications dans les écrans de gestion : panneau COMPRENDRE LES RESSOURCES, cartes de modules avec niveau actuel, niveau suivant, coût et raison de blocage, statut détaillé sur chaque technologie, rôle des classes recrutables et profil des opérateurs.
- Cibles tactiles généreuses, textes lisibles, aucune dépendance à une résolution précise.
- Aucune permission, aucun compte, aucune connexion réseau : le jeu fonctionne en avion.
- Sauvegarde locale versionnée (v2) avec migration automatique des sauvegardes v1 et validation défensive à la lecture ; le champ optionnel `selectedSquad` est ignoré sans erreur par les anciennes sauvegardes.
- Bataille en cours sauvegardée et restaurée : un instantané JSON versionné de l'état de bataille (campagne ou escarmouche), du générateur aléatoire et du contexte de mission est écrit après chaque action, en fin de tour, dans `onStop` et `onSaveInstanceState`, puis restauré au redémarrage de l'activité (mort du processus ou recréation) ; il est effacé à la victoire, la défaite, l'abandon ou le retour au menu. L'écran courant, l'onglet du QG, la configuration d'escarmouche et le rapport affiché survivent aussi à une recréation via `onSaveInstanceState`. Les scénarios E2E ignorent et purgent toute sauvegarde de bataille.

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
| Visée stable | +25 au tir suivant, relais compris, puis consommé (touché ou manqué) |
| Marquage | +20 au tir (plus bonus de doctrine) pendant 2 rounds |
| Grenade frag | Portée 5, rayon 1 (3×3) ou 2 (5×5) après recherche ; 4 dégâts + bonus de doctrine ; armure −1 ; touche toutes les unités vivantes sauf le lanceur, alliés compris ; détruit le décor ; pas de ligne de vue |
| Baril explosif | Explose au contact des dégâts, rayon 2, dégâts aux unités, au décor et aux relais, chaînes plafonnées |
| Bornes de toucher | Toujours entre 5 % et 95 % |
| Victoire SABOTAGE | Tous les relais détruits (au moins un relais présent) |
| Victoire EXTRACTION | Terminal piraté, puis toute l'escouade vivante dans la zone d'extraction |
| Victoire SURVIVE | Tenir le nombre de rounds indiqué |
| Victoire ÉLIMINATION | Tous les hostiles à terre |

Les valeurs chiffrées sont centralisées dans `BattleEngine.kt`, `UnitCatalog.kt` et `CampaignEngine.kt`, puis verrouillées par les tests unitaires et les tests de mutation.

## Campagne, base et recherche

Lors de la création d'une campagne, choisissez une faction, une difficulté et éventuellement une graine. Chaque campagne possède son propre chapitre, ses missions, ses adversaires, ses classes, ses technologies et sa fin scénarisée. Chaque mission tire une graine dérivée de la graine de campagne, de l'index de mission et du nombre de tentatives : le terrain change après une défaite, tout en restant rejouable si la graine de campagne est conservée.

![Création de campagne par faction](docs/screenshots/setup_factions.png)

#### Arche humaine — « Protocole Arkhé »

Polyvalence, blindage et logistique. L'Arche tient la ligne face à l'Essaim et à la Légion. C'est la campagne historique, avec un arbre technologique équilibré et un laboratoire tourné vers la science.

| # | Mission | Objectif | Biome | Adversaire | Difficulté de base |
|---|---|---|---|---|---|
| 1 | Le signal fantôme | Élimination | Station | Essaim du Voile | Faible |
| 2 | Cendres de K-17 | Sabotage | Colonie | Essaim du Voile | Modérée |
| 3 | Relais Occam | Extraction | Station | Essaim du Voile | Modérée |
| 4 | Sept nuits de siège | Survie | Colonie | Essaim du Voile | Élevée |
| 5 | Les chiens de Mars | Élimination | Colonie | Légion Cendrée | Élevée |
| 6 | Trahison en orbite | Sabotage | Station | Légion Cendrée | Très élevée |
| 7 | La gueule de la Ruche | Extraction | Ruche | Essaim du Voile | Critique |
| 8 | L'aube noire | Élimination | Ruche | Essaim du Voile | Apocalyptique |

Classes : Assaut, Tireur, Technicien, Éclaireur. Fin : l'aube noire est repoussée et le système est sauvé.

#### Essaim du Voile — « Instinct de la Ruche »

Voracité, mobilité et régénération. Le Voile pullule de xénon et de science, mais manque de crédits. Plus mobile et plus fragile que l'Arche, il mise sur les crocs, les spores et la symbiose adaptative.

| # | Mission | Objectif | Biome | Adversaire | Difficulté de base |
|---|---|---|---|---|---|
| 1 | La première faim | Élimination | Ruche | Légion Cendrée | Faible |
| 2 | Les moissonneurs | Sabotage | Colonie | Légion Cendrée | Modérée |
| 3 | Le couvoir assiégé | Survie | Ruche | Arche humaine | Modérée |
| 4 | Sang sur les étoiles | Extraction | Station | Arche humaine | Élevée |
| 5 | Les briseurs de l'Arche | Élimination | Colonie | Arche humaine | Élevée |
| 6 | La citadelle tombée | Sabotage | Station | Arche humaine | Très élevée |
| 7 | La faucheuse cendrée | Extraction | Station | Légion Cendrée | Critique |
| 8 | L'ère du silence | Élimination | Ruche | Légion Cendrée | Apocalyptique |

Classes : Ravageur, Cracheur, Tisseur, Traqueur. Fin : le silence règne sur le système.

#### Légion Cendrée — « Doctrine des Cendres »

Blindage, feu nourri et contrats. La Légion roule sur les crédits et les alliages, mais la science se paie cher. Ses Briseurs et Longues-vues frappent fort et tiennent la ligne, tandis que ses Sapeurs et Pillards soutiennent l'avance.

| # | Mission | Objectif | Biome | Adversaire | Difficulté de base |
|---|---|---|---|---|---|
| 1 | Contrat de nettoyage | Élimination | Colonie | Essaim du Voile | Faible |
| 2 | Les puits de xénon | Sabotage | Colonie | Essaim du Voile | Modérée |
| 3 | Convoi sous le feu | Extraction | Station | Essaim du Voile | Modérée |
| 4 | Le contrat trahi | Survie | Station | Arche humaine | Élevée |
| 5 | Les chiens de l'Arche | Élimination | Colonie | Arche humaine | Élevée |
| 6 | Le quartier général tombe | Sabotage | Station | Arche humaine | Très élevée |
| 7 | La ruche en feu | Extraction | Ruche | Essaim du Voile | Critique |
| 8 | Le dernier contrat | Élimination | Ruche | Essaim du Voile | Apocalyptique |

Classes : Briseur, Longue-vue, Sapeur, Pillard. Fin : le dernier contrat est signé.

### Ressources de départ

| Faction | Recrue (CR / AL / XE / SC) | Vétéran (CR / AL / XE / SC) | Cauchemar (CR / AL / XE / SC) |
|---|---|---|---|
| Arche humaine | 220 / 90 / 25 / 8 | 180 / 70 / 20 / 6 | 150 / 60 / 15 / 4 |
| Essaim du Voile | 200 / 70 / 35 / 10 | 160 / 55 / 30 / 8 | 130 / 45 / 25 / 6 |
| Légion Cendrée | 230 / 100 / 15 / 5 | 190 / 80 / 12 / 4 | 160 / 70 / 10 / 3 |

### Modules de base

| Module | Coût niveau 2 (CR / AL / XE) | Coût niveau 3 (CR / AL / XE) | Effet |
|---|---|---|---|
| Quartier général | 140 / 50 / 15 | 260 / 100 / 50 | Autorise le niveau supérieur des autres modules ; +10 % de récompenses de mission par niveau au-delà du premier |
| Caserne | 110 / 40 / 10 | 220 / 90 / 40 | Capacité d'escouade 4 → 6 → 8 |
| Atelier | 130 / 60 / 20 | 250 / 120 / 55 | +1 dégât à distance et +1 armure par niveau au-delà du premier |
| Laboratoire | 120 / 35 / 15 | 240 / 80 / 45 | +25 % de science gagnée par niveau au-delà du premier |

### Technologies

Chaque faction dispose de son propre arbre de 10 technologies. Les prérequis et les effets suivent la même grammaire (trois racines, branches visée/soin/ciblage, armure/bouclier, mobilité/grenades et récompenses), mais les identifiants, les coûts et les noms sont propres à la faction. Une technologie étrangère est refusée par le moteur et jamais proposée dans l'interface.

#### Arche humaine

| Technologie | Effet | Prérequis |
|---|---|---|
| Balistique avancée | +1 dégât à distance | — |
| Optiques prédictives | +8 visée | Balistique avancée |
| Alliages réactifs | +1 armure | — |
| Blindage réactif | +3 PV max, +1 armure | Alliages réactifs |
| Fluides cinétiques | +1 mobilité | — |
| Nano-réparation | +3 au soin | Optiques prédictives |
| Explosifs à plasma | Rayon de grenade +1, dégâts +1 | Fluides cinétiques |
| Bouclier adaptatif | Absorbe jusqu'à 2 dégâts du premier coup reçu par unité et par bataille (le surplus éventuel passe) | Alliages réactifs |
| Ciblage distribué | +15 visée en Overwatch, +8 au bonus de Marquage | Optiques prédictives |
| Logistique orbitale | +15 % de récompenses | Balistique avancée |

#### Essaim du Voile

| Technologie | Effet | Prérequis |
|---|---|---|
| Chitine durcie | +1 armure | — |
| Crocs acérés | +1 dégât à distance | — |
| Yeux composés | +8 visée | Crocs acérés |
| Instinct grégaire | +1 mobilité | — |
| Régénération cellulaire | +3 au soin | Yeux composés |
| Spores explosives | Rayon de grenade +1, dégâts +1 | Instinct grégaire |
| Carapace réactive | +3 PV max, +1 armure | Chitine durcie |
| Symbiose adaptative | Absorbe jusqu'à 2 dégâts du premier coup reçu par unité et par bataille (le surplus éventuel passe) | Chitine durcie |
| Esprit de ruche | +15 visée en Overwatch, +8 au bonus de Marquage | Yeux composés |
| Moisson du Voile | +15 % de récompenses | Crocs acérés |

#### Légion Cendrée

| Technologie | Effet | Prérequis |
|---|---|---|
| Plaques de blindage | +1 armure | — |
| Munitions perforantes | +1 dégât à distance | — |
| Viseurs de campagne | +8 visée | Munitions perforantes |
| Exosquelette de siège | +1 mobilité | — |
| Charges thermobariques | Rayon de grenade +1, dégâts +1 | Exosquelette de siège |
| Retranchement lourd | +3 PV max, +1 armure | Plaques de blindage |
| Égide cendrée | Absorbe jusqu'à 2 dégâts du premier coup reçu par unité et par bataille (le surplus éventuel passe) | Plaques de blindage |
| Discipline de fer | +15 visée en Overwatch, +8 au bonus de Marquage | Viseurs de campagne |
| Contrats de guerre | +15 % de récompenses | Munitions perforantes |
| Ateliers de campagne | +3 au soin | Exosquelette de siège |

Écrans de la campagne de l'Essaim du Voile :

![Quartier général de l'Essaim du Voile](docs/screenshots/base_void.png)
![Recherche de l'Essaim du Voile](docs/screenshots/research_void.png)
![Escouade de l'Essaim du Voile](docs/screenshots/squad_void.png)

![Base et opérations](docs/screenshots/base.png)
![Recherche scientifique](docs/screenshots/research.png)
![Escouade humaine](docs/screenshots/squad.png)
![Briefing de mission](docs/screenshots/briefing.png)
![Aide de combat en superposition](docs/screenshots/battle_guide.png)

## Escarmouche et générateur procédural

Le mode escarmouche est un laboratoire de bataille libre. Il se paramètre avant lancement :

![Configuration d'escarmouche](docs/screenshots/skirmish.png)

- objectif : élimination, sabotage, extraction ou survie ;
- biome : station, colonie ou ruche ;
- faction ennemie : Arche humaine (hostiles humains), Essaim du Voile ou Légion Cendrée ; l'escouade de l'escarmouche reste une escouade humaine de l'Arche (Assaut, Tireur, Technicien, Éclaireur) ;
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
- des Spectres et Ombres de l'Arche camouflés uniquement quand l'archétype le prévoit ;
- un unique boss propre à la faction — Colosse du Voile, Goliath de l'Arche ou Seigneur des Cendres — au maximum par mission, jamais promu élite ;
- une composition adaptée à la faction adverse choisie, sans jamais mélanger les archétypes de factions différentes.

Deux parties avec la même graine sont identiques ; deux graines différentes produisent un terrain, des hostiles et un briefing différents.

![Grenade et zone d'effet](docs/screenshots/grenade.png)

## Commandes

Interface tactile, pensée pour être jouée à deux mains en paysage.

| Action | Geste |
|---|---|
| Sélectionner une unité | Appui sur l'opérateur sur le plateau ou sur son marqueur ; la fiche de droite affiche ses caractéristiques |
| Déplacer | Appui sur une case accessible en surbrillance (1 PA par déplacement, 2 PA par tour) |
| Attaquer | Tuile TIRER, puis appui sur un hostile cerclé avec son pourcentage ; la même tuile devient ANNULER pour désarmer le ciblage |
| Capacité de classe | Tuile de capacité (GRENADE, TIR CALIBRÉ, NANO-RÉPARATION, MARQUAGE) puis appui sur la cible ; second appui pour confirmer une zone |
| Alerte (Overwatch) | Tuile ALERTE (exige de ne pas avoir déjà tiré) |
| Se mettre à couvert | Tuile À COUVERT (+20 défense, termine l'unité) |
| Se camoufler | Tuile CAMOUFLAGE (impossible si un hostile est en vue à 8 cases ou moins) |
| Passer l'unité | Tuile PASSER |
| Finir le tour | Bouton FIN DE TOUR ; l'IA joue ensuite ses actions |
| Consulter l'aide | Bouton « ? AIDE » au-dessus du plateau, ou « TUTORIEL & LÉGENDE » depuis le menu principal |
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
│   ├── src/main/java/com/spacetactics/app/
│   │   ├── MainActivity.kt            # cycle de vie, navigation, persistance, état d'instance
│   │   ├── data/CampaignStore.kt      # codec JSON v2, migration v1 + SharedPreferences
│   │   ├── data/BattleStore.kt        # instantané JSON de bataille en cours + SharedPreferences
│   │   └── ui/
│   │       ├── screens/               # menu, guide, QG et onglets, briefing, escarmouche, rapports
│   │       ├── BattleScreen.kt        # coordinateur moteur/carte, modes et boucle ennemie
│   │       ├── battle/                # ActionTile, BattleHud, BattleOverlays
│   │       ├── TacticalMapView.kt     # coordinateur Canvas, animations et libellés en cache
│   │       ├── map/                   # renderers tuiles, objectifs, unités, cibles et tirs
│   │       ├── UiKit.kt
│   │       └── GuideUi.kt
│   └── src/main/res/values/strings.xml # textes d'interface de :app, sections et préfixes par écran
├── scripts/mutation-test.py           # tests de mutation ciblés sur :core
├── docs/                              # architecture et game design
└── .github/workflows/                 # CI, sécurité, Dependabot
```

Principes directeurs :

- Toute la logique de jeu vit dans `:core`, testable sur JVM sans émulateur.
- `:app` ne fait que de la présentation et de la persistance ; aucun calcul de règle n'y est dupliqué. Chaque tir résolu ajoute un `ShotEvent` dans `:core` (tireur, cible, touche, critique, dégâts, bouclier, élimination, objectif). `consumeShotEvents()` fournit toute la file dans l'ordre chronologique et l'interface enchaîne les animations sur le plateau, y compris plusieurs Overwatch pendant un même déplacement.
- `MainActivity` reste concentrée sur le cycle de vie, la navigation, la persistance et l'état d'instance. Les écrans sont des classes dédiées dans `ui/screens/`, les composants de combat dans `ui/battle/` et les renderers Canvas dans `ui/map/`.
- Les renderers de `TacticalMapView` ne lisent aucune ressource dans `onDraw()` : les libellés sont mis en cache par la vue, les dégradés et pointillés aussi, et les `RectF`/tampons sont réutilisés.
- Tous les textes d'interface de `:app` sont externalisés dans `app/src/main/res/values/strings.xml` (sections commentées et préfixes `app_`, `menu_`, `setup_`, `base_`, `briefing_`, `skirmish_`, `report_`, `battle_`, `guide_`, `common_`). Les messages de `:core`, les clés de persistance et les tags E2E ne sont pas déplacés.
- Le guide « TUTORIEL & LÉGENDE » est construit par `GuideUi.kt` et partagé entre l'écran du menu et l'aide en bataille.
- L'état de bataille est une structure de données sérialisable et déterministe pour une graine donnée.
- Le codec de sauvegarde est versionné (v2), valide la faction, les classes du roster et les technologies de la faction, borne les valeurs numériques et rejette les données corrompues sans planter ; une sauvegarde v1 sans faction est migrée automatiquement vers l'Arche humaine. Le champ optionnel `selectedSquad` (ids de roster ordonnés, max 4) est ignoré s'il manque, filtré et dédoublonné à la lecture.
- La sauvegarde de bataille (`BattleSaveCodec`, version 1) sérialise entièrement `BattleState` dans `:app`, la position du RNG déterministe et le contexte de mission ; `:core` reste Kotlin/JVM pur et n'expose que `rngState()` et le constructeur `BattleEngine(state, restoredRngState, enemyActions)`.
- `Unit` et `Objective` sont des entités mutables possédées par `BattleState` : `BattleEngine` les mute en place (y compris `kills`, `hp` et `destroyed`), sans copie/remplacement. Le cycle `core.battle` ↔ `core.ai` est coupé par l'interface `EnemyActionProvider` ; l'IA concrète est injectée via `EnemyAi.createEngine(...)` ou le paramètre `enemyActions`.
- La densité de l'interface provient du `Context` appelant (`Context.roundedBg(...)`), jamais de `Resources.getSystem()`.

Voir [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) et [docs/GAME_DESIGN.md](docs/GAME_DESIGN.md) pour les détails.

## Compiler et installer

### Prérequis

- JDK 17 ou supérieur (le projet est développé et testé sur JDK 25 et Java 21 en CI).
- Android SDK avec API 37.0 (compilation) et build-tools 36.
- Gradle n'est pas nécessaire : le wrapper 9.9.4 est fourni.

Le wrapper utilise la version de Gradle 9.9.4, le plugin Android Gradle 9.5.3 et Kotlin 2.4.21 (version plafonnée en attendant que l'analyse CodeQL prenne en charge Kotlin 2.4.30 et supérieures). Définir `ANDROID_HOME` ou créer `local.properties` avec `sdk.dir=...`.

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
| Unitaires `:core` | Règles de bataille, couverture, tirs, overwatch et bonus de doctrine joueur, camouflage, capacités, bouclier adaptatif à absorption partielle, grenades (rayon, dégâts, doctrine joueur uniquement, décor et relais, friendly fire), explosions en chaîne, nano-réparation, file de tirs de réaction, objectifs, interactions réservées aux opérateurs, helpers de consultation (portées, rayon/dégâts, marquage, réparation) alignés sur les actions effectives, aperçu de mission sans génération, génération, IA (dont commandant et ombre humains, boss cendré, défense SABOTAGE, exclusion des alliés), campagnes des 3 factions, arbres technologiques, doctrines, recrutement, économie, sélection de l'escouade déployable, instantané et restauration du RNG | 171 tests |
| Intégration `:core` | Parcours complet des 8 missions de l'Arche avec génération et IA réelles, parcours complet des campagnes Essaim du Voile et Légion Cendrée, reprise après défaite, effet des améliorations et recherches, escarmouche paramétrée | 5 tests |
| Unitaires `:app` | Codec de sauvegarde JSON de campagne : aller-retour des 3 factions, version, migration v1, faction ou roster étrangers rejetés, recherches filtrées, sélection d'escouade rétrocompatible, données invalides, bornage, collisions d'identifiants. Codec de sauvegarde de bataille : aller-retour campagne et escarmouche, restauration du RNG, rejets défensifs. Géométrie de la grille du plateau | 27 tests |
| Instrumentés E2E `:app` | Parcours campagne humaine complet (menu → tutoriel & légende → QG → onglets → briefing → bataille → aide de combat → ciblage → tour ennemi → abandon → persistance), parcours des campagnes Essaim du Voile et Légion Cendrée (sélection de faction → arbre de recherche propre → classe propre → persistance), lancement/abandon d'escarmouche, extraction de bout en bout sur le plateau réel (`onCellTap` : piratage du terminal, sabotage du relais via `btn_interact`, zone d'extraction, victoire) et combat ÉLIMINATION sur le plateau réel (sélection d'unité, déplacement, `btn_attack`, choix de la cible, victoire) | 6 tests |
| Mutation `:core` | 38 régressions volontaires sur couverts, visée, camouflage (portée de tir caché et détection), friendly fire, crédit des éliminations, file de tirs, nano-réparation (montant et bonus de doctrine), grenades, explosions, marquage (bonus de base et doctrine réservée au joueur), XP, coûts, caserne, génération et aperçu (effectifs, objectifs, tours de Survie), boss, doctrine (bonus d'alerte joueur, rayon et dégâts de grenade joueur uniquement, décor/relais), bouclier adaptatif, recrutement par faction, interaction d'objectif réservée aux opérateurs, IA défensive SABOTAGE (relais direct et barils en chaîne) et exclusion des alliés | 38 mutants |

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
- Dependabot pour Gradle et GitHub Actions (alertes de vulnérabilités, mises à jour de sécurité et pull requests hebdomadaires).

Mesures de sécurité appliquées :

- aucune permission Android déclarée, aucun accès réseau, `usesCleartextTraffic="false"` ;
- sauvegardes et extraction de données désactivées (`allowBackup="false"`) ;
- validation de la faction, des classes et des technologies lors du chargement d'une sauvegarde, sans exécution de code ni requête réseau ;
- aucune donnée personnelle collectée ou transmise ;
- minification R8 et réduction des ressources en release ;
- lecture défensive de la sauvegarde locale (validation de version, de faction, de types et de bornes) ;
- workflows à permissions minimales (`contents: read`), actions épinglées par SHA de commit (épinglage obligatoire au niveau du dépôt), credentials non persistés ;
- actions restreintes aux actions GitHub, aux éditeurs vérifiés et à trois exceptions listées (`android-actions/setup-android`, `gradle/actions`, `reactivecircus/android-emulator-runner`), jeton `GITHUB_TOKEN` en lecture seule par défaut ;
- analyse CodeQL et validation du wrapper Gradle ;
- alertes Dependabot, mises à jour de sécurité automatiques et secret scanning avec protection contre les push de secrets ;
- signalement privé des vulnérabilités activé et règle de protection de `main` (suppression et force push interdits, statuts CI et CodeQL requis pour fusionner une pull request, dérogation pour le rôle administrateur afin de permettre les poussées directes du mainteneur).

Voir [SECURITY.md](SECURITY.md) et [PRIVACY.md](PRIVACY.md).

## Limites connues

Cette version 1.2.0 ajoute le tutoriel et la légende, les explications d'actions et d'achats, la barre d'action en tuiles et les tirs animés ; elle reste complète et jouable de bout en bout, mais demeure un jalon perfectible : les limites ci-dessous sont connues et assumées.

### Distribution et plateforme

- L'APK fourni est un APK de debug auto-signé (`com.spacetactics.app.debug`), débuggable et destiné aux tests ou à l'installation directe. Il ne doit pas être distribué comme build de production.
- Aucune release signée, aucun bundle AAB et aucun pipeline de publication Play Store ne sont fournis ; il faudra créer un keystore de release conservé hors dépôt, configurer la signature et renseigner la fiche de confidentialité du store.
- Le jeu cible Android 8.0 (API 26) et les versions ultérieures, avec compilation API 37.0 et ciblage API 36 (le ciblage 37 n'est pas encore activé en attendant une campagne de tests dédiée). Il est validé sur un émulateur API 36 en CI, mais n'a pas fait l'objet d'une campagne de tests sur une matrice d'appareils physiques et de surcouches constructeurs (Samsung, Xiaomi, etc.).
- L'expérience est tactile et verrouillée en paysage (`sensorLandscape`) : pas de mode portrait, pas de manette ni de prise en charge clavier, et aucun test d'ergonomie sur écrans pliables ou tablettes.

### Contenu et game design

- Trois campagnes de 8 opérations sont incluses, une par faction ; il n'y a ni éditeur de niveaux, ni contenu téléchargeable, ni campagne supplémentaire. La rejouabilité repose sur les graines, les objectifs et les paramètres d'escarmouche.
- Les trois arbres technologiques partagent la même structure d'effets (10 effets types par faction) et les mêmes règles de modules et de coûts de base : la différenciation vient des noms, de l'identité visuelle, des classes, des ressources de départ, des doctrines de faction et des compositions ennemies. Il n'existe pas encore d'arbres réellement asymétriques ni de mécaniques uniques réservées à une faction (par exemple pas de faction biologique avec croissance passive ou de faction mercenaire avec contrats dynamiques).
- Les campagnes xeno et cendrées restent des campagnes solo contre des factions ennemies humaines et/ou adverses ; aucune alliance, diplomatie, négociation ni interaction entre factions hors combat n'est simulée, et les fins sont des écrans textuels sans cinématique.
- Le générateur procédural produit 3 biomes, 4 objectifs, 3 factions adverses et jusqu'à 14 hostiles. Il garantit la connectivité et la jouabilité des cartes, mais ne cherche pas à produire des mises en scène narratives ou des cartes uniques à la main.
- L'escarmouche se limite à 2–4 opérateurs humains de l'Arche et à une seule sauvegarde de campagne locale : le choix de la faction en escarmouche ne concerne que les adversaires, pas l'escouade jouée. Pas de sauvegarde de plusieurs escarmouches en cours, pas de classement et pas de progression méta persistante hors campagne.
- Une seule campagne peut être sauvegardée à la fois : lancer une nouvelle campagne remplace la précédente, et il n'existe pas de progression inter-campagnes partagée (modules, technologies ou vétérans ne se transfèrent pas d'une faction à l'autre).
- L'IA est une IA tactique heuristique, déterministe et sans triche, suffisante pour rendre chaque tour intéressant ; elle n'apprend pas entre les parties et ne s'adapte pas statistiquement au style du joueur.
- Le jeu est strictement solo et hors-ligne : pas de multijoueur, pas de coopération, pas de tour par tour asynchrone et aucun service en ligne.

### Sauvegarde et données

- La progression tient dans une unique sauvegarde `SharedPreferences` au format JSON v2 (clé `campaign`), accompagnée d'une unique sauvegarde de bataille en cours (clé `battle`, format JSON v1), stockées dans le bac à sable de l'application. Il n'y a ni sauvegarde cloud, ni synchronisation multi-appareils, ni export/import de sauvegarde, ni reprise de plusieurs batailles simultanées.
- Désinstaller l'application ou effacer ses données supprime la campagne ; aucune corbeille ni restauration automatique n'est prévue.
- La sauvegarde locale n'est pas chiffrée au niveau applicatif : elle est protégée par l'isolation du système Android, ce qui la rend lisible sur un appareil rooté ou via `run-as` sur la build de debug. Le codec valide la version, la faction, les classes et les technologies pour éviter les plantages ou les états incohérents sur données corrompues, sans garantir l'intégrité cryptographique.
- La migration automatique ne couvre que le passage v1 → v2 (sauvegarde historique migrée en campagne de l'Arche humaine). Il n'existe pas de migration pour des formats futurs ou inconnus, et une sauvegarde d'une faction dont le roster ou les technologies seraient altérés est rejetée plutôt que réparée.
- Les sauvegardes v2 antérieures à une future évolution devront être migrées explicitement ; aucune procédure de rétrogradation vers la v1 n'est fournie.

### Interface et accessibilité

- L'interface est exclusivement en français : les textes de `:app` sont externalisés dans `app/src/main/res/values/strings.xml`, tandis que les messages de règles de `:core` restent dans leur module. L'architecture permet l'internationalisation, mais aucune traduction n'est fournie à ce jour.
- Il n'y a ni musique, ni bruitages, ni doublage : l'ambiance repose uniquement sur la direction artistique, la palette sombre, les effets visuels et les textes.
- L'accessibilité est limitée au confort visuel de base (contrastes, cibles tactiles généreuses, taille de texte lisible) : pas de mode daltonisme dédié, pas de remappage des commandes, pas de retour haptique avancé ni d'audiodescription.
- Le tutoriel est un guide consultable (menu principal et bouton « ? AIDE » en bataille) : il décrit toutes les mécaniques, mais il n'existe pas encore de tutoriel interactif pas-à-pas qui déclenche les actions lors d'une première campagne.
- L'animation de tir dure 650 ms par tir résolu et ne peut pas être désactivée dans les options ; en phase ennemie, elle allonge d'autant chaque tir de l'IA.

### Qualité, tests et performance

- La couverture automatisée comprend 176 tests `:core` (unitaires et intégration de campagne, restauration du RNG comprise), 27 tests unitaires `:app` (codecs de campagne et de bataille), 6 parcours E2E instrumentés et 38 mutants ciblés. Les tests de mutation ne couvrent qu'un échantillon volontaire du moteur, pas l'ensemble du code. La restauration complète d'une bataille est couverte au niveau codec et moteur (RNG, continuité des actions) mais n'a pas de test E2E dédié simulant une mort de processus.
- Les E2E tournent sur un émulateur API 36 sans interface et couvrent six parcours critiques (campagne humaine complète, arbres de recherche et classes propres aux campagnes Essaim du Voile et Légion Cendrée, escarmouche, extraction de bout en bout sur le plateau réel et combat ÉLIMINATION sur le plateau réel), pas chaque écran, chaque mission ni chaque combinaison de difficulté. Sur cet environnement, les clics sur les boutons sont appliqués directement aux vues afin d'éviter que SystemUI (barre des tâches, volet) ne capte l'injection tactile ; les scénarios de plateau (extraction et combat) passent en revanche par de vrais événements tactiles `MotionEvent` DOWN/UP sur le Canvas (`onCellTap`). L'ergonomie réelle des gestes et la précision tactile ne sont donc pas validées par la CI.
- Aucun test de performance, de consommation batterie, de mémoire ou de tenue sur session longue (plusieurs heures) n'est automatisé ; le jeu n'a pas été profilé sur une large gamme d'appareils bas de gamme.
- Le contrôle qualité continu repose sur la CI, le lint, les tests et CodeQL ; aucun audit de sécurité externe ni test d'intrusion n'a été réalisé.

### Sécurité et vie privée

- L'APK de debug est débuggable et auto-signé : il expose davantage de surface de diagnostic qu'une build de release et ne doit pas être utilisé pour une diffusion publique.
- Aucune donnée n'est collectée ou transmise et aucune permission Android n'est demandée ; en contrepartie, il n'existe ni compte, ni télémétrie, ni mécanisme de secours ou de restauration à distance en cas de perte de l'appareil.
- Les protections contre la triche ne sont pas un objectif de cette version solo hors-ligne ; la sauvegarde locale peut être modifiée par un utilisateur disposant d'un accès privilégié à l'appareil.
- Les options avancées de secret scanning (validity checks et non-provider patterns) ne sont pas activées : l'API GitHub ignore leur activation sur un dépôt personnel public, elles doivent être basculées manuellement depuis l'interface GitHub si besoin.

## Licence

MIT — voir [LICENSE](LICENSE).
