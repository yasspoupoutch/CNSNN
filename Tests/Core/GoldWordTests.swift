import XCTest
@testable import CNSNNCore

final class GoldWordTests: XCTestCase {
    private func daily(_ day: String, catchUp: Bool? = nil) -> Attempt {
        Attempt(cardID: "c", mode: .daily, correct: false, timeMs: 1000, points: 0, date: Date(), dailyKey: day, catchUp: catchUp)
    }
    func testWeekRunsMondayToSunday() {
        XCTAssertEqual(GoldWord.week(of: "2026-12-03"), ["2026-11-30", "2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-05", "2026-12-06"])
        XCTAssertEqual(GoldWord.week(of: "2026-12-06").first, "2026-11-30")
        XCTAssertEqual(GoldWord.week(of: "2026-11-30").last, "2026-12-06")
    }
    func testSevenDaysOnTheirDayOpenTheWord() {
        var progress = CNSNNCore.Progress()
        progress.attempts = GoldWord.week(of: "2026-12-06").map { daily($0) }
        XCTAssertTrue(GoldWord.status(progress, today: "2026-12-06").unlocked)
        progress.attempts[2] = daily("2026-12-02", catchUp: true)
        let status = GoldWord.status(progress, today: "2026-12-06")
        XCTAssertFalse(status.unlocked)
        XCTAssertTrue(status.missed)
        XCTAssertEqual(status.played, 6)
    }
    func testNeverOpenBeforeSunday() {
        // Monday to Saturday all played: still closed on Saturday, even at 23:59; Sunday's word is what opens it.
        var progress = CNSNNCore.Progress()
        let week = GoldWord.week(of: "2026-12-06")
        progress.attempts = week.dropLast().map { daily($0) }
        for day in week.dropLast() { XCTAssertFalse(GoldWord.status(progress, today: day).unlocked, day) }
        XCTAssertFalse(GoldWord.status(progress, today: "2026-12-06").unlocked)
        progress.attempts.append(daily("2026-12-06"))
        XCTAssertTrue(GoldWord.status(progress, today: "2026-12-06").unlocked)
        // The Monday after: a new week, closed again.
        XCTAssertFalse(GoldWord.status(progress, today: "2026-12-07").unlocked)
    }
    func testBadgesFromCompleteWeeks() {
        XCTAssertEqual([0, 1, 2, 3, 5, 10, 20, 40, 90].map { GoldWord.badge(weeks: $0) }, [0, 1, 1, 2, 3, 4, 5, 6, 6])
        XCTAssertEqual(GoldWord.decode(7).badge, 2)
        XCTAssertTrue(GoldWord.decode(7).sparkle)
    }
}
