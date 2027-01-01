package com.spacetactics.app.ui.screens

import com.spacetactics.app.R
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import com.spacetactics.app.MainActivity
import com.spacetactics.app.MainActivity.AppScreen
import com.spacetactics.app.MainActivity.SkirmishReportData
import com.spacetactics.app.ui.*
import com.spacetactics.core.battle.BattleEngine

internal class SkirmishReportScreen(private val activity: MainActivity) {
    fun show(victory: Boolean, battle: BattleEngine) {
        with(activity) {
            val data = SkirmishReportData(
                victory = victory,
                request = lastSkirmishRequest,
                reason = battle.state.resultReason.ifBlank {
                    if (victory) activity.getString(R.string.report_tous_les_objectifs_sont_remplis) else activity.getString(R.string.report_l_escouade_a_ete_submergee)
                },
                round = battle.state.round,
                statsText = reportStats(battle, victory)
            )
            activeSkirmishReport = data
            renderSkirmishReport(data)

        }
    }

    fun render(data: SkirmishReportData) {
        with(activity) {
            val victory = data.victory
            val req = data.request
            lastSkirmishRequest = req
            activeSkirmishReport = data
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(22f), dp(22f), dp(22f), dp(22f))
                gravity = Gravity.CENTER_VERTICAL
            }
            root.addView(label(activity.getString(R.string.report_rapport_d_escarmouche), 10.5f, Palette.MUTED, bold = true, letterSpacing = 0.1f))
            root.addView(vSpace(4))
            root.addView(heading(if (victory) activity.getString(R.string.report_victoire) else activity.getString(R.string.report_defaite), 34f, if (victory) Palette.GREEN else Palette.RED))
            root.addView(vSpace(3))
            root.addView(label(
                listOfNotNull(req?.objective?.label, req?.biome?.label, req?.faction?.label, req?.difficulty?.label).joinToString("  ·  "),
                13f, Palette.TEXT, bold = true, condensed = true
            ))
            root.addView(vSpace(10))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            root.addView(row)
            val reportPanel = panel(14f, Palette.PANEL, if (victory) Palette.GREEN else Palette.RED).apply {
                setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f)
            }
            row.addView(reportPanel)
            reportPanel.addView(label(if (victory) activity.getString(R.string.report_objectif_rempli) else activity.getString(R.string.report_essai_a_reprendre), 9.5f, if (victory) Palette.GREEN else Palette.AMBER, bold = true, letterSpacing = 0.1f))
            reportPanel.addView(vSpace(4))
            reportPanel.addView(label(data.reason, 12.5f, Palette.TEXT))
            reportPanel.addView(vSpace(5))
            reportPanel.addView(label(activity.getString(R.string.skirmish_round_seed, data.round, req?.seed ?: "—"), 11f, Palette.AMBER, bold = true, mono = true))
            reportPanel.addView(vSpace(8))
            reportPanel.addView(label(data.statsText, 11f, Palette.MUTED, mono = true).apply { setLineSpacing(dp(2f).toFloat(), 1.05f) })

            val actions = panel(14f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
                setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f).apply { marginStart = dp(10f) }
            }
            row.addView(actions)
            actions.addView(label(activity.getString(R.string.report_rejouer), 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.1f))
            actions.addView(vSpace(5))
            val again = HudButton(this, activity.getString(R.string.report_rejouer_meme_graine), HudButton.Kind.PRIMARY) {
                req?.let { launchSkirmish(it) }
            }.apply {
                tag = "btn_skirmish_again"
                isEnabled = req != null
            }
            actions.addView(again, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            actions.addView(vSpace(5))
            val modify = HudButton(this, activity.getString(R.string.report_nouvelle_escarmouche), HudButton.Kind.SECONDARY) {
                skirmishConfig.seedText = ""
                showSkirmishSetup()
            }.apply { tag = "btn_skirmish_setup" }
            actions.addView(modify, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            actions.addView(vSpace(5))
            val menu = HudButton(this, activity.getString(R.string.report_menu_principal), HudButton.Kind.GHOST) { showMainMenu() }.apply { tag = "btn_skirmish_menu" }
            actions.addView(menu, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            setScreen(root, AppScreen.SKIRMISH_REPORT)

        }
    }

}
