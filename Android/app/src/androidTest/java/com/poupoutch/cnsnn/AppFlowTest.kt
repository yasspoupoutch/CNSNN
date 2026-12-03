package com.poupoutch.cnsnn

import com.poupoutch.cnsnn.state.AppViewModel
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The real app, on the emulators: onboarding, then a Classique card played with the in-game keyboard. */
@RunWith(AndroidJUnit4::class)
class AppFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun onboardingThenClassicGame() {
        rule.waitUntil(15_000) { rule.onAllNodes(hasText("J’ai déjà un compte")).fetchSemanticsNodes().isNotEmpty() || rule.onAllNodes(hasText("Bonjour,")).fetchSemanticsNodes().isNotEmpty() }
        if (rule.onAllNodes(hasText("J’ai déjà un compte")).fetchSemanticsNodes().isNotEmpty()) {
            // First launch, as in 1.4: the rules of the game, then a pseudo and the community rules to accept.
            AppViewModel.testPseudo = null
            rule.onNodeWithText("C’est parti").performClick()
            rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("onboarding.start")).fetchSemanticsNodes().isNotEmpty() }
            rule.onNode(hasSetTextAction()).performTextInput("Testeur")
            rule.onNodeWithTag("onboarding.start").assertIsNotEnabled()
            rule.onNodeWithContentDescription("J’accepte les règles de la communauté et la politique de confidentialité").performClick()
            rule.onNodeWithTag("onboarding.start").assertIsEnabled().performClick()
        }
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("Bonjour,")).fetchSemanticsNodes().isNotEmpty() }
        // A player from before the rules accepts them once.
        if (rule.onAllNodes(hasText("J’accepte")).fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText("J’accepte").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("J’accepte")).fetchSemanticsNodes().isEmpty() }
        rule.skipTutorial()
        // 1.6.1: the last tournament's champion on the TOURNOI card. In 1.6 its line crashed the app at launch
        // (BoxWithConstraints in a Row of intrinsic height) for every Android player once a champion existed.
        rule.activityRule.scenario.onActivity {
            val vm = androidx.lifecycle.ViewModelProvider(it)[AppViewModel::class.java]
            val week = com.poupoutch.cnsnn.core.TournamentRules.currentWeek(System.currentTimeMillis())
            vm.showChampions(com.poupoutch.cnsnn.data.Champions("", "", "", week, "someone-else", "Noritchou"))
        }
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("NORITCHOU", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("tournamentCard").performScrollTo().assertIsDisplayed()
        // 1.7: every crown at once, all mine, with the longest accented pseudo (two-line footer), a Légende Mot d'or
        // badge that sparkles, and last week's crown: the home page must still open (the 1.6 crash was a missing case).
        rule.activityRule.scenario.onActivity {
            val vm = androidx.lifecycle.ViewModelProvider(it)[AppViewModel::class.java]
            val me = vm.uid ?: "me"
            val week = com.poupoutch.cnsnn.core.TournamentRules.currentWeek(System.currentTimeMillis())
            val lastMonday = java.time.LocalDate.now().with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).minusWeeks(1).toString()
            vm.showChampions(com.poupoutch.cnsnn.data.Champions(lastMonday, me, "Œdipe_Éléonore_Çà", week, me, "Œdipe_Éléonore_Çàlà",
                mapOf(me to 81, "someone-else" to 3)))
            // And Noël's pictures on the home page, the tab bar and the Défi tab, for the rest of the run.
            com.poupoutch.cnsnn.ui.Holiday.preview = com.poupoutch.cnsnn.ui.Holiday.NOEL
        }
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("ŒDIPE", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("tournamentCard").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Classique").performScrollTo().assertIsDisplayed()
        // Classique opens its filters in a sheet.
        rule.onNodeWithText("Classique").performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Lancer une partie")).fetchSemanticsNodes().isNotEmpty() }
        // Every category and difficulty is a visible chip; the one tapped is selected.
        listOf("Général", "Cinéma", "Animaux", "Moyen", "Difficile").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        rule.onAllNodes(hasText("Toutes"))[1].assertIsSelected()
        rule.onNodeWithText("Facile").performClick()
        rule.onNodeWithText("Facile").assertIsSelected()
        rule.onAllNodes(hasText("Toutes"))[1].assertIsNotSelected()
        rule.onNodeWithText("Lancer une partie").performClick()
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("votre réponse")).fetchSemanticsNodes().isNotEmpty() }
        // A wrong answer stays in the game and is shown crossed out.
        rule.onNodeWithContentDescription("X").performClick()
        rule.onNodeWithContentDescription("Q").performClick()
        rule.onNodeWithText("Valider").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("XQ")).fetchSemanticsNodes().isNotEmpty() }
        // Hints: the vowels, the sentence, then the vowels placed one by one; the last one shows the word.
        rule.onNodeWithText("Indice").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Les voyelles du mot s’allument", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Indice 2").performClick()
        var placed = 0
        while (rule.onAllNodes(hasText("Lettre")).fetchSemanticsNodes().isNotEmpty() && placed < 10) {
            rule.onNodeWithText("Lettre").performClick(); placed++
        }
        rule.onNodeWithText("Afficher le mot").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Il comptera comme non trouvé.")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("confirmReveal").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Voici le mot.")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Mot suivant").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Voici le mot.")).fetchSemanticsNodes().isEmpty() }
        // Give up: the result sheet shows the word.
        rule.onNodeWithText("Passer").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Révéler le mot")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Révéler le mot").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Pas cette fois…")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Mot suivant").assertIsDisplayed()
        rule.onNodeWithText("Retour à l’accueil").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("1 mot trouvé")).fetchSemanticsNodes().isNotEmpty() || rule.onAllNodes(hasText("0 mot trouvé")).fetchSemanticsNodes().isNotEmpty() }
        // Profil > Proposer un mot opens the form full screen.
        rule.onNodeWithText("Profil").performClick()
        rule.onNodeWithTag("profile.propose").performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Les mots validés par l’équipe rejoignent le jeu.")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Fermer").performClick()
        // Profil > Mes amis (1.7): the player's own code shows up, ready to share, with the field for a friend's.
        rule.onNodeWithTag("profile.friends").performScrollTo().performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Votre code ami")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Votre code ami").assertIsDisplayed()
        rule.onNodeWithText("Code d’un ami").assertIsDisplayed()
        rule.waitUntil(15_000) { rule.onAllNodes(hasContentDescription("Partager mon code")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Fermer").performClick()
        // The Défi tab (1.7): the Grille and the Phrase still to play.
        rule.onNodeWithText("Défi").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("defi.open.1")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("defi.open.2").performScrollTo().assertIsDisplayed()
    }
}
