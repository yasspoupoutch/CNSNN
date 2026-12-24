package com.poupoutch.cnsnn.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.core.DuelEmote
import com.poupoutch.cnsnn.core.LiveDuel
import com.poupoutch.cnsnn.state.AppViewModel
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

// An opponent was found (Yasin's choice of 24 Dec, "La ligne se brise"): a line of gold light opens across the page,
// snaps into a lightning, and both names spring out of it, the opponent's upwards, the player's downwards. They stay
// there while the 3-2-1 plays in the middle. The app's own background, letters and gold: nothing else.
// The twin of the iPhone's DuelIntroView (same numbers).

/** Seconds before the 3-2-1; shorter than the first two of the five before the duel starts. */
const val DUEL_INTRO_S = 2f
/** When the line snaps. */
private const val SNAP = 0.46f
/** When the first number shows. */
private const val COUNT = 1.9f

/** 0 before [from], 1 after [to]. */
private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun out(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)
private fun inOut(x: Float) = if (x < 0.5f) 4 * x * x * x else 1 - (2 - 2 * x) * (2 - 2 * x) * (2 - 2 * x) / 2
private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k

/** What moves, at the time [t]. */
private class Moment(val t: Float, countedAt: Float, val still: Boolean) {
    /** From the arrival to the countdown: the names shrink a little and make room for the number. */
    val apart = inOut(part(t, 1.6f, DUEL_INTRO_S))
    /** 1 when a number has just come, then fades. */
    val beat = if (still || t < COUNT) 0f else exp(-5 * (t - max(countedAt, COUNT)))
    /** 0: a straight line; 1: the lightning. It leans back first, goes too far, then settles. */
    val snap = (t - SNAP).let { if (it < 0) -0.05f * part(t, 0.38f, SNAP) else 1 + 0.55f * exp(-9 * it) * cos(34 * it) - exp(-40 * it) }
    val since = t - SNAP
}

/**
 * The page between "found" and the first word. [number]: the seconds left. [plays]: with the line and its lightning
 * (false: everything is in place at once, for a player who comes back late). [strike]: the line snaps.
 */
@Composable
fun DuelArrival(state: AppViewModel, mine: LiveDuel.Side, other: LiveDuel.Side, number: Int, rule: String, plays: Boolean, myEmote: DuelEmote?, theirEmote: DuelEmote?,
                strike: () -> Unit, done: () -> Unit, emotes: @Composable () -> Unit) {
    val still = rememberReduceMotion()
    var t by remember { mutableFloatStateOf(if (plays && !still) 0f else DUEL_INTRO_S) }
    LaunchedEffect(mine.uid, other.uid) {
        if (still) { done(); return@LaunchedEffect }
        val from = t; val start = withFrameNanos { it }
        var struck = from > SNAP
        while (t < DUEL_INTRO_S) {
            withFrameNanos { t = from + (it - start) / 1e9f }
            if (!struck && t >= SNAP) { struck = true; strike() }
        }
        done()
        // Then it lives until the first word.
        while (true) withInfiniteAnimationFrameNanos { t = from + (it - start) / 1e9f }
    }
    // It opens on the 3, never on what is left of a 4. When the number last changed: the lightning answers each second.
    @Suppress("NAME_SHADOWING") val number = if (plays) minOf(number, 3) else number
    var countedAt by remember { mutableFloatStateOf(-9f) }
    var shownNumber by remember { mutableIntStateOf(number) }
    if (shownNumber != number) { shownNumber = number; countedAt = t }
    fun now() = Moment(t, countedAt, still)

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(top = 56.dp).testTag("duelIntro"), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            // Drawn for a page 402 wide with 530 between the title and the rule; everything follows the room there is.
            val unit = min(maxHeight / 530f, maxWidth / 402f).coerceAtMost(1.35.dp)
            val wide = maxWidth
            Canvas(Modifier.fillMaxSize()) { lightning(now(), unit.toPx()) }
            Half(up = true, unit) { Name(other.name, unit, wide, up = true, theirEmote) { now() } }
            Half(up = false, unit) { Name("Vous", unit, wide, up = false, myEmote) { now() } }
            Line(state, other, unit, up = true, theirEmote) { now() }
            Line(state, mine, unit, up = false, myEmote) { now() }
            Text("$number", fontFamily = Fonts.serif, fontSize = fixed(unit * 185f), lineHeight = fixed(unit * 240f), color = Color.White, modifier = Modifier.graphicsLayer {
                val at = now(); val since = if (still) 9f else at.t - max(countedAt, COUNT)
                alpha = if (at.t < COUNT) 0f else part(since, 0f, 0.12f)
                val size = mix(1.28f, 1f, out(part(since, 0f, 0.24f))); scaleX = size; scaleY = size
            })
            Sticker(theirEmote, other.name, unit, up = true)
            Sticker(myEmote, mine.name, unit, up = false)
        }
        val tall = LocalDensity.current.fontScale < 1.2f
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 4.dp, bottom = if (tall) 14.dp else 8.dp).graphicsLayer { val k = out(part(t, 1.5f, DUEL_INTRO_S)); alpha = k; translationY = (1 - k) * 16.dp.toPx() },
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(rule, fontSize = 14.sp, color = Palette.foreground.copy(alpha = 0.78f), textAlign = TextAlign.Center)
            Box(Modifier.padding(top = if (tall) 14.dp else 8.dp)) { emotes() }
        }
    }
}

/** A size that follows the page, not the phone's letters: these are already the biggest of the app. */
@Composable
private fun fixed(size: Dp) = with(LocalDensity.current) { size.toSp() }

/** What is on one side of the lightning only: a name comes out from behind it. */
@Composable
private fun BoxScope.Half(up: Boolean, unit: Dp, content: @Composable BoxScope.() -> Unit) =
    Box(Modifier.matchParentSize().drawWithContent {
        val far = size.height * 2
        val edge = bolt(1f, 1f, 0f, unit.toPx())
        clipPath(Path().apply {
            edge.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
            lineTo(edge.last().x, if (up) -far else size.height + far); lineTo(edge.first().x, if (up) -far else size.height + far); close()
        }) { this@drawWithContent.drawContent() }
    }, Alignment.Center, content = content)

/** A player's name, as big as the page lets it: a long pseudo is smaller, never cut. */
@Composable
private fun Name(name: String, unit: Dp, wide: Dp, up: Boolean, emote: DuelEmote?, now: () -> Moment) {
    val seen by animateFloatAsState(if (emote == null) 1f else 0f, label = "name")
    val measurer = rememberTextMeasurer(); val density = LocalDensity.current
    val natural = remember(name, density) { with(density) { measurer.measure(name, TextStyle(fontFamily = Fonts.serif, fontSize = 100.dp.toSp()), softWrap = false, maxLines = 1).size.width.toDp() } }
    val fit = 100.dp * ((wide - 44.dp) / natural.coerceAtLeast(1.dp))
    val big = min(unit * 104f, fit); val small = min(unit * 73f, fit)
    val side = if (up) -1f else 1f
    Text(name, fontFamily = Fonts.serif, fontSize = fixed(big), lineHeight = fixed(big * 1.3f), color = Palette.foreground, maxLines = 1, softWrap = false, modifier = Modifier.graphicsLayer {
        val at = now(); val lag = if (up) 0f else 0.05f; val k = out(part(at.t, SNAP + 0.01f + lag, 0.86f + lag))
        // A smaller name stands a little further from the lightning, which rises towards the edges.
        val rest = 137 * unit.toPx() + (unit * 104f - big).toPx() * 0.35f
        translationY = side * mix(rest - 92 * unit.toPx() * (1 - k), max(163 * unit.toPx(), rest), at.apart)
        val size = mix(1f, small / big, at.apart); scaleX = size; scaleY = size
        alpha = part(at.t, SNAP + 0.01f + lag, SNAP + 0.11f + lag) * seen
    })
}

/** The avatar, the Éclairs and the badge, beyond the name. */
@Composable
private fun Line(state: AppViewModel, side: LiveDuel.Side, unit: Dp, up: Boolean, emote: DuelEmote?, now: () -> Moment) {
    val seen by animateFloatAsState(if (emote == null) 1f else 0f, label = "line")
    val sign = if (up) -1f else 1f
    Row(Modifier.graphicsLayer {
        val at = now(); val lag = if (up) 0f else 0.08f
        translationY = sign * (mix(228f, 240f, at.apart) - 20 * (1 - out(part(at.t, 0.72f + lag, 1.05f + lag)))) * unit.toPx()
        alpha = part(at.t, 0.72f + lag, 0.95f + lag) * seen
    }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(side.name, state.avatarOf(side.uid), (unit * 40f).coerceAtLeast(30.dp), sign = state.signOf(side.uid))
        side.bolts?.let { BoltText(bolts(it), fontSize = fixed((unit * 19f).coerceAtLeast(16.dp)), fontWeight = FontWeight.Bold, color = Palette.foreground) }
        state.champions?.badge(side.uid)?.let { BadgeMark(it.first, it.second, 22.dp) }
    }
}

/** An emote sent during the countdown: Yoyo takes the player's place while it plays. */
@Composable
private fun Sticker(emote: DuelEmote?, from: String, unit: Dp, up: Boolean) {
    val still = rememberReduceMotion()
    AnimatedVisibility(emote != null, Modifier.offset(y = unit * (if (up) -196f else 196f)).size(unit * 132f),
        enter = if (still) fadeIn() else scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), 0.4f) + fadeIn(), exit = fadeOut()) { EmoteSticker(emote, from) }
}

// MARK: Drawing

/** The four corners of the line, from the right edge to the left one. [open]: how much of it is lit; [snap]: straight (0) or broken (1). */
private fun DrawScope.bolt(open: Float, snap: Float, shiver: Float, unit: Float): List<Offset> {
    val side = max(size.width / 2, 201 * unit) + 28 * unit
    fun at(line: Float, x: Float, y: Float, moved: Float = 0f) = Offset(size.width / 2 + mix(line, x, snap) * open, size.height / 2 + (y * snap + moved) * unit)
    return listOf(at(side, side, -134f), at(34 * unit, -51 * unit, 8f, shiver), at(-34 * unit, 61 * unit, -8f, -shiver), at(-side, -side, 139f))
}

private fun DrawScope.lightning(at: Moment, unit: Float) {
    val t = at.t; val open = out(part(t, 0.06f, 0.36f)); val since = at.since
    if (open <= 0f) return
    val middle = center
    // The light it throws, wide and flat.
    val glow = (if (since < 0) 1f else 1.1f + 0.5f * exp(-5 * since) + 0.2f * at.beat) * 261 * unit
    val lit = if (since < 0) open * 0.7f else max(0.35f + 0.65f * exp(-2.6f * since), 0.35f + 0.5f * at.beat)
    scale(1f, 0.307f, middle) { drawCircle(Brush.radialGradient(listOf(Palette.accent.copy(alpha = 0.30f), Palette.accent.copy(alpha = 0f)), middle, glow), glow, middle, alpha = lit.coerceAtMost(1f)) }

    val shiver = if (since < 0 || at.still) 0f else (5 * exp(-6 * since) + 2.5f * at.beat) * sin(t * 90)
    val line = Path().apply { bolt(open, at.snap, shiver, unit).forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
    val edge = Palette.accent.copy(alpha = 0.25f)
    val gold = Brush.horizontalGradient(0f to edge, 0.3f to Palette.accent, 0.5f to Color(0xFFFFF4D8), 0.7f to Palette.accent, 1f to edge, startX = 0f, endX = size.width)
    val power = if (since < 0) 0.9f else mix(1f, 0.7f + 0.3f * at.beat, at.apart)
    for ((width, alpha) in listOf(24f to 0.10f, 10f to 0.24f, 2.8f to 1f)) drawPath(line, gold, alpha = alpha * power, style = Stroke(width * unit, miter = 12f, join = StrokeJoin.Miter))

    // Quieter behind the number.
    if (at.apart > 0f) (114 * unit).let { r -> drawCircle(Brush.radialGradient(0f to Color(0xFF07080E), 0.5f to Color(0xFF07080E), 1f to Color(0x0007080E), center = middle, radius = r), r, middle, alpha = 0.5f * at.apart) }
    if (!at.still) dust(since, unit)
}

/** Specks of gold along the lightning, when it snaps. */
private fun DrawScope.dust(since: Float, unit: Float) {
    for (i in 0 until 16) {
        val k = since - (i % 3) * 0.02f
        if (k < 0 || k > 0.9f) continue
        val along = (i + 0.5f) / 16; val angle = i * 2.4f + 0.6f; val far = (70 + i * 37 % 80) * (1 - exp(-4 * k)) * unit
        drawCircle(Color(0xFFFFDF9C), 2.5f * unit * (1 - 0.6f * k / 0.9f),
            Offset(size.width * (1 - along) + cos(angle) * far, center.y + (-120 + 245 * along) * unit + sin(angle) * far * 0.75f + 60 * k * k * unit), alpha = 1 - k / 0.9f)
    }
}
