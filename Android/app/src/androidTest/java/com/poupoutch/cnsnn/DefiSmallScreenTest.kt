package com.poupoutch.cnsnn

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModelProvider
import com.poupoutch.cnsnn.core.DefiKind
import com.poupoutch.cnsnn.state.AppViewModel
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.poupoutch.cnsnn.core.DailySchedule
import com.poupoutch.cnsnn.core.DefiSchedule
import com.poupoutch.cnsnn.ui.DefiTestHooks
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The Défi games on a small phone (Galaxy S9, 360 × 740 dp), run by tools/small-screen.sh after SmallScreenTest
 * (same profile): the Grille du jour shows its whole grid, every clue and the hint button without scrolling
 * (Yasin, 5 Dec 2026), then, once every word is found, the answer line and the keyboard; the Phrase du jour
 * shows its keyboard. Pictures in files/shots (20-…).
 */
@RunWith(AndroidJUnit4::class)
class DefiSmallScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val notes = StringBuilder()

    private fun has(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun bottom(): Float {
        var bottom = 0f
        rule.activityRule.scenario.onActivity { activity ->
            val view = activity.window.decorView
            val bars = ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.ime())?.bottom ?: 0
            bottom = (view.height - bars).toFloat()
        }
        return bottom
    }

    private fun onScreen(what: String, rect: Rect) {
        val density = context.resources.displayMetrics.density
        val bottom = bottom()
        notes.appendLine("$what : marge ${((bottom - rect.bottom) / density).toInt()} dp")
        assertTrue("$what est caché (bas ${rect.bottom}, visible jusqu’à $bottom)", rect.top >= 0f && rect.bottom <= bottom + 1f)
    }

    private fun shot(name: String) {
        rule.waitForIdle(); Thread.sleep(600)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val dir = File(context.filesDir, "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private fun openDefi(step: Int) {
        rule.waitUntil(20_000) { has("Défi") }
        rule.onNodeWithText("Défi").performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("defi.open.$step")).fetchSemanticsNodes().isNotEmpty() }
        runCatching { rule.onNodeWithTag("defi.open.$step").performScrollTo() }
        rule.onNodeWithTag("defi.open.$step").performClick()
    }

    @Test fun defiFitsWithoutScrolling() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("smallScreen") == "true")
        try { run() } catch (e: Throwable) { runCatching { shot("zz-defi-echec") }; throw e } finally {
            DefiTestHooks.gridSolved = false
            DefiSchedule.longest = false
            File(context.filesDir, "shots").apply { mkdirs() }.resolve("mesures-defi.txt").writeText(notes.toString())
        }
    }

    /** The home's top cards: a swipe left to the next one. */
    private fun swipeTopCard(back: Boolean = false) {
        val dots = rule.onNodeWithTag("home.topDots").fetchSemanticsNode().boundsInWindow
        val density = context.resources.displayMetrics.density
        rule.onRoot().performTouchInput {
            val y = dots.top - 120 * density
            if (back) swipe(Offset(width * 0.15f, y), Offset(width * 0.8f, y), 250) else swipe(Offset(width * 0.8f, y), Offset(width * 0.15f, y), 250)
        }
        Thread.sleep(1_200)
    }

    /** Taps letters on the game keyboard (a vowel key may read « A, voyelle du mot »); a missing key is skipped. */
    private fun typeLetters(letters: String) = letters.forEach { letter ->
        runCatching {
            if (letter == ' ') { rule.onNodeWithText("espace").performClick(); return@runCatching }
            val key = if (rule.onAllNodes(hasContentDescription(letter.toString())).fetchSemanticsNodes().isNotEmpty()) letter.toString() else "$letter, voyelle du mot"
            rule.onNodeWithContentDescription(key).performClick()
        }
    }

    private fun run() {
        // 0. The home's Phrase and Grille cards before they are played (the Mot du jour was played by SmallScreenTest).
        rule.waitUntil(20_000) { rule.onAllNodes(hasTestTag("home.topDots")).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(1_000)
        swipeTopCard(); shot("18-accueil-phrase-avant")
        swipeTopCard(); shot("19-accueil-grille-avant")
        val grid = DefiSchedule.grid(DailySchedule.key())
        // 1. The Grille while searching: the grid, the last clue and the hint button, no scrolling.
        openDefi(1)
        rule.waitUntil(10_000) { has("MOTS CACHÉS") }
        Thread.sleep(800)
        onScreen("Grille, bouton Indice", rule.onNodeWithTag("grid.hint").fetchSemanticsNode().boundsInWindow)
        onScreen("Grille, dernier indice", rule.onNodeWithText(grid.words.last().clue).fetchSemanticsNode().boundsInWindow)
        // The grid keeps a good size even with every clue on screen and bigger system text (Yasin's S9, 6 Dec: 200 dp).
        val board = rule.onNode(SemanticsMatcher("grille") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("Grille de consonnes") } == true
        }).fetchSemanticsNode().boundsInWindow
        val side = (board.width / context.resources.displayMetrics.density).toInt()
        notes.appendLine("Grille : ${side} dp de côté (police système ${context.resources.configuration.fontScale})")
        if (context.resources.configuration.screenWidthDp <= 400) assertTrue("Grille trop petite : $side dp", side >= 240)
        shot("20-grille")
        rule.onNodeWithContentDescription("Fermer").performClick()
        // 2. Every word found: the mystery word's clue, the answer line and Valider, no scrolling.
        DefiTestHooks.gridSolved = true
        openDefi(1)
        rule.waitUntil(10_000) { has("votre réponse") }
        Thread.sleep(800)
        onScreen("Mot mystère, indice", rule.onNodeWithText(grid.clue).fetchSemanticsNode().boundsInWindow)
        onScreen("Mot mystère, ligne de réponse", rule.onNodeWithText("votre réponse").fetchSemanticsNode().boundsInWindow)
        onScreen("Mot mystère, Valider", rule.onNodeWithText("Valider").fetchSemanticsNode().boundsInWindow)
        shot("21-grille-mot-mystere")
        rule.onNodeWithContentDescription("Fermer").performClick()
        DefiTestHooks.gridSolved = false
        // 3. The Phrase: its keyboard whole.
        openDefi(2)
        rule.waitUntil(10_000) { has("Valider") }
        Thread.sleep(800)
        onScreen("Phrase, Valider", rule.onNodeWithText("Valider").fetchSemanticsNode().boundsInWindow)
        shot("22-phrase")
        rule.onNodeWithContentDescription("Fermer").performClick()
        // Then the worst case: the longest mystery word and the longest phrase, a long word typed in each answer.
        DefiSchedule.longest = true
        openDefi(1)
        rule.waitUntil(10_000) { has("MOTS CACHÉS") }
        Thread.sleep(800)
        shot("25-grille-la-plus-longue")
        rule.onNodeWithContentDescription("Fermer").performClick()
        DefiTestHooks.gridSolved = true
        openDefi(1)
        rule.waitUntil(10_000) { has("votre réponse") }
        typeLetters(DefiSchedule.grid(DailySchedule.key()).mystery.uppercase().filter { it in 'A'..'Z' }.reversed())
        Thread.sleep(800)
        runCatching { onScreen("Mot mystère long, Valider", rule.onNodeWithText("Valider").fetchSemanticsNode().boundsInWindow) }
        shot("26-mot-mystere-long-tape")
        rule.onNodeWithContentDescription("Fermer").performClick()
        DefiTestHooks.gridSolved = false
        openDefi(2)
        rule.waitUntil(10_000) { has("Valider") }
        typeLetters(DefiSchedule.phrase(DailySchedule.key()).text.uppercase().filter { it in 'A'..'Z' || it == ' ' })
        Thread.sleep(800)
        runCatching { onScreen("Phrase longue, Valider", rule.onNodeWithText("Valider").fetchSemanticsNode().boundsInWindow) }
        shot("27-phrase-longue-tapee")
        rule.onNodeWithContentDescription("Fermer").performClick()
        // The end of the Grille: the place counted up in the middle of the screen, the card blurred behind (Yasin, 6 Dec).
        DefiTestHooks.gridSolved = true
        DefiTestHooks.place = 12 to 55
        openDefi(1)
        rule.waitUntil(10_000) { has("votre réponse") }
        typeLetters(com.poupoutch.cnsnn.core.WordEngine.normalize(DefiSchedule.grid(DailySchedule.key()).mystery).uppercase().filter { it in 'A'..'Z' })
        rule.onNodeWithText("Valider").performClick()
        rule.waitUntil(10_000) { has("Vous êtes") }
        Thread.sleep(1_500)
        val reveal = rule.onNodeWithText("Vous êtes").fetchSemanticsNode().boundsInWindow
        notes.appendLine("Classement : « Vous êtes » à ${(reveal.center.y / (bottom())*100).toInt()} % de la hauteur")
        shot("28-grille-classement")
        rule.waitUntil(10_000) { !has("Vous êtes") }
        rule.onNodeWithText("Plus tard").performClick()
        DefiTestHooks.gridSolved = false
        DefiTestHooks.place = null
        // 4. Grille and Phrase done (the Mot du jour was played by SmallScreenTest): the home's 3 top cards keep
        // about the Mot du jour's height and the modes start on screen, then the Défi tab (Yasin, 5 Dec 23h23).
        rule.activityRule.scenario.onActivity { activity ->
            val state = ViewModelProvider(activity)[AppViewModel::class.java]
            state.recordDefi(DefiKind.GRID, 252_000, 2)
            state.recordDefi(DefiKind.PHRASE, 1_800_000, 4)
        }
        val playTab = hasText("Jouer") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        rule.waitUntil(10_000) { rule.onAllNodes(playTab).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(playTab).performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("home.topDots")).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(1_500)
        // The cards stayed on the Grille (step 0): back to the Mot du jour first.
        swipeTopCard(back = true); swipeTopCard(back = true)
        shot("30-accueil-mot-du-jour")
        val density = context.resources.displayMetrics.density
        listOf("31-accueil-phrase", "32-accueil-grille").forEach { name ->
            swipeTopCard()
            notes.appendLine("$name : modes à ${((bottom() - rule.onNodeWithTag("home.topDots").fetchSemanticsNode().boundsInWindow.bottom) / density).toInt()} dp du bas sous les points")
            shot(name)
        }
        rule.onNodeWithText("Défi").performClick()
        Thread.sleep(1_200)
        shot("33-defi-fini")
        // 5. 1.7.2 (Yasin 22 Dec): the whole défi done, its result leads into Classique.
        rule.onNodeWithTag("defi.done.1").performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("defi.result.next")).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(1_500)
        shot("34-fin-defi-jouer-en-classique")
        if (has("Jouer en Classique")) {
            rule.onNodeWithText("Jouer en Classique").performClick()
            Thread.sleep(2_000)
            shot("35-classique-apres-defi")
        }
    }
}
