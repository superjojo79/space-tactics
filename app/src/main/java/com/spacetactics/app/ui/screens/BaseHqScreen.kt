package com.spacetactics.app.ui.screens

import com.spacetactics.app.R
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.spacetactics.app.MainActivity
import com.spacetactics.app.MainActivity.AppScreen
import com.spacetactics.app.MainActivity.BaseTab
import com.spacetactics.app.ui.*
import com.spacetactics.core.campaign.CampaignContent
import com.spacetactics.core.campaign.CampaignEngine

internal class BaseHqScreen(private val activity: MainActivity) {
    fun show(tab: BaseTab) {
        with(activity) {
            val engine = campaign ?: run { showCampaignSetup(); return }
            currentBaseTab = tab
            val state = engine.state
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14f), dp(8f), dp(14f), dp(8f))
            }
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            root.addView(top)
            top.addView(heading(activity.getString(R.string.base_space_tactics_qg), 16f))
            top.addView(hSpace(10))
            val def = engine.currentMission()
            val loc = label(
                if (state.completed) activity.getString(R.string.base_header_completed, state.faction.label.uppercase()) else activity.getString(R.string.base_header_progress, state.faction.label.uppercase(), state.missionIndex + 1, CampaignContent.MISSION_COUNT, def?.title ?: ""),
                10.5f, Palette.MUTED, bold = true, letterSpacing = 0.04f
            ).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
            top.addView(loc, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addResourceChip(top, activity.getString(R.string.base_cr), state.resources.credits, Palette.CYAN)
            top.addView(hSpace(4))
            addResourceChip(top, activity.getString(R.string.base_al), state.resources.alloys, Palette.MUTED)
            top.addView(hSpace(4))
            addResourceChip(top, activity.getString(R.string.base_xe), state.resources.xenon, Palette.VIOLET)
            top.addView(hSpace(4))
            addResourceChip(top, activity.getString(R.string.base_sc), state.resources.science, Palette.AMBER)
            top.addView(hSpace(8))
            val menuBtn = HudButton(this, activity.getString(R.string.base_menu), HudButton.Kind.GHOST) { showMainMenu() }.apply {
                tag = "btn_base_menu"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                minimumHeight = dp(32f)
                setPadding(dp(10f), dp(5f), dp(10f), dp(5f))
            }
            top.addView(menuBtn)
            root.addView(vSpace(6))

            val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            root.addView(tabs)
            for (t in BaseTab.values()) {
                val tabButton = chip(activity.getString(t.labelRes), t == tab) { showBase(t) }
                tabButton.tag = t.tag
                tabButton.minimumHeight = dp(36f)
                tabs.addView(tabButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (t != BaseTab.OPERATIONS) marginStart = dp(5f)
                })
            }
            root.addView(vSpace(2))

            val content: View = when (tab) {
                BaseTab.OPERATIONS -> buildOperationsTab(engine)
                BaseTab.BASE -> buildBaseTab(engine)
                BaseTab.RESEARCH -> buildResearchTab(engine)
                BaseTab.SQUAD -> buildSquadTab(engine)
            }
            root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            setScreen(root, AppScreen.BASE)

        }
    }

    fun addResourceChip(parent: LinearLayout, code: String, value: Int, color: Int) {
        with(activity) {
            val chip = label(activity.getString(R.string.base_code_value, code, value), 11.5f, color, bold = true, mono = true).apply {
                background = roundedBg(Palette.PANEL, 7f, Palette.BORDER, 1f)
                setPadding(dp(7f), dp(4f), dp(7f), dp(4f))
                gravity = Gravity.CENTER
            }
            parent.addView(chip)

        }
    }

    private fun buildOperationsTab(engine: CampaignEngine): View =
        OperationsTabScreen(activity).build(engine)

    private fun buildBaseTab(engine: CampaignEngine): View =
        BaseModulesTabScreen(activity).build(engine)

    private fun buildResearchTab(engine: CampaignEngine): View =
        ResearchTabScreen(activity).build(engine)

    private fun buildSquadTab(engine: CampaignEngine): View =
        SquadTabScreen(activity).build(engine)
}
