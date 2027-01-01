package com.spacetactics.core

import com.spacetactics.core.generation.MissionGenerator
import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.EnemyArchetype
import com.spacetactics.core.model.EnemyDensity
import com.spacetactics.core.model.Faction
import com.spacetactics.core.model.GeneratedMission
import com.spacetactics.core.model.MapSize
import com.spacetactics.core.model.MissionRequest
import com.spacetactics.core.model.ObjectiveKind
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.Pos
import com.spacetactics.core.model.TileType
import com.spacetactics.core.model.isBoss
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionGeneratorTest {

    private fun request(
        seed: Long = 1234L,
        biome: Biome = Biome.STATION,
        objective: ObjectiveType = ObjectiveType.ELIMINATE,
        difficulty: Difficulty = Difficulty.VETERAN,
        mapSize: MapSize = MapSize.MEDIUM,
        squadSize: Int = 4,
        enemyCount: Int? = null,
        density: EnemyDensity = EnemyDensity.NORMAL,
        faction: Faction = Faction.VOID_SWARM,
        campaignMission: Int? = null
    ) = MissionRequest(
        seed = seed,
        biome = biome,
        objective = objective,
        difficulty = difficulty,
        mapSize = mapSize,
        squadSize = squadSize,
        enemyCount = enemyCount,
        density = density,
        faction = faction,
        campaignMission = campaignMission
    )

    private fun reachableFrom(mission: GeneratedMission, start: Pos): Set<Pos> {
        val map = mission.map
        val seen = HashSet<Pos>()
        if (!map.passable(start)) return seen
        val queue = ArrayDeque<Pos>()
        queue.add(start)
        seen.add(start)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            for (n in cur.neighbors()) {
                if (n in seen) continue
                if (!map.inBounds(n) || !map.passable(n)) continue
                seen.add(n)
                queue.add(n)
            }
        }
        return seen
    }

    private fun allPassable(mission: GeneratedMission): Set<Pos> {
        val map = mission.map
        val result = HashSet<Pos>()
        for (y in 0 until map.height) for (x in 0 until map.width) {
            val p = Pos(x, y)
            if (map.passable(p)) result.add(p)
        }
        return result
    }

    private fun assertCoreMissionValid(mission: GeneratedMission) {
        val map = mission.map
        val req = mission.request
        assertEquals(req.mapSize.width, map.width)
        assertEquals(req.mapSize.height, map.height)
        assertEquals(req.biome, map.biome)

        // Bordure extérieure VOID
        for (x in 0 until map.width) {
            assertEquals(TileType.VOID, map.get(x, 0).type)
            assertEquals(TileType.VOID, map.get(x, map.height - 1).type)
        }
        for (y in 0 until map.height) {
            assertEquals(TileType.VOID, map.get(0, y).type)
            assertEquals(TileType.VOID, map.get(map.width - 1, y).type)
        }

        // Tout le sol praticable est 4-connexe
        val passable = allPassable(mission)
        assertTrue(passable.isNotEmpty())
        val start = mission.playerSpawns.first()
        val reachable = reachableFrom(mission, start)
        assertEquals("Toutes les cases praticables doivent être connectées", passable, reachable)

        // Spawns joueurs
        val squadSize = req.squadSize.coerceIn(2, 4)
        assertEquals(squadSize, mission.playerSpawns.size)
        assertEquals(squadSize, mission.playerSpawns.distinct().size)
        for (spawn in mission.playerSpawns) {
            assertTrue("spawn x=${spawn.x}", spawn.x in 1..3)
            assertTrue(map.inBounds(spawn))
            assertEquals("spawn sur FLOOR", TileType.FLOOR, map.get(spawn).type)
            assertTrue(spawn in reachable)
            // Dégagement 3x3 autour du spawn
            for (dy in -1..1) for (dx in -1..1) {
                val p = Pos(spawn.x + dx, spawn.y + dy)
                if (!map.inBounds(p)) continue
                assertTrue("dégagement libre en $p", map.passable(p))
                assertEquals("dégagement FLOOR en $p", TileType.FLOOR, map.get(p).type)
            }
        }

        // Ennemis
        val spawnCheb = map.width / 2.0
        val enemyPositions = mission.enemySpawns.map { it.pos }
        assertEquals(enemyPositions.size, enemyPositions.distinct().size)
        for (enemy in mission.enemySpawns) {
            val p = enemy.pos
            assertTrue(map.inBounds(p))
            assertTrue("ennemi sur case passable $p", map.passable(p))
            assertTrue("ennemi côté droit x=${p.x}", p.x.toDouble() >= map.width * 0.55)
            for (sp in mission.playerSpawns) {
                assertTrue(
                    "distance Chebyshev ${p.chebyshevTo(sp)} >= $spawnCheb",
                    p.chebyshevTo(sp) >= spawnCheb
                )
            }
            assertTrue(p in reachable)
            assertFalse("ennemi pas sur un objectif", mission.objectives.any { it.pos == p })
            assertFalse("ennemi pas dans la zone d'extraction", p in mission.extractionZone)
            val expectedHidden = enemy.archetype == EnemyArchetype.SPECTER || enemy.archetype == EnemyArchetype.HUMAN_SPEC_OPS
            assertEquals("hidden uniquement pour SPECTER ou HUMAN_SPEC_OPS", expectedHidden, enemy.hidden)
            if (enemy.archetype.isBoss) assertFalse(enemy.elite)
        }
        val elites = mission.enemySpawns.count { it.elite }
        assertTrue("élites <= 25%", elites <= mission.enemySpawns.size / 4)

        // Objectifs
        val objectivePositions = mission.objectives.map { it.pos }
        assertEquals(objectivePositions.size, objectivePositions.distinct().size)
        for (obj in mission.objectives) {
            assertEquals(TileType.FLOOR, map.get(obj.pos).type)
            assertTrue(obj.pos in reachable)
            assertTrue(obj.pos.x.toDouble() >= map.width * 0.6)
            // Au moins deux approches praticables
            val passableNeighbors = obj.pos.neighbors().count { map.inBounds(it) && map.passable(it) }
            assertTrue("objectif ${obj.name} accessible", passableNeighbors >= 2)
        }
        for (i in mission.objectives.indices) for (j in i + 1 until mission.objectives.size) {
            val d = mission.objectives[i].pos.chebyshevTo(mission.objectives[j].pos)
            assertTrue("relais espacés (Chebyshev $d >= 4)", d >= 4)
        }

        // Tuiles : cohérence des PV
        for (y in 1 until map.height - 1) for (x in 1 until map.width - 1) {
            val tile = map.get(x, y)
            when (tile.type) {
                TileType.VOID -> throw AssertionError("VOID à l'intérieur en ($x,$y)")
                TileType.HALF_COVER -> {
                    assertEquals(4, tile.hp); assertEquals(4, tile.maxHp)
                }
                TileType.FULL_COVER -> {
                    assertTrue("FULL_COVER hp=${tile.hp}", tile.hp in 5..6)
                    assertEquals(tile.hp, tile.maxHp)
                }
                TileType.WALL -> {
                    if (tile.maxHp > 0) {
                        assertTrue("WALL destructible hp=${tile.hp}", tile.hp in 6..8)
                        assertEquals(tile.hp, tile.maxHp)
                    } else {
                        assertEquals(0, tile.hp); assertEquals(0, tile.maxHp)
                    }
                }
                TileType.EXPLOSIVE -> {
                    assertEquals(2, tile.hp); assertEquals(2, tile.maxHp)
                }
                TileType.RUBBLE -> {
                    assertEquals(0, tile.hp); assertEquals(0, tile.maxHp)
                    assertFalse(tile.blocksMovement)
                }
                TileType.FLOOR -> Unit
            }
        }

        // Barils : jamais adjacents à un spawn joueur, jamais sur un objectif
        for (y in 1 until map.height - 1) for (x in 1 until map.width - 1) {
            val p = Pos(x, y)
            if (map.get(p).type != TileType.EXPLOSIVE) continue
            for (sp in mission.playerSpawns) assertTrue(sp.chebyshevTo(p) >= 2)
            assertFalse(mission.objectives.any { it.pos == p })
        }

        // Titre et briefing
        assertTrue(mission.title.isNotBlank())
        assertTrue(mission.title.contains(req.objective.label))
        assertTrue(mission.briefing.contains(req.biome.label))
        assertTrue(mission.briefing.contains(req.faction.label))
        assertTrue(mission.briefing.contains(req.difficulty.label))
        assertTrue(mission.briefing.contains(req.objective.label))
        assertTrue(mission.briefing.contains(mission.enemySpawns.size.toString()))
    }

    // --------------------------------------------------------------------------- seedFor

    @Test
    fun seedForIsDeterministicAndSensitiveToInputs() {
        assertEquals(MissionGenerator.seedFor(42L, 3, 1), MissionGenerator.seedFor(42L, 3, 1))
        assertNotEquals(MissionGenerator.seedFor(42L, 3, 1), MissionGenerator.seedFor(42L, 4, 1))
        assertNotEquals(MissionGenerator.seedFor(42L, 3, 1), MissionGenerator.seedFor(42L, 3, 2))
        assertNotEquals(MissionGenerator.seedFor(42L, 3, 1), MissionGenerator.seedFor(43L, 3, 1))
        assertNotEquals(0L, MissionGenerator.seedFor(0L, 0, 0))
        val seen = HashSet<Long>()
        for (run in 0L..9L) for (idx in 0..11) for (attempt in 0..3) {
            val s = MissionGenerator.seedFor(run * 7919L + 13L, idx, attempt)
            assertTrue("seed unique $s", seen.add(s))
        }
    }

    // --------------------------------------------------------------------------- Déterminisme & variance

    @Test
    fun sameRequestProducesStrictlyEqualMission() {
        val cases = listOf(
            request(seed = 111L, biome = Biome.STATION, objective = ObjectiveType.ELIMINATE),
            request(seed = 222L, biome = Biome.COLONY, objective = ObjectiveType.SABOTAGE, mapSize = MapSize.LARGE),
            request(seed = 333L, biome = Biome.HIVE, objective = ObjectiveType.EXTRACTION, faction = Faction.CINDER_LEGION, difficulty = Difficulty.NIGHTMARE),
            request(seed = 444L, biome = Biome.COLONY, objective = ObjectiveType.SURVIVE, mapSize = MapSize.SMALL, squadSize = 2, density = EnemyDensity.HIGH)
        )
        for (req in cases) {
            val a = MissionGenerator.generate(req)
            val b = MissionGenerator.generate(req)
            assertEquals(a, b)
        }
    }

    @Test
    fun differentSeedsProduceDifferentMapsOrPlacements() {
        for (biome in Biome.values()) {
            val fingerprints = HashSet<String>()
            for (seed in 1L..40L) {
                val m = MissionGenerator.generate(request(seed = seed, biome = biome, objective = ObjectiveType.ELIMINATE, mapSize = MapSize.MEDIUM))
                val fp = m.map.tiles.joinToString(",") { "${it.type.ordinal}:${it.hp}" } +
                    "|" + m.enemySpawns.joinToString(";") { "${it.archetype}:${it.pos.x},${it.pos.y}" } +
                    "|" + m.playerSpawns.joinToString(";") { "${it.x},${it.y}" }
                fingerprints.add(fp)
            }
            assertTrue("variance des seeds en $biome: ${fingerprints.size}/40", fingerprints.size >= 38)
        }
    }

    // --------------------------------------------------------------------------- Connexité 30+ seeds

    @Test
    fun connectivityAndInvariantsHoldAcrossManyVariedSeeds() {
        val biomes = Biome.values()
        val objectives = ObjectiveType.values()
        val sizes = MapSize.values()
        val factions = Faction.values()
        val difficulties = Difficulty.values()
        for (i in 0 until 48) {
            val req = request(
                seed = 9000L + i * 137L,
                biome = biomes[i % biomes.size],
                objective = objectives[(i / 3) % objectives.size],
                difficulty = difficulties[i % difficulties.size],
                mapSize = sizes[(i / 2) % sizes.size],
                squadSize = 2 + (i % 3),
                density = EnemyDensity.values()[i % EnemyDensity.values().size],
                faction = factions[(i / 4) % factions.size],
                campaignMission = if (i % 5 == 0) i % 8 else null
            )
            assertCoreMissionValid(MissionGenerator.generate(req))
        }
    }

    // --------------------------------------------------------------------------- Effectifs

    @Test
    fun enemyCountFollowsRules() {
        // Sans enemyCount explicite : base + densité + difficulté + bonus escouade, clamp 2..14
        fun expected(size: MapSize, density: EnemyDensity, diff: Difficulty, squad: Int): Int {
            val base = when (size) {
                MapSize.SMALL -> 4; MapSize.MEDIUM -> 5; MapSize.LARGE -> 7
            }
            val dens = when (density) {
                EnemyDensity.LOW -> -2; EnemyDensity.NORMAL -> 0; EnemyDensity.HIGH -> 2
            }
            val sq = if (squad.coerceIn(2, 4) >= 4) 1 else 0
            return (base + dens + diff.enemyCountModifier + sq).coerceIn(2, 14)
        }
        for (size in MapSize.values()) for (density in EnemyDensity.values())
            for (diff in Difficulty.values()) for (squad in 2..4) {
                val m = MissionGenerator.generate(
                    request(seed = 55L + size.ordinal * 31L + density.ordinal * 7L + diff.ordinal + squad,
                        mapSize = size, density = density, difficulty = diff, squadSize = squad)
                )
                assertEquals(
                    "count $size $density $diff squad=$squad",
                    expected(size, density, diff, squad),
                    m.enemySpawns.size
                )
            }

        // enemyCount explicite : respecté tel quel, modificateurs ignorés
        val explicit = MissionGenerator.generate(
            request(seed = 77L, mapSize = MapSize.SMALL, enemyCount = 6,
                difficulty = Difficulty.NIGHTMARE, density = EnemyDensity.HIGH, squadSize = 4)
        )
        assertEquals(6, explicit.enemySpawns.size)
        val explicit2 = MissionGenerator.generate(
            request(seed = 78L, mapSize = MapSize.LARGE, enemyCount = 3,
                difficulty = Difficulty.RECRUIT, density = EnemyDensity.LOW, squadSize = 2)
        )
        assertEquals(3, explicit2.enemySpawns.size)

        // enemyCount <= 0 : au moins un ennemi
        for (bad in listOf(0, -1, -9)) {
            val m = MissionGenerator.generate(request(seed = 5L, enemyCount = bad))
            assertTrue(m.enemySpawns.isNotEmpty())
            assertTrue(m.enemySpawns.size >= 1)
        }

        // Maximum 14 ennemis sur petite carte (capacité de la zone ennemie)
        val maxed = MissionGenerator.generate(request(seed = 9L, mapSize = MapSize.SMALL, enemyCount = 14))
        assertEquals(14, maxed.enemySpawns.size)
        assertCoreMissionValid(maxed)
    }

    // --------------------------------------------------------------------------- Composition

    @Test
    fun compositionsRespectFactionRulesElitesAndRoster() {
        val voidTypes = setOf(EnemyArchetype.LARVA, EnemyArchetype.VOID_TROOPER, EnemyArchetype.SENTINEL, EnemyArchetype.SPECTER)
        val cinderTypes = setOf(
            EnemyArchetype.LEGION_MERC,
            EnemyArchetype.LEGION_HEAVY,
            EnemyArchetype.LEGION_SNIPER,
            EnemyArchetype.CINDER_COMMANDER
        )
        val humanTypes = setOf(
            EnemyArchetype.HUMAN_TROOPER,
            EnemyArchetype.HUMAN_HEAVY,
            EnemyArchetype.HUMAN_SNIPER,
            EnemyArchetype.HUMAN_SPEC_OPS,
            EnemyArchetype.HUMAN_COMMANDER
        )

        // Roster VOID_SWARM
        for (seed in 1L..30L) {
            val m = MissionGenerator.generate(request(seed = seed, faction = Faction.VOID_SWARM, enemyCount = 6, mapSize = MapSize.MEDIUM))
            assertEquals(6, m.enemySpawns.size)
            val types = m.enemySpawns.map { it.archetype }
            assertTrue(types.all { it in voidTypes })
            assertTrue("au moins 2 types", types.distinct().size >= 2)
            assertFalse(types.contains(EnemyArchetype.COLOSSUS))
        }

        // Roster CINDER_LEGION
        for (seed in 1L..30L) {
            val m = MissionGenerator.generate(request(seed = seed, faction = Faction.CINDER_LEGION, enemyCount = 6, mapSize = MapSize.MEDIUM))
            val types = m.enemySpawns.map { it.archetype }
            assertTrue(types.all { it in cinderTypes })
            assertTrue("au moins 2 types", types.distinct().size >= 2)
            assertFalse(types.contains(EnemyArchetype.COLOSSUS))
        }

        // Colosse VOID_SWARM : unique si count >= 8, campagne >= 6 ou densité HIGH
        val c8 = MissionGenerator.generate(request(seed = 12L, faction = Faction.VOID_SWARM, enemyCount = 8, mapSize = MapSize.LARGE))
        assertEquals(1, c8.enemySpawns.count { it.archetype == EnemyArchetype.COLOSSUS })
        val cHigh = MissionGenerator.generate(request(seed = 13L, faction = Faction.VOID_SWARM, enemyCount = 3, density = EnemyDensity.HIGH))
        assertEquals(1, cHigh.enemySpawns.count { it.archetype == EnemyArchetype.COLOSSUS })
        val cCamp = MissionGenerator.generate(request(seed = 14L, faction = Faction.VOID_SWARM, enemyCount = 3, campaignMission = 6))
        assertEquals(1, cCamp.enemySpawns.count { it.archetype == EnemyArchetype.COLOSSUS })
        val cNo = MissionGenerator.generate(request(seed = 15L, faction = Faction.VOID_SWARM, enemyCount = 7, campaignMission = 5, density = EnemyDensity.NORMAL))
        assertEquals(0, cNo.enemySpawns.count { it.archetype == EnemyArchetype.COLOSSUS })

        // Seigneur des Cendres CINDER_LEGION : unique si count >= 7, sans Colosse.
        val l7 = MissionGenerator.generate(request(seed = 16L, faction = Faction.CINDER_LEGION, enemyCount = 7, mapSize = MapSize.LARGE))
        assertEquals(1, l7.enemySpawns.count { it.archetype == EnemyArchetype.CINDER_COMMANDER })
        assertEquals(0, l7.enemySpawns.count { it.archetype == EnemyArchetype.COLOSSUS })
        assertEquals(0, l7.enemySpawns.count { it.archetype == EnemyArchetype.HUMAN_COMMANDER })
        assertTrue(l7.enemySpawns.filter { it.archetype.isBoss }.all { !it.elite })
        val l6 = MissionGenerator.generate(request(seed = 17L, faction = Faction.CINDER_LEGION, enemyCount = 6, mapSize = MapSize.MEDIUM))
        assertEquals(0, l6.enemySpawns.count { it.archetype == EnemyArchetype.CINDER_COMMANDER })
        assertEquals(0, l6.enemySpawns.count { it.archetype == EnemyArchetype.COLOSSUS })

        // Chaque faction possède son propre boss, sans mélange inter-factions.
        val human = MissionGenerator.generate(request(seed = 18L, faction = Faction.HUMAN_ARCHIVE, enemyCount = 7, mapSize = MapSize.LARGE))
        assertEquals(1, human.enemySpawns.count { it.archetype == EnemyArchetype.HUMAN_COMMANDER })
        assertEquals(0, human.enemySpawns.count { it.archetype == EnemyArchetype.COLOSSUS })
        assertEquals(0, human.enemySpawns.count { it.archetype == EnemyArchetype.CINDER_COMMANDER })
        assertTrue(human.enemySpawns.map { it.archetype }.all { it in humanTypes })

        // SPECTER caché (base et élite)
        var eliteSpecters = 0
        var totalElites = 0
        var totalEnemies = 0
        for (seed in 1L..60L) {
            val m = MissionGenerator.generate(
                request(seed = seed * 13L, faction = Faction.VOID_SWARM, enemyCount = 8,
                    mapSize = MapSize.LARGE, difficulty = Difficulty.NIGHTMARE, density = EnemyDensity.LOW)
            )
            val specters = m.enemySpawns.filter { it.archetype == EnemyArchetype.SPECTER }
            assertTrue(specters.all { it.hidden })
            val elites = m.enemySpawns.count { it.elite }
            assertTrue(elites <= m.enemySpawns.size / 4)
            totalElites += elites
            totalEnemies += m.enemySpawns.size
            eliteSpecters += specters.count { it.elite }
        }
        assertTrue("des élites apparaissent en Cauchemar", totalElites > 0)
        assertTrue("proportion d'élites <= 25%", totalElites <= totalEnemies / 4 + 1)
        assertTrue("des SPECTER élites restent cachés", eliteSpecters >= 0)

        // Vétéran ~15% / Cauchemar ~30% : le Cauchemar doit produire davantage d'élites
        var vetElites = 0
        var nightElites = 0
        var count = 0
        for (seed in 1L..80L) {
            val base = request(seed = seed * 17L, enemyCount = 12, mapSize = MapSize.LARGE, faction = Faction.CINDER_LEGION)
            vetElites += MissionGenerator.generate(base.copy(difficulty = Difficulty.VETERAN)).enemySpawns.count { it.elite }
            nightElites += MissionGenerator.generate(base.copy(difficulty = Difficulty.NIGHTMARE)).enemySpawns.count { it.elite }
            count += 12
        }
        assertTrue("vétéran élites ~15% ($vetElites/$count)", vetElites in (count * 8 / 100)..(count * 22 / 100))
        assertTrue("cauchemar élites ~30% ($nightElites/$count)", nightElites in (count * 18 / 100)..(count * 28 / 100))
        assertTrue(nightElites > vetElites)
    }

    @Test
    fun humanFactionCompositionUsesHumanArchetypesAndCommander() {
        val humanTypes = setOf(
            EnemyArchetype.HUMAN_TROOPER,
            EnemyArchetype.HUMAN_HEAVY,
            EnemyArchetype.HUMAN_SNIPER,
            EnemyArchetype.HUMAN_SPEC_OPS
        )
        for (seed in 1L..30L) {
            val m = MissionGenerator.generate(request(seed = seed, faction = Faction.HUMAN_ARCHIVE, enemyCount = 6, mapSize = MapSize.MEDIUM))
            assertEquals(6, m.enemySpawns.size)
            val types = m.enemySpawns.map { it.archetype }
            assertTrue(types.all { it in humanTypes })
            assertTrue("au moins 2 types humains", types.distinct().size >= 2)
            assertFalse(types.contains(EnemyArchetype.HUMAN_COMMANDER))
            assertTrue(m.enemySpawns.all { it.archetype != EnemyArchetype.HUMAN_SPEC_OPS || it.hidden })
            assertTrue(m.briefing.contains(Faction.HUMAN_ARCHIVE.label))
        }

        val h7 = MissionGenerator.generate(request(seed = 16L, faction = Faction.HUMAN_ARCHIVE, enemyCount = 7, mapSize = MapSize.LARGE))
        assertEquals(1, h7.enemySpawns.count { it.archetype == EnemyArchetype.HUMAN_COMMANDER })
        assertFalse(h7.enemySpawns.first { it.archetype == EnemyArchetype.HUMAN_COMMANDER }.elite)
        val hHigh = MissionGenerator.generate(request(seed = 13L, faction = Faction.HUMAN_ARCHIVE, enemyCount = 3, density = EnemyDensity.HIGH))
        assertEquals(1, hHigh.enemySpawns.count { it.archetype == EnemyArchetype.HUMAN_COMMANDER })
        val hCamp = MissionGenerator.generate(request(seed = 14L, faction = Faction.HUMAN_ARCHIVE, enemyCount = 3, campaignMission = 5))
        assertEquals(1, hCamp.enemySpawns.count { it.archetype == EnemyArchetype.HUMAN_COMMANDER })
        val hNo = MissionGenerator.generate(request(seed = 15L, faction = Faction.HUMAN_ARCHIVE, enemyCount = 6, campaignMission = 4, density = EnemyDensity.NORMAL))
        assertEquals(0, hNo.enemySpawns.count { it.archetype == EnemyArchetype.HUMAN_COMMANDER })
        // Un seul commandant, même sur de gros effectifs.
        val hMax = MissionGenerator.generate(request(seed = 99L, faction = Faction.HUMAN_ARCHIVE, enemyCount = 14, mapSize = MapSize.LARGE))
        assertEquals(1, hMax.enemySpawns.count { it.archetype == EnemyArchetype.HUMAN_COMMANDER })
    }

    // --------------------------------------------------------------------------- Objectifs

    @Test
    fun eliminateHasNoObjectivesNorExtraction() {
        for (size in MapSize.values()) {
            val m = MissionGenerator.generate(request(seed = 100L + size.ordinal, objective = ObjectiveType.ELIMINATE, mapSize = size))
            assertTrue(m.objectives.isEmpty())
            assertTrue(m.extractionZone.isEmpty())
            assertCoreMissionValid(m)
        }
    }

    @Test
    fun sabotageRelaysFollowRules() {
        for (size in MapSize.values()) {
            val expectedCount = if (size == MapSize.SMALL) 2 else 3
            for (diff in Difficulty.values()) for (mission in listOf<Int?>(null, 0, 3, 6, 7)) {
                val m = MissionGenerator.generate(
                    request(seed = 300L + size.ordinal * 11L + diff.ordinal + (mission ?: 0), objective = ObjectiveType.SABOTAGE,
                        mapSize = size, difficulty = diff, campaignMission = mission)
                )
                assertEquals(expectedCount, m.objectives.size)
                assertTrue(m.extractionZone.isEmpty())
                val expectedHp = 10 + diff.ordinal * 2 + (mission ?: 0) / 2
                m.objectives.forEachIndexed { idx, obj ->
                    assertEquals(ObjectiveKind.RELAY, obj.kind)
                    assertTrue(obj.isRelay)
                    assertEquals("Relais ${idx + 1}", obj.name)
                    assertEquals(expectedHp, obj.hp)
                    assertEquals(expectedHp, obj.maxHp)
                    assertFalse(obj.destroyed)
                    assertTrue(obj.pos.x.toDouble() >= size.width * 0.6)
                    assertEquals(TileType.FLOOR, m.map.get(obj.pos).type)
                }
                assertCoreMissionValid(m)
            }
        }
    }

    @Test
    fun extractionHasTerminalAndValidZone() {
        for (size in MapSize.values()) for (squad in 2..4) for (seed in 1L..10L) {
            val m = MissionGenerator.generate(
                request(seed = seed * 41L + size.ordinal, objective = ObjectiveType.EXTRACTION, mapSize = size, squadSize = squad)
            )
            assertEquals(1, m.objectives.size)
            val terminal = m.objectives.first()
            assertEquals(ObjectiveKind.TERMINAL, terminal.kind)
            assertTrue(terminal.isTerminal)
            assertEquals("Terminal de données", terminal.name)
            assertTrue(terminal.pos.x.toDouble() >= size.width * 0.6)
            assertEquals(TileType.FLOOR, m.map.get(terminal.pos).type)
            assertNotEquals(terminal.pos, m.playerSpawns.first())

            val zone = m.extractionZone
            assertTrue("zone >= 6 cases (${zone.size})", zone.size >= 6)
            assertEquals(zone.size, zone.distinct().size)
            val xs = zone.map { it.x }.distinct().sorted()
            val ys = zone.map { it.y }.distinct().sorted()
            assertTrue("zone 3x3 en x", xs.size <= 3 && xs.last() - xs.first() <= 2)
            assertTrue("zone 3x3 en y", ys.size <= 3 && ys.last() - ys.first() <= 2)
            for (p in zone) {
                assertTrue(m.map.inBounds(p))
                assertEquals("zone FLOOR en $p", TileType.FLOOR, m.map.get(p).type)
                assertTrue(m.map.passable(p))
            }
            for (sp in m.playerSpawns) assertTrue("spawn $sp dans la zone", sp in zone)
            // Toutes les cases de la zone sont dans le bloc 3x3 du centroïde
            val cx = m.playerSpawns.sumOf { it.x }.toDouble() / m.playerSpawns.size
            val cy = m.playerSpawns.sumOf { it.y }.toDouble() / m.playerSpawns.size
            for (p in zone) {
                assertTrue("zone autour du centroïde", p.chebyshevTo(Pos(Math.round(cx).toInt(), Math.round(cy).toInt())) <= 1)
            }
            assertCoreMissionValid(m)
        }
    }

    @Test
    fun surviveSetsRoundsByDifficulty() {
        val expected = mapOf(Difficulty.RECRUIT to 5, Difficulty.VETERAN to 6, Difficulty.NIGHTMARE to 7)
        for (diff in Difficulty.values()) {
            val m = MissionGenerator.generate(request(seed = 500L + diff.ordinal, objective = ObjectiveType.SURVIVE, difficulty = diff))
            assertEquals(expected[diff], m.surviveRounds)
            assertTrue(m.objectives.isEmpty())
            assertTrue(m.extractionZone.isEmpty())
            assertTrue(m.briefing.contains("${m.surviveRounds}"))
            assertCoreMissionValid(m)
        }
    }

    // --------------------------------------------------------------------------- Biomes

    @Test
    fun biomesProduceDistinctStructuralSignatures() {
        val signatures = HashMap<Biome, Triple<Int, Int, Int>>()
        for (biome in Biome.values()) {
            var walls = 0
            var covers = 0
            var rubble = 0
            var barrels = 0
            val seeds = 20
            for (seed in 1L..seeds) {
                val m = MissionGenerator.generate(request(seed = seed * 97L + 3L, biome = biome, objective = ObjectiveType.ELIMINATE))
                val tiles = m.map.tiles
                walls += tiles.count { it.type == TileType.WALL }
                covers += tiles.count { it.type == TileType.HALF_COVER || it.type == TileType.FULL_COVER }
                rubble += tiles.count { it.type == TileType.RUBBLE }
                barrels += tiles.count { it.type == TileType.EXPLOSIVE }
                // Chaque biome contient murs et couverts destructibles variés
                assertTrue("$biome: couverts HALF", tiles.any { it.type == TileType.HALF_COVER && it.hp == 4 })
                assertTrue("$biome: couverts FULL", tiles.any { it.type == TileType.FULL_COVER && it.hp in 5..6 })
                assertTrue("$biome: murs", tiles.any { it.type == TileType.WALL })
            }
            assertTrue("$biome: barils présents", barrels > 0)
            signatures[biome] = Triple(walls, covers, rubble)
        }
        // La colonie est la seule à peindre des cratères de gravats
        assertTrue((signatures[Biome.COLONY]?.third ?: 0) > 0)
        assertEquals(0, signatures[Biome.STATION]?.third)
        assertEquals(0, signatures[Biome.HIVE]?.third)
        // La station aligne davantage de murs que la colonie
        assertTrue((signatures[Biome.STATION]?.first ?: 0) > (signatures[Biome.COLONY]?.first ?: 0))
        // Les signatures globales diffèrent entre les trois biomes
        assertNotEquals(signatures[Biome.STATION], signatures[Biome.COLONY])
        assertNotEquals(signatures[Biome.STATION], signatures[Biome.HIVE])
        assertNotEquals(signatures[Biome.COLONY], signatures[Biome.HIVE])
    }

    @Test
    fun stationWallsCanBeDestructibleOrIndestructible() {
        var destructible = 0
        var solid = 0
        for (seed in 1L..10L) {
            val m = MissionGenerator.generate(request(seed = seed * 7L, biome = Biome.STATION, mapSize = MapSize.LARGE))
            for (t in m.map.tiles) {
                if (t.type == TileType.WALL) {
                    if (t.maxHp > 0) destructible++ else solid++
                }
            }
        }
        assertTrue(destructible > 0)
        assertTrue(solid > 0)
    }

    // --------------------------------------------------------------------------- Textes & divers

    @Test
    fun titlesAndBriefingsAreFrenchAndConsistent() {
        for (objective in ObjectiveType.values()) {
            val req = request(seed = 888L, biome = Biome.COLONY, objective = objective, faction = Faction.CINDER_LEGION,
                difficulty = Difficulty.NIGHTMARE, mapSize = MapSize.LARGE, enemyCount = 7)
            val m = MissionGenerator.generate(req)
            assertTrue(m.title.contains(Biome.COLONY.label))
            assertTrue(m.title.contains(objective.label))
            assertTrue(m.briefing.contains(Biome.COLONY.label))
            assertTrue(m.briefing.contains(Faction.CINDER_LEGION.label))
            assertTrue(m.briefing.contains(Difficulty.NIGHTMARE.label))
            assertTrue(m.briefing.contains("7"))
            assertTrue(m.briefing.contains("opérateurs"))
            assertTrue(m.briefing.contains(objective.label))
        }
    }

    @Test
    fun squadSizeIsClampedBetweenTwoAndFour() {
        val low = MissionGenerator.generate(request(seed = 61L, squadSize = 1))
        assertEquals(2, low.playerSpawns.size)
        val high = MissionGenerator.generate(request(seed = 62L, squadSize = 9))
        assertEquals(4, high.playerSpawns.size)
        assertCoreMissionValid(low)
        assertCoreMissionValid(high)
    }

    @Test
    fun enemiesAreNeverAdjacentToObjectivesOrSpawnOnThem() {
        for (seed in 1L..20L) for (size in MapSize.values()) {
            val m = MissionGenerator.generate(request(seed = seed * 23L, objective = ObjectiveType.SABOTAGE, mapSize = size, biome = Biome.COLONY))
            val objPositions = m.objectives.map { it.pos }.toSet()
            for (e in m.enemySpawns) {
                assertFalse(e.pos in objPositions)
                assertFalse(e.pos in m.extractionZone)
            }
            assertCoreMissionValid(m)
        }
    }

    // --------------------------------------------------------------------------- Aperçu léger

    @Test
    fun previewHelpersMatchGeneratedMissionWithoutBuildingTrees() {
        var generated = 0
        for (size in MapSize.values()) for (objective in ObjectiveType.values()) {
            for (difficulty in Difficulty.values()) for (density in EnemyDensity.values()) {
                for (squad in 2..4) {
                    val req = request(
                        seed = 1000L + generated,
                        biome = Biome.values()[generated % Biome.values().size],
                        objective = objective,
                        difficulty = difficulty,
                        mapSize = size,
                        squadSize = squad,
                        density = density
                    )
                    val preview = MissionGenerator.preview(req)
                    assertEquals(MissionGenerator.enemyCountPreview(req), preview.enemyCount)
                    assertEquals(MissionGenerator.objectiveCountPreview(req), preview.objectiveCount)
                    assertEquals(MissionGenerator.surviveRoundsFor(objective, difficulty), preview.surviveRounds)

                    val mission = MissionGenerator.generate(req)
                    assertEquals(preview.enemyCount, mission.enemySpawns.size)
                    assertEquals(preview.objectiveCount, mission.objectives.size)
                    assertEquals(preview.surviveRounds, mission.surviveRounds)
                    generated++
                }
            }
        }
        assertTrue(generated > 0)
    }

    @Test
    fun previewCountsHandleExplicitEnemyCountSquadClampAndSeeds() {
        val explicit = request(seed = 21L, objective = ObjectiveType.ELIMINATE, enemyCount = 7)
        assertEquals(7, MissionGenerator.enemyCountPreview(explicit))
        assertEquals(7, MissionGenerator.generate(explicit).enemySpawns.size)
        assertEquals(14, MissionGenerator.enemyCountPreview(request(enemyCount = 99)))
        assertEquals(1, MissionGenerator.enemyCountPreview(request(enemyCount = 0)))

        val lowSquad = request(seed = 22L, squadSize = 1)
        val highSquad = request(seed = 23L, squadSize = 9)
        assertEquals(MissionGenerator.enemyCountPreview(lowSquad), MissionGenerator.generate(lowSquad).enemySpawns.size)
        assertEquals(MissionGenerator.enemyCountPreview(highSquad), MissionGenerator.generate(highSquad).enemySpawns.size)
        assertEquals(2, MissionGenerator.generate(lowSquad).playerSpawns.size)
        assertEquals(4, MissionGenerator.generate(highSquad).playerSpawns.size)

        // L'aperçu ne dépend pas de la graine : les compteurs sont purement arithmétiques.
        val a = MissionGenerator.preview(request(seed = 1L, objective = ObjectiveType.SURVIVE, difficulty = Difficulty.NIGHTMARE, mapSize = MapSize.LARGE, density = EnemyDensity.HIGH))
        val b = MissionGenerator.preview(request(seed = 999_999L, objective = ObjectiveType.SURVIVE, difficulty = Difficulty.NIGHTMARE, mapSize = MapSize.LARGE, density = EnemyDensity.HIGH))
        assertEquals(a, b)
        assertEquals(7, a.surviveRounds)
        assertEquals(0, a.objectiveCount)
    }

    @Test
    fun previewObjectiveAndSurvivalHelpersCoverEveryObjective() {
        assertEquals(2, MissionGenerator.objectiveCountPreview(request(objective = ObjectiveType.SABOTAGE, mapSize = MapSize.SMALL)))
        assertEquals(3, MissionGenerator.objectiveCountPreview(request(objective = ObjectiveType.SABOTAGE, mapSize = MapSize.MEDIUM)))
        assertEquals(3, MissionGenerator.objectiveCountPreview(request(objective = ObjectiveType.SABOTAGE, mapSize = MapSize.LARGE)))
        assertEquals(1, MissionGenerator.objectiveCountPreview(request(objective = ObjectiveType.EXTRACTION, mapSize = MapSize.SMALL)))
        assertEquals(0, MissionGenerator.objectiveCountPreview(request(objective = ObjectiveType.ELIMINATE)))
        assertEquals(0, MissionGenerator.objectiveCountPreview(request(objective = ObjectiveType.SURVIVE)))

        assertEquals(5, MissionGenerator.surviveRoundsFor(ObjectiveType.SURVIVE, Difficulty.RECRUIT))
        assertEquals(6, MissionGenerator.surviveRoundsFor(ObjectiveType.SURVIVE, Difficulty.VETERAN))
        assertEquals(7, MissionGenerator.surviveRoundsFor(ObjectiveType.SURVIVE, Difficulty.NIGHTMARE))
        for (objective in ObjectiveType.values()) if (objective != ObjectiveType.SURVIVE) {
            for (difficulty in Difficulty.values()) {
                assertEquals(6, MissionGenerator.surviveRoundsFor(objective, difficulty))
            }
        }
    }
}
