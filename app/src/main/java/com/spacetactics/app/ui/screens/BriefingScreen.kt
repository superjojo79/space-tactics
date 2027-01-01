package com.spacetactics.app.ui.screens

import com.spacetactics.app.R
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.spacetactics.app.MainActivity
import com.spacetactics.app.MainActivity.AppScreen
import com.spacetactics.app.MainActivity.BaseTab
import com.spacetactics.app.ui.*
import com.spacetactics.core.generation.MissionGenerator
import com.spacetactics.core.model.Faction
import com.spacetactics.core.model.ObjectiveType

internal class BriefingScreen(private val activity: MainActivity) {
    fun show() {
        with(activity) {
            val engine = campaign ?: run { showMainMenu(); return }
            val def = engine.currentMission() ?: run { showBase(BaseTab.OPERATIONS); return }
            val request = engine.missionRequest() ?: run { showBase(BaseTab.OPERATIONS); return }
            val reward = engine.missionRewardPreview()
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18f), dp(10f), dp(18f), dp(10f))
            }
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            root.addView(top)
            val back = HudButton(this, activity.getString(R.string.briefing_qg), HudButton.Kind.GHOST) { showBase(BaseTab.OPERATIONS) }.apply { tag = "btn_briefing_back" }
            top.addView(back)
            top.addView(hSpace(10))
            top.addView(label(def.chapterTitle.uppercase(), 10.5f, Palette.AMBER, bold = true, letterSpacing = 0.09f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(label(activity.getString(R.string.briefing_difficulty, engine.state.difficulty.label.uppercase()), 10.5f, Palette.MUTED, bold = true, letterSpacing = 0.06f))
            root.addView(vSpace(3))
            root.addView(heading(activity.getString(R.string.briefing_title, def.title.uppercase()), 25f))
            root.addView(vSpace(7))

            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            root.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            val left = panel(14f, Palette.PANEL, Palette.BORDER).apply {
                setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.45f)
            }
            row.addView(left)
            val leftScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
            left.addView(leftScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            val li = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            leftScroll.addView(li, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            li.addView(label(activity.getString(R.string.briefing_ordre_de_mission), 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.11f))
            li.addView(vSpace(4))
            li.addView(label(def.briefing, 13f, Palette.TEXT).apply { setLineSpacing(dp(2f).toFloat(), 1.1f) })
            li.addView(vSpace(9))
            li.addView(label(
                activity.getString(R.string.briefing_campaign_line, engine.state.faction.label) + "\n" +
                    activity.getString(R.string.briefing_objective_line, objectiveDescription(def.objective, MissionGenerator.surviveRoundsFor(request.objective, request.difficulty)).uppercase()) + "\n" +
                    activity.getString(R.string.briefing_theatre_line, def.biome.label) + "\n" +
                    activity.getString(R.string.briefing_enemy_line, def.faction.label, request.enemyCount) + "\n" +
                    activity.getString(R.string.briefing_threat_line, def.threatLabel),
                11f, Palette.MUTED, mono = true
            ).apply { setLineSpacing(dp(2f).toFloat(), 1.08f) })
            li.addView(vSpace(8))
            li.addView(label(tacticalTip(def.objective, engine.state.faction), 11.5f, Palette.AMBER).apply { setLineSpacing(dp(1f).toFloat(), 1.04f) })

            val right = panel(14f, Palette.PANEL_LIGHT, Palette.CYAN_DARK).apply {
                setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(10f) }
            }
            row.addView(right)
            right.addView(label(activity.getString(R.string.briefing_equipe_de_deploiement), 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.1f))
            right.addView(vSpace(4))
            val squad = engine.buildSquad()
            for (u in squad) {
                val line = activity.getString(R.string.briefing_squad_line, u.name, u.cls?.label ?: "", u.level, u.maxHp)
                right.addView(label(line, 11f, Palette.TEXT, mono = true).apply {
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(0, dp(1f), 0, dp(1f))
                })
            }
            if (squad.isEmpty()) right.addView(label(activity.getString(R.string.briefing_aucun_operateur_disponible_recrutez_avant_de_partir), 11f, Palette.RED, bold = true))
            right.addView(vSpace(7))
            right.addView(label(activity.getString(R.string.briefing_recompenses), 9.5f, Palette.DIM, bold = true, letterSpacing = 0.09f))
            right.addView(label(formatReward(reward), 12f, Palette.AMBER, bold = true, mono = true))
            if (engine.state.failedAttempts > 0) {
                right.addView(label(activity.getString(R.string.briefing_terrain_et_effectif_ennemis_ajustes_apres_votre), 10.5f, Palette.AMBER).apply {
                    setPadding(0, dp(3f), 0, 0)
                    maxLines = 2
                })
            }
            right.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
            val launch = HudButton(this, activity.getString(R.string.briefing_lancer_la_mission), HudButton.Kind.PRIMARY) { launchCampaignBattle() }.apply {
                tag = "btn_launch_mission"
                isEnabled = squad.isNotEmpty()
                minimumHeight = dp(46f)
            }
            right.addView(launch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            root.addView(vSpace(7))
            val footer = label(activity.getString(R.string.briefing_la_campagne_est_sauvegardee_automatiquement_apres_chaque), 10f, Palette.DIM).apply { gravity = Gravity.CENTER }
            root.addView(footer)
            setScreen(root, AppScreen.BRIEFING)

        }
    }

    fun tacticalTip(type: ObjectiveType, faction: Faction): String {
        with(activity) {
            val scout = when (faction) {
                Faction.HUMAN_ARCHIVE -> activity.getString(R.string.briefing_l_eclaireur)
                Faction.VOID_SWARM -> activity.getString(R.string.briefing_le_traqueur)
                Faction.CINDER_LEGION -> activity.getString(R.string.briefing_le_pillard)
            }
            val marksman = when (faction) {
                Faction.HUMAN_ARCHIVE -> activity.getString(R.string.briefing_le_tireur)
                Faction.VOID_SWARM -> activity.getString(R.string.briefing_le_cracheur)
                Faction.CINDER_LEGION -> activity.getString(R.string.briefing_la_longue_vue)
            }
            val technician = when (faction) {
                Faction.HUMAN_ARCHIVE -> activity.getString(R.string.briefing_le_technicien)
                Faction.VOID_SWARM -> activity.getString(R.string.briefing_le_tisseur)
                Faction.CINDER_LEGION -> activity.getString(R.string.briefing_le_sapeur)
            }
            return when (type) {
                ObjectiveType.ELIMINATE -> activity.getString(R.string.briefing_conseil_tactique_un_ennemi_sans_couvert_tombe, scout, marksman, technician)
                ObjectiveType.SABOTAGE -> activity.getString(R.string.briefing_conseil_tactique_les_relais_sont_destructibles_de)
                ObjectiveType.EXTRACTION -> activity.getString(R.string.briefing_conseil_tactique_piratez_le_terminal_en_vous)
                ObjectiveType.SURVIVE -> activity.getString(R.string.briefing_conseil_tactique_ne_cherchez_pas_l_annihilation)
            }

        }
    }

}
