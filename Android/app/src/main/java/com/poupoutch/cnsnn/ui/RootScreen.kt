package com.poupoutch.cnsnn.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.poupoutch.cnsnn.core.Category
import com.poupoutch.cnsnn.core.CommunityRules
import com.poupoutch.cnsnn.core.Difficulty
import com.poupoutch.cnsnn.core.GameMode
import com.poupoutch.cnsnn.core.PlayMode
import com.poupoutch.cnsnn.core.Site
import com.poupoutch.cnsnn.core.hasPlayedAFirstGame
import com.poupoutch.cnsnn.core.pseudoOfferDue
import androidx.compose.ui.platform.testTag
import com.poupoutch.cnsnn.reminders.Reminders
import com.poupoutch.cnsnn.state.AppViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.poupoutch.cnsnn.data.CloudError
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.rememberCoroutineScope

private const val LAUNCH_WORD = "CONSONNE"

@Composable
fun RootScreen(state: AppViewModel) {
    var introDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!introDone) { delay(introDurationMs(LAUNCH_WORD)); introDone = true } }
    Box(Modifier.fillMaxSize()) {
        AmbientBackground()
        val screen = when {
            !introDone || state.isRestoring -> 0
            state.progress.username.isNotEmpty() -> 2
            else -> 1
        }
        AnimatedContent(screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "root") { page ->
            when (page) {
                0 -> LaunchScreen(loading = introDone)
                // 1.7.1: no welcome page any more. The player gets an automatic pseudo and lands straight in the
                // playable tutorial (three words), which also offers "J’ai déjà un compte".
                1 -> { LaunchScreen(loading = true); LaunchedEffect(Unit) { if (!state.isBusy) state.start() } }
                else -> AppNavigation(state)
            }
        }
    }
    // Players from before the community rules accept them once before playing on.
    if (introDone && !state.isRestoring && CommunityRules.mustAccept(state.progress)) RulesAcceptance(accept = state::acceptRules)
    state.error?.let { message ->
        AlertDialog(onDismissRequest = { state.error = null }, confirmButton = { TextButton({ state.error = null }) { Text("Compris") } },
            title = { Text("CNSNN") }, text = { Text(message) })
    }
    // A friend link: added once there is an account, then said in a dialog.
    LaunchedEffect(state.friendInviteCode, state.uid) { state.acceptFriendInvite() }
    state.friendInviteResult?.let { message ->
        AlertDialog(onDismissRequest = { state.friendInviteResult = null }, confirmButton = { TextButton({ state.friendInviteResult = null }) { Text("OK") } },
            title = { Text("Ami") }, text = { Text(message) })
    }
}

@Composable
private fun LaunchScreen(loading: Boolean) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        VowelWord(LAUNCH_WORD, Type.wordmark(50), once = true)
        Spacer(Modifier.height(24.dp))
        CircularProgressIndicator(Modifier.size(28.dp).alpha(if (loading) 1f else 0f), color = Palette.secondary, strokeWidth = 2.5.dp)
    }
}

// ---- Navigation: the four tabs, and the game in full screen over them.

@Composable
private fun AppNavigation(state: AppViewModel) {
    val nav = rememberNavController()
    // The Duel screen, a live duel or the tournament, asked from anywhere.
    LaunchedEffect(state.liveDuelRequest) {
        val start = state.liveDuelRequest ?: return@LaunchedEffect
        state.liveDuelRequest = null
        // "challenge:<id>": a 48-hour challenge just sent from a player card (1.7.3).
        nav.navigate(when {
            start == "tournament" -> "tournament"; start == "hub" -> "duel"
            start.startsWith("challenge:") -> "challenge/" + start.removePrefix("challenge:")
            else -> "live/$start"
        }) { launchSingleTop = true }
    }
    // 1.7.1 progression: what is open when a game opens, compared once back on the home page (a Défi chain keeps the first).
    DisposableEffect(nav) {
        val listener = androidx.navigation.NavController.OnDestinationChangedListener { _, destination, _ ->
            val route = destination.route ?: return@OnDestinationChangedListener
            if (route == "main") state.collectMoments()
            else if (route != "tutorial" && state.progressionBefore == null) state.progressionBefore = state.progressionSnapshot()
        }
        nav.addOnDestinationChangedListener(listener)
        onDispose { nav.removeOnDestinationChangedListener(listener) }
    }
    // 1.7.1: "Jouer la Phrase" / "Jouer la Grille" on the daily word's result, once the game has closed.
    val current by nav.currentBackStackEntryAsState()
    LaunchedEffect(current?.destination?.route, state.classicAfterGame) {
        if (!state.classicAfterGame || current?.destination?.route != "main") return@LaunchedEffect
        state.classicAfterGame = false
        delay(350)
        nav.navigate("game/${GameMode.CLASSIC.name}?category=&difficulty=")
    }
    LaunchedEffect(current?.destination?.route, state.defiAfterDaily) {
        val kind = state.defiAfterDaily ?: return@LaunchedEffect
        if (current?.destination?.route != "main") return@LaunchedEffect
        state.defiAfterDaily = null
        delay(350)
        nav.navigate("defi/${kind.key}")
    }
    NavHost(nav, startDestination = "main",
        enterTransition = { slideInHorizontally { it / 3 } + fadeIn() }, exitTransition = { fadeOut() },
        popEnterTransition = { fadeIn() }, popExitTransition = { slideOutHorizontally { it / 3 } + fadeOut() }) {
        composable("main") {
            MainShell(state, { mode, category, difficulty ->
                nav.navigate("game/${mode.name}?category=${category?.name ?: ""}&difficulty=${difficulty?.name ?: ""}")
            }, { mode -> nav.navigate("mode/${mode.key}") }, { id -> nav.navigate("challenge/$id") }, { day -> nav.navigate(if ('/' in day) "defi/$day" else "catchup/$day") },
                { nav.navigate("tutorial") }, { kind -> nav.navigate("defi/${kind.key}") }, { nav.navigate("illimite") })
        }
        // Grilles en illimité: "Grille suivante" opens a new one in its place.
        composable("illimite") {
            GridGameScreen(state, { following -> nav.popBackStack(); if (following != null) nav.navigate("illimite") }, endless = true) { nav.popBackStack() }
        }
        // The Grille and the Phrase of the Défi du jour (1.7); "Continuer le défi" opens the other one in its place.
        composable("defi/{kind}", arguments = listOf(navArgument("kind") { type = NavType.StringType })) { entry ->
            val kind = entry.arguments?.getString("kind")
            val next: (com.poupoutch.cnsnn.core.DefiKind?) -> Unit = { following ->
                nav.popBackStack()
                if (following != null) nav.navigate("defi/${following.key}")
            }
            // 1.7.2: the whole défi done, "Jouer en Classique" opens a Classique game (all themes) in its place.
            val classic = { nav.popBackStack(); nav.navigate("game/${GameMode.CLASSIC.name}?category=&difficulty=") }
            if (kind == com.poupoutch.cnsnn.core.DefiKind.PHRASE.key) PhraseGameScreen(state, next, playClassic = classic) { nav.popBackStack() }
            else GridGameScreen(state, next, playClassic = classic) { nav.popBackStack() }
        }
        // A missed Grille or Phrase of this week ("grille/2026-12-08" from the home card's week), 5 minutes more.
        composable("defi/{kind}/{day}", arguments = listOf(navArgument("kind") { type = NavType.StringType }, navArgument("day") { type = NavType.StringType })) { entry ->
            val day = entry.arguments?.getString("day")
            val next: (com.poupoutch.cnsnn.core.DefiKind?) -> Unit = { nav.popBackStack() }
            if (entry.arguments?.getString("kind") == com.poupoutch.cnsnn.core.DefiKind.PHRASE.key) PhraseGameScreen(state, next, catchUpDay = day) { nav.popBackStack() }
            else GridGameScreen(state, next, catchUpDay = day) { nav.popBackStack() }
        }
        composable("tutorial") {
            // "À vous de jouer": the real daily game opens in its place.
            // "Jouer le Mot du jour": the real daily game opens in its place.
            PlayableTutorialScreen(state) { play ->
                state.local.tutorialSeen = true
                nav.popBackStack()
                if (play) nav.navigate("game/${GameMode.DAILY.name}?category=&difficulty=")
            }
        }
        composable("catchup/{day}", arguments = listOf(navArgument("day") { type = NavType.StringType })) { entry ->
            GameScreen(state, GameMode.DAILY, null, null, catchUpDay = entry.arguments?.getString("day")) { nav.popBackStack() }
        }
        composable("challenge/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            ChallengeScreen(state, entry.arguments?.getString("id") ?: "") { nav.popBackStack() }
        }
        composable("live/{start}", arguments = listOf(navArgument("start") { type = NavType.StringType })) { entry ->
            LiveDuelScreen(state, entry.arguments?.getString("start") ?: "random", playChallenge = { nav.popBackStack(); nav.navigate("challenge/$it") }) { nav.popBackStack() }
        }
        composable("duel") {
            DuelHubScreen(state, live = { nav.navigate("live/$it") }, play = { nav.navigate("challenge/${it.id}") }) { nav.popBackStack() }
        }
        composable("tournament") { TournamentScreen(state, play = { nav.navigate("tournament/$it") }) { nav.popBackStack() } }
        composable("tournament/{round}", arguments = listOf(navArgument("round") { type = NavType.IntType })) { entry ->
            TournamentPlayScreen(state, entry.arguments?.getInt("round") ?: 1) { nav.popBackStack() }
        }
        composable("mode/{mode}", arguments = listOf(navArgument("mode") { type = NavType.StringType })) { entry ->
            val mode = PlayMode.of(entry.arguments?.getString("mode")) ?: PlayMode.SPRINT
            ModeScreen(state, mode) { nav.popBackStack() }
        }
        composable("game/{mode}?category={category}&difficulty={difficulty}", arguments = listOf(
            navArgument("mode") { type = NavType.StringType },
            navArgument("category") { type = NavType.StringType; defaultValue = "" },
            navArgument("difficulty") { type = NavType.StringType; defaultValue = "" },
        )) { entry ->
            val args = entry.arguments!!
            GameScreen(state, GameMode.valueOf(args.getString("mode")!!),
                Category.entries.firstOrNull { it.name == args.getString("category") },
                Difficulty.entries.firstOrNull { it.name == args.getString("difficulty") },
                openAfter = { route -> nav.popBackStack(); if (route.isNotEmpty()) nav.navigate(route) }) { nav.popBackStack() }
        }
    }
}

private enum class Tab(val label: String, val picto: Picto) {
    PLAY("Jouer", Picto.PLAY),
    DEFI("Défi", Picto.DEFI),
    STATS("Stats", Picto.STATS),
    PROFILE("Profil", Picto.PROFILE),
}

@Composable
private fun MainShell(state: AppViewModel, play: (GameMode, Category?, Difficulty?) -> Unit, playMode: (PlayMode) -> Unit, playChallenge: (String) -> Unit,
                      playCatchUp: (String) -> Unit, playTutorial: () -> Unit, playDefi: (com.poupoutch.cnsnn.core.DefiKind) -> Unit,
                      playEndless: () -> Unit = {}) {
    var tab by rememberSaveable { mutableStateOf(Tab.PLAY) }
    // The colours and signs unlocked by the Défi du jour follow the progress.
    LaunchedEffect(state.progress) { AvatarSign.defisDone = com.poupoutch.cnsnn.core.DefiProgress.completedDays(state.progress) }
    // "Continuer le défi" at the end of the Mot du jour.
    var seenDefi by rememberSaveable { mutableStateOf(state.defiRequest) }
    LaunchedEffect(state.defiRequest) { if (state.defiRequest != seenDefi) { seenDefi = state.defiRequest; tab = Tab.DEFI } }
    // 1.7.1: the daily reminder tapped: today's word at once (only the home page once it is played).
    var seenDaily by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(state.dailyRequest, state.progress.username) {
        if (state.dailyRequest == seenDaily || state.progress.username.isEmpty()) return@LaunchedEffect
        seenDaily = state.dailyRequest
        tab = Tab.PLAY
        if (!com.poupoutch.cnsnn.core.DefiProgress.dailyDone(state.progress, com.poupoutch.cnsnn.core.DailySchedule.key())) play(GameMode.DAILY, null, null)
    }
    // 1.7: the Défi tab shown once, with a halo, to players who already knew the app.
    var defiTab by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var defiIntro by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Once per launch at most (not each time the home page comes back from a game), never in interface tests.
        if (DefiIntroOverlayState.asked || isTesting()) return@LaunchedEffect
        DefiIntroOverlayState.asked = true
        if (!state.local.defiIntroSeen && (state.local.tutorialSeen || state.progress.attempts.isNotEmpty())) { delay(800); if (tab != Tab.DEFI) defiIntro = true }
    }
    LaunchedEffect(tab) { if (tab == Tab.DEFI) { state.local.defiIntroSeen = true; defiIntro = false } }
    // "Classement" on the home page.
    var seenRequest by rememberSaveable { mutableStateOf(state.leaderboardRequest) }
    LaunchedEffect(state.leaderboardRequest) { if (state.leaderboardRequest != seenRequest) { seenRequest = state.leaderboardRequest; tab = Tab.STATS } }
    // "Proposer un mot" on the daily result: the form lives in Profil.
    var seenPropose by rememberSaveable { mutableStateOf(state.proposeRequest) }
    LaunchedEffect(state.proposeRequest) { if (state.proposeRequest != seenPropose) { seenPropose = state.proposeRequest; tab = Tab.PROFILE } }
    var seenRename by rememberSaveable { mutableStateOf(state.renameRequest) }
    LaunchedEffect(state.renameRequest) { if (state.renameRequest != seenRename) { seenRename = state.renameRequest; tab = Tab.PROFILE } }
    // A challenge link opened the app: back to the home page, whose sheet joins it.
    LaunchedEffect(state.inviteCode) { if (state.inviteCode != null) tab = Tab.PLAY }
    val holder = rememberSaveableStateHolder()
    val haptics = rememberHaptics()
    // The first-launch tutorial, over the navigation bar, pointing at the daily card.
    val targets = remember { TutorialTargets() }
    var tutorial by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!state.local.tutorialSeen && state.progress.attempts.isEmpty() && state.inviteCode == null) { delay(200); tab = Tab.PLAY; playTutorial() }
    }
    var seenTutorialRequest by rememberSaveable { mutableStateOf(state.tutorialRequest) }
    LaunchedEffect(state.tutorialRequest) { if (state.tutorialRequest != seenTutorialRequest) { seenTutorialRequest = state.tutorialRequest; tab = Tab.PLAY; playTutorial() } }
    if (GoldTestHooks.demo) GoldWordDemo(state)
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalTutorialTargets provides targets) {
            Scaffold(containerColor = androidx.compose.ui.graphics.Color.Transparent, bottomBar = {
                // A holiday: its edge (snow) along the top of the bar.
                NavigationBar(Modifier.holidayPicture(Holiday.of(com.poupoutch.cnsnn.core.DailySchedule.key()), Holiday.Spot.EDGE, null,
                    Alignment.TopCenter, y = (-8).dp, inset = 18.dp), containerColor = Palette.surface.copy(alpha = 0.94f), tonalElevation = 0.dp) {
                    Tab.entries.forEach { item ->
                        val selected = tab == item
                        NavigationBarItem(selected, onClick = { if (!selected) haptics.selection(); tab = item },
                            modifier = if (item == Tab.DEFI) Modifier.boundsTo { defiTab = it } else Modifier,
                            // On the gold pill of the selected tab, the gold detail turns dark so it stays visible.
                            icon = {
                                Box {
                                    PictoIcon(item.picto, LocalContentColor.current, 24.dp, gold = if (selected) Palette.onAccent else Palette.accent)
                                    // A holiday: its small picture on the Défi tab (drawn only, nothing to measure).
                                    if (item == Tab.DEFI) Box(Modifier.matchParentSize().holidayPicture(Holiday.of(com.poupoutch.cnsnn.core.DailySchedule.key()),
                                        Holiday.Spot.TAB, 16.dp, Alignment.TopEnd, x = 10.dp, y = (-6).dp))
                                }
                            },
                            label = { Text(item.label, fontWeight = FontWeight.SemiBold) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Palette.onAccent, indicatorColor = Palette.accent,
                                selectedTextColor = Palette.foreground, unselectedIconColor = Palette.tertiary, unselectedTextColor = Palette.tertiary))
                    }
                }
            }) { padding ->
                AnimatedContent(tab, Modifier.padding(padding).readableWidth(), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tabs") { page ->
                    holder.SaveableStateProvider(page.name) {
                        when (page) {
                            Tab.PLAY -> HomeScreen(state, play, playMode, playChallenge, playCatchUp, playDefi, playEndless)
                            Tab.STATS -> StatsScreen(state)
                            Tab.DEFI -> DefiScreen(state, { play(GameMode.DAILY, null, null) }, playDefi)
                            Tab.PROFILE -> ProfileScreen(state)
                        }
                    }
                }
            }
        }
        androidx.compose.animation.AnimatedVisibility(defiIntro && !tutorial, enter = fadeIn(), exit = fadeOut()) {
            DefiIntroOverlay(defiTab) { tab = Tab.DEFI }
        }
        androidx.compose.animation.AnimatedVisibility(tutorial, enter = fadeIn(), exit = fadeOut()) {
            TutorialOverlay(targets, play = { tutorial = false; playTutorial() }, skip = { state.local.tutorialSeen = true; tutorial = false })
        }
    }
    // 1.7.1 (Yasin 13 Dec): no pseudo window any more; day 1 = the reminder at the first return home,
    // the ad question at the next one.
    val reminderFirst = !state.askedThisLaunch && state.progress.hasPlayedAFirstGame && (state.reminderPending || (!isTesting() && state.local.reminderOfferDue))
    // New players only, once, back on the home page after a game (never at launch, never with another question):
    // may the app tell Meta that its ads brought a player? (ads/AdMeasurement.kt; audit 6 Dec, Yasin)
    val context = LocalContext.current
    var askAds by remember { mutableStateOf(false) }
    LaunchedEffect(state.progress.hasPlayedAFirstGame, reminderFirst, state.moments.isEmpty()) {
        if (!state.askedThisLaunch && !reminderFirst && state.moments.isEmpty() && state.progress.hasPlayedAFirstGame && com.poupoutch.cnsnn.ads.AdMeasurement.shouldAsk(context)) {
            delay(600)
            if (state.askedThisLaunch) return@LaunchedEffect
            state.askedThisLaunch = true; askAds = true
        }
    }
    if (askAds) {
        fun answer(on: Boolean) { com.poupoutch.cnsnn.ads.AdMeasurement.set(context, on); askAds = false }
        AlertDialog(onDismissRequest = { answer(false) }, title = { Text(com.poupoutch.cnsnn.ads.AdMeasurement.TITLE) },
            text = { Text(com.poupoutch.cnsnn.ads.AdMeasurement.QUESTION) },
            confirmButton = { TextButton({ answer(true) }) { Text("Oui, d’accord") } },
            dismissButton = { TextButton({ answer(false) }, Modifier.testTag("ads.no")) { Text("Non merci") } })
    }
    ReminderOffer(state, due = reminderFirst, paused = askAds || state.moments.isNotEmpty())
    ReviewOffer(state)
    // A new Mot d'or badge (Monday's update of meta/champions): its moment, once (the first value is taken silently).
    val myBadge = state.champions?.let { c -> state.uid?.let { c.badge(it)?.first ?: 0 } }
    LaunchedEffect(myBadge) {
        val badge = myBadge ?: return@LaunchedEffect
        if (isTesting()) return@LaunchedEffect
        val seen = state.local.badgeSeen
        if (seen < 0 || badge < seen) { state.local.badgeSeen = badge; return@LaunchedEffect }
        // 1.7.1 (Yasin 13 Dec): the badges now count the Mots du jour found (Moment.DailyBadge); the Mot d'or
        // weeks' badge is only recorded, no more moment for it.
        if (badge > seen) state.local.badgeSeen = badge
    }
    // The badge known at launch is the starting point: only the ones reached from now on are celebrated.
    LaunchedEffect(Unit) {
        if (state.local.dailyBadgeSeen < 0) state.local.dailyBadgeSeen = com.poupoutch.cnsnn.core.DailyBadge.level(state.progress.dailyWins)
    }
    // 1.7.2: a new version, Yasin's message (once each, as the launch's only question) or a forced update (AppNoticeScreen).
    var notice by remember { mutableStateOf<com.poupoutch.cnsnn.core.AppNotice?>(null) }
    val nextNotice = state.appNotice
    LaunchedEffect(nextNotice, state.moments.isEmpty(), tutorial) {
        if (nextNotice == null || nextNotice is com.poupoutch.cnsnn.core.AppNotice.Forced || notice != null || state.askedThisLaunch) return@LaunchedEffect
        delay(1200)
        if (notice != null || state.askedThisLaunch || state.moments.isNotEmpty() || tutorial || state.appNotice != nextNotice) return@LaunchedEffect
        state.askedThisLaunch = true
        state.markSeen(nextNotice)
        notice = nextNotice
    }
    (if (nextNotice is com.poupoutch.cnsnn.core.AppNotice.Forced) nextNotice else notice)?.let { shown ->
        AppNoticeScreen(shown, seeNews = { news ->
            // 1.7.2 news, "Voir": the Jouer tab goes down to the new cards, which say NOUVEAU until played (this launch).
            state.freshlyOpened = state.freshlyOpened +
                listOfNotNull(com.poupoutch.cnsnn.core.Unlockable.DUEL.key.takeIf { news.duel }, com.poupoutch.cnsnn.core.Unlockable.DUO.key.takeIf { news.grids })
            tab = Tab.PLAY; state.showModes = true
        }) { notice = null }
    }
    // 1.7.1: Monday's weekly result, once, or the admin's preview.
    WeeklyResultPresenter(state) { play(GameMode.DAILY, null, null) }
    // 1.7.1: a mode opened, a milestone or a badge reached (notes/modes-a-debloquer), one at a time.
    state.moments.firstOrNull()?.let { moment ->
        if (moment is com.poupoutch.cnsnn.core.Progression.Moment.DailyBadge) {
            DailyBadgeReveal(moment.level) { state.moments = state.moments.drop(1) }
            return@let
        }
        // 1.7.2: a word milestone has its own moment (the words fly in, the number bursts in gold).
        if (moment is com.poupoutch.cnsnn.core.Progression.Moment.Milestone) {
            androidx.compose.runtime.key(moment) {
                MilestoneReveal(moment.words, remember(moment) { state.recentFoundConsonants() }) { state.moments = state.moments.drop(1) }
            }
            return@let
        }
        val item = (moment as? com.poupoutch.cnsnn.core.Progression.Moment.Unlocked)?.item
        ProgressionMoment(moment, state.wordsFound,
            play = item?.let { unlocked -> {
                state.moments = emptyList()
                state.freshlyOpened = state.freshlyOpened - unlocked.key
                when (unlocked) {
                    com.poupoutch.cnsnn.core.Unlockable.SURVIVAL -> playMode(PlayMode.SURVIVAL)
                    com.poupoutch.cnsnn.core.Unlockable.SPRINT -> playMode(PlayMode.SPRINT)
                    com.poupoutch.cnsnn.core.Unlockable.DUO -> playEndless()
                    com.poupoutch.cnsnn.core.Unlockable.DUEL -> { tab = Tab.PLAY; state.challengeRequest++ }
                    com.poupoutch.cnsnn.core.Unlockable.TOURNAMENT -> state.liveDuelRequest = "tournament"
                }
            } },
            close = { state.moments = state.moments.drop(1) })
    }
}

/**
 * On the result of a first word (Mot du jour, Classique: found, missed or shown) or of a first game
 * (Sprint, Survie, Double sens), right over it: the automatic pseudo ("Joueur4821"), offered once.
 * `ready`: the result is on screen (after the found word's celebration or the Sprint record).
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun PseudoOfferOnResult(state: AppViewModel, ready: Boolean) {
    // 1.7.1 (Yasin 13 Dec): no pseudo window any more, the automatic pseudo changes from the home header
    // or Profil. Kept as a no-op so the game screens' call sites stay unchanged.
}

/**
 * The automatic pseudo, ready to change. Changing it asks to accept the community rules (the pseudo is
 * seen by other players); "Plus tard" keeps "Joueur4821", still changeable in Profil.
 */
@Composable
private fun PseudoOffer(state: AppViewModel, close: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(state.progress.username) }
    var accepted by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val links = LocalUriHandler.current
    val trimmed = name.trim()
    val changed = trimmed != state.progress.username
    val rulesOk = accepted || CommunityRules.accepted(state.progress)
    val canSave = !saving && (!changed || (trimmed.length in 2..20 && rulesOk))
    fun save() {
        if (!changed) { close(); return }
        if (!canSave) return
        saving = true; problem = null
        scope.launch {
            if (!CommunityRules.accepted(state.progress)) state.acceptRules()
            val failure = state.renaming(trimmed)
            saving = false
            // A refused or taken pseudo: said here, the window stays to try another one.
            if (failure == null) { haptics.success(); close() } else problem = failure
        }
    }
    AlertDialog(onDismissRequest = close,
        title = { Text("Votre pseudo") },
        text = {
            Column {
                Text("Les autres joueurs vous voient sous ce nom dans les classements et les duels. Vous pouvez le garder ou le changer.",
                    fontSize = 14.sp, color = Palette.secondary)
                OutlinedTextField(name, { name = it.take(20); problem = null }, Modifier.fillMaxWidth().padding(top = 14.dp).testTag("pseudo-offer.field"),
                    label = { Text("Pseudo") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }))
                problem?.let { Text(it, fontSize = 13.sp, color = Palette.red, modifier = Modifier.padding(top = 6.dp)) }
                if (changed && !CommunityRules.accepted(state.progress)) {
                    val linkStyle = TextLinkStyles(SpanStyle(color = Palette.foreground, textDecoration = TextDecoration.Underline))
                    fun link(url: String) = LinkAnnotation.Url(url, linkStyle) { runCatching { links.openUri(url) } }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(CircleShape).toggleable(accepted, role = Role.Checkbox) { haptics.selection(); accepted = it }
                            .semantics { contentDescription = "J’accepte les règles de la communauté et la politique de confidentialité" },
                            contentAlignment = Alignment.Center) {
                            Checkbox(accepted, onCheckedChange = null,
                                colors = CheckboxDefaults.colors(checkedColor = Palette.accent, checkmarkColor = Palette.onAccent, uncheckedColor = Palette.tertiary))
                        }
                        Text(buildAnnotatedString {
                            append("J’accepte les ")
                            withLink(link(Site.RULES)) { append("règles de la communauté") }
                            append(" et la ")
                            withLink(link(Site.PRIVACY)) { append("politique de confidentialité") }
                            append(".")
                        }, fontSize = 13.sp, color = Palette.secondary, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ save() }, enabled = canSave, modifier = Modifier.testTag("pseudo-offer.save")) {
                Text(if (saving) "Un instant…" else if (changed) "Enregistrer" else "Garder ce pseudo")
            }
        },
        dismissButton = { TextButton(close) { Text("Plus tard") } })
}

/**
 * Back on the home page after a found daily word, the 12h reminder is offered once: Android's
 * permission prompt alone when it is needed (a yes turns it on), else CNSNN asks in its own words.
 * Accepted or not, it is never asked again; it stays in Profil.
 */
@Composable
internal fun ReminderOffer(state: AppViewModel, due: Boolean, paused: Boolean = false, waitMs: Long = 800) {
    val context = LocalContext.current
    // Kept across rotation and process death: the question is asked only once.
    var asking by rememberSaveable { mutableStateOf(false) }
    // The hour the player just played, not noon (1.7.1): that is when the habit already is.
    val minutes = remember { com.poupoutch.cnsnn.core.ReminderTime.minutes() }
    fun turnOn() { state.local.reminderMinutes = minutes; state.local.remindersEnabled = true; state.refreshGlance(force = true) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) turnOn() }
    LaunchedEffect(due, paused) {
        if (!due || paused) return@LaunchedEffect
        delay(waitMs)
        state.askedThisLaunch = true
        // Cleared only now: clearing the key before the pause cancelled this effect at once, so the
        // offer never showed (and was marked as made). Leaving the home page during the pause keeps it pending.
        state.reminderPending = false
        state.local.reminderOffered = true
        // Our own sentence first, then Android's prompt only after a yes (1.6).
        asking = true
    }
    fun accept() {
        asking = false
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else turnOn()
    }
    if (asking) AlertDialog({ asking = false },
        title = { Text("On vous prévient chaque jour ?") },
        text = { Text("Un petit rappel vers ${com.poupoutch.cnsnn.core.ReminderTime.label(minutes)} pour le mot du jour (sauf si vous l’avez déjà joué), pour garder votre série et gagner vos badges. Vous pourrez changer l’heure dans Profil.") },
        confirmButton = { TextButton({ accept() }) { Text("Oui, me le rappeler") } },
        dismissButton = { TextButton({ asking = false }) { Text("Non merci") } })
}

// ---- Onboarding

@Composable
private fun OnboardingScreen(state: AppViewModel) {
    // One screen, no question: the rules of the game, then straight in under an automatic pseudo
    // ("Joueur4821"), changed in Profil whenever the player likes.
    val haptics = rememberHaptics()
    var signingIn by rememberSaveable { mutableStateOf(false) }
    Welcome(state.isBusy, start = { if (!state.isBusy) { haptics.success(); state.start() } }, existing = { signingIn = true })
    if (signingIn) SignInDialog(state) { signingIn = false }
}

@Composable
private fun Welcome(busy: Boolean, start: () -> Unit, existing: () -> Unit) {
    // The whole page fits without scrolling: roomy on a tall screen, tighter on a small phone (Galaxy S9)
    // or a short window; it only scrolls when even that does not fit (very large text).
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        val compact = maxHeight < 760.dp
        Column(Modifier.fillMaxSize().padding(horizontal = 26.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(if (compact) 14.dp else 50.dp))
                VowelWord("CONSONNE", Type.wordmark(if (compact) 44 else 52))
                Text("Retrouvez le mot. Sans ses voyelles.", style = Type.serifItalic(if (compact) 20 else 22), color = Palette.secondary, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = if (compact) 8.dp else 14.dp))
                SectionCard(Modifier.padding(top = if (compact) 20.dp else 38.dp), padding = if (compact) 16.dp else 22.dp, radius = 30.dp) {
                    Kicker("Exemple")
                    Text("SRR", style = Type.serif(if (compact) 52 else 64), letterSpacing = 3.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = if (compact) 6.dp else 12.dp))
                    Text("Indice : « On le voit sur mon visage. »", color = Palette.secondary, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = if (compact) 8.dp else 14.dp))
                    Box(Modifier.padding(vertical = if (compact) 12.dp else 18.dp)) { Divider() }
                    VowelWord("SOURIRE", MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Black, letterSpacing = 2.4.sp),
                        Modifier.align(Alignment.CenterHorizontally), delayMs = 600)
                }
                Column(Modifier.padding(top = if (compact) 18.dp else 28.dp, start = 6.dp, end = 6.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)) {
                    Bullet("Tapez le mot complet, les accents sont ignorés")
                    Bullet("Un chrono tourne. Si vous séchez : les voyelles du mot s’allument, puis une phrase (30 s chacun)")
                    Bullet("Un mot du jour commun, et le mode Classique sans limite")
                }
                Spacer(Modifier.height(16.dp))
            }
            PrimaryButton(if (busy) "Un instant…" else "C’est parti", enabled = !busy, onClick = start)
            TextButton(existing, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 8.dp)) {
                Text("J’ai déjà un compte", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.padding(top = 8.dp).size(6.dp).background(Palette.tertiary, CircleShape))
        Text(text, color = Palette.secondary)
    }
}

/** Signs in to an existing account from the first launch, so a returning player (new phone, reinstall) finds their profile instead of creating a second one. */
@Composable
internal fun SignInDialog(state: AppViewModel, close: () -> Unit) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val trimmed = email.trim()
    fun perform(work: suspend () -> Unit) {
        if (busy) return
        busy = true; message = null
        scope.launch {
            try { work() } catch (e: Exception) { message = CloudError.message(e) } finally { busy = false }
        }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("J’ai déjà un compte") },
        text = {
            Column {
                Text("Retrouvez votre pseudo, vos stats et votre série, comme sur votre ancien téléphone.", fontSize = 14.sp, color = Palette.secondary)
                OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth().padding(top = 14.dp), label = { Text("Email") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false))
                OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Mot de passe") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                TextButton({ perform {
                    state.cloud.resetPassword(trimmed)
                    message = "Si cette adresse correspond à un compte, vous recevrez un lien pour choisir un nouveau mot de passe."
                } }, enabled = !busy && trimmed.isNotEmpty()) { Text("Mot de passe oublié ?") }
                message?.let { Text(it, fontSize = 13.sp, color = Palette.secondary) }
            }
        },
        confirmButton = {
            TextButton({ perform { state.signIn(trimmed, password); close() } }, enabled = !busy && trimmed.isNotEmpty() && password.isNotEmpty()) {
                Text(if (busy) "Un instant…" else "Se connecter")
            }
        },
        dismissButton = { TextButton(close) { Text("Fermer") } },
    )
}

/**
 * The rules to accept. Blocking for a player whose rules changed (a single way on); before choosing a
 * pseudo or proposing a word (`cancel`), the player may also step back.
 */
@Composable
fun RulesAcceptance(cancel: (() -> Unit)? = null, accept: () -> Unit) {
    val haptics = rememberHaptics()
    FullScreenDialog({ cancel?.invoke() }, DialogProperties(dismissOnBackPress = cancel != null, dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { bars ->
        Box(Modifier.fillMaxSize()) {
            AmbientBackground(dimmed = true)
            Column(Modifier.fillMaxSize().then(bars).padding(horizontal = 20.dp)) {
                if (cancel != null) IconButton(cancel, Modifier.padding(top = 4.dp)) { Icon(Icons.Filled.Close, "Annuler") }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Text(CommunityRules.TITLE, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = if (cancel != null) 8.dp else 28.dp))
                    Text(if (cancel == null) "Pour que CNSNN reste agréable pour tous, merci de lire et d’accepter ces règles."
                         else "Avant d’écrire quelque chose que les autres joueurs verront, merci de lire et d’accepter ces règles.", color = Palette.secondary,
                        modifier = Modifier.padding(top = 8.dp, bottom = 18.dp))
                    CommunityRulesList()
                    Spacer(Modifier.height(16.dp))
                }
                PrimaryButton("J’accepte", Modifier.padding(vertical = 12.dp)) { haptics.success(); accept() }
            }
        }
    }
}

/**
 * The picture in the avatar: the initial or Yoyo in a pose, five a row. The ones still locked show how many
 * Défis du jour open them, and cannot be picked yet.
 */
@Composable
fun SignPicker(name: String, color: Int, selection: String?, select: (String?) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val chosen = AvatarSign.valid(selection)
    Column(modifier.fillMaxWidth()) {
        (listOf(AvatarSign.Choice("", "Initiale", 0)) + AvatarSign.all).chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { choice ->
                    val id = choice.id.ifEmpty { null }
                    val open = choice.defis <= AvatarSign.defisDone
                    Column(Modifier.weight(1f).clickable(onClickLabel = if (open) choice.label else "${choice.label}, se débloque après ${choice.defis} défis du jour") {
                        haptics.selection(); if (open) select(id)
                    }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Avatar(name, color, 40.dp, Modifier.alpha(if (open) 1f else 0.35f)
                            .then(if (chosen == id) Modifier.border(3.dp, Palette.foreground, CircleShape) else Modifier), sign = id)
                        Text(if (open) " " else "${choice.defis} défis", color = Palette.accent, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun AvatarPicker(selection: Int, select: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Palette.avatars.indices.forEach { index ->
            Box(Modifier.size(44.dp).clickable(onClickLabel = "Couleur ${index + 1}") { haptics.selection(); select(index) }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(32.dp).background(Palette.avatars[index], CircleShape)
                    .then(if (selection == index) Modifier.border(3.dp, Palette.foreground, CircleShape) else Modifier))
            }
        }
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    // One line, centred, a little smaller if needed: "Jouer la / Phrase" wrapped and sat to the left (S9, build 60).
    Button(onClick, modifier.fillMaxWidth().height(56.dp), enabled = enabled, shape = RoundedCornerShape(28.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)) {
        OneLineTitle(text, 17, FontWeight.Bold, 0f)
    }
}

@Composable
fun TonalButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    androidx.compose.material3.FilledTonalButton(onClick, modifier.height(52.dp), enabled = enabled, shape = RoundedCornerShape(26.dp)) {
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

