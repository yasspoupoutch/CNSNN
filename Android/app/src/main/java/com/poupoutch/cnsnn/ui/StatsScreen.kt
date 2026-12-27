package com.poupoutch.cnsnn.ui

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poupoutch.cnsnn.core.DailySchedule
import com.poupoutch.cnsnn.core.DailyScore
import com.poupoutch.cnsnn.core.LeaderboardEntry
import com.poupoutch.cnsnn.core.DuoGame
import com.poupoutch.cnsnn.core.DuoRecord
import com.poupoutch.cnsnn.core.Format
import com.poupoutch.cnsnn.core.ModeStat
import com.poupoutch.cnsnn.core.PlayMode
import com.poupoutch.cnsnn.core.records
import com.poupoutch.cnsnn.core.FriendCode
import com.poupoutch.cnsnn.core.FriendStanding
import com.poupoutch.cnsnn.core.Mistakes
import com.poupoutch.cnsnn.core.Site
import com.poupoutch.cnsnn.data.CloudError
import com.poupoutch.cnsnn.reminders.ChallengeWatch
import com.poupoutch.cnsnn.data.DailyRank
import com.poupoutch.cnsnn.state.AppViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.text.KeyboardActions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(state: AppViewModel) {
    // Opens on the ranking, like the iPhone (0 = Mes stats, 1 = Classement).
    var page by rememberSaveable { mutableIntStateOf(1) }
    // "Classement" on the home page.
    var seenRequest by rememberSaveable { mutableIntStateOf(state.leaderboardRequest) }
    LaunchedEffect(state.leaderboardRequest) { if (state.leaderboardRequest != seenRequest) { seenRequest = state.leaderboardRequest; page = 1 } }
    var refreshToken by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    PullToRefreshBox(refreshing, { scope.launch { refreshing = true; refreshToken++; state.refreshOfficial(); refreshing = false } }, Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ScreenTitle("Statistiques", Modifier.padding(top = 8.dp))
            // Classement first, then Mes stats, in the iPhone's order.
            SecondaryTabRow(1 - page, containerColor = androidx.compose.ui.graphics.Color.Transparent, divider = {}) {
                Tab(page == 1, { page = 1 }, text = { Text("Classement", fontWeight = FontWeight.SemiBold) })
                Tab(page == 0, { page = 0 }, text = { Text("Mes stats", fontWeight = FontWeight.SemiBold) })
            }
            if (page == 0) MyStats(state) else Leaderboard(state, refreshToken)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MyStats(state: AppViewModel) {
    val p = state.progress
    state.official?.let { entry ->
        SectionCard {
            Kicker("Mot du jour · officiel")
            // This week's words found and their time, as in the week's ranking.
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 10.dp)) {
                val week = entry.thisWeek()
                if (week != null) {
                    Text(weekDays(week), fontSize = 34.sp, fontWeight = FontWeight.Black)
                    Text("cette semaine, en " + Format.clock(week.timeMs), color = Palette.secondary, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
                } else Text("Pas encore joué cette semaine", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Palette.secondary)
            }
            Row(Modifier.padding(top = 12.dp)) {
                listOf("${entry.currentStreak()}" to "série", "${entry.bestStreak}" to "record de série",
                    "${Math.round(entry.successRate * 100)} %" to "réussite", Format.seconds(entry.bestTimeMs) to "meilleur temps").forEach { (v, l) ->
                    Column(Modifier.weight(1f)) {
                        Text(v, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                        Text(l, fontSize = 11.sp, color = Palette.tertiary, maxLines = 2)
                    }
                }
            }
        }
    }
    val words = state.wordsFound
    SectionCard {
        Text("Mots trouvés, tous les modes", fontSize = 13.sp, color = Palette.secondary)
        Text(Format.number(words), fontSize = 52.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp)
        // 1.7.1: the word milestones in place of the old Classique levels.
        val next = com.poupoutch.cnsnn.core.Progression.nextMilestone(words)
        if (next != null) {
            val reached = com.poupoutch.cnsnn.core.Progression.milestone(words)
            Row(Modifier.padding(top = 10.dp)) {
                Text(if (reached > 0) "Palier ${Format.number(reached)}" else "Premier palier", fontSize = 13.sp, color = Palette.secondary, modifier = Modifier.weight(1f))
                Text("Encore ${next - words} avant ${Format.number(next)}", fontSize = 13.sp, color = Palette.secondary)
            }
            GoldBar((words - reached) / (next - reached).coerceAtLeast(1).toFloat(), Modifier.padding(top = 8.dp))
        }
    }
    val tiles = listOf(
        "${p.attempts.size}" to "Cartes jouées", "${(p.successRate * 100).toInt()} %" to "Réussite · ${p.correctAnswers} trouvés",
        "${state.streak}" to "Série quotidienne", "${p.dailyWins}" to "Défis réussis",
        Format.seconds(p.bestTimeMs) to "Meilleur temps", Format.seconds(p.averageTimeMs) to "Temps moyen")
    tiles.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { pair.forEach { (v, l) -> StatTile(v, l, Modifier.weight(1f)) } }
    }
    SectionCard {
        Text("Mots du jour · 7 derniers jours", fontWeight = FontWeight.SemiBold)
        Row(Modifier.padding(top = 14.dp)) {
            val today = LocalDate.now(DailySchedule.zone)
            (6 downTo 0).forEach { offset ->
                val day = today.minusDays(offset.toLong())
                val attempt = p.attempts.firstOrNull { it.dailyKey == day.toString() }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(36.dp).background(when (attempt?.correct) { true -> Palette.mint; false -> Palette.red; null -> Palette.fill1 }, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center) {
                        when (attempt?.correct) {
                            true -> Icon(Icons.Filled.Check, "trouvé", Modifier.size(18.dp), tint = Palette.ink)
                            false -> Icon(Icons.Filled.Close, "raté", Modifier.size(18.dp), tint = Palette.ink)
                            null -> {}
                        }
                    }
                    Text(day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.FRENCH).uppercase(), fontSize = 12.sp, color = Palette.tertiary, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
    ModeRecordsCard(state)
    if (p.attempts.isEmpty()) Text("Votre première partie lance l’histoire.", color = Palette.secondary)
}

/** Personal records of Sprint, Survie and Double sens. They never reach a leaderboard. */
@Composable
private fun ModeRecordsCard(state: AppViewModel) {
    SectionCard {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Records personnels", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("hors classement", fontSize = 12.sp, color = Palette.tertiary)
        }
        PlayMode.entries.forEachIndexed { index, mode ->
            val r = state.progress.records(mode)
            val games = r.total(ModeStat.GAMES)
            val values = when (mode) {
                PlayMode.SPRINT -> listOf("${r.best(ModeStat.WORDS)}" to "mots max",
                    "${r.best(ModeStat.COMBO)}" to "meilleur combo", "$games" to if (games > 1) "parties" else "partie")
                PlayMode.SURVIVAL -> listOf("${maxOf(1, r.best(ModeStat.LEVEL))}" to "niveau max", "${r.best(ModeStat.WORDS)}" to "meilleur parcours",
                    "$games" to if (games > 1) "parties" else "partie")
                PlayMode.DUO -> {
                    val played = r.total(ModeStat.DUOS_PLAYED)
                    val best = r.best(ModeStat.DUO)
                    listOf((if (best == 0) "—" else "${DuoRecord.solved(best)}/${DuoGame.ROUNDS} · ${Format.clock(DuoRecord.seconds(best) * 1000)}") to "meilleure partie", "${r.total(ModeStat.PERFECT)}" to "parfaites",
                        "${if (played == 0) 0 else r.total(ModeStat.DUOS_SOLVED) * 100 / played} %" to "duos résolus", "$games" to if (games > 1) "parties" else "partie")
                }
            }
            if (index > 0) Box(Modifier.padding(top = 14.dp)) { Divider() }
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(mode.icon, null, Modifier.size(15.dp), tint = mode.tint)
                Text(mode.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Palette.secondary, modifier = Modifier.padding(start = 6.dp))
            }
            Row(Modifier.padding(top = 8.dp)) {
                values.forEach { (v, l) ->
                    Column(Modifier.weight(1f)) {
                        Text(v, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                        Text(l, fontSize = 11.sp, color = Palette.tertiary, maxLines = 2)
                    }
                }
            }
        }
    }
}

private enum class Board(val label: String) { TODAY("Aujourd’hui"), WEEK("Semaine"), GRID("Grille"), PHRASE("Phrase"), SPRINT("Sprint") }

/** "4/6 jours": words found this week out of the days gone (Monday is day 1). */
private fun weekDays(week: DailyScore.Week, day: String = DailySchedule.key()): String =
    "${week.found}/${DailyScore.dayOfWeek(day)} " + if (week.found > 1) "jours" else "jour"
private data class Line(val id: String, val name: String, val value: String, val detail: String? = null, val crown: Boolean = false, val avatar: Int? = null, val sign: String? = null)
/** A line of the week's ranking: days found, total time. */
private fun weekLine(p: LeaderboardEntry): Line {
    val week = p.thisWeek() ?: DailyScore.Week()
    return Line(p.uid, p.username, Format.clock(week.timeMs), weekDays(week) + " trouvés", avatar = p.avatar, sign = p.sign)
}
private fun words(count: Int): String = if (count == 1) "1 mot" else "$count mots"

@Composable
private fun Leaderboard(state: AppViewModel, refreshToken: Int) {
    if (state.uid == null) {
        SectionCard { Text("Connectez-vous à Internet pour voir le classement.", color = Palette.secondary) }; return
    }
    var board by rememberSaveable { mutableStateOf(Board.TODAY) }
    var seenToken by remember { mutableIntStateOf(refreshToken) }
    // Arriving on the page reads the ranking again (at most every 30 s), while switching boards or
    // coming back to the app keeps the copy of the last 3 minutes.
    var arrived by remember { mutableStateOf(false) }
    val today = state.rankings.today
    val players = state.rankings.players
    val myRank = state.rankings.myRank
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var suspending by remember { mutableStateOf<Line?>(null) }
    val scope = rememberCoroutineScope()
    // The player card of a touched line (1.7.3).
    var card by remember { mutableStateOf<PlayerCardInfo?>(null) }
    card?.let { PlayerCardSheet(state, it) { card = null } }
    fun place(rank: Int) = Format.ordinal(rank) + " " + when (board) {
        Board.TODAY -> "du jour"; Board.WEEK -> "de la semaine"; Board.SPRINT -> "au Sprint"; Board.GRID -> "à la Grille"; Board.PHRASE -> "à la Phrase"
    }
    /** The streak, where the week's lines (already read) know it. */
    fun streakOf(uid: String) = players.firstOrNull { it.uid == uid }?.currentStreak() ?: 0
    val haptics = rememberHaptics()
    /** Reads only the ranking on screen, and only when the kept copy is old (see AppViewModel.rankings). */
    suspend fun refresh() {
        if (state.isServerFull) { failed = true; return }
        // Kept 3 minutes; arriving on the page or a pull to refresh reads again after 30 s (see rankingIsStale).
        val pulled = refreshToken != seenToken
        val force = !arrived || pulled
        seenToken = refreshToken; arrived = true
        val day = DailySchedule.key()
        val key = when (board) { Board.TODAY -> "today-$day"; Board.GRID -> "grille-$day"; Board.PHRASE -> "phrase-$day"; Board.WEEK -> "week-$day"; Board.SPRINT -> "sprint" }
        // The Sprint ranking keeps its own 5 minutes (see AppViewModel.sprintRankingIsStale).
        val stale = { if (board == Board.SPRINT) state.sprintRankingIsStale(pulled) else state.rankingIsStale(key, force) }
        val summary = state.rankingIsStale("summary", force)
        if (!summary && !stale()) return
        loading = true; failed = false
        try {
            if (summary) {
                state.refreshOfficial()
                // Read first, then copy: the rankings may change while the server answers (the friend code).
                val rank = state.official?.let { state.cloud.weekRank(it, day) }
                val today = state.uid?.let { state.cloud.dayRank(it, day) }
                state.rankings = state.rankings.copy(myRank = rank, dayRank = today, dayRankDay = day)
                state.rankingRead("summary")
            }
            if (stale()) {
                when (board) {
                    Board.TODAY -> { val rows = state.cloud.dailyRanking(day); state.rankings = state.rankings.copy(today = rows) }
                    Board.GRID -> state.refreshDefiRanking(com.poupoutch.cnsnn.core.DefiKind.GRID, force = true)
                    Board.PHRASE -> state.refreshDefiRanking(com.poupoutch.cnsnn.core.DefiKind.PHRASE, force = true)
                    Board.WEEK -> {
                        val rows = state.cloud.weekPlayers(day)
                        // Outside the top 25: the lines around mine, under it (about 10 reads more, only for them).
                        val me = state.uid; val entry = state.official
                        val around = if (me != null && entry != null && rows.size >= 25 && rows.none { it.uid == me }) state.cloud.weekAround(entry, day) else null
                        state.rankings = state.rankings.copy(players = rows, weekAround = around)
                    }
                    Board.SPRINT -> {
                        val top = state.cloud.sprintTop()
                        // My own line only when the top 10 does not hold it (one read and one count).
                        val me = state.uid
                        val mine = if (me != null && top.none { it.uid == me }) state.cloud.sprintPlace(me) else null
                        state.rankings = state.rankings.copy(sprint = top, sprintMine = mine)
                    }
                }
                state.rankingRead(key)
            }
        } catch (e: Exception) { failed = true; state.note(e) } finally { loading = false }
    }
    val resumes = rememberResumeCount()
    LaunchedEffect(state.uid, refreshToken, board, resumes) { refresh() }

    val entry = state.official
    if (entry != null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val week = entry.thisWeek()
        // Today first, then the week, then the week's days (the streak stays in Mes stats).
        val day = state.rankings.dayRank
        StatTile(day?.first?.let { Format.ordinal(it) } ?: "—",
            day?.let { if (it.first == null) "mot du jour raté" else "du jour sur ${Format.number(it.second)}" } ?: "Rang du jour", Modifier.weight(1f))
        StatTile(myRank?.let { Format.ordinal(it.first) } ?: "—", myRank?.let { "de la semaine sur ${Format.number(it.second)}" } ?: "Rang de la semaine", Modifier.weight(1f))
        StatTile(week?.let { weekDays(it) } ?: "—", week?.let { "en " + Format.clock(it.timeMs) } ?: "cette semaine", Modifier.weight(1f))
    } else SectionCard { Text("Jouez le Mot du jour pour entrer au classement.", color = Palette.secondary) }

    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Board.entries.forEach { item ->
            FilterChip(board == item, { board = item }, { Text(item.label) }, shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Palette.foreground, selectedLabelColor = Palette.ink))
        }
    }
    if (state.isServerFull) Text(CloudError.serverFull(), fontSize = 13.sp, color = Palette.secondary, modifier = Modifier.padding(horizontal = 4.dp))
    message?.let { Text(it, fontSize = 13.sp, color = Palette.secondary) }
    // The rankings show only their first lines: says how many, so nobody looks for a missing name.
    Text(when (board) { Board.TODAY -> "Top 25 des plus rapides du jour"; Board.GRID -> "Top 25 de la Grille du jour (indices compris)"
        Board.PHRASE -> "Top 25 de la Phrase du jour (indices compris)"; Board.WEEK -> "Top 25 de la semaine"; Board.SPRINT -> "Top 10 du Sprint : le plus de mots en 90 secondes" },
        fontSize = 13.sp, color = Palette.secondary, modifier = Modifier.padding(horizontal = 4.dp))
    val hidden = state.hiddenPlayers
    val rows = when (board) {
        // The official time: a hint adds a minute.
        // A day's result keeps the pseudo of when it was played: the current one when known.
        // A word revealed by the last hint comes after every found one, with its own time.
        Board.TODAY -> state.currentNames.let { names -> today.map { Line(it.uid, names[it.uid] ?: it.username, Format.time(if (it.revealed) it.timeMs else it.scoreMs),
            if (it.revealed) "mot révélé" else Mistakes.text(it.wrongAnswers) + hintDetail(it.usedHint, it.usedVowels, it.usedLetters), avatar = it.avatar, sign = it.sign) } }
        // The most words found this week first, then the lowest total time.
        Board.GRID, Board.PHRASE -> (state.defiTop[(if (board == Board.GRID) "grille-" else "phrase-") + DailySchedule.key()] ?: emptyList()).let { top -> val names = state.currentNames; top.map {
            Line(it.uid, names[it.uid] ?: it.username, Format.time(it.timeMs), if (it.hints > 1) "${it.hints} indices" else if (it.hints == 1) "1 indice" else null, avatar = it.avatar, sign = it.sign) } }
        Board.WEEK -> players.map(::weekLine)
        Board.SPRINT -> state.rankings.sprint.mapIndexed { index, it -> Line(it.uid, it.username, words(it.best), crown = index == 0, avatar = it.avatar, sign = it.sign) }
    }.filter { it.id !in hidden }
    SectionCard(padding = 0.dp, radius = 24.dp) {
        if (rows.isEmpty()) EmptyLine(loading, if (failed) unavailable(state) else
            when (board) { Board.TODAY -> "Personne n’a encore trouvé le mot du jour."; Board.GRID -> "Personne n’a encore fini la Grille du jour."
                Board.PHRASE -> "Personne n’a encore trouvé la Phrase du jour."; Board.WEEK -> "Personne n’a encore joué cette semaine."
                Board.SPRINT -> "Aucun record pour le moment. Jouez un Sprint pour entrer au classement." })
        rows.forEachIndexed { index, row ->
            if (index > 0) Divider()
            val mine = row.id == state.uid
            var menu by remember(row.id) { mutableStateOf(false) }
            Box {
                RankRow(index, row.name, state.avatarOf(row.id, row.avatar), state.signOf(row.id, row.avatar, row.sign), mine, row.detail, row.value, crown = row.crown, badge = state.champions?.badge(row.id),
                    onClick = { haptics.selection(); card = state.card(row.id, row.name, row.avatar, row.sign, place(index + 1), streakOf(row.id)) },
                    onLongPress = { if (!mine) { haptics.selection(); menu = true } })
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Signaler ce pseudo") }, {
                        menu = false
                        scope.launch {
                            message = try { state.cloud.reportPlayer(row.id, row.name); "Merci, la modération va vérifier le pseudo de ${row.name}." }
                            catch (e: Exception) { CloudError.message(e) }
                        }
                    })
                    DropdownMenuItem({ Text("Masquer ce joueur") }, { menu = false; state.hide(row.id) })
                    if (state.isAdmin) DropdownMenuItem({ Text("Suspendre ce joueur", color = Palette.red) }, { menu = false; suspending = row })
                }
            }
        }
    }
    // 1.7.1 (Yasin 13 Dec): outside the week's top 25, "• • •" then my line with the 3 players just ahead and
    // the 5 just behind, so the next places to win are in sight.
    val around = state.rankings.weekAround
    val place = state.rankings.myRank?.first
    val me = state.official
    if (board == Board.WEEK && around != null && me != null && place != null && place > 25) {
        Text("• • •", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Palette.tertiary, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
        val lines = around.first.map(::weekLine) + weekLine(me) + around.second.map(::weekLine)
        val first = place - around.first.size
        SectionCard(padding = 0.dp, radius = 24.dp) {
            lines.forEachIndexed { index, row ->
                if (index > 0) Divider()
                RankRow(first + index - 1, row.name, state.avatarOf(row.id, row.avatar), state.signOf(row.id, row.avatar, row.sign), row.id == state.uid, row.detail, row.value,
                    badge = state.champions?.badge(row.id), onClick = { haptics.selection(); card = state.card(row.id, row.name, row.avatar, row.sign, place(first + index), streakOf(row.id)) }, onLongPress = {})
            }
        }
    }
    // The player's own Sprint record and place, when the top 10 does not show it.
    val sprintMine = state.rankings.sprintMine
    if (board == Board.SPRINT && sprintMine != null && rows.none { it.id == sprintMine.first.uid }) SectionCard(padding = 0.dp, radius = 24.dp) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(Format.ordinal(sprintMine.second), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Palette.tertiary, modifier = Modifier.width(36.dp))
            Text("Votre record", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(words(sprintMine.first.best), fontWeight = FontWeight.SemiBold)
        }
    }
    if (hidden.isNotEmpty()) TextButton(state::showAllPlayers) {
        Text((if (hidden.size == 1) "1 joueur masqué" else "${hidden.size} joueurs masqués") + " · Tout afficher", color = Palette.secondary)
    }
    Text("Appui long sur un joueur pour le signaler ou le masquer.", fontSize = 12.sp, color = Palette.tertiary)
    suspending?.let { row ->
        AlertDialog({ suspending = null }, title = { Text("Suspendre ${row.name} ?") },
            text = { Text("Le joueur disparaît des classements et ne peut plus jouer le mot du jour classé, proposer ni signaler. Ses résultats et ses stats sont conservés : en levant la suspension dans Modération, il retrouve tout.") },
            confirmButton = { TextButton({
                suspending = null
                scope.launch {
                    message = try { state.cloud.suspend(row.id, row.name, "Depuis le classement"); state.forgetRankings(); refresh(); "${row.name} est suspendu." } catch (e: Exception) { CloudError.message(e) }
                }
            }) { Text("Suspendre", color = Palette.red) } },
            dismissButton = { TextButton({ suspending = null }) { Text("Annuler") } })
    }
}

@Composable
private fun EmptyLine(loading: Boolean, text: String) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (loading) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Palette.secondary); Spacer(Modifier.width(10.dp)) }
        Text(if (loading) "Chargement…" else text, fontSize = 14.sp, color = Palette.tertiary)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RankRow(index: Int, name: String, color: Int, sign: String?, mine: Boolean, detail: String?, value: String, valueColor: androidx.compose.ui.graphics.Color = Palette.foreground,
                    extra: String? = null, crown: Boolean = false, badge: Pair<Int, Boolean>? = null, onClick: () -> Unit = {}, onLongPress: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(if (mine) Palette.fill1 else androidx.compose.ui.graphics.Color.Transparent)
        .combinedClickable(onClick = onClick, onClickLabel = "Voir sa carte", onLongClick = onLongPress, onLongClickLabel = "Options").heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(Format.ordinal(index + 1), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (index < 3) Palette.foreground else Palette.tertiary, modifier = Modifier.width(36.dp))
        Avatar(name, color, 32.dp, sign = sign)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The name takes the room it needs, the badge, crown and "vous" stay whole after it (Yasin 7 Dec: "Antoi…").
                Text(name, fontWeight = if (mine) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                // The Sprint record holder.
                if (crown) Icon(CrownIcon, "détient le record", tint = Palette.accent, modifier = Modifier.padding(start = 6.dp).size(15.dp))
                // The Mot d'or badge (meta/champions.badges).
                if (badge != null) TappableBadge(badge.first, badge.second, 18.dp, Modifier.padding(start = 6.dp, end = if (badge.second) 6.dp else 0.dp))
                if (mine) Text("vous", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Palette.secondary, modifier = Modifier.padding(start = 6.dp))
            }
            if (!detail.isNullOrEmpty()) Text(detail, fontSize = 12.sp, color = Palette.tertiary, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (!extra.isNullOrEmpty()) Text(extra, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Duel.soft, maxLines = 1)
        }
        // Never on two lines, whatever the pseudo beside it (Yasin 14 Dec, S9: "Salim Ibrahim" + badge at the Sprint).
        Text(value, fontWeight = FontWeight.SemiBold, color = valueColor, maxLines = 1, softWrap = false)
    }
}

/**
 * Profil > Mes amis (1.7: the Amis tab gave its place to Défi): the friend code and the friends ranked on
 * today's Mot du jour. Challenges stay on the home page.
 */
@Composable
fun FriendsScreen(state: AppViewModel) {
    var refreshToken by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (state.uid == null) SectionCard(Modifier.testTag("friends.offline")) { Text("Connectez-vous à Internet pour ajouter vos amis et les défier.", color = Palette.secondary) }
        else FriendsBoard(state, refreshToken)
        Spacer(Modifier.height(24.dp))
    }
}

/** The player and the friends added with a 6-character code, ranked on today's Mot du jour. */
@Composable
private fun FriendsBoard(state: AppViewModel, refreshToken: Int) {
    // The player card of a touched friend (1.7.3).
    var card by remember { mutableStateOf<PlayerCardInfo?>(null) }
    card?.let { PlayerCardSheet(state, it) { card = null } }
    var seenToken by remember { mutableIntStateOf(refreshToken) }
    var reload by remember { mutableIntStateOf(0) }
    val rows = state.rankings.friends
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val uid = state.uid ?: return
    val name = state.progress.username.ifEmpty { "Joueur" }
    /** Two reads per friend: kept a few minutes like the other rankings (see AppViewModel.rankings). */
    suspend fun refresh() {
        if (state.isServerFull) { failed = true; return }
        // Kept 3 minutes; a pull to refresh reads again after 30 s (see rankingIsStale).
        val force = refreshToken != seenToken
        seenToken = refreshToken
        val key = "friends-" + DailySchedule.key()
        // A friend who typed my code since the last read: one count, then the list at once.
        if (!state.rankingIsStale(key, force)) {
            val count = runCatching { state.cloud.friendCount(uid) }.getOrNull()
            if (count == null || count == state.rankings.friendCount) return
        }
        loading = true; failed = false
        try {
            // Read first, then copy: the friend code may arrive while the server answers.
            val friends = state.cloud.friendsBoard(uid, name, DailySchedule.key())
            val count = runCatching { state.cloud.friendCount(uid) }.getOrNull()
            state.rankings = state.rankings.copy(friends = friends, friendCount = count)
            state.rankingRead(key)
            state.refreshChallenges(force)
        } catch (e: Exception) { failed = true; state.note(e) } finally { loading = false }
    }
    // A friend added here: the ranking was marked to read again, so this reads it at once.
    val resumes = rememberResumeCount()
    LaunchedEffect(uid, refreshToken, reload, resumes) { state.refreshFriendRequests(force = refreshToken != 0); refresh() }

    // 1.7.3: the friend requests sent to me from a player card.
    if (state.friendRequestsIn.isNotEmpty()) {
        var answering by remember { mutableStateOf<String?>(null) }
        fun answer(request: com.poupoutch.cnsnn.data.FriendRequest, accept: Boolean) {
            if (answering != null) return
            answering = request.id; message = null
            scope.launch {
                try { if (accept) { state.acceptFriendRequest(request); reload++ } else state.refuseFriendRequest(request) }
                catch (e: Exception) { message = CloudError.message(e) }
                answering = null
            }
        }
        Kicker("Demandes d’ami", Palette.tertiary, Modifier.padding(start = 4.dp))
        SectionCard(padding = 0.dp, radius = 22.dp) {
            state.friendRequestsIn.forEachIndexed { index, request ->
                if (index > 0) Divider()
                Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatar(request.fromName, state.avatarOf(request.from), 32.dp, sign = state.signOf(request.from))
                    Text(request.fromName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    androidx.compose.material3.TextButton({ answer(request, false) }, enabled = answering == null, modifier = Modifier.testTag("friendRequest.refuse")) {
                        Text("Refuser", color = Palette.secondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    androidx.compose.material3.Button({ answer(request, true) }, enabled = answering == null, shape = RoundedCornerShape(50), modifier = Modifier.testTag("friendRequest.accept")) {
                        Text("Accepter", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
    FriendCodeCards(state) { reload++ }
    message?.let { Text(it, fontSize = 13.sp, color = Palette.secondary, modifier = Modifier.padding(horizontal = 4.dp)) }
    SectionCard(padding = 0.dp, radius = 24.dp) {
        if (rows.size <= 1) EmptyLine(loading, if (failed) unavailable(state) else "Ajoutez un ami avec son code pour comparer vos temps chaque jour.")
        else rows.forEachIndexed { index, row ->
            if (index > 0) Divider()
            val mine = row.uid == uid
            var menu by remember(row.uid) { mutableStateOf(false) }
            val today = row.today
            Box {
                RankRow(index, row.username, state.avatarOf(row.uid, row.avatar), state.signOf(row.uid, row.avatar, row.sign), mine,
                    listOfNotNull(row.week?.let { "semaine " + weekDays(it) + " · " + Format.clock(it.timeMs) } ?: "pas joué cette semaine", if (row.streak > 0) "série ${row.streak}" else null,
                        if (today?.correct == true) Mistakes.text(row.todayWrong ?: 0) else null, if (today?.correct == true && row.todayHint) "indice" else null).joinToString(" · "),
                    when { today == null -> "pas joué"; today.correct -> Format.time(row.todayScoreMs ?: today.timeMs); else -> "raté" },
                    if (today?.correct == true) Palette.foreground else Palette.tertiary,
                    // Friend challenges: "2 victoires · 1 défaite" against this friend.
                    extra = if (mine) null else state.challengeTally(row.uid).label, badge = state.champions?.badge(row.uid),
                    onClick = { card = state.card(row.uid, row.username, row.avatar, row.sign, streak = row.streak) }) { if (!mine) menu = true }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Retirer de mes amis", color = Palette.red) }, {
                        menu = false
                        scope.launch {
                            try { state.cloud.removeFriend(uid, row.uid); state.rankings = state.rankings.copy(friends = rows.filter { it.uid != row.uid }, friendCount = state.rankings.friendCount?.minus(1)) } catch (e: Exception) { message = CloudError.message(e) }
                        }
                    })
                }
            }
        }
    }
}

/** The player's friend code to share, and the field to type a friend's: in the Amis tab. */
@Composable
fun FriendCodeCards(state: AppViewModel, added: () -> Unit = {}) {
    val code = state.rankings.friendCode
    var friendCode by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    val uid = state.uid ?: return
    val name = state.progress.username.ifEmpty { "Joueur" }
    // One read the first time (the code is kept with the rankings), one write if the player has none yet.
    LaunchedEffect(uid) {
        if (state.rankings.friendCode == null) runCatching { state.cloud.friendCode(uid, name) }.onSuccess { state.rankings = state.rankings.copy(friendCode = it) }
    }
    fun add() {
        if (friendCode.length != 6 || busy) return
        busy = true; message = null; focus.clearFocus()
        scope.launch {
            try {
                val friend = state.cloud.addFriendByCode(friendCode, uid, name)
                friendCode = ""; message = "$friend fait partie de vos amis."; haptics.success()
                ChallengeWatch.setActive(context, true); state.forgetFriendsRanking(); added()
            } catch (e: Exception) { message = CloudError.message(e); haptics.retry() } finally { busy = false }
        }
    }

    SectionCard(radius = 24.dp, padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Votre code ami", fontSize = 13.sp, color = Palette.secondary)
                Text(code ?: "······", fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 3.sp)
            }
            code?.let { c ->
                IconButton({
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, Site.friendInvite(c)), null))
                }) { Icon(Icons.Filled.Share, "Partager mon code") }
            }
        }
    }
    SectionCard(radius = 24.dp, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(friendCode, { friendCode = FriendCode.normalize(it) }, Modifier.weight(1f).testTag("friend-code-field"), singleLine = true,
                placeholder = { Text("Code d’un ami") }, textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }), shape = RoundedCornerShape(14.dp))
            Button(::add, enabled = friendCode.length == 6 && !busy, shape = RoundedCornerShape(24.dp)) { Text("Ajouter") }
        }
        message?.let { Text(it, fontSize = 13.sp, color = Palette.secondary, modifier = Modifier.padding(top = 8.dp)) }
    }
}

private fun unavailable(state: AppViewModel): String =
    if (state.isServerFull) "Classement en pause : nouvel essai dans quelques minutes." else "Classement indisponible hors connexion."

/** Counts the returns to the app while this screen is shown, so the ranking on screen reads again. */
@Composable
private fun rememberResumeCount(): Int {
    var count by remember { mutableIntStateOf(0) }
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        var started = false
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            // The first resume is the screen opening, already read.
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { if (started) count++ else started = true }
        }
        lifecycle.addObserver(observer); onDispose { lifecycle.removeObserver(observer) }
    }
    return count
}

/** The hints a player took on the day: vowels 30 s, sentence 30 s more (a minute alone for older versions), each placed vowel 30 s. */
fun hintDetail(usedHint: Boolean, usedVowels: Boolean, letters: Int = 0): String {
    val ms = DailyScore.penaltyMs(usedHint, usedVowels, letters)
    if (ms == 0) return ""
    return (if (letters > 0 || (usedHint && usedVowels)) " · indices " else if (usedHint) " · indice " else " · voyelles ") + hintCost(ms)
}
