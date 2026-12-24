package com.poupoutch.cnsnn

import com.poupoutch.cnsnn.core.TournamentDemo
import com.poupoutch.cnsnn.core.DailySchedule
import android.graphics.Bitmap
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.auth.FirebaseAuth
import com.poupoutch.cnsnn.state.AppViewModel
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The live duel's pictures, on the emulators: the Duel screen and its ranking (DuelStore.showDemo), then an
 * invented duel against Léa that plays on its own (LiveDuelViewModel "demo"): the search, the 3-2-1, both
 * players moving forward, the result, the minute's duel, and the link for a friend. Runs only when asked (`-e duelScreenshots true`);
 * the PNG go to the app's files/shots folder.
 */
@RunWith(AndroidJUnit4::class)
class DuelScreenshotsTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val host = "10.0.2.2"
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun has(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String, timeout: Long = 20_000) = rule.waitUntil(timeout) { has(text) }
    private fun waitForTag(tag: String, timeout: Long = 10_000) = rule.waitUntil(timeout) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun takeDuelScreenshots() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("duelScreenshots") == "true")
        File(context.filesDir, "shots").deleteRecursively()
        try { takeAll() } catch (e: Throwable) { runCatching { shot("zz-echec") }; throw e }
    }

    private fun takeAll() {
        Cloud.useEmulators(context, host)
        FirebaseAuth.getInstance(Cloud.app!!).signOut()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        AppViewModel.testPseudo = "Camille"
        rule.skipTutorial()
        waitFor("Bonjour,")
        rule.skipTutorial()

        // The weekly tournament (an invented one, TournamentDemo) and the crowns: Camille won last week and
        // the last tournament, and her match of the day is still to play.
        scenario.onActivity {
            val vm = ViewModelProvider(it)[AppViewModel::class.java]
            vm.tournament.showDemo(vm.uid!!, "Camille")
            val lastWeek = java.time.LocalDate.parse(DailySchedule.key()).minusDays(7).toString()
            vm.showChampions(com.poupoutch.cnsnn.data.Champions(lastWeek, vm.uid!!, "Camille", TournamentDemo.WEEK, vm.uid!!, "Camille"))
        }
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("weekCrown")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("weekCrown").performScrollTo()
        shot("duel-09-couronne")
        rule.onNodeWithTag("duelCard").performScrollTo()
        shot("duel-00-accueil")

        scenario.onActivity { ViewModelProvider(it)[AppViewModel::class.java].liveDuelRequest = "tournament" }
        rule.waitUntil(15_000) { rule.onAllNodes(hasText("Si vous gagnez", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        shot("duel-10-tournoi")
        rule.onNodeWithTag("tournamentTree").performScrollTo()
        shot("duel-11-tableau")
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitFor("Bonjour,")
        scenario.onActivity { val vm = ViewModelProvider(it)[AppViewModel::class.java]; vm.duels.showDemo(vm) }
        rule.onNodeWithTag("duelCard").performScrollTo().performClick()
        waitForTag("liveRandom")
        shot("duel-01-ecran")
        rule.onNodeWithTag("duelRanking").performClick()
        waitForTag("duelMyLine")
        shot("duel-12-classement")
        rule.onNodeWithContentDescription("Retour").performClick()
        waitForTag("liveRandom")

        fun open(start: String) = scenario.onActivity { ViewModelProvider(it)[AppViewModel::class.java].liveDuelRequest = start }
        open("demo")
        waitFor("Recherche d’un adversaire…")
        shot("duel-02-recherche", settle = 800)
        waitForTag("duelIntro", 20_000)
        rule.waitUntil(6_000) { rule.onAllNodes(hasTestTag("emote-facile") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("emote-facile").performClick()
        shot("duel-03-compte-a-rebours", settle = 600)
        waitFor("Valider")
        shot("duel-04-partie", settle = 6_000)
        shot("duel-05-partie-suite", settle = 6_000)
        waitForTag("duelResult", 25_000)
        shot("duel-06-resultat")
        rule.onNodeWithContentDescription("Quitter").performClick()
        waitForTag("liveRandom")

        open("demo-chrono")
        waitFor("Passer")
        shot("duel-13-chrono", settle = 6_000)
        waitForTag("duelResult", 40_000)
        shot("duel-14-chrono-resultat")
        rule.onNodeWithContentDescription("Quitter").performClick()

        waitForTag("liveFriend")
        rule.onNodeWithTag("liveFriend").performClick()
        waitForTag("modeChrono")
        rule.onNodeWithTag("modeChrono").performClick()
        shot("duel-07-ami")
        open("demo-link")
        waitFor("Envoyez ce code à un ami")
        shot("duel-08-lien")
    }

    private fun shot(name: String, settle: Long = 1_500) {
        if (has("Non merci")) rule.onNodeWithText("Non merci").performClick()
        Thread.sleep(settle)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: error("Capture impossible")
        val dir = File(context.filesDir, "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
