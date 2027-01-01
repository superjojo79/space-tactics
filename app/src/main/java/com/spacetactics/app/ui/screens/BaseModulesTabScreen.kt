package com.spacetactics.app.ui.screens

import com.spacetactics.app.R
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.spacetactics.app.MainActivity
import com.spacetactics.app.MainActivity.BaseTab
import com.spacetactics.app.ui.*
import com.spacetactics.core.campaign.BaseModule
import com.spacetactics.core.campaign.CampaignContent
import com.spacetactics.core.campaign.CampaignEngine
import com.spacetactics.core.model.UnitCatalog

internal class BaseModulesTabScreen(private val activity: MainActivity) {
    fun build(engine: CampaignEngine): View {
        with(activity) {
            val state = engine.state
            val (scroll, content) = scrollContainer()
            content.addView(label(activity.getString(R.string.base_modules_title, state.faction.baseLabel.uppercase()), 10f, Palette.MUTED, bold = true, letterSpacing = 0.11f).apply {
                setPadding(dp(2f), 0, 0, dp(5f))
            })
            val legend = panel(10f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
                setPadding(dp(11f), dp(7f), dp(11f), dp(7f))
            }
            legend.addView(label(activity.getString(R.string.base_comprendre_les_ressources), 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.08f))
            legend.addView(label(
                activity.getString(R.string.base_cr_credits_modules_et_recrutement_al_alliages) +
                    activity.getString(R.string.base_xe_xenon_modules_avances_et_recherches_sc),
                10f, Palette.MUTED
            ).apply {
                setLineSpacing(dp(1f).toFloat(), 1.03f)
                maxLines = 3
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            content.addView(legend, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8f)
            })
            val modules = BaseModule.values()
            for (pair in modules.toList().chunked(2)) {
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (index in pair.indices) {
                    val module = pair[index]
                    row.addView(buildModuleCard(engine, module), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (index > 0) marginStart = dp(8f)
                    })
                }
                content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8f)
                })
            }
            content.addView(label(
                activity.getString(R.string.base_prerequis_le_qg_doit_atteindre_le_niveau) +
                    activity.getString(R.string.base_l_atelier_ameliore_les_armes_et_armures),
                10.5f, Palette.DIM
            ).apply { setPadding(dp(2f), dp(2f), dp(2f), 0) })
            return scroll

        }
    }

    fun buildModuleCard(engine: CampaignEngine, module: BaseModule): View {
        with(activity) {
            val state = engine.state
            val level = state.modules.level(module)
            val cost = engine.upgradeCost(module)
            val card = panel(12f, Palette.PANEL, Palette.BORDER).apply {
                setPadding(dp(13f), dp(10f), dp(13f), dp(10f))
            }
            val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            card.addView(titleRow)
            titleRow.addView(heading(module.label.uppercase(), 19f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            titleRow.addView(label(activity.getString(R.string.base_module_level, level, CampaignContent.MAX_MODULE_LEVEL), 11f, Palette.CYAN, bold = true, mono = true))
            card.addView(vSpace(4))
            card.addView(label(activity.getString(R.string.base_module_current, moduleEffectAtLevel(module, level)), 10.5f, Palette.AMBER, bold = true))
            if (cost != null) {
                card.addView(label(activity.getString(R.string.base_module_next, level + 1, moduleEffectAtLevel(module, level + 1)), 10.5f, Palette.GREEN, bold = true))
            }
            card.addView(label(module.description, 10.5f, Palette.MUTED).apply { maxLines = 3; setLineSpacing(dp(1f).toFloat(), 1.03f) })
            card.addView(vSpace(5))
            if (cost == null) {
                card.addView(label(activity.getString(R.string.base_niveau_maximal_atteint), 10.5f, Palette.GREEN, bold = true, mono = true))
                val max = HudButton(this, activity.getString(R.string.base_niveau_maximal), HudButton.Kind.GHOST) {}
                max.isEnabled = false
                max.tag = "btn_upgrade_${module.name}"
                card.addView(max, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(5f) })
            } else {
                val target = level + 1
                val prereqOk = module == BaseModule.COMMAND || state.modules.command >= target
                val affordable = state.resources.canAfford(cost)
                card.addView(label(activity.getString(R.string.base_module_upgrade_cost, target, formatCost(cost)), 10.5f, if (affordable) Palette.TEXT else Palette.RED, bold = true, mono = true))
                val reason = when {
                    !prereqOk -> activity.getString(R.string.base_module_blocked, target)
                    !affordable -> activity.getString(R.string.base_module_missing, missingResourcesText(state.resources, cost))
                    else -> activity.getString(R.string.base_pret_l_amelioration_s_applique_immediatement_a)
                }
                card.addView(label(reason, 10f, when {
                    !prereqOk || !affordable -> Palette.RED
                    else -> Palette.GREEN
                }, bold = true).apply {
                    setLineSpacing(dp(1f).toFloat(), 1.02f)
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
                val up = HudButton(
                    this,
                    when {
                        !prereqOk -> activity.getString(R.string.base_qg_niv_target_requis, target)
                        !affordable -> activity.getString(R.string.base_ressources_insuffisantes)
                        else -> activity.getString(R.string.base_ameliorer_le_module)
                    },
                    HudButton.Kind.PRIMARY
                ) {
                    runCampaignAction(BaseTab.BASE) { engine.upgradeModule(module) }
                }.apply {
                    tag = "btn_upgrade_${module.name}"
                    isEnabled = prereqOk && affordable
                    textSize = 11f
                    minimumHeight = dp(36f)
                    setPadding(dp(6f), dp(4f), dp(6f), dp(4f))
                }
                card.addView(up, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(5f) })
            }
            return card

        }
    }

    fun moduleEffectAtLevel(module: BaseModule, level: Int): String {
        with(activity) {
            val bonus = (level - 1).coerceAtLeast(0)
            return when (module) {
                BaseModule.COMMAND -> activity.getString(R.string.base_module_reward, bonus * 10)
                BaseModule.BARRACKS -> activity.getString(R.string.base_module_roster, 4 + bonus * 2)
                BaseModule.WORKSHOP -> activity.getString(R.string.base_module_equipment, UnitCatalog.romain(level.coerceIn(1, CampaignContent.MAX_MODULE_LEVEL)), bonus, bonus)
                BaseModule.LABORATORY -> activity.getString(R.string.base_module_science, bonus * 25)
            }

        }
    }

}
