package com.spacetactics.app.ui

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

        root.addSection(context, "Objectif et déroulement", Palette.CYAN) {
            addView(bullet(context, "But", "Remplissez l'objectif de la mission avant d'être éliminé : éliminer les hostiles, détruire les relais, pirater puis extraire l'escouade, ou tenir jusqu'au tour indiqué.", Palette.CYAN))
            addView(bullet(context, "Tour", "Chaque opérateur dispose de 2 PA par tour. Déplacement : 1 PA par case. Tirer, utiliser une capacité, se mettre à couvert, se camoufler ou passer terminent l'action de l'unité.", Palette.CYAN))
            addView(bullet(context, "Adversaire", "L'IA ennemie utilise exactement les mêmes règles de portée, de couvert et de ligne de vue que vous.", Palette.CYAN))
        }

        root.addSection(context, "Légende du plateau", Palette.AMBER) {
            addView(legendRow(context, "Déplacement", "Cases cyan : destinations accessibles pour 1 PA par case. Le déplacement peut être scindé autour d'une action.", Palette.CYAN))
            addView(legendRow(context, "Ciblage", "Cercle et pourcentage : cible valide et chance de toucher, couvert, distance et bonus compris.", Palette.RED))
            addView(legendRow(context, "Grenade", "Zone ambre : premier appui pour viser, second pour confirmer. Toutes les unités vivantes dans la zone sont touchées, alliés compris, sauf le lanceur ; le décor est détruit.", Palette.AMBER))
            addView(legendRow(context, "Soin", "Allié blessé surligné en vert : cible de la nano-réparation. Un allié au maximum de ses PV est refusé.", Palette.GREEN))
            addView(legendRow(context, "Marquage", "Hostile surligné en violet : cible du marquage, qui donne +20 visée pendant 2 tours.", Palette.VIOLET))
            addView(legendRow(context, "Couvert", "◆ demi-couvert +20 défense · ⬟ couvert lourd +35 · accroupi +20. Un tir raté peut user le couvert voisin.", Palette.CYAN, swatch = true))
            addView(legendRow(context, "Explosifs", "● baril rouge : explosion en chaîne de rayon 2. Murs et caisses destructibles peuvent s'effondrer.", Color.rgb(255, 140, 70), swatch = true))
            addView(legendRow(context, "Objectifs", "Relais : à détruire. Terminal : à pirater en étant adjacent. Zone d'évacuation : y conduire tous les survivants.", Palette.GREEN, swatch = true))
            addView(legendRow(context, "Camouflage", "Unité cachée : non ciblable au-delà de 2 cases. Un tir, une capacité ou un ennemi proche la révèle.", Palette.VIOLET, swatch = true))
            addView(legendRow(context, "Unités", "Cercles : opérateurs · hexagones : hostiles. Les badges indiquent couvert, alerte, camouflage, visée stable ou marquage.", Palette.TEXT, swatch = false))
        }

        root.addSection(context, "Actions de combat", Palette.CYAN) {
            addView(bullet(context, "Tirer", "Un seul tir par tour ; il consomme toute l'action. La chance de toucher est affichée avant de tirer. Un tir raté peut endommager le couvert destructible de la cible.", Palette.CYAN))
            addView(bullet(context, "Capacité", "Une charge au départ (deux au niveau 4 pour certaines classes). Grenade : 4 DGT de base dans une zone d'une case (3×3), toutes unités sauf le lanceur, alliés compris, et destruction du décor ; rayon 2 (5×5) après recherche. Tir calibré : +25 visée au prochain tir, y compris sur un relais. Nano-réparation : soigne un allié blessé à 6 cases, refus à PV max. Marquage : +20 visée contre la cible pendant 2 tours.", Palette.AMBER))
            addView(bullet(context, "Alerte", "Termine l'unité. Tire automatiquement sur le premier hostile qui se déplace à vue, avec −10 au tir. Exige de ne pas avoir déjà tiré.", Palette.CYAN))
            addView(bullet(context, "À couvert", "Termine l'unité. Accroupi jusqu'au prochain tour : +20 défense.", Palette.AMBER))
            addView(bullet(context, "Camouflage", "Termine l'unité. Impossible si un ennemi vous voit. Hors de vue, vous n'êtes plus ciblable au-delà de 2 cases.", Palette.VIOLET))
            addView(bullet(context, "Passer / Fin de tour", "Passer termine l'unité courante. Fin de tour cède la main à l'ennemi pour toutes les unités.", Palette.MUTED))
            addView(context.label("Chaque grand bouton sous la carte affiche son effet et, lorsqu'il est grisé, la raison exacte de son indisponibilité.", 10f, Palette.DIM).apply {
                setPadding(0, context.dp(3f), 0, 0)
            })
        }

        root.addSection(context, "Base, ressources et achats", Palette.AMBER) {
            addView(bullet(context, "CR", "Crédits : amélioration des modules et recrutement.", Palette.CYAN))
            addView(bullet(context, "AL", "Alliages : modules, recherches et recrutement.", Palette.TEXT))
            addView(bullet(context, "XE", "Xénon : modules avancés et recherches.", Palette.VIOLET))
            addView(bullet(context, "SC", "Science : uniquement les recherches. Gagnée en missions et augmentée par le Laboratoire.", Palette.AMBER))
            addView(bullet(context, "Modules", "Quatre modules, trois niveaux chacun. Chaque niveau au-delà du premier exige le QG au même niveau. QG : +10 % récompenses par niveau. Caserne : effectif maximal 4 → 6 → 8. Atelier : +1 dégâts à distance et +1 armure par niveau. Laboratoire : +25 % science par niveau.", Palette.AMBER))
            addView(bullet(context, "Recherche", "Une recherche est immédiate et définitive : son effet s'applique aussitôt à toute l'escouade. Chaque faction possède son propre arbre de 10 technologies, avec des prérequis à respecter.", Palette.CYAN))
            addView(bullet(context, "Recrutement", "Coût : 110 CR + 15 AL. La recrue rejoint l'escouade au niveau 1 ; seuls les 4 meilleurs éléments (niveau puis XP) sont déployés. Une recrue ou une amélioration bloquée indique la ressource manquante ou l'installation à améliorer.", Palette.CYAN))
        }

        root.addSection(context, "Campagne et escarmouche", Palette.GREEN) {
            addView(bullet(context, "Campagne", "Trois factions jouables, huit missions scénarisées et dix technologies par faction. La campagne est sauvegardée automatiquement après chaque bataille et chaque achat.", Palette.GREEN))
            addView(bullet(context, "Défaite", "En cas de défaite, l'escouade est conservée et l'assaut suivant bénéficie d'un renseignement affiné : un hostile en moins et un nouveau terrain.", Palette.GREEN))
            addView(bullet(context, "Escarmouche", "Bataille libre entièrement paramétrable : objectif, biome, faction adverse, difficulté, taille de carte, densité ennemie et graine. Terrain, hostiles et butin de départ varient d'une partie à l'autre.", Palette.GREEN))
        }

        root.addSection(context, "Conseils tactiques", Palette.VIOLET) {
            addView(bullet(context, "Flanquer", "Un ennemi sans couvert tombe vite : déplacez un opérateur sur son flanc avant d'ouvrir le feu.", Palette.VIOLET))
            addView(bullet(context, "Terrain", "Les barils explosifs blessent les deux camps et enchaînent les explosions : visez-les quand plusieurs hostiles sont proches.", Palette.VIOLET))
            addView(bullet(context, "Discipline", "L'alerte est précieuse pour fermer un couloir, mais elle se consume au premier hostile qui bouge à vue.", Palette.VIOLET))
            addView(bullet(context, "Survie", "Le camouflage ne protège ni d'une grenade ni d'une explosion. Changez de position après avoir tiré.", Palette.VIOLET))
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
