package com.poupoutch.cnsnn

import android.content.Context
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.poupoutch.cnsnn.ads.AdMeasurement
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The ad measurement question: shown to a new player on the first screen, "Non merci" is remembered. */
@RunWith(AndroidJUnit4::class)
class AdMeasurementTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After fun tearDown() { AdMeasurement.askInTests = false }

    /** Never at launch any more (audit 6 Dec): the question waits for the home page after a first game. */
    @Test fun noQuestionOnFirstScreen() {
        context.getSharedPreferences("cnsnn", Context.MODE_PRIVATE).edit().remove(AdMeasurement.KEY).commit()
        AdMeasurement.askInTests = true
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil(15_000) { rule.onAllNodes(hasText("J’ai déjà un compte")).fetchSemanticsNodes().isNotEmpty() || rule.onAllNodes(hasText("Bonjour,")).fetchSemanticsNodes().isNotEmpty() }
            if (rule.onAllNodes(hasText("J’ai déjà un compte")).fetchSemanticsNodes().isEmpty()) return
            rule.waitForIdle()
            assertEquals(0, rule.onAllNodes(hasText(AdMeasurement.TITLE)).fetchSemanticsNodes().size)
            assertEquals(true, AdMeasurement.shouldAsk(context))
        }
    }
}
