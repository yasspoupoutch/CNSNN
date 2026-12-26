import SwiftUI
import StoreKit
import CNSNNCore

struct RootView: View {
    @Environment(AppState.self) private var state
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// The opening wordmark stays until its vowels have slid in, then gives way to the app.
    @State private var introDone = RuntimeFlags.isTesting
    var body: some View {
        ZStack {
            AmbientBackground()
            if !introDone || state.isRestoring { LaunchView(loading: introDone).transition(.opacity) }
            else if !state.progress.username.isEmpty { MainShell().transition(.opacity) }
            // 1.7.1: no welcome page any more. The player gets an automatic pseudo and lands straight in the
            // playable tutorial (three words), which also offers "J’ai déjà un compte".
            else {
                LaunchView(loading: true).transition(.opacity)
                    .task { await state.start() }
            }
        }
        .animation(.easeInOut(duration: 0.35), value: introDone)
        .animation(CNSNNTheme.ease, value: state.progress.username.isEmpty)
        .animation(CNSNNTheme.ease, value: state.isRestoring)
        .task {
            state.finishInterruptedSprint()
            guard !introDone else { return }
            try? await Task.sleep(for: .seconds(reduceMotion ? 0.8 : VowelWord.introDuration(LaunchView.word)))
            introDone = true
        }
        // Players from before the community rules accept them once (and again when they change).
        .sheet(isPresented: Binding(get: { introDone && !state.isRestoring && state.needsRulesAcceptance }, set: { _ in })) {
            CommunityRulesView(accepting: true)
        }
        .alert("CNSNN", isPresented: Binding(get: { state.error != nil }, set: { if !$0 { state.error = nil } })) {
            Button("Compris", role: .cancel) { state.error = nil }
        } message: { Text(state.error ?? "") }
    }
}

enum AppTab: String, CaseIterable, Identifiable {
    case play = "Jouer", defi = "Défi", stats = "Stats", profile = "Profil"
    var id: String { rawValue }
    var picto: Picto {
        switch self {
        case .play: .play
        case .stats: .stats
        case .defi: .defi
        case .profile: .profile
        }
    }
}

struct GameRoute: Identifiable {
    let id = UUID()
    var mode: GameMode
    var category: CNSNNCore.Category? = nil
    var difficulty: Difficulty? = nil
    /// Sprint, Survie or Double sens instead of a daily or Classique game.
    var play: PlayMode? = nil
    /// A friend challenge.
    var challenge: Challenge? = nil
    /// The Duel screen: live duels, 48-hour challenges, the Éclairs.
    var duel = false
    /// The weekly tournament's screen.
    var tournament = false
    /// Rattrapage: a missed daily word of the week, counted with 5 minutes more.
    var catchUpDay: String? = nil
    /// The first-launch tutorial on the Mot du jour page, with an example word.
    var tutorial = false
    /// The Grille or the Phrase of the Défi du jour (1.7).
    var defi: DefiKind? = nil
    /// Grilles en illimité: a new grid built on the phone, outside the Défi and its rankings.
    var endless = false
}

struct MainShell: View {
    @Environment(AppState.self) private var state
    @State private var tab: AppTab = .play
    @State private var game: GameRoute?
    /// --gold-screen (screenshot tests): the Mot d'or screen with a made-up puzzle, open from the start.
    @State private var goldDemo = GoldWordView.demo != nil
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.requestReview) private var requestReview
    @AppStorage(Tutorial.seenKey) private var tutorialSeen = false
    @State private var showTutorial = false
    /// "À vous de jouer" at the end of the tutorial: the real daily game opens once it has closed.
    @State private var dailyAfterTutorial = false
    @State private var askReminder = false
    /// New players only, once, back on the home page after a game (never at launch, never with another question):
    /// may CNSNN's ads be measured (Google, Meta)? Nothing is sent before "Oui" (audit 6 Dec, Yasin).
    @State private var askAds = false
    /// 1.7.2: the new version or Yasin's message on screen (Core/AppNotice.swift).
    @State private var notice: AppNotice?
    /// 1.7: the Défi tab shown once, with a halo, to players who already knew the app.
    @AppStorage(DefiIntroOverlay.seenKey) private var defiIntroSeen = false
    @State private var showDefiIntro = false
    /// The next step of the Défi, opened once the game that led to it has closed.
    @State private var nextRoute: GameRoute?
    /// 1.7.1 progression: what was open and reached when the game opened, and the moments to show on the way back.
    @State private var progressionBefore: (unlocks: Set<String>, milestone: Int)?
    @State private var moments: [Progression.Moment] = []
    /// The Mot d'or badge last celebrated on this phone (-1: not yet known, the first value is taken silently).
    @AppStorage("cnsnn.badge.seen") private var badgeSeen = -1
    /// 1.7.1: the Mots du jour badge (DailyBadge level) last celebrated on this phone (-1: not yet known).
    @AppStorage("cnsnn.dailyBadge.seen") private var dailyBadgeSeen = -1
    var body: some View {
        // Split in two: as one chain, the compiler gave up type-checking it (13 Dec 2026).
        shell
        .modifier(WeeklyResultPresenter { game = GameRoute(mode: .daily) })
        .alert("Aider CNSNN à se faire connaître ?", isPresented: $askAds) {
            Button("Oui, d’accord") { AdMeasurement.set(true) }
            Button("Non merci", role: .cancel) { AdMeasurement.set(false) }
        } message: { Text(AdMeasurement.question) }
        // The first-launch tutorial, above the tab bar, pointing at the daily card.
        .overlayPreferenceValue(TutorialAnchors.self) { anchors in
            if showTutorial {
                TutorialOverlay(anchors: anchors, play: {
                    showTutorial = false
                    game = GameRoute(mode: .daily, tutorial: true)
                }, skip: { tutorialSeen = true; showTutorial = false })
                .transition(.opacity)
            }
        }
        .overlayPreferenceValue(TutorialAnchors.self) { anchors in
            if showDefiIntro && !showTutorial {
                DefiIntroOverlay(anchor: anchors[.defiTab]) { tab = .defi }
                    .transition(.opacity)
            }
        }
        .animation(reduceMotion ? nil : CNSNNTheme.ease, value: tab)
        .animation(CNSNNTheme.ease, value: showTutorial)
        .animation(CNSNNTheme.ease, value: showDefiIntro)
        .task {
            guard !defiIntroSeen, !RuntimeFlags.isTesting, !Tutorial.shouldShow(seen: tutorialSeen, state) else { return }
            try? await Task.sleep(for: .seconds(0.8))
            if !defiIntroSeen && tab != .defi { showDefiIntro = true }
        }
        .onChange(of: tab) { _, page in
            if page == .defi { defiIntroSeen = true; showDefiIntro = false }
        }
        .onChange(of: defiIntroSeen) { _, seen in if seen { showDefiIntro = false } }
        // "Continuer le défi" at the end of the Mot du jour.
        .onChange(of: state.defiRequest) { _, _ in tab = .defi }
        // 1.7.1: the daily reminder tapped: today's word at once (only the home page once it is played).
        .onChange(of: state.dailyRequest) { _, _ in
            tab = .play
            guard game == nil, !state.progress.username.isEmpty,
                  !DefiProgress.dailyDone(state.progress, day: DailySchedule.key()) else { return }
            game = GameRoute(mode: .daily)
        }
        .task {
            guard Tutorial.shouldShow(seen: tutorialSeen, state) else { return }
            try? await Task.sleep(for: .seconds(0.2))
            tab = .play
            game = GameRoute(mode: .daily, tutorial: true)
        }
        .onChange(of: state.tutorialRequest) { _, _ in tab = .play; game = GameRoute(mode: .daily, tutorial: true) }
        .onChange(of: state.leaderboardRequest) { _, _ in tab = .stats }
        .alert(ReminderOffer.title, isPresented: $askReminder) {
            Button("Oui, me le rappeler") { Task { await ReminderOffer.turnOn(state: state) } }
            Button("Non merci", role: .cancel) {}
        } message: {
            Text(ReminderOffer.message())
        }
        // "Proposer un mot" on the daily result: the form lives in Profil.
        .onChange(of: state.proposeRequest) { _, _ in tab = .profile }
        .onChange(of: state.renameRequest) { _, _ in tab = .profile }
        .onChange(of: state.inviteCode) { _, _ in openInvite() }
        // A friend link: added once there is an account, then said in an alert.
        .task(id: (state.friendInviteCode ?? "") + "|" + (state.uid ?? "")) { openInvite(); await state.acceptFriendInvite() }
        .alert(state.friendInviteResult ?? "", isPresented: Binding(
            get: { state.friendInviteResult != nil }, set: { if !$0 { state.friendInviteResult = nil } })) {
            Button("OK", role: .cancel) {}
        }
        .fullScreenCover(isPresented: $goldDemo) { GoldWordView(sunday: "2026-12-06", days: []) {} }
        .fullScreenCover(item: $game, onDismiss: afterGame) { gameScreen($0) }
    }
    /// The pages, the tab bar and the progression moments above them.
    private var shell: some View {
        ZStack(alignment: .bottom) {
            // Every page stays alive so it keeps its state, as with a native tab view.
            ForEach(AppTab.allCases) { page in
                content(page)
                    .opacity(tab == page ? 1 : 0)
                    .offset(y: tab == page || reduceMotion ? 0 : 14)
                    .allowsHitTesting(tab == page)
                    .accessibilityHidden(tab != page)
            }
            TabPill(selection: $tab)
                .padding(.bottom, 8)
                .ignoresSafeArea(.keyboard)
        }
        .overlay {
            if let moment = moments.first {
                if case .dailyBadge(let level) = moment {
                    DailyBadgeRevealView(level: level, close: nextMoment).id(moments.count).transition(.opacity)
                } else if case .milestone(let words) = moment {
                    // 1.7.2: a word milestone has its own moment (the words fly in, the number bursts in gold).
                    MilestoneRevealView(words: words, ownWords: state.recentFoundConsonants(), close: nextMoment).id(moments.count).transition(.opacity)
                } else {
                    ProgressionMomentView(moment: moment, wordsFound: state.wordsFound, play: momentPlay(moment), close: nextMoment)
                        .id(moments.count)
                        .transition(.opacity)
                }
            }
        }
        .animation(CNSNNTheme.ease, value: moments.count)
        // 1.7.2: a new version, Yasin's message (once each, as the launch's only question) or a forced update.
        .overlay {
            if let shown: AppNotice = state.appNotice == .forced ? AppNotice.forced : notice {
                AppNoticeView(notice: shown) { notice = nil }.transition(.opacity).zIndex(10)
            }
        }
        // 1.7.2 news, "Voir": back on the Jouer tab, whose page goes down to the new cards.
        .onChange(of: state.showModes) { _, show in if show { tab = .play } }
        .onChange(of: state.appNotice, initial: true) { _, next in
            guard let next, next != .forced, notice == nil, !state.askedThisLaunch else { return }
            Task {
                try? await Task.sleep(for: .seconds(1.2))
                guard notice == nil, !state.askedThisLaunch, game == nil, moments.isEmpty, !showTutorial, state.appNotice == next else { return }
                state.askedThisLaunch = true
                state.markSeen(next)
                notice = next
            }
        }
        // --moment-demo (screenshot tests): the first badge's moment then "Survie débloquée", from the start.
        .task {
            if RuntimeFlags.isTesting, ProcessInfo.processInfo.arguments.contains("--moment-demo") {
                try? await Task.sleep(for: .seconds(1)); moments = [.dailyBadge(1), .unlocked(.survival)]
            }
        }
        // The badge known at launch is the starting point: only the ones reached from now on are celebrated.
        .task { if dailyBadgeSeen < 0 { dailyBadgeSeen = DailyBadge.level(found: state.progress.dailyWins) } }
        // A new Mot d'or badge (Monday's update of meta/champions): its moment, once.
        .onChange(of: myBadge, initial: true) { _, badge in
            guard let badge, !RuntimeFlags.isTesting else { return }
            if badgeSeen < 0 || badge < badgeSeen { badgeSeen = badge; return }
            // 1.7.1 (Yasin 13 Dec): the badges now count the Mots du jour found (.dailyBadge); the Mot d'or weeks'
            // badge is only recorded, no more moment for it.
            if badge > badgeSeen { badgeSeen = badge }
        }
        .onChange(of: game?.id) { _, id in
            // Taken once per trip (a Défi chain keeps the first one); the tutorial's words are not saved.
            if id != nil, progressionBefore == nil, game?.tutorial != true { progressionBefore = state.progressionSnapshot() }
        }
    }
    /// The game behind a route, in its own builder: inline, the chain took the compiler too long (13 Dec 2026).
    @ViewBuilder private func gameScreen(_ route: GameRoute) -> some View {
        if let challenge = route.challenge { ChallengeGameView(challenge: challenge) }
        else if route.duel { DuelHubView() }
        else if route.tournament { TournamentView() }
        else if let play = route.play { ModeGameView(mode: play) }
        else if let defi = route.defi {
            if defi == .grid { GridGameView(catchUpDay: route.catchUpDay, endless: route.endless) { nextRoute = $0 } } else { PhraseGameView(catchUpDay: route.catchUpDay) { nextRoute = $0 } }
        }
        else if route.tutorial {
            PlayableTutorialView { play in
                tutorialSeen = true; dailyAfterTutorial = play; game = nil
            }
        }
        else { GameView(mode: route.mode, category: route.category, difficulty: route.difficulty, catchUpDay: route.catchUpDay, next: { nextRoute = $0 }) }
    }
    @ViewBuilder private func content(_ page: AppTab) -> some View {
        Group {
            switch page {
            case .play: HomeView { game = $0 }
            case .stats: StatsView()
            case .defi: DefiView { game = $0 }
            case .profile: ProfileView()
            }
        }.readableWidth()
    }
    /// A challenge link opened the app: the Duel screen joins it as soon as the player is connected. Never
    /// over a game under way: once it has closed.
    private func openInvite() {
        guard state.inviteCode != nil else { return }
        tab = .play
        if game == nil { game = GameRoute(mode: .classic, duel: true) }
    }
    /// Back on the home page after a found daily word: the reminder first (once), else the rating prompt.
    private func afterGame() {
        if state.classicAfterGame {
            state.classicAfterGame = false
            Task { try? await Task.sleep(for: .seconds(0.35)); game = GameRoute(mode: .classic) }
            return
        }
        if state.inviteCode != nil {
            Task { try? await Task.sleep(for: .seconds(0.35)); openInvite() }
            return
        }
        if let kind = state.defiAfterDaily {
            state.defiAfterDaily = nil
            Task { try? await Task.sleep(for: .seconds(0.35)); game = GameRoute(mode: .classic, defi: kind) }
            return
        }
        if let route = nextRoute {
            nextRoute = nil
            Task { try? await Task.sleep(for: .seconds(0.35)); game = route }
            return
        }
        if dailyAfterTutorial {
            dailyAfterTutorial = false
            Task { try? await Task.sleep(for: .seconds(0.3)); game = GameRoute(mode: .daily) }
            return
        }
        // 1.7.1: a mode opened or a milestone reached during the trip, celebrated first (notes/modes-a-debloquer).
        var found: [Progression.Moment] = []
        if let before = progressionBefore {
            progressionBefore = nil
            found = state.progressionMoments(since: before)
            for case .unlocked(let item) in found where !state.unlockedInGame.contains(item.rawValue) {
                state.freshlyOpened.formUnion(Progression.opened(item))
            }
            // Already celebrated inside the Classique game.
            found.removeAll { if case .unlocked(let item) = $0 { return state.unlockedInGame.contains(item.rawValue) }; return false }
            // 1.7.2: 10 words is the moment Sprint and Grilles open (celebrated on its own, often in the game): no second window.
            found.removeAll { if case .milestone(let words) = $0 { return words <= 10 }; return false }
        }
        state.unlockedInGame = []
        // A new badge of the Mots du jour found (Bronze I on the first one): full screen, before the rest.
        let level = DailyBadge.level(found: state.progress.dailyWins)
        if dailyBadgeSeen >= 0, level > dailyBadgeSeen, !RuntimeFlags.isTesting { found.insert(.dailyBadge(level), at: 0) }
        if dailyBadgeSeen >= 0 { dailyBadgeSeen = max(dailyBadgeSeen, level) }
        if !found.isEmpty {
            Task { try? await Task.sleep(for: .seconds(0.35)); moments += found }
            return
        }
        afterMoments()
    }
    /// After the moments: one question at most (pseudo, ad measurement, reminder or rating).
    private func afterMoments() {
        guard !state.askedThisLaunch else { return }
        // 1.7.1 (Yasin 13 Dec): day 1 = the reminder at the first return home, the ad question at the next one.
        // No pseudo window any more (the name changes from the home header or Profil).
        if state.progress.hasPlayedAFirstGame && (state.reminderPending || ReminderOffer.shouldOffer()) {
            state.askedThisLaunch = true
            offerReminder()
            return
        }
        if AdMeasurement.shouldAsk && state.progress.hasPlayedAFirstGame {
            state.askedThisLaunch = true
            Task { try? await Task.sleep(for: .seconds(0.6)); askAds = true }
            return
        }
        askReviewIfPending()
    }
    /// My Mot d'or badge once the champions are read (0: none yet), nil before.
    private var myBadge: Int? {
        guard let champions = state.champions, let uid = state.uid else { return nil }
        return champions.badge(uid)?.badge ?? 0
    }
    private func nextMoment() {
        guard !moments.isEmpty else { return }
        moments.removeFirst()
        if moments.isEmpty { afterMoments() }
    }
    /// The moment's button: straight into the mode that just opened (the other moments wait for the next trip).
    private func momentPlay(_ moment: Progression.Moment) -> (() -> Void)? {
        guard case .unlocked(let item) = moment else { return nil }
        return {
            moments = []
            state.freshlyOpened.remove(item.rawValue)
            switch item {
            case .survival: game = GameRoute(mode: .classic, play: .survival)
            case .sprint: game = GameRoute(mode: .classic, play: .sprint)
            case .duo: game = GameRoute(mode: .classic, defi: .grid, endless: true)
            case .duel: tab = .play; state.challengeRequest += 1
            case .tournament: game = GameRoute(mode: .classic, tournament: true)
            }
        }
    }
    private func offerReminder() {
        state.reminderPending = false
        Task {
            try? await Task.sleep(for: .seconds(0.8))
            // Our own sentence first, then Apple's prompt only after a yes (1.6: Apple's prompt alone
            // was often refused, and then could never be asked again).
            switch await ReminderOffer.start() {
            case .systemPrompt, .askInApp: askReminder = true
            case .unavailable: break
            }
        }
    }
    /// Apple's rating prompt, back on the home page after a found daily word, never during a game.
    private func askReviewIfPending() {
        guard state.reviewPending else { return }
        state.reviewPending = false
        state.askedThisLaunch = true
        ReviewPrompt.markAsked()
        Task {
            try? await Task.sleep(for: .seconds(0.8))
            requestReview()
        }
    }
}

/// Floating liquid-glass tab bar from the prototype.
struct TabPill: View {
    @Binding var selection: AppTab
    @AppStorage(Holiday.previewKey) private var preview = ""
    private var holiday: Holiday? { _ = preview; return Holiday.of(DailySchedule.key()) }
    var body: some View {
        HStack(spacing: 2) {
            ForEach(AppTab.allCases) { item in
                let selected = selection == item
                Button {
                    if !selected { Haptics.selection() }
                    selection = item
                } label: {
                    VStack(spacing: 5) {
                        PictoView(picto: item.picto, tint: selected ? Palette.foreground : Palette.tertiary, size: 22).frame(height: 22)
                        Text(item.rawValue).font(.system(size: 11, weight: .semibold))
                    }
                    .foregroundStyle(selected ? Palette.foreground : Palette.tertiary)
                    .frame(width: 80, height: 56)
                    .background(Capsule().fill(selected ? Palette.tabOn : .clear))
                    .contentShape(Capsule())
                }
                .buttonStyle(PressStyle(scale: 0.94))
                .accessibilityLabel(item.rawValue)
                .accessibilityAddTraits(selected ? .isSelected : [])
                .accessibilityShowsLargeContentViewer()
                .transformAnchorPreference(key: TutorialAnchors.self, value: .bounds) { if item == .defi { $0[.defiTab] = $1 } }
                .overlay(alignment: .topTrailing) {
                    // A holiday: its small picture on the Défi tab.
                    if item == .defi, let holiday {
                        HolidayPicture(holiday: holiday, spot: .tab, width: 20).offset(x: -10, y: 2)
                    }
                }
            }
        }
        .padding(6)
        .modifier(TabBarGlass())
        .overlay(alignment: .top) {
            // A holiday: its edge (snow) along the top of the bar.
            if let holiday {
                HolidayPicture(holiday: holiday, spot: .edge, width: nil).padding(.horizontal, 18).offset(y: -8)
            }
        }
    }
}

/// The floating bar uses the system's Liquid Glass on iOS 26 and later, the prototype's frosted capsule before.
private struct TabBarGlass: ViewModifier {
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    func body(content: Content) -> some View {
        if #available(iOS 26.0, *), !reduceTransparency {
            content.glassEffect(.regular.interactive(), in: Capsule())
                .shadow(color: Palette.glassShadow, radius: 20, y: 16)
        } else {
            content
                .background(Capsule().fill(reduceTransparency ? AnyShapeStyle(Palette.surface) : AnyShapeStyle(.ultraThinMaterial)).overlay(Capsule().fill(LinearGradient(colors: [Palette.glassTop, Palette.glassBottom], startPoint: .top, endPoint: .bottom))))
                .overlay(Capsule().strokeBorder(LinearGradient(colors: [Palette.glassHighlight, Palette.glassBorder], startPoint: .top, endPoint: .bottom), lineWidth: 1))
                .shadow(color: Palette.glassShadow, radius: 20, y: 16)
        }
    }
}

/// Bottom padding so scrolling content clears the floating tab bar.
extension View {
    func tabBarInset() -> some View { safeAreaPadding(.bottom, 96) }
}

/// Opening screen: the vowels of CONSONNE slide in once. It stays while a returning
/// player's account is restored, instead of flashing the rules.
struct LaunchView: View {
    static let word = "CONSONNE"
    var loading: Bool
    var body: some View {
        VStack(spacing: 24) {
            VowelWord(word: Self.word, font: Typo.wordmark(50), once: true)
            ProgressView().tint(Palette.secondary).opacity(loading ? 1 : 0)
        }.accessibilityElement(children: .combine).accessibilityLabel(loading ? "Chargement de votre profil" : "CNSNN")
    }
}

// MARK: - Onboarding

struct OnboardingView: View {
    @Environment(AppState.self) private var state
    @Environment(\.horizontalSizeClass) private var sizeClass
    @State private var signingIn = false
    /// One screen, no question: the rules of the game, then straight in under an automatic pseudo
    /// ("Joueur4821"), changed in Profil whenever the player likes.
    var body: some View {
        VStack(spacing: 0) {
            // The whole page fits without scrolling: roomy on a big screen, tighter on a small
            // phone (iPhone SE) or a short iPad window, and only scrolls when nothing else fits
            // (very large text).
            ViewThatFits(in: .vertical) {
                welcome(compact: false)
                welcome(compact: true)
                ScrollView { welcome(compact: true) }.scrollBounceBehavior(.basedOnSize)
            }.frame(maxHeight: .infinity, alignment: sizeClass == .regular ? .center : .top)
            VStack(spacing: 4) {
                Button(state.isBusy ? "Un instant…" : "C’est parti", action: start)
                    .buttonStyle(PrimaryPillStyle())
                    .disabled(state.isBusy)
                Button("J’ai déjà un compte") { signingIn = true }
                    .scaledFont(15, .semibold).foregroundStyle(Palette.foreground)
                    .frame(minHeight: 44)
                    .accessibilityIdentifier("existing-account")
            }.padding(.horizontal, 26).padding(.top, 12).padding(.bottom, 8)
        }
        .sheet(isPresented: $signingIn) { SignInSheet() }
    }

    private func welcome(compact: Bool) -> some View {
        VStack(spacing: 0) {
            VowelWord(word: "CONSONNE", font: Typo.wordmark(compact ? 44 : 52))
                .padding(.top, compact ? 14 : 50)
            Text("Retrouvez le mot. Sans ses voyelles.")
                .font(Typo.serifItalic(compact ? 20 : 22)).foregroundStyle(Palette.secondary)
                .multilineTextAlignment(.center).padding(.top, compact ? 8 : 14)
            VStack(spacing: 0) {
                SectionKicker(text: "Exemple").frame(maxWidth: .infinity, alignment: .leading)
                Text("SRR").font(Typo.serif(compact ? 52 : 64)).tracking(3).padding(.top, compact ? 6 : 12)
                Text("Indice : « On le voit sur mon visage. »").scaledFont(15).foregroundStyle(Palette.secondary)
                    .multilineTextAlignment(.center).padding(.top, compact ? 8 : 14)
                Rectangle().fill(Palette.line).frame(height: 1).padding(.vertical, compact ? 12 : 18)
                VowelWord(word: "SOURIRE", font: .system(size: compact ? 26 : 30, weight: .heavy), delay: 0.6).tracking(2.4)
            }.glassCard(radius: 30, padding: compact ? 16 : 22).padding(.top, compact ? 20 : 38)
            VStack(alignment: .leading, spacing: compact ? 10 : 14) {
                bullet("Tapez le mot complet, les accents sont ignorés")
                bullet("Un chrono tourne. Si vous séchez : les voyelles du mot s’allument, puis une phrase (30 s chacun)")
                bullet("Un mot du jour commun, et le mode Classique sans limite")
            }.padding(.horizontal, 6).padding(.top, compact ? 18 : 28)
        }.padding(.horizontal, 26)
    }

    private func bullet(_ text: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 14) {
            Circle().fill(Palette.tertiary).frame(width: 6, height: 6).alignmentGuide(.firstTextBaseline) { $0[VerticalAlignment.center] + 4 }
            Text(text).scaledFont(15).foregroundStyle(Palette.secondary).fixedSize(horizontal: false, vertical: true)
        }
    }

    private func start() {
        guard !state.isBusy else { return }
        Haptics.success()
        Task { await state.start() }
    }
}

/// 1.7.1 (Yasin 13 Dec): no pseudo window any more, the automatic pseudo changes from the home header or
/// Profil. Kept as a no-op so the game screens' call sites stay unchanged.
struct PseudoOfferOnResult: ViewModifier {
    var ready: Bool
    func body(content: Content) -> some View { content }
}
extension View {
    func pseudoOfferOnResult(ready: Bool) -> some View { modifier(PseudoOfferOnResult(ready: ready)) }
    func reminderOfferOnResult(ready: Bool) -> some View { modifier(ReminderOfferOnResult(ready: ready)) }
}

/// Yasin 24 Dec (thread "Améliorer le premier jour des nouveaux"): the daily reminder is offered right on the
/// Mot du jour result, 2 s after it shows, and no longer at the first return home: since 1.7.2 a new player goes
/// from the Mot du jour straight into Classique, and the one who closes the app from there never saw it.
/// Once only (ReminderOffer marks it); same words as on the home page.
struct ReminderOfferOnResult: ViewModifier {
    var ready: Bool
    @Environment(AppState.self) private var state
    @State private var asking = false
    func body(content: Content) -> some View {
        content
            .task(id: ready) {
                guard ready, ReminderOffer.shouldOffer() else { return }
                try? await Task.sleep(for: .seconds(2))
                guard !Task.isCancelled, ready else { return }
                state.reminderPending = false
                switch await ReminderOffer.start() {
                case .systemPrompt, .askInApp: asking = true
                case .unavailable: break
                }
            }
            .alert(ReminderOffer.title, isPresented: $asking) {
                Button("Oui, me le rappeler") { Task { await ReminderOffer.turnOn(state: state) } }
                Button("Non merci", role: .cancel) {}
            } message: {
                Text(ReminderOffer.message())
            }
    }
}

/// The automatic pseudo, ready to change. Changing it asks to accept the
/// community rules (the pseudo is seen by other players); "Plus tard" keeps "Joueur4821".
struct PseudoOfferSheet: View {
    static let offeredKey = "cnsnn.pseudoOfferedTo"
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var accepted = false
    @State private var saving = false
    /// A refused or taken pseudo, said here (the app's alert cannot show over this sheet).
    @State private var problem: String?
    @FocusState private var focused: Bool
    private var trimmed: String { name.trimmingCharacters(in: .whitespacesAndNewlines) }
    private var changed: Bool { trimmed != state.progress.username }
    private var valid: Bool { (2...20).contains(trimmed.count) }
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    Text("Votre pseudo").scaledFont(34, .bold).tracking(-0.6).padding(.top, 28)
                    Text("Les autres joueurs vous voient sous ce nom dans les classements et les duels. Vous pouvez le garder ou le changer.")
                        .scaledFont(16).foregroundStyle(Palette.secondary).padding(.top, 8)
                    TextField("", text: $name, prompt: Text("ex. voyelle_hunter").foregroundStyle(Palette.tertiary))
                        .scaledFont(19, .medium).foregroundStyle(Palette.foreground)
                        .textContentType(.nickname).autocorrectionDisabled().textInputAutocapitalization(.never)
                        .focused($focused).submitLabel(.done)
                        .padding(.horizontal, 20).frame(minHeight: 58)
                        .glassPanel(radius: 20, padding: 0)
                        .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(focused ? Palette.focusRing : .clear, lineWidth: 1))
                        .padding(.top, 26)
                        .accessibilityLabel("Pseudo, entre 2 et 20 caractères")
                        .accessibilityIdentifier("pseudo-offer.field")
                    if let problem { Text(problem).scaledFont(13).foregroundStyle(Palette.red).padding(.horizontal, 4).padding(.top, 10) }
                    if changed && !state.rulesAccepted { acceptance.padding(.top, 14) }
                }.padding(.horizontal, 26)
            }.scrollDismissesKeyboard(.interactively).scrollBounceBehavior(.basedOnSize)
            VStack(spacing: 4) {
                Button(saving ? "Un instant…" : (changed ? "Enregistrer" : "Garder ce pseudo"), action: save)
                    .buttonStyle(PrimaryPillStyle())
                    .disabled(saving || (changed && (!valid || !(accepted || state.rulesAccepted))))
                    .accessibilityIdentifier("pseudo-offer.save")
                Button("Plus tard") { dismiss() }
                    .scaledFont(15, .semibold).foregroundStyle(Palette.foreground).frame(minHeight: 44)
            }.padding(.horizontal, 26).padding(.top, 12).padding(.bottom, 8)
        }
        .onAppear { name = state.progress.username }
        .animation(CNSNNTheme.ease, value: changed)
    }

    /// Community rules and privacy policy, accepted once before a pseudo the other players will see.
    private var acceptance: some View {
        HStack(alignment: .top, spacing: 12) {
            Button { Haptics.selection(); accepted.toggle() } label: {
                Image(systemName: accepted ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 24, weight: .semibold))
                    .foregroundStyle(accepted ? Palette.mint : Palette.tertiary)
                    .frame(width: 44, height: 44)
            }
            .accessibilityIdentifier("pseudo-offer.accept")
            .accessibilityLabel("J’accepte les règles de la communauté et la politique de confidentialité")
            .accessibilityAddTraits(accepted ? .isSelected : [])
            Text("J’accepte les [règles de la communauté](\(Site.rules.absoluteString)) et la [politique de confidentialité](\(Site.privacy.absoluteString)).")
                .scaledFont(14).foregroundStyle(Palette.secondary).tint(Palette.foreground)
                .fixedSize(horizontal: false, vertical: true).padding(.top, 11)
        }
    }

    private func save() {
        guard changed else { dismiss(); return }
        guard valid, accepted || state.rulesAccepted, !saving else { return }
        focused = false
        saving = true
        Task {
            if !state.rulesAccepted { state.acceptRules() }
            let failure = await state.rename(trimmed, quiet: true)
            saving = false
            // A refused or taken pseudo: said in the sheet, which stays to try another one.
            if let failure { problem = failure } else { Haptics.success(); dismiss() }
        }
    }
}

/// Signs in to an existing account from the first launch, so a returning player (new phone,
/// reinstall) finds their profile instead of creating a second one.
struct SignInSheet: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    @State private var email = ""
    @State private var password = ""
    @State private var busy = false
    @State private var message: String?
    private var trimmedEmail: String { email.trimmingCharacters(in: .whitespacesAndNewlines) }
    var body: some View {
        NavigationStack {
            Form {
                if state.cloud == nil {
                    Section { Text("Le serveur est injoignable pour le moment. Réessayez une fois connecté à Internet.") }
                } else {
                    Section {
                        TextField("Email", text: $email).keyboardType(.emailAddress).textContentType(.emailAddress).textInputAutocapitalization(.never).autocorrectionDisabled()
                        SecureField("Mot de passe", text: $password).textContentType(.password)
                        Button("Se connecter") { signIn() }.disabled(busy || trimmedEmail.isEmpty || password.isEmpty)
                        Button("Mot de passe oublié ?") { resetPassword() }.disabled(busy || trimmedEmail.isEmpty)
                    } footer: {
                        Text("Retrouvez votre pseudo, vos stats et votre série, comme sur votre ancien téléphone.")
                    }
                }
                if let message { Section { Text(message).foregroundStyle(.secondary) } }
            }
            .navigationTitle("J’ai déjà un compte")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Fermer") { dismiss() } } }
        }
    }
    private func signIn() {
        run {
            try await state.signIn(email: trimmedEmail, password: password)
            Haptics.success()
            dismiss()
        }
    }
    private func resetPassword() {
        run {
            try await state.cloud?.resetPassword(email: trimmedEmail)
            message = "Si cette adresse correspond à un compte, vous recevrez un lien pour choisir un nouveau mot de passe."
        }
    }
    private func run(_ work: @escaping () async throws -> Void) {
        guard !busy else { return }
        busy = true; message = nil
        Task {
            defer { busy = false }
            do { try await work() } catch { message = CloudError.message(error) }
        }
    }
}

/// The picture in the avatar: the initial or Yoyo in a pose, five a row. The ones still locked show how many
/// Défis du jour open them, and cannot be picked yet.
struct SignPicker: View {
    var name: String
    var color: Int
    @Binding var selection: String?
    var body: some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 0), count: 5), spacing: 6) {
            chip(id: nil, label: "Initiale", defis: 0)
            ForEach(AvatarSign.all) { choice in chip(id: choice.id, label: choice.label, defis: choice.defis) }
        }.padding(4)
    }
    private func chip(id: String?, label: String, defis: Int) -> some View {
        let open = defis <= AvatarSign.defisDone
        let selected = AvatarSign.valid(selection) == id
        return Button { Haptics.selection(); if open { selection = id } } label: {
            VStack(spacing: 4) {
                AvatarView(name: name, colorIndex: color, size: 40, sign: id)
                    .opacity(open ? 1 : 0.35)
                    .overlay(Circle().strokeBorder(Palette.foreground, lineWidth: selected ? 3 : 0).padding(-4))
                Text(open ? " " : "\(defis) défis").scaledFont(9, .semibold).foregroundStyle(Palette.accent).lineLimit(1).fixedSize()
            }
            .frame(maxWidth: .infinity).hitTarget()
        }
        .buttonStyle(PressStyle(scale: 0.9))
        .accessibilityLabel(open ? label : label + ", se débloque après \(defis) défis du jour")
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

struct AvatarPicker: View {
    @Binding var selection: Int
    var body: some View {
        HStack(spacing: 0) {
            ForEach(Palette.avatars.indices, id: \.self) { index in
                Button { Haptics.selection(); selection = index } label: {
                    Circle().fill(Palette.avatars[index]).frame(width: 32, height: 32)
                        .overlay(Circle().strokeBorder(Palette.foreground, lineWidth: selection == index ? 3 : 0).padding(-4))
                        .hitTarget()
                }
                .buttonStyle(PressStyle(scale: 0.9))
                .accessibilityLabel("Couleur \(index + 1)")
                .accessibilityAddTraits(selection == index ? .isSelected : [])
            }
        }.padding(4)
    }
}
