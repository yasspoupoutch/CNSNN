package com.poupoutch.cnsnn

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
        rule.onNodeWithTag("defi.open.$step").performClick()
    }

    @Test fun defiFitsWithoutScrolling() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("smallScreen") == "true")
        try { run() } catch (e: Throwable) { runCatching { shot("zz-defi-echec") }; throw e } finally {
            DefiTestHooks.gridSolved = false
            File(context.filesDir, "shots").apply { mkdirs() }.resolve("mesures-defi.txt").writeText(notes.toString())
        }
    }

    private fun run() {
        val grid = DefiSchedule.grid(DailySchedule.key())
        // 1. The Grille while searching: the grid, the last clue and the hint button, no scrolling.
        openDefi(1)
        rule.waitUntil(10_000) { has("MOTS CACHÉS") }
        Thread.sleep(800)
        onScreen("Grille, bouton Indice", rule.onNodeWithTag("grid.hint").fetchSemanticsNode().boundsInWindow)
        onScreen("Grille, dernier indice", rule.onNodeWithText(grid.words.last().clue).fetchSemanticsNode().boundsInWindow)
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
    }
}
