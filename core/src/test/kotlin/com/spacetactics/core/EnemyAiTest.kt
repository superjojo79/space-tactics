package com.spacetactics.core

import com.spacetactics.core.ai.EnemyAi
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.generation.MissionGenerator
import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.EnemyArchetype
import com.spacetactics.core.model.EnemySpawn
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
import com.spacetactics.core.model.UnitCatalog
import com.spacetactics.core.model.UnitClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnemyAiTest {

    // ---------------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------------

    private fun openTiles(width: Int, height: Int): MutableList<Tile> =
        MutableList(width * height) { index ->
            val x = index % width
            val y = index / width
            if (x == 0 || y == 0 || x == width - 1 || y == height - 1) Tile(TileType.VOID)
            else Tile(TileType.FLOOR)
        }

    private fun MutableList<Tile>.put(width: Int, x: Int, y: Int, tile: Tile) {
        this[y * width + x] = tile
    }

    private fun mapSizeFor(width: Int, height: Int): MapSize = when {
        width >= 24 || height >= 14 -> MapSize.LARGE
        width >= 20 || height >= 12 -> MapSize.MEDIUM
        else -> MapSize.SMALL
    }

    private fun mission(
        width: Int,
        height: Int,
        tiles: MutableList<Tile>,
        playerSpawns: List<Pos>,
        enemies: List<EnemySpawn>,
        objective: ObjectiveType = ObjectiveType.ELIMINATE,
        objectives: List<Objective> = emptyList(),
        extractionZone: List<Pos> = emptyList(),
        difficulty: Difficulty = Difficulty.VETERAN,
        seed: Long = 42L
    ): GeneratedMission {
        val request = MissionRequest(
            seed = seed,
            biome = Biome.STATION,
            objective = objective,
            difficulty = difficulty,
            mapSize = mapSizeFor(width, height),
            squadSize = playerSpawns.size,
            enemyCount = enemies.size
        )
        return GeneratedMission(
            request = request,
            map = GameMap(width = width, height = height, tiles = tiles, biome = Biome.STATION, seed = seed),
            playerSpawns = playerSpawns,
            enemySpawns = enemies,
            objectives = objectives,
            extractionZone = extractionZone,
            surviveRounds = 6,
            title = "Test",
            briefing = ""
        )
    }

    private fun squad(vararg classes: UnitClass): List<Unit> =
        classes.mapIndexed { index, cls ->
            UnitCatalog.playerUnit(cls = cls, id = index + 1, name = "Op${index + 1}")
        }

    private fun shotLogLine(engine: BattleEngine, actorName: String, targetName: String): Boolean =
        engine.state.log.any { line ->
            line.contains(actorName) && line.contains(targetName) &&
                (line.contains("touche") || line.contains("manque"))
        }

    // ---------------------------------------------------------------------------------------------
    // Tir sur cible exposée
    // ---------------------------------------------------------------------------------------------

    @Test
    fun enemyShootsAnExposedPlayer() {
        val w = 10
        val h = 8
        val tiles = openTiles(w, h)
        val playerPos = Pos(3, 4)
        val enemyPos = Pos(6, 4)
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(playerPos),
            enemies = listOf(EnemySpawn(EnemyArchetype.VOID_TROOPER, enemyPos))
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT), seed = 7L)
        engine.endPlayerTurn()
        assertEquals(Phase.ENEMY, engine.state.phase)
        val enemy = engine.livingUnits(Team.ENEMY).single()
        val player = engine.livingUnits(Team.PLAYER).single()

        EnemyAi.takeAction(engine, enemy)

        assertTrue("l'ennemi a bien tiré", enemy.shootUsed)
        assertEquals(0, enemy.ap)
        assertTrue("le tir vise le joueur", shotLogLine(engine, enemy.name, player.name))
    }

    // ---------------------------------------------------------------------------------------------
    // Focus sur cible faible
    // ---------------------------------------------------------------------------------------------

    @Test
    fun enemyFocusesTheWeakestTarget() {
        val w = 10
        val h = 8
        for (seed in 42L..46L) {
            val tiles = openTiles(w, h)
            val robustPos = Pos(4, 3)
            val weakPos = Pos(4, 5)
            val enemyPos = Pos(7, 4)
            val m = mission(
                w, h, tiles,
                playerSpawns = listOf(robustPos, weakPos),
                enemies = listOf(EnemySpawn(EnemyArchetype.VOID_TROOPER, enemyPos)),
                seed = seed
            )
            val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT, UnitClass.ASSAULT), seed = seed)
            engine.endPlayerTurn()
            val enemy = engine.livingUnits(Team.ENEMY).single()
            val players = engine.livingUnits(Team.PLAYER)
            val robust = players.first { it.pos == robustPos }
            val weak = players.first { it.pos == weakPos }
            weak.hp = 2 // affaibli : 2 PV seulement

            EnemyAi.takeAction(engine, enemy)

            assertTrue("l'ennemi a tiré (seed=$seed)", enemy.shootUsed)
            assertTrue(
                "l'IA cible la cible faible (seed=$seed, log=${engine.state.log})",
                shotLogLine(engine, enemy.name, weak.name)
            )
            assertFalse(
                "l'IA n'a pas tiré sur la cible robuste (seed=$seed)",
                shotLogLine(engine, enemy.name, robust.name)
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Mise à couvert
    // ---------------------------------------------------------------------------------------------

    @Test
    fun enemyMovesToCoverWhenNoShotIsPossible() {
        val w = 16
        val h = 10
        val tiles = openTiles(w, h)
        // Mur infranchissable sur toute la hauteur intérieure : aucune ligne de vue possible.
        for (y in 1..h - 2) tiles.put(w, 6, y, Tile(TileType.WALL, 0, 0))
        // Couvert bas à proximité de l'ennemi, orienté face au joueur.
        tiles.put(w, 8, 5, Tile(TileType.HALF_COVER, 4, 4))
        val playerPos = Pos(3, 5)
        val enemyPos = Pos(10, 5)
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(playerPos),
            enemies = listOf(EnemySpawn(EnemyArchetype.LEGION_SNIPER, enemyPos))
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT), seed = 11L)
        engine.endPlayerTurn()
        val enemy = engine.livingUnits(Team.ENEMY).single()
        val player = engine.livingUnits(Team.PLAYER).single()

        EnemyAi.takeAction(engine, enemy)

        assertFalse("l'ennemi a quitté sa position exposée", enemy.pos == enemyPos)
        assertTrue(
            "l'ennemi se place sous couvert (couvert=${engine.coverFor(enemy.pos, player.pos)})",
            engine.coverFor(enemy.pos, player.pos) >= 20
        )
        assertFalse("aucun tir possible sans ligne de vue", enemy.shootUsed)
        assertEquals(0, enemy.ap)
        assertFalse(engine.hasLineOfSight(enemy.pos, player.pos))
    }

    // ---------------------------------------------------------------------------------------------
    // Mêlée : approche + attaque
    // ---------------------------------------------------------------------------------------------

    @Test
    fun meleeEnemyClosesInAndAttacks() {
        val w = 10
        val h = 8
        val tiles = openTiles(w, h)
        val playerPos = Pos(4, 3)
        val enemyPos = Pos(6, 3)
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(playerPos),
            enemies = listOf(EnemySpawn(EnemyArchetype.LARVA, enemyPos))
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT), seed = 21L)
        engine.endPlayerTurn()
        val enemy = engine.livingUnits(Team.ENEMY).single()
        val player = engine.livingUnits(Team.PLAYER).single()

        EnemyAi.takeAction(engine, enemy)

        assertEquals("la mêlée vient au contact", 1, enemy.pos.chebyshevTo(player.pos))
        assertTrue("la mêlée frappe au corps à corps", enemy.shootUsed)
        assertTrue("le coup porte sur le joueur", shotLogLine(engine, enemy.name, player.name))
        assertEquals(0, enemy.ap)
    }

    // ---------------------------------------------------------------------------------------------
    // Cibles cachées
    // ---------------------------------------------------------------------------------------------

    @Test
    fun hiddenPlayerIsNotTargetedFromAfar() {
        val w = 12
        val h = 8
        val tiles = openTiles(w, h)
        val playerPos = Pos(8, 4)
        val enemyPos = Pos(2, 4)
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(playerPos),
            enemies = listOf(EnemySpawn(EnemyArchetype.VOID_TROOPER, enemyPos))
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT), seed = 31L)
        engine.endPlayerTurn()
        val enemy = engine.livingUnits(Team.ENEMY).single()
        val player = engine.livingUnits(Team.PLAYER).single()
        player.hidden = true // caché à 6 cases

        EnemyAi.takeAction(engine, enemy)

        assertEquals("le joueur caché n'est pas touché", player.maxHp, player.hp)
        assertFalse("aucun tir sur un joueur caché hors détection", enemy.shootUsed)
        assertFalse(shotLogLine(engine, enemy.name, player.name))
        assertEquals(0, enemy.ap)
    }

    @Test
    fun hiddenPlayerCanBeTargetedWithinTwoTiles() {
        val w = 12
        val h = 8
        val tiles = openTiles(w, h)
        val playerPos = Pos(4, 4)
        val enemyPos = Pos(6, 4) // distance 2
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(playerPos),
            enemies = listOf(EnemySpawn(EnemyArchetype.VOID_TROOPER, enemyPos))
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT), seed = 32L)
        engine.endPlayerTurn()
        val enemy = engine.livingUnits(Team.ENEMY).single()
        val player = engine.livingUnits(Team.PLAYER).single()
        player.hidden = true

        EnemyAi.takeAction(engine, enemy)

        assertTrue("un joueur caché à 2 cases peut être pris pour cible", enemy.shootUsed)
        assertTrue(shotLogLine(engine, enemy.name, player.name))
    }

    // ---------------------------------------------------------------------------------------------
    // Colosse : grenade de zone
    // ---------------------------------------------------------------------------------------------

    @Test
    fun colossusUsesFragGrenadeOnACluster() {
        val w = 12
        val h = 8
        val tiles = openTiles(w, h)
        val p1 = Pos(3, 4)
        val p2 = Pos(4, 4)
        val enemyPos = Pos(7, 4)
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(p1, p2),
            enemies = listOf(EnemySpawn(EnemyArchetype.COLOSSUS, enemyPos))
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT, UnitClass.ASSAULT), seed = 51L)
        engine.endPlayerTurn()
        val colossus = engine.livingUnits(Team.ENEMY).single()
        assertEquals(1, colossus.abilityCharges)
        val players = engine.livingUnits(Team.PLAYER)

        EnemyAi.takeAction(engine, colossus)

        assertEquals("la grenade a été consommée", 0, colossus.abilityCharges)
        assertEquals(0, colossus.ap)
        assertTrue("la grenade a été lancée", engine.state.log.any { it.contains("grenade") })
        for (p in players) {
            assertTrue("le joueur groupé est touché par la grenade", p.hp < p.maxHp)
        }
    }

    @Test
    fun cinderCommanderUsesFragGrenadeOnACluster() {
        val w = 12
        val h = 8
        val tiles = openTiles(w, h)
        val p1 = Pos(3, 4)
        val p2 = Pos(4, 4)
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(p1, p2),
            enemies = listOf(EnemySpawn(EnemyArchetype.CINDER_COMMANDER, Pos(7, 4)))
        )
        val engine = EnemyAi.createEngine(
            m,
            squad(UnitClass.ASSAULT, UnitClass.ASSAULT),
            seed = 51L,
            doctrine = SquadBonuses(grenadeRadiusBonus = 3, grenadeDamageBonus = 5)
        )
        engine.endPlayerTurn()
        val commander = engine.livingUnits(Team.ENEMY).single()
        assertEquals(1, commander.abilityCharges)
        assertEquals("Seigneur des Cendres", commander.name)

        EnemyAi.takeAction(engine, commander)

        assertEquals("la grenade cendrée a été consommée", 0, commander.abilityCharges)
        assertTrue(engine.state.log.any { it.contains("grenade") })
        for (p in engine.livingUnits(Team.PLAYER)) {
            assertEquals("la doctrine du joueur ne renforce pas la grenade ennemie", p.maxHp - 4, p.hp)
        }
    }

    @Test
    fun bossGrenadeIsRefusedWhenAnAllyWouldBeInTheBlast() {
        val w = 12
        val h = 8
        val tiles = openTiles(w, h)
        val allyPos = Pos(4, 4)
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(Pos(3, 4), Pos(5, 4)),
            enemies = listOf(
                EnemySpawn(EnemyArchetype.CINDER_COMMANDER, Pos(7, 4)),
                EnemySpawn(EnemyArchetype.LEGION_MERC, allyPos)
            )
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT, UnitClass.ASSAULT), seed = 51L)
        engine.endPlayerTurn()
        val commander = engine.livingUnits(Team.ENEMY).single { it.archetype == EnemyArchetype.CINDER_COMMANDER }
        val ally = engine.livingUnits(Team.ENEMY).single { it.archetype == EnemyArchetype.LEGION_MERC }

        EnemyAi.takeAction(engine, commander)

        assertEquals("aucune grenade ne doit inclure un allié dans son rayon", 1, commander.abilityCharges)
        assertFalse(engine.state.log.any { it.contains("grenade") })
        assertEquals("l'allié n'est pas blessé", ally.maxHp, ally.hp)
        assertEquals(allyPos, ally.pos)
    }

    @Test
    fun colossusGrenadeIgnoresPlayerDoctrineAndKeepsRadiusOne() {
        val w = 12
        val h = 8
        val tiles = openTiles(w, h)
        val p1 = Pos(3, 4)
        val p2 = Pos(4, 4)
        val far = Pos(9, 4)
        val enemyPos = Pos(7, 4)
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(p1, p2, far),
            enemies = listOf(EnemySpawn(EnemyArchetype.COLOSSUS, enemyPos))
        )
        val engine = EnemyAi.createEngine(
            m,
            squad(UnitClass.ASSAULT, UnitClass.ASSAULT, UnitClass.MARKSMAN),
            seed = 51L,
            doctrine = SquadBonuses(grenadeRadiusBonus = 3, grenadeDamageBonus = 5)
        )
        engine.endPlayerTurn()
        val colossus = engine.livingUnits(Team.ENEMY).single()
        val nearPlayers = engine.livingUnits(Team.PLAYER).filter { it.pos == p1 || it.pos == p2 }
        val farPlayer = engine.livingUnits(Team.PLAYER).single { it.pos == far }

        EnemyAi.takeAction(engine, colossus)

        assertEquals("la grenade a été consommée", 0, colossus.abilityCharges)
        assertTrue("la grenade a été lancée", engine.state.log.any { it.contains("grenade") })
        for (p in nearPlayers) {
            assertEquals("le groupe proche subit exactement 4 dégâts", p.maxHp - 4, p.hp)
        }
        assertEquals(
            "la cible hors rayon 1 ne doit pas être touchée par la doctrine",
            farPlayer.maxHp,
            farPlayer.hp
        )
    }

    @Test
    fun colossusGrenadeEstimateDoesNotFavorDoctrineBoostedLethalCenter() {
        val w = 14
        val h = 8
        val tiles = openTiles(w, h)
        // Le centre secondaire ne touche qu'une cible affaiblie et un décor.
        tiles.put(w, 8, 5, Tile.destructible(TileType.HALF_COVER, 4))
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(Pos(4, 4), Pos(4, 5), Pos(8, 4)),
            enemies = listOf(EnemySpawn(EnemyArchetype.COLOSSUS, Pos(6, 4)))
        )
        val engine = EnemyAi.createEngine(
            m,
            squad(UnitClass.ASSAULT, UnitClass.ASSAULT, UnitClass.MARKSMAN),
            seed = 52L,
            doctrine = SquadBonuses(grenadeDamageBonus = 5)
        )
        engine.endPlayerTurn()
        val colossus = engine.livingUnits(Team.ENEMY).single()
        val clustered = engine.livingUnits(Team.PLAYER).filter { it.pos == Pos(4, 4) || it.pos == Pos(4, 5) }
        val weakened = engine.livingUnits(Team.PLAYER).single { it.pos == Pos(8, 4) }
        weakened.hp = 6

        EnemyAi.takeAction(engine, colossus)

        assertEquals("la grenade a été consommée", 0, colossus.abilityCharges)
        assertTrue("la grenade a été lancée", engine.state.log.any { it.contains("grenade") })
        for (p in clustered) {
            assertTrue("le centre groupé reste prioritaire", p.hp < p.maxHp)
        }
        assertEquals(
            "le centre secondaire ne doit pas être choisi grâce aux dégâts de doctrine",
            6,
            weakened.hp
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Objectifs : sabotage & extraction
    // ---------------------------------------------------------------------------------------------

    @Test
    fun sabotageEnemyDefendsWithoutInteractingWithAdjacentRelay() {
        val w = 14
        val h = 8
        val tiles = openTiles(w, h)
        val relayPos = Pos(9, 4)
        val enemyPos = Pos(8, 4)
        val relay = Objective(id = 0, kind = ObjectiveKind.RELAY, x = relayPos.x, y = relayPos.y, name = "Relais 1", hp = 12, maxHp = 12)
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(Pos(2, 6)),
            enemies = listOf(EnemySpawn(EnemyArchetype.VOID_TROOPER, enemyPos)),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(relay)
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT), seed = 61L)
        engine.endPlayerTurn()
        val enemy = engine.livingUnits(Team.ENEMY).single()
        val player = engine.livingUnits(Team.PLAYER).single()
        player.hidden = true // aucune cible visible à portée

        EnemyAi.takeAction(engine, enemy)

        val stateRelay = engine.state.objectives.first()
        assertEquals("le relais adjacent reste intact", 12, stateRelay.hp)
        assertFalse("aucun sabotage n'est journalisé", engine.state.log.any { it.contains("sabote") })
        assertEquals(0, enemy.ap)
        assertFalse("aucun tir sur un joueur caché", enemy.shootUsed)
    }

    @Test
    fun sabotageEnemyPrefersShootingAGoodTargetOverRelay() {
        val w = 14
        val h = 8
        val tiles = openTiles(w, h)
        val relayPos = Pos(9, 4)
        val enemyPos = Pos(8, 4)
        val playerPos = Pos(5, 4)
        val relay = Objective(id = 0, kind = ObjectiveKind.RELAY, x = relayPos.x, y = relayPos.y, name = "Relais 1", hp = 12, maxHp = 12)
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(playerPos),
            enemies = listOf(EnemySpawn(EnemyArchetype.VOID_TROOPER, enemyPos)),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(relay)
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT), seed = 62L)
        engine.endPlayerTurn()
        val enemy = engine.livingUnits(Team.ENEMY).single()
        val player = engine.livingUnits(Team.PLAYER).single()

        EnemyAi.takeAction(engine, enemy)

        assertTrue("l'IA priorise un bon tir sur joueur", enemy.shootUsed)
        assertTrue(shotLogLine(engine, enemy.name, player.name))
        assertEquals("le relais reste intact", 12, engine.state.objectives.first().hp)
        assertEquals(0, enemy.ap)
    }

    @Test
    fun sabotageColossusDoesNotGrenadeCenterWithinRelayRadius() {
        val w = 14
        val h = 8
        val tiles = openTiles(w, h)
        val relayPos = Pos(5, 4)
        val relay = Objective(
            id = 0, kind = ObjectiveKind.RELAY, x = relayPos.x, y = relayPos.y,
            name = "Relais 1", hp = 12, maxHp = 12
        )
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(Pos(4, 4), Pos(5, 5)),
            enemies = listOf(EnemySpawn(EnemyArchetype.COLOSSUS, Pos(8, 4))),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(relay)
        )
        val engine = EnemyAi.createEngine(
            m,
            squad(UnitClass.ASSAULT, UnitClass.ASSAULT),
            seed = 64L
        )
        engine.endPlayerTurn()
        val colossus = engine.livingUnits(Team.ENEMY).single()

        EnemyAi.takeAction(engine, colossus)

        assertEquals(
            "aucune grenade près du relais, log=${engine.state.log}",
            1,
            colossus.abilityCharges
        )
        assertFalse(engine.state.log.any { it.contains("grenade") })
        assertEquals("le relais reste intact", 12, engine.state.objectives.single().hp)
    }

    @Test
    fun sabotageColossusGrenadeAvoidsBarrelBlastNearRelay() {
        val w = 14
        val h = 8
        val tiles = openTiles(w, h)
        val barrelPos = Pos(3, 4)
        tiles.put(w, barrelPos.x, barrelPos.y, Tile(TileType.EXPLOSIVE, 2, 2))
        val relayPos = Pos(5, 4)
        val relay = Objective(
            id = 0, kind = ObjectiveKind.RELAY, x = relayPos.x, y = relayPos.y,
            name = "Relais 1", hp = 12, maxHp = 12
        )
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(Pos(3, 4), Pos(3, 5)),
            enemies = listOf(EnemySpawn(EnemyArchetype.COLOSSUS, Pos(8, 4))),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(relay)
        )
        val engine = EnemyAi.createEngine(
            m,
            squad(UnitClass.ASSAULT, UnitClass.ASSAULT),
            seed = 65L
        )
        engine.endPlayerTurn()
        val colossus = engine.livingUnits(Team.ENEMY).single()

        EnemyAi.takeAction(engine, colossus)

        assertEquals("aucune grenade dans le souffle du baril", 1, colossus.abilityCharges)
        assertFalse(engine.state.log.any { it.contains("grenade") })
        assertEquals("le relais reste intact", 12, engine.state.objectives.single().hp)
        assertEquals(TileType.EXPLOSIVE, engine.state.map.get(barrelPos).type)
        assertEquals(2, engine.state.map.get(barrelPos).hp)
    }

    @Test
    fun sabotageColossusDoesNotTriggerBarrelChainTowardRelay() {
        val w = 16
        val h = 8
        val tiles = openTiles(w, h)
        // Chaîne : grenade en (7,4) -> baril A (6,4) -> baril B (4,4) -> relais (3,4), hors du rayon direct.
        tiles.put(w, 6, 4, Tile(TileType.EXPLOSIVE, 4, 4))
        tiles.put(w, 4, 4, Tile(TileType.EXPLOSIVE, 3, 3))
        val relay = Objective(
            id = 0, kind = ObjectiveKind.RELAY, x = 3, y = 4,
            name = "Relais 1", hp = 12, maxHp = 12
        )
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(Pos(7, 4), Pos(7, 5)),
            enemies = listOf(EnemySpawn(EnemyArchetype.COLOSSUS, Pos(12, 4))),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(relay)
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT, UnitClass.ASSAULT), seed = 66L)
        engine.endPlayerTurn()
        val colossus = engine.livingUnits(Team.ENEMY).single()

        EnemyAi.takeAction(engine, colossus)

        val relayAfter = engine.state.objectives.single()
        assertEquals("le relais ne doit jamais être endommagé par la chaîne de barils", 12, relayAfter.hp)
        assertFalse("le relais reste actif", relayAfter.destroyed)
        assertEquals("aucun baril n'a explosé", TileType.EXPLOSIVE, engine.state.map.get(Pos(6, 4)).type)
        assertEquals(TileType.EXPLOSIVE, engine.state.map.get(Pos(4, 4)).type)
    }

    @Test
    fun extractionEnemyNeverHacksTheTerminal() {
        val w = 14
        val h = 8
        val tiles = openTiles(w, h)
        val terminalPos = Pos(9, 4)
        val enemyPos = Pos(8, 4)
        val terminal = Objective(id = 0, kind = ObjectiveKind.TERMINAL, x = terminalPos.x, y = terminalPos.y, name = "Terminal de données")
        val zone = (-1..1).flatMap { dy -> (-1..1).map { dx -> Pos(2 + dx, 5 + dy) } }
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(Pos(2, 5)),
            enemies = listOf(EnemySpawn(EnemyArchetype.VOID_TROOPER, enemyPos)),
            objective = ObjectiveType.EXTRACTION,
            objectives = listOf(terminal),
            extractionZone = zone
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT), seed = 63L)
        engine.endPlayerTurn()
        val enemy = engine.livingUnits(Team.ENEMY).single()
        val player = engine.livingUnits(Team.PLAYER).single()
        player.hidden = true

        EnemyAi.takeAction(engine, enemy)

        assertFalse("le terminal ne doit jamais être piraté par l'IA", engine.state.objectives.first().hacked)
        assertFalse(engine.state.log.any { it.contains("pirate le terminal") })
        assertEquals(0, enemy.ap)
        // L'IA campe à 2-4 cases du terminal
        val d = enemy.pos.chebyshevTo(terminalPos)
        assertTrue("l'IA reste autour du terminal (distance=$d)", d in 2..4)
    }

    // ---------------------------------------------------------------------------------------------
    // SPECTER blessé : camouflage
    // ---------------------------------------------------------------------------------------------

    @Test
    fun woundedSpecterHidesWhenPossible() {
        val w = 16
        val h = 10
        val tiles = openTiles(w, h)
        for (y in 1..h - 2) tiles.put(w, 8, y, Tile(TileType.WALL, 0, 0)) // bloque la ligne de vue
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(Pos(2, 6)),
            enemies = listOf(EnemySpawn(EnemyArchetype.SPECTER, Pos(13, 6), hidden = true))
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT), seed = 71L)
        engine.endPlayerTurn()
        val enemy = engine.livingUnits(Team.ENEMY).single()
        val player = engine.livingUnits(Team.PLAYER).single()
        player.hidden = true
        enemy.hp = 3 // blessé

        EnemyAi.takeAction(engine, enemy)

        assertTrue("le SPECTER blessé se cache", enemy.hidden)
        assertEquals(0, enemy.ap)
        assertFalse(enemy.shootUsed)
    }

    // ---------------------------------------------------------------------------------------------
    // Boucle & terminaison
    // ---------------------------------------------------------------------------------------------

    @Test
    fun takeActionAlwaysLeavesUnitWithoutApAndNeverThrows() {
        val w = 12
        val h = 8
        val tiles = openTiles(w, h)
        tiles.put(w, 6, 3, Tile(TileType.HALF_COVER, 4, 4))
        tiles.put(w, 6, 4, Tile(TileType.EXPLOSIVE, 2, 2))
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(Pos(3, 4), Pos(3, 5)),
            enemies = listOf(
                EnemySpawn(EnemyArchetype.LARVA, Pos(5, 2)),
                EnemySpawn(EnemyArchetype.VOID_TROOPER, Pos(8, 2)),
                EnemySpawn(EnemyArchetype.SENTINEL, Pos(8, 5)),
                EnemySpawn(EnemyArchetype.SPECTER, Pos(4, 6), hidden = true)
            )
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT, UnitClass.MARKSMAN), seed = 81L)
        engine.endPlayerTurn()
        val first = engine.nextEnemy()!!
        val result = EnemyAi.takeAction(engine, first)
        assertEquals("action terminée pour ${first.name}", 0, first.ap)
        assertTrue(result.message.isNotEmpty() || !result.success)
        // Le reste du tour se résout proprement via le moteur, sans boucle ni exception.
        val results = engine.resolveEnemyTurn()
        assertTrue(results.size <= 8)
        assertTrue("la phase ennemie se termine", engine.state.phase != Phase.ENEMY)
        for (enemy in engine.state.units.filter { it.team == Team.ENEMY && it.alive }) {
            assertEquals("AP épuisés pour ${enemy.name}", 0, enemy.ap)
            assertTrue("unité marquée comme ayant agi : ${enemy.name}", enemy.acted)
        }
    }

    @Test
    fun resolveEnemyTurnTerminatesOnGeneratedMissions() {
        val scenarios = listOf(
            Triple(ObjectiveType.ELIMINATE, MapSize.SMALL, 101L),
            Triple(ObjectiveType.SABOTAGE, MapSize.MEDIUM, 202L),
            Triple(ObjectiveType.EXTRACTION, MapSize.LARGE, 303L),
            Triple(ObjectiveType.SURVIVE, MapSize.SMALL, 404L),
            Triple(ObjectiveType.ELIMINATE, MapSize.LARGE, 505L)
        )
        for ((objective, size, seed) in scenarios) {
            val request = MissionRequest(
                seed = seed,
                biome = Biome.values()[(seed % Biome.values().size).toInt()],
                objective = objective,
                difficulty = Difficulty.VETERAN,
                mapSize = size,
                squadSize = 4,
                faction = if (seed % 2 == 0L) com.spacetactics.core.model.Faction.CINDER_LEGION else com.spacetactics.core.model.Faction.VOID_SWARM
            )
            val generated = MissionGenerator.generate(request)
            val squadUnits = listOf(
                UnitCatalog.playerUnit(UnitClass.ASSAULT, 1, "Op1"),
                UnitCatalog.playerUnit(UnitClass.MARKSMAN, 2, "Op2"),
                UnitCatalog.playerUnit(UnitClass.TECHNICIAN, 3, "Op3"),
                UnitCatalog.playerUnit(UnitClass.SCOUT, 4, "Op4")
            )
            val engine = EnemyAi.createEngine(generated, squadUnits)
            assertEquals(Phase.PLAYER, engine.state.phase)
            engine.endPlayerTurn()
            val enemyCount = engine.livingUnits(Team.ENEMY).size
            val start = System.nanoTime()
            val results = engine.resolveEnemyTurn()
            val elapsedMs = (System.nanoTime() - start) / 1_000_000L

            assertTrue("la phase ennemie se termine ($objective/$size)", engine.state.phase != Phase.ENEMY)
            assertTrue("résultats bornés (${results.size} vs $enemyCount)", results.size <= enemyCount + 2)
            for (enemy in engine.state.units.filter { it.team == Team.ENEMY && it.alive }) {
                assertEquals("AP épuisés pour ${enemy.name}", 0, enemy.ap)
                assertTrue("unité marquée comme ayant agi : ${enemy.name}", enemy.acted)
            }
            assertTrue("tour ennemi rapide ($elapsedMs ms)", elapsedMs < 10_000L)
        }
    }

    @Test
    fun enemyAvoidsExplosiveBarrels() {
        val w = 12
        val h = 8
        val tiles = openTiles(w, h)
        // Barils collés à la position de départ de l'ennemi
        tiles.put(w, 6, 4, Tile(TileType.EXPLOSIVE, 2, 2))
        tiles.put(w, 6, 3, Tile(TileType.EXPLOSIVE, 2, 2))
        val playerPos = Pos(3, 4)
        val enemyPos = Pos(7, 4)
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(playerPos),
            enemies = listOf(EnemySpawn(EnemyArchetype.LEGION_SNIPER, enemyPos))
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT), seed = 91L)
        engine.endPlayerTurn()
        val enemy = engine.livingUnits(Team.ENEMY).single()

        EnemyAi.takeAction(engine, enemy)

        assertNotEquals("l'IA s'écarte des barils explosifs", enemyPos, enemy.pos)
        var nearExplosive = false
        for (dy in -1..1) for (dx in -1..1) {
            val tile = engine.state.map.tileAt(Pos(enemy.pos.x + dx, enemy.pos.y + dy)) ?: continue
            if (tile.type == TileType.EXPLOSIVE) nearExplosive = true
        }
        assertFalse("l'IA ne finit pas collée à un baril explosif", nearExplosive)
        assertEquals(0, enemy.ap)
    }

    // ---------------------------------------------------------------------------------------------
    // Factions humaines : commandant, ombre et missions générées
    // ---------------------------------------------------------------------------------------------

    @Test
    fun humanCommanderUsesFragGrenadeOnACluster() {
        val w = 12
        val h = 8
        val tiles = openTiles(w, h)
        val p1 = Pos(3, 4)
        val p2 = Pos(4, 4)
        val enemyPos = Pos(7, 4)
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(p1, p2),
            enemies = listOf(EnemySpawn(EnemyArchetype.HUMAN_COMMANDER, enemyPos))
        )
        val engine = EnemyAi.createEngine(
            m,
            squad(UnitClass.ASSAULT, UnitClass.MARKSMAN),
            seed = 51L,
            doctrine = SquadBonuses(grenadeRadiusBonus = 3, grenadeDamageBonus = 5)
        )
        engine.endPlayerTurn()
        val commander = engine.livingUnits(Team.ENEMY).single()
        assertEquals(1, commander.abilityCharges)
        val players = engine.livingUnits(Team.PLAYER)

        EnemyAi.takeAction(engine, commander)

        assertEquals("la grenade a été consommée", 0, commander.abilityCharges)
        assertEquals(0, commander.ap)
        assertTrue("la grenade a été lancée", engine.state.log.any { it.contains("grenade") })
        for (p in players) {
            assertEquals(
                "le joueur groupé subit 4 dégâts sans bonus de doctrine",
                p.maxHp - 4,
                p.hp
            )
        }
    }

    @Test
    fun woundedHumanSpecOpsHidesWhenPossible() {
        val w = 16
        val h = 10
        val tiles = openTiles(w, h)
        for (y in 1..h - 2) tiles.put(w, 8, y, Tile(TileType.WALL, 0, 0))
        val m = mission(
            w, h, tiles,
            playerSpawns = listOf(Pos(2, 6)),
            enemies = listOf(EnemySpawn(EnemyArchetype.HUMAN_SPEC_OPS, Pos(13, 6), hidden = true))
        )
        val engine = EnemyAi.createEngine(m, squad(UnitClass.ASSAULT), seed = 71L)
        engine.endPlayerTurn()
        val enemy = engine.livingUnits(Team.ENEMY).single()
        val player = engine.livingUnits(Team.PLAYER).single()
        player.hidden = true
        enemy.hp = 2

        EnemyAi.takeAction(engine, enemy)

        assertTrue("l'ombre blessée se cache", enemy.hidden)
        assertEquals(0, enemy.ap)
        assertFalse(enemy.shootUsed)
    }

    @Test
    fun resolveEnemyTurnTerminatesOnHumanFactionMissions() {
        val humanTypes = setOf(
            EnemyArchetype.HUMAN_TROOPER,
            EnemyArchetype.HUMAN_HEAVY,
            EnemyArchetype.HUMAN_SNIPER,
            EnemyArchetype.HUMAN_SPEC_OPS,
            EnemyArchetype.HUMAN_COMMANDER
        )
        val objectives = listOf(ObjectiveType.ELIMINATE, ObjectiveType.SABOTAGE, ObjectiveType.EXTRACTION, ObjectiveType.SURVIVE)
        val sizes = listOf(MapSize.SMALL, MapSize.MEDIUM, MapSize.LARGE)
        for (i in 0 until 12) {
            val request = MissionRequest(
                seed = 900L + i * 31L,
                biome = Biome.values()[i % Biome.values().size],
                objective = objectives[i % objectives.size],
                difficulty = Difficulty.values()[i % Difficulty.values().size],
                mapSize = sizes[i % sizes.size],
                squadSize = 4,
                enemyCount = if (i % 3 == 0) 10 else null,
                faction = com.spacetactics.core.model.Faction.HUMAN_ARCHIVE
            )
            val generated = MissionGenerator.generate(request)
            assertTrue(generated.enemySpawns.all { it.archetype in humanTypes })
            val squadUnits = listOf(
                UnitCatalog.playerUnit(UnitClass.ASSAULT, 1, "Op1"),
                UnitCatalog.playerUnit(UnitClass.MARKSMAN, 2, "Op2"),
                UnitCatalog.playerUnit(UnitClass.TECHNICIAN, 3, "Op3"),
                UnitCatalog.playerUnit(UnitClass.SCOUT, 4, "Op4")
            )
            val engine = EnemyAi.createEngine(generated, squadUnits)
            engine.endPlayerTurn()
            val start = System.nanoTime()
            val results = engine.resolveEnemyTurn()
            val elapsedMs = (System.nanoTime() - start) / 1_000_000L
            assertTrue("la phase ennemie se termine", engine.state.phase != Phase.ENEMY)
            assertTrue(results.size <= engine.state.units.size + 2)
            for (enemy in engine.state.units.filter { it.team == Team.ENEMY && it.alive }) {
                assertEquals("AP épuisés pour ${enemy.name}", 0, enemy.ap)
                assertTrue("unité marquée comme ayant agi : ${enemy.name}", enemy.acted)
            }
            assertTrue("tour ennemi rapide ($elapsedMs ms)", elapsedMs < 10_000L)
        }
    }
}
