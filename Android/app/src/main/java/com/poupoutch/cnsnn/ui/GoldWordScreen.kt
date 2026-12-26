package com.poupoutch.cnsnn.ui

import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import kotlinx.coroutines.delay
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableIntStateOf
import com.poupoutch.cnsnn.core.TypedAnswer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.poupoutch.cnsnn.core.GameMode
import com.poupoutch.cnsnn.core.GoldWord
import com.poupoutch.cnsnn.core.WordEngine
import com.poupoutch.cnsnn.data.GoldPuzzle
import com.poupoutch.cnsnn.data.Diagnostics
import com.poupoutch.cnsnn.state.AppViewModel
import kotlinx.coroutines.launch

/**
 * The Mot d'or badge, Bronze to Légende. 1.7.1 (Yasin 14 Dec, build 58): the round medals of the badges (DailyBadgeImage,
 * the first level of each metal) instead of the old square "C_"; the week's Mot d'or found shows as a small gold
 * sparkle drawn in the app's style, no emoji. As App/Views/GoldWordViews.swift.
 */
@Composable
fun GoldBadge(badge: Int, sparkle: Boolean = false, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    val metal = badge.coerceIn(1, 6)
    val name = GoldWord.badgeNames[metal - 1]
    Box(modifier.size(size).semantics { contentDescription = "Badge Mot d’or $name" + if (sparkle) ", Mot d’or trouvé" else "" }) {
        androidx.compose.foundation.Image(dailyBadgePainter((metal - 1) * 3 + 1), null, Modifier.size(size), filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
        if (sparkle) SparklePicto(size * 0.5f, Modifier.align(Alignment.TopEnd).offset(x = size * 0.22f, y = -size * 0.22f))
    }
}

/** A four-pointed gold sparkle, in place of the ✨ emoji (Yasin 14 Dec: "ça fait bizarre"). */
@Composable
fun SparklePicto(size: Dp, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier.size(size)) {
        val w = this.size.width; val r = w / 2; val k = w * 0.12f; val cx = w / 2; val cy = w / 2
        val star = androidx.compose.ui.graphics.Path().apply {
            moveTo(cx, cy - r)
            quadraticBezierTo(cx + k, cy - k, cx + r, cy)
            quadraticBezierTo(cx + k, cy + k, cx, cy + r)
            quadraticBezierTo(cx - k, cy + k, cx - r, cy)
            quadraticBezierTo(cx - k, cy - k, cx, cy - r)
            close()
        }
        drawCircle(Palette.accent.copy(alpha = 0.25f), r * 0.9f)
        drawPath(star, Palette.accent)
    }
}

/** On the Mot du jour's result, in place of the duel prompt (notes/mot-dor/C-ecran-de-fin-vrai-design.png). */
@Composable
fun GoldWeekPanel(state: AppViewModel, today: String) {
    val haptics = rememberHaptics()
    val context = androidx.compose.ui.platform.LocalContext.current
    val lost = state.progress.attempts.any { it.mode == GameMode.DAILY && it.dailyKey == today && it.onTime && !it.correct }
    val status = GoldWord.status(state.progress, today, state.official?.frozenDays(today, lost).orEmpty())
    var reminderOn by remember { mutableStateOf(state.local.remindersEnabled) }
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { reminderOn = true; state.local.remindersEnabled = true; state.refreshGlance(force = true) }
    }
    var now by remember { mutableStateOf(java.time.Instant.now()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); now = java.time.Instant.now() } }
    var found by remember(status.sunday) { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(status.sunday, status.unlocked, state.isAdmin) {
        val uid = state.uid
        if (uid != null && (status.unlocked || state.isAdmin)) found = state.cloud.goldFound(uid, status.sunday)
    }
    val played = state.progress.attempts.filter { it.mode == GameMode.DAILY && it.onTime }.mapNotNull { it.dailyKey }.toSet()
    val dim = Color(0xFF454752)
    val newcomer = GoldWord.joinedThisWeek(state.progress, today)
    // 1.7.1 (Yasin: "des animations plutôt que du texte"): the week fills day by day, then the gift jumps.
    val reduceMotion = rememberReduceMotion()
    val animate = !reduceMotion && !isTesting()
    var reveal by remember { mutableIntStateOf(if (animate) 0 else 7) }
    val giftJump = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        kotlinx.coroutines.delay(350)
        for (i in 1..7) {
            reveal = i
            if (status.week.getOrNull(i - 1)?.let { it in played } == true) haptics.selection()
            kotlinx.coroutines.delay(120)
        }
        giftJump.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 600f))
        giftJump.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 300f))
    }
    Surface(Modifier.fillMaxWidth().testTag("result.gold"), shape = RoundedCornerShape(26.dp), color = Palette.fill1) {
        Column(Modifier.padding(16.dp)) {
            Kicker("VERS LE MOT D’OR", color = Palette.accent)
            Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(2.dp).background(dim))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    for (i in 0 until 7) {
                        val wasPlayed = status.week.getOrNull(i)?.let { it in played } == true
                        val isPlayed = wasPlayed && i < reveal
                        val isFrozen = status.week.getOrNull(i)?.let { it in status.frozen } == true && i < reveal
                        val before = newcomer && i < status.weekday - 1 && !wasPlayed
                        val pop by androidx.compose.animation.core.animateFloatAsState(if (isPlayed || !wasPlayed) 1f else 0.8f,
                            androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f), label = "day")
                        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                            if (i == 6) {
                                Box(Modifier.size(36.dp).graphicsLayer {
                                    val j = giftJump.value; translationY = -10.dp.toPx() * j; scaleX = 1f + 0.15f * j; scaleY = 1f + 0.15f * j
                                }.background(Palette.surface, CircleShape).border(2.dp, Palette.accent, CircleShape), contentAlignment = Alignment.Center) {
                                    PictoIcon(Picto.GIFT, Palette.foreground, 24.dp)
                                }
                            } else {
                                if (i == status.weekday - 1) Box(Modifier.size(44.dp).border(2.dp, Palette.accent, CircleShape))
                                // A newcomer's days before their first one: an empty dashed ring, not a missed day.
                                Box(Modifier.size(36.dp).graphicsLayer { scaleX = pop; scaleY = pop }
                                    .then(if (before) Modifier.dashedRing(Palette.tertiary) else Modifier.background(if (isPlayed) Palette.accent else dim, CircleShape)),
                                    contentAlignment = Alignment.Center) {
                                    if (isPlayed) Text("✓", color = Palette.background, fontWeight = FontWeight.Black, fontSize = 16.sp)
                                    else if (isFrozen) Text("❄", color = Palette.foreground, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (letter in listOf("L", "M", "M", "J", "V", "S", "D")) Text(letter, Modifier.width(44.dp), fontSize = 12.sp, color = Palette.tertiary, textAlign = TextAlign.Center)
            }
            Text(line(status, found, newcomer), Modifier.padding(top = 10.dp), fontSize = 15.sp, color = Palette.secondary)
            // Item 1 of the 1.6 retention plan: when the next word comes, the reminder if it is off, the freezes in stock.
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Prochain mot dans ${countdown(now)}", Modifier.weight(1f), fontSize = 13.sp, color = Palette.tertiary)
                val freezes = state.official?.freezes ?: 0
                if (freezes > 0) Text("❄ $freezes gel${if (freezes > 1) "s" else ""}", Modifier.padding(start = 10.dp), fontSize = 13.sp, color = Palette.secondary)
                if (!reminderOn) TextButton({
                    haptics.selection()
                    if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                        permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    else { reminderOn = true; state.local.remindersEnabled = true; state.refreshGlance(force = true) }
                }, Modifier.testTag("gold.remind")) { Text("🔔 Me le rappeler", fontSize = 13.sp, color = Palette.accent) }
            }
            if (status.unlocked && !found) {
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Jouer le Mot d’or", Modifier.testTag("gold.play")) { haptics.selection(); playing = true }
            } else if (state.isAdmin && !found) {
                TextButton({ playing = true }) { Text("Tester le Mot d’or (admin)", fontSize = 13.sp, color = Palette.tertiary) }
            }
        }
    }
    if (playing) GoldWordDialog(state, status.sunday, status.week, onFound = { found = true }, close = { playing = false })
}

private fun Modifier.dashedRing(color: Color): Modifier = drawBehind {
    val w = 1.5.dp.toPx()
    drawCircle(color, radius = size.minDimension / 2 - w / 2,
        style = androidx.compose.ui.graphics.drawscope.Stroke(w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
}

/** "5 h 12" or "12 min" until the next local midnight. */
internal fun countdown(now: java.time.Instant): String {
    val minutes = maxOf(1L, java.time.Duration.between(now, com.poupoutch.cnsnn.core.DailySchedule.nextDay(now)).toMinutes())
    return if (minutes >= 60) "%d h %02d".format(minutes / 60, minutes % 60) else "$minutes min"
}

private fun line(s: GoldWord.Status, found: Boolean, newcomer: Boolean = false): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    when {
        found -> append("Mot d’or trouvé ! Votre badge brillera toute la semaine prochaine.")
        s.unlocked -> append("7 jours sur 7 : votre cadeau est là, le Mot d’or.")
        // Wording to confirm with Yasin (1.7.1): no "jour manqué" for a player who arrived mid-week.
        newcomer && s.missed -> {
            append("Votre première semaine complète commence lundi : 7 jours sur 7, et le ")
            pushStyle(androidx.compose.ui.text.SpanStyle(color = Palette.accent, fontWeight = FontWeight.SemiBold)); append("Mot d’or"); pop()
            append(" est à vous.")
        }
        s.missed -> append("Un jour manqué cette semaine : le prochain Mot d’or, c’est dimanche prochain.")
        s.weekday < 7 -> {
            append("Jour ${s.weekday}/7 : revenez demain pour le jour ${s.weekday + 1}. Dimanche, un cadeau vous attend : le ")
            pushStyle(androidx.compose.ui.text.SpanStyle(color = Palette.accent, fontWeight = FontWeight.SemiBold)); append("Mot d’or"); pop()
            append(".")
        }
        else -> {
            append("Jouez chaque jour jusqu’à dimanche : un cadeau vous attend, le ")
            pushStyle(androidx.compose.ui.text.SpanStyle(color = Palette.accent, fontWeight = FontWeight.SemiBold)); append("Mot d’or"); pop()
            append(".")
        }
    }
}

/** Interface tests ([GoldTestHooks.demo]): the Mot d'or screen with a sample word, over the home page. */
@Composable
fun GoldWordDemo(state: AppViewModel) {
    var open by remember { mutableStateOf(true) }
    if (open) GoldWordDialog(state, "2026-12-06", emptyList(), onFound = {}, close = { open = false })
}

/** The Mot d'or itself, like the game screen (notes/mot-dor/fenetre-mot-dor.png): no clock, as many guesses as needed. */
@Composable
internal fun GoldWordDialog(state: AppViewModel, sunday: String, days: List<String>, onFound: () -> Unit, close: () -> Unit,
                            welcome: com.poupoutch.cnsnn.core.Card? = null) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var puzzle by remember { mutableStateOf<GoldPuzzle?>(null) }
    var loading by remember { mutableStateOf(true) }
    var typed by remember { mutableStateOf(TypedAnswer("")) }
    var message by remember { mutableStateOf<String?>(null) }
    // Hints like the Mot du jour (Yasin, 6 Dec): 1 = the vowels lit on the keyboard, 2 = the sentence, then one vowel
    // placed in the word per tap, never the whole word. No cost: the badge stays (his choice).
    var hints by remember { mutableIntStateOf(0) }
    var vowels by remember { mutableStateOf("") }
    var letterSteps by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf<String?>(null) }
    var hintBusy by remember { mutableStateOf(false) }
    val hintAvailable = hints < 2 || hints - 2 < letterSteps
    /** Takes hint number n (1 vowels, 2 sentence, 3… a placed step); a Sunday without published vowels goes to the sentence. */
    suspend fun take(n: Int) {
        if (welcome != null) {
            // 1.7.1 welcome Mot d'or: the player's own built-in word, all hints computed on the phone.
            val placed = WordEngine.placedVowels(welcome.wordFull)
            if (n == 1) { vowels = WordEngine.vowels(welcome.wordFull); letterSteps = placed.steps.size }
            else if (n >= 3) shown = placed.steps.getOrNull(n - 3) ?: return
            hints = n; return
        }
        when {
            n == 1 -> {
                val v = state.cloud.goldVowels(sunday)
                if (v == null) { hints = 2; return }
                vowels = v.first; letterSteps = v.second
            }
            n >= 3 -> shown = state.cloud.goldLetters(sunday, n - 2) ?: return
        }
        hints = n
    }
    var busy by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf(false) }
    var mistakes by remember { mutableIntStateOf(0) }
    LaunchedEffect(sunday) {
        if (welcome != null) puzzle = GoldPuzzle(WordEngine.consonants(welcome.wordFull), welcome.category.label, welcome.hint)
        else if (GoldTestHooks.demo) { puzzle = GoldPuzzle("SLDT", "Métiers", "Il monte la garde."); loading = false; return@LaunchedEffect }
        else puzzle = runCatching { state.cloud.goldPuzzle(sunday) }.getOrNull()
        loading = false
        val saved = state.local.goldHints(sunday)
        if (saved > 0 && puzzle != null) runCatching {
            take(1)
            if (saved >= 2 && hints < 2) hints = 2
            if (saved >= 3) take(saved)
        }
    }
    fun edit(change: (TypedAnswer) -> TypedAnswer) { if (!busy) { typed = change(typed); message = null } }
    fun submit() {
        // 1 or 2 letters (TU, Yasin 20 Dec): no Mot d'or is that short, refused like a wrong word instead of nothing.
        val length = WordEngine.normalize(typed.text).length
        if (!busy && length in 1..2) { haptics.retry(); mistakes++; message = "Ce n’est pas le mot. Essayez encore !"; return }
        if (welcome != null) {
            if (busy || WordEngine.normalize(typed.text).length < 3) return
            if (WordEngine.normalize(typed.text) == WordEngine.normalize(welcome.wordFull)) { haptics.success(); found = true; message = null; onFound() }
            else { haptics.retry(); mistakes++; message = "Ce n’est pas le mot. Essayez encore !" }
            return
        }
        val uid = state.uid ?: return
        if (busy || WordEngine.normalize(typed.text).length < 3) return
        busy = true; message = null
        scope.launch {
            try {
                if (state.cloud.guessGold(uid, sunday, days, typed.text)) { haptics.success(); found = true; onFound() }
                else { haptics.retry(); mistakes++; message = "Ce n’est pas le mot. Essayez encore !" }
            } catch (e: Exception) { Diagnostics.report(e);
                message = "Pas de connexion. Réessayez dans un instant."
            }
            busy = false
        }
    }
    FullScreenDialog(close) { bars ->
        Box(Modifier.fillMaxSize().background(Palette.background)) {
            AmbientBackground(dimmed = !found)
            Column(Modifier.fillMaxSize().then(bars).testTag("gold.screen"), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(56.dp)) {
                    IconButton(close, Modifier.align(Alignment.CenterStart)) { Icon(Icons.Filled.Close, "Fermer") }
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Mot d’or", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Palette.accent)
                        Text(if (welcome != null) "De bienvenue · essais illimités" else "Dimanche · essais illimités", fontSize = 12.sp, color = Palette.tertiary)
                    }
                    Box(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).background(Palette.accent.copy(alpha = 0.14f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 6.dp)) { PictoIcon(Picto.GIFT, Palette.foreground, 24.dp) }
                }
                val p = puzzle
                when {
                    p != null -> {
                        // Yasin's S9, 14 Dec (build 58): with the sentence shown, the keyboard's last row was crushed
                        // and Valider out of reach. The top part now takes only the room left above the keyboard
                        // (and scrolls if it must), with smaller letters on a short screen; the keyboard keeps its size.
                        val short = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 780
                        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.padding(top = if (short) 16.dp else 40.dp).padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                            val letters = shown ?: p.consonants
                            GoldShimmerLetters(letters, if (short) (if (letters.length > 5) 48 else 64) else if (letters.length > 5) 64 else 88,
                                Modifier.semantics { contentDescription = (if (shown == null) "Consonnes : " else "Lettres : ") + WordEngine.spoken(letters) })
                        }
                        Box(Modifier.padding(top = if (short) 12.dp else 22.dp).width(36.dp).height(1.5.dp).background(Palette.tertiary))
                        if (hints >= 2 || found) Text("« ${p.hint} »", Modifier.padding(horizontal = 24.dp).padding(top = if (short) 12.dp else 22.dp), style = Type.serifItalic(20), textAlign = TextAlign.Center)
                        Text("Thème : " + p.category, Modifier.padding(top = 10.dp), fontSize = 12.sp, color = Palette.tertiary)
                        if (message == null && hints == 1 && !found)
                            Text("Les voyelles du mot s’allument sur le clavier", Modifier.padding(top = 6.dp), fontSize = 12.sp, color = Palette.accent)
                        message?.let { Text(it, Modifier.padding(top = 6.dp, start = 24.dp, end = 24.dp), fontSize = 12.sp, color = Palette.secondary, textAlign = TextAlign.Center) }
                        }
                        if (found) {
                            if (welcome != null) Text(welcome.wordFull.uppercase(), Modifier.padding(bottom = 10.dp), style = Type.serif(40), color = Palette.foreground)
                            Text("Bravo, vous avez trouvé le Mot d’or !", Modifier.padding(horizontal = 24.dp), style = Type.serifItalic(26), color = Palette.accent, textAlign = TextAlign.Center)
                            // Wording to confirm with Yasin (1.7.1).
                            Text(if (welcome != null) "Le prochain vous attend le dimanche, après une semaine complète de mots du jour."
                                else "Votre badge brillera d’une étincelle toute la semaine prochaine.", Modifier.padding(24.dp, 8.dp), fontSize = 15.sp, color = Palette.secondary, textAlign = TextAlign.Center)
                            Spacer(Modifier.weight(1f))
                            PrimaryButton("Terminer", Modifier.padding(24.dp)) { close() }
                        } else {
                            AnswerLine(typed.text, mistakes, active = !busy, wrong = message != null && !busy, cursor = typed.inside)
                            AssistChip({
                                haptics.selection()
                                if (!hintBusy) { hintBusy = true; scope.launch {
                                    try { take(hints + 1); state.local.setGoldHints(sunday, hints) }
                                    catch (e: Exception) { Diagnostics.report(e); message = "Pas de connexion. Réessayez dans un instant." }
                                    hintBusy = false
                                } }
                            }, { Text(when { !hintAvailable -> "Indices révélés"; hints == 0 -> "Indice"; hints == 1 -> "Indice 2"; else -> "Lettre" }, fontWeight = FontWeight.Bold) },
                                Modifier.padding(vertical = 8.dp).testTag("gold.hint"), enabled = hintAvailable && !hintBusy, shape = RoundedCornerShape(50),
                                colors = AssistChipDefaults.assistChipColors(containerColor = Palette.fill1))
                            // The same margins as in every other game (Yasin's iPhone, 6 Dec: the keys ran off both sides).
                            Box(Modifier.readableWidth().padding(horizontal = 16.dp).padding(bottom = 6.dp)) {
                                LetterKeyboard(lit = if (hints >= 1) vowels else "", press = { l -> edit { it.insert(l) } }, delete = { edit { it.deleteBackward() } }, submit = { submit() }, enabled = !busy,
                                    moveCursor = { steps -> edit { it.move(steps) } })
                            }
                        }
                    }
                    loading -> { Spacer(Modifier.weight(1f)); CircularProgressIndicator(color = Palette.accent); Spacer(Modifier.weight(1f)) }
                    else -> { Spacer(Modifier.weight(1f)); Text("Le Mot d’or n’est pas disponible pour le moment.", Modifier.padding(24.dp), fontSize = 15.sp, color = Palette.secondary); Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * 1.7.1 (Yasin 13 Dec): the Mot d'or waits on the home page, in a gift: the welcome one from the 3rd Mot du jour found
 * (WelcomeGold, the player's own word), the Sunday one after a full week. Yasin 14 Dec (build 57): no block of its own
 * under the week (the card grew too much): the gift takes the place of a day of the week row, the day it was earned,
 * and the line under the row says to touch it. The gift drops in with a gold glow the first time, then sways now and
 * then until it is opened. iPhone: GoldGiftWeek.
 */
class GiftSlot(val welcome: Boolean, val open: () -> Unit, val cell: @Composable () -> Unit,
               /** Still to earn (Yasin 15 Dec): the gift waits, dimmed, on the day it will open, `ahead` days after today. */
               val ahead: Int? = null,
               /** The line shown under the week after a tap on a gift still to earn. */
               val note: AnnotatedString? = null) {
    val caption: AnnotatedString get() = buildAnnotatedString {
        append("Touchez le cadeau : ")
        withStyle(SpanStyle(color = Palette.accent, fontWeight = FontWeight.Bold)) { append(if (welcome) "Mot d’or de bienvenue" else "Mot d’or du dimanche") }
    }
}

@Composable
fun GoldGiftWeek(state: AppViewModel, today: String, content: @Composable (GiftSlot?) -> Unit) {
    val haptics = rememberHaptics()
    val reduceMotion = rememberReduceMotion()
    var welcomeDone by remember { mutableStateOf(state.local.welcomeGoldDone) }
    val welcome = remember(state.progress.dailyWins, welcomeDone, state.uid) {
        if (com.poupoutch.cnsnn.core.WelcomeGold.isOpen(state.progress.dailyWins, welcomeDone,
            com.poupoutch.cnsnn.core.Progression.isVeteran(state.progress, state.veteranHere)))
            com.poupoutch.cnsnn.core.WelcomeGold.card(state.uid ?: state.progress.username) else null
    }
    val lost = state.progress.attempts.any { it.mode == GameMode.DAILY && it.dailyKey == today && it.onTime && !it.correct }
    val status = GoldWord.status(state.progress, today, state.official?.frozenDays(today, lost).orEmpty())
    var sundayFound by remember(status.sunday) { mutableStateOf(true) }
    LaunchedEffect(status.sunday, status.unlocked) {
        val uid = state.uid
        if (status.unlocked && uid != null) sundayFound = state.cloud.goldFound(uid, status.sunday)
    }
    var playing by remember { mutableStateOf(false) }
    val sunday = welcome == null && status.unlocked && !sundayFound
    val drop = remember { Animatable(0f) }
    val glow = remember { Animatable(0f) }
    val sway = remember { Animatable(0f) }
    val shown = welcome != null || sunday
    LaunchedEffect(if (shown) welcome?.id ?: "sunday" else "none") {
        if (!shown || reduceMotion || isTesting()) return@LaunchedEffect
        if (!state.local.welcomeGoldAnnounced) {
            state.local.welcomeGoldAnnounced = true
            drop.snapTo(1f); delay(400)
            launch { drop.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow)) }
            haptics.success()
            glow.animateTo(1f, tween(300)); delay(500); glow.animateTo(0f, tween(1200))
        }
        while (true) {
            delay(4000)
            for (angle in listOf(-12f, 10f, -6f, 0f)) sway.animateTo(angle, tween(120))
        }
    }
    // The gift still to earn (Yasin 15 Dec: "je devrais le voir"), dimmed on the day it will open; a tap says how
    // many days are left. A new player: on the day of the 3rd Mot du jour found. Everyone else: on Sunday, while
    // the week is still complete. iPhone: GoldGiftWeek.locked.
    var lockedTapped by remember { mutableStateOf(false) }
    LaunchedEffect(lockedTapped) { if (lockedTapped) { delay(3000); lockedTapped = false } }
    val locked: GiftSlot? = run {
        val found = state.progress.dailyWins
        val playedToday = state.progress.attempts.any { it.mode == GameMode.DAILY && it.dailyKey == today }
        val veteran = com.poupoutch.cnsnn.core.Progression.isVeteran(state.progress, state.veteranHere)
        val needed = com.poupoutch.cnsnn.core.WelcomeGold.WORDS_NEEDED
        val left: Int; val ahead: Int; val line: String
        if (!veteran && !welcomeDone && found < needed) {
            left = needed - found
            ahead = left - (if (playedToday) 0 else 1)
            line = if (left == 1) "Trouvez encore 1 mot du jour" else "Trouvez encore $left mots du jour"
        } else {
            if (status.missed || status.unlocked || (status.weekday == 7 && playedToday)) return@run null
            left = status.left
            ahead = 7 - status.weekday
            line = if (left == 1) "Jouez encore 1 jour" else "Jouez encore $left jours de suite"
        }
        if (left <= 0) return@run null
        GiftSlot(!veteran && !welcomeDone, open = { haptics.selection(); lockedTapped = true }, cell = {
            Box(Modifier.size(30.dp).background(Palette.accent.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                .border(1.dp, Palette.accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp)).testTag("gold.gift.locked"),
                contentAlignment = Alignment.Center) {
                PictoIcon(Picto.GIFT, Palette.accent.copy(alpha = 0.8f), 20.dp, gold = Palette.accent.copy(alpha = 0.8f))
            }
        }, ahead = ahead, note = if (!lockedTapped) null else buildAnnotatedString {
            append("$line pour obtenir le ")
            withStyle(SpanStyle(color = Palette.accent, fontWeight = FontWeight.Bold)) { append("Mot d’or") }
        })
    }
    val slot = if (!shown) locked else GiftSlot(welcome != null, open = { haptics.selection(); playing = true }, cell = {
        // The day's tile in gold with the app's gift picto, the size of the week's other days.
        Box(Modifier.size(30.dp).graphicsLayer { rotationZ = sway.value; translationY = -30.dp.toPx() * drop.value }
            .shadow((6 + 10 * glow.value).dp, RoundedCornerShape(10.dp), ambientColor = Palette.accent, spotColor = Palette.accent)
            .background(Palette.accent, RoundedCornerShape(10.dp)).testTag("gold.gift"), contentAlignment = Alignment.Center) {
            PictoIcon(Picto.GIFT, Palette.onAccent, 22.dp, gold = Palette.onAccent)
        }
    })
    content(slot)
    if (playing) {
        if (welcome != null) GoldWordDialog(state, "welcome", emptyList(), welcome = welcome, onFound = {
            // Found: the gift goes away for good; a player whose reminder is off is offered it once more (Yasin 13 Dec).
            state.local.welcomeGoldDone = true
            if (!state.local.remindersEnabled && !state.local.reminderReoffered) { state.local.reminderReoffered = true; state.reminderPending = true }
        }, close = { playing = false; welcomeDone = state.local.welcomeGoldDone })
        else GoldWordDialog(state, status.sunday, status.week, onFound = { sundayFound = true }, close = { playing = false })
    }
}

/** The gift on its own line, for a card without the week row (no account yet). */
@Composable
fun GoldGiftRow(state: AppViewModel, today: String) {
    GoldGiftWeek(state, today) { gift ->
        if (gift != null && gift.ahead == null) Row(Modifier.fillMaxWidth().padding(top = 14.dp).clickable(onClick = gift.open),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            gift.cell()
            Text(gift.caption, fontSize = 13.sp, color = Palette.secondary, modifier = Modifier.weight(1f))
        }
    }
}
