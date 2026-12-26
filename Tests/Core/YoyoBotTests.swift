import XCTest
@testable import CNSNNCore

final class YoyoBotTests: XCTestCase {
    private func card(_ d: Difficulty) -> Card { Card(id: "c", wordFull: "MOT", hint: "indice", category: Category.allCases[0], difficulty: d) }
    private var five: [Card] { [.easy, .medium, .hard, .easy, .medium].map(card) }

    func testFirstLevelFromUsualTime() {
        XCTAssertEqual(YoyoBot.firstLevel(myScoresMs: []).wordMs, YoyoBot.firstWordMs)
        // Median 50 s for 5 words = 10 s a word, a little slower: 11.5 s.
        XCTAssertEqual(YoyoBot.firstLevel(myScoresMs: [40_000, 50_000, 90_000]).wordMs, 11_500)
        XCTAssertEqual(YoyoBot.firstLevel(myScoresMs: [1_000]).wordMs, YoyoBot.minWordMs)
        XCTAssertEqual(YoyoBot.firstLevel(myScoresMs: [900_000]).wordMs, YoyoBot.maxWordMs)
    }

    func testFasterAfterAWinSlowerAfterALoss() {
        let level = YoyoBot.Level(wordMs: 10_000, played: 10)
        XCTAssertEqual(YoyoBot.next(level, result: .won).wordMs, 9_500)
        XCTAssertEqual(YoyoBot.next(level, result: .lost).wordMs, 10_800)
        XCTAssertEqual(YoyoBot.next(level, result: .draw).wordMs, 10_000)
        XCTAssertEqual(YoyoBot.next(level, result: .draw).played, 11)
        // The first duels: the player's own rhythm, a little slower (40 s for 5 words = 8 s, then 9.2 s).
        XCTAssertEqual(YoyoBot.next(.init(wordMs: 25_000), result: .won, myScoreMs: 40_000).wordMs, 9_200)
        // Then bigger steps for a while.
        XCTAssertGreaterThan(YoyoBot.next(.init(wordMs: 10_000, played: 3), result: .lost).wordMs, 11_500)
    }

    func testPlanIsFixedAndGoesForward() {
        let level = YoyoBot.Level(wordMs: 10_000)
        let plan = YoyoBot.plan(cards: five, level: level, seed: 7)
        XCTAssertEqual(plan, YoyoBot.plan(cards: five, level: level, seed: 7))
        XCTAssertEqual(plan.doneMs.count, 5)
        XCTAssertTrue(zip(plan.doneMs, plan.doneMs.dropFirst()).allSatisfy { $0 < $1 })
        let base = LiveDuel.Side(uid: YoyoBot.uid, name: YoyoBot.name)
        XCTAssertEqual(plan.side(base, startMs: 1_000, elapsedMs: 0).done, 0)
        let end = plan.side(base, startMs: 1_000, elapsedMs: plan.doneMs.last!)
        XCTAssertEqual(end.done, 5)
        XCTAssertEqual(end.finishedMs, 1_000 + plan.doneMs.last!)
        let duel = LiveDuel(id: "y", cardIds: [], createdMs: 0, startMs: 1_000, from: .init(uid: "me", name: "Moi"), to: end)
        XCTAssertEqual(duel.scoreMs(end), plan.scoreMs)
    }

    /// The same draws as on Android: seed 7, 10 s a word (YoyoBotTest.kt sameDrawsAsIphone).
    func testSameDrawsAsAndroid() {
        XCTAssertEqual(YoyoBot.plan(cards: five, level: .init(wordMs: 10_000), seed: 7).doneMs, [7_686, 17_910, 29_557, 39_061, 46_797])
    }

    /// Players from very fast to very slow: about 6 duels out of 10 won once Yoyo has found their level, and the first one easy.
    func testAboutSixWinsOutOfTen() {
        for usual in [4_000, 8_000, 12_000, 20_000] {
            var won = 0, counted = 0, firstWon = 0
            var random = SystemRandomNumberGenerator()
            for _ in 0..<200 {
                func player() -> Int {
                    var t = 0, skips = 0
                    for c in five {
                        let weight: Double = switch c.difficulty { case .easy: 0.8; case .medium: 1.0; case .hard: 1.3 }
                        let w = Int(Double(usual) * weight * exp(Double.random(in: -0.6..<0.6, using: &random)))
                        if Double(w) > Double(usual) * 2.5 { t += usual * 3 / 2; skips += 1 } else { t += w }
                    }
                    return t + skips * ChallengeRules.skipPenaltyMs
                }
                var level = YoyoBot.firstLevel(myScoresMs: [])
                for duel in 0..<40 {
                    let mine = player()
                    let result: LiveDuel.Result = mine < YoyoBot.plan(cards: five, level: level, seed: random.next()).scoreMs ? .won : .lost
                    if duel == 0, result == .won { firstWon += 1 }
                    if duel >= 10 { counted += 1; if result == .won { won += 1 } }
                    level = YoyoBot.next(level, result: result, myScoreMs: mine)
                }
            }
            let rate = Double(won) / Double(counted)
            XCTAssertTrue((0.52...0.70).contains(rate), "\(usual) ms a word: \(rate)")
            XCTAssertGreaterThanOrEqual(firstWon, 150, "\(usual) ms a word, first duel")
        }
    }
}
