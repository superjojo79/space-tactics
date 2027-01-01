package com.spacetactics.app.ui.screens

import com.spacetactics.app.R
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.spacetactics.app.MainActivity
import com.spacetactics.app.ui.*
import com.spacetactics.core.campaign.CampaignContent
import com.spacetactics.core.campaign.CampaignEngine
import com.spacetactics.core.campaign.ResearchCatalog
import com.spacetactics.core.generation.MissionGenerator

internal class OperationsTabScreen(private val activity: MainActivity) {
    fun build(engine: CampaignEngine): View {
        with(activity) {
            val state = engine.state
            val (scroll, content) = scrollContainer()
            if (state.completed) {
                val card = panel(14f, Palette.PANEL, Palette.GREEN).apply { setPadding(dp(22f), dp(18f), dp(22f), dp(18f)) }
                content.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                card.addView(label(activity.getString(R.string.base_operations_completed, state.faction.label.uppercase()), 11f, Palette.GREEN, bold = true, letterSpacing = 0.16f))
                card.addView(vSpace(4))
                card.addView(heading(CampaignContent.endingTitle(state.faction), 28f))
                card.addView(vSpace(7))
                card.addView(label(
                    CampaignContent.endingText(state.faction),
                    13f, Palette.TEXT
                ).apply { setLineSpacing(dp(2f).toFloat(), 1.1f) })
                card.addView(vSpace(12))
                card.addView(label(activity.getString(R.string.base_operations_roster, state.roster.size, state.researched.size, ResearchCatalog.forFaction(state.faction).size, state.difficulty.label), 12f, Palette.MUTED, mono = true))
                card.addView(vSpace(12))
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val again = HudButton(this, activity.getString(R.string.base_nouvelle_campagne), HudButton.Kind.PRIMARY) { showCampaignSetup() }.apply { tag = "btn_new_campaign_from_base" }
                val skirmish = HudButton(this, activity.getString(R.string.base_escarmouche_libre), HudButton.Kind.SECONDARY) { showSkirmishSetup() }
                row.addView(again, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
                row.addView(skirmish, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                card.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                return scroll
            }

            val def = engine.currentMission() ?: return scroll
            val request = engine.missionRequest()
            val reward = engine.missionRewardPreview()
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

            val left = panel(14f, Palette.PANEL, Palette.BORDER).apply {
                setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f)
            }
            row.addView(left)
            left.addView(label(def.chapterTitle.uppercase(), 10f, Palette.AMBER, bold = true, letterSpacing = 0.09f))
            left.addView(vSpace(3))
            left.addView(heading(def.title, 25f))
            left.addView(vSpace(6))
            left.addView(label(def.briefing, 12.5f, Palette.TEXT).apply { setLineSpacing(dp(2f).toFloat(), 1.08f) })
            left.addView(vSpace(9))
            left.addView(label(activity.getString(R.string.base_operations_objective, objectiveDescription(def.objective, request?.let { MissionGenerator.surviveRoundsFor(it.objective, it.difficulty) } ?: 6)), 11f, Palette.CYAN, bold = true))
            if (state.lastReport.isNotBlank()) {
                left.addView(vSpace(8))
                left.addView(label(activity.getString(R.string.base_dernier_rapport), 9.5f, Palette.DIM, bold = true, letterSpacing = 0.08f))
                left.addView(label(state.lastReport, 10.5f, Palette.MUTED).apply {
                    maxLines = 3
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
            }

            val right = panel(14f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
                setPadding(dp(14f), dp(11f), dp(14f), dp(11f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10f) }
            }
            row.addView(right)
            right.addView(label(activity.getString(R.string.base_renseignement), 10f, Palette.CYAN, bold = true, letterSpacing = 0.11f))
            right.addView(vSpace(5))
            right.addView(label(activity.getString(R.string.base_operations_mission_facts, state.faction.label, def.biome.label, def.faction.label, def.threatLabel, state.difficulty.label, request?.enemyCount ?: def.baseEnemyCount), 11f, Palette.TEXT, mono = true).apply {
                setLineSpacing(dp(2f).toFloat(), 1.05f)
            })
            right.addView(vSpace(7))
            right.addView(label(activity.getString(R.string.base_recompenses_estimees), 9.5f, Palette.DIM, bold = true, letterSpacing = 0.08f))
            right.addView(vSpace(3))
            right.addView(label(formatReward(reward), 11.5f, Palette.AMBER, bold = true, mono = true))
            if (state.failedAttempts > 0) {
                right.addView(vSpace(6))
                right.addView(label(activity.getString(R.string.base_renseignement_affine_un_ennemi_de_moins_et), 10.5f, Palette.AMBER, bold = true))
            }
            right.addView(vSpace(9))
            val deploy = button(activity.getString(R.string.base_briefing_deploiement), HudButton.Kind.PRIMARY, 1f) { showBriefing() }.apply {
                tag = "btn_deploy"
                minimumHeight = dp(44f)
            }
            right.addView(deploy, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            right.addView(vSpace(5))
            val second = button(activity.getString(R.string.base_escarmouche_libre), HudButton.Kind.GHOST, 1f) { showSkirmishSetup() }.apply { minimumHeight = dp(34f) }
            right.addView(second, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

            content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            return scroll

        }
    }

}
