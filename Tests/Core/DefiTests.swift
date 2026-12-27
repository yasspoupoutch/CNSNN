import XCTest
@testable import CNSNNCore

final class DefiTests: XCTestCase {
    private var all: [DefiGrid] { DefiContent.grids + DefiContent.dated.values.map(\.grid) }

    func testEveryGridHoldsItsWordsAndTheMysteryWord() {
        for grid in all {
            XCTAssertEqual(grid.letters.count, 36, grid.mystery)
            XCTAssertTrue(grid.letters.allSatisfy { "BCDFGHJKLMNPQRSTVWXZ".contains($0) }, grid.mystery)
            for (index, word) in grid.words.enumerated() {
                XCTAssertEqual(String(word.cells.map(grid.letter)), word.consonants, word.word)
                XCTAssertEqual(DefiGrid.line(word.cells.first!, word.cells.last!), word.cells, word.word)
                XCTAssertEqual(grid.match(word.cells, found: []), index, word.word)
                XCTAssertEqual(grid.match(word.cells.reversed(), found: []), index, word.word)
                XCTAssertNil(grid.match(word.cells, found: [index]), word.word)
            }
            XCTAssertEqual(grid.freeCells.map(grid.letter).sorted(), Array(WordEngine.consonants(grid.mystery)).sorted(), grid.mystery)
            XCTAssertTrue(grid.mysteryMatches(grid.mystery.lowercased()))
            XCTAssertTrue((7...12).contains(grid.words.count), grid.mystery)
        }
    }

    func testLinesAreStraight() {
        XCTAssertEqual(DefiGrid.line(0, 2), [0, 1, 2])
        XCTAssertEqual(DefiGrid.line(0, 14), [0, 7, 14])
        XCTAssertEqual(DefiGrid.line(5, 15), [5, 10, 15])
        XCTAssertEqual(DefiGrid.line(30, 18), [30, 24, 18])
        XCTAssertNil(DefiGrid.line(0, 8))
    }

    func testScheduleWalksTheListsAndKeepsTheHolidays() {
        XCTAssertEqual(DefiSchedule.grid(forKey: DefiSchedule.start), DefiContent.grids[0])
        XCTAssertEqual(DefiSchedule.grid(forKey: "2026-12-08"), DefiContent.grids[1])
        XCTAssertEqual(DefiSchedule.phrase(forKey: DefiSchedule.start), DefiContent.phrases[0])
        XCTAssertEqual(DefiSchedule.grid(forKey: "2026-12-25").mystery, "CHEMINÉE")
        XCTAssertEqual(DefiSchedule.phrase(forKey: "2026-12-24").text, "Noël au balcon, Pâques au tison")
        XCTAssertEqual(DefiSchedule.grid(forKey: "2026-12-06"), DefiContent.grids.last)
    }

    /// Jamais la même grille ni la même phrase deux jours de suite (Yasin, 25 déc. 2026 : Noël les avait répétées).
    /// Seuls les jours de fête déjà livrés en 1.7.1 restent tolérés, pour garder un seul classement ces jours-là.
    func testNoGridNorPhraseTwoDaysInARow() {
        let shipped: Set<String> = ["2026-12-25", "2027-01-01"]
        var previous = DefiSchedule.start
        for offset in 1...800 {
            let day = DailySchedule.shift(DefiSchedule.start, by: offset)
            if !shipped.contains(day) {
                XCTAssertNotEqual(DefiSchedule.grid(forKey: day).mystery, DefiSchedule.grid(forKey: previous).mystery, "grille répétée le \(day)")
                XCTAssertNotEqual(DefiSchedule.phrase(forKey: day).text, DefiSchedule.phrase(forKey: previous).text, "phrase répétée le \(day)")
            }
            previous = day
        }
    }

    func testPhraseBoardAndAnswer() {
        let phrase = DefiPhrase(text: "Petit à petit, l'oiseau fait son nid", moral: "Avec de la patience, on finit par y arriver")
        XCTAssertEqual(phrase.shown, "PTT – PTT LS FT SN ND")
        XCTAssertEqual(phrase.wordCount, 7)
        XCTAssertTrue(phrase.matches("petit a petit loiseau fait son nid"))
        XCTAssertFalse(phrase.matches("petit a petit"))
        XCTAssertEqual(phrase.hinted(2), "PETIT À PTT LS FT SN ND")
        for p in DefiContent.phrases { XCTAssertTrue(p.matches(p.text)) }
    }

    func testProgressStepsStreakAndRewards() throws {
        let day = "2026-12-09"
        var progress = Progress()
        progress.attempts = [Attempt(cardID: "x", mode: .daily, correct: true, timeMs: 1000, points: 0, date: Date(), dailyKey: day)]
        XCTAssertEqual(DefiProgress.steps(progress, day: day), [true, false, false])
        progress.defi = [day: DefiDay(grid: DefiResult(timeMs: 60_000), phrase: DefiResult(timeMs: 30_000, hints: 1))]
        XCTAssertTrue(DefiProgress.complete(progress, day: day))
        XCTAssertEqual(DefiProgress.streak(progress, today: day), 1)
        XCTAssertEqual(DefiProgress.streak(progress, today: "2026-12-10"), 1)
        XCTAssertEqual(DefiProgress.streak(progress, today: "2026-12-11"), 0)
        XCTAssertEqual(DefiProgress.completedDays(progress), 1)
        XCTAssertEqual(VowelColor.next(done: 1), .mint)
        XCTAssertEqual(DefiProgress.week(day).first, "2026-12-07")
        XCTAssertEqual(DefiProgress.week(day).last, "2026-12-13")
        let merged = DefiDay(grid: DefiResult(timeMs: 50_000)).merged(with: DefiDay(grid: DefiResult(timeMs: 40_000), phrase: DefiResult(timeMs: 10_000)))
        XCTAssertEqual(merged.grid?.timeMs, 40_000)
        XCTAssertEqual(merged.phrase?.timeMs, 10_000)
        let round = try JSONDecoder().decode(Progress.self, from: JSONEncoder().encode(progress))
        XCTAssertEqual(round.defi, progress.defi)
    }

    func testRankOrdersTheDayThenTheTime() {
        let a = DefiSchedule.rank(day: "2026-12-09", timeMs: 45_000)!
        let b = DefiSchedule.rank(day: "2026-12-09", timeMs: 46_000)!
        let c = DefiSchedule.rank(day: "2026-12-10", timeMs: 4_000)!
        XCTAssertTrue(a < b && b < c)
        XCTAssertEqual(a, DefiSchedule.dayBase("2026-12-09")! + 45_000)
    }

    func testWordHintSkipsWordsAlreadyTyped() {
        let phrase = DefiPhrase(text: "La vérité sort de la bouche des enfants", moral: "")
        XCTAssertEqual(phrase.rightWords("LA"), 1)
        XCTAssertEqual(phrase.rightWords("la verite s"), 2)
        XCTAssertEqual(phrase.rightWords("LE"), 0)
        // Typed "LA": the first word hint gives VÉRITÉ, not LA again.
        XCTAssertEqual(phrase.nextWords(shown: 0, answer: "LA"), 2)
        XCTAssertEqual(phrase.nextWords(shown: 0, answer: ""), 1)
        XCTAssertEqual(phrase.nextWords(shown: 2, answer: "LA"), 3)
        XCTAssertEqual(phrase.nextWords(shown: 8, answer: "LA"), 8)
    }
}
