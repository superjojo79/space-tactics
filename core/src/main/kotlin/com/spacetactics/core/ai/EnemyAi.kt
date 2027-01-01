package com.spacetactics.core.ai

import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.battle.EnemyActionProvider
import com.spacetactics.core.battle.MovePlan
import com.spacetactics.core.model.AbilityType
import com.spacetactics.core.model.ActionResult
import com.spacetactics.core.model.EnemyArchetype
import com.spacetactics.core.model.GeneratedMission
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.Phase
import com.spacetactics.core.model.Pos
import com.spacetactics.core.model.SquadBonuses
import com.spacetactics.core.model.Team
import com.spacetactics.core.model.TileType
import com.spacetactics.core.model.Unit
import com.spacetactics.core.model.UnitClass
import com.spacetactics.core.model.isBoss
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Intelligence artificielle des hostiles.
 *
 * Contrat : appelée pendant la phase ENEMY avec une unité disposant de 2 AP et acted = false,
 * [takeAction] exécute une action utile, déterministe (aucun aléa, aucune horloge), puis laisse
 * l'unité avec 0 AP (ou morte). Elle n'utilise que l'API publique de [BattleEngine] et ne lit
 * jamais les positions des joueurs cachés situés à plus de 2 cases.
 */
object EnemyAi : EnemyActionProvider {

    private const val FRAG_RANGE = 5
    private const val FRAG_DAMAGE = 4
    private const val EXPLOSIVE_PENALTY = 30.0

    /**
     * Point de composition : fabrique un moteur de bataille dont le tour ennemi est piloté
     * par l'IA. `core.battle` ne pouvant pas référencer `core.ai`, c'est ici que le
     * fournisseur concret est injecté.
     */
    fun createEngine(
        mission: GeneratedMission,
        squad: List<Unit>,
        doctrine: SquadBonuses = SquadBonuses(),
        seed: Long = mission.request.seed
    ): BattleEngine = BattleEngine.create(mission, squad, doctrine, seed, enemyActions = this)

    private data class ShotChoice(val target: Unit, val chance: Int, val score: Double)

    private data class GrenadeChoice(
        val center: Pos,
        val score: Double,
        val playersHit: Int,
        val decorHit: Int
    )

    private enum class ActionKind { NONE, SHOOT, GRENADE }

    private data class PlanChoice(
        val pos: Pos,
        val cost: Int,
        val action: ActionKind,
        val shot: ShotChoice?,
        val grenade: GrenadeChoice?,
        val score: Double
    )

    override fun takeAction(engine: BattleEngine, unit: Unit): ActionResult {
        return try {
            execute(engine, unit)
        } catch (e: Exception) {
            val fallback = try {
                if (engine.unit(unit.id)?.alive == true) engine.endUnitTurn(unit.id) else null
            } catch (_: Exception) {
                null
            }
            fallback ?: ActionResult.ko("IA : action impossible (${e.message ?: e::class.simpleName}).")
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Déroulement d'un tour
    // ---------------------------------------------------------------------------------------------

    private fun execute(engine: BattleEngine, unitRef: Unit): ActionResult {
        val state = engine.state
        val unit = engine.unit(unitRef.id) ?: return ActionResult.ko("Unité introuvable.")
        if (!unit.alive) return ActionResult.ko("${unit.name} est hors de combat.")
        if (state.phase == Phase.VICTORY || state.phase == Phase.DEFEAT) {
            return ActionResult.ko("La bataille est terminée.")
        }
        if (state.phase != Phase.ENEMY) return ActionResult.ko("Ce n'est pas le tour des hostiles.")
        if (unit.ap <= 0) return ActionResult.ko("${unit.name} n'a plus de point d'action.")

        // Cibles connues : joueurs visibles, ou cachés à 2 cases ou moins.
        val targets = visibleTargets(engine, unit)
        val chunk = max(1, unit.mobility)
        val budget = max(1, unit.ap) * chunk
        val reachable = engine.reachableTiles(unit.id, from = unit.pos, budget = budget)
        val choice = choosePlan(engine, unit, targets, reachable, chunk)

        var last: ActionResult? = null

        // --- Déplacement (1 ou 2 tronçons de <= mobilité) -------------------------------
        if (choice.pos != unit.pos) {
            val plan: MovePlan? = reachable[choice.pos]
            if (plan != null && plan.path.isNotEmpty()) {
                if (plan.cost <= chunk) {
                    last = engine.moveUnit(unit.id, choice.pos)
                } else {
                    val waypoint = plan.path[min(chunk, plan.path.size) - 1]
                    val first = engine.moveUnit(unit.id, waypoint)
                    last = first
                    val afterFirst = engine.unit(unit.id)
                    if (first.success && afterFirst != null && afterFirst.alive && waypoint != choice.pos) {
                        last = engine.moveUnit(unit.id, choice.pos)
                    }
                }
            }
        }
        // Overwatch adverse ou autre : si l'unité est morte en route, on s'arrête proprement.
        val mover = engine.unit(unit.id)
        if (mover == null || !mover.alive) {
            return last ?: ActionResult.ok("${unit.name} est hors de combat.")
        }
        if (mover.ap <= 0) {
            return last ?: ActionResult.ok("${mover.name} reste en position.")
        }

        // --- Action principale depuis la position réelle ---------------------------------
        // Boss de faction : grenade dès qu'elle touche au moins 2 joueurs ou 1 joueur + du décor.
        if (usesHeavyGrenade(mover.archetype) &&
            mover.ability == AbilityType.FRAG_GRENADE &&
            mover.abilityCharges > 0
        ) {
            val grenade = bestGrenade(engine, mover, mover.pos, targets)
            if (grenade != null) {
                val res = engine.useAbility(mover.id, grenade.center)
                if (res.success) return res
                last = res
            }
        }

        val shooter = engine.unit(mover.id)
        if (shooter != null && shooter.alive && shooter.ap > 0) {
            val shot = bestShot(engine, shooter, shooter.pos, targets)
            // L'IA ne tire que sur les opérateurs : elle ne sabote et ne vise jamais un relais.
            if (shot != null) {
                val res = engine.shoot(shooter.id, shot.target.id)
                if (res.success) return res
                last = res
            }
        }

        // --- Postures de fin de tour ------------------------------------------------------
        var actor = engine.unit(mover.id)
        if (actor != null && actor.alive && actor.ap > 0) {
            val maxCover = maxCoverAgainstTargets(engine, actor.pos, targets)

            // Spectre ou Ombre blessé : se fondre dans l'ombre si possible.
            if (isStealthArchetype(actor.archetype) && actor.hp < actor.maxHp) {
                val hideRes = engine.hide(actor.id)
                if (hideRes.success) return hideRes
                last = hideRes
                actor = engine.unit(actor.id)
            }

            // Unité à distance à couvert : tir de réaction.
            if (actor != null && actor.alive && actor.ap > 0 && actor.weapon.range > 1 && maxCover >= 20) {
                val ow = engine.overwatch(actor.id)
                if (ow.success) return ow
                last = ow
                actor = engine.unit(actor.id)
            }

            // Blessé sous couvert : se met à l'abri.
            if (actor != null && actor.alive && actor.ap > 0 &&
                actor.hp * 100 <= actor.maxHp * 35 && maxCover >= 20
            ) {
                val hk = engine.hunker(actor.id)
                if (hk.success) return hk
                last = hk
                actor = engine.unit(actor.id)
            }

            if (actor != null && actor.alive && actor.ap > 0) {
                val end = engine.endUnitTurn(actor.id)
                last = if (end.success) end else last
            }
        }

        return last ?: ActionResult.ok("${mover.name} reste en position.")
    }

    // ---------------------------------------------------------------------------------------------
    // Planification
    // ---------------------------------------------------------------------------------------------

    private fun visibleTargets(engine: BattleEngine, unit: Unit): List<Unit> =
        engine.livingUnits(Team.PLAYER).filter { p ->
            !p.hidden || unit.pos.chebyshevTo(p.pos) <= 2
        }

    private fun choosePlan(
        engine: BattleEngine,
        unit: Unit,
        targets: List<Unit>,
        reachable: Map<Pos, MovePlan>,
        chunk: Int
    ): PlanChoice {
        var best: PlanChoice? = null
        val canGrenade = usesHeavyGrenade(unit.archetype) &&
            unit.ability == AbilityType.FRAG_GRENADE &&
            unit.abilityCharges > 0

        fun consider(pos: Pos, cost: Int) {
            val movesNeeded = if (cost <= 0) 0 else (cost + chunk - 1) / chunk
            val apAfter = unit.ap - movesNeeded
            if (apAfter < 0) return
            var shot: ShotChoice? = null
            var grenade: GrenadeChoice? = null
            var action = ActionKind.NONE
            if (apAfter > 0) {
                if (canGrenade) grenade = bestGrenade(engine, unit, pos, targets)
                shot = bestShot(engine, unit, pos, targets)
                action = when {
                    grenade != null -> ActionKind.GRENADE
                    shot != null -> ActionKind.SHOOT
                    else -> ActionKind.NONE
                }
            }
            val actionScore = when (action) {
                ActionKind.GRENADE -> grenade!!.score + 35.0
                ActionKind.SHOOT -> shot!!.score + 18.0
                ActionKind.NONE -> 0.0
            }
            val quality = positionQuality(engine, unit, pos, targets, apAfter)
            val stayBonus = if (pos == unit.pos) 0.5 else 0.0
            val total = actionScore + quality + stayBonus
            if (best == null || total > best!!.score) {
                best = PlanChoice(pos, cost, action, shot, grenade, total)
            }
        }

        if (reachable.isEmpty()) {
            consider(unit.pos, 0)
        } else {
            for ((pos, plan) in reachable) consider(pos, plan.cost)
        }
        return best ?: PlanChoice(unit.pos, 0, ActionKind.NONE, null, null, 0.0)
    }

    private fun positionQuality(
        engine: BattleEngine,
        unit: Unit,
        pos: Pos,
        targets: List<Unit>,
        apAfter: Int
    ): Double {
        val state = engine.state
        val map = state.map
        var score = 0.0

        // Évitement des barils explosifs (case à 1 case ou moins, 8 directions).
        var nearExplosive = false
        for (dy in -1..1) {
            for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val tile = map.tileAt(Pos(pos.x + dx, pos.y + dy)) ?: continue
                if (tile.type == TileType.EXPLOSIVE && tile.hp > 0) {
                    nearExplosive = true
                    break
                }
            }
            if (nearExplosive) break
        }
        if (nearExplosive) score -= EXPLOSIVE_PENALTY

        val hpFraction = unit.hp.toDouble() / unit.maxHp.toDouble().coerceAtLeast(1.0)
        val survive = state.objectiveType == ObjectiveType.SURVIVE
        val coverWeight = if (survive) 0.50 else 0.35
        val exposeWeight = if (survive) 4.5 else 2.8

        // Couvert moyen face aux joueurs connus.
        if (targets.isNotEmpty()) {
            var coverSum = 0.0
            for (t in targets) coverSum += engine.coverFor(pos, t.pos)
            score += (coverSum / targets.size) * coverWeight
        }

        // Exposition : joueurs capables de nous atteindre depuis leur position.
        var exposed = 0
        for (p in targets) {
            val d = pos.chebyshevTo(p.pos)
            if (d <= p.weapon.range && d >= 1 && engine.hasLineOfSight(pos, p.pos)) exposed++
        }
        score -= exposed * exposeWeight * (1.0 + (1.0 - hpFraction) * 1.2)

        // Distance au rôle.
        val nearest = targets.minByOrNull { it.pos.chebyshevTo(pos) }
        if (nearest != null) {
            val d = nearest.pos.chebyshevTo(pos)
            if (unit.weapon.range <= 1) {
                score -= d * 6.0
            } else {
                score += when {
                    d > unit.weapon.range -> -(d - unit.weapon.range) * 3.0 - 2.0
                    else -> -abs(d - unit.weapon.optimalRange) * 0.8
                }
            }
        } else {
            // Aucune cible connue : avancer vers l'objectif ou le secteur de déploiement adverse.
            val goal: Pos? = when (state.objectiveType) {
                ObjectiveType.SABOTAGE -> state.objectives
                    .filter { it.isActiveRelay }
                    .minByOrNull { it.pos.chebyshevTo(pos) }?.pos
                ObjectiveType.EXTRACTION -> state.objectives.firstOrNull { it.isTerminal }?.pos
                else -> {
                    val spawns = state.mission.playerSpawns
                    if (spawns.isNotEmpty()) {
                        val sx = spawns.sumOf { it.x }.toDouble() / spawns.size
                        val sy = spawns.sumOf { it.y }.toDouble() / spawns.size
                        Pos(Math.round(sx).toInt(), Math.round(sy).toInt())
                    } else null
                }
            }
            if (goal != null) {
                val d = goal.chebyshevTo(pos)
                score -= d * (if (unit.weapon.range <= 1) 2.5 else 1.5)
            }
        }

        // Bonus lié à l'objectif de la mission.
        score += when (state.objectiveType) {
            ObjectiveType.SABOTAGE -> {
                val relays = state.objectives.filter { it.isActiveRelay }
                if (relays.isEmpty()) 0.0
                else {
                    val d = relays.minOf { it.pos.chebyshevTo(pos) }
                    if (d <= 1) 6.0 else -d * 2.2
                }
            }
            ObjectiveType.EXTRACTION -> {
                // Camper autour du terminal, jamais dessus pour ne pas le pirater.
                val terminal = state.objectives.firstOrNull { it.isTerminal }
                if (terminal == null) 0.0
                else {
                    val d = terminal.pos.chebyshevTo(pos)
                    if (d in 2..4) 5.0 else -abs(d - 3) * 2.0
                }
            }
            ObjectiveType.ELIMINATE, ObjectiveType.SURVIVE -> 0.0
        }

        // Potentiel de tir du prochain tour pour les destinations à deux déplacements.
        if (apAfter <= 0) {
            var bestChance = 0
            for (t in targets) {
                val c = engine.hitChanceFrom(unit.id, pos, t.id)
                if (c > bestChance) bestChance = c
            }
            score += bestChance * 0.10
        }
        return score
    }

    // ---------------------------------------------------------------------------------------------
    // Évaluation des tirs
    // ---------------------------------------------------------------------------------------------

    private fun bestShot(engine: BattleEngine, attacker: Unit, from: Pos, targets: List<Unit>): ShotChoice? {
        var best: ShotChoice? = null
        for (target in targets) {
            if (!target.alive) continue
            val chance = engine.hitChanceFrom(attacker.id, from, target.id)
            if (chance <= 0) continue
            val score = targetScore(attacker, target, chance, from)
            if (best == null || score > best.score) best = ShotChoice(target, chance, score)
        }
        return best
    }

    private fun damageAfterArmorAndShield(raw: Int, target: Unit, armorReduction: Int = 0): Int {
        val dealt = max(1, raw - max(0, target.armor - armorReduction))
        val absorbed = min(target.shieldLeft.coerceAtLeast(0), dealt)
        return dealt - absorbed
    }

    private fun averageDamage(attacker: Unit, target: Unit): Double {
        val lo = min(attacker.weapon.minDamage, attacker.weapon.maxDamage)
        val hi = max(attacker.weapon.minDamage, attacker.weapon.maxDamage)
        var total = 0.0
        var count = 0
        for (d in lo..hi) {
            total += damageAfterArmorAndShield(d, target).toDouble()
            count++
        }
        return if (count == 0) 0.0 else total / count
    }

    private fun usesHeavyGrenade(archetype: EnemyArchetype?): Boolean = archetype?.isBoss == true

    private fun isStealthArchetype(archetype: EnemyArchetype?): Boolean =
        archetype == EnemyArchetype.SPECTER || archetype == EnemyArchetype.HUMAN_SPEC_OPS

    private fun maxDamageAfterArmor(attacker: Unit, target: Unit): Int {
        val hi = max(attacker.weapon.minDamage, attacker.weapon.maxDamage)
        return damageAfterArmorAndShield(hi, target)
    }

    private fun targetScore(attacker: Unit, target: Unit, chance: Int, from: Pos): Double {
        val avg = averageDamage(attacker, target)
        val maxDmg = maxDamageAfterArmor(attacker, target)
        var score = avg * chance / 100.0
        if (avg >= target.hp) score += 25.0
        else if (maxDmg >= target.hp) score += 8.0
        // Priorité aux cibles affaiblies.
        val hpRatio = target.hp.toDouble() / target.maxHp.toDouble().coerceAtLeast(1.0)
        score += (1.0 - hpRatio).coerceIn(0.0, 1.0) * 8.0
        // Rôles prioritaires.
        score += when (target.cls) {
            UnitClass.TECHNICIAN, UnitClass.VOID_WEAVER, UnitClass.CINDER_SAPPER -> 6.0
            UnitClass.SCOUT, UnitClass.VOID_STALKER, UnitClass.CINDER_RAIDER -> 4.0
            else -> 0.0
        }
        if (target.markedRounds > 0) score += 5.0
        // Distance.
        score -= from.chebyshevTo(target.pos) * 0.4
        return score
    }

    // ---------------------------------------------------------------------------------------------
    // Grenade des boss de faction
    // ---------------------------------------------------------------------------------------------

    private fun bestGrenade(
        engine: BattleEngine,
        unit: Unit,
        from: Pos,
        targets: List<Unit>
    ): GrenadeChoice? {
        val state = engine.state
        val map = state.map
        // L'IA ne pilote que des hostiles : elle n'utilise jamais la doctrine du joueur.
        val radius = 1
        val damage = FRAG_DAMAGE
        val activeRelays = if (state.objectiveType == ObjectiveType.SABOTAGE) {
            state.objectives.filter { it.isActiveRelay }
        } else {
            emptyList()
        }
        var best: GrenadeChoice? = null
        for (dy in -FRAG_RANGE..FRAG_RANGE) {
            for (dx in -FRAG_RANGE..FRAG_RANGE) {
                if (max(abs(dx), abs(dy)) > FRAG_RANGE) continue
                val center = Pos(from.x + dx, from.y + dy)
                if (!map.inBounds(center)) continue
                val playersHit = targets.count { it.alive && it.pos.chebyshevTo(center) <= radius }
                if (playersHit == 0) continue
                if (activeRelays.isNotEmpty()) {
                    val relayDistance = activeRelays.minOf { it.pos.chebyshevTo(center) }
                    if (relayDistance <= radius) continue
                    // Un baril dans la zone peut déclencher une chaîne imprévisible : interdit près des relais.
                    var explosiveInZone = false
                    for (cy in -radius..radius) {
                        for (cx in -radius..radius) {
                            val tile = map.tileAt(Pos(center.x + cx, center.y + cy)) ?: continue
                            if (tile.type == TileType.EXPLOSIVE && tile.hp > 0) {
                                explosiveInZone = true
                                break
                            }
                        }
                        if (explosiveInZone) break
                    }
                    if (explosiveInZone) continue
                }
                var decorHit = 0
                for (cy in -radius..radius) {
                    for (cx in -radius..radius) {
                        val tile = map.tileAt(Pos(center.x + cx, center.y + cy)) ?: continue
                        if (tile.isDestructible) decorHit++
                    }
                }
                if (playersHit < 2 && decorHit < 1) continue
                var score = playersHit * 12.0 + min(decorHit, 4) * 1.0
                for (t in targets) {
                    if (!t.alive || t.pos.chebyshevTo(center) > radius) continue
                    val dealt = damageAfterArmorAndShield(damage, t, armorReduction = 1)
                    if (dealt >= t.hp) score += 15.0
                }
                val alliesInZone = state.units.count { ally ->
                    ally.alive && ally.team == unit.team && ally.id != unit.id &&
                        ally.pos.chebyshevTo(center) <= radius
                }
                // Friendly fire : la grenade blesse les deux camps. Un allié dans la zone
                // interdit le tir (le lanceur, lui, est toujours épargné).
                if (alliesInZone > 0) continue
                if (best == null || score > best.score) {
                    best = GrenadeChoice(center, score, playersHit, decorHit)
                }
            }
        }
        return best
    }

    private fun maxCoverAgainstTargets(engine: BattleEngine, pos: Pos, targets: List<Unit>): Int {
        var best = 0
        for (t in targets) {
            val c = engine.coverFor(pos, t.pos)
            if (c > best) best = c
        }
        return best
    }
}
