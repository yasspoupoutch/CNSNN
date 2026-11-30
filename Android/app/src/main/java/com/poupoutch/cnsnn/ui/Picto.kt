package com.poupoutch.cnsnn.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * CONSONNE pictograms: one round stroke on a 32-point grid, one gold detail.
 * They replace the Material icons of the game's own ideas (modes, duel, tournament), so the whole app speaks
 * with one hand. Utility icons (close, back, share) stay standard. Same points as the iOS PictoView.
 */
enum class Picto { DUEL, TOURNAMENT, CLASSIC, SPRINT, SURVIVAL, DUO }

enum class PictoRole { TINT, GOLD, FAINT }

class PictoStroke(val role: PictoRole, val closed: Boolean, val points: FloatArray)

@Composable
fun PictoIcon(picto: Picto, tint: Color, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    val strokes = remember(picto) { picto.strokes }
    Canvas(modifier.size(size)) {
        val scale = this.size.width / 32f
        for (stroke in strokes) {
            val p = stroke.points
            val path = Path().apply {
                moveTo(p[0] * scale, p[1] * scale)
                var i = 2
                while (i + 1 < p.size) { lineTo(p[i] * scale, p[i + 1] * scale); i += 2 }
                if (stroke.closed) close()
            }
            val color = when (stroke.role) {
                PictoRole.TINT -> tint
                PictoRole.GOLD -> Palette.accent
                PictoRole.FAINT -> tint.copy(alpha = 0.4f)
            }
            drawPath(path, color, style = Stroke(width = 2.7f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

val Picto.strokes: List<PictoStroke> get() = when (this) {
    Picto.DUEL -> listOf(
        PictoStroke(PictoRole.TINT, true, floatArrayOf(4.61f, 12.78f, 10.82f, 11.48f, 11.21f, 11.48f, 11.62f, 11.55f, 12.02f, 11.69f, 12.39f, 11.9f, 12.73f, 12.17f, 13.01f, 12.48f, 13.22f, 12.83f, 13.47f, 13.56f, 15.35f, 22.49f, 15.37f, 22.88f, 15.32f, 23.28f, 15.2f, 23.69f, 15.01f, 24.07f, 14.76f, 24.42f, 14.45f, 24.71f, 14.11f, 24.95f, 13.75f, 25.12f, 13.39f, 25.22f, 7.18f, 26.52f, 6.79f, 26.52f, 6.38f, 26.45f, 5.98f, 26.31f, 5.61f, 26.1f, 5.27f, 25.83f, 4.99f, 25.52f, 4.78f, 25.17f, 4.53f, 24.44f, 2.72f, 15.89f, 2.63f, 15.12f, 2.68f, 14.72f, 2.8f, 14.31f, 2.99f, 13.93f, 3.24f, 13.58f, 3.89f, 13.05f, 4.25f, 12.88f, 4.61f, 12.78f)),
        PictoStroke(PictoRole.TINT, true, floatArrayOf(21.52f, 11.53f, 27.72f, 12.87f, 28.08f, 13.03f, 28.42f, 13.26f, 28.73f, 13.55f, 28.99f, 13.89f, 29.18f, 14.27f, 29.31f, 14.68f, 29.37f, 15.08f, 29.36f, 15.47f, 29.29f, 15.85f, 27.38f, 24.77f, 27.24f, 25.13f, 27.03f, 25.48f, 26.76f, 25.8f, 26.43f, 26.08f, 25.66f, 26.44f, 25.25f, 26.51f, 24.85f, 26.52f, 24.48f, 26.47f, 18.28f, 25.13f, 17.92f, 24.97f, 17.58f, 24.74f, 17.27f, 24.45f, 17.01f, 24.11f, 16.82f, 23.73f, 16.69f, 23.32f, 16.63f, 22.92f, 16.64f, 22.53f, 16.71f, 22.15f, 18.44f, 13.99f, 18.62f, 13.23f, 18.76f, 12.87f, 18.97f, 12.52f, 19.24f, 12.2f, 19.57f, 11.92f, 19.95f, 11.71f, 20.34f, 11.56f, 20.75f, 11.49f, 21.15f, 11.48f, 21.52f, 11.53f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(16f, 3.5f, 16f, 8f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(11.5f, 5f, 13.6f, 9f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(20.5f, 5f, 18.4f, 9f))
    )
    Picto.TOURNAMENT -> listOf(
        PictoStroke(PictoRole.TINT, false, floatArrayOf(4f, 26f, 28f, 26f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(6.5f, 26f, 6.5f, 18f, 12.5f, 18f, 12.5f, 26f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(12.5f, 26f, 12.5f, 13.28f, 12.62f, 13f, 19.38f, 13f, 19.5f, 13.28f, 19.5f, 26f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(19.5f, 26f, 19.53f, 20.5f, 25.47f, 20.5f, 25.5f, 26f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(13.5f, 8f, 18.5f, 8f))
    )
    Picto.CLASSIC -> listOf(
        PictoStroke(PictoRole.TINT, false, floatArrayOf(19f, 8.5f, 17.98f, 7.88f, 16.88f, 7.41f, 15.72f, 7.12f, 14.93f, 7.02f, 13.73f, 7.02f, 12.94f, 7.12f, 11.78f, 7.42f, 10.68f, 7.88f, 9.99f, 8.28f, 9.04f, 9f, 8.21f, 9.86f, 7.51f, 10.83f, 6.96f, 11.89f, 6.58f, 13.03f, 6.38f, 14.2f, 6.34f, 15f, 6.38f, 15.8f, 6.58f, 16.97f, 6.96f, 18.11f, 7.51f, 19.17f, 8.21f, 20.14f, 9.04f, 21f, 9.99f, 21.72f, 10.68f, 22.12f, 11.78f, 22.58f, 12.94f, 22.88f, 13.73f, 22.98f, 14.93f, 22.98f, 15.72f, 22.88f, 16.88f, 22.59f, 17.98f, 22.12f, 19f, 21.5f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(22f, 24.5f, 29f, 24.5f))
    )
    Picto.SPRINT -> listOf(
        PictoStroke(PictoRole.GOLD, true, floatArrayOf(28f, 17.5f, 27.97f, 18.27f, 27.86f, 19.05f, 27.67f, 19.84f, 27.4f, 20.63f, 27.08f, 21.35f, 26.68f, 22.05f, 26.22f, 22.71f, 25.69f, 23.33f, 25.1f, 23.89f, 24.47f, 24.4f, 23.79f, 24.84f, 23.09f, 25.21f, 22.34f, 25.51f, 21.55f, 25.75f, 20.36f, 25.96f, 19.59f, 26f, 18.44f, 25.93f, 17.65f, 25.8f, 16.86f, 25.58f, 16.09f, 25.29f, 15.38f, 24.94f, 14.7f, 24.51f, 14.05f, 24.03f, 13.45f, 23.47f, 12.91f, 22.87f, 12.43f, 22.22f, 12.02f, 21.53f, 11.67f, 20.82f, 11.39f, 20.04f, 11.18f, 19.25f, 11.05f, 18.46f, 11f, 17.69f, 11.02f, 16.93f, 11.11f, 16.15f, 11.28f, 15.35f, 11.52f, 14.56f, 11.84f, 13.82f, 12.21f, 13.12f, 12.66f, 12.45f, 13.17f, 11.82f, 13.75f, 11.24f, 14.37f, 10.72f, 15.38f, 10.06f, 16.09f, 9.71f, 16.86f, 9.42f, 17.65f, 9.2f, 19.22f, 9f, 20.36f, 9.04f, 21.15f, 9.16f, 21.94f, 9.36f, 22.73f, 9.64f, 23.44f, 9.97f, 24.13f, 10.37f, 24.79f, 10.85f, 25.4f, 11.38f, 25.96f, 11.98f, 26.46f, 12.62f, 26.89f, 13.3f, 27.25f, 14f, 27.55f, 14.76f, 27.86f, 15.95f, 27.97f, 16.73f, 28f, 17.5f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(19.5f, 17.5f, 19.5f, 12.5f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(17f, 5.5f, 22f, 5.5f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(19.5f, 5.5f, 19.5f, 9f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(2.5f, 13f, 8f, 13f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(1.5f, 18f, 7.5f, 18f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(2.5f, 23f, 8.5f, 23f))
    )
    Picto.SURVIVAL -> listOf(
        PictoStroke(PictoRole.TINT, true, floatArrayOf(16f, 21f, 14.3f, 19.97f, 12.65f, 18.85f, 11.37f, 17.9f, 9.84f, 16.63f, 8.41f, 15.25f, 7.37f, 14.04f, 6.47f, 12.73f, 5.94f, 11.66f, 5.59f, 10.52f, 5.42f, 8.94f, 5.42f, 8.15f, 5.47f, 7.75f, 5.79f, 6.6f, 6.36f, 5.55f, 7.14f, 4.66f, 7.77f, 4.16f, 8.83f, 3.61f, 9.98f, 3.31f, 11.17f, 3.27f, 11.96f, 3.39f, 13.08f, 3.79f, 13.77f, 4.19f, 14.09f, 4.43f, 14.93f, 5.27f, 15.17f, 5.59f, 15.57f, 6.28f, 15.86f, 7.02f, 15.96f, 7.4f, 16.04f, 7.41f, 16.14f, 7.02f, 16.43f, 6.28f, 16.83f, 5.59f, 17.33f, 4.97f, 18.23f, 4.19f, 19.28f, 3.63f, 20.04f, 3.4f, 20.83f, 3.27f, 22.02f, 3.31f, 22.8f, 3.49f, 23.54f, 3.77f, 24.23f, 4.16f, 24.55f, 4.4f, 25.14f, 4.94f, 25.64f, 5.55f, 26.21f, 6.6f, 26.45f, 7.36f, 26.58f, 8.15f, 26.58f, 8.94f, 26.41f, 10.52f, 26.2f, 11.29f, 25.9f, 12.03f, 25.53f, 12.73f, 24.87f, 13.73f, 23.59f, 15.25f, 22.16f, 16.63f, 21.25f, 17.4f, 18.7f, 19.31f, 17.37f, 20.18f, 16f, 21f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(4f, 27.5f, 9.5f, 27.5f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(13.2f, 27.5f, 18.8f, 27.5f)),
        PictoStroke(PictoRole.FAINT, false, floatArrayOf(22.5f, 27.5f, 28f, 27.5f))
    )
    Picto.DUO -> listOf(
        PictoStroke(PictoRole.TINT, false, floatArrayOf(5f, 10f, 26f, 10f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(21.5f, 5.5f, 26f, 10f, 21.5f, 14.5f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(27f, 22f, 6f, 22f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(10.5f, 17.5f, 6f, 22f, 10.5f, 26.5f))
    )
}
