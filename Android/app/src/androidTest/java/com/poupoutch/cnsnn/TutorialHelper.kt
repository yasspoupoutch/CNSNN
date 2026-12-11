package com.poupoutch.cnsnn

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick

/** First launch (1.7.1): the playable tutorial opens by itself, before the home page. Skip it when it does,
 *  so the test can go on. Set AppViewModel.testPseudo first thing in the test: the pseudo is given at launch. */
fun ComposeTestRule.skipTutorial() {
    runCatching { waitUntil(20_000) { onAllNodes(hasTestTag("tutorial.skip")).fetchSemanticsNodes().isNotEmpty() || onAllNodes(hasText("Bonjour,")).fetchSemanticsNodes().isNotEmpty() } }
    if (onAllNodes(hasTestTag("tutorial.skip")).fetchSemanticsNodes().isNotEmpty()) {
        onNodeWithTag("tutorial.skip").performClick()
        waitUntil(5_000) { onAllNodes(hasTestTag("tutorial")).fetchSemanticsNodes().isEmpty() }
    }
}
