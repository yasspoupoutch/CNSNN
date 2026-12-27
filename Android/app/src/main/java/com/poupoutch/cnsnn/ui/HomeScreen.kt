package com.poupoutch.cnsnn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import com.poupoutch.cnsnn.core.DefiSchedule
import com.poupoutch.cnsnn.core.DefiResult
import com.poupoutch.cnsnn.core.DefiKind
import com.poupoutch.cnsnn.core.DefiProgress
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.poupoutch.cnsnn.data.CloudError
import com.poupoutch.cnsnn.core.ModeStat
import com.poupoutch.cnsnn.core.PlayMode
import com.poupoutch.cnsnn.core.records
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.core.Category
import com.poupoutch.cnsnn.core.DailySchedule
import com.poupoutch.cnsnn.core.Difficulty
import com.poupoutch.cnsnn.core.Format
import androidx.compose.ui.draw.alpha
import com.poupoutch.cnsnn.core.Unlockable
import com.poupoutch.cnsnn.core.GameMode
import com.poupoutch.cnsnn.share.Share
import com.poupoutch.cnsnn.state.AppViewModel
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.poupoutch.cnsnn.core.CatchUp
import com.poupoutch.cnsnn.core.NameFilter
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Edit
import com.poupoutch.cnsnn.core.DailyScore
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(state: AppViewModel, play: (GameMode, Category?, Difficulty?) -> Unit, playMode: (PlayMode) -> Unit, playChallenge: (String) -> Unit,
               playCatchUp: (String) -> Unit, playDefi: (DefiKind) -> Unit = {}, playEndless: () -> Unit = {}) {
    var classic by rememberSaveable { mutableStateOf(false) }
    /** The missed day the player tapped in the week strip, asked before its clock starts. */
    var catchUp by rememberSaveable { mutableStateOf<String?>(null) }
    // A missed Grille or Phrase of this week: "grille/2026-12-08".
    var defiCatchUp by rememberSaveable { mutableStateOf<String?>(null) }
    // "Défier un ami" on the daily result opens the Duel screen once back here.
    var seenRequest by rememberSaveable { mutableStateOf(state.challengeRequest) }
    LaunchedEffect(state.challengeRequest) { if (state.challengeRequest != seenRequest) { seenRequest = state.challengeRequest; state.liveDuelRequest = "hub" } }
    LaunchedEffect(state.inviteCode) { if (state.inviteCode != null) state.liveDuelRequest = "hub" }
    LaunchedEffect(state.uid) {
        state.refreshChallenges(); state.refreshSprintLeader(); state.refreshChampions(); state.refreshAppConfig()
        state.tournament.refresh(state)
    }
    val homeScope = rememberCoroutineScope()
    // The day on screen, moved on at midnight and whenever the app comes back (a notification tap
    // the next morning), so yesterday's found word never stays up.
    var today by remember { mutableStateOf(DailySchedule.key()) }
    // Today's rank on the card: read again when the server confirms a result (it forgets readAt), and every few minutes.
    val playedToday = state.progress.attempts.any { it.dailyKey == today }
    LaunchedEffect(today, playedToday, state.rankings.readAt.isEmpty()) { state.refreshHomeDayRank() }
    LaunchedEffect(today) {
        kotlinx.coroutines.delay(maxOf(1_000L, DailySchedule.nextDay().toEpochMilli() - System.currentTimeMillis() + 1_000L))
        today = DailySchedule.key()
    }
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { today = DailySchedule.key(); state.refreshChallengesSoon(); state.refreshSprintLeaderSoon()
                homeScope.launch { state.refreshChampions(); state.refreshAppConfig(); state.tournament.refresh(state); state.refreshHomeDayRank() } }
        }
        lifecycle.addObserver(observer); onDispose { lifecycle.removeObserver(observer) }
    }
    // A holiday (Noël, Nouvel An, Épiphanie): its pictures on the cards, as in notes/grille-6x6/fetes. Drawn only.
    val holiday = Holiday.of(today)
    // 1.7.2 news, "Voir": down to "Jouer aussi", where the Duel and the grids are.
    val scroll = rememberScrollState()
    var modesY by remember { mutableStateOf(0) }
    LaunchedEffect(state.showModes) {
        if (!state.showModes) return@LaunchedEffect
        delay(350); state.showModes = false
        scroll.animateScrollTo(modesY, androidx.compose.animation.core.tween(600))
    }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).statusBarsPadding().padding(horizontal = 20.dp)
        .holidayPicture(holiday, Holiday.Spot.BRANCH, 150.dp, Alignment.TopStart, x = (-38).dp, y = (-34).dp)
        .holidayPicture(holiday, Holiday.Spot.HANGING, 40.dp, Alignment.TopEnd, x = (-4).dp, y = (-40).dp)
        .holidayPicture(holiday, Holiday.Spot.YEAR, 250.dp, Alignment.TopCenter, x = 50.dp, y = (-58).dp)
        .holidayPicture(holiday, Holiday.Spot.PARTICLE, 24.dp, Alignment.TopCenter, x = 10.dp, y = (-18).dp, alpha = 0.7f)
        .holidayPicture(holiday, Holiday.Spot.PARTICLE, 18.dp, Alignment.TopCenter, x = 70.dp, y = 10.dp, alpha = 0.55f),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header(state)
        // The free Firestore quota is used up for today: one calm line instead of errors everywhere.
        if (state.isServerFull) SectionCard(Modifier.testTag("home.serverFull"), radius = 24.dp, padding = 16.dp) {
            Text(CloudError.serverFull(), fontSize = 14.sp, color = Palette.secondary)
        }
        TopCards(state, today, playDefi, { kind, day -> defiCatchUp = kind.key + "/" + day }) { DailyCard(state, today, play = { play(GameMode.DAILY, null, null) }, catchUp = { catchUp = it }) }
        Box(Modifier.onGloballyPositioned { modesY = it.positionInParent().y.toInt() }) { Modes(state, openClassic = { classic = true }, playMode = playMode, openChallenges = { state.liveDuelRequest = "hub" }, playChallenge = { playChallenge(it.id) }, playEndless = playEndless) }
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(if (state.uid == null) Icons.Filled.CloudOff else Icons.Filled.CloudDone, null, Modifier.size(16.dp), tint = Palette.tertiary)
            Text(syncLabel(state), style = MaterialTheme.typography.bodySmall, color = Palette.tertiary, modifier = Modifier.padding(start = 6.dp))
        }
    }
    if (classic) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        ModalBottomSheet({ classic = false }, sheetState = sheet, containerColor = Palette.surfaceHigh) {
            ClassicCard(state) { c, d ->
                scope.launch { sheet.hide() }.invokeOnCompletion { classic = false; play(GameMode.CLASSIC, c, d) }
            }
        }
    }
    catchUp?.let { day ->
        AlertDialog({ catchUp = null },
            confirmButton = { TextButton({ catchUp = null; playCatchUp(day) }, Modifier.testTag("catchUp.play")) { Text("Jouer") } },
            dismissButton = { TextButton({ catchUp = null }) { Text("Annuler") } },
            title = { Text("Rattraper le mot du ${Format.weekday(day)} ?") },
            text = { Text("Il compte au classement avec 5 minutes en plus. Le chrono démarre dès l’ouverture.") },
            containerColor = Palette.surfaceHigh)
    }
    defiCatchUp?.let { choice ->
        val (kind, day) = choice.split("/").let { it[0] to it.getOrElse(1) { "" } }
        AlertDialog({ defiCatchUp = null },
            confirmButton = { TextButton({ defiCatchUp = null; playCatchUp(choice) }, Modifier.testTag("defiCatchUp.play")) { Text("Jouer") } },
            dismissButton = { TextButton({ defiCatchUp = null }) { Text("Annuler") } },
            title = { Text("Rattraper la ${if (kind == DefiKind.GRID.key) "grille" else "phrase"} du ${Format.weekday(day)} ?") },
            text = { Text("Elle compte au classement de ce jour avec 5 minutes en plus. Le chrono démarre dès l’ouverture.") },
            containerColor = Palette.surfaceHigh)
    }
}

/** Classique, Sprint, Survie and Double sens: two columns, one when the text is very large. */
@Composable
private fun Modes(state: AppViewModel, openClassic: () -> Unit, playMode: (PlayMode) -> Unit, openChallenges: () -> Unit, playChallenge: (com.poupoutch.cnsnn.core.Challenge) -> Unit,
                  playEndless: () -> Unit) {
    val runs = remember(state.progress) { PlayMode.entries.filter { it != PlayMode.SPRINT && state.local.loadRun(it)?.finished == false }.toSet() }
    // 1.7.1 (notes/modes-a-debloquer): while something is still locked, Classique and the modes come first, Duel and
    // Tournoi last; once all is open, the usual order.
    val anyLocked = Unlockable.entries.any { !state.isOpen(it) }
    // Grilles en illimité take Double sens's place (Yasin, 24 Dec): same unlock, at 10 words.
    val order = if (anyLocked) listOf(PlayMode.SURVIVAL, PlayMode.SPRINT) else listOf(PlayMode.SPRINT, PlayMode.SURVIVAL)
    val endlessDone = state.local.endlessGrids
    val endlessLeft = state.wordsLeft(Unlockable.DUO)
    val tiles = listOf(Tile(Picto.CLASSIC, Palette.foreground, "Classique", "Jouez sans limite.", Format.wordsFound(state.wordsFound), false, open = openClassic)) +
        order.map { mode ->
            // The player holds the Sprint record: a gold crown on the card.
            val crowned = mode == PlayMode.SPRINT && state.uid != null && state.sprintLeader?.uid == state.uid
            val item = Unlockable.entries.firstOrNull { it.mode == mode }
            val left = item?.let { state.wordsLeft(it) } ?: 0
            Tile(mode.picto, mode.tint, mode.title, mode.tagline, recordLine(state, mode), mode in runs, crowned,
                holiday = if (mode == PlayMode.SPRINT) Holiday.of(com.poupoutch.cnsnn.core.DailySchedule.key()) else null,
                lock = if (left > 0 && item != null) left to item.words else null,
                fresh = item != null && item.key in state.freshlyOpened) {
                if (item != null) state.freshlyOpened = state.freshlyOpened - item.key
                playMode(mode)
            }
        } + Tile(Picto.DEFI, Palette.accent, "Grilles en illimité", "Une nouvelle grille à chaque partie.",
            if (endlessDone > 0) Format.number(endlessDone) + (if (endlessDone > 1) " grilles terminées" else " grille terminée") else "Première partie", false,
            lock = if (endlessLeft > 0) endlessLeft to Unlockable.DUO.words else null, fresh = Unlockable.DUO.key in state.freshlyOpened) {
            state.freshlyOpened = state.freshlyOpened - Unlockable.DUO.key
            playEndless()
        }
    val duelTournament = @Composable {
        DuelTournamentCards(state, { state.freshlyOpened = state.freshlyOpened - Unlockable.DUEL.key; openChallenges() },
            { state.freshlyOpened = state.freshlyOpened - Unlockable.TOURNAMENT.key; state.liveDuelRequest = "tournament" },
            duelLeft = state.wordsLeft(Unlockable.DUEL), tournamentLeft = state.wordsLeft(Unlockable.TOURNAMENT))
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Kicker("Jouer aussi", Palette.tertiary, Modifier.padding(start = 4.dp, top = 4.dp))
        // A friend's challenge to play (or mine to finish) stays one tap away; otherwise only the two cards.
        val featured = state.featuredChallenge()
        if (featured != null && featured.second != com.poupoutch.cnsnn.core.Challenge.State.Waiting) ChallengeTile(state, openChallenges, playChallenge)
        if (!anyLocked) duelTournament()
        val columns = if (LocalDensity.current.fontScale > 1.5f) 1 else 2
        tiles.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t -> ModeTile(t.picto, t.tint, t.title, t.tagline, t.detail, t.inProgress, Modifier.weight(1f).fillMaxHeight(), t.crowned, t.open, t.holiday, t.lock, t.fresh) }
                // An odd last row keeps its card at half width.
                if (row.size < columns) Spacer(Modifier.weight(1f))
            }
        }
        if (anyLocked) duelTournament()
    }
}

private class Tile(val picto: Picto, val tint: Color, val title: String, val tagline: String, val detail: String, val inProgress: Boolean,
                   val crowned: Boolean = false, val holiday: Holiday? = null, val lock: Pair<Int, Int>? = null, val fresh: Boolean = false, val open: () -> Unit)

private fun recordLine(state: AppViewModel, mode: PlayMode): String {
    val records = state.progress.records(mode)
    if (records.total(ModeStat.GAMES) == 0) return "Première partie"
    return "Record " + recordText(mode, records.best(mode.mainRecord))
}

val PlayMode.picto: Picto get() = when (this) {
    PlayMode.SPRINT -> Picto.SPRINT
    PlayMode.SURVIVAL -> Picto.SURVIVAL
    PlayMode.DUO -> Picto.DUO
}
val PlayMode.icon: ImageVector get() = when (this) {
    PlayMode.SPRINT -> Icons.Filled.Timer
    PlayMode.SURVIVAL -> Icons.Filled.Favorite
    PlayMode.DUO -> Icons.Filled.ViewAgenda
}
/** A quiet tint per mode, only on its glyph. */
val PlayMode.tint: Color get() = when (this) {
    PlayMode.SPRINT -> Palette.mint
    PlayMode.SURVIVAL -> Palette.red
    PlayMode.DUO -> Color(0xFF9EB5FF)
}
val PlayMode.tagline: String get() = when (this) {
    PlayMode.SPRINT -> "90 secondes pour battre votre record."
    PlayMode.SURVIVAL -> "Jusqu’où irez-vous avec 3 vies ?"
    PlayMode.DUO -> "Deux mots, les mêmes consonnes."
}

@Composable
private fun ModeTile(picto: Picto, tint: Color, title: String, tagline: String, detail: String, inProgress: Boolean, modifier: Modifier,
                     crowned: Boolean, open: () -> Unit, holiday: Holiday? = null, lock: Pair<Int, Int>? = null, fresh: Boolean = false) {
    val haptics = rememberHaptics()
    val locked = lock != null
    val dim = if (locked) 0.38f else 1f
    // A holiday (Sprint at Noël): the card's cool wash and its gift in the bottom right corner, drawn only.
    Box(modifier) {
    Surface({ if (locked) haptics.retry() else { haptics.selection(); open() } }, Modifier.fillMaxSize().heightIn(min = 112.dp)
        .holidayPicture(holiday, Holiday.Spot.GIFT, 52.dp, Alignment.BottomEnd, x = 10.dp, y = 12.dp)
        .lockedLook(locked),
        shape = RoundedCornerShape(22.dp), color = holiday?.let { lerp(Palette.surface, it.cool, 0.45f).copy(alpha = 0.86f) } ?: Palette.surface.copy(alpha = 0.82f),
        border = when {
            fresh -> androidx.compose.foundation.BorderStroke(2.dp, Palette.accent)
            locked -> null
            else -> androidx.compose.foundation.BorderStroke(1.dp, Brush.verticalGradient(listOf(Palette.border, Palette.line)))
        }) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp).semantics(mergeDescendants = true) {
            contentDescription = if (lock != null) "$title, verrouillé. Encore ${lock.first} mots à trouver pour le débloquer"
                else "$title. $tagline $detail" + (if (crowned) ". Vous détenez le record" else "") + if (inProgress) ". Partie en cours" else ""
        }) {
            // Pictogram and name on one line; no text is ever cut: the card grows instead.
            Row(Modifier.alpha(dim).padding(end = if (locked) 22.dp else 0.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                PictoIcon(picto, tint, 22.dp)
                // One line, shrunk if needed: never cut inside the word ("Survi / e", build 60).
                OneLineTitle(title, 16, FontWeight.Bold, 0f, Modifier.weight(1f))
                if (crowned) Icon(CrownIcon, null, Modifier.size(18.dp), tint = Palette.accent)
            }
            Text(tagline, fontSize = 12.sp, lineHeight = 16.sp, color = Palette.secondary, modifier = Modifier.padding(top = 6.dp).alpha(dim))
            Spacer(Modifier.weight(1f).heightIn(min = 8.dp))
            if (lock != null) LockedFooter(lock.first, lock.second)
            else if (fresh) FreshBadge()
            // "En cours" in the footer, not next to the name where it squeezed it (build 60).
            else if (inProgress) Text("En cours", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Palette.mint,
                modifier = Modifier.background(Palette.mint.copy(alpha = 0.12f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp))
            else Text(detail, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, color = Palette.tertiary)
        }
    }
    if (locked) LockPicto(modifier = Modifier.align(Alignment.TopEnd).padding(12.dp))
    }
}

private fun syncLabel(state: AppViewModel): String = when {
    state.uid == null -> (if (state.isServerFull) "Serveur plein" else "Hors connexion") + " · progression gardée sur ce téléphone"
    state.isAnonymous -> "Sauvegardé en ligne · compte invité"
    else -> "Sauvegardé en ligne · " + (state.email ?: "compte permanent")
}

@Composable
private fun Header(state: AppViewModel) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Bonjour,", color = Palette.secondary)
            Text(state.progress.username, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
            // The automatic pseudo ("Joueur4821"): a quiet way to choose one, never a question.
            if (NameFilter.isAutomatic(state.progress.username)) {
                Row(Modifier.clip(RoundedCornerShape(50)).clickable { state.renameRequest++ }.testTag("home.choose-pseudo")
                    .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Edit, null, Modifier.size(14.dp), tint = Palette.secondary)
                    Text("Choisir mon pseudo", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Palette.secondary, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        StreakPill(state)
        Spacer(Modifier.width(10.dp))
        Avatar(state.progress.username, state.avatar, 40.dp, sign = state.sign)
    }
}

@Composable
private fun DailyCard(state: AppViewModel, today: String, play: () -> Unit, catchUp: (String) -> Unit) {
    val attempt = state.progress.attempts.firstOrNull { it.dailyKey == today }
    // The consonants show only once the daily card is locked, so the clock is already running.
    val started = state.progress.dailyStarted[today]?.let { state.card(it) }
    val context = LocalContext.current
    // One card for the day: Classement and Partager at the top right, the word with Jouer, then the week.
    val actions: @Composable RowScope.() -> Unit = {
        if (state.uid != null || attempt != null) CornerIcon(Picto.RANKING, "Classement") { state.leaderboardRequest++ }
        if (attempt != null) CornerIcon(Picto.SHARE, "Partager") { Share.result(context, attempt, state.card(attempt.cardID), GameMode.DAILY) }
    }
    val crown = state.champions?.weekCrown(today)
    val crowned = crown != null && crown.first == state.uid
    // Last week's number 1: a gold edge on their own card.
    val edge = if (crowned || LocalTopDone.current) Modifier.border(1.5.dp, Brush.verticalGradient(listOf(Palette.accentTop, Palette.accent.copy(alpha = 0.25f))), RoundedCornerShape(28.dp)) else Modifier
    val holiday = Holiday.of(today)
    SectionCard(Modifier.tutorialTarget(TutorialTarget.DAILY)
        .holidayPicture(holiday, Holiday.Spot.CORNER, 72.dp, Alignment.TopStart, x = (-18).dp, y = (-30).dp, rotation = -16f)
        .holidayPicture(holiday, Holiday.Spot.CORNER2, 60.dp, Alignment.TopEnd, x = 14.dp, y = (-24).dp)
        .holidayPicture(holiday, Holiday.Spot.EDGE, null, Alignment.TopCenter, y = (-9).dp, inset = 16.dp)
        .holidayPicture(holiday, Holiday.Spot.SCENE, 120.dp, Alignment.BottomEnd, x = (-6).dp, y = 16.dp)
        .heightIn(min = LocalTopCardHeight.current)
        .then(edge), radius = 28.dp, padding = 18.dp) {
        Spacer(Modifier.height(LocalTopTabsRoom.current))
        if (crown != null) WeekCrown(crown.second, crowned)
        if (attempt != null) {
            val card = state.card(attempt.cardID)
            DailyFoundTitle((card?.wordFull ?: "").uppercase(), attempt.correct, actions,
                result = { DailyResult(attempt.correct, if (attempt.timeMs >= DailyScore.MISSED_MS) attempt.timeMs else attempt.shownMs, state.homeDayRank(today), it) })
            NextWordLine(counted = attempt.correct && attempt.timeMs >= DailyScore.MISSED_MS)
        } else {
            val consonants = started?.wordNoVowels
            DailyHeader(found = false, actions = actions)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
                Text(consonants ?: "· · ·", style = Type.serif(if (consonants == null) 34 else 46), letterSpacing = if (consonants == null) 6.sp else 3.sp, maxLines = 1,
                    softWrap = false, color = if (consonants == null) Palette.tertiary else Palette.foreground, modifier = Modifier.weight(1f)
                        .semantics { contentDescription = consonants?.let { "Consonnes : " + it.toList().joinToString(", ") } ?: "Mot masqué" })
                Button(play, Modifier.height(54.dp).width(128.dp).tutorialTarget(TutorialTarget.PLAY), shape = RoundedCornerShape(27.dp)) {
                    Text(if (consonants == null) "Jouer" else "Reprendre", fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                }
            }
            Text(if (consonants == null) "Un mot, un indice, un chrono." else "Votre chrono tourne. Reprenez la partie.",
                style = Type.serifItalic(18), color = Palette.secondary, modifier = Modifier.padding(top = 8.dp)
                    .semantics { contentDescription = (if (consonants == null) "Un mot, un indice, un chrono." else "Votre chrono tourne.") +
                        if (state.uid == null) " Connectez-vous à Internet pour jouer le mot du jour." else " Le même mot pour tous, une seule partie classée par jour." })
        }
        // The room left by a taller Phrase or Grille card goes here, above the week, never under the card.
        Spacer(Modifier.weight(1f))
        if (state.uid != null) {
            Box(Modifier.padding(top = 16.dp, bottom = 12.dp).fillMaxWidth().height(1.dp).background(Palette.border))
            WeekRow(state, today, playToday = play, catchUp = catchUp)
        } else GoldGiftRow(state, today)
    }
}

/**
 * Last week's number 1 of the Mot du jour, at the top of the card on one centred line, the same size for
 * both parts: "CHAMPION DE LA SEMAINE · NORITCHOU", the name's vowels in gold like a found word.
 */
@Composable
private fun WeekCrown(name: String, mine: Boolean) {
    val line = buildAnnotatedString {
        withStyle(SpanStyle(color = Palette.secondary)) { append("CHAMPION DE LA SEMAINE") }
        withStyle(SpanStyle(color = Palette.accent)) { append("  ·  ") }
        append(highlighted(name.uppercase()))
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 4.dp).testTag("weekCrown")
        .semantics(mergeDescendants = true) { contentDescription = if (mine) "Vous êtes champion de la semaine" else "Champion de la semaine : $name" }) {
        // About 0.8 em per bold capital with the spacing: shrink so the whole line fits, never under 9 sp.
        val size = with(LocalDensity.current) { (maxWidth.toPx() / (maxOf(line.length, 1) * 0.8f)).toSp().value }.coerceIn(9f, 12f)
        Text(line, fontSize = size.sp, fontWeight = FontWeight.Bold, letterSpacing = (size * 0.11f).sp, maxLines = 1, softWrap = false,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

/** A small round button in the card's top right corner, with a 48 dp touch area. */
@Composable
private fun CornerIcon(picto: Picto, label: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clickable(onClickLabel = label, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(36.dp).background(Palette.fill1, RoundedCornerShape(18.dp)).border(1.dp, Palette.border, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center) {
            PictoIcon(picto, Palette.foreground, 19.dp)
        }
    }
}

/** "Mot du jour" with the date (or "✓ trouvé"), and the corner buttons on the right. */
@Composable
private fun DailyHeader(found: Boolean, actions: @Composable RowScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Kicker("Mot du jour", Palette.foreground)
        // Once played, the word, the green day and the time say it: no "trouvé" here.
        if (!found) Text(LocalDate.now(DailySchedule.zone).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRENCH)), style = MaterialTheme.typography.bodySmall,
            color = Palette.tertiary, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/**
 * The kicker, then the word with the time in gold and today's rank. Up to 8 letters the result sits to the
 * right of the word ("BALADE    0:51 / 12e / 140 joueurs"); a longer word keeps the whole width and the
 * result goes on one line under it. `result(stacked)` draws the result.
 */
@Composable
internal fun DailyFoundTitle(word: String, correct: Boolean, actions: @Composable RowScope.() -> Unit = {},
                             result: @Composable (stacked: Boolean) -> Unit = {}) {
    Column {
        DailyHeader(found = true, actions = actions)
        val side = word.length <= 8
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            BoxWithConstraints(Modifier.weight(1f)) {
                // About 0.68 em per serif capital (a margin): shrink so the whole word fits, never under 22 sp.
                val size = with(LocalDensity.current) { (maxWidth.toPx() / (maxOf(word.length, 1) * 0.68f)).toSp().value }.coerceIn(22f, 40f)
                Text(highlighted(word), style = Type.serif(40).copy(fontSize = size.sp, lineHeight = (size * 1.1f).sp), maxLines = 1, softWrap = false,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("dailyWord"))
            }
            if (side) Box(Modifier.padding(start = 12.dp, bottom = 4.dp)) { result(false) }
        }
        if (!side) Box(Modifier.padding(top = 4.dp)) { result(true) }
    }
}

/** The time in gold ("Raté" for a lost word) and today's place: two lines on the right, or one under a long word. */
@Composable
internal fun DailyResult(correct: Boolean, timeMs: Int, rank: Pair<Int?, Int>?, stacked: Boolean) {
    val time = if (correct) Format.time(timeMs) else "Raté"
    val timeColor = if (correct) Palette.accent else Palette.secondary
    val place = rank?.let { (place, players) -> place?.let { Format.ordinal(it) + " / " + Format.number(players) + " joueur" + if (players > 1) "s" else "" } }
    val spoken = Modifier.testTag("dailyResult").semantics(mergeDescendants = true) {}
    if (stacked) Row(spoken, verticalAlignment = Alignment.Bottom) {
        Text(time, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = timeColor, maxLines = 1)
        if (place != null) Text("  ·  $place", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Palette.foreground.copy(alpha = 0.85f),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 2.dp))
    } else Column(spoken, horizontalAlignment = Alignment.End) {
        Text(time, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = timeColor, maxLines = 1, softWrap = false)
        if (place != null) Text(place, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.foreground.copy(alpha = 0.85f),
            maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 2.dp))
    }
}

/** "Nouveau mot dans 20 h" (then "45 min"), after what the ranking counts when the day went past 10 minutes. */
@Composable
private fun NextWordLine(counted: Boolean) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    val seconds = Duration.between(Instant.ofEpochMilli(now), DailySchedule.nextDay(Instant.ofEpochMilli(now))).seconds
    Text((if (counted) "Compté " + Format.clock(DailyScore.MISSED_MS) + " au classement · " else "") + "Nouveau mot dans " + Format.nextWord(seconds),
        fontSize = 13.sp, color = Palette.tertiary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
}

/**
 * This week's daily words, Monday to Sunday, like the 7 days in Stats: green check for a found word, red
 * cross for a lost one. A missed day can be caught up: it counts in the ranking with 5 minutes more.
 */
@Composable
private fun WeekRow(state: AppViewModel, today: String, playToday: () -> Unit, catchUp: (String) -> Unit) {
    // Days played on another phone, found on the server (day to found).
    var playedElsewhere by remember { mutableStateOf(emptyMap<String, Boolean>()) }
    LaunchedEffect(state.uid, today) {
        val uid = state.uid ?: return@LaunchedEffect
        state.catchUpDays().filter { it.status == CatchUp.Status.Open && it.key !in playedElsewhere }.forEach { day ->
            runCatching { state.cloud.dailyResult(uid, day.key) }.getOrNull()?.let { playedElsewhere = playedElsewhere + (day.key to it.first.correct) }
        }
    }
    val days = remember(today, state.progress, playedElsewhere) {
        state.dailyWeek().map { day -> playedElsewhere[day.key]?.let { day.copy(status = CatchUp.Status.Played(it)) } ?: day }
    }
    val letters = listOf("L", "M", "M", "J", "V", "S", "D")
    // The Mot d'or's gift sits on the day it was earned: the last day found this week (else today).
    val earnedIndex = days.indexOfLast { (it.status as? CatchUp.Status.Played)?.found == true }.takeIf { it >= 0 }
        ?: days.indexOfFirst { it.status == CatchUp.Status.Today }.coerceAtLeast(0)
    val todayIndex = days.indexOfFirst { it.key == today }.coerceAtLeast(0)
    GoldGiftWeek(state, today) { gift ->
    // A gift still to earn waits on the day it will open (Yasin 15 Dec); past Sunday, it does not show.
    val giftIndex = gift?.ahead?.let { todayIndex + it } ?: earnedIndex
    Column {
        Row {
            days.forEachIndexed { index, day ->
                val status = day.status
                val hasGift = gift != null && index == giftIndex
                // A gift still to earn on today's own cell: the tap still plays the day.
                val action: (() -> Unit)? = if (hasGift && !(gift!!.ahead == 0 && status == CatchUp.Status.Today)) gift.open else when (status) {
                    CatchUp.Status.Open -> { { catchUp(day.key) } }
                    CatchUp.Status.Today -> playToday
                    else -> null
                }
                Column(Modifier.weight(1f).then(if (action != null) Modifier.clickable(onClickLabel = if (hasGift) "Ouvrir" else "Jouer", onClick = action) else Modifier)
                    .testTag("week.${day.key}").semantics(mergeDescendants = true) {
                        contentDescription = if (hasGift) (if (gift!!.ahead != null) "Mot d’or, à gagner" else if (gift.welcome) "Mot d’or de bienvenue, à ouvrir" else "Mot d’or du dimanche, à ouvrir")
                            else Format.day(day.key) + " : " + spoken(status)
                    },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val isToday = status == CatchUp.Status.Today
                    if (hasGift) gift!!.cell() else {
                    // The days to come are dashed and empty: the days played stand out.
                    val coming = status == CatchUp.Status.Coming
                    Box(Modifier.size(30.dp)
                        .background(when (status) { is CatchUp.Status.Played -> if (status.found) Palette.mint else Palette.red; CatchUp.Status.Coming -> Color.Transparent; else -> Palette.fill1 }, RoundedCornerShape(10.dp))
                        .then(if (coming) Modifier.drawBehind {
                            drawRoundRect(Palette.border, cornerRadius = CornerRadius(10.dp.toPx()),
                                style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
                        } else Modifier.border(if (isToday) 1.5.dp else 1.dp, if (isToday) Palette.foreground else Palette.border, RoundedCornerShape(10.dp))),
                        contentAlignment = Alignment.Center) {
                        // A symbol as well as the colour, so the week reads without colour vision.
                        when (status) {
                            is CatchUp.Status.Played -> Icon(if (status.found) Icons.Filled.Check else Icons.Filled.Close, null, Modifier.size(18.dp), tint = Palette.ink)
                            CatchUp.Status.Open -> Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp), tint = Palette.foreground)
                            is CatchUp.Status.Later -> Icon(Icons.Filled.Schedule, null, Modifier.size(16.dp), tint = Palette.tertiary)
                            else -> {}
                        }
                    }
                    }
                    Text(letters[index], fontSize = 11.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        color = if (isToday) Palette.foreground else Palette.tertiary, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        // "Touchez le cadeau" only the day it was won; the days after, the week's usual line (Yasin 14 Dec).
        Text(gift?.note ?: (if (gift?.ahead == null && days.getOrNull(giftIndex)?.key == today) gift?.caption else null) ?: weekLine(days), fontSize = 12.sp, color = Palette.tertiary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }
    }
}

private fun hour(at: Instant): String = at.atZone(DailySchedule.zone).format(DateTimeFormatter.ofPattern("H'h'mm"))
/**
 * Days to catch up first; otherwise the week's goal: "Revenez demain → 2/7 cette semaine" once today is
 * played (not on Sunday), else "1/7 cette semaine".
 */
private fun weekLine(days: List<CatchUp.Day>): AnnotatedString {
    val open = days.count { it.status == CatchUp.Status.Open }
    if (open > 0) return AnnotatedString("$open jour${if (open > 1) "s" else ""} à rattraper (+5 min)")
    days.firstNotNullOfOrNull { it.status as? CatchUp.Status.Later }?.let { return AnnotatedString("À rattraper dès " + hour(it.at)) }
    val found = days.count { it.status == CatchUp.Status.Played(true) }
    val tomorrow = days.any { it.status == CatchUp.Status.Coming } && days.none { it.status == CatchUp.Status.Today }
    return buildAnnotatedString {
        if (tomorrow) append("Revenez demain → ")
        withStyle(SpanStyle(color = Palette.accent, fontWeight = FontWeight.Bold)) { append("${found + if (tomorrow) 1 else 0}/7") }
        append(" cette semaine")
    }
}
private fun spoken(status: CatchUp.Status): String = when (status) {
    is CatchUp.Status.Played -> if (status.found) "trouvé" else "raté"
    CatchUp.Status.Open -> "manqué, à rattraper avec 5 minutes en plus"
    is CatchUp.Status.Later -> "manqué, à rattraper dès " + hour(status.at)
    CatchUp.Status.Today -> "aujourd’hui, à jouer"
    CatchUp.Status.Coming -> "à venir"
}

@Composable
private fun ClassicCard(state: AppViewModel, play: (Category?, Difficulty?) -> Unit) {
    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    var difficulty by rememberSaveable { mutableStateOf<Difficulty?>(null) }
    Column(Modifier.navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 28.dp)) {
        Kicker("Classique")
        Text("Jouez sans limite", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 10.dp))
        // 1.7.1: the word milestones (every mode) in place of the old Classique levels.
        MilestoneLine(state.wordsFound, Modifier.padding(top = 16.dp))
        // Every choice is shown at once, so players see they can pick a theme or a level.
        Kicker("Catégorie", color = Palette.secondary, modifier = Modifier.padding(top = 22.dp, bottom = 4.dp))
        ChipRow(listOf<Category?>(null) + Category.choices, category, { it?.label ?: "Toutes" }) { category = it }
        Kicker("Difficulté", color = Palette.secondary, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
        ChipRow(listOf<Difficulty?>(null) + Difficulty.entries, difficulty, { it?.label ?: "Toutes" }) { difficulty = it }
        PrimaryButton("Lancer une partie", Modifier.padding(top = 20.dp)) { play(category, difficulty) }
    }
}


/**
 * The top card (1.7, Yasin): the Mot du jour; swiped left, the Phrase du jour; again, the Grille du jour. Three
 * dots under it say where we are. The three are laid on top of each other so the card keeps the height of the
 * tallest and the page under it never jumps; only the one shown can be touched or read. The rest of the home
 * page does not move. Only drawn and layered (graphicsLayer, zIndex): no subcomposition, safe anywhere.
 */
@Composable
private fun TopCards(state: AppViewModel, today: String, playDefi: (DefiKind) -> Unit, catchUpDefi: (DefiKind, String) -> Unit, daily: @Composable () -> Unit) {
    var page by rememberSaveable { mutableStateOf(0) }
    // Where the cards stand, in pages (1.5 = halfway from the Phrase to the Grille): follows the finger, then
    // springs to the page, so the cards slide like pages instead of jumping (Yasin, 4 Dec: not fluid on Android).
    val position = remember { Animatable(page.toFloat()) }
    var width by remember { mutableStateOf(1f) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    // The tallest card's own height, measured once per state of the day: the other two take it inside their glass
    // (a weighted spacer above their week), so there is never an empty band under a short card (Yasin's S9, 5 Dec).
    val dayState = listOf(today, state.progress.attempts.any { it.dailyKey == today }, state.defiResult(DefiKind.GRID, today) != null,
        state.defiResult(DefiKind.PHRASE, today) != null, state.champions?.weekCrown(today), state.uid != null)
    var tallest by remember(dayState) { mutableIntStateOf(0) }
    val density = LocalDensity.current
    // Today's three steps in the tabs' order: Mot, Phrase, Grille.
    val done = DefiProgress.steps(state.progress, today).let { listOf(it[0], it[2], it[1]) }
    val allDone = !done.contains(false)
    var tabsHeight by remember { mutableIntStateOf(0) }
    val goTo: (Int) -> Unit = { index ->
        if (index != page) { page = index; haptics.selection() }
        scope.launch { position.animateTo(index.toFloat(), spring(dampingRatio = 0.86f, stiffness = 420f)) }
    }
    // Opens on the first step still to play (all done: stays where it is).
    LaunchedEffect(done) {
        val next = done.indexOf(false)
        if (next >= 0 && done[page]) { page = next; position.animateTo(next.toFloat(), spring(dampingRatio = 0.86f, stiffness = 420f)) }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().onSizeChanged { width = maxOf(1f, it.width.toFloat()) }.pointerInput(Unit) {
            var dragPos = 0f
            detectHorizontalDragGestures(onDragStart = { scope.launch { position.stop() }; dragPos = position.value }, onDragEnd = {
                // A short flick is enough: 15 % of the card's width.
                val moved = dragPos - page
                val next = when {
                    moved > 0.15f -> page + 1
                    moved < -0.15f -> page - 1
                    else -> page
                }.coerceIn(0, 2)
                if (next != page) { page = next; haptics.selection() }
                scope.launch { position.animateTo(page.toFloat(), spring(dampingRatio = 0.86f, stiffness = 420f)) }
            }, onDragCancel = { scope.launch { position.animateTo(page.toFloat(), spring(dampingRatio = 0.86f, stiffness = 420f)) } }) { change, amount ->
                change.consume()
                // A little resistance past the first and the last card. Kept here, not read back from the
                // animation, so no move is lost between two frames.
                val step = amount / width
                dragPos -= if (dragPos - step < 0f || dragPos - step > 2f) step * 0.3f else step
                val to = dragPos
                scope.launch { position.snapTo(to) }
            }
        }) {
            for (index in 0..2) {
                val shown = index == page
                Box(Modifier.zIndex(if (shown) 1f else 0f)
                    .graphicsLayer {
                        val offset = index - position.value
                        translationX = offset * width
                        alpha = (1f - kotlin.math.abs(offset)).coerceIn(0f, 1f)
                        val scale = 1f - 0.04f * kotlin.math.abs(offset).coerceAtMost(1f)
                        scaleX = scale; scaleY = scale
                    }
                    .onSizeChanged { if (it.height > tallest) tallest = it.height }
                    .then(if (shown) Modifier else Modifier.clearAndSetSemantics {})) {
                    CompositionLocalProvider(LocalTopCardHeight provides with(density) { tallest.toDp() },
                        LocalTopTabsRoom provides with(density) { if (tabsHeight == 0) 0.dp else tabsHeight.toDp() + 8.dp }, LocalTopDone provides allDone) {
                        when (index) {
                            0 -> daily()
                            1 -> HomeDefiCard(state, today, DefiKind.PHRASE, { catchUpDefi(DefiKind.PHRASE, it) }) { playDefi(DefiKind.PHRASE) }
                            else -> HomeDefiCard(state, today, DefiKind.GRID, { catchUpDefi(DefiKind.GRID, it) }) { playDefi(DefiKind.GRID) }
                        }
                    }
                }
            }
            // Under the card shown, over the hidden ones: taps on a hidden card never reach it.
            Box(Modifier.matchParentSize().zIndex(0.5f).pointerInput(page) { detectTapGestures { } })
            // The three tabs (Yasin, 26 Dec): stay put while the cards slide under them; each card keeps room for them.
            TopTabs(done, page, allDone, goTo, Modifier.align(Alignment.TopCenter).zIndex(2f).padding(start = 14.dp, end = 14.dp, top = 14.dp)
                .onSizeChanged { tabsHeight = it.height })
        }
    }
}

/** Mot · Phrase · Grille: a mint check on a step done, a red dot on one still to play; gold line once all three are done. */
@Composable
private fun TopTabs(done: List<Boolean>, page: Int, allDone: Boolean, select: (Int) -> Unit, modifier: Modifier) {
    val names = listOf("Mot", "Phrase", "Grille")
    val spoken = listOf("Mot du jour", "Phrase du jour", "Grille du jour")
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(14.dp)).padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (index in 0..2) {
                val selected = index == page
                Row(Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                    .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable { select(index) }
                    .padding(vertical = 8.dp)
                    .testTag("home.tab.$index")
                    .semantics(mergeDescendants = true) { contentDescription = spoken[index] + if (done[index]) ", fait" else ", à faire" },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text(names[index], fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) Palette.foreground else Palette.secondary, maxLines = 1)
                    Spacer(Modifier.width(6.dp))
                    if (done[index]) Icon(Icons.Filled.Check, null, Modifier.size(13.dp), tint = Palette.mint)
                    else Box(Modifier.size(7.dp).background(Palette.red, CircleShape))
                }
            }
        }
        if (allDone) Text("Défi du jour terminé, bravo !", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Palette.accent,
            modifier = Modifier.testTag("home.defi.complete"))
    }
}

/**
 * The Phrase or the Grille du jour on the home page, built like the Mot du jour card (Yasin, 4 Dec, mockup
 * notes/accueil-1-7/maquette-accueil-v2.png): the kicker with Classement, then nothing to read before the clock starts
 * ("· · ·" for the Phrase, a decoy grid always the same for the Grille) with Jouer, an italic line, and this week's 7
 * days of that challenge. Done: the answer, the time with its hints and the place.
 */
@Composable
private fun HomeDefiCard(state: AppViewModel, today: String, kind: DefiKind, catchUp: (String) -> Unit, open: () -> Unit) {
    val result = state.defiResult(kind, today)
    val place = state.defiPlace(kind, today)
    SectionCard(Modifier.fillMaxWidth().heightIn(min = LocalTopCardHeight.current)
        .then(if (LocalTopDone.current) Modifier.border(1.5.dp, Brush.verticalGradient(listOf(Palette.accentTop, Palette.accent.copy(alpha = 0.35f))), RoundedCornerShape(28.dp)) else Modifier)
        .then(if (result != null) Modifier.clickable(onClick = open) else Modifier).testTag("home.defi.${kind.key}"),
        radius = 28.dp, padding = 18.dp) {
        Spacer(Modifier.height(LocalTopTabsRoom.current))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Kicker(kind.title, Palette.foreground)
            if (result != null) Text("✓ trouvé", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Palette.mint, modifier = Modifier.padding(start = 8.dp))
            Spacer(Modifier.weight(1f))
            if (state.uid != null || result != null) CornerIcon(Picto.RANKING, "Classement") { state.leaderboardRequest++ }
        }
        // The room left by a taller card is shared above and below the middle, never one hole in it.
        Spacer(Modifier.weight(1f))
        if (kind == DefiKind.GRID) {
            val grid = DefiSchedule.grid(today)
            if (result != null) {
                // Done: today's real grid, the mystery word's letters in gold, the word, then one line time · place like the
                // Mot du jour (Yasin, 5 Dec 23h23: the card was too tall, the hints count doesn't matter).
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    DoneGrid(grid)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        // The word always whole: smaller when it would go past the card (ORCHESTR, Yasin's S9, 5 Dec).
                        // No BoxWithConstraints here (the 1.6 crash rule): the text shrinks itself after its first layout.
                        var wordSize by remember(grid.mystery) { mutableIntStateOf(30) }
                        Text(highlighted(grid.mystery.uppercase()), style = Type.serif(wordSize), maxLines = 1, softWrap = false,
                            modifier = Modifier.fillMaxWidth(),
                            onTextLayout = { if ((it.didOverflowWidth || it.getLineRight(0) > it.size.width) && wordSize > 16) wordSize -= 2 })
                        Text("${grid.theme} · ${grid.words.size} mots", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Palette.secondary, maxLines = 1)
                        Text(grid.clue, style = Type.serifItalic(14), color = Palette.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        DefiLine(result, place, Modifier.padding(top = 4.dp))
                    }
                }
            } else {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MiniGrid(DECOY_GRID)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(grid.theme, style = Type.serif(30), maxLines = 1)
                        Text("${grid.words.size} mots + 1 mot mystère", fontSize = 13.sp, color = Palette.secondary)
                        Button(open, Modifier.padding(top = 8.dp).height(46.dp).width(116.dp).testTag("home.defi.grille.play"), shape = RoundedCornerShape(23.dp)) {
                            Text("Jouer", fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                        }
                    }
                }
            }
        } else if (result != null) {
            // Done: the phrase on 2 lines at most, its moral on one, then time · place like the Mot du jour
            // (Yasin, 5 Dec 23h23: the phrase took the whole card and pushed the modes off screen).
            val phrase = DefiSchedule.phrase(today)
            var phraseSize by remember(phrase.text) { mutableIntStateOf(24) }
            Text(highlighted(phrase.text.uppercase()), style = Type.serif(phraseSize), maxLines = 2, modifier = Modifier.padding(top = 8.dp),
                onTextLayout = { if (it.hasVisualOverflow && phraseSize > 15) phraseSize -= 1 })
            Text(phrase.moral + ".", style = Type.serifItalic(15), color = Palette.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp))
            DefiLine(result, place, Modifier.padding(top = 8.dp))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
                Text("· · ·", style = Type.serif(34), letterSpacing = 6.sp, maxLines = 1, color = Palette.tertiary,
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Phrase masquée" })
                Button(open, Modifier.height(54.dp).width(128.dp).testTag("home.defi.phrase.play"), shape = RoundedCornerShape(27.dp)) {
                    Text("Jouer", fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                }
            }
            Text("Un proverbe, une morale, un chrono.", style = Type.serifItalic(18), color = Palette.secondary, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.padding(top = 16.dp, bottom = 12.dp).fillMaxWidth().height(1.dp).background(Palette.border))
        DefiWeekRow(state, today, kind, open, catchUp)
    }
}

/** Time (30 min at most) in gold, then the place, on one line like the Mot du jour. */
@Composable
private fun DefiLine(result: DefiResult, place: Pair<Int, Int>?, modifier: Modifier = Modifier) {
    Row(modifier.testTag("home.defi.numbers").semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.Bottom) {
        Text(Format.time(result.timeMs.coerceAtMost(DefiSchedule.MAX_MS)), fontSize = 20.sp, fontWeight = FontWeight.Bold,
            color = Palette.accent, maxLines = 1, softWrap = false)
        if (place != null) {
            val (rank, players) = place
            Text("· " + Format.ordinal(rank) + " / " + Format.number(players) + " joueur" + if (players > 1) "s" else "",
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Palette.foreground.copy(alpha = 0.85f), maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp, bottom = 2.dp))
        }
    }
}

/** The height the top cards share (the tallest one's), given by TopCards. */
private val LocalTopCardHeight = compositionLocalOf { 0.dp }
/** Room left at the top of each top card for the tabs over it, given by TopCards (0 elsewhere). */
private val LocalTopTabsRoom = compositionLocalOf { 0.dp }
/** The three daily steps done: a gold edge on the top card until midnight. */
private val LocalTopDone = compositionLocalOf { false }

/** Always the same made-up consonants: the Grille card shows what the game looks like, never today's grid (it could be searched before the clock starts). */
internal const val DECOY_GRID = "BRTMSLCPNDVTGRLSMCHNTBPRFLDSKMTNRCVL"

/**
 * This week's days of one challenge, Monday to Sunday: a mint check when it was done that day, a play symbol on a
 * missed day, which can still be caught up this week with 5 minutes more (like the Mot du jour).
 */
@Composable
private fun DefiWeekRow(state: AppViewModel, today: String, kind: DefiKind, playToday: () -> Unit, catchUp: (String) -> Unit) {
    val letters = listOf("L", "M", "M", "J", "V", "S", "D")
    Row {
        DefiProgress.week(today).forEachIndexed { index, day ->
            val done = state.defiResult(kind, day) != null
            val isToday = day == today
            val coming = day > today
            val missed = !done && day < today && day >= DefiSchedule.START
            val action: (() -> Unit)? = if (missed) { { catchUp(day) } } else if (isToday && !done) playToday else null
            Column(Modifier.weight(1f).then(if (action != null) Modifier.clickable(onClickLabel = "Jouer", onClick = action) else Modifier)
                .testTag("defiweek.${kind.key}.$day")
                .semantics(mergeDescendants = true) { contentDescription = Format.day(day) + if (done) " : fait" else if (isToday) " : à jouer" else if (missed) " : manqué, à rattraper avec 5 minutes en plus" else "" },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(30.dp)
                    .background(if (done) Palette.mint else if (coming) Color.Transparent else Palette.fill1, RoundedCornerShape(10.dp))
                    .then(if (coming) Modifier.drawBehind {
                        drawRoundRect(Palette.border, cornerRadius = CornerRadius(10.dp.toPx()),
                            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
                    } else Modifier.border(if (isToday) 1.5.dp else 1.dp, if (isToday) Palette.foreground else Palette.border, RoundedCornerShape(10.dp))),
                    contentAlignment = Alignment.Center) {
                    if (done) Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = Palette.ink)
                    else if (missed) Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp), tint = Palette.foreground)
                }
                Text(letters[index], fontSize = 11.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (isToday) Palette.foreground else Palette.tertiary, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
