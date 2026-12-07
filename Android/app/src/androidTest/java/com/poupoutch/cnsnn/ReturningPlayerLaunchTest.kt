package com.poupoutch.cnsnn

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.poupoutch.cnsnn.core.Attempt
import com.poupoutch.cnsnn.core.CommunityRules
import com.poupoutch.cnsnn.core.DailySchedule
import com.poupoutch.cnsnn.core.GameMode
import com.poupoutch.cnsnn.core.Progress
import com.poupoutch.cnsnn.data.Champions
import com.poupoutch.cnsnn.data.LocalStore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate

/**
 * 1.7: a player of the previous versions opens the new one. Their phone already holds a long history
 * (two months of Mot du jour, hints, catch-ups, Classique), old crowns, an old tournament line, a sign, a
 * colour and a Défi run with stale indices: the app must open on the home page and every tab without
 * crashing (1.6 crashed at launch for every Android player once a champion existed).
 */
@RunWith(AndroidJUnit4::class)
class ReturningPlayerLaunchTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun returningPlayerOpensEveryTab() {
        val store = LocalStore(InstrumentationRegistry.getInstrumentation().targetContext)
        val today = LocalDate.now()
        val attempts = (1..60).map { back ->
            val day = today.minusDays(back.toLong())
            Attempt(cardID = "daily-$back", mode = GameMode.DAILY, correct = back % 7 != 0, timeMs = 20_000 + back * 1_337,
                date = Instant.now().minusSeconds(back * 86_400L), dailyKey = day.toString(),
                catchUp = if (back % 5 == 0) true else null, scoreMs = if (back % 3 == 0) null else 80_000 + back)
        } + (1..40).map { i ->
            Attempt(cardID = "card-$i", mode = GameMode.CLASSIC, correct = i % 4 != 0, timeMs = 9_000 + i * 700, points = 12, date = Instant.now().minusSeconds(i * 3_600L))
        }
        val progress = Progress(username = "Œdipe_Éléonore_Çàlà", attempts = attempts, recentCards = listOf("card-1", "card-2"),
            rulesVersion = CommunityRules.VERSION)
        store.save(progress)
        store.activeScope?.let { store.save(progress, it) }
        store.tutorialSeen = true
        store.sign = "N"
        store.vowelColor = "menthe"
        val week = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        store.champions = Champions(week.minusWeeks(1).toString(), "someone", "Noritchou", week.toString(), "someone-else", "Œdipe_Éléonore_Çà",
            mapOf("someone" to 81))
        store.tournamentCardLine = "${week.minusWeeks(1)}|1|Qualifié ! Prochain match jeudi 9 h"
        store.saveDefiRun(com.poupoutch.cnsnn.core.DefiKind.GRID,
            store.loadDefiRun(com.poupoutch.cnsnn.core.DefiKind.GRID, DailySchedule.key()).copy(found = listOf(0, 0, 3, 99, -1)))

        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil(20_000) { rule.onAllNodes(hasText("J’ai déjà un compte")).fetchSemanticsNodes().isNotEmpty() || rule.onAllNodes(hasText("Bonjour,")).fetchSemanticsNodes().isNotEmpty() }
            // Without an account on the emulators yet, the pseudo screen comes first: the seeded phone data must survive it.
            if (rule.onAllNodes(hasText("J’ai déjà un compte")).fetchSemanticsNodes().isNotEmpty()) {
                com.poupoutch.cnsnn.state.AppViewModel.testPseudo = null
                rule.onNodeWithText("C’est parti").performClick()
                rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("onboarding.start")).fetchSemanticsNodes().isNotEmpty() }
                rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("Ancien")
                rule.onNodeWithContentDescription("J’accepte les règles de la communauté et la politique de confidentialité").performClick()
                rule.onNodeWithTag("onboarding.start").performClick()
            }
            rule.waitUntil(20_000) { rule.onAllNodes(hasText("Bonjour,")).fetchSemanticsNodes().isNotEmpty() }
            if (rule.onAllNodes(hasText("J’accepte")).fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText("J’accepte").performClick()
            rule.skipTutorial()
            rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("tournamentCard")).fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Défi").performClick()
            rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("defi.open.1")).fetchSemanticsNodes().isNotEmpty() }
            rule.onAllNodes(hasText("Stats"))[0].performClick()
            rule.waitForIdle()
            rule.onNodeWithText("Profil").performClick()
            rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag("profile.friends")).fetchSemanticsNodes().isNotEmpty() }
        }
    }
}
