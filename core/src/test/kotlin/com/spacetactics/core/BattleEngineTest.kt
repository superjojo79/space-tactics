package com.spacetactics.core

import com.spacetactics.core.ai.EnemyAi
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.battle.BattleState
import com.spacetactics.core.battle.EnemyActionProvider
import com.spacetactics.core.battle.MovePlan
import com.spacetactics.core.model.AbilityType
import com.spacetactics.core.model.ActionResult
import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.EnemyArchetype
import com.spacetactics.core.model.EnemySpawn
import com.spacetactics.core.model.GameMap
import com.spacetactics.core.model.GeneratedMission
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
import com.spacetactics.core.model.Weapon
import kotlin.test.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue

class BattleEngineTest {

    // ---------------------------------------------------------------------------------------------
    // Fabriques de test
    // ---------------------------------------------------------------------------------------------

    private fun openMap(w: Int = 12, h: Int = 9): GameMap =
        GameMap(w, h, MutableList(w * h) { Tile(TileType.FLOOR) })

    private fun mapWith(w: Int = 12, h: Int = 9, placements: Map<Pos, Tile>): GameMap {
        val tiles = MutableList(w * h) { Tile(TileType.FLOOR) }
        for ((pos, tile) in placements) tiles[pos.y * w + pos.x] = tile
        return GameMap(w, h, tiles)
    }

    private fun wallMap(w: Int = 12, h: Int = 9, walls: List<Pos>, extra: Map<Pos, Tile> = emptyMap()): GameMap {
        val placements = HashMap<Pos, Tile>()
        placements.putAll(extra)
        for (p in walls) placements[p] = Tile(TileType.WALL)
        return mapWith(w, h, placements)
    }

    private fun wpn(
        dmg: Int = 4,
        range: Int = 10,
        aimBonus: Int = 0,
        crit: Int = 0,
        minDmg: Int = dmg,
        maxDmg: Int = dmg
    ) = Weapon("Arme test", minDmg, maxDmg, range, aimBonus, crit)

    private fun mkUnit(
        id: Int,
        team: Team,
        x: Int,
        y: Int,
        hp: Int = 10,
        maxHp: Int = hp,
        armor: Int = 0,
        aim: Int = 70,
        mobility: Int = 5,
        weapon: Weapon = wpn(),
        ability: AbilityType? = null,
        charges: Int = 0,
        cls: UnitClass? = null,
        archetype: EnemyArchetype? = null,
        hidden: Boolean = false,
        alive: Boolean = true,
        ap: Int = 2,
        acted: Boolean = false,
        hunkered: Boolean = false,
        overwatch: Boolean = false,
        steadyAim: Boolean = false,
        markedRounds: Int = 0,
        shootUsed: Boolean = false,
        shieldLeft: Int = 0,
        rosterId: Long? = null,
        name: String = (if (team == Team.PLAYER) "Joueur" else "Hostile") + id
    ): Unit = Unit(
        id = id,
        name = name,
        team = team,
        cls = cls,
        archetype = archetype,
        x = x,
        y = y,
        maxHp = maxHp,
        hp = hp,
        armor = armor,
        aim = aim,
        mobility = mobility,
        weapon = weapon,
        ability = ability,
        abilityCharges = charges,
        abilityMaxCharges = charges,
        ap = ap,
        maxAp = 2,
        alive = alive,
        hidden = hidden,
        hunkered = hunkered,
        overwatch = overwatch,
        steadyAim = steadyAim,
        markedRounds = markedRounds,
        shootUsed = shootUsed,
        acted = acted,
        rosterId = rosterId,
        shieldLeft = shieldLeft
    )

    private fun relay(id: Int = 50, x: Int, y: Int, hp: Int = 10, name: String = "Relais $id") =
        Objective(id = id, kind = ObjectiveKind.RELAY, x = x, y = y, name = name, hp = hp, maxHp = hp)

    private fun terminal(id: Int = 60, x: Int, y: Int, name: String = "Terminal $id") =
        Objective(id = id, kind = ObjectiveKind.TERMINAL, x = x, y = y, name = name)

    private fun testMission(
        map: GameMap = openMap(),
        objective: ObjectiveType = ObjectiveType.ELIMINATE,
        objectives: List<Objective> = emptyList(),
        extraction: List<Pos> = emptyList(),
        surviveRounds: Int = 6,
        seed: Long = 7L,
        playerSpawns: List<Pos> = emptyList(),
        enemySpawns: List<EnemySpawn> = emptyList(),
        difficulty: com.spacetactics.core.model.Difficulty = com.spacetactics.core.model.Difficulty.VETERAN,
        title: String = "Test"
    ): GeneratedMission = GeneratedMission(
        request = MissionRequest(
            seed = seed,
            biome = Biome.STATION,
            objective = objective,
            difficulty = difficulty
        ),
        map = map,
        playerSpawns = playerSpawns,
        enemySpawns = enemySpawns,
        objectives = objectives,
        extractionZone = extraction,
        surviveRounds = surviveRounds,
        title = title
    )

    private fun engine(
        units: List<Unit>,
        map: GameMap = openMap(),
        objective: ObjectiveType = ObjectiveType.ELIMINATE,
        objectives: List<Objective> = emptyList(),
        extraction: List<Pos> = emptyList(),
        surviveRounds: Int = 6,
        seed: Long = 7L,
        doctrine: SquadBonuses = SquadBonuses(),
        phase: Phase = Phase.PLAYER,
        round: Int = 1,
        enemyActions: EnemyActionProvider? = EnemyAi
    ): BattleEngine {
        val mission = testMission(
            map = map,
            objective = objective,
            objectives = objectives,
            extraction = extraction,
            surviveRounds = surviveRounds,
            seed = seed
        )
        return BattleEngine(
            BattleState(
                mission = mission,
                map = map.copyMap(),
                units = units.toMutableList(),
                objectives = objectives.map { it.copy() }.toMutableList(),
                extractionZone = extraction,
                objectiveType = objective,
                surviveRounds = surviveRounds,
                round = round,
                phase = phase,
                doctrine = doctrine,
                seed = seed,
                log = mutableListOf(),
                resultReason = ""
            ),
            enemyActions = enemyActions
        )
    }

    private fun findSeed(start: Long = 1L, limit: Int = 500, predicate: (Long) -> Boolean): Long {
        for (s in start until start + limit) if (predicate(s)) return s
        throw AssertionError("Aucune graine satisfaisante dans [$start, ${start + limit})")
    }

    private fun snapshot(e: BattleEngine): String {
        val sb = StringBuilder()
        sb.append("round=${e.state.round};phase=${e.state.phase};reason=${e.state.resultReason}\n")
        for (u in e.state.units) {
            sb.append(
                "u${u.id}:${u.team}:${u.x},${u.y}:hp${u.hp}/${u.maxHp}:ap${u.ap}:alive${u.alive}:" +
                    "hid${u.hidden}:hk${u.hunkered}:ow${u.overwatch}:sa${u.steadyAim}:mk${u.markedRounds}:" +
                    "su${u.shootUsed}:act${u.acted}:k${u.kills}:sh${u.shieldLeft}:ch${u.abilityCharges}\n"
            )
        }
        for (o in e.state.objectives) {
            sb.append("o${o.id}:${o.x},${o.y}:hp${o.hp}:d${o.destroyed}:h${o.hacked}\n")
        }
        for (t in e.state.map.tiles) sb.append("${t.type},${t.hp};")
        sb.append("\n").append(e.state.log.joinToString("\n"))
        return sb.toString()
    }

    // ---------------------------------------------------------------------------------------------
    // Création et état initial
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `state par defaut raisonnable et create initialise la bataille`() {
        val map = mapWith(placements = mapOf(Pos(4, 4) to Tile(TileType.WALL)))
        val squad = listOf(
            UnitCatalog.playerUnit(UnitClass.ASSAULT, 1, "Kira"),
            UnitCatalog.playerUnit(UnitClass.MARKSMAN, 2, "Viktor")
        )
        val objectives = listOf(relay(id = 50, x = 8, y = 2, hp = 10))
        val mission = testMission(
            map = map,
            objective = ObjectiveType.SABOTAGE,
            objectives = objectives,
            extraction = listOf(Pos(9, 8)),
            surviveRounds = 5,
            seed = 1234L,
            playerSpawns = listOf(Pos(1, 1), Pos(1, 2)),
            enemySpawns = listOf(EnemySpawn(EnemyArchetype.VOID_TROOPER, Pos(8, 1))),
            title = "Opération test"
        )

        val battle = BattleEngine.create(mission, squad)
        val st = battle.state
        assertEquals(1, st.round)
        assertEquals(Phase.PLAYER, st.phase)
        assertEquals(ObjectiveType.SABOTAGE, st.objectiveType)
        assertEquals(5, st.surviveRounds)
        assertEquals(1234L, st.seed)
        assertEquals("", st.resultReason)
        assertEquals(listOf(Pos(9, 8)), st.extractionZone)
        assertTrue(st.log.isNotEmpty())

        // Opérateurs placés aux points de déploiement, copies profondes, 2 AP.
        val p1 = battle.unit(1)!!
        val p2 = battle.unit(2)!!
        assertEquals(Pos(1, 1), p1.pos)
        assertEquals(Pos(1, 2), p2.pos)
        assertEquals(2, p1.ap)
        assertEquals(2, p2.ap)
        assertFalse(p1.acted)
        assertTrue(p1.alive)

        // Ennemi créé depuis le catalogue avec un id croissant après l'escouade.
        val enemy = battle.unit(3)!!
        assertEquals(Team.ENEMY, enemy.team)
        assertEquals(Pos(8, 1), enemy.pos)
        assertEquals(EnemyArchetype.VOID_TROOPER, enemy.archetype)
        assertEquals(UnitCatalog.archetypeLabel(EnemyArchetype.VOID_TROOPER), enemy.name)
        assertEquals(0, enemy.ap)
        assertTrue(enemy.acted)

        // La carte de la bataille est une copie indépendante de celle de la mission.
        battle.state.map.set(Pos(1, 5), Tile(TileType.RUBBLE))
        assertEquals(TileType.FLOOR, map.get(Pos(1, 5)).type)
        // Les objectifs sont des copies indépendantes.
        assertFalse(mission.objectives[0] === st.objectives[0])
        st.objectives[0].hacked = true
        assertFalse(mission.objectives[0].hacked)
        // L'escouade d'origine n'est pas mutée.
        assertEquals(0, squad[0].x)
        assertEquals(0, squad[0].y)

        // Valeurs par défaut de BattleState.
        val minimal = BattleState(mission = mission, map = map.copyMap(), units = mutableListOf())
        assertEquals(ObjectiveType.SABOTAGE, minimal.objectiveType)
        assertEquals(5, minimal.surviveRounds)
        assertEquals(1, minimal.round)
        assertEquals(Phase.PLAYER, minimal.phase)
        assertEquals(1234L, minimal.seed)
        assertTrue(minimal.objectives.isEmpty())
        assertTrue(minimal.extractionZone.isEmpty())
        assertTrue(minimal.log.isEmpty())
        assertEquals("", minimal.resultReason)
    }

    @Test
    fun `create applique la difficulte elite et le camouflage des spectres uniquement`() {
        val squad = listOf(UnitCatalog.playerUnit(UnitClass.SCOUT, 1, "Ayla"))
        val mission = testMission(
            playerSpawns = listOf(Pos(1, 1)),
            enemySpawns = listOf(
                EnemySpawn(EnemyArchetype.SPECTER, Pos(8, 1), hidden = true),
                EnemySpawn(EnemyArchetype.SPECTER, Pos(8, 2), hidden = false),
                EnemySpawn(EnemyArchetype.LARVA, Pos(8, 3), hidden = true),
                EnemySpawn(EnemyArchetype.LARVA, Pos(8, 4), elite = true)
            ),
            difficulty = com.spacetactics.core.model.Difficulty.RECRUIT,
            seed = 999L
        )
        val battle = BattleEngine.create(mission, squad, seed = 999L)
        val e1 = battle.unit(2)!!
        val e2 = battle.unit(3)!!
        val e3 = battle.unit(4)!!
        val e4 = battle.unit(5)!!
        assertTrue(e1.hidden)
        assertFalse(e2.hidden)
        assertFalse(e3.hidden) // hidden ignoré hors SPECTER
        // RECRUIT : -1 PV ; LARVA de base 5 PV => 4 PV ; élite => 4 + max(2, 1) = 6 PV.
        assertEquals(4, e3.maxHp)
        assertEquals(6, e4.maxHp)
        assertTrue(e4.name.startsWith("Alpha"))
        assertEquals(Pos(8, 4), e4.pos)
        assertNull(battle.unit(6))
    }

    @Test
    fun `reports liste les membres d escouade avec statut et kills`() {
        val p1 = mkUnit(1, Team.PLAYER, 1, 1, cls = UnitClass.ASSAULT, rosterId = 11L, name = "Kira")
        val p2 = mkUnit(2, Team.PLAYER, 1, 2, cls = UnitClass.MARKSMAN, rosterId = 12L, alive = false, name = "Viktor")
        val enemy = mkUnit(3, Team.ENEMY, 4, 1, hp = 1)
        val hitSeed = findSeed { s ->
            val e = engine(listOf(p1.copy(), p2.copy(), enemy.copy()), seed = s)
            e.shoot(1, 3).success && !e.unit(3)!!.alive
        }
        val e = engine(listOf(p1.copy(), p2.copy(), enemy.copy()), seed = hitSeed)
        assertEquals(2, e.reports().size)
        assertTrue(e.shoot(1, 3).success)

        val reports = e.reports()
        val r1 = reports.first { it.rosterId == 11L }
        val r2 = reports.first { it.rosterId == 12L }
        assertEquals("Kira", r1.name)
        assertEquals(UnitClass.ASSAULT, r1.cls)
        assertTrue(r1.survived)
        assertEquals(1, r1.kills)
        assertEquals(UnitClass.MARKSMAN, r2.cls)
        assertFalse(r2.survived)
        assertEquals(0, r2.kills)
    }

    // ---------------------------------------------------------------------------------------------
    // Ligne de vue et couvert
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `ligne de vue bloquee uniquement par les murs extremites exclues`() {
        val map = mapWith(
            placements = mapOf(
                Pos(3, 1) to Tile(TileType.WALL),
                Pos(3, 2) to Tile.destructible(TileType.HALF_COVER, 10),
                Pos(3, 3) to Tile.destructible(TileType.FULL_COVER, 10),
                Pos(2, 5) to Tile(TileType.WALL),
                Pos(5, 2) to Tile(TileType.VOID)
            )
        )
        val e = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1)), map = map)

        // Mur entre les deux : bloqué.
        assertFalse(e.hasLineOfSight(Pos(1, 1), Pos(5, 1)))
        // Extrémité départ sur un mur : non bloquant.
        assertTrue(e.hasLineOfSight(Pos(3, 1), Pos(5, 1)))
        // Extrémité arrivée sur un mur : non bloquant.
        assertTrue(e.hasLineOfSight(Pos(1, 1), Pos(3, 1)))
        // Même case.
        assertTrue(e.hasLineOfSight(Pos(2, 4), Pos(2, 4)))
        // Couvert partiel / total ne bloquent pas la ligne de vue.
        assertTrue(e.hasLineOfSight(Pos(1, 2), Pos(5, 2)))
        assertTrue(e.hasLineOfSight(Pos(1, 3), Pos(5, 3)))
        // Diagonale passant par un mur.
        assertFalse(e.hasLineOfSight(Pos(1, 6), Pos(3, 4)))
        assertTrue(e.hasLineOfSight(Pos(1, 8), Pos(4, 5)))
        // Hors carte.
        assertFalse(e.hasLineOfSight(Pos(1, 1), Pos(30, 30)))
    }

    @Test
    fun `coverFor est directionnel et nul au contact`() {
        val map = mapWith(
            placements = mapOf(
                Pos(4, 4) to Tile.destructible(TileType.HALF_COVER, 10),
                Pos(4, 1) to Tile.destructible(TileType.FULL_COVER, 10),
                Pos(1, 6) to Tile.destructible(TileType.FULL_COVER, 10)
            )
        )
        val e = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1)), map = map)

        // Cible (5,4), attaquant (1,4) : couvert partiel à (4,4) côté attaquant.
        assertEquals(20, e.coverFor(Pos(5, 4), Pos(1, 4)))
        // Attaquant au-dessus (5,0) : le couvert sur le flanc ne protège pas.
        assertEquals(0, e.coverFor(Pos(5, 4), Pos(5, 0)))
        // Cible (5,2) protégée par FULL_COVER à (4,1)? Non : diagonale (dx=-1, dy=-1), vx=-4, vy=-2 -> cosine ~0.89.
        assertEquals(35, e.coverFor(Pos(5, 2), Pos(1, 1)))
        // Distance 1 : aucun couvert.
        assertEquals(0, e.coverFor(Pos(2, 4), Pos(1, 4)))
        // Aucun couvert.
        assertEquals(0, e.coverFor(Pos(8, 6), Pos(5, 6)))
    }

    @Test
    fun `coverFor ignore le couvert situe derriere la cible`() {
        val map = mapWith(placements = mapOf(Pos(6, 1) to Tile.destructible(TileType.FULL_COVER, 10)))
        val e = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1)), map = map)
        assertEquals(0, e.coverFor(Pos(5, 1), Pos(1, 1)))
    }

    // ---------------------------------------------------------------------------------------------
    // Chances de toucher
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `hitChance applique la formule complete et les bornes`() {
        val a = mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(range = 10, aimBonus = 5))
        val t = mkUnit(2, Team.ENEMY, 4, 1) // distance 3, portée optimale 6
        val e = engine(listOf(a.copy(), t.copy()))
        assertEquals(75, e.hitChance(1, 2))

        // Pénalité de portée : 3 par case au-delà de la portée optimale, max 18.
        val eRange = engine(listOf(a.copy(), mkUnit(2, Team.ENEMY, 11, 1)))
        // distance 10, optimal 6 -> 4*3 = 12
        assertEquals(75 - 12, eRange.hitChance(1, 2))
        val eFar = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 0, 1, aim = 70, weapon = wpn(range = 25)),
                mkUnit(2, Team.ENEMY, 24, 1)
            ),
            map = openMap(26, 4)
        )
        // distance 24, optimal 15 -> 9*3 = 27 plafonné à 18
        assertEquals(70 - 18, eFar.hitChance(1, 2))

        // Couvert partiel : -20, couvert total : -35.
        val eHalf = engine(
            listOf(a.copy(), mkUnit(2, Team.ENEMY, 5, 1)),
            map = mapWith(placements = mapOf(Pos(4, 1) to Tile.destructible(TileType.HALF_COVER, 10)))
        )
        assertEquals(75 - 20, eHalf.hitChance(1, 2))
        val eFull = engine(
            listOf(a.copy(), mkUnit(2, Team.ENEMY, 5, 1)),
            map = mapWith(placements = mapOf(Pos(4, 1) to Tile.destructible(TileType.FULL_COVER, 10)))
        )
        assertEquals(75 - 35, eFull.hitChance(1, 2))

        // Flanquement : le couvert ne protège pas les attaquants sur le flanc.
        val flankMap = mapWith(placements = mapOf(Pos(4, 4) to Tile.destructible(TileType.FULL_COVER, 10)))
        val flankerA = mkUnit(1, Team.PLAYER, 1, 4, aim = 70, weapon = wpn(range = 10))
        val flankerB = mkUnit(2, Team.PLAYER, 5, 1, aim = 70, weapon = wpn(range = 10))
        val target = mkUnit(3, Team.ENEMY, 5, 4)
        val eFlank = engine(listOf(flankerA, flankerB, target), map = flankMap)
        assertEquals(70 - 35, eFlank.hitChance(1, 3))
        assertEquals(70, eFlank.hitChance(2, 3))

        // Accroupi : -20.
        val hunk = mkUnit(2, Team.ENEMY, 4, 1, hunkered = true)
        val eHunk = engine(listOf(a.copy(), hunk))
        assertEquals(75 - 20, eHunk.hitChance(1, 2))

        // Pénalité d'overwatch : -10.
        assertEquals(65, e.hitChance(1, 2, overwatchPenalty = 10))

        // Tir calibré : +25 (plafonné à 95).
        val steady = mkUnit(1, Team.PLAYER, 1, 1, aim = 50, steadyAim = true, weapon = wpn(range = 10))
        val eSteady = engine(listOf(steady, mkUnit(2, Team.ENEMY, 4, 1)))
        assertEquals(75, eSteady.hitChance(1, 2))
        val steadyHigh = mkUnit(1, Team.PLAYER, 1, 1, aim = 90, steadyAim = true, weapon = wpn(range = 10))
        assertEquals(95, engine(listOf(steadyHigh, mkUnit(2, Team.ENEMY, 4, 1))).hitChance(1, 2))

        // Marquage : +20 (+ bonus de doctrine si l'attaquant est joueur).
        val marksman = mkUnit(1, Team.PLAYER, 1, 1, aim = 60, weapon = wpn(range = 12))
        val markedTarget = mkUnit(2, Team.ENEMY, 10, 1, markedRounds = 1)
        // distance 9, optimal 7 -> pénalité 6 ; 60 - 6 + 20 = 74
        assertEquals(74, engine(listOf(marksman.copy(), markedTarget.copy())).hitChance(1, 2))
        assertEquals(
            79,
            engine(listOf(marksman.copy(), markedTarget.copy()), doctrine = SquadBonuses(markBonus = 5)).hitChance(1, 2)
        )
        // Un attaquant ennemi ne bénéficie pas du bonus de doctrine.
        val enemyGunner = mkUnit(3, Team.ENEMY, 11, 1, aim = 50, weapon = wpn(range = 12))
        val markedPlayer = mkUnit(4, Team.PLAYER, 9, 1, markedRounds = 1)
        assertEquals(
            70,
            engine(
                listOf(enemyGunner, markedPlayer),
                doctrine = SquadBonuses(markBonus = 5),
                phase = Phase.ENEMY
            ).hitChance(3, 4)
        )

        // Bornes : minimum 5, maximum 95.
        val weak = mkUnit(1, Team.PLAYER, 1, 1, aim = 10, weapon = wpn(range = 10))
        val hunkeredTarget = mkUnit(2, Team.ENEMY, 4, 1, hunkered = true)
        assertEquals(5, engine(listOf(weak, hunkeredTarget)).hitChance(1, 2))
        val ace = mkUnit(1, Team.PLAYER, 1, 1, aim = 200, weapon = wpn(range = 10))
        assertEquals(95, engine(listOf(ace, mkUnit(2, Team.ENEMY, 4, 1))).hitChance(1, 2))
    }

    @Test
    fun `hitChance renvoie zero pour cibles invalides portee los ou camouflage`() {
        val a = mkUnit(1, Team.PLAYER, 1, 1, weapon = wpn(range = 10))
        val e = engine(listOf(a.copy(), mkUnit(2, Team.ENEMY, 4, 1)))
        assertEquals(0, e.hitChance(99, 2))
        assertEquals(0, e.hitChance(1, 99))

        // Hors portée.
        val eFar = engine(listOf(a.copy(), mkUnit(2, Team.ENEMY, 12, 1)), map = openMap(14, 4))
        assertEquals(0, eFar.hitChance(1, 2))

        // Sans ligne de vue.
        val eWall = engine(
            listOf(a.copy(), mkUnit(2, Team.ENEMY, 5, 1)),
            map = wallMap(walls = listOf(Pos(3, 1)))
        )
        assertEquals(0, eWall.hitChance(1, 2))

        // Cible cachée : ciblable seulement à 2 cases ou moins.
        val eHiddenFar = engine(listOf(a.copy(), mkUnit(2, Team.ENEMY, 5, 1, hidden = true)))
        assertEquals(0, eHiddenFar.hitChance(1, 2))
        val eHiddenNear = engine(listOf(a.copy(), mkUnit(2, Team.ENEMY, 3, 1, hidden = true)))
        assertEquals(70, eHiddenNear.hitChance(1, 2))

        // Allié, morts.
        assertEquals(0, engine(listOf(a.copy(), mkUnit(2, Team.PLAYER, 4, 1))).hitChance(1, 2))
        assertEquals(0, engine(listOf(a.copy(), mkUnit(2, Team.ENEMY, 4, 1, alive = false, hp = 0))).hitChance(1, 2))
        assertEquals(0, engine(listOf(a.copy().also { it.alive = false }, mkUnit(2, Team.ENEMY, 4, 1))).hitChance(1, 2))
    }

    @Test
    fun `hitChanceFrom utilise une position hypothetique`() {
        val e = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(range = 10, aimBonus = 5)),
                mkUnit(2, Team.ENEMY, 4, 1)
            )
        )
        assertEquals(75, e.hitChance(1, 2))
        // Depuis une case plus lointaine : distance 7 > optimal 6 -> -3.
        assertEquals(72, e.hitChanceFrom(1, Pos(11, 1), 2))
        // Position hors carte : 0.
        assertEquals(0, e.hitChanceFrom(1, Pos(50, 50), 2))

        // Derrière un mur : l'attaquant sur (1,1) n'a pas de ligne de vue, depuis (6,1) si.
        val eWall = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(range = 10, aimBonus = 5)),
                mkUnit(2, Team.ENEMY, 8, 1)
            ),
            map = wallMap(walls = listOf(Pos(5, 1)))
        )
        assertEquals(0, eWall.hitChance(1, 2))
        assertEquals(0, eWall.hitChanceFrom(1, Pos(4, 1), 2))
        assertEquals(75, eWall.hitChanceFrom(1, Pos(6, 1), 2)) // distance 2, +5 d'arme
    }

    @Test
    fun `canShootAt verifie phase camp ap tir deja utilise et cible`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, ap = 2)
        val t = mkUnit(2, Team.ENEMY, 4, 1)
        val e = engine(listOf(p, t))
        assertTrue(e.canShootAt(1, 2))
        assertFalse(e.canShootAt(2, 1)) // mauvais camp pour la phase
        assertFalse(e.canShootAt(1, 1))
        e.unit(1)!!.shootUsed = true
        assertFalse(e.canShootAt(1, 2))
        e.unit(1)!!.shootUsed = false
        e.unit(1)!!.ap = 0
        assertFalse(e.canShootAt(1, 2))
        e.unit(1)!!.ap = 2
        e.state.phase = Phase.ENEMY
        assertFalse(e.canShootAt(1, 2))
        e.state.phase = Phase.PLAYER
        e.unit(2)!!.alive = false
        assertFalse(e.canShootAt(1, 2))
        e.unit(2)!!.alive = true
        e.unit(2)!!.x = 11
        e.unit(2)!!.y = 1
        assertTrue(e.canShootAt(1, 2)) // distance 10 = portée max : autorisé
        val eShort = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1, weapon = wpn(range = 8)), mkUnit(2, Team.ENEMY, 11, 1))
        )
        assertFalse(eShort.canShootAt(1, 2)) // distance 10 > portée 8
        e.unit(2)!!.x = 4
        e.unit(2)!!.hidden = true
        assertFalse(e.canShootAt(1, 2))
        e.unit(2)!!.x = 3
        assertTrue(e.canShootAt(1, 2))
    }

    // ---------------------------------------------------------------------------------------------
    // Déplacement
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `reachableTiles dijkstra respecte murs unites vivantes et budget`() {
        val e = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, mobility = 4),
                mkUnit(2, Team.ENEMY, 2, 1, ap = 0, acted = true)
            ),
            map = openMap(8, 6)
        )
        val r = e.reachableTiles(1)
        assertEquals(MovePlan(0, emptyList()), r[Pos(1, 1)])
        assertNull(r[Pos(2, 1)]) // unité vivante infranchissable
        assertEquals(1, r[Pos(1, 2)]!!.cost)
        assertEquals(listOf(Pos(1, 2)), r[Pos(1, 2)]!!.path)
        assertEquals(1, r[Pos(1, 0)]!!.cost)
        assertEquals(1, r[Pos(0, 1)]!!.cost)
        assertEquals(2, r[Pos(2, 2)]!!.cost)
        // (2,1) bloqué : il faut contourner pour atteindre (3,1) -> coût 4.
        val around = r[Pos(3, 1)]!!
        assertEquals(4, around.cost)
        assertEquals(Pos(3, 1), around.path.last())
        assertEquals(4, around.path.size)
        assertFalse(around.path.contains(Pos(2, 1)))
        // Chaque pas du chemin est contigu et hors obstacle.
        var prev = Pos(1, 1)
        for (step in around.path) {
            assertEquals(1, prev.manhattanTo(step))
            assertTrue(e.state.map.passable(step))
            prev = step
        }
        // Portée du budget : 4 cases max, (3,4) est à 5.
        assertNull(r[Pos(3, 4)])

        // Budget réduit.
        val r1 = e.reachableTiles(1, budget = 1)
        assertEquals(setOf(Pos(1, 1), Pos(1, 0), Pos(0, 1), Pos(1, 2)), r1.keys)

        // Unité morte : aucune case atteignable.
        e.unit(1)!!.alive = false
        assertTrue(e.reachableTiles(1).isEmpty())
        assertTrue(e.reachableTiles(99).isEmpty())
    }

    @Test
    fun `reachableTiles ignore les unites mortes et les murs bloquent`() {
        val e = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, mobility = 2),
                mkUnit(2, Team.ENEMY, 2, 1, alive = false, hp = 0)
            ),
            map = wallMap(walls = listOf(Pos(1, 2)))
        )
        val r = e.reachableTiles(1)
        assertEquals(1, r[Pos(2, 1)]!!.cost) // cadavre non bloquant
        assertNull(r[Pos(1, 2)]) // mur
        assertNull(r[Pos(1, 3)])
    }

    @Test
    fun `reachableTiles depuis une autre case ignore la position actuelle de l unite`() {
        val e = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1, mobility = 2)), map = openMap(8, 6))
        val r = e.reachableTiles(1, from = Pos(3, 3), budget = 2)
        assertEquals(MovePlan(0, emptyList()), r[Pos(3, 3)])
        assertEquals(2, r[Pos(1, 3)]!!.cost)
        assertEquals(listOf(Pos(2, 3), Pos(1, 3)), r[Pos(1, 3)]!!.path)
        assertNull(r[Pos(1, 1)]) // coût 4 > budget 2
        val r4 = e.reachableTiles(1, from = Pos(3, 3), budget = 4)
        assertNotNull(r4[Pos(1, 1)]) // la position actuelle de l'unité ne bloque pas
        assertEquals(4, r4[Pos(1, 1)]!!.cost)
        // Budget par défaut = mobilité (2).
        assertEquals(r.keys, e.reachableTiles(1, from = Pos(3, 3)).keys)
    }

    @Test
    fun `moveUnit coute un AP et autorise deux deplacements`() {
        val e = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, mobility = 2, ap = 2),
                mkUnit(2, Team.ENEMY, 9, 1, ap = 0, acted = true)
            ),
            map = openMap(12, 6)
        )
        val res1 = e.moveUnit(1, Pos(3, 1))
        assertTrue(res1.success)
        assertTrue(res1.message.isNotEmpty())
        assertEquals(Pos(3, 1), e.unit(1)!!.pos)
        assertEquals(1, e.unit(1)!!.ap)

        val res2 = e.moveUnit(1, Pos(5, 1))
        assertTrue(res2.success)
        assertEquals(Pos(5, 1), e.unit(1)!!.pos)
        assertEquals(0, e.unit(1)!!.ap)

        // Plus d'AP : action refusée sans mutation.
        val res3 = e.moveUnit(1, Pos(6, 1))
        assertFalse(res3.success)
        assertEquals(Pos(5, 1), e.unit(1)!!.pos)
        assertTrue(e.state.log.any { it.contains("Joueur1") && it.contains("(3, 1)") })
    }

    @Test
    fun `moveUnit refuse les deplacements invalides sans muter l etat`() {
        val map = wallMap(walls = listOf(Pos(2, 2)))
        val p = mkUnit(1, Team.PLAYER, 1, 1, mobility = 2, ap = 2)
        val ally = mkUnit(2, Team.PLAYER, 2, 1, ap = 2)
        val e = engine(listOf(p, ally), map = map, phase = Phase.PLAYER)
        val before = snapshot(e)

        assertFalse(e.moveUnit(1, Pos(2, 1)).success) // case occupée
        assertFalse(e.moveUnit(1, Pos(4, 1)).success) // trop loin (3 > mobilité 2)
        assertFalse(e.moveUnit(1, Pos(2, 2)).success) // mur
        assertFalse(e.moveUnit(1, Pos(1, 1)).success) // déjà sur place
        assertFalse(e.moveUnit(1, Pos(30, 30)).success) // hors carte
        assertFalse(e.moveUnit(99, Pos(1, 2)).success) // unité inconnue
        assertEquals(before, snapshot(e))

        // Mauvais camp pour la phase.
        e.state.phase = Phase.ENEMY
        assertFalse(e.moveUnit(1, Pos(1, 2)).success)
        assertEquals(before.replace("phase=PLAYER", "phase=ENEMY"), snapshot(e))

        // Unité morte.
        e.state.phase = Phase.PLAYER
        e.unit(1)!!.alive = false
        val deadBefore = snapshot(e)
        assertFalse(e.moveUnit(1, Pos(1, 2)).success)
        assertEquals(deadBefore, snapshot(e))
    }

    @Test
    fun `moveUnit revele l unite et annule l accroupissement`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, hidden = true, hunkered = true, mobility = 2, ap = 2)
        val e = engine(listOf(p, mkUnit(2, Team.ENEMY, 10, 1)), map = openMap(12, 6))
        assertTrue(e.moveUnit(1, Pos(2, 1)).success)
        assertFalse(e.unit(1)!!.hidden)
        assertFalse(e.unit(1)!!.hunkered)
        assertEquals(1, e.unit(1)!!.ap)
    }

    @Test
    fun `endUnitTurn met AP a zero acted et bloque les actions`() {
        val e = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1, ap = 2), mkUnit(2, Team.ENEMY, 8, 1, ap = 0, acted = true))
        )
        val res = e.endUnitTurn(1)
        assertTrue(res.success)
        assertEquals(0, e.unit(1)!!.ap)
        assertTrue(e.unit(1)!!.acted)
        assertFalse(e.moveUnit(1, Pos(2, 1)).success)
        assertFalse(e.overwatch(1).success)
        assertFalse(e.hide(1).success)
        assertFalse(e.endUnitTurn(99).success)
        // Un ennemi ne peut pas agir en phase joueur.
        assertFalse(e.endUnitTurn(2).success)
    }

    // ---------------------------------------------------------------------------------------------
    // Overwatch (réaction)
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `overwatch ennemi tire une seule fois pendant le deplacement et se consume`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, hp = 10, mobility = 4, armor = 0)
        val e = mkUnit(2, Team.ENEMY, 5, 1, aim = 70, weapon = wpn(dmg = 4, range = 10), overwatch = true, ap = 0, acted = true)
        // Le tireur voit la cible dès le premier pas (2,1) : distance 3, 70 - 10 = 60 %.
        val hitSeed = findSeed { s ->
            val en = engine(listOf(p.copy(), e.copy()), seed = s)
            en.moveUnit(1, Pos(3, 1))
            en.unit(1)!!.alive && en.unit(1)!!.hp == 6
        }
        val en = engine(listOf(p.copy(), e.copy()), seed = hitSeed)
        val res = en.moveUnit(1, Pos(3, 1))
        assertTrue(res.success)
        // Un seul tir de réaction malgré deux pas : 10 - 4 = 6 PV.
        assertEquals(6, en.unit(1)!!.hp)
        assertEquals(Pos(3, 1), en.unit(1)!!.pos)
        assertEquals(1, en.unit(1)!!.ap)
        assertFalse(en.unit(2)!!.overwatch)
        assertEquals(0, en.unit(2)!!.ap)
        assertTrue(en.state.log.any { it.contains("réaction") })

        // En cas de raté, l'overwatch est tout de même consommée.
        val missSeed = findSeed { s ->
            val eng = engine(listOf(p.copy(), e.copy()), seed = s)
            eng.moveUnit(1, Pos(3, 1))
            eng.unit(1)!!.hp == 10
        }
        val enMiss = engine(listOf(p.copy(), e.copy()), seed = missSeed)
        assertTrue(enMiss.moveUnit(1, Pos(3, 1)).success)
        assertEquals(10, enMiss.unit(1)!!.hp)
        assertFalse(enMiss.unit(2)!!.overwatch)
        val reaction = en.consumeShotEvents().single()
        assertEquals(Team.ENEMY, reaction.attackerTeam)
        assertTrue(reaction.hit)
        assertEquals(Pos(5, 1), reaction.from)
        assertEquals(Pos(2, 1), reaction.to)
        assertTrue(en.consumeShotEvents().isEmpty())
    }

    @Test
    fun `overwatch multiples conservent tous les tirs dans l ordre chronologique`() {
        val mover = mkUnit(1, Team.PLAYER, 1, 1, hp = 20, mobility = 4, armor = 0)
        val watcherA = mkUnit(
            2, Team.ENEMY, 5, 1, aim = 200, weapon = wpn(dmg = 1, range = 10),
            overwatch = true, ap = 0, acted = true
        )
        val watcherB = mkUnit(
            3, Team.ENEMY, 5, 3, aim = 200, weapon = wpn(dmg = 1, range = 10),
            overwatch = true, ap = 0, acted = true
        )
        val en = engine(listOf(mover, watcherA, watcherB))

        assertTrue(en.moveUnit(1, Pos(3, 1)).success)
        val events = en.consumeShotEvents()
        assertEquals(2, events.size)
        assertEquals(listOf(2, 3), events.map { it.attackerId })
        assertEquals(listOf(Pos(5, 1), Pos(5, 3)), events.map { it.from })
        assertTrue(events.all { it.to == Pos(2, 1) })
        assertTrue(events.all { it.attackerTeam == Team.ENEMY })
        // La consommation vide la file : aucune animation ne sera rejouée.
        assertTrue(en.consumeShotEvents().isEmpty())
    }

    @Test
    fun `overwatch tue le deplaceur en plein chemin et arrete le deplacement`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, hp = 4, mobility = 4, armor = 0)
        val e = mkUnit(2, Team.ENEMY, 5, 1, aim = 200, weapon = wpn(dmg = 4, range = 10), overwatch = true, ap = 0, acted = true)
        val killSeed = findSeed { s ->
            val en = engine(listOf(p.copy(), e.copy()), seed = s)
            en.moveUnit(1, Pos(4, 1))
            !en.unit(1)!!.alive
        }
        val en = engine(listOf(p.copy(), e.copy()), seed = killSeed)
        val res = en.moveUnit(1, Pos(4, 1))
        assertTrue(res.success)
        assertFalse(en.unit(1)!!.alive)
        assertEquals(0, en.unit(1)!!.hp)
        // Mort au premier pas (2,1), pas arrivé en (4,1).
        assertEquals(Pos(2, 1), en.unit(1)!!.pos)
        assertEquals(0, en.unit(1)!!.ap)
        assertTrue(en.unit(1)!!.acted)
        assertFalse(en.unit(2)!!.overwatch)
        assertEquals(1, en.unit(2)!!.kills)
        // Une seule ligne d'élimination dans le journal pour cette mort.
        assertEquals(1, en.state.log.count { it.contains("Joueur1 est abattu") })
        // Un mort ne peut plus agir.
        assertFalse(en.moveUnit(1, Pos(3, 1)).success)
    }

    @Test
    fun `overwatch ne se declenche pas sans ligne de vue ou hors portee`() {
        // Mur entre le guetteur et le chemin.
        val p = mkUnit(1, Team.PLAYER, 1, 1, hp = 10, mobility = 3)
        val e = mkUnit(2, Team.ENEMY, 6, 1, aim = 200, overwatch = true, ap = 0, acted = true)
        val walls = listOf(Pos(4, 0), Pos(4, 1), Pos(4, 2), Pos(4, 3), Pos(4, 4), Pos(4, 5))
        val enWall = engine(listOf(p.copy(), e.copy()), map = wallMap(walls = walls), seed = 3L)
        assertTrue(enWall.moveUnit(1, Pos(3, 1)).success)
        assertEquals(10, enWall.unit(1)!!.hp)
        assertTrue(enWall.unit(2)!!.overwatch) // n'a pas tiré

        // Hors portée (portée 2, distance 5).
        val short = e.copy(weapon = wpn(dmg = 4, range = 2))
        val enRange = engine(listOf(p.copy(), short), seed = 3L)
        assertTrue(enRange.moveUnit(1, Pos(3, 1)).success)
        assertEquals(10, enRange.unit(1)!!.hp)
        assertTrue(enRange.unit(2)!!.overwatch)

        // Guetteur mort.
        val deadWatcher = e.copy(alive = false, hp = 0)
        val enDead = engine(listOf(p.copy(), deadWatcher), seed = 3L)
        assertTrue(enDead.moveUnit(1, Pos(3, 1)).success)
        assertEquals(10, enDead.unit(1)!!.hp)
    }

    @Test
    fun `overwatch joueur reagit au deplacement ennemi en phase ennemie`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(dmg = 4, range = 10), overwatch = true, ap = 0, acted = true)
        val e = mkUnit(2, Team.ENEMY, 5, 1, hp = 10, mobility = 2, ap = 2, acted = false)
        val hitSeed = findSeed { s ->
            val en = engine(listOf(p.copy(), e.copy()), seed = s, phase = Phase.ENEMY)
            en.moveUnit(2, Pos(3, 1))
            en.unit(2)!!.hp == 6
        }
        val en = engine(listOf(p.copy(), e.copy()), seed = hitSeed, phase = Phase.ENEMY)
        val res = en.moveUnit(2, Pos(3, 1))
        assertTrue(res.success)
        assertEquals(Pos(3, 1), en.unit(2)!!.pos)
        assertEquals(6, en.unit(2)!!.hp)
        assertEquals(1, en.unit(2)!!.ap)
        assertFalse(en.unit(1)!!.overwatch)
        assertEquals(0, en.unit(1)!!.ap) // le tir de réaction ne consomme pas d'AP supplémentaire
    }

    @Test
    fun `overwatch joueur applique le bonus de doctrine`() {
        val watcher = mkUnit(1, Team.PLAYER, 1, 1, aim = 50, weapon = wpn(dmg = 1, range = 10),
            overwatch = true, ap = 0, acted = true)
        val mover = mkUnit(2, Team.ENEMY, 5, 1, hp = 10, mobility = 2, ap = 2)
        val en = engine(
            listOf(watcher.copy(), mover.copy()),
            seed = 3L,
            doctrine = SquadBonuses(overwatchBonus = 5),
            phase = Phase.ENEMY
        )
        assertTrue(en.moveUnit(2, Pos(3, 1)).success)
        val reaction = en.state.log.first { it.contains("ouvre le feu en réaction") }
        // 50 de visée - 10 de pénalité de veille + 5 de doctrine.
        assertTrue(reaction.contains("(45% de chances)"))
        assertFalse(en.unit(1)!!.overwatch)
    }

    @Test
    fun `overwatch sans doctrine garde la penalite pleine`() {
        val watcher = mkUnit(1, Team.PLAYER, 1, 1, aim = 50, weapon = wpn(dmg = 1, range = 10),
            overwatch = true, ap = 0, acted = true)
        val mover = mkUnit(2, Team.ENEMY, 5, 1, hp = 10, mobility = 2, ap = 2)
        val en = engine(listOf(watcher.copy(), mover.copy()), seed = 3L, phase = Phase.ENEMY)
        assertTrue(en.moveUnit(2, Pos(3, 1)).success)
        val reaction = en.state.log.first { it.contains("ouvre le feu en réaction") }
        // 50 de visée - 10 de pénalité de veille.
        assertTrue(reaction.contains("(40% de chances)"))
    }

    @Test
    fun `veilleur hostile ne beneficie pas de la doctrine joueur`() {
        val mover = mkUnit(1, Team.PLAYER, 1, 1, hp = 10, mobility = 4)
        val watcher = mkUnit(2, Team.ENEMY, 5, 1, aim = 50, weapon = wpn(dmg = 1, range = 10),
            overwatch = true, ap = 0, acted = true)
        val en = engine(
            listOf(mover.copy(), watcher.copy()),
            seed = 3L,
            doctrine = SquadBonuses(overwatchBonus = 5),
            phase = Phase.PLAYER
        )
        assertTrue(en.moveUnit(1, Pos(3, 1)).success)
        val reaction = en.state.log.first { it.contains("ouvre le feu en réaction") }
        // Le bonus de doctrine ne s'applique qu'aux unités du joueur.
        assertTrue(reaction.contains("(40% de chances)"))
    }

    // ---------------------------------------------------------------------------------------------
    // Tir
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `shoot touche consomme toute l AP et applique les degats`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(dmg = 4, range = 10), ap = 2)
        val t = mkUnit(2, Team.ENEMY, 4, 1, hp = 10)
        val hitSeed = findSeed { s ->
            val en = engine(listOf(p.copy(), t.copy()), seed = s)
            en.shoot(1, 2).success && en.unit(2)!!.hp == 6
        }
        val e = engine(listOf(p.copy(), t.copy()), seed = hitSeed)
        val res = e.shoot(1, 2)
        assertTrue(res.success)
        assertEquals(6, e.unit(2)!!.hp)
        assertEquals(0, e.unit(1)!!.ap)
        assertTrue(e.unit(1)!!.shootUsed)
        assertEquals(0, e.unit(1)!!.kills)
        // Le tir résolu est exposé une fois pour l'animation d'interface.
        val shot = e.consumeShotEvents().single()
        assertNotNull(shot)
        assertEquals(Pos(1, 1), shot.from)
        assertEquals(Pos(4, 1), shot.to)
        assertEquals(Team.PLAYER, shot.attackerTeam)
        assertTrue(shot.hit)
        assertEquals(4, shot.damage)
        assertFalse(shot.killed)
        assertFalse(shot.objective)
        assertTrue(e.consumeShotEvents().isEmpty())
        // Un seul tir par tour.
        val before = snapshot(e)
        assertFalse(e.shoot(1, 2).success)
        assertEquals(before, snapshot(e))
    }

    @Test
    fun `shoot rate use le meilleur couvert destructible cote attaquant`() {
        val map = mapWith(
            placements = mapOf(
                Pos(4, 1) to Tile.destructible(TileType.HALF_COVER, 5),
                Pos(6, 1) to Tile.destructible(TileType.FULL_COVER, 5)
            )
        )
        val p = mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(dmg = 4, range = 10))
        val t = mkUnit(2, Team.ENEMY, 5, 1, hp = 10)
        val missSeed = findSeed { s ->
            val en = engine(listOf(p.copy(), t.copy()), map = map, seed = s)
            en.shoot(1, 2).success && en.unit(2)!!.hp == 10
        }
        val e = engine(listOf(p.copy(), t.copy()), map = map, seed = missSeed)
        assertTrue(e.shoot(1, 2).success)
        assertEquals(10, e.unit(2)!!.hp)
        assertTrue(e.unit(1)!!.shootUsed)
        val missShot = e.consumeShotEvents().single()
        assertNotNull(missShot)
        assertFalse(missShot.hit)
        assertEquals(0, missShot.damage)
        assertEquals(Pos(5, 1), missShot.to)
        // Le couvert côté attaquant (4,1) encaisse 2 points d'usure.
        val cover = e.state.map.get(Pos(4, 1))
        assertEquals(3, cover.hp)
        assertEquals(TileType.HALF_COVER, cover.type)
        // Le couvert situé derrière la cible n'est pas touché.
        assertEquals(5, e.state.map.get(Pos(6, 1)).hp)

        // Un couvert à 1 PV est détruit et devient des gravats.
        val mapLow = mapWith(placements = mapOf(Pos(4, 1) to Tile.destructible(TileType.HALF_COVER, 1)))
        val eLow = engine(listOf(p.copy(), t.copy()), map = mapLow, seed = missSeed)
        assertTrue(eLow.shoot(1, 2).success)
        assertEquals(TileType.RUBBLE, eLow.state.map.get(Pos(4, 1)).type)
        assertEquals(0, eLow.state.map.get(Pos(4, 1)).hp)
        assertEquals(10, eLow.unit(2)!!.hp)
    }

    @Test
    fun `shoot gere critique armure et degats minimaux`() {
        val pCrit = mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(dmg = 4, range = 10, crit = 100))
        val t = mkUnit(2, Team.ENEMY, 4, 1, hp = 10)
        val hitSeed = findSeed { s ->
            val en = engine(listOf(pCrit.copy(), t.copy()), seed = s)
            en.shoot(1, 2).success && en.unit(2)!!.hp == 4
        }
        val eCrit = engine(listOf(pCrit.copy(), t.copy()), seed = hitSeed)
        assertTrue(eCrit.shoot(1, 2).success)
        // Critique : 4 + 4/2 = 6 dégâts.
        assertEquals(4, eCrit.unit(2)!!.hp)
        assertTrue(eCrit.state.log.any { it.contains("critique", ignoreCase = true) })

        // Armure 2 : 4 - 2 = 2 dégâts.
        val p = mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(dmg = 4, range = 10))
        val armored = mkUnit(2, Team.ENEMY, 4, 1, hp = 10, armor = 2)
        val hitSeedArmor = findSeed { s ->
            val en = engine(listOf(p.copy(), armored.copy()), seed = s)
            en.shoot(1, 2).success && en.unit(2)!!.hp == 8
        }
        val eArmor = engine(listOf(p.copy(), armored.copy()), seed = hitSeedArmor)
        assertTrue(eArmor.shoot(1, 2).success)
        assertEquals(8, eArmor.unit(2)!!.hp)

        // Armure supérieure aux dégâts : minimum 1.
        val tank = mkUnit(2, Team.ENEMY, 4, 1, hp = 10, armor = 10)
        val hitSeedTank = findSeed { s ->
            val en = engine(listOf(p.copy(), tank.copy()), seed = s)
            en.shoot(1, 2).success && en.unit(2)!!.hp == 9
        }
        val eTank = engine(listOf(p.copy(), tank.copy()), seed = hitSeedTank)
        assertTrue(eTank.shoot(1, 2).success)
        assertEquals(9, eTank.unit(2)!!.hp)
    }

    @Test
    fun `bouclier de premier coup absorbe deux degats et laisse passer le surplus`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(dmg = 5, range = 10))
        val t = mkUnit(2, Team.ENEMY, 4, 1, hp = 10, shieldLeft = 2)
        val hitSeed = findSeed { s ->
            val en = engine(listOf(p.copy(), t.copy()), seed = s)
            en.shoot(1, 2).success && en.unit(2)!!.hp == 7 && en.unit(2)!!.shieldLeft == 0
        }
        val e = engine(listOf(p.copy(), t.copy()), seed = hitSeed)
        assertTrue(e.shoot(1, 2).success)
        assertEquals(7, e.unit(2)!!.hp)
        assertEquals(0, e.unit(2)!!.shieldLeft)
        assertEquals(0, e.unit(1)!!.kills)
        assertTrue(e.state.log.any { it.contains("absorbe 2 dégât") && it.contains("3 passent") })
        val shieldShot = e.consumeShotEvents().single()
        assertNotNull(shieldShot)
        assertTrue(shieldShot.hit)
        assertTrue(shieldShot.shielded)
        assertEquals(2, shieldShot.absorbed)
        assertEquals(3, shieldShot.damage)
        assertFalse(shieldShot.killed)
    }

    @Test
    fun `bouclier partiel qui laisse passer un coup letal credite le kill`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(dmg = 5, range = 10))
        val t = mkUnit(2, Team.ENEMY, 4, 1, hp = 2, shieldLeft = 2)
        val hitSeed = findSeed { s ->
            val en = engine(listOf(p.copy(), t.copy()), seed = s)
            en.shoot(1, 2).success && !en.unit(2)!!.alive
        }
        val e = engine(listOf(p.copy(), t.copy()), seed = hitSeed)

        val result = e.shoot(1, 2)
        assertTrue(result.success)

        val target = e.unit(2)!!
        assertFalse(target.alive)
        assertEquals(0, target.hp)
        assertEquals(0, target.shieldLeft)
        assertEquals(1, e.unit(1)!!.kills)
        val shot = e.consumeShotEvents().single()
        assertNotNull(shot)
        assertTrue(shot.killed)
        assertTrue(shot.shielded)
        assertEquals(2, shot.absorbed)
        assertEquals(3, shot.damage)
        assertTrue(result.message.contains("2 dégâts absorbés") && result.message.contains("3 dégâts passent"))
        assertTrue(e.state.log.any { it.contains("abat") })
    }

    @Test
    fun `bouclier de premier coup absorbe totalement un tir faible sans kill`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(dmg = 2, range = 10))
        val t = mkUnit(2, Team.ENEMY, 4, 1, hp = 1, shieldLeft = 2)
        val hitSeed = findSeed { s ->
            val en = engine(listOf(p.copy(), t.copy()), seed = s)
            en.shoot(1, 2).success && en.unit(2)!!.hp == 1 && en.unit(2)!!.shieldLeft == 0
        }
        val e = engine(listOf(p.copy(), t.copy()), seed = hitSeed)
        assertTrue(e.shoot(1, 2).success)
        val target = e.unit(2)!!
        assertTrue(target.alive)
        assertEquals(1, target.hp)
        assertEquals(0, target.shieldLeft)
        assertEquals(0, e.unit(1)!!.kills)
        assertTrue(e.state.log.any { it.contains("absorption totale") })
        val shieldShot = e.consumeShotEvents().single()
        assertNotNull(shieldShot)
        assertTrue(shieldShot.hit)
        assertTrue(shieldShot.shielded)
        assertEquals(2, shieldShot.absorbed)
        assertEquals(0, shieldShot.damage)
        assertFalse(shieldShot.killed)
    }

    @Test
    fun `grenade applique le bouclier avant les degats de zone`() {
        val caster = mkUnit(
            1, Team.ENEMY, 1, 1, ap = 2,
            ability = AbilityType.FRAG_GRENADE, charges = 1
        )
        val target = mkUnit(2, Team.PLAYER, 5, 1, hp = 10, shieldLeft = 2)
        val e = engine(listOf(caster, target), phase = Phase.ENEMY)

        assertTrue(e.useAbility(1, Pos(5, 1)).success)

        assertEquals(8, e.unit(2)!!.hp) // 4 bruts - 2 absorbés
        assertEquals(0, e.unit(2)!!.shieldLeft)
        assertTrue(
            e.state.log.any {
                it.contains("absorbe 2 dégâts") && it.contains("2 dégâts passent")
            }
        )
    }

    @Test
    fun `explosion de baril applique l absorption partielle du bouclier`() {
        val map = mapWith(
            placements = mapOf(Pos(3, 3) to Tile.destructible(TileType.EXPLOSIVE, 4))
        )
        val caster = mkUnit(
            1, Team.PLAYER, 6, 6, ap = 2,
            ability = AbilityType.FRAG_GRENADE, charges = 1
        )
        val target = mkUnit(2, Team.ENEMY, 3, 1, hp = 10, shieldLeft = 2)
        val e = engine(listOf(caster, target), map = map)

        assertTrue(e.useAbility(1, Pos(3, 3)).success)

        assertEquals(TileType.RUBBLE, e.state.map.get(Pos(3, 3)).type)
        assertEquals(8, e.unit(2)!!.hp) // souffle 4 - 2 absorbés
        assertEquals(0, e.unit(2)!!.shieldLeft)
        assertTrue(e.state.log.any { it.contains("absorbe 2 dégâts") })
    }

    @Test
    fun `shoot tue la cible credite un kill et declenche la victoire ELIMINATE`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(dmg = 4, range = 10), cls = UnitClass.ASSAULT)
        val t = mkUnit(2, Team.ENEMY, 4, 1, hp = 4)
        val killSeed = findSeed { s ->
            val en = engine(listOf(p.copy(), t.copy()), seed = s)
            en.shoot(1, 2).success && !en.unit(2)!!.alive
        }
        val e = engine(listOf(p.copy(), t.copy()), seed = killSeed)
        val res = e.shoot(1, 2)
        assertTrue(res.success)
        val target = e.unit(2)!!
        assertFalse(target.alive)
        assertEquals(0, target.hp)
        assertEquals(1, e.unit(1)!!.kills)
        assertEquals(Phase.VICTORY, e.state.phase)
        assertTrue(e.state.resultReason.isNotBlank())
        assertTrue(e.state.resultReason.contains("élimin", ignoreCase = true))
        assertTrue(e.state.log.any { it.contains("VICTOIRE") })
        assertEquals(1, e.reports().single().kills)
        val killShot = e.consumeShotEvents().single()
        assertNotNull(killShot)
        assertTrue(killShot.hit)
        assertTrue(killShot.killed)
        assertTrue(killShot.damage >= 4)

        // VICTOIRE n'est jamais écrasée.
        val reason = e.state.resultReason
        e.updateOutcome()
        assertEquals(Phase.VICTORY, e.state.phase)
        assertEquals(reason, e.state.resultReason)
        assertFalse(e.shoot(1, 2).success)
        assertEquals(Phase.VICTORY, e.state.phase)
    }

    @Test
    fun `shoot brise les postures et permet de cibler un ennemi cache a deux cases`() {
        val p = mkUnit(
            1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(dmg = 4, range = 10), ap = 2,
            hidden = true, hunkered = true, overwatch = true, steadyAim = true
        )
        val t = mkUnit(2, Team.ENEMY, 3, 1, hp = 10, hidden = true) // distance 2
        val e = engine(listOf(p, t))
        assertTrue(e.canShootAt(1, 2))
        // 70 + 25 (tir calibré) = 95 % de chances.
        assertEquals(95, e.hitChance(1, 2))
        assertTrue(e.shoot(1, 2).success)
        val shooter = e.unit(1)!!
        assertFalse(shooter.hidden)
        assertFalse(shooter.overwatch)
        assertFalse(shooter.steadyAim)
        assertFalse(shooter.hunkered)
        assertEquals(0, shooter.ap)
        assertTrue(shooter.shootUsed)
    }

    @Test
    fun `shoot refuse les cibles invalides sans muter l etat`() {
        val map = wallMap(walls = listOf(Pos(3, 1)))
        val p = mkUnit(1, Team.PLAYER, 1, 1, weapon = wpn(dmg = 4, range = 10), ap = 2)
        val ally = mkUnit(2, Team.PLAYER, 6, 1, cls = UnitClass.ASSAULT)
        val hiddenFar = mkUnit(3, Team.ENEMY, 7, 1, hidden = true)
        val far = mkUnit(4, Team.ENEMY, 11, 2)
        val wallBehind = mkUnit(5, Team.ENEMY, 5, 1)
        val e = engine(listOf(p.copy(), ally.copy(), hiddenFar.copy(), far.copy(), wallBehind.copy()), map = map)

        val before = snapshot(e)
        assertFalse(e.shoot(1, 2).success) // allié
        assertFalse(e.shoot(1, 3).success) // caché au-delà de 2
        assertFalse(e.shoot(1, 4).success) // hors portée
        assertFalse(e.shoot(1, 5).success) // pas de ligne de vue
        assertFalse(e.shoot(1, 99).success) // cible inconnue
        assertFalse(e.shoot(99, 5).success) // attaquant inconnu
        assertEquals(before, snapshot(e))

        // Les ennemis n'agissent pas en phase joueur.
        assertFalse(e.shoot(4, 1).success)
        assertEquals(before, snapshot(e))

        // Un mort ne tire pas.
        e.unit(1)!!.alive = false
        val deadBefore = snapshot(e)
        assertFalse(e.shoot(1, 3).success)
        assertEquals(deadBefore, snapshot(e))
    }

    @Test
    fun `shootObjective endommage puis detruit un relais actif`() {
        val r = relay(id = 50, x = 4, y = 1, hp = 6)
        val p = mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(dmg = 4, range = 10), ap = 2)
        // distance 3, optimal 6 : 80 % de chances.
        val hitSeed = findSeed { s ->
            val en = engine(listOf(p.copy()), objective = ObjectiveType.SABOTAGE, objectives = listOf(r), seed = s)
            en.shootObjective(1, 50).success && en.state.objectives.first { it.id == 50 }.hp == 2
        }
        val e = engine(listOf(p.copy()), objective = ObjectiveType.SABOTAGE, objectives = listOf(r), seed = hitSeed)
        assertTrue(e.shootObjective(1, 50).success)
        val hit = e.state.objectives.first { it.id == 50 }
        assertEquals(2, hit.hp)
        assertFalse(hit.destroyed)
        assertEquals(0, e.unit(1)!!.ap)
        assertTrue(e.unit(1)!!.shootUsed)
        assertEquals(Phase.PLAYER, e.state.phase)
        val objectiveShot = e.consumeShotEvents().single()
        assertNotNull(objectiveShot)
        assertTrue(objectiveShot.hit)
        assertTrue(objectiveShot.objective)
        assertEquals(Pos(4, 1), objectiveShot.to)
        assertEquals(4, objectiveShot.damage)
        assertFalse(objectiveShot.killed)

        // Second tour : le relais est détruit et la mission SABOTAGE est remportée.
        e.unit(1)!!.ap = 2
        e.unit(1)!!.shootUsed = false
        val hit2 = findSeed { s ->
            val en = engine(listOf(p.copy()), objective = ObjectiveType.SABOTAGE, objectives = listOf(r), seed = s)
            val firstSeedHit = en.shootObjective(1, 50).success && en.state.objectives.first { it.id == 50 }.hp == 2
            if (!firstSeedHit) return@findSeed false
            en.unit(1)!!.ap = 2
            en.unit(1)!!.shootUsed = false
            en.shootObjective(1, 50).success && en.state.objectives.first { it.id == 50 }.destroyed
        }
        val e2 = engine(listOf(p.copy()), objective = ObjectiveType.SABOTAGE, objectives = listOf(r), seed = hit2)
        assertTrue(e2.shootObjective(1, 50).success)
        e2.unit(1)!!.ap = 2
        e2.unit(1)!!.shootUsed = false
        assertTrue(e2.shootObjective(1, 50).success)
        val destroyed = e2.state.objectives.first { it.id == 50 }
        assertTrue(destroyed.destroyed)
        assertEquals(0, destroyed.hp)
        assertEquals(Phase.VICTORY, e2.state.phase)

        // Raté : le tir est consommé mais le relais reste intact.
        val missSeed = findSeed { s ->
            val en = engine(listOf(p.copy()), objective = ObjectiveType.SABOTAGE, objectives = listOf(r), seed = s)
            en.shootObjective(1, 50).success && en.state.objectives.first { it.id == 50 }.hp == 6
        }
        val enMiss = engine(listOf(p.copy()), objective = ObjectiveType.SABOTAGE, objectives = listOf(r), seed = missSeed)
        assertTrue(enMiss.shootObjective(1, 50).success)
        assertEquals(6, enMiss.state.objectives.first { it.id == 50 }.hp)
        assertTrue(enMiss.unit(1)!!.shootUsed)
        assertEquals(0, enMiss.unit(1)!!.ap)
    }

    @Test
    fun `tir calibre applique plus 25 sur un relais puis se consume`() {
        val r = relay(id = 50, x = 8, y = 1, hp = 20)
        val p = mkUnit(1, Team.PLAYER, 1, 1, weapon = wpn(dmg = 4, range = 10), ap = 2)
        // Distance 7, portée optimale 6 : 80 - 3 = 77 % sans visée stable.
        val missSeed = findSeed { s ->
            val en = engine(listOf(p.copy()), objective = ObjectiveType.SABOTAGE, objectives = listOf(r), seed = s)
            en.shootObjective(1, 50)
            en.state.objectives.first { it.id == 50 }.hp == 20
        }
        val normal = engine(listOf(p.copy()), objective = ObjectiveType.SABOTAGE, objectives = listOf(r), seed = missSeed)
        assertTrue(normal.shootObjective(1, 50).success)
        assertEquals(20, normal.state.objectives.first { it.id == 50 }.hp)
        assertTrue(normal.state.log.any { it.contains("77% de chances") })

        // Même graine : +25 fait passer le même jet à 95 %, puis le bonus est consommé.
        val steady = p.copy(steadyAim = true)
        val e = engine(listOf(steady), objective = ObjectiveType.SABOTAGE, objectives = listOf(r), seed = missSeed)
        assertTrue(e.shootObjective(1, 50).success)
        assertTrue(e.state.objectives.first { it.id == 50 }.hp < 20)
        assertFalse(e.unit(1)!!.steadyAim)
        val event = e.consumeShotEvents().single()
        assertTrue(event.hit)
        assertTrue(event.objective)
        assertTrue(e.consumeShotEvents().isEmpty())

        // Le calcul exact est également visible sur un tir raté : 77 + 25 = 95 %.
        val steadyMissSeed = findSeed { s ->
            val en = engine(
                listOf(p.copy(steadyAim = true)),
                objective = ObjectiveType.SABOTAGE,
                objectives = listOf(r),
                seed = s
            )
            en.shootObjective(1, 50)
            en.state.objectives.first { it.id == 50 }.hp == 20 &&
                en.state.log.any { it.contains("95% de chances") }
        }
        val eSteadyMiss = engine(
            listOf(p.copy(steadyAim = true)),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(r),
            seed = steadyMissSeed
        )
        assertTrue(eSteadyMiss.shootObjective(1, 50).success)
        assertTrue(eSteadyMiss.state.log.any { it.contains("95% de chances") })
        assertFalse(eSteadyMiss.unit(1)!!.steadyAim)
    }

    @Test
    fun `shootObjective refuse les cibles invalides`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, weapon = wpn(dmg = 4, range = 8), ap = 2)
        val r = relay(id = 50, x = 4, y = 1, hp = 6)
        val wallRelay = relay(id = 51, x = 5, y = 1, hp = 6)
        val farRelay = relay(id = 52, x = 11, y = 4, hp = 6)
        val map = wallMap(walls = listOf(Pos(3, 1)))
        val e = engine(
            listOf(p),
            map = map,
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(r, wallRelay, farRelay)
        )
        val before = snapshot(e)
        assertFalse(e.shootObjective(1, 51).success) // pas de ligne de vue
        assertFalse(e.shootObjective(1, 52).success) // hors portée
        assertFalse(e.shootObjective(1, 99).success) // inconnu
        assertEquals(before, snapshot(e))

        // Relais déjà détruit.
        e.state.objectives[0].destroyed = true
        val afterDestroyed = snapshot(e)
        assertFalse(e.shootObjective(1, 50).success)
        assertEquals(afterDestroyed, snapshot(e))

        // Le tir déjà utilisé est refusé.
        val r2 = relay(id = 50, x = 2, y = 1, hp = 6)
        val e2 = engine(listOf(p.copy()), objective = ObjectiveType.SABOTAGE, objectives = listOf(r2))
        e2.unit(1)!!.shootUsed = true
        val b2 = snapshot(e2)
        assertFalse(e2.shootObjective(1, 50).success)
        assertEquals(b2, snapshot(e2))

        // Phase ennemie : refusé.
        val e3 = engine(listOf(p.copy()), objective = ObjectiveType.SABOTAGE, objectives = listOf(r2), phase = Phase.ENEMY)
        val b3 = snapshot(e3)
        assertFalse(e3.shootObjective(1, 50).success)
        assertEquals(b3, snapshot(e3))
    }

    // ---------------------------------------------------------------------------------------------
    // Postures
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `overwatch posture exige aucun tir et consomme l action`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, ap = 2, hidden = true, hunkered = true)
        val e = engine(listOf(p.copy(), mkUnit(2, Team.ENEMY, 8, 1, ap = 0, acted = true)))
        val res = e.overwatch(1)
        assertTrue(res.success)
        assertTrue(e.unit(1)!!.overwatch)
        assertEquals(0, e.unit(1)!!.ap)
        assertFalse(e.unit(1)!!.hidden)
        assertFalse(e.unit(1)!!.hunkered)

        // Déjà tiré : impossible.
        val p2 = mkUnit(1, Team.PLAYER, 1, 1, ap = 2, shootUsed = true)
        val e2 = engine(listOf(p2, mkUnit(2, Team.ENEMY, 8, 1, ap = 0, acted = true)))
        val before = snapshot(e2)
        assertFalse(e2.overwatch(1).success)
        assertEquals(before, snapshot(e2))

        // Mauvais camp / mort.
        assertFalse(e.overwatch(2).success)
        e.unit(1)!!.alive = false
        e.unit(1)!!.ap = 2
        assertFalse(e.overwatch(1).success)
    }

    @Test
    fun `hunker ajoute vingt de defense et leve les autres postures`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, ap = 2, hidden = true, overwatch = true)
        val enemy = mkUnit(2, Team.ENEMY, 3, 1, aim = 70, weapon = wpn(range = 10), ap = 0, acted = true)
        val e = engine(listOf(p, enemy))
        // L'ennemi vise le joueur : 70 % avant accroupissement.
        assertEquals(70, e.hitChance(2, 1))
        assertTrue(e.hunker(1).success)
        assertTrue(e.unit(1)!!.hunkered)
        assertEquals(0, e.unit(1)!!.ap)
        assertFalse(e.unit(1)!!.hidden)
        assertFalse(e.unit(1)!!.overwatch)
        assertEquals(50, e.hitChance(2, 1))
    }

    @Test
    fun `hide exige absence d ennemi en vue a huit cases ou moins`() {
        // Ennemi à 8 cases avec ligne de vue : refusé.
        val p = mkUnit(1, Team.PLAYER, 1, 1, ap = 2, hunkered = true)
        val eSpotted = engine(listOf(p.copy(), mkUnit(2, Team.ENEMY, 9, 1, ap = 0, acted = true)))
        val spottedBefore = snapshot(eSpotted)
        assertFalse(eSpotted.hide(1).success)
        assertEquals(spottedBefore, snapshot(eSpotted))

        // Ennemi à 9 cases : autorisé.
        val eFar = engine(listOf(p.copy(), mkUnit(2, Team.ENEMY, 10, 1, ap = 0, acted = true)))
        assertTrue(eFar.hide(1).success)
        assertTrue(eFar.unit(1)!!.hidden)
        assertEquals(0, eFar.unit(1)!!.ap)
        assertFalse(eFar.unit(1)!!.hunkered)
        assertFalse(eFar.unit(1)!!.overwatch)

        // Ennemi proche mais sans ligne de vue (mur) : autorisé.
        val map = wallMap(walls = listOf(Pos(3, 0), Pos(3, 1), Pos(3, 2), Pos(3, 3)))
        val eWall = engine(listOf(p.copy(), mkUnit(2, Team.ENEMY, 5, 1, ap = 0, acted = true)), map = map)
        assertTrue(eWall.hide(1).success)
        assertTrue(eWall.unit(1)!!.hidden)

        // Ennemi mort : non bloquant.
        val eDead = engine(listOf(p.copy(), mkUnit(2, Team.ENEMY, 2, 1, alive = false, hp = 0, ap = 0, acted = true)))
        assertTrue(eDead.hide(1).success)
    }

    // ---------------------------------------------------------------------------------------------
    // Capacités
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `grenade frag blesse toutes les unites du rayon sauf le lanceur avec armure reduite`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.FRAG_GRENADE, charges = 1)
        val eCenter = mkUnit(2, Team.ENEMY, 5, 1, hp = 10)
        val eAdjacent = mkUnit(3, Team.ENEMY, 6, 1, hp = 10)
        val eOutside = mkUnit(4, Team.ENEMY, 7, 1, hp = 10)
        val ally = mkUnit(5, Team.PLAYER, 5, 2, hp = 10)
        val eArmored = mkUnit(6, Team.ENEMY, 4, 1, hp = 10, armor = 2)
        val e = engine(listOf(p, eCenter, eAdjacent, eOutside, ally, eArmored))

        val res = e.useAbility(1, Pos(5, 1))
        assertTrue(res.success)
        assertEquals(6, e.unit(2)!!.hp) // 4 dégâts, armure 0
        assertEquals(6, e.unit(3)!!.hp) // dans le rayon 1
        assertEquals(10, e.unit(4)!!.hp) // hors rayon (distance 2)
        assertEquals(6, e.unit(5)!!.hp) // allié dans le rayon : friendly fire comme un baril
        assertEquals(7, e.unit(6)!!.hp) // armure 2 réduite à 1 -> 4 - 1 = 3 dégâts
        assertEquals(10, e.unit(1)!!.hp) // le lanceur est la seule unité épargnée
        assertEquals(0, e.unit(1)!!.ap)
        assertEquals(0, e.unit(1)!!.abilityCharges)
        assertTrue(e.unit(1)!!.acted)

        // Un ennemi tué par la grenade crédite l'utilisateur.
        val fragile = mkUnit(2, Team.ENEMY, 5, 1, hp = 3)
        val eKill = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.FRAG_GRENADE, charges = 1, cls = UnitClass.ASSAULT),
                fragile
            )
        )
        assertTrue(eKill.useAbility(1, Pos(5, 1)).success)
        assertFalse(eKill.unit(2)!!.alive)
        assertEquals(1, eKill.unit(1)!!.kills)
        assertEquals(1, eKill.reports().single().kills)

        // Un allié tué par la grenade n'est jamais crédité au lanceur.
        val allyFragile = mkUnit(5, Team.PLAYER, 5, 2, hp = 3, maxHp = 10)
        val eFriendlyKill = engine(
            listOf(
                mkUnit(
                    1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.FRAG_GRENADE,
                    charges = 1, cls = UnitClass.ASSAULT
                ),
                allyFragile
            )
        )
        assertTrue(eFriendlyKill.useAbility(1, Pos(5, 1)).success)
        assertFalse(eFriendlyKill.unit(5)!!.alive)
        assertEquals(0, eFriendlyKill.unit(1)!!.kills)
        assertEquals(0, eFriendlyKill.reports().single { it.rosterId == null }.kills)
        assertEquals(1, eFriendlyKill.state.log.count { it.contains("Joueur5 est abattu par l'explosion") })
    }

    @Test
    fun `grenade frag respecte portee 5 doctrine et ne demande pas de ligne de vue`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.FRAG_GRENADE, charges = 1)

        // Distance 6 : refusé sans mutation.
        val eFar = engine(listOf(p.copy(), mkUnit(2, Team.ENEMY, 7, 1, hp = 10)))
        val before = snapshot(eFar)
        assertFalse(eFar.useAbility(1, Pos(7, 1)).success)
        assertEquals(before, snapshot(eFar))

        // Hors carte : refusé.
        assertFalse(eFar.useAbility(1, Pos(30, 30)).success)
        assertEquals(before, snapshot(eFar))

        // Mur entre l'utilisateur et la cible : la grenade passe quand même (pas de ligne de vue requise).
        val map = wallMap(walls = listOf(Pos(3, 0), Pos(3, 1), Pos(3, 2)))
        val eWall = engine(listOf(p.copy(), mkUnit(2, Team.ENEMY, 5, 1, hp = 10)), map = map)
        assertEquals(0, eWall.hitChance(1, 2))
        assertTrue(eWall.useAbility(1, Pos(5, 1)).success)
        assertEquals(6, eWall.unit(2)!!.hp)

        // Doctrine : rayon +1 et dégâts +1.
        val near = mkUnit(2, Team.ENEMY, 7, 1, hp = 10) // distance 2 du centre (5,1)
        val far = mkUnit(3, Team.ENEMY, 8, 1, hp = 10) // distance 3
        val armored = mkUnit(4, Team.ENEMY, 5, 1, hp = 10, armor = 1)
        val eDoc = engine(
            listOf(p.copy(), near, far, armored),
            doctrine = SquadBonuses(grenadeRadiusBonus = 1, grenadeDamageBonus = 1)
        )
        assertTrue(eDoc.useAbility(1, Pos(5, 1)).success)
        assertEquals(5, eDoc.unit(2)!!.hp) // 5 dégâts
        assertEquals(10, eDoc.unit(3)!!.hp) // hors rayon 2
        assertEquals(5, eDoc.unit(4)!!.hp) // armure 1 réduite à 0 -> 5 dégâts
    }

    @Test
    fun `grenade frag endommage le decor et les relais de la zone`() {
        val map = mapWith(
            placements = mapOf(
                Pos(4, 1) to Tile.destructible(TileType.HALF_COVER, 8),
                Pos(5, 2) to Tile.destructible(TileType.HALF_COVER, 4),
                Pos(7, 1) to Tile.destructible(TileType.HALF_COVER, 5),
                Pos(2, 6) to Tile(TileType.WALL)
            )
        )
        val p = mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.FRAG_GRENADE, charges = 1)
        val r1 = relay(id = 50, x = 6, y = 1, hp = 4)
        val r2 = relay(id = 51, x = 5, y = 0, hp = 10)
        val e = engine(listOf(p), map = map, objective = ObjectiveType.SABOTAGE, objectives = listOf(r1, r2))
        assertTrue(e.useAbility(1, Pos(5, 1)).success)

        assertEquals(4, e.state.map.get(Pos(4, 1)).hp) // 8 - 4
        assertEquals(TileType.HALF_COVER, e.state.map.get(Pos(4, 1)).type)
        assertEquals(TileType.RUBBLE, e.state.map.get(Pos(5, 2)).type) // 4 - 4 détruit
        assertEquals(5, e.state.map.get(Pos(7, 1)).hp) // hors rayon
        val o1 = e.state.objectives.first { it.id == 50 }
        val o2 = e.state.objectives.first { it.id == 51 }
        assertTrue(o1.destroyed)
        assertEquals(6, o2.hp)
        assertFalse(o2.destroyed)
        assertEquals(Phase.PLAYER, e.state.phase) // pas encore tous les relais détruits
    }

    @Test
    fun `grenade ennemie garde rayon un et quatre degats sous doctrine surchargee`() {
        val caster = mkUnit(
            1, Team.ENEMY, 1, 1, ap = 2,
            ability = AbilityType.FRAG_GRENADE, charges = 1
        )
        val center = mkUnit(2, Team.PLAYER, 5, 1, hp = 10)
        val adjacent = mkUnit(3, Team.PLAYER, 6, 1, hp = 10, armor = 1)
        val outside = mkUnit(4, Team.PLAYER, 7, 1, hp = 10)
        val e = engine(
            listOf(caster, center, adjacent, outside),
            doctrine = SquadBonuses(grenadeRadiusBonus = 3, grenadeDamageBonus = 5),
            phase = Phase.ENEMY
        )

        assertTrue(e.useAbility(1, Pos(5, 1)).success)

        assertEquals(6, e.unit(2)!!.hp) // 4 dégâts, sans bonus de doctrine
        assertEquals(6, e.unit(3)!!.hp) // armure 1 réduite à 0, 4 dégâts
        assertEquals(10, e.unit(4)!!.hp) // hors rayon 1
        assertEquals(0, e.unit(1)!!.abilityCharges)
        assertEquals(0, e.unit(1)!!.ap)
    }

    @Test
    fun `grenade joueur transmet ses degats de doctrine au decor et aux relais`() {
        val map = mapWith(
            placements = mapOf(Pos(4, 1) to Tile.destructible(TileType.HALF_COVER, 10))
        )
        val p = mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.FRAG_GRENADE, charges = 1)
        val relay = relay(id = 50, x = 5, y = 2, hp = 10)
        val e = engine(
            listOf(p),
            map = map,
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(relay),
            doctrine = SquadBonuses(grenadeDamageBonus = 1)
        )

        assertTrue(e.useAbility(1, Pos(5, 1)).success)

        assertEquals(5, e.state.map.get(Pos(4, 1)).hp) // 4 + 1 de doctrine
        assertEquals(5, e.state.objectives.single().hp)
        assertFalse(e.state.objectives.single().destroyed)
    }

    @Test
    fun `barils explosifs en chaine blessent unites tuiles et relais sans credit de kill`() {
        val map = mapWith(
            placements = mapOf(
                Pos(3, 3) to Tile.destructible(TileType.EXPLOSIVE, 4), // A
                Pos(3, 5) to Tile.destructible(TileType.EXPLOSIVE, 3), // B
                Pos(5, 5) to Tile.destructible(TileType.EXPLOSIVE, 3), // C
                Pos(7, 5) to Tile.destructible(TileType.HALF_COVER, 3) // T
            )
        )
        val caster = mkUnit(1, Team.PLAYER, 1, 1, hp = 10, ap = 2, ability = AbilityType.FRAG_GRENADE, charges = 1)
        val w = mkUnit(2, Team.ENEMY, 3, 1, hp = 10, armor = 2) // seulement dans le souffle de A
        val u = mkUnit(3, Team.ENEMY, 6, 6, hp = 10, armor = 0) // seulement dans le souffle de C
        val v = mkUnit(4, Team.ENEMY, 4, 4, hp = 20, armor = 2) // grenade + souffles A, B et C
        val k = mkUnit(5, Team.ENEMY, 5, 3, hp = 3, armor = 0) // tué par le souffle de A
        val r = relay(id = 50, x = 7, y = 3, hp = 5) // souffle de C
        val e = engine(listOf(caster, w, u, v, k), map = map, objective = ObjectiveType.SABOTAGE, objectives = listOf(r))

        assertTrue(e.useAbility(1, Pos(3, 3)).success)

        // Les trois barils sont détruits en chaîne.
        assertEquals(TileType.RUBBLE, e.state.map.get(Pos(3, 3)).type)
        assertEquals(TileType.RUBBLE, e.state.map.get(Pos(3, 5)).type)
        assertEquals(TileType.RUBBLE, e.state.map.get(Pos(5, 5)).type)

        // p : souffle de A uniquement -> 4 dégâts (armure 0).
        assertEquals(6, e.unit(1)!!.hp)
        // W : armure 2 -> 4 - 2/2 = 3 dégâts.
        assertEquals(7, e.unit(2)!!.hp)
        // U : armure 0 -> 4 dégâts.
        assertEquals(6, e.unit(3)!!.hp)
        // V : grenade 4 - (2-1) = 3, puis 3 souffles à 4 - 1 = 3 chacun -> 20 - 12 = 8.
        assertEquals(8, e.unit(4)!!.hp)
        // K tué par le souffle, sans crédit de kill pour le lanceur.
        assertFalse(e.unit(5)!!.alive)
        assertEquals(0, e.unit(1)!!.kills)

        // Tuile T et relais R dans le souffle de C (rayon 2).
        assertEquals(TileType.RUBBLE, e.state.map.get(Pos(7, 5)).type)
        val rel = e.state.objectives.first { it.id == 50 }
        assertEquals(2, rel.hp)
        assertFalse(rel.destroyed)
        assertTrue(e.state.log.any { it.contains("explose") })
    }

    @Test
    fun `chaine d explosions limitee en profondeur`() {
        val w = 44
        val h = 4
        val placements = HashMap<Pos, Tile>()
        val barrels = (0 until 20).map { Pos(1 + 2 * it, 1) }
        for ((i, pos) in barrels.withIndex()) {
            placements[pos] = Tile.destructible(TileType.EXPLOSIVE, if (i == 0) 4 else 3)
        }
        val map = mapWith(w, h, placements)
        val e = engine(listOf(mkUnit(1, Team.PLAYER, 0, 0)), map = map, objective = ObjectiveType.SURVIVE)

        assertTrue(e.damageTile(barrels[0], 4))
        // Barils 0 à 10 détruits, baril 11 intact (garde-fou de profondeur).
        for (i in 0..10) {
            assertEquals("baril $i", TileType.RUBBLE, e.state.map.get(barrels[i]).type)
        }
        assertEquals(TileType.EXPLOSIVE, e.state.map.get(barrels[11]).type)
        assertEquals(3, e.state.map.get(barrels[11]).hp)
        assertEquals(TileType.EXPLOSIVE, e.state.map.get(barrels[12]).type)
    }

    @Test
    fun `damageTile ignore les sols et detruit les tuiles destructibles`() {
        val map = mapWith(placements = mapOf(Pos(3, 1) to Tile.destructible(TileType.HALF_COVER, 5)))
        val e = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1)), map = map)
        assertFalse(e.damageTile(Pos(2, 1), 3)) // sol
        assertEquals(TileType.FLOOR, e.state.map.get(Pos(2, 1)).type)
        assertFalse(e.damageTile(Pos(30, 30), 3)) // hors carte
        assertTrue(e.damageTile(Pos(3, 1), 2))
        assertEquals(3, e.state.map.get(Pos(3, 1)).hp)
        assertTrue(e.damageTile(Pos(3, 1), 3))
        assertEquals(TileType.RUBBLE, e.state.map.get(Pos(3, 1)).type)
        assertEquals(0, e.state.map.get(Pos(3, 1)).hp)
    }

    @Test
    fun `tir calibre accorde plus 25 au prochain tir puis se consume`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, aim = 60, ap = 2, ability = AbilityType.STEADY_AIM, charges = 1)
        val t = mkUnit(2, Team.ENEMY, 4, 1, hp = 10)
        val e = engine(listOf(p.copy(), t.copy()))
        assertEquals(60, e.hitChance(1, 2))
        assertTrue(e.useAbility(1, Pos(4, 1)).success)
        assertTrue(e.unit(1)!!.steadyAim)
        assertEquals(0, e.unit(1)!!.abilityCharges)
        assertEquals(0, e.unit(1)!!.ap)
        assertEquals(85, e.hitChance(1, 2))
        // Action terminée : impossible de réutiliser la capacité sans nouveau tour.
        assertFalse(e.useAbility(1, Pos(4, 1)).success)

        // Après un tir réussi, le bonus est consommé.
        val hitSeed = findSeed { s ->
            val en = engine(listOf(p.copy(), t.copy()), seed = s)
            en.useAbility(1, Pos(4, 1))
            en.unit(1)!!.ap = 2
            en.shoot(1, 2).success && en.unit(2)!!.hp == 6
        }
        val eHit = engine(listOf(p.copy(), t.copy()), seed = hitSeed)
        assertTrue(eHit.useAbility(1, Pos(4, 1)).success)
        eHit.unit(1)!!.ap = 2
        assertTrue(eHit.shoot(1, 2).success)
        assertEquals(6, eHit.unit(2)!!.hp)
        assertFalse(eHit.unit(1)!!.steadyAim)

        // Après un tir raté aussi.
        val missSeed = findSeed { s ->
            val en = engine(listOf(p.copy(), t.copy()), seed = s)
            en.useAbility(1, Pos(4, 1))
            en.unit(1)!!.ap = 2
            en.shoot(1, 2).success && en.unit(2)!!.hp == 10
        }
        val eMiss = engine(listOf(p.copy(), t.copy()), seed = missSeed)
        assertTrue(eMiss.useAbility(1, Pos(4, 1)).success)
        eMiss.unit(1)!!.ap = 2
        assertTrue(eMiss.shoot(1, 2).success)
        assertEquals(10, eMiss.unit(2)!!.hp)
        assertFalse(eMiss.unit(1)!!.steadyAim)
    }

    @Test
    fun `nano reparation soigne un allie a portee avec bonus et refuse les cibles invalides`() {
        val doc = SquadBonuses(repairBonus = 2)
        val p = mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.NANO_REPAIR, charges = 1)
        val ally = mkUnit(2, Team.PLAYER, 7, 1, hp = 3, maxHp = 10)
        val enemy = mkUnit(3, Team.ENEMY, 8, 1, hp = 5)
        val e = engine(listOf(p, ally, enemy), doctrine = doc)
        // Distance 6 : 5 + 2 = 7 PV rendus, plafonné au maximum.
        assertTrue(e.useAbility(1, Pos(7, 1)).success)
        assertEquals(10, e.unit(2)!!.hp)
        assertEquals(0, e.unit(1)!!.ap)
        assertEquals(0, e.unit(1)!!.abilityCharges)

        // Plafond au maximum de PV.
        val eCap = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.NANO_REPAIR, charges = 1),
                mkUnit(2, Team.PLAYER, 3, 1, hp = 10, maxHp = 12)
            ),
            doctrine = SquadBonuses(repairBonus = 10)
        )
        assertTrue(eCap.useAbility(1, Pos(3, 1)).success)
        assertEquals(12, eCap.unit(2)!!.hp)

        // Hors portée (7 cases).
        val eFar = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.NANO_REPAIR, charges = 1),
                mkUnit(2, Team.PLAYER, 8, 1, hp = 3)
            )
        )
        val farBefore = snapshot(eFar)
        assertFalse(eFar.useAbility(1, Pos(8, 1)).success)
        assertEquals(farBefore, snapshot(eFar))

        // Allié déjà au maximum : refus explicite sans consommer charge ni PA.
        val eFull = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.NANO_REPAIR, charges = 1),
                mkUnit(2, Team.PLAYER, 3, 1, hp = 10, maxHp = 10)
            )
        )
        val fullBefore = snapshot(eFull)
        val fullResult = eFull.useAbility(1, Pos(3, 1))
        assertFalse(fullResult.success)
        assertTrue(fullResult.message.contains("maximum"))
        assertEquals(fullBefore, snapshot(eFull))
        assertEquals(1, eFull.unit(1)!!.abilityCharges)
        assertEquals(2, eFull.unit(1)!!.ap)
        assertEquals(10, eFull.unit(2)!!.hp)

        // Soi-même, ennemi, case vide, allié mort : refusés sans mutation.
        val eSelf = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.NANO_REPAIR, charges = 1)))
        assertFalse(eSelf.useAbility(1, Pos(1, 1)).success)
        assertEquals(1, eSelf.unit(1)!!.abilityCharges)
        assertEquals(2, eSelf.unit(1)!!.ap)

        val eEnemy = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.NANO_REPAIR, charges = 1),
                mkUnit(2, Team.ENEMY, 3, 1, hp = 3)
            )
        )
        assertFalse(eEnemy.useAbility(1, Pos(3, 1)).success)
        assertEquals(3, eEnemy.unit(2)!!.hp)

        val eEmpty = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.NANO_REPAIR, charges = 1)))
        assertFalse(eEmpty.useAbility(1, Pos(3, 1)).success)
        assertEquals(1, eEmpty.unit(1)!!.abilityCharges)

        val eDead = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.NANO_REPAIR, charges = 1),
                mkUnit(2, Team.PLAYER, 3, 1, hp = 0, alive = false)
            )
        )
        assertFalse(eDead.useAbility(1, Pos(3, 1)).success)
    }

    @Test
    fun `marquage revele la cible et accorde plus 20 de visee a l escouade`() {
        fun freshScout() = mkUnit(
            1, Team.PLAYER, 1, 1, aim = 50, ap = 2,
            ability = AbilityType.MARK_TARGET, charges = 1, weapon = wpn(range = 12)
        )
        val scout = freshScout()
        val target = mkUnit(2, Team.ENEMY, 10, 1, hp = 10, hidden = true) // distance 9
        val doc = SquadBonuses(markBonus = 5)
        val e = engine(listOf(scout, target), doctrine = doc)
        // Cachée au-delà de 2 cases : inciblable avant marquage.
        assertEquals(0, e.hitChance(1, 2))
        // Distance 9, optimal 7 -> pénalité 6 -> 44 % une fois révélée et marquée : 44 + 20 + 5 = 69.
        assertTrue(e.useAbility(1, Pos(10, 1)).success)
        val marked = e.unit(2)!!
        assertFalse(marked.hidden)
        assertEquals(2, marked.markedRounds)
        assertEquals(0, e.unit(1)!!.ap)
        assertEquals(0, e.unit(1)!!.abilityCharges)
        assertEquals(69, e.hitChance(1, 2))

        // Un attaquant ennemi ne reçoit pas le bonus de doctrine.
        val enemyGunner = mkUnit(3, Team.ENEMY, 11, 1, aim = 50, weapon = wpn(range = 12))
        val markedPlayer = mkUnit(2, Team.PLAYER, 9, 1, markedRounds = 2)
        val eEnemy = engine(
            listOf(markedPlayer, enemyGunner),
            doctrine = doc,
            phase = Phase.ENEMY
        )
        assertEquals(70, eEnemy.hitChance(3, 2))

        // Hors portée (10 > 9).
        val farTarget = mkUnit(2, Team.ENEMY, 11, 1)
        val eFar = engine(listOf(freshScout(), farTarget))
        val farBefore = snapshot(eFar)
        assertFalse(eFar.useAbility(1, Pos(11, 1)).success)
        assertEquals(farBefore, snapshot(eFar))

        // Sans ligne de vue.
        val map = wallMap(walls = listOf(Pos(3, 0), Pos(3, 1), Pos(3, 2)))
        val eWall = engine(listOf(freshScout(), mkUnit(2, Team.ENEMY, 5, 1)), map = map)
        assertFalse(eWall.useAbility(1, Pos(5, 1)).success)
        assertEquals(0, eWall.unit(2)!!.markedRounds)

        // Allié ou case vide : refusés.
        val eAlly = engine(listOf(freshScout(), mkUnit(2, Team.PLAYER, 3, 1)))
        assertFalse(eAlly.useAbility(1, Pos(3, 1)).success)
        val eEmpty = engine(listOf(freshScout()))
        assertFalse(eEmpty.useAbility(1, Pos(3, 1)).success)
        assertEquals(1, eEmpty.unit(1)!!.abilityCharges)
    }

    @Test
    fun `capacite exige des charges et une capacite`() {
        val noCharge = mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.STEADY_AIM, charges = 0)
        val noAbility = mkUnit(2, Team.PLAYER, 1, 2, ap = 2, ability = null, charges = 0)
        val e = engine(listOf(noCharge, noAbility))
        val before = snapshot(e)
        assertFalse(e.useAbility(1, Pos(4, 1)).success)
        assertFalse(e.useAbility(2, Pos(4, 1)).success)
        assertEquals(before, snapshot(e))

        // Phase ennemie : un joueur ne peut pas utiliser de capacité.
        val withCharge = mkUnit(1, Team.PLAYER, 1, 1, ap = 2, ability = AbilityType.FRAG_GRENADE, charges = 1)
        val ePhase = engine(listOf(withCharge), phase = Phase.ENEMY)
        val phaseBefore = snapshot(ePhase)
        assertFalse(ePhase.useAbility(1, Pos(2, 1)).success)
        assertEquals(phaseBefore, snapshot(ePhase))
    }

    // ---------------------------------------------------------------------------------------------
    // Interaction
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `interact pirate un terminal adjacent ou sabote un relais`() {
        // Terminal adjacent.
        val term = terminal(id = 60, x = 2, y = 1)
        val p = mkUnit(1, Team.PLAYER, 1, 1, ap = 2, hidden = true, cls = UnitClass.TECHNICIAN)
        val e = engine(listOf(p), objective = ObjectiveType.EXTRACTION, objectives = listOf(term), extraction = listOf(Pos(1, 1)))
        val res = e.interact(1)
        assertTrue(res.success)
        assertTrue(e.state.objectives.first { it.id == 60 }.hacked)
        assertEquals(0, e.unit(1)!!.ap)
        assertFalse(e.unit(1)!!.hidden)
        // Terminal piraté + seul survivant dans la zone d'extraction => victoire.
        assertEquals(Phase.VICTORY, e.state.phase)

        // Relais : 5 dégâts par interaction.
        val r = relay(id = 50, x = 2, y = 1, hp = 10)
        val pA = mkUnit(1, Team.PLAYER, 1, 1, ap = 2)
        val pB = mkUnit(2, Team.PLAYER, 2, 2, ap = 2)
        val eRelay = engine(listOf(pA, pB), objective = ObjectiveType.SABOTAGE, objectives = listOf(r))
        assertTrue(eRelay.interact(1).success)
        assertEquals(5, eRelay.state.objectives.first { it.id == 50 }.hp)
        assertFalse(eRelay.state.objectives.first { it.id == 50 }.destroyed)
        assertEquals(0, eRelay.unit(1)!!.ap)
        // Le second sabotage détruit le relais et déclenche la victoire SABOTAGE.
        assertTrue(eRelay.interact(2).success)
        assertTrue(eRelay.state.objectives.first { it.id == 50 }.destroyed)
        assertEquals(Phase.VICTORY, eRelay.state.phase)

        // Terminal prioritaire sur un relais adjacent.
        val term2 = terminal(id = 61, x = 2, y = 1)
        val r2 = relay(id = 51, x = 1, y = 2, hp = 10)
        val ePrio = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1, ap = 2)), objective = ObjectiveType.SABOTAGE, objectives = listOf(term2, r2))
        assertTrue(ePrio.interact(1).success)
        assertTrue(ePrio.state.objectives.first { it.id == 61 }.hacked)
        assertEquals(10, ePrio.state.objectives.first { it.id == 51 }.hp)
    }

    @Test
    fun `interact refuse sans objectif adjacent`() {
        val r = relay(id = 50, x = 3, y = 1, hp = 10)
        val e = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1, ap = 2)), objective = ObjectiveType.SABOTAGE, objectives = listOf(r))
        val before = snapshot(e)
        assertFalse(e.interact(1).success) // distance 2
        assertEquals(before, snapshot(e))
        assertFalse(e.interact(99).success)
        // Relais déjà détruit : plus d'interaction possible.
        e.state.objectives[0].destroyed = true
        e.unit(1)!!.x = 2
        val after = snapshot(e)
        assertFalse(e.interact(1).success)
        assertEquals(after, snapshot(e))
        // Phase ennemie : refusé.
        e.state.phase = Phase.ENEMY
        assertFalse(e.interact(1).success)
    }

    @Test
    fun `interactionTarget expose le terminal prioritaire puis le relais actif a portee`() {
        // Terminal adjacent (diagonale incluse) : cible tant qu'il n'est pas piraté.
        val term = terminal(id = 60, x = 2, y = 2)
        val p = mkUnit(1, Team.PLAYER, 2, 1, ap = 2)
        val e = engine(listOf(p), objective = ObjectiveType.EXTRACTION, objectives = listOf(term), extraction = listOf(Pos(2, 1)))
        assertEquals(60, e.interactionTarget(1)?.id)
        assertTrue(e.interact(1).success)
        assertNull(e.interactionTarget(1))
        // Un terminal déjà piraté n'est plus une cible d'interaction.
        val hackedOnly = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1, ap = 2)), objective = ObjectiveType.EXTRACTION, objectives = listOf(term.copy(hacked = true)), extraction = listOf(Pos(1, 1)))
        assertNull(hackedOnly.interactionTarget(1))
        val before = snapshot(hackedOnly)
        assertFalse(hackedOnly.interact(1).success)
        assertEquals(before, snapshot(hackedOnly))

        // Relais actif adjacent : cible jusqu'à sa destruction (5 PV par sabotage au corps-à-corps).
        val r = relay(id = 50, x = 2, y = 1, hp = 10)
        val pA = mkUnit(1, Team.PLAYER, 1, 1, ap = 2)
        val pB = mkUnit(2, Team.PLAYER, 1, 2, ap = 2)
        val eRelay = engine(listOf(pA, pB), objective = ObjectiveType.SABOTAGE, objectives = listOf(r))
        assertEquals(50, eRelay.interactionTarget(1)?.id)
        assertEquals(50, eRelay.interactionTarget(2)?.id)
        assertTrue(eRelay.interact(1).success)
        assertEquals(50, eRelay.interactionTarget(2)?.id)
        assertTrue(eRelay.interact(2).success)
        assertNull(eRelay.interactionTarget(1))
        assertNull(eRelay.interactionTarget(2))

        // Terminal prioritaire sur un relais adjacent.
        val ePrio = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1, ap = 2)),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(terminal(id = 61, x = 2, y = 1), relay(id = 51, x = 1, y = 2, hp = 10))
        )
        assertEquals(61, ePrio.interactionTarget(1)?.id)

        // Hors portée (distance 2), unité absente ou hors de combat : aucune cible.
        val eFar = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1, ap = 2), mkUnit(2, Team.PLAYER, 2, 1, ap = 0, alive = false, hp = 0)),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(relay(id = 52, x = 3, y = 1, hp = 10), terminal(id = 62, x = 7, y = 7))
        )
        assertNull(eFar.interactionTarget(1))
        assertNull(eFar.interactionTarget(2))
        assertNull(eFar.interactionTarget(99))
        // La phase et les PA n'influencent pas la cible : les gardes restent dans interact().
        val ePhase = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1, ap = 0)), objective = ObjectiveType.SABOTAGE, objectives = listOf(relay(id = 53, x = 2, y = 1, hp = 10)), phase = Phase.ENEMY)
        assertEquals(53, ePhase.interactionTarget(1)?.id)
        assertFalse(ePhase.interact(1).success)
    }

    @Test
    fun `interact hostile est refuse sans modifier le relais adjacent`() {
        val enemy = mkUnit(2, Team.ENEMY, 2, 1, ap = 2)
        val player = mkUnit(1, Team.PLAYER, 8, 8)
        val r = relay(id = 50, x = 1, y = 1, hp = 10)
        val e = engine(
            listOf(player, enemy),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(r),
            phase = Phase.ENEMY
        )
        val before = snapshot(e)

        val result = e.interact(2)

        assertFalse(result.success)
        assertTrue(result.message.contains("Seuls les opérateurs"))
        assertEquals(before, snapshot(e))
        assertEquals(10, e.state.objectives.single().hp)
        assertEquals(2, e.unit(2)!!.ap)
    }

    // ---------------------------------------------------------------------------------------------
    // Tours et IA
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `endPlayerTurn passe en phase ennemie reinitialise les ennemis et decremente les marques`() {
        val p1 = mkUnit(1, Team.PLAYER, 1, 1)
        val pRevealed = mkUnit(2, Team.PLAYER, 5, 1, hidden = true)
        val pStaysHidden = mkUnit(5, Team.PLAYER, 4, 1, hidden = true)
        val e3 = mkUnit(
            3, Team.ENEMY, 8, 1, ap = 0, acted = true, shootUsed = true,
            overwatch = true, hunkered = true, markedRounds = 0
        )
        val e4 = mkUnit(4, Team.ENEMY, 10, 2, ap = 0, acted = true, markedRounds = 2)
        val e = engine(
            listOf(p1, pRevealed, e3, e4, pStaysHidden),
            objective = ObjectiveType.SURVIVE,
            surviveRounds = 5
        )

        val res = e.endPlayerTurn()
        assertTrue(res.success)
        assertEquals(Phase.ENEMY, e.state.phase)
        assertEquals(2, e.unit(3)!!.ap)
        assertFalse(e.unit(3)!!.acted)
        assertFalse(e.unit(3)!!.shootUsed)
        assertFalse(e.unit(3)!!.overwatch)
        assertFalse(e.unit(3)!!.hunkered)
        assertEquals(1, e.unit(4)!!.markedRounds)
        assertEquals(2, e.unit(4)!!.ap)
        // Joueur caché à 3 cases avec ligne de vue révélé, celui à 4 cases reste caché.
        assertFalse(e.unit(2)!!.hidden)
        assertTrue(e.unit(5)!!.hidden)

        // Impossible de finir le tour joueur deux fois.
        val before = snapshot(e)
        assertFalse(e.endPlayerTurn().success)
        assertEquals(before, snapshot(e))
    }

    @Test
    fun `endPlayerTurn saute le tour ennemi sans hostile vivant`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, ap = 1, acted = true, shootUsed = true, overwatch = true, hunkered = true)
        val deadEnemy = mkUnit(2, Team.ENEMY, 8, 1, alive = false, hp = 0, ap = 0, acted = true)
        val e = engine(listOf(p, deadEnemy), objective = ObjectiveType.SURVIVE, surviveRounds = 3)
        val res = e.endPlayerTurn()
        assertTrue(res.success)
        // Tour ennemi passé : retour direct au tour joueur 2.
        assertEquals(2, e.state.round)
        assertEquals(Phase.PLAYER, e.state.phase)
        assertEquals(2, e.unit(1)!!.ap)
        assertFalse(e.unit(1)!!.acted)
        assertFalse(e.unit(1)!!.shootUsed)
        assertFalse(e.unit(1)!!.overwatch)
        assertFalse(e.unit(1)!!.hunkered)
        assertEquals(Phase.PLAYER, e.state.phase)
    }

    @Test
    fun `nextEnemy et runNextEnemyAction respectent le contrat IA`() {
        val p1 = mkUnit(1, Team.PLAYER, 1, 1)
        val p2 = mkUnit(2, Team.PLAYER, 2, 1)
        val e3 = mkUnit(3, Team.ENEMY, 8, 1, ap = 0, acted = true)
        val e4 = mkUnit(4, Team.ENEMY, 9, 1, ap = 0, acted = true)
        val e = engine(listOf(p1, p2, e3, e4))

        // En phase joueur : rien à faire pour l'IA.
        assertNull(e.nextEnemy())
        assertNull(e.runNextEnemyAction())

        p1.ap = 0
        p1.acted = true
        p1.shootUsed = true
        p1.overwatch = true
        p1.hunkered = true
        assertTrue(e.endPlayerTurn().success)
        assertEquals(Phase.ENEMY, e.state.phase)

        assertEquals(3, e.nextEnemy()!!.id)
        val r1 = e.runNextEnemyAction()
        assertNotNull(r1)
        assertTrue(r1!!.message.isNotBlank())
        // Quelle que soit l'action de l'IA, le moteur force acted=true et ap=0.
        assertTrue(e.unit(3)!!.acted)
        assertEquals(0, e.unit(3)!!.ap)
        assertEquals(Phase.ENEMY, e.state.phase)
        assertEquals(4, e.nextEnemy()!!.id)

        val r2 = e.runNextEnemyAction()
        assertNotNull(r2)
        assertTrue(r2!!.message.isNotBlank())
        assertTrue(e.unit(4)!!.acted)
        // Dernier ennemi joué : le tour ennemi se termine automatiquement.
        assertEquals(Phase.PLAYER, e.state.phase)
        assertEquals(2, e.state.round)
        assertEquals(2, e.unit(1)!!.ap)
        assertFalse(e.unit(1)!!.acted)
        assertFalse(e.unit(1)!!.shootUsed)
        assertFalse(e.unit(1)!!.overwatch)
        assertFalse(e.unit(1)!!.hunkered)
        assertNull(e.nextEnemy())
        assertNull(e.runNextEnemyAction())

        // Un ennemi mort ou déjà joué n'est plus sélectionné.
        e.state.phase = Phase.ENEMY
        e.unit(3)!!.acted = false
        e.unit(3)!!.alive = false
        assertNull(e.nextEnemy())
        // Phase ENEMY sans ennemi à jouer : le tour se clôt et retourne "Phase ennemi terminée".
        val endResult = e.runNextEnemyAction()
        assertNotNull(endResult)
        assertTrue(endResult!!.success)
        assertTrue(endResult.message.contains("Phase ennemi terminée"))
        assertEquals(Phase.PLAYER, e.state.phase)
        assertEquals(3, e.state.round)
    }

    @Test
    fun `resolveEnemyTurn boucle sur les ennemis puis finit le tour`() {
        val p1 = mkUnit(1, Team.PLAYER, 1, 1, hp = 40, markedRounds = 2, ap = 0, acted = true)
        val e2 = mkUnit(2, Team.ENEMY, 8, 1, ap = 0, acted = true)
        val e3 = mkUnit(3, Team.ENEMY, 9, 1, ap = 0, acted = true)
        val e = engine(listOf(p1, e2, e3))

        assertTrue(e.endPlayerTurn().success)
        assertEquals(Phase.ENEMY, e.state.phase)
        val results = e.resolveEnemyTurn()
        // Un résultat par ennemi vivant, tous non nuls et porteurs d'un message.
        assertEquals(2, results.size)
        results.forEach { assertTrue(it.message.isNotBlank()) }
        assertEquals(Phase.PLAYER, e.state.phase)
        assertEquals(2, e.state.round)
        val player = e.unit(1)!!
        assertEquals(2, player.ap)
        assertFalse(player.acted)
        assertFalse(player.shootUsed)
        assertFalse(player.overwatch)
        assertFalse(player.hunkered)
        assertEquals(1, player.markedRounds)
        assertTrue(e.unit(2)!!.acted)
        assertEquals(0, e.unit(2)!!.ap)
        assertTrue(e.unit(3)!!.acted)
        assertEquals(0, e.unit(3)!!.ap)
        assertTrue(e.state.log.any { it.contains("Tour 2") })
        // resolveEnemyTurn hors phase ennemie ne fait rien.
        assertTrue(e.resolveEnemyTurn().isEmpty())
    }

    @Test
    fun `fin de tour ennemi reinitialise les joueurs et revele les ennemis caches proches`() {
        // Ennemis déjà joués : runNextEnemyAction clôt directement le tour via finishEnemyTurn,
        // ce qui permet de vérifier la révélation sans déplacement de l'IA.
        val p1 = mkUnit(
            1, Team.PLAYER, 1, 1, markedRounds = 2, ap = 0, acted = true,
            shootUsed = true, overwatch = true, hunkered = true
        )
        val eNear = mkUnit(2, Team.ENEMY, 5, 1, hidden = true, ap = 0, acted = true)
        val eFar = mkUnit(3, Team.ENEMY, 6, 1, hidden = true, ap = 0, acted = true)
        val e = engine(listOf(p1, eNear, eFar), phase = Phase.ENEMY, round = 1)
        assertNull(e.nextEnemy())

        val end = e.runNextEnemyAction()
        assertNotNull(end)
        assertTrue(end!!.success)
        assertTrue(end.message.contains("Phase ennemi terminée"))
        assertEquals(Phase.PLAYER, e.state.phase)
        assertEquals(2, e.state.round)
        val player = e.unit(1)!!
        assertEquals(2, player.ap)
        assertFalse(player.acted)
        assertFalse(player.shootUsed)
        assertFalse(player.overwatch)
        assertFalse(player.hunkered)
        assertEquals(1, player.markedRounds)
        // Ennemi caché à 4 cases avec LoS révélé ; celui à 5 cases reste caché.
        assertFalse(e.unit(2)!!.hidden)
        assertTrue(e.unit(3)!!.hidden)
        assertTrue(e.state.log.any { it.contains("Tour 2") })
    }

    // ---------------------------------------------------------------------------------------------
    // Issue de la bataille
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `sabotage victorieux quand tous les relais sont detruits`() {
        val r1 = relay(id = 50, x = 2, y = 1, hp = 5)
        val r2 = relay(id = 51, x = 3, y = 1, hp = 5)
        val p = mkUnit(1, Team.PLAYER, 1, 1, ap = 2, mobility = 3)
        val e = engine(listOf(p), objective = ObjectiveType.SABOTAGE, objectives = listOf(r1, r2))

        assertTrue(e.interact(1).success)
        assertTrue(e.state.objectives.first { it.id == 50 }.destroyed)
        assertEquals(Phase.PLAYER, e.state.phase)
        assertFalse(e.state.objectives.first { it.id == 51 }.destroyed)

        e.unit(1)!!.ap = 2
        assertTrue(e.moveUnit(1, Pos(2, 1)).success)
        assertEquals(Phase.PLAYER, e.state.phase)
        assertTrue(e.interact(1).success)
        assertTrue(e.state.objectives.first { it.id == 51 }.destroyed)
        assertEquals(Phase.VICTORY, e.state.phase)
        assertTrue(e.state.resultReason.contains("relais", ignoreCase = true))
        assertTrue(e.state.log.any { it.contains("VICTOIRE") })
    }

    @Test
    fun `extraction victorieuse exige terminal pirate et tous les survivants dans la zone`() {
        val term = terminal(id = 60, x = 2, y = 1)
        val zone = listOf(Pos(3, 1), Pos(4, 1))
        val p1 = mkUnit(1, Team.PLAYER, 3, 1, mobility = 2)
        val p2 = mkUnit(2, Team.PLAYER, 1, 1, mobility = 5)
        val e = engine(listOf(p1, p2), objective = ObjectiveType.EXTRACTION, objectives = listOf(term), extraction = zone)

        assertTrue(e.interact(2).success)
        assertTrue(e.state.objectives.first { it.id == 60 }.hacked)
        // p2 n'est pas encore dans la zone.
        assertEquals(Phase.PLAYER, e.state.phase)

        e.unit(2)!!.ap = 2
        assertTrue(e.moveUnit(2, Pos(4, 1)).success)
        assertEquals(Phase.VICTORY, e.state.phase)
        assertTrue(e.state.resultReason.contains("Extraction", ignoreCase = true))

        // Zone vide : jamais de victoire.
        val eEmptyZone = engine(
            listOf(mkUnit(1, Team.PLAYER, 3, 1, mobility = 2), mkUnit(2, Team.PLAYER, 1, 1, mobility = 5)),
            objective = ObjectiveType.EXTRACTION,
            objectives = listOf(terminal(id = 60, x = 2, y = 1)),
            extraction = emptyList()
        )
        assertTrue(eEmptyZone.interact(2).success)
        eEmptyZone.unit(2)!!.ap = 2
        assertTrue(eEmptyZone.moveUnit(2, Pos(4, 1)).success)
        assertEquals(Phase.PLAYER, eEmptyZone.state.phase)

        // Un survivant reste hors zone : pas de victoire.
        val eOutside = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 3, 1, mobility = 2),
                mkUnit(2, Team.PLAYER, 1, 1, mobility = 5),
                mkUnit(3, Team.PLAYER, 10, 1, mobility = 2)
            ),
            objective = ObjectiveType.EXTRACTION,
            objectives = listOf(terminal(id = 60, x = 2, y = 1)),
            extraction = zone
        )
        assertTrue(eOutside.interact(2).success)
        eOutside.unit(2)!!.ap = 2
        assertTrue(eOutside.moveUnit(2, Pos(4, 1)).success)
        assertEquals(Phase.PLAYER, eOutside.state.phase)

        // Terminal non piraté mais joueurs dans la zone : pas de victoire.
        val eNoHack = engine(
            listOf(mkUnit(1, Team.PLAYER, 3, 1), mkUnit(2, Team.PLAYER, 4, 1)),
            objective = ObjectiveType.EXTRACTION,
            objectives = listOf(terminal(id = 60, x = 2, y = 1)),
            extraction = zone
        )
        eNoHack.updateOutcome()
        assertEquals(Phase.PLAYER, eNoHack.state.phase)
    }

    @Test
    fun `survie victorieuse uniquement a l issue du dernier tour ennemi`() {
        // Dernier tour : la victoire tombe à la fin du tour ennemi.
        val eLast = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1), mkUnit(2, Team.ENEMY, 8, 1, ap = 0, acted = true)),
            objective = ObjectiveType.SURVIVE,
            surviveRounds = 2,
            round = 2
        )
        assertTrue(eLast.endPlayerTurn().success)
        assertEquals(Phase.ENEMY, eLast.state.phase)
        val results = eLast.resolveEnemyTurn()
        assertEquals(1, results.size)
        assertEquals(Phase.VICTORY, eLast.state.phase)
        assertTrue(eLast.state.resultReason.contains("survécu", ignoreCase = true))
        assertTrue(eLast.state.log.any { it.contains("VICTOIRE") })

        // Tour intermédiaire : simple passage au tour suivant.
        val eMid = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1), mkUnit(2, Team.ENEMY, 8, 1, ap = 0, acted = true)),
            objective = ObjectiveType.SURVIVE,
            surviveRounds = 2,
            round = 1
        )
        assertTrue(eMid.endPlayerTurn().success)
        eMid.resolveEnemyTurn()
        assertEquals(Phase.PLAYER, eMid.state.phase)
        assertEquals(2, eMid.state.round)

        // Aucun hostile vivant au dernier tour : le tour ennemi sauté donne aussi la victoire.
        val eSkip = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1)),
            objective = ObjectiveType.SURVIVE,
            surviveRounds = 2,
            round = 2
        )
        assertTrue(eSkip.endPlayerTurn().success)
        assertEquals(Phase.VICTORY, eSkip.state.phase)
        assertTrue(eSkip.state.resultReason.contains("survécu", ignoreCase = true))
    }

    @Test
    fun `defaite quand tous les joueurs sont morts et jamais ecrasee`() {
        val p = mkUnit(1, Team.PLAYER, 1, 1, hp = 1, armor = 0)
        val e = mkUnit(2, Team.ENEMY, 4, 1, aim = 200, weapon = wpn(dmg = 4, range = 10), ap = 2, acted = false)
        val hitSeed = findSeed { s ->
            val en = engine(listOf(p.copy(), e.copy()), seed = s, phase = Phase.ENEMY)
            en.shoot(2, 1).success && !en.unit(1)!!.alive
        }
        val en = engine(listOf(p.copy(), e.copy()), seed = hitSeed, phase = Phase.ENEMY)
        assertTrue(en.shoot(2, 1).success)
        assertEquals(Phase.DEFEAT, en.state.phase)
        assertTrue(en.state.resultReason.contains("hors de combat", ignoreCase = true))
        assertTrue(en.state.log.any { it.contains("DÉFAITE") })
        // On ne peut plus agir.
        assertFalse(en.shoot(2, 1).success)
        assertFalse(en.moveUnit(2, Pos(5, 1)).success)
        // Même si le dernier ennemi meurt ensuite, la défaite reste.
        en.unit(2)!!.alive = false
        en.updateOutcome()
        assertEquals(Phase.DEFEAT, en.state.phase)

        // Tous morts des deux côtés : la défaite prime.
        val bothDead = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, alive = false, hp = 0),
                mkUnit(2, Team.ENEMY, 4, 1, alive = false, hp = 0)
            ),
            objective = ObjectiveType.ELIMINATE
        )
        bothDead.updateOutcome()
        assertEquals(Phase.DEFEAT, bothDead.state.phase)
    }

    @Test
    fun `journal plafonne a 80 entrees`() {
        val e = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1, ap = 2), mkUnit(2, Team.ENEMY, 8, 1, ap = 0, acted = true))
        )
        repeat(100) { e.state.log.add("ancien $it") }
        assertTrue(e.endUnitTurn(1).success)
        assertEquals(80, e.state.log.size)
        assertTrue(e.state.log.last().contains("passe"))
        // Les entrées les plus anciennes sont évincées, les plus récentes conservées.
        assertFalse(e.state.log.contains("ancien 0"))
        assertFalse(e.state.log.contains("ancien 20"))
        assertTrue(e.state.log.contains("ancien 21"))
        assertTrue(e.state.log.contains("ancien 99"))
    }

    // ---------------------------------------------------------------------------------------------
    // Mutabilité en place et injection du fournisseur d'actions ennemies (#20)
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `une reference conservee voit les kills credites en place`() {
        val player = mkUnit(
            1, Team.PLAYER, 1, 1, aim = 90, weapon = wpn(dmg = 10, range = 10),
            cls = UnitClass.ASSAULT, rosterId = 11L
        )
        val enemy = mkUnit(2, Team.ENEMY, 4, 1, hp = 1, maxHp = 1)
        val hitSeed = findSeed { s ->
            val e = engine(listOf(player.copy(), enemy.copy()), seed = s)
            e.shoot(1, 2).success && !e.unit(2)!!.alive
        }
        val e = engine(listOf(player.copy(), enemy.copy()), seed = hitSeed)
        val playerRef = e.unit(1)!!
        val enemyRef = e.unit(2)!!
        assertEquals(0, playerRef.kills)

        assertTrue(e.shoot(1, 2).success)

        // Pas de copie/remplacement : la référence initiale reste la source de vérité.
        assertSame(playerRef, e.unit(1))
        assertSame(enemyRef, e.unit(2))
        assertFalse(enemyRef.alive)
        assertEquals(1, playerRef.kills)
        assertEquals(1, e.reports().single().kills)
    }

    @Test
    fun `une reference conservee voit les pv et la destruction d un objectif`() {
        val r = relay(id = 50, x = 2, y = 1, hp = 10)
        val e = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1, ap = 2)),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(r)
        )
        val relayRef = e.state.objectives.first()

        assertTrue(e.interact(1).success)
        assertSame(relayRef, e.state.objectives.first())
        assertEquals(5, relayRef.hp)
        assertFalse(relayRef.destroyed)

        e.unit(1)!!.ap = 2
        e.unit(1)!!.acted = false
        assertTrue(e.interact(1).success)
        assertSame(relayRef, e.state.objectives.first())
        assertEquals(0, relayRef.hp)
        assertTrue(relayRef.destroyed)
        assertEquals(Phase.VICTORY, e.state.phase)
    }

    @Test
    fun `un fournisseur d actions ennemies injecte pilote le tour ennemi`() {
        var calls = 0
        val provider = EnemyActionProvider { engine, unit ->
            calls += 1
            engine.endUnitTurn(unit.id)
            ActionResult.ok("Action factice ${unit.id}")
        }
        val player = mkUnit(1, Team.PLAYER, 1, 1, ap = 0, acted = true)
        val enemy = mkUnit(2, Team.ENEMY, 8, 1, ap = 2, acted = false)
        val e = engine(listOf(player, enemy), phase = Phase.ENEMY, enemyActions = provider)

        val result = e.runNextEnemyAction()

        assertNotNull(result)
        assertTrue(result!!.success)
        assertEquals("Action factice 2", result.message)
        assertEquals(1, calls)
        assertTrue(e.unit(2)!!.acted)
        assertEquals(0, e.unit(2)!!.ap)
        // Dernier hostile joué : le tour ennemi se clôt et revient aux joueurs.
        assertEquals(Phase.PLAYER, e.state.phase)
        assertEquals(2, e.state.round)
    }

    @Test
    fun `sans fournisseur le tour ennemi reste inerte sans exception`() {
        val player = mkUnit(1, Team.PLAYER, 1, 1, ap = 0, acted = true)
        val enemy = mkUnit(2, Team.ENEMY, 8, 1, ap = 2, acted = false)
        val e = engine(listOf(player, enemy), phase = Phase.ENEMY, enemyActions = null)
        val before = snapshot(e)

        assertNull(e.runNextEnemyAction())
        assertEquals(before, snapshot(e))
        assertTrue(e.resolveEnemyTurn().isEmpty())
        assertEquals(before, snapshot(e))
    }

    // ---------------------------------------------------------------------------------------------
    // Déterminisme
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `meme graine et memes actions produisent le meme resultat`() {
        fun build(): BattleEngine {
            val mission = testMission(
                map = openMap(12, 9),
                objective = ObjectiveType.ELIMINATE,
                seed = 1234L,
                playerSpawns = listOf(Pos(1, 1), Pos(1, 2)),
                enemySpawns = listOf(
                    EnemySpawn(EnemyArchetype.VOID_TROOPER, Pos(8, 1)),
                    EnemySpawn(EnemyArchetype.LARVA, Pos(8, 3))
                )
            )
            val squad = listOf(
                UnitCatalog.playerUnit(UnitClass.ASSAULT, 1, "Kira"),
                UnitCatalog.playerUnit(UnitClass.MARKSMAN, 2, "Viktor")
            )
            return BattleEngine.create(mission, squad, enemyActions = EnemyAi)
        }

        fun play(e: BattleEngine) {
            // Tour 1 : actions joueurs déterministes (tir, déplacement, capacité).
            assertTrue(e.moveUnit(1, Pos(3, 1)).success)
            assertTrue(e.shoot(1, 3).success)
            assertTrue(e.useAbility(2, Pos(3, 2)).success) // tir calibré
            val livingEnemies = e.livingUnits(Team.ENEMY).size
            assertTrue(e.endPlayerTurn().success)
            val firstTurn = e.resolveEnemyTurn()
            assertEquals(livingEnemies, firstTurn.size)
            assertEquals(Phase.PLAYER, e.state.phase)
            assertEquals(2, e.state.round)

            // Tour 2 : chaque joueur vivant agit au mieux selon l'état laissé par l'IA.
            for (player in e.livingUnits(Team.PLAYER)) {
                val target = e.livingUnits(Team.ENEMY).firstOrNull { e.canShootAt(player.id, it.id) }
                if (target != null) {
                    e.shoot(player.id, target.id)
                } else if (player.ability == AbilityType.FRAG_GRENADE && player.abilityCharges > 0) {
                    e.useAbility(player.id, Pos(8, 1))
                }
            }
            if (e.state.phase == Phase.PLAYER) {
                assertTrue(e.endPlayerTurn().success)
                if (e.state.phase == Phase.ENEMY) e.resolveEnemyTurn()
            }
            assertTrue(e.state.phase != Phase.ENEMY)
            assertTrue(e.state.round >= 2)
            assertTrue(e.state.log.isNotEmpty())
        }

        val a = build()
        val b = build()
        assertEquals(snapshot(a), snapshot(b))
        play(a)
        play(b)
        assertEquals(snapshot(a), snapshot(b))
        assertEquals(1234L, a.state.seed)
        assertEquals(1234L, b.state.seed)
        assertEquals(snapshot(a), snapshot(b))
        assertTrue(a.state.log.isNotEmpty())
    }

    @Test
    fun `actions invalides ne consomment pas le rng et ne mutent pas l etat`() {
        fun build(seed: Long): BattleEngine = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(dmg = 4, range = 10, minDmg = 3, maxDmg = 5), ap = 2),
                mkUnit(2, Team.PLAYER, 2, 1, name = "Allié"),
                mkUnit(3, Team.ENEMY, 5, 1, hp = 12, armor = 1)
            ),
            seed = seed
        )

        val seed = 77L
        val withInvalid = build(seed)
        val initial = snapshot(withInvalid)
        assertFalse(withInvalid.shoot(1, 2).success) // allié
        assertFalse(withInvalid.moveUnit(1, Pos(2, 1)).success) // case occupée
        assertFalse(withInvalid.useAbility(1, Pos(5, 5)).success) // aucune capacité
        assertFalse(withInvalid.overwatch(3).success) // mauvais camp
        assertEquals(initial, snapshot(withInvalid))

        val resA = withInvalid.shoot(1, 3)
        val clean = build(seed)
        val resB = clean.shoot(1, 3)
        assertEquals(resB, resA)
        assertEquals(snapshot(clean), snapshot(withInvalid))
    }

    // ------------------------------------- Instantané du RNG pour la sauvegarde (#21)

    @Test
    fun `snapshot et restauration du generateur deterministe reproduisent la meme sequence`() {
        val reference = com.spacetactics.core.model.DeterministicRng(987654321L)
        repeat(5) { reference.nextLong() }
        val snapshot = reference.snapshotState()
        val expected = List(10) { reference.nextInt(1000) }

        val restored = com.spacetactics.core.model.DeterministicRng(987654321L)
        // La seed d'origine ne compte pas : seule la position capturée est réinjectée.
        val otherSeed = com.spacetactics.core.model.DeterministicRng(42L)
        otherSeed.restoreState(snapshot)
        assertEquals(snapshot, otherSeed.snapshotState())
        assertEquals(expected, List(10) { otherSeed.nextInt(1000) })

        // Un instantané nul est ignoré : le générateur courant n'est jamais remis à zéro.
        val before = restored.snapshotState()
        restored.restoreState(0L)
        assertEquals(before, restored.snapshotState())
    }

    @Test
    fun `la restauration d une bataille conserve l etat du rng et la suite des actions`() {
        fun build(): BattleEngine = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, aim = 70, weapon = wpn(dmg = 4, range = 10, minDmg = 3, maxDmg = 5), ap = 2),
                mkUnit(2, Team.PLAYER, 2, 1, aim = 70, weapon = wpn(dmg = 4, range = 10, minDmg = 3, maxDmg = 5), ap = 2),
                mkUnit(3, Team.ENEMY, 6, 1, hp = 60, armor = 0)
            ),
            seed = 4242L
        )

        val reference = build()
        val initialRng = reference.rngState()
        val firstShot = reference.shoot(1, 3)
        assertTrue(firstShot.success)
        val savedRng = reference.rngState()
        assertTrue("Le tir doit avoir consommé le générateur", savedRng != initialRng)

        // Copie profonde de l'état au moment de la sauvegarde.
        val savedState = reference.state.copy(
            map = reference.state.map.copyMap(),
            units = reference.state.units.map { it.copy() }.toMutableList(),
            objectives = reference.state.objectives.map { it.copy() }.toMutableList(),
            extractionZone = reference.state.extractionZone.toList(),
            log = reference.state.log.toMutableList()
        )

        val restored = BattleEngine(savedState, savedRng, enemyActions = EnemyAi)
        assertEquals(savedRng, restored.rngState())
        // Sans état de RNG restauré, un moteur recréé depuis la seed retombe au début.
        val naive = BattleEngine(savedState.copy(
            map = savedState.map.copyMap(),
            units = savedState.units.map { it.copy() }.toMutableList(),
            objectives = savedState.objectives.map { it.copy() }.toMutableList(),
            log = savedState.log.toMutableList()
        ), enemyActions = EnemyAi)
        assertEquals(initialRng, naive.rngState())

        // La suite (tir du second opérateur, fin de tour, actions ennemies) reste identique.
        val refShot = reference.shoot(2, 3)
        val resShot = restored.shoot(2, 3)
        assertEquals(refShot.success, resShot.success)
        assertEquals(reference.rngState(), restored.rngState())

        reference.endPlayerTurn()
        restored.endPlayerTurn()
        assertEquals(reference.state.phase, restored.state.phase)
        assertEquals(reference.rngState(), restored.rngState())
        var guard = 0
        while (reference.state.phase == Phase.ENEMY && guard < 12) {
            val a = reference.runNextEnemyAction()
            val b = restored.runNextEnemyAction()
            assertEquals(a?.success, b?.success)
            assertEquals(reference.rngState(), restored.rngState())
            guard++
        }
        assertEquals(snapshot(reference), snapshot(restored))
        assertEquals(reference.rngState(), restored.rngState())
    }

    // ---------------------------------------------------------------------------------------------
    // Helpers de consultation (source unique des règles pour l'interface)
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `helpers de consultation exposent les constantes et les bonus de doctrine`() {
        val plain = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1)))
        assertEquals(2, plain.hiddenShootRange())
        assertEquals(8, plain.detectionRange())
        assertEquals(20, plain.hunkerPenalty())
        assertEquals(25, plain.steadyAimBonus())
        assertEquals(5, plain.relayInteractDamage())
        assertEquals(5, plain.grenadeRange())
        assertEquals(6, plain.repairRange())
        assertEquals(9, plain.markRange())
        assertEquals(2, plain.markRounds())
        assertEquals(1, plain.grenadeRadius(Team.PLAYER))
        assertEquals(1, plain.grenadeRadius(Team.ENEMY))
        assertEquals(4, plain.grenadeDamage(Team.PLAYER))
        assertEquals(4, plain.grenadeDamage(Team.ENEMY))
        assertEquals(5, plain.repairAmount())
        assertEquals(20, plain.markBonusFor(Team.PLAYER))
        assertEquals(20, plain.markBonusFor(Team.ENEMY))

        val boosted = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1)),
            doctrine = SquadBonuses(
                grenadeRadiusBonus = 1,
                grenadeDamageBonus = 2,
                repairBonus = 2,
                markBonus = 5
            )
        )
        assertEquals(2, boosted.grenadeRadius(Team.PLAYER))
        assertEquals(1, boosted.grenadeRadius(Team.ENEMY))
        assertEquals(6, boosted.grenadeDamage(Team.PLAYER))
        assertEquals(4, boosted.grenadeDamage(Team.ENEMY))
        assertEquals(7, boosted.repairAmount())
        assertEquals(25, boosted.markBonusFor(Team.PLAYER))
        assertEquals(20, boosted.markBonusFor(Team.ENEMY))
    }

    @Test
    fun `objectiveHitChance correspond a shootObjective et canTargetObjective a l eligibilite`() {
        fun build(seed: Long = 5L, attacker: Unit = mkUnit(1, Team.PLAYER, 1, 1, weapon = wpn(range = 10), steadyAim = true), relayPos: Pos = Pos(11, 1)): BattleEngine =
            engine(
                listOf(attacker),
                objective = ObjectiveType.SABOTAGE,
                objectives = listOf(relay(id = 50, x = relayPos.x, y = relayPos.y)),
                seed = seed
            )

        val e = build()
        assertTrue(e.canTargetObjective(1, 50))
        // Distance 10, portée optimale 6 : pénalité 12, base 80 - 12 = 68, +25 visée stable = 93.
        assertEquals(93, e.objectiveHitChance(1, 50))
        val missSeed = findSeed(1L, 500) { seed ->
            val probe = build(seed)
            probe.shootObjective(1, 50)
            probe.state.log.any { it.contains("93%") }
        }
        val miss = build(missSeed)
        assertEquals(93, miss.objectiveHitChance(1, 50))
        assertTrue(miss.shootObjective(1, 50).success)
        assertTrue(miss.state.log.any { it.contains("93%") })
        assertFalse(miss.canTargetObjective(1, 50))
        assertFalse(miss.shootObjective(1, 50).success)

        // Bonus de visée stable clampe à 95 % à courte portée.
        assertEquals(95, build(relayPos = Pos(3, 1)).objectiveHitChance(1, 50))

        // Hors portée, ligne de vue bloquée, unité morte ou relais inactif : 0 et non ciblable.
        val short = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1, weapon = wpn(range = 5), steadyAim = true)),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(relay(id = 50, x = 11, y = 1))
        )
        assertEquals(0, short.objectiveHitChance(1, 50))
        assertFalse(short.canTargetObjective(1, 50))

        val blocked = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1, weapon = wpn(range = 10), steadyAim = true)),
            map = wallMap(walls = listOf(Pos(3, 1))),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(relay(id = 50, x = 5, y = 1))
        )
        assertEquals(0, blocked.objectiveHitChance(1, 50))
        assertFalse(blocked.canTargetObjective(1, 50))

        val dead = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1, alive = false), mkUnit(2, Team.PLAYER, 2, 1)),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(relay(id = 50, x = 3, y = 1))
        )
        assertEquals(0, dead.objectiveHitChance(1, 50))
        assertFalse(dead.canTargetObjective(1, 50))
        assertEquals(0, dead.objectiveHitChance(99, 50))
        assertFalse(dead.canTargetObjective(2, 51))

        val spent = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1, weapon = wpn(range = 10), ap = 0)),
            objective = ObjectiveType.SABOTAGE,
            objectives = listOf(relay(id = 50, x = 5, y = 1))
        )
        assertEquals(80, spent.objectiveHitChance(1, 50))
        assertFalse(spent.canTargetObjective(1, 50))
    }

    @Test
    fun `isSpotted canHide et hide partagent la meme regle de detection`() {
        val boundaryIn = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1), mkUnit(2, Team.ENEMY, 9, 1)))
        assertTrue(boundaryIn.isSpotted(1))
        assertFalse(boundaryIn.canHide(1))
        val spottedHide = boundaryIn.hide(1)
        assertFalse(spottedHide.success)
        assertFalse(boundaryIn.unit(1)!!.hidden)

        val boundaryOut = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1), mkUnit(2, Team.ENEMY, 10, 1)))
        assertFalse(boundaryOut.isSpotted(1))
        assertTrue(boundaryOut.canHide(1))
        assertTrue(boundaryOut.hide(1).success)
        assertTrue(boundaryOut.unit(1)!!.hidden)
        assertFalse(boundaryOut.canHide(1))

        val blocked = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1), mkUnit(2, Team.ENEMY, 5, 1)),
            map = wallMap(walls = listOf(Pos(3, 1)))
        )
        assertFalse(blocked.isSpotted(1))
        assertTrue(blocked.canHide(1))
        assertTrue(blocked.hide(1).success)

        val hiddenSelf = engine(listOf(mkUnit(1, Team.PLAYER, 1, 1, hidden = true), mkUnit(2, Team.ENEMY, 10, 1)))
        assertFalse(hiddenSelf.canHide(1))
        assertFalse(hiddenSelf.hide(1).success)
    }

    @Test
    fun `capacites effectives suivent les helpers de rayon degats reparation et marquage`() {
        val doctrine = SquadBonuses(
            grenadeRadiusBonus = 1,
            grenadeDamageBonus = 2,
            repairBonus = 2,
            markBonus = 5
        )

        // Grenade : rayon 2 et dégâts 6 sous doctrine ; une cible à 2 cases du point d'impact est touchée,
        // une cible à 3 cases ne l'est pas.
        val grenade = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, ability = AbilityType.FRAG_GRENADE, charges = 1),
                mkUnit(2, Team.ENEMY, 8, 1),
                mkUnit(3, Team.ENEMY, 3, 1)
            ),
            doctrine = doctrine
        )
        assertEquals(2, grenade.grenadeRadius(Team.PLAYER))
        assertEquals(6, grenade.grenadeDamage(Team.PLAYER))
        assertTrue(grenade.useAbility(1, Pos(6, 1)).success)
        assertEquals(4, grenade.unit(2)!!.hp)
        assertEquals(10, grenade.unit(3)!!.hp)
        val grenadeTooFar = engine(
            listOf(mkUnit(1, Team.PLAYER, 1, 1, ability = AbilityType.FRAG_GRENADE, charges = 1)),
            doctrine = doctrine
        )
        assertFalse(grenadeTooFar.useAbility(1, Pos(7, 1)).success)

        // Nano-réparation : +7 PV sous doctrine, allié à PV max refusé via fullHpRepairTarget.
        val repair = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, ability = AbilityType.NANO_REPAIR, charges = 1),
                mkUnit(2, Team.PLAYER, 5, 1, hp = 5, maxHp = 20),
                mkUnit(3, Team.PLAYER, 7, 1, hp = 10, maxHp = 10)
            ),
            doctrine = doctrine
        )
        assertEquals(7, repair.repairAmount())
        assertTrue(repair.canRepair(1, Pos(5, 1)))
        assertFalse(repair.canRepair(1, Pos(7, 1)))
        assertNull(repair.fullHpRepairTarget(1, Pos(5, 1)))
        assertNotNull(repair.fullHpRepairTarget(1, Pos(7, 1)))
        assertTrue(repair.useAbility(1, Pos(5, 1)).success)
        assertEquals(12, repair.unit(2)!!.hp)
        val fullAlly = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, ability = AbilityType.NANO_REPAIR, charges = 1),
                mkUnit(2, Team.PLAYER, 2, 1, hp = 10, maxHp = 10)
            )
        )
        assertFalse(fullAlly.useAbility(1, Pos(2, 1)).success)
        assertEquals(1, fullAlly.unit(1)!!.abilityCharges)

        // Marquage : bonus de doctrine +25 pour l'escouade joueur, cible marquée 2 tours.
        val mark = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, aim = 50, ability = AbilityType.MARK_TARGET, charges = 1),
                mkUnit(2, Team.ENEMY, 5, 1),
                mkUnit(3, Team.ENEMY, 11, 1)
            ),
            doctrine = doctrine
        )
        assertEquals(25, mark.markBonusFor(Team.PLAYER))
        assertEquals(50, mark.hitChance(1, 2))
        assertTrue(mark.canMark(1, Pos(5, 1)))
        assertFalse(mark.canMark(1, Pos(11, 1)))
        assertTrue(mark.useAbility(1, Pos(5, 1)).success)
        assertEquals(2, mark.unit(2)!!.markedRounds)
        assertEquals(75, mark.hitChance(1, 2))

        val blockedMark = engine(
            listOf(
                mkUnit(1, Team.PLAYER, 1, 1, ability = AbilityType.MARK_TARGET, charges = 1),
                mkUnit(2, Team.ENEMY, 5, 1)
            ),
            map = wallMap(walls = listOf(Pos(3, 1)))
        )
        assertFalse(blockedMark.canMark(1, Pos(5, 1)))
        assertFalse(blockedMark.useAbility(1, Pos(5, 1)).success)
    }
}
