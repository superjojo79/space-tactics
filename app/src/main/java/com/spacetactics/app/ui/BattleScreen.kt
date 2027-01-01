package com.spacetactics.app.ui

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.spacetactics.core.ai.EnemyAi
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.battle.BattleState
import com.spacetactics.core.battle.ShotEvent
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
 * Grande cible tactile de la barre d'actions : un libellé court, une explication
 * permanente (effet, coût ou raison de l'indisponibilité) et un état actif accentué.
 */
private class ActionTile(
    context: Context,
    tagName: String,
    private val accent: Int,
    onTap: () -> Unit
) : LinearLayout(context) {
    private val titleView: TextView
    private val detailView: TextView

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        minimumHeight = context.dp(62f)
        setPadding(context.dp(4f), context.dp(5f), context.dp(4f), context.dp(5f))
        tag = tagName
        titleView = TextView(context).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            letterSpacing = 0.03f
            includeFontPadding = false
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.9f)
        }
        detailView = TextView(context).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            includeFontPadding = false
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.2f)
            setLineSpacing(0f, 0.98f)
        }
        addView(titleView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(detailView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(2f)
        })
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onTap()
        }
    }

    fun bind(title: String, detail: String, enabled: Boolean, active: Boolean = false) {
        isEnabled = enabled
        titleView.text = title
        detailView.text = detail
        val fill = when {
            active -> blend(accent, Palette.BG, 0.24f)
            enabled -> Palette.PANEL_LIGHT
            else -> Color.rgb(10, 17, 26)
        }
        val border = when {
            active -> accent
            enabled -> withAlpha(accent, 135)
            else -> Color.rgb(27, 42, 56)
        }
        background = context.roundedBg(fill, 9f, border, if (active) 1.7f else 1f)
        titleView.setTextColor(when {
            active -> accent
            enabled -> Palette.TEXT
            else -> Palette.DIM
        })
        detailView.setTextColor(when {
            active -> Palette.TEXT
            enabled -> Palette.MUTED
            else -> Color.rgb(151, 124, 99)
        })
    }

    private fun blend(foreground: Int, background: Int, ratio: Float): Int {
        val r = (Color.red(foreground) * ratio + Color.red(background) * (1f - ratio)).toInt()
        val g = (Color.green(foreground) * ratio + Color.green(background) * (1f - ratio)).toInt()
        val b = (Color.blue(foreground) * ratio + Color.blue(background) * (1f - ratio)).toInt()
        return Color.rgb(r, g, b)
    }
}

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
    private lateinit var attackTile: ActionTile
    private lateinit var abilityTile: ActionTile
    private lateinit var interactTile: ActionTile
    private lateinit var overwatchTile: ActionTile
    private lateinit var hunkerTile: ActionTile
    private lateinit var hideTile: ActionTile
    private lateinit var passTile: ActionTile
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
        if (restored) {
            // Reprise fidèle : on repart de la phase sauvegardée, en relançant la boucle
            // ennemie interrompue ou en réaffichant directement le rapport d'un combat fini.
            when (engine.state.phase) {
                Phase.VICTORY -> {
                    showMessage("Bataille restaurée — victoire obtenue, rapport disponible.", true)
                    refresh()
                    showOutcome(true)
                    return
                }
                Phase.DEFEAT -> {
                    showMessage("Bataille restaurée — défaite, rapport disponible.", true)
                    refresh()
                    showOutcome(false)
                    return
                }
                Phase.ENEMY -> {
                    showMessage("Bataille restaurée — tour ${engine.state.round}, phase ennemie en cours…", true)
                    refresh()
                    startEnemyLoop()
                    return
                }
                Phase.PLAYER -> {
                    showMessage("Bataille restaurée — tour ${engine.state.round}, à vous d'agir.", true)
                    refresh()
                    return
                }
            }
        }
        showMessage("Tour 1 — à vous. Sélectionnez une unité et déplacez-vous de couvert en couvert.", true)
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
        val current = overlay
        if (current != null) {
            removeOverlay(current)
            return
        }
        showAbandonConfirm()
    }

    private fun buildLayout(title: String) {
        root.tag = "battle_root"
        val horizontal = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        root.addView(horizontal)

        // Colonne carte + bandeau + barre d'actions permanente
        val mapColumn = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        horizontal.addView(mapColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        val mapContainer = FrameLayout(activity)
        mapColumn.addView(mapContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        mapContainer.addView(mapView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        messageBanner = activity.label("", 11.5f, Palette.TEXT, bold = false).apply {
            tag = "battle_message"
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(activity.dp(12f), activity.dp(6f), activity.dp(12f), activity.dp(6f))
            background = activity.roundedBg(Color.argb(226, 8, 13, 20), 9f, Palette.BORDER, 1f)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                setMargins(activity.dp(16f), 0, activity.dp(16f), activity.dp(12f))
            }
            visibility = View.GONE
        }
        mapContainer.addView(messageBanner)
        val helpButton = HudButton(activity, "? AIDE", HudButton.Kind.GHOST) { showBattleGuide() }.apply {
            tag = "btn_battle_guide"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            minimumHeight = activity.dp(32f)
            setPadding(activity.dp(9f), activity.dp(5f), activity.dp(9f), activity.dp(5f))
        }
        mapContainer.addView(helpButton, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
            setMargins(0, activity.dp(8f), activity.dp(8f), 0)
        })

        val actionDock = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = activity.roundedBg(Palette.PANEL, 0f, Palette.BORDER, 1f)
            setPadding(activity.dp(6f), activity.dp(6f), activity.dp(6f), activity.dp(7f))
        }
        mapColumn.addView(actionDock, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        attackTile = ActionTile(activity, "btn_attack", Palette.CYAN) { toggleTargetMode() }
        abilityTile = ActionTile(activity, "btn_ability", Palette.AMBER) { activateAbility() }
        interactTile = ActionTile(activity, "btn_interact", Palette.AMBER) { doAction { engine.interact(it) } }
        overwatchTile = ActionTile(activity, "btn_overwatch", Palette.CYAN) { doAction { engine.overwatch(it) } }
        hunkerTile = ActionTile(activity, "btn_hunker", Palette.AMBER) { doAction { engine.hunker(it) } }
        hideTile = ActionTile(activity, "btn_hide", Palette.VIOLET) { doAction { engine.hide(it) } }
        passTile = ActionTile(activity, "btn_pass", Palette.MUTED) { doAction { engine.endUnitTurn(it) } }
        interactTile.visibility = View.GONE
        val tiles = listOf(attackTile, abilityTile, interactTile, overwatchTile, hunkerTile, hideTile, passTile)
        for ((index, tile) in tiles.withIndex()) {
            actionDock.addView(tile, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (index > 0) marginStart = activity.dp(3f)
            })
        }

        // Panneau latéral
        val side = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = activity.roundedBg(Palette.PANEL, 0f, Palette.BORDER, 1f)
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
            tag = "battle_phase"
            gravity = Gravity.CENTER
            background = activity.roundedBg(Color.rgb(14, 44, 54), 7f, Palette.CYAN_DARK, 1f)
            setPadding(activity.dp(8f), activity.dp(3f), activity.dp(8f), activity.dp(3f))
        }
        statusRow.addView(phaseBadge)
        objectiveLabel = activity.label("", 11f, Palette.TEXT).apply {
            tag = "battle_objective"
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
            tag = "battle_unit_name"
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
            tag = "battle_hint"
            setPadding(activity.dp(2f), activity.dp(5f), activity.dp(2f), activity.dp(4f))
            maxLines = 4
            minHeight = activity.dp(30f)
        }
        content.addView(hintLabel)

        val tips = activity.panel(10f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
            setPadding(activity.dp(10f), activity.dp(7f), activity.dp(10f), activity.dp(7f))
        }
        tips.addView(activity.label("REPÈRES DE COMBAT", 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.08f))
        tips.addView(activity.label(
            "2 PA par tour · 1 PA par case. Tirer, capacité, alerte, couvert, camouflage ou passer terminent l'unité. " +
                "Un seul tir par tour. Chaque bouton sous la carte indique son effet ou la raison de son blocage.",
            10f, Palette.MUTED
        ).apply {
            setLineSpacing(activity.dp(1f).toFloat(), 1.03f)
            maxLines = 4
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        content.addView(tips, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = activity.dp(4f)
        })

        // Bas du panneau : dernier log + fin de tour
        logLabel = activity.label("", 9.5f, Palette.DIM, mono = true).apply {
            tag = "battle_log"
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
                    "Terminal piraté · Extraire l'escouade · $inZone/$livingPlayers en zone"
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
                phaseBadge.background = activity.roundedBg(Color.rgb(14, 44, 54), 7f, Palette.CYAN_DARK, 1f)
            }
            Phase.ENEMY -> {
                phaseBadge.text = "ENNEMI"
                phaseBadge.setTextColor(Palette.RED)
                phaseBadge.background = activity.roundedBg(Color.rgb(60, 22, 27), 7f, Palette.RED, 1f)
            }
            Phase.VICTORY -> {
                phaseBadge.text = "VICTOIRE"
                phaseBadge.setTextColor(Palette.GREEN)
                phaseBadge.background = activity.roundedBg(Color.rgb(18, 52, 36), 7f, Palette.GREEN, 1f)
            }
            Phase.DEFEAT -> {
                phaseBadge.text = "DÉFAITE"
                phaseBadge.setTextColor(Palette.RED)
                phaseBadge.background = activity.roundedBg(Color.rgb(60, 22, 27), 7f, Palette.RED, 1f)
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
        val playerPhase = state.phase == Phase.PLAYER && !enemyLoopRunning && !outcomeShown && !shotAnimating
        val canAct = selected != null && playerPhase && selected.canAct
        val interactTarget = selected?.let { engine.interactionTarget(it.id) }
        val inspectedEnemy = selected == null && currentUnit()?.isEnemy == true
        val blockReason: String? = when {
            shotAnimating -> "Tir en cours…"
            state.phase == Phase.ENEMY || enemyLoopRunning -> "Tour ennemi"
            state.phase == Phase.VICTORY || state.phase == Phase.DEFEAT || outcomeShown -> "Bataille terminée"
            inspectedEnemy -> "Unité ennemie"
            selected == null -> "Aucun opérateur"
            !selected.canAct -> if (selected.ap <= 0) "Plus de PA" else "Action terminée"
            else -> null
        }

        val targeting = mode == Mode.TARGET
        attackTile.bind(
            if (targeting) "ANNULER" else "TIRER",
            when {
                targeting -> "Choisissez une cible\ncerclée pour tirer"
                shotAnimating -> "Tir en cours…"
                selected == null -> blockReason ?: "Aucun opérateur"
                selected.shootUsed -> "Déjà tiré\nce tour"
                blockReason != null -> blockReason
                else -> "${selected.weapon.minDamage}-${selected.weapon.maxDamage} DGT · portée ${selected.weapon.range}\n1 tir par tour"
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
                abilityTitle = "ANNULER"
                abilityDetail = "Annulez le ciblage\nde ${ability.label.lowercase()}"
            }
            ability == null -> {
                abilityTitle = "CAPACITÉ"
                abilityDetail = when {
                    shotAnimating -> "Tir en cours…"
                    selected == null -> blockReason ?: "Aucun opérateur"
                    blockReason != null -> blockReason
                    else -> "Aucune capacité"
                }
            }
            shotAnimating -> {
                abilityTitle = ability.label.uppercase()
                abilityDetail = "Tir en cours…"
            }
            selected.abilityCharges <= 0 -> {
                val chargeWord = if (selected.abilityMaxCharges > 1) "charges" else "charge"
                abilityTitle = ability.label.uppercase()
                abilityDetail = "Plus de charge\n0/${selected.abilityMaxCharges} $chargeWord"
            }
            blockReason != null -> {
                abilityTitle = ability.label.uppercase()
                abilityDetail = blockReason
            }
            else -> {
                val chargeWord = if (selected.abilityMaxCharges > 1) "charges" else "charge"
                abilityTitle = ability.label.uppercase()
                abilityDetail = "1 PA · ${selected.abilityCharges}/${selected.abilityMaxCharges} $chargeWord\n${abilityTileDetail(ability)}"
            }
        }
        abilityTile.bind(
            abilityTitle,
            abilityDetail,
            enabled = canAct && ability != null && selected.abilityCharges > 0,
            active = ability != null && abilityModeActive && playerPhase
        )

        // Tuile contextuelle : visible uniquement quand l'opérateur sélectionné est à portée
        // d'un terminal non piraté ou d'un relais actif (règle fournie par le moteur).
        interactTile.visibility = if (interactTarget == null) View.GONE else View.VISIBLE
        interactTile.bind(
            when {
                interactTarget?.isTerminal == true -> "PIRATER"
                interactTarget?.isRelay == true -> "SABOTER"
                else -> "INTERAGIR"
            },
            when {
                interactTarget == null -> "Aucune cible\nà portée"
                shotAnimating -> "Tir en cours…"
                blockReason != null -> blockReason
                interactTarget.isTerminal -> "Terminal à portée\nTermine l'unité"
                else -> "Relais à portée · -5 PV\nTermine l'unité"
            },
            enabled = canAct && interactTarget != null,
            active = canAct && interactTarget != null
        )

        val overwatchActive = selected?.overwatch == true
        overwatchTile.bind(
            "ALERTE",
            when {
                shotAnimating -> "Tir en cours…"
                selected == null -> blockReason ?: "Aucun opérateur"
                overwatchActive -> "Alerte active\nTir auto à vue"
                selected.shootUsed -> "Déjà tiré\nce tour"
                blockReason != null -> blockReason
                else -> "1 tir auto sur hostile à vue\nTermine l'unité"
            },
            enabled = canAct && !selected.shootUsed,
            active = overwatchActive
        )

        val hunkerActive = selected?.hunkered == true
        hunkerTile.bind(
            "À COUVERT",
            when {
                shotAnimating -> "Tir en cours…"
                selected == null -> blockReason ?: "Aucun opérateur"
                hunkerActive -> "Accroupi : +20 défense\nJusqu'au prochain tour"
                blockReason != null -> blockReason
                else -> "+20 défense\nTermine l'unité"
            },
            enabled = canAct,
            active = hunkerActive
        )

        val hiddenActive = selected?.hidden == true
        val spotted = selected != null && isSpottedByEnemy(selected)
        hideTile.bind(
            "CAMOUFLAGE",
            when {
                shotAnimating -> "Tir en cours…"
                selected == null -> blockReason ?: "Aucun opérateur"
                hiddenActive -> "Camouflage actif\nIntrouvable hors 2 cases"
                spotted -> "En vue adverse\nImpossible de se cacher"
                blockReason != null -> blockReason
                else -> "Introuvable hors 2 cases\nTermine l'unité"
            },
            enabled = canAct && !spotted && !hiddenActive,
            active = hiddenActive
        )

        passTile.bind(
            "PASSER",
            when {
                shotAnimating -> "Tir en cours…"
                selected == null -> blockReason ?: "Aucun opérateur"
                blockReason != null -> blockReason
                else -> "Termine l'action\nde l'unité"
            },
            enabled = canAct,
            active = false
        )

        endTurnButton.isEnabled = playerPhase
        endTurnButton.alpha = if (endTurnButton.isEnabled) 1f else 0.4f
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
            mapView.interactObjectivePos = null
        }
        mapView.invalidate()
    }

    private fun hintForMode(selected: GameUnit?, playerPhase: Boolean): String {
        if (shotAnimating) return "Tir en cours…"
        if (!playerPhase) {
            return if (engine.state.phase == Phase.ENEMY) "Phase ennemie : les hostiles agissent…" else "Fin de la bataille."
        }
        if (selected == null) {
            return if (currentUnit()?.isEnemy == true) {
                "Unité ennemie inspectée — touchez un opérateur pour reprendre le commandement."
            } else {
                "Sélectionnez un opérateur pour agir."
            }
        }
        val interactPrompt = if (selected.canAct) {
            engine.interactionTarget(selected.id)?.let { target ->
                if (target.isTerminal) "Terminal à portée : pirater (tuile PIRATER ou appui sur le terminal)."
                else "Relais à portée : saboter (tuile SABOTER ou appui sur le relais)."
            }
        } else null
        if (interactPrompt != null && mode == Mode.MOVE) {
            return if (selected.ap > 0) {
                "$interactPrompt Déplacement : 1 PA par case (cases cyan)."
            } else {
                interactPrompt
            }
        }
        return when (mode) {
            Mode.MOVE -> if (selected.ap > 0) {
                "Déplacement : 1 PA par case (cases cyan). 2 PA par tour. Touchez un opérateur pour changer d'unité, un hostile pour l'inspecter."
            } else {
                "Plus de PA pour cette unité : choisissez un autre opérateur ou terminez le tour."
            }
            Mode.TARGET -> "Choisissez une cible cerclée : le pourcentage inclut couvert, distance et bonus. Un tir raté peut user le couvert."
            Mode.GRENADE -> if (grenadeCenter == null) {
                "Grenade : zone d'1 case, ${4 + engine.state.doctrine.grenadeDamageBonus} DGT, alliés compris sauf le lanceur, détruit le décor. Touchez une case à portée pour viser."
            } else {
                "Grenade : touchez à nouveau la zone ambre pour confirmer."
            }
            Mode.REPAIR -> "Nano-réparation : choisissez un allié blessé surligné en vert (portée 6 cases). Un allié au maximum de ses PV est refusé."
            Mode.MARK -> "Marquage : choisissez un hostile surligné en violet (portée 9, ligne de vue). +20 visée pendant 2 tours."
        }
    }

    private fun abilityTileDetail(ability: AbilityType): String = when (ability) {
        AbilityType.FRAG_GRENADE -> {
            val damage = 4 + engine.state.doctrine.grenadeDamageBonus
            "Zone 1 case · $damage DGT\nDétruit le décor"
        }
        AbilityType.STEADY_AIM -> "+25 visée au prochain tir\nTermine l'unité"
        AbilityType.NANO_REPAIR -> "Allié blessé à 6 cases\nTermine l'unité"
        AbilityType.MARK_TARGET -> "+20 visée contre la cible\nPendant 2 tours"
    }

    private fun isSpottedByEnemy(unit: GameUnit): Boolean = engine.state.units.any { enemy ->
        enemy.alive && enemy.team != unit.team &&
            enemy.pos.chebyshevTo(unit.pos) <= 8 &&
            engine.hasLineOfSight(enemy.pos, unit.pos)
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
                    if (ally.id != selected.id && ally.hp < ally.maxHp &&
                        ally.pos.chebyshevTo(selected.pos) <= 6
                    ) {
                        cells += ally.pos
                    }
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
                        showMessage("Signature camouflée. Rapprochez-vous à 2 cases ou utilisez Marquage pour la révéler.", false)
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
                if (mode == Mode.REPAIR && occupant != null && occupant.alive && occupant.isPlayer &&
                    occupant.id != selected.id && occupant.hp >= occupant.maxHp &&
                    occupant.pos.chebyshevTo(selected.pos) <= 6
                ) {
                    showMessage("${occupant.name} est déjà au maximum de ses PV.", false)
                    return
                }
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
                // Chaque pas ennemi est un point de sauvegarde : l'action est déjà résolue
                // dans l'état, même si son animation reste à jouer.
                notifyStateChanged()
                if (result != null) {
                    showMessage(result.message.ifBlank { "L'ennemi agit…" }, true)
                }
                // Un nouvel élément de journal est plus fiable qu'un message parfois vide.
                if (engine.state.log.size > before) logLabel.text = engine.state.log.last()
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
                val suffix = if (playerHidden > 0) " · $playerHidden unité(s) camouflée(s)" else ""
                showMessage("Tour ${engine.state.round} — à vous d'agir.$suffix", true)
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
        messageBanner.text = text
        messageBanner.setTextColor(if (positive) Palette.TEXT else Palette.AMBER)
        messageBanner.background = activity.roundedBg(Color.argb(228, 8, 13, 20), 9f, if (positive) Palette.BORDER else Palette.AMBER, 1f)
        messageBanner.visibility = View.VISIBLE
    }

    // ---------------------------------------------------------------------
    // Aides ciblage des relais
    // ---------------------------------------------------------------------

    private fun objectiveHitChance(unit: GameUnit, obj: Objective): Int {
        val dist = unit.pos.chebyshevTo(obj.pos)
        val penalty = min(18, 3 * max(0, dist - unit.weapon.optimalRange))
        val steadyBonus = if (unit.steadyAim) 25 else 0
        return clampInt(80 - penalty + steadyBonus, 5, 95)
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
        shotAnimating = false
        handler.removeCallbacksAndMessages(null)
        engine.consumeShotEvents()
        mapView.cancelShotAnimation()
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

    private fun showBattleGuide() {
        if (outcomeShown || overlay != null) return
        if (engine.state.phase != Phase.PLAYER || enemyLoopRunning || shotAnimating) {
            showMessage("L'aide est disponible pendant votre tour.", false)
            return
        }
        val scrim = overlayLayer()
        val panel = activity.panel(16f, Palette.PANEL, Palette.CYAN_DARK).apply {
            setPadding(activity.dp(16f), activity.dp(12f), activity.dp(16f), activity.dp(12f))
        }
        val width = min(activity.resources.displayMetrics.widthPixels - activity.dp(36f), activity.dp(760f))
        val height = min(activity.resources.displayMetrics.heightPixels - activity.dp(20f), activity.dp(372f))
        scrim.addView(panel, FrameLayout.LayoutParams(width, height, Gravity.CENTER))
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        panel.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        header.addView(activity.heading("TUTORIEL & LÉGENDE", 19f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(activity.label("AIDE DE COMBAT", 9.5f, Palette.AMBER, bold = true, letterSpacing = 0.1f))
        panel.addView(activity.vSpace(5))
        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
        }
        scroll.addView(GuideContent.build(activity), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        panel.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        panel.addView(activity.vSpace(6))
        val close = HudButton(activity, "FERMER L'AIDE", HudButton.Kind.PRIMARY) { removeOverlay(scrim) }.apply {
            tag = "btn_guide_close"
            minimumHeight = activity.dp(38f)
            textSize = 12f
        }
        panel.addView(close, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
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
        private const val ENEMY_SHOT_PAUSE_MS = 160L
    }
}
