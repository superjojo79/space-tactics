package com.spacetactics.core.generation

import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.DeterministicRng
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
import com.spacetactics.core.model.Pos
import com.spacetactics.core.model.Tile
import com.spacetactics.core.model.TileType
import com.spacetactics.core.model.isBoss
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Aperçu léger d'une mission : compteurs déterministes calculés sans générer la carte
 * ni consommer de RNG. Les valeurs correspondent exactement à la mission produite par
 * [MissionGenerator.generate] pour la même requête.
 */
data class MissionPreview(
    val enemyCount: Int,
    val objectiveCount: Int,
    val surviveRounds: Int
)

/**
 * Générateur procédural déterministe des missions tactiques.
 * Aucune dépendance à la plateforme : un même [MissionRequest] produit toujours exactement
 * la même carte, les mêmes placements et les mêmes textes.
 */
object MissionGenerator {

    private const val MAX_ENEMIES = 14

    /**
     * Nombre d'hostiles qui seront déployés pour [request], sans générer de carte.
     * Même calcul que [generate] (effectif explicite ou base + densité + difficulté + escouade).
     */
    fun enemyCountPreview(request: MissionRequest): Int =
        computeEnemyCount(request, request.squadSize.coerceIn(2, 4))

    /** Nombre d'objectifs interactifs de [request] (relais ou terminal), sans générer de carte. */
    fun objectiveCountPreview(request: MissionRequest): Int = when (request.objective) {
        ObjectiveType.SABOTAGE -> if (request.mapSize == MapSize.SMALL) 2 else 3
        ObjectiveType.EXTRACTION -> 1
        ObjectiveType.ELIMINATE, ObjectiveType.SURVIVE -> 0
    }

    /** Nombre de tours à tenir selon l'objectif et la difficulté (6 hors Survie). */
    fun surviveRoundsFor(objective: ObjectiveType, difficulty: Difficulty): Int =
        if (objective == ObjectiveType.SURVIVE) {
            when (difficulty) {
                Difficulty.RECRUIT -> 5
                Difficulty.VETERAN -> 6
                Difficulty.NIGHTMARE -> 7
            }
        } else {
            6
        }

    /** Aperçu complet et bon marché d'une mission, sans [generate]. */
    fun preview(request: MissionRequest): MissionPreview = MissionPreview(
        enemyCount = enemyCountPreview(request),
        objectiveCount = objectiveCountPreview(request),
        surviveRounds = surviveRoundsFor(request.objective, request.difficulty)
    )

    /** Mélange robuste (xorshift/splitmix) du seed de campagne, de l'index de mission et de la tentative. */
    fun seedFor(runSeed: Long, missionIndex: Int, attempt: Int = 0): Long {
        var h = mix64(runSeed + (missionIndex.toLong() + 1L) * -7046029254386353131L)
        h = mix64(h xor ((attempt.toLong() + 1L) * -4417276706812531889L) xor 0x9E3779B97F4A7C15uL.toLong())
        return if (h == 0L) 0x9E3779B97F4A7C15uL.toLong() else h
    }

    private fun mix64(value: Long): Long {
        var z = value
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return z xor (z ushr 31)
    }

    /** Génère intégralement une mission à partir de la requête. */
    fun generate(request: MissionRequest): GeneratedMission {
        val rng = DeterministicRng(seedFor(request.seed, 0, 0))
        val width = request.mapSize.width
        val height = request.mapSize.height
        val squadSize = request.squadSize.coerceIn(2, 4)

        // ------------------------------------------------------------ Spawns joueurs
        val spawnCy = rng.nextInt(2, height - 3) // 2 .. height-4
        val spawnBlock = listOf(
            Pos(2, spawnCy), Pos(2, spawnCy + 1), Pos(3, spawnCy), Pos(3, spawnCy + 1)
        )
        val playerSpawns = spawnBlock.take(squadSize)
        val spawnSet = playerSpawns.toSet()

        // ------------------------------------------------------------ Zone d'extraction
        var extractionZone: List<Pos> = emptyList()
        if (request.objective == ObjectiveType.EXTRACTION) {
            val avgX = playerSpawns.sumOf { it.x }.toDouble() / playerSpawns.size
            val avgY = playerSpawns.sumOf { it.y }.toDouble() / playerSpawns.size
            val center = Pos(avgX.roundToInt(), avgY.roundToInt())
            extractionZone = (-1..1).flatMap { dy ->
                (-1..1).map { dx -> Pos(center.x + dx, center.y + dy) }
            }.filter { it.x in 1 until width - 1 && it.y in 1 until height - 1 }
        }
        val extractionSet = extractionZone.toSet()

        // ------------------------------------------------------------ Constructeur de carte
        val builder = MapBuilder(width, height, rng)
        for (s in playerSpawns) {
            for (dy in -1..1) for (dx in -1..1) builder.reserve(Pos(s.x + dx, s.y + dy))
        }
        for (p in extractionZone) builder.reserve(p)

        // ------------------------------------------------------------ Objectifs
        val objectives = mutableListOf<Objective>()
        when (request.objective) {
            ObjectiveType.SABOTAGE -> {
                val relayCount = objectiveCountPreview(request)
                val relayHp = 10 + request.difficulty.ordinal * 2 + (request.campaignMission ?: 0) / 2
                val positions = pickRelayPositions(builder, rng, relayCount, width)
                positions.forEachIndexed { index, pos ->
                    objectives.add(
                        Objective(
                            id = index,
                            kind = ObjectiveKind.RELAY,
                            x = pos.x,
                            y = pos.y,
                            name = "Relais ${index + 1}",
                            hp = relayHp,
                            maxHp = relayHp
                        )
                    )
                    builder.reserve(pos)
                    builder.protectedTargets.add(pos)
                }
            }
            ObjectiveType.EXTRACTION -> {
                val pos = pickTerminalPosition(builder, rng, width)
                objectives.add(
                    Objective(
                        id = 0,
                        kind = ObjectiveKind.TERMINAL,
                        x = pos.x,
                        y = pos.y,
                        name = "Terminal de données"
                    )
                )
                builder.reserve(pos)
                builder.protectedTargets.add(pos)
            }
            else -> Unit
        }
        val objectiveCells = objectives.map { it.pos }.toSet()

        // ------------------------------------------------------------ Ennemis : effectif & zone
        val enemyCount = computeEnemyCount(request, squadSize)
        builder.enemyRegionPredicate = { p ->
            p.x.toDouble() >= width * 0.55 &&
                playerSpawns.all { it.chebyshevTo(p) >= width / 2.0 } &&
                p !in objectiveCells &&
                p !in extractionSet
        }
        val eligibleTotal = builder.countEligibleTotal()
        val desiredPassable = max(enemyCount + 4, (eligibleTotal * 0.6).toInt())
        builder.enemyReserve = min(desiredPassable, eligibleTotal)

        // ------------------------------------------------------------ Terrain
        when (request.biome) {
            Biome.STATION -> buildStation(builder, rng)
            Biome.COLONY -> buildColony(builder, rng)
            Biome.HIVE -> buildHive(builder, rng)
        }
        scatterCover(builder, rng)
        placeExplosives(builder, rng, playerSpawns, objectives)

        // ------------------------------------------------------------ Positions ennemies
        val enemyPositions = pickEnemyPositions(builder, rng, enemyCount)
        val actualCount = min(enemyCount, enemyPositions.size)
        val plans = buildComposition(rng, request, actualCount)
        val enemySpawns = plans.mapIndexed { index, plan ->
            EnemySpawn(
                archetype = plan.archetype,
                pos = enemyPositions[index],
                elite = plan.elite,
                hidden = plan.hidden
            )
        }

        // ------------------------------------------------------------ Textes & round de survie
        val surviveRounds = surviveRoundsFor(request.objective, request.difficulty)

        val title = when (request.objective) {
            ObjectiveType.ELIMINATE -> "Élimination — ${request.biome.label}"
            ObjectiveType.SABOTAGE -> "Sabotage — ${request.biome.label}"
            ObjectiveType.EXTRACTION -> "Extraction — ${request.biome.label}"
            ObjectiveType.SURVIVE -> "Survie — ${request.biome.label}"
        }
        val objectiveLine = when (request.objective) {
            ObjectiveType.ELIMINATE -> "Éliminez les $actualCount hostiles pour sécuriser le secteur."
            ObjectiveType.SABOTAGE -> "Détruisez les ${objectives.size} relais disséminés dans le secteur ennemi."
            ObjectiveType.EXTRACTION -> "Piratez le terminal de données puis exfiltrez toute l'escouade par la zone d'extraction."
            ObjectiveType.SURVIVE -> "Tenez position pendant $surviveRounds rounds avant l'arrivée des renforts."
        }
        val briefing = buildString {
            append("Mission « $title » (${request.objective.label}). ")
            append("Escouade de $squadSize opérateurs déployée dans ${request.biome.label}, ")
            append("secteur de taille ${request.mapSize.label.lowercase()}. ")
            append("Adversaire : ${request.faction.label}. Difficulté : ${request.difficulty.label}. ")
            append("$actualCount hostiles signalés. ")
            append(objectiveLine)
        }

        return GeneratedMission(
            request = request,
            map = GameMap(width = width, height = height, tiles = builder.tiles, biome = request.biome, seed = request.seed),
            playerSpawns = playerSpawns,
            enemySpawns = enemySpawns,
            objectives = objectives,
            extractionZone = extractionZone,
            surviveRounds = surviveRounds,
            title = title,
            briefing = briefing
        )
    }

    // =========================================================================================
    // Effectifs & composition
    // =========================================================================================

    private fun computeEnemyCount(request: MissionRequest, squadSize: Int): Int {
        val explicit = request.enemyCount
        if (explicit != null) return explicit.coerceIn(1, MAX_ENEMIES)
        val base = when (request.mapSize) {
            MapSize.SMALL -> 4
            MapSize.MEDIUM -> 5
            MapSize.LARGE -> 7
        }
        val densityMod = when (request.density) {
            EnemyDensity.LOW -> -2
            EnemyDensity.NORMAL -> 0
            EnemyDensity.HIGH -> 2
        }
        val squadMod = if (squadSize >= 4 || request.squadSize >= 4) 1 else 0
        return (base + densityMod + request.difficulty.enemyCountModifier + squadMod).coerceIn(2, MAX_ENEMIES)
    }

    private data class EnemyPlan(val archetype: EnemyArchetype, val elite: Boolean, val hidden: Boolean)

    private fun buildComposition(rng: DeterministicRng, request: MissionRequest, count: Int): List<EnemyPlan> {
        if (count <= 0) return emptyList()
        val campaignMission = request.campaignMission ?: 0
        val bossIncluded = when (request.faction) {
            Faction.VOID_SWARM -> count >= 8 || campaignMission >= 6 || request.density == EnemyDensity.HIGH
            Faction.CINDER_LEGION -> count >= 7
            Faction.HUMAN_ARCHIVE -> count >= 7 || campaignMission >= 5 || request.density == EnemyDensity.HIGH
        }
        val bossArchetype = when (request.faction) {
            Faction.HUMAN_ARCHIVE -> EnemyArchetype.HUMAN_COMMANDER
            Faction.VOID_SWARM -> EnemyArchetype.COLOSSUS
            Faction.CINDER_LEGION -> EnemyArchetype.CINDER_COMMANDER
        }
        val roster: List<Pair<EnemyArchetype, Int>> = when (request.faction) {
            Faction.VOID_SWARM -> listOf(
                EnemyArchetype.LARVA to 30,
                EnemyArchetype.VOID_TROOPER to 34,
                EnemyArchetype.SENTINEL to 20,
                EnemyArchetype.SPECTER to 16
            )
            Faction.CINDER_LEGION -> listOf(
                EnemyArchetype.LEGION_MERC to 44,
                EnemyArchetype.LEGION_HEAVY to 30,
                EnemyArchetype.LEGION_SNIPER to 26
            )
            Faction.HUMAN_ARCHIVE -> listOf(
                EnemyArchetype.HUMAN_TROOPER to 34,
                EnemyArchetype.HUMAN_HEAVY to 24,
                EnemyArchetype.HUMAN_SNIPER to 22,
                EnemyArchetype.HUMAN_SPEC_OPS to 20
            )
        }
        val totalWeight = roster.sumOf { it.second }
        val otherCount = if (bossIncluded) count - 1 else count
        val picks = mutableListOf<EnemyArchetype>()
        repeat(otherCount) {
            var roll = rng.nextInt(totalWeight)
            var chosen = roster.last().first
            for ((arch, weight) in roster) {
                if (roll < weight) {
                    chosen = arch
                    break
                }
                roll -= weight
            }
            picks.add(chosen)
        }
        // Au moins deux types distincts dès trois ennemis (hors boss déjà unique).
        if (count >= 3 && picks.size >= 2 && picks.distinct().size < 2) {
            val first = picks.first()
            val alternatives = roster.map { it.first }.filter { it != first }
            if (alternatives.isNotEmpty()) picks[picks.lastIndex] = alternatives[rng.nextInt(alternatives.size)]
        }
        val archetypes = mutableListOf<EnemyArchetype>()
        archetypes.addAll(picks)
        if (bossIncluded) {
            val insertAt = rng.nextInt(archetypes.size + 1)
            archetypes.add(insertAt, bossArchetype)
        }
        val eliteProb = when (request.difficulty) {
            Difficulty.RECRUIT -> 0.05
            Difficulty.VETERAN -> 0.15
            Difficulty.NIGHTMARE -> 0.30
        }
        val maxElites = count / 4
        var elites = 0
        return List(count) { index ->
            val arch = archetypes.getOrElse(index) { roster.first().first }
            val boss = arch.isBoss
            var elite = false
            if (!boss && elites < maxElites && rng.nextBoolean(eliteProb)) {
                elite = true
                elites++
            }
            val hidden = arch == EnemyArchetype.SPECTER || arch == EnemyArchetype.HUMAN_SPEC_OPS
            EnemyPlan(arch, elite, hidden = hidden)
        }
    }

    // =========================================================================================
    // Placement des objectifs & ennemis
    // =========================================================================================

    private fun pickRelayPositions(builder: MapBuilder, rng: DeterministicRng, count: Int, width: Int): List<Pos> {
        val candidates = builder.interiorCells().filter {
            it.x.toDouble() >= width * 0.6 && !builder.isReserved(it)
        }
        repeat(120) {
            val shuffled = builder.shuffled(candidates.toMutableList())
            val chosen = mutableListOf<Pos>()
            for (c in shuffled) {
                if (chosen.all { it.chebyshevTo(c) >= 4 }) {
                    chosen.add(c)
                    if (chosen.size == count) return chosen
                }
            }
        }
        // Repli déterministe (ne devrait jamais être nécessaire).
        val fallback = mutableListOf<Pos>()
        for (c in candidates) {
            if (fallback.all { it.chebyshevTo(c) >= 4 }) {
                fallback.add(c)
                if (fallback.size == count) return fallback
            }
        }
        return candidates.take(count).ifEmpty { listOf(Pos(width - 3, 2)) }
    }

    private fun pickTerminalPosition(builder: MapBuilder, rng: DeterministicRng, width: Int): Pos {
        val candidates = builder.interiorCells().filter {
            it.x.toDouble() >= width * 0.6 && !builder.isReserved(it)
        }
        val shuffled = builder.shuffled(candidates.toMutableList())
        return shuffled.firstOrNull() ?: Pos(width - 3, 2)
    }

    private fun pickEnemyPositions(builder: MapBuilder, rng: DeterministicRng, count: Int): List<Pos> {
        val candidates = builder.interiorCells().filter { p ->
            builder.enemyRegionPredicate(p) && builder.isPassable(p) && !builder.isReserved(p)
        }.toMutableList()
        builder.shuffled(candidates)
        val chosen = mutableListOf<Pos>()
        for (c in candidates) {
            if (chosen.size >= count) break
            if (chosen.all { it.chebyshevTo(c) >= 2 }) chosen.add(c)
        }
        if (chosen.size < count) {
            for (c in candidates) {
                if (chosen.size >= count) break
                if (c !in chosen) chosen.add(c)
            }
        }
        return chosen
    }

    // =========================================================================================
    // Biomes
    // =========================================================================================

    private fun halfCover(): Tile = Tile(TileType.HALF_COVER, 4, 4)

    private fun fullCover(rng: DeterministicRng): Tile {
        val hp = rng.nextInt(5, 7)
        return Tile(TileType.FULL_COVER, hp, hp)
    }

    private fun destructibleWall(rng: DeterministicRng): Tile {
        val hp = rng.nextInt(6, 9)
        return Tile(TileType.WALL, hp, hp)
    }

    private fun solidWall(): Tile = Tile(TileType.WALL, 0, 0)

    private fun barrel(): Tile = Tile.destructible(TileType.EXPLOSIVE, 2)

    private fun dxOf(dir: Int): Int = when (dir) {
        0 -> 1
        1 -> -1
        else -> 0
    }

    private fun dyOf(dir: Int): Int = when (dir) {
        2 -> 1
        3 -> -1
        else -> 0
    }

    /** STATION : cloisons droites, portes, colonnades et caisses de couvert. */
    private fun buildStation(b: MapBuilder, rng: DeterministicRng) {
        val w = b.width
        val h = b.height
        // Cloisons verticales avec portes
        val fractions = if (w >= 22) doubleArrayOf(0.28, 0.5, 0.72) else doubleArrayOf(0.34, 0.66)
        for (f in fractions) {
            val baseX = (w * f).toInt()
            val lx = baseX + rng.nextInt(-1, 2)
            if (lx !in 2 until w - 2) continue
            val doors = HashSet<Int>()
            repeat(1 + rng.nextInt(2)) { doors.add(rng.nextInt(1, h - 1)) }
            var y = 1
            while (y <= h - 2) {
                if (y in doors || rng.nextBoolean(0.08)) {
                    y++
                    continue
                }
                val tile = if (rng.nextBoolean(0.6)) destructibleWall(rng) else solidWall()
                if (b.tryPlaceObstacle(Pos(lx, y), tile)) {
                    if (rng.nextBoolean(0.22) && lx + 1 <= w - 2) {
                        b.tryPlaceObstacle(Pos(lx + 1, y), if (rng.nextBoolean(0.5)) destructibleWall(rng) else solidWall())
                    }
                }
                y++
            }
        }
        // Cloisons horizontales partielles
        val rowCount = if (h >= 13) 2 else 1
        repeat(rowCount) {
            val ly = rng.nextInt(2, h - 2)
            val x0 = rng.nextInt(2, w / 2)
            val x1 = rng.nextInt(w / 2, w - 2)
            val doorX = rng.nextInt(x0, x1 + 1)
            for (x in x0..x1) {
                if (x == doorX || rng.nextBoolean(0.14)) continue
                b.tryPlaceObstacle(Pos(x, ly), if (rng.nextBoolean(0.55)) destructibleWall(rng) else solidWall())
            }
        }
        // Colonnade de piliers
        val pillars = mutableListOf<Pos>()
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            if ((x - 2) % 4 == 0 && (y - 1) % 3 == 0) pillars.add(Pos(x, y))
        }
        b.shuffled(pillars)
        for (p in pillars) {
            if (rng.nextBoolean(0.45)) {
                b.tryPlaceObstacle(p, if (rng.nextBoolean(0.5)) destructibleWall(rng) else solidWall())
            }
        }
    }

    /** COLONY : rochers/couverts bas et hauts, cratères de gravats. */
    private fun buildColony(b: MapBuilder, rng: DeterministicRng) {
        val w = b.width
        val h = b.height
        val interior = (w - 2) * (h - 2)
        val target = (interior * 0.22).toInt()
        var placed = 0
        var attempts = 0
        while (placed < target && attempts < interior * 8) {
            attempts++
            val c = Pos(rng.nextInt(1, w - 1), rng.nextInt(1, h - 1))
            if (!b.isFreeForObstacle(c)) continue
            val roll = rng.nextDouble()
            val kind = when {
                roll < 0.45 -> 0
                roll < 0.82 -> 1
                roll < 0.92 -> 2
                else -> 3
            }
            if (!b.tryPlaceObstacle(c, colonyTile(kind, rng))) continue
            placed++
            val extra = rng.nextInt(0, 3)
            var added = 0
            val offsets = listOf(Pos(1, 0), Pos(-1, 0), Pos(0, 1), Pos(0, -1)).toMutableList()
            b.shuffled(offsets)
            for (off in offsets) {
                if (added >= extra) break
                val n = c.offset(off.x, off.y)
                if (!b.isFreeForObstacle(n)) continue
                if (b.tryPlaceObstacle(n, colonyTile(kind, rng))) {
                    placed++
                    added++
                }
            }
        }
        // Cratères : sol dégagé (RUBBLE) et bordure de petits rochers
        val craterCount = 2 + rng.nextInt(2)
        repeat(craterCount) {
            val cx = rng.nextInt(2, w - 2)
            val cy = rng.nextInt(2, h - 2)
            val radius = rng.nextInt(1, 3)
            for (dy in -radius..radius) for (dx in -radius..radius) {
                if (abs(dx) + abs(dy) > radius) continue
                b.tryPaintRubble(Pos(cx + dx, cy + dy))
            }
            val rim = mutableListOf<Pos>()
            for (dy in -radius - 1..radius + 1) for (dx in -radius - 1..radius + 1) {
                if (abs(dx) + abs(dy) == radius + 1) rim.add(Pos(cx + dx, cy + dy))
            }
            b.shuffled(rim)
            for (r in rim) {
                if (!rng.nextBoolean(0.30)) continue
                if (!b.isFreeForObstacle(r)) continue
                val tile = if (rng.nextBoolean(0.35)) fullCover(rng) else halfCover()
                if (b.tryPlaceObstacle(r, tile)) placed++
            }
        }
    }

    private fun colonyTile(kind: Int, rng: DeterministicRng): Tile = when (kind) {
        0 -> halfCover()
        1 -> fullCover(rng)
        2 -> solidWall()
        else -> destructibleWall(rng)
    }

    /** HIVE : crêtes organiques sinueuses formant des couloirs tortueux. */
    private fun buildHive(b: MapBuilder, rng: DeterministicRng) {
        val w = b.width
        val h = b.height
        val interior = (w - 2) * (h - 2)
        val target = (interior * 0.22).toInt()
        var placed = 0
        var attempts = 0
        while (placed < target && attempts < 10) {
            attempts++
            var x = rng.nextInt(1, w - 1)
            var y = rng.nextInt(1, h - 1)
            var dir = rng.nextInt(0, 4)
            val length = 3 + rng.nextInt(6)
            for (step in 0 until length) {
                if (placed >= target) break
                if (!rng.nextBoolean(0.18)) {
                    val roll = rng.nextDouble()
                    val tile = when {
                        roll < 0.40 -> destructibleWall(rng)
                        roll < 0.68 -> fullCover(rng)
                        roll < 0.90 -> halfCover()
                        else -> solidWall()
                    }
                    if (b.tryPlaceObstacle(Pos(x, y), tile)) placed++
                    if (rng.nextBoolean(0.30)) {
                        val side = if (rng.nextBoolean(0.5)) Pos(x + 1, y) else Pos(x, y + 1)
                        val sideTile = if (rng.nextBoolean(0.45)) fullCover(rng) else halfCover()
                        if (b.tryPlaceObstacle(side, sideTile)) placed++
                    }
                }
                if (rng.nextBoolean(0.35)) dir = (dir + if (rng.nextBoolean(0.5)) 1 else 3) % 4
                var nx = x + dxOf(dir)
                var ny = y + dyOf(dir)
                if (nx !in 1 until w - 1 || ny !in 1 until h - 1) {
                    dir = (dir + 2) % 4
                    nx = x + dxOf(dir)
                    ny = y + dyOf(dir)
                    if (nx !in 1 until w - 1 || ny !in 1 until h - 1) break
                }
                x = nx
                y = ny
            }
        }
    }

    // =========================================================================================
    // Couverts & barils
    // =========================================================================================

    private fun scatterCover(b: MapBuilder, rng: DeterministicRng) {
        val interior = (b.width - 2) * (b.height - 2)
        val halfTarget = max(5, (interior * 0.05).toInt())
        val fullTarget = max(5, (interior * 0.045).toInt())
        var half = b.countType(TileType.HALF_COVER)
        var full = b.countType(TileType.FULL_COVER)
        if (half >= halfTarget && full >= fullTarget) return
        val free = b.interiorCells().filter {
            b.tileAt(it).type == TileType.FLOOR && !b.isReserved(it)
        }.toMutableList()
        val preferred = free.filter { p ->
            p.neighbors().any { n ->
                b.isInterior(n) && when (b.tileAt(n).type) {
                    TileType.WALL, TileType.HALF_COVER, TileType.FULL_COVER -> true
                    else -> false
                }
            } || b.protectedTargets.any { it.chebyshevTo(p) in 2..3 }
        }.toMutableList()
        b.shuffled(preferred)
        b.shuffled(free)
        val ordered = ArrayList<Pos>(preferred.size + free.size)
        ordered.addAll(preferred)
        ordered.addAll(free)
        var index = 0
        for (p in ordered) {
            if (half >= halfTarget && full >= fullTarget) break
            if (b.tileAt(p).type != TileType.FLOOR || b.isReserved(p)) continue
            val wantHalf = when {
                half >= halfTarget -> false
                full >= fullTarget -> true
                else -> index % 2 == 0
            }
            val tile = if (wantHalf) halfCover() else fullCover(rng)
            if (b.tryPlaceObstacle(p, tile)) {
                if (wantHalf) half++ else full++
            }
            index++
        }
    }

    private fun placeExplosives(
        b: MapBuilder,
        rng: DeterministicRng,
        spawns: List<Pos>,
        objectives: List<Objective>
    ) {
        val groups = when {
            b.width <= 16 -> 2
            b.width <= 20 -> 3
            else -> 4
        }
        fun barrelAllowed(p: Pos): Boolean {
            if (!b.isInterior(p) || b.isReserved(p)) return false
            if (b.tileAt(p).type != TileType.FLOOR) return false
            if (spawns.any { it.chebyshevTo(p) <= 1 }) return false
            if (objectives.any { it.pos.chebyshevTo(p) <= 1 }) return false
            return true
        }
        val centers = b.interiorCells().filter { barrelAllowed(it) }.toMutableList()
        b.shuffled(centers)
        var placedGroups = 0
        var cursor = 0
        var attempts = 0
        while (placedGroups < groups && attempts < 60 && cursor < centers.size) {
            val center = centers[cursor++]
            attempts++
            if (!barrelAllowed(center)) continue
            if (!b.tryPlaceObstacle(center, barrel())) continue
            val extra = rng.nextInt(0, 3)
            var added = 0
            val neighbors = listOf(
                Pos(1, 0), Pos(-1, 0), Pos(0, 1), Pos(0, -1),
                Pos(1, 1), Pos(-1, -1), Pos(1, -1), Pos(-1, 1)
            ).map { center.offset(it.x, it.y) }.toMutableList()
            b.shuffled(neighbors)
            for (n in neighbors) {
                if (added >= extra) break
                if (!barrelAllowed(n)) continue
                if (b.tryPlaceObstacle(n, barrel())) added++
            }
            placedGroups++
        }
    }
}

// =============================================================================================
// Constructeur de grille avec invariants de connexité
// =============================================================================================

private class MapBuilder(val width: Int, val height: Int, val rng: DeterministicRng) {

    val tiles: MutableList<Tile> = MutableList(width * height) { index ->
        val x = index % width
        val y = index / width
        if (x == 0 || y == 0 || x == width - 1 || y == height - 1) Tile(TileType.VOID) else Tile(TileType.FLOOR)
    }
    private val reserved = BooleanArray(width * height)
    val protectedTargets = mutableListOf<Pos>()
    var enemyRegionPredicate: (Pos) -> Boolean = { false }
    var enemyReserve: Int = 0

    fun idx(p: Pos): Int = p.y * width + p.x
    fun isInterior(p: Pos): Boolean = p.x in 1 until width - 1 && p.y in 1 until height - 1
    fun tileAt(p: Pos): Tile = tiles[idx(p)]
    fun reserve(p: Pos) { if (isInterior(p)) reserved[idx(p)] = true }
    fun isReserved(p: Pos): Boolean = isInterior(p) && reserved[idx(p)]
    fun isPassable(p: Pos): Boolean {
        val type = tileAt(p).type
        return type == TileType.FLOOR || type == TileType.RUBBLE
    }
    fun interiorCells(): List<Pos> {
        val result = ArrayList<Pos>((width - 2) * (height - 2))
        for (y in 1 until height - 1) for (x in 1 until width - 1) result.add(Pos(x, y))
        return result
    }
    fun isFreeForObstacle(p: Pos): Boolean =
        isInterior(p) && !reserved[idx(p)] && tiles[idx(p)].type == TileType.FLOOR

    fun <T> shuffled(list: MutableList<T>): MutableList<T> {
        for (i in list.size - 1 downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = list[i]
            list[i] = list[j]
            list[j] = tmp
        }
        return list
    }

    fun countType(type: TileType): Int = tiles.count { it.type == type }

    private fun passableIndex(index: Int): Boolean {
        val t = tiles[index].type
        return t == TileType.FLOOR || t == TileType.RUBBLE
    }

    /** Toutes les cases praticables forment-elles une unique composante 4-connexe ? */
    fun passableConnected(): Boolean {
        var start = -1
        var total = 0
        for (i in tiles.indices) if (passableIndex(i)) {
            total++
            if (start < 0) start = i
        }
        if (total <= 1) return true
        val seen = BooleanArray(tiles.size)
        val queue = IntArray(tiles.size)
        var head = 0
        var tail = 0
        seen[start] = true
        queue[tail++] = start
        var visited = 0
        while (head < tail) {
            val i = queue[head++]
            visited++
            val x = i % width
            val y = i / width
            if (x > 0) {
                val n = i - 1
                if (!seen[n] && passableIndex(n)) { seen[n] = true; queue[tail++] = n }
            }
            if (x < width - 1) {
                val n = i + 1
                if (!seen[n] && passableIndex(n)) { seen[n] = true; queue[tail++] = n }
            }
            if (y > 0) {
                val n = i - width
                if (!seen[n] && passableIndex(n)) { seen[n] = true; queue[tail++] = n }
            }
            if (y < height - 1) {
                val n = i + width
                if (!seen[n] && passableIndex(n)) { seen[n] = true; queue[tail++] = n }
            }
        }
        return visited == total
    }

    fun countEligiblePassable(): Int {
        var count = 0
        for (i in tiles.indices) {
            if (!passableIndex(i)) continue
            val p = Pos(i % width, i / width)
            if (p.x == 0 || p.y == 0 || p.x == width - 1 || p.y == height - 1) continue
            if (enemyRegionPredicate(p)) count++
        }
        return count
    }

    fun countEligibleTotal(): Int {
        var count = 0
        for (y in 1 until height - 1) for (x in 1 until width - 1) {
            if (enemyRegionPredicate(Pos(x, y))) count++
        }
        return count
    }

    private fun constraintsHold(pos: Pos): Boolean {
        // Chaque objectif conserve au moins deux approches praticables.
        for (obj in protectedTargets) {
            if (pos.manhattanTo(obj) == 1) {
                var passableNeighbors = 0
                for (n in obj.neighbors()) {
                    if (n.x in 0 until width && n.y in 0 until height && isPassable(n)) passableNeighbors++
                }
                if (passableNeighbors < 2) return false
            }
        }
        // Assez de cases libres dans la zone ennemie pour le déploiement.
        if (enemyRegionPredicate(pos) && countEligiblePassable() < enemyReserve) return false
        return passableConnected()
    }

    /** Pose un obstacle uniquement s'il ne coupe aucune zone nécessaire ; sinon la pose est annulée. */
    fun tryPlaceObstacle(pos: Pos, tile: Tile): Boolean {
        if (!isFreeForObstacle(pos)) return false
        val i = idx(pos)
        tiles[i] = tile
        if (!constraintsHold(pos)) {
            tiles[i] = Tile(TileType.FLOOR)
            return false
        }
        return true
    }

    /** Peint une case de sol dégagé (RUBBLE), uniquement hors zones réservées. */
    fun tryPaintRubble(pos: Pos) {
        if (!isInterior(pos)) return
        val i = idx(pos)
        if (reserved[i]) return
        if (tiles[i].type != TileType.FLOOR) return
        tiles[i] = Tile(TileType.RUBBLE)
    }
}
