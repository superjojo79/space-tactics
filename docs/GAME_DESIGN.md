# Game design — Space Tactics

## Intention

Space Tactics veut offrir une tactique au tour par tour lisible sur mobile, où chaque décision compte sans exiger des parties de plusieurs heures. Le ton est sombre : conquête spatiale fragile, colonies isolées, factions humaines divisées et menace xénobiotique. La lisibilité prime sur la simulation : peu de types de couverts, des pourcentages affichés avant le tir, un journal concis, des objectifs clairs.

Trois piliers :

1. **Tactique lisible** — couverture, lignes de vue, portée et postures expliquent chaque résultat.
2. **Terrain vivant** — le décor se détruit, les barils enchaînent, les couverts s'effondrent sous les tirs manqués.
3. **Progression concrète** — chaque crédit, alliage, xénon ou point de science investi se ressent en bataille.

## Boucle de jeu

### Boucle courte (bataille)

Explorer → se mettre à couvert → identifier les menaces → concentrer les tirs ou utiliser une capacité → gérer le tour ennemi → accomplir l'objectif.

- 2 points d'action par unité et par tour.
- Un seul tir par tour : il faut choisir entre tirer, se déplacer, se poster ou utiliser une capacité.
- Le tour ennemi est résolu unité par unité, avec une cadence lisible (délai initial puis 430 ms par action).

### Boucle moyenne (mission)

Briefing → déploiement → victoire ou défaite → rapport par opérateur → attribution des récompenses → retour au QG.

- Victoire : ressources, XP (25 par élimination + 40 par victoire), montées de niveau, progression de campagne.
- Défaite : l'escouade survit, les pertes sont retirées du roster, la mission reste accessible avec un renseignement affiné (un hostile de moins, nouveau terrain).
- Abandon : retour au briefing sans perte de la progression déjà sauvegardée.

### Boucle longue (campagne)

QG → investir dans la base ou la recherche ou recruter → choisir le briefing → bataille → nouvelle mission plus exigeante → campagne accomplie.

## Factions jouables

Depuis la version 1.1.0, le joueur choisit à la création de campagne l'une des trois factions. Le choix n'est pas seulement cosmétique : il change le roster de départ, les classes recrutables, les noms des opérateurs, l'arbre de recherche, les ressources initiales, les missions, les adversaires, les rapports et la fin de campagne.

| Faction | Doctrine | Identité de jeu | Base / laboratoire | Ressources de départ (Vétéran, CR / AL / XE / SC) |
|---|---|---|---|---|
| Arche humaine | Protocole Arkhé | Polyvalence, blindage et logistique ; arbre équilibré, science accessible | Arche orbitale / Bureau scientifique | 180 / 70 / 20 / 6 |
| Essaim du Voile | Instinct de la Ruche | Voracité, mobilité et régénération ; riche en xénon et en science, pauvre en crédits | Ruche-mère / Chambre de mutation | 160 / 55 / 30 / 8 |
| Légion Cendrée | Doctrine des Cendres | Blindage, feu nourri et contrats ; riche en crédits et alliages, science coûteuse | Forge des Cendres / Bureau des contrats | 190 / 80 / 12 / 4 |

Principes de conception :

- **Lisibilité** : les trois factions partagent les mêmes règles, les mêmes types d'armes et les mêmes capacités actives. Un joueur qui maîtrise l'Arche comprend immédiatement le Ravageur, le Cracheur, le Tisseur et le Traqueur de l'Essaim, ou le Briseur, la Longue-vue, le Sapeur et le Pillard de la Légion.
- **Spécialisation par les chiffres** : au sein d'un même rôle, chaque faction a un profil de stats distinct. Par exemple, le Ravageur est plus mobile que l'Assaut mais moins blindé ; le Briseur est le combattant le plus robuste et le plus lent du jeu ; le Cracheur et la Longue-vue ont une visée supérieure à leurs équivalents humains.
- **Économie asymétrique** : l'Essaim est conçu comme une faction à fort rendement scientifique et xénon mais à budget crédits serré (il peut financer une technologie racine dès le départ en Recrue et en Vétéran) ; la Légion comme une faction riche en crédits et alliages mais limitée en science (sa première recherche nécessite les récompenses d'une première mission, à toutes les difficultés) ; l'Arche reste la référence équilibrée (elle peut financer sa technologie racine la moins chère dès le départ en Recrue uniquement).
- **Adversaires cohérents** : une campagne n'oppose jamais une faction à elle-même. L'Arche affronte l'Essaim puis la Légion ; l'Essaim affronte la Légion puis l'Arche ; la Légion affronte l'Essaim puis l'Arche. Les forces de l'Arche peuvent donc apparaître comme ennemies dans les campagnes xeno et cendrées.
- **Limite assumée** : les arbres technologiques partagent la même structure d'effets. La différenciation est actuellement portée par les noms, les coûts adaptés, les classes, les ressources, les doctrines et les compositions, pas par des mécaniques uniques de faction.

## Système de combat

### Points d'action et actions

| Action | Coût | Contraintes |
|---|---|---|
| Déplacement | 1 PA par case de mobilité (scindable) | Cases accessibles uniquement ; réaction Overwatch possible |
| Tir | Tout le reste des PA | Un tir par tour ; ligne de vue, portée, cible visible ou cachée à ≤ 2 cases |
| Overwatch | 1 PA | Aucun tir effectué dans le tour ; lève camouflage et accroupi |
| Accroupi | 1 PA | Lève camouflage et Overwatch ; +20 défense jusqu'au prochain tour |
| Camouflage | 1 PA | Cible non ciblable au-delà de 2 cases ; lève accroupi et Overwatch |
| Capacité de classe | 1 PA (et charge) | Selon la classe ; zone confirmée en deux appuis |
| Interaction | 1 PA | Relais, terminal ou extraction selon l'objectif |

### Formule de toucher

Le calcul est centralisé dans `BattleEngine.hitChanceFrom` :

```text
chances = visée + bonus d'arme
          - pénalité de portée
          - couverture de la cible (0 / 20 / 35)
          - 20 si la cible est accroupie
          - pénalité d'Overwatch (10)
          + 25 si le tireur est en visée stable
          + 20 (+ bonus de doctrine) si la cible est marquée
```

Le résultat est borné entre 5 % et 95 %. La portée optimale de l'arme et la distance en cases déterminent la pénalité de portée.

### Couverture et lignes de vue

- Couvert partiel : +20 défense ; couvert total : +35.
- La couverture est directionnelle : elle protège selon la position de l'attaquant.
- Les murs bloquent les lignes de vue ; les couverts bas ne les bloquent pas mais protègent.
- Un tir manqué endommage le meilleur élément destructible adjacent à la cible côté attaquant : le décor se dégrade, ce qui offre une progression naturelle contre les positions retranchées.

### Camouflage

- Le camouflage rend la cible non ciblable au-delà de 2 cases.
- Il est brisé par un tir, une capacité offensive, l'Overwatch, l'accroupi ou certaines actions.
- Les Spectres ennemis, les Ombres de l'Arche ennemies et l'Éclaireur ou le Traqueur joueur peuvent l'exploiter.

### Capacités de classe

Les 12 classes jouables se répartissent en quatre rôles, avec une capacité active identique par rôle et des statistiques propres à chaque faction.

| Rôle | Arche humaine | Essaim du Voile | Légion Cendrée | Capacité | Effet |
|---|---|---|---|---|---|
| Pression et zone | Assaut | Ravageur | Briseur | Grenade frag | Portée 5 ; rayon 1 (3×3), ou 2 (5×5) après recherche ; 4 dégâts + bonus de doctrine, armure −1 ; touche toutes les unités vivantes sauf le lanceur, alliés compris ; détruit le décor et endommage les relais, sans ligne de vue |
| Dégâts à distance | Tireur | Cracheur | Longue-vue | Visée stable | +25 au prochain tir, y compris sur un relais ; bonus consommé après le tir |
| Soutien | Technicien | Tisseur | Sapeur | Nano-réparation | Soigne un allié blessé à portée 6, avec le bonus de doctrine ; refus sans charge ni PA si l'allié est déjà au maximum de ses PV |
| Mobilité et repérage | Éclaireur | Traqueur | Pillard | Marquage | Cible marquée pendant 2 tours : +20 au tir (+8 avec la technologie de ciblage de la faction) |

Profils de stats (PV / armure / visée / mobilité) :

| Classe | PV | Armure | Visée | Mobilité | Arme principale |
|---|---|---|---|---|---|
| Assaut | 15 | 1 | 68 | 6 | Fusil à pompe CB-7 |
| Tireur | 12 | 0 | 74 | 5 | Railgun M-22 |
| Technicien | 12 | 1 | 67 | 5 | Carabine à impulsion |
| Éclaireur | 11 | 0 | 70 | 7 | Revolver à rails |
| Ravageur | 14 | 0 | 67 | 7 | Crocs vecteurs |
| Cracheur | 11 | 0 | 75 | 5 | Cracheur d'acide |
| Tisseur | 11 | 1 | 67 | 5 | Fil bioluminescent |
| Traqueur | 10 | 0 | 70 | 8 | Dards du Voile |
| Briseur | 16 | 2 | 65 | 4 | Marteau thermique |
| Longue-vue | 12 | 0 | 75 | 5 | Fusil de précision cendré |
| Sapeur | 12 | 1 | 66 | 5 | Découpeur plasma |
| Pillard | 11 | 0 | 70 | 6 | Carabine de pillage |

Les classes à capacité de zone ou de soin (Assaut, Technicien, Ravageur, Tisseur, Briseur, Sapeur) disposent de deux charges de capacité ; les autres d'une seule. Les bonus de doctrine proviennent des améliorations de campagne et des technologies de la faction : dégâts, visée, armure, PV, mobilité, soin, rayon et dégâts de grenade, bouclier adaptatif, bonus d'Overwatch et de marquage. Une technologie étrangère à la faction est ignorée par la doctrine.

### Environnement

| Élément | Comportement |
|---|---|
| Mur | Bloque les lignes de vue et le déplacement ; destructible selon la tuile |
| Couvert partiel / total | Bonus défensif 20 / 35 ; peut être endommagé et détruit |
| Baril explosif | Explose lorsqu'il subit des dégâts ; rayon 2 ; blesse unités, décor et relais ; chaîne plafonnée à 10 explosions |
| Débris | Case détruite, praticable ou non selon le type d'origine |
| Relais | Objectif SABOTAGE ; destructible par tir, grenade ou explosion |
| Terminal | Objectif EXTRACTION ; piratage par interaction, puis évacuation de toute l'escouade |
| Zone d'extraction | 3×3 ; la victoire EXTRACTION est vérifiée quand tous les survivants joueurs y sont |

## Archétypes ennemis

| Archétype | Faction | Profil |
|---|---|---|
| Larve | Essaim du Voile | Nombreuse, faible, sert de chair à canon et de pression |
| Soldat du Voile | Essaim du Voile | Fantassin équilibré |
| Sentinelle | Essaim du Voile | Gardien robuste, contrôle de zone |
| Spectre | Essaim du Voile | Furtif, se cache quand il est blessé, cible les unités isolées |
| Mercenaire cendré | Légion Cendrée | Mercenaire humain polyvalent |
| Briseur cendré | Légion Cendrée | Lourdement armé et blindé, pression frontale |
| Œil cendré | Légion Cendrée | Dégâts à longue portée, fragile au contact |
| Colosse du Voile | Essaim du Voile | Boss unique, grenades dévastatrices, cible prioritaire |
| Soldat de l'Arche | Arche humaine | Fantassin de ligne équilibré |
| Bouclier de l'Arche | Arche humaine | Lourd blindé au lance-flammes, pression frontale |
| Œil de l'Arche | Arche humaine | Sniper à railgun, fragile au contact |
| Ombre de l'Arche | Arche humaine | Furtive, se cache quand elle est blessée, cible les unités isolées |
| Goliath de l'Arche | Arche humaine | Commandant boss (25 PV, armure 2), canon à impulsion et grenade frag |
| Seigneur des Cendres | Légion Cendrée | Commandant boss (26 PV, armure 2), mortier de braise (portée 9) et grenade frag |

Règles de composition :

- `MissionGenerator` ne mélange jamais les archétypes de factions différentes et ne sélectionne jamais la faction du joueur comme adversaire.
- Chaque faction possède un boss dédié : Colosse du Voile (Essaim), Goliath de l'Arche (Arche humaine) et Seigneur des Cendres (Légion). Le helper partagé `isBoss` les identifie pour le catalogue, la génération, l'IA et le rendu. Tous trois sont plafonnés à un exemplaire par mission, ne reçoivent jamais les bonus d'élite et disposent d'une grenade frag.
- Le Colosse apparaît si l'effectif atteint 8, en mission de campagne à partir de l'index 6 ou en densité élevée. Le Goliath apparaît si l'effectif atteint 7, en campagne à partir de l'index 5 ou en densité élevée. Le Seigneur des Cendres apparaît dès 7 hostiles, en campagne comme en escarmouche.
- Les Spectres et les Ombres de l'Arche sont les seules unités camouflées à l'apparition ; leur camouflage est géré par les mêmes règles.
- Les élites restent plafonnées à 25 % des hostiles, avec un taux plus élevé en Cauchemar qu'en Vétéran.

Dans la campagne humaine historique, la Légion Cendrée apparaît aux missions 5 et 6 et incarne la trahison ; l'Essaim domine le reste. Dans la campagne de l'Essaim, la Légion est l'adversaire des chapitres I et III et l'Arche celui du chapitre II. Dans la campagne de la Légion, l'Essaim est l'adversaire des chapitres I et III et l'Arche celui du chapitre II.

## IA ennemie

L'IA est conçue pour être « raisonnablement intelligente » : elle exploite les règles sans tricher et prend des décisions compréhensibles.

### Planning

Pour chaque hostile, l'IA :

1. calcule les cases atteignables avec ses PA et sa mobilité ;
2. note chaque cible tirable (chances de toucher, dégâts moyens, bonus si élimination probable, rôle, PV restants, distance) ;
3. note chaque case selon la couverture obtenue, l'exposition aux tireurs adverses, la proximité des barils et l'accès aux objectifs ;
4. choisit l'action au meilleur score ;
5. se déplace en au plus deux tronçons sans dépasser sa mobilité.

### Comportements émergents

- Les unités blessées sous 35 % de PV cherchent la posture accroupie.
- Les tireurs avec une bonne couverture et aucun tir utile passent en Overwatch.
- Les trois boss ciblent les groupes avec leur grenade frag en utilisant le rayon réel de l'explosion, mais excluent toute zone qui toucherait un allié.
- Les Spectres et les Ombres de l'Arche blessés se cachent pour sortir du ciblage à distance.
- Le ciblage valorise les rôles de soutien et de désignation (Technicien, Tisseur, Sapeur, Éclaireur, Traqueur, Pillard) pour désorganiser les escouades adverses.
- Les ennemis proches d'un relais le sabotent ; ils ne perdent pas leur tour à tenter de pirater un terminal d'extraction.
- Les barils explosifs sont évités ou exploités selon l'exposition.
- En cas d'erreur interne imprévue, l'unité termine son tour sans bloquer la partie.

### Déterminisme et équité

L'IA reçoit le même `BattleEngine` que le joueur et passe par les mêmes fonctions de portée, couverture et ligne de vue. Aucun tirage caché n'est avantagé : le RNG de bataille est déterministe pour une graine donnée.

## Progression de campagne

### Difficultés

| Difficulté | Effet | Ressources de l'Arche | Ressources de l'Essaim | Ressources de la Légion |
|---|---|---|---|---|
| Recrue | Ennemis moins nombreux et moins précis, ressources abondantes (-1 hostile, -1 PV, -4 visée, récompenses ×0,85) | 220 / 90 / 25 / 8 | 200 / 70 / 35 / 10 | 230 / 100 / 15 / 5 |
| Vétéran | Expérience de référence (récompenses ×1,0) | 180 / 70 / 20 / 6 | 160 / 55 / 30 / 8 | 190 / 80 / 12 / 4 |
| Cauchemar | Ennemis renforcés et plus nombreux, pression économique (+1 hostile, +2 PV, +5 visée, récompenses ×1,35) | 150 / 60 / 15 / 4 | 130 / 45 / 25 / 6 | 160 / 70 / 10 / 3 |

Les valeurs sont en CR / AL / XE / SC. Le choix de difficulté s'applique au démarrage : une campagne commencée en Cauchemar n'est pas reparamétrable en cours de route.

### Économie

- Crédits (CR) : recrutement, améliorations de base.
- Alliages (AL) : améliorations de base, recherches, recrutement.
- Xénon (XE) : améliorations avancées et recherches.
- Science (SC) : recherches.

Les récompenses de mission dépendent de la mission, de la difficulté, du QG (+10 % par niveau au-delà du premier), du Laboratoire (+25 % de science par niveau au-delà du premier) et de la technologie de récompense de la faction (+15 %) : Logistique orbitale pour l'Arche, Moisson du Voile pour l'Essaim, Contrats de guerre pour la Légion. Les deux bonus de récompenses se cumulent multiplicativement.

### Escouade et XP

- 4 opérateurs de départ, un par classe de la faction : Assaut, Tireur, Technicien, Éclaireur pour l'Arche ; Ravageur, Cracheur, Tisseur, Traqueur pour l'Essaim ; Briseur, Longue-vue, Sapeur, Pillard pour la Légion. Les opérateurs de départ sont nommés et ont des identifiants stables 1 à 4.
- Capacité de roster : 4 de base, +2 par niveau de Caserne (jusqu'à 8).
- Coût de recrutement : 110 crédits et 15 alliages, quelle que soit la faction.
- Le recrutement n'accepte que les classes de la faction jouée ; une classe étrangère est refusée sans modifier l'état. Les noms proposés sont propres à chaque faction et sans collision avec les noms de départ.
- XP : 25 par élimination, 40 par victoire.
- Progression de niveau : 60 XP pour le niveau 2, puis +40 XP par niveau supplémentaire (plafond 20).
- Les opérateurs non déployés ne perdent rien ; les morts sont retirés du roster.
- En campagne, les 4 meilleurs opérateurs forment l'escouade déployée.

### Base

Voir le README pour les coûts et effets détaillés. Les quatre modules (QG, Caserne, Atelier, Laboratoire) et leurs coûts sont communs aux trois factions ; seuls les libellés d'installation changent. La progression attendue est :

1. améliorer la Caserne ou l'Atelier selon la stratégie (largeur d'escouade ou puissance de feu) ;
2. débloquer les technologies racines de sa faction (Arche : Balistique avancée, Alliages réactifs, Fluides cinétiques ; Essaim : Chitine durcie, Crocs acérés, Instinct grégaire ; Légion : Plaques de blindage, Munitions perforantes, Exosquelette de siège) ;
3. monter le QG pour autoriser les niveaux 3 ;
4. viser les technologies de synergie (armure + bouclier adaptatif, visée + ciblage distribué, soin, grenades, récompenses).

Lecture par faction :

- L'Arche finance facilement recrutement et améliorations grâce à ses crédits équilibrés et à sa science correcte.
- L'Essaim dispose de beaucoup de xénon et de science : il recherche vite les technologies gourmandes en xénon et en science, mais doit arbitrer ses crédits entre Caserne, Atelier et recrutement.
- La Légion dispose de beaucoup de crédits et d'alliages : elle monte vite sa base et équipe son escouade, mais sa faible science (4 au départ en Vétéran) ralentit l'accès aux technologies avancées.

### Technologies

Il existe 30 technologies : 10 par faction, chacune rattachée à une seule faction. `ResearchCatalog.forFaction(faction)` retourne l'arbre jouable ; `isResearchAvailable`, `canResearch` et `startResearch` refusent toute technologie étrangère. Les prérequis sont toujours internes à la même faction et chaque arbre est un graphe acyclique entièrement déblocable. Les noms, effets et prérequis des trois arbres figurent dans le README ; les coûts humains historiques sont conservés ci-dessous à titre de référence.

| Technologie (Arche) | Coût (CR / AL / XE / SC) | Prérequis | Effet |
|---|---|---|---|
| Balistique avancée | 0 / 30 / 0 / 8 | — | +1 dégât à distance |
| Optiques prédictives | 0 / 30 / 10 / 10 | Balistique avancée | +8 visée |
| Alliages réactifs | 0 / 40 / 0 / 10 | — | +1 armure |
| Blindage réactif | 0 / 35 / 25 / 14 | Alliages réactifs | +3 PV max, +1 armure |
| Fluides cinétiques | 0 / 20 / 20 / 12 | — | +1 mobilité |
| Nano-réparation | 0 / 20 / 15 / 10 | Optiques prédictives | +3 au soin |
| Explosifs à plasma | 0 / 30 / 25 / 14 | Fluides cinétiques | Rayon de grenade +1, dégâts +1 |
| Bouclier adaptatif | 0 / 30 / 30 / 16 | Alliages réactifs | Absorbe 2 dégâts du premier coup reçu par bataille |
| Ciblage distribué | 0 / 30 / 20 / 16 | Optiques prédictives | +15 visée en Overwatch, +8 au bonus de Marquage |
| Logistique orbitale | 30 / 20 / 0 / 12 | Balistique avancée | +15 % de récompenses |

Chaque arbre de faction occupe les mêmes dix rôles fonctionnels (armure, dégâts, visée, mobilité, soin, grenades, PV + armure, bouclier, ciblage, récompenses) avec des identifiants, des noms et des coûts adaptés à son économie (`void_*`, `cinder_*`). Cette symétrie fonctionnelle facilite l'équilibrage et la lisibilité, au prix d'une asymétrie de mécaniques encore limitée.

## Générateur procédural

Le générateur est un élément de game design à part entière : il empêche la mémorisation des cartes et rend chaque escarmouche différente.

### Paramètres

`MissionRequest` porte : graine, biome, objectif, difficulté, taille de carte, taille d'escouade, nombre d'ennemis explicite optionnel, densité, faction, index de mission de campagne optionnel.

### Garanties

- Carte connexe vérifiée par BFS.
- Zones de spawn joueur 3×3 dégagées.
- Ennemis dans la moitié droite, distance de Chebyshev minimale.
- Objectifs côté adverse (relais et terminaux à partir de 60 % de la largeur).
- Zone d'extraction 3×3.
- Décor varié par biome, couverts destructibles et barils explosifs.
- Contraintes d'archétype : maximum un boss propre à la faction (Colosse du Voile, Goliath de l'Arche ou Seigneur des Cendres), boss jamais promus élites, Spectres et Ombres de l'Arche cachés uniquement quand prévu, aucun mélange de factions ennemies.
- Difficulté, densité, faction et taille d'escouade modulent le nombre et la composition des hostiles, dans la limite de 14 ennemis.
- Déterminisme complet : même requête, même mission ; graine différente, mission différente.

### Escarmouche

L'escarmouche expose ces paramètres dans une interface dédiée, avec aperçu du nombre d'hostiles et des objectifs. Le choix de faction ennemie couvre les trois factions (Arche humaine, Essaim du Voile, Légion Cendrée) et sélectionne les archétypes correspondants ; l'escouade jouée en escarmouche reste une escouade humaine de l'Arche (2 à 4 opérateurs parmi Assaut, Tireur, Technicien, Éclaireur). Le bouton « Rejouer » réutilise la même requête pour enchainer les tests d'équilibrage, tandis que le bouton « Nouvelle configuration » permet de changer chaque paramètre.

## Lisibilité et ergonomie

- Affichage systématique des chances de toucher sur chaque cible valide, avant le tir.
- Surbrillance des cases accessibles et des zones d'effet.
- Confirmation en deux appuis pour les capacités de zone afin d'éviter les tirs amis accidentels.
- Panneau latéral fixe : nom, classe, PV, armure, visée, mobilité, arme, capacité, journal, fin de tour.
- Badge de phase (À VOUS / ENNEMI / VICTOIRE / DÉFAITE) et objectif toujours visibles.
- Thème sombre à contraste élevé, police monospace pour les chiffres, accents cyan/ambre/rouge pour hiérarchiser l'information.
- Aucune mécanique de temps réel : le joueur peut réfléchir sans pression.

### Barre d'action en tuiles

La barre sous le plateau comporte six tuiles de même largeur : TIRER, la capacité de la classe (GRENADE, TIR CALIBRÉ, NANO-RÉPARATION ou MARQUAGE), ALERTE, À COUVERT, CAMOUFLAGE et PASSER. Chaque tuile affiche un titre court et un détail chiffré (dégâts, portée, PA, bonus) sur deux à trois lignes ; quand l'action est indisponible, le détail est remplacé par la raison exacte (« Déjà tiré ce tour », « Plus de PA », « En vue adverse / Impossible de se cacher », « Termine l'unité »…). La tuile active (mode ciblage ou capacité) passe en surbrillance et change de libellé : TIRER devient ANNULER, la capacité affiche ANNULER avec « Annulez le ciblage de … ». Pendant une animation de tir ou la phase ennemie, toutes les tuiles sont grisées avec « Tir en cours… » ou « Tour ennemi ».

Un appui sur un opérateur du plateau ou sur son marqueur dans la fiche le sélectionne directement. La fiche latérale affiche en permanence PV, armure, visée, mobilité, niveau, arme, capacité et un rappel contextuel des actions possibles, suivi du panneau REPÈRES DE COMBAT (règles essentielles et raison d'un éventuel blocage) et du journal de combat.

### Tirs animés

Chaque tir résolu par le moteur produit un événement de tir (`ShotEvent`) que l'interface rejoue sur le plateau pendant 650 ms : flash de bouche du tireur, trait lumineux progressant vers la cible (cyan pour les opérateurs, rouge pour les hostiles, ambre pour les relais), onde d'impact et éclats, puis libellé de résultat au-dessus de la cible : « RATÉ », « BOUCLIER », « ÉLIMINÉ », « CRITIQUE -X », « -X PV », « RELAIS -X » ou « RELAIS DÉTRUIT ». Les touches sont ignorées pendant l'animation et les tuiles affichent « Tir en cours… » ; le résultat chiffré est déjà appliqué dans l'état, l'animation ne fait que le montrer. Les tirs d'alerte (Overwatch) des deux camps passent par la même animation.

### Tutoriel, légende et explications des achats

Le jeu ne suppose aucune connaissance préalable de XCOM. Trois niveaux d'explication coexistent :

1. **Le guide « TUTORIEL & LÉGENDE »** (menu principal, et bouton « ? AIDE » en bataille qui rouvre la même fiche en superposition). Six sections : « Objectif et déroulement » d'un tour, « Légende du plateau » (couleurs des cases, couverts, barils, relais, marqueurs), « Actions de combat » (tuiles et enchaînement PA/tir), « Base, ressources et achats », « Campagne et escarmouche » et « Conseils tactiques ».
2. **Les explications contextuelles dans les écrans de gestion** : panneau « COMPRENDRE LES RESSOURCES » dans la base, cartes de modules avec niveau actuel, niveau suivant et effet chiffré, coût et raison de blocage (« Blocage : le QG doit d'abord atteindre le niveau X. », « Ressources insuffisantes : il manque … », « Prêt : … »), libellé de bouton adapté (« AMÉLIORER LE MODULE », « QG NIV. X REQUIS », « RESSOURCES INSUFFISANTES », « NIVEAU MAXIMAL ») ; panneau « COMMENT RECHERCHER » et ligne de statut sur chaque technologie (« Effet actif sur toute l'escouade. », « Débloquez d'abord : … », « Ressources insuffisantes : il manque X SC », « Recherche immédiate : … ») ; panneau « RECRUTEMENT » avec coût (110 CR + 15 AL), rôle des classes recrutables et statut de chaque opérateur.
3. **Le retour immédiat en bataille** : message d'action du tour, journal, panneau REPÈRES DE COMBAT et raison de blocage directement dans la tuile concernée.

## Accessibilité et confort

- Cibles tactiles de grande taille, boutons principaux pleine largeur dans les panneaux.
- Textes français explicites, pas de jargon non expliqué.
- Mode paysage verrouillé pour éviter les changements de mise en page en cours de bataille.
- Jeu hors-ligne, sans publicité, sans monétisation.

## Équilibrage et tests

L'équilibrage s'appuie sur trois garde-fous :

1. **Tests unitaires** : chaque constante et règle critique est vérifiée (couverture, bornes, portée, camouflage, explosions, XP, coûts, arbres technologiques, doctrines, recrutement et compositions par faction). La suite compte 176 tests `:core`, dont 5 tests d'intégration, et 27 tests `:app`.
2. **Tests d'intégration** : parcours complet des 8 missions de l'Arche, des 8 missions de l'Essaim du Voile et des 8 missions de la Légion Cendrée avec génération et IA réelles, pour détecter tout blocage de progression ou incohérence de faction.
3. **Tests de mutation** : 38 régressions volontaires (couvert, visée, camouflage, friendly fire, crédit des éliminations, file de tirs, nano-réparation, grenade, explosion, marquage, réparation, aperçu de mission, bornes, XP, recrutement, caserne, coût du QG, plafond ennemi, boss, doctrine de faction, recrutement par faction et exclusion des alliés par l'IA) doivent toutes être détectées par la suite. Un mutant survivant fait échouer la CI.

Les ajustements futurs devront passer ces tests ou les mettre à jour de manière explicite, afin d'éviter les régressions silencieuses.
