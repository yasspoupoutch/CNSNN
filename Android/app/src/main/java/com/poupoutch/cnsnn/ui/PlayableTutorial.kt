package com.poupoutch.cnsnn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.core.Format
import com.poupoutch.cnsnn.core.WordEngine
import com.poupoutch.cnsnn.state.AppViewModel
import kotlinx.coroutines.delay

/** First launch since 1.7.1 (same as iOS PlayableTutorialView): three example words, easy to hard, played at once.
 *  Many consonants read on their own (PRINTEMPS); few consonants make it hard (ORANGE teaches the Indice, AVION
 *  lets the player use it alone). Nothing is recorded or sent; the real Mot du jour comes next. */
object PlayableTutorial {
    data class Word(val consonants: String, val word: String, val clue: String, val clueShown: Boolean,
                    val level: String, val bubble: String, val stuckBubble: String? = null)
    val words = listOf(
        Word("PRNTMPS", "PRINTEMPS", "La saison des fleurs.", true, "MOT 1 · FACILE",
            "Les voyelles ont disparu ! Retrouvez le mot et tapez-le en entier."),
        Word("RNG", "ORANGE", "Un fruit, et une couleur.", false, "MOT 2 · PLUS DUR",
            "Plus de phrase cette fois, et le chrono tourne.",
            "Pas évident ? Touchez Indice : les voyelles du mot s’allument et une phrase vous aide."),
        Word("VN", "AVION", "Il vole dans le ciel.", false, "MOT 3 · DIFFICILE",
            "Dernier mot, le plus dur ! Bloqué ? Vous savez quoi faire : l’indice."),
    )
    const val STUCK_AFTER_MS = 10_000L
}

/** [finish] true: "Jouer le Mot du jour", the real daily game opens next. */
@Composable
fun PlayableTutorialScreen(state: AppViewModel, finish: (Boolean) -> Unit) {
    val haptics = rememberHaptics()
    var index by rememberSaveable { mutableIntStateOf(0) }
    var answer by rememberSaveable { mutableStateOf("") }
    var startedAt by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var foundMs by rememberSaveable { mutableStateOf<Int?>(null) }
    var hints by rememberSaveable { mutableIntStateOf(0) }
    var stuck by rememberSaveable { mutableStateOf(false) }
    var wrong by rememberSaveable { mutableStateOf(false) }
    var ended by rememberSaveable { mutableStateOf(false) }
    var signingIn by rememberSaveable { mutableStateOf(false) }
    val word = PlayableTutorial.words[index]
    val steps = WordEngine.placedVowels(word.word).steps
    val board = when {
        hints <= 1 -> word.consonants
        hints - 1 <= steps.size -> steps[hints - 2]
        else -> word.word
    }

    fun submit() {
        if (answer.isEmpty()) return
        if (WordEngine.matches(answer, word.word)) {
            haptics.success()
            foundMs = maxOf(1000, (System.currentTimeMillis() - startedAt).toInt())
        } else { haptics.retry(); wrong = true }
    }
    fun next() {
        haptics.selection()
        if (index + 1 < PlayableTutorial.words.size) {
            index++; answer = ""; hints = 0; stuck = false; wrong = false; foundMs = null; startedAt = System.currentTimeMillis()
        } else ended = true
    }
    fun takeHint() {
        haptics.selection()
        hints++; stuck = false
        // The last press shows the whole word: it counts as found, the tutorial goes on.
        val shown = if (hints <= 1) word.consonants else if (hints - 1 <= steps.size) steps[hints - 2] else word.word
        if (shown == word.word) { answer = word.word; submit() }
    }

    LaunchedEffect(foundMs, index) {
        if (foundMs == null || ended) return@LaunchedEffect
        delay(1200)
        next()
    }
    LaunchedEffect(index) {
        if (word.stuckBubble == null) return@LaunchedEffect
        delay(PlayableTutorial.STUCK_AFTER_MS)
        if (foundMs == null && hints == 0) stuck = true
    }
    // Signed in to an existing account from here: that player already knows the game. Only a change counts, since
    // a signed-in player can open the tutorial again from Profil.
    val wasAnonymous = rememberSaveable { state.isAnonymous }
    LaunchedEffect(state.isAnonymous) { if (wasAnonymous && !state.isAnonymous) finish(false) }
    BackHandler { finish(false) }

    Box(Modifier.fillMaxSize().testTag("tutorial")) {
        AmbientBackground()
        Column(Modifier.readableWidth().fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            TopBar(index, foundMs != null, ended, startedAt, existing = { signingIn = true }, skip = { finish(false) })
            // No "Bravo / Mot suivant" page any more (Yasin, build 59: taps for nothing): the word lights up in place,
            // then the next one comes by itself.
            val page = if (ended) 2 else 0
            AnimatedContent(page to index, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tuto", modifier = Modifier.weight(1f)) { (shown, _) ->
                when (shown) {
                    0 -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Kicker(word.level, modifier = Modifier.padding(top = 10.dp))
                        val bubble = if (stuck && hints == 0) word.stuckBubble ?: word.bubble else word.bubble
                        Text(bubble, color = Palette.onAccent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 18.dp).padding(top = 12.dp).fillMaxWidth()
                                .background(Palette.accent, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("tutorial.bubble"))
                        val pop by androidx.compose.animation.core.animateFloatAsState(if (foundMs != null) 1.08f else 1f,
                            androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 400f), label = "pop")
                        Text(if (foundMs != null) highlighted(word.word) else androidx.compose.ui.text.AnnotatedString(board),
                            style = Type.serif(72), maxLines = 1, softWrap = false, letterSpacing = 4.sp,
                            modifier = Modifier.padding(top = 22.dp).graphicsLayer { scaleX = pop; scaleY = pop }.semantics { contentDescription = "Consonnes : " + word.consonants.toList().joinToString(", ") })
                        if (word.clueShown || hints > 0) {
                            Text("« ${word.clue} »", style = Type.serifItalic(18), color = if (hints > 0) Palette.accent else Palette.secondary,
                                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp).padding(top = 8.dp))
                        }
                        AnswerUnderline(answer, wrong, Modifier.padding(horizontal = 40.dp).padding(top = 20.dp))
                        androidx.compose.animation.AnimatedVisibility(foundMs != null,
                            enter = androidx.compose.animation.scaleIn(initialScale = 0.6f) + fadeIn()) {
                            Text("✓ Bravo !", color = Palette.mint, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                        }
                        if (index > 0) HintPill(pulsing = stuck && hints == 0, enabled = hints <= steps.size) { takeHint() }
                        Spacer(Modifier.weight(1f))
                        // The keyboard reaches 9 dp past its parent's sides (bleed), made for the game's padded column: here
                        // the column has no side padding, so it went off the screen (S9, build 60: P and M cut).
                        Box(Modifier.padding(horizontal = 12.dp)) {
                        LetterKeyboard(press = { letter -> wrong = false; if (letter != " ") answer += letter },
                            delete = { wrong = false; answer = answer.dropLast(1) }, submit = { submit() }, enabled = true,
                            clear = { answer = "" }, lit = if (hints > 0) WordEngine.vowels(word.word) else "")
                        }
                    }
                    else -> Column(Modifier.fillMaxSize().padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Vous savez jouer !", style = Type.serif(44), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 64.dp))
                        SectionCard(Modifier.fillMaxWidth().padding(top = 28.dp)) {
                            Kicker("MOT DU JOUR")
                            Text("Le même mot pour tout le monde, un nouveau chaque jour. Le plus rapide est en tête du classement.",
                                fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        PrimaryButton("Jouer le Mot du jour", Modifier.testTag("tutorial.daily")) { finish(true) }
                        TextButton({ finish(false) }, Modifier.padding(bottom = 12.dp).heightIn(min = 48.dp)) {
                            Text("Plus tard", color = Palette.foreground, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
    if (signingIn) SignInDialog(state) { signingIn = false }
}

@Composable
private fun TopBar(index: Int, found: Boolean, ended: Boolean, startedAt: Long, existing: () -> Unit, skip: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (index == 0 && !found && !ended) TextButton(existing, Modifier.testTag("existing-account"), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp)) {
                Text("J’ai déjà un compte", color = Palette.secondary, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.semantics { contentDescription = "Mot ${index + 1} sur ${PlayableTutorial.words.size}" }) {
            PlayableTutorial.words.indices.forEach { i ->
                val color = when {
                    i < index || (i == index && (found || ended)) -> Palette.mint
                    i == index -> Palette.accent
                    else -> Palette.fill2
                }
                Box(Modifier.width(26.dp).height(6.dp).background(color, RoundedCornerShape(3.dp)))
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            when {
                ended -> {}
                index == 0 -> TextButton(skip, Modifier.testTag("tutorial.skip")) { Text("Passer", color = Palette.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
                !found -> {
                    var now by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
                    LaunchedEffect(startedAt) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
                    Text(Format.clock(maxOf(0, (now - startedAt).toInt())), fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        modifier = Modifier.background(Palette.fill1, RoundedCornerShape(18.dp)).padding(horizontal = 13.dp, vertical = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun AnswerUnderline(answer: String, wrong: Boolean, modifier: Modifier) {
    Column(modifier.fillMaxWidth().semantics { contentDescription = "Votre réponse : $answer" }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
            if (answer.isEmpty()) Text("votre réponse", color = Palette.tertiary, fontSize = 17.sp)
            else Text(answer, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp, maxLines = 1, softWrap = false,
                color = if (wrong) Palette.red else Palette.foreground)
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.25f)))
    }
}

@Composable
private fun HintPill(pulsing: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "hint")
    val ring by pulse.animateFloat(1f, 0.35f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "ring")
    val reduce = rememberReduceMotion()
    Box(Modifier.padding(top = 14.dp)) {
        TextButton(onClick, enabled = enabled, modifier = Modifier.testTag("tutorial.hint")
            .background(Palette.fill1, RoundedCornerShape(22.dp))
            .then(if (pulsing) Modifier.border(2.5.dp, Palette.accent.copy(alpha = if (reduce) 1f else ring), RoundedCornerShape(22.dp)) else Modifier)
            .heightIn(min = 44.dp)) {
            Text("Indice", color = Palette.foreground, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 8.dp))
        }
    }
}
