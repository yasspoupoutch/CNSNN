package com.poupoutch.cnsnn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.core.DailySchedule
import com.poupoutch.cnsnn.core.Format
import com.poupoutch.cnsnn.core.GameMode
import com.poupoutch.cnsnn.state.AppViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Monday's « résultat de la semaine » (Yasin 14 Dec, mockup notes/resultat-semaine), as on the iPhone (LeaderboardView.swift):
 *  at the first opening once last week's champion is written, for players who played last week. Always positive:
 *  the place for the faster half, then « mieux que X % », then the days played. */
data class WeeklyResult(val monday: String, val championName: String, val championLine: String?, val rank: Int?, val players: Int, val days: List<Boolean>) {
    sealed interface Shown { data class Place(val rank: Int, val players: Int) : Shown; data class Beaten(val percent: Int) : Shown; data class Days(val played: Int) : Shown }
    val shown: Shown get() {
        val played = days.count { it }
        if (rank == null || players <= 0) return Shown.Days(played)
        if (players < 20 || rank * 2 <= players) return Shown.Place(rank, players)
        val beaten = (players - rank) * 100 / players
        if (rank * 4 <= players * 3 && beaten > 0) return Shown.Beaten(beaten)
        return Shown.Days(played)
    }
    /** "SEMAINE DU 7 AU 13 DÉCEMBRE". */
    val title: String get() = runCatching {
        val start = LocalDate.parse(monday); val end = start.plusDays(6)
        val month = DateTimeFormatter.ofPattern("MMMM", Locale.FRENCH)
        val first = if (start.month == end.month) "${start.dayOfMonth}" else "${start.dayOfMonth} ${start.format(month)}"
        "SEMAINE DU $first AU ${end.dayOfMonth} ${end.format(month)}".uppercase(Locale.FRENCH)
    }.getOrDefault("VOTRE SEMAINE")

    companion object {
        fun week(monday: String): List<String> = runCatching { val start = LocalDate.parse(monday); (0L..6L).map { start.plusDays(it).toString() } }.getOrDefault(emptyList())
        val demo = WeeklyResult("2026-12-07", "Noritchou", "7 jours sur 7 · 3:21 au total", 20, 200, listOf(true, true, true, true, true, true, false))
    }
}

/** Last week's result, when it is due on this phone (once per week, after the champion is written). */
suspend fun AppViewModel.weeklyResultDue(seen: String): WeeklyResult? {
    val today = DailySchedule.key()
    val champions = champions ?: return null
    val crown = champions.weekCrown(today) ?: return null
    if (champions.weekMonday == seen) return null
    val days = WeeklyResult.week(champions.weekMonday)
    if (days.size != 7) return null
    val sunday = days.last()
    val played = days.map { day -> progress.attempts.any { it.mode == GameMode.DAILY && it.dailyKey == day } }
    if (!played.contains(true)) return null
    var line: String? = null
    var rank: Int? = null
    var players = 0
    runCatching {
        val top = cloud.weekPlayers(sunday, 1).firstOrNull()
        val week = top?.takeIf { it.uid == crown.first }?.thisWeek(sunday)
        if (week != null) line = "${week.played} jour${if (week.played > 1) "s" else ""} sur 7 · ${Format.clock(week.timeMs)} au total"
    }
    runCatching { official?.let { cloud.weekRank(it, sunday) }?.let { rank = it.first; players = it.second } }
    return WeeklyResult(champions.weekMonday, crown.second, line, rank, players, played)
}

@Composable
fun WeeklyResultPresenter(state: AppViewModel, playDaily: () -> Unit) {
    var result by remember { mutableStateOf<WeeklyResult?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(state.champions?.weekMonday) {
        if (isTesting() || result != null) return@LaunchedEffect
        delay(600)
        state.weeklyResultDue(state.local.weekResultSeen)?.let { state.local.weekResultSeen = it.monday; result = it }
    }
    var seenPreview by remember { mutableIntStateOf(state.weeklyResultPreview) }
    LaunchedEffect(state.weeklyResultPreview) {
        if (state.weeklyResultPreview == seenPreview) return@LaunchedEffect
        seenPreview = state.weeklyResultPreview
        scope.launch { result = state.weeklyResultDue("") ?: WeeklyResult.demo }
    }
    AnimatedVisibility(result != null, enter = fadeIn(tween(450)), exit = fadeOut(tween(300))) {
        result?.let { shown -> WeeklyResultScreen(shown, play = { result = null; playDaily() }, close = { result = null }) }
    }
}

@Composable
private fun WeeklyResultScreen(result: WeeklyResult, play: () -> Unit, close: () -> Unit) {
    val haptics = rememberHaptics()
    val reduce = rememberReduceMotion()
    val crownY = remember { Animatable(if (reduce) 0f else -260f) }
    val ring = remember { Animatable(if (reduce) 1f else 0f) }
    val card = remember { Animatable(if (reduce) 1f else 0f) }
    val burst = remember { Animatable(0f) }
    val pulse = remember { Animatable(1f) }
    var showBurst by remember { mutableStateOf(false) }
    val named = remember { Animatable(if (reduce) 1f else 0f) }
    var lit by remember { mutableIntStateOf(if (reduce) 7 else 0) }
    val context = LocalContext.current
    var counted by remember { mutableIntStateOf(0) }
    val shown = result.shown
    val target = when (shown) { is WeeklyResult.Shown.Place -> shown.rank; is WeeklyResult.Shown.Beaten -> shown.percent; is WeeklyResult.Shown.Days -> 0 }
    LaunchedEffect(Unit) {
        if (reduce) { counted = target; return@LaunchedEffect }
        // The badge sound (a whoosh, then a hit at DAILY_BADGE_HIT s): the crown falls with the whoosh and lands on
        // the hit, sparks fly out (Yasin 14 Dec: "il faut un son", "un peu plus animé"). As the iPhone.
        val player = if (isTesting()) null else DuelSound.badgePlayer(context)
        try {
            player?.start()
            val began = System.nanoTime()
            fun clock(): Float = player?.let { runCatching { it.currentPosition / 1000f }.getOrNull() } ?: ((System.nanoTime() - began) / 1e9f)
            // The crown falls faster and faster and touches down ON the hit (Yasin 14 Dec: "il faut que ce soit
            // synchronisé"); the champion's name appears on the hit too.
            while (clock() < DuelSound.DAILY_BADGE_HIT - 0.6f) withFrameNanos { }
            launch { crownY.animateTo(0f, tween(600, easing = FastOutLinearInEasing)) }
            while (clock() < DuelSound.DAILY_BADGE_HIT) withFrameNanos { }
        } finally { launch { delay(3000); player?.release() } }
        haptics.burst()
        launch { named.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 400f)) }
        showBurst = true
        launch { burst.animateTo(1f, tween(900)) }
        launch { ring.animateTo(1f, tween(600)) }
        launch { pulse.animateTo(1.12f, tween(120)); pulse.animateTo(1f, spring(dampingRatio = 0.45f)) }
        delay(700)
        launch { card.animateTo(1f, tween(450)) }
        // The week's days light up one by one, a check in each day played.
        delay(450)
        for (index in 0 until 7) {
            lit = index + 1
            if (result.days[index]) haptics.key()
            delay(110)
        }
        if (target > 0) {
            val start = if (shown is WeeklyResult.Shown.Place) shown.players else 0
            val steps = 24
            for (step in 1..steps) {
                val t = step / steps.toFloat()
                val eased = 1 - (1 - t) * (1 - t) * (1 - t)
                counted = Math.round(start + (target - start) * eased)
                delay(30L + step * 4L)
            }
            counted = target
            haptics.success()
        }
    }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().testTag("weeklyResult").background(Color(0xE6070710))
        .clickable(remember { MutableInteractionSource() }, null, onClick = close)) {
        Column(Modifier.readableWidth().fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(result.title, style = Type.kicker, color = Palette.secondary, modifier = Modifier.padding(top = 40.dp))
            Box(Modifier.height(120.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(220.dp).scale(0.3f + 0.7f * ring.value).alpha(ring.value).background(Palette.accent.copy(alpha = 0.12f), CircleShape))
                if (showBurst) Canvas(Modifier.size(260.dp)) {
                    val k = burst.value
                    for (index in 0 until 14) {
                        val angle = index / 14.0 * 2 * Math.PI
                        val reach = (if (index % 2 == 0) 120f else 90f).dp.toPx() * k
                        val color = if (index % 3 == 0) Color.White else Palette.accent
                        drawCircle(color.copy(alpha = 1f - k), radius = (if (index % 2 == 0) 3.5f else 2.5f).dp.toPx(),
                            center = center + Offset((Math.cos(angle) * reach).toFloat(), (Math.sin(angle) * reach).toFloat() - 10.dp.toPx()))
                    }
                }
                CrownPicto(76.dp, Modifier.offset(y = (crownY.value - 10f).dp).scale(pulse.value))
            }
            Text("CHAMPION DE LA SEMAINE", style = Type.kicker, color = Palette.accent)
            // The app's word style (the Mot du jour card): serif, only the vowels in gold (Yasin 14 Dec).
            Text(highlighted(result.championName.uppercase()), style = Type.serif(44), maxLines = 1, softWrap = false,
                modifier = Modifier.padding(top = 4.dp).alpha(named.value).scale(0.85f + 0.15f * named.value).semantics { contentDescription = "Champion de la semaine : ${result.championName}" })
            result.championLine?.let { Text(it, fontSize = 14.sp, color = Palette.secondary, modifier = Modifier.padding(top = 4.dp)) }
            Column(Modifier.padding(top = 34.dp).alpha(card.value).offset(y = (24f * (1 - card.value)).dp).fillMaxWidth()
                .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(26.dp)).border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(26.dp))
                .padding(vertical = 22.dp, horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("VOTRE SEMAINE", style = Type.kicker, color = Palette.secondary)
                when (shown) {
                    is WeeklyResult.Shown.Place -> {
                        Text(Format.ordinal(maxOf(1, counted)), style = Type.serif(56), color = Palette.accent)
                        Text("sur ${shown.players} joueurs", fontSize = 15.sp, color = Palette.secondary)
                        Text("Bravo !", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    }
                    is WeeklyResult.Shown.Beaten -> {
                        Text("Mieux que", style = Type.serif(26))
                        Text("$counted %", style = Type.serif(56), color = Palette.accent)
                        Text("des joueurs cette semaine", fontSize = 15.sp, color = Palette.secondary)
                        Text("Bien joué !", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    }
                    is WeeklyResult.Shown.Days -> {
                        val s = if (shown.played > 1) "s" else ""
                        Text("${shown.played} jour$s", style = Type.serif(56), color = Palette.accent)
                        Text("joué$s cette semaine", fontSize = 15.sp, color = Palette.secondary)
                        Text("Bien joué, à vous de jouer cette semaine !", fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Row(Modifier.padding(top = 12.dp).semantics { contentDescription = "${result.days.count { it }} jours joués sur 7" },
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("L", "M", "M", "J", "V", "S", "D").forEachIndexed { index, letter ->
                        val on = result.days[index] && index < lit
                        val fill by animateColorAsState(if (on) Palette.mint else Color.White.copy(alpha = 0.1f), tween(200), label = "day")
                        val grow by animateFloatAsState(if (on || !result.days[index]) 1f else 0.7f,
                            spring(dampingRatio = 0.5f, stiffness = 500f), label = "dayScale")
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(32.dp).scale(grow).background(fill, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                                if (on) Text("✓", color = Palette.ink, fontSize = 17.sp, fontWeight = FontWeight.Black)
                            }
                            Text(letter, fontSize = 11.sp, color = Palette.tertiary, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Column(Modifier.alpha(card.value).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PrimaryButton("Jouer le mot du jour", Modifier.testTag("weeklyResult.play")) { haptics.selection(); play() }
                Text("Appuyez pour continuer", fontSize = 13.sp, color = Palette.tertiary, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}

/** The crown in the app's picto style (thin rounded strokes, gold detail), as the pictos of the tab bar. */
@Composable
fun CrownPicto(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val k = this.size.width / 32f
        val stroke = Stroke(width = 2.4f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val outline = listOf(5f, 23f, 3.5f, 9.5f, 10.5f, 15f, 16f, 6f, 21.5f, 15f, 28.5f, 9.5f, 27f, 23f)
        val path = Path().apply {
            moveTo(outline[0] * k, outline[1] * k)
            var i = 2
            while (i + 1 < outline.size) { lineTo(outline[i] * k, outline[i + 1] * k); i += 2 }
            close()
        }
        drawPath(path, Palette.foreground, style = stroke)
        drawLine(Palette.accent, Offset(6f * k, 27.5f * k), Offset(26f * k, 27.5f * k), strokeWidth = 2.4f * k, cap = StrokeCap.Round)
        listOf(Offset(3.5f, 9.5f), Offset(16f, 6f), Offset(28.5f, 9.5f)).forEach { drawCircle(Palette.accent, 1.6f * k, Offset(it.x * k, it.y * k)) }
    }
}
