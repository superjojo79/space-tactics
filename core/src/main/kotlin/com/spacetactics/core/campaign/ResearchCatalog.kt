package com.spacetactics.core.campaign

import com.spacetactics.core.model.Faction
import com.spacetactics.core.model.SquadBonuses

/**
 * Catalogue des technologies de campagne, réparti en trois arbres de faction.
 * Chaque arbre contient 10 technologies avec ses propres coûts, prérequis et effets.
 */
object ResearchCatalog {
    // ---------------------------------------------------------------- Arche humaine
    const val BALLISTICS = "ballistics"
    const val OPTICS = "optics"
    const val ALLOYS = "alloys"
    const val REACTIVE = "reactive"
    const val KINETICS = "kinetics"
    const val NANO = "nano"
    const val PLASMA = "plasma"
    const val ADAPTIVE = "adaptive"
    const val DISTRIBUTED = "distributed"
    const val LOGISTICS = "logistics"

    // ---------------------------------------------------------------- Essaim du Voile
    const val VOID_CHITIN = "void_chitin"
    const val VOID_FANGS = "void_fangs"
    const val VOID_EYES = "void_eyes"
    const val VOID_INSTINCT = "void_instinct"
    const val VOID_REGENERATION = "void_regeneration"
    const val VOID_SPORES = "void_spores"
    const val VOID_CARAPACE = "void_carapace"
    const val VOID_SYMBIOSIS = "void_symbiosis"
    const val VOID_HIVE_MIND = "void_hive_mind"
    const val VOID_HARVEST = "void_harvest"

    // ---------------------------------------------------------------- Légion Cendrée
    const val CINDER_PLATES = "cinder_plates"
    const val CINDER_AMMO = "cinder_ammo"
    const val CINDER_TARGETING = "cinder_targeting"
    const val CINDER_EXOSKELETON = "cinder_exoskeleton"
    const val CINDER_THERMOBARIC = "cinder_thermobaric"
    const val CINDER_FORTIFICATION = "cinder_fortification"
    const val CINDER_AEGIS = "cinder_aegis"
    const val CINDER_DISCIPLINE = "cinder_discipline"
    const val CINDER_CONTRACTS = "cinder_contracts"
    const val CINDER_WORKSHOPS = "cinder_workshops"

    private val humanTechs: List<ResearchDef> = listOf(
        ResearchDef(
            id = BALLISTICS,
            name = "Balistique avancée",
            description = "Canons magnétiques recalibrés et munitions perforantes pour toute l'escouade.",
            effectSummary = "+1 dégâts à distance",
            cost = Resources(credits = 0, alloys = 30, xenon = 0, science = 8),
            faction = Faction.HUMAN_ARCHIVE,
            bonuses = SquadBonuses(rangedDamage = 1)
        ),
        ResearchDef(
            id = OPTICS,
            name = "Optiques prédictives",
            description = "Des lunettes à compensation quantique anticipent la trajectoire des cibles.",
            effectSummary = "+8 visée",
            cost = Resources(credits = 0, alloys = 30, xenon = 10, science = 10),
            prerequisites = listOf(BALLISTICS),
            faction = Faction.HUMAN_ARCHIVE,
            bonuses = SquadBonuses(aim = 8)
        ),
        ResearchDef(
            id = ALLOYS,
            name = "Alliages réactifs",
            description = "Des plaques composites qui durcissent sous l'impact.",
            effectSummary = "+1 armure",
            cost = Resources(credits = 0, alloys = 40, xenon = 0, science = 10),
            faction = Faction.HUMAN_ARCHIVE,
            bonuses = SquadBonuses(armor = 1)
        ),
        ResearchDef(
            id = REACTIVE,
            name = "Blindage réactif",
            description = "Un maillage de capteurs et de plaques explosives encaisse les premiers chocs.",
            effectSummary = "+3 PV max et +1 armure",
            cost = Resources(credits = 0, alloys = 35, xenon = 25, science = 14),
            prerequisites = listOf(ALLOYS),
            faction = Faction.HUMAN_ARCHIVE,
            bonuses = SquadBonuses(maxHp = 3, armor = 1)
        ),
        ResearchDef(
            id = KINETICS,
            name = "Fluides cinétiques",
            description = "Des exosquelettes à amortisseurs hydrauliques fluidifient chaque déplacement.",
            effectSummary = "+1 mobilité",
            cost = Resources(credits = 0, alloys = 20, xenon = 20, science = 12),
            faction = Faction.HUMAN_ARCHIVE,
            bonuses = SquadBonuses(mobility = 1)
        ),
        ResearchDef(
            id = NANO,
            name = "Nano-réparation",
            description = "Des essaims de nanites réparent les tissus et les armures en pleine bataille.",
            effectSummary = "+3 au soin",
            cost = Resources(credits = 0, alloys = 20, xenon = 15, science = 10),
            prerequisites = listOf(OPTICS),
            faction = Faction.HUMAN_ARCHIVE,
            bonuses = SquadBonuses(repairBonus = 3)
        ),
        ResearchDef(
            id = PLASMA,
            name = "Explosifs à plasma",
            description = "Des charges de plasma compactes dont la déflagration engloutit le décor.",
            effectSummary = "Rayon de grenade +1 et dégâts de grenade +1",
            cost = Resources(credits = 0, alloys = 30, xenon = 25, science = 14),
            prerequisites = listOf(KINETICS),
            faction = Faction.HUMAN_ARCHIVE,
            bonuses = SquadBonuses(grenadeRadiusBonus = 1, grenadeDamageBonus = 1)
        ),
        ResearchDef(
            id = ADAPTIVE,
            name = "Bouclier adaptatif",
            description = "Un champ d'énergie qui absorbe les premiers tirs de chaque engagement.",
            effectSummary = "Absorbe jusqu'à 2 dégâts du premier coup reçu par unité et par bataille (le surplus éventuel passe)",
            cost = Resources(credits = 0, alloys = 30, xenon = 30, science = 16),
            prerequisites = listOf(ALLOYS),
            faction = Faction.HUMAN_ARCHIVE,
            bonuses = SquadBonuses(firstHitShield = 2)
        ),
        ResearchDef(
            id = DISTRIBUTED,
            name = "Ciblage distribué",
            description = "Un réseau de désignation partagé entre les viseurs de toute l'escouade.",
            effectSummary = "+15 visée en Overwatch et +8 au bonus de Marquage",
            cost = Resources(credits = 0, alloys = 30, xenon = 20, science = 16),
            prerequisites = listOf(OPTICS),
            faction = Faction.HUMAN_ARCHIVE,
            bonuses = SquadBonuses(overwatchBonus = 15, markBonus = 8)
        ),
        ResearchDef(
            id = LOGISTICS,
            name = "Logistique orbitale",
            description = "Des cônes de fret et des relais de saut optimisent chaque livraison de butin.",
            effectSummary = "+15% de récompenses",
            cost = Resources(credits = 30, alloys = 20, xenon = 0, science = 12),
            prerequisites = listOf(BALLISTICS),
            faction = Faction.HUMAN_ARCHIVE,
            bonuses = SquadBonuses(rewardMultiplier = 1.15)
        )
    )

    private val voidTechs: List<ResearchDef> = listOf(
        ResearchDef(
            id = VOID_CHITIN,
            name = "Chitine durcie",
            description = "Les plaques de chitine de la Ruche s'épaississent jusqu'à arrêter les balles.",
            effectSummary = "+1 armure",
            cost = Resources(credits = 0, alloys = 20, xenon = 15, science = 8),
            faction = Faction.VOID_SWARM,
            bonuses = SquadBonuses(armor = 1)
        ),
        ResearchDef(
            id = VOID_FANGS,
            name = "Crocs acérés",
            description = "Les mandibules et les dards du Voile sont aiguisés par le xénon brut.",
            effectSummary = "+1 dégâts à distance",
            cost = Resources(credits = 0, alloys = 15, xenon = 20, science = 8),
            faction = Faction.VOID_SWARM,
            bonuses = SquadBonuses(rangedDamage = 1)
        ),
        ResearchDef(
            id = VOID_EYES,
            name = "Yeux composés",
            description = "Des milliers de facettes captent la chaleur des proies avant même qu'elles ne bougent.",
            effectSummary = "+8 visée",
            cost = Resources(credits = 0, alloys = 15, xenon = 25, science = 10),
            prerequisites = listOf(VOID_FANGS),
            faction = Faction.VOID_SWARM,
            bonuses = SquadBonuses(aim = 8)
        ),
        ResearchDef(
            id = VOID_INSTINCT,
            name = "Instinct grégaire",
            description = "La ruche se déplace comme un seul corps, sans hésitation ni fatigue.",
            effectSummary = "+1 mobilité",
            cost = Resources(credits = 0, alloys = 15, xenon = 20, science = 10),
            faction = Faction.VOID_SWARM,
            bonuses = SquadBonuses(mobility = 1)
        ),
        ResearchDef(
            id = VOID_REGENERATION,
            name = "Régénération cellulaire",
            description = "Les tissus du Voile se referment autour des blessures en quelques battements.",
            effectSummary = "+3 au soin",
            cost = Resources(credits = 0, alloys = 15, xenon = 20, science = 12),
            prerequisites = listOf(VOID_EYES),
            faction = Faction.VOID_SWARM,
            bonuses = SquadBonuses(repairBonus = 3)
        ),
        ResearchDef(
            id = VOID_SPORES,
            name = "Spores explosives",
            description = "Des sacs de spores instables éclatent en nuages corrosifs au moindre impact.",
            effectSummary = "Rayon de grenade +1 et dégâts de grenade +1",
            cost = Resources(credits = 0, alloys = 20, xenon = 25, science = 12),
            prerequisites = listOf(VOID_INSTINCT),
            faction = Faction.VOID_SWARM,
            bonuses = SquadBonuses(grenadeRadiusBonus = 1, grenadeDamageBonus = 1)
        ),
        ResearchDef(
            id = VOID_CARAPACE,
            name = "Carapace réactive",
            description = "Une seconde peau minérale encaisse les chocs et se reforme entre les combats.",
            effectSummary = "+3 PV max et +1 armure",
            cost = Resources(credits = 0, alloys = 25, xenon = 25, science = 14),
            prerequisites = listOf(VOID_CHITIN),
            faction = Faction.VOID_SWARM,
            bonuses = SquadBonuses(maxHp = 3, armor = 1)
        ),
        ResearchDef(
            id = VOID_SYMBIOSIS,
            name = "Symbiose adaptative",
            description = "Un voile de mucus vivant absorbe le premier coup porté à chaque créature.",
            effectSummary = "Absorbe jusqu'à 2 dégâts du premier coup reçu par unité et par bataille (le surplus éventuel passe)",
            cost = Resources(credits = 0, alloys = 25, xenon = 30, science = 14),
            prerequisites = listOf(VOID_CHITIN),
            faction = Faction.VOID_SWARM,
            bonuses = SquadBonuses(firstHitShield = 2)
        ),
        ResearchDef(
            id = VOID_HIVE_MIND,
            name = "Esprit de ruche",
            description = "Les prédateurs partagent la même conscience : aucun angle mort, aucune cible oubliée.",
            effectSummary = "+15 visée en Overwatch et +8 au bonus de Marquage",
            cost = Resources(credits = 0, alloys = 20, xenon = 20, science = 14),
            prerequisites = listOf(VOID_EYES),
            faction = Faction.VOID_SWARM,
            bonuses = SquadBonuses(overwatchBonus = 15, markBonus = 8)
        ),
        ResearchDef(
            id = VOID_HARVEST,
            name = "Moisson du Voile",
            description = "La Ruche digère le métal, le carburant et les cadavres sans rien laisser perdre.",
            effectSummary = "+15% de récompenses",
            cost = Resources(credits = 30, alloys = 15, xenon = 0, science = 10),
            prerequisites = listOf(VOID_FANGS),
            faction = Faction.VOID_SWARM,
            bonuses = SquadBonuses(rewardMultiplier = 1.15)
        )
    )

    private val cinderTechs: List<ResearchDef> = listOf(
        ResearchDef(
            id = CINDER_PLATES,
            name = "Plaques de blindage",
            description = "Des plaques d'acier martelées à la main, payées au prix fort et jamais volées.",
            effectSummary = "+1 armure",
            cost = Resources(credits = 0, alloys = 35, xenon = 0, science = 8),
            faction = Faction.CINDER_LEGION,
            bonuses = SquadBonuses(armor = 1)
        ),
        ResearchDef(
            id = CINDER_AMMO,
            name = "Munitions perforantes",
            description = "Des balles à noyau d'alliage lourd qui traversent les couverts et les armures.",
            effectSummary = "+1 dégâts à distance",
            cost = Resources(credits = 0, alloys = 30, xenon = 0, science = 8),
            faction = Faction.CINDER_LEGION,
            bonuses = SquadBonuses(rangedDamage = 1)
        ),
        ResearchDef(
            id = CINDER_TARGETING,
            name = "Viseurs de campagne",
            description = "Des optiques de siège réglées au millimètre par les armuriers de la Légion.",
            effectSummary = "+8 visée",
            cost = Resources(credits = 0, alloys = 25, xenon = 10, science = 10),
            prerequisites = listOf(CINDER_AMMO),
            faction = Faction.CINDER_LEGION,
            bonuses = SquadBonuses(aim = 8)
        ),
        ResearchDef(
            id = CINDER_EXOSKELETON,
            name = "Exosquelette de siège",
            description = "Des vérins hydrauliques de chantier transformés en jambes de guerre.",
            effectSummary = "+1 mobilité",
            cost = Resources(credits = 0, alloys = 25, xenon = 10, science = 10),
            faction = Faction.CINDER_LEGION,
            bonuses = SquadBonuses(mobility = 1)
        ),
        ResearchDef(
            id = CINDER_THERMOBARIC,
            name = "Charges thermobariques",
            description = "Des charges à double détonation qui vident une pièce de son air et de ses occupants.",
            effectSummary = "Rayon de grenade +1 et dégâts de grenade +1",
            cost = Resources(credits = 0, alloys = 30, xenon = 15, science = 12),
            prerequisites = listOf(CINDER_EXOSKELETON),
            faction = Faction.CINDER_LEGION,
            bonuses = SquadBonuses(grenadeRadiusBonus = 1, grenadeDamageBonus = 1)
        ),
        ResearchDef(
            id = CINDER_FORTIFICATION,
            name = "Retranchement lourd",
            description = "Des plaques de poitrine et des renforts de fortune qui transforment un soldat en mur.",
            effectSummary = "+3 PV max et +1 armure",
            cost = Resources(credits = 0, alloys = 35, xenon = 10, science = 12),
            prerequisites = listOf(CINDER_PLATES),
            faction = Faction.CINDER_LEGION,
            bonuses = SquadBonuses(maxHp = 3, armor = 1)
        ),
        ResearchDef(
            id = CINDER_AEGIS,
            name = "Égide cendrée",
            description = "Un générateur de champ portatif qui encaisse le premier tir et se recharge au sang.",
            effectSummary = "Absorbe jusqu'à 2 dégâts du premier coup reçu par unité et par bataille (le surplus éventuel passe)",
            cost = Resources(credits = 0, alloys = 35, xenon = 15, science = 14),
            prerequisites = listOf(CINDER_PLATES),
            faction = Faction.CINDER_LEGION,
            bonuses = SquadBonuses(firstHitShield = 2)
        ),
        ResearchDef(
            id = CINDER_DISCIPLINE,
            name = "Discipline de fer",
            description = "Les consignes de tir se transmettent d'un soldat à l'autre sans un mot de trop.",
            effectSummary = "+15 visée en Overwatch et +8 au bonus de Marquage",
            cost = Resources(credits = 0, alloys = 25, xenon = 10, science = 14),
            prerequisites = listOf(CINDER_TARGETING),
            faction = Faction.CINDER_LEGION,
            bonuses = SquadBonuses(overwatchBonus = 15, markBonus = 8)
        ),
        ResearchDef(
            id = CINDER_CONTRACTS,
            name = "Contrats de guerre",
            description = "Des clauses de prime et des intermédiaires complaisants gonflent chaque paiement.",
            effectSummary = "+15% de récompenses",
            cost = Resources(credits = 30, alloys = 20, xenon = 0, science = 10),
            prerequisites = listOf(CINDER_AMMO),
            faction = Faction.CINDER_LEGION,
            bonuses = SquadBonuses(rewardMultiplier = 1.15)
        ),
        ResearchDef(
            id = CINDER_WORKSHOPS,
            name = "Ateliers de campagne",
            description = "Des forges mobiles réparent armes et blindages entre deux contrats.",
            effectSummary = "+3 au soin",
            cost = Resources(credits = 0, alloys = 25, xenon = 10, science = 12),
            prerequisites = listOf(CINDER_EXOSKELETON),
            faction = Faction.CINDER_LEGION,
            bonuses = SquadBonuses(repairBonus = 3)
        )
    )

    val all: List<ResearchDef> = humanTechs + voidTechs + cinderTechs

    fun forFaction(faction: Faction): List<ResearchDef> = all.filter { it.faction == faction }

    fun byId(id: String): ResearchDef? = all.firstOrNull { it.id == id }
}
