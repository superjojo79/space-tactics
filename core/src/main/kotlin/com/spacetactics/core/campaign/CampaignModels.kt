package com.spacetactics.core.campaign

import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.Faction
import com.spacetactics.core.model.MapSize
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.SquadBonuses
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
    val prerequisites: List<String> = emptyList(),
    val faction: Faction = Faction.HUMAN_ARCHIVE,
    val bonuses: SquadBonuses = SquadBonuses()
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
    val lastReport: String = "",
    val faction: Faction = Faction.HUMAN_ARCHIVE,
    /**
     * Sélection explicite des opérateurs à déployer, sous forme d'identifiants de roster
     * ordonnés (jusqu'à 4). Une liste vide signifie « sélection automatique » : les 4 meilleurs
     * opérateurs selon le tri par défaut (niveau, XP, éliminations, id) partent en mission.
     * Les identifiants absents du roster sont ignorés et les doublons dédupliqués.
     */
    val selectedSquad: List<Long> = emptyList()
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

    const val VOID_CHAPTER_1_TITLE = "Chapitre I — L'éveil de la Ruche"
    const val VOID_CHAPTER_2_TITLE = "Chapitre II — Les chiens de l'Arche"
    const val VOID_CHAPTER_3_TITLE = "Chapitre III — L'ère du silence"

    val voidMissions: List<CampaignMissionDef> = listOf(
        CampaignMissionDef(
            index = 0,
            chapter = 0,
            chapterTitle = VOID_CHAPTER_1_TITLE,
            title = "La première faim",
            briefing = "La Ruche s'éveille dans les profondeurs d'une géante gazeuse et sa première faim ne connaît ni pacte ni pitié. " +
                "Une compagnie de la Légion Cendrée a établi un camp sur les flancs du couvoir : elle doit disparaître avant que les larves ne quittent le nid. " +
                "Déchirez leur ligne et ouvrez la voie à l'Essaim.",
            objective = ObjectiveType.ELIMINATE,
            biome = Biome.HIVE,
            faction = Faction.CINDER_LEGION,
            baseEnemyCount = 3,
            mapSize = MapSize.MEDIUM,
            reward = Resources(credits = 110, alloys = 35, xenon = 8, science = 4),
            threatLabel = "Faible"
        ),
        CampaignMissionDef(
            index = 1,
            chapter = 0,
            chapterTitle = VOID_CHAPTER_1_TITLE,
            title = "Les moissonneurs",
            briefing = "Les moissonneurs cendrés pompent le xénon des dunes pour nourrir leurs machines de guerre. " +
                "Le Voile a besoin de ce sang pour grandir et aucune colonie humaine ne doit se réveiller avant la marée. " +
                "Sabotez leurs relais et laissez les hommes crier dans le noir.",
            objective = ObjectiveType.SABOTAGE,
            biome = Biome.COLONY,
            faction = Faction.CINDER_LEGION,
            baseEnemyCount = 4,
            mapSize = MapSize.MEDIUM,
            reward = Resources(credits = 130, alloys = 40, xenon = 10, science = 5),
            threatLabel = "Modérée"
        ),
        CampaignMissionDef(
            index = 2,
            chapter = 0,
            chapterTitle = VOID_CHAPTER_1_TITLE,
            title = "Le couvoir assiégé",
            briefing = "Les soldats de l'Arche ont retrouvé le couvoir et brûlent ses galeries à l'acide. " +
                "Les reines ne fuient pas : elles attendent que la marée murisse dans l'ombre. " +
                "Tenez le couvoir jusqu'au dernier assaut humain et que chaque mort nourrisse le Voile.",
            objective = ObjectiveType.SURVIVE,
            biome = Biome.HIVE,
            faction = Faction.HUMAN_ARCHIVE,
            baseEnemyCount = 4,
            mapSize = MapSize.MEDIUM,
            reward = Resources(credits = 140, alloys = 45, xenon = 12, science = 5),
            threatLabel = "Modérée"
        ),
        CampaignMissionDef(
            index = 3,
            chapter = 1,
            chapterTitle = VOID_CHAPTER_2_TITLE,
            title = "Sang sur les étoiles",
            briefing = "Les laboratoires de la station Helios dissèquent des larves vivantes pour fabriquer un poison génétique. " +
                "Un essaim d'éclaireurs doit extraire les cocons avant que l'Arche ne scelle les sas. " +
                "Survivez aux purges humaines et rapportez la lignée au Voile.",
            objective = ObjectiveType.EXTRACTION,
            biome = Biome.STATION,
            faction = Faction.HUMAN_ARCHIVE,
            baseEnemyCount = 4,
            mapSize = MapSize.MEDIUM,
            reward = Resources(credits = 160, alloys = 50, xenon = 14, science = 6),
            threatLabel = "Élevée"
        ),
        CampaignMissionDef(
            index = 4,
            chapter = 1,
            chapterTitle = VOID_CHAPTER_2_TITLE,
            title = "Les briseurs de l'Arche",
            briefing = "Le Goliath de l'Arche écrase les couvées une par une, mètre par mètre, et sa garde rapprochée tient les dômes comme une forteresse. " +
                "Chaque jour volé à la Ruche rapproche l'humanité de la victoire. " +
                "Éliminez les briseurs et la colonie tombera d'elle-même.",
            objective = ObjectiveType.ELIMINATE,
            biome = Biome.COLONY,
            faction = Faction.HUMAN_ARCHIVE,
            baseEnemyCount = 5,
            mapSize = MapSize.LARGE,
            reward = Resources(credits = 180, alloys = 55, xenon = 16, science = 7),
            threatLabel = "Élevée"
        ),
        CampaignMissionDef(
            index = 5,
            chapter = 1,
            chapterTitle = VOID_CHAPTER_2_TITLE,
            title = "La citadelle tombée",
            briefing = "La citadelle orbitale de l'Arche coordonne toute la contre-attaque et ses généraux se croient à l'abri derrière leurs boucliers. " +
                "Leurs relais de commandement sont le cœur de cette certitude. " +
                "Infiltrez les niveaux techniques, sabotez les relais et éteignez leurs yeux un par un.",
            objective = ObjectiveType.SABOTAGE,
            biome = Biome.STATION,
            faction = Faction.HUMAN_ARCHIVE,
            baseEnemyCount = 5,
            mapSize = MapSize.LARGE,
            reward = Resources(credits = 200, alloys = 65, xenon = 18, science = 7),
            threatLabel = "Très élevée"
        ),
        CampaignMissionDef(
            index = 6,
            chapter = 2,
            chapterTitle = VOID_CHAPTER_3_TITLE,
            title = "La faucheuse cendrée",
            briefing = "La Légion Cendrée a vendu sa dernière flotte au plus offrant et ses croiseurs bombardent le système entier. " +
                "Il reste un noyau de données capable de retourner leurs machines contre elles. " +
                "Extrayez-le de la station avant que les cendres ne retombent sur la Ruche.",
            objective = ObjectiveType.EXTRACTION,
            biome = Biome.STATION,
            faction = Faction.CINDER_LEGION,
            baseEnemyCount = 6,
            mapSize = MapSize.LARGE,
            reward = Resources(credits = 230, alloys = 75, xenon = 22, science = 8),
            threatLabel = "Critique"
        ),
        CampaignMissionDef(
            index = 7,
            chapter = 2,
            chapterTitle = VOID_CHAPTER_3_TITLE,
            title = "L'ère du silence",
            briefing = "La Légion a juré d'effacer le Voile du ciel et ses dernières légions débarquent sur la ruche-mère pour un assaut sans retour. " +
                "Il n'y aura ni retraite ni négociation, seulement la faim contre l'acier. " +
                "Dévorez la dernière armée des cendres et que le silence soit votre règne.",
            objective = ObjectiveType.ELIMINATE,
            biome = Biome.HIVE,
            faction = Faction.CINDER_LEGION,
            baseEnemyCount = 6,
            mapSize = MapSize.LARGE,
            reward = Resources(credits = 300, alloys = 100, xenon = 35, science = 12),
            threatLabel = "Apocalyptique"
        )
    )

    const val CINDER_CHAPTER_1_TITLE = "Chapitre I — Le pacte des cendres"
    const val CINDER_CHAPTER_2_TITLE = "Chapitre II — La guerre des contrats"
    const val CINDER_CHAPTER_3_TITLE = "Chapitre III — Le trône de cendre"

    val cinderMissions: List<CampaignMissionDef> = listOf(
        CampaignMissionDef(
            index = 0,
            chapter = 0,
            chapterTitle = CINDER_CHAPTER_1_TITLE,
            title = "Contrat de nettoyage",
            briefing = "Un consortium de Mars paie la Légion pour nettoyer une colonie infestée par l'Essaim. " +
                "Le contrat ne précise ni les risques ni le nombre de créatures, mais les cendrés ne signent jamais sans garantie. " +
                "Éliminez la meute et encaissez l'acompte avant que le client ne change d'avis.",
            objective = ObjectiveType.ELIMINATE,
            biome = Biome.COLONY,
            faction = Faction.VOID_SWARM,
            baseEnemyCount = 3,
            mapSize = MapSize.MEDIUM,
            reward = Resources(credits = 110, alloys = 35, xenon = 8, science = 4),
            threatLabel = "Faible"
        ),
        CampaignMissionDef(
            index = 1,
            chapter = 0,
            chapterTitle = CINDER_CHAPTER_1_TITLE,
            title = "Les puits de xénon",
            briefing = "Les puits de xénon de K-17 alimentent toute la flotte humaine en carburant et la Légion veut couper le robinet avant de revendre sa propre réserve. " +
                "Les créatures du Voile rôdent déjà autour des derricks. " +
                "Sabotez les relais et laissez la colonie crier au secours.",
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
            chapterTitle = CINDER_CHAPTER_1_TITLE,
            title = "Convoi sous le feu",
            briefing = "Un convoi de munitions loué à la Légion est bloqué dans la station Kepler-9 et l'Essaim a déjà rongé les ponts inférieurs. " +
                "Le fret vaut plus cher que la vie des hommes qui le gardent. " +
                "Extrayez les caisses et les ingénieurs avant que la ruche ne referme ses mandibules.",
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
            chapterTitle = CINDER_CHAPTER_2_TITLE,
            title = "Le contrat trahi",
            briefing = "L'Arche a envoyé une escouade saisir les avoirs de la Légion et effacer les preuves du contrat. " +
                "Les cendrés n'oublient pas les trahisons et savent encore tenir une position. " +
                "Tenez la station jusqu'à l'arrivée du convoi et donnez à l'Arche une leçon de comptabilité.",
            objective = ObjectiveType.SURVIVE,
            biome = Biome.STATION,
            faction = Faction.HUMAN_ARCHIVE,
            baseEnemyCount = 4,
            mapSize = MapSize.MEDIUM,
            reward = Resources(credits = 160, alloys = 50, xenon = 14, science = 6),
            threatLabel = "Élevée"
        ),
        CampaignMissionDef(
            index = 4,
            chapter = 1,
            chapterTitle = CINDER_CHAPTER_2_TITLE,
            title = "Les chiens de l'Arche",
            briefing = "Les chiens de garde de l'Arche tiennent la colonie Erebus et protègent les officiers qui ont trahi la Légion. " +
                "Ils portent l'armure et la certitude des gens qui n'ont jamais perdu. " +
                "Brisez leur ligne et prenez leurs plaques avant que la nouvelle ne se répande.",
            objective = ObjectiveType.ELIMINATE,
            biome = Biome.COLONY,
            faction = Faction.HUMAN_ARCHIVE,
            baseEnemyCount = 5,
            mapSize = MapSize.LARGE,
            reward = Resources(credits = 180, alloys = 55, xenon = 16, science = 7),
            threatLabel = "Élevée"
        ),
        CampaignMissionDef(
            index = 5,
            chapter = 1,
            chapterTitle = CINDER_CHAPTER_2_TITLE,
            title = "Le quartier général tombe",
            briefing = "Le QG orbitaire de l'Arche a sous-estimé le prix du sang cendré et ses relais de commandement sont le cœur de la défense humaine. " +
                "Une fois ces relais éteints, plus personne ne donnera d'ordres aux colonies. " +
                "Sabotez-les, et la Légion dictera ses conditions au milieu des ruines.",
            objective = ObjectiveType.SABOTAGE,
            biome = Biome.STATION,
            faction = Faction.HUMAN_ARCHIVE,
            baseEnemyCount = 5,
            mapSize = MapSize.LARGE,
            reward = Resources(credits = 200, alloys = 65, xenon = 18, science = 7),
            threatLabel = "Très élevée"
        ),
        CampaignMissionDef(
            index = 6,
            chapter = 2,
            chapterTitle = CINDER_CHAPTER_3_TITLE,
            title = "La ruche en feu",
            briefing = "Le Voile a répliqué en inondant la ceinture de spores et les ingénieurs cendrés ont trouvé un nid de données génétiques à revendre au plus haut prix. " +
                "La Ruche brûle déjà de partout, mais elle garde encore ses couvées les plus précieuses. " +
                "Extrayez la cargaison et brûlez tout le reste sans regarder en arrière.",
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
            chapterTitle = CINDER_CHAPTER_3_TITLE,
            title = "Le dernier contrat",
            briefing = "Le dernier contrat de la Légion est un suicide déguisé : purger la ruche-mère et livrer sa reine morte à l'Arche. " +
                "Les signataires ont déjà encaissé et plus personne ne croit au retour des mercenaires. " +
                "Il ne reste qu'à survivre assez longtemps pour changer les termes du paiement.",
            objective = ObjectiveType.ELIMINATE,
            biome = Biome.HIVE,
            faction = Faction.VOID_SWARM,
            baseEnemyCount = 6,
            mapSize = MapSize.LARGE,
            reward = Resources(credits = 300, alloys = 100, xenon = 35, science = 12),
            threatLabel = "Apocalyptique"
        )
    )

    fun missionsFor(faction: Faction): List<CampaignMissionDef> = when (faction) {
        Faction.HUMAN_ARCHIVE -> missions
        Faction.VOID_SWARM -> voidMissions
        Faction.CINDER_LEGION -> cinderMissions
    }

    fun endingTitle(faction: Faction): String = when (faction) {
        Faction.HUMAN_ARCHIVE -> "L'AUBE NOIRE EST DERRIÈRE VOUS"
        Faction.VOID_SWARM -> "LE SILENCE EST NOTRE PROIE"
        Faction.CINDER_LEGION -> "LE DERNIER CONTRAT EST SIGNÉ"
    }

    fun endingText(faction: Faction): String = when (faction) {
        Faction.HUMAN_ARCHIVE -> "La Ruche est réduite au silence et la Légion Cendrée a payé sa trahison. " +
            "Les noms tombés au combat restent gravés dans les anneaux de l'Arche. L'espace, lui, n'a pas fini de murmurer."
        Faction.VOID_SWARM -> "La Ruche a dévoré l'Arche et brisé la Légion. Le système n'est plus qu'un verger offert au Voile : " +
            "dans le silence des stations, la faim est enfin rassasiée."
        Faction.CINDER_LEGION -> "L'Arche est tombée, l'Essaim est enchaîné et la Légion tient désormais les clés du système. " +
            "Le dernier contrat est signé dans le sang ; les cendres n'ont plus besoin de maître."
    }

    fun endingReportSummary(faction: Faction): String = when (faction) {
        Faction.HUMAN_ARCHIVE -> "l'aube noire est repoussée et le système est sauvé"
        Faction.VOID_SWARM -> "le Voile a dévoré l'Arche et la Légion, et le silence règne sur le système"
        Faction.CINDER_LEGION -> "la Légion tient le système et le dernier contrat est signé"
    }
}
