package com.poupoutch.cnsnn.ui

import androidx.compose.ui.draw.shadow
import androidx.compose.ui.zIndex
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import kotlin.math.roundToInt
import com.poupoutch.cnsnn.core.TypedAnswer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key as HardKey
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.blur
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.poupoutch.cnsnn.BuildConfig
import com.poupoutch.cnsnn.core.Attempt
import com.poupoutch.cnsnn.core.Card
import com.poupoutch.cnsnn.core.CatchUp
import com.poupoutch.cnsnn.core.DailyScore
import com.poupoutch.cnsnn.core.Category
import com.poupoutch.cnsnn.core.DailyStanding
import com.poupoutch.cnsnn.core.Difficulty
import com.poupoutch.cnsnn.core.Format
import com.poupoutch.cnsnn.core.GameMode
import com.poupoutch.cnsnn.core.WordEngine
import com.poupoutch.cnsnn.data.CloudError
import com.poupoutch.cnsnn.share.Share
import com.poupoutch.cnsnn.state.AppViewModel
import com.poupoutch.cnsnn.state.GameViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun GameScreen(state: AppViewModel, mode: GameMode, category: Category?, difficulty: Difficulty?, catchUpDay: String? = null,
               tutorial: ((Boolean) -> Unit)? = null, openAfter: ((String) -> Unit)? = null, close: () -> Unit) {
    val game: GameViewModel = viewModel()
    LaunchedEffect(Unit) { if (tutorial != null) game.loadTutorial(TUTORIAL_CARD) else game.loadOnce(mode, category, difficulty, state, catchUpDay) }
    // First-launch tutorial: this page with an example word (TR), explained step by step.
    val targets = remember { TutorialTargets() }
    // A mode opened by the word just found (5th word: Survie…): its moment right here (Yasin, build 59).
    InGameUnlocks(state, active = mode == GameMode.CLASSIC && tutorial == null && catchUpDay == null, openAfter = openAfter)
    val demo = remember { TutorialDemo() }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalTutorialTargets provides targets.takeIf { tutorial != null }, LocalTutorialDemo provides demo.takeIf { tutorial != null }) {
            GameContent(state, game, mode, close)
        }
        if (tutorial != null) TutorialGameOverlay(targets, demo, revealHint = { game.revealHint(state) }, finish = tutorial)
    }
}

@Composable
private fun GameContent(state: AppViewModel, game: GameViewModel, mode: GameMode, close: () -> Unit) {
    // The local clock stops while the app is in the background (the daily clock is the server's).
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) game.pause() else if (event == Lifecycle.Event.ON_RESUME) game.resume()
        }
        lifecycle.addObserver(observer); onDispose { lifecycle.removeObserver(observer) }
    }
    // The Mot du jour's clock is the server's and keeps running: leaving a game in progress is asked first
    // (a back gesture is easily made by accident; audit 6 Dec).
    var confirmLeave by remember { mutableStateOf(false) }
    val leave = { if (mode == GameMode.DAILY && game.ranked && game.result == null && game.card != null) confirmLeave = true else close() }
    BackHandler(onBack = leave)
    var confirmSkip by remember { mutableStateOf(false) }
    /** The last hint of the Mot du jour shows the word and ends the game: asked once. */
    var confirmReveal by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    val result = game.result
    // A found daily word: back on the home page, the 12h reminder first (once), else Google Play's
    // rating prompt (from the 3rd found daily word, once per version), like the iPhone.
    LaunchedEffect(result?.id) {
        // Any finished daily (found, missed or revealed) offers the reminder once (1.6: before, only a found one).
        if (mode != GameMode.DAILY || game.catchUpDay != null || result == null) return@LaunchedEffect
        if (state.local.reminderOfferDue) state.reminderPending = true
        else if (result.correct && ReviewPrompt.isDue(state.progress.dailyWins, BuildConfig.VERSION_NAME, state.local.reviewAskedVersion)) state.reviewPending = true
    }

    // A word just found here (not one loaded from earlier, not shown by a hint) bursts into letters first;
    // on the ranked Mot du jour the place follows in big, then the sheet comes up.
    val reduceMotion = rememberReduceMotion()
    var celebration by remember { mutableStateOf<Long?>(null) }
    var veiled by remember { mutableStateOf(false) }
    var sheetShown by remember { mutableStateOf(true) }
    // Gold vowels when this Mot du jour finishes the Défi du jour (ResultSheet asks for them).
    var defiRain by remember { mutableStateOf(false) }
    LaunchedEffect(result?.id) {
        if (result?.correct == true && game.celebrate && !reduceMotion && !game.tutorial) {
            game.celebrate = false; sheetShown = false; celebration = System.nanoTime()
        } else { sheetShown = true; if (result == null) celebration = null }
    }
    // The board's letters leave once the celebration has drawn its first image (never a moment with no word).
    LaunchedEffect(celebration) { if (celebration == null) { game.bursting = false; veiled = false } }
    // The game blurs behind « Vous êtes 12e » (Android 12+; older phones get the darker veil only).
    val blurRadius by androidx.compose.animation.core.animateDpAsState(if (veiled) 18.dp else 0.dp, label = "blur")
    val soundContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { DuelSound.warmWord(soundContext.applicationContext) }

    Box(Modifier.fillMaxSize()) {
        AmbientBackground(dimmed = result == null)
        Column(Modifier.blur(blurRadius).readableWidth().fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp)) {
            TopBar(state, game, mode, leave) { reporting = true }
            when (val phase = game.phase) {
                GameViewModel.Phase.Loading -> Centered {
                    CircularProgressIndicator(color = Palette.secondary)
                    Text("Lancement du chrono officiel…", color = Palette.secondary, modifier = Modifier.padding(top = 16.dp))
                }
                is GameViewModel.Phase.Failed -> Centered {
                    Icon(Icons.Filled.WifiOff, null, Modifier.size(44.dp), tint = Palette.secondary)
                    Text("Mot du jour indisponible", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
                    Text(phase.message + " Le mot reste caché tant que le chrono officiel n’a pas démarré.", color = Palette.secondary,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, start = 12.dp, end = 12.dp))
                    PrimaryButton("Réessayer", Modifier.padding(top = 24.dp)) { game.retry(state) }
                    TextButton(close, Modifier.padding(top = 4.dp)) { Text("Retour") }
                }
                GameViewModel.Phase.Playing -> {
                    val card = game.card
                    if (card != null) Board(state, game, card, mode, revealWord = { confirmReveal = true }) { confirmSkip = true }
                    else if (result == null) Centered {
                        Icon(Icons.Outlined.Inventory2, null, Modifier.size(44.dp), tint = Palette.secondary)
                        Text("Aucune carte", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
                        Text("Aucune carte disponible pour ces filtres. Revenez en arrière pour les modifier.", color = Palette.secondary,
                            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                        TonalButton("Retour", Modifier.padding(top = 20.dp), onClick = close)
                    }
                }
            }
        }
        AnimatedVisibility(result != null, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
        }
        AnimatedVisibility(result != null && sheetShown, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { it }, exit = slideOutVertically { it }) {
            result?.let {
                ResultSheet(state, it, game.card, mode, game.finishedHere && game.wrongAnswers == 0 && game.hintsTaken == 0, game.standing,
                    game.pendingOfficial, game.ranked, game.usedHint, game.usedVowels, game.wrongAnswers, game.officialMs(it), catchUp = game.catchUpDay != null,
                    letters = game.lettersUsed, revealedWord = game.revealedWord, fresh = game.finishedHere, rain = { defiRain = true },
                    next = { game.next(state) }, close = close)
            }
        }
        if (defiRain) VowelRain(count = 110)
        PseudoOfferOnResult(state, ready = LocalTutorialDemo.current == null && result != null && sheetShown)
        // Yasin 24 Dec (thread "Améliorer le premier jour des nouveaux"): the reminder is offered right on the
        // Mot du jour result, 2 s after it shows, no longer at the first return home: since 1.7.2 a new player goes
        // straight from the Mot du jour into Classique, and the one who closes the app from there never saw it.
        // Once only; leaving within the 2 s keeps it pending for the home page, as before.
        ReminderOffer(state, due = mode == GameMode.DAILY && game.catchUpDay == null && LocalTutorialDemo.current == null &&
            result != null && sheetShown && !isTesting() && state.local.reminderOfferDue, waitMs = 2000)
        val word = game.card?.wordFull?.uppercase()
        celebration?.let { id ->
            if (word != null) androidx.compose.runtime.key(id) {
                WordCelebration(word, (game.placed ?: game.card?.wordNoVowels ?: "").uppercase(), game.boardBounds, showsRank = mode == GameMode.DAILY && game.ranked && game.catchUpDay == null,
                    standing = { game.standing }, showSheet = { sheetShown = true },
                    bravo = { Format.clock(game.result?.let { game.officialMs(it) } ?: 0) to state.streak }, started = { if (celebration == id) game.bursting = true }, veiled = { if (celebration == id) veiled = it },
                    ended = { if (celebration == id) celebration = null })
            }
        }
    }

    if (confirmSkip) AlertDialog({ confirmSkip = false },
        confirmButton = { TextButton({ confirmSkip = false; game.giveUp(state) }) { Text("Révéler le mot", color = Palette.red) } },
        dismissButton = { TextButton({ confirmSkip = false }) { Text("Continuer") } },
        title = { Text("Révéler le mot et terminer cette carte ?") })
    if (confirmReveal) AlertDialog({ confirmReveal = false },
        confirmButton = { TextButton({ confirmReveal = false; game.revealHint(state) }, Modifier.testTag("confirmReveal")) { Text("Afficher le mot") } },
        dismissButton = { TextButton({ confirmReveal = false }) { Text("Continuer") } },
        title = { Text("Afficher le mot ?") },
        text = { Text(if (mode == GameMode.DAILY) "La partie se termine et vous serez classé après ceux qui l’ont trouvé." else "Il comptera comme non trouvé.") })
    if (reporting) ReportDialog(state, game.card) { reporting = false }
    if (confirmLeave) AlertDialog({ confirmLeave = false },
        confirmButton = { TextButton({ confirmLeave = false; close() }, Modifier.testTag("confirmLeave")) { Text("Quitter") } },
        dismissButton = { TextButton({ confirmLeave = false }) { Text("Continuer") } },
        title = { Text("Quitter la partie ?") },
        text = { Text("Le chrono continue de tourner jusqu’à ce que vous trouviez le mot.") })
}

@Composable
private fun Centered(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally, content = content)
}

@Composable
private fun TopBar(state: AppViewModel, game: GameViewModel, mode: GameMode, close: () -> Unit, report: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(56.dp)) {
        IconButton(close, Modifier.align(Alignment.CenterStart)) { Icon(Icons.Filled.Close, "Fermer") }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(game.catchUpDay?.let { "Mot du " + Format.weekday(it) } ?: if (mode == GameMode.DAILY) "Mot du jour" else "Classique", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            game.card?.let { Text(it.difficulty.label, fontSize = 12.sp, color = Palette.tertiary) }
        }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
            val card = game.card
            if (card != null && game.result == null && listOf("seed-", "daily-", "secret-").none { card.id.startsWith(it) } && state.uid != null) {
                IconButton(report) { Icon(Icons.Outlined.Flag, "Signaler cette carte", tint = Palette.secondary) }
            }
            var tick by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) { while (true) { delay(500); tick++ } }
            val ms = game.result?.timeMs ?: if (game.phase == GameViewModel.Phase.Playing) game.elapsedMs.also { tick } else 0
            Surface(shape = RoundedCornerShape(50), color = Palette.fill1, modifier = Modifier.padding(end = 4.dp).tutorialTarget(TutorialTarget.CLOCK)) {
                Text(Format.clock(ms), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                    .semantics { contentDescription = "Chrono " + Format.clock(ms) })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Board(state: AppViewModel, game: GameViewModel, card: Card, mode: GameMode, revealWord: () -> Unit = {}, skip: () -> Unit) {
    val haptics = rememberHaptics()
    val consonants = card.wordNoVowels
    // The clue area scrolls on its own: the answer, the buttons and the keyboard always stay in view.
    // On a small phone the consonants shrink so the hint and the theme fit without scrolling.
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
    val available = maxHeight
    var content by remember { mutableIntStateOf(0) }
    var letters by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
    Column(Modifier.fillMaxWidth().onSizeChanged { content = it.height }, horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.tutorialTarget(TutorialTarget.BOARD), horizontalAlignment = Alignment.CenterHorizontally) {
            val demo = LocalTutorialDemo.current
            if (demo != null) {
                // The tutorial's example: the vowels slide in and out of TR.
                Box(Modifier.padding(top = 28.dp).heightIn(min = 96.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.runtime.key(demo.step, demo.hintShown) { MorphWord(demo.word, demo.from, 80) }
                }
            } else if (game.placed != null) {
                // The hints after the sentence: the word's vowels, in gold, take their places one by one.
                val placed = game.placed!!
                BoardLetters(placed, fitConsonants(if (placed.length > 9) 52 else if (placed.length > 5) 64 else 88, available, if (content == 0 || letters == 0) 0 else content - letters, WordEngine.lines(placed).size),
                    gold = true, modifier = Modifier.padding(top = if (available < 300.dp) 12.dp else 28.dp).onSizeChanged { letters = it.height }.boardSpot(game).semantics { contentDescription = "Lettres : " + WordEngine.spoken(placed) })
            } else {
                BoardLetters(consonants, fitConsonants(if (consonants.length > 9) 52 else if (consonants.length > 5) 64 else 88, available, if (content == 0 || letters == 0) 0 else content - letters, WordEngine.lines(consonants).size),
                    modifier = Modifier.padding(top = if (available < 300.dp) 12.dp else 28.dp).onSizeChanged { letters = it.height }.boardSpot(game).semantics { contentDescription = "Consonnes : " + WordEngine.spoken(consonants) })
            }
            Box(Modifier.padding(top = 18.dp).width(36.dp)) { Divider() }
            AnimatedVisibility(game.usedHint, enter = fadeIn() + slideInVertically { it / 3 }) {
                Text("« ${card.hint} »", style = Type.serifItalic(19), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 18.dp, start = 10.dp, end = 10.dp))
            }
        }
        FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            game.wrongGuesses.forEach { guess ->
                Text(WordEngine.normalize(guess), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, color = Palette.red,
                    textDecoration = TextDecoration.LineThrough,
                    modifier = Modifier.background(Palette.redSoft, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
        // The theme, near the consonants where the eyes are (the difficulty stays under the title).
        Text("Thème : " + card.category.label, fontSize = 12.sp, color = Palette.tertiary, maxLines = 1, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp).tutorialTarget(TutorialTarget.TITLE))
        if (mode == GameMode.DAILY && game.result == null) {
            val line = when {
                game.checking -> "Vérification…"
                game.notice != null -> game.notice!!
                game.usedVowels && !game.usedHint -> VOWELS_LIT
                game.catchUpDay != null -> "Rattrapage : compte dans la semaine avec 5 min en plus."
                else -> null
            }
            if (line != null) Text(line, fontSize = 12.sp, color = if (game.notice != null) Palette.secondary else if (line == VOWELS_LIT) Palette.accent else Palette.tertiary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            AnimatedVisibility(game.remainingText != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                Text(game.remainingText ?: "", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Palette.accent, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp).background(Palette.accent.copy(alpha = 0.14f), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 4.dp))
            }
        } else if (game.result == null && game.usedVowels && !game.usedHint) {
            // Classique: the same line after the first hint.
            Text(VOWELS_LIT, fontSize = 12.sp, color = Palette.accent, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        }
    }
    }
    }
    // 30 s on the Mot du jour without a hint, then 30 s after each hint: a small bubble points at Indice.
    var hintNudge by remember(card.id) { mutableStateOf(false) }
    if (mode == GameMode.DAILY && LocalTutorialDemo.current == null) LaunchedEffect(card.id, game.hintsTaken, game.hintAvailable) {
        hintNudge = false
        val from = if (game.hintsTaken > 0) game.elapsedMs else 0
        while (game.hintAvailable && game.result == null) {
            if (game.elapsedMs - from >= 30_000) { hintNudge = true; break }
            delay(1_000)
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        AnswerLine(game)
        Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // After 30 s without a hint, a small bubble on its left points at it (no room above,
            // under the answer); the buttons slide right to make room.
            AnimatedVisibility(hintNudge && game.hintAvailable && game.result == null, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                HintNudge()
            }
            AssistChip({ haptics.selection(); if (game.nextRevealsWord) revealWord() else game.revealHint(state) }, {
                // Indice 1 lights the word's vowels, Indice 2 shows the sentence, then (Mot du jour) each Lettre places the next
                // vowel in the word, the last one showing the word: 30 s each on the Mot du jour, free in Classique.
                val title = when {
                    !game.hintAvailable -> "Indices révélés"
                    game.nextRevealsWord -> "Afficher le mot"
                    game.usedHint -> "Lettre"
                    game.hintsTaken == 0 -> "Indice"
                    else -> "Indice 2"
                }
                Text(title + if (game.hintAvailable && !game.nextRevealsWord && game.ranked) "  +30 s" else "")
            }, Modifier.tutorialTarget(TutorialTarget.HINT), enabled = game.hintAvailable && !game.checking, shape = RoundedCornerShape(50),
                colors = AssistChipDefaults.assistChipColors(containerColor = Palette.fill1))
            // The Mot du jour has no Passer: the hints lead everyone to the word.
            if (mode != GameMode.DAILY || LocalTutorialDemo.current != null)
                AssistChip(skip, { Text("Passer") }, enabled = game.result == null && !game.checking, shape = RoundedCornerShape(50),
                    colors = AssistChipDefaults.assistChipColors(containerColor = Palette.fill1, labelColor = Palette.secondary))
        }
    }
    LetterKeyboard(press = { game.press(it) }, delete = { game.delete() }, submit = { game.submit(state) }, enabled = game.result == null && !game.checking,
        moveCursor = { game.moveCursor(it) }, lit = game.vowels ?: "")
    // Wrong guesses may be answered by the server a moment later: the buzz follows the shake.
    LaunchedEffect(game.mistakeTick) { if (game.mistakeTick > 0) haptics.retry() }
    LaunchedEffect(game.result?.id) { if (game.result?.correct == true) haptics.success() }
}

/** Where the board's letters are (the celebration completes and bursts the word there), hidden meanwhile. */
private fun Modifier.boardSpot(game: GameViewModel) = alpha(if (game.bursting) 0f else 1f).onGloballyPositioned { game.boardBounds = it.boundsInRoot() }

@Composable
private fun AnswerLine(game: GameViewModel) =
    AnswerLine(game.answer, game.mistakeTick, game.result == null, cursor = game.cursor, place = { game.placeCursor(it) })

/**
 * The typed answer, gold vowels, a caret, and a shake on each wrong guess; `wrong` keeps a wrong answer in red.
 * The caret sits at `cursor` (TypedAnswer), and a touch or a slide on the word moves it there with `place`.
 */
@Composable
fun AnswerLine(answer: String, mistakeTick: Int, active: Boolean, wrong: Boolean = false, cursor: Int? = null, passed: String? = null, passedTick: Int = 0, place: ((Int) -> Unit)? = null) {
    // "C'était : TOURNESOL" for two seconds after a pass, in place of "votre réponse": it never covers the
    // next clue, and the first letter typed replaces it (Yasin, 6 Dec 2026: it got in the way of fast players).
    var showPassed by remember { mutableStateOf(false) }
    LaunchedEffect(passedTick) { if (passedTick > 0 && passed != null) { showPassed = true; delay(2000); showPassed = false } }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(mistakeTick) {
        if (mistakeTick > 0) { shake.snapTo(0f); shake.animateTo(1f, tween(420)) }
    }
    val dx = (10 * sin(shake.value * PI * 4) * (1 - shake.value)).toFloat()
    var room by remember { mutableIntStateOf(0) }
    Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 24.dp).onSizeChanged { room = it.width }.offset(x = dx.dp)
        .drawBehind { drawLine(Palette.tertiary, androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(size.width, size.height), 2f) }
        .semantics { contentDescription = "Votre réponse : " + answer.ifEmpty { "vide" } },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (answer.isEmpty()) {
            if (showPassed && passed != null) {
                val text = "C’était : " + passed.uppercase()
                val size = fitToWidth(text, androidx.compose.material3.LocalTextStyle.current.merge(TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)), room - with(LocalDensity.current) { 16.dp.roundToPx() }, min = 9)
                Text(text, fontSize = size.sp, fontWeight = FontWeight.SemiBold, color = Palette.secondary, maxLines = 1, softWrap = false,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            } else {
                Text("votre réponse", style = Type.serifItalic(22), color = Palette.tertiary); if (active) Caret()
            }
            return@Row
        }
        val typed = TypedAnswer(answer, if (active) cursor else null)
        // A long answer (an expression) shrinks to stay whole on the line, the caret included.
        val start = if (answer.length > 14) 22 else 30
        val fit = fitToWidth(answer, androidx.compose.material3.LocalTextStyle.current.merge(TextStyle(fontSize = start.sp, fontWeight = FontWeight.Medium, letterSpacing = 2.sp)), room - with(LocalDensity.current) { 12.dp.roundToPx() }, min = 10)
        // Some phones draw with their own system font (Xiaomi's MiSans), wider than the one measured above: the
        // text as really laid out shrinks again until it stays on one line, whole (Ingrid's Sprint, 5 Dec 2026).
        var shrink by remember(answer, room) { mutableStateOf(1f) }
        val size = (fit * shrink).coerceAtLeast(9f).sp
        val letters: @Composable (String) -> Unit = { part ->
            if (part.isNotEmpty()) Text(if (wrong) highlighted(part, Palette.red, Palette.red) else highlighted(part), fontSize = size, fontWeight = FontWeight.Medium, letterSpacing = 2.sp, maxLines = 1, softWrap = false,
                onTextLayout = { layout ->
                    // hasVisualOverflow is wrong without soft wrap: compare the line's real end to the room given.
                    val cut = layout.lineCount > 1 || layout.getLineRight(0) > layout.size.width + 1
                    if (cut && fit * shrink > 9f) shrink *= 0.9f
                })
        }
        var width by remember { mutableIntStateOf(0) }
        Row(Modifier.onSizeChanged { width = it.width }.then(if (place == null || !active) Modifier else Modifier.pointerInput(answer) {
            // A touch, then a slide: the caret follows the finger, before the letter under it.
            awaitEachGesture {
                var change = awaitFirstDown()
                while (true) {
                    if (width > 0) place((change.position.x / width * answer.length).roundToInt())
                    change.consume()
                    change = awaitPointerEvent().changes.firstOrNull { it.id == change.id } ?: break
                    if (!change.pressed) break
                }
            }
        }), verticalAlignment = Alignment.CenterVertically) {
            letters(typed.before)
            if (active && typed.inside != null) Caret()
            letters(typed.after)
        }
        if (active && typed.inside == null) Caret()
    }
}

@Composable
private fun Caret() {
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { delay(530); visible = !visible } }
    Box(Modifier.padding(start = 2.dp).width(2.5.dp).height(30.dp).alpha(if (visible) 1f else 0f).background(Palette.foreground, RoundedCornerShape(2.dp)))
}

/**
 * AZERTY keyboard laid out like the phone's French one (Gboard, iPhone): same rows and key sizes, ⌫ at the
 * right end of the third row, a wide space bar with Valider where Enter goes, no dead zone between keys (a
 * touch in a gap goes to the nearest key) and the letter popping up above the finger. All keys grey; the word's vowels light up in gold
 * once the first hint is taken (lit).
 */
@Composable
fun LetterKeyboard(press: (String) -> Unit, delete: () -> Unit, submit: () -> Unit, enabled: Boolean, clear: (() -> Unit)? = null, moveCursor: ((Int) -> Unit)? = null,
                   lit: String = "") {
    val haptics = rememberHaptics()
    val rows = listOf("AZERTYUIOP", "QSDFGHJKLM", "WXCVBN")
    val rowHeight = 56.dp
    // A tablet or Chromebook with a keyboard attached: typing on it works like the keys on screen.
    val hardwareKeys = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { hardwareKeys.requestFocus() } }
    val keyModifier = Modifier
        .onKeyEvent { event -> enabled && hardwareKey(event, press, delete, submit, moveCursor) }
        .focusRequester(hardwareKeys)
        .focusable()
    // A background, not a Surface: a Surface clips, and the top row's popups go past the edge.
    Box(keyModifier.bleed(9.dp).fillMaxWidth().padding(bottom = 6.dp).background(Palette.surface.copy(alpha = 0.9f), RoundedCornerShape(28.dp))) {
        BoxWithConstraints(Modifier.padding(horizontal = 3.dp, vertical = 6.dp)) {
            val unit = maxWidth / 10
            Column {
                rows.take(2).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { letter -> Key(letter.toString(), letter in lit, unit, rowHeight, enabled, label = if (letter in lit) "$letter, voyelle du mot" else null) { haptics.key(); press(letter.toString()) } }
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    // Where the phone has ⇧: left empty, so W to N sit where the thumb expects them.
                    Spacer(Modifier.width(unit * 1.6f))
                    rows[2].forEach { letter -> Key(letter.toString(), letter in lit, unit, rowHeight, enabled, label = if (letter in lit) "$letter, voyelle du mot" else null) { haptics.key(); press(letter.toString()) } }
                    Spacer(Modifier.weight(1f))
                    Key("⌫", false, unit * 1.35f, rowHeight, enabled, label = "Effacer",
                        longPress = clear?.let { { haptics.retry(); it() } }) { haptics.key(); delete() }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    // Space for answers in several words (Les Aristochats); spaces are ignored when checking.
                    // Valider takes the last 2.2 keys: narrow enough that a thumb aiming at the space bar does not send the answer.
                    Key("espace", false, unit * 7.8f, rowHeight, enabled, label = "Espace",
                        slide = moveCursor?.let { move -> { steps: Int -> haptics.key(); move(steps) } }) { haptics.key(); press(" ") }
                    androidx.compose.material3.Button({ haptics.selection(); submit() }, Modifier.weight(1f).padding(horizontal = 3.dp).height(rowHeight - 10.dp),
                        enabled = enabled, shape = RoundedCornerShape(24.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) { Text("Valider", fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1) }
                }
            }
        }
    }
}

/** Letters (accents dropped), space, ⌫, Entrée and ← → from a hardware keyboard; true when used. */
private fun hardwareKey(event: KeyEvent, press: (String) -> Unit, delete: () -> Unit, submit: () -> Unit, moveCursor: ((Int) -> Unit)?): Boolean {
    if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return false
    when (event.key) {
        HardKey.Backspace -> { delete(); return true }
        HardKey.Enter, HardKey.NumPadEnter -> { if (event.nativeKeyEvent.repeatCount == 0) submit(); return true }
        HardKey.Spacebar -> { press(" "); return true }
        HardKey.DirectionLeft -> return moveCursor?.let { it(-1); true } ?: false
        HardKey.DirectionRight -> return moveCursor?.let { it(1); true } ?: false
    }
    val code = event.utf16CodePoint
    if (code <= 0) return false
    val letter = java.text.Normalizer.normalize(String(Character.toChars(code)), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").uppercase()
    if (letter.length != 1 || letter[0] !in 'A'..'Z') return false
    press(letter)
    return true
}

/** Widens past the screen's 12 dp margin (padding can't be negative): the keyboard runs edge to edge like the phone's. */
private fun Modifier.bleed(x: Dp) = layout { measurable, constraints ->
    val extra = x.roundToPx() * 2
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(placeable.width - extra, placeable.height) { placeable.place(-extra / 2, 0) }
}

/** One key: the whole cell takes the touch, the cap sits inside it with the phone's gaps around. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(text: String, vowel: Boolean, width: Dp, height: Dp, enabled: Boolean, label: String? = null, longPress: (() -> Unit)? = null,
                slide: ((Int) -> Unit)? = null, action: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(8.dp)
    val letter = text.length == 1 && text != "⌫"
    val face: Modifier = if (vowel) Modifier.background(Brush.verticalGradient(listOf(Palette.accentTop, Palette.accentBottom)), shape)
        else Modifier.background(if (pressed && !letter) Palette.fill2 else Palette.fill1, shape).border(1.dp, Palette.border, shape)
    // A slide along the key (space bar) moves the caret one letter every 12 dp, as on the phone's keyboard.
    val step = with(LocalDensity.current) { 12.dp.toPx() }
    Box(Modifier.width(width).height(height)
        .then(if (slide == null || !enabled) Modifier else Modifier.pointerInput(slide) {
            var travelled = 0f
            var moved = 0
            detectHorizontalDragGestures(onDragStart = { travelled = 0f; moved = 0 }) { change, amount ->
                change.consume()
                travelled += amount
                val steps = (travelled / step).toInt()
                if (steps != moved) { slide(steps - moved); moved = steps }
            }
        })
        .combinedClickable(interaction, indication = null, enabled = enabled, onClickLabel = label ?: text, onLongClick = longPress, onClick = action)
        .semantics { contentDescription = label ?: text }) {
        Box(Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 5.dp).then(face), contentAlignment = Alignment.Center) {
            if (text == "⌫") Icon(Icons.AutoMirrored.Filled.Backspace, null, Modifier.size(20.dp), tint = Palette.foreground)
            else Text(text, fontSize = if (text.length > 1) 15.sp else 24.sp, color = if (vowel) Palette.onAccent else Palette.foreground)
        }
        // The letter pops up above the finger, as on the phone's keyboard.
        if (letter && pressed) {
            Box(Modifier.align(Alignment.BottomCenter).offset(y = -height + 2.dp).width(width + 4.dp).height(56.dp).zIndex(1f)
                .shadow(6.dp, shape)
                .then(if (vowel) Modifier.background(Brush.verticalGradient(listOf(Palette.accentTop, Palette.accentBottom)), shape)
                      else Modifier.background(Palette.surface, shape).border(1.dp, Palette.border, shape)),
                contentAlignment = Alignment.Center) {
                Text(text, fontSize = 32.sp, color = if (vowel) Palette.onAccent else Palette.foreground)
            }
        }
    }
}

// ---- Result

@Composable
private fun ResultSheet(state: AppViewModel, result: Attempt, card: Card?, mode: GameMode, firstTry: Boolean, standing: DailyStanding?,
                        pending: Boolean, ranked: Boolean, usedHint: Boolean, usedVowels: Boolean, wrongAnswers: Int, officialMs: Int, catchUp: Boolean,
                        letters: Int = 0, revealedWord: Boolean = false, fresh: Boolean = false, rain: () -> Unit = {}, next: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    // The Défi du jour finished by this Mot du jour (Yasin 24 Dec, B): after the word's reveal, the 3-vowel sound,
    // a tick on each of its notes, the rain on its boom.
    val completesDefi = mode == GameMode.DAILY && !catchUp && fresh &&
        com.poupoutch.cnsnn.core.DefiProgress.complete(state.progress, result.dailyKey ?: com.poupoutch.cnsnn.core.DailySchedule.key())
    var ticks by remember { mutableIntStateOf(0) }
    val haptics = rememberHaptics()
    val reduceMotion = rememberReduceMotion()
    LaunchedEffect(completesDefi) {
        if (!completesDefi || ticks > 0) return@LaunchedEffect
        if (isTesting() || reduceMotion) { ticks = 3; return@LaunchedEffect }
        delay(1200)
        // Its own sound, not the found word's (Yasin 25 Dec): a kalimba note per tick, the choir on the rain.
        DuelSound.defiComplete(context)
        var clock = 0f
        DuelSound.DEFI_TICKS.forEachIndexed { index, note -> delay(((note - clock) * 1000).toLong()); clock = note; ticks = index + 1; haptics.key() }
        delay(((DuelSound.DEFI_BOOM - clock) * 1000).toLong())
        haptics.burst(); rain()
    }
    Surface(Modifier.fillMaxWidth().padding(horizontal = 8.dp).navigationBarsPadding().padding(bottom = 8.dp), shape = RoundedCornerShape(40.dp),
        color = Palette.surfaceHigh, border = androidx.compose.foundation.BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.3f), Palette.border)))) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(when { revealedWord -> if (mode == GameMode.DAILY) "Voici le mot du jour." else "Voici le mot."; !result.correct -> "Pas cette fois…"; firstTry -> "Du premier coup, sans indice."; else -> "Bravo ! Trouvé en ${Format.clock(result.timeMs)}." },
                // "Bravo !" first: a far place in the ranking left only the time, nothing kind (Yasin 15 Dec, build 60).
                style = Type.serifItalic(24), textAlign = TextAlign.Center, color = if (result.correct) Palette.mint else Palette.red)
            if (card != null) {
                VowelReveal(card.wordFull.uppercase(), result.correct, Modifier.padding(top = 10.dp))
                Text("« ${card.hint} »", color = Palette.secondary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                if (mode == GameMode.CLASSIC && result.correct && !revealedWord) CategoryStarLine(state.progress, card.id, card.category)
            }
            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (catchUp) {
                    // Counted: the real time, the hints (30 s each), then 5 minutes more.
                    ResultTile(Format.clock(DailyScore.catchUpScoreMs(result.timeMs, usedHint, result.correct, usedVowels, letters)), "compté", Modifier.weight(1f))
                    val penalty = DailyScore.penaltyMs(usedHint, usedVowels, letters)
                    ResultTile(if (penalty == 0) "non" else hintCost(penalty), if ((usedHint && usedVowels) || letters > 0) "indices" else "indice", Modifier.weight(1f))
                    ResultTile("${CatchUp.toPlay(state.catchUpDays())}", "à rattraper", Modifier.weight(1f))
                } else if (mode == GameMode.DAILY) {
                    // The official time: the hints add 30 s each, a lost day counts ten.
                    // Shown by the last hint: classed after the found words, on its own time.
                    if (revealedWord) ResultTile(Format.clock(result.timeMs), "mot révélé", Modifier.weight(1f))
                    else ResultTile(Format.clock(officialMs), when { !result.correct -> "compté"; usedHint && usedVowels -> "avec indices"; usedHint || usedVowels -> "avec indice"; else -> "temps" }, Modifier.weight(1f))
                    ResultTile("$wrongAnswers", if (wrongAnswers > 1) "erreurs" else "erreur", Modifier.weight(1f))
                    ResultTile("${state.streak}", "jours de série", Modifier.weight(1f))
                } else {
                    ResultTile(Format.clock(result.timeMs), "temps", Modifier.weight(1f))
                    ResultTile(Format.number(state.progress.correctAnswers), "mots trouvés", Modifier.weight(1f))
                    ResultTile("${state.progress.level}", "niveau", Modifier.weight(1f))
                }
            }
            if (catchUp) { if (pending) OfficialLine(result, null, true) }
            else if (mode == GameMode.DAILY && ranked) OfficialLine(result, standing, pending,
                com.poupoutch.cnsnn.core.DailyCheer.line(state.progress, result.dailyKey ?: com.poupoutch.cnsnn.core.DailySchedule.key()))
            else if (!catchUp && result.correct && result.timeMs == state.progress.bestTimeMs)
                Text("🏆 Votre meilleur temps", color = Palette.mint, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
            // 1.7.1 (Yasin 13 Dec): the Mot d'or moved to the home page; here, what brings the player back tomorrow
            // (the way to the welcome Mot d'or the first days, then the next badge, and the countdown).
            if (mode == GameMode.DAILY && !catchUp) NextGoalPanel(state.progress.dailyWins, Modifier.padding(top = 18.dp))
            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!catchUp) FilledTonalButton({ Share.result(context, result, card, mode) }, Modifier.height(56.dp), shape = RoundedCornerShape(28.dp)) {
                    Icon(Icons.Filled.Share, null, Modifier.size(18.dp)); Text("Partager", Modifier.padding(start = 8.dp))
                }
                val ends = mode == GameMode.DAILY
                // 1.7.1 (Yasin 13 Dec): today's word leads straight into the Phrase, else the Grille, while one is left.
                // 1.7.2 (Yasin 22 Dec): a new player (fewer than 5 Classique words) just continues into Classique.
                val beginner = ends && !catchUp && state.isClassicBeginner
                val defiNext = if (ends && !catchUp && !beginner) com.poupoutch.cnsnn.core.DefiProgress.steps(state.progress, result.dailyKey ?: com.poupoutch.cnsnn.core.DailySchedule.key())
                    .let { steps -> when { !steps[2] -> com.poupoutch.cnsnn.core.DefiKind.PHRASE; !steps[1] -> com.poupoutch.cnsnn.core.DefiKind.GRID; else -> null } } else null
                PrimaryButton(when { beginner -> "Continuer"; defiNext == com.poupoutch.cnsnn.core.DefiKind.PHRASE -> "Jouer la Phrase"; defiNext != null -> "Jouer la Grille"; ends -> "Terminer"; else -> "Mot suivant" },
                    Modifier.weight(1f).testTag("result.next")) {
                    if (beginner) state.classicAfterGame = true
                    else if (defiNext != null) state.defiAfterDaily = defiNext
                    // Today's word: straight to the day's ranking.
                    else if (ends && ranked && !catchUp) state.leaderboardRequest++
                    if (ends) close() else next()
                }
            }
            if (catchUp) Text(when {
                    pending -> "Votre partie est gardée sur ce téléphone et sera validée au retour du réseau."
                    result.correct -> "Mot rattrapé : il compte au classement avec 5 min en plus."
                    else -> "Ce jour compte comme joué, sans mot trouvé."
                },
                style = MaterialTheme.typography.bodySmall, color = Palette.tertiary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
            else if (mode == GameMode.CLASSIC) TextButton(close, Modifier.padding(top = 6.dp)) { Text("Retour à l’accueil", color = Palette.secondary) }
            else {
                if (completesDefi) {
                    // In place of the line below: the three steps tick, then "Défi du jour terminé, bravo !".
                    Box(Modifier.padding(top = 14.dp)) { DefiTicks(ticks) }
                    Text("Défi du jour terminé, bravo !", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Palette.mint,
                        modifier = Modifier.padding(top = 8.dp).alpha(if (ticks < 3) 0f else 1f))
                } else Text(if (pending) "Votre partie est gardée sur ce téléphone et sera validée au retour du réseau." else "Votre défi du jour est enregistré. À demain !",
                    style = MaterialTheme.typography.bodySmall, color = Palette.tertiary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
                // The form lives in Profil: this keeps it in sight once a day.
                TextButton({ state.proposeRequest++; close() }, Modifier.testTag("result.propose")) { Text("Une idée de mot ? Proposez-la", color = Palette.secondary, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun OfficialLine(result: Attempt, standing: DailyStanding?, pending: Boolean, cheer: String = "") {
    Column(Modifier.padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val rank = standing?.rank
        when {
            pending -> Text("Validation du temps officiel…", color = Palette.secondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            standing != null && result.correct && rank != null -> {
                if (rank == 1) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.EmojiEvents, null, tint = Palette.mint)
                    Text("Vous êtes le numéro 1 !", color = Palette.mint, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(start = 6.dp))
                } else standing.topPercent?.let { Text("Top $it %", color = Palette.mint, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
                when (val reveal = standing.reveal) {
                    DailyStanding.Reveal.Place -> Text(Format.ordinal(rank) + " sur ${standing.players} aujourd’hui", color = Palette.secondary, fontSize = 13.sp)
                    is DailyStanding.Reveal.Beaten -> Text("Vous avez battu ${reveal.percent} % des joueurs aujourd’hui", color = Palette.secondary, fontSize = 13.sp)
                    // Far down the ranking: his own best progress instead of a place (Yasin 15 Dec, card).
                    DailyStanding.Reveal.Bravo -> if (cheer.isNotEmpty()) Text(cheer, color = Palette.secondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                }
            }
            standing != null && !result.correct && standing.tried > 1 ->
                Text("${standing.tried} joueurs ont tenté ce mot aujourd’hui", color = Palette.secondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ResultTile(value: String, label: String, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(20.dp), color = Palette.fill1) {
        Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, fontSize = 12.sp, color = Palette.tertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The signature moment: consonants stay, the vowels slide into the gaps one by one, then the word glows. */
@Composable
fun VowelReveal(word: String, correct: Boolean, modifier: Modifier = Modifier, maxSize: Float = 42f, width: Float = 318f) {
    val reduce = rememberReduceMotion()
    val haptics = rememberHaptics()
    val vowelCount = word.count { isVowel(it) }
    val progress = remember(word) { List(vowelCount) { Animatable(if (reduce) 1f else 0f) } }
    val glow = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(word) {
        if (reduce) return@LaunchedEffect
        progress.forEachIndexed { index, anim ->
            delay(if (index == 0) 350 else 160)
            scope.launch { anim.animateTo(1f, if (correct) spring(dampingRatio = 0.62f, stiffness = 300f) else tween(500)) }
            if (correct) haptics.key()
        }
        if (correct && vowelCount > 0) { delay(300); glow.animateTo(1f, tween(350)); delay(500); glow.animateTo(0f, tween(900)) }
    }
    // A long expression goes on two or three lines, cut between its words, so it stays big enough to read
    // (« QU’EST-CE QU’ON A / FAIT AU BON DIEU »); the vowels still slide in one after the other across the lines.
    val lines = remember(word) { if (word.length > 16) WordEngine.lines(word, maxChars = 16) else listOf(word) }
    val size = minOf(maxSize, width / (maxOf(lines.maxOf { it.length }, 1) * 0.8f))
    Column(modifier.widthIn(max = 360.dp).drawBehind {
        if (glow.value > 0) drawCircle(Brush.radialGradient(listOf(Palette.accent.copy(alpha = 0.45f * glow.value), Color.Transparent), radius = this.size.width / 1.6f),
            radius = this.size.width / 1.6f)
    }.semantics { contentDescription = word }, horizontalAlignment = Alignment.CenterHorizontally) {
        var order = 0
        lines.forEach { line ->
            Row {
                line.forEach { c ->
                    if (isVowel(c)) {
                        val p = progress[order++].value
                        Text(c.toString(), fontSize = size.sp, fontWeight = FontWeight.Black, color = if (correct) Palette.vowel else Palette.secondary,
                            modifier = Modifier.collapse(p).alpha(p.coerceIn(0f, 1f)), softWrap = false)
                    } else Text(c.toString(), fontSize = size.sp, fontWeight = FontWeight.Black, color = Palette.foreground, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun ReportDialog(state: AppViewModel, card: Card?, dismiss: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    AlertDialog(dismiss, title = { Text("Signaler la carte") },
        text = { OutlinedTextField(reason, { reason = it.take(300) }, label = { Text("Pourquoi ? (5 à 300 caractères)") }) },
        confirmButton = {
            TextButton({
                val id = card?.id ?: return@TextButton
                scope.launch {
                    try { state.cloud.report(id, reason.trim()); android.widget.Toast.makeText(context, "Signalement envoyé", android.widget.Toast.LENGTH_SHORT).show() }
                    catch (e: Exception) { state.error = CloudError.message(e) }
                }
                dismiss()
            }, enabled = reason.trim().length in 5..300) { Text("Envoyer") }
        },
        dismissButton = { TextButton(dismiss) { Text("Annuler") } })
}

/** "Un indice ?": a light bubble whose arrow points right at the Indice button. It blinks for its first 5 seconds, then stays. */
@Composable
private fun HintNudge() {
    val alpha = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(Unit) {
        repeat(5) {
            alpha.animateTo(0.25f, androidx.compose.animation.core.tween(500))
            alpha.animateTo(1f, androidx.compose.animation.core.tween(500))
        }
    }
    Row(Modifier.alpha(alpha.value).semantics(mergeDescendants = true) { contentDescription = "Un indice ? Le bouton Indice est juste à droite." },
        verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(50), color = Palette.foreground, shadowElevation = 6.dp) {
            Text("Un indice ?", color = Palette.ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
        }
        val color = Palette.foreground
        androidx.compose.foundation.Canvas(Modifier.width(6.dp).height(12.dp)) {
            drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(0f, 0f); lineTo(size.width, size.height / 2); lineTo(0f, size.height); close() }, color)
        }
    }
}

/**
 * The consonants' size on a game board: `base`, or smaller (not under 40 sp, 26 sp for an expression on several
 * `lines`) when the rest of the board (`rest` px: hint, theme, paddings) needs the room, so nothing has to scroll
 * on a small phone.
 */
@Composable
internal fun fitConsonants(base: Int, available: androidx.compose.ui.unit.Dp, rest: Int, lines: Int = 1): Int {
    if (rest <= 0) return base
    val density = LocalDensity.current
    val room = available - with(density) { rest.toDp() } - 12.dp
    // 1.4, not 1.2: Instrument Serif with its font padding is taller, the Sprint hint was cut on a S9 with bigger text (6 Dec).
    return (room.value / 1.4f / lines / density.fontScale).toInt().coerceIn(if (lines > 1) 26 else 40, base)
}

/** Under the board once the first hint is taken (Mot du jour). */
private const val VOWELS_LIT = "Les voyelles du mot s’allument sur le clavier"
/** "+30 s", "+1 min", "+1 min 30 s". */
fun hintCost(ms: Int): String {
    val minutes = ms / 60_000; val seconds = ms % 60_000 / 1000
    return if (minutes == 0) "+$seconds s" else if (seconds == 0) "+$minutes min" else "+$minutes min $seconds s"
}
