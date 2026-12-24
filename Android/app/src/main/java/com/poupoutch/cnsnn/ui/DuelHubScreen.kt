package com.poupoutch.cnsnn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.core.Challenge
import com.poupoutch.cnsnn.core.ChallengeInvite
import com.poupoutch.cnsnn.core.DuelBolts
import com.poupoutch.cnsnn.core.DuelLog
import com.poupoutch.cnsnn.core.DuelRating
import com.poupoutch.cnsnn.core.LiveDuel
import com.poupoutch.cnsnn.data.CloudError
import com.poupoutch.cnsnn.share.Share
import com.poupoutch.cnsnn.state.AppViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The Duel screen (notes/duel/nouvel-ecran/duel-maquette-v2.png), the Android twin of the iPhone's DuelHubView:
// my Éclairs and place, a random opponent, a friend (live, one minute, or over 48 h), the ranking, my last duels.

@Composable
fun DuelHubScreen(state: AppViewModel, live: (String) -> Unit, play: (Challenge) -> Unit, close: () -> Unit) {
    var page by rememberSaveable { mutableStateOf("main") }
    var message by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf<String?>(null) }
    var joinCode by rememberSaveable { mutableStateOf("") }
    val uid = state.uid
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); now = System.currentTimeMillis() } }

    /** Something that opens a game, or says why not. */
    fun run(key: String, action: suspend () -> Unit) {
        if (sending != null) return
        haptics.selection(); sending = key; message = null; focus.clearFocus()
        // On the main thread to the end: the game it opens is a navigation (Firebase may answer on another thread).
        scope.launch(kotlinx.coroutines.Dispatchers.Main.immediate) {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = CloudError.message(e); haptics.retry() }
            finally { sending = null }
        }
    }
    // A code received from a friend, or the link the app was opened with.
    fun join(text: String) {
        val clean = ChallengeInvite.code(text) ?: return
        run("join") {
            val (challenge, duel) = state.openInvite(clean)
            joinCode = ""
            if (duel != null) live("join:$duel") else if (challenge != null) play(challenge)
        }
    }
    LaunchedEffect(uid, state.inviteCode) {
        val invite = state.inviteCode
        if (uid != null && invite != null) { state.inviteCode = null; page = "friend"; joinCode = invite; join(invite) }
    }
    LaunchedEffect(uid) { if (uid != null) { state.refreshChallenges(); state.duels.refresh(state) } }
    val back = { message = null; page = if (page == "later") "friend" else "main" }
    BackHandler(page != "main") { back() }

    Box(Modifier.fillMaxSize()) {
        AmbientBackground(dimmed = true)
        Text("D", fontFamily = Fonts.wordmark, fontWeight = FontWeight.Black, fontSize = 300.sp, color = DuelBlue.color.copy(alpha = 0.05f),
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 40.dp).semantics { contentDescription = "" })
        Column(Modifier.readableWidth().fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    when (page) {
                        "friend" -> BackTitle("Défier un ami", back)
                        "later" -> BackTitle("Défi en différé", back)
                        "ranking" -> BackTitle("Classement ⚡", back)
                        else -> Text(highlighted("DUEL"), style = Type.wordmark(30), modifier = Modifier.semantics { heading(); contentDescription = "Duel" })
                    }
                }
                IconButton(close) { Icon(Icons.Filled.Close, "Fermer") }
            }
            if (uid == null) SectionCard(Modifier.padding(20.dp), radius = 22.dp, padding = 16.dp) { Text("Connectez-vous à Internet pour jouer en duel.", color = Palette.secondary) }
            else when (page) {
                "friend" -> Page { Friend(joinCode, { joinCode = it }, sending, live = { haptics.selection(); live(it) }, join = ::join) { haptics.selection(); message = null; page = "later" } }
                "later" -> Page { Later(state, uid, now, sending, { sending = it }, { message = it }, play) }
                "ranking" -> Ranking(state, uid)
                else -> Page { Main(state, uid, now, sending, live, play, { haptics.selection(); message = null; page = it }) { duel -> run(duel.id) { play(state.duels.revenge(duel, state)) } } }
            }
            message?.let { Text(it, fontSize = 13.sp, color = Palette.red, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) }
        }
    }
}

@Composable
private fun ColumnScope.Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

// ---- The first page

@Composable
private fun Main(state: AppViewModel, uid: String, now: Long, sending: String?, live: (String) -> Unit, play: (Challenge) -> Unit, open: (String) -> Unit, revenge: (LiveDuel) -> Unit) {
    val duels = state.duels
    val haptics = rememberHaptics()
    val context = LocalContext.current
    Mine(state, uid) { open("ranking") }
    // A gold button as tall as the mockup's: the one thing to do here.
    Surface({ haptics.selection(); live("random") }, Modifier.fillMaxWidth().padding(top = 4.dp).testTag("liveRandom"), shape = RoundedCornerShape(28.dp), color = Color.Transparent, contentColor = Palette.onAccent) {
        Row(Modifier.background(Brush.verticalGradient(listOf(Palette.accentTop, Palette.accentBottom))).heightIn(min = 90.dp).padding(horizontal = 20.dp, vertical = 14.dp)
            .semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(52.dp).background(Palette.onAccent.copy(alpha = 0.08f), CircleShape), contentAlignment = Alignment.Center) { BoltSign(30.dp, color = Palette.onAccent) }
            Column(Modifier.weight(1f)) {
                Text("Trouver un adversaire", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                Text("Mêmes 5 mots · le plus rapide gagne", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Palette.onAccent.copy(alpha = 0.75f), modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Tile("Défier un ami", "En direct ou en 48\u00A0h", Modifier.weight(1f).fillMaxHeight().testTag("liveFriend"), icon = Icons.Filled.Group, chip = "NOUVEAU · CHRONO 1 MIN") { open("friend") }
        Tile("Classement", "Top ${DuelBolts.TOP} et vos amis", Modifier.weight(1f).fillMaxHeight().testTag("duelRanking"), picto = Picto.RANKING) { open("ranking") }
    }
    // The 48-hour challenges under way: one to play is never hidden behind another page.
    val going = state.challenges.filter { it.state(uid, now) !is Challenge.State.Over }
    if (going.isNotEmpty()) {
        Kicker("Défis en cours", DuelBlue.faint, Modifier.padding(top = 8.dp, start = 2.dp))
        Group {
            going.forEachIndexed { index, c ->
                if (index > 0) Divider()
                val other = c.theirs(uid)
                val status = c.state(uid, now)
                val code = c.code
                PersonRow(c.opponentName(uid), state.avatarOf(other.uid), state.signOf(other.uid), openLine(c, status, uid, now), link = c.isOpen) {
                    if (status == Challenge.State.YourTurn || status == Challenge.State.Playing) BlueButton(if (status == Challenge.State.Playing) "Reprendre" else "Jouer") { play(c) }
                    else if (c.isOpen && code != null) BlueButton("Partager") { Share.plain(context, ChallengeInvite.shareText(code)) }
                }
            }
        }
    }
    var asked by remember { mutableStateOf<LiveDuel?>(null) }
    val last = DuelLog.results(duels.log, uid, now).take(DuelLog.SHOWN)
    Kicker("Vos derniers duels", DuelBlue.faint, Modifier.padding(top = 8.dp, start = 2.dp))
    if (last.isEmpty()) BoltText(if (duels.ready) "Votre premier duel vous attend : ${DuelBolts.WIN} ⚡ pour une victoire." else "Chargement…", fontSize = 14.sp, color = DuelBlue.faint)
    else Group {
        val names = state.currentNames
        last.forEachIndexed { index, (duel, result) ->
            if (index > 0) Divider()
            val other = duel.theirs(uid)
            val name = names[other.uid] ?: other.name
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(name, state.avatarOf(other.uid), 38.dp, sign = state.signOf(other.uid))
                Column(Modifier.weight(1f)) {
                    Text(name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = when (result) { LiveDuel.Result.WON -> Palette.mint; LiveDuel.Result.LOST -> Palette.red; else -> DuelBlue.text })) {
                            append(when (result) { LiveDuel.Result.WON -> "Victoire"; LiveDuel.Result.LOST -> "Défaite"; else -> "Égalité" })
                        }
                        append(" · " + DuelLog.score(duel, uid))
                    }, fontSize = 12.sp, color = DuelBlue.faint, maxLines = 2)
                }
                val sent = duel.id in duels.revenged
                BlueButton(if (sent) "Envoyée" else "Revanche", Modifier.testTag("revenge").semantics { contentDescription = if (sent) "Revanche envoyée à $name" else "Revanche contre $name" },
                    enabled = !sent && sending == null, busy = sending == duel.id) { haptics.selection(); asked = duel }
            }
        }
    }
    // The clock of a 48-hour challenge starts at once: said before.
    asked?.let { duel ->
        val name = duel.theirs(uid).name
        AlertDialog({ asked = null }, containerColor = Palette.surfaceHigh,
            title = { Text("Revanche contre $name ?") },
            text = { Text("Vous jouez 5 mots tout de suite, puis $name a 48 h pour vous répondre.") },
            confirmButton = { TextButton({ asked = null; revenge(duel) }, Modifier.testTag("revengeGo")) { Text("Jouer") } },
            dismissButton = { TextButton({ asked = null }) { Text("Annuler") } })
    }
}

/** My Éclairs, victories and place; the whole card opens the ranking. */
@Composable
private fun Mine(state: AppViewModel, uid: String, open: () -> Unit) {
    val duels = state.duels
    val line = duels.rating
    Surface(open, Modifier.fillMaxWidth().testTag("duelMine"), shape = RoundedCornerShape(24.dp), color = Color.Transparent, border = DuelBlue.border, contentColor = Palette.foreground) {
        Row(Modifier.background(DuelBlue.card).padding(16.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(state.progress.username, state.avatarOf(uid), 56.dp, sign = state.signOf(uid))
            Column(Modifier.weight(1f)) {
                // One text: with big letters, "éclairs" goes under the number instead of breaking.
                BoltText(buildAnnotatedString {
                    withStyle(SpanStyle(fontFamily = Fonts.wordmark, fontWeight = FontWeight.Black, fontSize = 34.sp, color = Palette.accent)) { append(if (duels.ready) "${duels.bolts}" else "…") }
                    withStyle(SpanStyle(fontSize = 25.sp)) { append("\u00A0⚡") }
                    withStyle(SpanStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Palette.secondary)) { append(if (duels.bolts > 1) " éclairs" else " éclair") }
                }, lineHeight = 36.sp)
                val wins = line?.wins ?: 0; val losses = line?.losses ?: 0
                BoltText(if (!duels.ready) " " else if (line == null) "+${DuelBolts.WIN} ⚡ par victoire" else "$wins victoire${if (wins > 1) "s" else ""} · $losses défaite${if (losses > 1) "s" else ""}",
                    fontSize = 13.sp, color = DuelBlue.faint, modifier = Modifier.padding(top = 3.dp))
            }
            duels.standing?.let { standing ->
                Column(Modifier.background(Palette.fill1, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(place(standing.rank), fontFamily = Fonts.wordmark, fontWeight = FontWeight.Black, fontSize = 20.sp)
                    Text("sur ${standing.players}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = DuelBlue.faint)
                }
            }
        }
    }
}

@Composable
private fun Tile(title: String, line: String, modifier: Modifier, icon: ImageVector? = null, picto: Picto? = null, chip: String? = null, open: () -> Unit) {
    Surface(open, modifier, shape = RoundedCornerShape(22.dp), color = Palette.fill1, border = BorderStroke(1.dp, Palette.border), contentColor = Palette.foreground) {
        Column(Modifier.padding(14.dp).semantics(mergeDescendants = true) {}) {
            if (icon != null) Icon(icon, null, Modifier.size(24.dp), tint = DuelBlue.text)
            if (picto != null) PictoIcon(picto, DuelBlue.text, 24.dp)
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            Text(line, fontSize = 12.sp, color = DuelBlue.faint, modifier = Modifier.padding(top = 1.dp))
            if (chip != null) Text(chip, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Palette.mint, maxLines = 2, lineHeight = 13.sp,
                modifier = Modifier.padding(top = 7.dp).background(Palette.mint.copy(alpha = 0.13f), RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 4.dp))
        }
    }
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = Color.White.copy(alpha = 0.04f), border = BorderStroke(1.dp, Palette.fill1), contentColor = Palette.foreground) { Column(content = content) }
}

@Composable
private fun BlueButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(14.dp)).background(DuelBlue.color.copy(alpha = if (enabled || busy) 0.2f else 0.08f)).clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = DuelBlue.text)
        else Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (enabled) DuelBlue.text else DuelBlue.faint)
    }
}

// ---- A friend: live (5 words or one minute), or over 48 hours

@Composable
private fun Friend(code: String, setCode: (String) -> Unit, sending: String?, live: (String) -> Unit, join: (String) -> Unit, later: () -> Unit) {
    var chrono by rememberSaveable { mutableStateOf(false) }
    Kicker("En direct", DuelBlue.faint, Modifier.padding(top = 4.dp, start = 2.dp))
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Mode("5 mots", "Le plus rapide gagne", !chrono, Modifier.weight(1f).fillMaxHeight().testTag("modeWords")) { chrono = false }
        Mode("Chrono 1 min", "Le plus de mots gagne", chrono, Modifier.weight(1f).fillMaxHeight().testTag("modeChrono")) { chrono = true }
    }
    PrimaryButton("Envoyer un code à un ami", Modifier.testTag("liveLink")) { live(if (chrono) "link-chrono" else "link") }
    Text("Les mêmes mots pour les deux. Le duel démarre dès que votre ami rejoint.", fontSize = 13.sp, color = DuelBlue.faint, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Kicker("J’ai reçu un code", DuelBlue.faint, Modifier.padding(top = 10.dp, start = 2.dp))
    Group {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(code, { text -> setCode(text.uppercase().filter { it in ChallengeInvite.ALPHABET }.take(6)) },
                Modifier.weight(1f).testTag("joinCode"), singleLine = true, placeholder = { Text("Code reçu", color = Palette.tertiary) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { join(code) }),
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent, focusedBorderColor = Color.Transparent))
            BlueButton("Rejoindre", enabled = code.length == 6 && sending == null, busy = sending == "join") { join(code) }
        }
    }
    Kicker("Pas en même temps ?", DuelBlue.faint, Modifier.padding(top = 10.dp, start = 2.dp))
    Surface(later, Modifier.fillMaxWidth().testTag("laterChallenges"), shape = RoundedCornerShape(22.dp), color = Palette.fill1, border = BorderStroke(1.dp, Palette.fill1), contentColor = Palette.foreground) {
        Row(Modifier.heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 10.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Défi en différé (48 h)", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text("Chacun joue quand il veut, le meilleur chrono gagne.", fontSize = 12.sp, color = DuelBlue.faint)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Palette.tertiary)
        }
    }
}

@Composable
private fun Mode(title: String, line: String, chosen: Boolean, modifier: Modifier, choose: () -> Unit) {
    val haptics = rememberHaptics()
    Surface({ haptics.selection(); choose() }, modifier.semantics { selected = chosen }, shape = RoundedCornerShape(20.dp), color = if (chosen) DuelBlue.color.copy(alpha = 0.24f) else Palette.fill1,
        border = BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) DuelBlue.color else Palette.fill1), contentColor = Palette.foreground) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 13.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(line, fontSize = 12.sp, color = DuelBlue.faint, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun Later(state: AppViewModel, uid: String, now: Long, sending: String?, setSending: (String?) -> Unit, setMessage: (String?) -> Unit, play: (Challenge) -> Unit) {
    var friends by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(uid) {
        friends = runCatching { state.cloud.friends(uid) }.getOrDefault(emptyList())
        loading = false
    }
    Text("Votre chrono démarre dès que vous lancez le défi. Votre ami a 48 h pour jouer ; chaque mot passé ajoute 20 s.", fontSize = 13.sp, color = Palette.secondary)
    state.challengeTally().label?.let { Text("Votre bilan : $it", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DuelBlue.text) }
    LaterChallenges(state, uid, now, friends, loading, sending, setSending, setMessage, play)
}

// ---- The ranking

@Composable
private fun ColumnScope.Ranking(state: AppViewModel, uid: String) {
    val duels = state.duels
    var friends by rememberSaveable { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(friends, attempt) {
        failed = null
        try { duels.loadTop(state, friends) } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = CloudError.message(e) }
    }
    val hidden = state.hiddenPlayers
    val lines = (if (friends) duels.friends else duels.top)?.filter { it.uid !in hidden }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).background(Palette.fill1, RoundedCornerShape(16.dp)).padding(4.dp)) {
        for ((title, tab) in listOf("Tous" to false, "Amis" to true)) {
            val on = friends == tab
            Box(Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).then(if (on) Modifier.background(DuelBlue.color) else Modifier).clickable { friends = tab }
                .semantics { selected = on }, contentAlignment = Alignment.Center) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) Palette.ink else DuelBlue.faint)
            }
        }
    }
    when {
        failed != null && lines == null -> Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
            Text(failed ?: "", color = Palette.secondary, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 30.dp))
            TonalButton("Réessayer", Modifier.padding(top = 16.dp)) { attempt++ }
        }
        lines == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Palette.secondary) }
        lines.isEmpty() -> Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 30.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            BoltSign(48.dp)
            Text(if (friends) "Jouez un duel contre un ami : vous ouvrez ce classement." else "Gagnez un duel : la première place est à prendre !", color = Palette.secondary,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
        }
        else -> {
            // Equal in Éclairs, equal in place.
            fun rank(index: Int) = lines.indexOfFirst { it.bolts == lines[index].bolts } + 1
            val podium = lines.size >= 3
            LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("duelRankingList"), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 16.dp)) {
                if (podium) item { Podium(state, uid, lines.take(3), ::rank) }
                val rest = if (podium) lines.drop(3) else lines
                itemsIndexed(rest, key = { _, line -> line.uid }) { index, line ->
                    val shape = RoundedCornerShape(topStart = if (index == 0 && !podium) 22.dp else 0.dp, topEnd = if (index == 0 && !podium) 22.dp else 0.dp,
                        bottomStart = if (index == rest.lastIndex) 22.dp else 0.dp, bottomEnd = if (index == rest.lastIndex) 22.dp else 0.dp)
                    Column(Modifier.background(if (line.uid == uid) DuelBlue.color.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f), shape)) {
                        if (index > 0) Divider()
                        Line(state, line, "${rank(index + if (podium) 3 else 0)}", uid)
                    }
                }
            }
            // My own line stays in sight, whatever my place.
            val mine = duels.rating
            if (mine != null) {
                val rank = if (friends) lines.indexOfFirst { it.uid == uid }.takeIf { it >= 0 }?.let { rank(it) } else duels.standing?.rank
                Surface(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 10.dp).testTag("duelMyLine"), shape = RoundedCornerShape(20.dp), color = Color(0xFF2B3A55), contentColor = Palette.foreground,
                    border = BorderStroke(1.dp, DuelBlue.color), shadowElevation = 8.dp) { Line(state, mine, rank?.toString() ?: "–", uid) }
            } else Text("Jouez un duel pour entrer au classement.", fontSize = 13.sp, color = DuelBlue.faint, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp))
        }
    }
}

@Composable
private fun Line(state: AppViewModel, line: DuelRating, rank: String, uid: String) {
    // The player card of a touched line (1.7.3).
    var card by remember { mutableStateOf<PlayerCardInfo?>(null) }
    card?.let { PlayerCardSheet(state, it) { card = null } }
    Row(Modifier.fillMaxWidth().clickable { card = state.card(line.uid, line.name, line.avatar, line.sign, rating = line) }.padding(horizontal = 14.dp, vertical = 9.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Text(rank, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = DuelBlue.faint, modifier = Modifier.width(28.dp), maxLines = 1)
        Avatar(line.name, state.avatarOf(line.uid, line.avatar), 34.dp, sign = state.signOf(line.uid, line.avatar, line.sign))
        Column(Modifier.weight(1f)) {
            Text(if (line.uid == uid) "Vous" else line.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line.tally, fontSize = 12.sp, color = DuelBlue.faint)
        }
        BoltText(bolts(line.bolts), fontSize = 17.sp, fontWeight = FontWeight.Black, color = Palette.accent, maxLines = 1)
    }
}

/** The first three, the winner in the middle and higher. */
@Composable
private fun Podium(state: AppViewModel, uid: String, first: List<DuelRating>, rank: (Int) -> Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.Bottom) {
        for (index in listOf(1, 0, 2)) {
            val line = first[index]
            val top = index == 0
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                if (top) Icon(CrownIcon, null, Modifier.size(24.dp), tint = Palette.accent)
                Avatar(line.name, state.avatarOf(line.uid, line.avatar), if (top) 70.dp else 56.dp, if (top) Modifier.border(3.dp, Palette.accent, CircleShape) else Modifier,
                    sign = state.signOf(line.uid, line.avatar, line.sign))
                Text(if (line.uid == uid) "Vous" else line.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
                BoltText(bolts(line.bolts), fontSize = 16.sp, fontWeight = FontWeight.Black, color = Palette.accent)
                val tint = if (top) Palette.accent else DuelBlue.color
                Box(Modifier.padding(top = 7.dp).fillMaxWidth().heightIn(min = if (top) 84.dp else if (index == 1) 62.dp else 48.dp)
                    .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.32f), tint.copy(alpha = 0.07f))), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${rank(index)}", fontFamily = Fonts.wordmark, fontWeight = FontWeight.Black, fontSize = 23.sp, color = if (top) Palette.accent else DuelBlue.text)
                        Text(line.tally, fontSize = 10.sp, color = DuelBlue.faint, maxLines = 1)
                    }
                }
            }
        }
    }
}
