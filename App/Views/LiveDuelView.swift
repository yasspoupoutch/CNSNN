import SwiftUI
import CNSNNCore

// Duel en direct: looking for an opponent (or waiting for a friend with a link), the 3-2-1, the words with
// both players face to face on top, the result with its Éclairs and the rematch (notes/duel/nouvel-ecran,
// notes/duel/recap-duel-interactif.md).

struct LiveDuelView: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.dynamicTypeSize) private var typeSize
    @State private var session: LiveDuelSession
    @State private var height: CGFloat = 800
    @State private var confirmQuit = false
    @State private var shakes: CGFloat = 0
    @State private var showPassed = false
    /// "Trouvé !": when both players began to come in, once per duel.
    @State private var arrivedAt: Date?
    @State private var introduced: String?
    /// The 48-hour challenge is on its way to the server.
    @State private var sending = false
    /// Opens a 48-hour challenge in place of this screen.
    private let playChallenge: (Challenge) -> Void

    init(start: LiveDuelSession.Start, playChallenge: @escaping (Challenge) -> Void) {
        _session = State(initialValue: LiveDuelSession(start: start))
        self.playChallenge = playChallenge
    }

    var body: some View {
        ZStack {
            AmbientBackground(dimmed: session.phase == .live)
            TimelineView(.periodic(from: .now, by: 0.25)) { _ in
                VStack(spacing: 0) {
                    if !folded { topBar }
                    content
                }.padding(.horizontal, 16).padding(.top, 4).padding(.bottom, 6).readableWidth()
            }
            .background { GeometryReader { geo in Color.clear.onAppear { height = geo.size.height }.onChange(of: geo.size.height) { _, h in height = h } } }
        }
        .environment(\.colorScheme, .dark)
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
        .task {
            session.myUID = myUID
            DuelSound.warmWord()
            if session.phase == .connecting { await session.begin(state: state) }
        }
        // What the clock alone decides: the end of the minute, a rematch nobody answered.
        .task {
            while !Task.isCancelled {
                try? await Task.sleep(for: .milliseconds(250))
                session.tick(state: state)
            }
        }
        // The opponent found a word: felt and heard, softly.
        .onChange(of: session.scoredTick) { _, _ in Haptics.burst(); DuelSound.scored() }
        // Each emote has its sound: softer from the other player while the words are being played.
        .onChange(of: session.theirEmoteAt) { _, at in
            guard at != nil, let emote = session.theirEmote else { return }
            Haptics.selection(); DuelSound.emote(emote, volume: duelState == .playing ? 0.35 : 0.8)
        }
        .onChange(of: session.myEmoteAt) { _, at in if at != nil, let emote = session.myEmote { DuelSound.emote(emote, volume: 0.6) } }
        .onChange(of: toIntroduce, initial: true) { _, id in
            guard let id, introduced != id else { return }
            introduced = id
            if reduceMotion { return }
            arrivedAt = Date()
            Task {
                try? await Task.sleep(for: .seconds(DuelArrival.hit))
                if introduced == id, duelState == .countdown { Haptics.burst() }
                try? await Task.sleep(for: .seconds(DuelArrival.seconds - DuelArrival.hit))
                if introduced == id { arrivedAt = nil }
            }
        }
        .onDisappear { session.leave(state: state) }
        .onChange(of: session.mistakeTick) { _, _ in
            withAnimation(reduceMotion ? nil : .linear(duration: 0.42)) { shakes += 1 }
            AccessibilityNotification.Announcement("Ce n’est pas le mot").post()
        }
        .onChange(of: session.passedTick) { _, tick in
            guard let word = session.passed else { return }
            showPassed = true
            AccessibilityNotification.Announcement("C’était " + word).post()
            Task { try? await Task.sleep(for: .seconds(2)); if session.passedTick == tick { showPassed = false } }
        }
        .confirmationDialog("Quitter le duel ?", isPresented: $confirmQuit, titleVisibility: .visible) {
            Button("Abandonner", role: .destructive) { session.leave(state: state); dismiss() }
            Button("Continuer à jouer", role: .cancel) {}
        } message: { Text("Quitter maintenant fait perdre le duel.") }
    }

    /// Me; the invented duel of the pictures plays offline, without a signed-in player.
    private var myUID: String? { state.uid ?? (ScreenshotDemo.duelActive ? ScreenshotDemo.uid : nil) }
    private var duelState: LiveDuel.State? { session.state(uid: myUID) }
    private var opponent: LiveDuel.Side? {
        guard let uid = myUID, let duel = session.duel, !duel.isOpen else { return nil }
        return duel.theirs(uid)
    }

    /// The duel just found, when enough of the five seconds is left to present both players.
    private var toIntroduce: String? {
        guard let duel = session.duel, let startMs = duel.startMs, duelState == .countdown,
              Double(startMs - session.nowMs) > DuelArrival.seconds * 1000 + 700 else { return nil }
        return duel.id
    }
    private func arrival(_ date: Date) -> DuelArrival {
        if let arrivedAt { return DuelArrival(t: max(0, date.timeIntervalSince(arrivedAt))) }
        // The very first picture, before the arrival has begun.
        return !reduceMotion && toIntroduce != nil && introduced != toIntroduce ? DuelArrival(t: 0) : .over
    }

    /// A short iPhone (SE), or bigger letters on a small one.
    private var short: Bool { height < (typeSize >= .xLarge ? 740 : 660) }
    /// While playing on a short iPhone, the title gives its place to the face to face, or the word would have none.
    private var folded: Bool { short && (duelState == .playing || duelState == .finished) }

    private var quitButton: some View {
        CircleIconButton(symbol: "xmark", label: "Quitter") {
            switch duelState {
            case .countdown?, .playing?: confirmQuit = true
            default: session.leave(state: state); dismiss()
            }
        }
    }
    private var topBar: some View {
        HStack {
            quitButton
            Spacer()
        }
        .overlay {
            ZStack {
                if justScored, let opponent {
                    Text("\(opponent.name) vient de marquer !").scaledFont(14, .bold).foregroundStyle(Palette.onAccent).lineLimit(1).minimumScaleFactor(0.7)
                        .padding(.horizontal, 16).padding(.vertical, 8).background(Capsule().fill(Palette.accent))
                        .transition(reduceMotion ? .opacity : .scale(scale: 0.8).combined(with: .opacity))
                        .accessibilityIdentifier("duelScored")
                } else if !isOver {
                    Text(session.mode == .chrono ? "Duel · 1 minute" : "Duel en direct").scaledFont(16, .semibold).lineLimit(1).accessibilityAddTraits(.isHeader).transition(.opacity)
                }
            }
            .padding(.horizontal, 52)
            .animation(reduceMotion ? .easeOut(duration: 0.2) : CNSNNTheme.spring, value: justScored)
        }
        .frame(minHeight: 48)
    }
    /// For a moment after the opponent's word. Not in a minute's duel, where words come every few seconds: the score jumps.
    private var justScored: Bool {
        duelState == .playing && session.mode == .words && session.scoredAt.map { Date().timeIntervalSince($0) < 1.8 } ?? false
    }
    private var isOver: Bool { if case .over? = duelState { return true }; return false }

    @ViewBuilder private var content: some View {
        switch session.phase {
        case .connecting:
            centered { ProgressView().tint(Palette.secondary); line("Connexion…") }
        case .searching(let since):
            DuelSearchView(since: since)
        case .nobody:
            DuelNobodyView(short: short, again: { session.searchAgain(state: state) }, invite: { restart(.link(.words)) }) { made in
                session.leave(state: state)
                playChallenge(made)
            }
        case .waiting:
            waiting
        case .live:
            live
        case .failed(let text):
            centered {
                Text(text).scaledFont(16).multilineTextAlignment(.center).foregroundStyle(Palette.secondary).padding(.horizontal, 20)
                Button("Réessayer") { restart(session.start) }.buttonStyle(GlassPillStyle(height: 50)).padding(.top, 20).padding(.horizontal, 40)
            }
        }
    }

    private func centered<Content: View>(@ViewBuilder _ inner: () -> Content) -> some View {
        VStack(spacing: 0) {
            Spacer()
            inner()
            Spacer()
        }.frame(maxWidth: .infinity)
    }
    private func line(_ text: String) -> some View {
        Text(text).scaledFont(14).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true).padding(.horizontal, 24).padding(.top, 10)
    }
    private func restart(_ start: LiveDuelSession.Start) {
        session.leave(state: state)
        session = LiveDuelSession(start: start)
        session.myUID = myUID
        Task { await session.begin(state: state) }
    }

    // MARK: Waiting for a friend

    private var waiting: some View {
        centered {
            DuelGlyph(size: 64)
            if session.mode == .chrono { SectionKicker(text: "Chrono 1 minute", color: Palette.duelBlueText).padding(.top, 14) }
            Text("Envoyez ce code à un ami").scaledFont(20, .bold).padding(.top, 16)
            Text(session.duel?.code ?? "······").font(.system(size: 44, weight: .heavy, design: .rounded)).tracking(6)
                .foregroundStyle(Palette.duelText).padding(.top, 10).textSelection(.enabled)
                .accessibilityLabel("Code : " + (session.duel?.code.map { $0.map(String.init).joined(separator: " ") } ?? ""))
            if let code = session.duel?.code {
                ShareLink(item: LiveDuelInvite.shareText(code: code, mode: session.mode)) { Label("Envoyer le lien", systemImage: "square.and.arrow.up") }
                    .buttonStyle(DuelButtonStyle(height: 50)).padding(.top, 18)
                    .accessibilityIdentifier("shareLiveDuel")
            }
            HStack(spacing: 8) {
                ProgressView().tint(Palette.duelSoft)
                Text("En attente de votre ami…").scaledFont(14, .semibold).foregroundStyle(Palette.duelSoft)
            }.padding(.top, 24)
            line("Il a 15 minutes pour ouvrir le lien ou taper le code dans Duel › Défier un ami. Gardez cet écran ouvert : le duel démarre dès qu’il arrive.")
        }
    }

    // MARK: The duel

    @ViewBuilder private var live: some View {
        if let duel = session.duel, let uid = myUID, let game = session.game {
            let chrono = duel.mode == .chrono
            switch duel.state(for: uid, now: session.nowMs) {
            case .countdown:
                let left = min(max(1, Int(ceil(Double((duel.startMs ?? 0) - session.nowMs) / 1000))), 5)
                TimelineView(.animation(minimumInterval: nil, paused: arrivedAt == nil)) { timeline in
                    let arrival = arrival(timeline.date)
                    centered {
                        faces(duel, uid: uid, size: 84, arrival: arrival) { side in
                            HStack(spacing: 6) {
                                if let bolts = side.bolts { BoltText(DuelText.bolts(bolts), 16, .bold).foregroundStyle(Palette.accent) }
                                if let badge = state.champions?.badge(side.uid) { BadgeMark(badge: badge.badge, sparkle: badge.sparkle, size: 22) }
                            }.padding(.top, 2)
                        }
                        ZStack {
                            Text("\(left)").font(.system(size: 110, weight: .heavy)).monospacedDigit().foregroundStyle(Palette.duelBlueText)
                                .contentTransition(.numericText()).animation(reduceMotion ? nil : .snappy, value: left)
                                .scaleEffect(0.7 + 0.3 * arrival.number).opacity(arrival.number)
                            if arrival.title > 0 { Text("Adversaire trouvé !").font(Typo.serifItalic(34)).multilineTextAlignment(.center).opacity(arrival.title) }
                        }.padding(.top, 10)
                        VStack(spacing: 0) {
                            line(chrono ? "1 minute, les mêmes mots pour les deux. Celui qui en trouve le plus gagne." : "Mêmes 5 mots, au même moment. Chaque mot passé ajoute 20 s.")
                            emotes(48).padding(.top, 22)
                        }.opacity(arrival.number)
                    }
                }
            case .playing:
                versus(duel, uid: uid, game: game)
                if game.finished {
                    // The finish is on its way to the server, which stamps the official time.
                    centered { ProgressView().tint(Palette.secondary); line(chrono ? "Tous les mots sont trouvés !" : "Envoi de votre temps…") }
                } else {
                    board(game, chrono: chrono)
                }
            case .finished:
                versus(duel, uid: uid, game: game)
                if chrono {
                    centered {
                        Text("Fin de la minute !").font(Typo.serifItalic(34))
                        line("On compte les mots…")
                    }
                } else {
                    centered {
                        Text("Votre temps").scaledFont(14).foregroundStyle(Palette.tertiary)
                        Text(ChallengeFormat.time(duel.scoreMs(duel.mine(uid)) ?? game.scoreMs(elapsed: session.elapsedMs)))
                            .font(.system(size: 60, weight: .heavy)).monospacedDigit()
                        let left = duel.leftToBeatMs(for: uid, now: session.nowMs) ?? 0
                        line("\(duel.theirs(uid).name) doit finir en moins de \(ChallengeFormat.time(left)) pour vous battre.")
                        emotes(48).padding(.top, 26)
                    }
                }
            case .waiting:
                centered { ProgressView().tint(Palette.secondary) }
            case .over(let result):
                resultPage(duel, uid: uid, result: result, game: game)
            }
        } else {
            centered { ProgressView().tint(Palette.secondary) }
        }
    }

    private func emotes(_ size: CGFloat) -> EmoteRow {
        EmoteRow(emotes: session.emotes(state), ready: session.emoteReady, size: size) { session.send($0, state: state) }
    }

    /// Both players side by side, big, with what goes under each name.
    private func faces<Below: View>(_ duel: LiveDuel, uid: String, size: CGFloat, winner: String? = nil, arrival: DuelArrival = .over, @ViewBuilder below: @escaping (LiveDuel.Side) -> Below) -> some View {
        let mine = duel.mine(uid), other = duel.theirs(uid)
        return HStack(alignment: .bottom, spacing: 0) {
            DuelFace(side: mine, name: "Vous", size: size, emote: session.myShownEmote,
                     crowned: winner == mine.uid, faded: winner == other.uid) { below(mine) }
                .offset(x: -260 * arrival.away(second: false) - 12 * arrival.push)
            Spacer(minLength: 0)
            DuelFace(side: other, name: other.name, size: size, emote: session.theirShownEmote,
                     crowned: winner == other.uid, faded: winner == mine.uid) { below(other) }
                .offset(x: 260 * arrival.away(second: true) + 12 * arrival.push)
        }
        .overlay { Text("VS").font(Typo.wordmark(24)).foregroundStyle(Palette.duelFaint).opacity(arrival.versus).accessibilityHidden(true) }
        // Between both faces, whatever the width of the iPhone; its light goes over them.
        .overlay {
            GeometryReader { geo in
                let side = min(210, (geo.size.width - size * 2.4) * 1.45)
                ArrivalBolt(arrival: arrival).frame(width: side, height: side).position(x: geo.size.width / 2, y: geo.size.height / 2 - 16)
            }.allowsHitTesting(false)
        }
        .padding(.horizontal, 6)
    }

    /// While playing: face to face, the words found by each, my word's number and the chrono. On a short iPhone it is
    /// one low line that also holds the cross and, for a moment, "X vient de marquer !".
    private func versus(_ duel: LiveDuel, uid: String, game: ChallengeGame) -> some View {
        let mine = duel.mine(uid), other = duel.theirs(uid)
        let chrono = duel.mode == .chrono
        let found = max(game.found, mine.found)
        let left = duel.leftMs(now: session.nowMs)
        let low = folded
        let news: String? = !low ? nil : justScored ? "\(other.name) vient de marquer !" : other.quit ? "\(other.name) est parti" : other.finished && !chrono ? "\(other.name) a fini" : nil
        let clock = chrono ? ChallengeFormat.time(left)
            : "MOT \(min(game.index + 1, ChallengeRules.words)) / \(ChallengeRules.words)  ·  \(ChallengeFormat.time(game.scoreMs(elapsed: session.elapsedMs)))"
        let card = HStack(spacing: 0) {
            DuelFace(side: mine, name: low ? "" : "Vous", size: low ? 36 : 46, emote: session.myShownEmote)
            VStack(spacing: 2) {
                HStack(spacing: 10) {
                    DuelScore(value: found, ahead: found >= other.found)
                    Text("–").scaledFont(24).foregroundStyle(Palette.duelFaint)
                    DuelScore(value: other.found, ahead: other.found > found)
                }
                Text(news ?? clock)
                    .scaledFont(chrono && news == nil ? (low ? 15 : 18) : low ? 11 : 12, .bold).monospacedDigit().tracking(news == nil ? 0.6 : 0).lineLimit(1).minimumScaleFactor(0.7)
                    .foregroundStyle(low && justScored || chrono && left <= 10_000 ? Palette.accent : Palette.duelBlueText)
            }.frame(maxWidth: .infinity)
            DuelFace(side: other, name: low ? "" : other.quit ? "parti" : other.finished && !chrono ? "a fini" : other.name, size: low ? 36 : 46, emote: session.theirShownEmote)
        }
        .padding(.horizontal, 6).padding(.vertical, low ? 4 : 8).modifier(DuelBlueSurface())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Vous \(found), \(other.name) \(other.found)" + (other.quit ? ", a quitté" : other.finished ? ", a fini" : ""))
        return HStack(spacing: 8) {
            if low { quitButton }
            card
        }.padding(.top, low ? 0 : 4)
    }

    private func board(_ game: ChallengeGame, chrono: Bool) -> some View {
        WordsBoard(game: game, answer: session.answer, answerWrong: session.answerWrong, cursor: session.cursor,
                   passed: session.passed, showPassed: showPassed, shakes: shakes,
                   press: session.press, delete: session.delete, clear: session.clear, moveCursor: session.moveCursor,
                   placeCursor: session.placeCursor, skip: { session.skip(state: state) }, submit: { session.submit(state: state) },
                   emotes: emotes(40), skipCosts: !chrono)
    }

    // MARK: Result

    private func resultPage(_ duel: LiveDuel, uid: String, result: LiveDuel.Result, game: ChallengeGame) -> some View {
        let me = duel.mine(uid), other = duel.theirs(uid)
        let winner = result == .won ? me.uid : result == .lost ? other.uid : nil
        return VStack(spacing: 0) {
            ScrollView {
                VStack(spacing: 0) {
                    faces(duel, uid: uid, size: short ? 72 : 92, winner: winner) { side in
                        Text(score(side, duel)).font(Typo.wordmark(25)).lineLimit(1).minimumScaleFactor(0.6)
                            .foregroundStyle(side.uid == winner ? Palette.mint : Palette.duelFaint).padding(.top, 2)
                    }.padding(.top, short ? 12 : 26) // Room for the emotes, taller than the faces.
                    Text(title(result, me: me, other: other, chrono: duel.mode == .chrono)).font(Typo.serifItalic(result == .lost ? 30 : 42))
                        .foregroundStyle(result == .won ? Palette.mint : result == .lost ? Palette.foreground : Palette.duelBlueText)
                        .multilineTextAlignment(.center).padding(.top, short ? 6 : 18).accessibilityIdentifier("duelResult")
                    if other.quit { Text("\(other.name) a quitté le duel.").scaledFont(13).foregroundStyle(Palette.duelFaint).padding(.top, 4) }
                    gained(duel, result: result, other: other)
                    if !game.missed.isEmpty {
                        let missed = game.missed.prefix(5)
                        Text((missed.count > 1 ? "Les réponses manquées : " : "La réponse manquée : ") + missed.map { "« \($0) »" }.joined(separator: ", ") + ".")
                            .scaledFont(13).foregroundStyle(Palette.tertiary).multilineTextAlignment(.center).padding(.horizontal, 16).padding(.top, 12)
                    }
                    if !other.quit && !me.quit {
                        emotes(short ? 46 : 58).padding(.top, short ? 6 : 24)
                        Text("Envoyez une réaction à \(other.name)").scaledFont(12).foregroundStyle(Palette.duelFaint).padding(.top, short ? 4 : 8)
                    }
                }.frame(maxWidth: .infinity).padding(.bottom, short ? 8 : 16)
            }
            .scrollIndicators(.hidden).scrollBounceBehavior(.basedOnSize)
            next(duel, uid: uid, result: result, other: other)
        }
        .task(id: duel.id) {
            if result == .won { Haptics.success() } else if result == .lost { Haptics.failure() }
            session.resend(state: state)
            session.settle(result, state: state)
        }
    }
    private func score(_ side: LiveDuel.Side, _ duel: LiveDuel) -> String {
        if side.quit { return "abandon" }
        if duel.mode == .chrono { return "\(side.found) mot\(side.found > 1 ? "s" : "")" }
        return duel.scoreMs(side).map(ChallengeFormat.time) ?? "—"
    }
    private func title(_ result: LiveDuel.Result, me: LiveDuel.Side, other: LiveDuel.Side, chrono: Bool) -> String {
        switch result {
        case .won: "Victoire !"
        case .lost: me.quit ? "Vous avez quitté le duel" : chrono ? "\(other.name) a trouvé plus de mots" : "\(other.name) a été plus rapide"
        case .draw: "Égalité !"
        }
    }

    /// What the duel brought: "+3 ⚡ éclairs · total 45", then the next place within reach.
    private func gained(_ duel: LiveDuel, result: LiveDuel.Result, other: LiveDuel.Side) -> some View {
        let demo = ScreenshotDemo.duelActive
        let gain = state.duels.gain?.duel == duel.id ? state.duels.gain : demo ? DuelStore.Gain(duel: duel.id, change: 3, total: 45, counted: true) : nil
        // The room is kept from the start, so nothing jumps when the server has counted the duel.
        return VStack(spacing: 8) {
            if let gain, gain.counted {
                let won = gain.change > 0, change = won ? "+\(gain.change)" : gain.change < 0 ? "−\(-gain.change)" : "0"
                HStack(spacing: 8) {
                    BoltText(change + " ⚡", 20, .heavy).foregroundStyle(won ? Palette.accent : Palette.foreground)
                    Text("éclairs · total \(gain.total)").scaledFont(14, .semibold).foregroundStyle(Palette.secondary)
                }
                .padding(.horizontal, 18).padding(.vertical, 9)
                .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(Palette.accent.opacity(won ? 0.13 : 0.06)))
                .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(Palette.accent.opacity(won ? 0.4 : 0.18), lineWidth: 1))
                .accessibilityElement(children: .ignore).accessibilityLabel(DuelText.spoken("\(change) ⚡ · total \(gain.total)")).accessibilityIdentifier("duelGain")
                if let opened = gain.opened {
                    HStack(spacing: 6) {
                        EmotePicture(emote: opened).frame(width: 30, height: 30)
                        Text("Nouvelle réaction : \(opened.label)").scaledFont(14, .semibold).foregroundStyle(Palette.accent)
                    }.accessibilityElement(children: .combine).accessibilityIdentifier("emoteOpened")
                } else if let standing = state.duels.standing {
                    BoltText(standingLine(standing, total: gain.total, won: won), 13).foregroundStyle(Palette.duelFaint)
                }
            } else if let gain {
                if result == .draw { BoltText(DuelText.bolts(gain.total) + " éclairs", 16, .bold).foregroundStyle(Palette.accent) }
                else {
                    Text("Contre \(other.name), les \(DuelBolts.perOpponent) premiers duels du jour comptent pour les éclairs.")
                        .scaledFont(13).foregroundStyle(Palette.duelFaint).multilineTextAlignment(.center).padding(.horizontal, 24)
                }
            }
        }
        .frame(minHeight: 74, alignment: .top).padding(.top, short ? 4 : 14)
        .animation(reduceMotion ? nil : CNSNNTheme.spring, value: gain)
    }
    private func standingLine(_ standing: DuelStanding, total: Int, won: Bool) -> String {
        guard let next = standing.next else { return "Vous êtes \(DuelText.place(standing.rank)) du classement !" }
        return won ? "Plus que \(DuelText.bolts(max(1, next.bolts - total))) pour passer \(DuelText.place(next.rank))"
            : "\(DuelText.place(standing.rank)) sur \(standing.players) au classement"
    }

    /// The rematch first; then another opponent, or sharing.
    private func next(_ duel: LiveDuel, uid: String, result: LiveDuel.Result, other: LiveDuel.Side) -> some View {
        VStack(spacing: 10) {
            if let notice = session.notice { Text(notice).scaledFont(13).foregroundStyle(Palette.red).multilineTextAlignment(.center) }
            switch session.rematch {
            case .offered(let asked):
                hint("\(other.name) veut sa revanche ! Encore \(secondsLeft(asked)) s.")
                rematchButton("Accepter la revanche").disabled(session.rematchBusy)
            case .asked(let asked):
                hint("\(other.name) a \(secondsLeft(asked)) s pour accepter.")
                rematchButton("Revanche demandée…").disabled(true)
            case .missed: later(duel, other: other)
            case .none:
                if other.quit { later(duel, other: other) } else { rematchButton("Revanche contre \(other.name)").disabled(session.rematchBusy) }
            }
            HStack(spacing: 10) {
                Button("Nouvel adversaire") { Haptics.selection(); restart(.random) }.buttonStyle(GlassPillStyle(height: 50)).accessibilityIdentifier("liveDuelAgain")
                ShareLink(item: shareText(duel, uid: uid, result: result)) { Text("Partager") }.buttonStyle(GlassPillStyle(height: 50))
            }.lineLimit(1).minimumScaleFactor(0.7)
        }
        .padding(.horizontal, 8).padding(.bottom, 10)
    }
    private func hint(_ text: String) -> some View {
        Text(text).scaledFont(14, .semibold).monospacedDigit().foregroundStyle(Palette.duelBlueText).multilineTextAlignment(.center)
    }
    private func secondsLeft(_ asked: LiveDuel) -> Int { min(max(0, (asked.createdMs + LiveDuelRules.rematchMs - session.nowMs + 999) / 1000), 30) }
    private func rematchButton(_ title: String) -> some View {
        Button { Haptics.selection(); session.askRematch(state: state) } label: { Text(title).lineLimit(1).minimumScaleFactor(0.6).padding(.horizontal, 14) }
            .buttonStyle(PrimaryPillStyle()).accessibilityIdentifier("rematch")
    }
    /// They have left: the same words for both, whenever they come back within 48 h.
    @ViewBuilder private func later(_ duel: LiveDuel, other: LiveDuel.Side) -> some View {
        let sent = state.duels.revenged.contains(duel.id)
        Text(sent ? "\(other.name) a 48 h pour répondre." : "Jouez 5 mots maintenant : \(other.name) a 48 h pour répondre.")
            .scaledFont(13).foregroundStyle(Palette.duelFaint).multilineTextAlignment(.center)
        Button {
            Haptics.selection(); sending = true; session.notice = nil
            Task {
                defer { sending = false }
                do {
                    let made = try await state.duels.revenge(duel, state: state)
                    session.leave(state: state)
                    playChallenge(made)
                } catch { session.notice = CloudError.message(error) }
            }
        } label: { Text(sent ? "Défi envoyé" : "Défier \(other.name)").lineLimit(1).minimumScaleFactor(0.6).padding(.horizontal, 14) }
            .buttonStyle(PrimaryPillStyle()).disabled(sent || sending).accessibilityIdentifier("revenge48")
    }
    private func shareText(_ duel: LiveDuel, uid: String, result: LiveDuel.Result) -> String {
        let outcome = switch result { case .won: "victoire"; case .lost: "belle bataille"; case .draw: "égalité" }
        let score = duel.from.quit || duel.to.quit ? "" : ", " + DuelLog.score(duel, uid: uid)
        return "⚡ Duel CNSNN\(duel.mode == .chrono ? " · 1 minute" : "") : \(outcome)\(score)\nÀ qui le tour ? \(Site.app.absoluteString)"
    }
}

/// A score that jumps when it goes up.
private struct DuelScore: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    var value: Int
    var ahead: Bool
    var body: some View {
        Text("\(value)").font(Typo.wordmark(30)).foregroundStyle(ahead ? Palette.accent : Palette.foreground)
            .phaseAnimator(reduceMotion ? [1] : [1, 1.45], trigger: value) { score, scale in score.scaleEffect(scale) } animation: { scale in
                scale > 1 ? .easeOut(duration: 0.1) : .spring(response: 0.34, dampingFraction: 0.5)
            }
    }
}

/// The words of a duel or a tournament match: the clue, the answer line, "Passer" and the keyboard.
struct WordsBoard: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    let game: ChallengeGame
    let answer: String
    let answerWrong: Bool
    let cursor: Int?
    let passed: String?
    let showPassed: Bool
    let shakes: CGFloat
    let press: (String) -> Void
    let delete: () -> Void
    let clear: () -> Void
    let moveCursor: (Int) -> Void
    let placeCursor: (Int) -> Void
    let skip: () -> Void
    let submit: () -> Void
    /// A live duel: the emotes, small, left of "Passer". Its header already says which word it is.
    var emotes: EmoteRow? = nil
    /// Passing a word adds 20 s (not in a minute's duel, where it only costs time).
    var skipCosts = true

    var body: some View {
        VStack(spacing: 0) {
            if let card = game.card { clue(card, number: game.index + 1) }
            Spacer(minLength: 8)
            answerLine
            HStack(spacing: 8) {
                if let emotes { emotes; Spacer(minLength: 0) }
                Button { Haptics.selection(); skip() } label: {
                    Text(skipCosts ? "Passer · +20 s" : "Passer").scaledFont(13, .medium).foregroundStyle(Palette.secondary).lineLimit(1)
                        .padding(.horizontal, 16).frame(minHeight: 36).glassCapsule().hitTarget()
                }
                .fixedSize().layoutPriority(1)
                .buttonStyle(PressStyle()).accessibilityLabel(skipCosts ? "Passer ce mot, 20 secondes de pénalité" : "Passer ce mot").accessibilityIdentifier("duelSkip")
            }.padding(.vertical, emotes == nil ? 10 : 6)
            LetterKeyboard(press: press, delete: delete, clear: clear, moveCursor: moveCursor, submit: submit)
        }
    }

    private func clue(_ card: Card, number: Int) -> some View {
        VStack(spacing: 0) {
            if emotes == nil { Text("Mot \(number) sur \(ChallengeRules.words)").scaledFont(12).foregroundStyle(Palette.tertiary) }
            let consonants = card.wordNoVowels
            BoardLetters(text: consonants, size: consonants.count > 5 ? 56 : 72).padding(.top, 4)
                .accessibilityLabel("Consonnes : " + WordEngine.spoken(consonants))
                .id(card.id)
                .transition(reduceMotion ? .opacity : .asymmetric(insertion: .offset(y: 12).combined(with: .opacity), removal: .opacity))
            Text("\(card.category.rawValue) · \(card.difficulty.rawValue)").scaledFont(12).foregroundStyle(Palette.tertiary).padding(.top, 2)
            Text("« \(card.hint) »").font(Typo.serifItalic(20)).multilineTextAlignment(.center).lineSpacing(2)
                .lineLimit(3).minimumScaleFactor(0.7).padding(.horizontal, 10).padding(.top, 10)
                .id("hint-" + card.id)
        }
        .padding(.top, 12)
        .animation(reduceMotion ? nil : .easeOut(duration: 0.22), value: card.id)
    }

    private var answerLine: some View {
        HStack(spacing: 2) {
            // "C’était : TOURNESOL" for two seconds after a pass, in place of "votre réponse": it never covers the
            // next clue, and the first letter typed replaces it (Yasin, 6 Dec 2026: it got in the way of fast players).
            if answer.isEmpty, showPassed, let passed = passed {
                Text("C’était : " + passed.uppercased()).scaledFont(16, .semibold).foregroundStyle(Palette.secondary)
                    .minimumScaleFactor(0.4).transition(.opacity)
            } else if answer.isEmpty {
                Text("votre réponse").font(Typo.serifItalic(22)).foregroundStyle(Palette.tertiary)
            }
            if !answer.isEmpty { AnswerLetters(answer: answer, wrong: answerWrong, cursor: cursor, place: placeCursor) }
            if !(answer.isEmpty && showPassed), TypedAnswer(text: answer, cursor: cursor).inside == nil { Caret() }
        }
        .lineLimit(1).minimumScaleFactor(0.3)
        .frame(maxWidth: .infinity, minHeight: 52)
        .overlay(alignment: .bottom) { Rectangle().fill(Palette.tertiary).frame(height: 1) }
        .padding(.horizontal, 24)
        .modifier(Shake(animatableData: shakes))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Votre réponse")
        .accessibilityValue(answer.isEmpty ? "vide" : answer)
    }
}
