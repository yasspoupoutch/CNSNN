package com.poupoutch.cnsnn

import android.graphics.Bitmap
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.poupoutch.cnsnn.ui.GoldTestHooks
import org.junit.AfterClass
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The Mot d'or screen on a phone with the three-button bar (tools/small-screen.sh). Sunday 6 Dec 2026, Ingrid7's
 * Android: the keyboard's last row, with Valider, sat under the bar, so nobody could answer. Valider, the hint and
 * the answer line must stay above the bar. Pictures in files/shots (34-…).
 */
@RunWith(AndroidJUnit4::class)
class GoldSmallScreenTest {
    companion object {
        @JvmStatic @BeforeClass fun demo() { GoldTestHooks.demo = true }
        @JvmStatic @AfterClass fun done() { GoldTestHooks.demo = false }
    }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val notes = StringBuilder()

    @Test fun goldWordKeepsValiderAboveTheBar() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("smallScreen") == "true")
        try { run() } catch (e: Throwable) { runCatching { shot("zz-mot-dor-echec") }; throw e } finally {
            File(context.filesDir, "shots").apply { mkdirs() }.resolve("mesures-mot-dor.txt").writeText(notes.toString())
        }
    }

    private fun shot(name: String) {
        rule.waitForIdle(); Thread.sleep(600)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val dir = File(context.filesDir, "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private fun run() {
        rule.waitUntil(20_000) { rule.onAllNodes(hasTestTag("gold.hint")).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(1_000)
        var visible = 0f; var bar = 0
        rule.activityRule.scenario.onActivity { activity ->
            val view = activity.window.decorView
            bar = ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
            visible = (view.height - bar).toFloat()
        }
        val density = context.resources.displayMetrics.density
        notes.appendLine("Barre de l’appli : ${bar} px, barre vue par la fenêtre du Mot d’or : ${GoldTestHooks.dialogBottom} px")
        for ((what, node) in listOf("Valider" to rule.onNodeWithText("Valider"), "Indice" to rule.onNodeWithTag("gold.hint"), "espace" to rule.onNodeWithText("espace"))) {
            val r = node.fetchSemanticsNode().boundsInWindow
            notes.appendLine("Mot d’or, $what : marge ${((visible - r.bottom) / density).toInt()} dp")
            assertTrue("Mot d’or : $what est sous la barre (bas ${r.bottom}, visible jusqu’à $visible)", r.bottom <= visible + 1f)
        }
        shot("34-mot-dor")
    }
}
