package com.spacetactics.app.ui.battle

import com.spacetactics.app.R
import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.spacetactics.app.ui.GuideContent
import com.spacetactics.app.ui.HudButton
import com.spacetactics.app.ui.Palette
import com.spacetactics.app.ui.dp
import com.spacetactics.app.ui.heading
import com.spacetactics.app.ui.label
import com.spacetactics.app.ui.panel
import com.spacetactics.app.ui.vSpace
import kotlin.math.min

/**
 * Calques modaux de la bataille : fin de combat, aide et confirmation
 * d'abandon. Les règles et l'état restent dans [com.spacetactics.app.ui.BattleScreen].
 */
internal class BattleOverlays(
    private val activity: Activity,
    private val root: FrameLayout,
    private val onReport: (Boolean) -> Unit,
    private val onAbandon: () -> Unit,
) {
    var current: FrameLayout? = null
        private set

    fun showOutcome(victory: Boolean, reason: String, survivorsLine: String, stats: String) {
        val scrim = overlayLayer()
        val panel = activity.panel(16f, Palette.PANEL, if (victory) Palette.GREEN else Palette.RED).apply {
            setPadding(activity.dp(22f), activity.dp(18f), activity.dp(22f), activity.dp(18f))
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val panelWidth = min(activity.resources.displayMetrics.widthPixels - activity.dp(40f), activity.dp(480f))
        scrim.addView(panel, FrameLayout.LayoutParams(panelWidth, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        panel.addView(activity.heading(if (victory) activity.getString(R.string.battle_victoire) else activity.getString(R.string.battle_defaite), 34f, if (victory) Palette.GREEN else Palette.RED))
        panel.addView(activity.vSpace(5))
        panel.addView(activity.label(reason, 16f, Palette.TEXT, bold = true, condensed = true))
        panel.addView(activity.vSpace(3))
        panel.addView(activity.label(survivorsLine, 12.5f, Palette.MUTED).apply {
            gravity = Gravity.CENTER
            maxLines = 4
        })
        panel.addView(activity.vSpace(10))
        val statsLabel = activity.label(stats, 12f, Palette.TEXT, mono = true).apply {
            gravity = Gravity.CENTER
            setLineSpacing(activity.dp(2f).toFloat(), 1f)
        }
        panel.addView(statsLabel)
        panel.addView(activity.vSpace(14))
        val button = HudButton(activity, activity.getString(R.string.battle_voir_le_rapport), HudButton.Kind.PRIMARY) {
            onReport(victory)
        }.apply {
            tag = "btn_battle_report"
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            minimumHeight = activity.dp(46f)
        }
        panel.addView(button)
    }

    fun showGuide() {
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
        header.addView(activity.heading(activity.getString(R.string.battle_tutoriel_legende), 19f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(activity.label(activity.getString(R.string.battle_aide_de_combat), 9.5f, Palette.AMBER, bold = true, letterSpacing = 0.1f))
        panel.addView(activity.vSpace(5))
        val scroll = ScrollView(activity).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
        }
        scroll.addView(GuideContent.build(activity), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        panel.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        panel.addView(activity.vSpace(6))
        val close = HudButton(activity, activity.getString(R.string.battle_fermer_l_aide), HudButton.Kind.PRIMARY) { remove(scrim) }.apply {
            tag = "btn_guide_close"
            minimumHeight = activity.dp(38f)
            textSize = 12f
        }
        panel.addView(close, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    fun showAbandonConfirm() {
        val scrim = overlayLayer()
        val panel = activity.panel(16f, Palette.PANEL, Palette.BORDER).apply {
            setPadding(activity.dp(20f), activity.dp(16f), activity.dp(20f), activity.dp(16f))
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val panelWidth = min(activity.resources.displayMetrics.widthPixels - activity.dp(32f), activity.dp(390f))
        scrim.addView(panel, FrameLayout.LayoutParams(panelWidth, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        panel.addView(activity.heading(activity.getString(R.string.battle_quitter_la_mission), 21f, Palette.TEXT))
        panel.addView(activity.vSpace(5))
        panel.addView(activity.label(activity.getString(R.string.battle_la_progression_de_ce_combat_sera_perdue), 12f, Palette.MUTED).apply { gravity = Gravity.CENTER })
        panel.addView(activity.vSpace(12))
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val stay = HudButton(activity, activity.getString(R.string.battle_poursuivre), HudButton.Kind.PRIMARY) { remove(scrim) }.apply { tag = "btn_abandon_stay" }
        val leave = HudButton(activity, activity.getString(R.string.battle_quitter), HudButton.Kind.DANGER) {
            remove(scrim)
            onAbandon()
        }.apply { tag = "btn_abandon_confirm" }
        row.addView(stay, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = activity.dp(8f) })
        row.addView(leave, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    fun removeCurrent() {
        current?.let(::remove)
    }

    private fun remove(view: View) {
        (view.parent as? ViewGroup)?.removeView(view)
        if (current === view) current = null
    }

    private fun overlayLayer(): FrameLayout {
        val scrim = FrameLayout(activity).apply {
            setBackgroundColor(Color.argb(205, 3, 6, 11))
            isClickable = true
            isFocusable = true
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        root.addView(scrim)
        current = scrim
        return scrim
    }
}
