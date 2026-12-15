import SwiftUI
import CNSNNCore

// Défi entre amis: the purple tile on the home page, the sheet to challenge a friend, the game and its result.

extension Palette {
    /// The challenge's lilac: only on challenge surfaces, so it never competes with the gold vowels.
    static let duel = Color(red: 0.788, green: 0.655, blue: 1.0)
    static let duelText = Color(red: 0.902, green: 0.847, blue: 1.0)
    static let duelSoft = Color(red: 0.851, green: 0.784, blue: 1.0)
}

enum ChallengeClock {
    static var nowMs: Int { Int(Date().timeIntervalSince1970 * 1000) }
}

/// Lilac glass: the tile and the cards of the challenge.
struct DuelSurface: ViewModifier {
    var radius: CGFloat = 26
    func body(content: Content) -> some View {
        let shape = RoundedRectangle(cornerRadius: radius, style: .continuous)
        content
            .background(shape.fill(LinearGradient(colors: [Palette.duel.opacity(0.26), Color(red: 0.47, green: 0.35, blue: 0.86).opacity(0.10)], startPoint: .topLeading, endPoint: .bottomTrailing)))
            .overlay(shape.strokeBorder(LinearGradient(colors: [Palette.duelText.opacity(0.6), Palette.duel.opacity(0.42)], startPoint: .top, endPoint: .bottom), lineWidth: 1))
    }
}

struct DuelButtonStyle: ButtonStyle {
    var height: CGFloat = 44
    @Environment(\.isEnabled) private var isEnabled
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaledFont(15, .semibold).foregroundStyle(Palette.duelText)
            .padding(.horizontal, 18).frame(minHeight: height)
            .background(Capsule().fill(Palette.duel.opacity(0.18)))
            .overlay(Capsule().strokeBorder(Palette.duel.opacity(0.45), lineWidth: 1))
            .opacity(isEnabled ? 1 : 0.45)
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(CNSNNTheme.spring, value: configuration.isPressed)
    }
}

struct DuelGlyph: View {
    var size: CGFloat = 46
    var body: some View {
        Image(systemName: "figure.fencing").font(.system(size: size * 0.42, weight: .semibold)).foregroundStyle(Palette.duelText)
            .frame(width: size, height: size)
            .background(Circle().fill(Palette.duel.opacity(0.22)))
            .overlay(Circle().strokeBorder(Palette.duel.opacity(0.5), lineWidth: 1))
            .accessibilityHidden(true)
    }
}

func avatarIndex(_ uid: String) -> Int { uid.unicodeScalars.reduce(0) { $0 + Int($1.value) } }

// MARK: - Home tile

/// "Défier un ami", or the challenge that needs the player: a friend's to play, mine to finish,
/// or the one waiting for the friend.
struct ChallengeTile: View {
    @Environment(AppState.self) private var state
    var open: () -> Void
    var play: (Challenge) -> Void

    var body: some View {
        TimelineView(.periodic(from: .now, by: 60)) { _ in
            let featured = state.featuredChallenge()
            Button {
                Haptics.selection()
                if let featured, featured.state != .waiting { play(featured.challenge) } else { open() }
            } label: {
                HStack(spacing: 14) {
                    if let featured, let uid = state.uid, !featured.challenge.isOpen {
                        let other = featured.challenge.theirs(uid)
                        AvatarView(name: other.name, colorIndex: state.avatar(of: other.uid), size: 40, sign: state.sign(of: other.uid))
                    } else {
                        DuelGlyph()
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text(title(featured)).scaledFont(17, .bold).foregroundStyle(Palette.foreground).lineLimit(1).minimumScaleFactor(0.8)
                        Text(subtitle(featured)).scaledFont(13).foregroundStyle(Palette.duelSoft).fixedSize(horizontal: false, vertical: true)
                    }
                    Spacer(minLength: 6)
                    if let featured, featured.state != .waiting {
                        Text(featured.state == .playing ? "Reprendre" : "Jouer").scaledFont(15, .semibold).foregroundStyle(Palette.duelText)
                            .padding(.horizontal, 16).frame(minHeight: 40)
                            .background(Capsule().fill(Palette.duel.opacity(0.22)))
                            .overlay(Capsule().strokeBorder(Palette.duel.opacity(0.5), lineWidth: 1))
                    } else {
                        Image(systemName: "chevron.right").font(.system(size: 15, weight: .semibold)).foregroundStyle(Palette.tertiary)
                    }
                }
                .padding(.horizontal, 16).padding(.vertical, 14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .modifier(DuelSurface())
                .contentShape(RoundedRectangle(cornerRadius: 26, style: .continuous))
            }
            .buttonStyle(PressStyle())
            .accessibilityElement(children: .combine)
            .accessibilityLabel(title(featured) + ". " + subtitle(featured))
            .accessibilityAddTraits(.isButton)
            .accessibilityIdentifier("challengeTile")
        }
    }

    private func title(_ featured: (challenge: Challenge, state: Challenge.State)?) -> String {
        guard let featured, let uid = state.uid else { return "Défier un ami" }
        let name = featured.challenge.theirs(uid).name
        switch featured.state {
        case .yourTurn: return "\(name) vous a défié !"
        case .playing: return featured.challenge.isOpen ? "Défi par lien en cours" : "Défi en cours contre \(name)"
        default: return featured.challenge.isOpen ? "Défi par lien en attente" : "En attente de \(name)"
        }
    }
    private func subtitle(_ featured: (challenge: Challenge, state: Challenge.State)?) -> String {
        guard let featured, let uid = state.uid else {
            let tally = state.challengeTally().label
            return "Mêmes 5 mots, ou duel en direct. Le plus rapide gagne." + (tally.map { "\n" + $0 } ?? "")
        }
        let c = featured.challenge, now = ChallengeClock.nowMs
        switch featured.state {
        case .yourTurn: return "Son chrono : caché · plus que " + ChallengeFormat.left(c.startDeadlineMs() - now)
        case .playing: return "Votre chrono tourne · 5 mots"
        default:
            let left = c.theirs(uid).startedMs == nil ? c.startDeadlineMs() : c.finishDeadlineMs()
            return "Votre chrono : " + ChallengeFormat.time(c.mine(uid).scoreMs ?? 0) + " · encore " + ChallengeFormat.left(left - now)
        }
    }
}

// MARK: - Home cards

/// Home: the DUEL and TOURNOI cards, side by side (one under the other on the largest text sizes).
/// The TOURNOI card says where I stand (a gold "À jouer" when my match is open and not played yet) and
/// wears the crown of the last tournament's winner.
struct DuelTournamentCards: View {
    @Environment(AppState.self) private var state
    @Environment(\.dynamicTypeSize) private var typeSize
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var pulse = false
    /// The card's last line ("week|1|line"), shown at launch until the tournament is read (TournamentStore.ready).
    @AppStorage("tournament.cardLine") private var savedLine = ""
    @AppStorage(Holiday.previewKey) private var preview = ""
    /// A holiday: Duel warm, Tournoi cool (notes/grille-6x6/fetes/noel-saint-valentin-images.png).
    private var holiday: Holiday? { _ = preview; return Holiday.of(DailySchedule.key()) }
    var duel: () -> Void
    var tournament: () -> Void
    /// 1.7.1: words still to find to open each card (0: open).
    var duelLeft = 0
    var tournamentLeft = 0

    var body: some View {
        let layout = typeSize.isAccessibilitySize ? AnyLayout(VStackLayout(spacing: 12)) : AnyLayout(HStackLayout(spacing: 12))
        let live = tournamentStatus
        let status = state.tournament.ready || state.uid == nil ? live : saved ?? ("Tournoi de la semaine", false)
        let crown = state.champions?.tournamentCrown(nowMs: state.tournament.nowMs)
        let mine = crown != nil && crown?.uid == (state.uid ?? state.tournament.demoUID)
        layout {
            card(picto: .duel, tint: Palette.duelText, title: "Duel", line: "En direct, au hasard ou avec un ami", id: "duelCard", wash: holiday?.warm,
                 left: duelLeft, item: .duel, action: duel)
            card(picto: .tournament, tint: Palette.foreground, title: "Tournoi", line: tournamentLeft > 0 ? "Chaque lundi, jusqu’à 64 joueurs" : status.line, id: "tournamentCard",
                 toPlay: tournamentLeft == 0 && status.toPlay, crowned: mine, footer: tournamentLeft > 0 ? nil : crown.map(\.name), footerMine: mine, wash: holiday?.cool,
                 left: tournamentLeft, item: .tournament, action: tournament)
        }.fixedSize(horizontal: false, vertical: true)
        .onChange(of: state.tournament.ready ? "\(live.toPlay)\(live.line)" : "") { _, key in
            if !key.isEmpty { savedLine = "\(TournamentRules.currentWeek(nowMs: state.tournament.nowMs))|\(live.toPlay ? 1 : 0)|\(live.line)" }
        }
    }
    /// The saved line, only for the week under way.
    private var saved: (line: String, toPlay: Bool)? {
        let parts = savedLine.split(separator: "|", maxSplits: 2).map(String.init)
        guard parts.count == 3, parts[0] == TournamentRules.currentWeek(nowMs: state.tournament.nowMs) else { return nil }
        return (parts[2], parts[1] == "1")
    }

    private func championLine(_ name: String) -> AttributedString {
        var line = AttributedString("CHAMPION")
        line.foregroundColor = Palette.duelSoft
        var dot = AttributedString(" · ")
        dot.foregroundColor = Palette.accent
        return line + dot + championName(name)
    }

    private func championName(_ name: String) -> AttributedString {
        var line = AttributedString()
        for character in name.uppercased() {
            var letter = AttributedString(String(character))
            letter.foregroundColor = Vowels.contains(character) ? Palette.vowel : Palette.foreground
            line += letter
        }
        return line
    }

    /// Where I stand: my match to play, played, through, out; otherwise the sign-ups.
    private var tournamentStatus: (line: String, toPlay: Bool) {
        let store = state.tournament
        let now = store.nowMs
        if store.currentMine, store.currentLoaded, let uid = state.uid ?? store.demoUID {
            let bracket = store.bracket
            let week = store.currentWeek
            switch bracket.standing(of: uid, nowMs: now) {
            case .match(let round, let match):
                let end = TournamentRules.roundEndMs(week: week, round: round) ?? 0
                if !match.decided {
                    if store.run(round: round, uid: uid)?.finishedMs == nil { return ("Jusqu’à " + TournamentText.day(end), true) }
                    return ("Match joué · résultat au plus tard " + TournamentText.day(end), false)
                }
                if round == bracket.rounds.count { return ("Champion de la semaine !", false) }
                return ("Qualifié ! Prochain match " + TournamentText.day(end), false)
            case .through(let round):
                return ("Qualifié · prochain match " + TournamentText.day(TournamentRules.roundStartMs(week: week, round: round + 1) ?? 0), false)
            case .eliminated:
                return (store.nextMine ? "Éliminé · inscrit au prochain" : "Éliminé · revanche au prochain tournoi", false)
            case .champion:
                return ("Champion de la semaine !", false)
            case .out:
                break
            }
        } else if store.currentMine {
            return ("Votre match de la semaine", false)
        }
        let day = TournamentRules.deadlineMs(week: TournamentRules.nextWeek(nowMs: now)).map(TournamentText.day) ?? "lundi 9 h"
        if store.nextMine { return ("Inscrit · début \(day)", false) }
        return ("Inscriptions jusqu’à \(day)", false)
    }

    private func card(picto: Picto, tint: Color, title: String, line: String, id: String, toPlay: Bool = false, crowned: Bool = false,
                      footer: String? = nil, footerMine: Bool = false, wash: Color? = nil, left: Int = 0, item: Unlockable? = nil,
                      action: @escaping () -> Void) -> some View {
        let shape = RoundedRectangle(cornerRadius: 26, style: .continuous)
        let locked = left > 0
        return Button { if locked { Haptics.failure() } else { Haptics.selection(); action() } } label: {
            VStack(alignment: .leading, spacing: 6) {
                HStack(spacing: 8) {
                    PictoView(picto: picto, tint: tint, size: 22)
                    // One line, shrunk if needed: never cut inside the word ("TOURNO / I" next to the lock, build 60).
                    Text(title.uppercased()).scaledFont(17, .heavy).tracking(1.2).foregroundStyle(Palette.foreground)
                        .lineLimit(1).minimumScaleFactor(0.6)
                    Spacer(minLength: 0)
                    if crowned {
                        Image(systemName: "crown.fill").font(.system(size: 17, weight: .semibold)).foregroundStyle(Palette.accent)
                            .shadow(color: Palette.accent.opacity(0.6), radius: 6)
                    }
                }
                .opacity(locked ? 0.38 : 1).padding(.trailing, locked ? 24 : 0)
                if toPlay {
                    HStack(spacing: 6) {
                        Circle().fill(Palette.onAccent).frame(width: 6, height: 6)
                            .opacity(pulse ? 0.35 : 1)
                        Text("À JOUER").scaledFont(11, .heavy).tracking(0.8)
                    }
                    .foregroundStyle(Palette.onAccent)
                    .padding(.horizontal, 9).frame(minHeight: 22)
                    .background(Capsule().fill(LinearGradient(colors: [Palette.accentTop, Palette.accentBottom], startPoint: .top, endPoint: .bottom)))
                }
                Text(line).scaledFont(13, toPlay ? .semibold : .regular).foregroundStyle(toPlay ? Palette.foreground : Palette.duelSoft)
                    .fixedSize(horizontal: false, vertical: true)
                    .opacity(locked ? 0.38 : 1)
                if locked, let item { LockedFooter(left: left, total: item.words).padding(.top, 4) }
                if let item, state.freshlyOpened.contains(item.rawValue) { FreshTag().padding(.top, 2) }
                if let footer {
                    // Last tournament's winner, in the Mot du jour card's style: "CHAMPION · NORITCHOU", the
                    // name's vowels in gold. One line, a little smaller if needed; two only for a very long name.
                    ViewThatFits(in: .horizontal) {
                        Text(championLine(footer)).scaledFont(11, .bold).tracking(0.8).fixedSize()
                        Text(championLine(footer)).scaledFont(9.5, .bold).tracking(0.4).fixedSize()
                        VStack(alignment: .leading, spacing: 1) {
                            Text("CHAMPION").foregroundStyle(Palette.duelSoft)
                            Text(championName(footer)).lineLimit(1).minimumScaleFactor(0.7)
                        }.scaledFont(11, .bold).tracking(0.8)
                    }.padding(.top, 2)
                }
            }
            .padding(.horizontal, 16).padding(.vertical, 14)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .modifier(DuelSurface())
            .background { if let wash { shape.fill(wash.opacity(0.55)) } }
            .overlay {
                // My match is waiting: the card breathes in gold (a gold wash and halo that rise and fall),
                // a steady gold edge when the motion is reduced.
                if toPlay {
                    shape.fill(Palette.accent.opacity(pulse ? 0.12 : 0)).allowsHitTesting(false)
                    shape.strokeBorder(Palette.accent, lineWidth: 2)
                        .shadow(color: Palette.accent.opacity(pulse ? 0.8 : 0.4), radius: pulse ? 14 : 5)
                        .background(shape.stroke(Palette.accent.opacity(pulse ? 0.22 : 0), lineWidth: pulse ? 8 : 0))
                }
            }
            .modifier(LockedLook(locked: locked))
            .modifier(FreshLook(fresh: item.map { state.freshlyOpened.contains($0.rawValue) } ?? false))
            .contentShape(shape)
        }
        .buttonStyle(PressStyle())
        .accessibilityElement(children: .combine)
        .accessibilityLabel(locked ? "\(title), verrouillé. Encore \(left) mots à trouver pour le débloquer" : title + (toPlay ? ". À jouer" : "") + ". " + line
                            + (footer.map { footerMine ? ". Vous êtes champion du dernier tournoi" : ". Champion : " + $0 } ?? ""))
        .accessibilityAddTraits(.isButton)
        .accessibilityIdentifier(id)
        .onChange(of: toPlay, initial: true) { _, play in
            // No endless animation under test: the UI tests wait for the app to be idle.
            guard play, !reduceMotion, !pulse, !RuntimeFlags.isTesting else { return }
            withAnimation(.easeInOut(duration: 0.9).repeatForever(autoreverses: true)) { pulse = true }
        }
    }
}

// MARK: - Sheet: challenge a friend

struct ChallengeSheet: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    var play: (Challenge) -> Void
    /// A live duel: its own screen, once the sheet has closed.
    var live: (LiveDuelSession.Start) -> Void = { _ in }
    @State private var friends: [(uid: String, name: String)] = []
    @State private var loading = true
    @State private var sending: String?
    @State private var message: String?
    @State private var joinCode = ""
    @FocusState private var joinFocused: Bool

    /// One thing at a time: the duel (random or a friend), then a friend's code, then the challenges over 48 h.
    enum Page { case main, friend, later }
    @State private var page: Page = .main

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                switch page {
                case .main: mainPage
                case .friend: friendPage
                case .later: laterPage
                }
                if let message { Text(message).scaledFont(13).foregroundStyle(Palette.red) }
            }.padding(.horizontal, 22).padding(.vertical, 20)
            .animation(CNSNNTheme.spring, value: page)
        }
        .scrollIndicators(.hidden)
        .task(id: state.uid) { await load() }
        .onChange(of: state.inviteCode) { _, code in
            guard let code else { return }
            state.inviteCode = nil; joinCode = code; join()
        }
        .environment(\.colorScheme, .dark)
    }

    @ViewBuilder private var mainPage: some View {
        HStack(spacing: 12) {
            DuelGlyph(size: 40)
            VStack(alignment: .leading, spacing: 1) {
                SectionKicker(text: "Duel", color: Palette.duel)
                Text("Mêmes 5 mots. Le plus rapide gagne.").scaledFont(19, .bold).fixedSize(horizontal: false, vertical: true)
            }
        }.padding(.top, 8)
        if state.uid == nil {
            Text("Connectez-vous à Internet pour défier vos amis.").scaledFont(15).foregroundStyle(Palette.secondary).glassPanel(radius: 22, padding: 16)
        } else {
            choice(symbol: "shuffle", title: "Au hasard", line: "Contre le premier joueur qui cherche aussi un duel.", id: "liveRandom") {
                live(.random); dismiss()
            }.padding(.top, 6)
            choice(symbol: "person.2.fill", title: "Avec un ami", line: "Envoyez-lui un code, ou entrez celui qu’il vous a envoyé.", id: "liveFriend") {
                page = .friend
            }
            openList
            Button { Haptics.selection(); page = .later } label: {
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Défi en différé (48 h)").scaledFont(15, .semibold).foregroundStyle(Palette.foreground)
                        Text(state.challengeTally().label ?? "Chacun joue quand il veut, le meilleur chrono gagne.")
                            .scaledFont(12).foregroundStyle(Palette.tertiary).fixedSize(horizontal: false, vertical: true)
                    }
                    Spacer(minLength: 6)
                    Image(systemName: "chevron.right").font(.system(size: 14, weight: .semibold)).foregroundStyle(Palette.tertiary)
                }
                .padding(.horizontal, 16).frame(minHeight: 60).glassPanel(radius: 22, padding: 0)
                .contentShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
            }
            .buttonStyle(PressStyle()).padding(.top, 10)
            .accessibilityIdentifier("laterChallenges")
        }
    }

    @ViewBuilder private var friendPage: some View {
        back(title: "Avec un ami")
        choice(symbol: "paperplane.fill", title: "Envoyer un code", line: "Le duel démarre dès que votre ami le rejoint.", id: "liveLink") {
            live(.link); dismiss()
        }.padding(.top, 6)
        SectionKicker(text: "J’ai reçu un code").padding(.top, 10)
        joinBox
    }

    @ViewBuilder private var laterPage: some View {
        back(title: "Défi en différé")
        Text("Votre chrono démarre dès que vous lancez le défi. Votre ami a 48 h pour jouer ; chaque mot passé ajoute 20 s.")
            .scaledFont(13).foregroundStyle(Palette.secondary).fixedSize(horizontal: false, vertical: true)
        if let label = state.challengeTally().label {
            Text("Votre bilan : " + label).scaledFont(14, .semibold).foregroundStyle(Palette.duelSoft)
        }
        if state.uid != nil {
            friendList
            linkBox
            finishedList
        }
    }

    private func back(title: String) -> some View {
        HStack(spacing: 10) {
            Button { Haptics.selection(); page = .main; message = nil } label: {
                Image(systemName: "chevron.left").font(.system(size: 15, weight: .semibold)).foregroundStyle(Palette.duelText)
                    .frame(width: 40, height: 40).background(Circle().fill(Palette.duel.opacity(0.18)))
            }
            .buttonStyle(PressStyle()).accessibilityLabel("Retour")
            Text(title).scaledFont(19, .bold).accessibilityAddTraits(.isHeader)
        }.padding(.top, 8)
    }

    /// A big lilac choice: an icon, a title and one line.
    private func choice(symbol: String, title: String, line: String, id: String, action: @escaping () -> Void) -> some View {
        Button { Haptics.selection(); action() } label: {
            HStack(spacing: 14) {
                Image(systemName: symbol).font(.system(size: 19, weight: .semibold)).foregroundStyle(Palette.duelText)
                    .frame(width: 46, height: 46).background(Circle().fill(Palette.duel.opacity(0.22)))
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).scaledFont(18, .bold).foregroundStyle(Palette.foreground)
                    Text(line).scaledFont(13).foregroundStyle(Palette.duelSoft).fixedSize(horizontal: false, vertical: true)
                }
                Spacer(minLength: 6)
                Image(systemName: "chevron.right").font(.system(size: 15, weight: .semibold)).foregroundStyle(Palette.tertiary)
            }
            .padding(.horizontal, 16).padding(.vertical, 16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .modifier(DuelSurface(radius: 22))
            .contentShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        }
        .buttonStyle(PressStyle())
        .accessibilityElement(children: .combine).accessibilityAddTraits(.isButton)
        .accessibilityIdentifier(id)
    }

    private var openChallenges: [Challenge] {
        guard let uid = state.uid else { return [] }
        let now = ChallengeClock.nowMs
        return state.challenges.filter { if case .over = $0.state(for: uid, now: now) { return false }; return true }
    }

    @ViewBuilder private var openList: some View {
        if let uid = state.uid, !openChallenges.isEmpty {
            SectionKicker(text: "En cours").padding(.top, 6)
            VStack(spacing: 0) {
                ForEach(Array(openChallenges.enumerated()), id: \.element.id) { index, c in
                    if index > 0 { Rectangle().fill(Palette.line).frame(height: 1) }
                    let other = c.theirs(uid), status = c.state(for: uid, now: ChallengeClock.nowMs)
                    HStack(spacing: 12) {
                        if c.isOpen { DuelGlyph(size: 34) } else { AvatarView(name: other.name, colorIndex: state.avatar(of: other.uid), size: 34, sign: state.sign(of: other.uid)) }
                        VStack(alignment: .leading, spacing: 1) {
                            Text(c.opponentName(uid)).scaledFont(15, .semibold).lineLimit(1)
                            Text(openLine(c, status: status, uid: uid)).scaledFont(12).foregroundStyle(Palette.tertiary).lineLimit(2)
                        }
                        Spacer(minLength: 8)
                        if status == .yourTurn || status == .playing {
                            Button(status == .playing ? "Reprendre" : "Jouer") { start(c) }.buttonStyle(DuelButtonStyle(height: 38))
                        } else if c.isOpen, let code = c.code {
                            ShareLink(item: ChallengeInvite.shareText(code: code)) { Text("Partager") }.buttonStyle(DuelButtonStyle(height: 38))
                        }
                    }.padding(.horizontal, 14).frame(minHeight: 60)
                }
            }.glassPanel(radius: 22, padding: 0)
        }
    }

    private func openLine(_ c: Challenge, status: Challenge.State, uid: String) -> String {
        let now = ChallengeClock.nowMs
        switch status {
        case .yourTurn: return "Vous a défié · plus que " + ChallengeFormat.left(c.startDeadlineMs() - now)
        case .playing: return "Votre chrono tourne"
        default:
            if c.isOpen { return "Code " + (c.code ?? "") + " · personne n’a encore rejoint" }
            return "Votre chrono : " + ChallengeFormat.time(c.mine(uid).scoreMs ?? 0)
                + (c.theirs(uid).startedMs == nil ? " · pas encore joué" : " · en train de jouer")
        }
    }

    @ViewBuilder private var friendList: some View {
        SectionKicker(text: "Défier un ami").padding(.top, 6)
        VStack(spacing: 0) {
            if friends.isEmpty {
                HStack {
                    if loading { ProgressView().tint(Palette.secondary) }
                    Text(loading ? "Chargement…" : "Ajoutez d’abord un ami avec son code (Stats › Classement › Amis), ou défiez-le par lien ci-dessous.")
                        .scaledFont(14).foregroundStyle(Palette.tertiary).fixedSize(horizontal: false, vertical: true)
                }.frame(maxWidth: .infinity, alignment: .leading).padding(16)
            }
            ForEach(Array(friends.enumerated()), id: \.element.uid) { index, friend in
                // The friend's current pseudo when known (the list keeps the one saved when added).
                let name = state.currentNames[friend.uid] ?? friend.name
                if index > 0 { Rectangle().fill(Palette.line).frame(height: 1) }
                HStack(spacing: 12) {
                    AvatarView(name: name, colorIndex: state.avatar(of: friend.uid), size: 34, sign: state.sign(of: friend.uid))
                    VStack(alignment: .leading, spacing: 1) {
                        Text(name).scaledFont(15, .semibold).lineLimit(1)
                        Text(state.challengeTally(friend: friend.uid).label ?? "Aucun défi pour l’instant")
                            .scaledFont(12).foregroundStyle(Palette.duelSoft.opacity(0.85)).lineLimit(1)
                    }
                    Spacer(minLength: 8)
                    Button {
                        send(friend)
                    } label: {
                        if sending == friend.uid { ProgressView().tint(Palette.duelText) } else { Text("Défier") }
                    }
                    .buttonStyle(DuelButtonStyle(height: 38)).disabled(sending != nil)
                    .accessibilityLabel("Défier \(name)")
                }.padding(.horizontal, 14).frame(minHeight: 60)
            }
        }.glassPanel(radius: 22, padding: 0)
    }

    /// A code received from a friend (or the link the app was opened with).
    private var joinBox: some View {
        HStack(spacing: 10) {
            TextField("", text: $joinCode, prompt: Text("Code d’un défi reçu").foregroundStyle(Palette.tertiary))
                .scaledFont(16, .semibold).textInputAutocapitalization(.characters).autocorrectionDisabled()
                .focused($joinFocused).submitLabel(.join).onSubmit { join() }
                .onChange(of: joinCode) { _, text in
                    let cleaned = String(text.uppercased().filter { ChallengeInvite.alphabet.contains($0) }.prefix(6))
                    if cleaned != text { joinCode = cleaned }
                }
                .accessibilityIdentifier("joinCode")
            Button { join() } label: {
                if sending == "join" { ProgressView().tint(Palette.duelText) } else { Text("Rejoindre") }
            }
            .buttonStyle(DuelButtonStyle(height: 38)).disabled(joinCode.count != 6 || sending != nil)
        }
        .padding(.leading, 16).padding(.trailing, 10).frame(minHeight: 60).glassPanel(radius: 22, padding: 0)
    }

    /// For someone who is not a friend yet: play first, then send the link with its code.
    private var linkBox: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Pas encore amis ? Jouez d’abord, puis envoyez le lien. En l’ouvrant, il rejoint le défi et vous devenez amis. Il a 48 h pour vous battre.")
                .scaledFont(13).foregroundStyle(Palette.secondary).fixedSize(horizontal: false, vertical: true)
            Button { sendOpen() } label: {
                if sending == "link" { ProgressView().tint(Palette.duelText) } else { Label("Défier par lien", systemImage: "link") }
            }
            .buttonStyle(DuelButtonStyle(height: 46)).frame(maxWidth: .infinity).disabled(sending != nil)
            .accessibilityIdentifier("openChallenge")
        }
        .padding(16).modifier(DuelSurface(radius: 22)).padding(.top, 6)
    }

    @ViewBuilder private var finishedList: some View {
        let done = finished
        if !done.isEmpty, let uid = state.uid {
            SectionKicker(text: "Derniers défis").padding(.top, 6)
            VStack(spacing: 0) {
                ForEach(Array(done.prefix(5).enumerated()), id: \.offset) { index, item in
                    if index > 0 { Rectangle().fill(Palette.line).frame(height: 1) }
                    let (c, result) = item
                    HStack {
                        Text(c.isOpen ? resultTitle(result) + " · défi par lien" : resultTitle(result) + " contre " + c.theirs(uid).name).scaledFont(14, .semibold)
                            .foregroundStyle(result == .won ? Palette.mint : result == .lost ? Palette.red : Palette.secondary).lineLimit(1)
                        Spacer(minLength: 8)
                        Text(scoreLine(c, uid: uid)).scaledFont(13).monospacedDigit().foregroundStyle(Palette.tertiary)
                    }.padding(.horizontal, 14).frame(minHeight: 48)
                }
            }.glassPanel(radius: 22, padding: 0)
        }
    }

    private var finished: [(Challenge, Challenge.Result)] {
        guard let uid = state.uid else { return [] }
        let now = ChallengeClock.nowMs
        return state.challenges.compactMap { c in c.result(for: uid, now: now).map { (c, $0) } }
    }
    private func resultTitle(_ result: Challenge.Result) -> String {
        switch result { case .won: "Victoire"; case .lost: "Défaite"; case .draw: "Égalité"; case .expired: "Expiré" }
    }
    private func scoreLine(_ c: Challenge, uid: String) -> String {
        let mine = c.mine(uid).scoreMs.map(ChallengeFormat.time) ?? "—"
        let theirs = c.theirs(uid).scoreMs.map(ChallengeFormat.time) ?? "—"
        return mine + " / " + theirs
    }

    private func load() async {
        guard let cloud = state.cloud, let uid = state.uid else { loading = false; return }
        defer { loading = false }
        if let invite = state.inviteCode { state.inviteCode = nil; joinCode = invite; join() }
        friends = (try? await cloud.friends(uid: uid)) ?? []
        loading = false
        await state.refreshChallenges()
    }

    private func send(_ friend: (uid: String, name: String)) {
        guard sending == nil else { return }
        sending = friend.uid; message = nil
        Haptics.selection()
        Task {
            defer { sending = nil }
            do {
                let challenge = try await state.sendChallenge(to: friend.uid, name: friend.name)
                play(challenge)
                dismiss()
            } catch { message = CloudError.message(error); Haptics.retry() }
        }
    }

    private func join() {
        guard sending == nil, let code = ChallengeInvite.code(in: joinCode) else { return }
        sending = "join"; message = nil; joinFocused = false
        Haptics.selection()
        Task {
            defer { sending = nil }
            do {
                switch try await state.openInvite(code: code) {
                case .challenge(let challenge): play(challenge)
                case .duel(let id): live(.join(id))
                }
                joinCode = ""
                dismiss()
            } catch { message = CloudError.message(error); Haptics.retry() }
        }
    }

    private func sendOpen() {
        guard sending == nil else { return }
        sending = "link"; message = nil
        Haptics.selection()
        Task {
            defer { sending = nil }
            do {
                let challenge = try await state.sendOpenChallenge()
                play(challenge)
                dismiss()
            } catch { message = CloudError.message(error); Haptics.retry() }
        }
    }

    private func start(_ challenge: Challenge) {
        play(challenge)
        dismiss()
    }
}

// MARK: - Result prompt after the daily word

struct ChallengePrompt: View {
    var correct: Bool
    var action: () -> Void
    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(alignment: .top, spacing: 12) {
                DuelGlyph(size: 40)
                VStack(alignment: .leading, spacing: 2) {
                    Text(correct ? "Vous êtes en forme !" : "Prenez votre revanche !").scaledFont(17, .bold)
                    Text("Défiez un ami sur 5 mots, le plus rapide gagne.").scaledFont(13).foregroundStyle(Palette.duelSoft)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            Button("Défier un ami") { Haptics.selection(); action() }
                .buttonStyle(DuelButtonStyle(height: 48)).frame(maxWidth: .infinity)
                .accessibilityIdentifier("challengePrompt")
        }
        .padding(16).modifier(DuelSurface(radius: 26))
    }
}

// MARK: - The game

struct ChallengeGameView: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var session: ChallengeSession
    @State private var confirmQuit = false
    @State private var shakes: CGFloat = 0
    @State private var showPassed = false

    init(challenge: Challenge) { _session = State(initialValue: ChallengeSession(challenge: challenge)) }

    private var opponent: String { state.uid.map { session.challenge.opponentName($0) } ?? "" }

    var body: some View {
        ZStack {
            AmbientBackground(dimmed: session.phase == .playing)
            VStack(spacing: 0) {
                topBar
                switch session.phase {
                case .playing: if let game = session.game { board(game) }
                case .starting, .sending:
                    Spacer()
                    ProgressView().tint(Palette.secondary)
                    Text(session.phase == .starting ? "Lancement du chrono…" : "Envoi de votre temps…").scaledFont(14).foregroundStyle(Palette.secondary).padding(.top, 10)
                    Spacer()
                case .failed(let text):
                    Spacer()
                    Text(text).scaledFont(16).multilineTextAlignment(.center).foregroundStyle(Palette.secondary).padding(.horizontal, 20)
                    Button("Réessayer") { session.phase = .starting; Task { await session.begin(state: state) } }
                        .buttonStyle(GlassPillStyle(height: 50)).padding(.top, 20).padding(.horizontal, 40)
                    Spacer()
                case .done: Spacer()
                }
            }.padding(.horizontal, 16).padding(.top, 4).padding(.bottom, 6).readableWidth()
            if session.phase == .done {
                Palette.dim.ignoresSafeArea().transition(.opacity)
                VStack {
                    Spacer()
                    ChallengeResultView(session: session, close: { dismiss() }).padding(.horizontal, 8)
                }.readableWidth().transition(.move(edge: .bottom))
            }
        }
        .animation(reduceMotion ? nil : CNSNNTheme.ease, value: session.phase)
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
        .task { if session.phase == .starting { await session.begin(state: state) } }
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
        .confirmationDialog("Quitter le défi ?", isPresented: $confirmQuit, titleVisibility: .visible) {
            Button("Reprendre plus tard") { dismiss() }
            Button("Abandonner", role: .destructive) { session.abandon(state: state) }
            Button("Continuer à jouer", role: .cancel) {}
        } message: { Text("Le chrono continue pendant votre absence. Abandonner compte les mots restants comme passés (+20 s chacun).") }
    }

    private var topBar: some View {
        HStack {
            CircleIconButton(symbol: "xmark", label: "Quitter") {
                if session.phase == .playing { confirmQuit = true } else { dismiss() }
            }
            Spacer()
            if session.phase == .playing {
                TimelineView(.periodic(from: .now, by: 1)) { _ in
                    let ms = session.game?.scoreMs(elapsed: session.elapsedMs) ?? 0
                    Text(ChallengeFormat.time(ms)).scaledFont(14, .bold).monospacedDigit()
                        .padding(.horizontal, 13).frame(minHeight: 36).glassCapsule()
                        .accessibilityLabel("Chrono : " + ChallengeFormat.time(ms))
                }
            }
        }
        .overlay {
            VStack(spacing: 1) {
                Text("Défi").scaledFont(16, .semibold)
                Text(session.challenge.isOpen ? opponent : "contre " + opponent).scaledFont(12).foregroundStyle(Palette.tertiary)
            }.lineLimit(1).accessibilityElement(children: .combine).accessibilityAddTraits(.isHeader)
        }
        .frame(minHeight: 48)
    }

    @ViewBuilder private func board(_ game: ChallengeGame) -> some View {
        HStack(spacing: 6) {
            ForEach(0..<game.cards.count, id: \.self) { index in
                Capsule().fill(index < game.index ? Palette.duel : index == game.index ? Palette.foreground : Palette.fill2)
                    .frame(height: 5)
            }
        }.padding(.top, 10).padding(.horizontal, 30)
            .accessibilityElement().accessibilityLabel("Mot \(min(game.index + 1, game.cards.count)) sur \(game.cards.count)")
        if let card = game.card { clue(card, number: game.index + 1) }
        // "C'était : …" over the free space for two seconds after a pass, so the board never moves.
        // Built only while shown: Liquid Glass ignores a zero opacity, so a hidden capsule left an empty bubble;
        // the text keeps its full height even when little room is left, or it vanished.
        Spacer(minLength: 8)
        answerLine
        Button { Haptics.selection(); session.skip(state: state) } label: {
            Text("Passer · +20 s").scaledFont(13, .medium).foregroundStyle(Palette.secondary)
                .padding(.horizontal, 16).frame(minHeight: 36).glassCapsule().hitTarget()
        }
        .buttonStyle(PressStyle()).accessibilityLabel("Passer ce mot, 20 secondes de pénalité").padding(.vertical, 10)
        LetterKeyboard(press: session.press, delete: session.delete, clear: session.clear, moveCursor: session.moveCursor, submit: { session.submit(state: state) })
    }

    private func clue(_ card: Card, number: Int) -> some View {
        VStack(spacing: 0) {
            Text("Mot \(number) sur \(ChallengeRules.words)").scaledFont(12).foregroundStyle(Palette.tertiary)
            let consonants = card.wordNoVowels
            BoardLetters(text: consonants, size: consonants.count > 5 ? 60 : 80).padding(.top, 6)
                .accessibilityLabel("Consonnes : " + WordEngine.spoken(consonants))
                .id(card.id)
                .transition(reduceMotion ? .opacity : .asymmetric(insertion: .offset(y: 12).combined(with: .opacity), removal: .opacity))
            Text("\(card.category.rawValue) · \(card.difficulty.rawValue)").scaledFont(12).foregroundStyle(Palette.tertiary).padding(.top, 4)
            Text("« \(card.hint) »").font(Typo.serifItalic(22)).multilineTextAlignment(.center).lineSpacing(2)
                .lineLimit(3).minimumScaleFactor(0.7).padding(.horizontal, 10).padding(.top, 14)
                .id("hint-" + card.id)
        }
        .padding(.top, 18)
        .animation(reduceMotion ? nil : .easeOut(duration: 0.22), value: card.id)
    }

    private var answerLine: some View {
        HStack(spacing: 2) {
            // "C’était : TOURNESOL" for two seconds after a pass, in place of "votre réponse": it never covers the
            // next clue, and the first letter typed replaces it (Yasin, 6 Dec 2026: it got in the way of fast players).
            if session.answer.isEmpty, showPassed, let passed = session.passed {
                Text("C’était : " + passed.uppercased()).scaledFont(16, .semibold).foregroundStyle(Palette.secondary)
                    .minimumScaleFactor(0.4).transition(.opacity)
            } else if session.answer.isEmpty {
                Text("votre réponse").font(Typo.serifItalic(22)).foregroundStyle(Palette.tertiary)
            }
            if !session.answer.isEmpty { AnswerLetters(answer: session.answer, wrong: session.answerWrong, cursor: session.cursor, place: session.placeCursor) }
            if !(session.answer.isEmpty && showPassed), TypedAnswer(text: session.answer, cursor: session.cursor).inside == nil { Caret() }
        }
        .lineLimit(1).minimumScaleFactor(0.3)
        .frame(maxWidth: .infinity, minHeight: 52)
        .overlay(alignment: .bottom) { Rectangle().fill(Palette.tertiary).frame(height: 1) }
        .padding(.horizontal, 24)
        .modifier(Shake(animatableData: shakes))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Votre réponse")
        .accessibilityValue(session.answer.isEmpty ? "vide" : session.answer)
    }
}

private struct ChallengeResultView: View {
    @Environment(AppState.self) private var state
    var session: ChallengeSession
    var close: () -> Void

    var body: some View {
        let uid = state.uid ?? ""
        let c = session.challenge, me = c.mine(uid), other = c.theirs(uid)
        let result = c.result(for: uid, now: ChallengeClock.nowMs)
        let otherName = c.isOpen ? "Adversaire" : other.name
        VStack(spacing: 0) {
            Text(c.isOpen && result == nil ? "Défi prêt à partager" : kicker(result, other: other.name)).font(Typo.serifItalic(24))
                .foregroundStyle(result == .won ? Palette.mint : result == .lost ? Palette.red : Palette.duelSoft)
                .multilineTextAlignment(.center)
                // After a challenge, the natural moment to ask: "tell me when my friend has played".
                .task { await ChallengeWatch.requestPermission() }
            Text(ChallengeFormat.time(session.myScoreMs(uid: uid))).font(.system(size: 64, weight: .heavy)).tracking(-1.5).monospacedDigit()
                .padding(.top, 6)
                .accessibilityLabel("Votre temps : " + ChallengeFormat.time(session.myScoreMs(uid: uid)))
            Text(me.skips > 0 ? "votre temps, dont \(me.skips * 20) s de pénalité" : "votre temps").scaledFont(13).foregroundStyle(Palette.tertiary)
            HStack(spacing: 10) {
                tile(other.scoreMs.map(ChallengeFormat.time) ?? (result == nil ? "caché" : "—"), otherName)
                tile("\(ChallengeRules.words - me.skips)/\(ChallengeRules.words)", "mots trouvés")
                tile(Mistakes.text(me.errors), "réponses")
            }.padding(.top, 18)
            if let missed = session.game?.missed, !missed.isEmpty {
                Text((missed.count > 1 ? "Les réponses manquées : " : "La réponse manquée : ") + missed.map { "« \($0) »" }.joined(separator: ", ") + ".")
                    .scaledFont(13).foregroundStyle(Palette.tertiary).multilineTextAlignment(.center).padding(.top, 10)
            }
            Text(c.isOpen && result == nil ? "Envoyez le lien : le premier qui l’ouvre a 48 h pour battre votre temps, qui reste caché jusque-là." : footer(result, other: other)).scaledFont(13).foregroundStyle(Palette.secondary).multilineTextAlignment(.center).padding(.top, 14)
            HStack(spacing: 10) {
                if result == nil, c.isOpen, let code = c.code {
                    ShareLink(item: ChallengeInvite.shareText(code: code)) { Text("Envoyer le lien") }
                        .buttonStyle(GlassPillStyle(height: 54)).accessibilityIdentifier("shareChallengeLink")
                } else if result == nil {
                    ShareLink(item: "Je t’ai défié sur CNSNN : 5 mots, mon chrono est caché jusqu’à ce que tu joues. Ouvre l’app pour relever le défi ! " + Site.app.absoluteString) {
                        Text("Prévenir \(other.name)")
                    }.buttonStyle(GlassPillStyle(height: 54))
                }
                Button("Terminer", action: close).buttonStyle(PrimaryPillStyle(height: 54))
            }.padding(.top, 20)
            if !c.isOpen, let label = state.challengeTally(friend: other.uid).label {
                Text("Contre \(other.name) : " + label).scaledFont(12).foregroundStyle(Palette.tertiary).padding(.top, 12)
            }
        }
        .padding(.horizontal, 22).padding(.vertical, 26)
        .background {
            let shape = RoundedRectangle(cornerRadius: 48, style: .continuous)
            shape.fill(.ultraThinMaterial).overlay(shape.fill(LinearGradient(colors: [Palette.sheetTop, Palette.sheetBottom], startPoint: .top, endPoint: .bottom)))
                .overlay(shape.strokeBorder(LinearGradient(colors: [Palette.glassHighlight, Palette.glassBorder], startPoint: .top, endPoint: .bottom), lineWidth: 1))
                .shadow(color: Palette.glassShadow, radius: 30, y: -20)
        }
        .onAppear { if result == .won { Haptics.success() } }
    }

    private func kicker(_ result: Challenge.Result?, other: String) -> String {
        switch result {
        case .won?: "Victoire contre \(other) !"
        case .lost?: "\(other) a été plus rapide…"
        case .draw?: "Égalité parfaite !"
        case .expired?: "Défi expiré"
        case nil: "Défi envoyé à \(other)"
        }
    }
    private func footer(_ result: Challenge.Result?, other: Challenge.Side) -> String {
        guard result == nil else { return "Le temps officiel est mesuré par le serveur." }
        return other.startedMs == nil
            ? "Votre chrono reste caché jusqu’à ce que \(other.name) joue. Il a 48 h pour relever le défi."
            : "\(other.name) est en train de jouer. Le résultat apparaîtra sur l’accueil."
    }

    private func tile(_ value: String, _ label: String) -> some View {
        VStack(spacing: 2) {
            Text(value).scaledFont(18, .bold).monospacedDigit().lineLimit(1).minimumScaleFactor(0.6)
            Text(label).scaledFont(12).foregroundStyle(Palette.tertiary).lineLimit(1).minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity).padding(.vertical, 12)
        .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(Palette.fill1))
        .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(Palette.line, lineWidth: 1))
        .accessibilityElement(children: .combine)
    }
}
