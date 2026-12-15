package com.poupoutch.cnsnn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.graphicsLayer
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

/** The mockup's motion curves (cd956b2f "Maquettes retours build 57"), as the iPhone's WeeklyResultView. */
private object Motion {
    /** The mockup's times are the sound's notes; shift them so the hit lands on DAILY_BADGE_HIT. */
    const val SHIFT = DuelSound.DAILY_BADGE_HIT - 2.15f
    fun part(t: Float, from: Float, duration: Float) = ((t - (from + SHIFT)) / duration).coerceIn(0f, 1f)
    fun out(x: Float) = 1f - (1f - x) * (1f - x) * (1f - x)
    fun outExpo(x: Float) = if (x >= 1f) 1f else 1f - Math.pow(2.0, -10.0 * x).toFloat()
    fun inOut(x: Float) = if (x < 0.5f) 4f * x * x * x else 1f - Math.pow(-2.0 * x + 2, 3.0).toFloat() / 2f
    fun pop(x: Float) = when { x <= 0f -> 0f; x < 0.6f -> out(x / 0.6f) * 1.6f; else -> 1.6f - 0.6f * inOut((x - 0.6f) / 0.4f) }
    fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
}

@Composable
private fun WeeklyResultScreen(result: WeeklyResult, play: () -> Unit, close: () -> Unit) {
    val haptics = rememberHaptics()
    val reduce = rememberReduceMotion()
    val context = LocalContext.current
    // Every motion is a function of the sound's own clock (Yasin 14 Dec: "animé comme du motion design", every note
    // tied to an element of the animation). -1 = not started; 99 = everything in place (reduced motion).
    var t by remember { mutableFloatStateOf(if (reduce) 99f else -1f) }
    val shown = result.shown
    LaunchedEffect(Unit) {
        if (reduce) return@LaunchedEffect
        val player = if (isTesting()) null else DuelSound.badgePlayer(context)
        try {
            player?.start()
            val began = System.nanoTime()
            fun clock(): Float = player?.let { runCatching { it.currentPosition / 1000f }.getOrNull() } ?: ((System.nanoTime() - began) / 1e9f)
            val taps = (0 until 7).filter { result.days[it] }.map { 3.3f + it * 0.09f + Motion.SHIFT }.toMutableList()
            var hit = false
            var success = shown is WeeklyResult.Shown.Days
            while (t < 5.4f + Motion.SHIFT) {
                withFrameNanos { }
                t = clock()
                if (!hit && t >= DuelSound.DAILY_BADGE_HIT) { hit = true; haptics.burst() }
                while (taps.isNotEmpty() && t >= taps.first()) { taps.removeAt(0); haptics.key() }
                if (!success && t >= 4.05f + Motion.SHIFT) { success = true; haptics.success() }
            }
            t = 99f
        } finally { launch { delay(3000); player?.release() } }
    }
    val title = Motion.out(Motion.part(t, 0.05f, 0.8f))
    val draw = Motion.inOut(Motion.part(t, 0.5f, 0.85f))
    val dots = listOf(0.62f, 0.80f, 1.01f).map { Motion.pop(Motion.part(t, it, 0.35f)) }
    val base = Motion.out(Motion.part(t, 1.17f, 0.3f))
    // one continuous crown motion: still while drawn, grows and lifts on the rising notes, settles from the hit
    val rise = Math.pow(Motion.part(t, 1.45f, 0.7f).toDouble(), 2.2).toFloat()
    val settle = Motion.outExpo(Motion.part(t, 2.15f, 0.7f))
    val crownY = Motion.mix(Motion.mix(-10f, -24f, rise), -10f, settle)
    val crownScale = Motion.mix(Motion.mix(0.9f, 1.18f, rise), 1f, settle)
    val glow = Motion.mix(Motion.mix(0f, 1f, rise), 0.45f, settle)
    val halo = Motion.out(Motion.part(t, 2.15f, 0.9f))
    val rings = listOf(Motion.out(Motion.part(t, 2.15f, 1f)), Motion.out(Motion.part(t, 2.40f, 1f)))
    val burst = Motion.out(Motion.part(t, 2.15f, 1f))
    val kicker = Motion.out(Motion.part(t, 2.15f, 0.7f))
    val name = Motion.out(Motion.part(t, 2.18f, 0.9f))
    val week = Motion.out(Motion.part(t, 2.8f, 0.7f))
    val count = 1f - Math.pow((1f - Motion.part(t, 2.95f, 1.1f)).toDouble(), 3.0).toFloat()
    val button = Motion.out(Motion.part(t, 4.6f, 0.6f))
    val counted = when (shown) {
        is WeeklyResult.Shown.Place -> Math.round(shown.players + (shown.rank - shown.players) * count)
        is WeeklyResult.Shown.Beaten -> Math.round(shown.percent * count)
        is WeeklyResult.Shown.Days -> 0
    }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().testTag("weeklyResult").background(Color(0xF5070710))
        .clickable(remember { MutableInteractionSource() }, null, onClick = close)) {
        Column(Modifier.readableWidth().fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(result.title, style = Type.kicker, color = Palette.secondary, modifier = Modifier.padding(top = 40.dp)
                .graphicsLayer { alpha = title; translationY = 14.dp.toPx() * (1 - title) }.blur((6 * (1 - title)).dp))
            Box(Modifier.padding(top = 14.dp).height(150.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(170.dp).graphicsLayer { val k = 0.3f + 0.7f * halo; scaleX = k; scaleY = k; alpha = halo }
                    .background(Palette.accent.copy(alpha = 0.12f), CircleShape))
                Canvas(Modifier.size(300.dp)) {
                    rings.forEachIndexed { i, k ->
                        if (k > 0f && k < 1f) drawCircle(Palette.accent.copy(alpha = (if (i == 0) 0.9f else 0.7f) * (1 - k)),
                            radius = 85.dp.toPx() * (0.35f + 0.9f * k), style = Stroke(2.dp.toPx()))
                    }
                    if (burst > 0f && burst < 1f) for (index in 0 until 14) {
                        val angle = index / 14.0 * 2 * Math.PI
                        val reach = (if (index % 2 == 0) 124f else 92f).dp.toPx() * burst
                        val color = if (index % 3 == 0) Color.White else Palette.accent
                        drawCircle(color.copy(alpha = 1f - burst), radius = (if (index % 2 == 0) 3.5f else 2.5f).dp.toPx() * (1 - 0.6f * burst),
                            center = center + Offset((Math.cos(angle) * reach).toFloat(), (Math.sin(angle) * reach).toFloat() - 8.dp.toPx()))
                    }
                }
                if (glow > 0f) Box(Modifier.offset(y = crownY.dp).size(90.dp).graphicsLayer { alpha = glow }
                    .background(Brush.radialGradient(listOf(Palette.accent.copy(alpha = 0.45f), Color.Transparent)), CircleShape))
                if (t >= 0.5f + Motion.SHIFT) CrownPicto(76.dp, Modifier.offset(y = crownY.dp).scale(crownScale), draw = draw, dots = dots, base = base)
            }
            Text("CHAMPION DE LA SEMAINE", style = Type.kicker.copy(letterSpacing = Motion.mix(6f, 1.2f, kicker).sp), color = Palette.accent,
                maxLines = 1, modifier = Modifier.alpha(kicker))
            // The app's word style (the Mot du jour card): serif, only the vowels in gold (Yasin 14 Dec); revealed
            // from left to right on the hit.
            Text(highlighted(result.championName.uppercase()), style = Type.serif(44), maxLines = 1, softWrap = false,
                modifier = Modifier.padding(top = 4.dp)
                    .graphicsLayer { translationY = 18.dp.toPx() * (1 - name); compositingStrategy = CompositingStrategy.Offscreen }
                    .blur((8 * (1 - name)).dp)
                    .drawWithContent {
                        drawContent()
                        val edge = name * 1.3f
                        drawRect(Brush.horizontalGradient(
                            0f to Color.Black, (edge - 0.3f).coerceIn(0f, 0.999f) to Color.Black, edge.coerceIn(0.001f, 1f) to Color.Transparent, 1f to Color.Transparent,
                            startX = 0f, endX = size.width), blendMode = BlendMode.DstIn)
                    }
                    .semantics { contentDescription = "Champion de la semaine : ${result.championName}" })
            result.championLine?.let { Text(it, fontSize = 14.sp, color = Palette.secondary, modifier = Modifier.padding(top = 4.dp).alpha(name)) }
            Column(Modifier.padding(top = 30.dp).graphicsLayer { alpha = week; translationY = 30.dp.toPx() * (1 - week); val k = 0.97f + 0.03f * week; scaleX = k; scaleY = k }
                .fillMaxWidth()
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
                        // each day played pops into mint with its check, one after the other from 3.3 s
                        val k = if (result.days[index]) Motion.part(t, 3.3f + index * 0.09f, 0.45f) else 0f
                        val grow = if (k < 0.5f) 1f + 0.15f * Motion.out(k / 0.5f) else 1.15f - 0.15f * Motion.inOut((k - 0.5f) / 0.5f)
                        val on = (k * 2f).coerceAtMost(1f)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(32.dp).scale(grow).background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(9.dp))
                                .background(Palette.mint.copy(alpha = on), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                                if (on > 0f) Text("✓", color = Palette.ink, fontSize = 17.sp, fontWeight = FontWeight.Black,
                                    modifier = Modifier.alpha(on).scale(0.3f + 0.7f * Motion.out(on)))
                            }
                            Text(letter, fontSize = 11.sp, color = Palette.tertiary, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Column(Modifier.graphicsLayer { alpha = button; translationY = 16.dp.toPx() * (1 - button) }.padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                PrimaryButton("Jouer le mot du jour", Modifier.testTag("weeklyResult.play")) { if (button > 0.5f) { haptics.selection(); play() } }
                Text("Appuyez pour continuer", fontSize = 13.sp, color = Palette.tertiary, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}

/**
 * The crown in the app's picto style (thin rounded strokes, gold detail), as the pictos of the tab bar. [draw], [dots]
 * (a pop can go above 1) and [base] say how much of it is drawn: the weekly result draws it on the sound's notes.
 */
@Composable
fun CrownPicto(size: Dp, modifier: Modifier = Modifier, draw: Float = 1f, dots: List<Float> = listOf(1f, 1f, 1f), base: Float = 1f) {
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
        if (draw >= 1f) drawPath(path, Palette.foreground, style = stroke)
        else if (draw > 0f) {
            val measure = PathMeasure().apply { setPath(path, false) }
            val part = Path()
            measure.getSegment(0f, measure.length * draw, part, true)
            drawPath(part, Palette.foreground, style = stroke)
        }
        if (base > 0f) drawLine(Palette.accent, Offset(6f * k, 27.5f * k), Offset((6f + 20f * base.coerceAtMost(1f)) * k, 27.5f * k), strokeWidth = 2.4f * k, cap = StrokeCap.Round)
        listOf(Offset(3.5f, 9.5f), Offset(16f, 6f), Offset(28.5f, 9.5f)).forEachIndexed { i, p ->
            val r = 1.6f * (dots.getOrNull(i) ?: 1f)
            if (r > 0f) drawCircle(Palette.accent, r * k, Offset(p.x * k, p.y * k))
        }
    }
}
