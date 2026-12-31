package com.spacetactics.core.campaign

/**
 * Catalogue des technologies de campagne.
 * Les coûts suivent l'ordre science / alliages / xénon / crédits.
 */
object ResearchCatalog {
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

    val all: List<ResearchDef> = listOf(
        ResearchDef(
            id = BALLISTICS,
            name = "Balistique avancée",
            description = "Canons magnétiques recalibrés et munitions perforantes pour toute l'escouade.",
            effectSummary = "+1 dégâts à distance",
            cost = Resources(credits = 0, alloys = 30, xenon = 0, science = 8)
        ),
        ResearchDef(
            id = OPTICS,
            name = "Optiques prédictives",
            description = "Des lunettes à compensation quantique anticipent la trajectoire des cibles.",
            effectSummary = "+8 visée",
            cost = Resources(credits = 0, alloys = 30, xenon = 10, science = 10),
            prerequisites = listOf(BALLISTICS)
        ),
        ResearchDef(
            id = ALLOYS,
            name = "Alliages réactifs",
            description = "Des plaques composites qui durcissent sous l'impact.",
            effectSummary = "+1 armure",
            cost = Resources(credits = 0, alloys = 40, xenon = 0, science = 10)
        ),
        ResearchDef(
            id = REACTIVE,
            name = "Blindage réactif",
            description = "Un maillage de capteurs et de plaques explosives encaisse les premiers chocs.",
            effectSummary = "+3 PV max et +1 armure",
            cost = Resources(credits = 0, alloys = 35, xenon = 25, science = 14),
            prerequisites = listOf(ALLOYS)
        ),
        ResearchDef(
            id = KINETICS,
            name = "Fluides cinétiques",
            description = "Des exosquelettes à amortisseurs hydrauliques fluidifient chaque déplacement.",
            effectSummary = "+1 mobilité",
            cost = Resources(credits = 0, alloys = 20, xenon = 20, science = 12)
        ),
        ResearchDef(
            id = NANO,
            name = "Nano-réparation",
            description = "Des essaims de nanites réparent les tissus et les armures en pleine bataille.",
            effectSummary = "+3 au soin",
            cost = Resources(credits = 0, alloys = 20, xenon = 15, science = 10),
            prerequisites = listOf(OPTICS)
        ),
        ResearchDef(
            id = PLASMA,
            name = "Explosifs à plasma",
            description = "Des charges de plasma compactes dont la déflagration engloutit le décor.",
            effectSummary = "Rayon de grenade +1 et dégâts de grenade +1",
            cost = Resources(credits = 0, alloys = 30, xenon = 25, science = 14),
            prerequisites = listOf(KINETICS)
        ),
        ResearchDef(
            id = ADAPTIVE,
            name = "Bouclier adaptatif",
            description = "Un champ d'énergie qui absorbe les premiers tirs de chaque engagement.",
            effectSummary = "Absorbe 2 dégâts du premier coup reçu par unité et par bataille",
            cost = Resources(credits = 0, alloys = 30, xenon = 30, science = 16),
            prerequisites = listOf(ALLOYS)
        ),
        ResearchDef(
            id = DISTRIBUTED,
            name = "Ciblage distribué",
            description = "Un réseau de désignation partagé entre les viseurs de toute l'escouade.",
            effectSummary = "+15 visée en Overwatch et +8 au bonus de Marquage",
            cost = Resources(credits = 0, alloys = 30, xenon = 20, science = 16),
            prerequisites = listOf(OPTICS)
        ),
        ResearchDef(
            id = LOGISTICS,
            name = "Logistique orbitale",
            description = "Des cônes de fret et des relais de saut optimisent chaque livraison de butin.",
            effectSummary = "+15% de récompenses",
            cost = Resources(credits = 30, alloys = 20, xenon = 0, science = 12),
            prerequisites = listOf(BALLISTICS)
        )
    )

    fun byId(id: String): ResearchDef? = all.firstOrNull { it.id == id }
}
