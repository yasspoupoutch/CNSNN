import XCTest
@testable import CNSNNCore

/// Same cases as Android ProgressionTest.
final class ProgressionTests: XCTestCase {
    private let now = ISO8601DateFormatter().date(from: "2026-12-20T10:00:00Z")!
    private func found(_ n: Int, date: Date? = nil) -> CNSNNCore.Progress {
        var p = CNSNNCore.Progress()
        p.attempts = (0..<n).map { Attempt(cardID: "c\($0)", mode: .classic, correct: true, timeMs: 1000, points: 0, date: date ?? now) }
        return p
    }

    func testDailyCheer() {
        func daily(_ day: String, _ ms: Int) -> Attempt { Attempt(cardID: day, mode: .daily, correct: true, timeMs: ms, points: 0, date: now, dailyKey: day) }
        var p = CNSNNCore.Progress()
        p.attempts = [daily("2026-12-13", 30_000), daily("2026-12-14", 60_000), daily("2026-12-15", 20_000)]
        XCTAssertEqual(DailyCheer.line(p, today: "2026-12-15"), "Votre meilleur temps sur un mot du jour !")
        p.attempts = [daily("2026-12-13", 10_000), daily("2026-12-14", 60_000), daily("2026-12-15", 40_000)]
        XCTAssertEqual(DailyCheer.line(p, today: "2026-12-15"), "0:20 plus vite qu’hier")
        p.attempts = [daily("2026-12-13", 10_000), daily("2026-12-14", 20_000), daily("2026-12-15", 40_000)]
        XCTAssertEqual(DailyCheer.line(p, today: "2026-12-15"), "3e mot du jour trouvé, encore 4 pour le badge Bronze III")
        p.attempts = [daily("2026-12-15", 40_000)]
        XCTAssertEqual(DailyCheer.line(p, today: "2026-12-15"), "1er mot du jour trouvé, encore 2 pour le badge Bronze II")
        XCTAssertEqual(DailyCheer.previous("2026-03-01"), "2026-02-28")
    }

    func testNewPlayerOpensModesWithWords() {
        let four = found(4)
        XCTAssertFalse(Progression.isOpen(.survival, progress: four, veteranHere: false))
        XCTAssertEqual(Progression.wordsLeft(.survival, progress: four, veteranHere: false), 1)
        XCTAssertEqual(Progression.wordsLeft(.duel, progress: four, veteranHere: false), 0)
        XCTAssertEqual(Progression.wordsLeft(.tournament, progress: four, veteranHere: false), 11)
        XCTAssertTrue(Progression.isOpen(.survival, progress: found(5), veteranHere: false))
        XCTAssertTrue(Progression.isOpen(.duel, progress: CNSNNCore.Progress(), veteranHere: false))
        XCTAssertFalse(Progression.isOpen(.sprint, progress: found(5), veteranHere: false))
        XCTAssertTrue(Progression.isOpen(.tournament, progress: found(30), veteranHere: false))
    }

    func testSprintAndSurvivalWordsCount() {
        var p = found(5)
        p.recordMode(.survival, best: [ModeStat.words: 12], add: [ModeStat.games: 1, ModeStat.found: 12], device: "d")
        XCTAssertEqual(Progression.wordsFound(p), 17)
        XCTAssertTrue(Progression.isOpen(.sprint, progress: p, veteranHere: false))
    }

    func testVeteransKeepEverything() {
        let old = found(1, date: ISO8601DateFormatter().date(from: "2026-11-01T10:00:00Z")!)
        XCTAssertTrue(Unlockable.allCases.allSatisfy { Progression.isOpen($0, progress: old, veteranHere: false) })
        XCTAssertTrue(Progression.isOpen(.duel, progress: CNSNNCore.Progress(), veteranHere: true))
    }

    func testMilestones() {
        XCTAssertEqual(Progression.milestone(words: 9), 0)
        XCTAssertEqual(Progression.milestone(words: 10), 10)
        XCTAssertEqual(Progression.milestone(words: 249), 100)
        XCTAssertEqual(Progression.nextMilestone(words: 10), 50)
        XCTAssertNil(Progression.nextMilestone(words: 10_000))
    }

    func testPendingMoments() {
        let seen = Progression.initialSeen(found(4), veteranHere: false)
        XCTAssertEqual(seen.unlocks, ["duel"]); XCTAssertEqual(seen.milestone, 0)
        XCTAssertEqual(Progression.pending(found(5), veteranHere: false, seenUnlocks: seen.unlocks, seenMilestone: seen.milestone), [.unlocked(.survival)])
        XCTAssertEqual(Progression.pending(found(30), veteranHere: false, seenUnlocks: ["survival", "duel"], seenMilestone: 0), [.unlocked(.sprint), .unlocked(.tournament), .milestone(10)])
        XCTAssertEqual(Progression.opened(.survival), ["survival"])
        // The Duel is open from the install: never a moment, even on a phone that never noted it.
        XCTAssertEqual(Progression.pending(found(0), veteranHere: false, seenUnlocks: [], seenMilestone: 0), [])
        XCTAssertEqual(Progression.opened(.tournament), ["tournament"])
    }
}

final class JoinedThisWeekTests: XCTestCase {
    private func daily(_ day: String) -> Attempt { Attempt(cardID: "c", mode: .daily, correct: true, timeMs: 1000, points: 0, date: Date(), dailyKey: day) }
    func testFirstWordMidWeek() {
        var p = CNSNNCore.Progress()
        p.attempts = [daily("2026-12-03")]
        XCTAssertTrue(GoldWord.joinedThisWeek(p, today: "2026-12-03"))
        p.attempts = [daily("2026-11-30"), daily("2026-12-03")]
        XCTAssertFalse(GoldWord.joinedThisWeek(p, today: "2026-12-03"))
        p.attempts = [daily("2026-11-20")]
        XCTAssertFalse(GoldWord.joinedThisWeek(p, today: "2026-12-03"))
        XCTAssertFalse(GoldWord.joinedThisWeek(CNSNNCore.Progress(), today: "2026-12-03"))
    }

    // 1.7.1 badges, welcome Mot d'or, reminder hour and category collection.
    func testDailyBadges() {
        XCTAssertEqual(DailyBadge.level(found: 0), 0)
        XCTAssertEqual(DailyBadge.level(found: 1), 1, "The first badge on day 1")
        XCTAssertEqual(DailyBadge.name(1), "Bronze I")
        XCTAssertEqual(DailyBadge.name(18), "Légende III")
        XCTAssertEqual(DailyBadge.next(found: 1)?.need, 3)
        XCTAssertNil(DailyBadge.next(found: 1000))
        XCTAssertTrue(WelcomeGold.showsWay(found: 3))
        XCTAssertFalse(WelcomeGold.showsWay(found: 4))
    }
    func testReminderTime() {
        var calendar = Calendar(identifier: .gregorian); calendar.timeZone = TimeZone(identifier: "Europe/Paris")!
        let at = { (h: Int, m: Int) in calendar.date(from: DateComponents(year: 2026, month: 12, day: 14, hour: h, minute: m))! }
        XCTAssertEqual(ReminderTime.minutes(playedAt: at(12, 44), calendar: calendar), 12 * 60 + 30)
        XCTAssertEqual(ReminderTime.minutes(playedAt: at(6, 10), calendar: calendar), 8 * 60)
        XCTAssertEqual(ReminderTime.minutes(playedAt: at(23, 5), calendar: calendar), 19 * 60 + 45)
        XCTAssertEqual(ReminderTime.label(18 * 60 + 30), "18 h 30")
    }
    func testCategoryCollection() {
        XCTAssertEqual(CategoryCollection.stars(found: 0, total: 100), 0)
        XCTAssertEqual(CategoryCollection.stars(found: 25, total: 100), 1)
        XCTAssertEqual(CategoryCollection.stars(found: 50, total: 100), 2)
        XCTAssertEqual(CategoryCollection.stars(found: 100, total: 100), 3)
        XCTAssertEqual(Set(CategoryCollection.totals.keys), Set(Category.choices), "Every picker category has cards")
        let card = (SeedCards.all + ExtraCards.all).first { $0.category == .animals }!
        var p = CNSNNCore.Progress()
        p.attempts = [Attempt(cardID: card.id, mode: .classic, correct: true, timeMs: 1000, points: 0, date: Date())]
        XCTAssertEqual(CategoryCollection.found(p)[.animals], 1)
    }

    func testWelcomeGoldIsOneHardWordPerPlayer() throws {
        XCTAssertEqual(WelcomeGold.fnv1a("a"), 0xe40c292c)
        let card = try XCTUnwrap(WelcomeGold.card(seed: "uid-123"))
        XCTAssertEqual(card.difficulty, .hard)
        XCTAssertEqual(WelcomeGold.card(seed: "uid-123")?.id, card.id)
        XCTAssertTrue(WelcomeGold.isOpen(found: 3, done: false))
        XCTAssertFalse(WelcomeGold.isOpen(found: 2, done: false))
        XCTAssertFalse(WelcomeGold.isOpen(found: 9, done: true))
        // A player from before 1.7.1 never gets the welcome Mot d’or.
        XCTAssertFalse(WelcomeGold.isOpen(found: 40, done: false, veteran: true))
    }
}
