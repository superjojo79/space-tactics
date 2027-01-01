package com.spacetactics.app.ui.screens

import com.spacetactics.app.R
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.spacetactics.app.MainActivity
import com.spacetactics.app.MainActivity.BaseTab
import com.spacetactics.app.ui.*
import com.spacetactics.core.campaign.CampaignEngine
import com.spacetactics.core.campaign.CampaignState
import com.spacetactics.core.campaign.Resources
import com.spacetactics.core.model.UnitCatalog
import com.spacetactics.core.model.UnitClass

internal class SquadTabScreen(private val activity: MainActivity) {
    fun build(engine: CampaignEngine): View {
        with(activity) {
            val state = engine.state
            val (scroll, content) = scrollContainer()
            val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            content.addView(topRow)
            topRow.addView(label(activity.getString(R.string.base_squad_header, state.roster.size, engine.maxRoster(), state.faction.label.uppercase(), UnitCatalog.romain(engine.equipmentTier())), 11.5f, Palette.CYAN, bold = true, mono = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val selectedIds = engine.validSelectedSquad()
            val deployed = engine.buildSquad()
            val deployedIds = deployed.mapNotNull { it.rosterId }
            val deployRank = deployedIds.withIndex().associate { it.value to it.index + 1 }
            topRow.addView(label(
                if (selectedIds.isEmpty()) activity.getString(R.string.base_selection_auto_les_4_meilleurs)
                else activity.getString(R.string.base_squad_manual_count, selectedIds.size, CampaignEngine.MAX_SQUAD_SIZE),
                10.5f, if (selectedIds.isEmpty()) Palette.MUTED else Palette.CYAN, bold = selectedIds.isNotEmpty()
            ))
            content.addView(vSpace(6))

            val recruitCost = Resources(credits = UnitCatalog.RECRUIT_COST_CREDITS, alloys = UnitCatalog.RECRUIT_COST_ALLOYS)
            val recruitInfo = panel(10f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
                setPadding(dp(11f), dp(7f), dp(11f), dp(7f))
            }
            recruitInfo.addView(label(activity.getString(R.string.base_squad_recruit_title, UnitCatalog.RECRUIT_COST_CREDITS, UnitCatalog.RECRUIT_COST_ALLOYS), 9.5f, Palette.AMBER, bold = true, letterSpacing = 0.06f))
            recruitInfo.addView(label(
                activity.getString(R.string.base_la_recrue_rejoint_l_escouade_au_niveau) +
                    activity.getString(R.string.base_squad_recruit_rule_tail, CampaignEngine.MAX_SQUAD_SIZE),
                10f, Palette.MUTED
            ).apply {
                setLineSpacing(dp(1f).toFloat(), 1.03f)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            val recruitStatus = when {
                state.roster.size >= engine.maxRoster() && engine.maxRoster() >= 8 ->
                    activity.getString(R.string.base_squad_roster_max, state.roster.size) to Palette.RED
                state.roster.size >= engine.maxRoster() ->
                    activity.getString(R.string.base_squad_roster_full, state.roster.size, engine.maxRoster()) to Palette.RED
                !state.resources.canAfford(recruitCost) ->
                    activity.getString(R.string.base_squad_missing_resources, missingResourcesText(state.resources, recruitCost)) to Palette.RED
                else ->
                    activity.getString(R.string.base_ressources_suffisantes_choisissez_une_classe_ci_dessous) to Palette.GREEN
            }
            recruitInfo.addView(label(recruitStatus.first, 10f, recruitStatus.second, bold = true).apply {
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            content.addView(recruitInfo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(7f)
            })

            val rosterRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            content.addView(rosterRow)
            rosterRow.addView(label(activity.getString(R.string.base_recruter_une_classe), 10.5f, Palette.AMBER, bold = true, mono = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val recruitButtons = mutableListOf<HudButton>()
            for (cls in UnitCatalog.classesFor(state.faction)) {
                if (recruitButtons.isNotEmpty()) rosterRow.addView(hSpace(4))
                val btn = chip(cls.label.uppercase(), false) {
                    runCampaignAction(BaseTab.SQUAD) { engine.recruit(cls) }
                }.apply {
                    tag = "btn_recruit_${cls.name}"
                    isEnabled = engine.canRecruit(cls)
                    minimumHeight = dp(30f)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                    setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
                }
                rosterRow.addView(btn)
                recruitButtons += btn
            }
            content.addView(vSpace(8))

            val classes = UnitCatalog.classesFor(state.faction)
            content.addView(label(activity.getString(R.string.base_role_des_classes_recrutables), 10f, Palette.MUTED, bold = true, letterSpacing = 0.09f).apply {
                setPadding(dp(2f), 0, 0, dp(4f))
            })
            for (pair in classes.chunked(2)) {
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (index in pair.indices) {
                    row.addView(buildClassPreview(engine, pair[index]), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (index > 0) marginStart = dp(8f)
                    })
                }
                content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6f)
                })
            }
            content.addView(vSpace(2))

            // Aperçu de l'escouade qui partira en mission, dans son ordre de déploiement.
            val deployPanel = panel(10f, Palette.PANEL_LIGHT, if (selectedIds.isEmpty()) Palette.BORDER else Palette.CYAN_DARK).apply {
                setPadding(dp(11f), dp(7f), dp(11f), dp(7f))
            }
            val deployHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            deployPanel.addView(deployHeader)
            deployHeader.addView(label(
                activity.getString(R.string.base_squad_deployed, deployed.size, CampaignEngine.MAX_SQUAD_SIZE),
                9.5f, Palette.CYAN, bold = true, letterSpacing = 0.06f
            ), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val autoBtn = HudButton(this, activity.getString(R.string.base_selection_auto), HudButton.Kind.GHOST) {
                val result = engine.clearSquadSelection()
                if (result.success) persistCampaign()
                toast(result.message)
                showBase(BaseTab.SQUAD)
            }.apply {
                tag = "btn_squad_select_auto"
                isEnabled = selectedIds.isNotEmpty()
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                minimumHeight = dp(28f)
                setPadding(dp(8f), dp(3f), dp(8f), dp(3f))
            }
            deployHeader.addView(autoBtn)
            deployPanel.addView(vSpace(3))
            if (deployed.isEmpty()) {
                deployPanel.addView(label(activity.getString(R.string.base_aucun_operateur_deployable_recrutez_avant_de_partir), 10f, Palette.RED, bold = true))
            } else {
                deployPanel.addView(label(
                    deployed.mapIndexed { index, u ->
                        activity.getString(R.string.base_squad_slot, index + 1, u.name, u.cls?.label ?: "?", u.level)
                    }.joinToString("   ·   "),
                    10f, Palette.TEXT, mono = true
                ).apply {
                    setLineSpacing(dp(1f).toFloat(), 1.04f)
                })
                val completion = deployedIds.count { it !in selectedIds }
                val modeText = when {
                    selectedIds.isEmpty() -> activity.getString(R.string.base_selection_automatique_les_meilleurs_elements_disponibles_partent)
                    completion > 0 -> activity.getString(R.string.base_squad_manual_completed, selectedIds.size, CampaignEngine.MAX_SQUAD_SIZE)
                    else -> activity.getString(R.string.base_squad_manual_order, selectedIds.size, CampaignEngine.MAX_SQUAD_SIZE)
                }
                deployPanel.addView(label(modeText, 9.5f, Palette.MUTED).apply {
                    setLineSpacing(dp(1f).toFloat(), 1.03f)
                })
            }
            content.addView(deployPanel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(7f)
            })

            content.addView(label(activity.getString(R.string.base_squad_choose_title, CampaignEngine.MAX_SQUAD_SIZE), 10f, Palette.MUTED, bold = true, letterSpacing = 0.09f).apply {
                setPadding(dp(2f), 0, 0, dp(4f))
            })

            val sorted = state.roster.sortedWith(compareByDescending<com.spacetactics.core.campaign.RosterUnit> { it.level }.thenByDescending { it.xp }.thenBy { it.id })
            for (pair in sorted.chunked(2)) {
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (index in pair.indices) {
                    val unit = pair[index]
                    row.addView(
                        buildRosterCard(engine, unit, state, unit.id in selectedIds, deployRank[unit.id]),
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                            if (index > 0) marginStart = dp(8f)
                        }
                    )
                }
                if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(8f) })
                content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) })
            }
            if (state.roster.isEmpty()) {
                content.addView(label(activity.getString(R.string.base_aucun_survivant_recrutez_de_nouveaux_operateurs_pour), 13f, Palette.RED, bold = true))
            }
            return scroll

        }
    }

    fun buildClassPreview(engine: CampaignEngine, cls: UnitClass): View {
        with(activity) {
            val unit = UnitCatalog.playerUnit(cls, 1, activity.getString(R.string.base_apercu), 1, engine.doctrine(), engine.equipmentTier())
            val accent = classAccent(cls)
            val card = panel(10f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
                setPadding(dp(11f), dp(7f), dp(11f), dp(7f))
            }
            val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            card.addView(titleRow)
            titleRow.addView(heading(cls.label.uppercase(), 14f, accent), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            titleRow.addView(label(activity.getString(R.string.base_niv_1), 9f, Palette.DIM, bold = true, mono = true))
            card.addView(label(
                activity.getString(R.string.base_squad_unit_stats, unit.maxHp, unit.armor, unit.aim, unit.mobility),
                9.5f, Palette.MUTED, bold = true, mono = true
            ))
            val weapon = unit.weapon
            card.addView(label(activity.getString(R.string.base_squad_weapon, weapon.name, weapon.minDamage, weapon.maxDamage, weapon.range), 10f, Palette.TEXT).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            unit.ability?.let { ability ->
                card.addView(label(activity.getString(R.string.base_squad_ability, ability.label, ability.hint), 10f, Palette.AMBER).apply {
                    maxLines = 2
                    setLineSpacing(dp(1f).toFloat(), 1.02f)
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
            }
            return card

        }
    }

    fun buildRosterCard(
        engine: CampaignEngine,
        unit: com.spacetactics.core.campaign.RosterUnit,
        state: CampaignState,
        isExplicitlySelected: Boolean,
        deploymentRank: Int?
    ): View {
        with(activity) {
            val isDeployed = deploymentRank != null
            val border = when {
                isExplicitlySelected -> Palette.CYAN
                isDeployed -> Palette.CYAN_DARK
                else -> Palette.BORDER
            }
            val card = panel(12f, Palette.PANEL, border).apply { setPadding(dp(13f), dp(9f), dp(13f), dp(9f)) }
            val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            card.addView(titleRow)
            titleRow.addView(heading(unit.name.uppercase(), 15f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val color = classAccent(unit.cls)
            if (isDeployed) {
                titleRow.addView(label(
                    if (isExplicitlySelected) activity.getString(R.string.base_deploye_deploymentrank, deploymentRank) else activity.getString(R.string.base_deploye_deploymentrank_auto, deploymentRank),
                    8.5f, Palette.CYAN, bold = true, letterSpacing = 0.03f
                ))
                titleRow.addView(hSpace(5))
            }
            titleRow.addView(label(activity.getString(R.string.base_squad_level, unit.level), 11f, color, bold = true, mono = true))
            card.addView(label(activity.getString(R.string.base_squad_kills, unit.cls.label, unit.kills), 11f, color, bold = true))
            val nextXp = UnitCatalog.xpForLevel(unit.level + 1)
            card.addView(vSpace(4))
            card.addView(label(activity.getString(R.string.base_squad_xp, unit.xp, nextXp, (unit.level - 1) * 2, (unit.level - 1) * 3), 10.5f, Palette.MUTED, mono = true))
            card.addView(vSpace(4))
            card.addView(label(activity.getString(R.string.base_squad_equipped, UnitCatalog.playerUnit(unit.cls, 1, unit.name, unit.level, engine.doctrine(), engine.equipmentTier()).weapon.name), 10f, Palette.DIM).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            card.addView(vSpace(6))
            val selectLabel = when {
                isExplicitlySelected -> activity.getString(R.string.base_selectionne_retirer)
                isDeployed -> activity.getString(R.string.base_deploye_auto_choisir_pour_la_mission)
                else -> activity.getString(R.string.base_selectionner_pour_la_mission)
            }
            val selectBtn = HudButton(
                this,
                selectLabel,
                if (isExplicitlySelected) HudButton.Kind.SELECTED else if (isDeployed) HudButton.Kind.SECONDARY else HudButton.Kind.GHOST
            ) {
                // Toute la règle (roster, plafond de 4, ordre) vit dans :core ; l'UI ne fait qu'afficher.
                val result = engine.toggleSquadSelection(unit.id)
                if (result.success) persistCampaign()
                toast(result.message)
                showBase(BaseTab.SQUAD)
            }.apply {
                tag = "btn_squad_select_${unit.id}"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                minimumHeight = dp(30f)
                setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
            }
            card.addView(selectBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            return card

        }
    }

}
