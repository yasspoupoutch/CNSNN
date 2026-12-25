package com.poupoutch.cnsnn.ui

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import com.poupoutch.cnsnn.core.TypedAnswer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.key
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.R
import com.poupoutch.cnsnn.core.DailySchedule
import com.poupoutch.cnsnn.core.DefiGrid
import com.poupoutch.cnsnn.core.DefiKind
import com.poupoutch.cnsnn.core.DefiProgress
import com.poupoutch.cnsnn.core.DefiResult
import com.poupoutch.cnsnn.core.DefiSchedule
import com.poupoutch.cnsnn.core.EndlessGrid
import com.poupoutch.cnsnn.core.Format
import com.poupoutch.cnsnn.core.GameMode
import com.poupoutch.cnsnn.core.VowelColor
import com.poupoutch.cnsnn.core.WordEngine
import com.poupoutch.cnsnn.data.DefiRun
import com.poupoutch.cnsnn.state.AppViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The holidays of 1.7 (notes/grille-6x6/fetes/13-themes.png and noel-saint-valentin-images.png): pictures cut out of
 * one decor board per holiday, laid on the real cards of the home page and of the Défi tab. A holiday shows only
 * when its pictures ship in the app. An admin previews them any day with a long press on the Défi page title.
 */
enum class Holiday(val key: String, val title: String, val warm: Color, val cool: Color, private val pictures: Map<Spot, Int>) {
    NOEL("noel", "Noël", Color(0xFF9E1A29), Color(0xFF0F6B4D), mapOf(
        Spot.EDGE to R.drawable.noel_bord, Spot.CORNER to R.drawable.noel_coin, Spot.CORNER2 to R.drawable.noel_coin2,
        Spot.SCENE to R.drawable.noel_scene, Spot.BRANCH to R.drawable.noel_branche, Spot.HANGING to R.drawable.noel_suspendu,
        Spot.PARTICLE to R.drawable.noel_particule, Spot.TAB to R.drawable.noel_onglet, Spot.GIFT to R.drawable.noel_cadeau)),
    NOUVEL_AN("nouvelan", "Nouvel An", Color(0xFF9E751F), Color(0xFF33389E), mapOf(
        Spot.EDGE to R.drawable.nouvelan_bord, Spot.CORNER to R.drawable.nouvelan_coin, Spot.CORNER2 to R.drawable.nouvelan_coin2,
        Spot.SCENE to R.drawable.nouvelan_scene, Spot.BRANCH to R.drawable.nouvelan_branche,
        Spot.PARTICLE to R.drawable.nouvelan_particule, Spot.TAB to R.drawable.nouvelan_onglet, Spot.GIFT to R.drawable.nouvelan_cadeau, Spot.YEAR to R.drawable.nouvelan_annee)),
    EPIPHANIE("epiphanie", "Épiphanie", Color(0xFFA8701A), Color(0xFF6B338F), mapOf(
        Spot.EDGE to R.drawable.epiphanie_bord, Spot.CORNER to R.drawable.epiphanie_coin, Spot.CORNER2 to R.drawable.epiphanie_coin2,
        Spot.SCENE to R.drawable.epiphanie_scene, Spot.BRANCH to R.drawable.epiphanie_branche, Spot.HANGING to R.drawable.epiphanie_suspendu,
        Spot.PARTICLE to R.drawable.epiphanie_particule, Spot.TAB to R.drawable.epiphanie_onglet, Spot.GIFT to R.drawable.epiphanie_cadeau));

    /** Edge: along a card's top (snow). Corner, corner 2: over the main card's top corners (hat, holly). Scene: its
     *  bottom right (village). Branch, hanging, particle: the top of the home page. Tab: the Défi tab. Gift: Sprint. */
    enum class Spot { EDGE, CORNER, CORNER2, SCENE, BRANCH, HANGING, PARTICLE, TAB, GIFT, YEAR }
    fun picture(spot: Spot): Int? = pictures[spot]
    val ready: Boolean get() = pictures.isNotEmpty()

    companion object {
        var preview by mutableStateOf<Holiday?>(null)
        /** Today's holiday (or the admin's preview), when its pictures ship in the app. */
        fun of(day: String): Holiday? = (preview ?: dated(day))?.takeIf { it.ready }
        fun dated(day: String): Holiday? = when (day.takeLast(5)) {
            "12-24", "12-25" -> NOEL
            "12-31", "01-01" -> NOUVEL_AN
            "01-06" -> EPIPHANIE
            else -> null
        }
        /** The admin's preview: off, then each holiday with its pictures, then off again. */
        fun nextPreview() {
            val ready = entries.filter { it.ready }
            val at = ready.indexOf(preview)
            preview = if (at + 1 < ready.size) ready[at + 1] else null
        }
    }
}

/**
 * A holiday's picture drawn over this element, outside its bounds if need be. Only drawn: it never changes the
 * layout (safe in rows of intrinsic height, see ChampionFooter) nor catches a tap. [width] null: the element's
 * width less [inset] on each side.
 */
@Composable
fun Modifier.holidayPicture(holiday: Holiday?, spot: Holiday.Spot, width: Dp?, align: Alignment, x: Dp = 0.dp, y: Dp = 0.dp,
                            rotation: Float = 0f, inset: Dp = 0.dp, alpha: Float = 1f): Modifier {
    val id = holiday?.picture(spot) ?: return this
    val painter = painterResource(id)
    return this.drawWithContent {
        drawContent()
        val source = painter.intrinsicSize
        if (source.width <= 0f || source.height <= 0f) return@drawWithContent
        val w = width?.toPx() ?: (size.width - 2 * inset.toPx()).coerceAtLeast(1f)
        val h = w * source.height / source.width
        val at = align.align(IntSize(w.roundToInt(), h.roundToInt()), IntSize(size.width.roundToInt(), size.height.roundToInt()), layoutDirection)
        translate(at.x + x.toPx(), at.y + y.toPx()) {
            rotate(rotation, pivot = Offset(w / 2, h / 2)) { with(painter) { draw(Size(w, h), alpha) } }
        }
    }
}

/** "12e / 55 joueurs". */
fun placeText(place: Pair<Int?, Int>?): String? {
    val rank = place?.first ?: return null
    return Format.ordinal(rank) + " / " + Format.number(place.second) + if (place.second > 1) " joueurs" else " joueur"
}

internal val stepTitles = listOf("Mot du jour", "Grille du jour", "Phrase du jour")

/**
 * The Défi tab (1.7, notes/defi-onglet/onglet-defi-final.png): today's three steps, the week, the streak and the
 * next colour to unlock. A finished step folds into one line with its result and its place.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun DefiScreen(state: AppViewModel, playDaily: () -> Unit, play: (DefiKind) -> Unit) {
    var today by remember { mutableStateOf(DailySchedule.key()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis(); today = DailySchedule.key() } }
    var colors by rememberSaveable { mutableStateOf(false) }
    val steps = DefiProgress.steps(state.progress, today)
    val holiday = Holiday.of(today)
    LaunchedEffect(today, state.uid) {
        state.refreshHomeDayRank()
        state.refreshDefiPlace(DefiKind.GRID, today)
        state.refreshDefiPlace(DefiKind.PHRASE, today)
    }
    val haptics = rememberHaptics()
    Box(Modifier.fillMaxSize()) {
        if (holiday == Holiday.NOEL) SnowFall(Modifier.fillMaxWidth().height(420.dp))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp)
            .holidayPicture(holiday, Holiday.Spot.YEAR, 250.dp, Alignment.TopCenter, x = 50.dp, y = (-58).dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Header: the date, the title, the streak.
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(Format.day(today), color = Palette.secondary, fontSize = 15.sp)
                    Text("Défi du jour", style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { if (state.isAdmin) { Holiday.nextPreview(); haptics.selection() } }))
                }
                val streak = DefiProgress.streak(state.progress, today)
                if (streak > 0) Row(Modifier.background(Palette.fill1, RoundedCornerShape(50)).border(1.dp, Palette.border, RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 9.dp).semantics(mergeDescendants = true) { contentDescription = "Série de $streak défis" },
                    verticalAlignment = Alignment.CenterVertically) {
                    PictoIcon(Picto.STREAK, Palette.foreground, 18.dp)
                    Text(if (streak > 1) "$streak jours" else "1 jour", fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
                }
            }
            WeekStrip(state, today)
            // No "1 sur 3" any more: the week's dots already show it (Yasin, 5 Dec).
            Row(verticalAlignment = Alignment.CenterVertically) {
                val seconds = Duration.between(Instant.ofEpochMilli(now), DailySchedule.nextDay(Instant.ofEpochMilli(now))).seconds
                Text("Nouveau défi dans " + Format.nextWord(seconds), color = Palette.secondary, fontSize = 15.sp, maxLines = 1)
            }
            val order = (0..2).filter { steps[it] } + (0..2).filter { !steps[it] }
            val firstOpen = order.firstOrNull { !steps[it] }
            order.forEach { step ->
                val open = { when (step) { 0 -> playDaily(); 1 -> play(DefiKind.GRID); else -> play(DefiKind.PHRASE) } }
                if (steps[step]) DoneRow(state, step, today, if (step == 0) null else open)
                else OpenCard(step, today, holiday, step == firstOpen) { haptics.selection(); open() }
            }
            RewardLine(state, steps.all { it }) { colors = true }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (colors) FullScreen("Mes couleurs", { colors = false }) { VowelColorsContent(state) { colors = false } }
}

@Composable
private fun WeekStrip(state: AppViewModel, today: String) {
    val letters = listOf("L", "M", "M", "J", "V", "S", "D")
    Row(Modifier.fillMaxWidth()) {
        DefiProgress.week(today).forEachIndexed { index, day ->
            val done = DefiProgress.steps(state.progress, day)
            val isToday = day == today
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = Format.weekday(day) + ", ${done.count { it }} sur 3" },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(letters[index], fontSize = 13.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (isToday) Palette.foreground else Palette.tertiary)
                Row(Modifier.padding(top = 6.dp).border(1.5.dp, if (isToday) Palette.accent else Color.Transparent, RoundedCornerShape(50))
                    .padding(horizontal = 5.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    done.forEach { Box(Modifier.size(7.dp).background(if (it) Palette.mint else Palette.fill2, CircleShape)) }
                }
            }
        }
    }
}

/** Title, the word or phrase found, and "0:51 · 12e / 55 joueurs". */
@Composable
private fun DoneRow(state: AppViewModel, step: Int, today: String, open: (() -> Unit)?) {
    val (detail, line) = when (step) {
        0 -> {
            val attempt = state.progress.attempts.firstOrNull { it.mode == GameMode.DAILY && it.dailyKey == today && it.onTime }
            val word = attempt?.let { state.card(it.cardID)?.wordFull?.uppercase() }
            val time = attempt?.let { if (it.correct) Format.clock(it.shownMs) else "Raté" }
            word to listOfNotNull(time, placeText(state.homeDayRank(today))).joinToString(" · ")
        }
        1 -> DefiSchedule.grid(today).mystery.uppercase() to listOfNotNull(state.defiResult(DefiKind.GRID, today)?.let { Format.clock(it.timeMs.coerceAtMost(DefiSchedule.MAX_MS)) },
            placeText(state.defiPlace(DefiKind.GRID, today)?.let { it.first to it.second })).joinToString(" · ")
        else -> DefiSchedule.phrase(today).text.uppercase() to listOfNotNull(state.defiResult(DefiKind.PHRASE, today)?.let { Format.clock(it.timeMs.coerceAtMost(DefiSchedule.MAX_MS)) },
            placeText(state.defiPlace(DefiKind.PHRASE, today)?.let { it.first to it.second })).joinToString(" · ")
    }
    Surface(Modifier.fillMaxWidth().testTag("defi.done.$step").then(if (open != null) Modifier.clickable(onClick = open) else Modifier),
        shape = RoundedCornerShape(24.dp), color = Palette.surface.copy(alpha = 0.82f), contentColor = Palette.foreground,
        border = androidx.compose.foundation.BorderStroke(1.dp, Palette.border)) {
        // The title and the time · place on the first line, the word or phrase under them across the whole row:
        // a long phrase never squeezes the time again (Yasin, 5 Dec 23h30: "3" only).
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Check, null, tint = Palette.mint, modifier = Modifier.size(20.dp))
                Text(stepTitles[step], fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, softWrap = false,
                    modifier = Modifier.padding(start = 12.dp))
                var lineScale by remember(line) { mutableFloatStateOf(1f) }
                Text(line, fontSize = 14.sp * lineScale, fontWeight = FontWeight.SemiBold, color = Palette.foreground.copy(alpha = 0.85f), maxLines = 1, softWrap = false,
                    textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 8.dp),
                    onTextLayout = { if ((it.didOverflowWidth || it.getLineRight(0) > it.size.width) && lineScale > 0.7f) lineScale = maxOf(0.7f, lineScale * 0.92f) })
            }
            if (detail != null) Text(detail, fontSize = 13.sp, color = Palette.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 32.dp, top = 2.dp))
        }
    }
}

@Composable
private fun OpenCard(step: Int, today: String, holiday: Holiday?, first: Boolean, open: () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        SectionCard(Modifier.clickable(onClick = open).testTag("defi.open.$step"), radius = 30.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Kicker(stepTitles[step], Palette.foreground, Modifier.weight(1f))
                Text("À jouer", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Palette.onAccent,
                    modifier = Modifier.background(Palette.accent, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 5.dp))
            }
            when (step) {
                0 -> {
                    Text("Un mot à retrouver", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                    Text("Les voyelles ont disparu : à vous de les remettre.", color = Palette.secondary, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                }
                1 -> {
                    val grid = DefiSchedule.grid(today)
                    Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${grid.words.size} mots cachés", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text("puis un mot mystère avec les lettres restantes", color = Palette.secondary, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                        // Never the real grid or phrase before playing: the clock only starts on opening, so studying
                        // them here first gave a better rank (Yasin, 6 Dec). Same decoy and dots as the home cards.
                        MiniGrid(DECOY_GRID, Modifier.padding(start = 12.dp))
                    }
                }
                else -> {
                    Text("· · ·", style = Type.serif(38), letterSpacing = 6.sp, maxLines = 1, color = Palette.tertiary,
                        modifier = Modifier.padding(top = 12.dp).semantics { contentDescription = "Phrase masquée" })
                    Text("Une expression à retrouver", color = Palette.secondary, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        if (holiday != null) Box(Modifier.matchParentSize()
            .holidayPicture(holiday, Holiday.Spot.EDGE, null, Alignment.TopCenter, y = (-6).dp, inset = 10.dp)
            .holidayPicture(if (first) holiday else null, Holiday.Spot.CORNER, 62.dp, Alignment.TopStart, x = (-16).dp, y = (-26).dp, rotation = -18f))
    }
}

@Composable
internal fun MiniGrid(letters: String, modifier: Modifier = Modifier) {
    // Square cells of a fixed size, like DoneGrid: a 6 × 6 grid stays a square on every phone (Yasin, 6 Dec: it was
    // a tall rectangle on Android, the text's line height made the rows taller than the columns).
    Column(modifier.background(Palette.fill1, RoundedCornerShape(12.dp)).border(1.dp, Palette.border, RoundedCornerShape(12.dp)).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (row in 0 until DefiGrid.SIZE) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (col in 0 until DefiGrid.SIZE) Box(Modifier.size(17.dp), contentAlignment = Alignment.Center) {
                Text(letters[row * DefiGrid.SIZE + col].toString(), fontSize = with(LocalDensity.current) { 11.dp.toSp() }, fontWeight = FontWeight.Bold,
                    color = Palette.secondary, textAlign = TextAlign.Center,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)))
            }
        }
    }
}

/** Today's grid once it is done (home card): the words' cells in mint, the mystery word's letters in gold. */
@Composable
internal fun DoneGrid(grid: DefiGrid, modifier: Modifier = Modifier) {
    val free = grid.freeCells.toSet()
    Column(modifier.background(Palette.fill1, RoundedCornerShape(12.dp)).border(1.dp, Palette.border, RoundedCornerShape(12.dp)).padding(6.dp)
        .clearAndSetSemantics { }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (row in 0 until DefiGrid.SIZE) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (col in 0 until DefiGrid.SIZE) {
                val cell = row * DefiGrid.SIZE + col
                val gold = cell in free
                Box(Modifier.size(17.dp).background(if (gold) Palette.accent.copy(alpha = 0.16f) else Palette.mint.copy(alpha = 0.13f), RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center) {
                    // Centred in its square whatever the phone's text size (Yasin's S9, 5 Dec): fixed size, no font padding.
                    Text(grid.letters[cell].toString(), fontSize = with(LocalDensity.current) { 11.dp.toSp() }, fontWeight = FontWeight.Bold,
                        color = if (gold) Palette.accent else Palette.secondary, textAlign = TextAlign.Center,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)))
                }
            }
        }
    }
}

@Composable
private fun RewardLine(state: AppViewModel, complete: Boolean, open: () -> Unit) {
    val done = DefiProgress.completedDays(state.progress)
    val next = VowelColor.next(done)
    val justUnlocked = if (complete) VowelColor.entries.lastOrNull { it.defis == done && it != VowelColor.GOLD } else null
    Row(Modifier.fillMaxWidth().background(Palette.accent.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
        .border(1.dp, Palette.accent.copy(alpha = 0.35f), RoundedCornerShape(24.dp)).clickable(onClick = open).padding(18.dp).testTag("defi.reward"),
        verticalAlignment = Alignment.CenterVertically) {
        PictoIcon(Picto.GIFT, Palette.accent, 26.dp)
        Text(buildAnnotatedString {
            when {
                justUnlocked != null -> {
                    append("Couleur ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Palette.vowelColor(justUnlocked))) { append(justUnlocked.title) }
                    append(" débloquée !" + (next?.let { " Prochaine : ${it.title} · $done/${it.defis} jours" } ?: ""))
                }
                next != null -> {
                    append(if (complete) "Prochaine couleur : " else "Faites les 3 pour avancer vers votre prochaine couleur : ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Palette.vowelColor(next))) { append(next.title) }
                    append(" · $done/${next.defis} jours")
                }
                else -> append("Toutes les couleurs sont à vous. Choisissez-la dans Profil.")
            }
        }, fontSize = 15.sp, modifier = Modifier.padding(start = 14.dp))
    }
}

/** Falling snow behind the Défi page at Noël (still when animations are off). */
@Composable
private fun SnowFall(modifier: Modifier) {
    val reduce = rememberReduceMotion()
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(reduce) { if (!reduce && !isTesting()) while (true) androidx.compose.runtime.withFrameMillis { time = it } }
    val flakes = remember { (0 until 36).map { i -> val r = ((i * 7919) % 1000) / 1000f; val s = ((i * 104729) % 1000) / 1000f; floatArrayOf(i / 36f + r * 0.03f, 18 + s * 26, 2 + r * 3, s) } }
    Canvas(modifier) {
        val t = time / 1000f
        for (f in flakes) {
            val y = (f[3] * size.height + t * f[1] * density) % size.height
            val x = f[0] * size.width + sin(t * 0.8f + f[3] * 6) * 8 * density
            drawCircle(Color.White.copy(alpha = 0.75f * (1 - y / size.height)), f[2] * density / 2, Offset(x, y))
        }
    }
}

// ---- Grid board

/** The 6 × 6 consonants: a slide along a row, a column or a diagonal selects a line; found words stay under a gold capsule. */
@Composable
fun GridBoard(letters: String, found: List<List<Int>>, modifier: Modifier = Modifier, glow: Set<Int> = emptySet(), dimmed: Set<Int> = emptySet(),
              enabled: Boolean = true, select: (List<Int>) -> Unit) {
    val size = DefiGrid.SIZE
    var selection by remember { mutableStateOf(emptyList<Int>()) }
    val haptics = rememberHaptics()
    val inFound = found.flatten().toSet()
    val mystery = dimmed.isNotEmpty()
    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "Grille de consonnes : " + letters.chunked(size).joinToString(", ") }) {
        val side = constraints.maxWidth.toFloat()
        val cell = side / size
        fun cellAt(p: Offset): Int = (p.y / cell).toInt().coerceIn(0, size - 1) * size + (p.x / cell).toInt().coerceIn(0, size - 1)
        fun snapped(start: Int, p: Offset): List<Int> {
            val sr = start / size; val sc = start % size
            val dx = p.x / cell - (sc + 0.5f); val dy = p.y / cell - (sr + 0.5f)
            if (hypot(dx, dy) < 0.45f) return listOf(start)
            val octant = (atan2(dy, dx) / (Math.PI.toFloat() / 4)).roundToInt()
            val dirs = listOf(0 to 1, 1 to 1, 1 to 0, 1 to -1, 0 to -1, -1 to -1, -1 to 0, -1 to 1)
            val (rs, cs) = dirs[Math.floorMod(octant, 8)]
            var steps = maxOf(0, ((dx * cs + dy * rs) / (rs * rs + cs * cs)).roundToInt())
            while (steps > 0 && (sr + rs * steps !in 0 until size || sc + cs * steps !in 0 until size)) steps--
            return (0..steps).map { (sr + rs * it) * size + sc + cs * it }
        }
        Canvas(Modifier.fillMaxSize().pointerInput(enabled, letters) {
            if (!enabled) return@pointerInput
            var start = -1
            detectDragGestures(onDragStart = { p -> start = cellAt(p); selection = listOf(start); haptics.key() },
                onDragEnd = { val picked = selection; selection = emptyList(); if (picked.size > 1) select(picked) },
                onDragCancel = { selection = emptyList() }) { change, _ ->
                if (start < 0) return@detectDragGestures
                val line = snapped(start, change.position)
                if (line != selection) { if (line.size != selection.size) haptics.selection(); selection = line }
            }
        }) {
            fun capsule(cells: List<Int>, fill: Color, stroke: Color) {
                if (cells.isEmpty()) return
                fun center(i: Int) = Offset((i % size + 0.5f) * cell, (i / size + 0.5f) * cell)
                val a = center(cells.first()); val b = center(cells.last())
                val h = cell * 0.74f
                val length = hypot(b.x - a.x, b.y - a.y) + h
                val angle = Math.toDegrees(atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())).toFloat()
                translate((a.x + b.x) / 2, (a.y + b.y) / 2) {
                    rotate(angle, Offset.Zero) {
                        drawRoundRect(fill, Offset(-length / 2, -h / 2), Size(length, h), CornerRadius(h / 2))
                        drawRoundRect(stroke, Offset(-length / 2, -h / 2), Size(length, h), CornerRadius(h / 2), style = Stroke(1.6.dp.toPx()))
                    }
                }
            }
            // The mystery word to find: only its letters stay in gold, on full gold discs; the words found go grey and
            // quiet (Yasin, 5 Dec, notes/grille-6x6/mot-mystere-lettres-or.png, left).
            if (mystery) found.forEach { capsule(it, Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.16f)) }
            else found.forEach { capsule(it, Palette.accent.copy(alpha = 0.2f), Palette.accent) }
            if (selection.isNotEmpty()) capsule(selection, Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.5f))
            glow.forEach { i ->
                val c = Offset((i % size + 0.5f) * cell, (i / size + 0.5f) * cell)
                if (mystery) {
                    drawCircle(Palette.accent.copy(alpha = 0.25f), cell * 0.48f, c)
                    drawCircle(Palette.accent, cell * 0.38f, c)
                } else drawCircle(Palette.accent, cell * 0.4f, c, style = Stroke(2.dp.toPx()))
            }
        }
        val cellDp = with(LocalDensity.current) { cell.toDp() }
        // Each letter centred in its square (and so in its gold disc), whatever the phone's text size: the size
        // follows the cell, not the font setting, and the font's extra padding is removed (Yasin's S9, 5 Dec).
        val letterSize = with(LocalDensity.current) { (cellDp * 0.44f).toSp() }
        for (index in 0 until size * size) {
            Box(Modifier.offset { IntOffset(((index % size) * cell).roundToInt(), ((index / size) * cell).roundToInt()) }.size(cellDp)
                .alpha(if (index in dimmed) 0.3f else 1f), contentAlignment = Alignment.Center) {
                Text(letters[index].toString(), fontSize = letterSize,
                    fontWeight = if (mystery && index in glow) FontWeight.ExtraBold else FontWeight.SemiBold, textAlign = TextAlign.Center,
                    color = if (mystery) (if (index in glow) Palette.ink else Palette.secondary)
                        else if (index in glow || index in inFound) Palette.accent else Palette.foreground,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)))
            }
        }
    }
}

@Composable
private fun DefiTopBar(title: String, subtitle: String, time: () -> Int, close: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        IconButton(close, Modifier.align(Alignment.CenterStart)) { Icon(Icons.Filled.Close, "Fermer") }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(subtitle, fontSize = 12.sp, color = Palette.tertiary, maxLines = 1)
        }
        Text(Format.clock(time().also { tick }), fontWeight = FontWeight.Bold, fontSize = 14.sp,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).background(Palette.fill1, RoundedCornerShape(50)).padding(horizontal = 13.dp, vertical = 8.dp))
    }
}

@Composable
private fun HintButton(text: String, enabled: Boolean = true, tag: String = "", small: Boolean = false, onClick: () -> Unit) {
    TextButton(onClick, enabled = enabled, modifier = Modifier.testTag(tag).background(Palette.fill1, RoundedCornerShape(50)).then(if (small) Modifier.height(32.dp) else Modifier),
        contentPadding = if (small) PaddingValues(horizontal = 12.dp) else ButtonDefaults.TextButtonContentPadding) {
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = if (small) 13.sp else 14.sp)
    }
}

// ---- Grille du jour

/** For the small-screen test only: open the Grille with every word found, to check the mystery-word screen. */
object DefiTestHooks { @Volatile var gridSolved = false; @Volatile var place: Pair<Int, Int>? = null }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GridGameScreen(state: AppViewModel, next: (DefiKind?) -> Unit, catchUpDay: String? = null, endless: Boolean = false, playClassic: () -> Unit = {}, close: () -> Unit) {
    // A missed day of this week, caught up, or today.
    val day = remember { catchUpDay ?: DailySchedule.key() }
    // Grilles en illimité: the grid in progress, or a new one, built from the Classique cards (no ranking).
    val endlessRun = remember { if (endless) state.local.loadEndlessRun() else null }
    val grid = remember(day) { endlessRun?.let { EndlessGrid.make(it.day.toULongOrNull() ?: 0uL) } ?: DefiSchedule.grid(day) }
    // Played from the home page: the Défi tab needs no discovery any more (Yasin 15 Dec, build 60).
    LaunchedEffect(Unit) { state.local.defiIntroSeen = true }
    var tutorial by remember { mutableStateOf(!endless && !state.local.gridTutorialSeen && state.defiResult(DefiKind.GRID, day) == null && !isTesting()) }
    // A run saved by another version of the app (other grid that day): only the words this grid has, once each.
    var run by remember { mutableStateOf((endlessRun ?: state.local.loadDefiRun(DefiKind.GRID, day, catchUpDay != null)).let { r -> r.copy(found = r.found.filter { it in grid.words.indices }.distinct()) }
        .let { r -> if (DefiTestHooks.gridSolved) r.copy(found = grid.words.indices.toList()) else r }) }
    var hinted by remember { mutableStateOf<Int?>(null) }
    var answer by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    // Where the caret is (null: at the end), moved like in the other games (Yasin, 5 Dec).
    var cursor by remember { mutableStateOf<Int?>(null) }
    var mistakeTick by remember { mutableIntStateOf(0) }
    var confirmReveal by remember { mutableStateOf(false) }
    var mysteryHints by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(if (endless) null else state.defiResult(DefiKind.GRID, day)) }
    val doneBefore = remember { finished != null }
    // The mot mystère just found: its discs fly onto the word, which bursts like a found word, then the result.
    var celebration by remember { mutableStateOf<DefiResult?>(null) }
    // The discs and the answer line leave the screen to the celebration, which draws them from its first image.
    var flying by remember { mutableStateOf(false) }
    var gridRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var answerRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val reduceMotion = rememberReduceMotion()
    LaunchedEffect(Unit) { DuelSound.warmWord(context) }
    val haptics = rememberHaptics()
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    fun save(r: DefiRun) { run = r; if (endless) state.local.saveEndlessRun(r) else state.local.saveDefiRun(DefiKind.GRID, r) }
    val foundSet = run.found.toSet()
    val allFound = run.found.size >= grid.words.size
    fun submit() {
        if (answer.isEmpty() || celebration != null) return
        if (grid.mysteryMatches(answer)) {
            haptics.success()
            val result = DefiResult(run.totalMs(), run.hints)
            if (endless) { state.local.clearEndlessRun(); state.local.endlessGrids += 1 }
            else state.recordDefi(DefiKind.GRID, result.timeMs, result.hints, day)
            // The discs fly onto the word, which bursts (Yasin 24 Dec, C), then the result; at once when animations are off.
            if (isTesting() || reduceMotion || gridRect == null || answerRect == null) finished = result else celebration = result
        } else {
            haptics.retry(); wrong = true
            mistakeTick++; scope.launch { shake.snapTo(0f); shake.animateTo(1f, tween(400)) }
        }
    }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize()) {
        AmbientBackground(dimmed = finished == null)
        val result = finished
        when {
            tutorial -> GridTutorial(close) {
                state.local.gridTutorialSeen = true; tutorial = false
                // The clock starts now: the tutorial does not count.
                if (run.found.isEmpty() && run.hints == 0) save(DefiRun(day, System.currentTimeMillis(), catchUp = catchUpDay != null))
            }
            result != null && endless -> EndlessResultCard(grid, result, state.local.endlessGrids) { following -> next(if (following) DefiKind.GRID else null) }
            result != null -> DefiResultCard(state, DefiKind.GRID, grid.mystery.uppercase(), grid.clue, result, celebrate = !doneBefore, catchUpDay = catchUpDay) { continueDefi ->
                if (continueDefi && catchUpDay == null && DefiProgress.done(state.progress, day) == 3) playClassic()
                else next(if (continueDefi && catchUpDay == null && state.defiResult(DefiKind.PHRASE, day) == null) DefiKind.PHRASE else null)
            }
            else -> Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().readableWidth().padding(horizontal = 16.dp)) {
                DefiTopBar(if (endless) "Grilles en illimité" else "Grille du jour", grid.theme, { run.totalMs() }, close)
                // Everything on one screen, without scrolling (Yasin, iPhone and Galaxy S9, 5 Dec): the grid takes the
                // height the clues leave, between 200 and 310 dp (still big enough to slide a finger on), and shrinks
                // once every word is found. A new scroll state then: the mystery word starts at the top.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val compact = maxHeight < 660.dp
                var belowPx by remember { mutableIntStateOf(0) }
                val room = maxHeight - with(LocalDensity.current) { belowPx.toDp() } - 22.dp
                val side = if (allFound) room.coerceIn(140.dp, 200.dp) else minOf(380.dp, maxWidth, maxOf(200.dp, room))
                Column(Modifier.fillMaxSize().verticalScroll(key(allFound) { rememberScrollState() }), verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    GridBoard(grid.letters, run.found.map { grid.words[it].cells }, Modifier.padding(top = 4.dp).size(animateDpAsState(side, label = "grid").value)
                        .onGloballyPositioned { gridRect = it.boundsInRoot() },
                        glow = if (allFound) (if (flying) emptySet() else grid.freeCells.toSet()) else setOfNotNull(hinted?.let { grid.words[it].cells.first() }),
                        dimmed = if (allFound) grid.words.flatMap { it.cells }.toSet() else emptySet(), enabled = !allFound) { selection ->
                        val index = grid.match(selection, foundSet)
                        if (index == null) haptics.retry()
                        else { haptics.success(); if (hinted == index) hinted = null; save(run.copy(found = run.found + index)) }
                    }
                    Column(Modifier.fillMaxWidth().onSizeChanged { belowPx = it.height }, verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!allFound) {
                        // The prototype Yasin validated (notes/grille-6x6/grille.html): one glass card, "MOTS CACHÉS 0/9" on
                        // top, then one line per hidden word: its clue, and a "_" per consonant to find; once found, a mint
                        // check and the whole word with its vowels in gold.
                        Column(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.055f), RoundedCornerShape(26.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(26.dp))
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp)) {
                            // The hint button sits in the header, next to the count (validated mockup, 5 Dec), to save a line.
                            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("MOTS CACHÉS", fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.2.sp, color = Palette.secondary)
                                Text(buildAnnotatedString {
                                    withStyle(SpanStyle(color = Palette.mint)) { append("${run.found.size}") }
                                    append("/${grid.words.size}")
                                }, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { contentDescription = "${run.found.size} mots trouvés sur ${grid.words.size}" })
                                HintButton("Indice +20 s", tag = "grid.hint", small = true) {
                                    haptics.selection()
                                    val h = hinted
                                    if (h != null && h !in foundSet) { hinted = null; save(run.copy(hints = run.hints + 1, found = run.found + h)) }
                                    else { hinted = grid.words.indices.firstOrNull { it !in foundSet }; save(run.copy(hints = run.hints + 1)) }
                                }
                            }
                            // One size for every clue (Yasin, 6 Dec: mixed sizes "gâche tout"): the list shrinks together until
                            // its longest clue fits, down to 80 %, and only beyond that a clue ends with "…".
                            var listScale by remember(grid) { mutableFloatStateOf(1f) }
                            grid.words.forEachIndexed { index, word ->
                                val done = index in foundSet
                                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
                                // Sizes in dp, like the grid's letters: a phone set to bigger text (Yasin's S9, 6 Dec) wrapped every
                                // clue on two lines and the grid fell to its 200 dp floor. The theme's 24 sp line height made every
                                // row 35 dp tall too: the line height follows the letters.
                                val fs = with(LocalDensity.current) { (if (compact) 12.5.dp else 13.5.dp).toSp() }
                                Row(Modifier.fillMaxWidth().padding(vertical = if (compact) 3.dp else 4.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                                    // One line per clue, a long one in smaller letters, so the grid gets the room (Yasin chose
                                    // the compact list, 5 Dec, notes/grille-6x6/grille-plus-grande-A-B.png).
                                    // A clue a bit too long goes a little smaller; a really long one takes two lines rather than
                                    // tiny letters (S9 capture, 5 Dec).
                                    // Always one line (Yasin, 6 Dec: two-line clues made the grid small again).
                                    // At 80 % a clue still too long goes on two lines rather than ending with "…" (Yasin, 9 Dec).
                                    val atFloor = listScale <= 0.8f
                                    Text(word.clue, fontSize = fs * listScale, lineHeight = fs * 1.25f, maxLines = if (atFloor) 2 else 1, softWrap = atFloor, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                                        color = if (done) Palette.secondary else if (hinted == index) Palette.accent else Palette.foreground.copy(alpha = 0.88f),
                                        onTextLayout = { if (it.hasVisualOverflow && listScale > 0.8f) listScale = maxOf(0.8f, listScale - 0.04f) })
                                    if (done) Text(buildAnnotatedString {
                                        withStyle(SpanStyle(color = Palette.mint, letterSpacing = 0.sp)) { append("✓  ") }
                                        append(highlighted(word.word.uppercase()))
                                    }, fontSize = fs, lineHeight = fs * 1.25f, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, maxLines = 1, softWrap = false)
                                    else Text(List(word.cells.size) { "_" }.joinToString(" "), fontSize = fs, lineHeight = fs * 1.25f, softWrap = false, fontWeight = FontWeight.Bold, letterSpacing = 2.sp,
                                        maxLines = 1, color = Palette.secondary, modifier = Modifier.semantics { contentDescription = "${word.cells.size} consonnes" })
                                }
                            }
                        }
                    } else {
                        Kicker("Mot mystère", Palette.accent)
                        Text(grid.clue, color = Palette.secondary, textAlign = TextAlign.Center)
                        Text("${grid.freeCells.size} lettres dorées, dans le désordre", fontSize = 12.sp, color = Palette.tertiary)
                        // Where to type must be obvious: the answer line of the other games, "votre réponse" until the first
                        // letter, and a caret that a touch or the space bar moves inside the word.
                        Box(Modifier.fillMaxWidth().onGloballyPositioned { answerRect = it.boundsInRoot() }.alpha(if (flying) 0f else 1f)) {
                            AnswerLine(answer, mistakeTick, true, wrong, cursor) { cursor = TypedAnswer(answer, cursor).place(it).cursor }
                        }
                        // The next letter after what is already right: "C" typed for CALENDRIER gives "CA", never "C"
                        // again (Yasin's test, 4 Dec: a hint after a right start used to show nothing and still cost 20 s).
                        val target = WordEngine.normalize(grid.mystery)
                        val right = WordEngine.normalize(answer).zip(target).takeWhile { it.first == it.second }.size
                        // Like the Mot du jour: when the next hint would be the last letter, it shows the word (Yasin, 5 Dec).
                        val reveals = maxOf(mysteryHints, right) + 1 >= target.length
                        val giveHint = {
                            save(run.copy(hints = run.hints + 1))
                            mysteryHints = minOf(target.length, maxOf(mysteryHints, right) + 1)
                            answer = if (reveals) target else target.take(mysteryHints); cursor = null; wrong = false
                            if (reveals) submit()
                        }
                        HintButton(if (reveals) "Afficher le mot (+20 s)" else "Indice (+20 s)", tag = "grid.mysteryHint") {
                            haptics.selection()
                            // The word already typed whole and right: nothing to give, it is just sent (no penalty).
                            // Showing the whole word is asked first (Yasin, 5 Dec).
                            when {
                                right >= target.length -> submit()
                                reveals -> confirmReveal = true
                                else -> giveHint()
                            }
                        }
                        if (confirmReveal) AlertDialog({ confirmReveal = false },
                            confirmButton = { TextButton({ confirmReveal = false; giveHint() }, Modifier.testTag("grid.confirmReveal")) { Text("Afficher le mot") } },
                            dismissButton = { TextButton({ confirmReveal = false }) { Text("Continuer") } },
                            title = { Text("Afficher le mot ?") },
                            text = { Text("La grille se termine, avec 20 s de plus.") })
                    }
                    }
                }
                }
                if (allFound) LetterKeyboard(press = { l ->
                        wrong = false
                        if (l != " ") { val t = TypedAnswer(answer, cursor, 20).insert(l); answer = t.text; cursor = t.cursor; haptics.key() }
                    }, delete = { wrong = false; val t = TypedAnswer(answer, cursor, 20).deleteBackward(); answer = t.text; cursor = t.cursor },
                    submit = ::submit, enabled = true, clear = { answer = ""; cursor = null },
                    moveCursor = { steps -> cursor = TypedAnswer(answer, cursor).move(steps).cursor })
            }
        }
        celebration?.let { pending ->
            val word = grid.mystery.uppercase()
            val consonants = word.filter { !it.isWhitespace() && !isVowel(it) }
            // Each consonant takes the first free disc with its letter: the same discs as GridBoard draws.
            val rect = gridRect!!
            val cell = rect.width / DefiGrid.SIZE
            val free = grid.freeCells.toMutableList()
            val discs = consonants.mapNotNull { c ->
                if (free.isEmpty()) return@mapNotNull null
                val at = free.indexOfFirst { fold(grid.letters[it]) == fold(c) }.takeIf { it >= 0 } ?: 0
                val index = free.removeAt(at)
                Offset(rect.left + (index % DefiGrid.SIZE + 0.5f) * cell, rect.top + (index / DefiGrid.SIZE + 0.5f) * cell)
            }
            WordCelebration(word, consonants, answerRect, showsRank = false, standing = { null },
                showSheet = { if (finished == null) finished = pending }, started = { flying = true },
                arriving = discs, discSize = cell * 0.76f, ended = { celebration = null })
        }
    }
}

private fun fold(c: Char): Char = java.text.Normalizer.normalize(c.toString(), java.text.Normalizer.Form.NFD)[0].uppercaseChar()

/** The first Grille: played on an example (MAISON in a row, JARDIN on a diagonal, CHAT from right to left). */
@Composable
private fun GridTutorial(close: () -> Unit, done: () -> Unit) {
    val letters = "BLPTHC" + "MSNKRV" + "GJFLPB" + "TCRSML" + "NVPDBG" + "FLRSNT"
    val steps = listOf(
        listOf(6, 7, 8) to "Glissez le doigt sur M S N pour trouver MAISON.",
        listOf(13, 20, 27, 34) to "Les mots vont aussi en diagonale : trouvez JARDIN (J R D N).",
        listOf(5, 4, 3) to "Et parfois à l’envers : trouvez CHAT (C H T), de droite à gauche.",
    )
    var step by rememberSaveable { mutableIntStateOf(0) }
    val found = remember { mutableStateListOf<List<Int>>() }
    val haptics = rememberHaptics()
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().readableWidth().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(close) { Icon(Icons.Filled.Close, "Fermer") }
            Spacer(Modifier.weight(1f))
            TextButton(done) { Text("Passer", color = Palette.secondary, fontWeight = FontWeight.SemiBold) }
        }
        Kicker("Comment jouer", Palette.accent)
        Text(if (step < steps.size) steps[step].second else "Bravo ! Dans la vraie grille, les lettres qui restent forment le mot mystère.",
            fontSize = 19.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.heightIn(min = 60.dp))
        GridBoard(letters, found.toList(), Modifier.widthIn(max = 360.dp), glow = if (step < steps.size) steps[step].first.toSet() else emptySet(),
            enabled = step < steps.size) { selection ->
            val target = steps.getOrNull(step)?.first ?: return@GridBoard
            if (selection == target || selection == target.reversed()) { haptics.success(); found.add(target); step++ } else haptics.retry()
        }
        Spacer(Modifier.weight(1f))
        if (step >= steps.size) PrimaryButton("Jouer la grille du jour", Modifier.testTag("grid.tutorial.play").padding(bottom = 12.dp), onClick = done)
    }
}

// ---- Phrase du jour

@Composable
fun PhraseGameScreen(state: AppViewModel, next: (DefiKind?) -> Unit, catchUpDay: String? = null, playClassic: () -> Unit = {}, close: () -> Unit) {
    // A missed day of this week, caught up, or today.
    val day = remember { catchUpDay ?: DailySchedule.key() }
    val phrase = remember(day) { DefiSchedule.phrase(day) }
    // Played from the home page: the Défi tab needs no discovery any more (Yasin 15 Dec, build 60).
    LaunchedEffect(Unit) { state.local.defiIntroSeen = true }
    var run by remember { mutableStateOf(state.local.loadDefiRun(DefiKind.PHRASE, day, catchUpDay != null)) }
    var answer by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    // Where the caret is (null: at the end), moved with the space bar or the arrows (Yasin, 5 Dec).
    var cursor by remember { mutableStateOf<Int?>(null) }
    var finished by remember { mutableStateOf(state.defiResult(DefiKind.PHRASE, day)) }
    val doneBefore = remember { finished != null }
    val haptics = rememberHaptics()
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    fun submit() {
        if (answer.isBlank()) return
        if (phrase.matches(answer)) {
            haptics.success()
            val result = DefiResult(run.totalMs(), run.hints)
            state.recordDefi(DefiKind.PHRASE, result.timeMs, result.hints, day)
            finished = result
        } else {
            haptics.retry(); wrong = true
            scope.launch { shake.snapTo(0f); shake.animateTo(1f, tween(400)) }
        }
    }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize()) {
        AmbientBackground(dimmed = finished == null)
        val result = finished
        if (result != null) DefiResultCard(state, DefiKind.PHRASE, phrase.text, phrase.moral, result, celebrate = !doneBefore, catchUpDay = catchUpDay) { continueDefi ->
            if (continueDefi && catchUpDay == null && DefiProgress.done(state.progress, day) == 3) playClassic()
            else next(if (continueDefi && catchUpDay == null && state.defiResult(DefiKind.GRID, day) == null) DefiKind.GRID else null)
        }
        else Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().readableWidth().padding(horizontal = 16.dp)) {
            DefiTopBar("Phrase du jour", "${phrase.wordCount} mots", { run.totalMs() }, close)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Like the Mot du jour (Yasin, 4 Dec): first the consonants alone, the 1st hint gives the moral,
                // then each hint one more word in full.
                val shownWords = run.words ?: maxOf(0, run.hints - 1)
                // The words given by a hint with their vowels in gold, like every other mode (Yasin, 5 Dec).
                Text(highlighted(phrase.hinted(shownWords)), style = Type.serif(38), letterSpacing = 2.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 18.dp))
                if (run.hints >= 1) {
                    Kicker("La morale", Palette.accent)
                    Text(phrase.moral, color = Palette.secondary, textAlign = TextAlign.Center)
                }
                HintButton(when (run.hints) { 0 -> "Indice : la morale (+20 s)"; 1 -> "Indice : un mot (+20 s)"; else -> "Encore un mot (+20 s)" },
                    enabled = run.hints == 0 || shownWords < phrase.wordCount, tag = "phrase.hint") {
                    // The 1st hint gives the moral; each next one the word after those shown or already typed right.
                    haptics.selection()
                    run = run.copy(hints = run.hints + 1, words = if (run.hints >= 1) phrase.nextWords(shownWords, answer) else run.words)
                    state.local.saveDefiRun(DefiKind.PHRASE, run)
                }
            }
            // The caret inside the phrase, blinking, when the space bar, the arrows or a touch on a letter moved it.
            val inside = TypedAnswer(answer, cursor).inside
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            var blink by remember { mutableStateOf(true) }
            // Always blinking, at the end too and before "Tapez la phrase", like a text field (Yasin, 5 Dec).
            LaunchedEffect(Unit) { while (true) { delay(530); blink = !blink } }
            val caretAt = inside ?: answer.length
            val other = if (wrong) Palette.red else Palette.foreground
            Text(buildAnnotatedString {
                    if (answer.isNotEmpty()) append(highlighted(answer.take(caretAt), other = other))
                    withStyle(SpanStyle(color = if (blink) Palette.foreground else Color.Transparent)) { append("|") }
                    if (answer.isEmpty()) append("Tapez la phrase") else append(highlighted(answer.drop(caretAt), other = other))
                },
                fontSize = if (answer.isEmpty()) 20.sp else 24.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.5.sp, textAlign = TextAlign.Center, maxLines = 3,
                color = if (answer.isEmpty()) Palette.tertiary else Palette.foreground,
                onTextLayout = { layout = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(vertical = 8.dp)
                    .offset { IntOffset((sin(shake.value * Math.PI * 4) * 10 * (1 - shake.value) * density).roundToInt(), 0) }
                    // A touch on the phrase puts the caret there (Yasin, 5 Dec), not only the space bar.
                    .pointerInput(answer, caretAt) {
                        detectTapGestures { point ->
                            val shown = layout ?: return@detectTapGestures
                            if (answer.isEmpty()) return@detectTapGestures
                            var offset = shown.getOffsetForPosition(point)
                            if (offset > caretAt) offset -= 1 // the "|" drawn in the phrase
                            cursor = TypedAnswer(answer, cursor).place(offset).cursor
                            haptics.selection()
                        }
                    })
            LetterKeyboard(press = { l ->
                wrong = false
                val t = TypedAnswer(answer, cursor, 80).insert(l); answer = t.text; cursor = t.cursor; haptics.key()
            }, delete = { wrong = false; val t = TypedAnswer(answer, cursor, 80).deleteBackward(); answer = t.text; cursor = t.cursor },
                submit = ::submit, enabled = true, clear = { answer = ""; cursor = null },
                moveCursor = { steps -> cursor = TypedAnswer(answer, cursor).move(steps).cursor })
        }
    }
}

// ---- Result

/** The end of a Grille or a Phrase: the answer, the time and the place among today's players. */
/** The end of an unlimited grid: the mystery word, the time, and the next grid straight away. */
@Composable
private fun EndlessResultCard(grid: DefiGrid, result: DefiResult, done: Int, next: (Boolean) -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().readableWidth().padding(8.dp), verticalArrangement = Arrangement.Bottom) {
        SectionCard(radius = 34.dp, padding = 22.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Kicker("Grilles en illimité", Palette.accent)
                BoardLetters(grid.mystery.uppercase(), 46, Modifier.fillMaxWidth(), gold = true)
                Text(grid.clue, color = Palette.secondary, textAlign = TextAlign.Center, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile(Format.clock(result.timeMs), if (result.hints > 0) "dont ${result.hints * 20} s d’indices" else "sans indice", Modifier.weight(1f))
                    StatTile(Format.number(done), if (done > 1) "grilles terminées" else "grille terminée", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TonalButton("Terminer", Modifier.weight(1f)) { next(false) }
                    PrimaryButton("Grille suivante", Modifier.weight(1.4f).testTag("endless.next")) { next(true) }
                }
            }
        }
    }
}

@Composable
private fun DefiResultCard(state: AppViewModel, kind: DefiKind, answer: String, detail: String, result: DefiResult, celebrate: Boolean = false,
                           catchUpDay: String? = null, next: (Boolean) -> Unit) {
    // A missed day caught up: its own day's place, and no "Continuer le défi".
    val day = catchUpDay ?: DailySchedule.key()
    LaunchedEffect(Unit) { state.refreshDefiPlace(kind, day) }
    val left = if (catchUpDay != null) 0 else 3 - DefiProgress.done(state.progress, day)
    val place = state.defiPlace(kind, day)
    var celebrating by remember { mutableStateOf(celebrate) }
    // The whole Défi just finished (Yasin 24 Dec, notes/animations-defi/, B): the three steps tick one by one on the
    // notes of the found-word sound, then gold vowels rain on its boom.
    val completes = celebrate && catchUpDay == null && left == 0
    var ticks by remember { mutableIntStateOf(0) }
    var rain by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val context = androidx.compose.ui.platform.LocalContext.current
    val reduceMotion = rememberReduceMotion()
    LaunchedEffect(celebrating) {
        if (celebrating || !completes || ticks > 0) return@LaunchedEffect
        if (isTesting() || reduceMotion) { ticks = 3; return@LaunchedEffect }
        delay(350)
        // The 3-vowel sound: a tick on each of its notes, the rain on its boom.
        // Its own sound, not the found word's (Yasin 25 Dec): a kalimba note per tick, the choir on the rain.
        DuelSound.defiComplete(context)
        var clock = 0f
        DuelSound.DEFI_TICKS.forEachIndexed { index, note -> delay(((note - clock) * 1000).toLong()); clock = note; ticks = index + 1; haptics.key() }
        delay(((DuelSound.DEFI_BOOM - clock) * 1000).toLong())
        haptics.burst(); rain = true
        delay(5000); rain = false
    }
    Box(Modifier.fillMaxSize()) {
    // The card blurred behind the place while it counts (Yasin, 6 Dec); Android 12+ only, older phones get the darker veil.
    Column(Modifier.fillMaxSize().then(if (celebrating) Modifier.blur(14.dp) else Modifier)
        .statusBarsPadding().navigationBarsPadding().readableWidth().padding(8.dp), verticalArrangement = Arrangement.Bottom) {
        SectionCard(radius = 34.dp, padding = 22.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Kicker(kind.title, Palette.accent)
                if (kind == DefiKind.GRID) BoardLetters(answer, 46, Modifier.fillMaxWidth(), gold = true)
                else Text(answer, style = Type.serif(30), textAlign = TextAlign.Center)
                Text(detail, color = Palette.secondary, textAlign = TextAlign.Center, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatTile(Format.clock(result.timeMs), if (result.hints > 0) "dont ${result.hints * 20} s d’indices" else "sans indice", Modifier.weight(1f))
                    StatTile(place?.let { Format.ordinal(it.first) } ?: "…",
                        place?.let { "sur ${Format.number(it.second)} " + if (it.second > 1) "joueurs" else "joueur" } ?: if (state.uid == null) "hors connexion" else "classement",
                        Modifier.weight(1f))
                }
                if (completes) DefiTicks(ticks)
                Text(if (catchUpDay != null) "Rattrapé pour le ${Format.weekday(catchUpDay)}, 5 min comprises"
                     else if (left == 0) "Défi du jour terminé, bravo !" else "Encore $left sur 3 pour finir le défi du jour", fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold, color = if (left == 0) Palette.mint else Palette.secondary,
                    modifier = Modifier.alpha(if (completes && ticks < 3) 0f else 1f))
                if (left > 0) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TonalButton("Plus tard", Modifier.weight(1f)) { next(false) }
                    PrimaryButton("Continuer le défi", Modifier.weight(1.4f).testTag("defi.result.next")) { next(true) }
                }
                // 1.7.2 (Yasin 22 Dec): a new player who stops the défi here still gets Classique offered.
                if (left > 0 && catchUpDay == null && state.isClassicBeginner) TextButton({ state.classicAfterGame = true; next(false) }, Modifier.testTag("defi.result.classic")) {
                    Text("Jouer un mot en Classique", color = Palette.accent, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                } else if (left == 0 && catchUpDay == null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // 1.7.2 (Yasin 22 Dec): the day's défi done, Classique comes next, so a new player
                    // doesn't leave after the Mot du jour, the Phrase and the Grille without one Classique word.
                    TonalButton("Terminer", Modifier.weight(1f)) { next(false) }
                    PrimaryButton("Jouer en Classique", Modifier.weight(1.4f).testTag("defi.result.next")) { next(true) }
                } else if (left == 0) PrimaryButton("Terminer", Modifier.testTag("defi.result.next")) { next(false) }
            }
        }
    }
    // Just finished (not reopened): the place counted up first, like the end of the Mot du jour (Yasin, 5 Dec).
    AnimatedVisibility(celebrating, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut(tween(350))) {
        DefiRankCelebration({ state.defiPlace(kind, day) }) { celebrating = false }
    }
    if (rain) VowelRain(count = 110)
    }
}

/** The three steps of the Défi, ticked one by one when it is finished, here and on the Mot du jour's result (the iPhone's DefiTicks). */
@Composable
internal fun DefiTicks(done: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Mot du jour, Grille et Phrase réussis" }) {
        listOf("Mot", "Grille", "Phrase").forEachIndexed { index, label ->
            val on = index < done
            val scale by animateFloatAsState(if (on) 1f else 0.85f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "tick")
            Row(Modifier.background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(18.dp).scale(scale).then(if (on) Modifier.background(Palette.mint, CircleShape) else Modifier.border(1.5.dp, Palette.foreground.copy(alpha = 0.3f), CircleShape)),
                    contentAlignment = Alignment.Center) {
                    // An icon, not the ✓ character: a character sits on its baseline, too low in the circle (Yasin, S9).
                    if (on) Icon(Icons.Filled.Check, null, Modifier.size(13.dp), tint = Palette.ink)
                }
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Palette.foreground else Palette.secondary)
            }
        }
    }
}

/**
 * The place among today's players, counted up from 9 below and slowing down, a tap each step and a stronger one
 * when it lands, then held: the same as the end of the Mot du jour (Celebration.kt). A tap skips it.
 */
@Composable
private fun DefiRankCelebration(place: () -> Pair<Int, Int>?, done: () -> Unit) {
    val haptics = rememberHaptics()
    var shown by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var pop by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        var waited = 0
        while (place() == null && waited < 3000) { delay(100); waited += 100 }
        val found = place()
        if (found == null || found.first <= 0) { done(); return@LaunchedEffect }
        val values = rankSteps(found.first)
        val players = maxOf(found.second, found.first)
        shown = values[0] to players; haptics.key()
        for (index in 1 until values.size) {
            delay((rankDelay(index, values.size) * 1000).toLong())
            shown = values[index] to players; haptics.key()
        }
        delay(100)
        haptics.success()
        pop = true; delay(250); pop = false
        delay(RANK_HOLD_MS)
        done()
    }
    Box(Modifier.fillMaxSize().background(Palette.ink.copy(alpha = if (android.os.Build.VERSION.SDK_INT >= 31) 0.5f else 0.75f))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { done() },
        contentAlignment = Alignment.Center) {
        AnimatedVisibility(shown != null, enter = fadeIn() + scaleIn(initialScale = 0.85f)) {
            shown?.let { RankReveal(RevealKind.Place, it.first, it.second, pop) }
        }
    }
}

// ---- Couleurs

/** Profil > Couleur des voyelles (notes/defi-du-jour/couleurs-a-debloquer.png). */
@Composable
fun VowelColorsContent(state: AppViewModel, close: () -> Unit) {
    val done = DefiProgress.completedDays(state.progress)
    val selected = VowelTheme.chosen
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("$done ${if (done > 1) "jours complets" else "jour complet"}", color = Palette.secondary)
        Text(highlighted("PARAPLUIE", Palette.vowelColor(selected)), fontSize = 46.sp, fontWeight = FontWeight.Black, maxLines = 1)
        Text("Aperçu : les voyelles prennent votre couleur", fontSize = 13.sp, color = Palette.tertiary)
        VowelColor.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { color ->
                    val open = VowelColor.unlocked(color, done)
                    val chosen = selected == color
                    Box(Modifier.weight(1f).background(Palette.fill1, RoundedCornerShape(20.dp))
                        .border(if (chosen) 2.dp else 1.dp, if (chosen) Palette.vowelColor(color) else Palette.border, RoundedCornerShape(20.dp))
                        .clickable(enabled = open) { state.chooseVowelColor(color) }.padding(vertical = 14.dp)
                        .semantics(mergeDescendants = true) { contentDescription = color.title + if (chosen) ", choisie" else if (open) "" else ", ${color.defis} jours complets" }) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("A", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Palette.vowelColor(color).copy(alpha = if (open) 1f else 0.35f))
                            Text(color.title, fontWeight = FontWeight.SemiBold, color = if (open) Palette.foreground else Palette.tertiary)
                            Text(if (chosen) "Choisie" else if (open) "Débloquée" else "${color.defis} jours", fontSize = 12.sp,
                                color = if (chosen) Palette.vowelColor(color) else Palette.tertiary)
                        }
                        if (!open) Icon(Icons.Filled.Lock, null, tint = Palette.tertiary, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(14.dp))
                    }
                }
            }
        }
        VowelColor.next(done)?.let { next ->
            SectionCard(radius = 22.dp) {
                Kicker("Prochaine couleur", Palette.accent)
                val left = next.defis - done
                Text("${next.title} dans $left ${if (left > 1) "jours complets" else "jour complet"}", fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.padding(top = 6.dp))
                val previous = VowelColor.entries.lastOrNull { it.defis <= done }?.defis ?: 0
                LinearProgressIndicator(progress = { (done - previous).toFloat() / maxOf(1, next.defis - previous) },
                    Modifier.fillMaxWidth().padding(top = 10.dp).height(6.dp), color = Palette.accent, trackColor = Palette.fill1,
                    strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {})
            }
        }
        PrimaryButton("Terminé", onClick = close)
        Spacer(Modifier.height(16.dp))
    }
}

// ---- 1.7 intro

/** Once, the first time 1.7 opens: one light line and a halo on the Défi tab, which the player taps to go on. */
@Composable
fun DefiIntroOverlay(tab: Rect?, open: () -> Unit) {
    val pulse by rememberInfiniteTransition(label = "halo").animateFloat(0f, 1f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "halo")
    val reduce = rememberReduceMotion()
    BackHandler(onBack = open)
    Box(Modifier.fillMaxSize().pointerInput(tab) {
        detectTapGestures { p -> if (tab != null && tab.inflate(8f).contains(p)) open() }
    }) {
        Canvas(Modifier.fillMaxSize()) {
            val hole = tab?.inflate(6.dp.toPx())
            if (hole == null) { drawRect(Color.Black.copy(alpha = 0.62f)); return@Canvas }
            val path = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(hole, CornerRadius(hole.height / 2))) }
            clipPath(path, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.62f)) }
            val grow = if (reduce) 0f else pulse * 6.dp.toPx()
            drawRoundRect(Palette.accent.copy(alpha = if (reduce) 1f else 1f - pulse * 0.6f), Offset(hole.left - grow, hole.top - grow),
                Size(hole.width + 2 * grow, hole.height + 2 * grow), CornerRadius(hole.height / 2 + grow), style = Stroke(2.5.dp.toPx()))
        }
        if (tab != null) {
            val top = with(LocalDensity.current) { tab.top.toDp() }
            SectionCard(Modifier.align(Alignment.TopCenter).widthIn(max = 340.dp).padding(horizontal = 20.dp).offset(y = maxOf(80.dp, top - 190.dp))
                .testTag("defi.intro"), radius = 26.dp, padding = 18.dp) {
                Kicker("Nouveau", Palette.accent)
                Text("Le Défi du jour", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                Text("Chaque jour : le Mot du jour, une Grille et une Phrase. Touchez Défi pour commencer.", color = Palette.secondary,
                    fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

object DefiIntroOverlayState { var asked = false }

/** Where the Défi tab is on screen, for the intro's halo. */
fun Modifier.boundsTo(set: (Rect) -> Unit): Modifier = onGloballyPositioned { coords ->
    val p = coords.positionInRoot()
    set(Rect(p, Size(coords.size.width.toFloat(), coords.size.height.toFloat())))
}
