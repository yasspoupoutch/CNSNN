package com.poupoutch.cnsnn.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.poupoutch.cnsnn.core.Format
import com.poupoutch.cnsnn.core.Progression
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

// 1.7.2 (Yasin 27 Dec, mockup B "Les mots arrivent", notes/paliers-mots/index.html): a word milestone, every mode
// counted. The player's own words, in consonants, fly to the middle on the sound's marimba notes, the counter climbs
// with each arrival, then the number bursts in gold (ring, sparks, vowel rain) and the 1.7.1 texts come. The badge
// keeps its coin and beam: here only the number shines. iPhone: MilestoneRevealView in App/Views/ProgressionViews.swift.

/** Words shown when the player has fewer of their own (Sprint and Survie words are not kept). */
internal val milestoneFallbackWords = listOf(
    "CHT", "LPN", "MSN", "PLG", "TRTR", "BLN", "FRMG", "CHVL", "PMM", "CRCDL", "STL", "JRDN", "SRS", "LVR", "BTX", "PPLN",
    "MNTGN", "FLR", "NG", "VN", "TMT", "CHCLT", "RBR", "PSSN", "CLBR", "DRGN", "CRB", "SL", "PN", "BLLN", "GTX", "CRSSNT",
)

private class FlyingWord(val text: String, val arrive: Float, val flight: Float, val from: Offset, val bend: Float, val turn: Float)
private class Spark(val angle: Float, val speed: Float, val radius: Float, val gold: Boolean, val letter: Int)
private class Drop(val letter: Int, val x: Float, val delay: Float, val speed: Float, val turn: Float, val size: Float)

private fun clamp01(x: Float) = min(1f, max(0f, x))

@Composable
fun MilestoneReveal(words: Int, ownWords: List<String>, close: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val reduceMotion = rememberReduceMotion()
    val hit = DuelSound.MILESTONE_HIT
    val textAt = DuelSound.MILESTONE_TEXT
    val ticks = DuelSound.MILESTONE_TICKS
    val previous = Progression.milestones.lastOrNull { it < words } ?: 0
    // The time, read only while drawing (and by the text's layer): one redraw per frame, no recomposition.
    val t = remember(words) { mutableFloatStateOf(if (reduceMotion) textAt + 1f else 0f) }
    val random = remember(words) { Random(words) }
    // 1 word on each of the first 4 notes, 2 on the next 4, then 3, then 4: 32 words, the last waves the densest.
    val flying = remember(words) {
        val pool = (ownWords + milestoneFallbackWords).distinct()
        var n = 0
        ticks.flatMapIndexed { k, at ->
            List(1 + k / 4) {
                FlyingWord(pool[n++ % pool.size], at, 0.7f + random.nextFloat() * 0.25f,
                    Offset(cos(random.nextFloat() * 2 * PI.toFloat()), sin(random.nextFloat() * 2 * PI.toFloat())),
                    if (random.nextBoolean()) 1.2f else -1.2f, (random.nextFloat() - 0.5f) * 0.6f * 57.3f)
            }
        }
    }
    val sparks = remember(words) { List(46) { Spark(random.nextFloat() * 2 * PI.toFloat(), 120f + random.nextFloat() * 260f, 1.5f + random.nextFloat() * 2.5f, random.nextBoolean(), if (random.nextFloat() < 0.35f) it % 6 else -1) } }
    val rain = remember(words) { List(44) { Drop(it % 5, random.nextFloat(), random.nextFloat() * 0.7f, 0.55f + random.nextFloat() * 0.5f, (random.nextFloat() - 0.5f) * 340f, 0.6f + random.nextFloat() * 0.8f) } }
    val measurer = rememberTextMeasurer()
    val numberSize = if (words >= 1000) 96 else 120
    val gold = Brush.verticalGradient(listOf(Palette.accentTop, Palette.accentBottom))
    // Everything measured once, before the first frame (measuring while moving made frames jerky, VowelRain 6 Dec).
    val counts = remember(words) {
        val total = flying.size
        (0..total).map { arrived -> previous + ((words - previous) * arrived * 0.98f / total).toInt() }.distinct()
            .associateWith { measurer.measure(Format.number(it), Type.serif(numberSize).copy(color = Palette.foreground)) }
    }
    val final = remember(words) { measurer.measure(Format.number(words), Type.serif(numberSize).copy(brush = gold)) }
    val wordStyle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
    val wordLayouts = remember(words) { flying.map { it.text }.distinct().associateWith { measurer.measure(it, wordStyle) } }
    val letters = remember(words) { flying.take(6).map { measurer.measure(it.text.take(1), TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Palette.foreground)) } }
    val vowels = remember { "AEIOU".map { measurer.measure(it.toString(), Type.serif(36).copy(color = Palette.accent)) } }

    LaunchedEffect(words) {
        if (reduceMotion) { haptics.success(); return@LaunchedEffect }
        val player = if (isTesting()) null else DuelSound.milestonePlayer(context)
        try {
            player?.start()
            val start = withFrameNanos { it }
            var offset = 0f
            var hapticDone = false
            // The sound's clock while it plays (each wave lands on its note, the burst on the hit), the frame clock otherwise.
            while (t.floatValue < hit + 4.5f) {
                val frame = withFrameNanos { it }
                val clock = (frame - start) / 1e9f
                val pos = player?.let { p -> runCatching { if (p.isPlaying) p.currentPosition / 1000f else null }.getOrNull() }
                if (pos != null && pos > 0f) offset = pos - clock
                t.floatValue = max(t.floatValue, clock + offset)
                if (!hapticDone && t.floatValue >= hit) { hapticDone = true; haptics.success() }
            }
        } finally { player?.release() }
    }

    Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF08080C).copy(alpha = 0.92f)).testTag("milestone.moment")
            // A tap skips to the end (the texts and "Continuer").
            .clickable(remember { MutableInteractionSource() }, null) { if (t.floatValue < textAt) t.floatValue = textAt + 0.6f }) {
            val h = constraints.maxHeight.toFloat()
            val density = LocalDensity.current
            Canvas(Modifier.fillMaxSize()) {
                val now = t.floatValue
                val u = now - hit
                val center = Offset(size.width / 2f, size.height * 0.4f)
                val reach = max(size.width, size.height) * 0.62f
                // 1. The words fly in, on a curve, shrink and turn gold as they land; each arrival moves the counter.
                var arrived = 0
                for (w in flying) {
                    val k = (now - (w.arrive - w.flight)) / w.flight
                    if (k >= 1f) { arrived++; continue }
                    if (k < 0f) continue
                    val e = k * k * (3 - 2 * k)
                    val a = 1 - e
                    val from = Offset(center.x + w.from.x * reach * 0.75f, center.y + w.from.y * reach)
                    val bend = Offset(center.x + cos(atan(w.from) + w.bend) * size.width * 0.35f, center.y + sin(atan(w.from) + w.bend) * size.height * 0.25f)
                    val p = from * (a * a) + bend * (2 * a * e) + center * (e * e)
                    val layout = wordLayouts.getValue(w.text)
                    val alpha = min(1f, k * 5) * (if (k > 0.85f) (1 - k) / 0.15f else 1f)
                    translate(p.x, p.y) {
                        rotate(w.turn * (1 - e), Offset.Zero) {
                            scale(1.15f - 0.7f * e, Offset.Zero) {
                                drawText(layout, color = if (k > 0.6f) Palette.accent else Palette.foreground,
                                    topLeft = Offset(-layout.size.width / 2f, -layout.size.height / 2f), alpha = clamp01(alpha))
                            }
                        }
                    }
                }
                val pulse = ticks.maxOf { at -> val x = (now - at) / 0.2f; if (x in 0f..1f) 1 - x else 0f }
                if (u < 0) glow(center, (90 + pulse * 40 + arrived * 1.2f) * density.density, 0.08f + pulse * 0.25f)
                // 2. The burst on the hit: light, ring, sparks (some are the words' first letters), vowels raining.
                if (u > 0) burst(center, u, sparks, letters, rain, vowels, density.density)
                // 3. The number: white and growing while it counts, gold with a bounce from the hit.
                val layout: TextLayoutResult
                val grow: Float
                if (u < 0) {
                    val value = previous + ((words - previous) * arrived * 0.98f / flying.size).toInt()
                    layout = counts[value] ?: counts.values.last()
                    grow = 0.55f + 0.3f * arrived / flying.size + pulse * 0.06f
                } else {
                    layout = final
                    grow = 1f + 0.3f * exp(-u * 7) * cos(u * 16)
                }
                scale(grow, center) {
                    drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f), alpha = clamp01(now / 0.2f))
                }
            }
            // 4. The 1.7.1 texts and "Continuer", under the number.
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).offset(y = with(density) { (h * 0.58f).toDp() })
                .graphicsLayer { val k = clamp01((t.floatValue - textAt) / 0.5f); alpha = k; translationY = 10.dp.toPx() * (1 - k) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${Format.number(words)} mots trouvés", fontSize = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                Text(Progression.nextMilestone(words)?.let { "Prochain palier : ${Format.number(it)} mots" } ?: "Le dernier palier !",
                    fontSize = 14.sp, color = Palette.secondary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                PrimaryButton("Continuer", Modifier.widthIn(max = 280.dp).testTag("moment.close")) {
                    if (t.floatValue >= textAt) { haptics.selection(); close() } else t.floatValue = textAt + 0.6f
                }
            }
        }
    }
}

private fun atan(v: Offset): Float = kotlin.math.atan2(v.y, v.x)

private fun DrawScope.glow(at: Offset, radius: Float, alpha: Float) {
    if (alpha <= 0f || radius <= 0f) return
    drawCircle(Brush.radialGradient(listOf(Palette.accent.copy(alpha = min(1f, alpha)), Palette.accent.copy(alpha = 0f)), at, radius), radius, at)
}

private fun DrawScope.burst(center: Offset, u: Float, sparks: List<Spark>, letters: List<TextLayoutResult>, rain: List<Drop>,
                            vowels: List<TextLayoutResult>, dp: Float) {
    if (u < 0.5f) glow(center, size.width * 0.6f, 0.45f * (1 - u / 0.5f))
    if (u < 1.1f) {
        val k = u / 1.1f
        drawCircle(Palette.accentTop.copy(alpha = 0.9f * (1 - k)), 40 * dp + u * size.width * 0.55f, center, style = Stroke(width = (3 * (1 - k) + 0.5f) * dp))
    }
    val k = u / 1.3f
    if (k in 0f..1f) for (s in sparks) {
        val d = s.speed * dp * (1 - (1 - k).pow(3))
        val p = Offset(center.x + cos(s.angle) * d, center.y + sin(s.angle) * d + 60 * dp * k * k)
        if (s.letter >= 0 && s.letter < letters.size) {
            val l = letters[s.letter]
            drawText(l, topLeft = Offset(p.x - l.size.width / 2f, p.y - l.size.height / 2f), alpha = 1 - k)
        } else drawCircle(if (s.gold) Palette.accent else Palette.foreground, s.radius * dp, p, alpha = 1 - k)
    }
    for (r in rain) {
        val f = u - r.delay
        if (f <= 0f) continue
        val y = -30 * dp + f * r.speed * size.height
        if (y > size.height + 30 * dp) continue
        val fade = min(1f, f * 4) * (if (y > size.height * 0.8f) max(0f, 1 - (y - size.height * 0.8f) / (size.height * 0.2f)) else 1f)
        val l = vowels[r.letter]
        translate(r.x * size.width, y) {
            rotate(r.turn * f, Offset.Zero) {
                scale(r.size, Offset.Zero) { drawText(l, topLeft = Offset(-l.size.width / 2f, -l.size.height / 2f), alpha = fade) }
            }
        }
    }
}
