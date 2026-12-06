import Foundation
import CNSNNCore

/// Défi du jour (1.7): the day's three steps (Mot du jour, Grille, Phrase), kept in the progress and,
/// once finished, on the day's Grille and Phrase rankings.
extension AppState {
    var defiToday: String { DailySchedule.key() }
    func defiResult(_ kind: DefiKind, day: String? = nil) -> DefiResult? {
        let d = progress.defi?[day ?? defiToday]
        return kind == .grid ? d?.grid : d?.phrase
    }
    var defiCompleted: Int { DefiProgress.completedDays(progress) }

    /// A finished Grille or Phrase: saved at once (the first finish of the day stays), then sent to the ranking.
    func recordDefi(_ kind: DefiKind, day: String? = nil, timeMs: Int, hints: Int) {
        let day = day ?? defiToday
        guard defiResult(kind, day: day) == nil else { return }
        var entry = progress.defi?[day] ?? DefiDay()
        let result = DefiResult(timeMs: min(timeMs, DefiSchedule.maxMs), hints: hints)
        if kind == .grid { entry.grid = result } else { entry.phrase = result }
        var all = progress.defi ?? [:]
        all[day] = entry
        progress.defi = all
        persist()
        Task { await publishDefi(kind, day: day, result: result) }
    }

    private func publishDefi(_ kind: DefiKind, day: String, result: DefiResult) async {
        guard let cloud, let uid, !isSuspended else { return }
        let name = progress.username.isEmpty ? "Joueur" : progress.username
        do {
            try await cloud.publishDefi(kind, uid: uid, username: name, day: day, timeMs: result.timeMs, hints: result.hints ?? 0)
            rankings.readAt[kind.rawValue + "-" + day] = nil
            await refreshDefiPlace(kind, day: day, force: true)
        } catch { note(error) }
    }

    /// "12e / 55 joueurs" for a finished Grille or Phrase: two counts, kept like the other rankings.
    func refreshDefiPlace(_ kind: DefiKind, day: String? = nil, force: Bool = false) async {
        let day = day ?? defiToday
        guard let cloud, uid != nil, let result = defiResult(kind, day: day) else { return }
        let key = "place-" + kind.rawValue + "-" + day
        guard rankingIsStale(key, force: force) else { return }
        do {
            if let place = try await cloud.defiPlace(kind, day: day, timeMs: result.timeMs) {
                rankings.defiPlace[kind.rawValue + "-" + day] = place
            }
            rankings.readAt[key] = Date()
        } catch { note(error) }
    }
    func defiPlace(_ kind: DefiKind, day: String? = nil) -> (rank: Int, players: Int)? {
        // Screen test only (testDefiCelebration): a place to count up without a server.
        if RuntimeFlags.isTesting, ProcessInfo.processInfo.arguments.contains("--defi-celebrate") { return (12, 55) }
        return rankings.defiPlace[kind.rawValue + "-" + (day ?? defiToday)]
    }
    /// "12e / 55 joueurs".
    static func placeText(_ place: (rank: Int?, players: Int)?) -> String? {
        guard let place, let rank = place.rank else { return nil }
        return Format.ordinal(rank) + " / " + Format.number(place.players) + (place.players > 1 ? " joueurs" : " joueur")
    }
}
