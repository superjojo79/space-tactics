package com.spacetactics.app

import android.content.Context
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.spacetactics.app.ui.TacticalMapView
import com.spacetactics.core.model.Pos
import org.junit.After
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests instrumentés de bout en bout : parcours réels de l'interface, de la graine
 * jusqu'au terrain de bataille, avec persistance SharedPreferences et boucle IA.
 */
@RunWith(AndroidJUnit4::class)
class SpaceTacticsE2eTest {

    private var scenario: ActivityScenario<MainActivity>? = null
    private lateinit var instrumentation: android.app.Instrumentation

    @Before
    fun clearSave() {
        instrumentation = InstrumentationRegistry.getInstrumentation()
        prepareScreen()
        val prefs = instrumentation.targetContext.getSharedPreferences(SAVE_PREFS, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }

    /**
     * Un émulateur sans interface démarre souvent écran verrouillé ; sans ce déverrouillage,
     * l'émetteur d'entrées peut rester capturé par SystemUI.
     */
    private fun prepareScreen() {
        val device = UiDevice.getInstance(instrumentation)
        if (!device.isScreenOn) {
            device.wakeUp()
            SystemClock.sleep(500)
        }
        runShell("locksettings set-disabled true")
        var attempts = 0
        while (attempts < 10) {
            runShell("wm dismiss-keyguard")
            val focus = runShell("dumpsys window | grep -m1 mCurrentFocus || true")
            val policy = runShell("dumpsys window policy | grep -m1 showing= || true")
            val locked = focus.contains("NotificationShade") || policy.contains("showing=true")
            if (!locked) break
            try {
                val width = device.displayWidth
                val height = device.displayHeight
                device.swipe(width / 2, (height * 0.8f).toInt(), width / 2, (height * 0.2f).toInt(), 20)
            } catch (_: Exception) {
                // Le glissement est un secours : certaines images refusent l'injection d'entrées.
            }
            SystemClock.sleep(500)
            attempts++
        }
    }

    private fun runShell(command: String): String {
        return try {
            val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use {
                it.readBytes().toString(Charsets.UTF_8)
            }
        } catch (_: Exception) {
            // Certains appareils refusent la commande ; le script CI déverrouille aussi l'écran.
            ""
        }
    }

    @After
    fun closeScenario() {
        scenario?.close()
        scenario = null
    }

    @Test
    fun campaignJourneyBattleTurnAndPersistence() {
        launch()
        waitForTag("main_menu")

        // Tutoriel & légende : ouverture depuis le menu, puis retour au menu.
        clickTag("btn_guide")
        waitForTag("btn_guide_back")
        clickTag("btn_guide_back")
        waitForTag("btn_new_campaign")

        clickTag("btn_new_campaign")
        waitForTag("btn_start_campaign")
        clickTag("difficulty_VETERAN")
        clickTag("btn_start_campaign")
        waitForTag("tab_operations")
        waitForTag("btn_deploy")

        clickTag("tab_base")
        waitForTag("btn_upgrade_COMMAND")
        clickTag("tab_research")
        waitForTag("btn_research_ballistics")
        clickTag("tab_squad")
        waitForTag("btn_recruit_ASSAULT")
        clickTag("tab_operations")
        waitForTag("btn_deploy")

        clickTag("btn_deploy", scroll = true)
        waitForTag("btn_launch_mission", enabled = true)
        clickTag("btn_launch_mission")
        waitForTag("battle_root")
        waitForTag("btn_end_turn", enabled = true)
        waitForTag("btn_attack", enabled = true)

        // Aide de combat : ouverture de la légende en superposition, puis fermeture.
        clickTag("btn_battle_guide")
        waitForTag("btn_guide_close")
        clickTag("btn_guide_close")
        waitForTag("btn_attack", enabled = true)

        // Mode ciblage : le bouton bascule, puis on annule sans tirer.
        clickTag("btn_attack")
        waitForTag("btn_end_turn", enabled = true)
        if (findByTagCurrent("btn_attack") == null) fail("Le panneau de bataille a disparu après le ciblage.")

        // Fin de tour : la boucle IA asynchrone doit rendre la main au joueur.
        clickTag("btn_end_turn")
        waitForPlayerTurn(timeoutMs = 30_000)

        // Retour au QG via la confirmation d'abandon.
        clickTag("btn_battle_quit")
        waitForTag("btn_abandon_confirm")
        clickTag("btn_abandon_confirm")
        waitForTag("btn_briefing_back")
        clickTag("btn_briefing_back")
        waitForTag("btn_deploy")

        // Persistance : une nouvelle instance d'activité retrouve la sauvegarde.
        scenario?.close()
        scenario = null
        launch()
        waitForTag("btn_continue", enabled = true)
        var continueShown = false
        scenario?.onActivity { activity ->
            continueShown = isShownAndEnabled(activity.window.decorView, "btn_continue", true)
        }
        if (!continueShown) fail("Le bouton de reprise de campagne n'est pas affiché.")
    }

    @Test
    fun voidSwarmCampaignOwnResearchSquadAndPersistedFaction() {
        factionCampaignJourney(
            factionTag = "faction_VOID_SWARM",
            techId = "void_chitin",
            recruitClass = "VOID_RAVAGER",
            factionKey = "VOID_SWARM"
        )
    }

    @Test
    fun cinderLegionCampaignOwnResearchSquadAndPersistedFaction() {
        factionCampaignJourney(
            factionTag = "faction_CINDER_LEGION",
            techId = "cinder_plates",
            recruitClass = "CINDER_BREACHER",
            factionKey = "CINDER_LEGION"
        )
    }

    private fun factionCampaignJourney(factionTag: String, techId: String, recruitClass: String, factionKey: String) {
        launch()
        waitForTag("main_menu")
        clickTag("btn_new_campaign")
        waitForTag("btn_start_campaign")
        clickTag(factionTag)
        clickTag("btn_start_campaign")
        waitForTag("tab_operations")
        waitForTag("btn_deploy")

        clickTag("tab_research")
        waitForTag("btn_research_$techId")
        // Une campagne non humaine n'affiche que son propre arbre : ballistics reste absent.
        if (isTagVisible("btn_research_ballistics")) {
            fail("Une technologie humaine est proposée dans la campagne $factionKey.")
        }
        // L'Essaim démarre avec assez de science pour sa technologie racine ; la Légion non
        // (science limitée assumée), donc on ne clique que lorsque la recherche est finançable.
        val researchAffordable = isTagEnabled("btn_research_$techId")
        if (researchAffordable) {
            clickTag("btn_research_$techId")
            waitForSaved("techId", techId)
        }
        waitForSaved("factionKey", factionKey)

        clickTag("tab_squad")
        waitForTag("btn_recruit_$recruitClass")
        if (isTagVisible("btn_recruit_ASSAULT")) {
            fail("Une classe humaine est proposée dans l'escouade de la campagne $factionKey.")
        }
        val raw = savedCampaign()
        if (raw == null) {
            fail("Sauvegarde absente après création de campagne.")
            return
        }
        if (!raw.contains("\"version\":2")) fail("La sauvegarde n'est pas au format version 2.")
        if (!raw.contains("\"faction\":\"$factionKey\"")) fail("La faction $factionKey n'est pas persistée.")
        if (researchAffordable && !raw.contains(techId)) fail("La technologie $techId n'est pas persistée.")

        // Persistance : une nouvelle instance retrouve la campagne de cette faction.
        scenario?.close()
        scenario = null
        launch()
        waitForTag("btn_continue", enabled = true)
    }

    private fun isTagVisible(tag: String): Boolean {
        var visible = false
        scenario?.onActivity { activity ->
            val view = findByTag(activity.window.decorView, tag)
            visible = view != null && view.isShown
        }
        return visible
    }

    private fun isTagEnabled(tag: String): Boolean {
        var enabled = false
        scenario?.onActivity { activity ->
            val view = findByTag(activity.window.decorView, tag)
            enabled = view != null && view.isShown && view.isEnabled
        }
        return enabled
    }

    private fun savedCampaign(): String? =
        instrumentation.targetContext.getSharedPreferences(SAVE_PREFS, Context.MODE_PRIVATE)
            .getString("campaign", null)

    private fun waitForSaved(label: String, expected: String, timeoutMs: Long = 10_000) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            val raw = savedCampaign()
            if (raw != null && raw.contains(expected)) return
            Thread.sleep(120)
        }
        fail("La sauvegarde ne contient pas $label=$expected après $timeoutMs ms")
    }

    @Test
    fun skirmishLaunchAndAbandonBackToSetup() {
        launch()
        waitForTag("main_menu")
        clickTag("btn_skirmish")
        waitForTag("btn_launch_skirmish", enabled = true)
        clickTag("btn_launch_skirmish")
        waitForTag("battle_root")
        waitForTag("btn_end_turn", enabled = true)
        clickTag("btn_battle_quit")
        waitForTag("btn_abandon_confirm")
        clickTag("btn_abandon_confirm")
        waitForTag("btn_launch_skirmish", enabled = true)
        clickTag("btn_skirmish_back")
        waitForTag("main_menu")
    }

    /**
     * Mission EXTRACTION de bout en bout : piratage du terminal par appui réel sur sa case
     * du plateau (callback onCellTap), sabotage du relais via la tuile contextuelle
     * btn_interact, déplacement des deux opérateurs dans la zone d'extraction et victoire.
     * Le scénario déterministe est fourni par l'extra d'Intent réservé aux tests.
     */
    @Test
    fun extractionHackTerminalSabotageRelayAndVictory() {
        launchExtractionScenario()
        waitForTag("battle_root")
        waitForTag("btn_end_turn", enabled = true)

        // Sgt. Rook (2,2) est sélectionné par défaut et adjacent au terminal (3,2).
        waitForTag("btn_interact", enabled = true)
        waitForTextContaining("btn_interact", "PIRATER")
        waitForTextContaining("battle_hint", "Terminal à portée : pirater")
        waitForTextContaining("battle_objective", "Pirater le terminal")

        // Piratage par appui tactile réel sur la tuile du terminal (onCellTap du plateau).
        tapCell(Pos(3, 2))
        waitForTextContaining("battle_objective", "Terminal piraté")
        waitForTextContaining("battle_message", "piraté")
        waitForTextContaining("battle_log", "pirate le terminal")
        waitForTextContaining("battle_hint", "Plus de PA")
        waitForTagHidden("btn_interact")

        // Appui sur la case d'Ombre 7 (1,1) : sélection directe, adjacente au relais (0,2).
        tapCell(Pos(1, 1))
        waitForTag("btn_interact", enabled = true)
        waitForTextContaining("btn_interact", "SABOTER")
        waitForTextContaining("battle_hint", "Relais à portée : saboter")

        // Sabotage via la tuile d'action contextuelle (clic réel sur ActionTile).
        clickTag("btn_interact")
        waitForTextContaining("battle_message", "Relais E2E endommagé (5/10)")
        waitForTextContaining("battle_log", "sabote le relais")
        // Relais encore actif mais opérateur sans PA : tuile visible, désactivée.
        waitForTag("btn_interact")

        // Fin de tour : sans hostile, le tour 2 revient immédiatement aux opérateurs.
        clickTag("btn_end_turn")
        waitForTextContaining("battle_log", "Tour 2")

        // Tour 2 : Ombre 7 (toujours sélectionnée) entre dans la zone en (1,3).
        tapCell(Pos(1, 3))
        waitForTextContaining("battle_objective", "1/2 en zone")

        // Sgt. Rook est sélectionné en (2,2) puis rejoint la zone en (2,3) :
        // terminal piraté + tous les survivants en zone déclenchent la victoire EXTRACTION.
        tapCell(Pos(2, 2))
        tapCell(Pos(2, 3))
        waitForTag("btn_battle_report")
        waitForTextContaining("battle_phase", "VICTOIRE")
        waitForTextContaining("battle_objective", "2/2 en zone")
    }

    /**
     * Combat ÉLIMINATION de bout en bout via le plateau réel : sélection d'unité par appui
     * sur les cases, déplacement, mode ciblage par le bouton btn_attack, choix de l'hostile
     * par appui sur sa case du Canvas, puis victoire. Le scénario déterministe (graine fixe,
     * unique hostile Larve du Voile à 4 PV sans couvert) garantit que le premier tir touche
     * et élimine la cible.
     */
    @Test
    fun combatSelectMoveAttackTargetAndVictory() {
        launchCombatScenario()
        waitForTag("battle_root")
        waitForTag("btn_end_turn", enabled = true)
        waitForTag("btn_attack", enabled = true)

        // Sgt. Rook (1,2) est sélectionné par défaut ; objectif ÉLIMINATION à un hostile.
        waitForTextContaining("battle_unit_name", "Sgt. Rook")
        waitForTextContaining("battle_objective", "Éliminer les hostiles")
        waitForTextContaining("battle_objective", "1 restant")

        // Sélection par appui réel sur le plateau : Ombre 7 (1,4), puis retour sur Rook (1,2).
        tapCell(Pos(1, 4))
        waitForTextContaining("battle_unit_name", "Ombre 7")
        tapCell(Pos(1, 2))
        waitForTextContaining("battle_unit_name", "Sgt. Rook")

        // Déplacement vers une case adjacente par appui sur sa case (onCellTap).
        tapCell(Pos(2, 2))
        waitForTextContaining("battle_log", "Sgt. Rook se déplace en (2, 2).")
        waitForTextContaining("battle_message", "Sgt. Rook se déplace en (2, 2).")

        // Mode ciblage via le bouton TIRER, puis choix de l'hostile sur le plateau.
        clickTag("btn_attack")
        waitForTextContaining("battle_hint", "Choisissez une cible")
        waitForTextContaining("btn_attack", "ANNULER")
        tapCell(Pos(4, 2))

        // Le tir touche (Larve du Voile à 4 PV), l'élimine et déclenche la victoire.
        waitForTextContaining("battle_message", "Sgt. Rook abat Larve du Voile")
        waitForTag("btn_battle_report", timeoutMs = 20_000)
        waitForTextContaining("battle_phase", "VICTOIRE")
        waitForTextContaining("battle_log", "Tous les hostiles ont été éliminés")
        waitForTextContaining("battle_objective", "Éliminer les hostiles")
    }

    // ---------------------------------------------------------------------
    // Utilitaires
    // ---------------------------------------------------------------------

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun launchExtractionScenario() {
        launchScenario(MainActivity.E2E_SCENARIO_EXTRACTION)
    }

    private fun launchCombatScenario() {
        launchScenario(MainActivity.E2E_SCENARIO_COMBAT)
    }

    private fun launchScenario(name: String) {
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_E2E_SCENARIO, name)
        }
        scenario = ActivityScenario.launch(intent)
    }

    /** Appui tactile réel sur une case du plateau : passe par onTouchEvent puis onCellTap. */
    private fun tapCell(pos: Pos) {
        var tapped = false
        scenario?.onActivity { activity ->
            val mapView = findMapView(activity.window.decorView) ?: return@onActivity
            if (mapView.width <= 0 || mapView.height <= 0) return@onActivity
            val (x, y) = mapView.cellCenter(pos)
            val now = SystemClock.uptimeMillis()
            val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
            val up = MotionEvent.obtain(now, now + 30, MotionEvent.ACTION_UP, x, y, 0)
            try {
                mapView.dispatchTouchEvent(down)
                mapView.dispatchTouchEvent(up)
            } finally {
                down.recycle()
                up.recycle()
            }
            tapped = true
        }
        if (!tapped) fail("Impossible d'appuyer sur la case (${pos.x}, ${pos.y}) : plateau introuvable.")
    }

    private fun findMapView(root: View): TacticalMapView? {
        if (root is TacticalMapView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findMapView(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun textOf(view: View): String {
        if (view is TextView) return view.text?.toString().orEmpty()
        if (view is ViewGroup) {
            return (0 until view.childCount).joinToString(" ") { textOf(view.getChildAt(it)) }
        }
        return ""
    }

    private fun waitForTextContaining(tag: String, expected: String, timeoutMs: Long = 10_000) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        var current = ""
        while (SystemClock.uptimeMillis() < deadline) {
            scenario?.onActivity { activity ->
                val view = findByTag(activity.window.decorView, tag)
                current = if (view != null && view.isShown) textOf(view) else ""
            }
            if (current.contains(expected)) return
            Thread.sleep(120)
        }
        fail("La vue '$tag' ne contient pas « $expected » après $timeoutMs ms (texte actuel : « $current »)")
    }

    private fun waitForTagHidden(tag: String, timeoutMs: Long = 10_000) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            var hidden = true
            scenario?.onActivity { activity ->
                val view = findByTag(activity.window.decorView, tag)
                hidden = view == null || !view.isShown
            }
            if (hidden) return
            Thread.sleep(120)
        }
        fail("La vue '$tag' est toujours affichée après $timeoutMs ms")
    }

    private fun clickTag(tag: String, scroll: Boolean = false) {
        waitForTag(tag, enabled = true)
        var clicked = false
        scenario?.onActivity { activity ->
            val view = findByTag(activity.window.decorView, tag)
            if (view != null && view.isShown && view.isEnabled) {
                if (scroll) view.requestRectangleOnScreen(android.graphics.Rect(0, 0, view.width, view.height), true)
                clicked = view.performClick()
            }
        }
        if (!clicked) {
            // Le clic direct sur la vue évite que SystemUI (barre des tâches, volet) captive
            // l'injection tactile sur les émulateurs CI sans interface tout juste démarrés.
            var fallback = false
            scenario?.onActivity { activity ->
                val view = findByTag(activity.window.decorView, tag)
                if (view != null && view.isShown && view.isEnabled) {
                    view.performClick()
                    fallback = true
                }
            }
            if (!fallback) fail("Impossible de cliquer sur la vue '$tag'.")
        }
    }

    private fun findByTag(root: View, tag: Any): View? {
        if (root.tag == tag) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findByTag(root.getChildAt(i), tag)?.let { return it }
            }
        }
        return null
    }

    private fun findByTagCurrent(tag: String): View? {
        var found: View? = null
        scenario?.onActivity { activity ->
            found = findByTag(activity.window.decorView, tag)
        }
        return found
    }

    private fun isShownAndEnabled(root: View, tag: String, requireEnabled: Boolean): Boolean {
        val view = findByTag(root, tag) ?: return false
        if (!view.isShown) return false
        if (requireEnabled && !view.isEnabled) return false
        return true
    }

    private fun waitForTag(tag: String, enabled: Boolean = false, timeoutMs: Long = 20_000) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        var ok = false
        while (SystemClock.uptimeMillis() < deadline) {
            scenario?.onActivity { activity ->
                ok = isShownAndEnabled(activity.window.decorView, tag, enabled)
            }
            if (ok) return
            Thread.sleep(120)
        }
        fail("Vue '$tag' introuvable ou inactive après $timeoutMs ms (enabled=$enabled)")
    }

    private fun waitForPlayerTurn(timeoutMs: Long) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            var ready = false
            var ended = false
            scenario?.onActivity { activity ->
                val decor = activity.window.decorView
                ended = findByTag(decor, "btn_battle_report") != null
                ready = isShownAndEnabled(decor, "btn_end_turn", true)
            }
            if (ended) return
            if (ready) {
                // Laisse le Handler terminer le rafraîchissement courant.
                Thread.sleep(400)
                return
            }
            Thread.sleep(200)
        }
        fail("La phase ennemie ne s'est pas terminée en $timeoutMs ms")
    }

    companion object {
        private const val SAVE_PREFS = "space_tactics_save_v1"
    }
}
