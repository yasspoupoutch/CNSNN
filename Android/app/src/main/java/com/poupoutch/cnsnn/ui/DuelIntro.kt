package com.poupoutch.cnsnn.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.core.LiveDuel
import com.poupoutch.cnsnn.state.AppViewModel
import kotlin.math.sin

// An opponent was found: both halves of the screen slam together, a big lightning strikes between them, each player
// on their side; then it opens on the 3-2-1. The twin of the iPhone's DuelIntroView (same numbers).

/** Seconds; shorter than the first two of the five before the duel starts. */
const val DUEL_INTRO_S = 2.25f

/** The lightning, in parts of the screen: its left edge down to the tip, then its right edge back up. */
private val bolt = listOf(0.72f to -0.03f, 0.28f to 0.56f, 0.50f to 0.53f, 0.14f to 1.03f, 0.74f to 0.43f, 0.51f to 0.465f, 0.94f to -0.03f)

/** 0 before [from], 1 after [to]. */
private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun out(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)
/** Goes a little too far, then comes back. */
private fun back(x: Float) = 1 + 2.7f * (x - 1) * (x - 1) * (x - 1) + 1.7f * (x - 1) * (x - 1)

@Composable
fun DuelIntro(state: AppViewModel, mine: LiveDuel.Side, other: LiveDuel.Side, strike: () -> Unit, done: () -> Unit) {
    val still = rememberReduceMotion()
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(mine.uid, other.uid) {
        var struck = false
        animate(0f, DUEL_INTRO_S, animationSpec = tween((DUEL_INTRO_S * 1000).toInt(), easing = LinearEasing)) { value, _ ->
            t = value
            if (!struck && value >= 0.22f) { struck = true; strike() }
        }
        done()
    }
    val leaving = part(t, 1.95f, DUEL_INTRO_S).let { it * it * it }
    // Reduced motion: everything in place, a fade in and out.
    val gone = if (still) 0f else leaving
    val shut = if (still) 1f else out(part(t, 0f, 0.24f))
    val faces = if (still) 1f else back(part(t, 0.34f, 0.72f))
    val alpha = if (still) part(t, 0f, 0.2f) * (1 - part(t, 1.95f, DUEL_INTRO_S)) else 1f
    val shown = alpha * (if (still) 1f else part(t, 0.34f, 0.46f))
    val left = Palette.avatar(state.avatarOf(mine.uid)); val right = Palette.avatar(state.avatarOf(other.uid))
    val density = LocalDensity.current.density
    val shake = if (still) 0f else sin(t * 90) * 6 * density * part(t, 0.22f, 0.24f) * (1 - part(t, 0.24f, 0.52f))
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().testTag("duelIntro").semantics(mergeDescendants = true) { contentDescription = "${mine.name} contre ${other.name}" }) {
        val w = constraints.maxWidth.toFloat()
        val slide = (1 - shut + gone) * w * 1.1f
        Canvas(Modifier.fillMaxSize().graphicsLayer { translationX = shake; this.alpha = alpha }) {
            translate(left = -slide) { half(left, mine = true) }
            translate(left = slide) { half(right, mine = false) }
            lightning(if (still) 1f else part(t, 0.20f, 0.34f), white = if (still) 0f else 1 - part(t, 0.30f, 0.62f), glow = 0.75f + 0.25f * sin(t * 23) * (if (still) 0f else 1f), gone = gone)
            if (!still && t > 0.22f) drawRect(Color.White, alpha = 0.55f * (1 - part(t, 0.22f, 0.5f)))
        }
        val drift = if (still) 0f else (t - 0.72f).coerceAtLeast(0f) * 7 * density
        // Smaller on a short phone, so the name stays beside the lightning.
        val face = minOf(104.dp, maxHeight * 0.135f)
        Player(state, mine, Alignment.Start, face, maxWidth * 0.38f, Modifier.align(Alignment.TopStart).padding(start = 22.dp, top = maxHeight * 0.12f)
            .graphicsLayer { translationX = -(1 - faces) * w * 0.6f - gone * w + drift; this.alpha = shown.coerceIn(0f, 1f) })
        Player(state, other, Alignment.End, face, maxWidth * 0.46f, Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = maxHeight * 0.12f)
            .graphicsLayer { translationX = (1 - faces) * w * 0.6f + gone * w - drift; this.alpha = shown.coerceIn(0f, 1f) })
    }
}

@Composable
private fun Player(state: AppViewModel, side: LiveDuel.Side, align: Alignment.Horizontal, face: Dp, width: Dp, modifier: Modifier) {
    Column(modifier.width(width), horizontalAlignment = align) {
        Avatar(side.name, state.avatarOf(side.uid), face, sign = state.signOf(side.uid))
        // One line whatever the pseudo: smaller when it is long.
        var size by remember(side.name) { mutableIntStateOf(30) }
        Text(side.name, fontSize = size.sp, lineHeight = (size * 1.2f).sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false,
            textAlign = if (align == Alignment.End) TextAlign.End else TextAlign.Start, modifier = Modifier.padding(top = 10.dp),
            onTextLayout = { if (it.hasVisualOverflow && size > 13) size -= 1 })
        side.bolts?.let { Text(bolts(it), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Palette.accent) }
    }
}

/** One player's half, in their avatar's colour turned to night, up to the middle of the lightning. */
private fun DrawScope.half(color: Color, mine: Boolean) {
    val w = size.width; val h = size.height
    // Down the middle of the lightning; the outside edge is far away, so nothing shows while the halves shake.
    val middle = listOf(0.83f to -0.05f, 0.395f to 0.5125f, 0.62f to 0.48f, 0.14f to 1.05f)
    val far = if (mine) -0.3f else 1.3f
    val path = Path().apply {
        moveTo(far * w, -0.05f * h)
        for ((x, y) in middle) lineTo(x * w, y * h)
        lineTo(far * w, 1.05f * h); close()
    }
    val night = Color(0xFF0C0B1A)
    drawPath(path, Brush.linearGradient(listOf(lerp(night, color, 0.8f), lerp(night, color, 0.16f)),
        start = if (mine) Offset.Zero else Offset(w, h), end = Offset(w * 0.5f, h * 0.5f)))
}

private fun DrawScope.lightning(reach: Float, white: Float, glow: Float, gone: Float) {
    if (reach <= 0f || gone >= 1f) return
    val w = size.width; val h = size.height
    val path = Path().apply { bolt.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * w, y * h) else lineTo(x * w, y * h) }; close() }
    val fade = 1 - gone
    clipRect(-w, 0f, 2 * w, h * reach) {
        scale(1 + 0.35f * gone, 1f, Offset(w / 2, h / 2)) {
            for (ring in 1..9) drawPath(path, Palette.accent, alpha = 0.055f * glow * fade, style = Stroke((ring * 9).dp.toPx(), join = StrokeJoin.Round))
            drawPath(path, Brush.verticalGradient(listOf(lerp(Color(0xFFFFE9A8), Color.White, white), lerp(Palette.accent, Color.White, white), lerp(Palette.accentBottom, Color.White, white)), 0f, h), alpha = fade)
            drawPath(path, Color.White, alpha = 0.85f * fade, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
        }
    }
}
