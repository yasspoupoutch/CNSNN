package com.poupoutch.cnsnn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.poupoutch.cnsnn.core.ChallengeFormat
import com.poupoutch.cnsnn.core.ChallengeGame
import com.poupoutch.cnsnn.core.ChallengeRules
import com.poupoutch.cnsnn.core.DuelBolts
import com.poupoutch.cnsnn.core.DuelLog
import com.poupoutch.cnsnn.core.DuelMode
import com.poupoutch.cnsnn.core.LiveDuel
import com.poupoutch.cnsnn.core.LiveDuelInvite
import com.poupoutch.cnsnn.core.LiveDuelRules
import com.poupoutch.cnsnn.core.Site
import com.poupoutch.cnsnn.data.CloudError
import com.poupoutch.cnsnn.share.Share
import com.poupoutch.cnsnn.state.AppViewModel
import com.poupoutch.cnsnn.state.DuelStore
import com.poupoutch.cnsnn.state.LiveDuelViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Duel en direct, the Android twin of the iPhone's LiveDuelView: looking for an opponent (or waiting for
// a friend with a link), the 3-2-1, the words with both players face to face on top, the result with its
// Éclairs and the rematch (notes/duel/nouvel-ecran, notes/duel/recap-duel-interactif.md).

@Composable
fun LiveDuelScreen(state: AppViewModel, start: String, playChallenge: (String) -> Unit = {}, close: () -> Unit) {
    val duelVm: LiveDuelViewModel = viewModel()
    LaunchedEffect(Unit) { duelVm.loadOnce(start, state) }
    val haptics = rememberHaptics()
    var confirmQuit by remember { mutableStateOf(false) }
    // The clock moves the 3-2-1, the chrono and the result on its own: a new frame 4 times a second.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(250); tick++ } }
    tick
    // Read here and passed down: a part of the screen whose inputs did not change is skipped, so a clock read
    // inside it would stay frozen (the 3-2-1 stuck on 5).
    val now = duelVm.nowMs
    val wallNow = System.currentTimeMillis()
    val uid = state.uid
    val duel = duelVm.duel
    val duelState = if (duel != null && uid != null && duelVm.phase == LiveDuelViewModel.Phase.Live) duel.state(uid, now) else null
    val leave = {
        if (duelState == LiveDuel.State.Countdown || duelState == LiveDuel.State.Playing) confirmQuit = true
        else { duelVm.leave(state); close() }
    }
    BackHandler(onBack = leave)
    LaunchedEffect(duelVm.mistakeTick) { if (duelVm.mistakeTick > 0) haptics.retry() }
    LaunchedEffect(duelVm.successTick) { if (duelVm.successTick > 0) haptics.success() }
    val context = LocalContext.current
    LaunchedEffect(duelVm.foundTick) { if (duelVm.foundTick > 0) DuelSound.found(context) }
    LaunchedEffect(Unit) { DuelSound.warmWord(context) }
    // The opponent found a word: felt and heard, softly.
    LaunchedEffect(duelVm.scoredTick) { if (duelVm.scoredTick > 0) { haptics.burst(); DuelSound.scored(context) } }
    // Each emote has its sound: softer from the other player while the words are being played.
    LaunchedEffect(duelVm.theirEmoteAt) {
        if (duelVm.theirEmoteAt > 0) { haptics.selection(); duelVm.theirEmote?.let { DuelSound.emote(context, it, if (duelState == LiveDuel.State.Playing) 0.35f else 0.8f) } }
    }
    LaunchedEffect(duelVm.myEmoteAt) { if (duelVm.myEmoteAt > 0) duelVm.myEmote?.let { DuelSound.emote(context, it, 0.6f) } }
    LaunchedEffect(tick) {
        duelVm.checkRematch(state)
        if (duelState == LiveDuel.State.Finished) duelVm.finishChrono(state)
    }
    val opponent = if (duel != null && uid != null && !duel.isOpen) duel.theirs(uid) else null
    // "Trouvé !": the line and its lightning, once per duel, when enough of the five seconds is left.
    var introducing by remember { mutableStateOf("") }
    var introduced by rememberSaveable { mutableStateOf("") }
    val intro = duel != null && duelState == LiveDuel.State.Countdown && introduced != duel.id && (introducing == duel.id || (duel.startMs ?: 0) - now > DUEL_INTRO_S * 1000 + 700)
    if (intro) introducing = duel!!.id
    // When the minute began, kept while its page fades out.
    val searching = duelVm.phase as? LiveDuelViewModel.Phase.Searching
    var sinceMs by remember { mutableLongStateOf(0L) }
    if (searching != null) sinceMs = searching.sinceMs

    Box(Modifier.fillMaxSize()) {
        AmbientBackground(dimmed = duelVm.phase == LiveDuelViewModel.Phase.Live && duelState != LiveDuel.State.Countdown)
        // From "found" to the first word: the lightning, both players, the 3-2-1.
        AnimatedVisibility(duelState == LiveDuel.State.Countdown, enter = EnterTransition.None, exit = fadeOut(tween(250))) {
            if (duel != null && uid != null) key(duel.id) {
                DuelArrival(state, duel.mine(uid), duel.theirs(uid), (((duel.startMs ?: 0) - now + 999) / 1000).coerceIn(1, 5).toInt(),
                    if (duel.mode == DuelMode.CHRONO) "1 minute, les mêmes mots pour les deux.\nCelui qui en trouve le plus gagne." else "Mêmes 5 mots, au même moment.\nChaque mot passé ajoute 20 s.",
                    plays = intro, duelVm.myShownEmote(wallNow), duelVm.theirShownEmote(wallNow), strike = { haptics.burst(); DuelSound.strike(context) }, done = { introduced = duel.id }) {
                    EmoteRow(duelVm.emotes(state), !intro && duelVm.emoteReady(wallNow), 48.dp) { duelVm.send(it, state) }
                }
            }
        }
        BoxWithConstraints(Modifier.readableWidth().fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp)) {
        // A short phone (or bigger letters): while playing, the title gives its place to the face to face, or the word would have none.
        val short = maxHeight < 650.dp + ((LocalDensity.current.fontScale - 1f).coerceAtLeast(0f) * 150).dp
        val folded = short && (duelState == LiveDuel.State.Playing || duelState == LiveDuel.State.Finished)
        val scored = duelState == LiveDuel.State.Playing && duel?.mode == DuelMode.WORDS && wallNow - duelVm.scoredAt < 1_800
        Column(Modifier.fillMaxSize()) {
            if (!folded) Box(Modifier.fillMaxWidth().height(56.dp)) {
                IconButton(leave, Modifier.align(Alignment.CenterStart)) { Icon(Icons.Filled.Close, "Quitter") }
                AnimatedContent(scored, Modifier.align(Alignment.Center), transitionSpec = { fadeIn() togetherWith fadeOut() using SizeTransform(clip = false) },
                    contentAlignment = Alignment.Center, label = "title") { news ->
                    if (news && opponent != null) Text("${opponent.name} vient de marquer !", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Palette.onAccent, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 52.dp).background(Palette.accent, RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("duelScored"))
                    else if (duelState !is LiveDuel.State.Over) Text(if (duelVm.mode == DuelMode.CHRONO) "Duel · 1 minute" else "Duel en direct", fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                        modifier = Modifier.semantics { heading() })
                }
            }
            if (searching != null || duelState == LiveDuel.State.Countdown) Box(Modifier.fillMaxSize()) {
                androidx.compose.animation.AnimatedVisibility(searching != null, enter = EnterTransition.None, exit = fadeOut(tween(240))) { DuelSearch((LiveDuelRules.SEARCH_MS - (wallNow - sinceMs)).coerceAtLeast(0)) }
            } else when (val phase = duelVm.phase) {
                LiveDuelViewModel.Phase.Connecting -> Centered { CircularProgressIndicator(color = Palette.secondary); Line("Connexion…") }
                is LiveDuelViewModel.Phase.Searching -> Unit
                LiveDuelViewModel.Phase.Nobody -> DuelNobody(state, again = { duelVm.searchAgain(state) }, invite = { duelVm.restart("link", state) }, yoyo = { duelVm.restart("yoyo", state) }) { duelVm.leave(state); playChallenge(it) }
                LiveDuelViewModel.Phase.Waiting -> Waiting(duelVm)
                LiveDuelViewModel.Phase.Live -> if (duel != null && uid != null && duelState != null) Live(state, duelVm, duel, uid, duelState, now, wallNow, short, if (folded) leave else null, scored, playChallenge)
                    else Centered { CircularProgressIndicator(color = Palette.secondary) }
                is LiveDuelViewModel.Phase.Failed -> Centered {
                    Text(phase.message, textAlign = TextAlign.Center, color = Palette.secondary, modifier = Modifier.padding(horizontal = 20.dp))
                    TonalButton("Réessayer", Modifier.padding(top = 20.dp)) { duelVm.restart(duelVm.start.ifEmpty { start }, state) }
                }
            }
        }
        }
    }

    if (confirmQuit) AlertDialog({ confirmQuit = false },
        title = { Text("Quitter le duel ?") },
        text = { Text("Quitter maintenant fait perdre le duel.") },
        confirmButton = { TextButton({ confirmQuit = false; duelVm.leave(state); close() }) { Text("Abandonner", color = Palette.red) } },
        dismissButton = { TextButton({ confirmQuit = false }) { Text("Continuer à jouer") } })
}

@Composable
private fun Centered(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally, content = content)
}

@Composable
private fun Line(text: String) {
    Text(text, fontSize = 14.sp, color = Palette.secondary, textAlign = TextAlign.Center, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 10.dp))
}

@Composable
private fun Waiting(duelVm: LiveDuelViewModel) {
    val context = LocalContext.current
    val code = duelVm.duel?.code
    Centered {
        DuelGlyph(64)
        if (duelVm.mode == DuelMode.CHRONO) Kicker("Chrono 1 minute", DuelBlue.text, Modifier.padding(top = 14.dp))
        Text("Envoyez ce code à un ami", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
        Text(code ?: "······", fontSize = 44.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp, color = Duel.text,
            modifier = Modifier.padding(top = 10.dp).semantics { contentDescription = "Code : " + (code?.toList()?.joinToString(" ") ?: "") })
        if (code != null) DuelButton("Envoyer le lien", Modifier.padding(top = 18.dp).testTag("shareLiveDuel")) { Share.plain(context, LiveDuelInvite.shareText(code, duelVm.mode)) }
        Row(Modifier.padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Duel.soft)
            Spacer(Modifier.width(8.dp))
            Text("En attente de votre ami…", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Duel.soft)
        }
        Line("Il a 15 minutes pour ouvrir le lien ou taper le code dans Duel › Défier un ami. Gardez cet écran ouvert : le duel démarre dès qu’il arrive.")
    }
}

@Composable
private fun ColumnScope.Live(state: AppViewModel, duelVm: LiveDuelViewModel, duel: LiveDuel, uid: String, duelState: LiveDuel.State, now: Long, wallNow: Long,
                             short: Boolean, leave: (() -> Unit)?, scored: Boolean, playChallenge: (String) -> Unit) {
    duelVm.version // The core game is a plain object: re-read after every move.
    val game = duelVm.game ?: return
    val chrono = duel.mode == DuelMode.CHRONO
    val emoteReady = duelVm.emoteReady(wallNow)
    when (duelState) {
        // Behind the title, over the whole screen: DuelArrival.
        LiveDuel.State.Countdown -> Unit
        LiveDuel.State.Playing -> {
            Versus(state, duelVm, duel, uid, game, now, wallNow, leave, scored)
            val card = game.card
            if (card == null) Centered { CircularProgressIndicator(color = Palette.secondary); Line(if (chrono) "Tous les mots sont trouvés !" else "Envoi de votre temps…") }
            else {
                Clue(card)
                AnswerLine(duelVm.answer, duelVm.mistakeTick, true, duelVm.answerWrong, duelVm.cursor, duelVm.passed, duelVm.passedTick) { duelVm.placeCursor(it) }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    EmoteRow(duelVm.emotes(state), emoteReady, 40.dp, Modifier.weight(1f)) { duelVm.send(it, state) }
                    val haptics = rememberHaptics()
                    AssistChip({ haptics.selection(); duelVm.skip(state) }, { Text(if (chrono) "Passer" else "Passer · +20 s") }, Modifier.testTag("duelSkip")
                        .semantics { contentDescription = if (chrono) "Passer ce mot" else "Passer ce mot, 20 secondes de pénalité" }, shape = RoundedCornerShape(50),
                        colors = AssistChipDefaults.assistChipColors(containerColor = Palette.fill1, labelColor = Palette.secondary))
                }
                LetterKeyboard(press = { duelVm.press(it, state.uid) }, delete = { duelVm.delete() }, clear = { duelVm.clear() },
                    moveCursor = { duelVm.moveCursor(it) }, submit = { duelVm.submit(state) }, enabled = true)
            }
        }
        LiveDuel.State.Finished -> {
            Versus(state, duelVm, duel, uid, game, now, wallNow, leave, scored)
            Centered {
                if (chrono) {
                    Text("Fin de la minute !", style = Type.serifItalic(34))
                    Line("On compte les mots…")
                } else {
                    Text("Votre temps", fontSize = 14.sp, color = Palette.tertiary)
                    Text(ChallengeFormat.time(duel.scoreMs(duel.mine(uid)) ?: game.scoreMs(duel.startMs?.let { (now - it).coerceAtLeast(0) } ?: 0)), fontSize = 60.sp, fontWeight = FontWeight.Black)
                    val left = duel.leftToBeatMs(uid, now) ?: 0
                    Line("${duel.theirs(uid).name} doit finir en moins de ${ChallengeFormat.time(left)} pour vous battre.")
                    EmoteRow(duelVm.emotes(state), emoteReady, 48.dp, Modifier.padding(top = 26.dp)) { duelVm.send(it, state) }
                }
            }
        }
        LiveDuel.State.Waiting -> Centered { CircularProgressIndicator(color = Palette.secondary) }
        is LiveDuel.State.Over -> Result(state, duelVm, duel, uid, duelState.result, game, now, wallNow, short, playChallenge)
    }
}

/** Both players side by side, big, with what goes under each name. */
@Composable
private fun Faces(state: AppViewModel, duelVm: LiveDuelViewModel, duel: LiveDuel, uid: String, wallNow: Long, size: Dp, winner: String? = null, below: @Composable (LiveDuel.Side) -> Unit) {
    val mine = duel.mine(uid); val other = duel.theirs(uid)
    Box {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        DuelFace(state, mine, "Vous", size, duelVm.myShownEmote(wallNow),
            crowned = winner == mine.uid, faded = winner == other.uid) { below(mine) }
        DuelFace(state, other, other.name, size, duelVm.theirShownEmote(wallNow),
            crowned = winner == other.uid, faded = winner == mine.uid) { below(other) }
    }
    // Over the line, not in it: right in the middle even on a narrow phone.
    // The words' serif, as everywhere else in the app (no more logo letters: Yasin, 25 Dec).
    Text("vs", style = Type.serifItalic(30), color = Palette.tertiary, modifier = Modifier.align(Alignment.Center))
    }
}

/**
 * While playing: face to face, the words found by each, my word's number and the chrono. On a short phone ([leave]
 * given) it is one low line that also holds the cross and, for a moment, "X vient de marquer !".
 */
@Composable
private fun Versus(state: AppViewModel, duelVm: LiveDuelViewModel, duel: LiveDuel, uid: String, game: ChallengeGame, now: Long, wallNow: Long, leave: (() -> Unit)?, scored: Boolean) {
    val mine = duel.mine(uid); val other = duel.theirs(uid)
    val low = leave != null
    val chrono = duel.mode == DuelMode.CHRONO
    val found = maxOf(game.found, mine.found)
    val left = duel.leftMs(now)
    Row(Modifier.padding(top = if (low) 4.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
    if (leave != null) IconButton(leave) { Icon(Icons.Filled.Close, "Quitter") }
    // Not a Surface: it would cut the emotes, which are bigger than the line.
    // A glass card like the app's others.
    Box(Modifier.weight(1f).background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.04f))), RoundedCornerShape(24.dp))
        .border(1.dp, Palette.border, RoundedCornerShape(24.dp))) {
        Row(Modifier.padding(horizontal = if (low) 12.dp else 6.dp, vertical = if (low) 4.dp else 8.dp).semantics(mergeDescendants = true) {
            contentDescription = "Vous $found, ${other.name} ${other.found}" + if (other.quit) ", a quitté" else if (other.finished) ", a fini" else ""
        }, verticalAlignment = Alignment.CenterVertically) {
            DuelFace(state, mine, if (low) "" else "Vous", if (low) 36.dp else 46.dp, duelVm.myShownEmote(wallNow))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Score(found, found >= other.found)
                    Text("–", fontSize = 24.sp, color = Palette.tertiary)
                    Score(other.found, other.found > found)
                }
                val line = if (chrono) ChallengeFormat.time(left) else "MOT ${minOf(game.index + 1, ChallengeRules.WORDS)} / ${ChallengeRules.WORDS}  ·  ${ChallengeFormat.time(game.scoreMs(duelVm.elapsedMs))}"
                val news = if (!low) null else if (scored) "${other.name} vient de marquer !" else if (other.quit) "${other.name} est parti" else if (other.finished && !chrono) "${other.name} a fini" else null
                Text(news ?: line, fontSize = if (chrono && news == null) (if (low) 15.sp else 18.sp) else if (low) 11.sp else 12.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = if (news != null) 0.sp else 0.6.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (scored && news != null || chrono && left <= 10_000) Palette.accent else Palette.secondary, modifier = if (scored && news != null) Modifier.testTag("duelScored") else Modifier)
            }
            DuelFace(state, other, if (low) "" else if (other.quit) "parti" else if (other.finished && !chrono) "a fini" else other.name, if (low) 36.dp else 46.dp,
                duelVm.theirShownEmote(wallNow))
        }
    }
    }
}

/** A score that jumps when it goes up. */
@Composable
private fun Score(value: Int, ahead: Boolean) {
    val reduce = rememberReduceMotion()
    val scale = remember { Animatable(1f) }
    var last by remember { mutableIntStateOf(value) }
    LaunchedEffect(value) {
        if (value > last && !reduce) { scale.snapTo(1.45f); scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }
        last = value
    }
    Text("$value", fontWeight = FontWeight.Bold, fontSize = 30.sp, color = if (ahead) Palette.accent else Palette.foreground, modifier = Modifier.scale(scale.value))
}

@Composable
private fun ColumnScope.Result(state: AppViewModel, duelVm: LiveDuelViewModel, duel: LiveDuel, uid: String, result: LiveDuel.Result, game: ChallengeGame, now: Long, wallNow: Long,
                               short: Boolean, playChallenge: (String) -> Unit) {
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val me = duel.mine(uid)
    val other = duel.theirs(uid)
    val chrono = duel.mode == DuelMode.CHRONO
    LaunchedEffect(duel.id) {
        if (result == LiveDuel.Result.WON) haptics.success() else if (result == LiveDuel.Result.LOST) haptics.retry()
        duelVm.resend(state)
        duelVm.settle(result, state)
    }
    fun score(side: LiveDuel.Side) = when {
        side.quit -> "abandon"
        chrono -> "${side.found} mot${if (side.found > 1) "s" else ""}"
        else -> duel.scoreMs(side)?.let(ChallengeFormat::time) ?: "—"
    }
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        val winner = when (result) { LiveDuel.Result.WON -> me.uid; LiveDuel.Result.LOST -> other.uid; else -> null }
        // On a short phone everything is a little closer: the emotes stay in sight above the buttons.
        // Room above the faces for the emotes, which are taller.
        Spacer(Modifier.height(if (short) 12.dp else 26.dp))
        Faces(state, duelVm, duel, uid, wallNow, if (short) 72.dp else 92.dp, winner) { side ->
            Text(score(side), fontWeight = FontWeight.Bold, fontSize = 24.sp, maxLines = 1,
                color = if (side.uid == winner) Palette.mint else Palette.secondary, modifier = Modifier.padding(top = 2.dp))
        }
        Text(when (result) {
            LiveDuel.Result.WON -> "Victoire !"
            LiveDuel.Result.LOST -> if (me.quit) "Vous avez quitté le duel" else if (chrono) "${other.name} a trouvé plus de mots" else "${other.name} a été plus rapide"
            LiveDuel.Result.DRAW -> "Égalité !"
        }, style = Type.serifItalic(if (result == LiveDuel.Result.LOST) 30 else 42), textAlign = TextAlign.Center, modifier = Modifier.padding(top = if (short) 6.dp else 18.dp).testTag("duelResult"),
            color = when (result) { LiveDuel.Result.WON -> Palette.mint; LiveDuel.Result.LOST -> Palette.foreground; else -> Palette.foreground })
        if (other.quit) Text("${other.name} a quitté le duel.", fontSize = 13.sp, color = Palette.secondary, modifier = Modifier.padding(top = 4.dp))
        Gained(state, duelVm, duel, result, other, if (short) 4.dp else 14.dp)
        missedSentence(game.missed.take(5))?.let {
            Text(it, fontSize = 13.sp, color = Palette.tertiary, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp).padding(top = 12.dp))
        }
        if (!other.quit && !me.quit) {
            EmoteRow(duelVm.emotes(state), duelVm.emoteReady(wallNow), if (short) 46.dp else 58.dp, Modifier.padding(top = if (short) 6.dp else 24.dp)) { haptics.selection(); duelVm.send(it, state) }
            Text("Envoyez une réaction à ${other.name}", fontSize = 12.sp, color = Palette.secondary, modifier = Modifier.padding(top = if (short) 4.dp else 8.dp))
        }
        Spacer(Modifier.height(if (short) 8.dp else 16.dp))
    }
    var sending by remember(duel.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        duelVm.notice?.let { Text(it, fontSize = 13.sp, color = Palette.red, textAlign = TextAlign.Center) }
        fun wait(d: LiveDuel) = ((d.createdMs + LiveDuelRules.REMATCH_MS - now + 999) / 1000).coerceIn(0, 30)
        val rematch = duelVm.rematch
        when {
            rematch is LiveDuelViewModel.Rematch.Offered -> {
                Text("${other.name} veut sa revanche ! Encore ${wait(rematch.duel)} s.", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Palette.foreground)
                PrimaryButton("Accepter la revanche", Modifier.testTag("rematch"), enabled = !duelVm.rematchBusy) { haptics.selection(); duelVm.askRematch(state) }
            }
            rematch is LiveDuelViewModel.Rematch.Asked -> {
                Text("${other.name} a ${wait(rematch.duel)} s pour accepter.", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Palette.foreground)
                PrimaryButton("Revanche demandée…", Modifier.testTag("rematch"), enabled = false) {}
            }
            // They have left: the same words for both, whenever they come back within 48 h.
            rematch == LiveDuelViewModel.Rematch.Missed || other.quit -> {
                val sent = duel.id in state.duels.revenged
                Text(if (sent) "${other.name} a 48 h pour répondre." else "Jouez 5 mots maintenant : ${other.name} a 48 h pour répondre.", fontSize = 13.sp, color = Palette.secondary, textAlign = TextAlign.Center)
                PrimaryButton(if (sent) "Défi envoyé" else "Défier ${other.name}", Modifier.testTag("revenge48"), enabled = !sent && !sending) {
                    haptics.selection(); sending = true; duelVm.notice = null
                    scope.launch {
                        try { val made = state.duels.revenge(duel, state); duelVm.leave(state); playChallenge(made.id) }
                        catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; duelVm.notice = CloudError.message(e) }
                        finally { sending = false }
                    }
                }
            }
            else -> PrimaryButton("Revanche contre ${other.name}", Modifier.testTag("rematch"), enabled = !duelVm.rematchBusy) { haptics.selection(); duelVm.askRematch(state) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton("Nouvel adversaire", Modifier.weight(1f).testTag("liveDuelAgain")) { haptics.selection(); duelVm.restart("random", state) }
            GlassButton("Partager", Modifier.weight(1f)) { Share.plain(context, shareText(duel, uid, result)) }
        }
    }
}

/** What the duel brought: "+3 ⚡ éclairs · total 45", then the next place within reach. */
/** Half a line: the text stays on one line, a little smaller when the phone's letters are big. */
@Composable
internal fun HalfButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalButton(onClick, modifier.height(52.dp), shape = RoundedCornerShape(26.dp), contentPadding = PaddingValues(horizontal = 12.dp)) { OneLineTitle(text, 15, FontWeight.SemiBold, 0f) }
}

/** Half a line in glass, the app's quiet button next to the gold one. */
@Composable
private fun GlassButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    androidx.compose.material3.OutlinedButton(onClick, modifier.height(52.dp), shape = RoundedCornerShape(26.dp), contentPadding = PaddingValues(horizontal = 12.dp),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(containerColor = Palette.fill1, contentColor = Palette.foreground),
        border = BorderStroke(1.dp, Palette.border)) { OneLineTitle(text, 15, FontWeight.SemiBold, 0f) }
}

@Composable
private fun Gained(state: AppViewModel, duelVm: LiveDuelViewModel, duel: LiveDuel, result: LiveDuel.Result, other: LiveDuel.Side, gap: Dp) {
    val demo = duelVm.start.startsWith("demo")
    val gain = state.duels.gain?.takeIf { it.duel == duel.id } ?: if (demo) DuelStore.Gain(duel.id, 3, 45, true) else null
    // The room is kept from the start, so nothing jumps when the server has counted the duel.
    Column(Modifier.padding(top = gap).heightIn(min = 74.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (duelVm.againstYoyo) {
            Text(YOYO_NO_BOLTS, fontSize = 13.sp, color = Palette.secondary, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp).testTag("yoyoNoBolts"))
            return@Column
        }
        if (gain == null) return@Column
        if (!gain.counted) {
            if (result != LiveDuel.Result.DRAW) Text("Contre ${other.name}, les ${DuelBolts.PER_OPPONENT} premiers duels du jour comptent pour les éclairs.", fontSize = 13.sp, color = Palette.secondary,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
            else BoltText("${bolts(gain.total)} éclairs", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Palette.accent)
            return@Column
        }
        val won = gain.change > 0
        Row(Modifier.background(Palette.accent.copy(alpha = if (won) 0.13f else 0.06f), RoundedCornerShape(20.dp)).border(1.dp, Palette.accent.copy(alpha = if (won) 0.4f else 0.18f), RoundedCornerShape(20.dp))
            .padding(horizontal = 18.dp, vertical = 9.dp).semantics(mergeDescendants = true) {}.testTag("duelGain"), verticalAlignment = Alignment.CenterVertically) {
            val change = if (gain.change > 0) "+${gain.change}" else if (gain.change < 0) "−${-gain.change}" else "0"
            BoltText("$change ⚡", fontSize = 20.sp, fontWeight = FontWeight.Black, color = if (won) Palette.accent else Palette.foreground)
            Text("éclairs · total ${gain.total}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Palette.secondary, modifier = Modifier.padding(start = 8.dp))
        }
        val opened = gain.opened
        if (opened.isNotEmpty()) Row(Modifier.padding(top = 4.dp).testTag("emoteOpened"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (emote in opened) Image(painterResource(emotePicture(emote)), null, Modifier.size(30.dp))
            Text(opened.singleOrNull()?.let { "Nouvelle réaction : ${it.label}" } ?: "Nouvelles réactions !", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Palette.accent)
        }
        else state.duels.standing?.let { standing ->
            val next = standing.next
            BoltText(when {
                next == null -> "Vous êtes ${place(standing.rank)} du classement !"
                won || demo -> "Plus que ${bolts((next.bolts - gain.total).coerceAtLeast(1))} pour passer ${place(next.rank)}"
                else -> "${place(standing.rank)} sur ${standing.players} au classement"
            }, fontSize = 13.sp, color = Palette.secondary, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

private fun shareText(duel: LiveDuel, uid: String, result: LiveDuel.Result): String {
    val outcome = when (result) { LiveDuel.Result.WON -> "victoire"; LiveDuel.Result.LOST -> "belle bataille"; LiveDuel.Result.DRAW -> "égalité" }
    val score = if (duel.mine(uid).quit || duel.theirs(uid).quit) "" else ", " + DuelLog.score(duel, uid)
    return "⚡ Duel CNSNN${if (duel.mode == DuelMode.CHRONO) " · 1 minute" else ""} : $outcome$score\nÀ qui le tour ? ${Site.APP}"
}

/** Under the result of a duel against Yoyo (text to confirm with Yasin). */
internal const val YOYO_NO_BOLTS = "Contre Yoyo, c’est pour le plaisir : pas d’éclairs en jeu."
