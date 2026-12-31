package com.spacetactics.core.campaign

import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.Faction
import com.spacetactics.core.model.MapSize
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.UnitClass
import kotlin.math.roundToInt

/** Ressources de la campagne. Les valeurs sont toujours positives ou nulles. */
data class Resources(
    val credits: Int = 0,
    val alloys: Int = 0,
    val xenon: Int = 0,
    val science: Int = 0
) {
    operator fun plus(other: Resources): Resources = Resources(
        credits = credits + other.credits,
        alloys = alloys + other.alloys,
        xenon = xenon + other.xenon,
        science = science + other.science
    )

    /** Soustraction défensive : aucune ressource ne descend sous zéro. */
    operator fun minus(other: Resources): Resources = Resources(
        credits = (credits - other.credits).coerceAtLeast(0),
        alloys = (alloys - other.alloys).coerceAtLeast(0),
        xenon = (xenon - other.xenon).coerceAtLeast(0),
        science = (science - other.science).coerceAtLeast(0)
    )

    fun canAfford(cost: Resources): Boolean =
        credits >= cost.credits && alloys >= cost.alloys &&
            xenon >= cost.xenon && science >= cost.science

    fun times(factor: Double): Resources = Resources(
        credits = (credits * factor).roundToInt(),
        alloys = (alloys * factor).roundToInt(),
        xenon = (xenon * factor).roundToInt(),
        science = (science * factor).roundToInt()
    )
}

enum class BaseModule(val label: String, val description: String, val effectLabel: String) {
    COMMAND(
        "QG",
        "Centre de commandement de la campagne : coordonne les opérations et négocie les récompenses.",
        "Récompenses de mission +10% par niveau au-delà du premier"
    ),
    BARRACKS(
        "Caserne",
        "Quartiers de l'escouade : accueille de nouvelles recrues entre deux missions.",
        "+2 places dans l'escouade par niveau au-delà du premier"
    ),
    WORKSHOP(
        "Atelier",
        "Atelier d'armement : améliore les armes et les protections de toute l'escouade.",
        "+1 dégâts à distance et +1 armure par niveau au-delà du premier"
    ),
    LABORATORY(
        "Laboratoire",
        "Laboratoire scientifique : optimise l'exploitation du xénon et de la science.",
        "Science gagnée +25% par niveau au-delà du premier"
    )
}

data class ModuleLevels(
    val command: Int = 1,
    val barracks: Int = 1,
    val workshop: Int = 1,
    val laboratory: Int = 1
) {
    fun level(module: BaseModule): Int = when (module) {
        BaseModule.COMMAND -> command
        BaseModule.BARRACKS -> barracks
        BaseModule.WORKSHOP -> workshop
        BaseModule.LABORATORY -> laboratory
    }

    fun withLevel(module: BaseModule, level: Int): ModuleLevels = when (module) {
        BaseModule.COMMAND -> copy(command = level)
        BaseModule.BARRACKS -> copy(barracks = level)
        BaseModule.WORKSHOP -> copy(workshop = level)
        BaseModule.LABORATORY -> copy(laboratory = level)
    }
}

data class RosterUnit(
    val id: Long,
    val name: String,
    val cls: UnitClass,
    val level: Int = 1,
    val xp: Int = 0,
    val kills: Int = 0
)

data class ResearchDef(
    val id: String,
    val name: String,
    val description: String,
    val effectSummary: String,
    val cost: Resources,
    val prerequisites: List<String> = emptyList()
)

data class CampaignMissionDef(
    val index: Int,
    val chapter: Int,
    val chapterTitle: String,
    val title: String,
    val briefing: String,
    val objective: ObjectiveType,
    val biome: Biome,
    val faction: Faction,
    val baseEnemyCount: Int,
    val mapSize: MapSize,
    val reward: Resources,
    val threatLabel: String
)

data class CampaignState(
    val runSeed: Long,
    val difficulty: Difficulty,
    val missionIndex: Int = 0,
    val resources: Resources,
    val modules: ModuleLevels = ModuleLevels(),
    val researched: Set<String> = emptySet(),
    val roster: List<RosterUnit>,
    val nextRosterId: Long = 5,
    val completed: Boolean = false,
    val failedAttempts: Int = 0,
    val lastReport: String = ""
)

data class CampaignActionResult(val success: Boolean, val message: String)

object CampaignContent {
    const val MISSION_COUNT = 8
    const val MAX_MODULE_LEVEL = 3

    const val CHAPTER_1_TITLE = "Chapitre I — Le signal fantôme"
    const val CHAPTER_2_TITLE = "Chapitre II — La Légion Cendrée"
    const val CHAPTER_3_TITLE = "Chapitre III — La gueule de la Ruche"

    val missions: List<CampaignMissionDef> = listOf(
        CampaignMissionDef(
            index = 0,
            chapter = 0,
            chapterTitle = CHAPTER_1_TITLE,
            title = "Le signal fantôme",
            briefing = "Une balise morte de la station Kepler-9 émet soudain un chant qui n'appartient à aucun langage humain. " +
                "Envoyez votre escouade identifier la source avant que l'Essaim du Voile ne referme son piège. " +
                "Ce n'est que le premier écho d'une menace bien plus vaste.",
            objective = ObjectiveType.ELIMINATE,
            biome = Biome.STATION,
            faction = Faction.VOID_SWARM,
            baseEnemyCount = 3,
            mapSize = MapSize.MEDIUM,
            reward = Resources(credits = 110, alloys = 35, xenon = 8, science = 4),
            threatLabel = "Faible"
        ),
        CampaignMissionDef(
            index = 1,
            chapter = 0,
            chapterTitle = CHAPTER_1_TITLE,
            title = "Cendres de K-17",
            briefing = "La colonie de K-17 ne répond plus : ses dômes ne sont que cendres et sa récolte de xénon a été saccagée. " +
                "Sabotez les relais de l'Essaim avant qu'il ne transforme la planète en ruche. " +
                "Les survivants murmurent qu'une main humaine a guidé les créatures.",
            objective = ObjectiveType.SABOTAGE,
            biome = Biome.COLONY,
            faction = Faction.VOID_SWARM,
            baseEnemyCount = 4,
            mapSize = MapSize.MEDIUM,
            reward = Resources(credits = 130, alloys = 40, xenon = 10, science = 5),
            threatLabel = "Modérée"
        ),
        CampaignMissionDef(
            index = 2,
            chapter = 0,
            chapterTitle = CHAPTER_1_TITLE,
            title = "Relais Occam",
            briefing = "Le relais Occam est le seul canal encore ouvert vers la flotte. " +
                "L'Essaim l'assiège pour couper l'humanité de ses renforts. " +
                "Extrayez les données et votre escouade avant que la station ne tombe.",
            objective = ObjectiveType.EXTRACTION,
            biome = Biome.STATION,
            faction = Faction.VOID_SWARM,
            baseEnemyCount = 4,
            mapSize = MapSize.MEDIUM,
            reward = Resources(credits = 140, alloys = 45, xenon = 12, science = 5),
            threatLabel = "Modérée"
        ),
        CampaignMissionDef(
            index = 3,
            chapter = 1,
            chapterTitle = CHAPTER_2_TITLE,
            title = "Sept nuits de siège",
            briefing = "Une brèche s'est ouverte sous les dômes abandonnés de Mars et, chaque nuit, l'Essaim en sort un peu plus nombreux. " +
                "Tenez sept nuits, le temps que le QG déchiffre le signal fantôme. " +
                "Au matin du septième jour, une silhouette en armure cendrée est apparue parmi les monstres.",
            objective = ObjectiveType.SURVIVE,
            biome = Biome.COLONY,
            faction = Faction.VOID_SWARM,
            baseEnemyCount = 4,
            mapSize = MapSize.MEDIUM,
            reward = Resources(credits = 160, alloys = 50, xenon = 14, science = 6),
            threatLabel = "Élevée"
        ),
        CampaignMissionDef(
            index = 4,
            chapter = 1,
            chapterTitle = CHAPTER_2_TITLE,
            title = "Les chiens de Mars",
            briefing = "La Légion Cendrée, vendue à l'Essaim, sort de l'ombre et frappe les convois de Mars. " +
                "Ses chiens de guerre ne feront aucun quartier. " +
                "Éliminez leur meute avant qu'elle n'atteigne le cœur de la colonie.",
            objective = ObjectiveType.ELIMINATE,
            biome = Biome.COLONY,
            faction = Faction.CINDER_LEGION,
            baseEnemyCount = 5,
            mapSize = MapSize.LARGE,
            reward = Resources(credits = 180, alloys = 55, xenon = 16, science = 7),
            threatLabel = "Élevée"
        ),
        CampaignMissionDef(
            index = 5,
            chapter = 1,
            chapterTitle = CHAPTER_2_TITLE,
            title = "Trahison en orbite",
            briefing = "Un officier du QG a livré les codes orbitaux à la Légion Cendrée, et les stations tombent les unes après les autres. " +
                "Sabotez le relais de commandement adverse et coupez la tête de la trahison. " +
                "Les dernières transmissions pointent vers une ruche tapie au-delà de la ceinture.",
            objective = ObjectiveType.SABOTAGE,
            biome = Biome.STATION,
            faction = Faction.CINDER_LEGION,
            baseEnemyCount = 5,
            mapSize = MapSize.LARGE,
            reward = Resources(credits = 200, alloys = 65, xenon = 18, science = 7),
            threatLabel = "Très élevée"
        ),
        CampaignMissionDef(
            index = 6,
            chapter = 2,
            chapterTitle = CHAPTER_3_TITLE,
            title = "La gueule de la Ruche",
            briefing = "Le signal fantôme mène droit à une ruche immense, tapie dans l'ombre d'une géante gazeuse. " +
                "Ses tunnels résonnent de milliers de carapaces et la reine y garde le noyau du signal. " +
                "Extrayez le noyau de données et l'escouade avant que la Ruche ne se referme sur vous.",
            objective = ObjectiveType.EXTRACTION,
            biome = Biome.HIVE,
            faction = Faction.VOID_SWARM,
            baseEnemyCount = 6,
            mapSize = MapSize.LARGE,
            reward = Resources(credits = 230, alloys = 75, xenon = 22, science = 8),
            threatLabel = "Critique"
        ),
        CampaignMissionDef(
            index = 7,
            chapter = 2,
            chapterTitle = CHAPTER_3_TITLE,
            title = "L'aube noire",
            briefing = "La Ruche a sonné l'ultime assaut : une marée de créatures fond sur le système. " +
                "Il n'y a plus de repli, plus de renforts, plus d'ordre à attendre. " +
                "Tenez la ligne et éliminez la reine, ou l'aube ne se lèvera jamais.",
            objective = ObjectiveType.ELIMINATE,
            biome = Biome.HIVE,
            faction = Faction.VOID_SWARM,
            baseEnemyCount = 6,
            mapSize = MapSize.LARGE,
            reward = Resources(credits = 300, alloys = 100, xenon = 35, science = 12),
            threatLabel = "Apocalyptique"
        )
    )
}
