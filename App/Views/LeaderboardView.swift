import SwiftUI
import CNSNNCore

/// Real rankings from Firestore: today's Mot du jour on time, the week (words found, then their total
/// time) and the best times ever.
struct LeaderboardView: View {
    @Environment(AppState.self) private var state
    /// My colour, read here so my line follows a change in Profil at once.
    @AppStorage(CNSNNTheme.avatarKey) private var myAvatar = 0
    @AppStorage(CNSNNTheme.signKey) private var mySign: String?
    enum Board: String, CaseIterable, Identifiable {
        case today = "Aujourd’hui", week = "Semaine", grid = "Grille", phrase = "Phrase", sprint = "Sprint"
        var id: String { rawValue }
    }
    /// Bumped by the Stats page's pull to refresh.
    var refreshToken = 0
    @State private var board: Board = .today
    @State private var seenToken = 0
    /// Bumped each time the page shows: arriving on it reads the ranking again (at most every 30 s),
    /// while switching boards or coming back to the app keeps the copy of the last 3 minutes.
    @State private var arrival = 0
    @State private var seenArrival = 0
    private var today: [DailyRank] { state.rankings.today }
    private var players: [LeaderboardEntry] { state.rankings.players }
    private var myRank: (rank: Int, players: Int)? { state.rankings.myRank }
    @State private var loading = false
    @State private var failed = false
    @State private var message: String?
    @State private var suspending: Row?
    /// Players this iPhone chose to hide, as comma-separated ids.
    @AppStorage("hiddenPlayers") private var hiddenPlayers = ""
    private var hidden: Set<String> { Set(hiddenPlayers.split(separator: ",").map(String.init)) }
    /// The player card of a touched line (1.7.3).
    @State private var card: PlayerCardInfo?

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            if state.uid == nil {
                Text(state.cloud == nil ? "Le classement apparaîtra quand le serveur sera configuré." : "Connectez-vous à Internet pour voir le classement.")
                    .scaledFont(15).foregroundStyle(Palette.secondary).frame(maxWidth: .infinity, alignment: .leading).glassPanel(radius: 24, padding: 18)
            } else {
                summary
                if state.isServerFull {
                    Text(CloudError.serverFull.errorDescription ?? "").scaledFont(13).foregroundStyle(Palette.secondary).padding(.horizontal, 4)
                }
                ScrollView(.horizontal) {
                    HStack(spacing: 8) {
                        ForEach(Board.allCases) { item in Chip(title: item.rawValue, selected: board == item) { board = item } }
                    }
                }.scrollIndicators(.hidden)
                if let message { Text(message).scaledFont(13).foregroundStyle(Palette.secondary).padding(.horizontal, 4) }
                Text(caption).scaledFont(13).foregroundStyle(Palette.secondary).padding(.horizontal, 4)
                list
                if board == .sprint { sprintPlace }
                if board == .week { weekExcerpt }
                if !hidden.isEmpty {
                    Button((hidden.count == 1 ? "1 joueur masqué" : "\(hidden.count) joueurs masqués") + " · Tout afficher") { hiddenPlayers = "" }
                        .scaledFont(13, .semibold).foregroundStyle(Palette.secondary).hitTarget().padding(.horizontal, 4)
                }
                // Like Android: says how to reach "Signaler" and "Masquer" (the context menu).
                Text("Appui long sur un joueur pour le signaler ou le masquer.").scaledFont(12).foregroundStyle(Palette.tertiary).padding(.horizontal, 4)
            }
        }
        .onAppear { arrival += 1 }
        .task(id: refreshKey + board.rawValue + "-" + String(arrival)) { await refresh() }
        .playerCard($card)
        .confirmationDialog("Suspendre " + (suspending?.name ?? "") + " ?", isPresented: Binding(get: { suspending != nil }, set: { if !$0 { suspending = nil } }), titleVisibility: .visible) {
            Button("Suspendre", role: .destructive) { if let row = suspending { suspend(row) } }
        } message: {
            Text("Le joueur disparaît des classements et ne peut plus jouer le mot du jour classé, proposer ni signaler. Ses résultats sont conservés : vous pourrez lever la suspension dans Modération.")
        }
    }

    @ViewBuilder private var summary: some View {
        if let entry = state.official {
            HStack(spacing: 12) {
                // Today first, then the week, then the week's days (the streak stays in Mes stats).
                let day = state.rankings.dayRank
                stat(day?.rank.map { Format.ordinal($0) } ?? "—",
                     day.map { $0.rank == nil ? "mot du jour raté" : "du jour sur \(Format.number($0.players))" } ?? "Rang du jour")
                stat(myRank.map { Format.ordinal($0.rank) } ?? "—", myRank.map { "de la semaine sur \(Format.number($0.players))" } ?? "Rang de la semaine")
                stat(entry.thisWeek().map { Format.weekDays($0) } ?? "—", entry.thisWeek().map { "en " + Format.clock($0.timeMs) } ?? "cette semaine")
            }
        } else {
            Text("Jouez le Mot du jour pour entrer au classement.")
                .scaledFont(15).foregroundStyle(Palette.secondary).frame(maxWidth: .infinity, alignment: .leading).glassPanel(radius: 24, padding: 18)
        }
    }

    private func stat(_ value: String, _ label: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(value).scaledFont(24, .bold).monospacedDigit().lineLimit(1).minimumScaleFactor(0.6)
            Text(label).scaledFont(12).foregroundStyle(Palette.secondary).lineLimit(2)
        }
        .frame(maxWidth: .infinity, minHeight: 60, alignment: .leading)
        .glassPanel(radius: 22, padding: 14)
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private var list: some View {
        let rows = self.rows
        VStack(spacing: 0) {
            if rows.isEmpty {
                HStack {
                    if loading { ProgressView().tint(Palette.secondary) }
                    Text(loading ? "Chargement…" : (failed ? (state.isServerFull ? "Classement en pause : nouvel essai dans quelques minutes." : "Classement indisponible hors connexion.") : emptyText))
                        .scaledFont(14).foregroundStyle(Palette.tertiary)
                }.frame(maxWidth: .infinity, alignment: .leading).padding(16)
            }
            ForEach(Array(rows.enumerated()), id: \.element.id) { index, row in
                if index > 0 { Rectangle().fill(Palette.line).frame(height: 1) }
                line(row, rank: index + 1)
            }
        }
        // The highlighted "vous" row follows the panel's rounded corners.
        .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous)).glassPanel(radius: 24, padding: 0)
    }

    /// One line of a ranking: place, avatar, pseudo (badge, crown, "vous"), detail and value.
    private func line(_ row: Row, rank: Int) -> some View {
        let mine = row.id == state.uid
        return HStack(spacing: 12) {
            Text(Format.ordinal(rank)).scaledFont(14, .bold).monospacedDigit()
                .foregroundStyle(rank <= 3 ? Palette.foreground : Palette.tertiary).frame(minWidth: 34, alignment: .leading)
            AvatarView(name: row.name, colorIndex: mine ? myAvatar : state.avatar(of: row.id, published: row.avatar), size: 32,
                       sign: mine ? AvatarSign.valid(mySign) : state.sign(of: row.id, color: row.avatar, published: row.sign))
            VStack(alignment: .leading, spacing: 1) {
                HStack(spacing: 6) {
                    // The name takes the room first: with a badge and a crown, "Antoine" was cut to "Antoi…" (Yasin 7 Dec).
                    Text(row.name).scaledFont(15, mine ? .bold : .medium).lineLimit(1).layoutPriority(1)
                    if let badge = state.champions?.badge(row.id) { TappableBadge(badge: badge.badge, sparkle: badge.sparkle, size: 20).fixedSize() }
                    // The Sprint record holder.
                    if row.crown {
                        Image(systemName: "crown.fill").scaledFont(12).foregroundStyle(Palette.accent).fixedSize().accessibilityLabel("détient le record")
                    }
                    if mine { Text("vous").scaledFont(11, .semibold).foregroundStyle(Palette.secondary).fixedSize() }
                }
                if let detail = row.detail {
                    // Long details ("sans faute · indices +2 min 30 s") shrink a little instead of pushing the time.
                    Text(detail).scaledFont(12).foregroundStyle(Palette.tertiary).lineLimit(1).minimumScaleFactor(0.8)
                }
            }
            .layoutPriority(1)
            Spacer(minLength: 8)
            // The time never wraps: "2:56" was cut into "2:5 / 6" next to a long detail (Yasin 26 Dec).
            Text(row.value).scaledFont(15, .semibold).monospacedDigit().lineLimit(1).fixedSize()
        }
        .padding(.horizontal, 16).frame(minHeight: 52)
        .background(mine ? Palette.fill1 : .clear)
        .contentShape(Rectangle())
        .onTapGesture { Haptics.selection(); card = state.card(row.id, name: row.name, avatar: row.avatar, sign: row.sign, place: place(rank), streak: streak(row.id)) }
        .accessibilityAddTraits(.isButton)
        .contextMenu {
            if !mine {
                Button { report(row) } label: { Label("Signaler ce pseudo", systemImage: "flag") }
                Button { hiddenPlayers = (hidden.union([row.id])).sorted().joined(separator: ",") } label: { Label("Masquer ce joueur", systemImage: "eye.slash") }
                if state.isAdmin {
                    Button(role: .destructive) { suspending = row } label: { Label("Suspendre ce joueur", systemImage: "hand.raised") }
                }
            }
        }
        .accessibilityElement(children: .combine)
    }

    /// 1.7.1 (Yasin 13 Dec): outside the week's top 25, "• • •" then my line with the 3 players just ahead
    /// and the 5 just behind, so the next places to win are in sight.
    @ViewBuilder private var weekExcerpt: some View {
        if let around = state.rankings.weekAround, let me = state.official, let place = myRank?.rank, place > 25 {
            let lines = around.ahead.map { weekRow($0) } + [weekRow(me)] + around.behind.map { weekRow($0) }
            let first = place - around.ahead.count
            Text("• • •").scaledFont(13, .semibold).foregroundStyle(Palette.tertiary).frame(maxWidth: .infinity).padding(.vertical, 2)
            VStack(spacing: 0) {
                ForEach(Array(lines.enumerated()), id: \.element.id) { index, row in
                    if index > 0 { Rectangle().fill(Palette.line).frame(height: 1) }
                    line(row, rank: first + index)
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous)).glassPanel(radius: 24, padding: 0)
        }
    }
    /// The player's own Sprint record and place, when the top 10 does not show it.
    @ViewBuilder private var sprintPlace: some View {
        if let mine = state.rankings.sprintMine, !rows.contains(where: { $0.id == mine.record.uid }) {
            HStack(spacing: 12) {
                Text(Format.ordinal(mine.rank)).scaledFont(14, .bold).monospacedDigit().foregroundStyle(Palette.tertiary).frame(minWidth: 34, alignment: .leading)
                Text("Votre record").scaledFont(15, .bold)
                Spacer(minLength: 8)
                Text(Self.words(mine.record.best)).scaledFont(15, .semibold).monospacedDigit().lineLimit(1).fixedSize()
            }
            .padding(.horizontal, 16).frame(minHeight: 52).glassPanel(radius: 24, padding: 0)
            .accessibilityElement(children: .combine)
        }
    }
    static func words(_ count: Int) -> String { count == 1 ? "1 mot" : "\(count) mots" }

    /// "grille-2026-12-07": the Grille or Phrase ranking of the day, as kept in AppState.rankings.
    private var defiKey: String { (board == .grid ? DefiKind.grid : DefiKind.phrase).rawValue + "-" + DailySchedule.key() }

    private var refreshKey: String { (state.uid ?? "") + "-" + String(refreshToken) + "-" + String(state.rankingsVersion) }

    /// The rankings show only their first lines: says how many, so nobody looks for a missing name.
    private var caption: String {
        switch board {
        case .today: "Top 25 des plus rapides du jour"
        case .grid: "Top 25 de la Grille du jour (indices compris)"
        case .phrase: "Top 25 de la Phrase du jour (indices compris)"
        case .week: "Top 25 de la semaine"
        case .sprint: "Top 10 du Sprint : le plus de mots en 90 secondes"
        }
    }

    private var emptyText: String {
        switch board {
        case .today: "Personne n’a encore trouvé le mot du jour."
        case .grid: "Personne n’a encore fini la Grille du jour."
        case .phrase: "Personne n’a encore trouvé la Phrase du jour."
        case .week: "Personne n’a encore joué cette semaine."
        case .sprint: "Aucun record pour le moment. Jouez un Sprint pour entrer au classement."
        }
    }

    private struct Row: Identifiable {
        let id: String
        let name: String
        let value: String
        var detail: String? = nil
        var crown = false
        /// The colour chosen in Profil, as published with the line (nil from an older app).
        var avatar: Int? = nil
        var sign: String? = nil
    }
    /// "3e du jour" on the player card, from the ranking it was opened in.
    private func place(_ rank: Int) -> String {
        Format.ordinal(rank) + " " + (board == .today ? "du jour" : board == .week ? "de la semaine" : board == .sprint ? "au Sprint" : board == .grid ? "à la Grille" : "à la Phrase")
    }
    /// The streak, where the week's lines (already read) know it.
    private func streak(_ uid: String) -> Int { players.first { $0.uid == uid }?.currentStreak() ?? 0 }
    private func weekRow(_ p: LeaderboardEntry) -> Row {
        let week = p.thisWeek() ?? .none
        return Row(id: p.uid, name: p.username, value: Format.clock(week.timeMs), detail: Format.weekDays(week) + " trouvés", avatar: p.avatar, sign: p.sign)
    }
    private var rows: [Row] { allRows.filter { !hidden.contains($0.id) } }
    /// Current pseudos, for the rankings of the day (Mot, Grille, Phrase), whose lines keep the pseudo of when
    /// they were played (see AppState.currentNames): a player renamed after playing shows the new one.
    private var names: [String: String] { board == .today || board == .grid || board == .phrase ? state.currentNames : [:] }
    private var allRows: [Row] {
        switch board {
        // A day's result keeps the pseudo of when it was played: the current one when known.
        // A word revealed by the last hint comes after every found one, with its own time.
        case .today: today.map { Row(id: $0.uid, name: names[$0.uid] ?? $0.username, value: Format.time($0.revealed ? $0.timeMs : $0.scoreMs),
                                     detail: $0.revealed ? "mot révélé" : Mistakes.text($0.wrongAnswers) + HintCost.detail(usedHint: $0.usedHint, usedVowels: $0.usedVowels, letters: $0.usedLetters),
                                     avatar: $0.avatar, sign: $0.sign) }
        case .grid, .phrase:
            (state.rankings.defiTop[defiKey] ?? []).map { Row(id: $0.uid, name: names[$0.uid] ?? $0.username, value: Format.time($0.timeMs),
                                                             detail: $0.hints > 0 ? ($0.hints > 1 ? "\($0.hints) indices" : "1 indice") : nil,
                                                             avatar: $0.avatar, sign: $0.sign) }
        case .week: players.map(weekRow)
        case .sprint: state.rankings.sprint.enumerated().map { index, record in
            Row(id: record.uid, name: record.username, value: Self.words(record.best), crown: index == 0, avatar: record.avatar, sign: record.sign)
        }
        }
    }

    private func report(_ row: Row) {
        guard let cloud = state.cloud else { return }
        Task {
            do { try await cloud.report(player: row.id, username: row.name); message = "Merci, la modération va vérifier le pseudo de " + row.name + "."; Haptics.success() }
            catch { message = CloudError.message(error) }
        }
    }
    private func suspend(_ row: Row) {
        guard let cloud = state.cloud else { return }
        Task {
            do { try await cloud.suspend(player: row.id, username: row.name, reason: "Depuis le classement"); message = row.name + " est suspendu."; state.rankings.readAt = [:]; await refresh() }
            catch { message = CloudError.message(error) }
        }
    }

    /// Reads only the ranking on screen, and only when the kept copy is old (see AppState.rankings).
    private func refresh(force: Bool = false) async {
        guard let cloud = state.cloud, state.uid != nil else { return }
        if state.isServerFull { failed = true; return }
        let pulled = refreshToken != seenToken
        let force = force || pulled || arrival != seenArrival
        seenToken = refreshToken; seenArrival = arrival
        let day = DailySchedule.key()
        // Today's and the week's rankings change with the day.
        let key = board == .grid || board == .phrase ? defiKey : board == .today || board == .week ? board.rawValue + "-" + day : board == .sprint ? "sprint" : board.rawValue
        // The Sprint ranking keeps its own 5 minutes (see AppState.sprintRankingIsStale).
        let stale = { board == .sprint ? state.sprintRankingIsStale(pulled: pulled) : state.rankingIsStale(key, force: force) }
        let summary = state.rankingIsStale("summary", force: force)
        guard summary || stale() else { return }
        loading = true; failed = false
        defer { loading = false }
        do {
            if summary {
                await state.refreshOfficial()
                if let entry = state.official { state.rankings.myRank = try await cloud.weekRank(entry, day: day) }
                if let uid = state.uid { state.rankings.dayRank = try await cloud.dayRank(uid: uid, day: day); state.rankings.dayRankDay = day }
                state.rankings.readAt["summary"] = Date()
            }
            guard stale() else { return }
            switch board {
            case .today: state.rankings.today = try await cloud.dailyRanking(day: day)
            case .grid: state.rankings.defiTop[defiKey] = try await cloud.defiRanking(.grid, day: day)
            case .phrase: state.rankings.defiTop[defiKey] = try await cloud.defiRanking(.phrase, day: day)
            case .week:
                let top = try await cloud.weekPlayers(day: day)
                state.rankings.players = top
                // Outside the top 25: the lines around mine, under it (about 10 reads more, only for them).
                if let entry = state.official, let uid = state.uid, !top.contains(where: { $0.uid == uid }), top.count >= 25 {
                    state.rankings.weekAround = try await cloud.weekAround(entry, day: day)
                } else { state.rankings.weekAround = nil }
            case .sprint:
                let top = try await cloud.sprintTop()
                state.rankings.sprint = top
                // My own line only when the top 10 does not hold it (one read and one count).
                if let uid = state.uid, !top.contains(where: { $0.uid == uid }) {
                    state.rankings.sprintMine = try await cloud.sprintPlace(uid: uid)
                } else { state.rankings.sprintMine = nil }
            }
            state.rankings.readAt[key] = Date()
        } catch { failed = true; state.note(error) }
    }
}

/// "Mes amis" (Profil, 1.7: the Amis tab gave its place to Défi): the friend code and the friends ranked on
/// today's Mot du jour. Challenges stay on the home page.
struct FriendsView: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    @State private var refreshToken = 0
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text("Mes amis").scaledFont(30, .bold).tracking(-0.6).accessibilityAddTraits(.isHeader)
                    Spacer()
                    CircleIconButton(symbol: "xmark", label: "Fermer") { dismiss() }
                }.padding(.horizontal, 2).padding(.top, 6).padding(.bottom, 4)
                if state.uid == nil {
                    Text(state.cloud == nil ? "Les amis apparaîtront quand le serveur sera configuré." : "Connectez-vous à Internet pour ajouter vos amis et les défier.")
                        .scaledFont(15).foregroundStyle(Palette.secondary).frame(maxWidth: .infinity, alignment: .leading).glassPanel(radius: 24, padding: 18)
                        .accessibilityIdentifier("friends.offline")
                } else {
                    FriendsBoard(refreshToken: refreshToken)
                }
            }.padding(.horizontal, 20).padding(.top, 16).padding(.bottom, 30)
        }.scrollIndicators(.hidden)
            .refreshable { refreshToken += 1 }
    }
}

/// The player and the friends they added with a 6-character code, ranked on today's Mot du jour.
struct FriendsBoard: View {
    @Environment(AppState.self) private var state
    /// My colour, read here so my line follows a change in Profil at once.
    @AppStorage(CNSNNTheme.avatarKey) private var myAvatar = 0
    @AppStorage(CNSNNTheme.signKey) private var mySign: String?
    var refreshToken = 0
    @State private var seenToken = 0
    private var rows: [FriendStanding] { state.rankings.friends }
    @State private var loading = false
    @State private var message: String?
    @State private var failed = false
    @State private var card: PlayerCardInfo?
    @State private var answering: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            if !state.friendRequestsIn.isEmpty { requests }
            FriendCodeCards { Task { await refresh(force: true) } }
            if let message { Text(message).scaledFont(13).foregroundStyle(Palette.secondary).padding(.horizontal, 4) }
            board
        }
        .task(id: (state.uid ?? "") + "-" + String(refreshToken) + "-" + String(state.rankingsVersion)) {
            await state.refreshFriendRequests(force: refreshToken > 0)
            await refresh()
        }
        .playerCard($card)
    }

    /// 1.7.3: the friend requests sent to me from a player card.
    private var requests: some View {
        VStack(alignment: .leading, spacing: 8) {
            SectionKicker(text: "Demandes d’ami").padding(.horizontal, 4)
            VStack(spacing: 0) {
                ForEach(Array(state.friendRequestsIn.enumerated()), id: \.element.id) { index, request in
                    if index > 0 { Rectangle().fill(Palette.line).frame(height: 1) }
                    HStack(spacing: 10) {
                        AvatarView(name: request.fromName, colorIndex: state.avatar(of: request.from), size: 32, sign: state.sign(of: request.from))
                        Text(request.fromName).scaledFont(15, .semibold).lineLimit(1)
                        Spacer(minLength: 6)
                        Button("Refuser") { answer(request, accept: false) }
                            .scaledFont(13, .semibold).foregroundStyle(Palette.secondary).padding(.horizontal, 10).frame(height: 34)
                            .accessibilityIdentifier("friendRequest.refuse")
                        Button("Accepter") { answer(request, accept: true) }
                            .scaledFont(13, .bold).foregroundStyle(Palette.onAccent).padding(.horizontal, 14).frame(height: 34)
                            .background(Capsule().fill(Palette.accent)).accessibilityIdentifier("friendRequest.accept")
                    }
                    .padding(.horizontal, 14).frame(minHeight: 54).disabled(answering != nil)
                }
            }.glassPanel(radius: 22, padding: 0)
        }
    }
    private func answer(_ request: FriendRequest, accept: Bool) {
        guard answering == nil else { return }
        Haptics.selection(); answering = request.id; message = nil
        Task {
            defer { answering = nil }
            do { if accept { try await state.acceptFriendRequest(request) } else { try await state.refuseFriendRequest(request) } }
            catch { message = CloudError.message(error); Haptics.retry() }
        }
    }

    @ViewBuilder private var board: some View {
        VStack(spacing: 0) {
            if rows.count <= 1 {
                HStack {
                    if loading { ProgressView().tint(Palette.secondary) }
                    Text(loading ? "Chargement…" : (failed ? (state.isServerFull ? "Classement en pause : nouvel essai dans quelques minutes." : "Classement indisponible hors connexion.") : "Ajoutez un ami avec son code pour comparer vos temps chaque jour."))
                        .scaledFont(14).foregroundStyle(Palette.tertiary)
                }.frame(maxWidth: .infinity, alignment: .leading).padding(16)
            }
            if rows.count > 1 {
                ForEach(Array(rows.enumerated()), id: \.element.id) { index, row in
                    let mine = row.uid == state.uid
                    if index > 0 { Rectangle().fill(Palette.line).frame(height: 1) }
                    HStack(spacing: 12) {
                        Text(Format.ordinal(index + 1)).scaledFont(14, .bold).monospacedDigit()
                            .foregroundStyle(index < 3 ? Palette.foreground : Palette.tertiary).frame(minWidth: 34, alignment: .leading)
                        AvatarView(name: row.username, colorIndex: mine ? myAvatar : state.avatar(of: row.uid, published: row.avatar), size: 32,
                                   sign: mine ? AvatarSign.valid(mySign) : state.sign(of: row.uid, color: row.avatar, published: row.sign))
                        VStack(alignment: .leading, spacing: 1) {
                            HStack(spacing: 6) {
                                Text(row.username).scaledFont(15, mine ? .bold : .medium).lineLimit(1)
                                if let badge = state.champions?.badge(row.uid) { TappableBadge(badge: badge.badge, sparkle: badge.sparkle, size: 20) }
                                if mine { Text("vous").scaledFont(11, .semibold).foregroundStyle(Palette.secondary) }
                            }
                            Text((row.week.map { "semaine " + Format.weekDays($0) + " · " + Format.clock($0.timeMs) } ?? "pas joué cette semaine") + (row.streak > 0 ? " · série \(row.streak)" : "")
                                 + (row.today?.correct == true ? " · " + Mistakes.text(row.todayWrong ?? 0) + (row.todayHint || row.todayVowels ? " · indice" : "") : ""))
                                .scaledFont(12).foregroundStyle(Palette.tertiary).lineLimit(1).minimumScaleFactor(0.8)
                            // Friend challenges: "2 victoires · 1 défaite" against this friend.
                            if !mine, let tally = state.challengeTally(friend: row.uid).label {
                                Text(tally).scaledFont(12, .medium).foregroundStyle(Palette.duelSoft).lineLimit(1)
                            }
                        }
                        Spacer(minLength: 8)
                        Text(todayText(row)).scaledFont(15, .semibold).monospacedDigit().lineLimit(1).fixedSize()
                            .foregroundStyle(row.today?.correct == true ? Palette.foreground : Palette.tertiary)
                    }
                    .padding(.horizontal, 16).frame(minHeight: 58)
                    .background(mine ? Palette.fill1 : .clear)
                    .contentShape(Rectangle())
                    .onTapGesture { Haptics.selection(); card = state.card(row.uid, name: row.username, avatar: row.avatar, sign: row.sign, streak: row.streak) }
                    .contextMenu {
                        if !mine {
                            Button(role: .destructive) { remove(row) } label: { Label("Retirer de mes amis", systemImage: "person.badge.minus") }
                        }
                    }
                    .accessibilityElement(children: .combine)
                }
            }
        }
        // The highlighted "vous" row follows the panel's rounded corners.
        .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous)).glassPanel(radius: 24, padding: 0)
    }

    private func todayText(_ row: FriendStanding) -> String {
        guard let today = row.today else { return "pas joué" }
        return today.correct ? Format.time(row.todayScoreMs ?? today.timeMs) : "raté"
    }

    /// Two reads per friend: kept a few minutes like the other rankings (see AppState.rankings).
    private func refresh(force: Bool = false) async {
        guard let cloud = state.cloud, let uid = state.uid else { return }
        if state.isServerFull { failed = true; return }
        let force = force || refreshToken != seenToken
        seenToken = refreshToken
        let key = "friends-" + DailySchedule.key()
        // A friend who typed my code since the last read: one count, then the list at once.
        if !state.rankingIsStale(key, force: force) {
            guard let count = try? await cloud.friendCount(uid: uid), count != state.rankings.friendCount else { return }
        }
        loading = true; failed = false
        defer { loading = false }
        let name = state.progress.username.isEmpty ? "Joueur" : state.progress.username
        do {
            state.rankings.friends = try await cloud.friendsBoard(uid: uid, username: name, day: DailySchedule.key())
            state.rankings.friendCount = try? await cloud.friendCount(uid: uid)
            state.rankings.readAt[key] = Date()
            await state.refreshChallenges(force: force)
        } catch { failed = true; state.note(error) }
    }
    private func remove(_ row: FriendStanding) {
        guard let cloud = state.cloud, let uid = state.uid else { return }
        Task {
            do {
                try await cloud.removeFriend(uid: uid, friend: row.uid)
                state.rankings.friends.removeAll { $0.uid == row.uid }
                state.rankings.friendCount = state.rankings.friendCount.map { $0 - 1 }
            }
            catch { message = CloudError.message(error) }
        }
    }
}

/// The player's friend code to share, and the field to type a friend's: in the Amis tab.
struct FriendCodeCards: View {
    @Environment(AppState.self) private var state
    /// After a friend was added (the friends ranking is already marked to read again).
    var added: () -> Void = {}
    private var code: String? { state.rankings.friendCode }
    @State private var friendCode = ""
    @State private var busy = false
    @State private var message: String?
    @FocusState private var focused: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            codeCard
            addCard
        }
        .task(id: state.uid) { await loadCode() }
    }

    private var codeCard: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text("Votre code ami").scaledFont(13).foregroundStyle(Palette.secondary)
                Text(code ?? "······").scaledFont(26, .bold).monospaced().tracking(3)
                    .textSelection(.enabled)
            }
            Spacer(minLength: 8)
            if let code {
                ShareLink(item: FriendInvite.shareText(code: code)) {
                    Label("Partager", systemImage: "square.and.arrow.up").scaledFont(14, .semibold)
                }.buttonStyle(GlassPillStyle(height: 44)).frame(width: 132)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading).glassPanel(radius: 24, padding: 18)
        .accessibilityElement(children: .combine)
    }

    private var addCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                TextField("Code d’un ami", text: $friendCode)
                    .textInputAutocapitalization(.characters).autocorrectionDisabled().focused($focused)
                    .scaledFont(17, .semibold).monospaced()
                    .padding(.horizontal, 14).frame(minHeight: 48)
                    .background(RoundedRectangle(cornerRadius: 14).fill(Palette.fill1))
                    .onChange(of: friendCode) { _, value in
                        let clean = FirebaseRepository.normalizedFriendCode(value)
                        if clean != value { friendCode = clean }
                    }
                    .submitLabel(.done).onSubmit(add)
                Button("Ajouter", action: add).buttonStyle(PrimaryPillStyle(height: 48)).frame(width: 112)
                    .disabled(friendCode.count != 6 || busy)
            }
            if let message { Text(message).scaledFont(13).foregroundStyle(Palette.secondary).fixedSize(horizontal: false, vertical: true) }
        }.glassPanel(radius: 24, padding: 14)
    }

    /// One read the first time (the code is kept with the rankings), one write if the player has none yet.
    private func loadCode() async {
        guard code == nil, let cloud = state.cloud, let uid = state.uid else { return }
        let name = state.progress.username.isEmpty ? "Joueur" : state.progress.username
        state.rankings.friendCode = try? await cloud.friendCode(uid: uid, username: name)
    }
    private func add() {
        guard let cloud = state.cloud, let uid = state.uid, friendCode.count == 6, !busy else { return }
        busy = true; message = nil; focused = false
        Task {
            defer { busy = false }
            do {
                let me = state.progress.username.isEmpty ? "Joueur" : state.progress.username
                let name = try await cloud.addFriend(code: friendCode, uid: uid, username: me)
                friendCode = ""; message = name + " fait partie de vos amis."
                ChallengeWatch.setActive(true)
                Haptics.success()
                state.forgetFriendsRanking()
                added()
            } catch { message = CloudError.message(error); Haptics.retry() }
        }
    }
}

/// "sans faute", "1 erreur", "3 erreurs": wrong guesses on the day's word.
enum Mistakes {
    static func text(_ count: Int) -> String {
        switch count {
        case ...0: "sans faute"
        case 1: "1 erreur"
        default: "\(count) erreurs"
        }
    }
}

// MARK: - Weekly result (1.7.1)

/// Monday's « résultat de la semaine » (Yasin 14 Dec, mockup notes/resultat-semaine): at the first opening once
/// last week's champion is written (meta/champions, Monday ~7h), for players who played last week. Blurred
/// background, the crown falls on the champion, then the player's week, always positive (same rule as the end
/// of the Mot du jour: the place for the faster half, then « mieux que X % », then the days played).
struct WeeklyResult: Equatable {
    var monday: String
    var championName: String
    /// "7 jours sur 7 · 3:21 au total", when the champion's line still holds last week.
    var championLine: String?
    /// Place and players, nil when unknown (offline): the card then shows the days played.
    var rank: Int?
    var players: Int
    /// Monday to Sunday.
    var days: [Bool]

    enum Shown: Equatable { case place(Int, Int), beaten(Int), days(Int) }
    var shown: Shown {
        let played = days.filter { $0 }.count
        guard let rank, players > 0 else { return .days(played) }
        if players < 20 || rank * 2 <= players { return .place(rank, players) }
        let beaten = (players - rank) * 100 / players
        if rank * 4 <= players * 3, beaten > 0 { return .beaten(beaten) }
        return .days(played)
    }

    /// "SEMAINE DU 7 AU 13 DÉCEMBRE".
    var title: String {
        guard let start = WeeklyResult.date(monday), let end = DailySchedule.calendar.date(byAdding: .day, value: 6, to: start) else { return "VOTRE SEMAINE" }
        let f = DateFormatter(); f.locale = Locale(identifier: "fr_FR"); f.timeZone = DailySchedule.calendar.timeZone
        f.dateFormat = "d"; let first = f.string(from: start)
        f.dateFormat = "d MMMM"; let last = f.string(from: end)
        f.dateFormat = "MMMM"
        let firstFull = f.string(from: start) == f.string(from: end) ? first : first + " " + f.string(from: start)
        return "SEMAINE DU \(firstFull) AU \(last)".uppercased()
    }

    static func date(_ key: String) -> Date? {
        let p = key.split(separator: "-").compactMap { Int($0) }
        guard p.count == 3 else { return nil }
        return DailySchedule.calendar.date(from: DateComponents(year: p[0], month: p[1], day: p[2], hour: 12))
    }
    static func key(_ date: Date) -> String { DailySchedule.key(date) }
    /// The 7 keys of the week starting on `monday`.
    static func week(_ monday: String) -> [String] {
        guard let start = date(monday) else { return [] }
        return (0..<7).compactMap { DailySchedule.calendar.date(byAdding: .day, value: $0, to: start).map(key) }
    }
    static let demo = WeeklyResult(monday: "2026-12-07", championName: "Noritchou", championLine: "7 jours sur 7 · 3:21 au total",
                                   rank: 20, players: 200, days: [true, true, true, true, true, true, false])
}

extension AppState {
    /// Last week's result, when it is due on this phone (once per week, after the champion is written).
    @MainActor func weeklyResultDue(seen: String) async -> WeeklyResult? {
        let today = DailySchedule.key()
        guard let champions, let crown = champions.weekCrown(today: today), champions.weekMonday != seen else { return nil }
        let days = WeeklyResult.week(champions.weekMonday)
        guard days.count == 7, let sunday = days.last else { return nil }
        let played = days.map { day in progress.attempts.contains { $0.mode == .daily && $0.dailyKey == day } }
        guard played.contains(true) else { return nil }
        var result = WeeklyResult(monday: champions.weekMonday, championName: crown.name, championLine: nil, rank: nil, players: 0, days: played)
        if let cloud {
            if let top = try? await cloud.weekPlayers(day: sunday, limit: 1).first, top.uid == crown.uid, let week = top.thisWeek(on: sunday) {
                result.championLine = "\(week.played) jour\(week.played > 1 ? "s" : "") sur 7 · \(Format.clock(week.timeMs)) au total"
            }
            if let entry = official, let place = try? await cloud.weekRank(entry, day: sunday) {
                result.rank = place.rank; result.players = place.players
            }
        }
        return result
    }
}

/// Attached once to the main shell: shows the weekly result when due, or on the admin's preview (Profil).
struct WeeklyResultPresenter: ViewModifier {
    @Environment(AppState.self) private var state
    @AppStorage("cnsnn.weekResult.seen") private var seen = ""
    @State private var result: WeeklyResult?
    var playDaily: () -> Void
    func body(content: Content) -> some View {
        content
            .overlay {
                if let result {
                    WeeklyResultView(result: result, play: { close(); playDaily() }, close: close)
                        .transition(.opacity)
                }
            }
            .animation(.easeInOut(duration: 0.45), value: result)
            .task(id: state.champions?.weekMonday ?? "") {
                guard !RuntimeFlags.isTesting, result == nil else { return }
                try? await Task.sleep(for: .seconds(0.6))
                if let due = await state.weeklyResultDue(seen: seen) { seen = due.monday; result = due }
            }
            .onChange(of: state.weeklyResultPreview) { _, _ in
                Task { result = await state.weeklyResultDue(seen: "") ?? .demo }
            }
    }
    private func close() { result = nil }
}

struct WeeklyResultView: View {
    let result: WeeklyResult
    var play: () -> Void
    var close: () -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// When the sound starts being heard: every motion below is a function of the time since then (Yasin 14 Dec:
    /// "animé comme du motion design", every note tied to an element). Mockup cd956b2f "Maquettes retours build 57".
    @State private var start: Date?

    /// The sound's notes (badge.m4a, measured): the mockup's times, shifted so the hit falls on DailyBadgeRevealView.hit.
    private static let shift = DailyBadgeRevealView.hit - 2.15
    private static func at(_ second: Double) -> Double { second + shift }

    var body: some View {
        ZStack {
            Rectangle().fill(.ultraThinMaterial).overlay(Color(red: 0.03, green: 0.03, blue: 0.06).opacity(0.9)).ignoresSafeArea()
                .onTapGesture(perform: close)
            TimelineView(.animation(paused: start == nil || reduceMotion)) { context in
                let t = reduceMotion ? 99 : start.map { context.date.timeIntervalSince($0) } ?? -1
                content(t)
            }
            .readableWidth()
            .contentShape(Rectangle())
            .onTapGesture(perform: close)
        }
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isModal)
        .task { await run() }
    }

    // MARK: easing
    private func part(_ t: Double, _ from: Double, _ duration: Double) -> Double { min(1, max(0, (t - Self.at(from)) / duration)) }
    private func out(_ x: Double) -> Double { 1 - pow(1 - x, 3) }
    private func outExpo(_ x: Double) -> Double { x >= 1 ? 1 : 1 - pow(2, -10 * x) }
    private func inOut(_ x: Double) -> Double { x < 0.5 ? 4 * x * x * x : 1 - pow(-2 * x + 2, 3) / 2 }
    private func pop(_ x: Double) -> Double { x <= 0 ? 0 : (x < 0.6 ? out(x / 0.6) * 1.6 : 1.6 - 0.6 * inOut((x - 0.6) / 0.4)) }
    private func mix(_ a: Double, _ b: Double, _ k: Double) -> Double { a + (b - a) * k }

    @ViewBuilder private func content(_ t: Double) -> some View {
        // 0.05: the whoosh, the week's title slides in
        let title = out(part(t, 0.05, 0.8))
        // 0.5 -> 1.35: the crown draws itself in one stroke on the 8 notes; dots pop on their notes; base line at 1.17
        let draw = inOut(part(t, 0.5, 0.85))
        let dots = [0.62, 0.80, 1.01].map { pop(part(t, $0, 0.35)) }
        let base = out(part(t, 1.17, 0.3))
        // one continuous crown motion: still while drawn, grows and lifts on the rising notes, settles from the hit
        let rise = pow(part(t, 1.45, 0.7), 2.2)
        let settle = outExpo(part(t, 2.15, 0.7))
        let crownY = mix(mix(-10, -24, rise), -10, settle)
        let crownScale = mix(mix(0.9, 1.18, rise), 1, settle)
        let glow = mix(mix(0, 14, rise), 6, settle)
        // the hit: halo, two rings, sparks, kicker, the name revealed left to right
        let halo = out(part(t, 2.15, 0.9))
        let ring1 = out(part(t, 2.15, 1.0)), ring2 = out(part(t, 2.40, 1.0))
        let burst = out(part(t, 2.15, 1.0))
        let kicker = out(part(t, 2.15, 0.7))
        let name = out(part(t, 2.18, 0.9))
        // 2.8: your week rises; the place counts from 2.95; checks pop from 3.3; 4.6: the button
        let week = out(part(t, 2.8, 0.7))
        let count = 1 - pow(1 - part(t, 2.95, 1.1), 3)
        let button = out(part(t, 4.6, 0.6))
        VStack(spacing: 0) {
            Text(result.title).scaledFont(12, .bold).tracking(1.4).foregroundStyle(Palette.secondary).padding(.top, 40)
                .opacity(title).offset(y: 14 * (1 - title)).blur(radius: 6 * (1 - title))
            ZStack {
                Circle().fill(Palette.accent.opacity(0.12)).frame(width: 170, height: 170).scaleEffect(0.3 + 0.7 * halo).opacity(halo)
                ForEach([ring1, ring2].indices, id: \.self) { i in
                    let k = i == 0 ? ring1 : ring2
                    Circle().strokeBorder(Palette.accent, lineWidth: 2).frame(width: 170, height: 170)
                        .scaleEffect(0.35 + 0.9 * k).opacity(k > 0 && k < 1 ? (i == 0 ? 0.9 : 0.7) * (1 - k) : 0)
                }
                ForEach(0..<14, id: \.self) { index in
                    let angle = Double(index) / 14 * 2 * .pi
                    let reach: CGFloat = index.isMultiple(of: 2) ? 124 : 92
                    Circle().fill(index.isMultiple(of: 3) ? Color.white : Palette.accent)
                        .frame(width: index.isMultiple(of: 2) ? 7 : 5, height: index.isMultiple(of: 2) ? 7 : 5)
                        .scaleEffect(1 - 0.6 * burst)
                        .offset(x: cos(angle) * reach * burst, y: sin(angle) * reach * burst - 8)
                        .opacity(burst > 0 && burst < 1 ? 1 - burst : 0)
                }
                CrownPicto(size: 76, draw: draw, dots: dots, base: base)
                    .scaleEffect(crownScale)
                    .offset(y: crownY)
                    .shadow(color: Palette.accent.opacity(glow / 14 * 0.8), radius: glow)
                    .opacity(t < Self.at(0.5) ? 0 : 1)
            }
            .frame(height: 150).padding(.top, 14)
            Text("CHAMPION DE LA SEMAINE").scaledFont(12, .bold).tracking(mix(6, 1.2, kicker)).foregroundStyle(Palette.accent)
                .opacity(kicker).lineLimit(1).minimumScaleFactor(0.7)
            // The app's word style (the Mot du jour card): serif, only the vowels in gold (Yasin 14 Dec).
            HighlightedWord(word: result.championName.uppercased(), font: Typo.serif(44))
                .lineLimit(1).minimumScaleFactor(0.5)
                .padding(.horizontal, 24).padding(.top, 4)
                .mask {
                    LinearGradient(stops: [.init(color: .black, location: max(0, name * 1.3 - 0.3)),
                                           .init(color: .clear, location: min(1, max(0.001, name * 1.3)))],
                                   startPoint: .leading, endPoint: .trailing)
                }
                .offset(y: 18 * (1 - name)).blur(radius: 8 * (1 - name))
                .shadow(color: Palette.accent.opacity(0.35 * halo), radius: 14)
                .accessibilityLabel(result.championName)
            if let line = result.championLine {
                Text(line).scaledFont(14).foregroundStyle(Palette.secondary).padding(.top, 4).opacity(name)
            }
            yourWeek(t, counted: count).padding(.horizontal, 22).padding(.top, 30)
                .opacity(week).offset(y: 30 * (1 - week)).scaleEffect(0.97 + 0.03 * week)
            Spacer()
            VStack(spacing: 10) {
                Button { Haptics.selection(); play() } label: { Text("Jouer le mot du jour") }
                    .buttonStyle(PrimaryPillStyle())
                Text("Appuyez pour continuer").scaledFont(13).foregroundStyle(Palette.tertiary)
            }
            .padding(.horizontal, 22).padding(.bottom, 24)
            .opacity(button).offset(y: 16 * (1 - button))
            .allowsHitTesting(button > 0.5)
        }
    }

    @ViewBuilder private func yourWeek(_ t: Double, counted k: Double) -> some View {
        let shownValue: Int = {
            switch result.shown {
            case .place(let rank, let players): Int((Double(players) + (Double(rank) - Double(players)) * k).rounded())
            case .beaten(let beaten): Int((Double(beaten) * k).rounded())
            case .days: 0
            }
        }()
        VStack(spacing: 6) {
            Text("VOTRE SEMAINE").scaledFont(12, .bold).tracking(1.2).foregroundStyle(Palette.secondary)
            switch result.shown {
            case .place(_, let players):
                Text(Format.ordinal(max(1, shownValue))).font(Typo.serif(56)).foregroundStyle(Palette.accent).monospacedDigit()
                Text("sur \(players) joueurs").scaledFont(15).foregroundStyle(Palette.secondary)
                Text("Bravo !").scaledFont(16, .bold).padding(.top, 4)
            case .beaten:
                Text("Mieux que").font(Typo.serif(26))
                Text("\(shownValue) %").font(Typo.serif(56)).foregroundStyle(Palette.accent).monospacedDigit()
                Text("des joueurs cette semaine").scaledFont(15).foregroundStyle(Palette.secondary)
                Text("Bien joué !").scaledFont(16, .bold).padding(.top, 4)
            case .days(let played):
                Text("\(played) jour\(played > 1 ? "s" : "")").font(Typo.serif(56)).foregroundStyle(Palette.accent)
                Text("joué\(played > 1 ? "s" : "") cette semaine").scaledFont(15).foregroundStyle(Palette.secondary)
                Text("Bien joué, à vous de jouer cette semaine !").scaledFont(16, .bold).multilineTextAlignment(.center).padding(.top, 4)
            }
            HStack(spacing: 8) {
                ForEach(Array(["L", "M", "M", "J", "V", "S", "D"].enumerated()), id: \.offset) { index, letter in
                    // each day played pops into mint with its check, one after the other from 3.3 s
                    let k = result.days[index] ? part(t, 3.3 + Double(index) * 0.09, 0.45) : 0
                    let scale = k < 0.5 ? 1 + 0.15 * out(k / 0.5) : 1.15 - 0.15 * inOut((k - 0.5) / 0.5)
                    VStack(spacing: 6) {
                        RoundedRectangle(cornerRadius: 9, style: .continuous)
                            .fill(Color.white.opacity(0.1))
                            .overlay(RoundedRectangle(cornerRadius: 9, style: .continuous).fill(Palette.mint).opacity(min(1, k * 2)))
                            .frame(width: 32, height: 32)
                            .overlay {
                                Image(systemName: "checkmark").font(.system(size: 15, weight: .heavy))
                                    .foregroundStyle(Palette.ink).opacity(min(1, k * 2)).scaleEffect(0.3 + 0.7 * out(min(1, k * 2)))
                            }
                            .scaleEffect(scale)
                        Text(letter).scaledFont(11).foregroundStyle(Palette.tertiary)
                    }
                }
            }
            .padding(.top, 12)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("\(result.days.filter { $0 }.count) jours joués sur 7")
        }
        .frame(maxWidth: .infinity).padding(.vertical, 22).padding(.horizontal, 16)
        .background(RoundedRectangle(cornerRadius: 26, style: .continuous).fill(Color.white.opacity(0.06))
            .overlay(RoundedRectangle(cornerRadius: 26, style: .continuous).strokeBorder(Color.white.opacity(0.12))))
    }

    /// Starts the sound and the clock, then only the haptics, on the same notes as the motions.
    private func run() async {
        guard !reduceMotion else { return }
        let heard = BadgeSound.play()
        let lead = (heard - ContinuousClock.now).components
        start = Date().addingTimeInterval(Double(lead.seconds) + Double(lead.attoseconds) / 1e18)
        func wait(_ second: Double) async {
            try? await Task.sleep(until: heard + .milliseconds(Int(Self.at(second) * 1000)), clock: .continuous)
        }
        await wait(2.15); Haptics.burst()
        for index in 0..<7 where result.days[index] {
            await wait(3.3 + Double(index) * 0.09); Haptics.key()
        }
        if case .days = result.shown { return }
        await wait(4.05); Haptics.success()
    }
}

/// The crown in the app's picto style (thin rounded strokes, gold detail), as the pictos of the tab bar.
struct CrownPicto: View {
    var size: CGFloat = 32
    /// How much of the crown's outline, its three dots (a pop can go above 1) and its gold base are drawn: the
    /// weekly result draws it on the sound's notes; everywhere else it is whole.
    var draw: CGFloat = 1
    var dots: [Double] = [1, 1, 1]
    var base: CGFloat = 1
    var body: some View {
        Canvas { context, canvas in
            let k = canvas.width / 32
            func path(_ p: [CGFloat], closed: Bool) -> Path {
                var path = Path()
                path.move(to: CGPoint(x: p[0] * k, y: p[1] * k))
                var i = 2
                while i + 1 < p.count { path.addLine(to: CGPoint(x: p[i] * k, y: p[i + 1] * k)); i += 2 }
                if closed { path.closeSubpath() }
                return path
            }
            let style = StrokeStyle(lineWidth: 2.4 * k, lineCap: .round, lineJoin: .round)
            if draw > 0 {
                context.stroke(path([5, 23, 3.5, 9.5, 10.5, 15, 16, 6, 21.5, 15, 28.5, 9.5, 27, 23], closed: true).trimmedPath(from: 0, to: min(1, draw)),
                               with: .color(Palette.foreground), style: style)
            }
            if base > 0 {
                context.stroke(path([6, 27.5, 26, 27.5], closed: false).trimmedPath(from: 0, to: min(1, base)), with: .color(Palette.accent), style: style)
            }
            for (index, point) in [CGPoint(x: 3.5, y: 9.5), CGPoint(x: 16, y: 6), CGPoint(x: 28.5, y: 9.5)].enumerated() {
                let r = 1.6 * CGFloat(index < dots.count ? dots[index] : 1)
                guard r > 0 else { continue }
                context.fill(Path(ellipseIn: CGRect(x: (point.x - r) * k, y: (point.y - r) * k, width: 2 * r * k, height: 2 * r * k)), with: .color(Palette.accent))
            }
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}
