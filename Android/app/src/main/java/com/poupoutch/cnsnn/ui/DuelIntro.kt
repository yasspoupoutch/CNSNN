package com.poupoutch.cnsnn.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// An opponent was found: on the countdown's own page, both players come from the sides to their places, a small
// lightning strikes between them and leaves the "VS", then the 3-2-1. The twin of the iPhone's DuelIntroView (same numbers).

/** Seconds; the 3-2-1 keeps the end of the five before the duel starts. */
const val DUEL_INTRO_S = 2.2f
/** The lightning touches the ground. */
private const val HIT = 0.78f

private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun out(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)
/** Goes a little too far, then comes back. */
private fun back(x: Float) = 1 + 2.7f * (x - 1) * (x - 1) * (x - 1) + 1.7f * (x - 1) * (x - 1)

/** Where the arrival is: [t] goes from 0 to [DUEL_INTRO_S]; past it, everything is in place. */
class Arrival(val t: Float) {
    /** How far a player still is from their place, in parts of the way in; the second one comes just after. */
    fun away(second: Boolean): Float { val from = if (second) 0.16f else 0f; return 1 - back(part(t, from, from + 0.5f)) }
    /** Pushed aside for a moment by the lightning, 0 to 1. */
    val push: Float get() = if (t < HIT) 0f else out(part(t, HIT, HIT + 0.07f)) * (1 - out(part(t, HIT + 0.07f, HIT + 0.5f)))
    val title: Float get() = part(t, 0.1f, 0.35f) * (1 - part(t, 1.8f, 2f))
    val versus: Float get() = part(t, 1.75f, 2.05f)
    /** The number and what is under it. */
    val number: Float get() = part(t, 1.95f, DUEL_INTRO_S)
    companion object { val over = Arrival(9f) }
}

/** Plays the arrival once; [strike] when the lightning touches the ground. */
@Composable
fun rememberArrival(id: String, plays: Boolean, strike: () -> Unit, done: () -> Unit): Arrival {
    var t by remember(id) { mutableFloatStateOf(0f) }
    LaunchedEffect(id, plays) {
        if (!plays) return@LaunchedEffect
        var struck = false
        animate(0f, DUEL_INTRO_S, animationSpec = tween((DUEL_INTRO_S * 1000).toInt(), easing = LinearEasing)) { value, _ ->
            t = value
            if (!struck && value >= HIT) { struck = true; strike() }
        }
        done()
    }
    return if (plays) Arrival(t) else Arrival.over
}

/** The small lightning between both players, upright: the sign of the Éclairs. Drawn in the middle of [modifier]'s square. */
@Composable
fun ArrivalBolt(arrival: Arrival, modifier: Modifier) {
    val t = arrival.t
    if (t < HIT - 0.12f || t > 2.05f) return
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val high = size.height * 0.5f; val unit = high / 20
        // The sign's own points, on a 24-unit grid, a little slimmer: it keeps clear of both faces.
        fun at(x: Float, y: Float) = Offset(c.x + (x - 12) * unit * 0.86f, c.y + (y - 12) * unit)
        val bolt = Path().apply {
            listOf(at(13f, 2f), at(3f, 14f), at(12f, 14f), at(11f, 22f), at(21f, 10f), at(12f, 10f)).forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
            close()
        }
        val reach = part(t, HIT - 0.12f, HIT); val since = t - HIT
        val leave = part(t, 1.72f, 2.02f); val shown = 1 - leave
        // Its light, a ring and sparks where it struck.
        val glow = (0.34f + 0.05f * sin(t * 19)) * (if (since > 0) 1f else reach) * shown + 0.4f * (1 - part(t, HIT, HIT + 0.4f)) * part(t, HIT - 0.02f, HIT)
        drawCircle(Brush.radialGradient(listOf(Palette.accent.copy(alpha = glow.coerceIn(0f, 1f)), Color.Transparent), c, size.width / 2), size.width / 2, c)
        if (since > 0) {
            val k = out(part(t, HIT, HIT + 0.55f))
            if (k < 1) {
                drawCircle(Color(0xFFFFE9B8), high * (0.25f + 0.62f * k), c, alpha = 0.7f * (1 - k), style = Stroke(3.5f * density * (1 - k) + 0.5f))
                for (i in 0 until 12) {
                    val a = i * 30 * PI.toFloat() / 180 + 0.26f; val d = high * (0.3f + (0.42f + (i * 5 % 4) * 0.09f) * k)
                    drawCircle(Palette.accent, 3.6f * density * (1 - k), Offset(c.x + cos(a) * d, c.y + sin(a) * d + 16 * density * k * k), alpha = 1 - k)
                }
            }
        }
        val pop = if (since < 0) 1f else 1 + 0.22f * (1 - out(part(t, HIT, HIT + 0.3f)))
        scale(pop * (1 - 0.6f * leave), c) {
            clipRect(top = 0f, bottom = c.y - high / 2 + high * reach * 1.02f) {
                drawPath(bolt, Palette.accent, alpha = 0.35f * shown, style = Stroke(unit * 2.6f, join = StrokeJoin.Round))
                drawPath(bolt, Brush.verticalGradient(listOf(Color(0xFFFFE9A8), Palette.accent, Palette.accentBottom), c.y - high / 2, c.y + high / 2), alpha = shown)
                drawPath(bolt, Color(0xFFFFF3D0), alpha = 0.9f * shown, style = Stroke(unit * 0.55f, join = StrokeJoin.Round))
                drawPath(bolt, Color.White, alpha = 0.9f * (1 - part(t, HIT, HIT + 0.3f)) * shown)
            }
        }
    }
}
