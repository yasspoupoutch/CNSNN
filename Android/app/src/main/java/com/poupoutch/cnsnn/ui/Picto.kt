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
enum class Picto { DUEL, TOURNAMENT, RANKING, PLAY, STATS, FRIENDS, PROFILE, SHARE, STREAK, CLASSIC, SPRINT, SURVIVAL, DUO, GIFT, DEFI }

enum class PictoRole { TINT, GOLD, FAINT }

class PictoStroke(val role: PictoRole, val closed: Boolean, val points: FloatArray)

@Composable
fun PictoIcon(picto: Picto, tint: Color, size: Dp = 22.dp, modifier: Modifier = Modifier, gold: Color = Palette.accent) {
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
                PictoRole.GOLD -> gold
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
        PictoStroke(PictoRole.TINT, false, floatArrayOf(3.5f, 6f, 9.9f, 6f, 10f, 6.3f, 10f, 12.7f, 9.9f, 13f, 3.5f, 13f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(3.5f, 19f, 9.9f, 19f, 10f, 19.3f, 10f, 25.7f, 9.9f, 26f, 3.5f, 26f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(10f, 9.5f, 15.95f, 9.5f, 16f, 9.85f, 16f, 22.15f, 15.95f, 22.5f, 10f, 22.5f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(16f, 16f, 28f, 16f))
    )
    Picto.RANKING -> listOf(
        PictoStroke(PictoRole.TINT, false, floatArrayOf(4f, 26f, 28f, 26f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(6.5f, 26f, 6.5f, 18f, 12.5f, 18f, 12.5f, 26f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(12.5f, 26f, 12.5f, 13.28f, 12.62f, 13f, 19.38f, 13f, 19.5f, 13.28f, 19.5f, 26f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(19.5f, 26f, 19.53f, 20.5f, 25.47f, 20.5f, 25.5f, 26f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(13.5f, 8f, 18.5f, 8f))
    )
    Picto.PLAY -> listOf(
        PictoStroke(PictoRole.TINT, true, floatArrayOf(28f, 16f, 27.98f, 16.76f, 27.77f, 18.32f, 27.59f, 19.12f, 27.2f, 20.31f, 26.72f, 21.39f, 26.13f, 22.43f, 25.43f, 23.42f, 24.63f, 24.34f, 23.74f, 25.17f, 22.77f, 25.91f, 21.74f, 26.54f, 20.68f, 27.05f, 19.91f, 27.34f, 18.72f, 27.69f, 17.54f, 27.9f, 16f, 28f, 15.24f, 27.98f, 13.68f, 27.77f, 12.88f, 27.59f, 11.69f, 27.2f, 10.61f, 26.72f, 9.57f, 26.13f, 8.58f, 25.43f, 7.66f, 24.63f, 6.83f, 23.74f, 6.09f, 22.77f, 5.46f, 21.74f, 4.95f, 20.68f, 4.66f, 19.91f, 4.31f, 18.72f, 4.1f, 17.54f, 4f, 16f, 4.02f, 15.24f, 4.23f, 13.68f, 4.41f, 12.88f, 4.8f, 11.69f, 5.28f, 10.61f, 5.87f, 9.57f, 6.57f, 8.58f, 7.37f, 7.66f, 8.26f, 6.83f, 9.23f, 6.09f, 10.26f, 5.46f, 11.32f, 4.95f, 12.09f, 4.66f, 13.28f, 4.31f, 14.46f, 4.1f, 16f, 4f, 16.76f, 4.02f, 18.32f, 4.23f, 19.12f, 4.41f, 20.31f, 4.8f, 21.39f, 5.28f, 22.43f, 5.87f, 23.42f, 6.57f, 24.34f, 7.37f, 25.17f, 8.26f, 25.91f, 9.23f, 26.54f, 10.26f, 27.05f, 11.32f, 27.34f, 12.09f, 27.69f, 13.28f, 27.9f, 14.46f, 28f, 16f)),
        PictoStroke(PictoRole.GOLD, true, floatArrayOf(13.5f, 11f, 20.73f, 15.82f, 20.95f, 16.04f, 13.72f, 20.85f, 13.5f, 20.87f, 13.5f, 11f))
    )
    Picto.STATS -> listOf(
        PictoStroke(PictoRole.TINT, false, floatArrayOf(8f, 22f, 8f, 15f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(14f, 22f, 14f, 9f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(20f, 22f, 20f, 12.5f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(26f, 22f, 26f, 17f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(5f, 26.5f, 29f, 26.5f))
    )
    Picto.FRIENDS -> listOf(
        PictoStroke(PictoRole.TINT, true, floatArrayOf(13.4f, 11f, 13.32f, 11.75f, 13.05f, 12.51f, 12.84f, 12.87f, 12.29f, 13.51f, 11.96f, 13.78f, 11.23f, 14.17f, 10.46f, 14.37f, 10.09f, 14.4f, 9.35f, 14.34f, 8.58f, 14.09f, 8.22f, 13.9f, 7.56f, 13.37f, 7.05f, 12.69f, 6.87f, 12.32f, 6.73f, 11.94f, 6.6f, 11.18f, 6.65f, 10.44f, 6.87f, 9.68f, 7.05f, 9.31f, 7.56f, 8.63f, 8.22f, 8.1f, 8.58f, 7.91f, 9.35f, 7.66f, 10.09f, 7.6f, 10.46f, 7.63f, 11.23f, 7.83f, 11.96f, 8.22f, 12.29f, 8.49f, 12.84f, 9.13f, 13.05f, 9.49f, 13.32f, 10.25f, 13.4f, 11f)),
        PictoStroke(PictoRole.TINT, true, floatArrayOf(25.4f, 11f, 25.32f, 11.75f, 25.05f, 12.51f, 24.84f, 12.87f, 24.29f, 13.51f, 23.96f, 13.78f, 23.23f, 14.17f, 22.46f, 14.37f, 22.09f, 14.4f, 21.35f, 14.34f, 20.58f, 14.09f, 20.22f, 13.9f, 19.56f, 13.37f, 19.05f, 12.69f, 18.87f, 12.32f, 18.73f, 11.94f, 18.6f, 11.18f, 18.65f, 10.44f, 18.87f, 9.68f, 19.05f, 9.31f, 19.56f, 8.63f, 20.22f, 8.1f, 20.58f, 7.91f, 21.35f, 7.66f, 22.09f, 7.6f, 22.46f, 7.63f, 23.23f, 7.83f, 23.96f, 8.22f, 24.29f, 8.49f, 24.84f, 9.13f, 25.05f, 9.49f, 25.32f, 10.25f, 25.4f, 11f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(4f, 25f, 4.42f, 23.47f, 5.01f, 22f, 5.58f, 20.96f, 6.28f, 20f, 7.12f, 19.15f, 7.75f, 18.68f, 8.1f, 18.49f, 8.83f, 18.18f, 9.21f, 18.08f, 10f, 18f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(28f, 25f, 27.58f, 23.47f, 26.99f, 22f, 26.42f, 20.96f, 25.72f, 20f, 24.88f, 19.15f, 24.25f, 18.68f, 23.9f, 18.49f, 23.17f, 18.18f, 22.79f, 18.08f, 22f, 18f)),
        PictoStroke(PictoRole.GOLD, true, floatArrayOf(16f, 25.5f, 15.03f, 24.81f, 13.86f, 23.76f, 13.12f, 22.83f, 12.76f, 22.13f, 12.65f, 21.75f, 12.6f, 21.36f, 12.62f, 20.96f, 12.72f, 20.58f, 12.89f, 20.23f, 13.15f, 19.93f, 13.46f, 19.69f, 13.82f, 19.52f, 14.2f, 19.43f, 14.59f, 19.43f, 14.98f, 19.52f, 15.34f, 19.69f, 15.65f, 19.93f, 15.9f, 20.23f, 16.1f, 20.23f, 16.35f, 19.93f, 16.66f, 19.69f, 17.02f, 19.52f, 17.41f, 19.43f, 17.8f, 19.43f, 18.18f, 19.52f, 18.54f, 19.69f, 18.85f, 19.93f, 19.11f, 20.23f, 19.28f, 20.58f, 19.38f, 20.96f, 19.4f, 21.36f, 19.35f, 21.75f, 19.24f, 22.13f, 18.88f, 22.83f, 18.14f, 23.76f, 17.57f, 24.31f, 16.97f, 24.81f, 16f, 25.5f))
    )
    Picto.PROFILE -> listOf(
        PictoStroke(PictoRole.TINT, true, floatArrayOf(20.8f, 11f, 20.79f, 11.37f, 20.66f, 12.14f, 20.4f, 12.91f, 20f, 13.65f, 19.47f, 14.32f, 18.82f, 14.88f, 18.1f, 15.32f, 16.95f, 15.71f, 16.18f, 15.8f, 15.05f, 15.71f, 14.28f, 15.48f, 13.53f, 15.12f, 12.84f, 14.61f, 12.53f, 14.32f, 12f, 13.65f, 11.6f, 12.91f, 11.34f, 12.14f, 11.21f, 11.37f, 11.2f, 11f, 11.21f, 10.63f, 11.34f, 9.86f, 11.6f, 9.09f, 12f, 8.35f, 12.53f, 7.68f, 13.18f, 7.12f, 13.9f, 6.68f, 15.05f, 6.29f, 15.82f, 6.2f, 16.95f, 6.29f, 17.72f, 6.52f, 18.47f, 6.88f, 19.16f, 7.39f, 19.47f, 7.68f, 20f, 8.35f, 20.4f, 9.09f, 20.66f, 9.86f, 20.79f, 10.63f, 20.8f, 11f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(7.5f, 24f, 7.97f, 22.5f, 8.28f, 21.78f, 8.66f, 21.08f, 9.1f, 20.43f, 9.6f, 19.82f, 10.46f, 19.02f, 11.45f, 18.37f, 12.16f, 18.02f, 12.89f, 17.75f, 13.65f, 17.54f, 14.43f, 17.41f, 16f, 17.3f, 17.57f, 17.41f, 18.35f, 17.54f, 19.11f, 17.75f, 19.84f, 18.02f, 20.55f, 18.37f, 21.54f, 19.02f, 22.4f, 19.82f, 22.9f, 20.43f, 23.34f, 21.08f, 23.72f, 21.78f, 24.03f, 22.5f, 24.5f, 24f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(12.5f, 28.5f, 19.5f, 28.5f))
    )
    Picto.SHARE -> listOf(
        PictoStroke(PictoRole.TINT, false, floatArrayOf(11f, 13f, 8.61f, 13.03f, 8.23f, 13.12f, 7.86f, 13.27f, 7.52f, 13.48f, 7.22f, 13.74f, 6.97f, 14.05f, 6.76f, 14.39f, 6.61f, 14.76f, 6.53f, 15.14f, 6.5f, 15.54f, 6.53f, 25.88f, 6.62f, 26.27f, 6.77f, 26.64f, 6.98f, 26.98f, 7.24f, 27.28f, 7.88f, 27.74f, 8.25f, 27.89f, 9.04f, 28f, 22.96f, 28f, 23.75f, 27.89f, 24.12f, 27.74f, 24.76f, 27.28f, 25.02f, 26.98f, 25.23f, 26.64f, 25.38f, 26.27f, 25.5f, 25.49f, 25.5f, 15.54f, 25.39f, 14.76f, 25.24f, 14.39f, 24.78f, 13.74f, 24.48f, 13.48f, 24.14f, 13.27f, 23.77f, 13.12f, 23.39f, 13.03f, 22.99f, 13f, 21f, 13f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(16f, 19f, 16f, 4f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(11.5f, 8.5f, 16f, 4f, 20.5f, 8.5f))
    )
    Picto.STREAK -> listOf(
        PictoStroke(PictoRole.TINT, true, floatArrayOf(16f, 3.5f, 16.2f, 4.27f, 16.48f, 5.02f, 17.25f, 6.42f, 18.19f, 7.71f, 20.7f, 10.81f, 21.15f, 11.46f, 21.76f, 12.49f, 22.27f, 13.58f, 22.65f, 14.71f, 22.89f, 15.88f, 23f, 17.47f, 22.96f, 18.27f, 22.83f, 19.06f, 22.46f, 20.2f, 21.91f, 21.26f, 21.18f, 22.21f, 20.31f, 23.02f, 19.65f, 23.47f, 18.95f, 23.85f, 17.82f, 24.26f, 17.04f, 24.42f, 16.25f, 24.5f, 15.05f, 24.44f, 14.27f, 24.28f, 13.51f, 24.04f, 12.43f, 23.52f, 11.77f, 23.08f, 11.17f, 22.56f, 10.37f, 21.67f, 9.94f, 21f, 9.58f, 20.29f, 9.3f, 19.54f, 9.11f, 18.76f, 9f, 17.57f, 9.05f, 16.38f, 9.24f, 15.2f, 9.71f, 13.67f, 10.4f, 12.23f, 12.01f, 9.52f, 12.28f, 10.27f, 12.62f, 10.99f, 13.07f, 11.65f, 13.36f, 11.92f, 13.73f, 12.08f, 14.12f, 12.07f, 14.49f, 11.92f, 14.81f, 11.68f, 15.06f, 11.38f, 15.31f, 10.62f, 15.44f, 9.83f, 15.55f, 5.85f, 15.7f, 4.66f, 16f, 3.5f)),
        PictoStroke(PictoRole.GOLD, true, floatArrayOf(16f, 16f, 16.45f, 16.65f, 18.02f, 18.4f, 18.48f, 19.03f, 18.83f, 19.74f, 18.94f, 20.11f, 18.99f, 20.5f, 18.94f, 21.28f, 18.84f, 21.66f, 18.5f, 22.37f, 18.26f, 22.68f, 17.98f, 22.96f, 17.33f, 23.39f, 16.59f, 23.64f, 16.2f, 23.69f, 15.41f, 23.64f, 15.04f, 23.54f, 14.67f, 23.39f, 14.02f, 22.96f, 13.5f, 22.37f, 13.31f, 22.03f, 13.16f, 21.66f, 13.01f, 20.89f, 13.06f, 20.11f, 13.32f, 19.37f, 13.52f, 19.03f, 13.98f, 18.4f, 15.55f, 16.65f, 16f, 16f))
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
    // The Mot d'or's gift (notes/mot-dor/emplacement-C-cadeau.png): the box, its gold ribbon and bow.
    Picto.GIFT -> listOf(
        PictoStroke(PictoRole.TINT, true, floatArrayOf(6f, 14f, 26f, 14f, 26f, 27f, 6f, 27f)),
        PictoStroke(PictoRole.TINT, true, floatArrayOf(4.5f, 9.5f, 27.5f, 9.5f, 27.5f, 14f, 4.5f, 14f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(16f, 9.5f, 16f, 27f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(16f, 9.5f, 13.5f, 6.5f, 11.5f, 5f, 9.8f, 5.6f, 9.6f, 7.4f, 11.5f, 8.8f, 16f, 9.5f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(16f, 9.5f, 18.5f, 6.5f, 20.5f, 5f, 22.2f, 5.6f, 22.4f, 7.4f, 20.5f, 8.8f, 16f, 9.5f)),
    )
    // Défi du jour (1.7, option A of notes/defi-onglet/picto-defi.png): a calendar, the CONSONNE "_" in gold.
    Picto.DEFI -> listOf(
        PictoStroke(PictoRole.TINT, true, floatArrayOf(22.5f, 7.0f, 23.54f, 7.14f, 24.5f, 7.54f, 25.33f, 8.17f, 25.96f, 9.0f, 26.36f, 9.96f, 26.5f, 11.0f, 26.5f, 23.5f, 26.36f, 24.54f, 25.96f, 25.5f, 25.33f, 26.33f, 24.5f, 26.96f, 23.54f, 27.36f, 22.5f, 27.5f, 9.5f, 27.5f, 8.46f, 27.36f, 7.5f, 26.96f, 6.67f, 26.33f, 6.04f, 25.5f, 5.64f, 24.54f, 5.5f, 23.5f, 5.5f, 11.0f, 5.64f, 9.96f, 6.04f, 9.0f, 6.67f, 8.17f, 7.5f, 7.54f, 8.46f, 7.14f, 9.5f, 7.0f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(11.5f, 4.0f, 11.5f, 9.5f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(20.5f, 4.0f, 20.5f, 9.5f)),
        PictoStroke(PictoRole.TINT, false, floatArrayOf(5.5f, 13.5f, 26.5f, 13.5f)),
        PictoStroke(PictoRole.GOLD, false, floatArrayOf(12.0f, 21.0f, 20.0f, 21.0f)),
    )
}
