import Foundation
import Observation
import CNSNNCore

/// One Sprint, Survie or Double sens game on screen. The rules live in CNSNNCore; this class adds the
/// clock, the saving after every move and the personal records at the end.
///
/// Leaving and coming back:
/// - Sprint: the clock never stops (ContinuousClock keeps running while the iPhone sleeps). A Sprint
///   whose app is closed is over and counts as it stood at the next launch.
/// - Survie: no clock. The game is saved after every word and picks up where it was.
/// - Double sens: the clock keeps running, in the background too; a closed game picks up where it was,
///   the time away included.
@MainActor @Observable final class ModeSession {
    let mode: PlayMode
    var sprint: SprintGame?
    var survival: SurvivalGame?
    var duo: DuoGame?
    var answer = ""
    /// The last answer was wrong: it stays on screen in red, so a typo is fixed without retyping it all.
    var answerWrong = false
    /// The caret in the answer (TypedAnswer.cursor): nil at the end.
    var cursor: Int?
    /// Bumped on each event, so the screen can shake, glow or animate a heart.
    var mistakeTick = 0
    var successTick = 0
    var lifeLostTick = 0
    var lifeGainedTick = 0
    /// "+60 · ×3" after a right Sprint answer.
    var gain: String?
    /// The answer of the word just passed, shown for a moment (Sprint and Survie).
    var passed: String?
    var passedTick = 0
    /// The Sprint word just found, for the word that flies up from the answer line.
    var foundWord: String?
    /// Sprint: the Sprint clock (ms) at each word found, and the same for the record game on this
    /// phone (the ghost that runs along the bar).
    private(set) var foundTimes: [Int] = []
    private(set) var ghost: [Int] = []
    /// The game picked up from a save.
    var resumed = false
    /// Results screen, with the records the game beat and the ones before it.
    var over = false
    var beaten: Set<String> = []
    var previous = ModeRecords()
    private var start = ContinuousClock.now
    private var baseMs = 0
    private var recorded = false
    /// Sprint: the score already sent to the ranking during this game (when the app left the screen).
    private var publishedFound = 0

    init(mode: PlayMode) { self.mode = mode }

    var elapsedMs: Int {
        let duration = start.duration(to: .now)
        return baseMs + Int(duration.components.seconds * 1000 + duration.components.attoseconds / 1_000_000_000_000_000)
    }
    var finished: Bool { sprint?.finished ?? survival?.finished ?? duo?.finished ?? false }

    /// Picks up the saved game of this mode, or starts a new one.
    func begin(state: AppState) {
        answer = ""; answerWrong = false; gain = nil; passed = nil; over = false; beaten = []; recorded = false; publishedFound = 0
        previous = state.progress.records(mode)
        foundWord = nil; foundTimes = []
        ghost = mode == .sprint ? SprintGhost.timeline(best: previous.best(ModeStat.words)) : []
        if mode != .sprint, let run = ModeRunStore.load(mode), !run.finished {
            sprint = nil; survival = run.survival; duo = run.duo
            baseMs = run.resumedElapsedMs; start = .now; resumed = true
            return
        }
        resumed = false
        let seed = Self.seed ?? ModeRandom.seed()
        // Cards: this phone's and the account's (seen on another phone); duos: this phone's.
        let recent = mode == .duo ? ModeRunStore.recent(mode) : SeenCards.combine(state.progress.seenCards ?? [], ModeRunStore.recent(mode))
        sprint = mode == .sprint ? SprintGame(seed: seed, recent: recent, language: state.language) : nil
        survival = mode == .survival ? SurvivalGame(seed: seed, recent: recent, language: state.language) : nil
        duo = mode == .duo ? DuoGame(seed: seed, recent: recent, language: state.language) : nil
        baseMs = 0; start = .now
        if mode == .sprint { state.startSprintRun() }
        save()
    }

    /// Fixed seed for the interface tests (`--mode-seed=42`), so they know the words.
    static var seed: UInt64? {
        ProcessInfo.processInfo.arguments.first { $0.hasPrefix("--mode-seed=") }.flatMap { UInt64($0.dropFirst("--mode-seed=".count)) }
    }

    // MARK: Typing

    func press(_ letter: String) {
        guard !finished else { return }
        edit { $0.insert(letter) }
    }
    func delete() { edit { $0.deleteBackward() } }
    /// Long press on ⌫.
    func clear() { edit { $0 = TypedAnswer(text: "") } }
    /// A slide on the space bar.
    func moveCursor(by steps: Int) { edit { $0.move(by: steps) } }
    /// A touch on the answer.
    func placeCursor(_ index: Int) { edit { $0.place(index) } }
    private func edit(_ change: (inout TypedAnswer) -> Void) {
        var typed = TypedAnswer(text: answer, cursor: cursor)
        change(&typed)
        answer = typed.text; cursor = typed.cursor; answerWrong = false
    }

    func submit(state: AppState) {
        guard !finished, !WordEngine.normalize(answer).isEmpty else { mistakeTick += 1; return }
        let text = answer, now = elapsedMs
        switch mode {
        case .sprint:
            let word = sprint?.card?.wordFull
            switch sprint?.answer(text, elapsed: now) {
            case .right?:
                answer = ""; answerWrong = false; foundWord = word; successTick += 1; gain = "+1"; Haptics.success()
                if let sprint {
                    foundTimes.append(SprintGame.durationMs - sprint.remainingMs(elapsed: now))
                    SprintSound.note(sprint.streak)
                    if sprint.streak == 5 || sprint.streak == 8 { SprintSound.chord(sprint.streak) }
                    let best = previous.best(ModeStat.words)
                    if best > 0, sprint.found == best + 1 { SprintSound.record() }
                }
            case .wrong?: wrong(); SprintSound.miss()
            default: break
            }
        case .survival:
            switch survival?.answer(text) {
            case .right(let gained)?:
                answer = ""; answerWrong = false; successTick += 1; Haptics.success()
                if gained { lifeGainedTick += 1 }
            case .wrong?: wrong(); lifeLostTick += 1; Haptics.failure()
            default: break
            }
        case .duo:
            switch duo?.answer(text, elapsed: now) {
            case .first?, .second?: answer = ""; answerWrong = false; successTick += 1; Haptics.success()
            case .already?: answer = ""; answerWrong = false
            case .wrong?: wrong()
            default: break
            }
        }
        afterMove(state: state)
    }
    private func wrong() {
        answerWrong = true; mistakeTick += 1; Haptics.retry()
    }

    /// Sprint: next word for 5 seconds. Survie: next word for one life. Double sens: gives up the round.
    func skip(state: AppState) {
        guard !finished else { return }
        answer = ""; answerWrong = false
        if let word = sprint?.card?.wordFull ?? survival?.card?.wordFull { passed = word; passedTick += 1 }
        switch mode {
        case .sprint: sprint?.skip(elapsed: elapsedMs); gain = nil
        case .survival: survival?.skip(); lifeLostTick += 1; Haptics.failure()
        case .duo: duo?.skip(elapsed: elapsedMs)
        }
        afterMove(state: state)
    }

    /// Double sens: on to the next round once the words are shown.
    func nextRound(state: AppState) {
        if finished { over = true; return }
        duo?.next(elapsed: elapsedMs)
        save()
    }

    /// Sprint: ends the game when the time is up (called by the screen's clock and on return).
    func tick(state: AppState) {
        guard mode == .sprint, sprint?.tick(elapsed: elapsedMs) == true else { return }
        Haptics.failure()
        afterMove(state: state)
    }

    /// Sprint: the app leaves the screen. Its clock keeps running and it may be closed while away, so the
    /// score so far goes on the ranking now, while the game is still recent enough for the server
    /// (otherwise a game ended in the background kept its record on the phone only).
    func leaveApp(state: AppState) {
        guard mode == .sprint, let sprint, !sprint.finished, sprint.found > publishedFound else { return }
        publishedFound = sprint.found
        state.publishSprint(found: sprint.found)
    }

    /// Ends the game now and counts it: a Sprint with its score so far, a Survie run as it stands, a
    /// Double sens game with its unplayed rounds lost.
    func quit(state: AppState) {
        guard !finished else { return }
        switch mode {
        case .sprint: sprint?.stop()
        case .survival: survival?.abandon()
        case .duo: duo?.abandon(elapsed: elapsedMs)
        }
        afterMove(state: state)
        over = true
    }

    private func afterMove(state: AppState) {
        if finished { finish(state: state) } else { save() }
    }

    private func save() {
        guard !finished else { return }
        ModeRunStore.save(ModeRun(mode: mode, sprint: sprint, survival: survival, duo: duo, elapsedMs: elapsedMs, savedAt: Date()))
    }

    private func finish(state: AppState) {
        guard !recorded else { return }
        recorded = true
        ModeRunStore.clear(mode)
        let now = elapsedMs
        switch mode {
        case .sprint:
            guard let sprint else { return }
            beaten = state.recordMode(.sprint, best: sprint.records.best, add: sprint.records.add, seen: sprint.used)
            if sprint.found > previous.best(ModeStat.words) { SprintGhost.save(foundTimes) }
            if sprint.found > publishedFound { state.publishSprint(found: sprint.found) }
        case .survival:
            guard let survival else { return }
            beaten = state.recordMode(.survival, best: survival.records.best, add: survival.records.add, seen: survival.used)
        case .duo:
            guard let duo else { return }
            let records = duo.records(elapsed: now)
            beaten = state.recordMode(.duo, best: records.best, add: records.add)
            ModeRunStore.remember(duo.duos.map(\.id), mode: .duo)
        }
        // The last Double sens round first shows its words; "Voir le résultat" opens the results.
        over = mode != .duo || duo?.roundComplete != true
    }

    /// Sprint: how many words the record game had found at this point of the clock.
    func ghostCount(elapsed: Int) -> Int? {
        guard let sprint, !ghost.isEmpty else { return nil }
        let clock = SprintGame.durationMs - sprint.remainingMs(elapsed: elapsed)
        return ghost.filter { $0 <= clock }.count
    }

    /// A record beaten that existed before this game (the first game only sets them).
    func improved(_ key: String) -> Bool { beaten.contains(key) && previous.best(key) > 0 }
}

/// The record game of this phone, word by word: the Sprint clock (ms) at each word found. When the
/// record was set elsewhere (another phone, an older version), the ghost runs at the record's even pace.
enum SprintGhost {
    private static let key = "sprint.ghost"
    static func timeline(best: Int) -> [Int] {
        guard best > 0 else { return [] }
        let saved = UserDefaults.standard.array(forKey: key) as? [Int] ?? []
        if saved.count == best { return saved }
        return (1...best).map { Int(Double($0) * Double(SprintGame.durationMs) / (Double(best) + 0.5)) }
    }
    static func save(_ times: [Int]) { UserDefaults.standard.set(times, forKey: key) }
}
