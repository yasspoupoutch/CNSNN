package com.poupoutch.cnsnn.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.poupoutch.cnsnn.core.DailyBadge
import kotlinx.coroutines.launch
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

// 1.7.2 (Yasin 26 Dec: "on avait choisi une animation bcp plus éclatante !"): the badge moment as approved on 13 Dec
// (notes/modes-a-debloquer/bronze-complet.html): white flash, full-screen beam in the badge's metal with streaks while
// the coin rises and spins, flash on the sound's hit, the beam opens into a dark world (ray, halo, rising dust, a light
// ring), the name; then "Vos badges": the ladder rises, the gauge on the side climbs to the new badge, which lights,
// the ladder runs up to Légende and back. iPhone: DailyBadgeRevealView (BadgeReveal.swift).

/** The light of each metal (Bronze, Argent, Or, Platine, Diamant, Légende), taken from the coins' rims. */
internal fun badgeMetal(level: Int): Color = when ((level.coerceIn(1, DailyBadge.tiers.size) - 1) / 3) {
    0 -> Color(0xFFE8A070)
    1 -> Color(0xFFD4DDE6)
    2 -> Color(0xFFF7C24B)
    3 -> Color(0xFFBFE6EA)
    4 -> Color(0xFFA8D8FF)
    else -> Color(0xFFF0C878)
}

private fun clamp01(x: Float) = x.coerceIn(0f, 1f)
private fun easeOut(x: Float) = 1f - (1f - clamp01(x)).pow(3)
private fun easeInOut(x: Float): Float { val v = clamp01(x); return if (v < 0.5f) 4 * v * v * v else 1f - (-2 * v + 2).pow(3) / 2 }
private fun mix(a: Color, b: Color, k: Float) = Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k, 1f)

private class Streak(val x: Float, val length: Float, val speed: Float, val phase: Float, val alpha: Float)
private class Mote(val x: Float, val speed: Float, val phase: Float)

@Composable
fun DailyBadgeReveal(level: Int, close: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val reduceMotion = rememberReduceMotion()
    val hit = DuelSound.DAILY_BADGE_HIT
    val metal = badgeMetal(level)
    var t by remember(level) { mutableFloatStateOf(if (reduceMotion) hit + 3f else 0f) }
    var ladder by remember { mutableStateOf(false) }
    var allBadges by remember { mutableStateOf(false) }
    val finger = remember(level) { Animatable(0f) }
    val streaks = remember { List(26) { Streak(Math.random().toFloat(), 0.08f + Math.random().toFloat() * 0.18f, 1.2f + Math.random().toFloat() * 1.2f, Math.random().toFloat(), 0.35f + Math.random().toFloat() * 0.65f) } }
    val motes = remember { List(40) { Mote(0.15f + Math.random().toFloat() * 0.7f, 0.03f + Math.random().toFloat() * 0.05f, Math.random().toFloat()) } }
    LaunchedEffect(level) {
        if (reduceMotion) return@LaunchedEffect
        val player = if (isTesting()) null else DuelSound.badgePlayer(context)
        try {
            player?.start()
            val start = withFrameNanos { it }
            var hapticDone = false
            var offset = 0f
            // The sound's clock when it plays (the hit lands on the sound's hit), the frame clock otherwise.
            while (true) {
                val frame = withFrameNanos { it }
                val clock = (frame - start) / 1e9f
                val pos = player?.let { p -> runCatching { if (p.isPlaying) p.currentPosition / 1000f else null }.getOrNull() }
                if (pos != null && pos > 0f) offset = pos - clock
                t = clock + offset
                if (!hapticDone && t >= hit) { hapticDone = true; haptics.success() }
                if (t > hit + 30f) break
            }
        } finally { player?.release() }
    }
    Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF070608)).testTag("badge.moment")) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            val density = LocalDensity.current
            val dp = density.density
            val coinY = h * 0.36f
            val b = easeInOut((t - hit - 0.1f) / 0.9f)
            // 1. The beam, full screen, with its streaks (until the hit), then it widens and fades.
            val beamAlpha = if (t < hit) 1f else clamp01(1f - (t - hit - 0.05f) / 0.6f)
            if (beamAlpha > 0f) {
                val deep = mix(Color(0xFF120703), metal, 0.28f)
                val mid = mix(Color(0xFF120703), metal, 0.72f)
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = beamAlpha; scaleX = 1f + b * 2.5f }.background(Brush.horizontalGradient(
                    0f to Color(0xFF0C0604), 0.22f to deep, 0.38f to mid, 0.46f to metal, 0.5f to mix(metal, Color.White, 0.85f),
                    0.54f to metal, 0.62f to mid, 0.78f to deep, 1f to Color(0xFF0C0604))))
                Canvas(Modifier.fillMaxSize().alpha(beamAlpha)) {
                    for (s in streaks) {
                        val len = s.length * h
                        val y = ((t * s.speed + s.phase) % 1.3f - 0.3f) * h
                        drawLine(Brush.verticalGradient(listOf(Color(0x00FFF0E1), Color(0xE6FFF0E1), Color(0x00FFF0E1)), y, y + len),
                            Offset(s.x * w, y), Offset(s.x * w, y + len), strokeWidth = 2f * dp, alpha = s.alpha)
                    }
                }
            }
            // 2. After the hit: the world (dark, the ray behind the coin, a halo, gold dust rising) and the light ring.
            val world = clamp01((t - hit - 0.05f) / 0.6f)
            if (world > 0f) {
                Box(Modifier.fillMaxSize().alpha(world).background(Brush.radialGradient(
                    listOf(mix(Color.Black, metal, 0.26f), mix(Color.Black, metal, 0.1f), Color(0xFF070403)), Offset(w / 2, coinY), max(w, h) * 0.62f)))
                Canvas(Modifier.fillMaxSize().alpha(world)) {
                    val rw = 120f * dp
                    drawRect(Brush.horizontalGradient(listOf(metal.copy(alpha = 0f), metal.copy(alpha = 0.16f), mix(metal, Color.White, 0.7f).copy(alpha = 0.36f),
                        metal.copy(alpha = 0.16f), metal.copy(alpha = 0f)), w / 2 - rw / 2, w / 2 + rw / 2), Offset(w / 2 - rw / 2, 0f), androidx.compose.ui.geometry.Size(rw, h))
                    val r = 190f * dp * (1f + 0.05f * sin(t * 2.2f))
                    drawCircle(Brush.radialGradient(listOf(metal.copy(alpha = 0.3f), metal.copy(alpha = 0f)), Offset(w / 2, coinY), r), r, Offset(w / 2, coinY))
                    for (m in motes) {
                        val y = h - ((t * m.speed + m.phase) % 1f) * h
                        val x = m.x * w + sin(t * 0.8f + m.phase * 10f) * 6f * dp
                        val a = 0.3f + 0.7f * max(0f, sin(t * 2f + m.phase * 10f))
                        drawCircle(metal.copy(alpha = 0.35f * a), 4f * dp, Offset(x, y))
                        drawCircle(mix(metal, Color.White, 0.6f).copy(alpha = a), 1.3f * dp, Offset(x, y))
                    }
                }
            }
            if (t > hit + 0.1f && b < 1f) Canvas(Modifier.fillMaxSize()) {
                val r = (60f + b * 420f) * dp
                drawCircle(metal.copy(alpha = 0.5f * (1f - b)), r, Offset(w / 2, coinY), style = Stroke(10f * dp))
                drawCircle(mix(metal, Color.White, 0.8f).copy(alpha = 1f - b), r, Offset(w / 2, coinY), style = Stroke(2f * dp))
            }
            // 3. The coin: rises from below while spinning (four turns), faces front on the hit, then floats.
            val rise = easeOut((t - 0.1f) / 1.1f)
            val spinT = clamp01(t / hit)
            val spin = 1440f * androidx.compose.animation.core.CubicBezierEasing(0.15f, 0.6f, 0.3f, 1f).transform(spinT)
            val u = t - hit
            val wobble = if (u > 0f) 14f * exp(-u * 5f) * sin(u * 18f) else 0f
            val land = if (u > 0f) 1f + 0.12f * max(0f, 1f - u / 0.5f) else 1f
            val float = if (u > 0.3f) sin(u * 1.8f) * 4f * dp else 0f
            val scope = rememberCoroutineScope()
            val textIn = easeOut((t - hit - 0.6f) / 0.4f)
            ThickCoin(level, 190.dp, spin + wobble + finger.value, Modifier
                .offset { androidx.compose.ui.unit.IntOffset(((w - 190f * dp) / 2).toInt(), (coinY - 95f * dp + (1f - rise) * h * 0.45f + float).toInt()) }
                .graphicsLayer { val k = (0.8f + 0.2f * rise) * land; scaleX = k; scaleY = k; alpha = clamp01(t / 0.15f) }
                .pointerInput(level) {
                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = { tracker.resetTracking() },
                        onDragEnd = {
                            val v = tracker.calculateVelocity().x / density.density * 0.9f
                            val rest = kotlin.math.round((finger.value + v * 0.35f) / 360f) * 360f
                            haptics.selection()
                            scope.launch { finger.animateTo(rest, spring(dampingRatio = 0.75f, stiffness = 60f), initialVelocity = v) }
                        }) { change, dx ->
                        if (textIn < 0.99f) return@detectHorizontalDragGestures
                        tracker.addPosition(change.uptimeMillis, change.position)
                        change.consume()
                        scope.launch { finger.snapTo(finger.value + dx / density.density * 0.9f) }
                    }
                }
                .semantics { contentDescription = "Badge " + DailyBadge.name(level) + ", à faire tourner du doigt" })
            // Twinkles around the coin once it has landed.
            if (u > 0.6f) Canvas(Modifier.fillMaxSize()) {
                val spots = listOf(-92f to -70f, 88f to -96f, 104f to 40f, -100f to 60f, 0f to -128f, 60f to 92f, -58f to -112f)
                spots.forEachIndexed { i, (dx, dy) ->
                    val v = max(0f, sin(t * 2.6f + i * 1.3f))
                    val c = Offset(w / 2 + dx * dp * 1.2f, coinY + dy * dp * 1.2f)
                    val r = (4f + 6f * v) * dp
                    val star = androidx.compose.ui.graphics.Path().apply {
                        moveTo(c.x, c.y - r); quadraticTo(c.x + r * 0.12f, c.y - r * 0.12f, c.x + r, c.y)
                        quadraticTo(c.x + r * 0.12f, c.y + r * 0.12f, c.x, c.y + r); quadraticTo(c.x - r * 0.12f, c.y + r * 0.12f, c.x - r, c.y)
                        quadraticTo(c.x - r * 0.12f, c.y - r * 0.12f, c.x, c.y - r); this.close()
                    }
                    drawPath(star, Color(0xFFFFF0DE).copy(alpha = v * v))
                }
            }
            // 4. The texts of the app, under the coin (skipped by Compose once shown).
            RevealTexts(level, metal, textIn, coinY, dp, { haptics.selection(); ladder = true }, { allBadges = true })
            // 5. Flashes: white at the start, then on the hit.
            val flash1 = if (t < 0.05f) 1f else clamp01(1f - (t - 0.05f) / 0.35f)
            val flash2 = if (t < hit) 0f else clamp01(1f - (t - hit - 0.05f) / 0.35f) * 0.7f
            val flash = max(flash1, flash2)
            if (flash > 0f) Box(Modifier.fillMaxSize().alpha(flash).background(Brush.radialGradient(
                listOf(Color.White, mix(metal, Color.White, 0.7f), metal.copy(alpha = 0.6f), metal.copy(alpha = 0.3f)), Offset(w / 2, h * 0.45f), max(w, h) * 0.7f)))
            if (ladder) BadgeClimb(level) { close() }
        }
        if (allBadges) DailyBadgeLadder(highlight = level) { allBadges = false }
    }
}

/**
 * "Vos badges" after a new badge: the 18 coins from Légende (top) to Bronze I, the gauge on the side climbs from the
 * last badge to the new one, which lights up; the ladder runs up to Légende and comes back. A tap skips the tour.
 */
@Composable
private fun BadgeClimb(level: Int, close: () -> Unit) {
    val haptics = rememberHaptics()
    val reduceMotion = rememberReduceMotion()
    val count = DailyBadge.tiers.size
    val metal = badgeMetal(level)
    var t by remember { mutableFloatStateOf(if (reduceMotion) 9f else 0f) }
    var skipped by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val rowH = 190.dp
    val topPad = 110.dp
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewH = constraints.maxHeight.toFloat()
        val rowPx = with(density) { rowH.toPx() }
        val topPx = with(density) { topPad.toPx() }
        // Row of a level (Légende III first) and the scroll that centres it.
        fun center(l: Int) = topPx + (count - l) * rowPx + rowPx / 2
        fun scrollFor(l: Int) = (center(l) - viewH * 0.48f).toInt().coerceAtLeast(0)
        // Yasin 26 Dec: the gauge must be seen climbing to the new tier (50 -> 75), stop there, then a pause.
        val rise = 0.55f; val climb0 = 0.8f; val climb1 = 2.6f; val land = 2.6f
        val up0 = 4.0f; val up1 = 6.2f; val down0 = 6.6f; val down1 = 8.2f
        val scope = rememberCoroutineScope()
        LaunchedEffect(Unit) {
            scroll.scrollTo(scrollFor(level))
            if (reduceMotion) return@LaunchedEffect
            val start = withFrameNanos { it }
            var landed = false
            while (t < down1 + 0.5f) {
                val frame = withFrameNanos { it }
                t = (frame - start) / 1e9f
                if (!landed && t >= land) { landed = true; haptics.success() }
                if (!skipped) {
                    val top = 0f
                    val home = scrollFor(level).toFloat()
                    val s = when {
                        t < up0 -> home
                        t < up1 -> home + (top - home) * easeInOut((t - up0) / (up1 - up0))
                        t < down0 -> top
                        else -> top + (home - top) * easeInOut((t - down0) / (down1 - down0))
                    }
                    scroll.scrollTo(s.toInt())
                }
            }
        }
        val lift = easeInOut(t / rise)
        val climbK = easeInOut((t - climb0) / (climb1 - climb0))
        val lit = easeOut((t - land) / 0.5f)
        val pop = if (t > land) 1f + 0.25f * exp(-(t - land) * 6f) * kotlin.math.cos((t - land) * 14f) else 1f
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = (1f - lift) * viewH }
            .background(Brush.radialGradient(listOf(Color(0xFF1C140C), Color(0xFF08070A)), Offset(constraints.maxWidth / 2f, viewH * 0.7f), viewH * 0.7f))
            .clickable(remember { MutableInteractionSource() }, null) {
                if (t > 0.6f && t < down1 && !skipped) { skipped = true; t = max(t, land + 0.5f); scope.launch { scroll.animateScrollTo(scrollFor(level)) } }
            }.testTag("badge.ladder")) {
            Column(Modifier.fillMaxWidth().verticalScroll(scroll, enabled = false)) {
                Box(Modifier.fillMaxWidth().height(topPad + rowH * count + 260.dp)) {
                    // The gauge on the side: filled to the last badge, it climbs to the new one.
                    Canvas(Modifier.fillMaxSize()) {
                        val x = 30.dp.toPx()
                        val bottom = center(1) + rowPx * 0.5f
                        val from = if (level > 1) center(level - 1) else bottom
                        val to = center(level)
                        val fill = from + (to - from) * climbK
                        drawLine(Color.White.copy(alpha = 0.08f), Offset(x, center(count) - rowPx * 0.3f), Offset(x, bottom), 4.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(Brush.verticalGradient(listOf(mix(metal, Color.White, 0.4f), mix(Color.Black, metal, 0.6f)), fill, bottom), Offset(x, fill), Offset(x, bottom), 4.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                        drawCircle(mix(metal, Color.White, 0.5f).copy(alpha = 0.6f), 9.dp.toPx() * (1f + 0.4f * (1f - lit) * climbK), Offset(x, fill))
                        for (l in 1..count) {
                            val c = Offset(x, center(l))
                            val on = l < level || (l == level && t >= land)
                            drawCircle(if (on) badgeMetal(l) else Color(0xFF1A181C), 8.dp.toPx(), c)
                            drawCircle(if (on) mix(badgeMetal(l), Color.White, 0.6f) else Color(0xFF3A363E), 8.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                        }
                    }
                    // The count beside the gauge's tip: the last tier's words, then up to the new one.
                    val tiers = DailyBadge.tiers
                    val fromWords = if (level > 1) tiers[level - 2] else 0
                    val words = (fromWords + (tiers[level - 1] - fromWords) * climbK).toInt()
                    val tipY = with(density) { (if (level > 1) center(level - 1) else center(1) + rowPx * 0.5f).let { it + (center(level) - it) * climbK }.toDp() }
                    if (t > climb0 - 0.3f) Column(Modifier.offset(x = 48.dp, y = tipY - 22.dp).alpha(clamp01((t - climb0 + 0.3f) / 0.3f) * (1f - easeOut((t - up0) / 0.4f)))) {
                        Text("$words", style = Type.serif(30), color = if (t >= land) metal else mix(metal, Color.White, 0.5f),
                            modifier = Modifier.graphicsLayer { val k = if (t > land) 1f + 0.3f * exp(-(t - land) * 6f) else 1f; scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) })
                        Text("mots du jour", fontSize = 11.sp, color = Palette.secondary)
                    }
                    Column(Modifier.fillMaxWidth().padding(top = topPad)) {
                        for (l in count downTo 1) {
                            // Only the new badge changes frame to frame: the other rows are skipped by Compose.
                            if (l == level) LadderRow(l, level, lit, pop, rowH) else LadderRow(l, level, 0f, 1f, rowH)
                        }
                    }
                }
            }
            // Header and the way out.
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF08070A), Color(0xF208070A), Color.Transparent)))
                .statusBarsPadding().padding(top = 24.dp, bottom = 36.dp).alpha(lift), contentAlignment = Alignment.Center) {
                Text("VOS BADGES", fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, color = Palette.secondary)
            }
            val done = easeOut((t - land - 0.6f) / 0.4f)
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF208070A))))
                .navigationBarsPadding().padding(horizontal = 24.dp).padding(top = 40.dp, bottom = 20.dp).alpha(done), horizontalAlignment = Alignment.CenterHorizontally) {
                PrimaryButton("Continuer", Modifier.widthIn(max = 280.dp).testTag("badge.ladder.close")) { if (done > 0.5f) { haptics.selection(); close() } }
            }
        }
    }
}

@Composable
private fun LadderRow(l: Int, level: Int, lit: Float, pop: Float, rowH: androidx.compose.ui.unit.Dp) {
    val reached = l < level
    val isNew = l == level
    val metal = badgeMetal(l)
    Column(Modifier.fillMaxWidth().height(rowH), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(124.dp).drawBehind {
            if (isNew && lit > 0f) drawCircle(Brush.radialGradient(listOf(metal.copy(alpha = 0.45f * lit), metal.copy(alpha = 0f)), center, 100.dp.toPx()), 100.dp.toPx())
        }, contentAlignment = Alignment.Center) {
            Box(Modifier.graphicsLayer { scaleX = pop; scaleY = pop }) {
                DailyBadgeImage(l, 120.dp, locked = !reached && !isNew)
                if (isNew && lit < 1f) DailyBadgeImage(l, 120.dp, locked = true, modifier = Modifier.alpha(1f - lit))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(DailyBadge.name(l).uppercase(), style = Type.serif(16), letterSpacing = 4.sp,
            color = if (reached || (isNew && lit > 0.5f)) metal else Color(0xFF6F6A72))
        Text(dailyBadgeNeed(l), fontSize = 12.sp, color = if (reached || isNew) Palette.secondary else Color(0xFF6A6570))
    }
}

@Composable
private fun RevealTexts(level: Int, metal: Color, textIn: Float, coinY: Float, dp: Float, next: () -> Unit, all: () -> Unit) {
    Column(Modifier.fillMaxWidth().offset { androidx.compose.ui.unit.IntOffset(0, (coinY + 120f * dp + 12f * dp * (1f - textIn)).toInt()) }
        .alpha(textIn).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (level == 1) "Votre premier badge" else "Nouveau badge", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Palette.secondary)
        Text(DailyBadge.name(level).uppercase(), style = Type.serif(36), color = metal, letterSpacing = 8.sp, textAlign = TextAlign.Center,
            modifier = Modifier.graphicsLayer { val k = 0.6f + 0.4f * textIn; scaleX = k; scaleY = k })
        Text(dailyBadgeNeed(level), fontSize = 14.sp, textAlign = TextAlign.Center)
        Text(dailyBadgeNext(level), fontSize = 13.sp, color = Palette.tertiary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        PrimaryButton("Continuer", Modifier.widthIn(max = 280.dp).testTag("badge.close")) { if (textIn > 0.5f) next() }
        TextButton({ if (textIn > 0.5f) all() }, Modifier.heightIn(min = 44.dp)) { Text("Voir tous les badges", color = Palette.secondary) }
    }
}
