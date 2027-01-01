package com.spacetactics.core.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class Team { PLAYER, ENEMY }

enum class UnitClass(val label: String) {
    ASSAULT("Assaut"),
    MARKSMAN("Tireur"),
    TECHNICIAN("Technicien"),
    SCOUT("Éclaireur"),
    VOID_RAVAGER("Ravageur"),
    VOID_SPITTER("Cracheur"),
    VOID_WEAVER("Tisseur"),
    VOID_STALKER("Traqueur"),
    CINDER_BREACHER("Briseur"),
    CINDER_SHARPSHOOTER("Longue-vue"),
    CINDER_SAPPER("Sapeur"),
    CINDER_RAIDER("Pillard")
}

enum class EnemyArchetype {
    LARVA, VOID_TROOPER, SENTINEL, SPECTER,
    LEGION_MERC, LEGION_HEAVY, LEGION_SNIPER,
    COLOSSUS,
    CINDER_COMMANDER,
    HUMAN_TROOPER, HUMAN_HEAVY, HUMAN_SNIPER, HUMAN_SPEC_OPS, HUMAN_COMMANDER
}

/**
 * Boss de faction : jamais promu élite, grenade lourde et rendu agrandi.
 * Source unique de vérité partagée par le catalogue, la génération, l'IA et le rendu.
 */
val EnemyArchetype.isBoss: Boolean
    get() = this == EnemyArchetype.COLOSSUS ||
        this == EnemyArchetype.HUMAN_COMMANDER ||
        this == EnemyArchetype.CINDER_COMMANDER

enum class Faction(
    val label: String,
    val shortLabel: String,
    val doctrineLabel: String,
    val summary: String,
    val baseLabel: String,
    val researchLabel: String
) {
    HUMAN_ARCHIVE(
        "Arche humaine",
        "Arche",
        "Protocole Arkhé",
        "Polyvalence, blindage et logistique. L'Arche tient la ligne face à l'Essaim et à la Légion.",
        "Arche orbitale",
        "Bureau scientifique"
    ),
    VOID_SWARM(
        "Essaim du Voile",
        "Essaim",
        "Instinct de la Ruche",
        "Voracité, mobilité et régénération. Le Voile pullule de xénon et de science, mais manque de crédits.",
        "Ruche-mère",
        "Chambre de mutation"
    ),
    CINDER_LEGION(
        "Légion Cendrée",
        "Légion",
        "Doctrine des Cendres",
        "Blindage, feu nourri et contrats. La Légion roule sur les crédits et les alliages, mais la science se paie cher.",
        "Forge des Cendres",
        "Bureau des contrats"
    )
}

enum class Biome(val label: String) {
    STATION("Station orbitale"),
    COLONY("Colonie de Mars"),
    HIVE("Ruche du Voile")
}

enum class TileType {
    FLOOR, WALL, HALF_COVER, FULL_COVER, EXPLOSIVE, RUBBLE, VOID
}

enum class ObjectiveType(val label: String) {
    ELIMINATE("Élimination"),
    SABOTAGE("Sabotage"),
    EXTRACTION("Extraction"),
    SURVIVE("Survie")
}

enum class ObjectiveKind { RELAY, TERMINAL }

enum class Difficulty(
    val label: String,
    val enemyHpBonus: Int,
    val enemyAimBonus: Int,
    val enemyCountModifier: Int,
    val rewardMultiplier: Double
) {
    RECRUIT("Recrue", -1, -4, -1, 0.85),
    VETERAN("Vétéran", 0, 0, 0, 1.0),
    NIGHTMARE("Cauchemar", 2, 5, 1, 1.35)
}

enum class Phase { PLAYER, ENEMY, VICTORY, DEFEAT }

enum class AbilityType(val label: String, val hint: String) {
    FRAG_GRENADE("Grenade", "Zone : dégâts et destruction du décor"),
    STEADY_AIM("Tir calibré", "Termine l'action : +25 visée au prochain tir"),
    NANO_REPAIR("Nano-réparation", "Soigne un allié à portée"),
    MARK_TARGET("Marquage", "Expose une cible : +20 visée pour l'escouade")
}

enum class EnemyDensity(val label: String) { LOW("Faible"), NORMAL("Normale"), HIGH("Élevée") }

enum class MapSize(val width: Int, val height: Int, val label: String) {
    SMALL(16, 10, "Petite"),
    MEDIUM(20, 12, "Moyenne"),
    LARGE(24, 14, "Grande")
}

data class Pos(val x: Int, val y: Int) {
    fun chebyshevTo(other: Pos): Int = max(abs(x - other.x), abs(y - other.y))
    fun manhattanTo(other: Pos): Int = abs(x - other.x) + abs(y - other.y)
    fun offset(dx: Int, dy: Int): Pos = Pos(x + dx, y + dy)
    fun neighbors(): List<Pos> = listOf(
        Pos(x + 1, y), Pos(x - 1, y), Pos(x, y + 1), Pos(x, y - 1)
    )
}

data class Tile(
    val type: TileType = TileType.FLOOR,
    val hp: Int = 0,
    val maxHp: Int = 0
) {
    val isDestructible: Boolean get() = maxHp > 0 && hp > 0 && type != TileType.RUBBLE
    val blocksMovement: Boolean get() = type != TileType.FLOOR && type != TileType.RUBBLE
    val blocksLineOfSight: Boolean get() = type == TileType.WALL
    val coverFactor: Double
        get() = if (hp <= 0) 0.0 else when (type) {
            TileType.HALF_COVER -> 1.0
            TileType.FULL_COVER, TileType.WALL -> 2.0
            else -> 0.0
        }

    companion object {
        fun destructible(type: TileType, hp: Int): Tile = Tile(type = type, hp = hp, maxHp = hp)
    }
}

data class GameMap(
    val width: Int,
    val height: Int,
    val tiles: MutableList<Tile>,
    val biome: Biome = Biome.STATION,
    val seed: Long = 0L
) {
    init {
        require(width > 0 && height > 0) { "Dimensions invalides" }
        require(tiles.size == width * height) { "Grille incohérente" }
    }

    fun inBounds(x: Int, y: Int): Boolean = x in 0 until width && y in 0 until height
    fun inBounds(pos: Pos): Boolean = inBounds(pos.x, pos.y)
    fun get(x: Int, y: Int): Tile = tiles[y * width + x]
    fun get(pos: Pos): Tile = get(pos.x, pos.y)
    fun set(pos: Pos, tile: Tile) { tiles[pos.y * width + pos.x] = tile }
    fun passable(pos: Pos): Boolean = inBounds(pos) && get(pos).blocksMovement.not()
    fun tileAt(pos: Pos): Tile? = if (inBounds(pos)) get(pos) else null
    fun copyMap(): GameMap = copy(tiles = tiles.toMutableList())

    /** Bonus défensif (0, 20 ou 35) apporté par un couvert adjacent face à l'attaquant. */
    fun coverBonus(target: Pos, attacker: Pos): Int {
        val vx = (attacker.x - target.x).toDouble()
        val vy = (attacker.y - target.y).toDouble()
        val distance = kotlin.math.sqrt(vx * vx + vy * vy)
        if (distance <= 1.01) return 0
        var best = 0.0
        for (dy in -1..1) for (dx in -1..1) {
            if (dx == 0 && dy == 0) continue
            val coverPos = Pos(target.x + dx, target.y + dy)
            if (!inBounds(coverPos)) continue
            val tile = get(coverPos)
            if (!tile.isDestructible || tile.coverFactor <= 0.0) continue
            val coverLength = kotlin.math.sqrt((dx * dx + dy * dy).toDouble())
            val cosine = (dx * vx + dy * vy) / (coverLength * distance)
            if (cosine >= 0.45) best = max(best, tile.coverFactor)
        }
        return when {
            best >= 2.0 -> 35
            best >= 1.0 -> 20
            else -> 0
        }
    }
}

data class Weapon(
    val name: String,
    val minDamage: Int,
    val maxDamage: Int,
    val range: Int,
    val aimBonus: Int,
    val critChance: Int
) {
    val optimalRange: Int get() = max(1, (range * 0.6).toInt())
}

data class SquadBonuses(
    val rangedDamage: Int = 0,
    val armor: Int = 0,
    val aim: Int = 0,
    val mobility: Int = 0,
    val maxHp: Int = 0,
    val grenadeRadiusBonus: Int = 0,
    val grenadeDamageBonus: Int = 0,
    val repairBonus: Int = 0,
    val markBonus: Int = 0,
    val overwatchBonus: Int = 0,
    val firstHitShield: Int = 0,
    val rewardMultiplier: Double = 1.0
)

/**
 * Unité de combat mutable, possédée par l'état de bataille.
 *
 * Les champs `var` (position, PV, PA, postures, [kills], ...) sont mutés en place par les
 * méthodes de `BattleEngine` : une référence conservée vers une unité de `BattleState.units`
 * voit donc toujours l'état courant, sans copie ni remplacement dans la liste. Les champs
 * `val` décrivent l'identité et les statistiques de base, fixes pendant la bataille.
 */
data class Unit(
    val id: Int,
    val name: String,
    val team: Team,
    val cls: UnitClass? = null,
    val archetype: EnemyArchetype? = null,
    var x: Int,
    var y: Int,
    val maxHp: Int,
    var hp: Int,
    val armor: Int,
    val aim: Int,
    val mobility: Int,
    val weapon: Weapon,
    val ability: AbilityType? = null,
    var abilityCharges: Int = 0,
    val abilityMaxCharges: Int = 0,
    var ap: Int = 2,
    val maxAp: Int = 2,
    var alive: Boolean = true,
    var hidden: Boolean = false,
    var hunkered: Boolean = false,
    var overwatch: Boolean = false,
    var steadyAim: Boolean = false,
    var markedRounds: Int = 0,
    var shootUsed: Boolean = false,
    var acted: Boolean = false,
    val level: Int = 1,
    var kills: Int = 0,
    val rosterId: Long? = null,
    val elite: Boolean = false,
    val weaponTier: Int = 1,
    /** Capacité d'absorption restante du bouclier de premier coup (0 = inactif). */
    var shieldLeft: Int = 0
) {
    val pos: Pos get() = Pos(x, y)
    val isPlayer: Boolean get() = team == Team.PLAYER
    val isEnemy: Boolean get() = team == Team.ENEMY
    val canAct: Boolean get() = alive && ap > 0
    val displayClass: String get() = cls?.label ?: archetype?.name ?: "Inconnu"
    fun moveTo(target: Pos) { x = target.x; y = target.y }
}

/**
 * Objectif de mission (relais, terminal) mutable, possédé par l'état de bataille.
 *
 * [hp], [maxHp], [destroyed] et [hacked] sont mutés en place par `BattleEngine` :
 * la référence présente dans `BattleState.objectives` reste la source de vérité pour
 * les appelants.
 */
data class Objective(
    val id: Int,
    val kind: ObjectiveKind,
    val x: Int,
    val y: Int,
    val name: String,
    var hp: Int = 0,
    val maxHp: Int = 0,
    var destroyed: Boolean = false,
    var hacked: Boolean = false
) {
    val pos: Pos get() = Pos(x, y)
    val isRelay: Boolean get() = kind == ObjectiveKind.RELAY
    val isTerminal: Boolean get() = kind == ObjectiveKind.TERMINAL
    val isActiveRelay: Boolean get() = isRelay && !destroyed
}

data class EnemySpawn(
    val archetype: EnemyArchetype,
    val pos: Pos,
    val elite: Boolean = false,
    val hidden: Boolean = false
)

data class MissionRequest(
    val seed: Long,
    val biome: Biome,
    val objective: ObjectiveType,
    val difficulty: Difficulty = Difficulty.VETERAN,
    val mapSize: MapSize = MapSize.MEDIUM,
    val squadSize: Int = 4,
    val enemyCount: Int? = null,
    val density: EnemyDensity = EnemyDensity.NORMAL,
    val faction: Faction = Faction.VOID_SWARM,
    val campaignMission: Int? = null
)

data class GeneratedMission(
    val request: MissionRequest,
    val map: GameMap,
    val playerSpawns: List<Pos>,
    val enemySpawns: List<EnemySpawn>,
    val objectives: List<Objective>,
    val extractionZone: List<Pos> = emptyList(),
    val surviveRounds: Int = 6,
    val title: String = "Opération",
    val briefing: String = ""
)

data class UnitReport(
    val rosterId: Long?,
    val name: String,
    val cls: UnitClass,
    val survived: Boolean,
    val kills: Int
)

data class ActionResult(val success: Boolean, val message: String = "") {
    companion object {
        fun ok(message: String): ActionResult = ActionResult(true, message)
        fun ko(message: String): ActionResult = ActionResult(false, message)
    }
}

/** Générateur pseudo-aléatoire déterministe (xorshift64*) : aucune dépendance à la plateforme. */
class DeterministicRng(seed: Long) {
    var state: Long = if (seed == 0L) 0x9E3779B97F4A7C15uL.toLong() else seed
        private set

    fun nextLong(): Long {
        var x = state
        x = x xor (x ushr 12)
        x = x xor (x shl 25)
        x = x xor (x ushr 27)
        state = x
        return x * -7046029254386353131L
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound doit être positif" }
        return ((nextLong() ushr 1) % bound).toInt()
    }

    fun nextInt(from: Int, until: Int): Int {
        require(until > from) { "Intervalle invalide" }
        return from + nextInt(until - from)
    }

    /**
     * Instantané de l'état interne du générateur, pour sauvegarder une bataille en cours
     * et reprendre exactement la même séquence aléatoire après restauration.
     */
    fun snapshotState(): Long = state

    /**
     * Restaure un état capturé par [snapshotState]. Une valeur nulle ou 0 est ignorée
     * (l'état courant est conservé) : un générateur ne peut jamais être remis à zéro.
     */
    fun restoreState(snapshot: Long) {
        if (snapshot != 0L) state = snapshot
    }

    fun nextDouble(): Double = (nextLong() ushr 11).toDouble() / (1L shl 53).toDouble()

    fun nextBoolean(probability: Double): Boolean = nextDouble() < probability

    fun <T> pick(list: List<T>): T {
        require(list.isNotEmpty()) { "Liste vide" }
        return list[nextInt(list.size)]
    }
}

fun clampInt(value: Int, minValue: Int, maxValue: Int): Int = max(minValue, min(value, maxValue))
