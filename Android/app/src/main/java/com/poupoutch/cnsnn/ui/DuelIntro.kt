package com.poupoutch.cnsnn.ui

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.core.DuelEmote
import com.poupoutch.cnsnn.core.LiveDuel
import com.poupoutch.cnsnn.state.AppViewModel
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// An opponent was found: both halves of the screen slam together, the lightning strikes between them, the opponent
// lands at the top, the player at the bottom; they stay there while the 3-2-1 plays in the middle.
// The twin of the iPhone's DuelIntroView (same numbers).

/** Seconds before the 3-2-1; shorter than the first two of the five before the duel starts. */
const val DUEL_INTRO_S = 2.25f
private const val STRIKE = 0.22f

/** 0 before [from], 1 after [to]. */
private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun out(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)
/** Goes a little too far, then comes back. */
private fun back(x: Float) = 1 + 2.7f * (x - 1) * (x - 1) * (x - 1) + 1.7f * (x - 1) * (x - 1)

/** A player's side: a frank colour at the edge, deep near the lightning. A gold avatar gets an orange side, or the gold lightning would be lost on it. */
private val sides = listOf(Color(0xFFE8622C) to Color(0xFF4F1424), Color(0xFF17A98C) to Color(0xFF062E38), Color(0xFF7A5CFF) to Color(0xFF21135C),
    Color(0xFFE2478F) to Color(0xFF451042), Color(0xFF2C8CE8) to Color(0xFF0B275C))
private fun side(index: Int) = sides[((index % sides.size) + sides.size) % sides.size]

/**
 * The page between "found" and the first word. [number]: the seconds left. [plays]: with the lightning's arrival
 * (false: everything is in place at once, for a player who comes back late).
 */
@Composable
fun DuelArrival(state: AppViewModel, mine: LiveDuel.Side, other: LiveDuel.Side, number: Int, rule: String, plays: Boolean, myEmote: DuelEmote?, theirEmote: DuelEmote?,
                strike: () -> Unit, done: () -> Unit, emotes: @Composable () -> Unit) {
    val still = rememberReduceMotion()
    var t by remember { mutableFloatStateOf(if (plays && !still) 0f else DUEL_INTRO_S) }
    LaunchedEffect(mine.uid, other.uid) {
        if (still) { done(); return@LaunchedEffect }
        val from = t; val start = withFrameNanos { it }
        var struck = from > STRIKE
        while (t < DUEL_INTRO_S) {
            withFrameNanos { t = from + (it - start) / 1e9f }
            if (!struck && t >= STRIKE) { struck = true; strike() }
        }
        done()
        // Then it lives until the first word.
        while (true) withInfiniteAnimationFrameNanos { t = from + (it - start) / 1e9f }
    }
    // It opens on the 3, never on what is left of a 4. When the number last changed: the lightning answers each second.
    @Suppress("NAME_SHADOWING") val number = if (plays) minOf(number, 3) else number
    var beatAt by remember { mutableFloatStateOf(-9f) }
    var shownNumber by remember { mutableIntStateOf(number) }
    if (shownNumber != number) { shownNumber = number; beatAt = t }
    var middle by remember { mutableFloatStateOf(0f) }
    var room by remember { mutableFloatStateOf(0f) }
    val top = side(state.avatarOf(other.uid)); val bottom = side(state.avatarOf(mine.uid))
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().testTag("duelIntro")) {
        val tall = maxHeight >= 700.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.15f)
        Canvas(Modifier.fillMaxSize()) {
            val rest = part(t, 1.85f, DUEL_INTRO_S); val beat = if (still) 0f else 1 - part(t, beatAt, beatAt + 0.45f)
            val shake = if (still) 0f else (1 - part(t, STRIKE, STRIKE + 0.45f)).let { if (t < STRIKE) 0f else it * it } * 9.dp.toPx()
            val shut = 1 - out(part(t, 0f, STRIKE))
            val at = Strike(size.width, if (middle > 0) middle else size.height * 0.48f, if (room > 0) room else size.height * 0.32f, Offset(sin(t * 95) * shake, cos(t * 81) * shake))
            half(at, top, up = true, slide = -shut * size.height * 0.62f, dim = rest)
            half(at, bottom, up = false, slide = shut * size.height * 0.62f, dim = rest)
            lightning(at, reach = part(t, STRIKE - 0.02f, STRIKE + 0.11f), white = 1 - part(t, 0.30f, 0.62f), power = 1 - 0.62f * rest + 0.42f * rest * beat,
                glow = if (still) 0.8f else 0.8f + 0.2f * sin(t * 23) + 0.5f * beat * rest)
            if (!still) { crackle(at, t, beatAt); sparks(at, t) }
            if (t > STRIKE) drawRect(Color.White, alpha = 0.6f * (1 - part(t, STRIKE, 0.5f)))
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(if (tall) 62.dp else 54.dp))
            Player(state, other, other.name, tall, theirEmote, Modifier.graphicsLayer { val k = back(part(t, 0.34f, 0.72f)); translationY = -(1 - k) * 260.dp.toPx(); alpha = part(t, 0.34f, 0.44f) })
            Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { middle = it.positionInRoot().y + it.size.height / 2f; room = it.size.height.toFloat() }, Alignment.Center) {
                Text("$number", fontSize = if (tall) 128.sp else 96.sp, fontWeight = FontWeight.Black, color = Color.White,
                    style = LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 6f), 30f)),
                    modifier = Modifier.graphicsLayer {
                        val a = part(t, 1.9f, 2.1f); val beat = if (still) 0f else 1 - part(t, beatAt, beatAt + 0.3f)
                        alpha = a; val size = (0.6f + 0.4f * back(a)) * (1 + 0.16f * beat * beat); scaleX = size; scaleY = size
                    })
            }
            Player(state, mine, "Vous", tall, myEmote, Modifier.graphicsLayer { val k = back(part(t, 0.40f, 0.78f)); translationY = (1 - k) * 260.dp.toPx(); alpha = part(t, 0.40f, 0.50f) })
            Column(Modifier.padding(top = if (tall) 18.dp else 10.dp, bottom = if (tall) 14.dp else 8.dp).graphicsLayer { alpha = part(t, 1.95f, DUEL_INTRO_S) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(rule, fontSize = if (tall) 14.sp else 12.sp, color = Color.White.copy(alpha = 0.78f), textAlign = TextAlign.Center)
                Box(Modifier.padding(top = if (tall) 14.dp else 8.dp)) { emotes() }
            }
        }
    }
}

/** The face, the name and the Éclairs: one under the other, or side by side on a short phone. */
@Composable
private fun Player(state: AppViewModel, side: LiveDuel.Side, name: String, tall: Boolean, emote: DuelEmote?, modifier: Modifier) {
    @Composable fun Words(align: Alignment.Horizontal) = Column(horizontalAlignment = align) {
        // One line whatever the pseudo: smaller when it is long.
        val most = if (tall) 27 else 23
        var size by remember(name) { mutableIntStateOf(most) }
        Text(name, fontSize = size.sp, lineHeight = (size * 1.2f).sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false, onTextLayout = { if (it.hasVisualOverflow && size > 13) size -= 1 })
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            side.bolts?.let { BoltText(bolts(it), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            state.champions?.badge(side.uid)?.let { BadgeMark(it.first, it.second, 22.dp) }
        }
    }
    if (tall) Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        DuelFace(state, side, "", 100.dp, emote)
        Spacer(Modifier.height(8.dp)); Words(Alignment.CenterHorizontally)
    } else Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        DuelFace(state, side, "", 66.dp, emote)
        Words(Alignment.Start)
    }
}

// MARK: Drawing

/** Where the lightning lies: across the screen, from the right edge down to the left one, between both players. */
private class Strike(width: Float, val middle: Float, room: Float, val shake: Offset) {
    private val center = Offset(width / 2, middle)
    /** Half of what it covers: past both edges, and beside the players. */
    private val half = Offset(width * 0.56f, room * 0.5f + width * 0.20f)
    val from = Offset(center.x + half.x, center.y - half.y); val tip = Offset(center.x - half.x, center.y + half.y)
    private val high = 2 * hypot(half.x, half.y) * COS; private val wide = high * WIDE
    private val turn = atan2(half.x, half.y) - LEAN
    private fun place(x: Float, y: Float): Offset {
        val dx = (x - 0.43125f) * wide; val dy = (y - 0.5f) * high
        return Offset(center.x + dx * cos(turn) - dy * sin(turn) + shake.x, center.y + dx * sin(turn) + dy * cos(turn) + shake.y)
    }
    val bolt = Path().apply { Bolt.corners.forEachIndexed { i, (x, y) -> place(x, y).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }; close() }
    /** Down the middle of the lightning, where both halves meet; its ends and the outside are far away. */
    fun half(up: Boolean) = Path().apply {
        val far = if (up) -6f else 7f
        listOf(far to -2f, 3.0f to -2f, 0.8625f to -0.019f, 0.31875f to 0.5118f, 0.6f to 0.4811f, 0f to 1.019f, -2.1f to 3f, far to 3f)
            .forEachIndexed { i, (x, y) -> place(x, y).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
        close()
    }
    fun along(k: Float) = Offset(from.x + (tip.x - from.x) * k, from.y + (tip.y - from.y) * k)
    companion object {
        /** The drawing's own frame is this wide for a height of 1, and its axis leans this much. */
        const val WIDE = 0.348f
        val LEAN = atan2(0.8625f * WIDE, 1f); val COS = cos(LEAN)
    }
}

private fun DrawScope.half(at: Strike, colors: Pair<Color, Color>, up: Boolean, slide: Float, dim: Float) {
    val night = Color(0xFF0C0B1A)
    val edge = lerp(colors.first, night, 0.22f * dim); val deep = lerp(colors.second, night, 0.40f * dim)
    drawContext.transform.translate(0f, slide)
    drawPath(at.half(up), Brush.verticalGradient(listOf(edge, deep), if (up) 0f else size.height, at.middle))
    drawContext.transform.translate(0f, -slide)
}

private fun DrawScope.lightning(at: Strike, reach: Float, white: Float, power: Float, glow: Float) {
    if (reach <= 0f) return
    val high = at.tip.y - at.from.y; val margin = 60.dp.toPx()
    clipRect(-size.width, at.from.y - margin, 2 * size.width, at.from.y - margin + (high + 2 * margin) * reach) {
        for (ring in 1..9) drawPath(at.bolt, Palette.accent, alpha = 0.055f * glow * power, style = Stroke((ring * 8).dp.toPx(), join = StrokeJoin.Round))
        // Quieter behind the 3-2-1: a deeper gold, never grey.
        fun gold(color: Color) = lerp(lerp(Color(0xFF7A4A12), color, power), Color.White, white)
        drawPath(at.bolt, Brush.linearGradient(listOf(gold(Color(0xFFFFE9A8)), gold(Palette.accent), gold(Palette.accentBottom)), at.from, at.tip))
        drawPath(at.bolt, Color.White, alpha = 0.85f * (0.35f + 0.65f * power), style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
    }
}

/** Thin arcs that run out of the lightning, in short bursts, then at each second. */
private fun DrawScope.crackle(at: Strike, t: Float, beatAt: Float) {
    var power = 0f
    for (burst in listOf(STRIKE + 0.10f, 0.62f, 1.02f, 1.36f, 1.70f, beatAt)) if (t >= burst) power = maxOf(power, (1 - part(t, burst, burst + 0.26f)) * (if (burst == beatAt) 0.75f else 1f))
    if (power <= 0f) return
    val random = Random((t / 0.06f).toInt())
    repeat(6) { n ->
        val from = at.along(0.10f + 0.80f * random.nextFloat()); val out = if (n % 2 == 0) -1 else 1
        var x = from.x; var y = from.y
        val arc = Path().apply { moveTo(x, y); repeat(5) { x += (out * 0.6f + random.nextFloat() - 0.5f) * 22.dp.toPx(); y += (out * 0.7f + random.nextFloat() - 0.5f) * 24.dp.toPx(); lineTo(x, y) } }
        drawPath(arc, Palette.accent, alpha = 0.35f * power, style = Stroke(6.dp.toPx(), join = StrokeJoin.Round))
        drawPath(arc, Color.White, alpha = 0.9f * power, style = Stroke(1.6.dp.toPx(), join = StrokeJoin.Round))
    }
}

/** A burst where it strikes, then a few that keep falling from it. */
private fun DrawScope.sparks(at: Strike, t: Float) {
    if (t < STRIKE) return
    for (i in 0 until 54) {
        val random = Random(i * 7919 + 11)
        val first = i < 34
        val life = if (first) 0.75f + 0.35f * random.nextFloat() else 0.9f + 0.5f * random.nextFloat()
        val since = if (first) t - STRIKE - 0.05f else (t - 0.5f - random.nextFloat() * 1.4f).let { if (it < 0) it else it % (life * 1.35f) }
        if (since < 0 || since > life) continue
        val k = since / life; val from = at.along(0.06f + 0.88f * random.nextFloat()); val angle = random.nextFloat() * 2 * PI.toFloat()
        val far = (if (first) 60 + 130 * random.nextFloat() else 16 + 38 * random.nextFloat()).dp.toPx() * out(k)
        drawCircle(if (i % 3 == 0) Color.White else Color(0xFFFFD98A), (if (first) 1.4f + 2.6f * random.nextFloat() else 1f + 1.6f * random.nextFloat()).dp.toPx() * (1 - k * 0.7f),
            Offset(from.x + cos(angle) * far, from.y + sin(angle) * far + 46.dp.toPx() * k * k), alpha = (1 - k * k) * (if (first) 1f else 0.85f))
    }
}
