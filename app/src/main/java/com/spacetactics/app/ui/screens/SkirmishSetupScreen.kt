package com.spacetactics.app.ui.screens

import com.spacetactics.app.R
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.spacetactics.app.MainActivity
import com.spacetactics.app.MainActivity.AppScreen
import com.spacetactics.app.ui.*
import com.spacetactics.core.generation.MissionGenerator
import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.EnemyDensity
import com.spacetactics.core.model.Faction
import com.spacetactics.core.model.MapSize
import com.spacetactics.core.model.MissionRequest
import com.spacetactics.core.model.ObjectiveType

internal class SkirmishSetupScreen(private val activity: MainActivity) {
    fun show() {
        with(activity) {
            val cfg = skirmishConfig
            var refreshSummary: () -> Unit = {}
            fun requestFor(seed: Long): MissionRequest =
                MissionRequest(seed, cfg.biome, cfg.objective, cfg.difficulty, cfg.mapSize, cfg.squadSize, null, cfg.density, cfg.faction)
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18f), dp(10f), dp(18f), dp(10f))
            }
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            root.addView(top)
            val back = HudButton(this, activity.getString(R.string.skirmish_menu), HudButton.Kind.GHOST) { showMainMenu() }.apply { tag = "btn_skirmish_back" }
            top.addView(back)
            top.addView(hSpace(10))
            top.addView(heading(activity.getString(R.string.skirmish_escarmouche), 25f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(label(activity.getString(R.string.skirmish_generateur_procedural_parametrable), 10f, Palette.MUTED, bold = true, letterSpacing = 0.08f))
            root.addView(vSpace(3))
            root.addView(label(activity.getString(R.string.skirmish_chaque_partie_genere_une_nouvelle_carte_saisissez), 11.5f, Palette.MUTED))
            root.addView(vSpace(7))

            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            root.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

            val options = panel(14f, Palette.PANEL, Palette.BORDER).apply {
                setPadding(dp(12f), dp(9f), dp(12f), dp(9f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.5f)
            }
            row.addView(options)
            val optionsScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
            options.addView(optionsScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            optionsScroll.addView(grid, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

            val columns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            grid.addView(columns, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val colA = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val colB = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            columns.addView(colA, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
            columns.addView(colB, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            // Chaque option met à jour sa rangée de chips et le panneau résumé en place : la vue
            // (ScrollView, focus, clavier) n'est jamais reconstruite au clic.
            fun group(parent: LinearLayout, title: String, values: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
                parent.addView(label(title, 9.5f, Palette.DIM, bold = true, letterSpacing = 0.09f).apply { setPadding(0, dp(3f), 0, dp(2f)) })
                val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val buttons = arrayOfNulls<HudButton>(values.size)
                fun applySelection(selected: Int) {
                    for (idx in buttons.indices) {
                        buttons[idx]?.setKind(if (idx == selected) HudButton.Kind.SELECTED else HudButton.Kind.SECONDARY)
                    }
                }
                for (i in values.indices) {
                    val c = chip(values[i], i == selectedIndex) {
                        applySelection(i)
                        onSelect(i)
                    }.apply {
                        // 9.5 sp + marges réduites : « Élimination » tient sur une ligne dans une colonne de 4 chips.
                        textSize = 9.5f
                        minimumHeight = dp(30f)
                        setPadding(dp(3f), dp(4f), dp(3f), dp(4f))
                        breakStrategy = android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED
                    }
                    buttons[i] = c
                    r.addView(c, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (i > 0) marginStart = dp(3f) })
                }
                parent.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }

            group(colA, activity.getString(R.string.skirmish_objectif), ObjectiveType.values().map { it.label }, cfg.objective.ordinal) {
                cfg.objective = ObjectiveType.values()[it]; refreshSummary()
            }
            group(colA, activity.getString(R.string.skirmish_biome), Biome.values().map { it.label }, cfg.biome.ordinal) {
                cfg.biome = Biome.values()[it]; refreshSummary()
            }
            group(colA, activity.getString(R.string.skirmish_faction_ennemie), Faction.values().map { it.shortLabel }, cfg.faction.ordinal) {
                cfg.faction = Faction.values()[it]; refreshSummary()
            }
            group(colA, activity.getString(R.string.skirmish_densite_ennemie), EnemyDensity.values().map { it.label }, cfg.density.ordinal) {
                cfg.density = EnemyDensity.values()[it]; refreshSummary()
            }

            group(colB, activity.getString(R.string.skirmish_difficulte), Difficulty.values().map { it.label }, cfg.difficulty.ordinal) {
                cfg.difficulty = Difficulty.values()[it]; refreshSummary()
            }
            val squadOptions = listOf(2, 3, 4)
            group(colB, activity.getString(R.string.skirmish_escouade), squadOptions.map { activity.getString(R.string.skirmish_squad_size, it) }, squadOptions.indexOf(cfg.squadSize).coerceAtLeast(0)) {
                cfg.squadSize = squadOptions[it]; refreshSummary()
            }
            group(colB, activity.getString(R.string.skirmish_taille_de_carte), MapSize.values().map { activity.getString(R.string.skirmish_map_size, it.label, it.width, it.height) }, cfg.mapSize.ordinal) {
                cfg.mapSize = MapSize.values()[it]; refreshSummary()
            }

            grid.addView(vSpace(2))
            val seedRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            grid.addView(seedRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            seedRow.addView(label(activity.getString(R.string.skirmish_graine), 10f, Palette.DIM, bold = true, letterSpacing = 0.09f))
            seedRow.addView(hSpace(8))
            val edit = seedEditText(cfg.seedText, { raw ->
                cfg.seedText = raw.filter { ch -> ch.isDigit() }
                refreshSummary()
            }, "skirmish_seed")
            seedRow.addView(edit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            seedRow.addView(hSpace(6))
            val auto = HudButton(this, activity.getString(R.string.skirmish_aleatoire), HudButton.Kind.GHOST) {
                cfg.seedText = ""
                edit.setText("")
                refreshSummary()
            }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                minimumHeight = dp(32f)
                setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
            }
            seedRow.addView(auto)

            val summary = panel(14f, Palette.PANEL_LIGHT, Palette.CYAN_DARK).apply {
                setPadding(dp(14f), dp(11f), dp(14f), dp(11f))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(10f) }
            }
            row.addView(summary)
            summary.addView(label(activity.getString(R.string.skirmish_resume_de_l_operation), 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.1f))
            summary.addView(vSpace(5))
            val summaryText = label("", 11f, Palette.TEXT, mono = true).apply { setLineSpacing(dp(2f).toFloat(), 1.06f) }
            summary.addView(summaryText)
            summary.addView(vSpace(6))
            summary.addView(label(
                activity.getString(R.string.skirmish_generation_garantie_carte_connexe_couverts_destructibles_zones),
                10f, Palette.MUTED
            ).apply { maxLines = 2 })
            val previewLabel = label("", 10f, Palette.AMBER, bold = true).apply { maxLines = 2 }
            summary.addView(previewLabel)
            summary.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
            val launch = HudButton(this, activity.getString(R.string.skirmish_lancer_l_escarmouche), HudButton.Kind.PRIMARY) {
                val chosenSeed = cfg.seedText.toLongOrNull() ?: ((System.nanoTime() and 0x7FFFFFFFL) xor (System.currentTimeMillis() shl 5))
                launchSkirmish(requestFor(chosenSeed))
            }.apply {
                tag = "btn_launch_skirmish"
                minimumHeight = dp(46f)
            }
            summary.addView(launch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

            refreshSummary = {
                val parsedSeed = cfg.seedText.toLongOrNull()
                val seedLabel = when {
                    cfg.seedText.isBlank() -> activity.getString(R.string.skirmish_aleatoire_2)
                    parsedSeed != null -> cfg.seedText
                    else -> activity.getString(R.string.skirmish_aleatoire_graine_invalide)
                }
                summaryText.text = activity.getString(R.string.skirmish_summary_objective, cfg.objective.label.uppercase()) + "\n" +
                    activity.getString(R.string.skirmish_summary_theatre, cfg.biome.label) + "\n" +
                    activity.getString(R.string.skirmish_summary_enemy, cfg.faction.label) + "\n" +
                    activity.getString(R.string.skirmish_summary_pressure, cfg.difficulty.label) + "\n" +
                    activity.getString(R.string.skirmish_summary_squad, cfg.squadSize) + "\n" +
                    activity.getString(R.string.skirmish_summary_map, cfg.mapSize.width, cfg.mapSize.height, cfg.mapSize.label) + "\n" +
                    activity.getString(R.string.skirmish_summary_density, cfg.density.label) + "\n" +
                    activity.getString(R.string.skirmish_summary_seed, seedLabel)
                // Aperçu purement arithmétique : aucune génération de carte tant que la mission n'est pas lancée.
                // Les compteurs sont indépendants de la graine ; une graine saisie est figée et réutilisée au lancement.
                val preview = MissionGenerator.preview(requestFor(parsedSeed ?: 0L))
                val duration = if (cfg.objective == ObjectiveType.SURVIVE) activity.getString(R.string.skirmish_duration, preview.surviveRounds) else ""
                val seedNote = if (parsedSeed != null) activity.getString(R.string.skirmish_seed_note, cfg.seedText) else activity.getString(R.string.skirmish_graine_aleatoire_au_lancement)
                previewLabel.text = activity.getString(R.string.skirmish_preview, preview.enemyCount, preview.objectiveCount, duration, seedNote)
            }
            refreshSummary()

            root.addView(vSpace(7))
            root.addView(label(activity.getString(R.string.skirmish_astuce_les_objectifs_et_la_difficulte_modifient), 10f, Palette.DIM))
            setScreen(root, AppScreen.SKIRMISH_SETUP)

        }
    }

}
