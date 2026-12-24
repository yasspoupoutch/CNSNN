import XCTest
@testable import CNSNNCore

final class DuelRankingTests: XCTestCase {
    private func duel(_ id: String = "d", mine: Int? = 10, theirs: Int? = 10, created: Int = 0, counted: Bool = false) -> LiveDuel {
        LiveDuel(id: id, cardIds: [], createdMs: created, startMs: created + 5_000,
                 from: .init(uid: "me", name: "Moi", done: 5, finishedMs: created + 25_000, bolts: mine, counted: counted),
                 to: .init(uid: "lea", name: "Léa", done: 5, finishedMs: created + 40_000, bolts: theirs))
    }
    private let me = DuelRating(uid: "me", name: "Moi", bolts: 10, best: 12, wins: 4, losses: 2)

    func testBoltsWonAndLost() throws {
        XCTAssertEqual(DuelBolts.change(.won, mine: 10, theirs: 10), 3)
        XCTAssertEqual(DuelBolts.change(.won, mine: 10, theirs: 11), 4)
        XCTAssertEqual(DuelBolts.change(.won, mine: 10, theirs: nil), 3)
        XCTAssertEqual(DuelBolts.change(.lost, mine: 10, theirs: 50), -1)
        let won = try XCTUnwrap(DuelBolts.after(me, duel: duel(theirs: 30), result: .won, day: "2026-12-24"))
        XCTAssertEqual(won.bolts, 14); XCTAssertEqual(won.best, 14); XCTAssertEqual(won.tally, "5 V · 2 D")
        XCTAssertEqual(won.today, ["lea": 1])
        let lost = try XCTUnwrap(DuelBolts.after(me, duel: duel(), result: .lost, day: "2026-12-24"))
        XCTAssertEqual(lost.bolts, 9); XCTAssertEqual(lost.best, 12); XCTAssertEqual(lost.losses, 3)
        XCTAssertEqual(DuelBolts.after(DuelRating(uid: "me", name: "Moi"), duel: duel(), result: .lost, day: "2026-12-24")?.bolts, 0)
        XCTAssertNil(DuelBolts.after(me, duel: duel(), result: .draw, day: "2026-12-24"))
    }

    func testThreeDuelsADayAgainstTheSamePlayer() throws {
        var rating = me
        for _ in 0..<3 { rating = try XCTUnwrap(DuelBolts.after(rating, duel: duel(), result: .won, day: "2026-12-24")) }
        XCTAssertNil(DuelBolts.after(rating, duel: duel(), result: .won, day: "2026-12-24"))
        XCTAssertEqual(DuelBolts.after(rating, duel: duel(), result: .won, day: "2026-12-25")?.today["lea"], 1)
    }

    func testClosestOpponentFirst() {
        let places = [DuelMatch.Place(uid: "old", name: "Ancien", bolts: nil, atMs: 1), .init(uid: "far", name: "Loin", bolts: 200, atMs: 2),
                      .init(uid: "near", name: "Proche", bolts: 45, atMs: 4), .init(uid: "near2", name: "Proche2", bolts: 35, atMs: 3)]
        XCTAssertEqual(DuelMatch.order(places, mine: 40, waitedMs: 0).map(\.uid), ["near2", "near", "far", "old"])
        // Once the line is busy: only the same level at first, then anyone.
        XCTAssertEqual(DuelMatch.order(places, mine: 40, waitedMs: 3_000, levelWaitMs: 8_000).map(\.uid), ["near2", "near"])
        XCTAssertEqual(DuelMatch.order(places, mine: 40, waitedMs: 8_000, levelWaitMs: 8_000).count, 4)
        XCTAssertEqual(DuelMatch.order(Array(places.prefix(1)), mine: 40, waitedMs: 0).count, 1)
    }

    func testEmotesOpenWithBolts() {
        XCTAssertEqual(DuelEmotes.owned(best: 0).map(\.id), ["mdr", "pleure", "facile", "respect"])
        XCTAssertEqual(DuelEmotes.owned(best: 100), DuelEmotes.all)
        XCTAssertEqual(Set(DuelEmotes.all.map(\.id)).count, DuelEmotes.all.count)
        // The server takes these ids only, and an emote ends before the next one can go.
        XCTAssertTrue(DuelEmotes.all.allSatisfy { $0.id.range(of: "^[a-z0-9]{1,16}$", options: .regularExpression) != nil && $0.ms < DuelEmotes.everyMs - 1_000 })
        XCTAssertEqual([14, 15, 29, 30, 59, 60, 99, 100].map { DuelEmotes.owned(best: $0).count }, [4, 6, 6, 7, 7, 8, 8, 9])
        XCTAssertEqual(DuelEmotes.next(best: 14)?.id, "reflexion"); XCTAssertNil(DuelEmotes.next(best: 100))
        XCTAssertEqual(DuelEmotes.opened(before: 13, after: 16).map(\.id), ["reflexion", "quoi"]); XCTAssertEqual(DuelEmotes.opened(before: 97, after: 100).map(\.id), ["rage"])
        XCTAssertTrue(DuelEmotes.opened(before: 16, after: 16).isEmpty && DuelEmotes.opened(before: 16, after: 19).isEmpty)
        XCTAssertNil(DuelEmotes.of("inconnue"))
    }

    func testLogReadsOnlyWhatIsNew() {
        let now = 2_000_000_000_000
        func id(_ ms: Int) -> String { ChallengeRules.newId(nowMs: ms, random: "x") }
        let old = duel(id(now - 3_600_000), created: now - 3_600_000, counted: true)
        let pending = duel(id(now - 1_800_000), created: now - 1_800_000)
        let last = duel(id(now - 1_700_000), created: now - 1_700_000, counted: true)
        XCTAssertEqual(DuelLog.cursor([last, old], uid: "me", now: now), last.id)
        // A duel not counted yet is read again, with those after it.
        XCTAssertEqual(DuelLog.cursor([last, pending, old], uid: "me", now: now), old.id)
        XCTAssertLessThan(DuelLog.cursor([], uid: "me", now: now), old.id)
        let kept = DuelLog.merge([pending, old], with: [last, pending])
        XCTAssertEqual(kept.map(\.id), [last.id, pending.id, old.id])
        XCTAssertEqual(DuelLog.toCount(kept, uid: "me", now: now).map(\.duel.id), [pending.id])
        XCTAssertEqual(DuelLog.results(kept, uid: "me", now: now).first?.result, .won)
        XCTAssertEqual(DuelLog.score(last, uid: "me"), "0:20 contre 0:35")
        var chrono = last
        chrono.mode = .chrono; chrono.from.done = 9; chrono.to.done = 8; chrono.to.skips = 1
        XCTAssertEqual(DuelLog.score(chrono, uid: "me"), "9 mots contre 7")
        // Nobody is searching: each opponent once, with their last duel, unless its rematch was already sent.
        var other = last
        other.id = id(now - 1_600_000); other.to.uid = "third"; other.to.name = "Noah"
        let all = DuelLog.merge(kept, with: [other])
        XCTAssertEqual(DuelLog.toChallenge(all, uid: "me", now: now, revenged: []).map(\.duel.id), [other.id, last.id])
        XCTAssertEqual(DuelLog.toChallenge(all, uid: "me", now: now, revenged: [last.id]).map(\.duel.id), [other.id])
        XCTAssertEqual(DuelLog.toChallenge(all, uid: "me", now: now, revenged: [], max: 1).count, 1)
    }

    /// The words to complete while waiting: short, easy, accents found with the plain key.
    func testWarmupWords() {
        XCTAssertTrue(DuelWarmup.pool.count > 100)
        XCTAssertTrue(DuelWarmup.pool.allSatisfy { $0.difficulty == .easy && DuelWarmup.fits($0.wordFull) })
        XCTAssertEqual(DuelWarmup.gaps("LÉGENDE"), [1, 3, 6])
        XCTAssertEqual(DuelWarmup.key("É"), "E")
        XCTAssertNil(DuelWarmup.key("L"))
        for refused in ["Œuf", "Brest", "Pomme de terre", "Ouistiti", "Porte-clé"] { XCTAssertFalse(DuelWarmup.fits(refused), refused) }
    }

    func testRivalIsTheOpponentMetMost() {
        let now = 2_000_000_000_000
        func id(_ ms: Int) -> String { ChallengeRules.newId(nowMs: ms, random: "x") }
        func made(_ ms: Int, mine: Int, theirs: Int, rival: (String, String) = ("lea", "Léa")) -> LiveDuel {
            LiveDuel(id: id(ms), cardIds: [], createdMs: ms, startMs: ms + 5_000,
                     from: .init(uid: "me", name: "Moi", done: 5, finishedMs: ms + mine, bolts: 10, counted: true),
                     to: .init(uid: rival.0, name: rival.1, done: 5, finishedMs: ms + theirs, bolts: 10))
        }
        let won = made(now - 3_600_000, mine: 25_000, theirs: 40_000)
        let lost = made(now - 3_000_000, mine: 100_000, theirs: 40_000)
        let tom = made(now - 2_000_000, mine: 25_000, theirs: 40_000, rival: ("tom", "Tom"))
        XCTAssertNil(DuelLog.rival([tom, won], uid: "me", now: now))
        XCTAssertEqual(DuelLog.rival([tom, lost, won], uid: "me", now: now), DuelLog.Rival(uid: "lea", name: "Léa", wins: 1, losses: 1))
        XCTAssertEqual(DuelLog.opponents([tom, lost, won], uid: "me"), ["lea", "tom"])
    }
}
