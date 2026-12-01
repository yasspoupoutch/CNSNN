package com.poupoutch.cnsnn.ui

import androidx.compose.foundation.background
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
import com.poupoutch.cnsnn.state.AppViewModel
import kotlinx.coroutines.launch

/** The square "C_" badge of the Mot d'or (notes/design/mot-dor/badges-c.png), as App/Views/GoldWordViews.swift. */
@Composable
fun GoldBadge(badge: Int, sparkle: Boolean = false, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    val colors = when (badge) {
        1 -> listOf(Color(0xFFE3A373), Color(0xFF995A2E), Color(0xFF5E3317))
        2 -> listOf(Color(0xFFF5F5F7), Color(0xFFA8B0BA), Color(0xFF636B73))
        3 -> listOf(Color(0xFFFFE399), Palette.accent, Color(0xFFB57A12))
        4 -> listOf(Color(0xFFE8FAF7), Color(0xFF9ED9CF), Color(0xFF4F8A87))
        5 -> listOf(Color(0xFFB8F2FF), Color(0xFFD9C7FF), Color(0xFF80E8FF))
        else -> listOf(Color(0xFF4A3B9C), Color(0xFF1A1230), Color(0xFF0A0814))
    }
    val letter = when (badge) {
        1 -> Color(0xFFFFF2E6); 2 -> Color(0xFF2B3036); 3 -> Color(0xFF3B2605)
        4 -> Color(0xFF123B38); 5 -> Color(0xFF0F1C33); else -> Palette.accent
    }
    val dash = if (badge == 4 || badge >= 6) Palette.mint else letter
    val shape = RoundedCornerShape(size * 0.27f)
    val name = GoldWord.badgeNames[(badge.coerceIn(1, 6)) - 1]
    Box(modifier.size(size).semantics { contentDescription = "Badge Mot d’or $name" + if (sparkle) ", Mot d’or trouvé" else "" }) {
        Box(Modifier.fillMaxSize()
            .then(if (badge >= 5) Modifier.shadow(size * 0.2f, shape, ambientColor = if (badge >= 6) Palette.accent else Color.Cyan, spotColor = if (badge >= 6) Palette.accent else Color.Cyan) else Modifier)
            .background(Brush.linearGradient(colors), shape)
            .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent, Color.Transparent)), shape)
            .border(maxOf(1.dp, size * 0.03f), if (badge >= 6) Palette.accent else Color.White.copy(alpha = 0.35f), shape),
            contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.offset(x = -size * 0.04f, y = -size * 0.03f)) {
                Text("C", style = Type.wordmark((size.value * 0.6f).toInt().coerceAtLeast(8)), color = letter)
                Box(Modifier.padding(start = size * 0.02f, bottom = size * 0.16f).width(size * 0.22f).height(maxOf(1.5.dp, size * 0.07f))
                    .background(dash, RoundedCornerShape(50)))
            }
        }
        if (sparkle) Text("✨", fontSize = (size.value * 0.5f).sp, modifier = Modifier.align(Alignment.TopEnd).offset(x = size * 0.3f, y = -size * 0.3f))
    }
}

/** On the home page, under the Mot du jour: the week's way to the Mot d'or, then the word on Sunday. */
@Composable
fun GoldWordCard(state: AppViewModel, today: String) {
    val haptics = rememberHaptics()
    val status = GoldWord.status(state.progress, today)
    val mine = state.uid?.let { state.champions?.badge(it) }
    var found by remember(status.sunday) { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(status.sunday, status.unlocked, state.isAdmin) {
        val uid = state.uid
        if (uid != null && (status.unlocked || state.isAdmin)) found = state.cloud.goldFound(uid, status.sunday)
    }
    val played = state.progress.attempts.filter { it.mode == GameMode.DAILY && it.onTime }.mapNotNull { it.dailyKey }.toSet()
    SectionCard(Modifier.testTag("home.gold"), radius = 24.dp, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (mine != null) GoldBadge(mine.first, mine.second, 30.dp)
            Column(Modifier.weight(1f)) {
                Kicker("MOT D’OR", color = Palette.accent)
                Text(line(status, mine?.first, found), fontSize = 14.sp, color = Palette.secondary)
            }
            if (!status.unlocked) Text("${status.played}/7", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = if (status.missed) Palette.tertiary else Palette.accent)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (i in 0 until 7) {
                val color = when {
                    status.week.getOrNull(i)?.let { it in played } == true -> Palette.accent
                    i < status.weekday - 1 -> Palette.red.copy(alpha = 0.45f)
                    else -> Palette.fill2
                }
                Box(Modifier.weight(1f).height(6.dp).background(color, RoundedCornerShape(50)))
            }
        }
        if (status.unlocked && !found) {
            Spacer(Modifier.height(12.dp))
            PrimaryButton("Jouer le Mot d’or", Modifier.testTag("gold.play")) { haptics.selection(); playing = true }
        } else if (state.isAdmin && !found) {
            TextButton({ playing = true }) { Text("Tester le Mot d’or (admin)", fontSize = 13.sp, color = Palette.tertiary) }
        }
    }
    if (playing) GoldWordDialog(state, status.sunday, status.week, onFound = { found = true }, close = { playing = false })
}

private fun line(s: GoldWord.Status, mine: Int?, found: Boolean): String = when {
    found -> "Trouvé ! Votre badge brillera toute la semaine prochaine ✨"
    s.unlocked -> "Débloqué : un mot très dur, rien que pour vous."
    s.missed -> if (mine == null) "Un jour manqué : rendez-vous lundi." else "Un jour manqué cette semaine."
    s.weekday == 7 -> "Jouez le mot du jour pour débloquer le Mot d’or."
    else -> "Jouez le mot du jour chaque jour : le Mot d’or s’ouvre dimanche."
}

/** The Mot d'or itself: the consonants, a category, a hint on demand, as many guesses as needed. */
@Composable
private fun GoldWordDialog(state: AppViewModel, sunday: String, days: List<String>, onFound: () -> Unit, close: () -> Unit) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var puzzle by remember { mutableStateOf<GoldPuzzle?>(null) }
    var loading by remember { mutableStateOf(true) }
    var guess by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var showHint by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(sunday) {
        puzzle = runCatching { state.cloud.goldPuzzle(sunday) }.getOrNull()
        loading = false
    }
    fun submit() {
        val uid = state.uid ?: return
        if (busy || WordEngine.normalize(guess).length < 3) return
        busy = true; message = null
        scope.launch {
            try {
                if (state.cloud.guessGold(uid, sunday, days, guess)) { haptics.success(); found = true; onFound() }
                else { haptics.retry(); message = "Ce n’est pas le mot. Essayez encore !" }
            } catch (e: Exception) {
                message = "Pas de connexion. Réessayez dans un instant."
            }
            busy = false
        }
    }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Palette.background).statusBarsPadding().imePadding().padding(24.dp).testTag("gold.screen"),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Kicker("MOT D’OR", color = Palette.accent, modifier = Modifier.weight(1f))
                TextButton(close) { Text("Fermer", color = Palette.secondary) }
            }
            val p = puzzle
            when {
                p != null -> {
                    Kicker(p.category.uppercase(), color = Palette.tertiary)
                    Text(p.consonants.toList().joinToString(" "), style = Type.wordmark(40), color = Palette.foreground, maxLines = 1, textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { contentDescription = "Consonnes : " + p.consonants })
                    if (found) {
                        Text("Bravo, vous avez trouvé le Mot d’or !", style = Type.serifItalic(24), color = Palette.accent, textAlign = TextAlign.Center)
                        Text("Votre badge brillera d’une étincelle ✨ toute la semaine prochaine.", fontSize = 15.sp, color = Palette.secondary, textAlign = TextAlign.Center)
                        PrimaryButton("Fermer") { close() }
                    } else {
                        if (showHint) Text(p.hint, fontSize = 15.sp, color = Palette.secondary, textAlign = TextAlign.Center)
                        else TonalButton("💡 Indice") { haptics.selection(); showHint = true }
                        OutlinedTextField(guess, { guess = it.take(40) }, Modifier.fillMaxWidth().focusRequester(focus).testTag("gold.field"),
                            placeholder = { Text("Le mot") }, singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, color = Palette.foreground),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }))
                        message?.let { Text(it, fontSize = 14.sp, color = Palette.red) }
                        PrimaryButton(if (busy) "Vérification…" else "Valider", enabled = !busy && WordEngine.normalize(guess).length >= 3) { submit() }
                        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                    }
                }
                loading -> CircularProgressIndicator(Modifier.padding(top = 40.dp), color = Palette.accent)
                else -> Text("Le Mot d’or n’est pas disponible pour le moment.", fontSize = 15.sp, color = Palette.secondary)
            }
        }
    }
}
