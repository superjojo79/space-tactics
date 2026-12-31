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
- Les Spectres ennemis et l'Éclaireur joueur peuvent l'exploiter.

### Capacités de classe

| Classe | Rôle | Capacité | Effet |
|---|---|---|---|
| Assaut | Pression et zone | Grenade frag | Portée 5, rayon 2, 4 dégâts, détruit le décor, pas de ligne de vue requise, chaîne les barils |
| Tireur d'élite | Dégâts à distance | Visée stable | +25 au prochain tir |
| Technicien | Soutien | Nano-réparation | Soigne un allié à portée (5 de base, améliorable par la technologie Nano-réparation) |
| Éclaireur | Mobilité et repérage | Marquage | Cible marquée pendant 2 tours : +20 au tir (+8 avec Ciblage distribué) |

Les bonus de doctrine proviennent des améliorations de campagne et des technologies : dégâts, visée, armure, PV, mobilité, soin, rayon et dégâts de grenade, bouclier adaptatif, bonus d'Overwatch et de marquage.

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
| Void Trooper | Essaim du Voile | Fantassin équilibré |
| Sentinel | Essaim du Voile | Gardien robuste, contrôle de zone |
| Specter | Essaim du Voile | Furtif, se cache quand il est blessé, cible les unités isolées |
| Legion Merc | Légion Cendrée | Mercenaire humain polyvalent |
| Legion Heavy | Légion Cendrée | Lourdement armé et blindé, pression frontale |
| Legion Sniper | Légion Cendrée | Dégâts à longue portée, fragile au contact |
| Colossus | — | Un seul par mission, grenades dévastatrices, cible prioritaire |

La Légion Cendrée apparaît à partir du chapitre 2 (missions 5 et 6) et incarne la trahison humaine ; l'Essaim du Voile domine les chapitres 1 et 3.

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
- Le Colosse cible les groupes avec sa grenade en utilisant le rayon réel de l'explosion.
- Les Spectres blessés se cachent pour sortir du ciblage à distance.
- Les ennemis proches d'un relais le sabotent ; ils ne perdent pas leur tour à tenter de pirater un terminal d'extraction.
- Les barils explosifs sont évités ou exploités selon l'exposition.
- En cas d'erreur interne imprévue, l'unité termine son tour sans bloquer la partie.

### Déterminisme et équité

L'IA reçoit le même `BattleEngine` que le joueur et passe par les mêmes fonctions de portée, couverture et ligne de vue. Aucun tirage caché n'est avantagé : le RNG de bataille est déterministe pour une graine donnée.

## Progression de campagne

### Difficultés

| Difficulté | Ressources initiales (CR / AL / XE / SC) | Effet |
|---|---|---|
| Recrue | 220 / 90 / 25 / 8 | Ennemis moins nombreux et moins précis, ressources abondantes |
| Vétéran | 180 / 70 / 20 / 6 | Expérience de référence |
| Cauchemar | 150 / 60 / 15 / 4 | Ennemis renforcés et plus nombreux, pression économique |

### Économie

- Crédits (CR) : recrutement, améliorations de base.
- Alliages (AL) : améliorations de base, recherches, recrutement.
- Xénon (XE) : améliorations avancées et recherches.
- Science (SC) : recherches.

Les récompenses de mission dépendent de la mission, de la difficulté, du QG (+10 % par niveau au-delà du premier), du Laboratoire (+25 % de science par niveau au-delà du premier) et de la technologie Logistique orbitale (+15 %).

### Escouade et XP

- 4 opérateurs de départ : Assaut, Tireur d'élite, Technicien, Éclaireur.
- Capacité de roster : 4 de base, +2 par niveau de Caserne (jusqu'à 8).
- Coût de recrutement : 110 crédits et 15 alliages.
- XP : 25 par élimination, 40 par victoire.
- Progression de niveau : 60 XP pour le niveau 2, puis +40 XP par niveau supplémentaire (plafond 20).
- Les opérateurs non déployés ne perdent rien ; les morts sont retirés du roster.
- En campagne, les 4 meilleurs opérateurs forment l'escouade déployée.

### Base

Voir le README pour les coûts et effets détaillés. La progression attendue est :

1. améliorer la Caserne ou l'Atelier selon la stratégie (largeur d'escouade ou puissance de feu) ;
2. débloquer les technologies de base (Balistique avancée, Alliages réactifs, Fluides cinétiques) ;
3. monter le QG pour autoriser les niveaux 3 ;
4. viser les technologies de synergie (Blindage réactif + Bouclier adaptatif, Optiques prédictives + Ciblage distribué, Nano-réparation, Explosifs à plasma, Logistique orbitale).

### Technologies

| Technologie | Coût (CR / AL / XE / SC) | Prérequis | Effet |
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
- Contraintes d'archétype : maximum un Colosse, Spectres cachés uniquement quand prévu.
- Difficulté, densité, faction et taille d'escouade modulent le nombre et la composition des hostiles, dans la limite de 14 ennemis.
- Déterminisme complet : même requête, même mission ; graine différente, mission différente.

### Escarmouche

L'escarmouche expose ces paramètres dans une interface dédiée, avec aperçu du nombre d'hostiles et des objectifs. Le bouton « Rejouer » réutilise la même requête pour enchainer les tests d'équilibrage, tandis que le bouton « Nouvelle configuration » permet de changer chaque paramètre.

## Lisibilité et ergonomie

- Affichage systématique des chances de toucher sur chaque cible valide, avant le tir.
- Surbrillance des cases accessibles et des zones d'effet.
- Confirmation en deux appuis pour les capacités de zone afin d'éviter les tirs amis accidentels.
- Panneau latéral fixe : nom, classe, PV, armure, visée, mobilité, arme, capacité, journal, fin de tour.
- Badge de phase (À VOUS / ENNEMI / VICTOIRE / DÉFAITE) et objectif toujours visibles.
- Thème sombre à contraste élevé, police monospace pour les chiffres, accents cyan/ambre/rouge pour hiérarchiser l'information.
- Aucune mécanique de temps réel : le joueur peut réfléchir sans pression.

## Accessibilité et confort

- Cibles tactiles de grande taille, boutons principaux pleine largeur dans les panneaux.
- Textes français explicites, pas de jargon non expliqué.
- Mode paysage verrouillé pour éviter les changements de mise en page en cours de bataille.
- Jeu hors-ligne, sans publicité, sans monétisation.

## Équilibrage et tests

L'équilibrage s'appuie sur trois garde-fous :

1. **Tests unitaires** : chaque constante et règle critique est vérifiée (couverture, bornes, portée, camouflage, explosions, XP, coûts).
2. **Tests d'intégration** : parcours complet des 8 missions avec génération et IA réelles pour détecter les blocages de progression.
3. **Tests de mutation** : 11 régressions volontaires (couvert, visée, camouflage, grenade, explosion, bornes, XP, recrutement, caserne, coût du QG, plafond ennemi) doivent toutes être détectées par la suite. Un mutant survivant fait échouer la CI.

Les ajustements futurs devront passer ces tests ou les mettre à jour de manière explicite, afin d'éviter les régressions silencieuses.
