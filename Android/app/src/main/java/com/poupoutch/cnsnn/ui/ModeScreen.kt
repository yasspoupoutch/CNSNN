package com.poupoutch.cnsnn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.poupoutch.cnsnn.core.Card
import com.poupoutch.cnsnn.core.DuoGame
import com.poupoutch.cnsnn.core.WordEngine
import com.poupoutch.cnsnn.core.DuoRecord
import com.poupoutch.cnsnn.core.DuoWord
import com.poupoutch.cnsnn.core.Format
import com.poupoutch.cnsnn.core.ModeStat
import com.poupoutch.cnsnn.core.PlayMode
import com.poupoutch.cnsnn.core.SprintGame
import com.poupoutch.cnsnn.core.SurvivalGame
import com.poupoutch.cnsnn.core.records
import com.poupoutch.cnsnn.state.AppViewModel
import com.poupoutch.cnsnn.state.ModeViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min

/** Sprint, Survie and Double sens: the game board, keyboard and results of each mode. */
@Composable
fun ModeScreen(state: AppViewModel, mode: PlayMode, close: () -> Unit) {
    val game: ModeViewModel = viewModel()
    LaunchedEffect(Unit) { game.loadOnce(mode, state) }
    val haptics = rememberHaptics()
    var confirmQuit by remember { mutableStateOf(false) }
    // The Sprint clock never stops: back in the app, a Sprint whose time ran out ends at once.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) game.tick(state)
            if (event == Lifecycle.Event.ON_STOP) game.leaveApp(state)
        }
        lifecycle.addObserver(observer); onDispose { lifecycle.removeObserver(observer) }
    }
    if (mode == PlayMode.SPRINT) LaunchedEffect(Unit) {
        while (true) { delay(200); game.tick(state) }
    }
    val leave = { if (game.over || game.finished) close() else confirmQuit = true }
    BackHandler(onBack = leave)
    LaunchedEffect(game.mistakeTick) { if (game.mistakeTick > 0) haptics.retry() }
    LaunchedEffect(game.successTick) { if (game.successTick > 0) haptics.success() }
    // Sprint notes: higher with each word in a row, a chord at 5 and 8, three notes past the record, a low note for a mistake.
    val sound = rememberSoundContext()
    if (mode == PlayMode.SPRINT) {
        LaunchedEffect(game.successTick) {
            val sprint = game.sprint ?: return@LaunchedEffect
            if (game.successTick == 0) return@LaunchedEffect
            SprintSound.note(sound, sprint.streak)
            if (sprint.streak == 5 || sprint.streak == 8) SprintSound.chord(sound, sprint.streak)
            val best = game.previous.best(ModeStat.WORDS)
            if (best > 0 && sprint.found == best + 1) SprintSound.record(sound)
        }
        LaunchedEffect(game.mistakeTick) { if (game.mistakeTick > 0 && game.answerWrong) SprintSound.miss(sound) }
    }
    var rainTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { SprintSound.warmRecord() }
    // Sprint, a beaten record: « Nouveau record » first, then the results.
    val reduce = rememberReduceMotion()
    // The very first game sets a record too (« Premier record »).
    val recordShow = mode == PlayMode.SPRINT && !reduce && ModeStat.WORDS in game.beaten && (game.sprint?.found ?: 0) > 0
    var revealDone by remember { mutableStateOf(false) }
    val revealing = game.over && recordShow && !revealDone

    Box(Modifier.fillMaxSize()) {
        AmbientBackground(dimmed = !game.over)
        Column(Modifier.readableWidth().fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp)) {
            TopBar(game, mode, leave)
            game.version // Recomposes on every move: the core games are plain objects.
            if (!game.over) when (mode) {
                PlayMode.SPRINT -> game.sprint?.let { SprintBoard(state, game, it) }
                PlayMode.SURVIVAL -> game.survival?.let { SurvivalBoard(state, game, it) }
                PlayMode.DUO -> game.duo?.let { DuoBoard(state, game, it) }
            }
        }
        AnimatedVisibility(game.over, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
        }
        if (revealing) SprintRecordReveal((game.foundWord ?: "").uppercase(), game.sprint?.found ?: 0, game.previous.best(ModeStat.WORDS),
            rain = { rainTick++ }, done = { revealDone = true })
        AnimatedVisibility(game.over && !revealing, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { it }, exit = slideOutVertically { it }) {
            ModeResult(state, game, replay = { haptics.selection(); rainTick = 0; revealDone = false; game.begin(state) }, close = close, rain = { rainTick++ }, revealed = recordShow && game.improved(ModeStat.WORDS))
        }
        if (rainTick > 0) androidx.compose.runtime.key(rainTick) { VowelRain() }
        PseudoOfferOnResult(state, ready = game.over && !revealing)
    }

    if (confirmQuit) AlertDialog({ confirmQuit = false },
        title = { Text(if (mode == PlayMode.SPRINT) "Arrêter le sprint ?" else "Quitter la partie ?") },
        text = { Text(when (mode) {
            PlayMode.SPRINT -> "La partie est comptée avec les mots déjà trouvés."
            PlayMode.SURVIVAL -> "Vous pouvez la reprendre plus tard depuis l’accueil, ou l’abandonner : elle sera comptée telle quelle."
            PlayMode.DUO -> "Vous pouvez la reprendre plus tard (le chrono continue), ou l’abandonner : les manches restantes compteront comme perdues."
        }) },
        confirmButton = {
            TextButton({ confirmQuit = false; game.quit(state) }) { Text(if (mode == PlayMode.SPRINT) "Arrêter" else "Abandonner", color = Palette.red) }
        },
        dismissButton = {
            Row {
                if (mode != PlayMode.SPRINT) TextButton({ confirmQuit = false; close() }) { Text("Plus tard") }
                TextButton({ confirmQuit = false }) { Text("Continuer") }
            }
        })
}

@Composable
private fun TopBar(game: ModeViewModel, mode: PlayMode, leave: () -> Unit) {
    game.version // The core games are plain objects: each part re-reads them after every move.
    Box(Modifier.fillMaxWidth().height(56.dp)) {
        IconButton(leave, Modifier.align(Alignment.CenterStart)) { Icon(Icons.Filled.Close, "Quitter") }
        Column(Modifier.align(Alignment.Center).semantics(mergeDescendants = true) { heading() }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(mode.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            val duo = game.duo
            Text(when (mode) {
                PlayMode.SPRINT -> "90 secondes"
                PlayMode.SURVIVAL -> if (game.resumed) "Partie reprise" else "3 vies"
                PlayMode.DUO -> if (duo == null) "" else "Manche ${minOf(duo.round + 1, duo.duos.size)} sur ${duo.duos.size}"
            }, fontSize = 12.sp, color = Palette.tertiary)
        }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) {
            when (mode) {
                PlayMode.SPRINT -> Pill(Format.number(game.sprint?.found ?: 0), "Mots")
                PlayMode.SURVIVAL -> Hearts(game.survival?.lives ?: SurvivalGame.MAX_LIVES, game.lifeLostTick, game.lifeGainedTick)
                PlayMode.DUO -> {
                    var tick by remember { mutableIntStateOf(0) }
                    LaunchedEffect(Unit) { while (true) { delay(500); tick++ } }
                    tick
                    Pill(Format.clock(game.duo?.playMs(game.elapsedMs) ?: 0), "Chrono")
                }
            }
        }
    }
}

@Composable
internal fun Pill(value: String, label: String) {
    Surface(shape = RoundedCornerShape(50), color = Palette.fill1) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
            .semantics { contentDescription = "$label : $value" })
    }
}

@Composable
private fun Hearts(lives: Int, lost: Int, gained: Int) {
    val reduce = rememberReduceMotion()
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(lost, gained) {
        if (!reduce && (lost > 0 || gained > 0)) { pulse.snapTo(if (gained > 0 && lost == 0) 1.25f else 0.8f); pulse.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 400f)) }
    }
    Surface(shape = RoundedCornerShape(50), color = Palette.fill1) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).semantics(mergeDescendants = true) { contentDescription = "$lives vie${if (lives > 1) "s" else ""} sur ${SurvivalGame.MAX_LIVES}" },
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(SurvivalGame.MAX_LIVES) { index ->
                val full = index < lives
                Icon(if (full) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, null, Modifier.size(17.dp).scale(if (index == lives - 1 || index == lives) pulse.value else 1f),
                    tint = if (full) Palette.red else Palette.tertiary)
            }
        }
    }
}

/** The answers not found: the words passed, then the one the time or the last life ended on. */
private fun missedWords(game: ModeViewModel): List<String> {
    val words = mutableListOf<String>()
    game.sprint?.let { sprint ->
        words += sprint.missed
        sprint.card?.let { if (sprint.remainingMs(game.elapsedMs) == 0 && words.lastOrNull() != it.wordFull) words += it.wordFull }
    }
    game.survival?.let { survival ->
        words += survival.missed
        survival.card?.let { if (survival.lives == 0 && words.lastOrNull() != it.wordFull) words += it.wordFull }
    }
    return words
}

/** 1.7.2 (Yasin 22 Dec): each missed word with its hint, the last 3 (the card has no room for more). */
@Composable
private fun MissedList(game: ModeViewModel) {
    val words = missedWords(game)
    if (words.isEmpty()) return
    val used = game.sprint?.used ?: game.survival?.used ?: emptyList<String>()
    Column(Modifier.padding(top = 8.dp).testTag("mode.result.missed"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (words.size > 1) "Les réponses manquées" else "La réponse manquée", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Palette.tertiary)
        words.takeLast(3).forEach { word ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(word.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Palette.secondary, textAlign = TextAlign.Center)
                com.poupoutch.cnsnn.core.ModeCatalogue.hint(word, used)?.let {
                    Text("« $it »", style = Type.serifItalic(12), color = Palette.tertiary, textAlign = TextAlign.Center, maxLines = 2)
                }
            }
        }
        if (words.size > 3) Text("et ${words.size - 3} autre${if (words.size > 4) "s" else ""}", fontSize = 11.sp, color = Palette.tertiary)
    }
}

internal fun missedSentence(words: List<String>): String? =
    if (words.isEmpty()) null
    else (if (words.size > 1) "Les réponses manquées : " else "La réponse manquée : ") + words.joinToString(", ") { "« $it »" } + "."

// ---- Boards

@Composable
private fun ColumnScope.SprintBoard(state: AppViewModel, game: ModeViewModel, sprint: SprintGame) {
    game.version // The core games are plain objects: each part re-reads them after every move.
    SprintClock { sprint.remainingMs(game.elapsedMs) }
    // The record holder for the bar (cached: at most 2 reads every 15 minutes).
    LaunchedEffect(Unit) { state.refreshSprintLeader() }
    // The record's ghost moves on its own: re-read twice a second.
    var ghostTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(500); ghostTick++ } }
    ghostTick
    SprintRecordBar(sprint.found, sprint.streak, sprint.accuracy, game.previous.best(ModeStat.WORDS), state.sprintLeader, state.uid, game.successTick,
        game.ghostCount(game.elapsedMs), Modifier.padding(top = 12.dp))
    sprint.card?.let { Clue(it) }
    Controls(state, game, "Passer · −5 s", "Passer ce mot, 5 secondes de pénalité")
}

@Composable
private fun SprintClock(remaining: () -> Int) {
    // Only the clock re-reads the time five times a second, not the whole board and keyboard.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(200); tick++ } }
    tick
    val remainingMs = remaining()
    val seconds = (remainingMs + 999) / 1000
    val low = remainingMs <= 10_000
    val haptics = rememberHaptics()
    val reduce = rememberReduceMotion()
    LaunchedEffect(seconds) { if (seconds in 1..5) haptics.key() }
    // No tween here: the clock moves every 200 ms anyway, and an animation restarted five times a
    // second never lets the screen settle (Compose tests time out waiting for it on a slow emulator).
    val progress = remainingMs / SprintGame.DURATION_MS.toFloat()
    val beat by animateFloatAsState(if (low && !reduce && seconds % 2 == 0) 1.06f else 1f, tween(250), label = "beat")
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp, end = 4.dp).semantics(mergeDescendants = true) { contentDescription = "Temps restant : $seconds secondes" },
        verticalAlignment = Alignment.CenterVertically) {
        Text(Format.clock(seconds * 1000), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = if (low) Palette.red else Palette.foreground,
            modifier = Modifier.width(56.dp).scale(beat))
        LinearProgressIndicator(progress = { progress }, Modifier.weight(1f).height(6.dp), color = if (low) Palette.red else Palette.foreground,
            trackColor = Palette.fill1, strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {})
    }
}

@Composable
private fun ColumnScope.SurvivalBoard(state: AppViewModel, game: ModeViewModel, survival: SurvivalGame) {
    game.version // The core games are plain objects: each part re-reads them after every move.
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat("${survival.found}", if (survival.found > 1) "mots trouvés" else "mot trouvé", Modifier.weight(1f))
        Stat("${survival.level}", "niveau", Modifier.weight(1f))
        Stat(survival.card?.difficulty?.label ?: "—", "difficulté", Modifier.weight(1f))
    }
    val left = SurvivalGame.BONUS_EVERY - survival.found % SurvivalGame.BONUS_EVERY
    Text(if (left == 1) "Encore 1 mot pour regagner une vie" else "Une vie regagnée tous les ${SurvivalGame.BONUS_EVERY} mots",
        fontSize = 12.sp, color = Palette.tertiary, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
    survival.card?.let { Clue(it) }
    Controls(state, game, "Passer · −1 vie", "Passer ce mot, une vie en moins")
}

@Composable
private fun ColumnScope.DuoBoard(state: AppViewModel, game: ModeViewModel, duo: DuoGame) {
    game.version // The core games are plain objects: each part re-reads them after every move.
    val current = duo.duo ?: return
    // Both clues must show without scrolling, even on a small phone (Galaxy S9): they keep their room,
    // and the consonants above take what is left, smaller if need be.
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val compact = maxHeight < 360.dp
        val density = LocalDensity.current
        var cluesHeight by remember { mutableIntStateOf(0) }
        val consonants = current.consonants
        val base = if (consonants.length > 4) 64 else 84
        val top = if (compact) 6.dp else 18.dp
        val subtitle = if (compact) 0.dp else 16.dp
        val gap = if (compact) 10.dp else 16.dp
        // A little air under the clues, so the second card never touches the answer line.
        val room = maxHeight - with(density) { cluesHeight.toDp() } - top - subtitle - gap - 12.dp
        // The serif line takes about 1.2 × its size (line height and font padding), times the font scale.
        val fitted = (room.value / 1.2f / density.fontScale).toInt()
        val size = if (cluesHeight == 0) base else fitted.coerceIn(40, base)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(consonants, style = Type.serif(size), letterSpacing = 4.sp, maxLines = 1,
                modifier = Modifier.padding(top = top).semantics { contentDescription = "Consonnes : " + WordEngine.spoken(consonants) })
            if (!compact) Text("Deux mots, les mêmes consonnes", fontSize = 12.sp, color = Palette.tertiary)
            Column(Modifier.padding(top = gap).onSizeChanged { cluesHeight = it.height }, verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)) {
                DuoClue(1, current.first, duo.found[duo.round][0], duo.roundComplete, compact)
                DuoClue(2, current.second, duo.found[duo.round][1], duo.roundComplete, compact)
            }
        }
    }
    if (duo.roundComplete) {
        PrimaryButton(if (duo.finished) "Voir le résultat" else "Manche suivante", Modifier.padding(bottom = 12.dp)) { game.nextRound(state) }
    } else {
        AnswerLine(game.answer, game.mistakeTick, true, game.answerWrong, game.cursor) { game.placeCursor(it) }
        SkipChip("Passer la manche", "Passer la manche et voir les mots") { game.skip(state) }
        LetterKeyboard(press = { game.press(it) }, delete = { game.delete() }, clear = { game.clear() }, moveCursor = { game.moveCursor(it) }, submit = { game.submit(state) }, enabled = true)
    }
}

@Composable
private fun DuoClue(number: Int, word: DuoWord, found: Boolean, revealed: Boolean, compact: Boolean) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = if (found) Palette.fill2 else Palette.fill1,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (found) Palette.mint.copy(alpha = 0.5f) else Palette.line)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp).semantics(mergeDescendants = true) {
            contentDescription = "Indice $number : ${word.hint}" + when { found -> ". Trouvé : ${word.word}"; revealed -> ". Réponse : ${word.word}"; else -> "" }
        }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(26.dp).background(if (found) Palette.mint else Palette.fill2, CircleShape), contentAlignment = Alignment.Center) {
                Text("$number", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (found) Palette.ink else Palette.secondary)
            }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(word.hint, style = Type.serifItalic(if (compact) 17 else 19))
                // The answer's room is kept from the start: finding a word does not push the board around.
                Box(Modifier.heightIn(min = if (compact) 32.dp else 38.dp), contentAlignment = Alignment.CenterStart) {
                    AnimatedContent(found || revealed, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "duo") { shown ->
                        if (shown) VowelReveal(word.word.uppercase(), found, Modifier.padding(top = 4.dp), maxSize = if (compact) 22f else 26f, width = 230f)
                        else Text("à trouver", fontSize = 12.sp, color = Palette.tertiary, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun ColumnScope.Clue(card: Card) {
    Box(Modifier.weight(1f).fillMaxWidth()) { ClueText(card) }
}

@Composable
private fun ClueText(card: Card) {
    val reduce = rememberReduceMotion()
    // The whole clue shows without scrolling, even on a small phone with bigger system text (Galaxy S9, 6 Dec):
    // the theme and the clue take their natural height first, the consonants get the room left, sized to it.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tight = maxHeight < 260.dp
        AnimatedContent(card, Modifier.fillMaxSize(), transitionSpec = {
            if (reduce) fadeIn() togetherWith fadeOut() else (fadeIn(tween(220)) + slideInVertically { it / 8 }) togetherWith fadeOut(tween(120))
        }, contentKey = { it.id }, label = "card") { shown ->
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                val consonants = shown.wordNoVowels
                val base = if (consonants.length > 9) 52 else if (consonants.length > 5) 64 else 84
                val lines = WordEngine.lines(consonants).size
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = if (tight) 4.dp else 10.dp), contentAlignment = Alignment.Center) {
                    // The largest size whose lines, really measured (font padding and system font scale included), fit the height.
                    val shownLines = WordEngine.lines(consonants).joinToString("\n")
                    val measurer = rememberTextMeasurer()
                    val room = constraints.maxHeight
                    val size = remember(shownLines, room, base) {
                        var s = if (lines > 1) minOf(base, 50) else base
                        while (s > 12 && measurer.measure(shownLines, Type.serif(s).copy(letterSpacing = 3.sp), softWrap = false).size.height > room) s -= 1
                        s
                    }
                    BoardLetters(consonants, size, modifier = Modifier.semantics { contentDescription = "Consonnes : " + WordEngine.spoken(consonants) })
                }
                Text("${shown.category.label} · ${shown.difficulty.label}", fontSize = 12.sp, color = Palette.tertiary, modifier = Modifier.padding(top = 4.dp))
                // A three-line expression keeps room for its letters (Galaxy S9: Le Fabuleux Destin d’Amélie Poulain): a smaller clue.
                Text("« ${shown.hint} »", style = Type.serifItalic(if (lines >= 3) 17 else if (tight) 20 else 22), textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = if (tight) 6.dp else 12.dp, bottom = 6.dp, start = 10.dp, end = 10.dp))
            }
        }
    }
}

@Composable
private fun Controls(state: AppViewModel, game: ModeViewModel, skip: String, skipLabel: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            AnswerLine(game.answer, game.mistakeTick, true, game.answerWrong, game.cursor, game.passed, game.passedTick) { game.placeCursor(it) }
            if (game.mode == PlayMode.SPRINT) FlyingWord(game.foundWord, game.successTick, Modifier.matchParentSize().padding(horizontal = 24.dp))
        }
        SkipChip(skip, skipLabel) { game.skip(state) }
    }
    LetterKeyboard(press = { game.press(it) }, delete = { game.delete() }, clear = { game.clear() }, moveCursor = { game.moveCursor(it) }, submit = { game.submit(state) }, enabled = !game.finished)
}

@Composable
internal fun SkipChip(text: String, label: String, action: () -> Unit) {
    val haptics = rememberHaptics()
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        AssistChip({ haptics.selection(); action() }, { Text(text) }, Modifier.semantics { contentDescription = label }, shape = RoundedCornerShape(50),
            colors = AssistChipDefaults.assistChipColors(containerColor = Palette.fill1, labelColor = Palette.secondary))
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier, highlight: Boolean = false) {
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = Palette.fill1, border = androidx.compose.foundation.BorderStroke(1.dp, Palette.line)) {
        Column(Modifier.padding(vertical = 8.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = if (highlight) Palette.mint else Palette.foreground)
            Text(label, fontSize = 11.sp, color = Palette.tertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---- Results

@Composable
private fun ModeResult(state: AppViewModel, game: ModeViewModel, replay: () -> Unit, close: () -> Unit, rain: () -> Unit = {}, revealed: Boolean = false) {
    val mode = game.mode
    val haptics = rememberHaptics()
    val reduce = rememberReduceMotion()
    val sound = rememberSoundContext()
    val mainKey = mode.mainRecord
    val records = state.progress.records(mode)
    val celebrate = remember { Animatable(if (reduce) 1f else 0.85f) }
    // Sprint: the score counts up word by word (null: the final score), then the game record line and a glowing Rejouer.
    val sprintShow = mode == PlayMode.SPRINT && !reduce
    val personalBefore = game.previous.best(ModeStat.WORDS)
    var counted by remember { mutableStateOf<Int?>(if (sprintShow) 0 else null) }
    var gold by remember { mutableStateOf(false) }
    var near by remember { mutableStateOf(!sprintShow) }
    var glowing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!sprintShow) {
            if (game.improved(mainKey)) { haptics.success(); if (!reduce) { delay(250); celebrate.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f)) } }
            return@LaunchedEffect
        }
        // One note per word, higher and higher. Passing the old record turns the score gold, plays the
        // record notes and lets the gold vowels fall. About 2 to 4 seconds; the buttons work all along.
        val total = game.sprint?.found ?: 0
        val improved = game.improved(mainKey)
        delay(500)
        for (value in 1..total) {
            counted = value
            SprintSound.note(sound, min(value, SprintSound.steps)); haptics.key()
            if (improved && value == personalBefore + 1) {
                gold = true
                launch { celebrate.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f)) }
                // « Nouveau record » already played the record notes and the rain.
                if (!revealed) { SprintSound.record(sound); haptics.success(); rain(); delay(700) }
            }
            delay(if (value < total - 3) 110 else 220)
        }
        counted = null
        if (!improved && mainKey in game.beaten) haptics.success()
        delay(400)
        near = true; glowing = true
    }
    val now = game.elapsedMs
    val (kicker, value, unit) = when (mode) {
        PlayMode.SPRINT -> { val found = game.sprint?.found ?: 0; Triple(if ((game.sprint?.remainingMs(now) ?: 0) == 0) "Temps écoulé !" else "Sprint arrêté", found, if (found > 1) "mots trouvés en 90 s" else "mot trouvé en 90 s") }
        PlayMode.SURVIVAL -> Triple(if ((game.survival?.lives ?: 0) == 0) "Plus de vies…" else "Partie terminée", game.survival?.level ?: 1, "niveau atteint")
        PlayMode.DUO -> { val solved = game.duo?.solved ?: 0; Triple(if (game.duo?.perfect == true) "Parfait, 10 sur 10 !" else "Partie terminée", solved, if (solved > 1) "paires trouvées" else "paire trouvée") }
    }
    val tiles: List<Pair<String, String>> = when (mode) {
        PlayMode.SPRINT -> game.sprint?.let { listOf("${it.bestCombo}" to "meilleur combo", "${it.accuracy} %" to "précision", "${it.skips}" to (if (it.skips > 1) "passés" else "passé")) }
        PlayMode.SURVIVAL -> game.survival?.let { listOf("${it.found}" to (if (it.found > 1) "mots trouvés" else "mot trouvé"), "${it.mistakes}" to (if (it.mistakes > 1) "erreurs" else "erreur"), Format.number(records.best(ModeStat.WORDS)) to "meilleur parcours") }
        PlayMode.DUO -> game.duo?.let { listOf(Format.clock(it.playMs(now)) to "temps", "${it.wordsFound}/${it.duos.size * 2}" to "réponses", "${it.errors}" to (if (it.errors > 1) "erreurs" else "erreur")) }
    } ?: emptyList()
    Surface(Modifier.fillMaxWidth().padding(horizontal = 8.dp).navigationBarsPadding().padding(bottom = 8.dp), shape = RoundedCornerShape(40.dp),
        color = Palette.surfaceHigh, border = androidx.compose.foundation.BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.3f), Palette.border)))) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(kicker, style = Type.serifItalic(24), color = Palette.secondary)
            val shown = counted ?: value
            val goldNumber = mode == PlayMode.SPRINT && (gold || (!sprintShow && game.improved(mainKey)))
            Text(Format.number(shown), fontSize = 60.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp, modifier = Modifier.padding(top = 4.dp),
                color = if (goldNumber) Palette.accent else Palette.foreground,
                style = androidx.compose.ui.text.TextStyle(shadow = if (goldNumber) androidx.compose.ui.graphics.Shadow(Palette.accent.copy(alpha = 0.45f), blurRadius = 28f) else null))
            Text(unit, fontSize = 13.sp, color = Palette.tertiary)
            if (mode == PlayMode.SPRINT) ResultRecordBar(shown, personalBefore, state.sprintLeader, state.uid, goldNumber, Modifier.padding(top = 14.dp).padding(horizontal = 6.dp))
            Row(Modifier.padding(top = if (mode == PlayMode.SPRINT) 10.dp else 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                tiles.forEach { (v, l) ->
                    Surface(Modifier.weight(1f), shape = RoundedCornerShape(20.dp), color = Palette.fill1) {
                        Column(Modifier.padding(vertical = 12.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(v, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(l, fontSize = 12.sp, color = Palette.tertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Box(Modifier.padding(top = 14.dp)) {
                when {
                    // Until the count passes the old record.
                    game.improved(mainKey) && sprintShow && !gold -> Text("Record : " + recordText(mode, personalBefore),
                        color = Palette.secondary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    game.improved(mainKey) -> Row(Modifier.scale(celebrate.value), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.EmojiEvents, null, tint = Palette.mint)
                        Text("Nouveau record personnel", color = Palette.mint, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(start = 6.dp))
                    }
                    mainKey in game.beaten -> Text("Premier record établi", color = Palette.secondary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    else -> Text("Record : " + recordText(mode, records.best(mainKey)),
                        color = Palette.secondary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
            // "Plus que 3 mots pour battre Inès": the game record, when someone else holds it.
            val leader = state.sprintLeader
            if (mode == PlayMode.SPRINT && leader != null && leader.uid != state.uid && leader.best >= value) {
                val missing = leader.best - value + 1
                val nearAlpha by animateFloatAsState(if (near) 1f else 0f, tween(400), label = "near")
                Text("Plus que $missing mot${if (missing > 1) "s" else ""} pour battre ${leader.username}", style = Type.serifItalic(21), color = Palette.accent,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp).alpha(nearAlpha))
            }
            MissedList(game)
            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TonalButton("Accueil", Modifier.weight(1f), onClick = close)
                val pulse = if (glowing) {
                    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "rejouer")
                    transition.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(700), androidx.compose.animation.core.RepeatMode.Reverse), label = "glow").value
                } else 0f
                PrimaryButton("Rejouer", Modifier.weight(1f).drawBehind {
                    if (pulse > 0f) {
                        val r = 16.dp.toPx() * pulse
                        drawRoundRect(Brush.radialGradient(listOf(Palette.accent.copy(alpha = 0.5f * pulse), Color.Transparent), center, size.width / 2 + r),
                            androidx.compose.ui.geometry.Offset(-r, -r), androidx.compose.ui.geometry.Size(size.width + 2 * r, size.height + 2 * r),
                            androidx.compose.ui.geometry.CornerRadius(size.height / 2 + r))
                    }
                }, onClick = replay)
            }
            Spacer(Modifier.height(10.dp))
            Text("Record personnel : il ne compte pas dans les classements du mot du jour.", fontSize = 11.sp, color = Palette.tertiary, textAlign = TextAlign.Center)
        }
    }
}

/** The record a mode is judged on: words in Sprint, the level in Survie, pairs then time in Double sens. */
internal val PlayMode.mainRecord: String get() = when (this) { PlayMode.SPRINT -> ModeStat.WORDS; PlayMode.SURVIVAL -> ModeStat.LEVEL; PlayMode.DUO -> ModeStat.DUO }

/** A mode's main record in words: "12 mots", "niveau 4", "4 paires en 1:32". */
internal fun recordText(mode: PlayMode, value: Int): String = when (mode) {
    PlayMode.SPRINT -> "${Format.number(value)} mot" + if (value > 1) "s" else ""
    PlayMode.SURVIVAL -> "niveau ${maxOf(1, value)}"
    PlayMode.DUO -> if (value <= 0) "aucun" else {
        val solved = DuoRecord.solved(value)
        "$solved paire" + (if (solved > 1) "s" else "") + " en " + Format.clock(DuoRecord.seconds(value) * 1000)
    }
}
