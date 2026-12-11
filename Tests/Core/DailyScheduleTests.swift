import XCTest
@testable import CNSNNCore
final class DailyScheduleTests: XCTestCase {
    /// The Wordle-like share of the Mot du jour (same numbers as Android ShareTest.kt).
    func testShareNumberAndHints() {
        XCTAssertEqual(DailySchedule.shareNumber(forKey: "2026-10-14"), 1)
        XCTAssertEqual(DailySchedule.shareNumber(forKey: "2026-12-06"), 54)
        func attempt(_ time: Int, _ score: Int?, catchUp: Bool? = nil) -> Attempt {
            Attempt(cardID: "c", mode: .daily, correct: true, timeMs: time, points: 0, date: Date(), dailyKey: "2026-12-06", catchUp: catchUp, scoreMs: score)
        }
        XCTAssertEqual(DailySchedule.hintsTaken(attempt(50_000, nil)), 0)
        XCTAssertEqual(DailySchedule.hintsTaken(attempt(50_000, 80_000)), 1)
        XCTAssertEqual(DailySchedule.hintsTaken(attempt(50_000, 170_000)), 4)
        XCTAssertEqual(DailySchedule.hintsTaken(attempt(50_000, 410_000, catchUp: true)), 2)
    }

    func testDifficultyFollowsTheWeekday() {
        // 2026-10-12 is a Monday.
        let expected: [(String, Difficulty)] = [("2026-10-12", .easy), ("2026-10-13", .easy), ("2026-10-14", .medium), ("2026-10-15", .medium),
                                                ("2026-10-16", .medium), ("2026-10-17", .hard), ("2026-10-18", .hard), ("2024-01-01", .easy)]
        for (key, difficulty) in expected {
            XCTAssertEqual(DailySchedule.difficulty(forKey: key), difficulty, key)
            XCTAssertEqual(DailySchedule.dailyCard(forKey: key)?.difficulty, difficulty, key)
        }
        XCTAssertNil(DailySchedule.dailyCard(forKey: "pas-une-date"))
    }
    /// The word changes at each player's local midnight, through summer and winter time.
    func testKeyFollowsTheLocalCalendar() {
        let iso = ISO8601DateFormatter()
        let paris = TimeZone(identifier: "Europe/Paris")!, newYork = TimeZone(identifier: "America/New_York")!
        XCTAssertEqual(DailySchedule.key(iso.date(from: "2026-10-13T23:30:00Z")!, in: paris), "2026-10-14")
        XCTAssertEqual(DailySchedule.key(iso.date(from: "2026-10-13T23:30:00Z")!, in: newYork), "2026-10-13")
        XCTAssertEqual(DailySchedule.key(iso.date(from: "2026-10-24T22:30:00Z")!, in: paris), "2026-10-25") // UTC+2
        XCTAssertEqual(DailySchedule.key(iso.date(from: "2026-10-25T22:59:00Z")!, in: paris), "2026-10-25") // UTC+1
        XCTAssertEqual(DailySchedule.key(iso.date(from: "2026-10-25T23:00:00Z")!, in: paris), "2026-10-26")
        XCTAssertEqual(DailySchedule.key(iso.date(from: "2026-03-29T21:59:00Z")!, in: paris), "2026-03-29")
        XCTAssertEqual(DailySchedule.key(iso.date(from: "2026-03-29T22:00:00Z")!, in: paris), "2026-03-30")
    }
    func testEveryWordOfAPoolComesBeforeAnyRepeat() {
        let calendar = DailySchedule.calendar
        let start = calendar.date(from: DateComponents(year: 2026, month: 10, day: 12, hour: 12))!
        var seen: [Difficulty: [String]] = [:]
        for offset in 0..<(7 * 40) {
            let key = DailySchedule.key(calendar.date(byAdding: .day, value: offset, to: start)!)
            let card = DailySchedule.dailyCard(forKey: key)!
            seen[card.difficulty, default: []].append(card.id)
        }
        for difficulty in Difficulty.allCases {
            let ids = seen[difficulty]!, size = DailyPool.pool(difficulty).count
            XCTAssertEqual(Set(ids.prefix(size)).count, min(size, ids.count), "\(difficulty)")
        }
    }
    func testScheduleIsFrozen() {
        // Changing these means two app versions would show different words on the same day.
        XCTAssertEqual(DailySchedule.dailyCard(forKey: "2026-10-13")?.id, DailySchedule.dailyCard(forKey: "2026-10-13")?.id)
        XCTAssertEqual(DailyPool.easy.count, 60)
        XCTAssertEqual(DailyPool.medium.count, 80)
        XCTAssertEqual(DailyPool.hard.count, 60)
        XCTAssertEqual(DailySchedule.dailyCard(forKey: "2024-01-01")?.wordFull, "Baguette")
        XCTAssertEqual(DailySchedule.dailyCard(forKey: "2024-01-03")?.wordFull, "Boulangerie")
        XCTAssertEqual(DailySchedule.dailyCard(forKey: "2024-01-06")?.wordFull, "Kaléidoscope")
        XCTAssertEqual(DailySchedule.dailyCard(forKey: "2024-01-08")?.wordFull, "Crayon")
    }
    func testDailyWordsStayOutOfClassic() {
        let classic = Set(SeedCards.all.map { WordEngine.normalize($0.wordFull) })
        let daily = DailyPool.all.map { WordEngine.normalize($0.wordFull) }
        XCTAssertEqual(Set(daily).count, daily.count)
        XCTAssertTrue(classic.isDisjoint(with: daily))
        XCTAssertTrue(DailyPool.all.allSatisfy { WordEngine.validWord($0.wordFull) && (5...160).contains($0.hint.count) })
    }
    func testMergeKeepsBothHistoriesAndOneDailyPerDay() {
        var phone = Progress(); phone.username = "Alice"
        phone.attempts = [Attempt(cardID: "a", mode: .classic, correct: true, timeMs: 1000, points: 90, date: Date(timeIntervalSince1970: 10)),
                          Attempt(cardID: "d", mode: .daily, correct: true, timeMs: 5000, points: 140, date: Date(timeIntervalSince1970: 20), dailyKey: "2026-10-12")]
        var cloud = Progress(); cloud.username = "Alice"
        cloud.attempts = [Attempt(cardID: "b", mode: .classic, correct: false, timeMs: 3000, points: 0, date: Date(timeIntervalSince1970: 5)),
                          Attempt(cardID: "d", mode: .daily, correct: false, timeMs: 9000, points: 0, date: Date(timeIntervalSince1970: 21), dailyKey: "2026-10-12")]
        cloud.attempts.append(phone.attempts[0])
        let merged = phone.merged(with: cloud)
        XCTAssertEqual(merged.attempts.count, 3)
        XCTAssertEqual(merged.attempts.first?.cardID, "b")
        XCTAssertEqual(merged.correctAnswers, 2)
        XCTAssertEqual(merged.attempts.filter { $0.dailyKey == "2026-10-12" }.first?.points, 140)
        XCTAssertEqual(cloud.merged(with: phone).attempts.count, 3)
    }
    /// Two devices on one account: each one's new games survive whichever saves last.
    func testTwoDevicesSavingInTurnLoseNothing() {
        var cloud = Progress(); cloud.username = "Alice"
        var phone = cloud, tablet = cloud
        phone.attempts.append(Attempt(cardID: "a", mode: .classic, correct: true, timeMs: 1000, points: 90, date: Date(timeIntervalSince1970: 10)))
        tablet.attempts.append(Attempt(cardID: "b", mode: .classic, correct: true, timeMs: 2000, points: 80, date: Date(timeIntervalSince1970: 11)))
        cloud = phone.merged(with: cloud)
        cloud = tablet.merged(with: cloud)
        XCTAssertEqual(Set(cloud.attempts.map(\.cardID)), ["a", "b"])
        XCTAssertEqual(phone.merged(with: cloud).correctAnswers, 2)
    }
    func testMergeUnitesProposalsByWordAndKeepsTheVerdict() {
        var pending = Card(id: "local-id", wordFull: "Chocolat", hint: "Un carré gourmand.", category: .general, difficulty: .easy, status: .pending)
        var phone = Progress(); phone.submissions = [Submission(card: pending)]
        pending.id = "CHOCOLAT"; pending.status = .approved
        var cloud = Progress(); cloud.submissions = [Submission(card: pending)]
        cloud.rulesVersion = 1
        let merged = phone.merged(with: cloud)
        XCTAssertEqual(merged.submissions.count, 1)
        XCTAssertEqual(merged.submissions.first?.card.status, .approved)
        XCTAssertEqual(merged.rulesVersion, 1)
        XCTAssertEqual(cloud.merged(with: phone).submissions.first?.card.status, .approved)
    }

    func testCatchUpListsTheWeekBeforeToday() {
        // Friday 2026-10-23 in Paris, at 23:30 on Thursday (Paris): Thursday opens at Paris midnight.
        let paris = TimeZone(identifier: "Europe/Paris")!
        let now = ISO8601DateFormatter().date(from: "2026-10-22T21:30:00Z")!
        let days = CatchUp.days(today: "2026-10-23", results: ["2026-10-19": true, "2026-10-20": false], now: now, in: paris)
        XCTAssertEqual(days.map(\.key), ["2026-10-19", "2026-10-20", "2026-10-21", "2026-10-22"])
        XCTAssertEqual(days.map(\.status), [.played(found: true), .played(found: false), .open, .later(ISO8601DateFormatter().date(from: "2026-10-22T22:00:00Z")!)])
        XCTAssertEqual(CatchUp.toPlay(days), 2)
        let later = CatchUp.days(today: "2026-10-23", results: [:], now: now.addingTimeInterval(1_800), in: paris)
        XCTAssertEqual(later.last?.status, .open)
        // Monday: nothing to catch up yet; Sunday: the six days before.
        XCTAssertTrue(CatchUp.days(today: "2026-10-26", results: [:], now: now).isEmpty)
        XCTAssertEqual(CatchUp.days(today: "2026-10-25", results: [:], now: now).first?.key, "2026-10-19")
        XCTAssertEqual(CatchUp.days(today: "2026-10-25", results: [:], now: now).count, 6)
        // The whole week, Monday to Sunday.
        let week = CatchUp.week(today: "2026-10-23", results: ["2026-10-19": true, "2026-10-23": false], now: now)
        XCTAssertEqual(week.map(\.key).first, "2026-10-19")
        XCTAssertEqual(week.map(\.key).last, "2026-10-25")
        XCTAssertEqual(week.map(\.status)[4...], [.played(found: false), .coming, .coming])
        XCTAssertEqual(CatchUp.week(today: "2026-10-22", results: [:], now: now)[3].status, .today)
        XCTAssertEqual(CatchUp.toPlay(CatchUp.week(today: "2026-10-22", results: [:], now: now)), 3)
    }

    func testCatchUpCostsFiveMinutesMore() {
        XCTAssertEqual(DailyScore.catchUpScoreMs(timeMs: 40_000, usedHint: false, correct: true), 340_000)
        XCTAssertEqual(DailyScore.catchUpScoreMs(timeMs: 40_000, usedHint: true, correct: true), 400_000)
        XCTAssertEqual(DailyScore.catchUpScoreMs(timeMs: 500_000, usedHint: false, correct: true), 600_000)
        XCTAssertEqual(DailyScore.catchUpScoreMs(timeMs: 40_000, usedHint: false, correct: false), 600_000)
    }
    /// Trap day (1.7.1): same buckets as firestore.rules and Firebase/tests/daily.test.mjs.
    func testTrapDayVariant() {
        XCTAssertEqual(["x0", "xK", "xL", "xZ", "xa", "xf", "xg", "xz"].map(DailyVariant.bucket), [0, 0, 1, 1, 1, 1, 2, 2])
        XCTAssertEqual(DailyVariant.of(uid: "abcg", variants: 3), 2)
        XCTAssertEqual(DailyVariant.of(uid: "abcg", variants: 2), 0)
        XCTAssertEqual(DailyVariant.of(uid: "abcg", variants: 1), 0)
        XCTAssertEqual(DailyVariant.of(uid: "Lyn1", variants: 3, assign: ["Lyn1": 2]), 2)
        XCTAssertEqual(DailyVariant.pick(["a", "b"], 1, else: "u"), "b")
        XCTAssertEqual(DailyVariant.pick(["a", "b"], 0, else: "u"), "u")
        XCTAssertEqual(DailyVariant.pick(nil as [String]?, 1, else: "u"), "u")
    }
}
