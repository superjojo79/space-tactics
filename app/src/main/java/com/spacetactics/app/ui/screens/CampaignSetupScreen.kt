package com.spacetactics.app.ui.screens

import com.spacetactics.app.R
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import com.spacetactics.app.MainActivity
import com.spacetactics.app.MainActivity.AppScreen
import com.spacetactics.app.MainActivity.BaseTab
import com.spacetactics.app.ui.*
import com.spacetactics.core.campaign.CampaignEngine
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.Faction

internal class CampaignSetupScreen(private val activity: MainActivity) {
    fun show() {
        with(activity) {
            fun render() {
                val root = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14f), dp(10f), dp(14f), dp(8f))
                }
                val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                root.addView(top)
                val back = HudButton(this, activity.getString(R.string.setup_menu), HudButton.Kind.GHOST) { showMainMenu() }.apply {
                    tag = "btn_campaign_back"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    minimumHeight = dp(30f)
                    setPadding(dp(9f), dp(4f), dp(9f), dp(4f))
                }
                top.addView(back)
                top.addView(hSpace(10))
                top.addView(heading(activity.getString(R.string.setup_nouvelle_campagne), 22f))
                top.addView(hSpace(10))
                top.addView(label(activity.getString(R.string.setup_campagne_par_faction_3_chemins_d_evolution), 9.5f, Palette.MUTED, bold = true, letterSpacing = 0.08f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { gravity = Gravity.END })
                root.addView(vSpace(3))
                root.addView(label(activity.getString(R.string.setup_choisissez_votre_faction_et_la_pression_chaque), 11f, Palette.MUTED).apply {
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
                root.addView(vSpace(5))

                val factionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                root.addView(factionRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                for (faction in Faction.values()) {
                    val isSelected = faction == campaignSetupFaction
                    val accent = factionAccent(faction)
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        background = roundedBg(
                            if (isSelected) Color.rgb(15, 40, 50) else Palette.PANEL,
                            12f,
                            if (isSelected) accent else Palette.BORDER,
                            if (isSelected) 1.8f else 1f
                        )
                        setPadding(dp(11f), dp(7f), dp(11f), dp(7f))
                        isClickable = true
                        isFocusable = true
                        tag = "faction_${faction.name}"
                        setOnClickListener {
                            campaignSetupFaction = faction
                            render()
                        }
                    }
                    val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                    titleRow.addView(heading(faction.label.uppercase(), 15.5f, if (isSelected) accent else Palette.TEXT), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    if (isSelected) titleRow.addView(label(activity.getString(R.string.setup_choisie), 8.5f, accent, bold = true, letterSpacing = 0.04f))
                    card.addView(titleRow)
                    card.addView(label(faction.doctrineLabel.uppercase(), 9f, Palette.AMBER, bold = true, letterSpacing = 0.06f))
                    card.addView(vSpace(2))
                    card.addView(label(faction.summary, 10f, Palette.TEXT).apply {
                        maxLines = 2
                        setLineSpacing(dp(1f).toFloat(), 1.02f)
                    })
                    card.addView(vSpace(2))
                    card.addView(label(activity.getString(R.string.setup_base_line, faction.baseLabel, faction.researchLabel), 9f, Palette.CYAN, bold = true, mono = false).apply {
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    })
                    factionRow.addView(card, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (faction != Faction.HUMAN_ARCHIVE) marginStart = dp(7f)
                    })
                }
                root.addView(vSpace(5))

                val diffRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                root.addView(diffRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
                for (difficulty in Difficulty.values()) {
                    val isSelected = difficulty == campaignSetupDifficulty
                    val accent = factionAccent(campaignSetupFaction)
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        background = roundedBg(if (isSelected) Color.rgb(15, 40, 50) else Palette.PANEL, 12f, if (isSelected) accent else Palette.BORDER, if (isSelected) 1.8f else 1f)
                        setPadding(dp(11f), dp(7f), dp(11f), dp(7f))
                        isClickable = true
                        isFocusable = true
                        tag = "difficulty_${difficulty.name}"
                        setOnClickListener {
                            campaignSetupDifficulty = difficulty
                            render()
                        }
                    }
                    val desc = when (difficulty) {
                        Difficulty.RECRUIT -> activity.getString(R.string.setup_premiere_expedition_ennemis_moins_nombreux_et_moins)
                        Difficulty.VETERAN -> activity.getString(R.string.setup_l_experience_de_reference_chaque_couvert_compte)
                        Difficulty.NIGHTMARE -> activity.getString(R.string.setup_ennemis_renforces_et_plus_nombreux_la_science)
                    }
                    val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                    titleRow.addView(heading(difficulty.label.uppercase(), 16f, if (isSelected) accent else Palette.TEXT), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    if (isSelected) titleRow.addView(label("◆", 10f, accent, bold = true))
                    card.addView(titleRow)
                    card.addView(vSpace(2))
                    card.addView(label(desc, 10f, Palette.TEXT).apply { maxLines = 2; setLineSpacing(dp(1f).toFloat(), 1.02f) })
                    card.addView(vSpace(2))
                    val startRes = CampaignEngine.startingResources(campaignSetupFaction, difficulty)
                    card.addView(label(activity.getString(R.string.setup_start_resources, startRes.credits, startRes.alloys, startRes.xenon, startRes.science), 9.2f, Palette.AMBER, bold = true, mono = true).apply {
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    })
                    diffRow.addView(card, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (difficulty != Difficulty.RECRUIT) marginStart = dp(7f)
                    })
                }
                root.addView(vSpace(5))

                val seedRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                root.addView(seedRow)
                seedRow.addView(label(activity.getString(R.string.setup_graine_de_campagne), 10f, Palette.MUTED, bold = true, letterSpacing = 0.07f))
                seedRow.addView(hSpace(8))
                val edit = seedEditText(campaignSetupSeed, { campaignSetupSeed = it.filter { ch -> ch.isDigit() } }, "campaign_seed")
                seedRow.addView(edit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                seedRow.addView(hSpace(8))
                seedRow.addView(label(activity.getString(R.string.setup_vide_aleatoire_une_graine_fixe_rejoue_la), 9.5f, Palette.DIM))
                root.addView(vSpace(5))

                val launchLabel = when (campaignSetupFaction) {
                    Faction.HUMAN_ARCHIVE -> activity.getString(R.string.setup_fonder_l_arche_et_lancer_la_campagne)
                    Faction.VOID_SWARM -> activity.getString(R.string.setup_eveiller_la_ruche_et_lancer_la_campagne)
                    Faction.CINDER_LEGION -> activity.getString(R.string.setup_signer_le_contrat_et_lancer_la_campagne)
                }
                val launch = HudButton(this, launchLabel, HudButton.Kind.PRIMARY) {
                    val seed = campaignSetupSeed.toLongOrNull() ?: ((System.nanoTime() and 0x7FFFFFFFL) xor (System.currentTimeMillis() shl 7))
                    val start = { createNewCampaign(seed, campaignSetupDifficulty, campaignSetupFaction) }
                    if (store.load() != null) {
                        confirmDialog(activity.getString(R.string.setup_ecraser_la_campagne_actuelle), activity.getString(R.string.setup_la_sauvegarde_existante_sera_remplacee_par_cette), activity.getString(R.string.setup_ecraser_et_lancer)) { start() }
                    } else start()
                }.apply {
                    tag = "btn_start_campaign"
                    minimumHeight = dp(40f)
                }
                root.addView(launch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                setScreen(root, AppScreen.CAMPAIGN_SETUP)
            }
            render()

        }
    }

    fun createNewCampaign(seed: Long, difficulty: Difficulty, faction: Faction) {
        with(activity) {
            val engine = CampaignEngine()
            engine.newCampaign(seed, difficulty, faction)
            campaign = engine
            // Une nouvelle campagne ne doit jamais reprendre une bataille de l'ancienne.
            battleStore.clear()
            activeBattleContext = null
            persistCampaign()
            currentBaseTab = BaseTab.OPERATIONS
            showBase(BaseTab.OPERATIONS)

        }
    }

}
