package com.spacetactics.app.ui.screens

import com.spacetactics.app.R
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import com.spacetactics.app.MainActivity
import com.spacetactics.app.MainActivity.AppScreen
import com.spacetactics.app.MainActivity.BaseTab
import com.spacetactics.app.MainActivity.CampaignReportData
import com.spacetactics.app.ui.*
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.campaign.CampaignContent
import com.spacetactics.core.campaign.CampaignMissionDef
import com.spacetactics.core.model.Faction

internal class CampaignReportScreen(private val activity: MainActivity) {
    fun show(victory: Boolean, battle: BattleEngine, def: CampaignMissionDef) {
        with(activity) {
            val data = CampaignReportData(
                victory = victory,
                missionDefIndex = def.index,
                statsText = reportStats(battle, victory)
            )
            activeCampaignReport = data
            renderCampaignReport(data)

        }
    }

    fun render(data: CampaignReportData) {
        with(activity) {
            val engine = campaign ?: run { showMainMenu(); return }
            val state = engine.state
            val victory = data.victory
            val def = CampaignContent.missionsFor(state.faction).getOrNull(data.missionDefIndex) ?: run {
                showBase(BaseTab.OPERATIONS)
                return
            }
            activeCampaignReport = data
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(22f), dp(22f), dp(22f), dp(22f))
                gravity = Gravity.CENTER_VERTICAL
            }
            root.addView(label(activity.getString(R.string.report_mission_title, def.chapterTitle.uppercase()), 10.5f, Palette.MUTED, bold = true, letterSpacing = 0.1f))
            root.addView(vSpace(4))
            val title = if (victory && state.completed) activity.getString(R.string.report_campagne_accomplie) else if (victory) activity.getString(R.string.report_objectif_rempli) else activity.getString(R.string.report_escouade_repliee)
            root.addView(heading(title.uppercase(), 34f, if (victory) Palette.GREEN else Palette.RED))
            root.addView(vSpace(3))
            root.addView(label(def.title, 17f, Palette.TEXT, bold = true, condensed = true))
            root.addView(vSpace(10))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            root.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val reportPanel = panel(14f, Palette.PANEL, if (victory) Palette.GREEN else Palette.RED).apply {
                setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f)
            }
            row.addView(reportPanel)
            reportPanel.addView(label(if (victory) activity.getString(R.string.report_transmission_du_qg) else activity.getString(R.string.report_transmission_du_qg), 9.5f, if (victory) Palette.GREEN else Palette.AMBER, bold = true, letterSpacing = 0.1f))
            reportPanel.addView(vSpace(4))
            reportPanel.addView(label(state.lastReport, 12.5f, Palette.TEXT).apply { setLineSpacing(dp(2f).toFloat(), 1.08f) })
            reportPanel.addView(vSpace(8))
            reportPanel.addView(label(data.statsText, 11f, Palette.MUTED, mono = true).apply { setLineSpacing(dp(2f).toFloat(), 1.05f) })

            val actions = panel(14f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
                setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f).apply { marginStart = dp(10f) }
            }
            row.addView(actions)
            actions.addView(label(activity.getString(R.string.report_prochaines_etapes), 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.1f))
            actions.addView(vSpace(5))
            if (victory) {
                val victoryText = if (state.completed) {
                    when (state.faction) {
                        Faction.HUMAN_ARCHIVE -> activity.getString(R.string.report_l_essaim_est_vaincu_votre_arche_peut)
                        Faction.VOID_SWARM -> activity.getString(R.string.report_le_voile_a_triomphe_la_ruche_peut)
                        Faction.CINDER_LEGION -> activity.getString(R.string.report_le_dernier_contrat_est_honore_la_legion)
                    }
                } else {
                    activity.getString(R.string.report_les_ressources_sont_creditees_rendez_vous_au)
                }
                actions.addView(label(
                    victoryText,
                    11.5f, Palette.TEXT
                ).apply { setLineSpacing(dp(1f).toFloat(), 1.04f) })
                actions.addView(vSpace(10))
                val cont = HudButton(this, activity.getString(R.string.report_retour_au_qg), HudButton.Kind.PRIMARY) { showBase(BaseTab.OPERATIONS) }.apply { tag = "btn_report_continue" }
                actions.addView(cont, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            } else {
                actions.addView(label(activity.getString(R.string.report_les_pertes_de_cet_assaut_sont_effacees), 11.5f, Palette.TEXT).apply {
                    setLineSpacing(dp(1f).toFloat(), 1.04f)
                })
                actions.addView(vSpace(10))
                val retry = HudButton(this, activity.getString(R.string.report_reessayer), HudButton.Kind.PRIMARY) { showBriefing() }.apply { tag = "btn_retry_mission" }
                actions.addView(retry, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                actions.addView(vSpace(5))
                val base = HudButton(this, activity.getString(R.string.report_retour_au_qg), HudButton.Kind.SECONDARY) { showBase(BaseTab.OPERATIONS) }.apply { tag = "btn_report_base" }
                actions.addView(base, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            setScreen(root, AppScreen.CAMPAIGN_REPORT)

        }
    }

}
