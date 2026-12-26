import Foundation
import Observation
import FirebaseFirestore
import CNSNNCore

/// A live duel on screen: looking for a random opponent, or waiting for a friend with a link, then the
/// 3-2-1, the words (5, or those of a minute), the result with its Éclairs, and the rematch. The duel's
/// document is listened to the whole time (one read per change), so each player sees the other move
/// forward and their emotes. Times are the server's (Core/LiveDuel.swift).
@MainActor @Observable final class LiveDuelSession {
    enum Start: Equatable {
        /// A random opponent: from the waiting line.
        case random
        /// A link to send to a friend: 5 words, or one minute.
        case link(DuelMode)
        /// A friend's duel, from its code.
        case join(String)
        /// Yoyo, when nobody else is there: on this phone alone (YoyoBot).
        case yoyo
    }
    enum Phase: Equatable {
        case connecting
        /// Looking for a random opponent; since when (this phone's clock).
        case searching(Date)
        /// Nobody was looking at the same time.
        case nobody
        /// The link is ready: waiting for the friend.
        case waiting
        /// The duel itself: its state says countdown, playing, finished or over.
        case live
        case failed(String)
    }
    /// The rematch, on the result of the last duel.
    enum Rematch: Equatable {
        case none
        /// I asked: the other player has `LiveDuelRules.rematchMs` to accept.
        case asked(LiveDuel)
        /// The other player asks.
        case offered(LiveDuel)
        /// Nobody answered (or they had left): a 48-hour challenge instead.
        case missed
        var duel: LiveDuel? { switch self { case .asked(let duel), .offered(let duel): duel; default: nil } }
    }

    let start: Start
    var phase: Phase = .connecting
    var duel: LiveDuel?
    var game: ChallengeGame?
    var clock = ServerClock()
    var answer = ""
    var answerWrong = false
    var cursor: Int?
    var mistakeTick = 0
    var successTick = 0
    var passed: String?
    var passedTick = 0
    private(set) var rematch: Rematch = .none
    /// The rematch button is waiting for the server.
    private(set) var rematchBusy = false
    var notice: String?
    /// The last emote of each player, and when this phone showed it.
    private(set) var myEmote: DuelEmote?
    private(set) var myEmoteAt: Date?
    private(set) var theirEmote: DuelEmote?
    private(set) var theirEmoteAt: Date?
    /// Goes up when the opponent finds a word; when.
    private(set) var scoredTick = 0
    private(set) var scoredAt: Date?
    private var duelListener: ListenerRegistration?
    private var againListener: ListenerRegistration?
    private var againId: String?
    private var settledId: String?
    private var chronoSent = false
    private var queueListener: ListenerRegistration?
    private var searchTask: Task<Void, Never>?
    private var counted = false
    private var yoyoTask: Task<Void, Never>?
    private var yoyoLevel: YoyoBot.Level?

    init(start: Start) { self.start = start }

    /// Against Yoyo: nothing sent, no Éclairs.
    var againstYoyo: Bool { start == .yoyo }

    var mode: DuelMode { duel?.mode ?? { if case .link(let mode) = start { return mode }; return .words }() }

    /// The server's time now, as well as this phone can tell.
    var nowMs: Int { clock.now(localMs: Int(Date().timeIntervalSince1970 * 1000)) }
    func state(uid: String?) -> LiveDuel.State? {
        guard let duel, let uid else { return nil }
        return duel.state(for: uid, now: nowMs)
    }
    /// My time so far: since the start, plus 20 s per word passed.
    var elapsedMs: Int {
        guard let start = duel?.startMs else { return 0 }
        return max(0, nowMs - start)
    }

    func begin(state: AppState) async {
        // Pictures only (offline): the invented duel plays on its own.
        if ScreenshotDemo.duelActive { demo(state: state); return }
        if againstYoyo {
            if let uid = state.uid { yoyo(uid: uid, state: state) } else { phase = .failed(CloudError.offline.errorDescription ?? "") }
            return
        }
        guard let cloud = state.cloud, let uid = state.uid else { phase = .failed(CloudError.offline.errorDescription ?? ""); return }
        if state.isSuspended { phase = .failed(CloudError.suspended.errorDescription ?? ""); return }
        phase = .connecting
        do {
            switch start {
            case .link(let mode):
                let made = try await cloud.createLinkDuel(uid: uid, username: state.progress.username, cardIDs: draw(state, mode: mode), mode: mode,
                                                          bolts: state.duels.freshBolts(state: state))
                learn(made.clock, state: state)
                watch(made.duel, state: state)
            case .join(let id):
                let joined = try await cloud.joinDuel(id: id, uid: uid, username: state.progress.username, bolts: state.duels.freshBolts(state: state))
                learn(joined.clock, state: state)
                watch(joined.duel, state: state)
            case .random:
                await search(state: state)
            case .yoyo:
                break
            }
        } catch { phase = .failed(CloudError.message(error)) }
    }
    private func learn(_ learnt: ServerClock?, state: AppState) {
        guard let learnt else { return }
        clock = learnt; state.duels.clock = learnt
    }

    // MARK: Yoyo, when nobody else is there

    /// A duel against Yoyo, on this phone alone: his moments on each word are drawn before the start from his
    /// level (YoyoBot), then he moves forward on his own. Nothing is written anywhere but his level on the phone.
    private func yoyo(uid: String, state: AppState) {
        clock = ServerClock()
        let ids = draw(state)
        guard let cards = ChallengeRules.cards(ids) else { phase = .failed(CloudError.duelUpdate.errorDescription ?? ""); return }
        let level = Self.savedYoyoLevel ?? YoyoBot.firstLevel(myScoresMs: myScores(state, uid: uid))
        let plan = YoyoBot.plan(cards: cards, level: level, seed: ModeRandom.seed())
        yoyoLevel = level
        let startMs = nowMs + LiveDuelRules.countdownMs
        let id = "yoyo-\(startMs)"
        apply(LiveDuel(id: id, cardIds: ids, createdMs: nowMs, startMs: startMs, from: .init(uid: uid, name: state.progress.username),
                       to: .init(uid: YoyoBot.uid, name: YoyoBot.name)), state: state)
        yoyoTask?.cancel()
        yoyoTask = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(for: .milliseconds(200))
                guard let self, let duel = self.duel, duel.id == id, duel.result(for: uid, now: self.nowMs) == nil else { return }
                let elapsed = self.nowMs - startMs
                guard elapsed >= 0 else { continue }
                let side = plan.side(duel.to, startMs: startMs, elapsedMs: elapsed)
                if side != duel.to { var next = duel; next.to = side; self.apply(next, state: state) }
            }
        }
    }
    /// The player's 5-word times: their duels and their challenges.
    private func myScores(_ state: AppState, uid: String) -> [Int] {
        state.duels.log.filter { $0.mode == .words && !$0.mine(uid).quit }.compactMap { $0.scoreMs($0.mine(uid)) }
            + state.challenges.compactMap { $0.mine(uid).scoreMs }
    }
    /// Yoyo's level, on this phone only (nil: never played him).
    private static var savedYoyoLevel: YoyoBot.Level? {
        get { UserDefaults.standard.data(forKey: "yoyo.level").flatMap { try? JSONDecoder().decode(YoyoBot.Level.self, from: $0) } }
        set { UserDefaults.standard.set(newValue.flatMap { try? JSONEncoder().encode($0) }, forKey: "yoyo.level") }
    }
    /// The duel against Yoyo is over: his next level, and his reaction.
    private func yoyoOver(_ duel: LiveDuel, result: LiveDuel.Result, uid: String) {
        guard let level = yoyoLevel else { return }
        yoyoLevel = nil
        let me = duel.mine(uid)
        Self.savedYoyoLevel = YoyoBot.next(level, result: result, myScoreMs: me.quit ? nil : duel.scoreMs(me))
        let emote: String? = switch result { case .won: "respect"; case .lost: "mdr"; case .draw: nil }
        if !me.quit, let emote = DuelEmotes.of(emote) { theirEmote = emote; theirEmoteAt = Date() }
    }
    /// "Revanche" against Yoyo: a new duel at once, on the same screen.
    private func replayYoyo(state: AppState) {
        guard let uid = state.uid else { return }
        yoyoTask?.cancel(); yoyoTask = nil
        duel = nil; game = nil; answer = ""; answerWrong = false; cursor = nil; passed = nil; counted = false
        rematch = .none; notice = nil
        myEmote = nil; myEmoteAt = nil; theirEmote = nil; theirEmoteAt = nil; scoredAt = nil
        yoyo(uid: uid, state: state)
    }

    // MARK: Pictures (`--duel-demo`, tests only)

    /// An invented duel against Léa, played on its own: the search, the 3-2-1, both players moving
    /// forward (she passes a word and finishes first, then you), and the result. Nothing is sent.
    private func demo(state: AppState) {
        let uid = state.uid ?? ScreenshotDemo.uid
        let now = { Int(Date().timeIntervalSince1970 * 1000) }
        let me = LiveDuel.Side(uid: uid, name: state.progress.username, bolts: 42)
        if case .link(let mode) = start {
            duel = LiveDuel(id: "demo", cardIds: ChallengeRules.draw(seed: 21), createdMs: now(), from: me, to: .init(uid: "", name: ""), code: "K7M2QX", mode: mode)
            phase = .waiting
            return
        }
        if ScreenshotDemo.chronoActive { demoChrono(me, state: state); return }
        phase = .searching(Date())
        searchTask = Task { [weak self] in
            try? await Task.sleep(for: .seconds(4))
            guard let self, !Task.isCancelled else { return }
            let startMs = now() + LiveDuelRules.countdownMs
            let found = LiveDuel(id: "demo", cardIds: ChallengeRules.draw(seed: 21), createdMs: now(), startMs: startMs,
                                 from: me, to: .init(uid: "demo-lea", name: "Léa", bolts: 51))
            self.apply(found, state: state)
            try? await Task.sleep(for: .milliseconds(LiveDuelRules.countdownMs))
            // Every 0.5 s: Léa moves every 3 s (a word passed, then the finish at 15 s), and you every 4 s,
            // the next answer half typed in between.
            var lea = 0, mine = 0
            for tick in 1...40 {
                try? await Task.sleep(for: .milliseconds(500))
                guard !Task.isCancelled, var current = self.duel, var game = self.game else { return }
                let elapsed = tick * 500
                if elapsed % 3_000 == 0, lea < ChallengeRules.words {
                    lea += 1
                    current.to.done = lea
                    if lea == 2 { current.to.skips = 1 }
                    if lea == 3 { current.to.emote = "mdr"; current.to.emoteMs = startMs + elapsed }
                    if lea == ChallengeRules.words { current.to.finishedMs = startMs + elapsed }
                }
                if elapsed % 4_000 == 0, mine < ChallengeRules.words, let card = game.card {
                    mine += 1
                    game.answer(card.wordFull)
                    self.answer = ""
                    self.successTick += 1
                    current.from.done = mine
                    if mine == ChallengeRules.words { current.from.finishedMs = startMs + elapsed }
                } else if elapsed % 4_000 == 1_500, let card = game.card {
                    self.answer = String(card.wordFull.uppercased().prefix(3))
                }
                self.game = game
                self.apply(current, state: state)
                if mine == ChallengeRules.words { return }
            }
        }
    }
    /// The minute, on its own: Léa finds a word every 4 s, you every 3 s; started 40 s in, so the pictures are quick.
    private func demoChrono(_ me: LiveDuel.Side, state: AppState) {
        let startMs = Int(Date().timeIntervalSince1970 * 1000) - 40_000
        apply(LiveDuel(id: "demo", cardIds: LiveDuelRules.draw(seed: 21, mode: .chrono), createdMs: startMs, startMs: startMs, from: me,
                       to: .init(uid: "demo-lea", name: "Léa", done: 6, bolts: 51), mode: .chrono), state: state)
        for _ in 0..<7 { if let card = game?.card { game?.answer(card.wordFull) } }
        searchTask = Task { [weak self] in
            for tick in 1...42 {
                try? await Task.sleep(for: .milliseconds(500))
                guard !Task.isCancelled, let self, var current = self.duel else { return }
                let over = self.nowMs >= startMs + LiveDuelRules.chronoMs
                if tick % 6 == 0, !over, let card = self.game?.card { self.game?.answer(card.wordFull); self.successTick += 1 }
                current.from.done = self.game?.index ?? 0
                current.to.done = 6 + min(tick, 38) / 8
                if over { current.from.finishedMs = startMs + 60_000; current.to.finishedMs = startMs + 60_000 }
                self.apply(current, state: state)
                if over { return }
            }
        }
    }

    // MARK: Random opponent

    private func search(state: AppState) async {
        guard let cloud = state.cloud, let uid = state.uid else { return }
        let since = Date()
        phase = .searching(since)
        let username = state.progress.username
        let bolts: Int
        do {
            bolts = try await state.duels.freshBolts(state: state)
            if let taken = try await cloud.takeOpponent(uid: uid, username: username, cardIDs: draw(state), clock: clock, bolts: bolts, waitedMs: 0) {
                learn(taken.clock, state: state)
                watch(taken.duel, state: state)
                return
            }
            learn(try await cloud.enterDuelQueue(uid: uid, username: username, bolts: bolts), state: state)
        } catch { phase = .failed(CloudError.message(error)); return }
        queueListener = cloud.listenDuelQueue(uid: uid) { [weak self] id in
            Task { @MainActor in self?.taken(id, state: state) }
        }
        // Someone may have come in at the same moment: a new look now and then, then give up.
        searchTask = Task { [weak self] in
            while Date().timeIntervalSince(since) * 1000 < Double(LiveDuelRules.searchMs) {
                try? await Task.sleep(for: .milliseconds(LiveDuelRules.searchEveryMs))
                guard let self, self.isSearching, !Task.isCancelled else { return }
                let waitedMs = Int(Date().timeIntervalSince(since) * 1000)
                if let taken = try? await cloud.takeOpponent(uid: uid, username: username, cardIDs: self.draw(state), clock: self.clock, bolts: bolts, waitedMs: waitedMs) {
                    self.stopQueue()
                    self.learn(taken.clock, state: state)
                    self.watch(taken.duel, state: state)
                    return
                }
            }
            guard let self, self.isSearching, !Task.isCancelled else { return }
            self.queueListener?.remove(); self.queueListener = nil
            if let id = await cloud.leaveDuelQueue(uid: uid) { self.taken(id, state: state) } else { self.phase = .nobody }
        }
    }
    var isSearching: Bool { if case .searching = phase { return true }; return false }
    private func draw(_ state: AppState, mode: DuelMode = .words) -> [String] {
        LiveDuelRules.draw(seed: ModeRandom.seed(), recent: state.progress.recentCards, mode: mode)
    }

    private func taken(_ id: String, state: AppState) {
        guard duel == nil, let cloud = state.cloud else { return }
        stopQueue()
        Task {
            guard let found = try? await cloud.duel(id: id) else { phase = .failed(CloudError.offline.errorDescription ?? ""); return }
            if let uid = state.uid { _ = await cloud.leaveDuelQueue(uid: uid) }
            watch(found, state: state)
        }
    }
    private func stopQueue() {
        searchTask?.cancel(); searchTask = nil
        queueListener?.remove(); queueListener = nil
    }
    /// Looks again (after "personne pour l'instant").
    func searchAgain(state: AppState) {
        guard start == .random else { return }
        Task { await search(state: state) }
    }

    // MARK: The duel

    private func watch(_ found: LiveDuel, state: AppState) {
        apply(found, state: state)
        guard let cloud = state.cloud, duelListener == nil else { return }
        let id = found.id
        duelListener = cloud.listenDuel(id: id) { [weak self] fresh in
            Task { @MainActor in
                // After a rematch, a late word about the duel before it.
                guard let self, self.duel?.id == id else { return }
                if let fresh { self.apply(fresh, state: state) }
                else if self.duel?.isOpen == true { self.phase = .failed(CloudError.duelGone.errorDescription ?? "") }
            }
        }
    }
    private func apply(_ fresh: LiveDuel, state: AppState) {
        let before = duel
        duel = fresh
        if fresh.isOpen { phase = .waiting; return }
        if game == nil {
            guard let cards = ChallengeRules.cards(fresh.cardIds, count: LiveDuelRules.words(fresh.mode)) else {
                // Words from another app version: no game to show. Leave (the other one wins) and say why.
                leave(state: state)
                phase = .failed(CloudError.duelUpdate.errorDescription ?? "")
                return
            }
            // Someone was found (or the friend arrived): a little chime before the 3-2-1.
            if fresh.startMs.map({ nowMs < $0 }) ?? true { DuelSound.found() }
            game = ChallengeGame(cards: cards)
            if !counted { counted = true; if !againstYoyo { state.noteLiveDuelPlayed() } }
        }
        phase = .live
        guard let uid = myUID, let before, before.id == fresh.id else { return }
        let was = before.theirs(uid), other = fresh.theirs(uid)
        if other.found > was.found { scoredTick += 1; scoredAt = Date() }
        // The first snapshot only tells what was already there: an emote shows when it changes.
        if other.emoteMs != nil, other.emoteMs != was.emoteMs, let emote = DuelEmotes.of(other.emote) { theirEmote = emote; theirEmoteAt = Date() }
        if let again = fresh.again, again != before.again { watchRematch(again, state: state) }
    }

    /// Called by the screen a few times a second: what the clock alone decides.
    func tick(state: AppState) {
        checkRematch(state: state)
        if self.state(uid: myUID) == .finished { finishChrono(state: state) }
    }

    // MARK: Emotes

    /// The emotes open to this player: four from the start, the others with their best Éclairs.
    func emotes(_ state: AppState) -> [DuelEmote] { DuelEmotes.owned(best: state.duels.rating?.best ?? 0) }
    /// One every 5 s.
    var emoteReady: Bool { !Self.within(DuelEmotes.everyMs, myEmoteAt) }
    /// The emote each player shows right now: as long as its animation.
    var myShownEmote: DuelEmote? { myEmote.flatMap { Self.within($0.ms, myEmoteAt) ? $0 : nil } }
    var theirShownEmote: DuelEmote? { theirEmote.flatMap { Self.within($0.ms, theirEmoteAt) ? $0 : nil } }
    private static func within(_ ms: Int, _ date: Date?) -> Bool { date.map { Date().timeIntervalSince($0) * 1000 < Double(ms) } ?? false }
    func send(_ emote: DuelEmote, state: AppState) {
        guard let duel, duel.startMs != nil, emoteReady else { return }
        myEmote = emote; myEmoteAt = Date()
        if !againstYoyo, let cloud = state.cloud, let uid = state.uid { cloud.sendEmote(duel, uid: uid, emote: emote) }
    }

    // MARK: The end: Éclairs, then the rematch

    /// The result is known: into the Éclairs, asked again a little later if the server does not see the end yet.
    /// Its own task: closing the screen at once must not lose the Éclairs.
    func settle(_ result: LiveDuel.Result, state: AppState) {
        guard let duel, settledId != duel.id, !ScreenshotDemo.duelActive else { return }
        settledId = duel.id
        // Against Yoyo: no Éclairs, only his level.
        if againstYoyo { if let uid = state.uid { yoyoOver(duel, result: result, uid: uid) }; return }
        Task {
            for wait in [0, 1.5, 4] {
                try? await Task.sleep(for: .seconds(wait))
                if await state.duels.settle(duel, result: result, state: state) { return }
            }
        }
    }
    /// "Revanche": the same opponent and the same kind of duel, as soon as they accept.
    func askRematch(state: AppState) {
        if againstYoyo { replayYoyo(state: state); return }
        guard let cloud = state.cloud, let uid = state.uid, let last = duel, !rematchBusy else { return }
        if case .offered(let offered) = rematch { accept(offered, state: state); return }
        rematchBusy = true; notice = nil
        Task {
            defer { rematchBusy = false }
            do {
                let made = try await cloud.askRematch(last, uid: uid, username: state.progress.username, cardIDs: draw(state, mode: last.mode),
                                                      bolts: state.duels.freshBolts(state: state))
                if case .offered = rematch { return }
                // The screen was closed in the meantime: nobody is left to play it.
                guard duel?.id == last.id, duelListener != nil else { await cloud.cancelLinkDuel(made); return }
                watchRematch(made.id, state: state, made: made)
            } catch where CloudError.code(error) == .permissionDenied {
                // Both asked at the same moment: the other one's came first.
                if let again = try? await cloud.duel(id: last.id)?.again { watchRematch(again, state: state) }
            } catch { notice = CloudError.message(error) }
        }
    }
    private func accept(_ offered: LiveDuel, state: AppState) {
        guard let cloud = state.cloud else { return }
        rematchBusy = true; notice = nil
        Task {
            defer { rematchBusy = false }
            do {
                let joined = try await cloud.acceptRematch(id: offered.id, bolts: state.duels.freshBolts(state: state))
                learn(joined.clock, state: state)
                adopt(joined.duel, state: state)
            } catch where CloudError.code(error) == .permissionDenied {
                // Too late, or withdrawn just before.
                rematch = .none
            } catch { notice = CloudError.message(error) }
        }
    }
    /// The next duel, asked by one or the other: heard until it starts, is withdrawn or runs out of time.
    private func watchRematch(_ id: String, state: AppState, made: LiveDuel? = nil) {
        guard let cloud = state.cloud, rematch.duel?.id != id else { return }
        stopRematchListener()
        againId = id
        if let made { show(made, state: state) }
        againListener = cloud.listenDuel(id: id) { [weak self] next in
            Task { @MainActor in
                guard let self, self.againId == id else { return }
                self.show(next, state: state)
            }
        }
    }
    private func show(_ next: LiveDuel?, state: AppState) {
        guard let next else {
            // Withdrawn or out of time: whoever asked can send a 48-hour challenge, the other one can ask in turn.
            if case .asked = rematch { rematch = .missed } else { rematch = .none }
            return
        }
        let mine = next.from.uid == myUID
        if next.startMs != nil { adopt(next, state: state) }
        else if next.askClosed(now: nowMs) { rematch = mine ? .missed : .none }
        else { rematch = mine ? .asked(next) : .offered(next) }
    }
    /// 30 s without an answer. Mine is withdrawn, so another can be asked.
    private func checkRematch(state: AppState) {
        guard let waiting = rematch.duel, waiting.askClosed(now: nowMs), !rematchBusy else { return }
        let mine = waiting.from.uid == myUID
        dropRematch(state: state)
        rematch = mine ? .missed : .none
    }
    private func dropRematch(state: AppState) {
        stopRematchListener()
        if case .asked(let asked) = rematch, let cloud = state.cloud { Task { await cloud.cancelLinkDuel(asked) } }
        rematch = .none
    }
    private func stopRematchListener() { againListener?.remove(); againListener = nil; againId = nil }
    /// The rematch starts: same screen, new duel.
    private func adopt(_ next: LiveDuel, state: AppState) {
        guard duel?.id != next.id else { return }
        stopRematchListener()
        duelListener?.remove(); duelListener = nil
        duel = nil; game = nil; answer = ""; answerWrong = false; cursor = nil; passed = nil; counted = false; chronoSent = false
        rematch = .none; notice = nil
        myEmote = nil; myEmoteAt = nil; theirEmote = nil; theirEmoteAt = nil; scoredAt = nil
        watch(next, state: state)
    }

    // MARK: Playing

    var playing: Bool {
        guard phase == .live, let duel, let uid = myUID else { return false }
        return duel.state(for: uid, now: nowMs) == .playing && game?.finished == false
    }
    /// Set by the screen from the app state (the session does not keep the app state).
    var myUID: String?

    func press(_ letter: String) { guard playing else { return }; edit { $0.insert(letter) } }
    func delete() { edit { $0.deleteBackward() } }
    func clear() { edit { $0 = TypedAnswer(text: "") } }
    func moveCursor(by steps: Int) { edit { $0.move(by: steps) } }
    func placeCursor(_ index: Int) { edit { $0.place(index) } }
    private func edit(_ change: (inout TypedAnswer) -> Void) {
        var typed = TypedAnswer(text: answer, cursor: cursor)
        change(&typed)
        answer = typed.text; cursor = typed.cursor; answerWrong = false
    }

    func submit(state: AppState) {
        guard playing, var game, !WordEngine.normalize(answer).isEmpty else { mistakeTick += 1; return }
        switch game.answer(answer) {
        case .right: answer = ""; answerWrong = false; successTick += 1; Haptics.success()
        case .wrong:
            answerWrong = true; mistakeTick += 1; Haptics.retry()
            // Chrono: the count travels with the next word (it only settles a tie).
            if mode == .chrono { self.game = game; return }
        case .over: break
        }
        self.game = game
        send(state: state)
    }

    func skip(state: AppState) {
        guard playing, var game else { return }
        answer = ""; answerWrong = false
        if let word = game.card?.wordFull { passed = word; passedTick += 1 }
        game.skip()
        self.game = game
        send(state: state)
    }

    /// My total so far, after each word: the other player sees it at once.
    private func send(state: AppState) {
        if againstYoyo, let uid = state.uid, var duel, let game {
            guard game.index > duel.mine(uid).done else { return }
            duel.from.done = game.index; duel.from.skips = game.skips
            duel.from.finishedMs = game.finished ? nowMs : nil
            apply(duel, state: state)
            return
        }
        guard let cloud = state.cloud, let uid = state.uid, let duel, let game else { return }
        if duel.mode == .chrono {
            if game.finished { finishChrono(state: state) }
            else { cloud.moveInChrono(duel, uid: uid, done: game.index, skips: game.skips, errors: game.errors, finish: false) }
            return
        }
        let done = game.index
        guard done > duel.mine(uid).done else { return }
        cloud.moveInDuel(duel, uid: uid, done: done, skips: game.skips) { _ in }
    }
    /// A finish the server did not take (network): sent again.
    func resend(state: AppState) { if mode == .words { send(state: state) } }
    /// Chrono, once the minute is over: my last totals, once.
    private func finishChrono(state: AppState) {
        guard let cloud = state.cloud, let uid = state.uid, let duel, let game, duel.mode == .chrono, !chronoSent, !duel.mine(uid).finished else { return }
        chronoSent = true
        answer = ""; cursor = nil
        cloud.moveInChrono(duel, uid: uid, done: game.index, skips: game.skips, errors: game.errors, finish: true)
    }

    /// Leaving before the end loses the duel; a link nobody joined is withdrawn.
    func leave(state: AppState) {
        stopQueue()
        dropRematch(state: state)
        // Leaving Yoyo before the end: lost, he slows down a little.
        if againstYoyo, let uid = state.uid, let duel, settledId != duel.id, duel.result(for: uid, now: nowMs) == nil {
            settledId = duel.id
            var quit = duel; quit.from.quit = true
            yoyoOver(quit, result: .lost, uid: uid)
        }
        yoyoTask?.cancel(); yoyoTask = nil
        if againstYoyo { return }
        if let cloud = state.cloud, let uid = state.uid {
            if case .searching = phase { Task { _ = await cloud.leaveDuelQueue(uid: uid) } }
            if let duel {
                if duel.isOpen && duel.from.uid == uid { Task { await cloud.cancelLinkDuel(duel) } }
                else if !duel.isOpen, duel.result(for: uid, now: nowMs) == nil, !duel.mine(uid).finished { cloud.quitDuel(duel, uid: uid) }
            }
        }
        duelListener?.remove(); duelListener = nil
    }
}
