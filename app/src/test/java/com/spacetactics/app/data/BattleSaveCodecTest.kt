package com.spacetactics.app.data

import com.spacetactics.core.ai.EnemyAi
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.battle.BattleState
import com.spacetactics.core.campaign.CampaignEngine
import com.spacetactics.core.generation.MissionGenerator
import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.EnemyDensity
import com.spacetactics.core.model.Faction
import com.spacetactics.core.model.MapSize
import com.spacetactics.core.model.MissionRequest
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.Phase
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests du codec JSON de sauvegarde de bataille (#21) : aller-retour complet d'une bataille
 * de campagne et d'une escarmouche, restauration du RNG, et rejet défensif des entrées
 * invalides. Aucun Android n'est requis : seul `org.json` (déjà utilisé par CampaignCodecTest).
 */
class BattleSaveCodecTest {

    private fun campaignBattle(): BattleEngine {
        val campaign = CampaignEngine()
        campaign.newCampaign(20270101L, Difficulty.VETERAN, Faction.HUMAN_ARCHIVE)
        val request = campaign.missionRequest()!!
        val mission = MissionGenerator.generate(request)
        return EnemyAi.createEngine(mission, campaign.buildSquad(), campaign.doctrine())
    }

    /** Fait avancer la bataille d'un tir pour obtenir un état et un RNG non triviaux. */
    private fun advancedBattle(): BattleEngine {
        val engine = campaignBattle()
        val player = engine.state.units.first { it.isPlayer }
        val enemy = engine.state.units
            .filter { !it.isPlayer && it.alive && !it.hidden }
            .maxByOrNull { it.hp }!!
        // Place l'opérateur au contact d'un hostile pour garantir un tir valide.
        val candidates = enemy.pos.neighbors()
            .filter { engine.state.map.passable(it) }
            .filter { pos -> engine.state.units.none { it.alive && it.pos == pos } }
        assertTrue("Aucune case libre autour de l'ennemi", candidates.isNotEmpty())
        val spot = candidates.first()
        player.x = spot.x
        player.y = spot.y
        val beforeRng = engine.rngState()
        val shot = engine.shoot(player.id, enemy.id)
        assertTrue("Tir de préparation refusé : ${shot.message}", shot.success)
        assertTrue("Le tir doit consommer le générateur aléatoire", engine.rngState() != beforeRng)

        // Altère quelques champs mutables pour vérifier leur sérialisation.
        player.hp = (player.maxHp - 1).coerceAtLeast(1)
        player.hunkered = true
        player.overwatch = true
        player.acted = true
        player.ap = 1
        engine.state.log.add("Action de test — accents éàù.")
        engine.state.round = 2
        engine.state.phase = Phase.PLAYER
        engine.state.resultReason = ""
        return engine
    }

    private fun campaignSave(): BattleSave {
        val engine = advancedBattle()
        return BattleSave(
            kind = BattleKind.CAMPAIGN,
            missionTitle = "Opération test",
            campaignMissionIndex = 0,
            skirmishRequest = null,
            battleState = engine.state,
            rngState = engine.rngState(),
            selectedUnitId = engine.state.units.first { it.isPlayer }.id
        )
    }

    private fun skirmishRequest(): MissionRequest = MissionRequest(
        seed = 777001L,
        biome = Biome.STATION,
        objective = ObjectiveType.SURVIVE,
        difficulty = Difficulty.NIGHTMARE,
        mapSize = MapSize.LARGE,
        squadSize = 3,
        enemyCount = 5,
        density = EnemyDensity.HIGH,
        faction = Faction.CINDER_LEGION
    )

    private fun skirmishSave(): BattleSave {
        val request = skirmishRequest()
        val mission = MissionGenerator.generate(request)
        val squad = listOf(
            com.spacetactics.core.model.UnitCatalog.playerUnit(
                cls = com.spacetactics.core.model.UnitClass.CINDER_BREACHER,
                id = 1,
                name = "Cap. Drakos Venn"
            )
        )
        val engine = EnemyAi.createEngine(mission, squad, com.spacetactics.core.model.SquadBonuses())
        return BattleSave(
            kind = BattleKind.SKIRMISH,
            missionTitle = "Escarmouche · Survie",
            campaignMissionIndex = null,
            skirmishRequest = request,
            battleState = engine.state,
            rngState = engine.rngState(),
            selectedUnitId = 1
        )
    }

    @Test
    fun `aller-retour complet d une bataille de campagne`() {
        val save = campaignSave()
        val encoded = BattleSaveCodec.encode(save)
        val decoded = BattleSaveCodec.decode(encoded)
        assertNotNull(decoded)
        decoded!!
        assertEquals(BattleKind.CAMPAIGN, decoded.kind)
        assertEquals(save.missionTitle, decoded.missionTitle)
        assertEquals(0, decoded.campaignMissionIndex)
        assertNull(decoded.skirmishRequest)
        assertEquals(save.rngState, decoded.rngState)
        assertEquals(save.selectedUnitId, decoded.selectedUnitId)
        val state = decoded.battleState
        assertEquals(2, state.round)
        assertEquals(Phase.PLAYER, state.phase)
        assertEquals(save.battleState.seed, state.seed)
        assertEquals(save.battleState.log, state.log)
        assertEquals(save.battleState.units.size, state.units.size)
        assertEquals(save.battleState.units.map { it.id }, state.units.map { it.id })
        assertEquals(save.battleState.map.tiles.size, state.map.tiles.size)
        assertEquals(save.battleState.mission.title, state.mission.title)
        assertEquals(save.battleState.objectives.size, state.objectives.size)
        assertEquals(save.battleState.extractionZone, state.extractionZone)
        assertEquals(save.battleState.doctrine, state.doctrine)
        val firstPlayer = state.units.first { it.isPlayer }
        assertEquals(save.battleState.units.first { it.isPlayer }.hp, firstPlayer.hp)
        assertTrue(firstPlayer.hunkered)
        assertTrue(firstPlayer.overwatch)
        assertEquals(save.battleState.units.first { it.isPlayer }.rosterId, firstPlayer.rosterId)
        // La ré-encodage doit être strictement stable (aucun champ perdu).
        assertEquals(encoded, BattleSaveCodec.encode(decoded))
    }

    @Test
    fun `aller-retour complet d une escarmouche avec requete et objectif`() {
        val save = skirmishSave()
        val encoded = BattleSaveCodec.encode(save)
        val decoded = BattleSaveCodec.decode(encoded)
        assertNotNull(decoded)
        decoded!!
        assertEquals(BattleKind.SKIRMISH, decoded.kind)
        assertNull(decoded.campaignMissionIndex)
        assertEquals(save.skirmishRequest, decoded.skirmishRequest)
        assertEquals(save.missionTitle, decoded.missionTitle)
        assertEquals(save.rngState, decoded.rngState)
        assertEquals(ObjectiveType.SURVIVE, decoded.battleState.objectiveType)
        assertEquals(save.battleState.round, decoded.battleState.round)
        assertEquals(save.battleState.phase, decoded.battleState.phase)
        assertEquals(save.battleState.seed, decoded.battleState.seed)
        assertEquals(encoded, BattleSaveCodec.encode(decoded))
    }

    @Test
    fun `restaurer le rng depuis la sauvegarde reproduit l etat et la suite`() {
        val save = campaignSave()
        val decoded = BattleSaveCodec.decode(BattleSaveCodec.encode(save))!!
        val restored = BattleEngine(decoded.battleState, decoded.rngState, enemyActions = EnemyAi)
        assertEquals(save.rngState, restored.rngState())
        // Un moteur reconstruit sans l'état de RNG repart de la seed de bataille.
        val fresh = BattleEngine(
            decoded.battleState.copy(
                map = decoded.battleState.map.copyMap(),
                units = decoded.battleState.units.map { it.copy() }.toMutableList(),
                objectives = decoded.battleState.objectives.map { it.copy() }.toMutableList(),
                log = decoded.battleState.log.toMutableList()
            ),
            enemyActions = EnemyAi
        )
        assertTrue(fresh.rngState() != restored.rngState())

        val twin = BattleEngine(
            decoded.battleState.copy(
                map = decoded.battleState.map.copyMap(),
                units = decoded.battleState.units.map { it.copy() }.toMutableList(),
                objectives = decoded.battleState.objectives.map { it.copy() }.toMutableList(),
                log = decoded.battleState.log.toMutableList()
            ),
            decoded.rngState,
            enemyActions = EnemyAi
        )
        // Même action sur deux restaurations : même tirage, même état de RNG.
        restored.endPlayerTurn()
        twin.endPlayerTurn()
        assertEquals(restored.rngState(), twin.rngState())
        assertEquals(restored.state.phase, twin.state.phase)
        assertEquals(restored.state.round, twin.state.round)
        var guard = 0
        while (restored.state.phase == Phase.ENEMY && guard < 12) {
            restored.runNextEnemyAction()
            twin.runNextEnemyAction()
            guard++
        }
        assertEquals(restored.rngState(), twin.rngState())
        assertEquals(restored.state.round, twin.state.round)
        assertEquals(restored.state.resultReason, twin.state.resultReason)
    }

    @Test
    fun `decode rejette les entrees absentes tronquees ou invalides`() {
        assertNull(BattleSaveCodec.decode(null))
        assertNull(BattleSaveCodec.decode(""))
        assertNull(BattleSaveCodec.decode("   "))
        assertNull(BattleSaveCodec.decode("{pas du json"))
        assertNull(BattleSaveCodec.decode("[]"))
        assertNull(BattleSaveCodec.decode("{\"version\":1}"))
    }

    @Test
    fun `decode rejette une version inconnue un type inconnu ou des champs manquants`() {
        val encoded = BattleSaveCodec.encode(campaignSave())

        val future = JSONObject(encoded)
        future.put("version", 99)
        assertNull(BattleSaveCodec.decode(future.toString()))

        val badKind = JSONObject(encoded)
        badKind.put("kind", "DUEL")
        assertNull(BattleSaveCodec.decode(badKind.toString()))

        val campaignWithoutIndex = JSONObject(encoded)
        campaignWithoutIndex.remove("campaignMissionIndex")
        assertNull(BattleSaveCodec.decode(campaignWithoutIndex.toString()))

        val skirmishWithoutRequest = JSONObject(encoded)
        skirmishWithoutRequest.put("kind", "SKIRMISH")
        skirmishWithoutRequest.put("skirmishRequest", JSONObject.NULL)
        assertNull(BattleSaveCodec.decode(skirmishWithoutRequest.toString()))

        val badRng = JSONObject(encoded)
        badRng.put("rngState", "pas-un-entier")
        assertNull(BattleSaveCodec.decode(badRng.toString()))

        val noUnits = JSONObject(encoded)
        noUnits.getJSONObject("battleState").put("units", org.json.JSONArray())
        assertNull(BattleSaveCodec.decode(noUnits.toString()))

        val badPhase = JSONObject(encoded)
        badPhase.getJSONObject("battleState").put("phase", "PHASE_INCONNUE")
        assertNull(BattleSaveCodec.decode(badPhase.toString()))

        val badRound = JSONObject(encoded)
        badRound.getJSONObject("battleState").put("round", 0)
        assertNull(BattleSaveCodec.decode(badRound.toString()))

        val badUnit = JSONObject(encoded)
        badUnit.getJSONObject("battleState").getJSONArray("units").getJSONObject(0).put("cls", "WIZARD")
        assertNull(BattleSaveCodec.decode(badUnit.toString()))
    }

    @Test
    fun `decode accepte une sauvegarde sans unite selectionnee et sans journal`() {
        val engine = campaignBattle()
        val save = BattleSave(
            kind = BattleKind.CAMPAIGN,
            missionTitle = "Sans sélection",
            campaignMissionIndex = 3,
            skirmishRequest = null,
            battleState = engine.state,
            rngState = engine.rngState(),
            selectedUnitId = null
        )
        val root = JSONObject(BattleSaveCodec.encode(save))
        assertTrue(!root.has("selectedUnitId"))
        root.getJSONObject("battleState").put("log", org.json.JSONArray())
        val decoded = BattleSaveCodec.decode(root.toString())
        assertNotNull(decoded)
        assertNull(decoded!!.selectedUnitId)
        assertTrue(decoded.battleState.log.isEmpty())
        assertEquals(3, decoded.campaignMissionIndex)
        // Un état terminal (victoire/défaite) reste sérialisable pour l'affichage du rapport.
        val terminal = engine.state.copy(
            phase = Phase.VICTORY,
            resultReason = "Tous les hostiles sont éliminés.",
            round = 4
        )
        val terminalSave = save.copy(battleState = terminal)
        val decodedTerminal = BattleSaveCodec.decode(BattleSaveCodec.encode(terminalSave))!!
        assertEquals(Phase.VICTORY, decodedTerminal.battleState.phase)
        assertEquals("Tous les hostiles sont éliminés.", decodedTerminal.battleState.resultReason)
        assertEquals(4, decodedTerminal.battleState.round)
    }
}
