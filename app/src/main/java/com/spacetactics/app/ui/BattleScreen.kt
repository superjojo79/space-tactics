package com.spacetactics.app.ui

import com.spacetactics.app.R
import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import com.spacetactics.app.ui.battle.*
import com.spacetactics.core.ai.EnemyAi
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.battle.BattleState
import com.spacetactics.core.model.AbilityType
import com.spacetactics.core.model.ActionResult
import com.spacetactics.core.model.GeneratedMission
import com.spacetactics.core.model.ObjectiveKind
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.Phase
import com.spacetactics.core.model.Pos
import com.spacetactics.core.model.SquadBonuses
import com.spacetactics.core.model.Team
import com.spacetactics.core.model.Unit as GameUnit
import com.spacetactics.core.model.UnitCatalog
import kotlin.math.max

/**
 * Grande cible tactile de la barre d'actions : un libellé court, une explication
 * permanente (effet, coût ou raison de l'indisponibilité) et un état actif accentué.
 */
/**
 * Écran de bataille : carte Canvas à gauche, panneau de commandement à droite.
 * Toute la logique d'action est déléguée à BattleEngine ; l'écran ne fait que
 * présenter l'état, gérer les modes de ciblage et animer la phase ennemie.
 */
class BattleScreen(
    private val activity: Activity,
    missionTitle: String,
    mission: GeneratedMission,
    squad: List<GameUnit>,
    doctrine: SquadBonuses,
    private val onVictory: (BattleEngine) -> Unit,
    private val onDefeat: (BattleEngine) -> Unit,
    private val onAbandon: () -> Unit,
    restoredState: BattleState? = null,
    restoredRngState: Long? = null,
    restoredSelectedUnitId: Int? = null,
    private val onStateChanged: (() -> Unit)? = null
) {
    /**
     * Moteur de la bataille : créé depuis la mission et l'escouade, ou restauré tel quel
     * depuis un instantané persistant (état complet + position du générateur aléatoire).
     * L'IA ennemie est injectée ici : le package `core.battle` ne dépend pas de `core.ai`.
     */
    val engine: BattleEngine = if (restoredState != null) {
        BattleEngine(restoredState, restoredRngState, enemyActions = EnemyAi)
    } else {
        EnemyAi.createEngine(mission, squad, doctrine)
    }
    private val restored: Boolean = restoredState != null
    val root: FrameLayout = FrameLayout(activity)
    private val mapView = TacticalMapView(activity)
    private val handler = Handler(Looper.getMainLooper())
    private var disposed = false
    private var enemyLoopRunning = false
    private var outcomeShown = false
    private var shotAnimating = false

    private enum class Mode { MOVE, TARGET, GRENADE, REPAIR, MARK }

    private var mode = Mode.MOVE
    private var selectedUnitId: Int? =
        restoredSelectedUnitId?.takeIf { id -> engine.state.units.any { it.id == id && it.isPlayer && it.alive } }
            ?: engine.state.units.firstOrNull { it.isPlayer && it.alive }?.id
    private var grenadeCenter: Pos? = null

    private lateinit var views: BattleViews
    private val overlays = BattleOverlays(activity, root, { victory ->
        if (victory) onVictory(engine) else onDefeat(engine)
    }, onAbandon)

    init {
        root.setBackgroundColor(Palette.BG)
        buildLayout(missionTitle)
        mapView.onCellTap = { pos -> handleCellTap(pos) }
        refresh()
    }

    fun start() {
        if (restored) {
            // Reprise fidèle : on repart de la phase sauvegardée, en relançant la boucle
            // ennemie interrompue ou en réaffichant directement le rapport d'un combat fini.
            when (engine.state.phase) {
                Phase.VICTORY -> {
                    showMessage(activity.getString(R.string.battle_bataille_restauree_victoire_obtenue_rapport_disponible), true)
                    refresh()
                    showOutcome(true)
                    return
                }
                Phase.DEFEAT -> {
                    showMessage(activity.getString(R.string.battle_bataille_restauree_defaite_rapport_disponible), true)
                    refresh()
                    showOutcome(false)
                    return
                }
                Phase.ENEMY -> {
                    showMessage(activity.getString(R.string.battle_restored_enemy, engine.state.round), true)
                    refresh()
                    startEnemyLoop()
                    return
                }
                Phase.PLAYER -> {
                    showMessage(activity.getString(R.string.battle_restored_player, engine.state.round), true)
                    refresh()
                    return
                }
            }
        }
        showMessage(activity.getString(R.string.battle_tour_1_a_vous_selectionnez_une_unite), true)
    }

    /** Identifiant de l'unité actuellement sélectionnée à l'écran, pour la sauvegarde. */
    fun selectedUnit(): Int? = selectedUnitId

    /** Signale à l'appelant que l'état de la bataille a changé et peut être sauvegardé. */
    private fun notifyStateChanged() {
        if (disposed) return
        onStateChanged?.invoke()
    }

    fun dispose() {
        disposed = true
        shotAnimating = false
        handler.removeCallbacksAndMessages(null)
        engine.consumeShotEvents()
        mapView.cancelShotAnimation()
    }

    fun requestQuit() {
        if (overlays.current != null) {
            overlays.removeCurrent()
            return
        }
        showAbandonConfirm()
    }

    private fun buildLayout(title: String) {
        views = BattleHud(activity).build(
            root = root,
            title = title,
            mapView = mapView,
            callbacks = BattleHudCallbacks(
                showGuide = { showBattleGuide() },
                toggleTarget = { toggleTargetMode() },
                activateAbility = { activateAbility() },
                interact = { doAction { engine.interact(it) } },
                overwatch = { doAction { engine.overwatch(it) } },
                hunker = { doAction { engine.hunker(it) } },
                hide = { doAction { engine.hide(it) } },
                pass = { doAction { engine.endUnitTurn(it) } },
                endTurn = { finishPlayerTurn() },
                quit = { showAbandonConfirm() },
            ),
        )
    }

    // ---------------------------------------------------------------------
    // Rafraîchissement de l'interface
    // ---------------------------------------------------------------------

    private fun currentUnit(): GameUnit? = selectedUnitId?.let { engine.unit(it) }

    private fun selectedPlayer(): GameUnit? = currentUnit()?.takeIf { it.isPlayer && it.alive }

    private fun refresh() {
        val state = engine.state
        mapView.engine = engine
        mapView.selectedUnitId = selectedUnitId

        val livingPlayers = state.units.count { it.isPlayer && it.alive }
        val livingEnemies = state.units.count { it.isEnemy && it.alive }
        val objectiveText = when (state.objectiveType) {
            ObjectiveType.ELIMINATE -> activity.getString(R.string.battle_objective_eliminate, livingEnemies, if (livingEnemies > 1) activity.getString(R.string.common_plural_s) else "")
            ObjectiveType.SABOTAGE -> {
                val relays = state.objectives.filter { it.isRelay }
                activity.getString(R.string.battle_objective_sabotage, relays.count { it.destroyed }, relays.size)
            }
            ObjectiveType.EXTRACTION -> {
                val terminal = state.objectives.firstOrNull { it.kind == ObjectiveKind.TERMINAL }
                if (terminal?.hacked == true) {
                    val inZone = state.units.count { it.isPlayer && it.alive && it.pos in state.extractionZone }
                    activity.getString(R.string.battle_objective_extraction_done, inZone, livingPlayers)
                } else activity.getString(R.string.battle_pirater_le_terminal_puis_extraire_l_escouade)
            }
            ObjectiveType.SURVIVE -> activity.getString(R.string.battle_objective_survive, state.surviveRounds, state.round)
        }
        views.roundLabel.text = activity.getString(R.string.battle_round_status, state.round, state.units.count { it.isPlayer })
        views.objectiveLabel.text = objectiveText

        when (state.phase) {
            Phase.PLAYER -> {
                views.phaseBadge.text = activity.getString(R.string.battle_a_vous)
                views.phaseBadge.setTextColor(Palette.CYAN)
                views.phaseBadge.background = activity.roundedBg(Color.rgb(14, 44, 54), 7f, Palette.CYAN_DARK, 1f)
            }
            Phase.ENEMY -> {
                views.phaseBadge.text = activity.getString(R.string.battle_ennemi)
                views.phaseBadge.setTextColor(Palette.RED)
                views.phaseBadge.background = activity.roundedBg(Color.rgb(60, 22, 27), 7f, Palette.RED, 1f)
            }
            Phase.VICTORY -> {
                views.phaseBadge.text = activity.getString(R.string.battle_victoire)
                views.phaseBadge.setTextColor(Palette.GREEN)
                views.phaseBadge.background = activity.roundedBg(Color.rgb(18, 52, 36), 7f, Palette.GREEN, 1f)
            }
            Phase.DEFEAT -> {
                views.phaseBadge.text = activity.getString(R.string.battle_defaite)
                views.phaseBadge.setTextColor(Palette.RED)
                views.phaseBadge.background = activity.roundedBg(Color.rgb(60, 22, 27), 7f, Palette.RED, 1f)
            }
        }

        val unit = currentUnit()
        if (unit == null || !unit.alive) {
            selectedUnitId = state.units.firstOrNull { it.isPlayer && it.alive }?.id
            mode = Mode.MOVE
            grenadeCenter = null
        }
        val shown = currentUnit()
        if (shown == null) {
            views.unitName.text = activity.getString(R.string.battle_aucune_unite)
            views.unitClass.text = ""
            views.hpLabel.text = ""
            views.hpBar.progress = 0
            views.statsLabel.text = ""
            views.weaponLabel.text = ""
            views.abilityLabel.text = ""
        } else {
            views.unitName.text = shown.name
            views.unitClass.text = if (shown.isEnemy) activity.getString(R.string.battle_hostile_2) else shown.cls?.label?.uppercase() ?: ""
            views.unitClass.setTextColor(if (shown.isEnemy) Palette.RED else Palette.CYAN)
            views.hpLabel.text = activity.getString(R.string.battle_hp, shown.hp, shown.maxHp)
            views.hpBar.progress = (100 * shown.hp / max(1, shown.maxHp)).coerceIn(0, 100)
            val hpColor = when {
                shown.hp * 100 / max(1, shown.maxHp) <= 34 -> Palette.RED
                shown.hp * 100 / max(1, shown.maxHp) <= 64 -> Palette.AMBER
                else -> Palette.GREEN
            }
            views.hpBar.progressTintList = ColorStateList.valueOf(hpColor)
            views.statsLabel.text = activity.getString(R.string.battle_unit_stats, shown.armor, shown.aim, shown.mobility, shown.level)
            views.weaponLabel.text = activity.getString(R.string.battle_weapon_stats, shown.weapon.name, shown.weapon.minDamage, shown.weapon.maxDamage, shown.weapon.range, shown.weapon.critChance)
            if (shown.isPlayer) {
                views.abilityLabel.setTextColor(Palette.AMBER)
                views.abilityLabel.text = shown.ability?.let { activity.getString(R.string.battle_ability_summary, it.label, shown.abilityCharges, shown.abilityMaxCharges, it.hint) } ?: activity.getString(R.string.battle_aucune_capacite)
            } else {
                views.abilityLabel.setTextColor(Palette.MUTED)
                val arch = shown.archetype
                views.abilityLabel.text = if (arch != null) UnitCatalog.archetypeLabel(arch) else activity.getString(R.string.battle_hostile)
            }
        }

        val selected = selectedPlayer()
        val playerPhase = state.phase == Phase.PLAYER && !enemyLoopRunning && !outcomeShown && !shotAnimating
        val canAct = selected != null && playerPhase && selected.canAct
        val interactTarget = selected?.let { engine.interactionTarget(it.id) }
        val inspectedEnemy = selected == null && currentUnit()?.isEnemy == true
        val blockReason: String? = when {
            shotAnimating -> activity.getString(R.string.battle_tir_en_cours)
            state.phase == Phase.ENEMY || enemyLoopRunning -> activity.getString(R.string.battle_tour_ennemi)
            state.phase == Phase.VICTORY || state.phase == Phase.DEFEAT || outcomeShown -> activity.getString(R.string.battle_bataille_terminee)
            inspectedEnemy -> activity.getString(R.string.battle_unite_ennemie)
            selected == null -> activity.getString(R.string.battle_aucun_operateur)
            !selected.canAct -> if (selected.ap <= 0) activity.getString(R.string.battle_plus_de_pa) else activity.getString(R.string.battle_action_terminee)
            else -> null
        }

        val targeting = mode == Mode.TARGET
        views.attackTile.bind(
            if (targeting) activity.getString(R.string.common_cancel) else activity.getString(R.string.battle_tirer),
            when {
                targeting -> activity.getString(R.string.battle_choisissez_une_cible_cerclee_pour_tirer)
                shotAnimating -> activity.getString(R.string.battle_tir_en_cours)
                selected == null -> blockReason ?: activity.getString(R.string.battle_aucun_operateur)
                selected.shootUsed -> activity.getString(R.string.battle_deja_tire_ce_tour)
                blockReason != null -> blockReason
                else -> activity.getString(R.string.battle_tile_attack_detail, selected.weapon.minDamage, selected.weapon.maxDamage, selected.weapon.range)
            },
            enabled = canAct && !selected.shootUsed,
            active = targeting && playerPhase
        )

        val ability = selected?.ability
        val abilityModeActive = when (ability) {
            AbilityType.FRAG_GRENADE -> mode == Mode.GRENADE
            AbilityType.NANO_REPAIR -> mode == Mode.REPAIR
            AbilityType.MARK_TARGET -> mode == Mode.MARK
            else -> false
        }
        val abilityTitle: String
        val abilityDetail: String
        when {
            ability != null && abilityModeActive -> {
                abilityTitle = activity.getString(R.string.common_cancel)
                abilityDetail = activity.getString(R.string.battle_tile_ability_cancel_detail, ability.label.lowercase())
            }
            ability == null -> {
                abilityTitle = activity.getString(R.string.battle_capacite)
                abilityDetail = when {
                    shotAnimating -> activity.getString(R.string.battle_tir_en_cours)
                    selected == null -> blockReason ?: activity.getString(R.string.battle_aucun_operateur)
                    blockReason != null -> blockReason
                    else -> activity.getString(R.string.battle_aucune_capacite)
                }
            }
            shotAnimating -> {
                abilityTitle = ability.label.uppercase()
                abilityDetail = activity.getString(R.string.battle_tir_en_cours)
            }
            selected.abilityCharges <= 0 -> {
                val chargeWord = if (selected.abilityMaxCharges > 1) activity.getString(R.string.common_charges) else activity.getString(R.string.common_charge)
                abilityTitle = ability.label.uppercase()
                abilityDetail = activity.getString(R.string.battle_tile_no_charge, selected.abilityMaxCharges, chargeWord)
            }
            blockReason != null -> {
                abilityTitle = ability.label.uppercase()
                abilityDetail = blockReason
            }
            else -> {
                val chargeWord = if (selected.abilityMaxCharges > 1) activity.getString(R.string.common_charges) else activity.getString(R.string.common_charge)
                abilityTitle = ability.label.uppercase()
                abilityDetail = activity.getString(R.string.battle_tile_ability_cost, selected.abilityCharges, selected.abilityMaxCharges, chargeWord, abilityTileDetail(ability))
            }
        }
        views.abilityTile.bind(
            abilityTitle,
            abilityDetail,
            enabled = canAct && ability != null && selected.abilityCharges > 0,
            active = ability != null && abilityModeActive && playerPhase
        )

        // Tuile contextuelle : visible uniquement quand l'opérateur sélectionné est à portée
        // d'un terminal non piraté ou d'un relais actif (règle fournie par le moteur).
        views.interactTile.visibility = if (interactTarget == null) View.GONE else View.VISIBLE
        views.interactTile.bind(
            when {
                interactTarget?.isTerminal == true -> activity.getString(R.string.battle_map_interact_hack)
                interactTarget?.isRelay == true -> activity.getString(R.string.battle_map_interact_sabotage)
                else -> activity.getString(R.string.battle_interagir)
            },
            when {
                interactTarget == null -> activity.getString(R.string.battle_aucune_cible_a_portee)
                shotAnimating -> activity.getString(R.string.battle_tir_en_cours)
                blockReason != null -> blockReason
                interactTarget.isTerminal -> activity.getString(R.string.battle_terminal_a_portee_termine_l_unite)
                else -> activity.getString(R.string.battle_tile_relay_prompt, engine.relayInteractDamage())
            },
            enabled = canAct && interactTarget != null,
            active = canAct && interactTarget != null
        )

        val overwatchActive = selected?.overwatch == true
        views.overwatchTile.bind(
            activity.getString(R.string.battle_alerte),
            when {
                shotAnimating -> activity.getString(R.string.battle_tir_en_cours)
                selected == null -> blockReason ?: activity.getString(R.string.battle_aucun_operateur)
                overwatchActive -> activity.getString(R.string.battle_alerte_active_tir_auto_a_vue)
                selected.shootUsed -> activity.getString(R.string.battle_deja_tire_ce_tour)
                blockReason != null -> blockReason
                else -> activity.getString(R.string.battle_1_tir_auto_sur_hostile_a_vue)
            },
            enabled = canAct && !selected.shootUsed,
            active = overwatchActive
        )

        val hunkerActive = selected?.hunkered == true
        views.hunkerTile.bind(
            activity.getString(R.string.battle_a_couvert),
            when {
                shotAnimating -> activity.getString(R.string.battle_tir_en_cours)
                selected == null -> blockReason ?: activity.getString(R.string.battle_aucun_operateur)
                hunkerActive -> activity.getString(R.string.battle_tile_hunker_active, engine.hunkerPenalty())
                blockReason != null -> blockReason
                else -> activity.getString(R.string.battle_tile_hunker_detail, engine.hunkerPenalty())
            },
            enabled = canAct,
            active = hunkerActive
        )

        val hiddenActive = selected?.hidden == true
        val spotted = selected != null && engine.isSpotted(selected.id)
        val canHideNow = selected != null && engine.canHide(selected.id)
        val hiddenRange = engine.hiddenShootRange()
        views.hideTile.bind(
            activity.getString(R.string.battle_camouflage),
            when {
                shotAnimating -> activity.getString(R.string.battle_tir_en_cours)
                selected == null -> blockReason ?: activity.getString(R.string.battle_aucun_operateur)
                hiddenActive -> activity.getString(R.string.battle_tile_hidden_active, hiddenRange)
                spotted -> activity.getString(R.string.battle_en_vue_adverse_impossible_de_se_cacher)
                blockReason != null -> blockReason
                else -> activity.getString(R.string.battle_tile_hidden_detail, hiddenRange)
            },
            enabled = canAct && canHideNow,
            active = hiddenActive
        )

        views.passTile.bind(
            activity.getString(R.string.battle_passer),
            when {
                shotAnimating -> activity.getString(R.string.battle_tir_en_cours)
                selected == null -> blockReason ?: activity.getString(R.string.battle_aucun_operateur)
                blockReason != null -> blockReason
                else -> activity.getString(R.string.battle_termine_l_action_de_l_unite)
            },
            enabled = canAct,
            active = false
        )

        views.endTurnButton.isEnabled = playerPhase
        views.endTurnButton.alpha = if (views.endTurnButton.isEnabled) 1f else 0.4f
        views.hintLabel.text = hintForMode(selected, playerPhase)

        views.logLabel.text = state.log.lastOrNull() ?: ""

        // Paramètres de surbrillance de la carte
        if (playerPhase) {
            applyModeVisuals(selected)
        } else {
            mapView.reachable = emptySet()
            mapView.targetChances = emptyMap()
            mapView.targetObjectiveChances = emptyMap()
            mapView.abilityCells = emptySet()
            mapView.abilityCenter = null
            mapView.interactObjectivePos = null
        }
        mapView.invalidate()
    }

    private fun hintForMode(selected: GameUnit?, playerPhase: Boolean): String {
        if (shotAnimating) return activity.getString(R.string.battle_tir_en_cours)
        if (!playerPhase) {
            return if (engine.state.phase == Phase.ENEMY) activity.getString(R.string.battle_phase_ennemie_les_hostiles_agissent) else activity.getString(R.string.battle_fin_de_la_bataille)
        }
        if (selected == null) {
            return if (currentUnit()?.isEnemy == true) {
                activity.getString(R.string.battle_unite_ennemie_inspectee_touchez_un_operateur_pour)
            } else {
                activity.getString(R.string.battle_selectionnez_un_operateur_pour_agir)
            }
        }
        val interactPrompt = if (selected.canAct) {
            engine.interactionTarget(selected.id)?.let { target ->
                if (target.isTerminal) activity.getString(R.string.battle_terminal_a_portee_pirater_tuile_pirater_ou)
                else activity.getString(R.string.battle_relais_a_portee_saboter_tuile_saboter_ou)
            }
        } else null
        if (interactPrompt != null && mode == Mode.MOVE) {
            return if (selected.ap > 0) {
                activity.getString(R.string.battle_hint_interact_suffix, interactPrompt)
            } else {
                interactPrompt
            }
        }
        return when (mode) {
            Mode.MOVE -> if (selected.ap > 0) {
                activity.getString(R.string.battle_deplacement_1_pa_par_case_cases_cyan)
            } else {
                activity.getString(R.string.battle_plus_de_pa_pour_cette_unite_choisissez)
            }
            Mode.TARGET -> activity.getString(R.string.battle_choisissez_une_cible_cerclee_le_pourcentage_inclut)
            Mode.GRENADE -> if (grenadeCenter == null) {
                val radius = engine.grenadeRadius(Team.PLAYER)
                val damage = engine.grenadeDamage(Team.PLAYER)
                val zone = if (radius <= 1) activity.getString(R.string.battle_zone_one) else activity.getString(R.string.battle_zone_many, radius)
                activity.getString(R.string.battle_hint_grenade, zone, damage, engine.grenadeRange())
            } else {
                activity.getString(R.string.battle_grenade_touchez_a_nouveau_la_zone_ambre)
            }
            Mode.REPAIR -> activity.getString(R.string.battle_hint_repair, engine.repairRange(), engine.repairAmount())
            Mode.MARK -> activity.getString(R.string.battle_hint_mark, engine.markRange(), engine.markBonusFor(Team.PLAYER), engine.markRounds())
        }
    }

    private fun abilityTileDetail(ability: AbilityType): String = when (ability) {
        AbilityType.FRAG_GRENADE -> {
            val radius = engine.grenadeRadius(Team.PLAYER)
            val damage = engine.grenadeDamage(Team.PLAYER)
            val zone = if (radius <= 1) activity.getString(R.string.battle_zone_title_one) else activity.getString(R.string.battle_zone_title_many, radius)
            activity.getString(R.string.battle_ability_grenade_detail, zone, damage)
        }
        AbilityType.STEADY_AIM -> activity.getString(R.string.battle_ability_steady_detail, engine.steadyAimBonus())
        AbilityType.NANO_REPAIR -> activity.getString(R.string.battle_ability_repair_detail, engine.repairRange(), engine.repairAmount())
        AbilityType.MARK_TARGET -> activity.getString(R.string.battle_ability_mark_detail, engine.markBonusFor(Team.PLAYER), engine.markRounds())
    }

    private fun applyModeVisuals(selected: GameUnit?) {
        val state = engine.state
        mapView.abilityCenter = null
        mapView.interactObjectivePos = null
        if (selected == null || !selected.isPlayer || !selected.alive || !selected.canAct) {
            mapView.reachable = emptySet()
            mapView.targetChances = emptyMap()
            mapView.targetObjectiveChances = emptyMap()
            mapView.abilityCells = emptySet()
            return
        }
        // Objectif actionnable par l'opérateur sélectionné (même règle que le moteur).
        mapView.interactObjectivePos = engine.interactionTarget(selected.id)?.pos
        mapView.targetChances = emptyMap()
        mapView.targetObjectiveChances = emptyMap()
        mapView.reachable = emptySet()
        mapView.abilityCells = emptySet()
        when (mode) {
            Mode.MOVE -> {
                if (selected.ap > 0) {
                    mapView.reachable = engine.reachableTiles(selected.id).keys.filter { it != selected.pos }.toSet()
                }
            }
            Mode.TARGET -> {
                if (selected.ap > 0 && !selected.shootUsed) {
                    val targets = mutableMapOf<Int, Int>()
                    for (target in engine.livingUnits(Team.ENEMY)) {
                        if (engine.canShootAt(selected.id, target.id)) {
                            val chance = engine.hitChance(selected.id, target.id)
                            if (chance > 0) targets[target.id] = chance
                        }
                    }
                    mapView.targetChances = targets
                    val objTargets = mutableMapOf<Int, Int>()
                    for (obj in state.objectives) {
                        if (engine.canTargetObjective(selected.id, obj.id)) {
                            objTargets[obj.id] = engine.objectiveHitChance(selected.id, obj.id)
                        }
                    }
                    mapView.targetObjectiveChances = objTargets
                }
            }
            Mode.GRENADE -> {
                val unit = selected
                if (grenadeCenter == null) {
                    val cells = HashSet<Pos>()
                    val range = engine.grenadeRange()
                    for (dy in -range..range) for (dx in -range..range) {
                        val p = Pos(unit.x + dx, unit.y + dy)
                        if (state.map.inBounds(p)) cells += p
                    }
                    mapView.abilityCells = cells
                    mapView.abilityTint = Palette.AMBER
                } else {
                    mapView.abilityCenter = grenadeCenter
                    mapView.abilityRadius = engine.grenadeRadius(selected.team)
                    mapView.abilityTint = Palette.AMBER
                }
            }
            Mode.REPAIR -> {
                val cells = HashSet<Pos>()
                for (ally in engine.livingUnits(Team.PLAYER)) {
                    if (engine.canRepair(selected.id, ally.pos)) cells += ally.pos
                }
                mapView.abilityCells = cells
                mapView.abilityTint = Palette.GREEN
            }
            Mode.MARK -> {
                val cells = HashSet<Pos>()
                for (enemy in engine.livingUnits(Team.ENEMY)) {
                    if (engine.canMark(selected.id, enemy.pos)) cells += enemy.pos
                }
                mapView.abilityCells = cells
                mapView.abilityTint = Palette.VIOLET
            }
        }
    }

    // ---------------------------------------------------------------------
    // Interactions
    // ---------------------------------------------------------------------

    private fun handleCellTap(pos: Pos) {
        if (disposed || outcomeShown || shotAnimating) return
        val state = engine.state
        if (state.phase != Phase.PLAYER || enemyLoopRunning) return
        val occupant = engine.unitAt(pos)
        val selected = selectedPlayer()
        // Changement d'opérateur direct, même en cours de ciblage : plus ergonomique.
        if (occupant != null && occupant.alive && occupant.isPlayer && occupant.id != selected?.id) {
            selectedUnitId = occupant.id
            mode = Mode.MOVE
            grenadeCenter = null
            refresh()
            return
        }
        when (mode) {
            Mode.MOVE -> {
                if (occupant != null && occupant.alive) {
                    if (!occupant.hidden) {
                        selectedUnitId = occupant.id
                        grenadeCenter = null
                        refresh()
                    } else {
                        showMessage(activity.getString(R.string.battle_hidden_signature, engine.hiddenShootRange()), false)
                    }
                    return
                }
                // Appui direct sur l'objectif à portée (terminal/relais) : même action que la tuile.
                val interactTarget = selected?.let { engine.interactionTarget(it.id) }
                if (selected != null && interactTarget != null && interactTarget.pos == pos) {
                    doAction { engine.interact(it) }
                    return
                }
                if (selected != null && selected.ap > 0 && pos in engine.reachableTiles(selected.id)) {
                    val result = engine.moveUnit(selected.id, pos)
                    mode = Mode.MOVE
                    grenadeCenter = null
                    afterActionResult(result)
                }
            }
            Mode.TARGET -> {
                if (selected == null) { mode = Mode.MOVE; refresh(); return }
                if (occupant != null && occupant.alive && occupant.isEnemy && mapView.targetChances.containsKey(occupant.id)) {
                    val result = engine.shoot(selected.id, occupant.id)
                    mode = Mode.MOVE
                    afterActionResult(result)
                    return
                }
                val objective = state.objectives.firstOrNull { it.pos == pos && it.isActiveRelay }
                if (objective != null && mapView.targetObjectiveChances.containsKey(objective.id)) {
                    val result = engine.shootObjective(selected.id, objective.id)
                    mode = Mode.MOVE
                    afterActionResult(result)
                    return
                }
                showMessage(activity.getString(R.string.battle_cible_invalide_verifiez_la_portee_la_ligne), false)
            }
            Mode.GRENADE -> {
                if (selected == null) { mode = Mode.MOVE; refresh(); return }
                val range = engine.grenadeRange()
                if (pos.chebyshevTo(selected.pos) > range) {
                    showMessage(activity.getString(R.string.battle_grenade_range, range), false)
                    return
                }
                if (grenadeCenter != pos) {
                    grenadeCenter = pos
                    refresh()
                } else {
                    val result = engine.useAbility(selected.id, pos)
                    mode = Mode.MOVE
                    grenadeCenter = null
                    afterActionResult(result)
                }
            }
            Mode.REPAIR, Mode.MARK -> {
                if (selected == null) { mode = Mode.MOVE; refresh(); return }
                if (mode == Mode.REPAIR) {
                    val fullAlly = engine.fullHpRepairTarget(selected.id, pos)
                    if (fullAlly != null) {
                        showMessage(activity.getString(R.string.battle_ally_full_hp, fullAlly.name), false)
                        return
                    }
                }
                if (pos in mapView.abilityCells) {
                    val result = engine.useAbility(selected.id, pos)
                    mode = Mode.MOVE
                    afterActionResult(result)
                } else {
                    showMessage(activity.getString(R.string.battle_cible_invalide_pour_cette_capacite), false)
                }
            }
        }
    }

    private fun toggleTargetMode() {
        if (shotAnimating || enemyLoopRunning) return
        val unit = selectedPlayer() ?: return
        if (!unit.canAct || unit.shootUsed) return
        mode = if (mode == Mode.TARGET) Mode.MOVE else Mode.TARGET
        grenadeCenter = null
        refresh()
    }

    private fun activateAbility() {
        if (shotAnimating || enemyLoopRunning) return
        val unit = selectedPlayer() ?: return
        val ability = unit.ability ?: return
        if (!unit.canAct || unit.abilityCharges <= 0) return
        if (mode == Mode.GRENADE && ability == AbilityType.FRAG_GRENADE) {
            mode = Mode.MOVE
            grenadeCenter = null
            refresh()
            return
        }
        mode = when (ability) {
            AbilityType.FRAG_GRENADE -> { grenadeCenter = null; Mode.GRENADE }
            AbilityType.STEADY_AIM -> {
                doAction { engine.useAbility(it, unit.pos) }
                Mode.MOVE
            }
            AbilityType.NANO_REPAIR -> Mode.REPAIR
            AbilityType.MARK_TARGET -> Mode.MARK
        }
        refresh()
    }

    private fun doAction(action: (Int) -> ActionResult) {
        if (shotAnimating) return
        val unit = selectedPlayer() ?: return
        if (engine.state.phase != Phase.PLAYER || enemyLoopRunning) return
        val result = action(unit.id)
        mode = Mode.MOVE
        grenadeCenter = null
        afterActionResult(result)
    }

    private fun afterActionResult(result: ActionResult) {
        if (result.message.isNotBlank()) showMessage(result.message, result.success)
        // L'état du moteur est déjà à jour (même si l'animation du tir reste à jouer).
        notifyStateChanged()
        val shots = engine.consumeShotEvents()
        val complete = {
            when {
                engine.state.phase == Phase.VICTORY -> showOutcome(true)
                engine.state.phase == Phase.DEFEAT -> showOutcome(false)
                else -> refresh()
            }
        }
        if (shots.isNotEmpty()) {
            shotAnimating = true
            refresh()
            mapView.animateShots(shots) {
                if (disposed) return@animateShots
                shotAnimating = false
                complete()
            }
        } else {
            complete()
        }
    }

    private fun finishPlayerTurn() {
        if (shotAnimating) return
        if (engine.state.phase != Phase.PLAYER || enemyLoopRunning || outcomeShown) return
        mode = Mode.MOVE
        grenadeCenter = null
        val result = engine.endPlayerTurn()
        notifyStateChanged()
        if (engine.state.phase == Phase.ENEMY) {
            showMessage(activity.getString(R.string.battle_end_turn_log, engine.state.round), true)
            refresh()
            startEnemyLoop()
        } else {
            afterActionResult(result)
        }
    }

    private fun startEnemyLoop() {
        if (enemyLoopRunning || disposed) return
        enemyLoopRunning = true
        refresh()
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (disposed || outcomeShown) return
                if (engine.state.phase != Phase.ENEMY) {
                    finishEnemyLoop()
                    return
                }
                val before = engine.state.log.size
                val result = engine.runNextEnemyAction()
                // Chaque pas ennemi est un point de sauvegarde : l'action est déjà résolue
                // dans l'état, même si son animation reste à jouer.
                notifyStateChanged()
                if (result != null) {
                    showMessage(result.message.ifBlank { activity.getString(R.string.battle_l_ennemi_agit) }, true)
                }
                // Un nouvel élément de journal est plus fiable qu'un message parfois vide.
                if (engine.state.log.size > before) views.logLabel.text = engine.state.log.last()
                val shots = engine.consumeShotEvents()
                if (shots.isNotEmpty()) {
                    shotAnimating = true
                    refresh()
                    mapView.animateShots(shots) {
                        if (disposed || outcomeShown) {
                            shotAnimating = false
                            return@animateShots
                        }
                        shotAnimating = false
                        handleEnemyStep(this, ENEMY_SHOT_PAUSE_MS)
                    }
                } else {
                    handleEnemyStep(this, ENEMY_STEP_DELAY_MS)
                }
            }
        }, ENEMY_START_DELAY_MS)
    }

    private fun handleEnemyStep(step: Runnable, nextDelayMs: Long) {
        if (disposed || outcomeShown) return
        shotAnimating = false
        when (engine.state.phase) {
            Phase.VICTORY -> {
                enemyLoopRunning = false
                showOutcome(true)
            }
            Phase.DEFEAT -> {
                enemyLoopRunning = false
                showOutcome(false)
            }
            Phase.PLAYER -> {
                enemyLoopRunning = false
                val playerHidden = engine.state.units.count { it.isPlayer && it.hidden }
                val suffix = if (playerHidden > 0) activity.getString(R.string.battle_hidden_suffix, playerHidden) else ""
                showMessage(activity.getString(R.string.battle_turn_player, engine.state.round, suffix), true)
                refresh()
            }
            Phase.ENEMY -> {
                refresh()
                handler.postDelayed(step, nextDelayMs)
            }
        }
    }

    private fun finishEnemyLoop() {
        enemyLoopRunning = false
        shotAnimating = false
        refresh()
    }

    private fun showMessage(text: String, positive: Boolean) {
        views.messageBanner.text = text
        views.messageBanner.setTextColor(if (positive) Palette.TEXT else Palette.AMBER)
        views.messageBanner.background = activity.roundedBg(Color.argb(228, 8, 13, 20), 9f, if (positive) Palette.BORDER else Palette.AMBER, 1f)
        views.messageBanner.visibility = View.VISIBLE
    }

    // ---------------------------------------------------------------------
    // Calques de fin de bataille / confirmation
    // ---------------------------------------------------------------------

    private fun showOutcome(victory: Boolean) {
        if (outcomeShown) return
        outcomeShown = true
        enemyLoopRunning = false
        shotAnimating = false
        handler.removeCallbacksAndMessages(null)
        engine.consumeShotEvents()
        mapView.cancelShotAnimation()
        refresh()

        val (reason, survivorsLine) = positiveReport()
        overlays.showOutcome(victory, reason, survivorsLine, reportSummary(victory))
    }

    private fun positiveReport(): Pair<String, String> {
        val reason = engine.state.resultReason.ifBlank {
            if (engine.state.phase == Phase.VICTORY) activity.getString(R.string.battle_outcome_reason_victory) else activity.getString(R.string.battle_outcome_reason_defeat)
        }
        return Pair(reason, activity.getString(R.string.battle_survivors_line, engine.state.round, engine.state.units.count { it.isPlayer && it.alive }))
    }

    private fun reportSummary(victory: Boolean): String {
        val reports = engine.reports()
        val lines = reports.map { r ->
            val status = if (r.survived) activity.getString(R.string.common_ok) else activity.getString(R.string.common_kia)
            val cls = r.cls.label.padEnd(11)
            activity.getString(R.string.battle_report_line, r.name.take(15), cls, status, r.kills)
        }
        return lines.joinToString("\n") + "\n\n" + (if (victory) activity.getString(R.string.battle_report_objective_done) else activity.getString(R.string.battle_report_objective_failed))
    }

    private fun showBattleGuide() {
        if (outcomeShown || overlays.current != null) return
        if (engine.state.phase != Phase.PLAYER || enemyLoopRunning || shotAnimating) {
            showMessage(activity.getString(R.string.battle_l_aide_est_disponible_pendant_votre_tour), false)
            return
        }
        overlays.showGuide()
    }

    private fun showAbandonConfirm() {
        if (outcomeShown || overlays.current != null) return
        overlays.showAbandonConfirm()
    }

    companion object {
        private const val ENEMY_START_DELAY_MS = 520L
        private const val ENEMY_STEP_DELAY_MS = 430L
        private const val ENEMY_SHOT_PAUSE_MS = 160L
    }
}
