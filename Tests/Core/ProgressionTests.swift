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

    func testNewPlayerOpensModesWithWords() {
        let four = found(4)
        XCTAssertFalse(Progression.isOpen(.survival, progress: four, veteranHere: false))
        XCTAssertEqual(Progression.wordsLeft(.survival, progress: four, veteranHere: false), 1)
        XCTAssertEqual(Progression.wordsLeft(.duel, progress: four, veteranHere: false), 26)
        XCTAssertTrue(Progression.isOpen(.survival, progress: found(5), veteranHere: false))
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
        XCTAssertEqual(seen.unlocks, []); XCTAssertEqual(seen.milestone, 0)
        XCTAssertEqual(Progression.pending(found(5), veteranHere: false, seenUnlocks: seen.unlocks, seenMilestone: seen.milestone), [.unlocked(.survival)])
        XCTAssertEqual(Progression.pending(found(30), veteranHere: false, seenUnlocks: ["survival", "sprint"], seenMilestone: 0), [.unlocked(.duel), .milestone(10)])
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
}
