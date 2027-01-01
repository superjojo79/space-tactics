package com.spacetactics.app

import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.spacetactics.app.data.BattleKind
import com.spacetactics.app.data.BattleSave
import com.spacetactics.app.data.BattleStore
import com.spacetactics.app.data.CampaignStore
import com.spacetactics.app.ui.BattleScreen
import com.spacetactics.app.ui.GuideContent
import com.spacetactics.app.ui.HudButton
import com.spacetactics.app.ui.Palette
import com.spacetactics.app.ui.StarfieldView
import com.spacetactics.app.ui.button
import com.spacetactics.app.ui.chip
import com.spacetactics.app.ui.classAccent
import com.spacetactics.app.ui.dp
import com.spacetactics.app.ui.heading
import com.spacetactics.app.ui.hSpace
import com.spacetactics.app.ui.label
import com.spacetactics.app.ui.muted
import com.spacetactics.app.ui.panel
import com.spacetactics.app.ui.roundedBg
import com.spacetactics.app.ui.vSpace
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.campaign.BaseModule
import com.spacetactics.core.campaign.CampaignActionResult
import com.spacetactics.core.campaign.CampaignContent
import com.spacetactics.core.campaign.CampaignEngine
import com.spacetactics.core.campaign.CampaignMissionDef
import com.spacetactics.core.campaign.CampaignState
import com.spacetactics.core.campaign.ResearchCatalog
import com.spacetactics.core.campaign.Resources
import com.spacetactics.core.generation.MissionGenerator
import com.spacetactics.core.model.Biome
import com.spacetactics.core.model.Difficulty
import com.spacetactics.core.model.EnemyArchetype
import com.spacetactics.core.model.EnemyDensity
import com.spacetactics.core.model.EnemySpawn
import com.spacetactics.core.model.Faction
import com.spacetactics.core.model.GameMap
import com.spacetactics.core.model.GeneratedMission
import com.spacetactics.core.model.MapSize
import com.spacetactics.core.model.MissionRequest
import com.spacetactics.core.model.Objective
import com.spacetactics.core.model.ObjectiveKind
import com.spacetactics.core.model.ObjectiveType
import com.spacetactics.core.model.Pos
import com.spacetactics.core.model.SquadBonuses
import com.spacetactics.core.model.Tile
import com.spacetactics.core.model.TileType
import com.spacetactics.core.model.UnitCatalog
import com.spacetactics.core.model.UnitClass
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var store: CampaignStore
    private lateinit var battleStore: BattleStore
    private var campaign: CampaignEngine? = null
    private var skirmishConfig = SkirmishConfig()
    private var lastSkirmishRequest: MissionRequest? = null
    private var activeBattle: BattleScreen? = null
    private var activeBattleContext: BattleContext? = null
    private var currentBaseTab = BaseTab.OPERATIONS
    private var currentScreen = AppScreen.MENU
    private var campaignSetupFaction = Faction.HUMAN_ARCHIVE
    private var campaignSetupDifficulty = Difficulty.VETERAN
    private var campaignSetupSeed = ""
    private var activeCampaignReport: CampaignReportData? = null
    private var activeSkirmishReport: SkirmishReportData? = null

    private lateinit var screenHost: FrameLayout
    private lateinit var overlayHost: FrameLayout

    private enum class BaseTab(val label: String, val tag: String) {
        OPERATIONS("OPÉRATIONS", "tab_operations"),
        BASE("BASE", "tab_base"),
        RESEARCH("RECHERCHE", "tab_research"),
        SQUAD("ESCOUADE", "tab_squad")
    }

    /** Écrans plein cadre mémorisés dans l'état d'instance (rotation, mort du processus). */
    private enum class AppScreen {
        MENU, GUIDE, CAMPAIGN_SETUP, BASE, BRIEFING, BATTLE, CAMPAIGN_REPORT, SKIRMISH_SETUP, SKIRMISH_REPORT
    }

    /**
     * Contexte d'une bataille active, nécessaire pour reconstruire un instantané complet :
     * origine (campagne ou escarmouche), titre, mission de campagne ou requête d'escarmouche.
     * `null` pour les scénarios E2E : aucune sauvegarde n'est écrite ni restaurée.
     */
    private data class BattleContext(
        val kind: BattleKind,
        val missionTitle: String,
        val campaignMissionIndex: Int? = null,
        val skirmishRequest: MissionRequest? = null
    )

    private data class CampaignReportData(
        val victory: Boolean,
        val missionDefIndex: Int,
        val statsText: String
    )

    private data class SkirmishReportData(
        val victory: Boolean,
        val request: MissionRequest?,
        val reason: String,
        val round: Int,
        val statsText: String
    )

    private data class SkirmishConfig(
        var objective: ObjectiveType = ObjectiveType.ELIMINATE,
        var biome: Biome = Biome.STATION,
        var faction: Faction = Faction.VOID_SWARM,
        var difficulty: Difficulty = Difficulty.VETERAN,
        var squadSize: Int = 4,
        var mapSize: MapSize = MapSize.MEDIUM,
        var density: EnemyDensity = EnemyDensity.NORMAL,
        var seedText: String = ""
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        store = CampaignStore(this)
        battleStore = BattleStore(this)
        store.load()?.let { campaign = CampaignEngine(it) }

        val root = FrameLayout(this)
        root.setBackgroundColor(Palette.BG_DEEP)
        val starfield = StarfieldView(this)
        root.addView(starfield, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        screenHost = FrameLayout(this)
        root.addView(screenHost, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        overlayHost = FrameLayout(this)
        root.addView(overlayHost, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            v.setPadding(cutout.left, cutout.top, cutout.right, cutout.bottom)
            insets
        }
        hideSystemBars()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (activeBattle != null) {
                    activeBattle?.requestQuit()
                    return
                }
                if (screenHost.childCount > 0 && screenHost.getChildAt(0).tag == "main_menu") {
                    finish()
                } else {
                    showMainMenu()
                }
            }
        })
        // Les scénarios E2E ignorent et effacent toute sauvegarde de bataille parasite ;
        // sinon on restaure l'état d'instance (écran, onglet, configuration) ou la bataille
        // en cours, avant de retomber sur le menu principal.
        if (hasE2eScenario()) {
            battleStore.clear()
            activeBattleContext = null
            showMainMenu()
            maybeLaunchE2eScenario()
        } else if (!restoreInstanceOrBattle(savedInstanceState)) {
            showMainMenu()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onStop() {
        super.onStop()
        // Pause / arrière-plan : la bataille en cours et la campagne sont sauvegardées.
        if (activeBattle != null) saveBattleSnapshot()
        persistCampaign()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (activeBattle != null) saveBattleSnapshot()
        outState.putString(KEY_SCREEN, currentScreen.name)
        outState.putString(KEY_BASE_TAB, currentBaseTab.name)
        outState.putString(KEY_SETUP_FACTION, campaignSetupFaction.name)
        outState.putString(KEY_SETUP_DIFFICULTY, campaignSetupDifficulty.name)
        outState.putString(KEY_SETUP_SEED, campaignSetupSeed)
        outState.putString(KEY_SK_OBJECTIVE, skirmishConfig.objective.name)
        outState.putString(KEY_SK_BIOME, skirmishConfig.biome.name)
        outState.putString(KEY_SK_FACTION, skirmishConfig.faction.name)
        outState.putString(KEY_SK_DIFFICULTY, skirmishConfig.difficulty.name)
        outState.putInt(KEY_SK_SQUAD_SIZE, skirmishConfig.squadSize)
        outState.putString(KEY_SK_MAP_SIZE, skirmishConfig.mapSize.name)
        outState.putString(KEY_SK_DENSITY, skirmishConfig.density.name)
        outState.putString(KEY_SK_SEED, skirmishConfig.seedText)
        activeCampaignReport?.let { report ->
            outState.putBoolean(KEY_CAMPAIGN_REPORT_PRESENT, true)
            outState.putBoolean(KEY_CAMPAIGN_REPORT_VICTORY, report.victory)
            outState.putInt(KEY_CAMPAIGN_REPORT_DEF, report.missionDefIndex)
            outState.putString(KEY_CAMPAIGN_REPORT_STATS, report.statsText)
        }
        activeSkirmishReport?.let { report ->
            outState.putBoolean(KEY_SK_REPORT_PRESENT, true)
            outState.putBoolean(KEY_SK_REPORT_VICTORY, report.victory)
            report.request?.let { putMissionRequest(outState, KEY_SK_REPORT_REQUEST, it) }
            outState.putString(KEY_SK_REPORT_REASON, report.reason)
            outState.putInt(KEY_SK_REPORT_ROUND, report.round)
            outState.putString(KEY_SK_REPORT_STATS, report.statsText)
        }
    }

    override fun onDestroy() {
        activeBattle?.dispose()
        activeBattle = null
        activeBattleContext = null
        super.onDestroy()
    }

    // ---------------------------------------------------------------------
    // Infrastructure d'écrans
    // ---------------------------------------------------------------------

    /**
     * Change d'écran hors bataille : toute bataille active est abandonnée et sa sauvegarde
     * de reprise est effacée (fin de bataille, retour au briefing, au menu ou rapport).
     */
    private fun setScreen(view: View, screen: AppScreen) {
        activeBattle?.dispose()
        activeBattle = null
        activeBattleContext = null
        battleStore.clear()
        currentScreen = screen
        if (screen != AppScreen.CAMPAIGN_REPORT) activeCampaignReport = null
        if (screen != AppScreen.SKIRMISH_REPORT) activeSkirmishReport = null
        overlayHost.removeAllViews()
        screenHost.removeAllViews()
        screenHost.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun showBattle(screen: BattleScreen, context: BattleContext?) {
        activeBattle?.dispose()
        overlayHost.removeAllViews()
        screenHost.removeAllViews()
        activeBattle = screen
        activeBattleContext = context
        currentScreen = AppScreen.BATTLE
        activeCampaignReport = null
        activeSkirmishReport = null
        screenHost.addView(screen.root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        screen.start()
        // Point de sauvegarde initial : une bataille fraîchement lancée survit aussi à un kill.
        saveBattleSnapshot()
    }

    private fun persistCampaign() {
        campaign?.let { store.save(it.state) }
    }

    // ---------------------------------------------------------------------
    // Persistance de la bataille en cours
    // ---------------------------------------------------------------------

    /** Écrit un instantané complet de la bataille active ; sans contexte (E2E) ne fait rien. */
    private fun saveBattleSnapshot(): Boolean {
        val screen = activeBattle ?: return false
        val context = activeBattleContext ?: return false
        val state = screen.engine.state
        val save = BattleSave(
            kind = context.kind,
            missionTitle = context.missionTitle,
            campaignMissionIndex = context.campaignMissionIndex,
            skirmishRequest = context.skirmishRequest,
            battleState = state,
            rngState = screen.engine.rngState(),
            selectedUnitId = screen.selectedUnit()
        )
        return runCatching { battleStore.save(save) }.isSuccess
    }

    /**
     * Tente de restaurer une bataille sauvegardée. Retourne false (et efface l'instantané)
     * si celui-ci est corrompu, d'une version inconnue, ou ne correspond plus à la campagne
     * courante. Si la restauration réussit, l'écran de bataille reprend exactement au tour,
     * à la phase et à la position du générateur aléatoire sauvegardés.
     */
    private fun restoreBattleFromSave(): Boolean {
        val saved = runCatching { battleStore.load() }.getOrNull() ?: return false
        return when (saved.kind) {
            BattleKind.CAMPAIGN -> {
                val engine = campaign
                val def = engine?.currentMission()
                if (engine == null || def == null || saved.campaignMissionIndex != engine.state.missionIndex) {
                    battleStore.clear()
                    false
                } else {
                    val screen = buildCampaignBattleScreen(
                        engine = engine,
                        def = def,
                        mission = saved.battleState.mission,
                        squad = emptyList(),
                        restored = saved
                    )
                    showBattle(
                        screen,
                        BattleContext(
                            kind = BattleKind.CAMPAIGN,
                            missionTitle = def.title,
                            campaignMissionIndex = saved.campaignMissionIndex
                        )
                    )
                    toast("Bataille en cours restaurée.")
                    true
                }
            }
            BattleKind.SKIRMISH -> {
                val request = saved.skirmishRequest
                if (request == null) {
                    battleStore.clear()
                    false
                } else {
                    lastSkirmishRequest = request
                    val screen = buildSkirmishBattleScreen(
                        request = request,
                        mission = saved.battleState.mission,
                        squad = emptyList(),
                        restored = saved
                    )
                    showBattle(
                        screen,
                        BattleContext(
                            kind = BattleKind.SKIRMISH,
                            missionTitle = skirmishTitle(request),
                            skirmishRequest = request
                        )
                    )
                    toast("Bataille en cours restaurée.")
                    true
                }
            }
        }
    }

    private fun hasE2eScenario(): Boolean =
        BuildConfig.DEBUG && !intent?.getStringExtra(EXTRA_E2E_SCENARIO).isNullOrBlank()

    /**
     * Restaure l'écran et les données d'instance (rotation ou mort du processus), ou la
     * bataille en cours. Retourne true si un écran a été restauré, false pour laisser
     * l'appelant afficher le menu principal.
     */
    private fun restoreInstanceOrBattle(savedInstanceState: Bundle?): Boolean {
        if (savedInstanceState != null) {
            restoreUiState(savedInstanceState)
            when (currentScreen) {
                AppScreen.BATTLE -> {
                    if (restoreBattleFromSave()) return true
                    return fallbackAfterBattleRestoreFailure()
                }
                AppScreen.MENU -> { showMainMenu(); return true }
                AppScreen.GUIDE -> { showGuide(); return true }
                AppScreen.CAMPAIGN_SETUP -> { showCampaignSetup(); return true }
                AppScreen.BASE -> if (campaign != null) { showBase(currentBaseTab); return true }
                AppScreen.BRIEFING -> if (campaign?.currentMission() != null) { showBriefing(); return true }
                AppScreen.CAMPAIGN_REPORT -> {
                    val report = activeCampaignReport
                    if (report != null && campaign != null) {
                        renderCampaignReport(report)
                        return true
                    }
                    if (campaign?.currentMission() != null) { showBriefing(); return true }
                }
                AppScreen.SKIRMISH_SETUP -> { showSkirmishSetup(); return true }
                AppScreen.SKIRMISH_REPORT -> {
                    val report = activeSkirmishReport
                    if (report != null) {
                        renderSkirmishReport(report)
                        return true
                    }
                    showSkirmishSetup()
                    return true
                }
            }
            return fallbackAfterBattleRestoreFailure()
        }
        return restoreBattleFromSave()
    }

    private fun fallbackAfterBattleRestoreFailure(): Boolean {
        val engine = campaign
        if (engine == null) return false
        if (engine.currentMission() != null) showBriefing() else showBase(BaseTab.OPERATIONS)
        return true
    }

    private fun restoreUiState(outState: Bundle) {
        currentScreen = enumOrDefault(outState.getString(KEY_SCREEN), AppScreen.MENU)
        currentBaseTab = enumOrDefault(outState.getString(KEY_BASE_TAB), BaseTab.OPERATIONS)
        campaignSetupFaction = enumOrDefault(outState.getString(KEY_SETUP_FACTION), Faction.HUMAN_ARCHIVE)
        campaignSetupDifficulty = enumOrDefault(outState.getString(KEY_SETUP_DIFFICULTY), Difficulty.VETERAN)
        campaignSetupSeed = outState.getString(KEY_SETUP_SEED, "") ?: ""
        skirmishConfig = SkirmishConfig(
            objective = enumOrDefault(outState.getString(KEY_SK_OBJECTIVE), ObjectiveType.ELIMINATE),
            biome = enumOrDefault(outState.getString(KEY_SK_BIOME), Biome.STATION),
            faction = enumOrDefault(outState.getString(KEY_SK_FACTION), Faction.VOID_SWARM),
            difficulty = enumOrDefault(outState.getString(KEY_SK_DIFFICULTY), Difficulty.VETERAN),
            squadSize = outState.getInt(KEY_SK_SQUAD_SIZE, 4).coerceIn(2, 4),
            mapSize = enumOrDefault(outState.getString(KEY_SK_MAP_SIZE), MapSize.MEDIUM),
            density = enumOrDefault(outState.getString(KEY_SK_DENSITY), EnemyDensity.NORMAL),
            seedText = outState.getString(KEY_SK_SEED, "") ?: ""
        )
        activeCampaignReport = if (outState.getBoolean(KEY_CAMPAIGN_REPORT_PRESENT, false)) {
            CampaignReportData(
                victory = outState.getBoolean(KEY_CAMPAIGN_REPORT_VICTORY, false),
                missionDefIndex = outState.getInt(KEY_CAMPAIGN_REPORT_DEF, 0),
                statsText = outState.getString(KEY_CAMPAIGN_REPORT_STATS, "") ?: ""
            )
        } else null
        activeSkirmishReport = if (outState.getBoolean(KEY_SK_REPORT_PRESENT, false)) {
            SkirmishReportData(
                victory = outState.getBoolean(KEY_SK_REPORT_VICTORY, false),
                request = readMissionRequest(outState, KEY_SK_REPORT_REQUEST),
                reason = outState.getString(KEY_SK_REPORT_REASON, "") ?: "",
                round = outState.getInt(KEY_SK_REPORT_ROUND, 1).coerceAtLeast(1),
                statsText = outState.getString(KEY_SK_REPORT_STATS, "") ?: ""
            )
        } else null
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
        runCatching { enumValueOf<T>(name ?: "") }.getOrDefault(default)

    private fun putMissionRequest(outState: Bundle, prefix: String, request: MissionRequest) {
        outState.putLong(prefix + "_seed", request.seed)
        outState.putString(prefix + "_biome", request.biome.name)
        outState.putString(prefix + "_objective", request.objective.name)
        outState.putString(prefix + "_difficulty", request.difficulty.name)
        outState.putString(prefix + "_mapSize", request.mapSize.name)
        outState.putInt(prefix + "_squadSize", request.squadSize)
        outState.putInt(prefix + "_enemyCount", request.enemyCount ?: -1)
        outState.putString(prefix + "_density", request.density.name)
        outState.putString(prefix + "_faction", request.faction.name)
        outState.putInt(prefix + "_campaignMission", request.campaignMission ?: -1)
    }

    private fun readMissionRequest(outState: Bundle, prefix: String): MissionRequest? {
        if (!outState.containsKey(prefix + "_seed")) return null
        val enemyCount = outState.getInt(prefix + "_enemyCount", -1)
        val campaignMission = outState.getInt(prefix + "_campaignMission", -1)
        return MissionRequest(
            seed = outState.getLong(prefix + "_seed", 0L),
            biome = enumOrDefault(outState.getString(prefix + "_biome"), Biome.STATION),
            objective = enumOrDefault(outState.getString(prefix + "_objective"), ObjectiveType.ELIMINATE),
            difficulty = enumOrDefault(outState.getString(prefix + "_difficulty"), Difficulty.VETERAN),
            mapSize = enumOrDefault(outState.getString(prefix + "_mapSize"), MapSize.MEDIUM),
            squadSize = outState.getInt(prefix + "_squadSize", 4).coerceIn(2, 4),
            enemyCount = if (enemyCount >= 0) enemyCount else null,
            density = enumOrDefault(outState.getString(prefix + "_density"), EnemyDensity.NORMAL),
            faction = enumOrDefault(outState.getString(prefix + "_faction"), Faction.VOID_SWARM),
            campaignMission = if (campaignMission >= 0) campaignMission else null
        )
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun confirmDialog(title: String, message: String, confirmLabel: String, onConfirm: () -> Unit) {
        val scrim = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(205, 3, 6, 11))
            isClickable = true
            isFocusable = true
        }
        overlayHost.addView(scrim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val panel = panel(16f, Palette.PANEL, Palette.BORDER).apply {
            setPadding(dp(22f), dp(18f), dp(22f), dp(18f))
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val width = minOf(resources.displayMetrics.widthPixels - dp(44f), dp(430f))
        scrim.addView(panel, FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        panel.addView(heading(title, 22f))
        panel.addView(vSpace(6))
        panel.addView(label(message, 12.5f, Palette.MUTED).apply { gravity = Gravity.CENTER })
        panel.addView(vSpace(14))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cancel = HudButton(this, "ANNULER", HudButton.Kind.SECONDARY) { overlayHost.removeView(scrim) }
        val ok = HudButton(this, confirmLabel, HudButton.Kind.DANGER) {
            overlayHost.removeView(scrim)
            onConfirm()
        }
        row.addView(cancel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
        row.addView(ok, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun seedEditText(initial: String, onChange: (String) -> Unit, tag: String): EditText =
        EditText(this).apply {
            setText(initial)
            hint = "Auto"
            inputType = InputType.TYPE_CLASS_NUMBER
            imeOptions = EditorInfo.IME_ACTION_DONE
            setSingleLine(true)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(Palette.TEXT)
            setHintTextColor(Palette.DIM)
            background = roundedBg(Palette.PANEL_LIGHT, 8f, Palette.BORDER, 1f)
            setPadding(dp(10f), dp(7f), dp(10f), dp(7f))
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = onChange(s?.toString() ?: "")
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
            this.tag = tag
        }

    // ---------------------------------------------------------------------
    // Menu principal
    // ---------------------------------------------------------------------

    private fun showMainMenu() {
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
        hero.addView(label("TROIS CAMPAGNES DE FACTION  ·  TACTIQUE AU TOUR PAR TOUR", 10.5f, Palette.CYAN, bold = true, letterSpacing = 0.14f))
        hero.addView(vSpace(4))
        hero.addView(heading("SPACE\nTACTICS", 45f, Palette.TEXT).apply {
            setLineSpacing(dp(1f).toFloat(), 0.9f)
        })
        hero.addView(vSpace(2))
        hero.addView(label("LES CENDRES DU VOILE", 16f, Palette.AMBER, bold = true, condensed = true, letterSpacing = 0.2f))
        hero.addView(vSpace(8))
        hero.addView(label(
            "L'humanité a bâti des colonies au bord du gouffre. Au-delà de Neptune, la Ruche s'est éveillée et les Cendres vendent leur feu.\n" +
                "Choisissez votre camp : Arche humaine, Essaim du Voile ou Légion Cendrée. Chacun a sa base, ses classes, ses technologies et ses huit missions.",
            11.5f, Palette.MUTED
        ).apply { maxLines = 5; setLineSpacing(dp(2f).toFloat(), 1.06f) })
        hero.addView(vSpace(10))
        hero.addView(label("3 CAMPAGNES DE FACTION  ·  24 OPÉRATIONS  ·  BASE & RECHERCHE  ·  ESCARMOUCHE GÉNÉRÉE", 9.2f, Palette.DIM, bold = true, letterSpacing = 0.04f))

        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(Color.argb(190, 10, 18, 28), 18f, Palette.BORDER, 1f)
            setPadding(dp(16f), dp(16f), dp(16f), dp(14f))
        }
        root.addView(menu, LinearLayout.LayoutParams(dp(318f), ViewGroup.LayoutParams.WRAP_CONTENT))

        val saved = campaign?.state
        menu.addView(label("TERMINAL DE COMMANDEMENT", 10f, Palette.MUTED, bold = true, letterSpacing = 0.12f))
        menu.addView(vSpace(7))
        if (saved != null) {
            val def = CampaignContent.missionsFor(saved.faction).getOrNull(saved.missionIndex)
            val stateLabel = if (saved.completed) "${saved.faction.label} · Campagne accomplie" else "${saved.faction.label} · Opération ${saved.missionIndex + 1}/${CampaignContent.MISSION_COUNT} · ${def?.title ?: ""}"
            val cont = button("CONTINUER LA CAMPAGNE", HudButton.Kind.PRIMARY, 1f) { campaign?.let { showBase(BaseTab.OPERATIONS) } ?: showCampaignSetup() }
            cont.tag = "btn_continue"
            cont.minimumHeight = dp(46f)
            menu.addView(cont, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            menu.addView(label(stateLabel + "  ·  ${saved.difficulty.label}", 10.5f, Palette.MUTED).apply {
                setPadding(dp(3f), dp(4f), dp(3f), dp(6f))
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            val newBtn = button("NOUVELLE CAMPAGNE", HudButton.Kind.SECONDARY, 1f) { showCampaignSetup() }
            newBtn.tag = "btn_new_campaign"
            menu.addView(newBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            menu.addView(vSpace(6))
        } else {
            val newBtn = button("NOUVELLE CAMPAGNE", HudButton.Kind.PRIMARY, 1f) { showCampaignSetup() }
            newBtn.tag = "btn_new_campaign"
            newBtn.minimumHeight = dp(46f)
            menu.addView(newBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            menu.addView(label("3 factions jouables · 8 missions et 10 technologies par faction", 10.5f, Palette.MUTED).apply {
                setPadding(dp(3f), dp(4f), dp(3f), dp(6f))
            })
        }
        val skirmishBtn = button("ESCARMOUCHE", HudButton.Kind.SECONDARY, 1f) { showSkirmishSetup() }
        skirmishBtn.tag = "btn_skirmish"
        skirmishBtn.minimumHeight = dp(44f)
        menu.addView(skirmishBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        menu.addView(label("Bataille libre : objectif, biome, faction, difficulté, carte, densité et graine", 10.5f, Palette.MUTED).apply {
            setPadding(dp(3f), dp(4f), dp(3f), dp(6f))
        })
        val guideBtn = button("TUTORIEL & LÉGENDE", HudButton.Kind.GHOST, 1f) { showGuide() }
        guideBtn.tag = "btn_guide"
        guideBtn.minimumHeight = dp(32f)
        menu.addView(guideBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        menu.addView(vSpace(4))
        if (saved != null) {
            val wipe = button("EFFACER LA SAUVEGARDE", HudButton.Kind.GHOST, 1f) {
                confirmDialog(
                    "EFFACER LA CAMPAGNE ?", "Toute la progression, l'escouade et les recherches seront perdus.",
                    "EFFACER"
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
        menu.addView(label("Version ${BuildConfig.VERSION_NAME}  ·  Hors-ligne  ·  Aucune permission", 9f, Palette.DIM).apply { gravity = Gravity.CENTER })

        setScreen(root, AppScreen.MENU)
    }

    // ---------------------------------------------------------------------
    // Tutoriel et légende
    // ---------------------------------------------------------------------

    private fun showGuide() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(10f), dp(18f), dp(8f))
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        root.addView(top)
        val back = HudButton(this, "‹ MENU", HudButton.Kind.GHOST) { showMainMenu() }.apply {
            tag = "btn_guide_back"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            minimumHeight = dp(30f)
            setPadding(dp(9f), dp(4f), dp(9f), dp(4f))
        }
        top.addView(back)
        top.addView(hSpace(10))
        top.addView(heading("TUTORIEL & LÉGENDE", 22f))
        top.addView(hSpace(10))
        top.addView(
            label("Tous les éléments du jeu, du plateau aux achats", 10.5f, Palette.MUTED, bold = true, letterSpacing = 0.05f),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { gravity = Gravity.END }
        )
        root.addView(vSpace(6))
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
        }
        scroll.addView(GuideContent.build(this), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setScreen(root, AppScreen.GUIDE)
    }

    // ---------------------------------------------------------------------
    // Nouvelle campagne
    // ---------------------------------------------------------------------

    private fun showCampaignSetup() {
        fun render() {
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14f), dp(10f), dp(14f), dp(8f))
            }
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            root.addView(top)
            val back = HudButton(this, "‹ MENU", HudButton.Kind.GHOST) { showMainMenu() }.apply {
                tag = "btn_campaign_back"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                minimumHeight = dp(30f)
                setPadding(dp(9f), dp(4f), dp(9f), dp(4f))
            }
            top.addView(back)
            top.addView(hSpace(10))
            top.addView(heading("NOUVELLE CAMPAGNE", 22f))
            top.addView(hSpace(10))
            top.addView(label("CAMPAGNE PAR FACTION  ·  3 CHEMINS D'ÉVOLUTION", 9.5f, Palette.MUTED, bold = true, letterSpacing = 0.08f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { gravity = Gravity.END })
            root.addView(vSpace(3))
            root.addView(label("Choisissez votre faction et la pression : chaque camp a sa base, ses classes, ses technologies et ses 8 missions.", 11f, Palette.MUTED).apply {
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
                if (isSelected) titleRow.addView(label("◆ CHOISIE", 8.5f, accent, bold = true, letterSpacing = 0.04f))
                card.addView(titleRow)
                card.addView(label(faction.doctrineLabel.uppercase(), 9f, Palette.AMBER, bold = true, letterSpacing = 0.06f))
                card.addView(vSpace(2))
                card.addView(label(faction.summary, 10f, Palette.TEXT).apply {
                    maxLines = 2
                    setLineSpacing(dp(1f).toFloat(), 1.02f)
                })
                card.addView(vSpace(2))
                card.addView(label("Base : ${faction.baseLabel}  ·  ${faction.researchLabel}", 9f, Palette.CYAN, bold = true, mono = false).apply {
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
                    Difficulty.RECRUIT -> "Première expédition : ennemis moins nombreux et moins précis, ressources abondantes."
                    Difficulty.VETERAN -> "L'expérience de référence : chaque couvert compte, chaque tir doit être choisi."
                    Difficulty.NIGHTMARE -> "Ennemis renforcés et plus nombreux. La science se mérite. Une erreur coûte un nom."
                }
                val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                titleRow.addView(heading(difficulty.label.uppercase(), 16f, if (isSelected) accent else Palette.TEXT), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (isSelected) titleRow.addView(label("◆", 10f, accent, bold = true))
                card.addView(titleRow)
                card.addView(vSpace(2))
                card.addView(label(desc, 10f, Palette.TEXT).apply { maxLines = 2; setLineSpacing(dp(1f).toFloat(), 1.02f) })
                card.addView(vSpace(2))
                val startRes = CampaignEngine.startingResources(campaignSetupFaction, difficulty)
                card.addView(label("Départ : ${startRes.credits} CR · ${startRes.alloys} AL · ${startRes.xenon} XE · ${startRes.science} SC", 9.2f, Palette.AMBER, bold = true, mono = true).apply {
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
            seedRow.addView(label("GRAINE DE CAMPAGNE", 10f, Palette.MUTED, bold = true, letterSpacing = 0.07f))
            seedRow.addView(hSpace(8))
            val edit = seedEditText(campaignSetupSeed, { campaignSetupSeed = it.filter { ch -> ch.isDigit() } }, "campaign_seed")
            seedRow.addView(edit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            seedRow.addView(hSpace(8))
            seedRow.addView(label("Vide = aléatoire. Une graine fixe rejoue la même guerre.", 9.5f, Palette.DIM))
            root.addView(vSpace(5))

            val launchLabel = when (campaignSetupFaction) {
                Faction.HUMAN_ARCHIVE -> "FONDER L'ARCHE ET LANCER LA CAMPAGNE"
                Faction.VOID_SWARM -> "ÉVEILLER LA RUCHE ET LANCER LA CAMPAGNE"
                Faction.CINDER_LEGION -> "SIGNER LE CONTRAT ET LANCER LA CAMPAGNE"
            }
            val launch = HudButton(this, launchLabel, HudButton.Kind.PRIMARY) {
                val seed = campaignSetupSeed.toLongOrNull() ?: ((System.nanoTime() and 0x7FFFFFFFL) xor (System.currentTimeMillis() shl 7))
                val start = { createNewCampaign(seed, campaignSetupDifficulty, campaignSetupFaction) }
                if (store.load() != null) {
                    confirmDialog("ÉCRASER LA CAMPAGNE ACTUELLE ?", "La sauvegarde existante sera remplacée par cette nouvelle expédition.", "ÉCRASER ET LANCER") { start() }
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

    private fun factionAccent(faction: Faction): Int = when (faction) {
        Faction.HUMAN_ARCHIVE -> Palette.CYAN
        Faction.VOID_SWARM -> Color.rgb(235, 105, 170)
        Faction.CINDER_LEGION -> Palette.AMBER
    }

    private fun createNewCampaign(seed: Long, difficulty: Difficulty, faction: Faction) {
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

    // ---------------------------------------------------------------------
    // QG : navigation et barre de ressources
    // ---------------------------------------------------------------------

    private fun showBase(tab: BaseTab) {
        val engine = campaign ?: run { showCampaignSetup(); return }
        currentBaseTab = tab
        val state = engine.state
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f), dp(8f), dp(14f), dp(8f))
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        root.addView(top)
        top.addView(heading("SPACE TACTICS // QG", 16f))
        top.addView(hSpace(10))
        val def = engine.currentMission()
        val loc = label(
            if (state.completed) "${state.faction.label.uppercase()}  ·  CAMPAGNE ACCOMPLIE" else "${state.faction.label.uppercase()}  ·  OP. ${state.missionIndex + 1}/${CampaignContent.MISSION_COUNT}  ·  ${def?.title ?: ""}",
            10.5f, Palette.MUTED, bold = true, letterSpacing = 0.04f
        ).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        top.addView(loc, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addResourceChip(top, "CR", state.resources.credits, Palette.CYAN)
        top.addView(hSpace(4))
        addResourceChip(top, "AL", state.resources.alloys, Palette.MUTED)
        top.addView(hSpace(4))
        addResourceChip(top, "XE", state.resources.xenon, Palette.VIOLET)
        top.addView(hSpace(4))
        addResourceChip(top, "SC", state.resources.science, Palette.AMBER)
        top.addView(hSpace(8))
        val menuBtn = HudButton(this, "MENU", HudButton.Kind.GHOST) { showMainMenu() }.apply {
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
            val tabButton = chip(t.label, t == tab) { showBase(t) }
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

    private fun addResourceChip(parent: LinearLayout, code: String, value: Int, color: Int) {
        val chip = label("$code $value", 11.5f, color, bold = true, mono = true).apply {
            background = roundedBg(Palette.PANEL, 7f, Palette.BORDER, 1f)
            setPadding(dp(7f), dp(4f), dp(7f), dp(4f))
            gravity = Gravity.CENTER
        }
        parent.addView(chip)
    }

    private fun runCampaignAction(tab: BaseTab, action: () -> CampaignActionResult) {
        val result = action()
        if (result.success) persistCampaign()
        toast(result.message)
        showBase(tab)
    }

    private fun scrollContainer(): Pair<ScrollView, LinearLayout> {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(1f), dp(8f), dp(1f), dp(14f))
        }
        scroll.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return Pair(scroll, content)
    }

    // ---------------------------------------------------------------------
    // Onglet OPÉRATIONS
    // ---------------------------------------------------------------------

    private fun buildOperationsTab(engine: CampaignEngine): View {
        val state = engine.state
        val (scroll, content) = scrollContainer()
        if (state.completed) {
            val card = panel(14f, Palette.PANEL, Palette.GREEN).apply { setPadding(dp(22f), dp(18f), dp(22f), dp(18f)) }
            content.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            card.addView(label("CAMPAGNE ACCOMPLIE  ·  ${state.faction.label.uppercase()}", 11f, Palette.GREEN, bold = true, letterSpacing = 0.16f))
            card.addView(vSpace(4))
            card.addView(heading(CampaignContent.endingTitle(state.faction), 28f))
            card.addView(vSpace(7))
            card.addView(label(
                CampaignContent.endingText(state.faction),
                13f, Palette.TEXT
            ).apply { setLineSpacing(dp(2f).toFloat(), 1.1f) })
            card.addView(vSpace(12))
            card.addView(label("${state.roster.size} survivant(s)  ·  ${state.researched.size}/${ResearchCatalog.forFaction(state.faction).size} technologies  ·  ${state.difficulty.label}", 12f, Palette.MUTED, mono = true))
            card.addView(vSpace(12))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val again = HudButton(this, "NOUVELLE CAMPAGNE", HudButton.Kind.PRIMARY) { showCampaignSetup() }.apply { tag = "btn_new_campaign_from_base" }
            val skirmish = HudButton(this, "ESCARMOUCHE LIBRE", HudButton.Kind.SECONDARY) { showSkirmishSetup() }
            row.addView(again, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
            row.addView(skirmish, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            return scroll
        }

        val def = engine.currentMission() ?: return scroll
        val request = engine.missionRequest()
        val reward = engine.missionRewardPreview()
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        val left = panel(14f, Palette.PANEL, Palette.BORDER).apply {
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f)
        }
        row.addView(left)
        left.addView(label(def.chapterTitle.uppercase(), 10f, Palette.AMBER, bold = true, letterSpacing = 0.09f))
        left.addView(vSpace(3))
        left.addView(heading(def.title, 25f))
        left.addView(vSpace(6))
        left.addView(label(def.briefing, 12.5f, Palette.TEXT).apply { setLineSpacing(dp(2f).toFloat(), 1.08f) })
        left.addView(vSpace(9))
        left.addView(label("OBJECTIF : ${objectiveDescription(def.objective, request?.let { MissionGenerator.surviveRoundsFor(it.objective, it.difficulty) } ?: 6)}", 11f, Palette.CYAN, bold = true))
        if (state.lastReport.isNotBlank()) {
            left.addView(vSpace(8))
            left.addView(label("DERNIER RAPPORT", 9.5f, Palette.DIM, bold = true, letterSpacing = 0.08f))
            left.addView(label(state.lastReport, 10.5f, Palette.MUTED).apply {
                maxLines = 3
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
        }

        val right = panel(14f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
            setPadding(dp(14f), dp(11f), dp(14f), dp(11f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10f) }
        }
        row.addView(right)
        right.addView(label("RENSEIGNEMENT", 10f, Palette.CYAN, bold = true, letterSpacing = 0.11f))
        right.addView(vSpace(5))
        right.addView(label("Campagne   ${state.faction.label}\nThéâtre   ${def.biome.label}\nAdversaire   ${def.faction.label}\nMenace   ${def.threatLabel}\nDifficulté   ${state.difficulty.label}\nHostiles   ${request?.enemyCount ?: def.baseEnemyCount}", 11f, Palette.TEXT, mono = true).apply {
            setLineSpacing(dp(2f).toFloat(), 1.05f)
        })
        right.addView(vSpace(7))
        right.addView(label("RÉCOMPENSES ESTIMÉES", 9.5f, Palette.DIM, bold = true, letterSpacing = 0.08f))
        right.addView(vSpace(3))
        right.addView(label(formatReward(reward), 11.5f, Palette.AMBER, bold = true, mono = true))
        if (state.failedAttempts > 0) {
            right.addView(vSpace(6))
            right.addView(label("Renseignement affiné : un ennemi de moins et un nouveau terrain après votre échec.", 10.5f, Palette.AMBER, bold = true))
        }
        right.addView(vSpace(9))
        val deploy = button("BRIEFING & DÉPLOIEMENT", HudButton.Kind.PRIMARY, 1f) { showBriefing() }.apply {
            tag = "btn_deploy"
            minimumHeight = dp(44f)
        }
        right.addView(deploy, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        right.addView(vSpace(5))
        val second = button("ESCARMOUCHE LIBRE", HudButton.Kind.GHOST, 1f) { showSkirmishSetup() }.apply { minimumHeight = dp(34f) }
        right.addView(second, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return scroll
    }

    private fun objectiveDescription(type: ObjectiveType, surviveRounds: Int): String = when (type) {
        ObjectiveType.ELIMINATE -> "éliminer tous les hostiles"
        ObjectiveType.SABOTAGE -> "détruire tous les relais"
        ObjectiveType.EXTRACTION -> "pirater le terminal puis extraire toute l'escouade"
        ObjectiveType.SURVIVE -> "tenir $surviveRounds tours"
    }

    // ---------------------------------------------------------------------
    // Onglet BASE
    // ---------------------------------------------------------------------

    private fun buildBaseTab(engine: CampaignEngine): View {
        val state = engine.state
        val (scroll, content) = scrollContainer()
        content.addView(label("DÉVELOPPEMENT — ${state.faction.baseLabel.uppercase()}", 10f, Palette.MUTED, bold = true, letterSpacing = 0.11f).apply {
            setPadding(dp(2f), 0, 0, dp(5f))
        })
        val legend = panel(10f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
            setPadding(dp(11f), dp(7f), dp(11f), dp(7f))
        }
        legend.addView(label("COMPRENDRE LES RESSOURCES", 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.08f))
        legend.addView(label(
            "CR Crédits : modules et recrutement · AL Alliages : modules, recherches et recrutement · " +
                "XE Xénon : modules avancés et recherches · SC Science : recherches uniquement, gagnée en missions et au Laboratoire.",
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
            "Prérequis : le QG doit atteindre le niveau N avant qu'un autre module puisse passer au niveau N. " +
                "L'Atelier améliore les armes et armures de toute l'escouade ; le Laboratoire amplifie la science gagnée.",
            10.5f, Palette.DIM
        ).apply { setPadding(dp(2f), dp(2f), dp(2f), 0) })
        return scroll
    }

    private fun buildModuleCard(engine: CampaignEngine, module: BaseModule): View {
        val state = engine.state
        val level = state.modules.level(module)
        val cost = engine.upgradeCost(module)
        val card = panel(12f, Palette.PANEL, Palette.BORDER).apply {
            setPadding(dp(13f), dp(10f), dp(13f), dp(10f))
        }
        val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        card.addView(titleRow)
        titleRow.addView(heading(module.label.uppercase(), 19f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        titleRow.addView(label("NIV. $level/${CampaignContent.MAX_MODULE_LEVEL}", 11f, Palette.CYAN, bold = true, mono = true))
        card.addView(vSpace(4))
        card.addView(label("ACTUEL — ${moduleEffectAtLevel(module, level)}", 10.5f, Palette.AMBER, bold = true))
        if (cost != null) {
            card.addView(label("NIV. ${level + 1} — ${moduleEffectAtLevel(module, level + 1)}", 10.5f, Palette.GREEN, bold = true))
        }
        card.addView(label(module.description, 10.5f, Palette.MUTED).apply { maxLines = 3; setLineSpacing(dp(1f).toFloat(), 1.03f) })
        card.addView(vSpace(5))
        if (cost == null) {
            card.addView(label("Niveau maximal atteint", 10.5f, Palette.GREEN, bold = true, mono = true))
            val max = HudButton(this, "NIVEAU MAXIMAL", HudButton.Kind.GHOST) {}
            max.isEnabled = false
            max.tag = "btn_upgrade_${module.name}"
            card.addView(max, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(5f) })
        } else {
            val target = level + 1
            val prereqOk = module == BaseModule.COMMAND || state.modules.command >= target
            val affordable = state.resources.canAfford(cost)
            card.addView(label("NIV. $target : ${formatCost(cost)}", 10.5f, if (affordable) Palette.TEXT else Palette.RED, bold = true, mono = true))
            val reason = when {
                !prereqOk -> "Blocage : le QG doit d'abord atteindre le niveau $target."
                !affordable -> "Ressources insuffisantes : il manque ${missingResourcesText(state.resources, cost)}."
                else -> "Prêt : l'amélioration s'applique immédiatement à toute l'escouade."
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
                    !prereqOk -> "QG NIV. $target REQUIS"
                    !affordable -> "RESSOURCES INSUFFISANTES"
                    else -> "AMÉLIORER LE MODULE"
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

    private fun moduleEffectAtLevel(module: BaseModule, level: Int): String {
        val bonus = (level - 1).coerceAtLeast(0)
        return when (module) {
            BaseModule.COMMAND -> "Récompenses de mission +${bonus * 10} %"
            BaseModule.BARRACKS -> "Effectif maximal : ${4 + bonus * 2} opérateurs"
            BaseModule.WORKSHOP -> "Équipement Mk ${UnitCatalog.romain(level.coerceIn(1, CampaignContent.MAX_MODULE_LEVEL))} : +$bonus dégâts à distance, +$bonus armure"
            BaseModule.LABORATORY -> "Science gagnée +${bonus * 25} %"
        }
    }

    private fun missingResourcesText(resources: Resources, cost: Resources): String {
        val missing = mutableListOf<String>()
        if (cost.credits > resources.credits) missing += "${cost.credits - resources.credits} CR"
        if (cost.alloys > resources.alloys) missing += "${cost.alloys - resources.alloys} AL"
        if (cost.xenon > resources.xenon) missing += "${cost.xenon - resources.xenon} XE"
        if (cost.science > resources.science) missing += "${cost.science - resources.science} SC"
        return missing.joinToString(" · ")
    }

    // ---------------------------------------------------------------------
    // Onglet RECHERCHE
    // ---------------------------------------------------------------------

    private fun buildResearchTab(engine: CampaignEngine): View {
        val state = engine.state
        val (scroll, content) = scrollContainer()
        val factionTechs = ResearchCatalog.forFaction(state.faction)
        content.addView(label(
            "${state.faction.researchLabel.uppercase()}  ·  ${state.researched.size}/${factionTechs.size} technologies acquises  ·  la science provient des missions et du Laboratoire",
            10f, Palette.MUTED, bold = true, letterSpacing = 0.05f
        ).apply { setPadding(dp(2f), 0, 0, dp(6f)) })
        val legend = panel(10f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
            setPadding(dp(11f), dp(7f), dp(11f), dp(7f))
        }
        legend.addView(label("COMMENT RECHERCHER", 9.5f, Palette.AMBER, bold = true, letterSpacing = 0.08f))
        legend.addView(label(
            "Une technologie est immédiate et définitive : son effet s'applique aussitôt à toute l'escouade. " +
                "Les prérequis doivent être acquis avant de la lancer. SC Science : missions et Laboratoire · AL Alliages et XE Xénon : missions.",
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

    private fun buildTechCard(engine: CampaignEngine, techId: String): View {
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
        if (owned) titleRow.addView(label("ACQUISE", 10f, Palette.GREEN, bold = true, letterSpacing = 0.06f))
        card.addView(vSpace(4))
        card.addView(label(def.effectSummary, 11.5f, Palette.AMBER, bold = true).apply { maxLines = 2 })
        card.addView(label(def.description, 10.5f, Palette.MUTED).apply { maxLines = 2; setLineSpacing(dp(1f).toFloat(), 1.02f) })
        card.addView(vSpace(4))
        val prereqNames = def.prerequisites.mapNotNull { ResearchCatalog.byId(it)?.name }
        val missingPrereqNames = def.prerequisites.filter { it !in state.researched }.mapNotNull { ResearchCatalog.byId(it)?.name }
        val prereqText = if (prereqNames.isEmpty()) "Aucun prérequis" else "Prérequis : ${prereqNames.joinToString(", ")}"
        card.addView(label(prereqText, 10f, if (available || owned) Palette.DIM else Palette.RED, mono = false).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        card.addView(label("Coût : ${formatCost(def.cost)}", 10.5f, if (affordable || owned) Palette.TEXT else Palette.RED, bold = true, mono = true))
        val statusText = when {
            owned -> "Effet actif sur toute l'escouade."
            !available -> "Débloquez d'abord : ${missingPrereqNames.joinToString(", ")}."
            !affordable -> "Ressources insuffisantes : il manque ${missingResourcesText(state.resources, def.cost)}."
            else -> "Recherche immédiate : l'effet s'applique aussitôt à toute l'escouade."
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
                owned -> "TECHNOLOGIE ACQUISE"
                !available -> "PRÉREQUIS MANQUANT"
                !affordable -> "RESSOURCES INSUFFISANTES"
                else -> "LANCER LA RECHERCHE"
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

    // ---------------------------------------------------------------------
    // Onglet ESCOUADE
    // ---------------------------------------------------------------------

    private fun buildSquadTab(engine: CampaignEngine): View {
        val state = engine.state
        val (scroll, content) = scrollContainer()
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        content.addView(topRow)
        topRow.addView(label("EFFECTIF ${state.roster.size}/${engine.maxRoster()}  ·  ${state.faction.label.uppercase()}  ·  ÉQUIPEMENT MK ${UnitCatalog.romain(engine.equipmentTier())}", 11.5f, Palette.CYAN, bold = true, mono = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val selectedIds = engine.validSelectedSquad()
        val deployed = engine.buildSquad()
        val deployedIds = deployed.mapNotNull { it.rosterId }
        val deployRank = deployedIds.withIndex().associate { it.value to it.index + 1 }
        topRow.addView(label(
            if (selectedIds.isEmpty()) "Sélection auto : les 4 meilleurs."
            else "Sélection manuelle : ${selectedIds.size}/${CampaignEngine.MAX_SQUAD_SIZE}.",
            10.5f, if (selectedIds.isEmpty()) Palette.MUTED else Palette.CYAN, bold = selectedIds.isNotEmpty()
        ))
        content.addView(vSpace(6))

        val recruitCost = Resources(credits = UnitCatalog.RECRUIT_COST_CREDITS, alloys = UnitCatalog.RECRUIT_COST_ALLOYS)
        val recruitInfo = panel(10f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
            setPadding(dp(11f), dp(7f), dp(11f), dp(7f))
        }
        recruitInfo.addView(label("RECRUTEMENT  ·  ${UnitCatalog.RECRUIT_COST_CREDITS} CR + ${UnitCatalog.RECRUIT_COST_ALLOYS} AL", 9.5f, Palette.AMBER, bold = true, letterSpacing = 0.06f))
        recruitInfo.addView(label(
            "La recrue rejoint l'escouade au niveau 1. Par défaut, les 4 meilleurs éléments (niveau puis XP) partent en mission ; " +
                "vous pouvez choisir jusqu'à ${CampaignEngine.MAX_SQUAD_SIZE} opérateurs plus bas. La Caserne augmente l'effectif : niveau 2 → 6 places, niveau 3 → 8 places.",
            10f, Palette.MUTED
        ).apply {
            setLineSpacing(dp(1f).toFloat(), 1.03f)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        val recruitStatus = when {
            state.roster.size >= engine.maxRoster() && engine.maxRoster() >= 8 ->
                "Effectif maximal atteint (${state.roster.size}/8) : plus aucune recrue possible." to Palette.RED
            state.roster.size >= engine.maxRoster() ->
                "Effectif complet (${state.roster.size}/${engine.maxRoster()}) : améliorez la Caserne pour recruter." to Palette.RED
            !state.resources.canAfford(recruitCost) ->
                "Ressources insuffisantes : il manque ${missingResourcesText(state.resources, recruitCost)}." to Palette.RED
            else ->
                "Ressources suffisantes : choisissez une classe ci-dessous." to Palette.GREEN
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
        rosterRow.addView(label("RECRUTER UNE CLASSE", 10.5f, Palette.AMBER, bold = true, mono = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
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
        content.addView(label("RÔLE DES CLASSES RECRUTABLES", 10f, Palette.MUTED, bold = true, letterSpacing = 0.09f).apply {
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
            "ESCOUADE DÉPLOYÉE  ·  ${deployed.size}/${CampaignEngine.MAX_SQUAD_SIZE}",
            9.5f, Palette.CYAN, bold = true, letterSpacing = 0.06f
        ), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val autoBtn = HudButton(this, "SÉLECTION AUTO", HudButton.Kind.GHOST) {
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
            deployPanel.addView(label("Aucun opérateur déployable : recrutez avant de partir.", 10f, Palette.RED, bold = true))
        } else {
            deployPanel.addView(label(
                deployed.mapIndexed { index, u ->
                    "${index + 1}. ${u.name} (${u.cls?.label ?: "?"}, niv. ${u.level})"
                }.joinToString("   ·   "),
                10f, Palette.TEXT, mono = true
            ).apply {
                setLineSpacing(dp(1f).toFloat(), 1.04f)
            })
            val completion = deployedIds.count { it !in selectedIds }
            val modeText = when {
                selectedIds.isEmpty() -> "Sélection automatique : les meilleurs éléments disponibles partent en mission."
                completion > 0 -> "Sélection manuelle (${selectedIds.size}/${CampaignEngine.MAX_SQUAD_SIZE}) complétée automatiquement par les meilleurs restants."
                else -> "Sélection manuelle (${selectedIds.size}/${CampaignEngine.MAX_SQUAD_SIZE}) : l'ordre affiché est l'ordre de déploiement."
            }
            deployPanel.addView(label(modeText, 9.5f, Palette.MUTED).apply {
                setLineSpacing(dp(1f).toFloat(), 1.03f)
            })
        }
        content.addView(deployPanel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(7f)
        })

        content.addView(label("OPÉRATEURS  ·  CHOISISSEZ JUSQU'À ${CampaignEngine.MAX_SQUAD_SIZE} OPÉRATEURS DÉPLOYÉS", 10f, Palette.MUTED, bold = true, letterSpacing = 0.09f).apply {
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
            content.addView(label("Aucun survivant. Recrutez de nouveaux opérateurs pour poursuivre la campagne.", 13f, Palette.RED, bold = true))
        }
        return scroll
    }

    private fun buildClassPreview(engine: CampaignEngine, cls: UnitClass): View {
        val unit = UnitCatalog.playerUnit(cls, 1, "Aperçu", 1, engine.doctrine(), engine.equipmentTier())
        val accent = classAccent(cls)
        val card = panel(10f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
            setPadding(dp(11f), dp(7f), dp(11f), dp(7f))
        }
        val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        card.addView(titleRow)
        titleRow.addView(heading(cls.label.uppercase(), 14f, accent), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        titleRow.addView(label("NIV. 1", 9f, Palette.DIM, bold = true, mono = true))
        card.addView(label(
            "${unit.maxHp} PV  ·  ARM ${unit.armor}  ·  VISÉE ${unit.aim}  ·  MVT ${unit.mobility}",
            9.5f, Palette.MUTED, bold = true, mono = true
        ))
        val weapon = unit.weapon
        card.addView(label("${weapon.name} — ${weapon.minDamage}-${weapon.maxDamage} DGT · portée ${weapon.range}", 10f, Palette.TEXT).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        unit.ability?.let { ability ->
            card.addView(label("${ability.label} — ${ability.hint}", 10f, Palette.AMBER).apply {
                maxLines = 2
                setLineSpacing(dp(1f).toFloat(), 1.02f)
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
        }
        return card
    }

    private fun buildRosterCard(
        engine: CampaignEngine,
        unit: com.spacetactics.core.campaign.RosterUnit,
        state: CampaignState,
        isExplicitlySelected: Boolean,
        deploymentRank: Int?
    ): View {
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
                if (isExplicitlySelected) "◆ DÉPLOYÉ #$deploymentRank" else "DÉPLOYÉ #$deploymentRank (AUTO)",
                8.5f, Palette.CYAN, bold = true, letterSpacing = 0.03f
            ))
            titleRow.addView(hSpace(5))
        }
        titleRow.addView(label("NIV. ${unit.level}", 11f, color, bold = true, mono = true))
        card.addView(label("${unit.cls.label}  ·  ${unit.kills} élimination(s)", 11f, color, bold = true))
        val nextXp = UnitCatalog.xpForLevel(unit.level + 1)
        card.addView(vSpace(4))
        card.addView(label("XP ${unit.xp} / $nextXp  ·  PV +${(unit.level - 1) * 2}  ·  VISÉE +${(unit.level - 1) * 3}", 10.5f, Palette.MUTED, mono = true))
        card.addView(vSpace(4))
        card.addView(label("Équipé de ${UnitCatalog.playerUnit(unit.cls, 1, unit.name, unit.level, engine.doctrine(), engine.equipmentTier()).weapon.name}", 10f, Palette.DIM).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        card.addView(vSpace(6))
        val selectLabel = when {
            isExplicitlySelected -> "◆ SÉLECTIONNÉ  ·  RETIRER"
            isDeployed -> "DÉPLOYÉ (AUTO)  ·  CHOISIR POUR LA MISSION"
            else -> "SÉLECTIONNER POUR LA MISSION"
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

    // ---------------------------------------------------------------------
    // Briefing et lancement de bataille de campagne
    // ---------------------------------------------------------------------

    private fun showBriefing() {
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
        val back = HudButton(this, "‹ QG", HudButton.Kind.GHOST) { showBase(BaseTab.OPERATIONS) }.apply { tag = "btn_briefing_back" }
        top.addView(back)
        top.addView(hSpace(10))
        top.addView(label(def.chapterTitle.uppercase(), 10.5f, Palette.AMBER, bold = true, letterSpacing = 0.09f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(label("DIFFICULTÉ ${engine.state.difficulty.label.uppercase()}", 10.5f, Palette.MUTED, bold = true, letterSpacing = 0.06f))
        root.addView(vSpace(3))
        root.addView(heading("BRIEFING — ${def.title.uppercase()}", 25f))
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
        li.addView(label("ORDRE DE MISSION", 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.11f))
        li.addView(vSpace(4))
        li.addView(label(def.briefing, 13f, Palette.TEXT).apply { setLineSpacing(dp(2f).toFloat(), 1.1f) })
        li.addView(vSpace(9))
        li.addView(label(
            "CAMPAGNE   ${engine.state.faction.label}\n" +
                "OBJECTIF   ${objectiveDescription(def.objective, MissionGenerator.surviveRoundsFor(request.objective, request.difficulty)).uppercase()}\n" +
                "THÉÂTRE   ${def.biome.label}\n" +
                "ADVERSAIRE   ${def.faction.label}  ·  ${request.enemyCount} hostiles estimés\n" +
                "MENACE   ${def.threatLabel}",
            11f, Palette.MUTED, mono = true
        ).apply { setLineSpacing(dp(2f).toFloat(), 1.08f) })
        li.addView(vSpace(8))
        li.addView(label(tacticalTip(def.objective, engine.state.faction), 11.5f, Palette.AMBER).apply { setLineSpacing(dp(1f).toFloat(), 1.04f) })

        val right = panel(14f, Palette.PANEL_LIGHT, Palette.CYAN_DARK).apply {
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(10f) }
        }
        row.addView(right)
        right.addView(label("ÉQUIPE DE DÉPLOIEMENT", 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.1f))
        right.addView(vSpace(4))
        val squad = engine.buildSquad()
        for (u in squad) {
            val line = "${u.name}  ·  ${u.cls?.label ?: ""} Niv.${u.level}  ·  ${u.maxHp} PV"
            right.addView(label(line, 11f, Palette.TEXT, mono = true).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, dp(1f), 0, dp(1f))
            })
        }
        if (squad.isEmpty()) right.addView(label("Aucun opérateur disponible : recrutez avant de partir.", 11f, Palette.RED, bold = true))
        right.addView(vSpace(7))
        right.addView(label("RÉCOMPENSES", 9.5f, Palette.DIM, bold = true, letterSpacing = 0.09f))
        right.addView(label(formatReward(reward), 12f, Palette.AMBER, bold = true, mono = true))
        if (engine.state.failedAttempts > 0) {
            right.addView(label("Terrain et effectif ennemis ajustés après votre dernier échec.", 10.5f, Palette.AMBER).apply {
                setPadding(0, dp(3f), 0, 0)
                maxLines = 2
            })
        }
        right.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        val launch = HudButton(this, "LANCER LA MISSION", HudButton.Kind.PRIMARY) { launchCampaignBattle() }.apply {
            tag = "btn_launch_mission"
            isEnabled = squad.isNotEmpty()
            minimumHeight = dp(46f)
        }
        right.addView(launch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(vSpace(7))
        val footer = label("La campagne est sauvegardée automatiquement après chaque bataille. La bataille en cours est sauvegardée et reprend au même tour si l'application est fermée. En cas de défaite, l'escouade est conservée pour un nouvel assaut.", 10f, Palette.DIM).apply { gravity = Gravity.CENTER }
        root.addView(footer)
        setScreen(root, AppScreen.BRIEFING)
    }

    private fun tacticalTip(type: ObjectiveType, faction: Faction): String {
        val scout = when (faction) {
            Faction.HUMAN_ARCHIVE -> "l'Éclaireur"
            Faction.VOID_SWARM -> "le Traqueur"
            Faction.CINDER_LEGION -> "le Pillard"
        }
        val marksman = when (faction) {
            Faction.HUMAN_ARCHIVE -> "le Tireur"
            Faction.VOID_SWARM -> "le Cracheur"
            Faction.CINDER_LEGION -> "la Longue-vue"
        }
        val technician = when (faction) {
            Faction.HUMAN_ARCHIVE -> "le Technicien"
            Faction.VOID_SWARM -> "le Tisseur"
            Faction.CINDER_LEGION -> "le Sapeur"
        }
        return when (type) {
            ObjectiveType.ELIMINATE -> "CONSEIL TACTIQUE — Un ennemi sans couvert tombe vite. Flanquez avec $scout, ouvrez le feu avec $marksman, gardez $technician hors de portée. Les barils rouges sont des armes à double tranchant."
            ObjectiveType.SABOTAGE -> "CONSEIL TACTIQUE — Les relais sont destructibles de loin. Un tir raté peut user le couvert adverse ; les grenades détruisent relais et décor. Attention aux explosions en chaîne."
            ObjectiveType.EXTRACTION -> "CONSEIL TACTIQUE — Piratez le terminal en vous plaçant adjacent, puis ramenez tous les survivants dans la zone d'évacuation. Se cacher dans un couloir peut sauver un blessé."
            ObjectiveType.SURVIVE -> "CONSEIL TACTIQUE — Ne cherchez pas l'annihilation : tenez les couverts, utilisez l'Overwatch et le camouflage. Chaque tour survécu vous rapproche de l'extraction."
        }
    }

    /**
     * Construit l'écran de bataille de campagne. Utilisé pour un lancement neuf (squad
     * fournie) comme pour une restauration depuis un instantané (restored non nul : l'état
     * complet, le RNG et l'unité sélectionnée viennent de la sauvegarde, squad est ignorée).
     */
    private fun buildCampaignBattleScreen(
        engine: CampaignEngine,
        def: CampaignMissionDef,
        mission: GeneratedMission,
        squad: List<com.spacetactics.core.model.Unit>,
        restored: BattleSave? = null
    ): BattleScreen = BattleScreen(
        activity = this,
        missionTitle = def.title,
        mission = mission,
        squad = squad,
        doctrine = engine.doctrine(),
        onVictory = { battle ->
            val result = engine.completeMission(battle.reports())
            if (result.success) persistCampaign() else toast(result.message)
            showCampaignReport(true, battle, def)
        },
        onDefeat = { battle ->
            val result = engine.failMission()
            if (result.success) persistCampaign() else toast(result.message)
            showCampaignReport(false, battle, def)
        },
        onAbandon = { showBriefing() },
        restoredState = restored?.battleState,
        restoredRngState = restored?.rngState,
        restoredSelectedUnitId = restored?.selectedUnitId,
        onStateChanged = { saveBattleSnapshot() }
    )

    private fun launchCampaignBattle() {
        val engine = campaign ?: return
        val def = engine.currentMission() ?: return
        val request = engine.missionRequest() ?: return
        val mission = MissionGenerator.generate(request)
        val squad = engine.buildSquad()
        if (squad.isEmpty()) {
            toast("Aucun opérateur disponible.")
            return
        }
        val screen = buildCampaignBattleScreen(engine, def, mission, squad)
        showBattle(
            screen,
            BattleContext(
                kind = BattleKind.CAMPAIGN,
                missionTitle = def.title,
                campaignMissionIndex = engine.state.missionIndex
            )
        )
    }

    private fun showCampaignReport(victory: Boolean, battle: BattleEngine, def: CampaignMissionDef) {
        val data = CampaignReportData(
            victory = victory,
            missionDefIndex = def.index,
            statsText = reportStats(battle, victory)
        )
        activeCampaignReport = data
        renderCampaignReport(data)
    }

    /**
     * Affiche le rapport de mission de campagne à partir de données sérialisables, afin de
     * pouvoir le restaurer après une recréation d'activité ou une mort du processus.
     */
    private fun renderCampaignReport(data: CampaignReportData) {
        val engine = campaign ?: run { showMainMenu(); return }
        val state = engine.state
        val victory = data.victory
        val def = CampaignContent.missionsFor(state.faction).getOrNull(data.missionDefIndex) ?: run {
            showBase(BaseTab.OPERATIONS)
            return
        }
        activeCampaignReport = data
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22f), dp(22f), dp(22f), dp(22f))
            gravity = Gravity.CENTER_VERTICAL
        }
        root.addView(label("RAPPORT DE MISSION  ·  ${def.chapterTitle.uppercase()}", 10.5f, Palette.MUTED, bold = true, letterSpacing = 0.1f))
        root.addView(vSpace(4))
        val title = if (victory && state.completed) "CAMPAGNE ACCOMPLIE" else if (victory) "OBJECTIF REMPLI" else "ESCOUADE REPLIÉE"
        root.addView(heading(title.uppercase(), 34f, if (victory) Palette.GREEN else Palette.RED))
        root.addView(vSpace(3))
        root.addView(label(def.title, 17f, Palette.TEXT, bold = true, condensed = true))
        root.addView(vSpace(10))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val reportPanel = panel(14f, Palette.PANEL, if (victory) Palette.GREEN else Palette.RED).apply {
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f)
        }
        row.addView(reportPanel)
        reportPanel.addView(label(if (victory) "TRANSMISSION DU QG" else "TRANSMISSION DU QG", 9.5f, if (victory) Palette.GREEN else Palette.AMBER, bold = true, letterSpacing = 0.1f))
        reportPanel.addView(vSpace(4))
        reportPanel.addView(label(state.lastReport, 12.5f, Palette.TEXT).apply { setLineSpacing(dp(2f).toFloat(), 1.08f) })
        reportPanel.addView(vSpace(8))
        reportPanel.addView(label(data.statsText, 11f, Palette.MUTED, mono = true).apply { setLineSpacing(dp(2f).toFloat(), 1.05f) })

        val actions = panel(14f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f).apply { marginStart = dp(10f) }
        }
        row.addView(actions)
        actions.addView(label("PROCHAINES ÉTAPES", 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.1f))
        actions.addView(vSpace(5))
        if (victory) {
            val victoryText = if (state.completed) {
                when (state.faction) {
                    Faction.HUMAN_ARCHIVE -> "L'Essaim est vaincu. Votre arche peut enfin éteindre l'alerte rouge."
                    Faction.VOID_SWARM -> "Le Voile a triomphé. La Ruche peut enfin dévorer l'ère du silence."
                    Faction.CINDER_LEGION -> "Le dernier contrat est honoré. La Légion peut enfin brûler ses registres."
                }
            } else {
                "Les ressources sont créditées. Rendez-vous au QG pour développer la base, chercher une technologie ou recruter."
            }
            actions.addView(label(
                victoryText,
                11.5f, Palette.TEXT
            ).apply { setLineSpacing(dp(1f).toFloat(), 1.04f) })
            actions.addView(vSpace(10))
            val cont = HudButton(this, "RETOUR AU QG", HudButton.Kind.PRIMARY) { showBase(BaseTab.OPERATIONS) }.apply { tag = "btn_report_continue" }
            actions.addView(cont, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        } else {
            actions.addView(label("Les pertes de cet assaut sont effacées : l'escouade est reconstituée pour un nouvel essai. Le renseignement ennemi sera plus clair : un hostile de moins et un nouveau terrain.", 11.5f, Palette.TEXT).apply {
                setLineSpacing(dp(1f).toFloat(), 1.04f)
            })
            actions.addView(vSpace(10))
            val retry = HudButton(this, "RÉESSAYER", HudButton.Kind.PRIMARY) { showBriefing() }.apply { tag = "btn_retry_mission" }
            actions.addView(retry, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            actions.addView(vSpace(5))
            val base = HudButton(this, "RETOUR AU QG", HudButton.Kind.SECONDARY) { showBase(BaseTab.OPERATIONS) }.apply { tag = "btn_report_base" }
            actions.addView(base, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        setScreen(root, AppScreen.CAMPAIGN_REPORT)
    }

    private fun reportStats(battle: BattleEngine, victory: Boolean): String {
        val reports = battle.reports()
        return reports.joinToString("\n") { r ->
            val status = if (r.survived) "OK " else "KIA"
            "%-18s %-11s  $status  ${r.kills} ÉLIM.".format(Locale.FRANCE, r.name.take(18), r.cls.label)
        }
    }

    // ---------------------------------------------------------------------
    // Escarmouche paramétrable
    // ---------------------------------------------------------------------

    private fun showSkirmishSetup() {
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
        val back = HudButton(this, "‹ MENU", HudButton.Kind.GHOST) { showMainMenu() }.apply { tag = "btn_skirmish_back" }
        top.addView(back)
        top.addView(hSpace(10))
        top.addView(heading("ESCARMOUCHE", 25f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(label("GÉNÉRATEUR PROCÉDURAL PARAMÉTRABLE", 10f, Palette.MUTED, bold = true, letterSpacing = 0.08f))
        root.addView(vSpace(3))
        root.addView(label("Chaque partie génère une nouvelle carte. Saisissez une graine pour rejouer exactement le même terrain, ou laissez vide pour une nouvelle opération.", 11.5f, Palette.MUTED))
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

        group(colA, "OBJECTIF", ObjectiveType.values().map { it.label }, cfg.objective.ordinal) {
            cfg.objective = ObjectiveType.values()[it]; refreshSummary()
        }
        group(colA, "BIOME", Biome.values().map { it.label }, cfg.biome.ordinal) {
            cfg.biome = Biome.values()[it]; refreshSummary()
        }
        group(colA, "FACTION ENNEMIE", Faction.values().map { it.shortLabel }, cfg.faction.ordinal) {
            cfg.faction = Faction.values()[it]; refreshSummary()
        }
        group(colA, "DENSITÉ ENNEMIE", EnemyDensity.values().map { it.label }, cfg.density.ordinal) {
            cfg.density = EnemyDensity.values()[it]; refreshSummary()
        }

        group(colB, "DIFFICULTÉ", Difficulty.values().map { it.label }, cfg.difficulty.ordinal) {
            cfg.difficulty = Difficulty.values()[it]; refreshSummary()
        }
        val squadOptions = listOf(2, 3, 4)
        group(colB, "ESCOUADE", squadOptions.map { "$it opérateurs" }, squadOptions.indexOf(cfg.squadSize).coerceAtLeast(0)) {
            cfg.squadSize = squadOptions[it]; refreshSummary()
        }
        group(colB, "TAILLE DE CARTE", MapSize.values().map { "${it.label} ${it.width}×${it.height}" }, cfg.mapSize.ordinal) {
            cfg.mapSize = MapSize.values()[it]; refreshSummary()
        }

        grid.addView(vSpace(2))
        val seedRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        grid.addView(seedRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        seedRow.addView(label("GRAINE", 10f, Palette.DIM, bold = true, letterSpacing = 0.09f))
        seedRow.addView(hSpace(8))
        val edit = seedEditText(cfg.seedText, { raw ->
            cfg.seedText = raw.filter { ch -> ch.isDigit() }
            refreshSummary()
        }, "skirmish_seed")
        seedRow.addView(edit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        seedRow.addView(hSpace(6))
        val auto = HudButton(this, "ALÉATOIRE", HudButton.Kind.GHOST) {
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
        summary.addView(label("RÉSUMÉ DE L'OPÉRATION", 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.1f))
        summary.addView(vSpace(5))
        val summaryText = label("", 11f, Palette.TEXT, mono = true).apply { setLineSpacing(dp(2f).toFloat(), 1.06f) }
        summary.addView(summaryText)
        summary.addView(vSpace(6))
        summary.addView(label(
            "Génération garantie : carte connexe, couverts destructibles, zones de déploiement sûres.",
            10f, Palette.MUTED
        ).apply { maxLines = 2 })
        val previewLabel = label("", 10f, Palette.AMBER, bold = true).apply { maxLines = 2 }
        summary.addView(previewLabel)
        summary.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        val launch = HudButton(this, "LANCER L'ESCARMOUCHE", HudButton.Kind.PRIMARY) {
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
                cfg.seedText.isBlank() -> "aléatoire"
                parsedSeed != null -> cfg.seedText
                else -> "aléatoire (graine invalide)"
            }
            summaryText.text = "OBJECTIF   ${cfg.objective.label.uppercase()}\n" +
                "THÉÂTRE   ${cfg.biome.label}\n" +
                "ENNEMIS   ${cfg.faction.label}\n" +
                "PRESSION   ${cfg.difficulty.label}\n" +
                "ESCOUADE   ${cfg.squadSize} opérateurs · MK I\n" +
                "CARTE   ${cfg.mapSize.width}×${cfg.mapSize.height} · ${cfg.mapSize.label}\n" +
                "DENSITÉ   ${cfg.density.label}\n" +
                "GRAINE   $seedLabel"
            // Aperçu purement arithmétique : aucune génération de carte tant que la mission n'est pas lancée.
            // Les compteurs sont indépendants de la graine ; une graine saisie est figée et réutilisée au lancement.
            val preview = MissionGenerator.preview(requestFor(parsedSeed ?: 0L))
            val duration = if (cfg.objective == ObjectiveType.SURVIVE) " · ${preview.surviveRounds} tours" else ""
            val seedNote = if (parsedSeed != null) " · graine ${cfg.seedText}" else " · graine aléatoire au lancement"
            previewLabel.text = "Aperçu : ${preview.enemyCount} hostiles · ${preview.objectiveCount} objectif(s)$duration$seedNote"
        }
        refreshSummary()

        root.addView(vSpace(7))
        root.addView(label("Astuce : les objectifs et la difficulté modifient le nombre d'hostiles. La graine permet de rejouer un terrain précis ou de le partager.", 10f, Palette.DIM))
        setScreen(root, AppScreen.SKIRMISH_SETUP)
    }

    private fun skirmishTitle(request: MissionRequest): String = "Escarmouche · ${request.objective.label}"

    /** Construit l'écran de bataille libre, neuf (squad fournie) ou restauré (restored non nul). */
    private fun buildSkirmishBattleScreen(
        request: MissionRequest,
        mission: GeneratedMission,
        squad: List<com.spacetactics.core.model.Unit>,
        restored: BattleSave? = null
    ): BattleScreen = BattleScreen(
        activity = this,
        missionTitle = skirmishTitle(request),
        mission = mission,
        squad = squad,
        doctrine = SquadBonuses(),
        onVictory = { battle -> showSkirmishReport(true, battle) },
        onDefeat = { battle -> showSkirmishReport(false, battle) },
        onAbandon = { showSkirmishSetup() },
        restoredState = restored?.battleState,
        restoredRngState = restored?.rngState,
        restoredSelectedUnitId = restored?.selectedUnitId,
        onStateChanged = { saveBattleSnapshot() }
    )

    private fun launchSkirmish(request: MissionRequest) {
        val mission = MissionGenerator.generate(request)
        lastSkirmishRequest = request
        val classes = listOf(UnitClass.ASSAULT, UnitClass.MARKSMAN, UnitClass.TECHNICIAN, UnitClass.SCOUT)
        val names = listOf("Sgt. Rook", "Cap. Voss", "Dr. Okafor", "Ombre 7")
        val squad = List(request.squadSize.coerceIn(2, 4)) { i ->
            UnitCatalog.playerUnit(classes[i], i + 1, names[i], level = 1, bonuses = SquadBonuses(), weaponTier = 1)
        }
        val screen = buildSkirmishBattleScreen(request, mission, squad)
        showBattle(
            screen,
            BattleContext(
                kind = BattleKind.SKIRMISH,
                missionTitle = skirmishTitle(request),
                skirmishRequest = request
            )
        )
    }

    // ---------------------------------------------------------------------
    // Point d'entrée de test instrumenté (debug uniquement)
    // ---------------------------------------------------------------------

    /**
     * Réservé aux tests E2E : un extra d'Intent [EXTRA_E2E_SCENARIO] = [E2E_SCENARIO_EXTRACTION]
     * ou [E2E_SCENARIO_COMBAT] ouvre directement une bataille déterministe et réduite, sans
     * toucher au parcours normal (campagne, escarmouche). Ignoré si l'APK n'est pas débogable.
     */
    private fun maybeLaunchE2eScenario() {
        if (!BuildConfig.DEBUG) return
        when (intent?.getStringExtra(EXTRA_E2E_SCENARIO)) {
            E2E_SCENARIO_EXTRACTION -> launchExtractionE2eScenario()
            E2E_SCENARIO_COMBAT -> launchCombatE2eScenario()
        }
    }

    /**
     * Scénario E2E « combat » : carte 8×6 entièrement praticable, objectif ÉLIMINATION.
     * - Sgt. Rook (ASSAULT) en (1,2) et Ombre 7 (SCOUT) en (1,4) ;
     * - un unique hostile Larve du Voile (LARVA, 4 PV en difficulté Recrue) en (4,2),
     *   sans couvert ni ligne de vue bloquée.
     * Avec la graine fixe [E2E_SEED], le premier tir de Sgt. Rook depuis (2,2) touche
     * (jet à 74 % de chances) et infligent au moins 4 dégâts : l'hostile est éliminé et la
     * victoire ÉLIMINATION est déclarée. Le test E2E exerce la sélection d'unité par appui
     * sur le plateau, le déplacement, le bouton TIRER puis le choix de la cible sur le Canvas.
     */
    private fun launchCombatE2eScenario() {
        val width = 8
        val height = 6
        val map = GameMap(
            width = width,
            height = height,
            tiles = MutableList(width * height) { Tile(TileType.FLOOR) },
            biome = Biome.STATION,
            seed = E2E_SEED
        )
        val request = MissionRequest(
            seed = E2E_SEED,
            biome = Biome.STATION,
            objective = ObjectiveType.ELIMINATE,
            difficulty = Difficulty.RECRUIT,
            mapSize = MapSize.SMALL,
            squadSize = 2,
            enemyCount = 1,
            density = EnemyDensity.LOW,
            faction = Faction.VOID_SWARM
        )
        val mission = GeneratedMission(
            request = request,
            map = map,
            playerSpawns = listOf(Pos(1, 2), Pos(1, 4)),
            enemySpawns = listOf(EnemySpawn(archetype = EnemyArchetype.LARVA, pos = Pos(4, 2))),
            objectives = emptyList(),
            extractionZone = emptyList(),
            surviveRounds = 6,
            title = "Combat — scénario E2E",
            briefing = ""
        )
        val squad = listOf(
            UnitCatalog.playerUnit(UnitClass.ASSAULT, 1, "Sgt. Rook", level = 1, bonuses = SquadBonuses(), weaponTier = 1),
            UnitCatalog.playerUnit(UnitClass.SCOUT, 2, "Ombre 7", level = 1, bonuses = SquadBonuses(), weaponTier = 1)
        )
        val screen = BattleScreen(
            activity = this,
            missionTitle = mission.title,
            mission = mission,
            squad = squad,
            doctrine = SquadBonuses(),
            onVictory = { showMainMenu() },
            onDefeat = { showMainMenu() },
            onAbandon = { showMainMenu() }
        )
        // Contexte nul : le scénario E2E n'écrit jamais de sauvegarde de bataille.
        showBattle(screen, null)
    }

    /**
     * Scénario E2E « extraction » : carte 8×6 entièrement praticable, aucun hostile.
     * - Sgt. Rook (ASSAULT) en (2,2), adjacent au terminal (3,2) ;
     * - Ombre 7 (SCOUT) en (1,1), adjacent au relais actif (0,2) ;
     * - zone d'extraction en (1,3), (2,3), (3,3).
     * Permet de pirater le terminal par appui sur la carte, saboter le relais via la tuile
     * contextuelle, puis d'extraire les deux opérateurs en deux tours.
     */
    private fun launchExtractionE2eScenario() {
        val width = 8
        val height = 6
        val map = GameMap(
            width = width,
            height = height,
            tiles = MutableList(width * height) { Tile(TileType.FLOOR) },
            biome = Biome.STATION,
            seed = E2E_SEED
        )
        val request = MissionRequest(
            seed = E2E_SEED,
            biome = Biome.STATION,
            objective = ObjectiveType.EXTRACTION,
            difficulty = Difficulty.RECRUIT,
            mapSize = MapSize.SMALL,
            squadSize = 2,
            enemyCount = 0,
            density = EnemyDensity.LOW,
            faction = Faction.HUMAN_ARCHIVE
        )
        val mission = GeneratedMission(
            request = request,
            map = map,
            playerSpawns = listOf(Pos(2, 2), Pos(1, 1)),
            enemySpawns = emptyList(),
            objectives = listOf(
                Objective(id = 60, kind = ObjectiveKind.TERMINAL, x = 3, y = 2, name = "Terminal E2E"),
                Objective(id = 50, kind = ObjectiveKind.RELAY, x = 0, y = 2, name = "Relais E2E", hp = 10, maxHp = 10)
            ),
            extractionZone = listOf(Pos(1, 3), Pos(2, 3), Pos(3, 3)),
            surviveRounds = 6,
            title = "Extraction — scénario E2E",
            briefing = ""
        )
        val squad = listOf(
            UnitCatalog.playerUnit(UnitClass.ASSAULT, 1, "Sgt. Rook", level = 1, bonuses = SquadBonuses(), weaponTier = 1),
            UnitCatalog.playerUnit(UnitClass.SCOUT, 2, "Ombre 7", level = 1, bonuses = SquadBonuses(), weaponTier = 1)
        )
        val screen = BattleScreen(
            activity = this,
            missionTitle = mission.title,
            mission = mission,
            squad = squad,
            doctrine = SquadBonuses(),
            onVictory = { showMainMenu() },
            onDefeat = { showMainMenu() },
            onAbandon = { showMainMenu() }
        )
        // Contexte nul : le scénario E2E n'écrit jamais de sauvegarde de bataille.
        showBattle(screen, null)
    }

    private fun showSkirmishReport(victory: Boolean, battle: BattleEngine) {
        val data = SkirmishReportData(
            victory = victory,
            request = lastSkirmishRequest,
            reason = battle.state.resultReason.ifBlank {
                if (victory) "Tous les objectifs sont remplis." else "L'escouade a été submergée."
            },
            round = battle.state.round,
            statsText = reportStats(battle, victory)
        )
        activeSkirmishReport = data
        renderSkirmishReport(data)
    }

    /** Affiche le rapport d'escarmouche depuis des données sérialisables (restaurables). */
    private fun renderSkirmishReport(data: SkirmishReportData) {
        val victory = data.victory
        val req = data.request
        lastSkirmishRequest = req
        activeSkirmishReport = data
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22f), dp(22f), dp(22f), dp(22f))
            gravity = Gravity.CENTER_VERTICAL
        }
        root.addView(label("RAPPORT D'ESCARMOUCHE", 10.5f, Palette.MUTED, bold = true, letterSpacing = 0.1f))
        root.addView(vSpace(4))
        root.addView(heading(if (victory) "VICTOIRE" else "DÉFAITE", 34f, if (victory) Palette.GREEN else Palette.RED))
        root.addView(vSpace(3))
        root.addView(label(
            listOfNotNull(req?.objective?.label, req?.biome?.label, req?.faction?.label, req?.difficulty?.label).joinToString("  ·  "),
            13f, Palette.TEXT, bold = true, condensed = true
        ))
        root.addView(vSpace(10))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(row)
        val reportPanel = panel(14f, Palette.PANEL, if (victory) Palette.GREEN else Palette.RED).apply {
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f)
        }
        row.addView(reportPanel)
        reportPanel.addView(label(if (victory) "OBJECTIF REMPLI" else "ESSAI À REPRENDRE", 9.5f, if (victory) Palette.GREEN else Palette.AMBER, bold = true, letterSpacing = 0.1f))
        reportPanel.addView(vSpace(4))
        reportPanel.addView(label(data.reason, 12.5f, Palette.TEXT))
        reportPanel.addView(vSpace(5))
        reportPanel.addView(label("Tour ${data.round}  ·  Graine ${req?.seed ?: "—"}", 11f, Palette.AMBER, bold = true, mono = true))
        reportPanel.addView(vSpace(8))
        reportPanel.addView(label(data.statsText, 11f, Palette.MUTED, mono = true).apply { setLineSpacing(dp(2f).toFloat(), 1.05f) })

        val actions = panel(14f, Palette.PANEL_LIGHT, Palette.BORDER).apply {
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f).apply { marginStart = dp(10f) }
        }
        row.addView(actions)
        actions.addView(label("REJOUER", 9.5f, Palette.CYAN, bold = true, letterSpacing = 0.1f))
        actions.addView(vSpace(5))
        val again = HudButton(this, "REJOUER (MÊME GRAINE)", HudButton.Kind.PRIMARY) {
            req?.let { launchSkirmish(it) }
        }.apply {
            tag = "btn_skirmish_again"
            isEnabled = req != null
        }
        actions.addView(again, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        actions.addView(vSpace(5))
        val modify = HudButton(this, "NOUVELLE ESCARMOUCHE", HudButton.Kind.SECONDARY) {
            skirmishConfig.seedText = ""
            showSkirmishSetup()
        }.apply { tag = "btn_skirmish_setup" }
        actions.addView(modify, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        actions.addView(vSpace(5))
        val menu = HudButton(this, "MENU PRINCIPAL", HudButton.Kind.GHOST) { showMainMenu() }.apply { tag = "btn_skirmish_menu" }
        actions.addView(menu, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setScreen(root, AppScreen.SKIRMISH_REPORT)
    }

    // ---------------------------------------------------------------------
    // Formatage
    // ---------------------------------------------------------------------

    private fun formatCost(cost: Resources): String {
        val parts = mutableListOf<String>()
        if (cost.credits > 0) parts += "${cost.credits} CR"
        if (cost.alloys > 0) parts += "${cost.alloys} AL"
        if (cost.xenon > 0) parts += "${cost.xenon} XE"
        if (cost.science > 0) parts += "${cost.science} SC"
        return if (parts.isEmpty()) "Gratuit" else parts.joinToString(" · ")
    }

    private fun formatReward(reward: Resources): String =
        "+${reward.credits} CR  ·  +${reward.alloys} AL  ·  +${reward.xenon} XE  ·  +${reward.science} SC"

    companion object {
        /** Extra d'Intent réservé aux tests instrumentés (voir [maybeLaunchE2eScenario]). */
        const val EXTRA_E2E_SCENARIO = "e2e_scenario"
        const val E2E_SCENARIO_EXTRACTION = "extraction"
        const val E2E_SCENARIO_COMBAT = "combat"
        private const val E2E_SEED = 4L

        // Clés de l'état d'instance (onSaveInstanceState / onCreate).
        private const val KEY_SCREEN = "w5b_screen"
        private const val KEY_BASE_TAB = "w5b_base_tab"
        private const val KEY_SETUP_FACTION = "w5b_setup_faction"
        private const val KEY_SETUP_DIFFICULTY = "w5b_setup_difficulty"
        private const val KEY_SETUP_SEED = "w5b_setup_seed"
        private const val KEY_SK_OBJECTIVE = "w5b_sk_objective"
        private const val KEY_SK_BIOME = "w5b_sk_biome"
        private const val KEY_SK_FACTION = "w5b_sk_faction"
        private const val KEY_SK_DIFFICULTY = "w5b_sk_difficulty"
        private const val KEY_SK_SQUAD_SIZE = "w5b_sk_squad_size"
        private const val KEY_SK_MAP_SIZE = "w5b_sk_map_size"
        private const val KEY_SK_DENSITY = "w5b_sk_density"
        private const val KEY_SK_SEED = "w5b_sk_seed"
        private const val KEY_CAMPAIGN_REPORT_PRESENT = "w5b_cr_present"
        private const val KEY_CAMPAIGN_REPORT_VICTORY = "w5b_cr_victory"
        private const val KEY_CAMPAIGN_REPORT_DEF = "w5b_cr_def"
        private const val KEY_CAMPAIGN_REPORT_STATS = "w5b_cr_stats"
        private const val KEY_SK_REPORT_PRESENT = "w5b_sr_present"
        private const val KEY_SK_REPORT_VICTORY = "w5b_sr_victory"
        private const val KEY_SK_REPORT_REQUEST = "w5b_sr_req"
        private const val KEY_SK_REPORT_REASON = "w5b_sr_reason"
        private const val KEY_SK_REPORT_ROUND = "w5b_sr_round"
        private const val KEY_SK_REPORT_STATS = "w5b_sr_stats"
    }
}
