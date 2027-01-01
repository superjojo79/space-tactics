package com.spacetactics.app.ui.screens

import com.spacetactics.app.R
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import com.spacetactics.app.BuildConfig
import com.spacetactics.app.MainActivity
import com.spacetactics.app.MainActivity.AppScreen
import com.spacetactics.app.MainActivity.BaseTab
import com.spacetactics.app.ui.*
import com.spacetactics.core.campaign.CampaignContent

internal class MainMenuScreen(private val activity: MainActivity) {
    fun show() {
        with(activity) {
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(26f), dp(26f), dp(26f), dp(26f))
                gravity = Gravity.CENTER_VERTICAL
                tag = "main_menu"
            }
            val hero = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
            }
            root.addView(hero, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            hero.addView(label(activity.getString(R.string.menu_trois_campagnes_de_faction_tactique_au_tour), 10.5f, Palette.CYAN, bold = true, letterSpacing = 0.14f))
            hero.addView(vSpace(4))
            hero.addView(heading(activity.getString(R.string.menu_space_tactics), 45f, Palette.TEXT).apply {
                setLineSpacing(dp(1f).toFloat(), 0.9f)
            })
            hero.addView(vSpace(2))
            hero.addView(label(activity.getString(R.string.menu_les_cendres_du_voile), 16f, Palette.AMBER, bold = true, condensed = true, letterSpacing = 0.2f))
            hero.addView(vSpace(8))
            hero.addView(label(
                activity.getString(R.string.menu_l_humanite_a_bati_des_colonies_au) +
                    activity.getString(R.string.menu_choisissez_votre_camp_arche_humaine_essaim_du),
                11.5f, Palette.MUTED
            ).apply { maxLines = 5; setLineSpacing(dp(2f).toFloat(), 1.06f) })
            hero.addView(vSpace(10))
            hero.addView(label(activity.getString(R.string.menu_3_campagnes_de_faction_24_operations_base), 9.2f, Palette.DIM, bold = true, letterSpacing = 0.04f))

            val menu = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBg(Color.argb(190, 10, 18, 28), 18f, Palette.BORDER, 1f)
                setPadding(dp(16f), dp(16f), dp(16f), dp(14f))
            }
            root.addView(menu, LinearLayout.LayoutParams(dp(318f), ViewGroup.LayoutParams.WRAP_CONTENT))

            val saved = campaign?.state
            menu.addView(label(activity.getString(R.string.menu_terminal_de_commandement), 10f, Palette.MUTED, bold = true, letterSpacing = 0.12f))
            menu.addView(vSpace(7))
            if (saved != null) {
                val def = CampaignContent.missionsFor(saved.faction).getOrNull(saved.missionIndex)
                val stateLabel = if (saved.completed) activity.getString(R.string.menu_saved_completed, saved.faction.label) else activity.getString(R.string.menu_saved_progress, saved.faction.label, saved.missionIndex + 1, CampaignContent.MISSION_COUNT, def?.title ?: "")
                val cont = button(activity.getString(R.string.menu_continuer_la_campagne), HudButton.Kind.PRIMARY, 1f) { campaign?.let { showBase(BaseTab.OPERATIONS) } ?: showCampaignSetup() }
                cont.tag = "btn_continue"
                cont.minimumHeight = dp(46f)
                menu.addView(cont, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                menu.addView(label(activity.getString(R.string.menu_saved_line, stateLabel, saved.difficulty.label), 10.5f, Palette.MUTED).apply {
                    setPadding(dp(3f), dp(4f), dp(3f), dp(6f))
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
                val newBtn = button(activity.getString(R.string.menu_nouvelle_campagne), HudButton.Kind.SECONDARY, 1f) { showCampaignSetup() }
                newBtn.tag = "btn_new_campaign"
                menu.addView(newBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                menu.addView(vSpace(6))
            } else {
                val newBtn = button(activity.getString(R.string.menu_nouvelle_campagne), HudButton.Kind.PRIMARY, 1f) { showCampaignSetup() }
                newBtn.tag = "btn_new_campaign"
                newBtn.minimumHeight = dp(46f)
                menu.addView(newBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                menu.addView(label(activity.getString(R.string.menu_3_factions_jouables_8_missions_et_10), 10.5f, Palette.MUTED).apply {
                    setPadding(dp(3f), dp(4f), dp(3f), dp(6f))
                })
            }
            val skirmishBtn = button(activity.getString(R.string.menu_escarmouche), HudButton.Kind.SECONDARY, 1f) { showSkirmishSetup() }
            skirmishBtn.tag = "btn_skirmish"
            skirmishBtn.minimumHeight = dp(44f)
            menu.addView(skirmishBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            menu.addView(label(activity.getString(R.string.menu_bataille_libre_objectif_biome_faction_difficulte_carte), 10.5f, Palette.MUTED).apply {
                setPadding(dp(3f), dp(4f), dp(3f), dp(6f))
            })
            val guideBtn = button(activity.getString(R.string.menu_tutoriel_legende), HudButton.Kind.GHOST, 1f) { showGuide() }
            guideBtn.tag = "btn_guide"
            guideBtn.minimumHeight = dp(32f)
            menu.addView(guideBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            menu.addView(vSpace(4))
            if (saved != null) {
                val wipe = button(activity.getString(R.string.menu_effacer_la_sauvegarde), HudButton.Kind.GHOST, 1f) {
                    confirmDialog(
                        activity.getString(R.string.menu_effacer_la_campagne), activity.getString(R.string.menu_toute_la_progression_l_escouade_et_les),
                        activity.getString(R.string.menu_effacer)
                    ) {
                        store.clear()
                        battleStore.clear()
                        activeBattleContext = null
                        campaign = null
                        showMainMenu()
                    }
                }
                wipe.tag = "btn_wipe_save"
                wipe.minimumHeight = dp(34f)
                menu.addView(wipe, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            menu.addView(vSpace(5))
            menu.addView(label(activity.getString(R.string.menu_version, BuildConfig.VERSION_NAME), 9f, Palette.DIM).apply { gravity = Gravity.CENTER })

            setScreen(root, AppScreen.MENU)

        }
    }

}
