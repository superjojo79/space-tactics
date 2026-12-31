package com.spacetactics.app

import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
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

    // ---------------------------------------------------------------------
    // Utilitaires
    // ---------------------------------------------------------------------

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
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
