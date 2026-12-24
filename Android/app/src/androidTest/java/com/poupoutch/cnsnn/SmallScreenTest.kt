package com.poupoutch.cnsnn

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.ViewModelProvider
import com.poupoutch.cnsnn.core.DailySchedule
import com.poupoutch.cnsnn.state.AppViewModel
import org.junit.BeforeClass
import java.net.HttpURLConnection
import java.net.URL
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.poupoutch.cnsnn.core.DuoGame
import com.poupoutch.cnsnn.core.PlayMode
import com.poupoutch.cnsnn.core.WordEngine
import com.poupoutch.cnsnn.data.LocalStore
import com.poupoutch.cnsnn.state.ModeViewModel
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A small phone (Galaxy S9: 360 × 740 dp, three-button bar), set up by tools/small-screen.sh:
 * the pseudo page shows its box to tick and its button above the keyboard, and Double sens shows both
 * clues above the answer, round after round, all without scrolling. Pictures go to files/shots.
 * Runs only when asked (`-e smallScreen true`).
 */
@RunWith(AndroidJUnit4::class)
class SmallScreenTest {
    companion object {
        private const val PROJECT = "demo-cnsnn"
        private const val HOST = "10.0.2.2"
        private const val DOCS = "http://$HOST:8080/v1/projects/$PROJECT/databases/(default)/documents"

        /** Today's word on the emulators, before the app starts: a public Classique card (never a secret word) with a long hint. */
        @BeforeClass @JvmStatic fun seedDaily() {
            if (InstrumentationRegistry.getArguments().getString("smallScreen") != "true") return
            val day = DailySchedule.key()
            val difficulty = DailySchedule.difficulty(day)!!.label
            val hint = "Votre petit toit portatif, que l’on ouvre dès que les nuages menacent."
            emulator("DELETE", "$DOCS/dailyPuzzles/$day"); emulator("DELETE", "$DOCS/dailyHints/$day"); emulator("DELETE", "$DOCS/dailySecrets/$day")
            emulator("POST", "$DOCS/dailyPuzzles?documentId=$day", """{"fields":{"consonants":{"stringValue":"PRPL"},"category":{"stringValue":"Objets"},"difficulty":{"stringValue":"$difficulty"}}}""")
            emulator("POST", "$DOCS/dailyHints?documentId=$day", """{"fields":{"hint":{"stringValue":"$hint"}}}""")
            emulator("POST", "$DOCS/dailySecrets?documentId=$day", """{"fields":{"answer":{"stringValue":"PARAPLUIE"},"word":{"stringValue":"Parapluie"},"hint":{"stringValue":"$hint"},"category":{"stringValue":"Objets"},"difficulty":{"stringValue":"$difficulty"}}}""")
            // The vowels hint and the vowels placed one by one (PARAPLUIE: 5 vowels, the last one reveals the word).
            emulator("DELETE", "$DOCS/dailyVowels/$day")
            emulator("POST", "$DOCS/dailyVowels?documentId=$day", """{"fields":{"vowels":{"stringValue":"AEIU"},"letters":{"integerValue":"5"}}}""")
            listOf("PARPL", "PARAPL", "PARAPLU", "PARAPLUI").forEachIndexed { i, shown ->
                emulator("DELETE", "$DOCS/dailyLetters/${day}_${i + 1}")
                emulator("POST", "$DOCS/dailyLetters?documentId=${day}_${i + 1}", """{"fields":{"shown":{"stringValue":"$shown"}}}""")
            }
        }

        /** Raw emulator call as "owner", which bypasses the security rules on the emulator only. */
        private fun emulator(method: String, url: String, body: String? = null) {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = method
            connection.setRequestProperty("Authorization", "Bearer owner")
            connection.connectTimeout = 20_000; connection.readTimeout = 20_000
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = connection.responseCode
            connection.disconnect()
            check(method == "DELETE" || code < 300) { "$method $url : $code" }
        }
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val notes = StringBuilder()

    private fun has(text: String, substring: Boolean = false) = rule.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String, timeout: Long = 15_000) = rule.waitUntil(timeout) { has(text) }
    private fun bounds(node: SemanticsNodeInteraction): Rect = node.fetchSemanticsNode().boundsInWindow

    /** The bottom of what the player sees: the window less the keyboard (and the navigation bar under it). */
    private fun visibleBottom(): Float {
        var bottom = 0f
        rule.activityRule.scenario.onActivity { activity ->
            val view = activity.window.decorView
            val insets = ViewCompat.getRootWindowInsets(view)
            val ime = insets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
            val bars = insets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
            bottom = (view.height - maxOf(ime, bars)).toFloat()
        }
        return bottom
    }

    private fun keyboardHeight(): Int {
        var ime = 0
        rule.activityRule.scenario.onActivity { activity ->
            ime = ViewCompat.getRootWindowInsets(activity.window.decorView)?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
        }
        return ime
    }

    private fun assertOnScreen(what: String, rect: Rect, bottom: Float) {
        val density = context.resources.displayMetrics.density
        notes.appendLine("$what : marge ${((bottom - rect.bottom) / density).toInt()} dp")
        assertTrue("$what est caché (bas ${rect.bottom}, visible jusqu’à $bottom)", rect.top >= 0f && rect.bottom <= bottom + 1f)
    }

    /** Wrong answers typed in the Mot du jour, shown crossed out under the hint. */
    private val WRONG = listOf("DITE", "DRIGE", "DKJFJD")

    @Test fun everythingFitsWithoutScrolling() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("smallScreen") == "true")
        File(context.filesDir, "shots").deleteRecursively()
        try { run() } catch (e: Throwable) { runCatching { shot("zz-echec") }; throw e } finally { save() }
    }

    private fun run() {
        val metrics = context.resources.displayMetrics
        notes.appendLine("Écran : ${(metrics.widthPixels / metrics.density).toInt()} × ${(metrics.heightPixels / metrics.density).toInt()} dp")
        // First launch (1.7.1): the playable tutorial at once, under an automatic pseudo. Its bubble, the answer
        // line and Valider all on screen, nothing to scroll.
        AppViewModel.testPseudo = "Alex"
        rule.waitUntil(20_000) { rule.onAllNodes(hasTestTag("tutorial.skip")).fetchSemanticsNodes().isNotEmpty() }
        waitFor("« La saison des fleurs. »")
        assertOnScreen("Tuto : bulle", bounds(rule.onNodeWithTag("tutorial.bubble")), visibleBottom())
        assertOnScreen("Tuto : touche Valider", bounds(rule.onNodeWithText("Valider")), visibleBottom())
        assertOnScreen("Tuto : J’ai déjà un compte", bounds(rule.onNodeWithTag("existing-account")), visibleBottom())
        shot("01-tuto-mot-1")
        rule.onNodeWithTag("tutorial.skip").performClick()

        waitFor("Bonjour,", 20_000)
        if (has("J’accepte")) rule.onNodeWithText("J’accepte").performClick()
        rule.skipTutorial()
        if (has("Non merci")) rule.onNodeWithText("Non merci").performClick()

        // Double sens: both clues above the answer, every round, before and after a word is found.
        val store = LocalStore(context)
        store.clearRun(PlayMode.DUO)
        // A draw with the longest clue of all (three lines): the hardest case for a small screen.
        val recent = store.recent(PlayMode.DUO)
        val longest = (1uL..2_000uL).first { seed -> DuoGame(seed, recent).duos.any { maxOf(it.first.hint.length, it.second.hint.length) >= 70 } }
        ModeViewModel.testSeed = longest
        val expected = DuoGame(longest, recent)
        rule.onNodeWithText("Double sens").performScrollTo().performClick()
        waitFor("Manche 1 sur 5")
        expected.duos.forEachIndexed { index, duo ->
            waitFor("Manche ${index + 1} sur 5")
            rule.waitForIdle()
            checkClues("Manche ${index + 1}")
            if (maxOf(duo.first.hint.length, duo.second.hint.length) >= 70) shot("06-double-sens-indice-long")
            if (index == 0) {
                shot("03-double-sens")
                WordEngine.normalize(duo.first.word).forEach { rule.onNodeWithContentDescription(it.toString()).performClick() }
                rule.onNodeWithText("Valider").performClick()
                rule.waitUntil(5_000) { rule.onAllNodes(hasContentDescription("Trouvé :", substring = true)).fetchSemanticsNodes().isNotEmpty() }
                Thread.sleep(1_500)
                checkClues("Manche 1, un mot trouvé")
                shot("04-double-sens-un-mot")
            }
            rule.onNodeWithText("Passer la manche").performClick()
            val next = if (index == expected.duos.lastIndex) "Voir le résultat" else "Manche suivante"
            waitFor(next)
            Thread.sleep(800)
            if (index == 0) shot("05-double-sens-reponses")
            rule.onNodeWithText(next).performClick()
        }
        waitFor("Partie terminée")
        rule.onNodeWithText("Accueil").performClick()
        waitFor("Bonjour,")

        // Sprint and Survie: the consonants, the theme and the whole hint above the answer, card after card.
        store.clearRun(PlayMode.SPRINT)
        rule.onNodeWithText("Sprint").performScrollTo().performClick()
        waitFor("90 secondes")
        repeat(8) { index ->
            checkHint("Sprint, carte ${index + 1}")
            if (index == 0) shot("07-sprint")
            rule.onNodeWithText("Passer · −5 s").performClick()
            Thread.sleep(400)
        }
        rule.onNodeWithContentDescription("Quitter").performClick()
        rule.onNodeWithText("Arrêter").performClick()
        waitFor("Accueil")
        // 1.7.2 (Yasin 22 Dec): the missed words with their hint on the end card.
        Thread.sleep(2_500)
        shot("07b-sprint-fin-indices")
        rule.onNodeWithText("Accueil").performClick()
        waitFor("Bonjour,")

        store.clearRun(PlayMode.SURVIVAL)
        rule.onNodeWithText("Survie").performScrollTo().performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasContentDescription("3 vies sur 3")).fetchSemanticsNodes().isNotEmpty() }
        repeat(3) { index ->
            checkHint("Survie, carte ${index + 1}")
            if (index == 0) shot("08-survie")
            rule.onNodeWithText("Passer · −1 vie").performClick()
            Thread.sleep(400)
        }
        waitFor("Accueil")
        rule.onNodeWithText("Accueil").performClick()
        waitFor("Bonjour,")

        // A challenge by link: the five words, the progress bar and the hint, all above the answer.
        rule.onNodeWithTag("duelCard").performScrollTo().performClick()
        rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("liveFriend")).fetchSemanticsNodes().isNotEmpty() }
        shot("12-duel-ecran")
        rule.onNodeWithTag("liveFriend").performScrollTo().performClick()
        rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("laterChallenges")).fetchSemanticsNodes().isNotEmpty() }
        runCatching { rule.onNodeWithTag("laterChallenges").performScrollTo() }
        rule.onNodeWithTag("laterChallenges").performClick()
        rule.waitUntil(20_000) { rule.onAllNodes(hasTestTag("openChallenge")).fetchSemanticsNodes().isNotEmpty() }
        runCatching { rule.onNodeWithTag("openChallenge").performScrollTo() }
        rule.onNodeWithTag("openChallenge").performClick()
        waitFor("Passer · +20 s", 20_000)
        repeat(5) { index ->
            checkHint("Défi, mot ${index + 1}")
            if (index == 0) shot("10-defi")
            rule.onNodeWithText("Passer · +20 s").performClick()
            Thread.sleep(500)
        }
        waitFor("Terminer", 20_000)
        if (has("Non merci")) rule.onNodeWithText("Non merci").performClick()
        rule.onNodeWithText("Terminer").performClick()
        // Back on the Duel screen it was opened from.
        rule.waitUntil(10_000) { rule.onAllNodes(hasContentDescription("Fermer")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Fermer").performClick()
        waitFor("Bonjour,")

        // The live duel (an invented one against Léa, as in DuelScreenshotsTest): both players on top.
        rule.activityRule.scenario.onActivity { ViewModelProvider(it)[AppViewModel::class.java].liveDuelRequest = "demo" }
        // The 3-2-1 counts down (it used to stay on 5 until the words came).
        rule.waitUntil(20_000) { rule.onAllNodes(hasTestTag("duelIntro")).fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(6_000) { has("3") || has("2") }
        waitFor("Passer · +20 s", 20_000)
        checkHint("Duel, mot 1")
        shot("11-duel")
        Thread.sleep(4_500)
        checkHint("Duel, mot 2")
        rule.waitUntil(30_000) { rule.onAllNodes(hasTestTag("duelResult")).fetchSemanticsNodes().isNotEmpty() }
        shot("13-duel-resultat")
        rule.onNodeWithTag("rematch").assertIsDisplayed()
        rule.onNodeWithContentDescription("Quitter").performClick()
        waitFor("Bonjour,")

        // Classique with both hints shown.
        rule.onNodeWithText("Classique").performScrollTo().performClick()
        waitFor("Lancer une partie")
        rule.onNodeWithText("Lancer une partie").performClick()
        waitFor("votre réponse")
        rule.onNodeWithText("Indice").performClick()
        rule.waitForIdle()
        if (has("Indice 2")) rule.onNodeWithText("Indice 2").performClick()
        rule.waitUntil(5_000) { has("« ", substring = true) }
        Thread.sleep(800)
        checkHint("Classique, indices révélés")
        shot("09-classique-indice")
        rule.onNodeWithContentDescription("Fermer").performClick()
        waitFor("Bonjour,")

        // Today's word (a public card seeded on the emulators, with a long hint), both hints shown.
        val play = rule.onNode((hasText("Jouer") or hasText("Reprendre")) and !isSelectable() and hasClickAction())
        runCatching { play.performScrollTo() }
        play.performClick()
        waitFor("Valider", 20_000)
        // Three wrong answers stay in the game, crossed out: they must not be cut off by the hints.
        WRONG.forEach { word ->
            word.forEach { rule.onNodeWithContentDescription(it.toString()).performClick() }
            rule.onNodeWithText("Valider").performClick()
            // 1.7.2: a guess in the first seconds waits for the server's 1.5 s minimum (and may be tried twice).
            rule.waitUntil(15_000) { has(word) && !has("Vérification…") }
            // The server takes one guess per second.
            Thread.sleep(1_500)
        }
        rule.onNodeWithText("Indice", substring = true).performClick()
        // First hint: the vowels light up, and the line under the board says so.
        rule.waitUntil(5_000) { has("Les voyelles du mot s’allument", substring = true) }
        Thread.sleep(800)
        shot("13-mot-du-jour-voyelles")
        rule.onNodeWithText("Indice 2", substring = true).performClick()
        rule.waitUntil(5_000) { has("« ", substring = true) }
        Thread.sleep(800)
        checkHint("Mot du jour, indices révélés")
        shot("12-mot-du-jour-indice")
        // Then each Lettre places the next vowel in the word.
        rule.waitUntil(5_000) { has("Lettre", substring = true) }
        rule.onNodeWithText("Lettre", substring = true).performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasContentDescription("Lettres : P, A, R, P, L", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Lettre", substring = true).performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasContentDescription("Lettres : P, A, R, A, P, L", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(800)
        checkHint("Mot du jour, deux lettres placées")
        shot("14-mot-du-jour-lettres")
        repeat(2) {
            rule.onNodeWithText("Lettre", substring = true).performClick()
            rule.waitForIdle(); Thread.sleep(1_500)
        }
        // The last one shows the word, after a confirmation, and ends the game.
        rule.waitUntil(5_000) { has("Afficher le mot", substring = true) }
        Thread.sleep(500)
        shot("15-mot-du-jour-derniere-lettre")
        rule.onNodeWithText("Afficher le mot", substring = true).performClick()
        rule.waitUntil(5_000) { has("Continuer") }
        rule.onAllNodes(hasText("Afficher le mot")).onLast().performClick()
        rule.waitUntil(20_000) { has("Voici le mot du jour.") }
        Thread.sleep(2_500)
        shot("16-mot-du-jour-revele")
        // 1.7.2 (Yasin 22 Dec): a new player (no Classique word found yet) just continues into Classique.
        rule.waitUntil(20_000) { has("Continuer") && rule.onAllNodes(hasTestTag("result.next")).fetchSemanticsNodes().isNotEmpty() }
        runCatching { rule.onNodeWithTag("result.next").performScrollTo() }
        Thread.sleep(800)
        shot("17-mot-du-jour-fin-jouer-en-classique")
    }

    /** The hint sentence (« … ») and the consonants sit above the answer line, with no scrolling. */
    private fun checkHint(where: String) {
        rule.waitForIdle()
        Thread.sleep(300)
        val answer = bounds(rule.onNodeWithContentDescription("Votre réponse :", substring = true))
        val hints = rule.onAllNodes(hasText("« ", substring = true)).fetchSemanticsNodes()
        assertTrue("$where : pas d’indice à l’écran", hints.isNotEmpty())
        hints.forEach { assertOnScreen("$where, indice", it.boundsInWindow, answer.top) }
        // The consonants, or the word with its placed vowels once the hints place them.
        val consonants = rule.onAllNodes(hasContentDescription("Consonnes :", substring = true)).fetchSemanticsNodes() +
            rule.onAllNodes(hasContentDescription("Lettres :", substring = true)).fetchSemanticsNodes()
        assertTrue("$where : consonnes cachées", consonants.any { it.boundsInWindow.height > 20f })
        // The wrong answers (Mot du jour) are whole, above the answer.
        WRONG.forEach { word ->
            rule.onAllNodes(hasText(word)).fetchSemanticsNodes().forEach { assertOnScreen("$where, mot raté $word", it.boundsInWindow, answer.top) }
        }
    }

    private fun checkClues(round: String) {
        val answer = bounds(rule.onNodeWithContentDescription("Votre réponse :", substring = true))
        listOf(1, 2).forEach { n ->
            val clue = rule.onNode(hasContentDescription("Indice $n :", substring = true))
            assertOnScreen("$round, indice $n au-dessus de la réponse", bounds(clue), answer.top)
        }
        val consonants = rule.onNode(hasContentDescription("Consonnes :", substring = true))
        assertTrue("$round : consonnes cachées", bounds(consonants).height > 20f)
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        Thread.sleep(700)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val dir = File(context.filesDir, "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun save() {
        val dir = File(context.filesDir, "shots").apply { mkdirs() }
        File(dir, "mesures.txt").writeText(notes.toString())
    }
}
