package com.spacetactics.app.ui.screens

import com.spacetactics.app.R
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.spacetactics.app.MainActivity
import com.spacetactics.app.MainActivity.BaseTab
import com.spacetactics.app.ui.*
import com.spacetactics.core.campaign.CampaignEngine
import com.spacetactics.core.campaign.ResearchCatalog

internal class ResearchTabScreen(private val activity: MainActivity) {
    fun build(engine: CampaignEngine): View {
        with(activity) {
            val state = engine.state
            val (scroll, content) = scrollContainer()
            val factionTechs = ResearchCatalog.forFaction(state.faction)
            content.addView(label(
                activity.getString(R.string.base_research_header, state.faction.researchLabel.uppercase(), state.researched.size, factionTechs.size),
                10f, Palette.MUTED, bold = true, letterSpacing = 0.05f
            ).apply { setPadding(dp(2f), 0, 0, dp(6f)) })
            val legend = panel(10f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
                setPadding(dp(11f), dp(7f), dp(11f), dp(7f))
            }
            legend.addView(label(activity.getString(R.string.base_comment_rechercher), 9.5f, Palette.AMBER, bold = true, letterSpacing = 0.08f))
            legend.addView(label(
                activity.getString(R.string.base_une_technologie_est_immediate_et_definitive_son) +
                    activity.getString(R.string.base_les_prerequis_doivent_etre_acquis_avant_de),
                10f, Palette.MUTED
            ).apply {
                setLineSpacing(dp(1f).toFloat(), 1.03f)
                maxLines = 3
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            content.addView(legend, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8f)
            })
            val techs = factionTechs
            for (pair in techs.chunked(2)) {
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (index in pair.indices) {
                    val def = pair[index]
                    row.addView(buildTechCard(engine, def.id), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (index > 0) marginStart = dp(8f)
                    })
                }
                content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) })
            }
            return scroll

        }
    }

    fun buildTechCard(engine: CampaignEngine, techId: String): View {
        with(activity) {
            val state = engine.state
            val def = ResearchCatalog.byId(techId) ?: return panel()
            val owned = techId in state.researched
            val available = engine.isResearchAvailable(techId)
            val can = engine.canResearch(techId)
            val affordable = state.resources.canAfford(def.cost)
            val card = panel(12f, if (owned) Color.rgb(11, 30, 27) else Palette.PANEL, if (owned) Color.rgb(41, 113, 83) else Palette.BORDER).apply {
                setPadding(dp(13f), dp(10f), dp(13f), dp(10f))
            }
            val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            card.addView(titleRow)
            titleRow.addView(heading(def.name.uppercase(), 15.5f, if (owned) Palette.GREEN else Palette.TEXT), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (owned) titleRow.addView(label(activity.getString(R.string.base_acquise), 10f, Palette.GREEN, bold = true, letterSpacing = 0.06f))
            card.addView(vSpace(4))
            card.addView(label(def.effectSummary, 11.5f, Palette.AMBER, bold = true).apply { maxLines = 2 })
            card.addView(label(def.description, 10.5f, Palette.MUTED).apply { maxLines = 2; setLineSpacing(dp(1f).toFloat(), 1.02f) })
            card.addView(vSpace(4))
            val prereqNames = def.prerequisites.mapNotNull { ResearchCatalog.byId(it)?.name }
            val missingPrereqNames = def.prerequisites.filter { it !in state.researched }.mapNotNull { ResearchCatalog.byId(it)?.name }
            val prereqText = if (prereqNames.isEmpty()) activity.getString(R.string.base_aucun_prerequis) else activity.getString(R.string.base_research_prereqs, prereqNames.joinToString(", "))
            card.addView(label(prereqText, 10f, if (available || owned) Palette.DIM else Palette.RED, mono = false).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            card.addView(label(activity.getString(R.string.base_research_cost, formatCost(def.cost)), 10.5f, if (affordable || owned) Palette.TEXT else Palette.RED, bold = true, mono = true))
            val statusText = when {
                owned -> activity.getString(R.string.base_effet_actif_sur_toute_l_escouade)
                !available -> activity.getString(R.string.base_research_missing_prereqs, missingPrereqNames.joinToString(", "))
                !affordable -> activity.getString(R.string.base_research_missing_resources, missingResourcesText(state.resources, def.cost))
                else -> activity.getString(R.string.base_recherche_immediate_l_effet_s_applique_aussitot)
            }
            val statusColor = when {
                owned -> Palette.GREEN
                !available || !affordable -> Palette.RED
                else -> Palette.GREEN
            }
            card.addView(label(statusText, 10f, statusColor, bold = true).apply {
                setLineSpacing(dp(1f).toFloat(), 1.02f)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            val btn = HudButton(
                this,
                when {
                    owned -> activity.getString(R.string.base_technologie_acquise)
                    !available -> activity.getString(R.string.base_prerequis_manquant)
                    !affordable -> activity.getString(R.string.base_ressources_insuffisantes)
                    else -> activity.getString(R.string.base_lancer_la_recherche)
                },
                if (can) HudButton.Kind.PRIMARY else HudButton.Kind.GHOST
            ) {
                runCampaignAction(BaseTab.RESEARCH) { engine.startResearch(techId) }
            }.apply {
                tag = "btn_research_${def.id}"
                isEnabled = can
                textSize = 11f
                minimumHeight = dp(34f)
                setPadding(dp(6f), dp(4f), dp(6f), dp(4f))
            }
            card.addView(btn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6f) })
            return card

        }
    }

}
