import SwiftUI
import CNSNNCore

// The Duel screen (notes/duel/nouvel-ecran/duel-maquette-v2.png), the twin of Android's DuelHubScreen: my Éclairs
// and place, a random opponent, a friend (live, one minute, or over 48 h), the ranking, my last duels.

struct DuelHubView: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private enum Page { case main, friend, later, ranking }
    /// A live duel or a 48-hour challenge, over this screen: closing it comes back here.
    private struct Game: Identifiable {
        let id = UUID()
        var live: LiveDuelSession.Start?
        var challenge: Challenge?
    }
    @State private var page = Page.main
    @State private var game: Game?
    /// The 48-hour challenge a live duel ended with, opened once that screen has closed.
    @State private var nextChallenge: Challenge?
    @State private var message: String?
    @State private var sending: String?
    @State private var joinCode = ""
    @State private var chrono = false
    @State private var asked: LiveDuel?
    @FocusState private var joinFocused: Bool

    var body: some View {
        ZStack(alignment: .topTrailing) {
            AmbientBackground(dimmed: true)
            Text("D").font(Typo.wordmark(300)).foregroundStyle(Palette.duelBlue.opacity(0.05)).padding(.top, 40).accessibilityHidden(true)
            VStack(spacing: 0) {
                topBar
                if state.uid == nil {
                    Text("Connectez-vous à Internet pour jouer en duel.").scaledFont(15).foregroundStyle(Palette.secondary)
                        .frame(maxWidth: .infinity, alignment: .leading).glassPanel(radius: 22, padding: 16).padding(20)
                    Spacer()
                } else if page == .ranking {
                    DuelRankingView()
                } else {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 12) {
                            switch page {
                            case .friend: friendPage
                            case .later: LaterChallenges(message: $message) { game = Game(challenge: $0) }
                            default: mainPage
                            }
                        }.padding(.horizontal, 20).padding(.bottom, 24).padding(.top, 4)
                    }.scrollIndicators(.hidden).scrollDismissesKeyboard(.interactively)
                }
                if let message { Text(message).scaledFont(13).foregroundStyle(Palette.red).multilineTextAlignment(.center).padding(.horizontal, 20).padding(.vertical, 10) }
            }.readableWidth()
        }
        .environment(\.colorScheme, .dark)
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
        .animation(reduceMotion ? nil : CNSNNTheme.spring, value: page)
        .task(id: "\(state.uid ?? "")|\(state.inviteCode ?? "")") { joinInvite() }
        .task(id: state.uid) { await refresh() }
        .fullScreenCover(item: $game, onDismiss: {
            if let challenge = nextChallenge { nextChallenge = nil; game = Game(challenge: challenge) } else { joinInvite(); Task { await refresh() } }
        }) { game in
            if let challenge = game.challenge { ChallengeGameView(challenge: challenge) }
            else if let start = game.live { LiveDuelView(start: start) { nextChallenge = $0; self.game = nil } }
        }
        // The clock of a 48-hour challenge starts at once: said before.
        .alert(asked.map { "Revanche contre \(opponentName($0)) ?" } ?? "", isPresented: Binding(get: { asked != nil }, set: { if !$0 { asked = nil } }), presenting: asked) { duel in
            Button("Jouer") { run(duel.id) { game = Game(challenge: try await state.duels.revenge(duel, state: state)) } }
            Button("Annuler", role: .cancel) {}
        } message: { duel in Text("Vous jouez 5 mots tout de suite, puis \(opponentName(duel)) a 48 h pour vous répondre.") }
    }

    private func refresh() async {
        guard state.uid != nil else { return }
        await state.refreshChallenges()
        await state.duels.refresh(state: state)
    }
    private func open(_ next: Page) { Haptics.selection(); message = nil; page = next }

    private var topBar: some View {
        HStack(spacing: 10) {
            if page == .main {
                Text(GameView.goldVowels("DUEL")).font(Typo.wordmark(30)).accessibilityLabel("Duel").accessibilityAddTraits(.isHeader)
            } else {
                Button { open(page == .later ? .friend : .main) } label: {
                    Image(systemName: "chevron.left").font(.system(size: 15, weight: .semibold)).foregroundStyle(Palette.duelBlueText)
                        .frame(width: 40, height: 40).background(Circle().fill(Palette.duelBlue.opacity(0.2))).hitTarget()
                }
                .buttonStyle(PressStyle()).accessibilityLabel("Retour")
                Text(page == .friend ? "Défier un ami" : page == .later ? "Défi en différé" : "Classement ⚡").scaledFont(19, .bold).accessibilityAddTraits(.isHeader)
            }
            Spacer()
            CircleIconButton(symbol: "xmark", label: "Fermer") { dismiss() }
        }.padding(.horizontal, 20).padding(.vertical, 8)
    }

    // MARK: Actions

    /// Something that opens a game, or says why not.
    private func run(_ key: String, _ action: @escaping () async throws -> Void) {
        guard sending == nil else { return }
        Haptics.selection(); sending = key; message = nil; joinFocused = false
        Task {
            defer { sending = nil }
            do { try await action() } catch { message = CloudError.message(error); Haptics.retry() }
        }
    }
    private func join() {
        guard let code = ChallengeInvite.code(in: joinCode) else { return }
        run("join") {
            switch try await state.openInvite(code: code) {
            case .challenge(let challenge): game = Game(challenge: challenge)
            case .duel(let id): game = Game(live: .join(id))
            }
            joinCode = ""
        }
    }
    /// The link the app was opened with, once the player is connected.
    private func joinInvite() {
        guard state.uid != nil, let code = state.inviteCode, game == nil else { return }
        state.inviteCode = nil; page = .friend; joinCode = code
        join()
    }

    // MARK: The first page

    @ViewBuilder private var mainPage: some View {
        mine
        // As tall as the mockup's: the one thing to do here.
        Button { Haptics.selection(); game = Game(live: .random) } label: {
            HStack(spacing: 14) {
                Text("⚡").font(.system(size: 25)).frame(width: 52, height: 52).background(Circle().fill(Palette.onAccent.opacity(0.08))).accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 2) {
                    Text("Trouver un adversaire").scaledFont(19, .heavy)
                    Text("Mêmes 5 mots · le plus rapide gagne").scaledFont(13, .semibold).opacity(0.75)
                }
                Spacer(minLength: 0)
            }
            .foregroundStyle(Palette.onAccent).padding(.horizontal, 20).padding(.vertical, 14).frame(minHeight: 90)
            .background(RoundedRectangle(cornerRadius: 28, style: .continuous).fill(LinearGradient(colors: [Palette.accentTop, Palette.accentBottom], startPoint: .top, endPoint: .bottom)))
            .shadow(color: Palette.accent.opacity(0.22), radius: 15, y: 8)
        }
        .buttonStyle(PressStyle()).padding(.top, 4)
        .accessibilityElement(children: .combine).accessibilityAddTraits(.isButton).accessibilityIdentifier("liveRandom")
        HStack(spacing: 12) {
            tile("Défier un ami", "En direct ou en 48 h", id: "liveFriend", chip: "NOUVEAU · CHRONO 1 MIN") {
                Image(systemName: "person.2.fill").font(.system(size: 19, weight: .semibold)).foregroundStyle(Palette.duelBlueText)
            } action: { open(.friend) }
            tile("Classement", "Top \(DuelBolts.top) et vos amis", id: "duelRanking") { PictoView(picto: .ranking, tint: Palette.duelBlueText, size: 24) } action: { open(.ranking) }
        }.fixedSize(horizontal: false, vertical: true)
        goingList
        lastDuels
    }

    /// My Éclairs, victories and place; the whole card opens the ranking.
    private var mine: some View {
        let duels = state.duels
        return Button { open(.ranking) } label: {
            HStack(spacing: 14) {
                if let uid = state.uid { AvatarView(name: state.progress.username, colorIndex: state.avatar(of: uid), size: 56, sign: state.sign(of: uid)) }
                VStack(alignment: .leading, spacing: 1) {
                    HStack(alignment: .firstTextBaseline, spacing: 4) {
                        Text(duels.ready ? "\(duels.bolts)" : "…").font(Typo.wordmark(34)).foregroundStyle(Palette.accent)
                        Text("⚡").font(.system(size: 24))
                        Text(duels.bolts > 1 ? "éclairs" : "éclair").scaledFont(13, .semibold).foregroundStyle(Palette.secondary)
                    }.lineLimit(1)
                    Text(tally).scaledFont(13).foregroundStyle(Palette.duelFaint).lineLimit(1).minimumScaleFactor(0.7)
                }
                Spacer(minLength: 0)
                if let standing = duels.standing {
                    VStack(spacing: 0) {
                        Text(DuelText.place(standing.rank)).font(Typo.wordmark(20)).foregroundStyle(Palette.foreground)
                        Text("sur \(standing.players)").scaledFont(11, .semibold).foregroundStyle(Palette.duelFaint)
                    }.padding(.horizontal, 12).padding(.vertical, 8).background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Palette.fill1))
                }
            }
            .padding(16).modifier(DuelBlueSurface()).contentShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
        }
        .buttonStyle(PressStyle()).accessibilityElement(children: .combine).accessibilityAddTraits(.isButton).accessibilityIdentifier("duelMine")
    }
    private var tally: String {
        guard state.duels.ready else { return " " }
        guard let line = state.duels.rating else { return "+\(DuelBolts.win) ⚡ par victoire" }
        return "\(line.wins) victoire\(line.wins > 1 ? "s" : "") · \(line.losses) défaite\(line.losses > 1 ? "s" : "")"
    }

    private func tile<Icon: View>(_ title: String, _ line: String, id: String, chip: String? = nil, @ViewBuilder icon: () -> Icon, action: @escaping () -> Void) -> some View {
        let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
        return Button(action: action) {
            VStack(alignment: .leading, spacing: 1) {
                icon().frame(height: 26)
                Text(title).scaledFont(15, .bold).foregroundStyle(Palette.foreground).padding(.top, 6)
                Text(line).scaledFont(12).foregroundStyle(Palette.duelFaint)
                if let chip {
                    Text(chip).scaledFont(9, .bold).foregroundStyle(Palette.mint).lineLimit(1).minimumScaleFactor(0.7)
                        .padding(.horizontal, 7).padding(.vertical, 3).background(RoundedRectangle(cornerRadius: 8, style: .continuous).fill(Palette.mint.opacity(0.13))).padding(.top, 6)
                }
                Spacer(minLength: 0)
            }
            .multilineTextAlignment(.leading).padding(14).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .background(shape.fill(Palette.fill1)).overlay(shape.strokeBorder(Palette.line, lineWidth: 1)).contentShape(shape)
        }
        .buttonStyle(PressStyle()).accessibilityElement(children: .combine).accessibilityAddTraits(.isButton).accessibilityIdentifier(id)
    }

    /// The 48-hour challenges under way: one to play is never hidden behind another page.
    @ViewBuilder private var goingList: some View {
        let now = ChallengeClock.nowMs
        if let uid = state.uid {
            let going = state.challenges.filter { if case .over = $0.state(for: uid, now: now) { return false }; return true }
            if !going.isEmpty {
                kicker("Défis en cours")
                DuelGroup(items: going) { c in
                    let other = c.theirs(uid), status = c.state(for: uid, now: now)
                    row {
                        if c.isOpen { DuelGlyph(size: 38) } else { AvatarView(name: other.name, colorIndex: state.avatar(of: other.uid), size: 38, sign: state.sign(of: other.uid)) }
                    } title: { c.opponentName(uid) } line: { Text(c.openLine(status, uid: uid, now: now)) } button: {
                        if status == .yourTurn || status == .playing {
                            Button(status == .playing ? "Reprendre" : "Jouer") { Haptics.selection(); game = Game(challenge: c) }.buttonStyle(DuelBlueButtonStyle())
                        } else if c.isOpen, let code = c.code {
                            ShareLink(item: ChallengeInvite.shareText(code: code)) { Text("Partager") }.buttonStyle(DuelBlueButtonStyle())
                        }
                    }
                }
            }
        }
    }

    @ViewBuilder private var lastDuels: some View {
        kicker("Vos derniers duels")
        if let uid = state.uid {
            let last = DuelLog.results(state.duels.log, uid: uid, now: ChallengeClock.nowMs).prefix(DuelLog.shown).map { LastDuel(duel: $0.duel, result: $0.result) }
            if last.isEmpty {
                Text(state.duels.ready ? "Votre premier duel vous attend : \(DuelBolts.win) ⚡ pour une victoire." : "Chargement…").scaledFont(14).foregroundStyle(Palette.duelFaint)
            } else {
                DuelGroup(items: last) { item in
                    let other = item.duel.theirs(uid), name = opponentName(item.duel)
                    let sent = state.duels.revenged.contains(item.id)
                    row { AvatarView(name: name, colorIndex: state.avatar(of: other.uid), size: 38, sign: state.sign(of: other.uid)) } title: { name } line: {
                        Text(item.title).fontWeight(.semibold).foregroundStyle(item.tint) + Text(" · " + DuelLog.score(item.duel, uid: uid))
                    } button: {
                        Button { Haptics.selection(); asked = item.duel } label: {
                            if sending == item.id { ProgressView().tint(Palette.duelBlueText) } else { Text(sent ? "Envoyée" : "Revanche") }
                        }
                        .buttonStyle(DuelBlueButtonStyle()).disabled(sent || sending != nil)
                        .accessibilityLabel(sent ? "Revanche envoyée à \(name)" : "Revanche contre \(name)").accessibilityIdentifier("revenge")
                    }
                }
            }
        }
    }
    private struct LastDuel: Identifiable {
        var duel: LiveDuel
        var result: LiveDuel.Result
        var id: String { duel.id }
        var title: String { switch result { case .won: "Victoire"; case .lost: "Défaite"; case .draw: "Égalité" } }
        var tint: Color { switch result { case .won: Palette.mint; case .lost: Palette.red; case .draw: Palette.duelBlueText } }
    }
    /// The opponent's current pseudo when known (the duel keeps the one of that day).
    private func opponentName(_ duel: LiveDuel) -> String {
        let other = duel.theirs(state.uid ?? "")
        return state.currentNames[other.uid] ?? other.name
    }

    private func kicker(_ text: String) -> some View { SectionKicker(text: text, color: Palette.duelFaint).padding(.leading, 2).padding(.top, 8) }
    private func row<Face: View, Action: View>(@ViewBuilder face: () -> Face, title: () -> String, line: () -> Text, @ViewBuilder button: () -> Action) -> some View {
        HStack(spacing: 12) {
            face()
            VStack(alignment: .leading, spacing: 1) {
                Text(title()).scaledFont(15, .semibold).lineLimit(1)
                line().scaledFont(12).foregroundStyle(Palette.duelFaint).lineLimit(2)
            }
            Spacer(minLength: 0)
            button()
        }.padding(.horizontal, 14).padding(.vertical, 8).frame(minHeight: 60)
    }

    // MARK: A friend: live (5 words or one minute), or over 48 hours

    @ViewBuilder private var friendPage: some View {
        kicker("En direct")
        HStack(spacing: 12) {
            modeChoice("5 mots", "Le plus rapide gagne", chosen: !chrono, id: "modeWords") { chrono = false }
            modeChoice("Chrono 1 min", "Le plus de mots gagne", chosen: chrono, id: "modeChrono") { chrono = true }
        }.fixedSize(horizontal: false, vertical: true)
        Button("Envoyer un code à un ami") { Haptics.selection(); game = Game(live: .link(chrono ? .chrono : .words)) }
            .buttonStyle(PrimaryPillStyle()).accessibilityIdentifier("liveLink")
        Text("Les mêmes mots pour les deux. Le duel démarre dès que votre ami rejoint.").scaledFont(13).foregroundStyle(Palette.duelFaint)
            .multilineTextAlignment(.center).frame(maxWidth: .infinity)
        kicker("J’ai reçu un code")
        HStack(spacing: 10) {
            TextField("", text: $joinCode, prompt: Text("Code reçu").foregroundStyle(Palette.tertiary))
                .scaledFont(16, .semibold).textInputAutocapitalization(.characters).autocorrectionDisabled()
                .focused($joinFocused).submitLabel(.join).onSubmit { join() }
                .onChange(of: joinCode) { _, text in
                    let cleaned = String(text.uppercased().filter { ChallengeInvite.alphabet.contains($0) }.prefix(6))
                    if cleaned != text { joinCode = cleaned }
                }
                .accessibilityIdentifier("joinCode")
            Button { join() } label: {
                if sending == "join" { ProgressView().tint(Palette.duelBlueText) } else { Text("Rejoindre") }
            }
            .buttonStyle(DuelBlueButtonStyle()).disabled(joinCode.count != 6 || sending != nil)
        }
        .padding(.leading, 16).padding(.trailing, 10).frame(minHeight: 60).modifier(DuelGroupSurface())
        kicker("Pas en même temps ?")
        Button { open(.later) } label: {
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Défi en différé (48 h)").scaledFont(15, .semibold).foregroundStyle(Palette.foreground)
                    Text("Chacun joue quand il veut, le meilleur chrono gagne.").scaledFont(12).foregroundStyle(Palette.duelFaint).multilineTextAlignment(.leading)
                }
                Spacer(minLength: 6)
                Image(systemName: "chevron.right").font(.system(size: 14, weight: .semibold)).foregroundStyle(Palette.tertiary)
            }
            .padding(.horizontal, 16).padding(.vertical, 10).frame(minHeight: 62).modifier(DuelGroupSurface())
            .contentShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        }
        .buttonStyle(PressStyle()).accessibilityElement(children: .combine).accessibilityAddTraits(.isButton).accessibilityIdentifier("laterChallenges")
    }

    private func modeChoice(_ title: String, _ line: String, chosen: Bool, id: String, choose: @escaping () -> Void) -> some View {
        let shape = RoundedRectangle(cornerRadius: 20, style: .continuous)
        return Button { Haptics.selection(); choose() } label: {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).scaledFont(16, .bold).foregroundStyle(Palette.foreground)
                Text(line).scaledFont(12).foregroundStyle(Palette.duelFaint)
            }
            .multilineTextAlignment(.leading).padding(.horizontal, 14).padding(.vertical, 13)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
            .background(shape.fill(chosen ? Palette.duelBlue.opacity(0.24) : Palette.fill1))
            .overlay(shape.strokeBorder(chosen ? Palette.duelBlue : Palette.fill1, lineWidth: chosen ? 2 : 1)).contentShape(shape)
        }
        .buttonStyle(PressStyle()).accessibilityElement(children: .combine).accessibilityAddTraits(chosen ? [.isButton, .isSelected] : .isButton).accessibilityIdentifier(id)
    }
}

private struct DuelGroupSurface: ViewModifier {
    func body(content: Content) -> some View {
        let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
        content.background(shape.fill(.white.opacity(0.04))).overlay(shape.strokeBorder(Palette.fill1, lineWidth: 1))
    }
}
/// Lines in one frame, a thin rule between them.
private struct DuelGroup<Item: Identifiable, Row: View>: View {
    var items: [Item]
    @ViewBuilder var row: (Item) -> Row
    var body: some View {
        VStack(spacing: 0) {
            ForEach(items) { item in
                if item.id != items.first?.id { Rectangle().fill(Palette.line).frame(height: 1) }
                row(item)
            }
        }.modifier(DuelGroupSurface())
    }
}
private struct DuelBlueButtonStyle: ButtonStyle {
    @Environment(\.isEnabled) private var isEnabled
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.scaledFont(13, .bold).foregroundStyle(isEnabled ? Palette.duelBlueText : Palette.duelFaint).lineLimit(1)
            .padding(.horizontal, 12).frame(minHeight: 40)
            .background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(Palette.duelBlue.opacity(isEnabled ? 0.2 : 0.08)))
            .scaleEffect(configuration.isPressed ? 0.97 : 1).animation(CNSNNTheme.spring, value: configuration.isPressed)
    }
}

// MARK: - The ranking

struct DuelRankingView: View {
    @Environment(AppState.self) private var state
    @State private var friends = false
    @State private var card: PlayerCardInfo?
    @State private var failed: String?
    @State private var attempt = 0
    /// Players this iPhone chose to hide, as in the other rankings.
    @AppStorage("hiddenPlayers") private var hiddenPlayers = ""

    private var lines: [DuelRating]? {
        let hidden = Set(hiddenPlayers.split(separator: ",").map(String.init))
        return (friends ? state.duels.friends : state.duels.top)?.filter { !hidden.contains($0.uid) }
    }
    /// Equal in Éclairs, equal in place.
    private func rank(_ line: DuelRating, in lines: [DuelRating]) -> Int { (lines.firstIndex { $0.bolts == line.bolts } ?? 0) + 1 }

    var body: some View {
        VStack(spacing: 0) {
            tabs
            if let lines {
                if lines.isEmpty { empty } else { list(lines) }
            } else if let failed {
                Spacer()
                Text(failed).scaledFont(15).foregroundStyle(Palette.secondary).multilineTextAlignment(.center).padding(.horizontal, 30)
                Button("Réessayer") { attempt += 1 }.buttonStyle(GlassPillStyle(height: 50)).padding(.top, 16).padding(.horizontal, 60)
                Spacer()
            } else {
                Spacer()
                ProgressView().tint(Palette.secondary)
                Spacer()
            }
        }
        .task(id: "\(friends)|\(attempt)") {
            failed = nil
            do { try await state.duels.loadTop(state: state, onlyFriends: friends) } catch { if !Task.isCancelled { failed = CloudError.message(error) } }
        }
        }
        .playerCard($card)
    }

    private var tabs: some View {
        HStack(spacing: 0) {
            ForEach([false, true], id: \.self) { tab in
                Button { Haptics.selection(); friends = tab } label: {
                    Text(tab ? "Amis" : "Tous").scaledFont(14, .bold).foregroundStyle(friends == tab ? Palette.ink : Palette.duelFaint)
                        .frame(maxWidth: .infinity).frame(minHeight: 40)
                        .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(friends == tab ? Palette.duelBlue : .clear)).contentShape(Rectangle())
                }.buttonStyle(PressStyle()).accessibilityAddTraits(friends == tab ? .isSelected : [])
            }
        }.padding(4).background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Palette.fill1)).padding(.horizontal, 20).padding(.top, 4)
    }

    private var empty: some View {
        VStack(spacing: 10) {
            Spacer()
            Text("⚡").font(.system(size: 40)).accessibilityHidden(true)
            Text(friends ? "Jouez un duel contre un ami : vous ouvrez ce classement." : "Gagnez un duel : la première place est à prendre !")
                .scaledFont(15).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
            Spacer()
        }.padding(.horizontal, 30)
    }

    private func list(_ lines: [DuelRating]) -> some View {
        let podium = lines.count >= 3
        let rest = podium ? Array(lines.dropFirst(3)) : lines
        return VStack(spacing: 0) {
            ScrollView {
                LazyVStack(spacing: 0) {
                    if podium { DuelPodium(first: Array(lines.prefix(3)), ranks: lines.prefix(3).map { rank($0, in: lines) }) }
                    ForEach(rest) { line in
                        let first = line.uid == rest.first?.uid, last = line.uid == rest.last?.uid
                        let shape = UnevenRoundedRectangle(topLeadingRadius: first && !podium ? 22 : 0, bottomLeadingRadius: last ? 22 : 0,
                                                           bottomTrailingRadius: last ? 22 : 0, topTrailingRadius: first && !podium ? 22 : 0, style: .continuous)
                        row(line, rank: "\(rank(line, in: lines))")
                            .overlay(alignment: .top) { if !first { Rectangle().fill(Palette.line).frame(height: 1) } }
                            .background(shape.fill(line.uid == state.uid ? Palette.duelBlue.opacity(0.22) : .white.opacity(0.04)))
                    }
                }.padding(.horizontal, 20).padding(.top, 14).padding(.bottom, 16)
            }.scrollIndicators(.hidden).accessibilityIdentifier("duelRankingList")
            // My own line stays in sight, whatever my place.
            if let mine = state.duels.rating {
                let place = friends ? lines.first { $0.uid == mine.uid }.map { rank($0, in: lines) } : state.duels.standing?.rank
                let shape = RoundedRectangle(cornerRadius: 20, style: .continuous)
                row(mine, rank: place.map(String.init) ?? "–").background(shape.fill(Palette.duelMine)).overlay(shape.strokeBorder(Palette.duelBlue, lineWidth: 1))
                    .shadow(color: .black.opacity(0.4), radius: 14, y: -4).padding(.horizontal, 14).padding(.bottom, 10).accessibilityIdentifier("duelMyLine")
            } else {
                Text("Jouez un duel pour entrer au classement.").scaledFont(13).foregroundStyle(Palette.duelFaint).padding(.vertical, 14)
            }
        }
    }

    private func row(_ line: DuelRating, rank: String) -> some View {
        HStack(spacing: 11) {
            Text(rank).scaledFont(15, .bold).monospacedDigit().foregroundStyle(Palette.duelFaint).lineLimit(1).minimumScaleFactor(0.6).frame(width: 30, alignment: .leading)
            AvatarView(name: line.name, colorIndex: state.avatar(of: line.uid, published: line.avatar), size: 34, sign: state.sign(of: line.uid, color: line.avatar, published: line.sign))
            VStack(alignment: .leading, spacing: 0) {
                Text(line.uid == state.uid ? "Vous" : line.name).scaledFont(15, .semibold).lineLimit(1)
                Text(line.tally).scaledFont(12).foregroundStyle(Palette.duelFaint)
            }
            Spacer(minLength: 0)
            Text(DuelText.bolts(line.bolts)).scaledFont(17, .heavy).foregroundStyle(Palette.accent).lineLimit(1)
        }.padding(.horizontal, 14).padding(.vertical, 9).contentShape(Rectangle())
        .onTapGesture { Haptics.selection(); var info = state.card(line.uid, name: line.name, avatar: line.avatar, sign: line.sign); info.rating = line; card = info }
        .accessibilityElement(children: .combine).accessibilityAddTraits(.isButton)
    }
}

/// The first three, the winner in the middle and higher.
private struct DuelPodium: View {
    @Environment(AppState.self) private var state
    var first: [DuelRating]
    var ranks: [Int]
    var body: some View {
        HStack(alignment: .bottom, spacing: 10) {
            step(1, height: 62); step(0, height: 84); step(2, height: 48)
        }
    }
    private func step(_ index: Int, height: CGFloat) -> some View {
        let line = first[index], top = index == 0
        let tint = top ? Palette.accent : Palette.duelBlue
        return VStack(spacing: 0) {
            if top { Image(systemName: "crown.fill").font(.system(size: 18, weight: .semibold)).foregroundStyle(Palette.accent).padding(.bottom, 4) }
            AvatarView(name: line.name, colorIndex: state.avatar(of: line.uid, published: line.avatar), size: top ? 70 : 56, sign: state.sign(of: line.uid, color: line.avatar, published: line.sign))
                .overlay { if top { Circle().strokeBorder(Palette.accent, lineWidth: 3) } }
            Text(line.uid == state.uid ? "Vous" : line.name).scaledFont(14, .bold).lineLimit(1).minimumScaleFactor(0.7).padding(.top, 5)
            Text(DuelText.bolts(line.bolts)).scaledFont(16, .heavy).foregroundStyle(Palette.accent).lineLimit(1)
            VStack(spacing: 0) {
                Text("\(ranks[index])").font(Typo.wordmark(23)).foregroundStyle(top ? Palette.accent : Palette.duelBlueText)
                Text(line.tally).scaledFont(10).foregroundStyle(Palette.duelFaint).lineLimit(1).minimumScaleFactor(0.7)
            }
            .frame(maxWidth: .infinity).frame(minHeight: height)
            .background(UnevenRoundedRectangle(topLeadingRadius: 16, topTrailingRadius: 16, style: .continuous)
                .fill(LinearGradient(colors: [tint.opacity(0.32), tint.opacity(0.07)], startPoint: .top, endPoint: .bottom)))
            .padding(.top, 7)
        }.frame(maxWidth: .infinity).accessibilityElement(children: .combine)
    }
}
