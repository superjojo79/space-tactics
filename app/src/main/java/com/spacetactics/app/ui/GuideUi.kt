package com.spacetactics.app.ui

import com.spacetactics.app.R
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Contenu partagé du tutoriel et de la légende. Affiché en plein écran depuis le
 * menu principal ou en surimpression depuis une bataille, sans dupliquer le texte.
 */
object GuideContent {

    fun build(context: Context): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(1f), 0, context.dp(1f), context.dp(10f))
        }

        root.addSection(context, context.getString(R.string.guide_objectif_et_deroulement), Palette.CYAN) {
            addView(bullet(context, context.getString(R.string.guide_but), context.getString(R.string.guide_remplissez_l_objectif_de_la_mission_avant), Palette.CYAN))
            addView(bullet(context, context.getString(R.string.guide_tour), context.getString(R.string.guide_chaque_operateur_dispose_de_2_pa_par), Palette.CYAN))
            addView(bullet(context, context.getString(R.string.guide_adversaire), context.getString(R.string.guide_l_ia_ennemie_utilise_exactement_les_memes), Palette.CYAN))
        }

        root.addSection(context, context.getString(R.string.guide_legende_du_plateau), Palette.AMBER) {
            addView(legendRow(context, context.getString(R.string.guide_deplacement), context.getString(R.string.guide_cases_cyan_destinations_accessibles_pour_1_pa), Palette.CYAN))
            addView(legendRow(context, context.getString(R.string.guide_ciblage), context.getString(R.string.guide_cercle_et_pourcentage_cible_valide_et_chance), Palette.RED))
            addView(legendRow(context, context.getString(R.string.guide_grenade), context.getString(R.string.guide_zone_ambre_premier_appui_pour_viser_second), Palette.AMBER))
            addView(legendRow(context, context.getString(R.string.guide_soin), context.getString(R.string.guide_allie_blesse_surligne_en_vert_cible_de), Palette.GREEN))
            addView(legendRow(context, context.getString(R.string.guide_marquage), context.getString(R.string.guide_hostile_surligne_en_violet_cible_du_marquage), Palette.VIOLET))
            addView(legendRow(context, context.getString(R.string.guide_couvert), context.getString(R.string.guide_demi_couvert_20_defense_couvert_lourd_35), Palette.CYAN, swatch = true))
            addView(legendRow(context, context.getString(R.string.guide_explosifs), context.getString(R.string.guide_baril_rouge_explosion_en_chaine_de_rayon), Color.rgb(255, 140, 70), swatch = true))
            addView(legendRow(context, context.getString(R.string.guide_objectifs), context.getString(R.string.guide_relais_a_detruire_terminal_a_pirater_en), Palette.GREEN, swatch = true))
            addView(legendRow(context, context.getString(R.string.guide_camouflage), context.getString(R.string.guide_unite_cachee_non_ciblable_au_dela_de), Palette.VIOLET, swatch = true))
            addView(legendRow(context, context.getString(R.string.guide_unites), context.getString(R.string.guide_cercles_operateurs_hexagones_hostiles_les_badges_indiquent), Palette.TEXT, swatch = false))
        }

        root.addSection(context, context.getString(R.string.guide_actions_de_combat), Palette.CYAN) {
            addView(bullet(context, context.getString(R.string.guide_tirer), context.getString(R.string.guide_un_seul_tir_par_tour_il_consomme), Palette.CYAN))
            addView(bullet(context, context.getString(R.string.guide_capacite), context.getString(R.string.guide_une_charge_au_depart_deux_au_niveau), Palette.AMBER))
            addView(bullet(context, context.getString(R.string.guide_alerte), context.getString(R.string.guide_termine_l_unite_tire_automatiquement_sur_le), Palette.CYAN))
            addView(bullet(context, context.getString(R.string.guide_a_couvert), context.getString(R.string.guide_termine_l_unite_accroupi_jusqu_au_prochain), Palette.AMBER))
            addView(bullet(context, context.getString(R.string.guide_camouflage), context.getString(R.string.guide_termine_l_unite_impossible_si_un_ennemi), Palette.VIOLET))
            addView(bullet(context, context.getString(R.string.guide_passer_fin_de_tour), context.getString(R.string.guide_passer_termine_l_unite_courante_fin_de), Palette.MUTED))
            addView(context.label(context.getString(R.string.guide_chaque_grand_bouton_sous_la_carte_affiche), 10f, Palette.DIM).apply {
                setPadding(0, context.dp(3f), 0, 0)
            })
        }

        root.addSection(context, context.getString(R.string.guide_base_ressources_et_achats), Palette.AMBER) {
            addView(bullet(context, context.getString(R.string.guide_cr), context.getString(R.string.guide_credits_amelioration_des_modules_et_recrutement), Palette.CYAN))
            addView(bullet(context, context.getString(R.string.guide_al), context.getString(R.string.guide_alliages_modules_recherches_et_recrutement), Palette.TEXT))
            addView(bullet(context, context.getString(R.string.guide_xe), context.getString(R.string.guide_xenon_modules_avances_et_recherches), Palette.VIOLET))
            addView(bullet(context, context.getString(R.string.guide_sc), context.getString(R.string.guide_science_uniquement_les_recherches_gagnee_en_missions), Palette.AMBER))
            addView(bullet(context, context.getString(R.string.guide_modules), context.getString(R.string.guide_quatre_modules_trois_niveaux_chacun_chaque_niveau), Palette.AMBER))
            addView(bullet(context, context.getString(R.string.guide_recherche), context.getString(R.string.guide_une_recherche_est_immediate_et_definitive_son), Palette.CYAN))
            addView(bullet(context, context.getString(R.string.guide_recrutement), context.getString(R.string.guide_cout_110_cr_15_al_la_recrue), Palette.CYAN))
        }

        root.addSection(context, context.getString(R.string.guide_campagne_et_escarmouche), Palette.GREEN) {
            addView(bullet(context, context.getString(R.string.guide_campagne), context.getString(R.string.guide_trois_factions_jouables_huit_missions_scenarisees_et), Palette.GREEN))
            addView(bullet(context, context.getString(R.string.guide_defaite), context.getString(R.string.guide_en_cas_de_defaite_l_escouade_est), Palette.GREEN))
            addView(bullet(context, context.getString(R.string.guide_escarmouche), context.getString(R.string.guide_bataille_libre_entierement_parametrable_objectif_biome_faction), Palette.GREEN))
        }

        root.addSection(context, context.getString(R.string.guide_conseils_tactiques), Palette.VIOLET) {
            addView(bullet(context, context.getString(R.string.guide_flanquer), context.getString(R.string.guide_un_ennemi_sans_couvert_tombe_vite_deplacez), Palette.VIOLET))
            addView(bullet(context, context.getString(R.string.guide_terrain), context.getString(R.string.guide_les_barils_explosifs_blessent_les_deux_camps), Palette.VIOLET))
            addView(bullet(context, context.getString(R.string.guide_discipline), context.getString(R.string.guide_l_alerte_est_precieuse_pour_fermer_un), Palette.VIOLET))
            addView(bullet(context, context.getString(R.string.guide_survie), context.getString(R.string.guide_le_camouflage_ne_protege_ni_d_une), Palette.VIOLET))
        }
        return root
    }

    private fun LinearLayout.addSection(
        context: Context,
        title: String,
        accent: Int,
        block: LinearLayout.() -> Unit
    ) {
        val card = context.panel(12f, Palette.PANEL, Palette.BORDER).apply {
            setPadding(context.dp(14f), context.dp(10f), context.dp(14f), context.dp(9f))
        }
        card.addView(context.label(title.uppercase(), 10f, accent, bold = true, letterSpacing = 0.1f))
        card.addView(context.vSpace(4))
        card.block()
        addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = context.dp(8f)
        })
    }

    private fun bullet(context: Context, title: String, text: String, accent: Int): TextView {
        val sb = SpannableStringBuilder()
        sb.append("• ")
        val titleStart = sb.length
        sb.append(title.uppercase())
        sb.setSpan(StyleSpan(Typeface.BOLD), titleStart, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(ForegroundColorSpan(accent), titleStart, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(" — ")
        sb.append(text)
        return context.label("", 10.5f, Palette.TEXT).apply {
            this.text = sb
            setLineSpacing(context.dp(1.5f).toFloat(), 1.05f)
            setPadding(0, context.dp(2f), 0, context.dp(2f))
        }
    }

    private fun legendRow(
        context: Context,
        title: String,
        text: String,
        accent: Int,
        swatch: Boolean = true
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            setPadding(0, context.dp(3f), 0, context.dp(3f))
        }
        if (swatch) {
            val marker = View(context).apply {
                background = context.roundedBg(withAlpha(accent, 72), 3f, accent, 1.2f)
                layoutParams = LinearLayout.LayoutParams(context.dp(12f), context.dp(12f)).apply {
                    topMargin = context.dp(2f)
                    marginEnd = context.dp(8f)
                }
            }
            row.addView(marker)
        }
        row.addView(
            context.label(title.uppercase(), 9.2f, accent, bold = true, letterSpacing = 0.03f).apply {
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            },
            LinearLayout.LayoutParams(context.dp(96f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (!swatch) marginStart = context.dp(20f)
                marginEnd = context.dp(6f)
            }
        )
        row.addView(
            context.label(text, 10.2f, Palette.TEXT).apply {
                setLineSpacing(context.dp(1f).toFloat(), 1.04f)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        return row
    }
}
