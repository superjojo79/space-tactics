package com.spacetactics.core

import com.spacetactics.core.campaign.BaseModule
import com.spacetactics.core.campaign.CampaignActionResult
import com.spacetactics.core.campaign.CampaignContent
import com.spacetactics.core.campaign.CampaignEngine
import com.spacetactics.core.campaign.CampaignState
import com.spacetactics.core.campaign.ModuleLevels
import com.spacetactics.core.campaign.ResearchCatalog
import com.spacetactics.core.campaign.Resources
import com.spacetactics.core.campaign.RosterUnit
import com.spacetactics.core.generation.MissionGenerator
import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.Faction
import com.spacetactics.core.model.MapSize
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.UnitCatalog
import com.spacetactics.core.model.UnitClass
import com.spacetactics.core.model.UnitReport
import kotlin.math.roundToInt
import kotlin.test.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class CampaignEngineTest {

    // ------------------------------------------------------------- Helpers

    private fun defaultRoster(): List<RosterUnit> = listOf(
        RosterUnit(id = 1L, name = "Sgt. Kael Rook", cls = UnitClass.ASSAULT),
        RosterUnit(id = 2L, name = "Cap. Lyra Voss", cls = UnitClass.MARKSMAN),
        RosterUnit(id = 3L, name = "Dr. Imani Okafor", cls = UnitClass.TECHNICIAN),
        RosterUnit(id = 4L, name = "Ombre 7", cls = UnitClass.SCOUT)
    )

    private fun rich(): Resources = Resources(credits = 5000, alloys = 5000, xenon = 5000, science = 5000)

    private fun stateWith(
        resources: Resources = rich(),
        modules: ModuleLevels = ModuleLevels(),
        researched: Set<String> = emptySet(),
        roster: List<RosterUnit> = defaultRoster(),
        missionIndex: Int = 0,
        difficulty: Difficulty = Difficulty.VETERAN,
        runSeed: Long = 42L,
        nextRosterId: Long = 5L,
        completed: Boolean = false,
        failedAttempts: Int = 0,
        faction: Faction = Faction.HUMAN_ARCHIVE,
        selectedSquad: List<Long> = emptyList()
    ): CampaignState = CampaignState(
        runSeed = runSeed,
        difficulty = difficulty,
        missionIndex = missionIndex,
        resources = resources,
        modules = modules,
        researched = researched,
        roster = roster,
        nextRosterId = nextRosterId,
        completed = completed,
        failedAttempts = failedAttempts,
        faction = faction,
        selectedSquad = selectedSquad
    )

    private fun assertSuccess(result: CampaignActionResult) {
        assertTrue("Action attendue en succès : ${result.message}", result.success)
    }

    private fun assertFailure(result: CampaignActionResult) {
        assertFalse("Action attendue en échec : ${result.message}", result.success)
        assertTrue("Message français attendu", result.message.isNotBlank())
    }

    // --------------------------------------------------------- Resources

    @Test
    fun resourcesArithmetic() {
        val a = Resources(credits = 100, alloys = 50, xenon = 10, science = 5)
        val b = Resources(credits = 30, alloys = 20, xenon = 5, science = 2)
        assertEquals(Resources(130, 70, 15, 7), a + b)
        assertEquals(Resources(70, 30, 5, 3), a - b)
        assertTrue(a.canAfford(b))
        assertFalse(a.canAfford(b.copy(xenon = 11)))
        assertEquals(Resources(70, 30, 0, 3), a - Resources(30, 20, 15, 2))
        assertEquals(Resources(110, 55, 11, 6), a.times(1.1))
        assertEquals(Resources(90, 45, 9, 5), a.times(0.9))
        assertEquals(Resources(0, 0, 0, 0), Resources(0, 0, 0, 0).minus(a))
    }

    // ----------------------------------------------------- Neuve campagne

    @Test
    fun newCampaignIsCreatedWithExpectedDefaults() {
        val engine = CampaignEngine()
        assertEquals(1L, engine.state.runSeed)
        assertEquals(Difficulty.VETERAN, engine.state.difficulty)

        val state = engine.newCampaign(1234L, Difficulty.VETERAN)
        assertEquals(1234L, state.runSeed)
        assertEquals(Difficulty.VETERAN, state.difficulty)
        assertEquals(0, state.missionIndex)
        assertEquals(Resources(180, 70, 20, 6), state.resources)
        assertEquals(ModuleLevels(1, 1, 1, 1), state.modules)
        assertTrue(state.researched.isEmpty())
        assertEquals(4, state.roster.size)
        assertEquals(5L, state.nextRosterId)
        assertFalse(state.completed)
        assertEquals(0, state.failedAttempts)
        assertTrue(state.lastReport.isNotBlank())

        val roster = state.roster
        assertEquals(listOf(1L, 2L, 3L, 4L), roster.map { it.id })
        assertEquals(listOf(UnitClass.ASSAULT, UnitClass.MARKSMAN, UnitClass.TECHNICIAN, UnitClass.SCOUT), roster.map { it.cls })
        assertEquals(listOf("Sgt. Kael Rook", "Cap. Lyra Voss", "Dr. Imani Okafor", "Ombre 7"), roster.map { it.name })
        assertTrue(roster.all { it.level == 1 && it.xp == 0 && it.kills == 0 })
    }

    @Test
    fun newCampaignResourcesDependOnDifficulty() {
        val engine = CampaignEngine()
        assertEquals(Resources(220, 90, 25, 8), engine.newCampaign(1L, Difficulty.RECRUIT).resources)
        assertEquals(Resources(180, 70, 20, 6), engine.newCampaign(2L, Difficulty.VETERAN).resources)
        assertEquals(Resources(150, 60, 15, 4), engine.newCampaign(3L, Difficulty.NIGHTMARE).resources)
        assertEquals(Difficulty.NIGHTMARE, engine.state.difficulty)
    }

    // ------------------------------------------------------- Contenu missions

    @Test
    fun campaignContainsEightMissionsAcrossThreeChapters() {
        assertEquals(8, CampaignContent.MISSION_COUNT)
        assertEquals(8, CampaignContent.missions.size)
        assertEquals(3, CampaignContent.MAX_MODULE_LEVEL)
        assertEquals((0..7).toList(), CampaignContent.missions.map { it.index })

        val chapters = CampaignContent.missions.map { it.chapter }
        assertEquals(listOf(0, 0, 0, 1, 1, 1, 2, 2), chapters)

        val expectedTitles = listOf(
            "Chapitre I — Le signal fantôme",
            "Chapitre I — Le signal fantôme",
            "Chapitre I — Le signal fantôme",
            "Chapitre II — La Légion Cendrée",
            "Chapitre II — La Légion Cendrée",
            "Chapitre II — La Légion Cendrée",
            "Chapitre III — La gueule de la Ruche",
            "Chapitre III — La gueule de la Ruche"
        )
        assertEquals(expectedTitles, CampaignContent.missions.map { it.chapterTitle })
        assertTrue(CampaignContent.missions.all { it.briefing.contains(".") && it.briefing.length > 80 })
        assertEquals(8, CampaignContent.missions.map { it.briefing }.distinct().size)
    }

    @Test
    fun campaignMissionDefinitionsMatchSpec() {
        data class Expected(
            val title: String, val objective: ObjectiveType, val biome: Biome, val faction: Faction,
            val enemies: Int, val map: MapSize, val reward: Resources, val threat: String
        )

        val expected = listOf(
            Expected("Le signal fantôme", ObjectiveType.ELIMINATE, Biome.STATION, Faction.VOID_SWARM, 3, MapSize.MEDIUM, Resources(110, 35, 8, 4), "Faible"),
            Expected("Cendres de K-17", ObjectiveType.SABOTAGE, Biome.COLONY, Faction.VOID_SWARM, 4, MapSize.MEDIUM, Resources(130, 40, 10, 5), "Modérée"),
            Expected("Relais Occam", ObjectiveType.EXTRACTION, Biome.STATION, Faction.VOID_SWARM, 4, MapSize.MEDIUM, Resources(140, 45, 12, 5), "Modérée"),
            Expected("Sept nuits de siège", ObjectiveType.SURVIVE, Biome.COLONY, Faction.VOID_SWARM, 4, MapSize.MEDIUM, Resources(160, 50, 14, 6), "Élevée"),
            Expected("Les chiens de Mars", ObjectiveType.ELIMINATE, Biome.COLONY, Faction.CINDER_LEGION, 5, MapSize.LARGE, Resources(180, 55, 16, 7), "Élevée"),
            Expected("Trahison en orbite", ObjectiveType.SABOTAGE, Biome.STATION, Faction.CINDER_LEGION, 5, MapSize.LARGE, Resources(200, 65, 18, 7), "Très élevée"),
            Expected("La gueule de la Ruche", ObjectiveType.EXTRACTION, Biome.HIVE, Faction.VOID_SWARM, 6, MapSize.LARGE, Resources(230, 75, 22, 8), "Critique"),
            Expected("L'aube noire", ObjectiveType.ELIMINATE, Biome.HIVE, Faction.VOID_SWARM, 6, MapSize.LARGE, Resources(300, 100, 35, 12), "Apocalyptique")
        )

        CampaignContent.missions.forEachIndexed { i, def ->
            val e = expected[i]
            assertEquals(e.title, def.title)
            assertEquals(e.objective, def.objective)
            assertEquals(e.biome, def.biome)
            assertEquals(e.faction, def.faction)
            assertEquals(e.enemies, def.baseEnemyCount)
            assertEquals(e.map, def.mapSize)
            assertEquals(e.reward, def.reward)
            assertEquals(e.threat, def.threatLabel)
        }
    }

    // --------------------------------------------------------------- Base

    @Test
    fun moduleUpgradeCostsMatchSpec() {
        val engine = CampaignEngine(stateWith())
        assertEquals(Resources(140, 50, 15, 0), engine.upgradeCost(BaseModule.COMMAND))
        assertEquals(Resources(110, 40, 10, 0), engine.upgradeCost(BaseModule.BARRACKS))
        assertEquals(Resources(130, 60, 20, 0), engine.upgradeCost(BaseModule.WORKSHOP))
        assertEquals(Resources(120, 35, 15, 0), engine.upgradeCost(BaseModule.LABORATORY))

        val allTwo = CampaignEngine(stateWith(modules = ModuleLevels(2, 2, 2, 2)))
        assertEquals(Resources(260, 100, 50, 0), allTwo.upgradeCost(BaseModule.COMMAND))
        assertEquals(Resources(220, 90, 40, 0), allTwo.upgradeCost(BaseModule.BARRACKS))
        assertEquals(Resources(250, 120, 55, 0), allTwo.upgradeCost(BaseModule.WORKSHOP))
        assertEquals(Resources(240, 80, 45, 0), allTwo.upgradeCost(BaseModule.LABORATORY))

        val allMax = CampaignEngine(stateWith(modules = ModuleLevels(3, 3, 3, 3)))
        BaseModule.values().forEach { module ->
            assertNull(allMax.upgradeCost(module))
            assertFalse(allMax.canUpgrade(module))
            assertFailure(allMax.upgradeModule(module))
        }
        assertEquals(ModuleLevels(3, 3, 3, 3), allMax.state.modules)
        assertEquals(rich(), allMax.state.resources)
    }

    @Test
    fun moduleUpgradeRequiresCommandPrerequisite() {
        val engine = CampaignEngine(stateWith(modules = ModuleLevels(command = 1)))
        val before = engine.state
        assertFalse(engine.canUpgrade(BaseModule.BARRACKS))
        assertFalse(engine.canUpgrade(BaseModule.WORKSHOP))
        assertFalse(engine.canUpgrade(BaseModule.LABORATORY))
        assertFailure(engine.upgradeModule(BaseModule.WORKSHOP))
        assertEquals(before, engine.state)

        assertSuccess(engine.upgradeModule(BaseModule.COMMAND))
        assertEquals(2, engine.state.modules.command)
        assertEquals(rich() - Resources(140, 50, 15), engine.state.resources)
        assertTrue(engine.state.lastReport.isNotBlank())

        assertTrue(engine.canUpgrade(BaseModule.WORKSHOP))
        assertSuccess(engine.upgradeModule(BaseModule.WORKSHOP))
        assertEquals(2, engine.state.modules.workshop)
        assertEquals(rich() - Resources(140, 50, 15) - Resources(130, 60, 20), engine.state.resources)

        // Laboratoire niveau 2 possible avec un QG niveau 2.
        assertTrue(engine.canUpgrade(BaseModule.LABORATORY))
        assertSuccess(engine.upgradeModule(BaseModule.LABORATORY))
        assertEquals(2, engine.state.modules.laboratory)
        // Niveau 3 : QG niveau 2 insuffisant.
        assertFalse(engine.canUpgrade(BaseModule.LABORATORY))
        val blocked = engine.state
        assertFailure(engine.upgradeModule(BaseModule.LABORATORY))
        assertEquals(blocked, engine.state)
        assertSuccess(engine.upgradeModule(BaseModule.COMMAND))
        assertEquals(3, engine.state.modules.command)
        assertTrue(engine.canUpgrade(BaseModule.LABORATORY))
        assertSuccess(engine.upgradeModule(BaseModule.LABORATORY))
        assertEquals(3, engine.state.modules.laboratory)
        assertEquals(2, engine.state.modules.workshop)
        assertEquals(1, engine.state.modules.barracks)
    }

    @Test
    fun moduleUpgradeFailsWithoutResourcesAndDoesNotMutate() {
        val poor = Resources(credits = 50, alloys = 10, xenon = 1, science = 1)
        val engine = CampaignEngine(stateWith(resources = poor))
        assertFalse(engine.canUpgrade(BaseModule.COMMAND))
        val before = engine.state
        assertFailure(engine.upgradeModule(BaseModule.COMMAND))
        assertEquals(before, engine.state)
    }

    @Test
    fun moduleLevelsHelpersAndFrenchLabels() {
        val levels = ModuleLevels()
        BaseModule.values().forEach { assertEquals(1, levels.level(it)) }
        val changed = levels.withLevel(BaseModule.WORKSHOP, 3).withLevel(BaseModule.COMMAND, 2)
        assertEquals(3, changed.level(BaseModule.WORKSHOP))
        assertEquals(2, changed.level(BaseModule.COMMAND))
        assertEquals(1, changed.level(BaseModule.BARRACKS))
        assertEquals("QG", BaseModule.COMMAND.label)
        assertEquals("Caserne", BaseModule.BARRACKS.label)
        assertEquals("Atelier", BaseModule.WORKSHOP.label)
        assertEquals("Laboratoire", BaseModule.LABORATORY.label)
        BaseModule.values().forEach {
            assertTrue(it.description.isNotBlank())
            assertTrue(it.effectLabel.isNotBlank())
        }
    }

    // ------------------------------------------------------- Effets modules

    @Test
    fun workshopGrantsEquipmentTierDamageAndArmor() {
        val tier1 = CampaignEngine(stateWith(modules = ModuleLevels(workshop = 1)))
        assertEquals(1, tier1.equipmentTier())
        assertEquals(0, tier1.doctrine().rangedDamage)
        assertEquals(0, tier1.doctrine().armor)

        val tier2 = CampaignEngine(stateWith(modules = ModuleLevels(workshop = 2)))
        assertEquals(2, tier2.equipmentTier())
        assertEquals(1, tier2.doctrine().rangedDamage)
        assertEquals(1, tier2.doctrine().armor)

        val tier3 = CampaignEngine(stateWith(modules = ModuleLevels(workshop = 3)))
        assertEquals(3, tier3.equipmentTier())
        assertEquals(2, tier3.doctrine().rangedDamage)
        assertEquals(2, tier3.doctrine().armor)

        val squad = tier3.buildSquad()
        val reference = tier3.buildSquad().first()
        val assault = squad.first { it.cls == UnitClass.ASSAULT }
        // Assaut : arme 4-6, armure 1.
        assertEquals(4 + 2, assault.weapon.minDamage)
        assertEquals(6 + 2, assault.weapon.maxDamage)
        assertEquals(1 + 2, assault.armor)
        assertEquals(3, assault.weaponTier)
        assertTrue(assault.weapon.name.contains("Mk III"))
        assertEquals(reference.maxHp, assault.maxHp)
    }

    @Test
    fun commandIncreasesRewardMultiplierAndBarracksRosterSize() {
        val engine = CampaignEngine(stateWith(modules = ModuleLevels(command = 1, barracks = 1)))
        assertEquals(4, engine.maxRoster())
        assertEquals(1.0, engine.doctrine().rewardMultiplier, 1e-9)

        val command2 = CampaignEngine(stateWith(modules = ModuleLevels(command = 2)))
        assertEquals(1.1, command2.doctrine().rewardMultiplier, 1e-9)
        assertEquals(4, command2.maxRoster())

        val command3 = CampaignEngine(stateWith(modules = ModuleLevels(command = 3)))
        assertEquals(1.2, command3.doctrine().rewardMultiplier, 1e-9)

        val barracks2 = CampaignEngine(stateWith(modules = ModuleLevels(barracks = 2)))
        assertEquals(6, barracks2.maxRoster())
        val barracks3 = CampaignEngine(stateWith(modules = ModuleLevels(barracks = 3)))
        assertEquals(8, barracks3.maxRoster())
    }

    @Test
    fun laboratoryIncreasesScienceRewardOnly() {
        val base = Resources(credits = 110, alloys = 35, xenon = 8, science = 4)
        val lab2 = CampaignEngine(stateWith(modules = ModuleLevels(laboratory = 2)))
        val reward2 = lab2.missionRewardPreview()
        assertEquals(base.credits, reward2.credits)
        assertEquals(base.alloys, reward2.alloys)
        assertEquals(base.xenon, reward2.xenon)
        assertEquals((base.science * 1.25).roundToInt(), reward2.science)

        val lab3 = CampaignEngine(stateWith(modules = ModuleLevels(laboratory = 3)))
        val reward3 = lab3.missionRewardPreview()
        assertEquals(base.credits, reward3.credits)
        assertEquals((base.science * 1.5).roundToInt(), reward3.science)
    }

    // ---------------------------------------------------------- Recherche

    @Test
    fun researchCatalogContainsTenConsistentTechnologies() {
        assertEquals(30, ResearchCatalog.all.size)
        assertEquals(30, ResearchCatalog.all.map { it.id }.distinct().size)
        for (faction in Faction.values()) {
            val techs = ResearchCatalog.forFaction(faction)
            assertEquals("10 technologies pour $faction", 10, techs.size)
            assertTrue(techs.all { it.faction == faction })
            assertTrue(ResearchCatalog.all.filter { it.faction == faction }.map { it.id } == techs.map { it.id })
        }
        assertEquals(10, ResearchCatalog.forFaction(Faction.HUMAN_ARCHIVE).size)
        ResearchCatalog.all.forEach { def ->
            assertTrue(def.name.isNotBlank())
            assertTrue(def.description.isNotBlank())
            assertTrue(def.effectSummary.isNotBlank())
            assertEquals(def, ResearchCatalog.byId(def.id))
            assertTrue(def.cost.credits + def.cost.alloys + def.cost.xenon + def.cost.science > 0)
            assertTrue(def.cost.science > 0)
            def.prerequisites.forEach { prereq ->
                val prereqDef = ResearchCatalog.byId(prereq)
                assertNotNull("Prérequis inconnu : $prereq", prereqDef)
                assertEquals("Prérequis de même faction pour ${def.id}", def.faction, prereqDef!!.faction)
            }
        }
        // Chaque arbre de faction est un DAG sans cycle et atteignable depuis les technologies racines.
        for (faction in Faction.values()) {
            val techs = ResearchCatalog.forFaction(faction)
            val reachable = mutableSetOf<String>()
            var progressed = true
            while (progressed) {
                progressed = false
                for (t in techs) {
                    if (t.id !in reachable && t.prerequisites.all { it in reachable }) {
                        reachable += t.id
                        progressed = true
                    }
                }
            }
            assertEquals("Arbre entièrement déblocable pour $faction", techs.map { it.id }.toSet(), reachable)
        }
        assertNull(ResearchCatalog.byId("inconnue"))

        assertEquals(Resources(0, 30, 0, 8), ResearchCatalog.byId("ballistics")!!.cost)
        assertEquals(Resources(0, 30, 10, 10), ResearchCatalog.byId("optics")!!.cost)
        assertEquals(Resources(0, 40, 0, 10), ResearchCatalog.byId("alloys")!!.cost)
        assertEquals(Resources(0, 35, 25, 14), ResearchCatalog.byId("reactive")!!.cost)
        assertEquals(Resources(0, 20, 20, 12), ResearchCatalog.byId("kinetics")!!.cost)
        assertEquals(Resources(0, 20, 15, 10), ResearchCatalog.byId("nano")!!.cost)
        assertEquals(Resources(0, 30, 25, 14), ResearchCatalog.byId("plasma")!!.cost)
        assertEquals(Resources(0, 30, 30, 16), ResearchCatalog.byId("adaptive")!!.cost)
        assertEquals(Resources(0, 30, 20, 16), ResearchCatalog.byId("distributed")!!.cost)
        assertEquals(Resources(30, 20, 0, 12), ResearchCatalog.byId("logistics")!!.cost)

        assertEquals(emptyList<String>(), ResearchCatalog.byId("ballistics")!!.prerequisites)
        assertEquals(listOf("ballistics"), ResearchCatalog.byId("optics")!!.prerequisites)
        assertEquals(emptyList<String>(), ResearchCatalog.byId("alloys")!!.prerequisites)
        assertEquals(listOf("alloys"), ResearchCatalog.byId("reactive")!!.prerequisites)
        assertEquals(emptyList<String>(), ResearchCatalog.byId("kinetics")!!.prerequisites)
        assertEquals(listOf("optics"), ResearchCatalog.byId("nano")!!.prerequisites)
        assertEquals(listOf("kinetics"), ResearchCatalog.byId("plasma")!!.prerequisites)
        assertEquals(listOf("alloys"), ResearchCatalog.byId("adaptive")!!.prerequisites)
        assertEquals(listOf("optics"), ResearchCatalog.byId("distributed")!!.prerequisites)
        assertEquals(listOf("ballistics"), ResearchCatalog.byId("logistics")!!.prerequisites)
    }

    @Test
    fun eachTechnologyAppliesItsDoctrineEffect() {
        fun doctrineFor(vararg ids: String) =
            CampaignEngine(stateWith(researched = ids.toSet())).doctrine()

        val baseline = doctrineFor()
        assertEquals(1.0, baseline.rewardMultiplier, 1e-9)

        val ballistics = doctrineFor("ballistics")
        assertEquals(baseline.rangedDamage + 1, ballistics.rangedDamage)

        val optics = doctrineFor("ballistics", "optics")
        assertEquals(baseline.aim + 8, optics.aim)

        val alloys = doctrineFor("alloys")
        assertEquals(baseline.armor + 1, alloys.armor)

        val reactive = doctrineFor("reactive")
        assertEquals(baseline.maxHp + 3, reactive.maxHp)
        assertEquals(baseline.armor + 1, reactive.armor)

        val kinetics = doctrineFor("kinetics")
        assertEquals(baseline.mobility + 1, kinetics.mobility)

        val nano = doctrineFor("optics", "nano")
        assertEquals(baseline.repairBonus + 3, nano.repairBonus)

        val plasma = doctrineFor("kinetics", "plasma")
        assertEquals(baseline.grenadeRadiusBonus + 1, plasma.grenadeRadiusBonus)
        assertEquals(baseline.grenadeDamageBonus + 1, plasma.grenadeDamageBonus)

        val adaptive = doctrineFor("alloys", "adaptive")
        assertEquals(2, adaptive.firstHitShield)

        val distributed = doctrineFor("optics", "distributed")
        assertEquals(baseline.overwatchBonus + 15, distributed.overwatchBonus)
        assertEquals(baseline.markBonus + 8, distributed.markBonus)

        val logistics = doctrineFor("ballistics", "logistics")
        assertEquals(1.15, logistics.rewardMultiplier, 1e-9)

        // Cumul Atelier + technologies.
        val stacked = CampaignEngine(
            stateWith(
                modules = ModuleLevels(workshop = 3, command = 2),
                researched = setOf("ballistics", "alloys", "reactive")
            )
        ).doctrine()
        assertEquals(2 + 1, stacked.rangedDamage)
        assertEquals(2 + 1 + 1, stacked.armor)
        assertEquals(3, stacked.maxHp)
        assertEquals(1.1, stacked.rewardMultiplier, 1e-9)
    }

    @Test
    fun researchAvailabilityAndCostFlow() {
        val engine = CampaignEngine(stateWith(resources = Resources(100, 100, 100, 100)))
        assertTrue(engine.isResearchAvailable("ballistics"))
        assertTrue(engine.canResearch("ballistics"))
        assertFalse(engine.isResearchAvailable("optics"))
        assertFalse(engine.canResearch("optics"))
        assertFalse(engine.isResearchAvailable("nano"))
        assertFalse(engine.isResearchAvailable("inconnue"))

        val before = engine.state.resources
        assertFailure(engine.startResearch("optics"))
        assertEquals(before, engine.state.resources)
        assertTrue(engine.state.researched.isEmpty())

        assertSuccess(engine.startResearch("ballistics"))
        assertEquals(before - Resources(0, 30, 0, 8), engine.state.resources)
        assertTrue("ballistics" in engine.state.researched)
        assertEquals(Resources(100, 70, 100, 92), engine.state.resources)
        assertTrue(engine.state.lastReport.isNotBlank())
        assertFalse(engine.canResearch("ballistics"))
        assertFailure(engine.startResearch("ballistics"))

        assertTrue(engine.canResearch("optics"))
        assertSuccess(engine.startResearch("optics"))
        assertTrue("optics" in engine.state.researched)
        assertEquals(Resources(100, 40, 90, 82), engine.state.resources)
        assertTrue(engine.isResearchAvailable("nano"))
        assertTrue(engine.isResearchAvailable("distributed"))
        assertFalse(engine.isResearchAvailable("reactive"))
    }

    @Test
    fun researchFailsOnUnknownMissingPrerequisitesOrResources() {
        val richEngine = CampaignEngine(stateWith())
        assertFailure(richEngine.startResearch("technologie_inconnue"))
        assertFailure(richEngine.startResearch("reactive"))
        assertFailure(richEngine.startResearch("plasma"))
        assertFailure(richEngine.startResearch("logistics"))
        assertTrue(richEngine.state.researched.isEmpty())
        assertEquals(rich(), richEngine.state.resources)

        val poor = CampaignEngine(stateWith(resources = Resources(credits = 100, alloys = 10, xenon = 0, science = 2)))
        assertFalse(poor.canResearch("ballistics"))
        assertFailure(poor.startResearch("ballistics"))
        assertTrue(poor.state.researched.isEmpty())
        assertEquals(Resources(100, 10, 0, 2), poor.state.resources)

        // Prérequis satisfait mais ressources insuffisantes.
        val partial = CampaignEngine(
            stateWith(researched = setOf("optics"), resources = Resources(credits = 100, alloys = 5, xenon = 0, science = 12))
        )
        assertFalse(partial.isResearchAvailable("nano").not())
        assertTrue(partial.isResearchAvailable("nano"))
        assertFalse(partial.canResearch("nano"))
        assertFailure(partial.startResearch("nano"))
        assertEquals(setOf("optics"), partial.state.researched)
        assertEquals(Resources(100, 5, 0, 12), partial.state.resources)
    }

    // --------------------------------------------------------- Recrutement

    @Test
    fun recruitFailsWhenRosterFullOrTooPoor() {
        val full = CampaignEngine(stateWith())
        assertFalse(full.canRecruit(UnitClass.ASSAULT))
        val before = full.state
        assertFailure(full.recruit(UnitClass.ASSAULT))
        assertEquals(before, full.state)

        val poor = CampaignEngine(
            stateWith(resources = Resources(credits = 50, alloys = 100, xenon = 0, science = 0), roster = emptyList())
        )
        assertFalse(poor.canRecruit(UnitClass.SCOUT))
        val poorBefore = poor.state
        assertFailure(poor.recruit(UnitClass.SCOUT))
        assertEquals(poorBefore, poor.state)

        val poorAlloys = CampaignEngine(
            stateWith(resources = Resources(credits = 500, alloys = 5, xenon = 0, science = 0), roster = emptyList())
        )
        assertFalse(poorAlloys.canRecruit(UnitClass.SCOUT))
        assertFailure(poorAlloys.recruit(UnitClass.SCOUT))
        assertTrue(poorAlloys.state.roster.isEmpty())
    }

    @Test
    fun recruitCostsDeductsAndGeneratesUniqueNames() {
        val engine = CampaignEngine(stateWith(modules = ModuleLevels(command = 2, barracks = 2)))
        val start = engine.state.resources
        assertEquals(6, engine.maxRoster())
        assertTrue(engine.canRecruit(UnitClass.ASSAULT))
        assertSuccess(engine.recruit(UnitClass.ASSAULT))
        assertEquals(5, engine.state.roster.size)
        assertEquals(start - Resources(110, 15, 0, 0), engine.state.resources)
        assertEquals(6L, engine.state.nextRosterId)
        val recruit = engine.state.roster.last()
        assertEquals(5L, recruit.id)
        assertEquals(UnitClass.ASSAULT, recruit.cls)
        assertEquals(1, recruit.level)
        assertEquals(0, recruit.xp)
        assertEquals(0, recruit.kills)
        assertTrue(recruit.name.isNotBlank())
        assertTrue(engine.state.lastReport.isNotBlank())

        // Dernière place de la caserne niveau 2.
        assertSuccess(engine.recruit(UnitClass.MARKSMAN))
        assertEquals(6, engine.state.roster.size)
        assertFalse(engine.canRecruit(UnitClass.SCOUT))
        assertFailure(engine.recruit(UnitClass.SCOUT))
        assertEquals(6, engine.state.roster.size)

        // Caserne niveau 3 : 8 places, noms tous uniques même pour une même classe.
        val big = CampaignEngine(stateWith(modules = ModuleLevels(command = 3, barracks = 3), roster = emptyList()))
        assertEquals(8, big.maxRoster())
        val classes = listOf(
            UnitClass.ASSAULT, UnitClass.ASSAULT, UnitClass.ASSAULT,
            UnitClass.MARKSMAN, UnitClass.MARKSMAN,
            UnitClass.TECHNICIAN, UnitClass.SCOUT, UnitClass.SCOUT
        )
        classes.forEach { cls ->
            assertTrue(big.canRecruit(cls))
            assertSuccess(big.recruit(cls))
        }
        assertEquals(8, big.state.roster.size)
        assertEquals(8, big.state.roster.map { it.name }.distinct().size)
        assertEquals((5L..12L).toList(), big.state.roster.map { it.id })
        assertEquals(13L, big.state.nextRosterId)
        assertEquals(
            Resources(5000, 5000, 5000, 5000) - Resources(8 * 110, 8 * 15, 0, 0),
            big.state.resources
        )
        assertFalse(big.canRecruit(UnitClass.ASSAULT))
        assertFailure(big.recruit(UnitClass.ASSAULT))
    }

    // ----------------------------------------------------------- buildSquad

    @Test
    fun buildSquadPicksBestFourAndAppliesDoctrineAndEquipment() {
        val roster = listOf(
            RosterUnit(1L, "Alpha", UnitClass.ASSAULT, level = 2, xp = 100, kills = 3),
            RosterUnit(2L, "Bravo", UnitClass.MARKSMAN, level = 2, xp = 100, kills = 5),
            RosterUnit(3L, "Charlie", UnitClass.TECHNICIAN, level = 2, xp = 120, kills = 1),
            RosterUnit(4L, "Delta", UnitClass.SCOUT, level = 1, xp = 500, kills = 9),
            RosterUnit(5L, "Echo", UnitClass.ASSAULT, level = 2, xp = 100, kills = 3)
        )
        val engine = CampaignEngine(
            stateWith(
                roster = roster,
                modules = ModuleLevels(workshop = 2, command = 2),
                researched = setOf("ballistics", "alloys", "optics", "reactive", "adaptive")
            )
        )
        val squad = engine.buildSquad()
        assertEquals(4, squad.size)
        // Niveau desc, xp desc, kills desc, id asc : Charlie, Bravo, Alpha, Echo.
        assertEquals(listOf("Charlie", "Bravo", "Alpha", "Echo"), squad.map { it.name })
        assertEquals(listOf(3L, 2L, 1L, 5L), squad.map { it.rosterId })
        assertEquals(listOf(1, 2, 3, 4), squad.map { it.id })
        assertTrue(squad.all { it.isPlayer })

        val doctrine = engine.doctrine()
        val assault = squad.first { it.cls == UnitClass.ASSAULT }
        val assaultRef = com.spacetactics.core.model.UnitCatalog.playerUnit(
            cls = UnitClass.ASSAULT,
            id = 1,
            name = "Alpha",
            level = 2,
            bonuses = doctrine,
            weaponTier = engine.equipmentTier(),
            rosterId = 1L
        )
        assertEquals(assaultRef.weapon, assault.weapon)
        assertEquals(assaultRef.armor, assault.armor)
        assertEquals(assaultRef.aim, assault.aim)
        assertEquals(assaultRef.maxHp, assault.maxHp)
        assertEquals(assaultRef.mobility, assault.mobility)
        assertEquals(2, assault.weaponTier)
        assertTrue(assault.weapon.name.contains("Mk II"))
        // Atelier 2 (+1) + balistique (+1) = +2 dégâts ; armure : atelier (+1) + alliages + blindage (+2) + base assaut (1).
        assertEquals(2, doctrine.rangedDamage)
        assertEquals(3, doctrine.armor)
        assertEquals(4 + 2, assault.weapon.minDamage)
        assertEquals(6 + 2, assault.weapon.maxDamage)
        assertEquals(1 + 3, assault.armor)
        assertEquals(8, doctrine.aim)
        assertEquals(3, doctrine.maxHp)
        assertEquals(2, doctrine.firstHitShield)
        assertEquals(2, assault.shieldLeft)

        val marksman = squad.first { it.cls == UnitClass.MARKSMAN }
        assertEquals(12 + 2 + 3, marksman.maxHp)
        assertEquals(74 + 3 + 8, marksman.aim)
    }

    @Test
    fun buildSquadReturnsAllSurvivorsWhenLessThanFour() {
        val roster = defaultRoster().take(3)
        val engine = CampaignEngine(stateWith(roster = roster))
        val squad = engine.buildSquad()
        assertEquals(3, squad.size)
        assertEquals(listOf(1, 2, 3), squad.map { it.id })
        assertEquals(listOf(1L, 2L, 3L), squad.map { it.rosterId })
        assertEquals(3, engine.missionRequest()!!.squadSize)
    }

    // ------------------------------------- Sélection explicite de l'escouade (#13)

    /** Roster de 6 opérateurs (Caserne 2) aux niveaux variés pour tester sélection et complétion. */
    private fun sixUnitRoster(): List<RosterUnit> = listOf(
        RosterUnit(1L, "Alpha", UnitClass.ASSAULT, level = 3, xp = 200, kills = 6),
        RosterUnit(2L, "Bravo", UnitClass.MARKSMAN, level = 2, xp = 100, kills = 5),
        RosterUnit(3L, "Charlie", UnitClass.TECHNICIAN, level = 2, xp = 120, kills = 1),
        RosterUnit(4L, "Delta", UnitClass.SCOUT, level = 1, xp = 500, kills = 9),
        RosterUnit(5L, "Echo", UnitClass.ASSAULT, level = 2, xp = 100, kills = 3),
        RosterUnit(6L, "Foxtrot", UnitClass.MARKSMAN, level = 1, xp = 0, kills = 0)
    )

    @Test
    fun buildSquadDeploysSelectedOperatorsInSelectionOrder() {
        val engine = CampaignEngine(stateWith(roster = sixUnitRoster(), selectedSquad = listOf(4L, 1L)))
        val squad = engine.buildSquad()
        // Sélection [Delta, Alpha] puis complétion par les meilleurs restants : Charlie, Bravo.
        assertEquals(listOf(4L, 1L, 3L, 2L), squad.map { it.rosterId })
        assertEquals(listOf("Delta", "Alpha", "Charlie", "Bravo"), squad.map { it.name })
        // Les identifiants de combat restent attribués dans l'ordre de déploiement.
        assertEquals(listOf(1, 2, 3, 4), squad.map { it.id })
        assertTrue(squad.all { it.isPlayer })
    }

    @Test
    fun buildSquadCompletesPartialSelectionWithDefaultBestRemaining() {
        val engine = CampaignEngine(stateWith(roster = sixUnitRoster(), selectedSquad = listOf(4L)))
        val squad = engine.buildSquad()
        // Delta (choisi) + meilleurs restants : Alpha (niv. 3), Charlie (niv. 2, 120 XP), Bravo (niv. 2, 100 XP, 5 élim.).
        assertEquals(listOf(4L, 1L, 3L, 2L), squad.map { it.rosterId })
        // Echo (même niveau/XP que Bravo mais 3 éliminations) et Foxtrot ne partent pas.
        assertFalse(squad.any { it.rosterId == 5L || it.rosterId == 6L })
    }

    @Test
    fun buildSquadWithEmptyOrInvalidSelectionFallsBackToDefaultBestFour() {
        val roster = sixUnitRoster()
        val automatic = CampaignEngine(stateWith(roster = roster)).buildSquad()
        // Tri par défaut : niveau desc, XP desc, éliminations desc, id asc → Alpha, Charlie, Bravo, Echo.
        assertEquals(listOf(1L, 3L, 2L, 5L), automatic.map { it.rosterId })

        val emptySelection = CampaignEngine(stateWith(roster = roster, selectedSquad = emptyList())).buildSquad()
        assertEquals(automatic.map { it.rosterId }, emptySelection.map { it.rosterId })

        val foreignOnly = CampaignEngine(stateWith(roster = roster, selectedSquad = listOf(77L, 88L, 99L))).buildSquad()
        assertEquals(automatic.map { it.rosterId }, foreignOnly.map { it.rosterId })

        // Une sélection vide après nettoyage (ids étrangers uniquement) retombe aussi sur le défaut.
        val stale = CampaignEngine(stateWith(roster = defaultRoster(), selectedSquad = listOf(42L)))
        assertEquals(emptyList<Long>(), stale.validSelectedSquad())
        assertEquals(listOf(1L, 2L, 3L, 4L), stale.buildSquad().map { it.rosterId })
    }

    @Test
    fun validSelectedSquadIgnoresForeignIdsAndDeduplicatesInOrder() {
        val state = stateWith(
            roster = sixUnitRoster(),
            selectedSquad = listOf(6L, 42L, 3L, 6L, 99L, 3L, 2L)
        )
        val engine = CampaignEngine(state)
        assertEquals(listOf(6L, 3L, 2L), engine.validSelectedSquad())
    }

    @Test
    fun pureToggleSquadSelectionIsImmutableAndOrdered() {
        val engine = CampaignEngine(stateWith(roster = sixUnitRoster()))
        val origin = engine.state
        val first = engine.toggleSquadSelection(origin, 4L)
        assertNotNull(first)
        assertEquals(listOf(4L), first!!.selectedSquad)
        // L'état d'origine n'est jamais muté par la variante pure.
        assertEquals(emptyList<Long>(), origin.selectedSquad)
        // L'ordre de sélection est conservé.
        val second = engine.toggleSquadSelection(first, 1L)!!
        assertEquals(listOf(4L, 1L), second.selectedSquad)
        // Retirer un opérateur conserve l'ordre des autres.
        val removed = engine.toggleSquadSelection(second, 4L)!!
        assertEquals(listOf(1L), removed.selectedSquad)
        // Id étranger au roster : refus explicite (null).
        assertNull(engine.toggleSquadSelection(origin, 123L))
        // Le moteur n'a pas été modifié par ces appels purs.
        assertEquals(origin, engine.state)
    }

    @Test
    fun toggleSquadSelectionCapsAtFourAndRefusesFifth() {
        val engine = CampaignEngine(stateWith(roster = sixUnitRoster(), nextRosterId = 7L))
        assertSuccess(engine.toggleSquadSelection(4L))
        assertSuccess(engine.toggleSquadSelection(1L))
        assertSuccess(engine.toggleSquadSelection(3L))
        assertSuccess(engine.toggleSquadSelection(2L))
        assertEquals(listOf(4L, 1L, 3L, 2L), engine.state.selectedSquad)
        assertEquals(listOf(4L, 1L, 3L, 2L), engine.buildSquad().map { it.rosterId })

        val beforeFifth = engine.state
        assertFailure(engine.toggleSquadSelection(5L))
        assertTrue(engine.state.selectedSquad == beforeFifth.selectedSquad)
        assertEquals(beforeFifth, engine.state)
        assertEquals(4, engine.state.selectedSquad.size)

        // On peut retirer un sélectionné puis choisir le cinquième.
        assertSuccess(engine.toggleSquadSelection(1L))
        assertEquals(listOf(4L, 3L, 2L), engine.state.selectedSquad)
        assertSuccess(engine.toggleSquadSelection(5L))
        assertEquals(listOf(4L, 3L, 2L, 5L), engine.state.selectedSquad)
        assertFailure(engine.toggleSquadSelection(6L))
        assertFailure(engine.toggleSquadSelection(999L))
    }

    @Test
    fun clearSquadSelectionRestoresAutomaticDeployment() {
        val engine = CampaignEngine(stateWith(roster = sixUnitRoster(), selectedSquad = listOf(6L, 4L)))
        assertEquals(listOf(6L, 4L, 1L, 3L), engine.buildSquad().map { it.rosterId })
        val cleared = engine.clearSquadSelection()
        assertSuccess(cleared)
        assertEquals(emptyList<Long>(), engine.state.selectedSquad)
        assertEquals(listOf(1L, 3L, 2L, 5L), engine.buildSquad().map { it.rosterId })
        // Appel idempotent : succès sans changement.
        assertSuccess(engine.clearSquadSelection())
        assertEquals(emptyList<Long>(), engine.state.selectedSquad)
    }

    @Test
    fun selectedSquadIsPreservedAcrossRecruitUpgradeResearchAndMissionEnd() {
        val roster = sixUnitRoster()
        val selection = listOf(6L, 2L)
        val engine = CampaignEngine(
            stateWith(
                roster = roster,
                modules = ModuleLevels(barracks = 3, command = 1),
                nextRosterId = 7L,
                selectedSquad = selection
            )
        )
        assertSuccess(engine.upgradeModule(BaseModule.COMMAND))
        assertEquals(selection, engine.state.selectedSquad)
        assertSuccess(engine.startResearch("ballistics"))
        assertEquals(selection, engine.state.selectedSquad)
        assertSuccess(engine.recruit(UnitClass.ASSAULT))
        assertEquals(selection, engine.state.selectedSquad)
        assertTrue(engine.state.roster.any { it.id == 7L })

        val reports = engine.state.roster.map { unit ->
            UnitReport(rosterId = unit.id, name = unit.name, cls = unit.cls, survived = true, kills = 0)
        }
        assertSuccess(engine.completeMission(reports))
        assertEquals(selection, engine.state.selectedSquad)
        assertEquals(1, engine.state.missionIndex)
        // La sélection reste déployée en tête, dans l'ordre, après promotion et recrutement.
        val squadAfterVictory = engine.buildSquad()
        assertEquals(selection, squadAfterVictory.take(2).map { it.rosterId })

        assertSuccess(engine.failMission())
        assertEquals(selection, engine.state.selectedSquad)
        val squadAfterDefeat = engine.buildSquad()
        assertEquals(selection, squadAfterDefeat.take(2).map { it.rosterId })
    }

    @Test
    fun selectedSquadIsNotPrunedWhenOperatorFallsInBattle() {
        val roster = sixUnitRoster()
        val engine = CampaignEngine(stateWith(roster = roster, selectedSquad = listOf(4L, 2L)))
        val reports = listOf(
            UnitReport(rosterId = 4L, name = "Delta", cls = UnitClass.SCOUT, survived = false, kills = 0),
            UnitReport(rosterId = 2L, name = "Bravo", cls = UnitClass.MARKSMAN, survived = true, kills = 2)
        )
        assertSuccess(engine.completeMission(reports))
        // L'état conserve la sélection telle quelle ; buildSquad ignore l'id disparu et complète.
        assertEquals(listOf(4L, 2L), engine.state.selectedSquad)
        assertEquals(listOf(2L), engine.validSelectedSquad())
        val squad = engine.buildSquad()
        assertEquals(listOf(2L, 1L, 3L, 5L), squad.map { it.rosterId })
    }

    // ------------------------------------------------------- missionRequest

    @Test
    fun missionRequestUsesCampaignDefinitionAndDeterministicSeed() {
        val engine = CampaignEngine(stateWith(runSeed = 777L, difficulty = Difficulty.VETERAN, missionIndex = 2))
        val request = engine.missionRequest()
        assertNotNull(request)
        request!!
        val def = CampaignContent.missions[2]
        assertEquals(MissionGenerator.seedFor(777L, 2, 0), request.seed)
        assertEquals(def.biome, request.biome)
        assertEquals(def.objective, request.objective)
        assertEquals(def.mapSize, request.mapSize)
        assertEquals(def.faction, request.faction)
        assertEquals(Difficulty.VETERAN, request.difficulty)
        assertEquals(2, request.campaignMission)
        assertEquals(4, request.squadSize)
        assertEquals(4, request.enemyCount)
        assertEquals(def.title, engine.currentMission()!!.title)

        val nightmare = CampaignEngine(stateWith(difficulty = Difficulty.NIGHTMARE, missionIndex = 7))
        assertEquals(6 + 1, nightmare.missionRequest()!!.enemyCount)
        val recruit = CampaignEngine(stateWith(difficulty = Difficulty.RECRUIT, missionIndex = 0))
        assertEquals(3 - 1, recruit.missionRequest()!!.enemyCount)
        // Plancher à 2 ennemis.
        val floor = CampaignEngine(
            stateWith(difficulty = Difficulty.RECRUIT, missionIndex = 0, failedAttempts = 1)
        )
        assertEquals(2, floor.missionRequest()!!.enemyCount)
    }

    @Test
    fun missionRequestChangesSeedAndReducesEnemyAfterFailure() {
        val engine = CampaignEngine(stateWith(runSeed = 99L, difficulty = Difficulty.VETERAN, missionIndex = 0))
        val first = engine.missionRequest()!!
        assertEquals(MissionGenerator.seedFor(99L, 0, 0), first.seed)
        assertEquals(3, first.enemyCount)

        assertSuccess(engine.failMission())
        assertEquals(1, engine.state.failedAttempts)
        val second = engine.missionRequest()!!
        assertEquals(MissionGenerator.seedFor(99L, 0, 1), second.seed)
        assertNotEquals(first.seed, second.seed)
        assertEquals(2, second.enemyCount)
        assertEquals(0, engine.state.missionIndex)

        assertSuccess(engine.failMission())
        val third = engine.missionRequest()!!
        assertEquals(MissionGenerator.seedFor(99L, 0, 2), third.seed)
        assertEquals(2, third.enemyCount)
        assertNotEquals(second.seed, third.seed)

        val nightmare = CampaignEngine(stateWith(runSeed = 5L, difficulty = Difficulty.NIGHTMARE, missionIndex = 4))
        val before = nightmare.missionRequest()!!
        assertEquals(5 + 1, before.enemyCount)
        assertSuccess(nightmare.failMission())
        assertEquals(5, nightmare.missionRequest()!!.enemyCount)
    }

    @Test
    fun missionRequestAndCurrentMissionAreNullWhenCompleted() {
        val engine = CampaignEngine(stateWith(missionIndex = 8, completed = true))
        assertNull(engine.currentMission())
        assertNull(engine.missionRequest())
        assertTrue(engine.missionRewardPreview() == Resources())
    }

    @Test
    fun missionRequestSquadSizeFollowsRosterSize() {
        val small = CampaignEngine(stateWith(roster = defaultRoster().take(2)))
        assertEquals(2, small.missionRequest()!!.squadSize)
        val empty = CampaignEngine(stateWith(roster = emptyList()))
        assertEquals(0, empty.missionRequest()!!.squadSize)
    }

    // ---------------------------------------------------------- Récompenses

    @Test
    fun rewardPreviewAppliesDoctrineDifficultyAndLabMultipliers() {
        val base = CampaignContent.missions[0].reward // 110 / 35 / 8 / 4

        // Défauts Vétéran, sans amélioration : récompense brute.
        val vanilla = CampaignEngine(stateWith())
        assertEquals(base, vanilla.missionRewardPreview())

        // QG niveau 2 : +10% sur tout.
        val qg2 = CampaignEngine(stateWith(modules = ModuleLevels(command = 2)))
        assertEquals(
            Resources(
                (base.credits * 1.1).roundToInt(),
                (base.alloys * 1.1).roundToInt(),
                (base.xenon * 1.1).roundToInt(),
                (base.science * 1.1).roundToInt()
            ),
            qg2.missionRewardPreview()
        )

        // Laboratoire niveau 2 : +25% science uniquement.
        val lab2 = CampaignEngine(stateWith(modules = ModuleLevels(laboratory = 2)))
        assertEquals(
            Resources(base.credits, base.alloys, base.xenon, (base.science * 1.25).roundToInt()),
            lab2.missionRewardPreview()
        )

        // Logistique orbitale : +15%.
        val logistics = CampaignEngine(stateWith(researched = setOf("ballistics", "logistics")))
        assertEquals(base.times(1.15), logistics.missionRewardPreview())

        // Difficulté Cauchemar : x1.35.
        val nightmare = CampaignEngine(stateWith(difficulty = Difficulty.NIGHTMARE))
        assertEquals(base.times(1.35), nightmare.missionRewardPreview())

        // Difficulté Recrue : x0.85.
        val recruit = CampaignEngine(stateWith(difficulty = Difficulty.RECRUIT))
        assertEquals(base.times(0.85), recruit.missionRewardPreview())

        // Cumul QG 3 (x1.2) + logistique (x1.15) + labo 3 (science x1.5) + Cauchemar (x1.35).
        val stacked = CampaignEngine(
            stateWith(
                modules = ModuleLevels(command = 3, laboratory = 3),
                researched = setOf("ballistics", "logistics"),
                difficulty = Difficulty.NIGHTMARE,
                missionIndex = 7
            )
        )
        val def7 = CampaignContent.missions[7].reward // 300 / 100 / 35 / 12
        val mult = 1.2 * 1.15 * 1.35
        assertEquals(
            Resources(
                (def7.credits * mult).roundToInt(),
                (def7.alloys * mult).roundToInt(),
                (def7.xenon * mult).roundToInt(),
                (def7.science * mult * 1.5).roundToInt()
            ),
            stacked.missionRewardPreview()
        )
    }

    // ------------------------------------------------------ completeMission

    @Test
    fun completeMissionAppliesRewardsXpLossesAndProgression() {
        val roster = defaultRoster()
        val engine = CampaignEngine(
            stateWith(resources = Resources(0, 0, 0, 0), roster = roster, failedAttempts = 2)
        )
        val preview = engine.missionRewardPreview()
        assertEquals(Resources(110, 35, 8, 4), preview)

        val reports = listOf(
            UnitReport(rosterId = 1L, name = "Sgt. Kael Rook", cls = UnitClass.ASSAULT, survived = true, kills = 5),
            UnitReport(rosterId = 2L, name = "Cap. Lyra Voss", cls = UnitClass.MARKSMAN, survived = false, kills = 1)
        )
        val result = engine.completeMission(reports)
        assertSuccess(result)

        val state = engine.state
        assertEquals(preview, state.resources)
        assertEquals(1, state.missionIndex)
        assertEquals(0, state.failedAttempts)
        assertFalse(state.completed)

        // Unit 1 : 5 kills -> 5*25 + 40 = 165 xp, niveau 3 (160 xp requis).
        // Unit 2 est morte : retirée. Units 3 et 4 non déployées : inchangées.
        assertEquals(listOf(1L, 3L, 4L), state.roster.map { it.id })
        val survivor = state.roster.first { it.id == 1L }
        assertEquals(5, survivor.kills)
        assertEquals(5 * com.spacetactics.core.model.UnitCatalog.XP_PER_KILL + com.spacetactics.core.model.UnitCatalog.XP_PER_VICTORY, survivor.xp)
        assertEquals(165, survivor.xp)
        assertEquals(3, survivor.level)
        assertEquals(roster[2], state.roster.first { it.id == 3L })
        assertEquals(roster[3], state.roster.first { it.id == 4L })

        assertTrue(state.lastReport.contains("Le signal fantôme"))
        assertTrue(state.lastReport.contains("110"))
        assertTrue(state.lastReport.contains("35"))
        assertTrue(state.lastReport.contains("Lyra Voss"))
        assertTrue(state.lastReport.contains("Pertes"))
        assertTrue(state.lastReport.contains("niveau 3"))
        assertTrue(result.message.isNotBlank())
    }

    @Test
    fun completeMissionHandlesUndeployedSurvivorsAndReportsWithoutRosterId() {
        val engine = CampaignEngine(stateWith(resources = Resources(0, 0, 0, 0)))
        val reports = listOf(
            UnitReport(rosterId = 3L, name = "Dr. Imani Okafor", cls = UnitClass.TECHNICIAN, survived = true, kills = 1),
            UnitReport(rosterId = null, name = "Inconnu", cls = UnitClass.SCOUT, survived = false, kills = 0)
        )
        assertSuccess(engine.completeMission(reports))
        val state = engine.state
        assertEquals(listOf(1L, 2L, 3L, 4L), state.roster.map { it.id })
        val tech = state.roster.first { it.id == 3L }
        // 1 kill -> 25 + 40 = 65 xp >= 60 => niveau 2.
        assertEquals(65, tech.xp)
        assertEquals(1, tech.kills)
        assertEquals(2, tech.level)
        assertFalse(state.lastReport.contains("Pertes"))
        assertEquals(Resources(110, 35, 8, 4), state.resources)
    }

    @Test
    fun completeMissionCompletesCampaignOnLastMission() {
        val engine = CampaignEngine(stateWith(missionIndex = 7, resources = Resources(0, 0, 0, 0)))
        val reports = engine.state.roster.map {
            UnitReport(rosterId = it.id, name = it.name, cls = it.cls, survived = true, kills = 2)
        }
        val preview = engine.missionRewardPreview()
        assertSuccess(engine.completeMission(reports))
        val state = engine.state
        assertTrue(state.completed)
        assertEquals(8, state.missionIndex)
        assertEquals(preview, state.resources)
        assertNull(engine.currentMission())
        assertNull(engine.missionRequest())
        assertEquals(4, state.roster.size)
        assertTrue(state.roster.all { it.kills == 2 && it.xp == 2 * 25 + 40 && it.level == 2 })
        assertTrue(state.lastReport.contains("Campagne terminée"))
    }

    @Test
    fun failMissionKeepsRosterAndResourcesAndIncrementsAttempts() {
        val engine = CampaignEngine(stateWith(runSeed = 31L, difficulty = Difficulty.VETERAN, missionIndex = 1))
        val before = engine.state
        val result = engine.failMission()
        assertSuccess(result)
        val after = engine.state
        assertEquals(1, after.failedAttempts)
        assertEquals(before.roster, after.roster)
        assertEquals(before.resources, after.resources)
        assertEquals(before.missionIndex, after.missionIndex)
        assertFalse(after.completed)
        assertTrue(after.lastReport.isNotBlank())
        assertNotEquals(before.lastReport, after.lastReport)
        assertTrue(result.message.contains("Cendres de K-17"))

        val request = engine.missionRequest()!!
        assertEquals(MissionGenerator.seedFor(31L, 1, 1), request.seed)
        assertEquals(4 - 1, request.enemyCount)

        assertSuccess(engine.completeMission(listOf(
            UnitReport(1L, "Sgt. Kael Rook", UnitClass.ASSAULT, survived = true, kills = 0)
        )))
        assertEquals(0, engine.state.failedAttempts)
    }

    // -------------------------------------------------------- Actions invalides

    @Test
    fun invalidActionsReturnFailureWithoutMutation() {
        // Recherche inconnue / déjà acquise / prérequis / ressources.
        val richEngine = CampaignEngine(stateWith())
        val richBefore = richEngine.state
        assertFailure(richEngine.startResearch(""))
        assertFailure(richEngine.startResearch("nano"))
        assertFailure(richEngine.upgradeModule(BaseModule.BARRACKS))
        assertFailure(richEngine.recruit(UnitClass.SCOUT))
        assertEquals(richBefore, richEngine.state)

        val already = CampaignEngine(stateWith(researched = setOf("alloys")))
        val alreadyBefore = already.state
        assertFalse(already.canResearch("alloys"))
        assertFailure(already.startResearch("alloys"))
        assertEquals(alreadyBefore, already.state)

        // Module au niveau max.
        val maxed = CampaignEngine(stateWith(modules = ModuleLevels(3, 3, 3, 3)))
        val maxedBefore = maxed.state
        BaseModule.values().forEach { assertFailure(maxed.upgradeModule(it)) }
        assertEquals(maxedBefore, maxed.state)

        // Campagne terminée : completeMission et failMission refusés.
        val done = CampaignEngine(stateWith(missionIndex = 8, completed = true))
        val doneBefore = done.state
        assertFailure(done.completeMission(emptyList()))
        assertFailure(done.failMission())
        assertEquals(doneBefore, done.state)
    }

    @Test
    fun fullCampaignRunReachesVictory() {
        val engine = CampaignEngine()
        engine.newCampaign(2026L, Difficulty.VETERAN)
        var missionsPlayed = 0
        while (!engine.state.completed) {
            val def = engine.currentMission()!!
            assertEquals(missionsPlayed, def.index)
            val request = engine.missionRequest()!!
            assertEquals(missionsPlayed, request.campaignMission)
            assertEquals(MissionGenerator.seedFor(2026L, missionsPlayed, 0), request.seed)
            val squad = engine.buildSquad()
            assertEquals(4, squad.size)
            val reports = squad.map { unit ->
                UnitReport(
                    rosterId = unit.rosterId,
                    name = unit.name,
                    cls = unit.cls!!,
                    survived = true,
                    kills = 1
                )
            }
            assertSuccess(engine.completeMission(reports))
            missionsPlayed++
            assertEquals(missionsPlayed, engine.state.missionIndex)
        }
        assertEquals(8, missionsPlayed)
        assertTrue(engine.state.completed)
        assertEquals(8, engine.state.missionIndex)
        assertNull(engine.currentMission())
        assertNull(engine.missionRequest())
        assertTrue(engine.state.resources.credits > 180)
        assertTrue(engine.buildSquad().all { it.level >= 2 })
    }

    // ------------------------------------------------------ Factions jouables

    @Test
    fun threePlayableCampaignsHaveDistinctMissionsAndNoSelfConflict() {
        assertEquals(3, Faction.values().size)
        assertEquals(CampaignContent.missions, CampaignContent.missionsFor(Faction.HUMAN_ARCHIVE))
        val titleSets = mutableListOf<Set<String>>()
        val chapterSignature = listOf(0, 0, 0, 1, 1, 1, 2, 2)
        for (faction in Faction.values()) {
            val missions = CampaignContent.missionsFor(faction)
            assertEquals(8, missions.size)
            assertEquals((0..7).toList(), missions.map { it.index })
            assertEquals(chapterSignature, missions.map { it.chapter })
            assertEquals(8, missions.map { it.title }.distinct().size)
            assertEquals(8, missions.map { it.briefing }.distinct().size)
            assertTrue(missions.all { it.briefing.length > 80 })
            assertTrue("Aucune auto-affrontement pour $faction", missions.all { it.faction != faction })
            assertEquals("Un seul chapitre par palier", 3, missions.map { it.chapterTitle }.distinct().size)
            titleSets += missions.map { it.title }.toSet()
        }
        for (i in titleSets.indices) for (j in i + 1 until titleSets.size) {
            assertTrue("Titres distincts entre campagnes", (titleSets[i] intersect titleSets[j]).isEmpty())
        }
        val chapterTitles = Faction.values().map { f -> CampaignContent.missionsFor(f).first().chapterTitle }
        assertEquals(3, chapterTitles.distinct().size)

        val endings = Faction.values().map { CampaignContent.endingTitle(it) to CampaignContent.endingText(it) }
        assertEquals(3, endings.map { it.first }.distinct().size)
        assertEquals(3, endings.map { it.second }.distinct().size)
        assertTrue(endings.all { it.first.isNotBlank() && it.second.length > 60 })
        assertEquals(
            "l'aube noire est repoussée et le système est sauvé",
            CampaignContent.endingReportSummary(Faction.HUMAN_ARCHIVE)
        )
        assertEquals(3, Faction.values().map { CampaignContent.endingReportSummary(it) }.distinct().size)
    }

    @Test
    fun factionRostersAndStartingResourcesAreDistinct() {
        val expectedStart = mapOf(
            (Faction.HUMAN_ARCHIVE to Difficulty.VETERAN) to Resources(180, 70, 20, 6),
            (Faction.VOID_SWARM to Difficulty.VETERAN) to Resources(160, 55, 30, 8),
            (Faction.CINDER_LEGION to Difficulty.VETERAN) to Resources(190, 80, 12, 4),
            (Faction.VOID_SWARM to Difficulty.RECRUIT) to Resources(200, 70, 35, 10),
            (Faction.CINDER_LEGION to Difficulty.NIGHTMARE) to Resources(160, 70, 10, 3)
        )
        for ((key, res) in expectedStart) {
            assertEquals(res, CampaignEngine.startingResources(key.first, key.second))
        }
        for (faction in Faction.values()) for (difficulty in Difficulty.values()) {
            val engine = CampaignEngine()
            val state = engine.newCampaign(555L, difficulty, faction)
            assertEquals(faction, state.faction)
            assertEquals(CampaignEngine.startingResources(faction, difficulty), state.resources)
            assertEquals(4, state.roster.size)
            assertEquals(UnitCatalog.classesFor(faction), state.roster.map { it.cls })
            assertEquals(4, state.roster.map { it.cls }.distinct().size)
            assertEquals(4, state.roster.map { it.name }.distinct().size)
            assertTrue(state.roster.all { it.level == 1 && it.xp == 0 && it.kills == 0 })
            assertEquals(5L, state.nextRosterId)
            assertTrue(state.lastReport.isNotBlank())
        }
        assertEquals(
            listOf(UnitClass.VOID_RAVAGER, UnitClass.VOID_SPITTER, UnitClass.VOID_WEAVER, UnitClass.VOID_STALKER),
            UnitCatalog.classesFor(Faction.VOID_SWARM)
        )
        assertEquals(
            listOf(UnitClass.CINDER_BREACHER, UnitClass.CINDER_SHARPSHOOTER, UnitClass.CINDER_SAPPER, UnitClass.CINDER_RAIDER),
            UnitCatalog.classesFor(Faction.CINDER_LEGION)
        )
        assertEquals(12, UnitCatalog.classesFor(Faction.HUMAN_ARCHIVE).size + UnitCatalog.classesFor(Faction.VOID_SWARM).size + UnitCatalog.classesFor(Faction.CINDER_LEGION).size)
        assertEquals(12, UnitClass.values().toSet().size)

        // Les 3 campagnes démarrent avec des rosters et des doctrines de départ distincts.
        val human = CampaignEngine().newCampaign(1L, Difficulty.VETERAN, Faction.HUMAN_ARCHIVE)
        val void = CampaignEngine().newCampaign(1L, Difficulty.VETERAN, Faction.VOID_SWARM)
        val cinder = CampaignEngine().newCampaign(1L, Difficulty.VETERAN, Faction.CINDER_LEGION)
        assertEquals(3, listOf(human.roster, void.roster, cinder.roster).map { r -> r.map { it.name }.toSet() }.distinct().size)
        assertEquals(3, listOf(human.resources, void.resources, cinder.resources).distinct().size)
    }

    @Test
    fun researchIsStrictlyRestrictedToPlayerFaction() {
        val voidEngine = CampaignEngine(stateWith(faction = Faction.VOID_SWARM))
        assertTrue(voidEngine.isResearchAvailable(ResearchCatalog.VOID_CHITIN))
        assertTrue(voidEngine.canResearch(ResearchCatalog.VOID_CHITIN))
        // Technologie humaine étrangère : ni disponible, ni lançable, état inchangé.
        val before = voidEngine.state
        assertFalse(voidEngine.isResearchAvailable(ResearchCatalog.BALLISTICS))
        assertFalse(voidEngine.canResearch(ResearchCatalog.BALLISTICS))
        val denied = voidEngine.startResearch(ResearchCatalog.BALLISTICS)
        assertFailure(denied)
        assertTrue(denied.message.contains(Faction.HUMAN_ARCHIVE.label))
        assertEquals(before, voidEngine.state)
        // Prérequis internes à la faction.
        assertFalse(voidEngine.isResearchAvailable(ResearchCatalog.VOID_EYES))
        val richVoid = CampaignEngine(
            stateWith(faction = Faction.VOID_SWARM, researched = setOf(ResearchCatalog.VOID_FANGS))
        )
        assertTrue(richVoid.isResearchAvailable(ResearchCatalog.VOID_EYES))
        assertSuccess(richVoid.startResearch(ResearchCatalog.VOID_EYES))
        assertTrue(ResearchCatalog.VOID_EYES in richVoid.state.researched)

        val cinderEngine = CampaignEngine(stateWith(faction = Faction.CINDER_LEGION))
        assertTrue(cinderEngine.isResearchAvailable(ResearchCatalog.CINDER_PLATES))
        val deniedVoid = cinderEngine.startResearch(ResearchCatalog.VOID_CHITIN)
        assertFailure(deniedVoid)
        assertTrue(deniedVoid.message.contains(Faction.VOID_SWARM.label))
        assertFailure(cinderEngine.startResearch(ResearchCatalog.CINDER_THERMOBARIC))

        val humanEngine = CampaignEngine(stateWith(faction = Faction.HUMAN_ARCHIVE))
        val deniedCinder = humanEngine.startResearch(ResearchCatalog.CINDER_AMMO)
        assertFailure(deniedCinder)
        assertTrue(deniedCinder.message.contains(Faction.CINDER_LEGION.label))
        // Les technologies racines des trois arbres coûtent bien des ressources.
        assertSuccess(humanEngine.startResearch(ResearchCatalog.BALLISTICS))
        assertSuccess(voidEngine.startResearch(ResearchCatalog.VOID_CHITIN))
        assertSuccess(cinderEngine.startResearch(ResearchCatalog.CINDER_PLATES))
    }

    @Test
    fun factionDoctrinesApplyTheirOwnBonuses() {
        val voidBaseline = CampaignEngine(stateWith(faction = Faction.VOID_SWARM)).doctrine()
        assertEquals(0, voidBaseline.armor)
        val voidChitin = CampaignEngine(
            stateWith(faction = Faction.VOID_SWARM, researched = setOf(ResearchCatalog.VOID_CHITIN))
        ).doctrine()
        assertEquals(voidBaseline.armor + 1, voidChitin.armor)

        // Une technologie étrangère présente dans l'état est ignorée par la doctrine.
        val ignored = CampaignEngine(
            stateWith(
                faction = Faction.VOID_SWARM,
                researched = setOf(ResearchCatalog.BALLISTICS, ResearchCatalog.VOID_CHITIN)
            )
        ).doctrine()
        assertEquals(voidBaseline.rangedDamage, ignored.rangedDamage)
        assertEquals(voidBaseline.armor + 1, ignored.armor)

        val voidFangs = CampaignEngine(
            stateWith(faction = Faction.VOID_SWARM, researched = setOf(ResearchCatalog.VOID_FANGS))
        ).doctrine()
        assertEquals(voidBaseline.rangedDamage + 1, voidFangs.rangedDamage)
        val voidHarvest = CampaignEngine(
            stateWith(faction = Faction.VOID_SWARM, researched = setOf(ResearchCatalog.VOID_FANGS, ResearchCatalog.VOID_HARVEST))
        ).doctrine()
        assertEquals(1.15, voidHarvest.rewardMultiplier, 1e-9)
        val voidSpores = CampaignEngine(
            stateWith(faction = Faction.VOID_SWARM, researched = setOf(ResearchCatalog.VOID_INSTINCT, ResearchCatalog.VOID_SPORES))
        ).doctrine()
        assertEquals(1, voidSpores.grenadeRadiusBonus)
        assertEquals(1, voidSpores.grenadeDamageBonus)
        val voidCarapace = CampaignEngine(
            stateWith(faction = Faction.VOID_SWARM, researched = setOf(ResearchCatalog.VOID_CHITIN, ResearchCatalog.VOID_CARAPACE))
        ).doctrine()
        assertEquals(voidBaseline.maxHp + 3, voidCarapace.maxHp)
        assertEquals(voidBaseline.armor + 2, voidCarapace.armor)
        val voidSymbiosis = CampaignEngine(
            stateWith(faction = Faction.VOID_SWARM, researched = setOf(ResearchCatalog.VOID_CHITIN, ResearchCatalog.VOID_SYMBIOSIS))
        ).doctrine()
        assertEquals(2, voidSymbiosis.firstHitShield)

        val cinderBaseline = CampaignEngine(stateWith(faction = Faction.CINDER_LEGION)).doctrine()
        val cinderPlates = CampaignEngine(
            stateWith(faction = Faction.CINDER_LEGION, researched = setOf(ResearchCatalog.CINDER_PLATES))
        ).doctrine()
        assertEquals(cinderBaseline.armor + 1, cinderPlates.armor)
        val cinderAmmo = CampaignEngine(
            stateWith(faction = Faction.CINDER_LEGION, researched = setOf(ResearchCatalog.CINDER_AMMO))
        ).doctrine()
        assertEquals(cinderBaseline.rangedDamage + 1, cinderAmmo.rangedDamage)
        val cinderContracts = CampaignEngine(
            stateWith(faction = Faction.CINDER_LEGION, researched = setOf(ResearchCatalog.CINDER_AMMO, ResearchCatalog.CINDER_CONTRACTS))
        ).doctrine()
        assertEquals(1.15, cinderContracts.rewardMultiplier, 1e-9)
        // Cumul QG + contrat cendré.
        val cinderStacked = CampaignEngine(
            stateWith(
                faction = Faction.CINDER_LEGION,
                modules = ModuleLevels(command = 2),
                researched = setOf(ResearchCatalog.CINDER_AMMO, ResearchCatalog.CINDER_CONTRACTS)
            )
        ).doctrine()
        assertEquals(1.1 * 1.15, cinderStacked.rewardMultiplier, 1e-9)

        // Les classes xeno et cendre reçoivent bien la doctrine (et le bonus d'armure de faction).
        val voidSquad = CampaignEngine(
            stateWith(
                faction = Faction.VOID_SWARM,
                roster = defaultRoster().map {
                    when (it.id) {
                        1L -> it.copy(cls = UnitClass.VOID_RAVAGER)
                        2L -> it.copy(cls = UnitClass.VOID_SPITTER)
                        3L -> it.copy(cls = UnitClass.VOID_WEAVER)
                        else -> it.copy(cls = UnitClass.VOID_STALKER)
                    }
                },
                researched = setOf(ResearchCatalog.VOID_CHITIN)
            )
        ).buildSquad()
        assertEquals(4, voidSquad.size)
        val ravager = voidSquad.first { it.cls == UnitClass.VOID_RAVAGER }
        assertEquals(1, ravager.armor)
        assertTrue(voidSquad.all { it.isPlayer })
    }

    @Test
    fun recruitOnlyFactionClassesAndUniqueNamesAcrossFactions() {
        for (faction in Faction.values()) {
            val start = CampaignEngine().newCampaign(77L, Difficulty.VETERAN, faction)
            val engine = CampaignEngine(
                start.copy(resources = rich(), modules = ModuleLevels(command = 3, barracks = 3))
            )
            val foreign = UnitClass.values().first { it !in UnitCatalog.classesFor(faction) }
            assertFalse(engine.canRecruit(foreign))
            val before = engine.state
            val denied = engine.recruit(foreign)
            assertFailure(denied)
            assertTrue(denied.message.contains(faction.label))
            assertEquals(before, engine.state)

            for (cls in UnitCatalog.classesFor(faction)) {
                assertTrue(engine.canRecruit(cls))
                assertSuccess(engine.recruit(cls))
            }
            assertEquals(8, engine.state.roster.size)
            assertEquals(8, engine.state.roster.map { it.name }.distinct().size)
            assertTrue(engine.state.roster.drop(4).all { it.cls in UnitCatalog.classesFor(faction) })
            assertFalse(engine.canRecruit(UnitCatalog.classesFor(faction).first()))
            assertFailure(engine.recruit(UnitCatalog.classesFor(faction).first()))
        }
    }

    @Test
    fun eachFactionCampaignCanBeCompletedWithItsOwnRequestAndEnding() {
        for (faction in Faction.values()) {
            val engine = CampaignEngine()
            engine.newCampaign(2027L, Difficulty.VETERAN, faction)
            var played = 0
            while (!engine.state.completed) {
                val def = engine.currentMission()!!
                assertEquals(faction, engine.state.faction)
                assertEquals(CampaignContent.missionsFor(faction)[played], def)
                val request = engine.missionRequest()!!
                assertEquals(def.faction, request.faction)
                assertNotEquals(faction, request.faction)
                val squad = engine.buildSquad()
                assertEquals(4, squad.size)
                assertTrue(squad.all { it.cls in UnitCatalog.classesFor(faction) })
                val reports = squad.map { unit ->
                    UnitReport(
                        rosterId = unit.rosterId,
                        name = unit.name,
                        cls = unit.cls!!,
                        survived = true,
                        kills = 1
                    )
                }
                assertSuccess(engine.completeMission(reports))
                played++
                assertEquals(played, engine.state.missionIndex)
            }
            assertEquals(8, played)
            assertTrue(engine.state.completed)
            assertNull(engine.currentMission())
            assertNull(engine.missionRequest())
            assertEquals(faction, engine.state.faction)
            assertTrue(engine.state.lastReport.contains("Campagne terminée"))
            assertTrue(engine.state.lastReport.contains(CampaignContent.endingReportSummary(faction)))
            assertFailure(engine.completeMission(emptyList()))
            assertFailure(engine.failMission())
        }
    }
}
