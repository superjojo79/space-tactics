package com.spacetactics.core.battle

import com.spacetactics.core.model.AbilityType
import com.spacetactics.core.model.ActionResult
import com.spacetactics.core.model.DeterministicRng
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.EnemyArchetype
import com.spacetactics.core.model.GeneratedMission
import com.spacetactics.core.model.Objective
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.Phase
import com.spacetactics.core.model.Pos
import com.spacetactics.core.model.SquadBonuses
import com.spacetactics.core.model.Team
import com.spacetactics.core.model.Tile
import com.spacetactics.core.model.TileType
import com.spacetactics.core.model.Unit
import com.spacetactics.core.model.UnitCatalog
import com.spacetactics.core.model.UnitReport
import com.spacetactics.core.model.clampInt
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Plan de déplacement : coût en cases et chemin (hors départ, arrivée incluse). */
data class MovePlan(val cost: Int, val path: List<Pos>)

/**
 * Résultat visuel d'un tir résolu (tir direct, relais ou tir de réaction).
 * L'interface la consomme pour tracer le projectile et l'impact sans relire le journal.
 */
data class ShotEvent(
    val attackerId: Int,
    val attackerTeam: Team,
    val from: Pos,
    val to: Pos,
    val hit: Boolean,
    val critical: Boolean,
    val damage: Int,
    val killed: Boolean,
    val shielded: Boolean,
    val objective: Boolean = false,
    /** Dégâts absorbés par le bouclier de premier coup sur ce tir (0 si aucun). */
    val absorbed: Int = 0
)

/**
 * Fournisseur d'actions ennemies, implémenté hors de `core.battle` pour éviter tout cycle
 * de packages. Le moteur ne connaît que ce contrat ; l'IA concrète est injectée par
 * l'appelant (fabrique ou constructeur).
 */
fun interface EnemyActionProvider {
    fun takeAction(engine: BattleEngine, unit: Unit): ActionResult
}

/**
 * Moteur de combat tactique au tour par tour, déterministe.
 *
 * Règles de phase : les joueurs n'agissent qu'en phase PLAYER, les ennemis qu'en phase ENEMY
 * (via [EnemyActionProvider]). Toute action invalide retourne [ActionResult] avec
 * success = false sans modifier l'état.
 *
 * Modèle de mutation : les entités de [state] sont mutées en place derrière les méthodes
 * du moteur ; les références détenues par les appelants restent donc à jour.
 */
class BattleEngine(
    val state: BattleState,
    restoredRngState: Long? = null,
    val enemyActions: EnemyActionProvider? = null
) {

    private val pendingShots = ArrayDeque<ShotEvent>()

    /**
     * Tous les tirs résolus depuis le dernier appel, dans l'ordre chronologique.
     * L'interface les consomme pour enchaîner chaque animation ; la file est vidée.
     */
    fun consumeShotEvents(): List<ShotEvent> {
        if (pendingShots.isEmpty()) return emptyList()
        val events = pendingShots.toList()
        pendingShots.clear()
        return events
    }

    companion object {
        private const val RNG_SALT = 0x5DEECE66DL
        private const val LOG_LIMIT = 80
        private const val OVERWATCH_PENALTY = 10
        private const val MAX_CHAIN_DEPTH = 10
        private const val ENEMY_TURN_GUARD = 200
        private const val HIDDEN_REVEAL_PLAYER = 3
        private const val HIDDEN_REVEAL_ENEMY = 4
        private const val HIDDEN_SHOOT_RANGE = 2
        private const val DETECTION_RANGE = 8
        private const val HUNKER_PENALTY = 20
        private const val STEADY_AIM_BONUS = 25
        private const val MARK_BASE_BONUS = 20
        private const val FRAG_RANGE = 5
        private const val FRAG_DAMAGE = 4
        private const val EXPLOSION_RADIUS = 2
        private const val EXPLOSION_UNIT_DAMAGE = 4
        private const val EXPLOSION_TILE_DAMAGE = 3
        private const val REPAIR_RANGE = 6
        private const val REPAIR_BASE = 5
        private const val MARK_RANGE = 9
        private const val MARK_ROUNDS = 2
        private const val RELAY_INTERACT_DAMAGE = 5

        /**
         * Construit une bataille à partir d'une mission générée.
         *
         * [enemyActions] reste optionnel : sans fournisseur, le tour ennemi ne peut pas être
         * joué et [runNextEnemyAction] retourne null sans modifier l'état.
         */
        fun create(
            mission: GeneratedMission,
            squad: List<Unit>,
            doctrine: SquadBonuses = SquadBonuses(),
            seed: Long = mission.request.seed,
            enemyActions: EnemyActionProvider? = null
        ): BattleEngine {
            val map = mission.map.copyMap()
            val objectives = mission.objectives.map { it.copy() }.toMutableList()
            val units = mutableListOf<Unit>()

            // Opérateurs : copies profondes placées aux points de déploiement (mêmes indices).
            squad.forEachIndexed { index, original ->
                val unit = original.copy()
                val spawn = when {
                    mission.playerSpawns.isEmpty() -> original.pos
                    index < mission.playerSpawns.size -> mission.playerSpawns[index]
                    else -> mission.playerSpawns.last()
                }
                unit.moveTo(spawn)
                unit.alive = true
                unit.ap = 2
                unit.acted = false
                unit.shootUsed = false
                unit.overwatch = false
                unit.hunkered = false
                unit.steadyAim = false
                unit.markedRounds = 0
                units.add(unit)
            }

            // Hostiles : créés depuis le catalogue, ids croissants après l'escouade.
            var nextId = (squad.maxOfOrNull { it.id } ?: 0) + 1
            val difficulty: Difficulty = mission.request.difficulty
            for (spawn in mission.enemySpawns) {
                val hidden = spawn.hidden &&
                    (spawn.archetype == EnemyArchetype.SPECTER || spawn.archetype == EnemyArchetype.HUMAN_SPEC_OPS)
                val enemy = UnitCatalog.enemyUnit(
                    archetype = spawn.archetype,
                    id = nextId++,
                    difficulty = difficulty,
                    elite = spawn.elite,
                    hidden = hidden
                )
                enemy.moveTo(spawn.pos)
                enemy.ap = 0
                enemy.acted = true
                units.add(enemy)
            }

            val initialLog = mutableListOf<String>()
            initialLog.add("Mission « ${mission.title} » — objectif : ${mission.request.objective.label}.")
            initialLog.add(
                "Déploiement terminé : ${squad.size} opérateur(s), ${mission.enemySpawns.size} hostile(s). " +
                    "Tour 1 — à vous d'agir."
            )

            val battleState = BattleState(
                mission = mission,
                map = map,
                units = units,
                objectives = objectives,
                extractionZone = mission.extractionZone.toList(),
                objectiveType = mission.request.objective,
                surviveRounds = mission.surviveRounds,
                round = 1,
                phase = Phase.PLAYER,
                doctrine = doctrine,
                seed = seed,
                log = initialLog,
                resultReason = ""
            )
            return BattleEngine(battleState, enemyActions = enemyActions)
        }
    }

    /**
     * Générateur déterministe propre à la bataille (state.seed reste immuable).
     * Lors d'une restauration, [restoredRngState] réinjecte la position exacte du générateur
     * capturée par [rngState] pour que la suite de la bataille reste identique.
     */
    private val rng = DeterministicRng(state.seed xor RNG_SALT).also { generator ->
        if (restoredRngState != null) generator.restoreState(restoredRngState)
    }

    /** Instantané de l'état du générateur, à persister avec [state]. */
    fun rngState(): Long = rng.snapshotState()

    // ---------------------------------------------------------------------------------------------
    // Accès et journal
    // ---------------------------------------------------------------------------------------------

    fun unit(id: Int): Unit? = state.units.firstOrNull { it.id == id }

    fun unitAt(pos: Pos, includeDead: Boolean = false): Unit? =
        state.units.firstOrNull { it.x == pos.x && it.y == pos.y && (includeDead || it.alive) }

    fun livingUnits(team: Team): List<Unit> =
        state.units.filter { it.team == team && it.alive }

    private fun log(message: String) {
        state.log.add(message)
        while (state.log.size > LOG_LIMIT) state.log.removeAt(0)
    }

    private fun phaseFor(team: Team): Phase = if (team == Team.PLAYER) Phase.PLAYER else Phase.ENEMY

    private fun isTerminalPhase(): Boolean =
        state.phase == Phase.VICTORY || state.phase == Phase.DEFEAT

    /** Vérifie qu'une unité peut agir maintenant ; retourne null si ok, sinon la raison. */
    private fun actionBlockReason(unit: Unit?): String? {
        if (isTerminalPhase()) return "La bataille est terminée."
        if (unit == null) return "Unité introuvable."
        if (!unit.alive) return "${unit.name} est hors de combat."
        if (state.phase != phaseFor(unit.team)) {
            return if (unit.team == Team.PLAYER) "Ce n'est pas le tour des opérateurs."
            else "Ce n'est pas le tour des hostiles."
        }
        if (unit.ap <= 0) return "${unit.name} n'a plus de point d'action."
        return null
    }

    /** Met à jour en place les PV et la destruction d'un objectif de l'état. */
    private fun updateObjectiveHp(objective: Objective, newHp: Int) {
        val target = state.objectives.firstOrNull { it.id == objective.id } ?: return
        target.destroyed = target.destroyed || newHp <= 0
        target.hp = max(0, newHp)
    }

    /** Crédite des éliminations en place ; les références détenues par les appelants restent valides. */
    private fun addKills(unitId: Int, count: Int = 1) {
        if (count <= 0) return
        val unit = state.units.firstOrNull { it.id == unitId } ?: return
        unit.kills += count
    }

    // ---------------------------------------------------------------------------------------------
    // Portée, ligne de vue, couvert
    // ---------------------------------------------------------------------------------------------

    fun coverFor(targetPos: Pos, attackerPos: Pos): Int = state.map.coverBonus(targetPos, attackerPos)

    /** Ligne de vue par tracé de Bresenham ; seuls les murs bloquent, extrémités exclues. */
    fun hasLineOfSight(from: Pos, to: Pos): Boolean {
        if (!state.map.inBounds(from) || !state.map.inBounds(to)) return false
        if (from == to) return true
        var x = from.x
        var y = from.y
        val dx = abs(to.x - from.x)
        val dy = abs(to.y - from.y)
        val sx = if (from.x < to.x) 1 else if (from.x > to.x) -1 else 0
        val sy = if (from.y < to.y) 1 else if (from.y > to.y) -1 else 0
        var err = dx - dy
        var guard = 0
        while (guard++ < 10_000) {
            val current = Pos(x, y)
            if (current != from && current != to) {
                val tile = state.map.tileAt(current) ?: return false
                if (tile.blocksLineOfSight) return false
            }
            if (x == to.x && y == to.y) return true
            val e2 = 2 * err
            if (e2 > -dy) {
                err -= dy
                x += sx
            }
            if (e2 < dx) {
                err += dx
                y += sy
            }
        }
        return false
    }

    private fun rangePenalty(distance: Int, optimalRange: Int): Int {
        if (distance <= optimalRange) return 0
        return min(18, 3 * (distance - optimalRange))
    }

    /** Chances de toucher (0..100) depuis la position actuelle de l'attaquant. */
    fun hitChance(attackerId: Int, targetId: Int, overwatchPenalty: Int = 0): Int {
        val attacker = unit(attackerId) ?: return 0
        return hitChanceFrom(attackerId, attacker.pos, targetId, overwatchPenalty)
    }

    /**
     * Chances de toucher depuis [from] (utile pour l'IA / l'aperçu avant déplacement).
     * Retourne 0 si la cible est invalide, hors portée, sans ligne de vue ou cachée au-delà de 2 cases.
     */
    fun hitChanceFrom(attackerId: Int, from: Pos, targetId: Int, overwatchPenalty: Int = 0): Int {
        val attacker = unit(attackerId) ?: return 0
        val target = unit(targetId) ?: return 0
        if (!attacker.alive || !target.alive) return 0
        if (attacker.team == target.team) return 0
        if (!state.map.inBounds(from)) return 0
        val distance = from.chebyshevTo(target.pos)
        if (distance < 1 || distance > attacker.weapon.range) return 0
        if (target.hidden && distance > HIDDEN_SHOOT_RANGE) return 0
        if (!hasLineOfSight(from, target.pos)) return 0

        val weapon = attacker.weapon
        var total = attacker.aim + weapon.aimBonus
        total -= rangePenalty(distance, weapon.optimalRange)
        total -= coverFor(target.pos, from)
        if (target.hunkered) total -= HUNKER_PENALTY
        total -= overwatchPenalty
        if (attacker.steadyAim) total += STEADY_AIM_BONUS
        if (target.markedRounds > 0) total += markBonusFor(attacker.team)
        return clampInt(total, 5, 95)
    }

    fun canShootAt(attackerId: Int, targetId: Int): Boolean {
        val attacker = unit(attackerId) ?: return false
        val target = unit(targetId) ?: return false
        if (!attacker.alive || !target.alive) return false
        if (attacker.team == target.team) return false
        if (state.phase != phaseFor(attacker.team)) return false
        if (attacker.ap <= 0 || attacker.shootUsed) return false
        return hitChance(attackerId, targetId) > 0
    }

    // ---------------------------------------------------------------------------------------------
    // Helpers de consultation (source unique des règles pour l'interface et l'IA)
    // ---------------------------------------------------------------------------------------------

    /** Distance maximale (incluse) à laquelle une unité cachée reste ciblable. */
    fun hiddenShootRange(): Int = HIDDEN_SHOOT_RANGE

    /** Réduction de chances de toucher appliquée à une cible accroupie. */
    fun hunkerPenalty(): Int = HUNKER_PENALTY

    /** Bonus de chances de toucher apporté par la visée stable. */
    fun steadyAimBonus(): Int = STEADY_AIM_BONUS

    /** Dégâts infligés à un relais par une interaction de sabotage. */
    fun relayInteractDamage(): Int = RELAY_INTERACT_DAMAGE

    /** Distance maximale (incluse) à laquelle un allié ennemi détecte un camouflage. */
    fun detectionRange(): Int = DETECTION_RANGE

    /** Portée maximale de lancement d'une grenade. */
    fun grenadeRange(): Int = FRAG_RANGE

    /** Rayon d'effet d'une grenade selon l'équipe (bonus de doctrine réservé au joueur). */
    fun grenadeRadius(team: Team): Int = 1 + if (team == Team.PLAYER) state.doctrine.grenadeRadiusBonus else 0

    /** Dégâts d'une grenade selon l'équipe (bonus de doctrine réservé au joueur). */
    fun grenadeDamage(team: Team): Int = FRAG_DAMAGE + if (team == Team.PLAYER) state.doctrine.grenadeDamageBonus else 0

    /** Portée maximale de la nano-réparation. */
    fun repairRange(): Int = REPAIR_RANGE

    /** Montant soigné par nano-réparation avant plafonnement aux PV maximum. */
    fun repairAmount(): Int = REPAIR_BASE + state.doctrine.repairBonus

    /** Portée maximale du marquage. */
    fun markRange(): Int = MARK_RANGE

    /** Durée en tours du marquage. */
    fun markRounds(): Int = MARK_ROUNDS

    /** Bonus de visée accordé contre une cible marquée (doctrine réservée au joueur). */
    fun markBonusFor(team: Team): Int = MARK_BASE_BONUS + if (team == Team.PLAYER) state.doctrine.markBonus else 0

    /**
     * Chance de toucher un relais actif avec [unitId], identique au calcul appliqué par
     * [shootObjective] : 80 % de base, pénalité de distance, bonus de visée stable, borné 5..95.
     * Retourne 0 si l'unité ou le relais est introuvable, hors de portée ou sans ligne de vue.
     */
    fun objectiveHitChance(unitId: Int, objectiveId: Int): Int {
        val attacker = unit(unitId) ?: return 0
        if (!attacker.alive) return 0
        val objective = state.objectives.firstOrNull { it.id == objectiveId && it.isActiveRelay } ?: return 0
        val distance = attacker.pos.chebyshevTo(objective.pos)
        if (distance > attacker.weapon.range) return 0
        if (!hasLineOfSight(attacker.pos, objective.pos)) return 0
        return objectiveHitChanceFrom(attacker, objective)
    }

    /**
     * Éligibilité d'un tir sur relais : relais actif, unité vivante, action disponible
     * (PA et tir non utilisés), portée et ligne de vue valides.
     */
    fun canTargetObjective(unitId: Int, objectiveId: Int): Boolean {
        val attacker = unit(unitId) ?: return false
        if (!attacker.alive || attacker.shootUsed || attacker.ap <= 0) return false
        val objective = state.objectives.firstOrNull { it.id == objectiveId && it.isActiveRelay } ?: return false
        val distance = attacker.pos.chebyshevTo(objective.pos)
        return distance in 1..attacker.weapon.range && hasLineOfSight(attacker.pos, objective.pos)
    }

    /** Vrai si un ennemi vivant de [unitId] voit sa case à [detectionRange] cases ou moins. */
    fun isSpotted(unitId: Int): Boolean {
        val unit = unit(unitId) ?: return false
        if (!unit.alive) return false
        return state.units.any { enemy ->
            enemy.alive && enemy.team != unit.team &&
                enemy.pos.chebyshevTo(unit.pos) <= DETECTION_RANGE &&
                hasLineOfSight(enemy.pos, unit.pos)
        }
    }

    /** Vrai si [unitId] peut se camoufler immédiatement (vivante, visible, pas déjà cachée). */
    fun canHide(unitId: Int): Boolean {
        val unit = unit(unitId) ?: return false
        return unit.alive && !unit.hidden && !isSpotted(unitId)
    }

    /** Vrai si [targetPos] est un allié blessé valide pour la nano-réparation de [unitId]. */
    fun canRepair(unitId: Int, targetPos: Pos): Boolean {
        val user = unit(unitId) ?: return false
        if (!user.alive) return false
        if (user.pos.chebyshevTo(targetPos) > REPAIR_RANGE) return false
        val ally = unitAt(targetPos) ?: return false
        return ally.team == user.team && ally.id != user.id && ally.hp < ally.maxHp
    }

    /**
     * Allié à portée et déjà au maximum de ses PV, cible explicitement refusée par
     * [useAbility] (permet à l'interface d'afficher le même motif sans dupliquer la règle).
     */
    fun fullHpRepairTarget(unitId: Int, targetPos: Pos): Unit? {
        val user = unit(unitId) ?: return null
        if (!user.alive) return null
        if (user.pos.chebyshevTo(targetPos) > REPAIR_RANGE) return null
        val ally = unitAt(targetPos) ?: return null
        if (ally.team != user.team || ally.id == user.id || ally.hp < ally.maxHp) return null
        return ally
    }

    /** Vrai si [targetPos] contient un ennemi vivant marquable en ligne de vue par [unitId]. */
    fun canMark(unitId: Int, targetPos: Pos): Boolean {
        val user = unit(unitId) ?: return false
        if (!user.alive) return false
        if (user.pos.chebyshevTo(targetPos) > MARK_RANGE) return false
        if (!hasLineOfSight(user.pos, targetPos)) return false
        val target = unitAt(targetPos) ?: return false
        return target.team != user.team
    }

    // ---------------------------------------------------------------------------------------------
    // Déplacement
    // ---------------------------------------------------------------------------------------------

    /**
     * Cases atteignables en Dijkstra 4 directions (coût 1 par case). La case de départ est incluse
     * avec un chemin vide. Les cases bloquantes et les unités vivantes sont infranchissables
     * (l'unité elle-même est ignorée pour permettre la planification d'un second déplacement).
     */
    fun reachableTiles(unitId: Int, from: Pos? = null, budget: Int? = null): Map<Pos, MovePlan> {
        val unit = unit(unitId) ?: return emptyMap()
        if (!unit.alive) return emptyMap()
        val start = from ?: unit.pos
        if (!state.map.inBounds(start)) return emptyMap()

        val maxCost = max(0, budget ?: unit.mobility)
        val occupied = HashSet<Pos>()
        for (u in state.units) {
            if (u.alive && u.id != unitId) occupied.add(u.pos)
        }

        val dist = HashMap<Pos, Int>()
        val prev = HashMap<Pos, Pos>()
        val order = ArrayList<Pos>()
        dist[start] = 0
        order.add(start)
        if (state.map.passable(start)) {
            var head = 0
            while (head < order.size) {
                val current = order[head++]
                val currentCost = dist.getValue(current)
                if (currentCost >= maxCost) continue
                for (next in orderedNeighbors(current)) {
                    if (!state.map.passable(next)) continue
                    if (occupied.contains(next)) continue
                    val existing = dist[next]
                    if (existing != null && existing <= currentCost + 1) continue
                    dist[next] = currentCost + 1
                    prev[next] = current
                    order.add(next)
                }
            }
        }

        val result = LinkedHashMap<Pos, MovePlan>()
        for (pos in order) {
            val cost = dist.getValue(pos)
            val path = ArrayList<Pos>()
            var cur: Pos? = pos
            while (cur != null && cur != start) {
                path.add(cur)
                cur = prev[cur]
            }
            path.reverse()
            result[pos] = MovePlan(cost, path)
        }
        return result.toMap()
    }

    private fun orderedNeighbors(pos: Pos): List<Pos> = listOf(
        Pos(pos.x, pos.y - 1),
        Pos(pos.x - 1, pos.y),
        Pos(pos.x + 1, pos.y),
        Pos(pos.x, pos.y + 1)
    )

    fun moveUnit(unitId: Int, target: Pos): ActionResult {
        val unit = unit(unitId)
        actionBlockReason(unit)?.let { return ActionResult.ko(it) }
        unit!!
        val plan = reachableTiles(unitId)[target]
            ?: return ActionResult.ko("Destination inatteignable en (${target.x}, ${target.y}).")
        if (plan.path.isEmpty()) return ActionResult.ko("${unit.name} est déjà sur cette case.")

        // Mutation : coût d'1 AP, l'unité se révèle et abandonne sa posture accroupie.
        unit.ap -= 1
        unit.hidden = false
        unit.hunkered = false

        log("${unit.name} se déplace en (${target.x}, ${target.y}).")
        for (step in plan.path) {
            if (!unit.alive) break
            unit.moveTo(step)
            triggerOverwatch(unit)
        }
        if (!unit.alive) {
            unit.ap = 0
        }
        updateOutcome()
        return ActionResult.ok(
            if (unit.alive) "${unit.name} se déplace en (${target.x}, ${target.y})."
            else "${unit.name} est abattu pendant son déplacement."
        )
    }

    /** Réactions d'overwatch : chaque hostile en alerte qui voit le déplaceur tire une fois. */
    private fun triggerOverwatch(mover: Unit) {
        if (!mover.alive) return
        val watchers = state.units.filter { it.alive && it.team != mover.team && it.overwatch }
        for (watcher in watchers) {
            if (!mover.alive) return
            if (!watcher.alive || !watcher.overwatch) continue
            val overwatchPenalty = OVERWATCH_PENALTY - if (watcher.team == Team.PLAYER) state.doctrine.overwatchBonus else 0
            val chance = hitChanceFrom(watcher.id, watcher.pos, mover.id, overwatchPenalty)
            if (chance <= 0) continue
            watcher.overwatch = false
            watcher.hidden = false
            watcher.steadyAim = false
            log("${watcher.name} ouvre le feu en réaction sur ${mover.name} (${chance}% de chances).")
            val resolution = resolveShot(watcher, mover, chance)
            if (resolution.killed) {
                addKills(watcher.id, 1)
                return
            }
        }
    }

    fun endUnitTurn(unitId: Int): ActionResult {
        val unit = unit(unitId)
        actionBlockReason(unit)?.let { return ActionResult.ko(it) }
        unit!!
        unit.ap = 0
        unit.acted = true
        log("${unit.name} passe son tour.")
        return ActionResult.ok("${unit.name} passe son tour.")
    }

    // ---------------------------------------------------------------------------------------------
    // Tir
    // ---------------------------------------------------------------------------------------------

    private data class ShotResolution(
        val hit: Boolean,
        val critical: Boolean,
        val damage: Int,
        val killed: Boolean,
        val shielded: Boolean,
        val absorbed: Int = 0
    )

    /** Résultat de l'absorption du premier coup : dégâts restant à appliquer aux PV. */
    private data class ShieldAbsorption(val hpDamage: Int, val absorbed: Int) {
        val shielded: Boolean get() = absorbed > 0
    }

    /**
     * Consomme le bouclier de premier coup s'il est actif et absorbe au plus sa capacité.
     * Le surplus éventuel est retourné dans [ShieldAbsorption.hpDamage].
     */
    private fun absorbFirstHit(target: Unit, dealt: Int): ShieldAbsorption {
        if (target.shieldLeft <= 0) return ShieldAbsorption(hpDamage = dealt, absorbed = 0)
        val absorbed = min(target.shieldLeft, dealt)
        target.shieldLeft = 0
        return ShieldAbsorption(hpDamage = dealt - absorbed, absorbed = absorbed)
    }

    private fun rollDamage(minDamage: Int, maxDamage: Int): Int {
        val lo = min(minDamage, maxDamage)
        val hi = max(minDamage, maxDamage)
        return if (hi <= lo) lo else rng.nextInt(lo, hi + 1)
    }

    /** Résout un tir complet : toucher, critique, dégâts, armure, bouclier adaptatif, mort. */
    private fun resolveShot(attacker: Unit, target: Unit, chance: Int): ShotResolution {
        val roll = rng.nextInt(100)
        if (roll >= chance) {
            pendingShots.addLast(
                ShotEvent(
                    attackerId = attacker.id, attackerTeam = attacker.team, from = attacker.pos, to = target.pos,
                    hit = false, critical = false, damage = 0, killed = false, shielded = false
                )
            )
            log("${attacker.name} manque ${target.name} (${chance}% de chances).")
            return ShotResolution(hit = false, critical = false, damage = 0, killed = false, shielded = false)
        }
        var raw = rollDamage(attacker.weapon.minDamage, attacker.weapon.maxDamage)
        val critical = rng.nextInt(100) < attacker.weapon.critChance
        if (critical) raw += max(1, raw / 2)

        val dealt = max(1, raw - target.armor)
        val shield = absorbFirstHit(target, dealt)
        target.hp = max(0, target.hp - shield.hpDamage)
        val killed = target.hp <= 0
        if (killed) {
            killUnit(target)
        }
        val critText = if (critical) " Coup critique !" else ""
        val outcomeText = if (killed) " — ${target.name} est abattu."
            else " (${target.hp}/${target.maxHp} PV)."
        val message = when {
            shield.hpDamage == 0 && shield.shielded ->
                "${attacker.name} touche ${target.name}$critText, mais le bouclier adaptatif absorbe " +
                    "${shield.absorbed} dégât(s) : absorption totale."
            shield.shielded ->
                "${attacker.name} touche ${target.name}$critText : le bouclier adaptatif absorbe " +
                    "${shield.absorbed} dégât(s), ${shield.hpDamage} passent."
            else ->
                "${attacker.name} touche ${target.name} : ${shield.hpDamage} dégât(s)$critText"
        }
        pendingShots.addLast(
            ShotEvent(
                attackerId = attacker.id, attackerTeam = attacker.team, from = attacker.pos, to = target.pos,
                hit = true, critical = critical, damage = shield.hpDamage, killed = killed,
                shielded = shield.shielded, absorbed = shield.absorbed
            )
        )
        log(message + outcomeText)
        return ShotResolution(
            hit = true, critical = critical, damage = shield.hpDamage,
            killed = killed, shielded = shield.shielded, absorbed = shield.absorbed
        )
    }

    private fun killUnit(target: Unit) {
        target.hp = 0
        target.alive = false
        target.hunkered = false
        target.overwatch = false
        target.hidden = false
        target.steadyAim = false
        target.ap = 0
        target.acted = true
    }

    fun shoot(attackerId: Int, targetId: Int): ActionResult {
        val attacker = unit(attackerId)
        actionBlockReason(attacker)?.let { return ActionResult.ko(it) }
        attacker!!
        val target = unit(targetId) ?: return ActionResult.ko("Cible introuvable.")
        if (target.team == attacker.team) return ActionResult.ko("Impossible de tirer sur un allié.")
        if (!target.alive) return ActionResult.ko("${target.name} est déjà hors de combat.")
        if (attacker.shootUsed) return ActionResult.ko("${attacker.name} a déjà tiré ce tour.")

        val distance = attacker.pos.chebyshevTo(target.pos)
        if (distance > attacker.weapon.range) {
            return ActionResult.ko("Cible hors de portée (${attacker.weapon.range} cases maximum).")
        }
        if (target.hidden && distance > HIDDEN_SHOOT_RANGE) {
            return ActionResult.ko("${target.name} est caché et hors de portée de détection ($HIDDEN_SHOOT_RANGE cases maximum).")
        }
        if (!hasLineOfSight(attacker.pos, target.pos)) {
            return ActionResult.ko("Aucune ligne de vue sur ${target.name}.")
        }
        val chance = hitChance(attackerId, targetId)
        if (chance <= 0) return ActionResult.ko("Tir impossible sur ${target.name}.")

        // La cible est valide : le tir consomme tout le reste d'AP et brise les postures.
        attacker.ap = 0
        attacker.shootUsed = true
        attacker.hidden = false
        attacker.overwatch = false
        attacker.hunkered = false
        attacker.steadyAim = false

        val resolution = resolveShot(attacker, target, chance)
        if (!resolution.hit) {
            // Usure du décor : le meilleur couvert destructible côté attaquant encaisse 2 points.
            val coverPos = coverTileFor(target.pos, attacker.pos)
            if (coverPos != null) {
                log("Le tir manqué endommage le décor en (${coverPos.x}, ${coverPos.y}).")
                damageTile(coverPos, 2)
            }
        } else if (resolution.killed) {
            addKills(attackerId, 1)
        }
        updateOutcome()
        return ActionResult.ok(
            when {
                !resolution.hit -> "${attacker.name} manque ${target.name}."
                resolution.shielded && resolution.damage == 0 ->
                    "Le bouclier de ${target.name} absorbe les ${resolution.absorbed} dégâts du tir."
                resolution.shielded && resolution.killed ->
                    "${attacker.name} abat ${target.name} (${resolution.absorbed} dégâts absorbés, " +
                        "${resolution.damage} dégâts passent)."
                resolution.shielded ->
                    "Le bouclier de ${target.name} absorbe ${resolution.absorbed} dégâts, " +
                        "${resolution.damage} passent."
                resolution.killed -> "${attacker.name} abat ${target.name}."
                else -> "${attacker.name} touche ${target.name} (${resolution.damage} dégâts)."
            }
        )
    }

    /** Meilleur couvert destructible adjacent à [target] côté [attacker] (même critère que GameMap). */
    private fun coverTileFor(target: Pos, attacker: Pos): Pos? {
        val vx = (attacker.x - target.x).toDouble()
        val vy = (attacker.y - target.y).toDouble()
        val distance = sqrt(vx * vx + vy * vy)
        if (distance <= 1.01) return null
        var best = 0.0
        var bestPos: Pos? = null
        for (dy in -1..1) {
            for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val coverPos = Pos(target.x + dx, target.y + dy)
                if (!state.map.inBounds(coverPos)) continue
                val tile = state.map.get(coverPos)
                if (!tile.isDestructible || tile.coverFactor <= 0.0) continue
                val coverLength = sqrt((dx * dx + dy * dy).toDouble())
                val cosine = (dx * vx + dy * vy) / (coverLength * distance)
                if (cosine >= 0.45 && tile.coverFactor > best) {
                    best = tile.coverFactor
                    bestPos = coverPos
                }
            }
        }
        return bestPos
    }

    private fun objectiveHitChanceFrom(attacker: Unit, objective: Objective): Int {
        val distance = attacker.pos.chebyshevTo(objective.pos)
        return clampInt(
            80 - rangePenalty(distance, attacker.weapon.optimalRange) + if (attacker.steadyAim) STEADY_AIM_BONUS else 0,
            5,
            95
        )
    }

    fun shootObjective(attackerId: Int, objectiveId: Int): ActionResult {
        val attacker = unit(attackerId)
        actionBlockReason(attacker)?.let { return ActionResult.ko(it) }
        attacker!!
        val objective = state.objectives.firstOrNull { it.id == objectiveId && it.isActiveRelay }
            ?: return ActionResult.ko("Relais ciblable introuvable.")
        if (attacker.shootUsed) return ActionResult.ko("${attacker.name} a déjà tiré ce tour.")
        val distance = attacker.pos.chebyshevTo(objective.pos)
        if (distance > attacker.weapon.range) {
            return ActionResult.ko("Relais hors de portée (${attacker.weapon.range} cases maximum).")
        }
        if (!hasLineOfSight(attacker.pos, objective.pos)) {
            return ActionResult.ko("Aucune ligne de vue sur le relais.")
        }
        val chance = objectiveHitChanceFrom(attacker, objective)

        attacker.ap = 0
        attacker.shootUsed = true
        attacker.hidden = false
        attacker.overwatch = false
        attacker.hunkered = false
        attacker.steadyAim = false

        val roll = rng.nextInt(100)
        if (roll >= chance) {
            pendingShots.addLast(
                ShotEvent(
                    attackerId = attacker.id, attackerTeam = attacker.team, from = attacker.pos, to = objective.pos,
                    hit = false, critical = false, damage = 0, killed = false, shielded = false, objective = true
                )
            )
            log("${attacker.name} vise le relais ${objective.name} et manque sa cible (${chance}% de chances).")
            updateOutcome()
            return ActionResult.ok("${attacker.name} manque le relais ${objective.name}.")
        }
        val damage = rollDamage(attacker.weapon.minDamage, attacker.weapon.maxDamage)
        val remaining = max(0, objective.hp - damage)
        pendingShots.addLast(
            ShotEvent(
                attackerId = attacker.id, attackerTeam = attacker.team, from = attacker.pos, to = objective.pos,
                hit = true, critical = false, damage = damage, killed = remaining <= 0, shielded = false, objective = true
            )
        )
        updateObjectiveHp(objective, remaining)
        if (remaining <= 0) {
            log("${attacker.name} détruit le relais ${objective.name} !")
        } else {
            log("${attacker.name} endommage le relais ${objective.name} ($damage dégâts, $remaining/${objective.maxHp} PV).")
        }
        updateOutcome()
        return ActionResult.ok(
            if (remaining <= 0) "Relais ${objective.name} détruit."
            else "Relais ${objective.name} endommagé ($remaining/${objective.maxHp})."
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Postures
    // ---------------------------------------------------------------------------------------------

    fun overwatch(unitId: Int): ActionResult {
        val unit = unit(unitId)
        actionBlockReason(unit)?.let { return ActionResult.ko(it) }
        unit!!
        if (unit.shootUsed) return ActionResult.ko("${unit.name} a déjà tiré : impossible de se mettre en alerte.")
        unit.ap = 0
        unit.acted = true
        unit.overwatch = true
        unit.hunkered = false
        unit.hidden = false
        log("${unit.name} passe en tir de réaction (overwatch).")
        return ActionResult.ok("${unit.name} est en alerte.")
    }

    fun hunker(unitId: Int): ActionResult {
        val unit = unit(unitId)
        actionBlockReason(unit)?.let { return ActionResult.ko(it) }
        unit!!
        unit.ap = 0
        unit.acted = true
        unit.hunkered = true
        unit.hidden = false
        unit.overwatch = false
        log("${unit.name} se met à couvert (accroupi, +$HUNKER_PENALTY défense).")
        return ActionResult.ok("${unit.name} se met à couvert.")
    }

    fun hide(unitId: Int): ActionResult {
        val unit = unit(unitId)
        actionBlockReason(unit)?.let { return ActionResult.ko(it) }
        unit!!
        if (unit.hidden) {
            return ActionResult.ko("${unit.name} est déjà caché.")
        }
        if (isSpotted(unitId)) {
            return ActionResult.ko("${unit.name} est en vue d'un ennemi : impossible de se cacher.")
        }

        unit.ap = 0
        unit.acted = true
        unit.hidden = true
        unit.hunkered = false
        unit.overwatch = false
        log("${unit.name} se fond dans l'ombre.")
        return ActionResult.ok("${unit.name} est désormais caché.")
    }

    // ---------------------------------------------------------------------------------------------
    // Capacités
    // ---------------------------------------------------------------------------------------------

    fun useAbility(unitId: Int, targetPos: Pos): ActionResult {
        val user = unit(unitId)
        actionBlockReason(user)?.let { return ActionResult.ko(it) }
        user!!
        val ability = user.ability ?: return ActionResult.ko("${user.name} n'a aucune capacité.")
        if (user.abilityCharges <= 0) return ActionResult.ko("${user.name} n'a plus de charge de ${ability.label}.")

        when (ability) {
            AbilityType.FRAG_GRENADE -> {
                if (!state.map.inBounds(targetPos)) return ActionResult.ko("Point de visée hors de la carte.")
                if (user.pos.chebyshevTo(targetPos) > grenadeRange()) {
                    return ActionResult.ko("Lancement trop long (${grenadeRange()} cases maximum).")
                }
                val radius = grenadeRadius(user.team)
                val damage = grenadeDamage(user.team)
                // Friendly fire unifié avec les explosions de barils : toutes les unités vivantes
                // dans le rayon sont touchées, sauf le lanceur (jamais blessé par sa grenade).
                val targets = state.units.filter {
                    it.alive && it.id != user.id && it.pos.chebyshevTo(targetPos) <= radius
                }

                consumeAbility(user)
                log("${user.name} lance une grenade en (${targetPos.x}, ${targetPos.y}).")
                var enemyKills = 0
                for (target in targets) {
                    if (!target.alive) continue
                    val effectiveArmor = max(0, target.armor - 1)
                    val dealt = max(1, damage - effectiveArmor)
                    val shield = absorbFirstHit(target, dealt)
                    target.hp = max(0, target.hp - shield.hpDamage)
                    if (shield.shielded) {
                        val absorption = if (shield.hpDamage == 0) "absorption totale"
                            else "${shield.hpDamage} dégâts passent"
                        log(
                            "Le bouclier adaptatif de ${target.name} absorbe ${shield.absorbed} dégâts " +
                                "($absorption)."
                        )
                    }
                    if (target.hp <= 0) {
                        killUnit(target)
                        if (target.team != user.team) enemyKills += 1
                        log("${target.name} est abattu par l'explosion (${shield.hpDamage} dégâts).")
                    } else if (!shield.shielded) {
                        log(
                            "${target.name} est blessé par l'explosion " +
                                "(${shield.hpDamage} dégâts, ${target.hp}/${target.maxHp} PV)."
                        )
                    }
                }
                for (dy in -radius..radius) {
                    for (dx in -radius..radius) {
                        damageTile(Pos(targetPos.x + dx, targetPos.y + dy), damage, 0)
                    }
                }
                if (enemyKills > 0) addKills(unitId, enemyKills)
            }

            AbilityType.STEADY_AIM -> {
                consumeAbility(user)
                user.steadyAim = true
                log("${user.name} stabilise sa visée (+$STEADY_AIM_BONUS au prochain tir).")
            }

            AbilityType.NANO_REPAIR -> {
                if (user.pos.chebyshevTo(targetPos) > repairRange()) {
                    return ActionResult.ko("Cible hors de portée de réparation (${repairRange()} cases maximum).")
                }
                val ally = unitAt(targetPos) ?: return ActionResult.ko("Aucun allié en (${targetPos.x}, ${targetPos.y}).")
                if (ally.team != user.team) return ActionResult.ko("La nano-réparation ne cible qu'un allié.")
                if (ally.id == user.id) return ActionResult.ko("${user.name} ne peut pas se réparer lui-même.")
                if (ally.hp >= ally.maxHp) {
                    return ActionResult.ko("${ally.name} est déjà au maximum de ses PV.")
                }
                val amount = repairAmount()
                val healed = min(amount, ally.maxHp - ally.hp)
                consumeAbility(user)
                ally.hp += healed
                log("${user.name} nano-répare ${ally.name} (+$healed PV, ${ally.hp}/${ally.maxHp}).")
                updateOutcome()
                return ActionResult.ok("${ally.name} récupère $healed PV.")
            }

            AbilityType.MARK_TARGET -> {
                if (user.pos.chebyshevTo(targetPos) > markRange()) {
                    return ActionResult.ko("Cible hors de portée de marquage (${markRange()} cases maximum).")
                }
                if (!hasLineOfSight(user.pos, targetPos)) {
                    return ActionResult.ko("Aucune ligne de vue sur la cible à marquer.")
                }
                val target = unitAt(targetPos) ?: return ActionResult.ko("Aucun ennemi en (${targetPos.x}, ${targetPos.y}).")
                if (target.team == user.team) return ActionResult.ko("Le marquage ne cible qu'un ennemi.")
                consumeAbility(user)
                target.markedRounds = markRounds()
                target.hidden = false
                val bonus = markBonusFor(user.team)
                log("${user.name} marque ${target.name} : +$bonus visée pour l'escouade pendant ${markRounds()} tours.")
                return ActionResult.ok("${target.name} est marqué.")
            }
        }
        updateOutcome()
        return ActionResult.ok("${user.name} utilise ${ability.label}.")
    }

    /** Déduit la charge et clôt l'action de l'utilisateur (AP à 0, postures levées). */
    private fun consumeAbility(user: Unit) {
        user.abilityCharges -= 1
        user.ap = 0
        user.acted = true
        user.hidden = false
        user.hunkered = false
        user.overwatch = false
    }

    // ---------------------------------------------------------------------------------------------
    // Interaction et décor
    // ---------------------------------------------------------------------------------------------

    /**
     * Objectif que [unitId] peut actionner depuis sa case : un terminal non piraté adjacent,
     * prioritaire sur un relais actif adjacent (une case ou moins, diagonales incluses).
     * Retourne null si l'unité est absente ou hors de combat. Ne tient compte ni de la phase
     * ni des PA : [interact] applique ces gardes. Sert de source unique de vérité à l'interface.
     */
    fun interactionTarget(unitId: Int): Objective? {
        val unit = unit(unitId) ?: return null
        if (!unit.alive) return null
        val terminal = state.objectives.firstOrNull {
            it.isTerminal && !it.hacked && it.pos.chebyshevTo(unit.pos) <= 1
        }
        if (terminal != null) return terminal
        return state.objectives.firstOrNull {
            it.isActiveRelay && it.pos.chebyshevTo(unit.pos) <= 1
        }
    }

    fun interact(unitId: Int): ActionResult {
        val unit = unit(unitId)
        actionBlockReason(unit)?.let { return ActionResult.ko(it) }
        unit!!
        // Les interactions d'objectif (piratage et sabotage) sont réservées aux opérateurs.
        if (unit.team != Team.PLAYER) {
            return ActionResult.ko("Seuls les opérateurs peuvent interagir avec un objectif.")
        }

        val target = interactionTarget(unitId)
            ?: return ActionResult.ko("Aucun terminal ou relais à portée d'interaction.")

        unit.ap = 0
        unit.acted = true
        unit.hidden = false

        if (target.isTerminal) {
            target.hacked = true
            log("${unit.name} pirate le terminal ${target.name}.")
            updateOutcome()
            return ActionResult.ok("Terminal ${target.name} piraté.")
        }
        val remaining = max(0, target.hp - RELAY_INTERACT_DAMAGE)
        updateObjectiveHp(target, remaining)
        if (remaining <= 0) {
            log("${unit.name} sabote le relais ${target.name} : il est détruit.")
        } else {
            log("${unit.name} sabote le relais ${target.name} ($RELAY_INTERACT_DAMAGE dégâts, $remaining/${target.maxHp} PV).")
        }
        updateOutcome()
        return ActionResult.ok(
            if (remaining <= 0) "Relais ${target.name} détruit."
            else "Relais ${target.name} endommagé ($remaining/${target.maxHp})."
        )
    }

    /**
     * Inflige [degats] à la tuile destructible en [pos] et au relais éventuellement présent.
     * Une tuile EXPLOSIVE détruite déclenche une explosion en chaîne (profondeur limitée).
     */
    fun damageTile(pos: Pos, degats: Int, depth: Int = 0): Boolean {
        if (!state.map.inBounds(pos)) return false
        var touched = false

        val relay = state.objectives.firstOrNull {
            it.isRelay && !it.destroyed && it.x == pos.x && it.y == pos.y && it.hp > 0
        }
        if (relay != null) {
            touched = true
            val remaining = max(0, relay.hp - degats)
            updateObjectiveHp(relay, remaining)
            if (remaining <= 0) {
                log("Le relais ${relay.name} est détruit.")
            } else {
                log("Le relais ${relay.name} est endommagé ($remaining/${relay.maxHp}).")
            }
        }

        val tile = state.map.get(pos)
        if (!tile.isDestructible) return touched
        touched = true
        val newHp = tile.hp - degats
        if (newHp > 0) {
            state.map.set(pos, tile.copy(hp = newHp))
            log("Le décor en (${pos.x}, ${pos.y}) se fissure (${newHp}/${tile.maxHp}).")
        } else {
            val wasExplosive = tile.type == TileType.EXPLOSIVE
            state.map.set(pos, Tile(type = TileType.RUBBLE))
            if (wasExplosive) {
                log("Un baril explosif en (${pos.x}, ${pos.y}) explose !")
                if (depth < MAX_CHAIN_DEPTH) explode(pos, depth + 1)
            } else {
                log("Le décor en (${pos.x}, ${pos.y}) est réduit en gravats.")
            }
        }
        return touched
    }

    /** Explosion en chaîne : 4 dégâts bruts aux unités, 3 aux tuiles destructibles et relais. */
    private fun explode(center: Pos, depth: Int) {
        // Unités : toutes équipes confondues, armure divisée par deux, minimum 1, sans crédit de kill.
        for (u in state.units) {
            if (!u.alive) continue
            if (u.pos.chebyshevTo(center) > EXPLOSION_RADIUS) continue
            val dealt = max(1, EXPLOSION_UNIT_DAMAGE - u.armor / 2)
            val shield = absorbFirstHit(u, dealt)
            u.hp = max(0, u.hp - shield.hpDamage)
            if (shield.shielded) {
                val absorption = if (shield.hpDamage == 0) "absorption totale"
                    else "${shield.hpDamage} dégâts passent"
                log(
                    "Le bouclier adaptatif de ${u.name} absorbe ${shield.absorbed} dégâts " +
                        "($absorption)."
                )
            }
            if (u.hp <= 0) {
                killUnit(u)
                log("${u.name} est tué par l'explosion (${shield.hpDamage} dégâts).")
            } else if (!shield.shielded) {
                log(
                    "${u.name} est blessé par l'explosion " +
                        "(${shield.hpDamage} dégâts, ${u.hp}/${u.maxHp} PV)."
                )
            }
        }
        // Tuiles destructibles et relais dans la zone (le centre vient d'être traité).
        for (dy in -EXPLOSION_RADIUS..EXPLOSION_RADIUS) {
            for (dx in -EXPLOSION_RADIUS..EXPLOSION_RADIUS) {
                if (dx == 0 && dy == 0) continue
                damageTile(Pos(center.x + dx, center.y + dy), EXPLOSION_TILE_DAMAGE, depth)
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Tours
    // ---------------------------------------------------------------------------------------------

    private fun revealHiddenAround(radius: Int, watcherTeam: Team) {
        val watchers = state.units.filter { it.alive && it.team == watcherTeam }
        for (u in state.units) {
            if (!u.alive || !u.hidden || u.team == watcherTeam) continue
            val seen = watchers.any { w ->
                w.pos.chebyshevTo(u.pos) <= radius && hasLineOfSight(w.pos, u.pos)
            }
            if (seen) {
                u.hidden = false
                log("${u.name} est repéré et perd son camouflage.")
            }
        }
    }

    fun endPlayerTurn(): ActionResult {
        if (isTerminalPhase()) return ActionResult.ko("La bataille est terminée.")
        if (state.phase != Phase.PLAYER) return ActionResult.ko("Ce n'est pas le tour des opérateurs.")

        val enemies = livingUnits(Team.ENEMY)
        if (enemies.isEmpty()) {
            log("Aucun hostile en état de combattre : le tour ennemi est passé.")
            finishEnemyTurn()
            return ActionResult.ok("Tour ennemi passé (aucun hostile).")
        }

        state.phase = Phase.ENEMY
        for (enemy in enemies) {
            enemy.ap = 2
            enemy.acted = false
            enemy.shootUsed = false
            enemy.overwatch = false
            enemy.hunkered = false
            if (enemy.markedRounds > 0) enemy.markedRounds -= 1
        }
        revealHiddenAround(HIDDEN_REVEAL_PLAYER, Team.ENEMY)
        log("Tour ennemi : les hostiles passent à l'action.")
        return ActionResult.ok("Tour ennemi.")
    }

    /** Premier ennemi vivant n'ayant pas encore agi, ou null. */
    fun nextEnemy(): Unit? {
        if (state.phase != Phase.ENEMY) return null
        return state.units.firstOrNull { it.team == Team.ENEMY && it.alive && !it.acted }
    }

    /**
     * Joue l'action du prochain hostile via le fournisseur injecté.
     *
     * Sans [enemyActions], retourne null sans modifier l'état : le moteur de bataille ne
     * connaît aucune IA concrète et ne peut donc pas faire agir les hostiles.
     */
    fun runNextEnemyAction(): ActionResult? {
        if (state.phase != Phase.ENEMY) return null
        val enemy = nextEnemy()
        if (enemy == null) {
            finishEnemyTurn()
            return ActionResult.ok("Phase ennemi terminée")
        }
        val provider = enemyActions ?: return null
        val result = try {
            provider.takeAction(this, enemy)
        } catch (e: Exception) {
            ActionResult.ko("Erreur de l'IA ennemie : ${e.message ?: e::class.simpleName}")
        }
        unit(enemy.id)?.let {
            it.acted = true
            it.ap = 0
        }
        updateOutcome()
        if (state.phase == Phase.ENEMY && nextEnemy() == null) {
            finishEnemyTurn()
        }
        return result
    }

    fun resolveEnemyTurn(): List<ActionResult> {
        val results = mutableListOf<ActionResult>()
        var guard = 0
        while (state.phase == Phase.ENEMY && guard++ < ENEMY_TURN_GUARD) {
            val result = runNextEnemyAction() ?: break
            results.add(result)
        }
        if (state.phase == Phase.ENEMY && guard >= ENEMY_TURN_GUARD) {
            log("Garde-fou atteint : fin forcée du tour ennemi.")
            finishEnemyTurn()
        }
        return results
    }

    private fun finishEnemyTurn() {
        if (isTerminalPhase()) return
        // On ne déclare la victoire SURVIVE qu'à l'issue du tour ennemi. Cette vérification
        // couvre aussi le tour ennemi sauté (aucun hostile vivant) appelé en phase PLAYER.
        if (state.objectiveType == ObjectiveType.SURVIVE && state.round >= state.surviveRounds) {
            declareVictory("Position tenue : l'escouade a survécu ${state.surviveRounds} tours.")
            return
        }

        state.round += 1
        state.phase = Phase.PLAYER
        for (player in livingUnits(Team.PLAYER)) {
            player.ap = 2
            player.acted = false
            player.shootUsed = false
            player.overwatch = false
            player.hunkered = false
            if (player.markedRounds > 0) player.markedRounds -= 1
        }
        revealHiddenAround(HIDDEN_REVEAL_ENEMY, Team.PLAYER)
        log("Tour ${state.round} — à vous d'agir.")
        updateOutcome()
    }

    // ---------------------------------------------------------------------------------------------
    // Issue de la bataille
    // ---------------------------------------------------------------------------------------------

    private fun declareVictory(reason: String) {
        if (isTerminalPhase()) return
        state.phase = Phase.VICTORY
        state.resultReason = reason
        log("VICTOIRE — $reason")
    }

    private fun declareDefeat(reason: String) {
        if (isTerminalPhase()) return
        state.phase = Phase.DEFEAT
        state.resultReason = reason
        log("DÉFAITE — $reason")
    }

    /**
     * Évalue l'issue de la mission. Ne remplace jamais VICTOIRE ni DÉFAITE.
     */
    fun updateOutcome() {
        if (isTerminalPhase()) return
        val players = livingUnits(Team.PLAYER)
        val enemies = livingUnits(Team.ENEMY)

        if (players.isEmpty()) {
            declareDefeat("Tous les opérateurs sont hors de combat.")
            return
        }
        when (state.objectiveType) {
            ObjectiveType.ELIMINATE -> {
                if (enemies.isEmpty()) {
                    declareVictory("Tous les hostiles ont été éliminés.")
                }
            }
            ObjectiveType.SABOTAGE -> {
                val relays = state.objectives.filter { it.isRelay }
                if (relays.isNotEmpty() && relays.all { it.destroyed }) {
                    declareVictory("Tous les relais ont été détruits.")
                }
            }
            ObjectiveType.EXTRACTION -> {
                val terminalHacked = state.objectives.any { it.isTerminal && it.hacked }
                val zone = state.extractionZone
                if (terminalHacked && zone.isNotEmpty() && players.isNotEmpty() && players.all { it.pos in zone }) {
                    declareVictory("Extraction réussie : les survivants ont atteint la zone de récupération.")
                }
            }
            ObjectiveType.SURVIVE -> Unit // Géré en fin de tour ennemi.
        }
    }

    fun reports(): List<UnitReport> =
        state.units.filter { it.team == Team.PLAYER && it.cls != null }.map {
            UnitReport(
                rosterId = it.rosterId,
                name = it.name,
                cls = it.cls!!,
                survived = it.alive,
                kills = it.kills
            )
        }
}
