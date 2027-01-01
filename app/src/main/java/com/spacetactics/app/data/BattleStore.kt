package com.spacetactics.app.data

import android.content.Context
import com.spacetactics.core.battle.BattleState
import com.spacetactics.core.model.AbilityType
import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.EnemyArchetype
import com.spacetactics.core.model.EnemyDensity
import com.spacetactics.core.model.EnemySpawn
import com.spacetactics.core.model.Faction
import com.spacetactics.core.model.GameMap
import com.spacetactics.core.model.GeneratedMission
import com.spacetactics.core.model.MapSize
import com.spacetactics.core.model.MissionRequest
import com.spacetactics.core.model.Objective
import com.spacetactics.core.model.ObjectiveKind
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.Phase
import com.spacetactics.core.model.Pos
import com.spacetactics.core.model.SquadBonuses
import com.spacetactics.core.model.Team
import com.spacetactics.core.model.Tile
import com.spacetactics.core.model.TileType
import com.spacetactics.core.model.Unit
import com.spacetactics.core.model.UnitClass
import com.spacetactics.core.model.Weapon
import org.json.JSONArray
import org.json.JSONObject

/** Origine de la bataille sauvegardée : mission de campagne ou escarmouche libre. */
enum class BattleKind { CAMPAIGN, SKIRMISH }

/**
 * Instantané complet d'une bataille en cours, prêt à être sérialisé.
 *
 * [battleState] contient la mission générée, la carte, les unités, les objectifs, le tour,
 * la phase, la doctrine et le journal. [rngState] capture la position exacte du générateur
 * aléatoire déterministe pour que la suite de la bataille soit identique après restauration.
 * [selectedUnitId] n'est qu'un confort d'interface (unité active au moment de la sauvegarde).
 */
data class BattleSave(
    val kind: BattleKind,
    val missionTitle: String,
    val campaignMissionIndex: Int?,
    val skirmishRequest: MissionRequest?,
    val battleState: BattleState,
    val rngState: Long,
    val selectedUnitId: Int? = null
)

/**
 * Sérialisation JSON versionnée et défensive d'une bataille en cours.
 *
 * Le format est autonome : il embarque la mission générée complète (requête, carte, tuiles,
 * spawns, objectifs) et l'état mutable de la bataille. Toute anomalie de lecture retourne
 * `null` sans exception, comme [CampaignCodec] ; la sauvegarde est alors ignorée et effacée.
 */
object BattleSaveCodec {
    const val VERSION = 1

    fun encode(save: BattleSave): String {
        val root = JSONObject()
        root.put("version", VERSION)
        root.put("kind", save.kind.name)
        root.put("missionTitle", save.missionTitle)
        save.campaignMissionIndex?.let { root.put("campaignMissionIndex", it) }
        save.skirmishRequest?.let { root.put("skirmishRequest", encodeRequest(it)) }
        root.put("rngState", save.rngState.toString())
        save.selectedUnitId?.let { root.put("selectedUnitId", it) }
        root.put("battleState", encodeState(save.battleState))
        return root.toString()
    }

    fun decode(raw: String?): BattleSave? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(raw)
            if (root.optInt("version", -1) != VERSION) return null
            val kind = BattleKind.valueOf(root.getString("kind"))
            val missionTitle = root.getString("missionTitle")
            val campaignMissionIndex =
                if (root.has("campaignMissionIndex")) root.getInt("campaignMissionIndex") else null
            val skirmishRequest = root.optJSONObject("skirmishRequest")?.let { decodeRequest(it) }
            if (kind == BattleKind.CAMPAIGN && campaignMissionIndex == null) return null
            if (kind == BattleKind.SKIRMISH && skirmishRequest == null) return null
            val rngState = root.getString("rngState").toLong()
            val selectedUnitId =
                if (root.has("selectedUnitId")) root.getInt("selectedUnitId") else null
            val battleState = decodeState(root.getJSONObject("battleState"))
            BattleSave(
                kind = kind,
                missionTitle = missionTitle,
                campaignMissionIndex = campaignMissionIndex,
                skirmishRequest = skirmishRequest,
                battleState = battleState,
                rngState = rngState,
                selectedUnitId = selectedUnitId
            )
        }.getOrNull()
    }

    // ------------------------------------------------------------------------------- État

    private fun encodeState(state: BattleState): JSONObject = JSONObject().apply {
        put("mission", encodeMission(state.mission))
        put("map", encodeMap(state.map))
        val units = JSONArray()
        for (unit in state.units) units.put(encodeUnit(unit))
        put("units", units)
        val objectives = JSONArray()
        for (objective in state.objectives) objectives.put(encodeObjective(objective))
        put("objectives", objectives)
        put("extractionZone", encodePositions(state.extractionZone))
        put("objectiveType", state.objectiveType.name)
        put("surviveRounds", state.surviveRounds)
        put("round", state.round)
        put("phase", state.phase.name)
        put("doctrine", encodeDoctrine(state.doctrine))
        put("seed", state.seed.toString())
        put("log", JSONArray(state.log))
        put("resultReason", state.resultReason)
    }

    private fun decodeState(obj: JSONObject): BattleState {
        val mission = decodeMission(obj.getJSONObject("mission"))
        val map = decodeMap(obj.getJSONObject("map"))
        val unitsArray = obj.getJSONArray("units")
        val units = ArrayList<Unit>(unitsArray.length())
        for (i in 0 until unitsArray.length()) units += decodeUnit(unitsArray.getJSONObject(i))
        require(units.isNotEmpty()) { "Bataille sans unité" }
        val objectivesArray = obj.getJSONArray("objectives")
        val objectives = ArrayList<Objective>(objectivesArray.length())
        for (i in 0 until objectivesArray.length()) {
            objectives += decodeObjective(objectivesArray.getJSONObject(i))
        }
        val state = BattleState(
            mission = mission,
            map = map,
            units = units,
            objectives = objectives,
            extractionZone = decodePositions(obj.getJSONArray("extractionZone")),
            objectiveType = ObjectiveType.valueOf(obj.getString("objectiveType")),
            surviveRounds = obj.getInt("surviveRounds"),
            round = obj.getInt("round"),
            phase = Phase.valueOf(obj.getString("phase")),
            doctrine = decodeDoctrine(obj.getJSONObject("doctrine")),
            seed = obj.getString("seed").toLong(),
            log = decodeStrings(obj.getJSONArray("log")),
            resultReason = obj.optString("resultReason", "")
        )
        require(state.round >= 1) { "Tour invalide" }
        require(state.surviveRounds >= 0) { "Durée de survie invalide" }
        return state
    }

    // ---------------------------------------------------------------------------- Mission

    private fun encodeMission(mission: GeneratedMission): JSONObject = JSONObject().apply {
        put("request", encodeRequest(mission.request))
        put("map", encodeMap(mission.map))
        put("playerSpawns", encodePositions(mission.playerSpawns))
        val enemySpawns = JSONArray()
        for (spawn in mission.enemySpawns) {
            enemySpawns.put(JSONObject().apply {
                put("archetype", spawn.archetype.name)
                put("x", spawn.pos.x)
                put("y", spawn.pos.y)
                put("elite", spawn.elite)
                put("hidden", spawn.hidden)
            })
        }
        put("enemySpawns", enemySpawns)
        val objectives = JSONArray()
        for (objective in mission.objectives) objectives.put(encodeObjective(objective))
        put("objectives", objectives)
        put("extractionZone", encodePositions(mission.extractionZone))
        put("surviveRounds", mission.surviveRounds)
        put("title", mission.title)
        put("briefing", mission.briefing)
    }

    private fun decodeMission(obj: JSONObject): GeneratedMission {
        val enemySpawnsArray = obj.getJSONArray("enemySpawns")
        val enemySpawns = ArrayList<EnemySpawn>(enemySpawnsArray.length())
        for (i in 0 until enemySpawnsArray.length()) {
            val item = enemySpawnsArray.getJSONObject(i)
            enemySpawns += EnemySpawn(
                archetype = EnemyArchetype.valueOf(item.getString("archetype")),
                pos = Pos(item.getInt("x"), item.getInt("y")),
                elite = item.optBoolean("elite", false),
                hidden = item.optBoolean("hidden", false)
            )
        }
        val objectivesArray = obj.getJSONArray("objectives")
        val objectives = ArrayList<Objective>(objectivesArray.length())
        for (i in 0 until objectivesArray.length()) {
            objectives += decodeObjective(objectivesArray.getJSONObject(i))
        }
        return GeneratedMission(
            request = decodeRequest(obj.getJSONObject("request")),
            map = decodeMap(obj.getJSONObject("map")),
            playerSpawns = decodePositions(obj.getJSONArray("playerSpawns")),
            enemySpawns = enemySpawns,
            objectives = objectives,
            extractionZone = decodePositions(obj.getJSONArray("extractionZone")),
            surviveRounds = obj.getInt("surviveRounds"),
            title = obj.getString("title"),
            briefing = obj.optString("briefing", "")
        )
    }

    private fun encodeRequest(request: MissionRequest): JSONObject = JSONObject().apply {
        put("seed", request.seed.toString())
        put("biome", request.biome.name)
        put("objective", request.objective.name)
        put("difficulty", request.difficulty.name)
        put("mapSize", request.mapSize.name)
        put("squadSize", request.squadSize)
        put("enemyCount", request.enemyCount ?: JSONObject.NULL)
        put("density", request.density.name)
        put("faction", request.faction.name)
        put("campaignMission", request.campaignMission ?: JSONObject.NULL)
    }

    private fun decodeRequest(obj: JSONObject): MissionRequest = MissionRequest(
        seed = obj.getString("seed").toLong(),
        biome = Biome.valueOf(obj.getString("biome")),
        objective = ObjectiveType.valueOf(obj.getString("objective")),
        difficulty = Difficulty.valueOf(obj.getString("difficulty")),
        mapSize = MapSize.valueOf(obj.getString("mapSize")),
        squadSize = obj.getInt("squadSize"),
        enemyCount = if (obj.isNull("enemyCount")) null else obj.getInt("enemyCount"),
        density = EnemyDensity.valueOf(obj.getString("density")),
        faction = Faction.valueOf(obj.getString("faction")),
        campaignMission = if (obj.isNull("campaignMission")) null else obj.getInt("campaignMission")
    )

    // ------------------------------------------------------------------------------- Carte

    private fun encodeMap(map: GameMap): JSONObject = JSONObject().apply {
        put("width", map.width)
        put("height", map.height)
        put("biome", map.biome.name)
        put("seed", map.seed.toString())
        val tiles = JSONArray()
        for (tile in map.tiles) {
            tiles.put(JSONObject().apply {
                put("type", tile.type.name)
                put("hp", tile.hp)
                put("maxHp", tile.maxHp)
            })
        }
        put("tiles", tiles)
    }

    private fun decodeMap(obj: JSONObject): GameMap {
        val width = obj.getInt("width")
        val height = obj.getInt("height")
        val tilesArray = obj.getJSONArray("tiles")
        val tiles = ArrayList<Tile>(tilesArray.length())
        for (i in 0 until tilesArray.length()) {
            val item = tilesArray.getJSONObject(i)
            tiles += Tile(
                type = TileType.valueOf(item.getString("type")),
                hp = item.getInt("hp"),
                maxHp = item.getInt("maxHp")
            )
        }
        return GameMap(
            width = width,
            height = height,
            tiles = tiles,
            biome = Biome.valueOf(obj.getString("biome")),
            seed = obj.getString("seed").toLong()
        )
    }

    // ----------------------------------------------------------------------------- Unités

    private fun encodeUnit(unit: Unit): JSONObject = JSONObject().apply {
        put("id", unit.id)
        put("name", unit.name)
        put("team", unit.team.name)
        unit.cls?.let { put("cls", it.name) }
        unit.archetype?.let { put("archetype", it.name) }
        put("x", unit.x)
        put("y", unit.y)
        put("maxHp", unit.maxHp)
        put("hp", unit.hp)
        put("armor", unit.armor)
        put("aim", unit.aim)
        put("mobility", unit.mobility)
        put("weapon", JSONObject().apply {
            put("name", unit.weapon.name)
            put("minDamage", unit.weapon.minDamage)
            put("maxDamage", unit.weapon.maxDamage)
            put("range", unit.weapon.range)
            put("aimBonus", unit.weapon.aimBonus)
            put("critChance", unit.weapon.critChance)
        })
        unit.ability?.let { put("ability", it.name) }
        put("abilityCharges", unit.abilityCharges)
        put("abilityMaxCharges", unit.abilityMaxCharges)
        put("ap", unit.ap)
        put("maxAp", unit.maxAp)
        put("alive", unit.alive)
        put("hidden", unit.hidden)
        put("hunkered", unit.hunkered)
        put("overwatch", unit.overwatch)
        put("steadyAim", unit.steadyAim)
        put("markedRounds", unit.markedRounds)
        put("shootUsed", unit.shootUsed)
        put("acted", unit.acted)
        put("level", unit.level)
        put("kills", unit.kills)
        unit.rosterId?.let { put("rosterId", it.toString()) }
        put("elite", unit.elite)
        put("weaponTier", unit.weaponTier)
        put("shieldLeft", unit.shieldLeft)
    }

    private fun decodeUnit(obj: JSONObject): Unit {
        val weaponObj = obj.getJSONObject("weapon")
        val weapon = Weapon(
            name = weaponObj.getString("name"),
            minDamage = weaponObj.getInt("minDamage"),
            maxDamage = weaponObj.getInt("maxDamage"),
            range = weaponObj.getInt("range"),
            aimBonus = weaponObj.getInt("aimBonus"),
            critChance = weaponObj.getInt("critChance")
        )
        val cls = obj.optString("cls", "").takeIf { it.isNotEmpty() }?.let { UnitClass.valueOf(it) }
        val archetype = obj.optString("archetype", "").takeIf { it.isNotEmpty() }
            ?.let { EnemyArchetype.valueOf(it) }
        val ability = obj.optString("ability", "").takeIf { it.isNotEmpty() }
            ?.let { AbilityType.valueOf(it) }
        val rosterId = obj.optString("rosterId", "").takeIf { it.isNotEmpty() }?.toLong()
        return Unit(
            id = obj.getInt("id"),
            name = obj.getString("name"),
            team = Team.valueOf(obj.getString("team")),
            cls = cls,
            archetype = archetype,
            x = obj.getInt("x"),
            y = obj.getInt("y"),
            maxHp = obj.getInt("maxHp"),
            hp = obj.getInt("hp"),
            armor = obj.getInt("armor"),
            aim = obj.getInt("aim"),
            mobility = obj.getInt("mobility"),
            weapon = weapon,
            ability = ability,
            abilityCharges = obj.optInt("abilityCharges", 0),
            abilityMaxCharges = obj.optInt("abilityMaxCharges", 0),
            ap = obj.optInt("ap", 0),
            maxAp = obj.optInt("maxAp", 2),
            alive = obj.optBoolean("alive", true),
            hidden = obj.optBoolean("hidden", false),
            hunkered = obj.optBoolean("hunkered", false),
            overwatch = obj.optBoolean("overwatch", false),
            steadyAim = obj.optBoolean("steadyAim", false),
            markedRounds = obj.optInt("markedRounds", 0),
            shootUsed = obj.optBoolean("shootUsed", false),
            acted = obj.optBoolean("acted", false),
            level = obj.optInt("level", 1),
            kills = obj.optInt("kills", 0),
            rosterId = rosterId,
            elite = obj.optBoolean("elite", false),
            weaponTier = obj.optInt("weaponTier", 1),
            shieldLeft = obj.optInt("shieldLeft", 0)
        )
    }

    private fun encodeObjective(objective: Objective): JSONObject = JSONObject().apply {
        put("id", objective.id)
        put("kind", objective.kind.name)
        put("x", objective.x)
        put("y", objective.y)
        put("name", objective.name)
        put("hp", objective.hp)
        put("maxHp", objective.maxHp)
        put("destroyed", objective.destroyed)
        put("hacked", objective.hacked)
    }

    private fun decodeObjective(obj: JSONObject): Objective = Objective(
        id = obj.getInt("id"),
        kind = ObjectiveKind.valueOf(obj.getString("kind")),
        x = obj.getInt("x"),
        y = obj.getInt("y"),
        name = obj.getString("name"),
        hp = obj.optInt("hp", 0),
        maxHp = obj.optInt("maxHp", 0),
        destroyed = obj.optBoolean("destroyed", false),
        hacked = obj.optBoolean("hacked", false)
    )

    // ---------------------------------------------------------------------------- Divers

    private fun encodeDoctrine(bonuses: SquadBonuses): JSONObject = JSONObject().apply {
        put("rangedDamage", bonuses.rangedDamage)
        put("armor", bonuses.armor)
        put("aim", bonuses.aim)
        put("mobility", bonuses.mobility)
        put("maxHp", bonuses.maxHp)
        put("grenadeRadiusBonus", bonuses.grenadeRadiusBonus)
        put("grenadeDamageBonus", bonuses.grenadeDamageBonus)
        put("repairBonus", bonuses.repairBonus)
        put("markBonus", bonuses.markBonus)
        put("overwatchBonus", bonuses.overwatchBonus)
        put("firstHitShield", bonuses.firstHitShield)
        put("rewardMultiplier", bonuses.rewardMultiplier)
    }

    private fun decodeDoctrine(obj: JSONObject): SquadBonuses = SquadBonuses(
        rangedDamage = obj.optInt("rangedDamage", 0),
        armor = obj.optInt("armor", 0),
        aim = obj.optInt("aim", 0),
        mobility = obj.optInt("mobility", 0),
        maxHp = obj.optInt("maxHp", 0),
        grenadeRadiusBonus = obj.optInt("grenadeRadiusBonus", 0),
        grenadeDamageBonus = obj.optInt("grenadeDamageBonus", 0),
        repairBonus = obj.optInt("repairBonus", 0),
        markBonus = obj.optInt("markBonus", 0),
        overwatchBonus = obj.optInt("overwatchBonus", 0),
        firstHitShield = obj.optInt("firstHitShield", 0),
        rewardMultiplier = obj.optDouble("rewardMultiplier", 1.0)
    )

    private fun encodePositions(positions: List<Pos>): JSONArray {
        val array = JSONArray()
        for (pos in positions) {
            array.put(JSONObject().apply {
                put("x", pos.x)
                put("y", pos.y)
            })
        }
        return array
    }

    private fun decodePositions(array: JSONArray): List<Pos> {
        val positions = ArrayList<Pos>(array.length())
        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            positions += Pos(item.getInt("x"), item.getInt("y"))
        }
        return positions
    }

    private fun decodeStrings(array: JSONArray): MutableList<String> {
        val strings = ArrayList<String>(array.length())
        for (i in 0 until array.length()) strings += array.getString(i)
        return strings
    }
}

/**
 * Stockage SharedPreferences de la sauvegarde de bataille en cours, dans le même fichier
 * que la campagne mais sous une clé distincte (`battle`). Effacée dès que la bataille
 * se termine ou que le joueur quitte le terrain.
 */
class BattleStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(CampaignStore.PREFS, Context.MODE_PRIVATE)

    fun load(): BattleSave? = BattleSaveCodec.decode(prefs.getString(KEY_BATTLE, null))

    fun save(save: BattleSave) {
        prefs.edit().putString(KEY_BATTLE, BattleSaveCodec.encode(save)).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_BATTLE).apply()
    }

    companion object {
        const val KEY_BATTLE = "battle"
    }
}
