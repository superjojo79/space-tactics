package com.spacetactics.core

import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.campaign.BaseModule
import com.spacetactics.core.campaign.CampaignContent
import com.spacetactics.core.campaign.CampaignEngine
import com.spacetactics.core.campaign.ResearchCatalog
import com.spacetactics.core.generation.MissionGenerator
import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.EnemyDensity
import com.spacetactics.core.model.Faction
import com.spacetactics.core.model.MapSize
import com.spacetactics.core.model.MissionRequest
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.Phase
import com.spacetactics.core.model.SquadBonuses
import com.spacetactics.core.model.Team
import com.spacetactics.core.model.UnitCatalog
import com.spacetactics.core.model.UnitClass
import com.spacetactics.core.model.UnitReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests d'intégration de bout en bout du cœur : campagne -> génération -> bataille (avec IA) -> rapport.
 * Ils vérifient que les sous-systèmes se composent sans adaptation manuelle.
 */
class CampaignIntegrationTest {

    private fun victoryReports(campaign: CampaignEngine): List<UnitReport> =
        campaign.buildSquad().map { unit ->
            val rosterId = campaign.state.roster.first { it.name == unit.name }.id
            UnitReport(rosterId, unit.name, unit.cls!!, survived = true, kills = 0)
        }

    @Test
    fun `le parcours complet des huit missions se joue avec le moteur et l IA`() {
        val campaign = CampaignEngine()
        campaign.newCampaign(424242L, Difficulty.VETERAN)
        var promotionsObserved = 0

        for (index in 0 until CampaignContent.MISSION_COUNT) {
            assertEquals(index, campaign.state.missionIndex)
            val def = campaign.currentMission()
            assertNotNull(def)
            val request = campaign.missionRequest()
            assertNotNull(request)
            val mission = MissionGenerator.generate(request!!)
            val squad = campaign.buildSquad()
            assertTrue("Escouade vide pour ${def!!.title}", squad.isNotEmpty())
            assertEquals(def.baseEnemyCount, mission.enemySpawns.size)

            val battle = BattleEngine.create(mission, squad, campaign.doctrine())
            assertEquals(Phase.PLAYER, battle.state.phase)
            assertEquals(squad.size, battle.livingUnits(Team.PLAYER).size)
            assertEquals(mission.enemySpawns.size, battle.livingUnits(Team.ENEMY).size)

            // Deux tours réels : le joueur termine, l'IA enchaîne ses actions sans exception.
            repeat(2) {
                if (battle.state.phase == Phase.PLAYER) {
                    battle.endPlayerTurn()
                    battle.resolveEnemyTurn()
                }
            }
            assertTrue(battle.state.round >= 1)

            val reports = battle.reports()
            assertTrue(reports.isNotEmpty())
            // On scénarise la victoire : le premier opérateur crédité d'une élimination.
            val victory = reports.mapIndexed { i, r -> if (i == 0) r.copy(kills = 1) else r }
            val xpBefore = campaign.state.roster.associate { it.id to it.xp }
            val result = campaign.completeMission(victory)
            assertTrue(result.message, result.success)
            if (campaign.state.roster.any { unit -> (xpBefore[unit.id] ?: 0) < unit.xp }) promotionsObserved++
        }

        assertTrue(campaign.state.completed)
        assertEquals(CampaignContent.MISSION_COUNT, campaign.state.missionIndex)
        assertTrue(campaign.state.resources.credits > 0)
        assertTrue(promotionsObserved > 0)
    }

    @Test
    fun `les campagnes du Voile et de la Legion Cendree se jouent de bout en bout`() {
        for (faction in listOf(Faction.VOID_SWARM, Faction.CINDER_LEGION)) {
            val campaign = CampaignEngine()
            campaign.newCampaign(2027L, Difficulty.VETERAN, faction)
            assertEquals(faction, campaign.state.faction)
            var promotions = 0

            for (index in 0 until CampaignContent.MISSION_COUNT) {
                assertEquals(index, campaign.state.missionIndex)
                val def = campaign.currentMission()!!
                assertEquals(CampaignContent.missionsFor(faction)[index], def)
                val request = campaign.missionRequest()!!
                assertEquals(def.faction, request.faction)
                assertNotEquals(faction, request.faction)
                val mission = MissionGenerator.generate(request)
                val squad = campaign.buildSquad()
                assertTrue("Escouade vide pour ${def.title}", squad.isNotEmpty())
                assertTrue(squad.all { it.cls in UnitCatalog.classesFor(faction) })
                assertEquals(def.baseEnemyCount, mission.enemySpawns.size)

                val battle = BattleEngine.create(mission, squad, campaign.doctrine())
                assertEquals(Phase.PLAYER, battle.state.phase)
                repeat(2) {
                    if (battle.state.phase == Phase.PLAYER) {
                        battle.endPlayerTurn()
                        battle.resolveEnemyTurn()
                    }
                }
                val reports = battle.reports()
                assertTrue(reports.isNotEmpty())
                val victory = reports.mapIndexed { i, r -> if (i == 0) r.copy(kills = 2) else r }
                val xpBefore = campaign.state.roster.associate { it.id to it.xp }
                val result = campaign.completeMission(victory)
                assertTrue("${faction} mission $index : ${result.message}", result.success)
                if (campaign.state.roster.any { (xpBefore[it.id] ?: 0) < it.xp }) promotions++
            }

            assertTrue(campaign.state.completed)
            assertEquals(8, campaign.state.missionIndex)
            assertEquals(faction, campaign.state.faction)
            assertTrue(campaign.state.lastReport.contains(CampaignContent.endingReportSummary(faction)))
            assertTrue("promotions $faction", promotions > 0)
            assertTrue(campaign.state.resources.credits > 0)
            assertTrue(campaign.state.roster.all { it.cls in UnitCatalog.classesFor(faction) })
        }
    }

    @Test
    fun `une defaite suivie d une reprise conserve le roster et fait varier le terrain`() {
        val campaign = CampaignEngine()
        campaign.newCampaign(77L, Difficulty.VETERAN)
        val rosterBefore = campaign.state.roster
        val firstRequest = campaign.missionRequest()!!
        val firstMission = MissionGenerator.generate(firstRequest)

        val failed = campaign.failMission()
        assertTrue(failed.success)
        assertEquals(1, campaign.state.failedAttempts)
        assertEquals(rosterBefore, campaign.state.roster)

        val secondRequest = campaign.missionRequest()!!
        assertNotEquals(firstRequest.seed, secondRequest.seed)
        assertTrue((secondRequest.enemyCount ?: 0) < (firstRequest.enemyCount ?: Int.MAX_VALUE))
        val secondMission = MissionGenerator.generate(secondRequest)
        assertNotEquals(firstMission.map.tiles, secondMission.map.tiles)
    }

    @Test
    fun `les ameliorations de base debloquent la recherche et changent l equipement en bataille`() {
        val campaign = CampaignEngine()
        campaign.newCampaign(1234L, Difficulty.VETERAN)
        repeat(3) {
            val result = campaign.completeMission(victoryReports(campaign))
            assertTrue(result.message, result.success)
        }

        val command = campaign.upgradeModule(BaseModule.COMMAND)
        assertTrue(command.message, command.success)
        val workshop = campaign.upgradeModule(BaseModule.WORKSHOP)
        assertTrue(workshop.message, workshop.success)
        assertEquals(2, campaign.equipmentTier())
        val research = campaign.startResearch(ResearchCatalog.BALLISTICS)
        assertTrue(research.message, research.success)
        assertTrue(campaign.state.researched.contains(ResearchCatalog.BALLISTICS))

        val mission = MissionGenerator.generate(campaign.missionRequest()!!)
        val battle = BattleEngine.create(mission, campaign.buildSquad(), campaign.doctrine())
        val operator = battle.livingUnits(Team.PLAYER).first()
        val baseline = UnitCatalog.playerUnit(
            operator.cls!!, 1, operator.name, level = 1,
            bonuses = SquadBonuses(), weaponTier = 1
        )
        assertTrue(operator.weapon.minDamage >= baseline.weapon.minDamage + 1)
        assertTrue(operator.armor >= baseline.armor + 1)
    }

    @Test
    fun `une escarmouche parametree est deterministe pour une graine et varie sinon`() {
        val base = MissionRequest(
            seed = 2026L,
            biome = Biome.HIVE,
            objective = ObjectiveType.SABOTAGE,
            difficulty = Difficulty.NIGHTMARE,
            mapSize = MapSize.LARGE,
            squadSize = 3,
            density = EnemyDensity.HIGH,
            faction = Faction.CINDER_LEGION
        )
        val a = MissionGenerator.generate(base)
        val b = MissionGenerator.generate(base)
        assertEquals(a.map.tiles, b.map.tiles)
        assertEquals(a.enemySpawns, b.enemySpawns)
        assertEquals(a.objectives, b.objectives)

        val c = MissionGenerator.generate(base.copy(seed = base.seed + 1))
        assertNotEquals(a.map.tiles, c.map.tiles)
        val cinderArchetypes = setOf(
            com.spacetactics.core.model.EnemyArchetype.LEGION_MERC,
            com.spacetactics.core.model.EnemyArchetype.LEGION_HEAVY,
            com.spacetactics.core.model.EnemyArchetype.LEGION_SNIPER,
            com.spacetactics.core.model.EnemyArchetype.CINDER_COMMANDER
        )
        assertTrue(a.enemySpawns.all { it.archetype in cinderArchetypes })

        val f1 = UnitCatalog.playerUnit(UnitClass.ASSAULT, 1, "Test")
        val squad = listOf(f1, f1.copy(id = 2), f1.copy(id = 3))
        val battle = BattleEngine.create(a, squad, SquadBonuses())
        assertEquals(3, battle.livingUnits(Team.PLAYER).size)
        assertTrue(battle.state.objectives.isNotEmpty())
        assertFalse(battle.state.phase == Phase.ENEMY)
    }
}
