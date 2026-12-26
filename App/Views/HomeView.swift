import SwiftUI
import CNSNNCore

struct HomeView: View {
    @Environment(AppState.self) private var state
    @AppStorage(CNSNNTheme.avatarKey) private var avatar = 0
    @AppStorage(CNSNNTheme.signKey) private var sign: String?
    @State private var category: CNSNNCore.Category?
    @State private var difficulty: Difficulty?
    @State private var showClassic = false
    @State private var pending: GameRoute?
    /// The missed day the player tapped in the week strip, asked before its clock starts.
    @State private var catchUpChoice: String?
    /// A missed Grille or Phrase of this week, tapped in its card's week row.
    @State private var defiCatchUp: DefiCatchUp?
    /// Days of this week played on another phone, found on the server (day to found).
    @State private var playedElsewhere: [String: Bool] = [:]
    @Environment(\.scenePhase) private var scenePhase
    /// Bumped when a saved game changes, so "Partie en cours" stays right.
    @State private var savedRuns = ModeRunStore.inProgress()
    @Environment(\.dynamicTypeSize) private var typeSize
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    var play: (GameRoute) -> Void

    /// The day on screen, moved on at midnight and whenever the app comes back (a notification tap
    /// the next morning), so yesterday's found word never stays up.
    @State private var todayKey = DailySchedule.key()
    /// The top card (1.7, Yasin): the Mot du jour; swiped left, the Phrase du jour; again, the Grille du jour.
    @State private var topPage = 0
    /// The finger's sideways move on the top card; let go, it springs back while the page springs on, so the cards
    /// slide like pages instead of appearing at once (Yasin, 4 Dec).
    @GestureState(resetTransaction: Transaction(animation: .spring(response: 0.38, dampingFraction: 0.86))) private var topDrag: CGFloat = 0
    @State private var topWidth: CGFloat = 360
    /// True while a finger slides the top card sideways and just after: the Phrase and Grille cards are
    /// buttons, and a swipe that ends on them must not open the game (Yasin's TestFlight 1.7, 4 Dec).
    @State private var swipingTop = false
    /// The tabs' height over the top cards, measured: each card leaves that much room at its top.
    @State private var topTabsHeight: CGFloat = 52
    @AppStorage(Holiday.previewKey) private var preview = ""
    @AppStorage(EndlessGridCount.key) private var endlessDone = 0
    /// A holiday (Noël, Nouvel An, Épiphanie): its pictures on the cards, as in notes/grille-6x6/fetes.
    private var holiday: Holiday? { _ = preview; return Holiday.of(todayKey) }
    private var todayAttempt: Attempt? { state.progress.attempts.first { $0.dailyKey == todayKey } }
    /// Only reveal the consonants once the daily card is locked, so the clock is already running.
    private var startedDailyCard: Card? {
        state.progress.dailyStarted[todayKey].flatMap { state.card(id: $0) }
    }

    var body: some View {
        ScrollViewReader { reader in
        ScrollView {
            VStack(spacing: 16) {
                header
                // The free Firestore quota is used up for today: one calm line instead of errors everywhere.
                if state.isServerFull {
                    Label(CloudError.serverFull.errorDescription ?? "", systemImage: "hourglass")
                        .scaledFont(14).foregroundStyle(Palette.secondary).frame(maxWidth: .infinity, alignment: .leading)
                        .glassPanel(radius: 24, padding: 16).accessibilityIdentifier("home.serverFull")
                }
                topCards
                modes.id("home.modes")
                Label(syncLabel, systemImage: state.uid == nil ? "iphone" : "checkmark.icloud")
                    .font(.footnote).foregroundStyle(Palette.tertiary).padding(.top, 4)
            }.padding(.horizontal, 20).padding(.top, 8)
            .background(alignment: .top) { if let holiday { holidayTop(holiday) } }
        }.tabBarInset().scrollIndicators(.hidden)
        // 1.7.2 news, "Voir": down to "Jouer aussi", where the Duel and the grids are.
        .onChange(of: state.showModes, initial: true) { _, show in
            guard show else { return }
            Task {
                try? await Task.sleep(for: .seconds(0.35)); state.showModes = false
                withAnimation(reduceMotion ? nil : .easeInOut(duration: 0.6)) { reader.scrollTo("home.modes", anchor: .top) }
            }
        }
        }
        .onReceive(NotificationCenter.default.publisher(for: UserDefaults.didChangeNotification).receive(on: RunLoop.main)) { _ in
            let runs = ModeRunStore.inProgress()
            if runs != savedRuns { savedRuns = runs }
        }
        .sheet(isPresented: $showClassic, onDismiss: {
            if let route = pending { pending = nil; play(route) }
        }) {
            classicSheet.presentationDetents([.large]).presentationDragIndicator(.visible)
                .presentationBackground { NightSheetBackground() }
        }
        .confirmationDialog(catchUpChoice.map { "Rattraper le mot du " + Format.weekday($0) + " ?" } ?? "",
                            isPresented: Binding(get: { catchUpChoice != nil }, set: { if !$0 { catchUpChoice = nil } }),
                            titleVisibility: .visible, presenting: catchUpChoice) { day in
            Button("Jouer") { play(GameRoute(mode: .daily, catchUpDay: day)) }
            Button("Annuler", role: .cancel) {}
        } message: { _ in
            Text("Il compte au classement de la semaine avec 5 minutes en plus. Le chrono démarre dès l’ouverture.")
        }
        .confirmationDialog(defiCatchUp.map { "Rattraper la " + ($0.kind == .grid ? "grille" : "phrase") + " du " + Format.weekday($0.day) + " ?" } ?? "",
                            isPresented: Binding(get: { defiCatchUp != nil }, set: { if !$0 { defiCatchUp = nil } }),
                            titleVisibility: .visible, presenting: defiCatchUp) { choice in
            Button("Jouer") { play(GameRoute(mode: .classic, catchUpDay: choice.day, defi: choice.kind)) }
            Button("Annuler", role: .cancel) {}
        } message: { _ in
            Text("Elle compte au classement de ce jour avec 5 minutes en plus. Le chrono démarre dès l’ouverture.")
        }
        .task(id: "\(todayKey)|\(state.uid ?? "")") {
            // A missed day may have been played on another phone.
            guard let cloud = state.cloud, let uid = state.uid else { return }
            for day in state.catchUpDays() where day.status == .open && playedElsewhere[day.key] == nil {
                if let result = try? await cloud.dailyResult(uid: uid, day: day.key) { playedElsewhere[day.key] = result.correct }
            }
        }
        // "Défier un ami" on the daily result: opens the Duel screen once the game has closed.
        .onChange(of: state.challengeRequest) { _, _ in
            Task { try? await Task.sleep(for: .seconds(0.7)); openDuel() }
        }
        .task(id: state.uid) {
            await state.refreshChallenges()
            await state.refreshSprintLeader()
            await state.refreshChampions()
            await state.refreshAppConfig()
            await state.tournament.refresh(state: state)
        }
        // Today's rank on the card: read again when the server confirms a result, and every few minutes.
        .task(id: "\(state.rankingsVersion)-\(todayKey)-\(todayAttempt != nil)") { await state.refreshHomeDayRank() }
        .onChange(of: scenePhase) { _, phase in
            guard phase == .active else { return }
            todayKey = DailySchedule.key()
            Task {
                await state.refreshChallenges(); await state.refreshSprintLeader()
                await state.refreshChampions(); await state.refreshAppConfig(); await state.tournament.refresh(state: state)
                await state.refreshHomeDayRank()
            }
        }
        .task(id: todayKey) {
            // Wakes up just after midnight to show the new word, then waits for the next day.
            let calendar = DailySchedule.calendar
            let now = Date()
            let midnight = calendar.date(byAdding: .day, value: 1, to: calendar.startOfDay(for: now)) ?? now
            try? await Task.sleep(for: .seconds(max(1, midnight.timeIntervalSince(now) + 1)))
            if !Task.isCancelled { todayKey = DailySchedule.key() }
        }
    }

    private var header: some View {
        HStack(alignment: .center) {
            VStack(alignment: .leading, spacing: 0) {
                Text("Bonjour,").scaledFont(15).foregroundStyle(Palette.secondary)
                Text(state.progress.username).scaledFont(30, .bold).tracking(-0.6).lineLimit(1).minimumScaleFactor(0.6)
                // The automatic pseudo ("Joueur4821"): a quiet way to choose one, never a question.
                if NameFilter.isAutomatic(state.progress.username) {
                    Button { Haptics.selection(); state.renameRequest += 1 } label: {
                        Label("Choisir mon pseudo", systemImage: "pencil").scaledFont(13, .semibold).foregroundStyle(Palette.secondary)
                    }.buttonStyle(PressStyle()).padding(.top, 2).accessibilityIdentifier("home.choose-pseudo")
                }
            }
            Spacer(minLength: 12)
            StreakPill(streak: state.official?.currentStreak() ?? state.progress.streak())
            AvatarView(name: state.progress.username, colorIndex: avatar, size: 40, sign: sign)
        }.padding(.horizontal, 2).padding(.top, 6).padding(.bottom, 4)
    }

    /// One card for the day: the kicker with Classement and Partager at the top right, the consonants
    /// (or the found word) with Jouer, then this week's 7 days at the bottom.
    /// The three daily challenges in the top card's place, one at a time: a swipe sideways moves to the next,
    /// three dots under it say where we are. All three are laid on top of each other so the card keeps the
    /// height of the tallest and the page under it never jumps. The rest of the home page does not move.
    /// Where the top cards stand, in pages: the page shown, moved by the finger (with some resistance past the
    /// first and the last card).
    private var topPosition: CGFloat {
        let raw = CGFloat(topPage) - topDrag / topWidth
        if raw < 0 { return raw * 0.3 }
        if raw > 2 { return 2 + (raw - 2) * 0.3 }
        return raw
    }

    /// Today's three steps in the tabs' order: Mot, Phrase, Grille.
    private var topDone: [Bool] {
        let steps = DefiProgress.steps(state.progress, day: todayKey)
        return [steps[0], steps[2], steps[1]]
    }
    private var allTopDone: Bool { !topDone.contains(false) }

    private var topTabs: some View {
        let names = ["Mot", "Phrase", "Grille"]
        let done = topDone
        return VStack(spacing: 10) {
            HStack(spacing: 3) {
                ForEach(0..<3, id: \.self) { index in
                    let selected = index == topPage
                    Button {
                        guard index != topPage else { return }
                        Haptics.selection()
                        withAnimation(.spring(response: 0.38, dampingFraction: 0.86)) { topPage = index }
                    } label: {
                        HStack(spacing: 6) {
                            Text(names[index]).scaledFont(14, selected ? .bold : .semibold).lineLimit(1).minimumScaleFactor(0.7)
                                .foregroundStyle(selected ? Palette.foreground : Palette.secondary)
                            if done[index] {
                                Image(systemName: "checkmark").font(.system(size: 11, weight: .bold)).foregroundStyle(Palette.mint)
                            } else {
                                Circle().fill(Palette.red).frame(width: 7, height: 7)
                            }
                        }
                        .frame(maxWidth: .infinity).padding(.vertical, 8)
                        .background(RoundedRectangle(cornerRadius: 11, style: .continuous).fill(selected ? Color.white.opacity(0.14) : .clear))
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(PressStyle())
                    .accessibilityLabel(["Mot du jour", "Phrase du jour", "Grille du jour"][index] + (done[index] ? ", fait" : ", à faire"))
                    .accessibilityAddTraits(selected ? .isSelected : [])
                    .accessibilityIdentifier("home.tab.\(index)")
                }
            }
            .padding(3)
            .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(Color.black.opacity(0.28)))
            if allTopDone {
                Text("Défi du jour terminé, bravo !").scaledFont(13, .bold).foregroundStyle(Palette.accent)
                    .accessibilityIdentifier("home.defi.complete")
            }
        }
        .animation(CNSNNTheme.ease, value: allTopDone)
    }

    /// Room for the tabs at the top of each card.
    private func topRoom() -> some View { Color.clear.frame(height: max(0, topTabsHeight - 6)) }

    private var topCards: some View {
        let pages = 3
        return VStack(spacing: 10) {
            ZStack(alignment: .top) {
                dailyCard.goldDone(allTopDone).topPage(0, position: topPosition, width: topWidth)
                defiCard(.phrase).goldDone(allTopDone).topPage(1, position: topPosition, width: topWidth)
                defiCard(.grid).goldDone(allTopDone).topPage(2, position: topPosition, width: topWidth)
            }
            // Opens on the first step still to play (all done: stays where it is).
            .onChange(of: topDone, initial: true) { _, done in
                if done[topPage], let next = done.firstIndex(of: false) { topPage = next }
            }
            // The three tabs (Yasin, 26 Dec): Mot · Phrase · Grille, a red dot on the ones still to play, a check on the
            // ones done. They stay put while the cards slide under them; each card keeps room for them at its top.
            .overlay(alignment: .top) {
                topTabs.padding(.horizontal, 16).padding(.top, 16)
                    .background(GeometryReader { proxy in Color.clear.onAppear { topTabsHeight = proxy.size.height }
                        .onChange(of: proxy.size.height) { _, height in topTabsHeight = height } })
            }
            .background(GeometryReader { proxy in Color.clear.onAppear { topWidth = max(1, proxy.size.width) }
                .onChange(of: proxy.size.width) { _, width in topWidth = max(1, width) } })
            .contentShape(Rectangle())
            .simultaneousGesture(
                DragGesture(minimumDistance: 24)
                    .updating($topDrag) { value, drag, _ in
                        if abs(value.translation.width) > abs(value.translation.height) { drag = value.translation.width }
                    }
                    .onChanged { value in
                        if abs(value.translation.width) > abs(value.translation.height), !swipingTop { swipingTop = true }
                    }
                    .onEnded { value in
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) { swipingTop = false }
                        // A short flick is enough: 15 % of the card's width, or a quick throw.
                        let moved = abs(value.translation.width) > 0.15 * topWidth || abs(value.predictedEndTranslation.width) > 0.5 * topWidth
                        guard abs(value.translation.width) > abs(value.translation.height) * 1.5, moved else { return }
                        let next = min(pages - 1, max(0, topPage + (value.translation.width < 0 ? 1 : -1)))
                        guard next != topPage else { return }
                        Haptics.selection()
                        withAnimation(.spring(response: 0.38, dampingFraction: 0.86)) { topPage = next }
                    }
            )
        }
    }

    /// The Phrase or the Grille du jour on the home page, built like the Mot du jour card (Yasin, 4 Dec, mockup
    /// notes/accueil-1-7/maquette-accueil-v2.png): the kicker with Classement, then nothing to read before the clock
    /// starts ("· · ·" for the Phrase, a decoy grid always the same for the Grille) with Jouer, an italic line,
    /// and this week's 7 days of that challenge. Done: the answer, the time with its hints and the place.
    private func defiCard(_ kind: DefiKind) -> some View {
        let result = state.defiResult(kind, day: todayKey)
        let place = state.defiPlace(kind, day: todayKey)
        let open: () -> Void = {
            guard !swipingTop else { return }
            Haptics.selection(); play(GameRoute(mode: .classic, defi: kind))
        }
        return VStack(alignment: .leading, spacing: 0) {
            topRoom()
            HStack(alignment: .center, spacing: 8) {
                SectionKicker(text: kind.title, color: Palette.foreground)
                if result != nil { Label("trouvé", systemImage: "checkmark").scaledFont(13, .semibold).foregroundStyle(Palette.mint) }
                Spacer(minLength: 4)
                if state.cloud != nil || result != nil {
                    Button { Haptics.selection(); state.leaderboardRequest += 1 } label: { cornerIcon(.ranking) }
                        .buttonStyle(PressStyle()).accessibilityLabel("Classement")
                }
            }
            // The three cards keep the tallest one's height: what's left is shared above and below the middle,
            // never one hole under it (Yasin, 5 Dec 23h29).
            Spacer(minLength: 0)
            if kind == .grid {
                let grid = DefiSchedule.grid(forKey: todayKey)
                if let result {
                    // Done: today's real grid, the mystery word's letters in gold, the word, then one line time · place like the
                    // Mot du jour (Yasin, 5 Dec 23h23: the card was too tall, the hints count doesn't matter).
                    HStack(alignment: .center, spacing: 14) {
                        DoneGrid(grid: grid)
                        // The column takes all the room left by the grid: inside an HStack with a Spacer, texts that
                        // may shrink were given their smallest size (tiny word on every iPhone, captures 6 Dec).
                        VStack(alignment: .leading, spacing: 3) {
                            HighlightedWord(word: grid.mystery.uppercased(), font: Typo.serif(30))
                            Text("\(grid.theme) · \(grid.words.count) mots").scaledFont(13, .semibold).foregroundStyle(Palette.secondary).lineLimit(1)
                            Text(grid.clue).font(Typo.serifItalic(14)).foregroundStyle(Palette.secondary).lineLimit(1)
                            defiLine(result, place: place).padding(.top, 4)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }.padding(.top, 10)
                } else {
                    HStack(alignment: .center, spacing: 14) {
                        MiniGrid(letters: Self.decoyGrid)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(grid.theme).font(Typo.serif(30)).lineLimit(1).minimumScaleFactor(0.6)
                            Text("\(grid.words.count) mots + 1 mot mystère").scaledFont(13).foregroundStyle(Palette.secondary)
                            Button("Jouer", action: open).buttonStyle(PrimaryPillStyle(height: 46)).frame(width: 116).padding(.top, 6)
                                .accessibilityIdentifier("home.defi.grille.play")
                        }
                        Spacer(minLength: 0)
                    }.padding(.top, 10)
                }
            } else if let result {
                // Done: the phrase on 2 lines at most, its moral on one, then time · place like the Mot du jour
                // (Yasin, 5 Dec 23h23: the phrase took the whole card and pushed the modes off screen).
                let phrase = DefiSchedule.phrase(forKey: todayKey)
                HighlightedWord(word: phrase.text.uppercased(), font: Typo.serif(24), lines: 2)
                    .frame(maxWidth: .infinity, alignment: .leading).padding(.top, 8)
                Text(phrase.moral + ".").font(Typo.serifItalic(15)).foregroundStyle(Palette.secondary)
                    .lineLimit(1).minimumScaleFactor(0.75).padding(.top, 4)
                defiLine(result, place: place).padding(.top, 8)
            } else {
                HStack(alignment: .center, spacing: 14) {
                    Text("· · ·").font(Typo.serif(34)).tracking(6).foregroundStyle(Palette.tertiary).accessibilityLabel("Phrase masquée")
                    Spacer(minLength: 4)
                    Button("Jouer", action: open).buttonStyle(PrimaryPillStyle(height: 54)).frame(width: 128)
                        .accessibilityIdentifier("home.defi.phrase.play")
                }.padding(.top, 4)
                Text("Un proverbe, une morale, un chrono.").font(Typo.serifItalic(18)).foregroundStyle(Palette.secondary).padding(.top, 8)
            }
            Spacer(minLength: 0)
            Rectangle().fill(Palette.line).frame(height: 1).padding(.top, 14).padding(.bottom, 12)
            defiWeek(kind)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .glassCard(radius: 32, padding: 20)
        .contentShape(Rectangle())
        .onTapGesture { if result != nil { open() } }
        .accessibilityIdentifier("home.defi.\(kind.rawValue)")
    }

    /// Always the same made-up consonants: the Grille card shows what the game looks like, never today's grid
    /// (it could be searched before the clock starts).
    static let decoyGrid = "BRTMSLCPNDVTGRLSMCHNTBPRFLDSKMTNRCVL"

    /// Time (30 min at most) in gold, then the place, on one line like the Mot du jour.
    private func defiLine(_ result: DefiResult, place: (rank: Int, players: Int)?) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 8) {
            Text(Format.time(min(result.timeMs, DefiSchedule.maxMs))).scaledFont(20, .bold).monospacedDigit().foregroundStyle(Palette.accent)
                .fixedSize()
            if let place {
                Text("· " + Format.ordinal(place.rank) + " / " + Format.number(place.players) + " joueur" + (place.players > 1 ? "s" : ""))
                    .scaledFont(13, .semibold).foregroundStyle(Palette.foreground.opacity(0.85))
            }
        }
        .lineLimit(1).minimumScaleFactor(0.7)
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("home.defi.numbers")
    }

    /// This week's days of one challenge, Monday to Sunday: a mint check when it was done that day, a play
    /// symbol on a missed day, which can still be caught up this week with 5 minutes more (like the Mot du jour).
    private func defiWeek(_ kind: DefiKind) -> some View {
        let letters = ["L", "M", "M", "J", "V", "S", "D"]
        return HStack {
            ForEach(Array(DefiProgress.week(todayKey).enumerated()), id: \.offset) { index, day in
                let done = state.defiResult(kind, day: day) != nil
                let today = day == todayKey
                let coming = day > todayKey
                let missed = !done && day < todayKey && day >= DefiSchedule.start
                let shape = RoundedRectangle(cornerRadius: 10, style: .continuous)
                Button {
                    guard !swipingTop else { return }
                    Haptics.selection()
                    if missed { defiCatchUp = DefiCatchUp(kind: kind, day: day) } else if today && !done { play(GameRoute(mode: .classic, defi: kind)) }
                } label: {
                    VStack(spacing: 4) {
                        shape.fill(done ? Palette.mint : coming ? Color.clear : Palette.fill1).frame(width: 30, height: 30)
                            .overlay(shape.strokeBorder(today ? Palette.foreground : Palette.line,
                                                        style: StrokeStyle(lineWidth: today ? 1.5 : 1, dash: coming ? [3, 3] : [])))
                            .overlay {
                                if done { Image(systemName: "checkmark").font(.system(size: 13, weight: .bold)).foregroundStyle(Palette.ink) }
                                else if missed { Image(systemName: "play.fill").font(.system(size: 12, weight: .bold)).foregroundStyle(Palette.foreground) }
                            }
                        Text(letters[index]).scaledFont(11, today ? .bold : .regular).foregroundStyle(today ? Palette.foreground : Palette.tertiary)
                    }
                    .frame(maxWidth: .infinity).contentShape(Rectangle())
                }
                .buttonStyle(PressStyle(scale: 0.92))
                .allowsHitTesting(missed || (today && !done))
                .accessibilityLabel(Format.day(day) + (done ? " : fait" : today ? " : à jouer" : missed ? " : manqué, à rattraper avec 5 minutes en plus" : ""))
                .accessibilityIdentifier("defiweek.\(kind.rawValue).\(day)")
            }
        }
    }

    private var dailyCard: some View {
        let crown = state.champions?.weekCrown(today: todayKey)
        let crowned = crown != nil && crown?.uid == state.uid
        return VStack(alignment: .leading, spacing: 0) {
            topRoom()
            if let crown { weekCrown(name: crown.name, mine: crowned) }
            HStack(alignment: .center, spacing: 8) {
                dailyKicker(done: todayAttempt != nil)
                Spacer(minLength: 4)
                if state.cloud != nil || todayAttempt != nil {
                    Button { Haptics.selection(); state.leaderboardRequest += 1 } label: {
                        cornerIcon(.ranking)
                    }.buttonStyle(PressStyle()).accessibilityLabel("Classement")
                }
                if let attempt = todayAttempt {
                    ShareResultLink(attempt: attempt, card: state.card(id: attempt.cardID), mode: .daily) {
                        cornerIcon(.share)
                    }.buttonStyle(PressStyle()).accessibilityLabel("Partager")
                }
            }
            if let attempt = todayAttempt {
                dailyDone(attempt)
            } else {
                let consonants = startedDailyCard?.wordNoVowels
                HStack(alignment: .center, spacing: 14) {
                    Text(consonants ?? "· · ·")
                        .font(Typo.serif(consonants == nil ? 34 : 46)).tracking(consonants == nil ? 6 : 3)
                        .lineLimit(1).minimumScaleFactor(0.4)
                        .foregroundStyle(consonants == nil ? Palette.tertiary : Palette.foreground)
                        .accessibilityLabel(consonants.map { "Consonnes : " + $0.map(String.init).joined(separator: ", ") } ?? "Mot masqué")
                    Spacer(minLength: 4)
                    Button(consonants == nil ? "Jouer" : "Reprendre") { guard !swipingTop else { return }; Haptics.selection(); play(GameRoute(mode: .daily)) }
                        .buttonStyle(PrimaryPillStyle(height: 54)).frame(width: 128)
                        .tutorialTarget(.play)
                }.padding(.top, 4)
                Text(consonants == nil ? "Un mot, un indice, un chrono." : "Votre chrono tourne. Reprenez la partie.")
                    .font(Typo.serifItalic(18)).foregroundStyle(Palette.secondary).padding(.top, 8)
                    .accessibilityLabel((consonants == nil ? "Un mot, un indice, un chrono." : "Votre chrono tourne.")
                        + (state.uid == nil ? " Une seule partie par jour, enregistrée sur cet iPhone." : " Le même mot pour tous, une seule partie classée par jour."))
            }
            if state.cloud != nil || ScreenshotDemo.isActive {
                Rectangle().fill(Palette.line).frame(height: 1).padding(.top, 16).padding(.bottom, 12)
                weekRow
            } else {
                GoldGiftRow(today: todayKey)
            }
        }.glassCard(radius: 32, padding: 20)
        .overlay {
            // Last week's number 1: a gold edge on their own card.
            if crowned {
                RoundedRectangle(cornerRadius: 32, style: .continuous)
                    .strokeBorder(LinearGradient(colors: [Palette.accentTop, Palette.accent.opacity(0.25)], startPoint: .top, endPoint: .bottom), lineWidth: 1.5)
                    .allowsHitTesting(false)
            }
        }
        .overlay(alignment: .bottomTrailing) {
            if let holiday { HolidayPicture(holiday: holiday, spot: .scene, width: 120).padding(.trailing, 6).offset(y: 16) }
        }
        .overlay(alignment: .top) {
            if let holiday { HolidayPicture(holiday: holiday, spot: .edge, width: nil).padding(.horizontal, 16).offset(y: -9) }
        }
        .overlay(alignment: .topTrailing) {
            if let holiday { HolidayPicture(holiday: holiday, spot: .corner2, width: 62).offset(x: 14, y: -24) }
        }
        .overlay(alignment: .topLeading) {
            if let holiday { HolidayPicture(holiday: holiday, spot: .corner, width: 74).rotationEffect(.degrees(-16)).offset(x: -18, y: -30) }
        }
        .tutorialTarget(.daily).padding(.top, 2)
    }

    /// A holiday's top of page: a branch at the top left, a bauble hanging at the top right, a few flakes.
    private func holidayTop(_ holiday: Holiday) -> some View {
        ZStack(alignment: .top) {
            HStack(alignment: .top) {
                HolidayPicture(holiday: holiday, spot: .branch, width: 150).offset(x: -18, y: -40)
                Spacer()
                HolidayPicture(holiday: holiday, spot: .hanging, width: 40).offset(x: -4, y: -46)
            }
            HolidayPicture(holiday: holiday, spot: .year, width: 250).offset(x: 50, y: -64)
            HolidayPicture(holiday: holiday, spot: .particle, width: 26).opacity(0.7).offset(x: 10, y: -24)
            HolidayPicture(holiday: holiday, spot: .particle, width: 18).opacity(0.55).offset(x: 70, y: 6)
            HolidayPicture(holiday: holiday, spot: .particle, width: 22).opacity(0.5).offset(x: -40, y: 10)
        }
    }

    /// Last week's number 1 of the Mot du jour, at the top of the card on one centred line, the same size
    /// for both parts: "CHAMPION DE LA SEMAINE · NORITCHOU", the name's vowels in gold like a found word.
    private func weekCrown(name: String, mine: Bool) -> some View {
        var line = AttributedString("CHAMPION DE LA SEMAINE")
        line.foregroundColor = Palette.secondary
        var dot = AttributedString("  ·  ")
        dot.foregroundColor = Palette.accent
        line += dot
        for character in name.uppercased() {
            var letter = AttributedString(String(character))
            letter.foregroundColor = Vowels.contains(character) ? Palette.vowel : Palette.foreground
            line += letter
        }
        return Text(line).scaledFont(12, .bold).tracking(1.4).lineLimit(1).minimumScaleFactor(0.7)
            .frame(maxWidth: .infinity, alignment: .center)
            .padding(.bottom, 12)
            .accessibilityLabel(mine ? "Vous êtes champion de la semaine" : "Champion de la semaine : " + name)
            .accessibilityIdentifier("weekCrown")
    }

    private func cornerIcon(_ picto: Picto) -> some View {
        PictoView(picto: picto, tint: Palette.foreground, size: 19)
            .frame(width: 36, height: 36).glassCapsule().frame(minWidth: 44, minHeight: 44)
    }

    /// This week's daily words, Monday to Sunday, like the 7 days in Stats: a green check for a found word,
    /// a red cross for a lost one. A missed day can be caught up: it counts in the week with 5 minutes more.
    private var weekRow: some View {
        let days = state.dailyWeek().map { day in playedElsewhere[day.key].map { CatchUp.Day(key: day.key, status: .played(found: $0)) } ?? day }
        let letters = ["L", "M", "M", "J", "V", "S", "D"]
        // The Mot d'or's gift sits on the day it was earned: the last day found this week (else today).
        let earnedIndex = days.lastIndex { $0.status == .played(found: true) } ?? days.firstIndex { $0.status == .today } ?? 0
        let todayIndex = days.firstIndex { $0.key == todayKey } ?? 0
        return GoldGiftWeek(today: todayKey) { gift in
            // A gift still to earn waits on the day it will open (Yasin 15 Dec); past Sunday, it does not show.
            let giftIndex = gift?.ahead.map { todayIndex + $0 } ?? earnedIndex
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    ForEach(Array(days.enumerated()), id: \.element.id) { index, day in
                        let hasGift = gift != nil && index == giftIndex && giftIndex < days.count
                        // A gift still to earn on today's own cell: the tap still plays the day.
                        Button { if let gift, hasGift, !(gift.ahead == 0 && playable(day.status)) { gift.open() } else { tap(day) } } label: {
                            VStack(spacing: 4) {
                                if let gift, hasGift { gift.cell } else { weekCell(day.status) }
                                Text(letters[index]).scaledFont(11, day.status == .today ? .bold : .regular)
                                    .foregroundStyle(day.status == .today ? Palette.foreground : Palette.tertiary)
                            }.frame(maxWidth: .infinity).contentShape(Rectangle())
                        }
                        .buttonStyle(PressStyle(scale: 0.92))
                        .allowsHitTesting(hasGift || playable(day.status))
                        .accessibilityLabel(hasGift ? (gift?.ahead != nil ? "Mot d’or, à gagner" : gift?.welcome == true ? "Mot d’or de bienvenue, à ouvrir" : "Mot d’or du dimanche, à ouvrir")
                                            : Format.day(day.key) + " : " + spoken(day.status))
                        .accessibilityIdentifier(hasGift ? (gift?.ahead != nil ? "gold.gift.locked" : "gold.gift") : "week.\(day.key)")
                    }
                }
                // "Touchez le cadeau" only the day it was won; the days after, the week's usual line (Yasin 14 Dec).
                (gift?.note ?? (gift?.ahead == nil && days.indices.contains(giftIndex) && days[giftIndex].key == todayKey ? gift?.caption : nil) ?? weekLine(days)).scaledFont(12).foregroundStyle(Palette.tertiary).lineLimit(2)
                    .frame(maxWidth: .infinity, alignment: .center)
            }
        }
    }

    private func weekCell(_ status: CatchUp.Status) -> some View {
        let shape = RoundedRectangle(cornerRadius: 10, style: .continuous)
        let (color, symbol, ink): (Color, String?, Color) = switch status {
        case .played(true): (Palette.mint, "checkmark", Palette.ink)
        case .played(false): (Palette.red, "xmark", Palette.ink)
        case .open: (Palette.fill1, "play.fill", Palette.foreground)
        case .later: (Palette.fill1, "clock", Palette.tertiary)
        case .today, .coming: (Palette.fill1, nil, Palette.foreground)
        }
        // The days to come are dashed and empty: the days played stand out.
        let coming = status == .coming
        return shape.fill(coming ? Color.clear : color).frame(width: 30, height: 30)
            .overlay(shape.strokeBorder(status == .today ? Palette.foreground : Palette.line,
                                        style: StrokeStyle(lineWidth: status == .today ? 1.5 : 1, dash: coming ? [3, 3] : [])))
            .overlay {
                // A symbol as well as the colour, so the week reads without colour vision.
                if let symbol { Image(systemName: symbol).font(.system(size: 12, weight: .bold)).foregroundStyle(ink) }
            }
    }

    private func playable(_ status: CatchUp.Status) -> Bool {
        switch status { case .open, .today: true; default: false }
    }
    private func tap(_ day: CatchUp.Day) {
        // A swipe to the next card that started on a day (Yasin, 6 Dec: it opened the Mot du jour).
        guard !swipingTop else { return }
        Haptics.selection()
        switch day.status {
        case .open: catchUpChoice = day.key
        case .today: play(GameRoute(mode: .daily))
        default: break
        }
    }
    /// Days to catch up first; otherwise the week's goal: "Revenez demain → 2/7 cette semaine" once today
    /// is played (not on Sunday), else "1/7 cette semaine".
    private func weekLine(_ days: [CatchUp.Day]) -> Text {
        let open = days.filter { $0.status == .open }.count
        if open > 0 { return Text("\(open) jour\(open > 1 ? "s" : "") à rattraper (+5 min)") }
        for day in days { if case .later(let date) = day.status { return Text("À rattraper dès " + Format.hour(date)) } }
        let found = days.filter { $0.status == .played(found: true) }.count
        let tomorrow = days.contains { $0.status == .coming } && days.allSatisfy { $0.status != .today }
        let goal = Text("\(found + (tomorrow ? 1 : 0))/7").fontWeight(.bold).foregroundColor(Palette.accent)
        return tomorrow ? Text("Revenez demain → ") + goal + Text(" cette semaine") : goal + Text(" cette semaine")
    }
    private func spoken(_ status: CatchUp.Status) -> String {
        switch status {
        case .played(true): "trouvé"
        case .played(false): "raté"
        case .open: "manqué, à rattraper avec 5 minutes en plus"
        case .later(let date): "manqué, à rattraper dès " + Format.hour(date)
        case .today: "aujourd’hui, à jouer"
        case .coming: "à venir"
        }
    }

    /// "MOT DU JOUR", with the date before playing. Once played, the word, the green day and the time say it.
    private func dailyKicker(done: Bool) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 8) {
            SectionKicker(text: "Mot du jour", color: Palette.foreground).fixedSize().accessibilityLabel("Mot du jour")
            if !done {
                Text(Date.now.formatted(.dateTime.weekday(.abbreviated).day().month(.abbreviated).locale(Locale(identifier: "fr_FR"))))
                    .scaledFont(13).foregroundStyle(Palette.tertiary).lineLimit(1)
            }
        }
    }

    /// The word, the time in gold and today's rank, then when the next word comes. Up to 8 letters the result
    /// sits to the right of the word ("BALADE    0:51 / 12e / 140 joueurs"); a longer word keeps the whole
    /// width and the result goes on one line under it.
    @ViewBuilder private func dailyDone(_ attempt: Attempt) -> some View {
        let word = (state.card(id: attempt.cardID)?.wordFull ?? "").uppercased()
        let counted = attempt.correct && attempt.timeMs >= DailyScore.missedMs
        let rank = state.homeDayRank(day: todayKey)
        let time = Text(attempt.correct ? Format.time(counted ? attempt.timeMs : attempt.shownMs) : "Raté").monospacedDigit()
            .foregroundColor(attempt.correct ? Palette.accent : Palette.secondary)
        let place = rank.flatMap { r in r.rank.map { Format.ordinal($0) + " / " + Format.number(r.players) + " joueur" + (r.players > 1 ? "s" : "") } }
        VStack(alignment: .leading, spacing: 10) {
            if word.count <= 8 {
                HStack(alignment: .lastTextBaseline, spacing: 12) {
                    HighlightedWord(word: word, font: Typo.serif(40)).tracking(1)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    VStack(alignment: .trailing, spacing: 3) {
                        time.scaledFont(24, .bold)
                        if let place { Text(place).scaledFont(12, .semibold).foregroundStyle(Palette.foreground.opacity(0.85)) }
                    }.lineLimit(1).fixedSize()
                    .accessibilityElement(children: .combine).accessibilityIdentifier("dailyResult")
                }
            } else {
                HighlightedWord(word: word, font: Typo.serif(40)).tracking(1)
                    .frame(maxWidth: .infinity, alignment: .leading)
                HStack(alignment: .firstTextBaseline, spacing: 8) {
                    time.scaledFont(20, .bold)
                    if let place { Text("· " + place).scaledFont(13, .semibold).foregroundStyle(Palette.foreground.opacity(0.85)) }
                }.lineLimit(1).minimumScaleFactor(0.7)
                .accessibilityElement(children: .combine).accessibilityIdentifier("dailyResult")
            }
            TimelineView(.periodic(from: .now, by: 30)) { context in
                // A day counts 10 minutes at most: past that, what the ranking counts comes first.
                Text((counted ? "Compté " + Format.clock(DailyScore.missedMs) + " au classement · " : "")
                     + "Nouveau mot dans " + Format.nextWord(seconds: secondsToNextWord(from: context.date)))
                    .scaledFont(13).foregroundStyle(Palette.tertiary).lineLimit(1).minimumScaleFactor(0.7)
            }
        }.padding(.top, 4)
    }

    // MARK: Modes

    /// Classique, Sprint, Survie and Double sens: two columns, one on the largest text sizes.
    private var modes: some View {
        let columns = typeSize.isAccessibilitySize ? [GridItem(.flexible())] : [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)]
        return VStack(alignment: .leading, spacing: 12) {
            SectionKicker(text: "Jouer aussi").padding(.leading, 4).padding(.top, 6)
            // A friend's challenge to play (or mine to finish) stays one tap away; otherwise only the two cards.
            if let featured = state.featuredChallenge(), featured.state != .waiting {
                ChallengeTile(open: openDuel, play: { play(GameRoute(mode: .classic, challenge: $0)) })
            }
            // 1.7.1 (notes/modes-a-debloquer): while something is still locked, Classique and the modes come first,
            // Duel and Tournoi last; once all is open, the usual order.
            let anyLocked = Unlockable.allCases.contains { !state.isOpen($0) }
            if !anyLocked { duelTournament }
            LazyVGrid(columns: columns, spacing: 12) {
                ModeTile(picto: .classic, tint: Palette.foreground, title: "Classique", tagline: "Jouez sans limite.",
                         detail: Format.wordsFound(state.wordsFound), inProgress: false) {
                    showClassic = true
                }
                // Grilles en illimité take Double sens's place (Yasin, 24 Dec): same unlock, at 10 words.
                ForEach(anyLocked ? [PlayMode.survival, .sprint] : [PlayMode.sprint, .survival]) { mode in
                    let item = Unlockable.allCases.first { $0.mode == mode }
                    let left = item.map { state.wordsLeft($0) } ?? 0
                    ModeTile(picto: mode.picto, tint: mode.tint, title: mode.title, tagline: mode.tagline,
                             detail: recordLine(mode), inProgress: savedRuns.contains(mode),
                             crowned: mode == .sprint && state.uid != nil && state.sprintLeader?.uid == state.uid,
                             wash: mode == .sprint ? holiday?.cool : nil, gift: mode == .sprint ? holiday : nil,
                             lock: left > 0 ? (left, item?.words ?? 0) : nil,
                             fresh: item.map { state.freshlyOpened.contains($0.rawValue) } ?? false) {
                        if let item { state.freshlyOpened.remove(item.rawValue) }
                        play(GameRoute(mode: .classic, play: mode))
                    }
                }
                endlessTile
            }
            if anyLocked { duelTournament }
        }
    }

    private func openDuel() {
        state.freshlyOpened.remove(Unlockable.duel.rawValue)
        play(GameRoute(mode: .classic, duel: true))
    }
    private var endlessTile: some View {
        let left = state.wordsLeft(.duo)
        return ModeTile(picto: .defi, tint: Palette.accent, title: "Grilles en illimité", tagline: "Une nouvelle grille à chaque partie.",
                        detail: endlessDone > 0 ? Format.number(endlessDone) + (endlessDone > 1 ? " grilles terminées" : " grille terminée") : "Première partie",
                        inProgress: false, lock: left > 0 ? (left, Unlockable.duo.words) : nil,
                        fresh: state.freshlyOpened.contains(Unlockable.duo.rawValue)) {
            state.freshlyOpened.remove(Unlockable.duo.rawValue)
            play(GameRoute(mode: .classic, defi: .grid, endless: true))
        }
    }

    private var duelTournament: some View {
        DuelTournamentCards(duel: openDuel,
                            tournament: { state.freshlyOpened.remove(Unlockable.tournament.rawValue); play(GameRoute(mode: .classic, tournament: true)) },
                            duelLeft: state.wordsLeft(.duel), tournamentLeft: state.wordsLeft(.tournament))
    }

    private func recordLine(_ mode: PlayMode) -> String {
        let records = state.progress.records(mode)
        guard records.total(ModeStat.games) > 0 else { return "Première partie" }
        return "Record " + ModeRecordText.main(mode, records)
    }

    private var classicSheet: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .firstTextBaseline) {
                SectionKicker(text: "Classique", color: Palette.secondary)
                Spacer()
            }
            Text("Jouez sans limite").scaledFont(24, .bold).tracking(-0.2).padding(.top, 10)
            // 1.7.1: the word milestones (every mode) in place of the old Classique levels.
            MilestoneLine(words: state.wordsFound).padding(.top, 16)
            // Every choice is shown at once, so players see they can pick a theme or a level.
            VStack(alignment: .leading, spacing: 10) {
                SectionKicker(text: "Catégorie", color: Palette.secondary)
                FlowLayout(spacing: 8, centred: false) {
                    Chip(title: "Toutes", selected: category == nil) { category = nil }
                    ForEach(CNSNNCore.Category.choices) { item in
                        Chip(title: item.rawValue, selected: category == item) { category = item }
                    }
                }
                SectionKicker(text: "Difficulté", color: Palette.secondary).padding(.top, 10)
                FlowLayout(spacing: 8, centred: false) {
                    Chip(title: "Toutes", selected: difficulty == nil) { difficulty = nil }
                    ForEach(Difficulty.allCases) { item in
                        Chip(title: item.rawValue, selected: difficulty == item) { difficulty = item }
                    }
                }
            }.padding(.top, 22)
            Spacer(minLength: 20)
            Button("Lancer une partie") {
                Haptics.selection()
                pending = GameRoute(mode: .classic, category: category, difficulty: difficulty)
                showClassic = false
            }.buttonStyle(PrimaryPillStyle(height: 56))
        }
        .padding(.horizontal, 24).padding(.top, 28).padding(.bottom, 16)
        .environment(\.colorScheme, .dark)
    }

    private var syncLabel: String {
        if state.uid == nil { return state.cloud == nil ? "Progression enregistrée sur cet iPhone" : (state.isServerFull ? "Serveur plein" : "Hors connexion") + " · progression gardée sur cet iPhone" }
        if state.isAnonymous { return "Sauvegardé en ligne · compte invité" }
        return "Sauvegardé en ligne · " + (state.email ?? "compte permanent")
    }

    private func secondsToNextWord(from date: Date) -> Int {
        let calendar = DailySchedule.calendar
        let midnight = calendar.date(byAdding: .day, value: 1, to: calendar.startOfDay(for: date)) ?? date
        return max(0, Int(midnight.timeIntervalSince(date)))
    }
}

/// One mode on the home page: its pictogram and name on one line, its promise and the player's record.
/// No text is ever cut: on a narrow screen or with large text the card grows instead.
struct ModeTile: View {
    var picto: Picto
    var tint: Color
    var title: String
    var tagline: String
    var detail: String
    var inProgress: Bool
    /// The player holds the Sprint record: a gold crown on the card.
    var crowned = false
    /// A holiday: the card's wash, and its gift in the bottom right corner (Sprint at Noël).
    var wash: Color? = nil
    var gift: Holiday? = nil
    /// 1.7.1: still locked, words left out of the words needed (notes/modes-a-debloquer).
    var lock: (left: Int, total: Int)? = nil
    /// Just opened (this launch): a gold edge and "NOUVEAU" until it is played.
    var fresh = false
    var action: () -> Void
    var body: some View {
        Button { if lock == nil { Haptics.selection(); action() } else { Haptics.failure() } } label: {
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 8) {
                    PictoView(picto: picto, tint: tint, size: 24)
                    // One line, shrunk if needed: never cut inside the word ("Survi / e" next to "En cours", build 60).
                    Text(title).scaledFont(18, .bold).tracking(-0.2).foregroundStyle(Palette.foreground)
                        .lineLimit(1).minimumScaleFactor(0.65)
                    Spacer(minLength: 0)
                    if crowned {
                        Image(systemName: "crown.fill").font(.system(size: 16, weight: .semibold)).foregroundStyle(Palette.accent)
                            .accessibilityLabel("Vous détenez le record")
                    }
                }
                .opacity(lock == nil ? 1 : 0.38).padding(.trailing, lock == nil ? 0 : 24)
                Text(tagline).scaledFont(13).foregroundStyle(Palette.secondary)
                    .fixedSize(horizontal: false, vertical: true).padding(.top, 8)
                    .opacity(lock == nil ? 1 : 0.38)
                Spacer(minLength: 10)
                if let lock {
                    LockedFooter(left: lock.left, total: lock.total)
                } else if fresh {
                    FreshTag()
                } else if inProgress {
                    // In the footer, not next to the title where it squeezed the name (build 60).
                    Text("En cours").scaledFont(11, .semibold).foregroundStyle(Palette.mint)
                        .padding(.horizontal, 8).frame(minHeight: 22)
                        .background(Capsule().fill(Palette.mint.opacity(0.12)))
                } else {
                    Text(detail).scaledFont(12, .medium).foregroundStyle(Palette.tertiary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .frame(maxWidth: .infinity, minHeight: 112, alignment: .topLeading)
            .glassPanel(radius: 26, padding: 16)
            .background { if let wash { RoundedRectangle(cornerRadius: 26, style: .continuous).fill(wash.opacity(0.5)) } }
            .overlay(alignment: .bottomTrailing) { if let gift { HolidayPicture(holiday: gift, spot: .gift, width: 54).offset(x: 10, y: 12) } }
            .modifier(LockedLook(locked: lock != nil))
            .modifier(FreshLook(fresh: fresh))
            .contentShape(RoundedRectangle(cornerRadius: 26, style: .continuous))
        }
        .buttonStyle(PressStyle())
        .accessibilityElement(children: .combine)
        .accessibilityLabel(lock.map { "\(title), verrouillé. Encore \($0.left) mots à trouver pour le débloquer" } ?? "\(title). \(tagline) \(detail)" + (crowned ? ". Vous détenez le record" : "") + (inProgress ? ". Partie en cours" : ""))
        .accessibilityAddTraits(.isButton)
    }
}

extension PlayMode {
    var picto: Picto {
        switch self {
        case .sprint: .sprint
        case .survival: .survival
        case .duo: .duo
        }
    }
    var symbol: String {
        switch self {
        case .sprint: "stopwatch.fill"
        case .survival: "heart.fill"
        case .duo: "square.split.2x1.fill"
        }
    }
    /// A quiet tint per mode, only on its glyph.
    var tint: Color {
        switch self {
        case .sprint: Palette.mint
        case .survival: Palette.red
        case .duo: Color(red: 0.62, green: 0.71, blue: 1.0)
        }
    }
    var tagline: String {
        switch self {
        case .sprint: "90 secondes pour battre votre record."
        case .survival: "Jusqu’où irez-vous avec 3 vies ?"
        case .duo: "Deux mots, les mêmes consonnes."
        }
    }
}

struct ProgressBar: View {
    var value: Double
    var color: Color
    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(Palette.fill1)
                Capsule().fill(color).frame(width: geo.size.width * min(max(value, 0), 1))
            }
        }.frame(height: 6)
            .accessibilityElement().accessibilityValue("\(Int(value * 100)) %")
    }
}

enum ShareText {
    /// Wordle-like (Yasin, 6 Dec): "CNSNN #54 · Mot du jour", the time with one bulb per hint, the consonants.
    static func daily(_ attempt: Attempt, card: Card?) -> String {
        let day = attempt.dailyKey ?? DailySchedule.key(attempt.date)
        let title = "CNSNN " + (DailySchedule.shareNumber(forKey: day).map { "#\($0)" } ?? day) + " · Mot du jour"
            + (attempt.catchUp == true ? " (rattrapé)" : "")
        let hints = DailySchedule.hintsTaken(attempt)
        let outcome = attempt.correct
            ? "⏱ " + Format.time(attempt.shownMs) + (hints > 0 ? " " + String(repeating: "💡", count: min(hints, 8)) : " sans indice")
            : "❌ pas trouvé"
        return title + "\n" + outcome + (card.map { "\n" + $0.wordNoVowels } ?? "") + invitation
    }
    static func classic(_ attempt: Attempt, card: Card?) -> String {
        let outcome = attempt.correct ? "trouvé en \(Format.time(attempt.shownMs))" : "raté"
        return "CNSNN · Classique : \(outcome)" + (card.map { "\n" + $0.wordNoVowels } ?? "") + invitation
    }
    /// Every share says where to get the game.
    static let invitation = "\nJouez aussi : " + Site.app.absoluteString
}

/// Picture shared after a game: only the consonants (no spoiler), the result and the wordmark.
struct ShareCard: View {
    var title: String
    var consonants: String
    var outcome: String
    var correct: Bool
    var body: some View {
        VStack(spacing: 0) {
            HighlightedWord(word: "CONSONNE", font: Typo.wordmark(30))
            Text(title.uppercased()).font(.system(size: 13, weight: .bold)).tracking(1.6).foregroundStyle(Palette.secondary).padding(.top, 10)
            Spacer(minLength: 16)
            BoardLetters(text: consonants, size: 72, tracking: 4).foregroundStyle(Palette.foreground)
            Capsule().fill(Palette.accent).frame(width: 44, height: 4).padding(.top, 18)
            Text(outcome).font(.system(size: 21, weight: .semibold)).foregroundStyle(correct ? Palette.mint : Palette.secondary)
                .multilineTextAlignment(.center).padding(.top, 18)
            Spacer(minLength: 16)
            Text("Trouverez-vous les voyelles ?").font(Typo.serifItalic(21)).foregroundStyle(Palette.accent)
        }
        .padding(34).frame(width: 360, height: 450)
        .background(LinearGradient(colors: [Palette.backgroundTop, Palette.background], startPoint: .top, endPoint: .bottom))
        .environment(\.colorScheme, .dark)
    }

    @MainActor static func image(_ attempt: Attempt, card: Card?, mode: GameMode) -> Image? {
        guard let card else { return nil }
        let title = mode == .daily ? "Mot du jour · " + (attempt.dailyKey ?? DailySchedule.key(attempt.date)) : "Classique"
        let outcome = attempt.correct ? "Trouvé en \(Format.time(attempt.shownMs))" : "Raté cette fois"
        let renderer = ImageRenderer(content: ShareCard(title: title, consonants: card.wordNoVowels, outcome: outcome, correct: attempt.correct))
        renderer.scale = 3
        return renderer.uiImage.map { Image(uiImage: $0) }
    }
}

/// Shares the result as a picture with its text, or as text alone if the picture cannot be drawn.
struct ShareResultLink<Label: View>: View {
    var attempt: Attempt
    var card: Card?
    var mode: GameMode
    @ViewBuilder var label: () -> Label
    @State private var image: Image?
    private var text: String { mode == .daily ? ShareText.daily(attempt, card: card) : ShareText.classic(attempt, card: card) }
    var body: some View {
        Group {
            if let image {
                ShareLink(item: image, message: Text(text), preview: SharePreview("CNSNN", image: image), label: label)
            } else {
                ShareLink(item: text, label: label)
            }
        }
        .task(id: attempt.id + (card?.wordNoVowels ?? "")) { image = ShareCard.image(attempt, card: card, mode: mode) }
    }
}

private extension View {
    /// The three daily steps done: a gold edge on the top card until midnight.
    func goldDone(_ done: Bool) -> some View {
        overlay {
            if done {
                RoundedRectangle(cornerRadius: 32, style: .continuous)
                    .strokeBorder(LinearGradient(colors: [Palette.accentTop, Palette.accent.opacity(0.35)], startPoint: .top, endPoint: .bottom), lineWidth: 1.5)
                    .allowsHitTesting(false)
            }
        }
    }

    /// One page of the home's top card: in place when it is the current one (following the finger while
    /// swiped), otherwise hidden beside it. Hidden pages still give their height, so nothing under them moves.
    /// One of the top cards, slid to where it stands: `position` is in pages (1.5 = halfway from the Phrase to
    /// the Grille), so the card shown follows the finger and the next one comes in from the side.
    func topPage(_ index: Int, position: CGFloat, width: CGFloat) -> some View {
        let offset = CGFloat(index) - position
        let distance = min(1, abs(offset))
        return self
            .offset(x: offset * width)
            .opacity(1 - distance)
            .scaleEffect(1 - 0.04 * distance)
            .allowsHitTesting(abs(offset) < 0.5)
            .accessibilityHidden(abs(offset) >= 0.5)
    }
}

/// A missed Grille or Phrase of this week, to catch up.
struct DefiCatchUp: Equatable {
    var kind: DefiKind
    var day: String
}
