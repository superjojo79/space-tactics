package com.spacetactics.app.ui

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.model.AbilityType
import com.spacetactics.core.model.ActionResult
import com.spacetactics.core.model.GeneratedMission
import com.spacetactics.core.model.Objective
import com.spacetactics.core.model.ObjectiveKind
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.Phase
import com.spacetactics.core.model.Pos
import com.spacetactics.core.model.SquadBonuses
import com.spacetactics.core.model.Team
import com.spacetactics.core.model.TileType
import com.spacetactics.core.model.Unit as GameUnit
import com.spacetactics.core.model.UnitCatalog
import com.spacetactics.core.model.UnitReport
import com.spacetactics.core.model.clampInt
import kotlin.math.max
import kotlin.math.min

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
    private val onAbandon: () -> Unit
) {
    val engine: BattleEngine = BattleEngine.create(mission, squad, doctrine)
    val root: FrameLayout = FrameLayout(activity)
    private val mapView = TacticalMapView(activity)
    private val handler = Handler(Looper.getMainLooper())
    private var disposed = false
    private var enemyLoopRunning = false
    private var outcomeShown = false

    private enum class Mode { MOVE, TARGET, GRENADE, REPAIR, MARK }

    private var mode = Mode.MOVE
    private var selectedUnitId: Int? = engine.state.units.firstOrNull { it.isPlayer && it.alive }?.id
    private var grenadeCenter: Pos? = null

    // Vues du panneau
    private lateinit var roundLabel: TextView
    private lateinit var objectiveLabel: TextView
    private lateinit var phaseBadge: TextView
    private lateinit var unitName: TextView
    private lateinit var unitClass: TextView
    private lateinit var hpLabel: TextView
    private lateinit var hpBar: ProgressBar
    private lateinit var statsLabel: TextView
    private lateinit var weaponLabel: TextView
    private lateinit var abilityLabel: TextView
    private lateinit var hintLabel: TextView
    private lateinit var attackButton: HudButton
    private lateinit var abilityButton: HudButton
    private lateinit var overwatchButton: HudButton
    private lateinit var hunkerButton: HudButton
    private lateinit var hideButton: HudButton
    private lateinit var passButton: HudButton
    private lateinit var endTurnButton: HudButton
    private lateinit var messageBanner: TextView
    private lateinit var logLabel: TextView
    private var overlay: FrameLayout? = null

    init {
        root.setBackgroundColor(Palette.BG)
        buildLayout(missionTitle)
        mapView.onCellTap = { pos -> handleCellTap(pos) }
        refresh()
    }

    fun start() {
        showMessage("Tour 1 — à vous. Sélectionnez une unité et déplacez-vous de couvert en couvert.", true)
    }

    fun dispose() {
        disposed = true
        handler.removeCallbacksAndMessages(null)
    }

    fun requestQuit() {
        showAbandonConfirm()
    }

    private fun buildLayout(title: String) {
        root.tag = "battle_root"
        val horizontal = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        root.addView(horizontal)

        // Zone carte + bandeau de message
        val mapContainer = FrameLayout(activity)
        horizontal.addView(mapContainer, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        mapContainer.addView(mapView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        messageBanner = activity.label("", 11.5f, Palette.TEXT, bold = false).apply {
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(activity.dp(12f), activity.dp(6f), activity.dp(12f), activity.dp(6f))
            background = roundedBg(Color.argb(226, 8, 13, 20), 9f, Palette.BORDER, 1f)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                setMargins(activity.dp(16f), 0, activity.dp(16f), activity.dp(18f))
            }
            visibility = View.GONE
        }
        mapContainer.addView(messageBanner)

        // Panneau latéral
        val side = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(Palette.PANEL, 0f, Palette.BORDER, 1f)
            setPadding(activity.dp(10f), activity.dp(9f), activity.dp(10f), activity.dp(8f))
        }
        horizontal.addView(side, LinearLayout.LayoutParams(activity.dp(286f), ViewGroup.LayoutParams.MATCH_PARENT))

        // En-tête
        val headerRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        side.addView(headerRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val titleLabel = activity.heading(title, 14.5f).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        headerRow.addView(titleLabel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val quitButton = HudButton(activity, "QUITTER", HudButton.Kind.GHOST) { showAbandonConfirm() }.apply {
            tag = "btn_battle_quit"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            minimumHeight = activity.dp(30f)
            setPadding(activity.dp(8f), activity.dp(4f), activity.dp(8f), activity.dp(4f))
        }
        headerRow.addView(quitButton)

        val statusRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, activity.dp(4f), 0, activity.dp(4f))
        }
        side.addView(statusRow)
        roundLabel = activity.label("", 11f, Palette.MUTED, bold = true, mono = true)
        statusRow.addView(roundLabel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        phaseBadge = activity.label("À VOUS", 10f, Palette.CYAN, bold = true, condensed = true, letterSpacing = 0.06f).apply {
            gravity = Gravity.CENTER
            background = roundedBg(Color.rgb(14, 44, 54), 7f, Palette.CYAN_DARK, 1f)
            setPadding(activity.dp(8f), activity.dp(3f), activity.dp(8f), activity.dp(3f))
        }
        statusRow.addView(phaseBadge)
        objectiveLabel = activity.label("", 11f, Palette.TEXT).apply {
            maxLines = 2
            setPadding(0, 0, 0, activity.dp(5f))
        }
        side.addView(objectiveLabel)

        // Zone centrale défilable : fiche unité + actions
        val scroll = ScrollView(activity).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            isVerticalScrollBarEnabled = false
        }
        side.addView(scroll)
        val content = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val unitCard = activity.panel(10f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
            setPadding(activity.dp(9f), activity.dp(7f), activity.dp(9f), activity.dp(7f))
        }
        content.addView(unitCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val nameRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        unitCard.addView(nameRow)
        unitName = activity.label("—", 14f, Palette.TEXT, bold = true, condensed = true).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        nameRow.addView(unitName, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        unitClass = activity.label("", 10f, Palette.CYAN, bold = true)
        nameRow.addView(unitClass)

        val hpRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        unitCard.addView(hpRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = activity.dp(3f) })
        hpBar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            minimumHeight = activity.dp(6f)
            layoutParams = LinearLayout.LayoutParams(0, activity.dp(6f), 1f)
            progressTintList = ColorStateList.valueOf(Palette.GREEN)
            progressBackgroundTintList = ColorStateList.valueOf(Color.rgb(28, 44, 60))
        }
        hpRow.addView(hpBar)
        hpLabel = activity.label("", 10.5f, Palette.TEXT, bold = true, mono = true).apply {
            setPadding(activity.dp(7f), 0, 0, 0)
        }
        hpRow.addView(hpLabel)

        statsLabel = activity.label("", 10.5f, Palette.MUTED, mono = true).apply {
            setPadding(0, activity.dp(4f), 0, 0)
            maxLines = 2
        }
        unitCard.addView(statsLabel)
        weaponLabel = activity.label("", 10.5f, Palette.TEXT).apply {
            setPadding(0, activity.dp(3f), 0, 0)
            maxLines = 2
        }
        unitCard.addView(weaponLabel)
        abilityLabel = activity.label("", 10.5f, Palette.AMBER).apply {
            setPadding(0, activity.dp(2f), 0, 0)
            maxLines = 2
        }
        unitCard.addView(abilityLabel)

        hintLabel = activity.label("", 10.5f, Palette.MUTED).apply {
            setPadding(activity.dp(2f), activity.dp(5f), activity.dp(2f), activity.dp(4f))
            maxLines = 3
            minHeight = activity.dp(32f)
        }
        content.addView(hintLabel)

        // Grille d'actions
        fun actionRow(): LinearLayout = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = activity.dp(5f)
            }
        }
        fun compact(button: HudButton): HudButton = button.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            minimumHeight = activity.dp(37f)
            setPadding(activity.dp(4f), activity.dp(5f), activity.dp(4f), activity.dp(5f))
            maxLines = 2
        }
        fun addPair(row: LinearLayout, left: HudButton, right: HudButton) {
            row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = activity.dp(5f) })
            row.addView(right, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            content.addView(row)
        }

        attackButton = compact(HudButton(activity, "ATTAQUER", HudButton.Kind.PRIMARY) { toggleTargetMode() }).apply { tag = "btn_attack" }
        abilityButton = compact(HudButton(activity, "CAPACITÉ", HudButton.Kind.SECONDARY) { activateAbility() }).apply { tag = "btn_ability" }
        addPair(actionRow(), attackButton, abilityButton)

        overwatchButton = compact(HudButton(activity, "OVERWATCH", HudButton.Kind.SECONDARY) { doAction { engine.overwatch(it) } }).apply { tag = "btn_overwatch" }
        hunkerButton = compact(HudButton(activity, "À COUVERT", HudButton.Kind.SECONDARY) { doAction { engine.hunker(it) } }).apply { tag = "btn_hunker" }
        addPair(actionRow(), overwatchButton, hunkerButton)

        hideButton = compact(HudButton(activity, "SE CACHER", HudButton.Kind.SECONDARY) { doAction { engine.hide(it) } }).apply { tag = "btn_hide" }
        passButton = compact(HudButton(activity, "PASSER", HudButton.Kind.GHOST) { doAction { engine.endUnitTurn(it) } }).apply { tag = "btn_pass" }
        addPair(actionRow(), hideButton, passButton)

        // Bas du panneau : dernier log + fin de tour
        logLabel = activity.label("", 9.5f, Palette.DIM, mono = true).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(activity.dp(2f), activity.dp(2f), activity.dp(2f), activity.dp(3f))
        }
        side.addView(logLabel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        endTurnButton = HudButton(activity, "FIN DE TOUR  ▶", HudButton.Kind.PRIMARY) { finishPlayerTurn() }.apply {
            tag = "btn_end_turn"
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            minimumHeight = activity.dp(42f)
            textSize = 14f
        }
        side.addView(endTurnButton)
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
            ObjectiveType.ELIMINATE -> "Éliminer les hostiles · $livingEnemies restant${if (livingEnemies > 1) "s" else ""}"
            ObjectiveType.SABOTAGE -> {
                val relays = state.objectives.filter { it.isRelay }
                "Détruire les relais · ${relays.count { it.destroyed }}/${relays.size}"
            }
            ObjectiveType.EXTRACTION -> {
                val terminal = state.objectives.firstOrNull { it.kind == ObjectiveKind.TERMINAL }
                if (terminal?.hacked == true) {
                    val inZone = state.units.count { it.isPlayer && it.alive && it.pos in state.extractionZone }
                    "Extraire l'escouade · $inZone/$livingPlayers en zone"
                } else "Pirater le terminal puis extraire l'escouade"
            }
            ObjectiveType.SURVIVE -> "Tenir jusqu'au tour ${state.surviveRounds} · tour ${state.round}"
        }
        roundLabel.text = "TOUR ${state.round}  ·  ${state.units.count { it.isPlayer }} OP."
        objectiveLabel.text = objectiveText

        when (state.phase) {
            Phase.PLAYER -> {
                phaseBadge.text = "À VOUS"
                phaseBadge.setTextColor(Palette.CYAN)
                phaseBadge.background = roundedBg(Color.rgb(14, 44, 54), 7f, Palette.CYAN_DARK, 1f)
            }
            Phase.ENEMY -> {
                phaseBadge.text = "ENNEMI"
                phaseBadge.setTextColor(Palette.RED)
                phaseBadge.background = roundedBg(Color.rgb(60, 22, 27), 7f, Palette.RED, 1f)
            }
            Phase.VICTORY -> {
                phaseBadge.text = "VICTOIRE"
                phaseBadge.setTextColor(Palette.GREEN)
                phaseBadge.background = roundedBg(Color.rgb(18, 52, 36), 7f, Palette.GREEN, 1f)
            }
            Phase.DEFEAT -> {
                phaseBadge.text = "DÉFAITE"
                phaseBadge.setTextColor(Palette.RED)
                phaseBadge.background = roundedBg(Color.rgb(60, 22, 27), 7f, Palette.RED, 1f)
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
            unitName.text = "Aucune unité"
            unitClass.text = ""
            hpLabel.text = ""
            hpBar.progress = 0
            statsLabel.text = ""
            weaponLabel.text = ""
            abilityLabel.text = ""
        } else {
            unitName.text = shown.name
            unitClass.text = if (shown.isEnemy) "HOSTILE" else shown.cls?.label?.uppercase() ?: ""
            unitClass.setTextColor(if (shown.isEnemy) Palette.RED else Palette.CYAN)
            hpLabel.text = "PV ${shown.hp}/${shown.maxHp}"
            hpBar.progress = (100 * shown.hp / max(1, shown.maxHp)).coerceIn(0, 100)
            val hpColor = when {
                shown.hp * 100 / max(1, shown.maxHp) <= 34 -> Palette.RED
                shown.hp * 100 / max(1, shown.maxHp) <= 64 -> Palette.AMBER
                else -> Palette.GREEN
            }
            hpBar.progressTintList = ColorStateList.valueOf(hpColor)
            statsLabel.text = "ARM ${shown.armor}   VISÉE ${shown.aim}   MVT ${shown.mobility}   Niv.${shown.level}"
            weaponLabel.text = "${shown.weapon.name}\n${shown.weapon.minDamage}-${shown.weapon.maxDamage} DGT · PORTÉE ${shown.weapon.range} · CRIT ${shown.weapon.critChance}%"
            if (shown.isPlayer) {
                abilityLabel.setTextColor(Palette.AMBER)
                abilityLabel.text = shown.ability?.let { "${it.label} (${shown.abilityCharges}/${shown.abilityMaxCharges}) — ${it.hint}" } ?: "Aucune capacité"
            } else {
                abilityLabel.setTextColor(Palette.MUTED)
                val arch = shown.archetype
                abilityLabel.text = if (arch != null) UnitCatalog.archetypeLabel(arch) else "Hostile"
            }
        }

        val selected = selectedPlayer()
        val playerPhase = state.phase == Phase.PLAYER && !enemyLoopRunning && !outcomeShown
        val canAct = selected != null && playerPhase && selected.canAct
        attackButton.isEnabled = canAct && !selected.shootUsed
        abilityButton.isEnabled = canAct && selected.ability != null && selected.abilityCharges > 0
        abilityButton.text = when {
            selected?.ability == null -> "CAPACITÉ"
            else -> "${selected.ability!!.label.uppercase()} (${selected.abilityCharges})"
        }
        overwatchButton.isEnabled = canAct && !selected.shootUsed
        hunkerButton.isEnabled = canAct && selected.ap >= 1
        hideButton.isEnabled = canAct
        passButton.isEnabled = canAct
        endTurnButton.isEnabled = playerPhase
        endTurnButton.alpha = if (endTurnButton.isEnabled) 1f else 0.4f
        attackButton.text = if (mode == Mode.TARGET) "ANNULER LE TIR" else "ATTAQUER"
        hintLabel.text = hintForMode(selected, playerPhase)

        logLabel.text = state.log.lastOrNull() ?: ""

        // Paramètres de surbrillance de la carte
        if (playerPhase) {
            applyModeVisuals(selected)
        } else {
            mapView.reachable = emptySet()
            mapView.targetChances = emptyMap()
            mapView.targetObjectiveChances = emptyMap()
            mapView.abilityCells = emptySet()
            mapView.abilityCenter = null
        }
        mapView.invalidate()
    }

    private fun hintForMode(selected: GameUnit?, playerPhase: Boolean): String {
        if (!playerPhase) {
            return if (engine.state.phase == Phase.ENEMY) "Phase ennemie : les hostiles agissent…" else "Fin de la bataille."
        }
        if (selected == null) return "Sélectionnez un combattant de votre escouade."
        return when (mode) {
            Mode.MOVE -> if (selected.ap > 0) "Cases cyan = déplacement (1 AP). Touchez un hostile pour l'inspecter." else "Plus d'AP : terminez l'unité ou passez au tour suivant."
            Mode.TARGET -> "Choisissez une cible cerclée. Le pourcentage tient compte du couvert et de la distance."
            Mode.GRENADE -> if (grenadeCenter == null) "Touchez une case à portée pour viser la zone." else "Touchez à nouveau la case pour confirmer la grenade."
            Mode.REPAIR -> "Choisissez un allié blessé surligné en vert."
            Mode.MARK -> "Choisissez un hostile surligné en violet pour le marquer."
        }
    }

    private fun applyModeVisuals(selected: GameUnit?) {
        val state = engine.state
        mapView.abilityCenter = null
        if (selected == null || !selected.isPlayer || !selected.alive || !selected.canAct) {
            mapView.reachable = emptySet()
            mapView.targetChances = emptyMap()
            mapView.targetObjectiveChances = emptyMap()
            mapView.abilityCells = emptySet()
            return
        }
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
                        if (obj.isActiveRelay && objectiveCanBeTargeted(selected, obj)) {
                            objTargets[obj.id] = objectiveHitChance(selected, obj)
                        }
                    }
                    mapView.targetObjectiveChances = objTargets
                }
            }
            Mode.GRENADE -> {
                val unit = selected
                if (grenadeCenter == null) {
                    val cells = HashSet<Pos>()
                    for (dy in -5..5) for (dx in -5..5) {
                        if (max(kotlin.math.abs(dx), kotlin.math.abs(dy)) > 5) continue
                        val p = Pos(unit.x + dx, unit.y + dy)
                        if (state.map.inBounds(p)) cells += p
                    }
                    mapView.abilityCells = cells
                    mapView.abilityTint = Palette.AMBER
                } else {
                    mapView.abilityCenter = grenadeCenter
                    mapView.abilityRadius = 1 + engine.state.doctrine.grenadeRadiusBonus
                    mapView.abilityTint = Palette.AMBER
                }
            }
            Mode.REPAIR -> {
                val cells = HashSet<Pos>()
                for (ally in engine.livingUnits(Team.PLAYER)) {
                    if (ally.id != selected.id && ally.pos.chebyshevTo(selected.pos) <= 6) cells += ally.pos
                }
                mapView.abilityCells = cells
                mapView.abilityTint = Palette.GREEN
            }
            Mode.MARK -> {
                val cells = HashSet<Pos>()
                for (enemy in engine.livingUnits(Team.ENEMY)) {
                    if (enemy.pos.chebyshevTo(selected.pos) <= 9 && engine.hasLineOfSight(selected.pos, enemy.pos)) cells += enemy.pos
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
        if (disposed || outcomeShown) return
        val state = engine.state
        if (state.phase != Phase.PLAYER || enemyLoopRunning) return
        val occupant = engine.unitAt(pos)
        val selected = selectedPlayer()
        when (mode) {
            Mode.MOVE -> {
                if (occupant != null && occupant.alive) {
                    if (!occupant.hidden) {
                        selectedUnitId = occupant.id
                        grenadeCenter = null
                        refresh()
                    } else {
                        showMessage("Signature camouflée. Rapprochez-vous à 2 cases ou utilisez Marquage pour la révéler.", false)
                    }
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
                showMessage("Cible invalide : vérifiez la portée, la ligne de vue et le camouflage.", false)
            }
            Mode.GRENADE -> {
                if (selected == null) { mode = Mode.MOVE; refresh(); return }
                if (pos.chebyshevTo(selected.pos) > 5) {
                    showMessage("Hors de portée de lancement (5 cases).", false)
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
                if (pos in mapView.abilityCells) {
                    val result = engine.useAbility(selected.id, pos)
                    mode = Mode.MOVE
                    afterActionResult(result)
                } else {
                    showMessage("Cible invalide pour cette capacité.", false)
                }
            }
        }
    }

    private fun toggleTargetMode() {
        val unit = selectedPlayer() ?: return
        if (!unit.canAct || unit.shootUsed) return
        mode = if (mode == Mode.TARGET) Mode.MOVE else Mode.TARGET
        grenadeCenter = null
        refresh()
    }

    private fun activateAbility() {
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
        val unit = selectedPlayer() ?: return
        if (engine.state.phase != Phase.PLAYER || enemyLoopRunning) return
        val result = action(unit.id)
        mode = Mode.MOVE
        grenadeCenter = null
        afterActionResult(result)
    }

    private fun afterActionResult(result: ActionResult) {
        if (result.message.isNotBlank()) showMessage(result.message, result.success)
        when {
            engine.state.phase == Phase.VICTORY -> showOutcome(true)
            engine.state.phase == Phase.DEFEAT -> showOutcome(false)
            else -> refresh()
        }
    }

    private fun finishPlayerTurn() {
        if (engine.state.phase != Phase.PLAYER || enemyLoopRunning || outcomeShown) return
        mode = Mode.MOVE
        grenadeCenter = null
        val result = engine.endPlayerTurn()
        if (engine.state.phase == Phase.ENEMY) {
            showMessage("Fin du tour ${engine.state.round}. L'ennemi passe à l'action…", true)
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
                if (result != null) {
                    showMessage(result.message.ifBlank { "L'ennemi agit…" }, true)
                }
                // Un nouvel élément de journal est plus fiable qu'un message parfois vide.
                if (engine.state.log.size > before) logLabel.text = engine.state.log.last()
                when (engine.state.phase) {
                    Phase.VICTORY -> { enemyLoopRunning = false; refresh(); showOutcome(true) }
                    Phase.DEFEAT -> { enemyLoopRunning = false; refresh(); showOutcome(false) }
                    Phase.PLAYER -> {
                        enemyLoopRunning = false
                        val playerHidden = engine.state.units.count { it.isPlayer && it.hidden }
                        val suffix = if (playerHidden > 0) " · $playerHidden unité(s) camouflée(s)" else ""
                        showMessage("Tour ${engine.state.round} — à vous d'agir.$suffix", true)
                        refresh()
                    }
                    Phase.ENEMY -> {
                        refresh()
                        handler.postDelayed(this, ENEMY_STEP_DELAY_MS)
                    }
                }
            }
        }, ENEMY_START_DELAY_MS)
    }

    private fun finishEnemyLoop() {
        enemyLoopRunning = false
        refresh()
    }

    private fun showMessage(text: String, positive: Boolean) {
        messageBanner.text = text
        messageBanner.setTextColor(if (positive) Palette.TEXT else Palette.AMBER)
        messageBanner.background = roundedBg(Color.argb(228, 8, 13, 20), 9f, if (positive) Palette.BORDER else Palette.AMBER, 1f)
        messageBanner.visibility = View.VISIBLE
    }

    // ---------------------------------------------------------------------
    // Aides ciblage des relais
    // ---------------------------------------------------------------------

    private fun objectiveHitChance(unit: GameUnit, obj: Objective): Int {
        val dist = unit.pos.chebyshevTo(obj.pos)
        val penalty = min(18, 3 * max(0, dist - unit.weapon.optimalRange))
        return clampInt(80 - penalty, 5, 95)
    }

    private fun objectiveCanBeTargeted(unit: GameUnit, obj: Objective): Boolean {
        if (!obj.isActiveRelay || unit.shootUsed || unit.ap <= 0) return false
        val dist = unit.pos.chebyshevTo(obj.pos)
        return dist in 1..unit.weapon.range && engine.hasLineOfSight(unit.pos, obj.pos)
    }

    // ---------------------------------------------------------------------
    // Calques de fin de bataille / confirmation
    // ---------------------------------------------------------------------

    private fun showOutcome(victory: Boolean) {
        if (outcomeShown) return
        outcomeShown = true
        enemyLoopRunning = false
        handler.removeCallbacksAndMessages(null)
        refresh()

        val scrim = overlayLayer()
        val panel = activity.panel(16f, Palette.PANEL, if (victory) Palette.GREEN else Palette.RED).apply {
            setPadding(activity.dp(22f), activity.dp(18f), activity.dp(22f), activity.dp(18f))
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val panelWidth = min(activity.resources.displayMetrics.widthPixels - activity.dp(40f), activity.dp(480f))
        scrim.addView(panel, FrameLayout.LayoutParams(panelWidth, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        panel.addView(activity.heading(if (victory) "VICTOIRE" else "DÉFAITE", 34f, if (victory) Palette.GREEN else Palette.RED))
        panel.addView(activity.vSpace(5))
        positiveReport().let { (title, body) ->
            panel.addView(activity.label(title, 16f, Palette.TEXT, bold = true, condensed = true))
            panel.addView(activity.vSpace(3))
            panel.addView(activity.label(body, 12.5f, Palette.MUTED).apply {
                gravity = Gravity.CENTER
                maxLines = 4
            })
        }
        panel.addView(activity.vSpace(10))
        val stats = activity.label(reportSummary(victory), 12f, Palette.TEXT, mono = true).apply {
            gravity = Gravity.CENTER
            setLineSpacing(activity.dp(2f).toFloat(), 1f)
        }
        panel.addView(stats)
        panel.addView(activity.vSpace(14))
        val button = HudButton(activity, "VOIR LE RAPPORT", HudButton.Kind.PRIMARY) {
            if (victory) onVictory(engine) else onDefeat(engine)
        }.apply {
            tag = "btn_battle_report"
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            minimumHeight = activity.dp(46f)
        }
        panel.addView(button)
    }

    private fun positiveReport(): Pair<String, String> {
        val reason = engine.state.resultReason.ifBlank {
            if (engine.state.phase == Phase.VICTORY) "Objectif accompli." else "L'escouade n'est plus en état de combattre."
        }
        return Pair(reason, "Tour ${engine.state.round} · ${engine.state.units.count { it.isPlayer && it.alive }} survivant(s)")
    }

    private fun reportSummary(victory: Boolean): String {
        val reports = engine.reports()
        val lines = reports.map { r ->
            val status = if (r.survived) "OK" else "KIA"
            val cls = r.cls.label.padEnd(11)
            "%-15s %-11s  $status  ${r.kills} ÉLIM.".format(r.name.take(15), cls)
        }
        return lines.joinToString("\n") + "\n\n" + (if (victory) "Objectif rempli" else "Mission à reprendre")
    }

    private fun showAbandonConfirm() {
        if (outcomeShown || overlay != null) return
        val scrim = overlayLayer()
        val panel = activity.panel(16f, Palette.PANEL, Palette.BORDER).apply {
            setPadding(activity.dp(20f), activity.dp(16f), activity.dp(20f), activity.dp(16f))
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val panelWidth = min(activity.resources.displayMetrics.widthPixels - activity.dp(32f), activity.dp(390f))
        scrim.addView(panel, FrameLayout.LayoutParams(panelWidth, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        panel.addView(activity.heading("QUITTER LA MISSION ?", 21f, Palette.TEXT))
        panel.addView(activity.vSpace(5))
        panel.addView(activity.label("La progression de ce combat sera perdue.", 12f, Palette.MUTED).apply { gravity = Gravity.CENTER })
        panel.addView(activity.vSpace(12))
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val stay = HudButton(activity, "POURSUIVRE", HudButton.Kind.PRIMARY) { removeOverlay(scrim) }.apply { tag = "btn_abandon_stay" }
        val leave = HudButton(activity, "QUITTER", HudButton.Kind.DANGER) {
            removeOverlay(scrim)
            onAbandon()
        }.apply { tag = "btn_abandon_confirm" }
        row.addView(stay, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = activity.dp(8f) })
        row.addView(leave, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun overlayLayer(): FrameLayout {
        val scrim = FrameLayout(activity).apply {
            setBackgroundColor(Color.argb(205, 3, 6, 11))
            isClickable = true
            isFocusable = true
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        root.addView(scrim)
        overlay = scrim
        return scrim
    }

    private fun removeOverlay(view: View) {
        (view.parent as? ViewGroup)?.removeView(view)
        if (overlay === view) overlay = null
    }

    companion object {
        private const val ENEMY_START_DELAY_MS = 520L
        private const val ENEMY_STEP_DELAY_MS = 430L
    }
}
