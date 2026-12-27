package com.poupoutch.cnsnn

import android.graphics.Bitmap
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.poupoutch.cnsnn.core.Progression
import com.poupoutch.cnsnn.core.Unlockable
import com.poupoutch.cnsnn.state.AppViewModel
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 1.7.1 (Yasin 15 Dec, build 59 feedback): the first badge's coin (turning, front, under the finger), the
 * "Survie débloquée" buttons, then the tutorial laid out from the top and its short "Bravo" (tools/small-screen.sh).
 * Pictures in files/shots (50-…).
 */
@RunWith(AndroidJUnit4::class)
class MomentsSmallScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun has(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    @Test fun badgeMomentAndTutorial() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("smallScreen") == "true")
        AppViewModel.testPseudo = "Camille"
        try { run() } catch (e: Throwable) { runCatching { shot("zz-moments-echec") }; throw e }
    }

    private fun run() {
        rule.skipTutorial()
        rule.waitUntil(20_000) { has("Profil") }
        rule.mainClock.autoAdvance = true
        rule.activityRule.scenario.onActivity {
            ViewModelProvider(it)[AppViewModel::class.java].moments = listOf(Progression.Moment.DailyBadge(1), Progression.Moment.Unlocked(Unlockable.SURVIVAL))
        }
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("badge.moment")).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(1_000)
        shot("50-badge-tour")
        Thread.sleep(3_500)
        shot("51-badge-face")
        rule.onNodeWithContentDescription("à faire tourner du doigt", substring = true).performTouchInput { swipeRight(durationMillis = 200) }
        Thread.sleep(150)
        shot("52-badge-doigt")
        Thread.sleep(2_000)
        rule.onNodeWithTag("badge.close").performClick()
        // 1.7.2: "Vos badges", the gauge climbs and the ladder runs to Légende and back.
        Thread.sleep(1_800)
        shot("52b-vos-badges")
        Thread.sleep(6_000)
        rule.onNodeWithTag("badge.ladder.close").performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("moment.play")).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(2_500)
        shot("53-survie-debloquee")
        rule.onNodeWithTag("moment.close").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("progression.moment")).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("Profil").performClick()
        rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("profile.help"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("profile.help", useUnmergedTree = true).performScrollTo().performClick()
        rule.waitUntil(5_000) { has("Revoir le tutoriel") }
        rule.onNodeWithText("Revoir le tutoriel").performClick()
        rule.waitUntil(8_000) { has("« La saison des fleurs. »") }
        shot("54-tuto-mot-1")
        for (letter in "PRINTEMPS") rule.onNode(androidx.compose.ui.test.hasContentDescription("$letter") or
            androidx.compose.ui.test.hasContentDescription("$letter, voyelle du mot")).performClick()
        rule.onNodeWithText("Valider").performClick()
        Thread.sleep(400)
        shot("55-tuto-bravo")
        rule.waitUntil(6_000) { rule.onAllNodes(hasTestTag("tutorial.hint")).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(800)
        shot("56-tuto-mot-2")
    }

    private fun shot(name: String) {
        Thread.sleep(300)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val dir = File(context.filesDir, "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }
}
