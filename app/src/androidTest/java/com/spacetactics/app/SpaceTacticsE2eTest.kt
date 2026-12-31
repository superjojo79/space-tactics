package com.spacetactics.app

import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withTagValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.hamcrest.Matchers.equalTo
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
     * la fenêtre de l'application n'obtient jamais le focus et Espresso échoue.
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
        device.pressMenu()
        SystemClock.sleep(500)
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
        onView(withTagValue(equalTo("btn_continue" as Any))).check(matches(isDisplayed()))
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
        val interaction = onView(withTagValue(equalTo(tag as Any)))
        if (scroll) interaction.perform(scrollTo(), click()) else interaction.perform(click())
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
