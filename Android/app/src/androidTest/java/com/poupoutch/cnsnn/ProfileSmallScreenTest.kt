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
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.poupoutch.cnsnn.state.AppViewModel
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 1.7.1 (Yasin 14 Dec, build 57 feedback): the new Profil (compact header, three reward tiles, short lists), its help
 * sheet and collection, then the weekly result's motion design mid-way and at the end (tools/small-screen.sh).
 * Pictures in files/shots (37-…).
 */
@RunWith(AndroidJUnit4::class)
class ProfileSmallScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun newProfileAndWeeklyResult() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("smallScreen") == "true")
        AppViewModel.testPseudo = "Camille"
        try { run() } catch (e: Throwable) { runCatching { shot("zz-profil-echec") }; throw e }
    }

    private fun run() {
        rule.skipTutorial()
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("Profil")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Profil").performClick()
        rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("profile.help"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        shot("37-profil")
        rule.onNodeWithTag("profile.help", useUnmergedTree = true).performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Revoir le tutoriel")).fetchSemanticsNodes().isNotEmpty() }
        shot("38-profil-aide")
        rule.onNodeWithContentDescription("Fermer").performClick()
        rule.onNodeWithTag("profile.collection").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Ma collection")).fetchSemanticsNodes().size > 1 }
        shot("39-profil-collection")
        rule.onNodeWithContentDescription("Fermer").performClick()
        rule.onNodeWithTag("profile.avatar").performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Mon avatar")).fetchSemanticsNodes().isNotEmpty() }
        shot("40-profil-avatar")
        rule.onNodeWithContentDescription("Fermer").performClick()
        // The weekly result, as the admin's preview opens it (no sound in tests: the clock runs on its own).
        rule.activityRule.scenario.onActivity { ViewModelProvider(it)[AppViewModel::class.java].weeklyResultPreview++ }
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("weeklyResult")).fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.autoAdvance = true
        Thread.sleep(2_300)
        shot("41-semaine-coup")
        Thread.sleep(4_000)
        shot("42-semaine-fin")
    }

    private fun shot(name: String) {
        Thread.sleep(300)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val dir = File(context.filesDir, "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }
}
