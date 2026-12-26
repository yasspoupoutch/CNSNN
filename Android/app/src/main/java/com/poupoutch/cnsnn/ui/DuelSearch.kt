package com.poupoutch.cnsnn.ui

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.core.Card
import com.poupoutch.cnsnn.core.DuelEmotes
import com.poupoutch.cnsnn.core.DuelLog
import com.poupoutch.cnsnn.core.DuelWarmup
import com.poupoutch.cnsnn.core.LiveDuel
import com.poupoutch.cnsnn.core.LiveDuelRules
import com.poupoutch.cnsnn.data.CloudError
import com.poupoutch.cnsnn.data.cloudCatching
import com.poupoutch.cnsnn.state.AppViewModel
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// Looking for an opponent: a word has lost its vowels, the player touches them one after the other, then the next
// word comes (for fun: nothing is counted anywhere). The twin of the iPhone's DuelSearchView (same numbers).

private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun back(x: Float) = 1 + 2.7f * (x - 1) * (x - 1) * (x - 1) + 1.7f * (x - 1) * (x - 1)
private fun out(x: Float) = 1 - (1 - x) * (1 - x) * (1 - x)

/** Seconds between the last vowel and the next word. */
private const val NEXT_S = 1.05f

@Composable
fun DuelSearch(leftMs: Long, modifier: Modifier = Modifier, words: List<Card> = remember { DuelWarmup.pool.shuffled() }) {
    val still = rememberReduceMotion()
    val haptics = rememberHaptics()
    val context = LocalContext.current
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { val start = withFrameMillis { it }; while (true) withInfiniteAnimationFrameMillis { t = (it - start) / 1000f } }
    // The word being completed, since when, and when each of its vowels came.
    var turn by remember { mutableIntStateOf(0) }
    var began by remember { mutableFloatStateOf(0f) }
    val placed = remember { mutableStateListOf<Float>() }
    var wrong by remember { mutableStateOf<Pair<Char, Float>?>(null) }
    val card = words[turn % words.size]
    val word = card.wordFull.uppercase()
    val gaps = remember(word) { DuelWarmup.gaps(word) }
    val done = if (placed.size == gaps.size) placed.last() else null
    val over = done != null && t > done + NEXT_S
    LaunchedEffect(over) { if (over) { turn++; began = t; placed.clear(); wrong = null } }

    fun press(key: Char) {
        val gap = gaps.getOrNull(placed.size) ?: return
        if (DuelWarmup.key(word[gap]) == key) { placed.add(t); wrong = null; if (placed.size == gaps.size) { haptics.success(); DuelSound.wordFound(context, gaps.size) } else haptics.selection() }
        else { wrong = key to t; haptics.selection() }
    }

    BoxWithConstraints(modifier.fillMaxSize().testTag("duelSearch")) {
        val short = maxHeight < 560.dp
        val w = maxWidth
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Minute(leftMs, Modifier.padding(top = if (short) 4.dp else 22.dp))
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val leave = if (done == null) 0f else part(t, done + NEXT_S - 0.22f, done + NEXT_S)
                val enter = if (still) 1f else part(t, began, began + 0.25f)
                Text(card.category.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DuelBlue.faint, modifier = Modifier.alpha(enter * (1 - leave)))
                Word(word, gaps, placed, t, began, done, still, min(92.dp, (w - 16.dp) / (word.length * 0.60f)), (wrong?.second ?: -9f),
                    Modifier.padding(top = 6.dp).offset(y = (-34).dp * leave).alpha(1 - leave))
                Text(if (done != null) "Bien joué !" else "Touchez les voyelles qui manquent", fontSize = 15.sp, fontWeight = if (done != null) FontWeight.Bold else FontWeight.Normal,
                    color = if (done != null) Palette.accent else Palette.secondary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 18.dp).alpha(1 - leave))
            }
            // The six vowels, under the thumbs.
            val gap = 8.dp; val key = min(60.dp, (w - gap * 5) / 6)
            Row(Modifier.padding(bottom = if (short) 14.dp else 46.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (vowel in "AEIOUY") {
                    val miss = wrong?.takeIf { it.first == vowel }?.let { 1 - part(t, it.second, it.second + 0.45f) } ?: 0f
                    val color = if (miss > 0) Palette.red else Palette.accent
                    Box(Modifier.offset(x = (if (still) 0f else sin(miss * 22f) * 7 * miss).dp).size(key, key * 1.12f).clip(RoundedCornerShape(18.dp))
                        .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.30f), color.copy(alpha = 0.14f)))).border(1.5.dp, color.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
                        .clickable(enabled = done == null) { press(vowel) }.semantics { contentDescription = "Voyelle $vowel" }, contentAlignment = Alignment.Center) {
                        Text("$vowel", fontFamily = Fonts.serif, fontSize = with(LocalDensity.current) { (key * 0.62f).toSp() }, color = if (miss > 0) Palette.red else Color(0xFFFFE9B8))
                    }
                }
            }
        }
    }
}

/** The consonants in white, a gold line for each vowel to find; the vowels fall in place in gold. */
@Composable
private fun Word(word: String, gaps: List<Int>, placed: List<Float>, t: Float, began: Float, done: Float?, still: Boolean, size: Dp, wrongAt: Float, modifier: Modifier) {
    val glyph = with(LocalDensity.current) { size.toSp() }
    val said = word.indices.joinToString(", ") { i -> if (i !in gaps || gaps.indexOf(i) < placed.size) "${word[i]}" else "voyelle" }
    Row(modifier.clearAndSetSemantics { contentDescription = "Mot à compléter : $said" }) {
        word.forEachIndexed { i, letter ->
            val order = gaps.indexOf(i)
            val at = placed.getOrNull(order)
            // One after the other when the word comes, then a small wave when it is complete.
            val come = if (still) 1f else part(t, began + i * 0.045f, began + 0.3f + i * 0.045f)
            val wave = if (done == null || still) 0f else sin(part(t, done + 0.1f + i * 0.04f, done + 0.42f + i * 0.04f) * PI.toFloat())
            Box(Modifier.width(size * 0.60f).height(size * 1.25f).offset(y = -size * 0.16f * wave), contentAlignment = Alignment.Center) {
                if (order < 0) Text("$letter", fontFamily = Fonts.serif, fontSize = glyph, lineHeight = glyph * 1.2f, color = lerp(Color.White, Palette.accent, wave), maxLines = 1, softWrap = false,
                    modifier = Modifier.offset(y = size * 0.4f * (1 - back(come))).alpha(come))
                else {
                    val now = order == placed.size
                    val beat = if (now && !still) 0.5f + 0.5f * sin(t * 5f) else 0f
                    val miss = if (now) 1 - part(t, wrongAt, wrongAt + 0.45f) else 0f
                    val slot = if (at == null) come else 1 - part(t, at, at + 0.2f)
                    val color = if (miss > 0) Palette.red else Palette.accent
                    if (now) Box(Modifier.offset(x = (sin(miss * 22f) * 5 * miss).dp).size(size * 0.52f, size * 0.98f).alpha(slot).background(color.copy(alpha = 0.10f + 0.10f * beat), RoundedCornerShape(size * 0.12f)))
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = size * 0.13f).size(size * 0.42f, 3.5.dp).alpha(slot).background(color.copy(alpha = if (now) 1f else 0.45f), CircleShape))
                    if (at != null) {
                        val k = if (still) 1f else part(t, at, at + 0.32f)
                        Text("$letter", fontFamily = Fonts.serif, fontSize = glyph, lineHeight = glyph * 1.2f, color = Palette.accent, maxLines = 1, softWrap = false,
                            modifier = Modifier.offset(y = -size * 0.75f * (1 - back(k))).alpha((k * 3).coerceAtMost(1f)))
                    }
                }
            }
        }
    }
}

/** The search itself, above: the minute as a ring. */
@Composable
private fun Minute(leftMs: Long, modifier: Modifier) {
    Row(modifier.background(DuelBlue.card, CircleShape).border(DuelBlue.border, CircleShape).padding(start = 7.dp, end = 20.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp), Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(4.dp)) {
                drawCircle(Color.White, alpha = 0.12f, style = Stroke(4.dp.toPx()))
                drawArc(Palette.accent, -90f, 360f * leftMs / LiveDuelRules.SEARCH_MS, false, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            }
            Text("${(leftMs + 999) / 1000}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.padding(start = 10.dp)) {
            Text("Recherche d’un adversaire…", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("Un joueur de votre niveau, si possible", fontSize = 13.sp, color = DuelBlue.faint)
        }
    }
}

/** One player to challenge: a last opponent (with the duel to answer), or a friend. */
private class Foe(val uid: String, val name: String, val line: String, val duel: LiveDuel?)

/** The minute is over and nobody came: players who can answer within 48 hours, then searching again or a friend by link. */
@Composable
fun DuelNobody(state: AppViewModel, again: () -> Unit, invite: () -> Unit, yoyo: () -> Unit, play: (String) -> Unit) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val uid = state.uid
    var friends by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var sending by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val last = if (uid == null) emptyList() else DuelLog.toChallenge(state.duels.log, uid, state.duels.clock.now(), state.duels.revenged)
    LaunchedEffect(uid) { if (uid != null && last.size < 3) cloudCatching { state.cloud.friends(uid) }.onSuccess { friends = it } }
    val names = state.currentNames
    val known = last.map { (duel, result) ->
        val other = duel.theirs(uid.orEmpty())
        Foe(other.uid, names[other.uid] ?: other.name, when (result) { LiveDuel.Result.WON -> "Dernier duel gagné"; LiveDuel.Result.LOST -> "Prenez votre revanche"; else -> "Égalité au dernier duel" }, duel)
    }
    val met = state.duels.log.map { it.theirs(uid.orEmpty()).uid }.toSet()
    val foes = (known + friends.filter { it.first !in met }.map { Foe(it.first, names[it.first] ?: it.second, "Dans vos amis", null) }).take(3)
    BoxWithConstraints(Modifier.fillMaxSize().testTag("duelNobody")) {
        // A short phone, or big letters: smaller Yoyo, both buttons on one line, so the players stay in sight.
        val short = maxHeight < 600.dp + ((LocalDensity.current.fontScale - 1).coerceAtLeast(0f) * 200).dp
        Column(Modifier.fillMaxSize().padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                DuelEmotes.of("pleure")?.let { EmoteMovie(it, Modifier.size(if (short) 76.dp else 150.dp)) }
                Text("Personne pour l’instant", style = Type.serifItalic(if (short) 25 else 32), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp).semantics { heading() })
                if (foes.isNotEmpty()) {
                    Text("Défiez un joueur que vous connaissez", fontSize = if (short) 13.sp else 15.sp, color = Palette.secondary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                    Column(Modifier.padding(top = if (short) 10.dp else 18.dp).fillMaxWidth().background(DuelBlue.card, RoundedCornerShape(24.dp)).border(DuelBlue.border, RoundedCornerShape(24.dp)).padding(horizontal = 14.dp, vertical = 4.dp)) {
                        foes.forEachIndexed { i, foe ->
                            if (i > 0) HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            Row(Modifier.heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(foe.name, state.avatarOf(foe.uid), 44.dp, sign = state.signOf(foe.uid))
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(foe.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(foe.line, fontSize = 13.sp, color = DuelBlue.faint)
                                }
                                Box(Modifier.heightIn(min = 40.dp).clip(CircleShape).background(Palette.accent.copy(alpha = if (sending == null || sending == foe.uid) 1f else 0.4f))
                                    .clickable(enabled = sending == null) {
                                        haptics.selection(); sending = foe.uid; notice = null
                                        scope.launch {
                                            try { play((foe.duel?.let { state.duels.revenge(it, state) } ?: state.sendChallenge(foe.uid, foe.name)).id) }
                                            catch (e: CancellationException) { throw e } catch (e: Exception) { notice = CloudError.message(e) }
                                            finally { sending = null }
                                        }
                                    }.semantics { contentDescription = "Défier ${foe.name}" }.testTag("challengeFoe").padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                                    if (sending == foe.uid) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Palette.onAccent)
                                    else Text("Défier", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Palette.onAccent)
                                }
                            }
                        }
                    }
                    Text(notice ?: "5 mots maintenant, 48 h pour vous répondre.", fontSize = 13.sp, color = if (notice != null) Palette.red else DuelBlue.faint, textAlign = TextAlign.Center, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp))
                } else Text("Invitez un ami : le duel démarre dès l’ouverture du lien.", fontSize = 15.sp, color = Palette.secondary, textAlign = TextAlign.Center, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp))
            }
            // Yoyo plays at once, at the player's level (no Éclairs): real players stay first, he comes only now.
            PrimaryButton(YOYO_PLAY, Modifier.padding(top = if (short) 6.dp else 10.dp).testTag("playYoyo")) { haptics.selection(); yoyo() }
            if (short) Row(Modifier.padding(top = 8.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HalfButton("Chercher encore", Modifier.weight(1f)) { haptics.selection(); again() }
                HalfButton("Inviter un ami", Modifier.weight(1f)) { haptics.selection(); invite() }
            } else {
                TonalButton("Chercher encore", Modifier.padding(top = 10.dp).fillMaxWidth()) { haptics.selection(); again() }
                TonalButton("Inviter un ami par lien", Modifier.padding(top = 10.dp, bottom = 12.dp).fillMaxWidth()) { haptics.selection(); invite() }
            }
        }
    }
}

/** The button on "Personne pour l'instant" (text to confirm with Yasin). */
internal const val YOYO_PLAY = "Jouer contre Yoyo maintenant"
