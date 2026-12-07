package com.poupoutch.cnsnn.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.core.WordEngine
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private val metal = listOf(Color(0xFFB07A22), Color(0xFFFFC65B), Color(0xFFFFE7A6), Color(0xFFE9A93C), Color(0xFFFFD27A), Color(0xFFA8721E))
private const val STAR_EVERY_MS = 380L
private const val STAR_LIFE_MS = 900L

/**
 * The Mot d'or consonants in real gold (notes/mot-dor/scintillement, Yasin's pick B « Étincelles »): metal gold letters
 * with a glow that follows their shape (no box behind) and small four-point stars that light up one after another
 * ON the letters. Still (gold + glow only) when animations are off. Same as iOS
 * GoldShimmerLetters.
 */
@Composable
fun GoldShimmerLetters(text: String, size: Int, modifier: Modifier = Modifier) {
    val lines = remember(text) { WordEngine.lines(text) }
    val shown = lines.joinToString("\n")
    val start = if (lines.size > 1) minOf(size, 50) else size
    val reduceMotion = rememberReduceMotion()
    val density = LocalDensity.current.density
    var time by remember { mutableLongStateOf(0L) }
    var points by remember(shown) { mutableStateOf(emptyList<Offset>()) }
    LaunchedEffect(reduceMotion) { if (!reduceMotion) while (true) withFrameMillis { time = it } }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val spacing = 3.sp
        val fitted = fitToWidth(shown, Type.serif(start).copy(letterSpacing = spacing), constraints.maxWidth)
        val scale = fitted / 88f
        Text(shown,
            Modifier
                .drawWithContent {
                    drawContent()
                    if (reduceMotion || points.isEmpty()) return@drawWithContent
                    val current = time / STAR_EVERY_MS
                    for (slot in (current - 2)..current) {
                        val age = time - slot * STAR_EVERY_MS
                        if (age < 0 || age >= STAR_LIFE_MS) continue
                        val k = age.toFloat() / STAR_LIFE_MS
                        val a = sin(k * PI).toFloat()
                        var h = (slot * -0x61c8864680b583ebL)
                        h = h xor (h ushr 31)
                        val p = points[((h ushr 1) % points.size).toInt()]
                        val r = scale * (7 + ((h ushr 8) and 0x7fff) % 7) * a * density
                        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF0C8).copy(alpha = 0.9f * a), Color.Transparent), p, max(1f, r * 1.6f)), r * 1.6f, p)
                        val rot = ((h ushr 16) and 0x7fff) % 100 / 100f + k * 1.2f
                        val star = Path()
                        for (i in 0 until 8) {
                            val ang = rot + i * PI / 4
                            val len = if (i % 2 == 0) r else r * 0.18f
                            val x = p.x + (cos(ang) * len).toFloat()
                            val y = p.y + (sin(ang) * len).toFloat()
                            if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
                        }
                        star.close()
                        drawPath(star, Color(0xFFFFFAEA).copy(alpha = a))
                    }
                },
            style = Type.serif(fitted).copy(brush = Brush.linearGradient(metal),
                shadow = Shadow(Palette.accent.copy(alpha = 0.45f), Offset.Zero, 28f * scale * density)),
            letterSpacing = spacing, textAlign = TextAlign.Center, maxLines = lines.size, softWrap = false,
            onTextLayout = onTextLayout@{ layout ->
                if (reduceMotion) return@onTextLayout
                val path = layout.getPathForRange(0, shown.length).asAndroidPath()
                val bounds = android.graphics.RectF().also { path.computeBounds(it, true) }
                val region = android.graphics.Region().apply {
                    setPath(path, android.graphics.Region(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt() + 1, bounds.bottom.toInt() + 1))
                }
                val step = max(2, (3 * density).toInt())
                val found = ArrayList<Offset>()
                var y = bounds.top.toInt()
                while (y < bounds.bottom) {
                    var x = bounds.left.toInt()
                    while (x < bounds.right) { if (region.contains(x, y)) found.add(Offset(x.toFloat(), y.toFloat())); x += step }
                    y += step
                }
                points = found
            })
    }
}
