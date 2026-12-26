package com.poupoutch.cnsnn

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.poupoutch.cnsnn.core.Progression
import com.poupoutch.cnsnn.state.AppViewModel
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Temporary (27 Dec): the 100-word milestone moment on screen, filmed by tools/milestone-video.sh. */
@RunWith(AndroidJUnit4::class)
class MilestoneVideoTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun has(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    @Test fun hundred() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("milestoneVideo") == "true")
        AppViewModel.testPseudo = "Yasin"
        rule.skipTutorial()
        rule.waitUntil(20_000) { has("Profil") }
        rule.mainClock.autoAdvance = true
        Thread.sleep(3_000)
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        var n = 0
        repeat(15) { frame(n++) }
        rule.activityRule.scenario.onActivity {
            ViewModelProvider(it)[AppViewModel::class.java].moments = listOf(Progression.Moment.Milestone(100))
        }
        repeat(180) { frame(n++) }
        android.util.Log.w("PALIERVIDEO", "moment node: " + rule.onAllNodes(hasTestTag("milestone.moment")).fetchSemanticsNodes().size)
    }

    /** One frame of the frozen clock, 1/30 s later, as a JPEG in files/frames. */
    private fun frame(i: Int) {
        rule.mainClock.advanceTimeBy(33)
        rule.waitForIdle()
        Thread.sleep(30)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val dir = java.io.File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "frames").apply { mkdirs() }
        java.io.File(dir, "f%04d.jpg".format(i)).outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
    }
}
