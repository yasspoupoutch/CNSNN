package com.poupoutch.cnsnn.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.BlurredEdgeTreatment
import android.graphics.Matrix
import android.graphics.SweepGradient
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.core.DailyStanding
import com.poupoutch.cnsnn.core.WordEngine
import com.poupoutch.cnsnn.data.SprintRecord
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// ---- Found word: the vowels land on the board, the word bursts into letter confetti, then the Mot du jour place

/** When the sound starts (its first note comes 0.03 s later). */
private const val SOUND_AT = 0.07f
private const val FIRST_LANDING = 0.1f
private const val LAND_GROW = 0.25f
private const val TENSE = 0.15f
private const val FALL = 2.5f
private val burstColors = listOf(Palette.accent, Palette.foreground, Palette.mint)

private class BurstParticle(
    val symbol: String, val x: Float, val y: Float, val vx: Float, val vy: Float,
    val drag: Float, val gravity: Float, val spin: Float, val turn: Float, val phase: Float, val scale: Float, val big: Boolean,
)

private fun smooth(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
/** A small overshoot as a vowel lands. */
private fun back(x: Float): Float { val t = x.coerceIn(0f, 1f) - 1; val c = 1.9f; return 1 + (c + 1) * t * t * t + c * t * t }
private fun fold(c: Char): Char = java.text.Normalizer.normalize(c.toString(), java.text.Normalizer.Form.NFD)[0].uppercaseChar()

/**
 * The word on the board: which letters the board already showed, when each missing vowel lands, the size at the start
 * (the board's own, shrunk if it was) and at the end (the full word fitting the screen), and where the letters sit.
 * `widths` are each letter's width at size 1 px, `track` the letter spacing in px (it does not scale).
 */
private class Morph(val letters: List<Char>, from: String, measured: List<Float>, val track: Float, shownWidth: Float, width: Float, val cx: Float, val cy: Float, fallback: Float) {
    val landing: List<Int?>
    val vowels: Int
    val landings: List<Float>
    val explode: Float
    val duration: Float
    val startSize: Float
    val size: Float
    /** The line of each letter: an expression goes on two or three lines like the board (WordEngine.lines). */
    val line: List<Int>
    val lineCount: Int
    /** Each letter's width at 1 px, 0 for the space where an expression goes to the next line. */
    val widths: List<Float>
    init {
        // The board's dashes (a word with no consonant) are not letters of the word.
        val fromLetters = from.filter { !it.isWhitespace() && it != '–' && it != '—' }.map(::fold)
        var next = 0
        val shown = letters.map { c ->
            val match = !c.isWhitespace() && next < fromLetters.size && fold(c) == fromLetters[next]
            if (match) next++
            c.isWhitespace() || match || !isVowel(c)
        }
        var count = 0
        landing = shown.map { if (it) null else count++ }
        vowels = count
        // The vowels land on the notes of the sound made for their number, the word bursts on its boom.
        val notes = DuelSound.WORD_LANDINGS[DuelSound.wordVersion(count) - 1]
        landings = (0 until count).map { SOUND_AT + notes[min(it, notes.size - 1)] }
        explode = SOUND_AT + notes.last() + DuelSound.WORD_BOOM
        duration = explode + FALL
        // The lines, cut between words like the board; the space ending a line takes no room.
        val parts = WordEngine.lines(letters.joinToString(""))
        val ends = HashSet<Int>(); var position = 0
        parts.forEachIndexed { number, part -> if (number < parts.size - 1) { position += part.length; ends += position; position += 1 } }
        var current = 0
        line = letters.indices.map { i -> val l = current; if (i in ends) current++; l }
        lineCount = parts.size
        widths = measured.mapIndexed { i, w -> if (i in ends) 0f else w }
        // The widest line at `size` px (only the letters the board showed, or all of them).
        fun widest(size: Float, only: Boolean) = (0 until lineCount).maxOf { number ->
            letters.indices.filter { line[it] == number && it !in ends && (!only || shown[it]) }.sumOf { (widths[it] * size + track).toDouble() }.toFloat()
        }
        // The board shrinks its letters when they do not fit: start at the size it really showed.
        val fromSpan = widest(1f, true) - widest(0f, true)
        val start = if (shownWidth > 0 && fromSpan > 0 && lineCount == 1) (shownWidth - widest(0f, true)) / fromSpan else fallback
        // The full word fits the screen with room for the tension (it grows 8 %) and a landing vowel's bounce.
        val room = width / 1.12f
        val unit = widest(1f, false) - widest(0f, false)
        size = max(12f, min(start, (room - widest(0f, false)) / max(unit, 1f)))
        startSize = if (lineCount > 1) size else start
    }
    fun grown(i: Int, t: Float): Float = landing[i]?.let { smooth((t - landings[it]) / LAND_GROW) } ?: 1f
    fun sizeAt(t: Float): Float = startSize + (size - startSize) * smooth((t - FIRST_LANDING) / max(explode - TENSE - FIRST_LANDING, 0.01f))
    /** Each letter's centre at time `t`: the gaps open as the vowels grow, each line stays centred. */
    fun points(t: Float): List<Offset> {
        val s = sizeAt(t)
        val spans = letters.indices.map { if (widths[it] == 0f) 0f else (widths[it] * s + track) * grown(it, t) }
        val starts = FloatArray(lineCount) { number -> cx - letters.indices.filter { line[it] == number }.sumOf { spans[it].toDouble() }.toFloat() / 2 }
        val height = s * 1.12f
        return letters.indices.map { i ->
            val number = line[i]; val x = starts[number]; starts[number] += spans[i]
            Offset(x + spans[i] / 2, cy + (number - (lineCount - 1) / 2f) * height)
        }
    }
}

/**
 * A found word (Classique and Mot du jour), on the board itself: the missing vowels land one by one in gold between
 * the consonants, the word tenses a breath, then its letters burst and fall as confetti of the word's own letters
 * (vowels gold, consonants ivory, a few turquoise). On the ranked Mot du jour the place follows in big
 * ("Vous êtes 12e"), then the result sheet comes up. A tap skips to the sheet. Same timings and colours as the
 * iPhone's WordCelebration. `from` is what the board showed, `origin` where (root coordinates).
 */
@Composable
fun WordCelebration(word: String, from: String, origin: androidx.compose.ui.geometry.Rect?, showsRank: Boolean, standing: () -> DailyStanding?, showSheet: () -> Unit,
                    bravo: () -> Pair<String, Int> = { "" to 0 }, started: () -> Unit = {}, veiled: (Boolean) -> Unit = {},
                    arriving: List<Offset> = emptyList(), discSize: Float = 0f, ended: () -> Unit) {
    // The Grille's mot mystère (Yasin 24 Dec, notes/animations-defi/, C): the gold discs of the grid (root centres, in
    // the order of the word's consonants) first fly one by one onto the word's consonants, then the celebration plays.
    val lead = if (arriving.isEmpty()) 0f else flightLead(arriving.size)
    val haptics = rememberHaptics()
    val context = androidx.compose.ui.platform.LocalContext.current
    val measurer = rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val letters = remember(word) { word.toList() }
    var t by remember { mutableFloatStateOf(-lead) }
    var sheetUp by remember { mutableStateOf(false) }
    var place by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) } // shown, rank, players
    var kind by remember { mutableStateOf<RevealKind>(RevealKind.Place) }
    var pop by remember { mutableStateOf(false) }
    val currentStanding by rememberUpdatedState(standing)
    // Behind the place: the game blurred (GameScreen) and darkened here, so the word and its clue don't mix with « Vous êtes 12e ».
    var veil by remember { mutableStateOf(false) }
    val veilAlpha by animateFloatAsState(if (veil) 1f else 0f, tween(if (veil) 350 else 250), label = "veil")
    val up = { if (!sheetUp) { sheetUp = true; place = null; veil = false; veiled(false); showSheet() } }
    // Where this overlay sits on screen, to draw the word right on the board (root coordinates).
    var corner by remember { mutableStateOf<Offset?>(null) }
    var area by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    // Each letter's width at 100 px in the board's serif, measured once.
    val widths = remember(letters) {
        val style = TextStyle(fontFamily = Fonts.serif, fontSize = with(density) { 100f.toSp() })
        letters.map { measurer.measure(it.toString(), style, softWrap = false).size.width / 100f }
    }
    val morph = remember(letters, from, origin, corner, area) {
        val at = corner ?: Offset.Zero
        val onBoard = origin != null && origin.width > 0f && corner != null
        // With discs arriving, the word starts at 40 sp on the answer line (not the line's width).
        Morph(letters, from, widths, with(density) { 3.sp.toPx() }, if (onBoard && arriving.isEmpty()) origin!!.width else 0f, area.width - with(density) { 40.dp.toPx() },
            if (onBoard) origin!!.center.x - at.x else area.width / 2f, if (onBoard) origin!!.center.y - at.y else area.height * 0.3f,
            with(density) { (if (arriving.isEmpty()) 64 else 40).sp.toPx() })
    }
    val ready = area.width > 0

    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        val start = withFrameNanos { it }
        // The word is drawn here now: the board's own letters may leave.
        started()
        while (t < morph.duration) { t = (withFrameNanos { it } - start) / 1e9f - lead }
    }
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        // The discs first, a light tap as each one lands on the word.
        if (lead > 0f) {
            var landed = 0f
            for (index in arriving.indices) {
                val at = index * FLIGHT_STAGGER + FLIGHT_TIME
                delay(((at - landed) * 1000).toLong()); landed = at; haptics.key()
            }
            delay(((lead - landed).coerceAtLeast(0f) * 1000).toLong())
        }
        // A light tap as each vowel lands, a heavy one when the word bursts.
        // One sound, made for this number of vowels: they land on its notes, the word bursts on its boom.
        delay((SOUND_AT * 1000).toLong())
        var clock = SOUND_AT
        DuelSound.wordFound(context, morph.vowels)
        for (landing in morph.landings) { delay(((landing - clock) * 1000).toLong()); clock = landing; haptics.key() }
        delay(((morph.explode - clock) * 1000).toLong())
        haptics.burst()
        if (!showsRank) { delay(500); up(); delay(((morph.duration - morph.explode - 0.5f) * 1000).toLong()); ended(); return@LaunchedEffect }
        var waited = 0
        while (currentStanding()?.rank == null && waited < 3000) { delay(100); waited += 100 }
        val found = currentStanding(); val rank = found?.rank
        if (sheetUp || found == null || rank == null) { up(); delay(1500); ended(); return@LaunchedEffect }
        if (waited < 500) delay((500 - waited).toLong())
        val players = max(found.players, rank)
        veil = true; veiled(true)
        // Counts up to the place from 9 below, slowing down at the end (suspense), a tap each time and a
        // stronger one when it lands. From 20 players, the slower half sees the share of players beaten instead
        // (counted the same way), the last quarter « Bien joué ! » (DailyStanding.reveal).
        val values = when (val reveal = found.reveal) {
            DailyStanding.Reveal.Place -> { kind = RevealKind.Place; rankSteps(rank) }
            is DailyStanding.Reveal.Beaten -> { kind = RevealKind.Beaten; (max(0, reveal.percent - 9)..reveal.percent).toList() }
            DailyStanding.Reveal.Bravo -> { val (time, streak) = bravo(); kind = RevealKind.Bravo(time, streak); listOf(0) }
        }
        place = Triple(values[0], rank, players)
        haptics.key()
        for (index in 1 until values.size) {
            delay((rankDelay(index, values.size) * 1000).toLong())
            if (sheetUp) return@LaunchedEffect
            place = Triple(values[index], rank, players); haptics.key()
        }
        delay(100)
        if (sheetUp) return@LaunchedEffect
        haptics.success()
        pop = true; delay(250); pop = false
        // Long enough to read it (a tap still skips to the sheet).
        delay(RANK_HOLD_MS); up(); delay(500); ended()
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { corner = it.positionInRoot(); area = it.size }
        .then(if (sheetUp) Modifier else Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { up(); ended() })) {
        if (!ready) return@Box
        val sizeSp = with(density) { morph.size.toSp() }
        // Each letter measured once: the word's letters at their final size, and the small confetti letters per colour.
        val symbols = remember(letters, sizeSp) { burstSymbols(measurer, letters, sizeSp) }
        val particles = remember(morph) { burstParticles(letters, morph.points(morph.explode), morph.cx) }
        val discLetters = remember(letters, discSize) {
            val discSp = with(density) { discSize.coerceAtLeast(1f).toSp() } * 0.58f
            letters.filter { !it.isWhitespace() && !isVowel(it) }.take(arriving.size).map {
                measurer.measure(it.toString(), TextStyle(fontSize = discSp, fontWeight = FontWeight.Black, color = Palette.ink), softWrap = false)
            }
        }
        if (veilAlpha > 0f) Box(Modifier.fillMaxSize().background(Palette.ink.copy(alpha = 0.62f * veilAlpha)))
        Canvas(Modifier.fillMaxSize()) {
            if (t < 0f) drawFlight(t + lead, morph, symbols, arriving.map { it - (corner ?: Offset.Zero) }, discLetters, discSize)
            else drawWordBurst(t, morph, letters, symbols, particles)
        }
        val shown = place
        val rankY = with(density) { max(morph.cy + 40.dp.toPx(), area.height * 0.3f).toDp() }
        AnimatedVisibility(shown != null, Modifier.align(Alignment.TopCenter).offset(y = rankY - 110.dp),
            enter = fadeIn() + scaleIn(initialScale = 0.85f), exit = fadeOut(tween(250))) {
            shown?.let { RankReveal(kind, it.first, it.third, pop) }
        }
    }
}


/** Each letter measured once: the word's letters at their final size, and the small confetti letters per colour. */
private fun burstSymbols(measurer: androidx.compose.ui.text.TextMeasurer, letters: List<Char>, sizeSp: androidx.compose.ui.unit.TextUnit): Map<String, TextLayoutResult> {
    val map = HashMap<String, TextLayoutResult>()
    letters.forEachIndexed { i, c ->
        if (!c.isWhitespace()) map["w$i"] = measurer.measure(c.toString(), TextStyle(fontFamily = Fonts.serif, fontSize = sizeSp, color = if (isVowel(c)) Palette.vowel else Palette.foreground), softWrap = false)
    }
    letters.filter { !it.isWhitespace() }.map { it.toString() }.toSet().forEach { c ->
        burstColors.forEachIndexed { ci, color -> map["s$c$ci"] = measurer.measure(c, TextStyle(fontFamily = Fonts.serif, fontSize = 24.sp, color = color), softWrap = false) }
    }
    return map
}

/** The mot mystère's discs: each leaves the grid FLIGHT_STAGGER after the one before, arcs up and lands on its consonant. */
private const val FLIGHT_TIME = 0.45f
private const val FLIGHT_STAGGER = 0.07f
private fun flightLead(discs: Int): Float = (maxOf(discs, 1) - 1) * FLIGHT_STAGGER + FLIGHT_TIME

/** The discs flying, the gold disc fading into the word's letter as it goes (same as the iPhone's LetterBurst.drawFlight). */
private fun DrawScope.drawFlight(t: Float, morph: Morph, symbols: Map<String, TextLayoutResult>, from: List<Offset>, discLetters: List<TextLayoutResult>, disc: Float) {
    val targets = morph.points(0f); val ratio = morph.startSize / morph.size
    val shown = morph.letters.indices.filter { morph.landing[it] == null && !morph.letters[it].isWhitespace() }
    from.forEachIndexed { order, start ->
        if (order >= shown.size) return@forEachIndexed
        val index = shown[order]; val end = targets[index]
        val p = smooth((t - order * FLIGHT_STAGGER) / FLIGHT_TIME)
        val arc = sin(p * PI.toFloat()) * 40.dp.toPx()
        val x = start.x + (end.x - start.x) * p; val y = start.y + (end.y - start.y) * p - arc
        if (p < 1f) {
            val r = disc / 2 * (1 - 0.35f * p) * (1 + 0.15f * sin(p * PI.toFloat()))
            drawCircle(Palette.accent, r, Offset(x, y), alpha = 1 - p)
            discLetters.getOrNull(order)?.let { drawText(it, topLeft = Offset(x - it.size.width / 2f, y - it.size.height / 2f), alpha = 1 - p) }
        }
        val layout = symbols["w$index"]
        if (p > 0f && layout != null) translate(x, y) {
            scale(ratio, ratio, Offset.Zero) { drawText(layout, topLeft = Offset(-layout.size.width / 2f, -layout.size.height / 2f), alpha = p) }
        }
    }
}

/** The word (vowels landing, then the tension) before `morph.explode`, its letter confetti after. */
private fun DrawScope.drawWordBurst(t: Float, morph: Morph, letters: List<Char>, symbols: Map<String, TextLayoutResult>, particles: List<BurstParticle>) {
    if (t < morph.explode) {
        // The vowels land, then the word tenses: a golden glow, it grows a little and trembles.
        val tension = ((t - (morph.explode - TENSE)) / TENSE).coerceIn(0f, 1f)
        if (tension > 0f) drawRect(Brush.radialGradient(listOf(Palette.accent.copy(alpha = 0.22f * tension), Color.Transparent), Offset(morph.cx, morph.cy), 200.dp.toPx()))
        val points = morph.points(t); val ratio = morph.sizeAt(t) / morph.size; val grow = 1 + 0.08f * tension; val shake = 2.2f * tension
        letters.indices.forEach { i ->
            val layout = symbols["w$i"] ?: return@forEach
            val scale = ratio * grow * (morph.landing[i]?.let { back((t - morph.landings[it]) / LAND_GROW) } ?: 1f)
            if (scale < 0.01f) return@forEach
            translate(morph.cx + (points[i].x - morph.cx) * grow + (Random.nextFloat() * 2 - 1) * shake, morph.cy + (points[i].y - morph.cy) * grow + (Random.nextFloat() * 2 - 1) * shake) {
                scale(scale, scale, Offset.Zero) { drawText(layout, topLeft = Offset(-layout.size.width / 2f, -layout.size.height / 2f)) }
            }
        }
        return
    }
    val s = t - morph.explode
    if (s < 0.25f) drawRect(Brush.radialGradient(listOf(Color(0xFFFFF2C4).copy(alpha = 0.7f * (1 - s / 0.25f)), Palette.accent.copy(alpha = 0.35f * (1 - s / 0.25f)), Color.Transparent),
        Offset(morph.cx, morph.cy), 260.dp.toPx()))
    val fade = ((morph.duration - t) / 0.6f).coerceIn(0f, 1f)
    for (p in particles) {
        val layout = symbols[p.symbol] ?: continue
        val e = exp(-p.drag * s); val travel = (1 - e) / p.drag
        val x = p.x + p.vx * travel + if (p.big) 0f else sin(s * 4 + p.phase) * 8.dp.toPx() / 2
        val y = p.y + p.vy * travel + p.gravity / p.drag * (s - travel)
        if (y > size.height + 60) continue
        translate(x, y) {
            rotate(Math.toDegrees((p.spin + p.turn * s).toDouble()).toFloat(), Offset.Zero) {
                scale(p.scale * (if (p.big) 1f else cos(s * 4 + p.phase)), p.scale, Offset.Zero) {
                    drawText(layout, topLeft = Offset(-layout.size.width / 2f, -layout.size.height / 2f), alpha = fade)
                }
            }
        }
    }
}

// ---- Sprint: a beaten record at the end. The last word found bursts into letter confetti, « Nouveau record »
// counts from 1 up to the score (one note each), then the record notes and the gold vowels; the results come after.

@Composable
fun SprintRecordReveal(word: String, score: Int, before: Int, rain: () -> Unit, done: () -> Unit) {
    val haptics = rememberHaptics()
    val sound = rememberSoundContext()
    val measurer = rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val letters = remember(word) { word.toList() }
    var t by remember { mutableFloatStateOf(0f) }
    var shown by remember { mutableStateOf<Int?>(null) }
    var pop by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val finish = { if (!finished) { finished = true; done() } }
    var area by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val widths = remember(letters) {
        val style = TextStyle(fontFamily = Fonts.serif, fontSize = with(density) { 100f.toSp() })
        letters.map { measurer.measure(it.toString(), style, softWrap = false).size.width / 100f }
    }
    // The whole word is already there (no vowel to land): it tenses a moment, then bursts.
    val morph = remember(letters, area) {
        Morph(letters, word, widths, with(density) { 3.sp.toPx() }, 0f, area.width - with(density) { 40.dp.toPx() },
            area.width / 2f, area.height * 0.24f, with(density) { 56.sp.toPx() })
    }
    val ready = area.width > 0
    LaunchedEffect(ready) {
        if (!ready || letters.isEmpty()) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (t < morph.duration) { t = (withFrameNanos { it } - start) / 1e9f }
    }
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        delay((morph.explode * 1000).toLong()); haptics.burst()
        delay(200)
        for (value in 1..score) {
            if (finished) return@LaunchedEffect
            shown = value
            SprintSound.note(sound, min(value, SprintSound.steps)); haptics.key()
            delay(if (score - value < 3) 170 else if (score - value < 6) 110 else 70)
        }
        if (finished) return@LaunchedEffect
        SprintSound.record(sound); haptics.success(); rain()
        pop = true; delay(250); pop = false
        delay(1400); shown = null; delay(200); finish()
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { area = it.size }
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { finish() }
        .semantics { contentDescription = "Nouveau record : $score mots" }) {
        if (!ready) return@Box
        if (letters.isNotEmpty()) {
            val sizeSp = with(density) { morph.size.toSp() }
            val symbols = remember(letters, sizeSp) { burstSymbols(measurer, letters, sizeSp) }
            val particles = remember(morph) { burstParticles(letters, morph.points(morph.explode), morph.cx) }
            Canvas(Modifier.fillMaxSize()) { drawWordBurst(t, morph, letters, symbols, particles) }
        }
        AnimatedVisibility(shown != null, Modifier.align(Alignment.TopCenter).offset(y = with(density) { (area.height * 0.26f).toDp() }),
            enter = fadeIn() + scaleIn(initialScale = 0.85f), exit = fadeOut(tween(200))) {
            RecordReveal(shown ?: score, before, pop)
        }
    }
}

@Composable
private fun RecordReveal(shown: Int, before: Int, pop: Boolean) {
    val scale by animateFloatAsState(if (pop) 1.12f else 1f, spring(dampingRatio = 0.45f), label = "pop")
    val gold = Brush.verticalGradient(listOf(Color(0xFFFFF0C4), Palette.accent))
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (before > 0) "Nouveau record" else "Premier record", style = Type.serifItalic(32), color = Palette.foreground.copy(alpha = 0.88f))
        Row(Modifier.scale(scale), verticalAlignment = Alignment.Top) {
            Text("$shown", style = TextStyle(brush = gold, fontSize = 120.sp, fontWeight = FontWeight.Black, lineHeight = 124.sp, fontFeatureSettings = "tnum"), maxLines = 1)
            Text(if (shown > 1) "mots" else "mot", style = TextStyle(brush = gold, fontSize = 36.sp, fontWeight = FontWeight.Black), modifier = Modifier.padding(start = 6.dp, top = 22.dp))
        }
        if (before > 0) Text("Ancien record : $before mot${if (before > 1) "s" else ""}", color = Palette.foreground.copy(alpha = 0.72f), fontSize = 16.sp)
    }
}

/** Up to the place, one by one from 9 below (from 1 for the top 10): 10 steps at most (the iPhone's RankReveal.steps). */
internal fun rankSteps(rank: Int): List<Int> = (max(1, rank - 9)..max(1, rank)).toList()

/** The wait before the step `index` of `count`: quick at first, then slower and slower (0.05 s to 0.3 s), about 1 s in all. */
internal fun rankDelay(index: Int, count: Int): Double { val p = if (count > 1) index.toDouble() / (count - 1) else 1.0; return 0.05 + 0.25 * p * p * p }

private fun burstParticles(letters: List<Char>, points: List<Offset>, middle: Float): List<BurstParticle> {
    val shown = letters.filter { !it.isWhitespace() }
    if (shown.isEmpty()) return emptyList()
    val perLetter = (100 / letters.size).coerceIn(4, 11)
    val all = mutableListOf<BurstParticle>()
    fun r(a: Float, b: Float) = a + Random.nextFloat() * (b - a)
    letters.forEachIndexed { i, c ->
        if (c.isWhitespace()) return@forEachIndexed
        val x = points[i].x; val y = points[i].y
        all += BurstParticle("w$i", x, y, (x - middle) * 2.4f + r(-80f, 80f), r(-520f, -260f), 0.5f, 1100f, 0f, r(-5f, 5f), 0f, 1f, true)
        repeat(perLetter) {
            val angle = r(0f, 2 * PI.toFloat()); val speed = r(160f, 580f)
            val pick = shown.random(); val color = if (Random.nextFloat() < 0.15f) 2 else if (isVowel(pick)) 0 else 1
            all += BurstParticle("s$pick$color", x + r(-10f, 10f), y + r(-20f, 20f), cos(angle) * speed, sin(angle) * speed - 220f,
                2.6f, 620f, r(0f, 6f), r(-6f, 6f), r(0f, 6f), r(0.65f, 1.35f), false)
        }
    }
    return all
}

/** How long the place stays once counted (same as the iPhone's RankReveal.hold). */
internal const val RANK_HOLD_MS = 2200L

/** What RankReveal shows: the place, the share of players beaten, or « Bien joué ! » with the time and the streak. */
internal sealed interface RevealKind { data object Place : RevealKind; data object Beaten : RevealKind; data class Bravo(val time: String, val streak: Int) : RevealKind }

@Composable
internal fun RankReveal(kind: RevealKind, shown: Int, players: Int, pop: Boolean) {
    val scale by animateFloatAsState(if (pop) 1.12f else 1f, spring(dampingRatio = 0.45f), label = "pop")
    val gold = Brush.verticalGradient(listOf(Color(0xFFFFF0C4), Palette.accent))
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val title = when (kind) { RevealKind.Place -> "Vous êtes"; RevealKind.Beaten -> "Vous avez battu"; is RevealKind.Bravo -> "Bien joué !" }
        Text(title, style = Type.serifItalic(30), color = Palette.foreground.copy(alpha = 0.85f))
        Row(Modifier.scale(scale), verticalAlignment = Alignment.Top) {
            val big = TextStyle(brush = gold, fontSize = 100.sp, fontWeight = FontWeight.Black, lineHeight = 124.sp)
            when (kind) {
                RevealKind.Place -> {
                    Text("$shown", style = big.copy(fontSize = 120.sp), maxLines = 1)
                    Text(if (shown == 1) "er" else "e", style = TextStyle(brush = gold, fontSize = 44.sp, fontWeight = FontWeight.Black), modifier = Modifier.padding(top = 18.dp))
                }
                RevealKind.Beaten -> Text("$shown %", style = big, maxLines = 1)
                is RevealKind.Bravo -> Text(kind.time, style = big, maxLines = 1)
            }
        }
        val subtitle = when (kind) {
            RevealKind.Place -> "sur $players joueur${if (players > 1) "s" else ""} aujourd’hui"
            RevealKind.Beaten -> "des joueurs aujourd’hui"
            is RevealKind.Bravo -> if (kind.streak > 1) "${kind.streak} jours de suite" else "Mot trouvé"
        }
        Text(subtitle, color = Palette.secondary, fontSize = 16.sp)
    }
}

// ---- Sprint: the record bar and its halo
