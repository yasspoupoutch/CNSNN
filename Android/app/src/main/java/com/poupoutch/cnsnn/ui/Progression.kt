package com.poupoutch.cnsnn.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.poupoutch.cnsnn.core.Format
import com.poupoutch.cnsnn.core.GoldWord
import com.poupoutch.cnsnn.core.PlayMode
import com.poupoutch.cnsnn.core.Progression
import com.poupoutch.cnsnn.core.Unlockable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

// 1.7.1 progression (notes/modes-a-debloquer/maquette.html, Yasin's OK 12 Dec: "l'animation est très bien on
// touche pas", the lock as a pictogram): locked modes on the home page and the moment a mode opens or a word
// milestone is reached. iPhone: App/Views/ProgressionViews.swift, same timings and sound.

/** The CONSONNE padlock: one round stroke, the keyhole in gold. [open] (0…1) lifts and turns the shackle. */
@Composable
fun LockPicto(tint: Color = Palette.secondary, size: Dp = 18.dp, open: Float = 0f, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size, size * 26f / 24f)) {
        val s = this.size.width / 24f
        val stroke = Stroke(width = 2f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val shackle = androidx.compose.ui.graphics.Path().apply {
            moveTo(7.5f * s, 11f * s); lineTo(7.5f * s, 7.5f * s)
            arcTo(androidx.compose.ui.geometry.Rect(7.5f * s, 3f * s, 16.5f * s, 12f * s), 180f, 180f, false)
            lineTo(16.5f * s, 11f * s)
        }
        translate(top = -4f * s * open) {
            rotate(-26f * open, pivot = Offset(16.5f * s, 11f * s)) { drawPath(shackle, tint, style = stroke) }
        }
        drawRoundRect(tint, Offset(4.5f * s, 11f * s), Size(15f * s, 11.5f * s), CornerRadius(3.2f * s), style = stroke)
        drawLine(Palette.accent, Offset(12f * s, 15.3f * s), Offset(12f * s, 17.9f * s), strokeWidth = 2.4f * s, cap = StrokeCap.Round)
    }
}

/** "Encore 4 mots" and a gold bar, at the bottom of a locked card. */
@Composable
fun LockedFooter(left: Int, total: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Encore $left mot${if (left > 1) "s" else ""}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Palette.accent)
        Box(Modifier.weight(1f).widthIn(min = 24.dp).height(4.dp).background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(2.dp))) {
            Box(Modifier.fillMaxWidth((total - left).coerceAtLeast(0) / total.coerceAtLeast(1).toFloat()).height(4.dp)
                .background(Palette.accent, RoundedCornerShape(2.dp)))
        }
    }
}

/** A card still locked: a dashed edge and the padlock in the corner (the card dims its own text). */
fun Modifier.lockedLook(locked: Boolean, radius: Dp = 22.dp): Modifier = if (!locked) this else this.drawBehind {
    val r = radius.toPx()
    drawRoundRect(Color.White.copy(alpha = 0.16f), cornerRadius = CornerRadius(r),
        style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))))
}

/** A card that just opened: a gold edge, "NOUVEAU" on its top edge (mockup step 4). */
@Composable
fun FreshBadge(modifier: Modifier = Modifier) {
    Text("NOUVEAU", fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp, color = Palette.onAccent,
        modifier = modifier.background(Palette.accent, RoundedCornerShape(50)).padding(horizontal = 7.dp, vertical = 3.dp))
}

val Unlockable.picto: Picto get() = when (this) {
    Unlockable.SURVIVAL -> Picto.SURVIVAL
    Unlockable.SPRINT -> Picto.SPRINT
    Unlockable.DUEL -> Picto.DUEL
    Unlockable.TOURNAMENT -> Picto.TOURNAMENT
}
val Unlockable.tint: Color get() = when (this) {
    Unlockable.SURVIVAL -> PlayMode.SURVIVAL.tint
    Unlockable.SPRINT -> PlayMode.SPRINT.tint
    Unlockable.DUEL -> Duel.text
    Unlockable.TOURNAMENT -> Palette.foreground
}

/** The mockup's timings (seconds from the moment's start), matched by the sound file (as UnlockTiming on the iPhone). */
private object UnlockTiming {
    val SHAKES = listOf(1.32f, 1.56f, 1.8f)
    /** The padlock's tilt at each knock, as in the mockup: the swing PEAKS on the knock. */
    val TILTS = listOf(-12f, 10f, -6f)
    const val OPEN = 2.04f
    const val TEXT = 2.28f
}

/**
 * The moment itself, over the whole screen: the medal pops, the padlock shakes three times and opens on the mode's
 * pictogram (or the milestone's number, or the badge), then the title and the buttons.
 */
@Composable
fun ProgressionMoment(moment: Progression.Moment, wordsFound: Int, play: (() -> Unit)?, close: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val reduceMotion = rememberReduceMotion()
    val medal = remember(moment) { Animatable(0f) }
    val shake = remember(moment) { Animatable(0f) }
    val opened = remember(moment) { Animatable(0f) }
    val sparks = remember(moment) { Animatable(0f) }
    val text = remember(moment) { Animatable(0f) }
    LaunchedEffect(moment) {
        val player = if (isTesting()) null else DuelSound.unlockPlayer(context)
        try {
            player?.start()
            if (reduceMotion) { medal.snapTo(1f); opened.snapTo(1f); text.snapTo(1f); sparks.snapTo(1f); haptics.success(); player?.let { while (it.isPlaying) delay(100) }; return@LaunchedEffect }
            // The animation runs on the SOUND's own position (what is being played, output latency included), so each
            // move lands on its hit; without sound, on the time since the start. Absolute times: no drift.
            val began = System.nanoTime()
            fun clock(): Float = player?.let { runCatching { it.currentPosition / 1000f }.getOrNull() } ?: ((System.nanoTime() - began) / 1e9f)
            suspend fun at(t: Float) { while (clock() < t) withFrameNanos { } }
            launch { medal.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow)) }
            for ((t, tilt) in UnlockTiming.SHAKES.zip(UnlockTiming.TILTS)) {
                at(t - 0.07f)
                shake.animateTo(tilt, tween(70))
                at(t + 0.02f)
                launch { shake.animateTo(0f, tween(120)) }
            }
            at(UnlockTiming.OPEN)
            haptics.success()
            launch { opened.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)) }
            launch { sparks.animateTo(1f, tween(800)) }
            at(UnlockTiming.TEXT)
            text.animateTo(1f, tween(500))
            player?.let { while (it.isPlaying) delay(100) }
        } finally { player?.release() }
    }
    Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF08080C).copy(alpha = 0.92f)).testTag("progression.moment"), contentAlignment = Alignment.Center) {
            Column(Modifier.padding(24.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(130.dp).graphicsLayer {
                    scaleX = 0.2f + 0.8f * medal.value; scaleY = scaleX; rotationZ = -20f * (1f - medal.value); alpha = medal.value.coerceIn(0f, 1f)
                }, contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxSize()
                        .background(Brush.linearGradient(listOf(Color(0xFF3A1520), Color(0xFF14141A))), RoundedCornerShape(34.dp))
                        .border(2.dp, Palette.accent, RoundedCornerShape(34.dp)))
                    Box(Modifier.graphicsLayer { val k = 0.4f + 0.6f * opened.value; scaleX = k; scaleY = k; alpha = opened.value.coerceIn(0f, 1f) }) {
                        when (moment) {
                            is Progression.Moment.Unlocked -> PictoIcon(moment.item.picto, moment.item.tint, 64.dp)
                            is Progression.Moment.Milestone -> Text(Format.number(moment.words), style = Type.serif(if (moment.words >= 1000) 38 else 48), color = Palette.accent, maxLines = 1)
                            is Progression.Moment.Badge -> GoldBadge(moment.badge, size = 70.dp)
                        }
                    }
                    LockPicto(Palette.accent, 64.dp, open = opened.value, modifier = Modifier
                        .graphicsLayer { rotationZ = shake.value; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f); alpha = 1f - opened.value.coerceIn(0f, 1f) })
                    // Sparks flying out on the opening.
                    Canvas(Modifier.fillMaxSize()) {
                        if (opened.value <= 0f || sparks.value >= 1f) return@Canvas
                        val d = 95.dp.toPx() * sparks.value
                        for (i in 0 until 6) {
                            val a = i / 6.0 * 2 * Math.PI - Math.PI / 2
                            drawCircle(Palette.accent.copy(alpha = 1f - sparks.value), radius = 4.dp.toPx() * (1f - 0.7f * sparks.value),
                                center = center + Offset((cos(a) * d).toFloat(), (sin(a) * d).toFloat()))
                        }
                    }
                }
                Column(Modifier.alpha(text.value).offset(y = (10 * (1f - text.value)).dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(momentTitle(moment), fontSize = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                    Text(momentSubtitle(moment, wordsFound), fontSize = 14.sp, color = Palette.secondary, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    if (play != null) {
                        PrimaryButton(momentPlayLabel(moment), Modifier.widthIn(max = 280.dp).testTag("moment.play")) { haptics.selection(); play() }
                        TextButton(close, Modifier.heightIn(min = 44.dp).testTag("moment.close")) { Text("Plus tard", color = Palette.secondary) }
                    } else {
                        PrimaryButton("Continuer", Modifier.widthIn(max = 280.dp).testTag("moment.close")) { haptics.selection(); close() }
                    }
                }
            }
        }
    }
}

private fun momentTitle(moment: Progression.Moment): String = when (moment) {
    is Progression.Moment.Unlocked -> when (moment.item) {
        Unlockable.DUEL, Unlockable.TOURNAMENT -> "Duel et Tournoi débloqués"
        Unlockable.SPRINT -> "Sprint débloqué"
        Unlockable.SURVIVAL -> "Survie débloquée"
    }
    is Progression.Moment.Milestone -> "${Format.number(moment.words)} mots trouvés"
    is Progression.Moment.Badge -> "Badge " + GoldWord.badgeNames[moment.badge.coerceIn(1, 6) - 1]
}
private fun momentSubtitle(moment: Progression.Moment, wordsFound: Int): String = when (moment) {
    is Progression.Moment.Unlocked -> "${Format.number(wordsFound)} mots trouvés"
    is Progression.Moment.Milestone -> Progression.nextMilestone(moment.words)?.let { "Prochain palier : ${Format.number(it)} mots" } ?: "Le dernier palier !"
    is Progression.Moment.Badge -> if (moment.badge >= 6) "Le plus haut badge du Mot d’or"
        else "Prochain : " + GoldWord.badgeNames[moment.badge] + " à ${GoldWord.badgeWeeks[moment.badge]} semaines complètes"
}
private fun momentPlayLabel(moment: Progression.Moment): String = when (moment) {
    is Progression.Moment.Unlocked -> when (moment.item) {
        Unlockable.DUEL, Unlockable.TOURNAMENT -> "Lancer un duel"
        else -> "Jouer en ${moment.item.title}"
    }
    else -> "Continuer"
}

/** A milestone, small, under the Classique title: "34 mots trouvés · prochain palier 50". */
@Composable
fun MilestoneLine(words: Int, modifier: Modifier = Modifier) {
    val next = Progression.nextMilestone(words)
    val reached = Progression.milestone(words)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(Format.wordsFound(words), fontSize = 13.sp, color = Palette.secondary, modifier = Modifier.weight(1f))
            if (next != null) Text("Prochain palier : ${Format.number(next)}", fontSize = 13.sp, color = Palette.secondary)
        }
        if (next != null) GoldBar((words - reached) / (next - reached).coerceAtLeast(1).toFloat())
    }
}

@Composable
fun GoldBar(value: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(6.dp).background(Palette.fill1, RoundedCornerShape(3.dp))) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(6.dp).background(Palette.accent, RoundedCornerShape(3.dp)))
    }
}

/** A Mot d'or badge in a ranking row: a tap opens the ladder (Yasin 7 Dec: nobody knows what the badges mean). */
@Composable
fun TappableBadge(badge: Int, sparkle: Boolean, size: Dp, modifier: Modifier = Modifier) {
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val haptics = rememberHaptics()
    GoldBadge(badge, sparkle, size, modifier.clickable(remember { MutableInteractionSource() }, null) { haptics.selection(); open = true }
        .semantics { contentDescription = "Badge Mot d’or " + GoldWord.badgeNames[badge.coerceIn(1, 6) - 1] + ", voir les badges" })
    if (open) BadgeLadderSheet(badge) { open = false }
}

/** The six badges, turning over one by one, the tapped one in gold. Wording to confirm with Yasin (1.7.1). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun BadgeLadderSheet(highlight: Int, close: () -> Unit) {
    val reduceMotion = rememberReduceMotion()
    var shown by remember { mutableIntStateOf(if (reduceMotion) 6 else 0) }
    LaunchedEffect(Unit) { if (!reduceMotion) for (i in 1..6) { delay(90); shown = i } }
    androidx.compose.material3.ModalBottomSheet(close, containerColor = Palette.surfaceHigh) {
        Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Les badges du Mot d’or", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(7) { Box(Modifier.size(14.dp).background(Palette.accent, CircleShape)) }
                Text("→", color = Palette.secondary)
                PictoIcon(Picto.GIFT, Palette.accent, 20.dp)
            }
            Text("Jouez le Mot du jour 7 jours sur 7 : le dimanche, le Mot d’or s’ouvre et votre semaine compte pour le badge.",
                fontSize = 14.sp, color = Palette.secondary)
            for (badge in 1..6) {
                val flip by androidx.compose.animation.core.animateFloatAsState(if (badge <= shown) 0f else 90f, spring(dampingRatio = 0.7f), label = "flip")
                Row(Modifier.fillMaxWidth().background(if (badge == highlight) Palette.accent.copy(alpha = 0.12f) else Palette.fill1, RoundedCornerShape(16.dp))
                    .padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GoldBadge(badge, size = 40.dp, modifier = Modifier.graphicsLayer { rotationY = flip; cameraDistance = 12f * density })
                    Column {
                        Text(GoldWord.badgeNames[badge - 1], fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (badge == highlight) Palette.accent else Palette.foreground)
                        val weeks = GoldWord.badgeWeeks[badge - 1]
                        Text("$weeks semaine${if (weeks > 1) "s" else ""} complète${if (weeks > 1) "s" else ""}", fontSize = 13.sp, color = Palette.secondary)
                    }
                }
            }
            Text("✨ L’étincelle : le Mot d’or de la semaine trouvé.", fontSize = 13.sp, color = Palette.secondary)
        }
    }
}

/**
 * 1.7.1 (Yasin 13 Dec, notes/modes-a-debloquer/fin-mot-du-jour-options.png): at the end of the Mot du jour, in
 * place of the Mot d'or week, what makes the player come back tomorrow. The first days (A): the way to the
 * welcome Mot d'or, 3 segments, today's one filling. After (B): the gauge to the next badge. Then the countdown
 * to the next word. Nothing about tomorrow's word. iPhone: NextGoalPanel in ProgressionViews.swift.
 */
@Composable
fun NextGoalPanel(found: Int, modifier: Modifier = Modifier) {
    var filled by remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(1200); filled = true }
    val fill by androidx.compose.animation.core.animateFloatAsState(if (filled) 1f else 0f, tween(700), label = "goal")
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.fillMaxWidth().background(Palette.accent.copy(alpha = 0.07f), shape).border(1.dp, Palette.accent.copy(alpha = 0.28f), shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (com.poupoutch.cnsnn.core.WelcomeGold.showsWay(found)) {
            val left = (com.poupoutch.cnsnn.core.WelcomeGold.WORDS_NEEDED - found).coerceAtLeast(0)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PictoIcon(Picto.GIFT, Palette.accent, 34.dp)
                Column(Modifier.weight(1f)) {
                    Text("Mot d’or de bienvenue", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(if (left == 0) "Il vous attend sur l’accueil" else "Encore $left mot${if (left > 1) "s" else ""} du jour pour l’ouvrir", fontSize = 13.sp, color = Palette.secondary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(com.poupoutch.cnsnn.core.WelcomeGold.WORDS_NEEDED) { i ->
                    // Today's segment fills on screen, the ones before are already full.
                    val part = when { i < found - 1 -> 1f; i == found - 1 -> fill; else -> 0f }
                    Box(Modifier.weight(1f).height(8.dp).background(Palette.fill1, CircleShape)) {
                        Box(Modifier.fillMaxWidth(part).height(8.dp).background(Palette.accent, CircleShape))
                    }
                }
            }
        } else {
            val next = com.poupoutch.cnsnn.core.DailyBadge.next(found)
            if (next != null) {
                val (level, need, from) = next
                val span = (need - from).coerceAtLeast(1).toFloat()
                val before = (found - 1 - from).coerceAtLeast(0) / span
                val now = (found - from) / span
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GoldBadge(com.poupoutch.cnsnn.core.DailyBadge.metal(level), size = 34.dp, modifier = Modifier.alpha(0.7f))
                    Column(Modifier.weight(1f)) {
                        Text(com.poupoutch.cnsnn.core.DailyBadge.name(level), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("$found mots du jour sur $need", fontSize = 13.sp, color = Palette.secondary)
                    }
                }
                Box(Modifier.fillMaxWidth().height(6.dp).background(Palette.fill1, CircleShape)) {
                    Box(Modifier.fillMaxWidth((before + (now - before) * fill).coerceIn(0f, 1f)).height(6.dp).background(Palette.accent, CircleShape))
                }
            } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GoldBadge(6, size = 34.dp)
                Text("Tous les badges sont à vous.", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
        var nowMs by remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) { while (true) { delay(1000); nowMs = System.currentTimeMillis() } }
        val seconds = java.time.Duration.between(java.time.Instant.ofEpochMilli(nowMs), com.poupoutch.cnsnn.core.DailySchedule.nextDay(java.time.Instant.ofEpochMilli(nowMs))).seconds.coerceAtLeast(0)
        Text("Prochain mot dans ${seconds / 3600}:${"%02d".format(seconds / 60 % 60)}:${"%02d".format(seconds % 60)}",
            fontSize = 13.sp, color = Palette.secondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * The home page's streak, "12 jours". 1.7.1 (Yasin 14 Dec): when it grew by one since it was last shown, the old
 * number shows first, then the flame jumps and glows and the number rolls to the new one. iPhone: StreakPill.
 */
@Composable
fun StreakPill(state: com.poupoutch.cnsnn.state.AppViewModel) {
    val streak = state.streak
    var displayed by remember { androidx.compose.runtime.mutableStateOf<Int?>(null) }
    val pop = remember { Animatable(0f) }
    val haptics = rememberHaptics()
    LaunchedEffect(streak) {
        val shown = state.local.streakShown
        if (shown < 0 || streak != shown + 1 || isTesting()) { state.local.streakShown = streak; displayed = null; return@LaunchedEffect }
        displayed = shown
        delay(600)
        haptics.success()
        displayed = streak
        state.local.streakShown = streak
        pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
        delay(500)
        pop.animateTo(0f, tween(500))
        displayed = null
    }
    val value = displayed ?: streak
    androidx.compose.material3.Surface(shape = RoundedCornerShape(50), color = Palette.fill1) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PictoIcon(Picto.STREAK, Palette.secondary, 17.dp, gold = if (value > 0) Palette.accent else Palette.secondary,
                modifier = Modifier.graphicsLayer { val s = 1f + 0.45f * pop.value; scaleX = s; scaleY = s; rotationZ = -8f * pop.value })
            androidx.compose.animation.AnimatedContent(value, label = "streak", transitionSpec = {
                (androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn()) togetherWith
                    (androidx.compose.animation.slideOutVertically { -it } + androidx.compose.animation.fadeOut())
            }) { n ->
                Text("$n jour${if (n > 1) "s" else ""}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    color = if (pop.value > 0.1f) Palette.accent else Palette.foreground, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}
