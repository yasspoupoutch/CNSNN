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
                    Text(loading ? "Chargement…" : (failed ? (state.isServerFull ? "Classement en pause jusqu’à " + CloudError.quotaResetText() + "." : "Classement indisponible hors connexion.") : emptyText))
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
                    Text(row.name).scaledFont(15, mine ? .bold : .medium).lineLimit(1)
                    if let badge = state.champions?.badge(row.id) { TappableBadge(badge: badge.badge, sparkle: badge.sparkle, size: 20) }
                    // The Sprint record holder.
                    if row.crown {
                        Image(systemName: "crown.fill").scaledFont(12).foregroundStyle(Palette.accent).accessibilityLabel("détient le record")
                    }
                    if mine { Text("vous").scaledFont(11, .semibold).foregroundStyle(Palette.secondary) }
                }
                if let detail = row.detail {
                    Text(detail).scaledFont(12).foregroundStyle(Palette.tertiary).lineLimit(1)
                }
            }
            Spacer(minLength: 8)
            Text(row.value).scaledFont(15, .semibold).monospacedDigit()
        }
        .padding(.horizontal, 16).frame(minHeight: 52)
        .background(mine ? Palette.fill1 : .clear)
        .contentShape(Rectangle())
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
                Text(Self.words(mine.record.best)).scaledFont(15, .semibold).monospacedDigit()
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
        case .today: today.map { Row(id: $0.uid, name: names[$0.uid] ?? $0.username, value: Format.clock($0.revealed ? $0.timeMs : $0.scoreMs),
                                     detail: $0.revealed ? "mot révélé" : Mistakes.text($0.wrongAnswers) + HintCost.detail(usedHint: $0.usedHint, usedVowels: $0.usedVowels, letters: $0.usedLetters),
                                     avatar: $0.avatar, sign: $0.sign) }
        case .grid, .phrase:
            (state.rankings.defiTop[defiKey] ?? []).map { Row(id: $0.uid, name: names[$0.uid] ?? $0.username, value: Format.clock($0.timeMs),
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

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            FriendCodeCards { Task { await refresh(force: true) } }
            if let message { Text(message).scaledFont(13).foregroundStyle(Palette.secondary).padding(.horizontal, 4) }
            board
        }
        .task(id: (state.uid ?? "") + "-" + String(refreshToken) + "-" + String(state.rankingsVersion)) { await refresh() }
    }

    @ViewBuilder private var board: some View {
        VStack(spacing: 0) {
            if rows.count <= 1 {
                HStack {
                    if loading { ProgressView().tint(Palette.secondary) }
                    Text(loading ? "Chargement…" : (failed ? (state.isServerFull ? "Classement en pause jusqu’à " + CloudError.quotaResetText() + "." : "Classement indisponible hors connexion.") : "Ajoutez un ami avec son code pour comparer vos temps chaque jour."))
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
                                .scaledFont(12).foregroundStyle(Palette.tertiary).lineLimit(1)
                            // Friend challenges: "2 victoires · 1 défaite" against this friend.
                            if !mine, let tally = state.challengeTally(friend: row.uid).label {
                                Text(tally).scaledFont(12, .medium).foregroundStyle(Palette.duelSoft).lineLimit(1)
                            }
                        }
                        Spacer(minLength: 8)
                        Text(todayText(row)).scaledFont(15, .semibold).monospacedDigit()
                            .foregroundStyle(row.today?.correct == true ? Palette.foreground : Palette.tertiary)
                    }
                    .padding(.horizontal, 16).frame(minHeight: 58)
                    .background(mine ? Palette.fill1 : .clear)
                    .contentShape(Rectangle())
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
        return today.correct ? Format.clock(row.todayScoreMs ?? today.timeMs) : "raté"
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
