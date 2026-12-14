package com.poupoutch.cnsnn

import com.poupoutch.cnsnn.state.AppViewModel
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The playable tutorial (1.7.1), opened again from Profil: PRINTEMPS with its sentence, ORANGE where Indice
 * lights the vowels and gives the sentence, AVION, then "Jouer le Mot du jour" opens the real daily game.
 */
@RunWith(AndroidJUnit4::class)
class TutorialFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun has(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String, substring: Boolean = false) =
        rule.waitUntil(5_000) { rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun tutorialFromProfile() {
        AppViewModel.testPseudo = "Tuto"
        rule.skipTutorial()
        rule.waitUntil(20_000) { has("Bonjour,") }
        if (has("J’accepte")) rule.onNodeWithText("J’accepte").performClick()
        rule.skipTutorial()

        rule.onNodeWithText("Profil").performClick()
        // 1.7.1: Profil > Aide, règles et confidentialité > Revoir le tutoriel.
        rule.onNodeWithTag("profile.help").performScrollTo().performClick()
        rule.onNodeWithText("Revoir le tutoriel").performClick()
        waitFor("« La saison des fleurs. »")
        rule.onNodeWithTag("existing-account").assertExists()
        type("PRINTEMPS")
        waitFor("✓ Bravo", substring = true)
        rule.onNodeWithTag("tutorial.next").performClick()
        // ORANGE: no sentence until Indice, which lights the word's vowels (A, E, O) and gives it.
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("tutorial.hint")).fetchSemanticsNodes().isNotEmpty() }
        assertFalse(has("« Un fruit, et une couleur. »"))
        rule.onNodeWithTag("tutorial.hint").performClick()
        waitFor("« Un fruit, et une couleur. »")
        rule.onNodeWithContentDescription("O, voyelle du mot").assertExists()
        assertFalse(rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("U, voyelle du mot")).fetchSemanticsNodes().isNotEmpty())
        type("ORANGE")
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("tutorial.next")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("tutorial.next").performClick()
        type("AVION")
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("tutorial.next")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("tutorial.next").performClick()
        waitFor("Vous savez jouer !")
        rule.onNodeWithTag("tutorial.daily").performClick()
        // The real daily game opens next.
        rule.waitUntil(10_000) { rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Fermer")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Fermer").performClick()
        waitFor("Bonjour,")
    }

    private fun type(word: String) {
        word.forEach { letter ->
            val key = androidx.compose.ui.test.hasContentDescription("$letter") or androidx.compose.ui.test.hasContentDescription("$letter, voyelle du mot")
            rule.onNode(key).performClick()
        }
        rule.onNodeWithText("Valider").performClick()
        rule.waitForIdle()
    }
}
