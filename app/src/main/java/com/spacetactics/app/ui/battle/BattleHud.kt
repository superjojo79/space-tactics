package com.spacetactics.app.ui.battle

import com.spacetactics.app.R
import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.spacetactics.app.ui.HudButton
import com.spacetactics.app.ui.Palette
import com.spacetactics.app.ui.TacticalMapView
import com.spacetactics.app.ui.dp
import com.spacetactics.app.ui.heading
import com.spacetactics.app.ui.label
import com.spacetactics.app.ui.panel
import com.spacetactics.app.ui.roundedBg

/** Callbacks du coordinateur de bataille, sans exposer le moteur à la vue. */
internal data class BattleHudCallbacks(
    val showGuide: () -> Unit,
    val toggleTarget: () -> Unit,
    val activateAbility: () -> Unit,
    val interact: () -> Unit,
    val overwatch: () -> Unit,
    val hunker: () -> Unit,
    val hide: () -> Unit,
    val pass: () -> Unit,
    val endTurn: () -> Unit,
    val quit: () -> Unit,
)

/** Vues dynamiques construites par [BattleHud]. */
internal class BattleViews(
    val roundLabel: TextView,
    val objectiveLabel: TextView,
    val phaseBadge: TextView,
    val unitName: TextView,
    val unitClass: TextView,
    val hpLabel: TextView,
    val hpBar: ProgressBar,
    val statsLabel: TextView,
    val weaponLabel: TextView,
    val abilityLabel: TextView,
    val hintLabel: TextView,
    val attackTile: ActionTile,
    val abilityTile: ActionTile,
    val interactTile: ActionTile,
    val overwatchTile: ActionTile,
    val hunkerTile: ActionTile,
    val hideTile: ActionTile,
    val passTile: ActionTile,
    val endTurnButton: HudButton,
    val messageBanner: TextView,
    val logLabel: TextView,
)

/**
 * Construction de l'interface de bataille : carte à gauche, bandeau et barre
 * d'actions permanentes, panneau de commandement à droite. Aucun état de jeu.
 */
internal class BattleHud(private val activity: Activity) {
    fun build(root: FrameLayout, title: String, mapView: TacticalMapView, callbacks: BattleHudCallbacks): BattleViews {
        lateinit var roundLabel: TextView
        lateinit var objectiveLabel: TextView
        lateinit var phaseBadge: TextView
        lateinit var unitName: TextView
        lateinit var unitClass: TextView
        lateinit var hpLabel: TextView
        lateinit var hpBar: ProgressBar
        lateinit var statsLabel: TextView
        lateinit var weaponLabel: TextView
        lateinit var abilityLabel: TextView
        lateinit var hintLabel: TextView
        lateinit var attackTile: ActionTile
        lateinit var abilityTile: ActionTile
        lateinit var interactTile: ActionTile
        lateinit var overwatchTile: ActionTile
        lateinit var hunkerTile: ActionTile
        lateinit var hideTile: ActionTile
        lateinit var passTile: ActionTile
        lateinit var endTurnButton: HudButton
        lateinit var messageBanner: TextView
        lateinit var logLabel: TextView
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
        val helpButton = HudButton(activity, activity.getString(R.string.battle_aide), HudButton.Kind.GHOST) { callbacks.showGuide() }.apply {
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
        attackTile = ActionTile(activity, "btn_attack", Palette.CYAN) { callbacks.toggleTarget() }
        abilityTile = ActionTile(activity, "btn_ability", Palette.AMBER) { callbacks.activateAbility() }
        interactTile = ActionTile(activity, "btn_interact", Palette.AMBER) { callbacks.interact() }
        overwatchTile = ActionTile(activity, "btn_overwatch", Palette.CYAN) { callbacks.overwatch() }
        hunkerTile = ActionTile(activity, "btn_hunker", Palette.AMBER) { callbacks.hunker() }
        hideTile = ActionTile(activity, "btn_hide", Palette.VIOLET) { callbacks.hide() }
        passTile = ActionTile(activity, "btn_pass", Palette.MUTED) { callbacks.pass() }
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
        val quitButton = HudButton(activity, activity.getString(R.string.battle_quitter), HudButton.Kind.GHOST) { callbacks.quit() }.apply {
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
        phaseBadge = activity.label(activity.getString(R.string.battle_a_vous), 10f, Palette.CYAN, bold = true, condensed = true, letterSpacing = 0.06f).apply {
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
        unitName = activity.label(activity.getString(R.string.common_em_dash), 14f, Palette.TEXT, bold = true, condensed = true).apply {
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
        tips.addView(activity.label(activity.getString(R.string.battle_reperes_de_combat), 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.08f))
        tips.addView(activity.label(
            activity.getString(R.string.battle_2_pa_par_tour_1_pa_par) +
                activity.getString(R.string.battle_un_seul_tir_par_tour_chaque_bouton),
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
        endTurnButton = HudButton(activity, activity.getString(R.string.battle_fin_de_tour), HudButton.Kind.PRIMARY) { callbacks.endTurn() }.apply {
            tag = "btn_end_turn"
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            minimumHeight = activity.dp(42f)
            textSize = 14f
        }
        side.addView(endTurnButton)
            return BattleViews(roundLabel = roundLabel, objectiveLabel = objectiveLabel, phaseBadge = phaseBadge, unitName = unitName, unitClass = unitClass, hpLabel = hpLabel, hpBar = hpBar, statsLabel = statsLabel, weaponLabel = weaponLabel, abilityLabel = abilityLabel, hintLabel = hintLabel, attackTile = attackTile, abilityTile = abilityTile, interactTile = interactTile, overwatchTile = overwatchTile, hunkerTile = hunkerTile, hideTile = hideTile, passTile = passTile, endTurnButton = endTurnButton, messageBanner = messageBanner, logLabel = logLabel)
    }
}
