package com.spacetactics.app

import android.graphics.Color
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
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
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
import com.spacetactics.app.ui.screens.*
import com.spacetactics.app.ui.HudButton
import com.spacetactics.app.ui.Palette
import com.spacetactics.app.ui.StarfieldView
import com.spacetactics.app.ui.dp
import com.spacetactics.app.ui.heading
import com.spacetactics.app.ui.label
import com.spacetactics.app.ui.panel
import com.spacetactics.app.ui.roundedBg
import com.spacetactics.app.ui.vSpace
import com.spacetactics.core.battle.BattleEngine
import com.spacetactics.core.campaign.CampaignActionResult
import com.spacetactics.core.campaign.CampaignEngine
import com.spacetactics.core.campaign.CampaignMissionDef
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

class MainActivity : ComponentActivity() {
    internal lateinit var store: CampaignStore
    internal lateinit var battleStore: BattleStore
    internal var campaign: CampaignEngine? = null
    internal var skirmishConfig = SkirmishConfig()
    internal var lastSkirmishRequest: MissionRequest? = null
    internal var activeBattle: BattleScreen? = null
    internal var activeBattleContext: BattleContext? = null
    internal var currentBaseTab = BaseTab.OPERATIONS
    internal var currentScreen = AppScreen.MENU
    internal var campaignSetupFaction = Faction.HUMAN_ARCHIVE
    internal var campaignSetupDifficulty = Difficulty.VETERAN
    internal var campaignSetupSeed = ""
    internal var activeCampaignReport: CampaignReportData? = null
    internal var activeSkirmishReport: SkirmishReportData? = null

    internal lateinit var screenHost: FrameLayout
    internal lateinit var overlayHost: FrameLayout

    internal enum class BaseTab(@StringRes val labelRes: Int, val tag: String) {
        OPERATIONS(R.string.app_tab_operations, "tab_operations"),
        BASE(R.string.app_tab_base, "tab_base"),
        RESEARCH(R.string.app_tab_research, "tab_research"),
        SQUAD(R.string.app_tab_squad, "tab_squad")
    }

    /** Écrans plein cadre mémorisés dans l'état d'instance (rotation, mort du processus). */
    internal enum class AppScreen {
        MENU, GUIDE, CAMPAIGN_SETUP, BASE, BRIEFING, BATTLE, CAMPAIGN_REPORT, SKIRMISH_SETUP, SKIRMISH_REPORT
    }

    /**
     * Contexte d'une bataille active, nécessaire pour reconstruire un instantané complet :
     * origine (campagne ou escarmouche), titre, mission de campagne ou requête d'escarmouche.
     * `null` pour les scénarios E2E : aucune sauvegarde n'est écrite ni restaurée.
     */
    internal data class BattleContext(
        val kind: BattleKind,
        val missionTitle: String,
        val campaignMissionIndex: Int? = null,
        val skirmishRequest: MissionRequest? = null
    )

    internal data class CampaignReportData(
        val victory: Boolean,
        val missionDefIndex: Int,
        val statsText: String
    )

    internal data class SkirmishReportData(
        val victory: Boolean,
        val request: MissionRequest?,
        val reason: String,
        val round: Int,
        val statsText: String
    )

    internal data class SkirmishConfig(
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

    internal fun hideSystemBars() {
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
    internal fun setScreen(view: View, screen: AppScreen) {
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

    internal fun showBattle(screen: BattleScreen, context: BattleContext?) {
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

    internal fun persistCampaign() {
        campaign?.let { store.save(it.state) }
    }

    // ---------------------------------------------------------------------
    // Persistance de la bataille en cours
    // ---------------------------------------------------------------------

    /** Écrit un instantané complet de la bataille active ; sans contexte (E2E) ne fait rien. */
    internal fun saveBattleSnapshot(): Boolean {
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
    internal fun restoreBattleFromSave(): Boolean {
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
                    toast(getString(R.string.app_bataille_en_cours_restauree))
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
                    toast(getString(R.string.app_bataille_en_cours_restauree))
                    true
                }
            }
        }
    }

    internal fun hasE2eScenario(): Boolean =
        BuildConfig.DEBUG && !intent?.getStringExtra(EXTRA_E2E_SCENARIO).isNullOrBlank()

    /**
     * Restaure l'écran et les données d'instance (rotation ou mort du processus), ou la
     * bataille en cours. Retourne true si un écran a été restauré, false pour laisser
     * l'appelant afficher le menu principal.
     */
    internal fun restoreInstanceOrBattle(savedInstanceState: Bundle?): Boolean {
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

    internal fun fallbackAfterBattleRestoreFailure(): Boolean {
        val engine = campaign
        if (engine == null) return false
        if (engine.currentMission() != null) showBriefing() else showBase(BaseTab.OPERATIONS)
        return true
    }

    internal fun restoreUiState(outState: Bundle) {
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

    internal fun putMissionRequest(outState: Bundle, prefix: String, request: MissionRequest) {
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

    internal fun readMissionRequest(outState: Bundle, prefix: String): MissionRequest? {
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

    internal fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    internal fun confirmDialog(title: String, message: String, confirmLabel: String, onConfirm: () -> Unit) {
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
        val cancel = HudButton(this, getString(R.string.common_cancel), HudButton.Kind.SECONDARY) { overlayHost.removeView(scrim) }
        val ok = HudButton(this, confirmLabel, HudButton.Kind.DANGER) {
            overlayHost.removeView(scrim)
            onConfirm()
        }
        row.addView(cancel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) })
        row.addView(ok, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    internal fun seedEditText(initial: String, onChange: (String) -> Unit, tag: String): EditText =
        EditText(this).apply {
            setText(initial)
            hint = getString(R.string.common_auto_hint)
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

    internal fun factionAccent(faction: Faction): Int = when (faction) {
        Faction.HUMAN_ARCHIVE -> Palette.CYAN
        Faction.VOID_SWARM -> Color.rgb(235, 105, 170)
        Faction.CINDER_LEGION -> Palette.AMBER
    }

    // ---------------------------------------------------------------------
    // QG : navigation et barre de ressources
    // ---------------------------------------------------------------------

    internal fun runCampaignAction(tab: BaseTab, action: () -> CampaignActionResult) {
        val result = action()
        if (result.success) persistCampaign()
        toast(result.message)
        showBase(tab)
    }

    internal fun scrollContainer(): Pair<ScrollView, LinearLayout> {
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
    // Formatage partagé par les écrans
    // ---------------------------------------------------------------------

    internal fun objectiveDescription(type: ObjectiveType, surviveRounds: Int): String = when (type) {
        ObjectiveType.ELIMINATE -> getString(R.string.app_eliminer_tous_les_hostiles)
        ObjectiveType.SABOTAGE -> getString(R.string.app_detruire_tous_les_relais)
        ObjectiveType.EXTRACTION -> getString(R.string.app_pirater_le_terminal_puis_extraire_toute_l)
        ObjectiveType.SURVIVE -> getString(R.string.app_objective_survive, surviveRounds)
    }

    internal fun missingResourcesText(resources: Resources, cost: Resources): String {
        val missing = mutableListOf<String>()
        if (cost.credits > resources.credits) missing += getString(R.string.app_missing_credits, cost.credits - resources.credits)
        if (cost.alloys > resources.alloys) missing += getString(R.string.app_missing_alloys, cost.alloys - resources.alloys)
        if (cost.xenon > resources.xenon) missing += getString(R.string.app_missing_xenon, cost.xenon - resources.xenon)
        if (cost.science > resources.science) missing += getString(R.string.app_missing_science, cost.science - resources.science)
        return missing.joinToString(" · ")
    }

    // ---------------------------------------------------------------------
    // Briefing et lancement de bataille de campagne
    // ---------------------------------------------------------------------

    /**
     * Construit l'écran de bataille de campagne. Utilisé pour un lancement neuf (squad
     * fournie) comme pour une restauration depuis un instantané (restored non nul : l'état
     * complet, le RNG et l'unité sélectionnée viennent de la sauvegarde, squad est ignorée).
     */
    internal fun buildCampaignBattleScreen(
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

    internal fun launchCampaignBattle() {
        val engine = campaign ?: return
        val def = engine.currentMission() ?: return
        val request = engine.missionRequest() ?: return
        val mission = MissionGenerator.generate(request)
        val squad = engine.buildSquad()
        if (squad.isEmpty()) {
            toast(getString(R.string.app_aucun_operateur_disponible))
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

    /**
     * Affiche le rapport de mission de campagne à partir de données sérialisables, afin de
     * pouvoir le restaurer après une recréation d'activité ou une mort du processus.
     */

    internal fun reportStats(battle: BattleEngine, victory: Boolean): String {
        val reports = battle.reports()
        return reports.joinToString("\n") { r ->
            val status = if (r.survived) getString(R.string.app_ok) else getString(R.string.common_kia)
            getString(R.string.app_report_line, r.name.take(18), r.cls.label, status, r.kills)
        }
    }

    // ---------------------------------------------------------------------
    // Escarmouche paramétrable
    // ---------------------------------------------------------------------

    internal fun skirmishTitle(request: MissionRequest): String = getString(R.string.app_skirmish_title, request.objective.label)

    /** Construit l'écran de bataille libre, neuf (squad fournie) ou restauré (restored non nul). */
    internal fun buildSkirmishBattleScreen(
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

    internal fun launchSkirmish(request: MissionRequest) {
        val mission = MissionGenerator.generate(request)
        lastSkirmishRequest = request
        val classes = listOf(UnitClass.ASSAULT, UnitClass.MARKSMAN, UnitClass.TECHNICIAN, UnitClass.SCOUT)
        val names = listOf(getString(R.string.app_sgt_rook), getString(R.string.app_cap_voss), getString(R.string.app_dr_okafor), getString(R.string.app_ombre_7))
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
    internal fun maybeLaunchE2eScenario() {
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
    internal fun launchCombatE2eScenario() {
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
            title = getString(R.string.app_combat_scenario_e2e),
            briefing = ""
        )
        val squad = listOf(
            UnitCatalog.playerUnit(UnitClass.ASSAULT, 1, getString(R.string.app_sgt_rook), level = 1, bonuses = SquadBonuses(), weaponTier = 1),
            UnitCatalog.playerUnit(UnitClass.SCOUT, 2, getString(R.string.app_ombre_7), level = 1, bonuses = SquadBonuses(), weaponTier = 1)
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
    internal fun launchExtractionE2eScenario() {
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
                Objective(id = 60, kind = ObjectiveKind.TERMINAL, x = 3, y = 2, name = getString(R.string.app_terminal_e2e)),
                Objective(id = 50, kind = ObjectiveKind.RELAY, x = 0, y = 2, name = getString(R.string.app_relais_e2e), hp = 10, maxHp = 10)
            ),
            extractionZone = listOf(Pos(1, 3), Pos(2, 3), Pos(3, 3)),
            surviveRounds = 6,
            title = getString(R.string.app_extraction_scenario_e2e),
            briefing = ""
        )
        val squad = listOf(
            UnitCatalog.playerUnit(UnitClass.ASSAULT, 1, getString(R.string.app_sgt_rook), level = 1, bonuses = SquadBonuses(), weaponTier = 1),
            UnitCatalog.playerUnit(UnitClass.SCOUT, 2, getString(R.string.app_ombre_7), level = 1, bonuses = SquadBonuses(), weaponTier = 1)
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

    /** Affiche le rapport d'escarmouche depuis des données sérialisables (restaurables). */

    // ---------------------------------------------------------------------
    // Formatage
    // ---------------------------------------------------------------------

    internal fun formatCost(cost: Resources): String {
        val parts = mutableListOf<String>()
        if (cost.credits > 0) parts += getString(R.string.app_cost_credits, cost.credits)
        if (cost.alloys > 0) parts += getString(R.string.app_cost_alloys, cost.alloys)
        if (cost.xenon > 0) parts += getString(R.string.app_cost_xenon, cost.xenon)
        if (cost.science > 0) parts += getString(R.string.app_cost_science, cost.science)
        return if (parts.isEmpty()) getString(R.string.common_free) else parts.joinToString(" · ")
    }

    internal fun formatReward(reward: Resources): String =
        getString(R.string.app_reward, reward.credits, reward.alloys, reward.xenon, reward.science)

    // ---------------------------------------------------------------------
    // Navigation : délégation aux écrans dédiés
    // ---------------------------------------------------------------------

    internal fun showMainMenu() = MainMenuScreen(this).show()

    internal fun showGuide() = GuideScreen(this).show()

    internal fun showCampaignSetup() = CampaignSetupScreen(this).show()

    internal fun showBase(tab: BaseTab) = BaseHqScreen(this).show(tab)

    internal fun showBriefing() = BriefingScreen(this).show()

    internal fun showSkirmishSetup() = SkirmishSetupScreen(this).show()

    internal fun showCampaignReport(victory: Boolean, battle: BattleEngine, def: CampaignMissionDef) =
        CampaignReportScreen(this).show(victory, battle, def)

    internal fun renderCampaignReport(data: CampaignReportData) =
        CampaignReportScreen(this).render(data)

    internal fun showSkirmishReport(victory: Boolean, battle: BattleEngine) =
        SkirmishReportScreen(this).show(victory, battle)

    internal fun renderSkirmishReport(data: SkirmishReportData) =
        SkirmishReportScreen(this).render(data)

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
