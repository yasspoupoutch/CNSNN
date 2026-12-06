import XCTest
@testable import CNSNNCore
final class NameFilterTests: XCTestCase {
    func testOffensivePseudosAreRefused() {
        for name in ["Connard", "gros c0nnard", "P.U.T.A.I.N", "Bâtard 93", "FDP", "pute", "Nazi", "S4lope", "ta gueule", "TA GUEULE", "t@ gueul3", "Ta mère", "Débile", "tg"] {
            XCTAssertFalse(NameFilter.isAllowed(name), name)
        }
    }
    func testOrdinaryPseudosStay() {
        for name in ["Monique", "Computer", "Nazim", "Constance", "Pedro", "Yasin", "Poupoutch", "Violette", "Montenegro", "Alexandre", "Gueuleton", "Culture", "Tamara", "Raton laveur", "Constantin"] {
            XCTAssertTrue(NameFilter.isAllowed(name), name)
        }
    }
    func testAutomaticPseudo() {
        for _ in 0..<200 {
            let name = NameFilter.automatic()
            XCTAssertTrue(NameFilter.isAutomatic(name), name)
            XCTAssertTrue(NameFilter.isAllowed(name), name)
            XCTAssertTrue((2...20).contains(name.count), name)
        }
        for name in ["Joueur", "Joueur123", "Joueur123456", "joueur4821", "Joueur48a1", "Camille", "Joueur 4821"] {
            XCTAssertFalse(NameFilter.isAutomatic(name), name)
        }
    }
    func testPseudoOfferAfterFirstWordOrGame() {
        var progress = Progress()
        progress.username = "Joueur4821"
        XCTAssertFalse(progress.pseudoOfferDue(offered: false), "Nothing played yet")
        var missed = progress
        missed.attempts.append(Attempt(cardID: "x", mode: .classic, correct: false, timeMs: 1000, points: 0, date: Date()))
        XCTAssertTrue(missed.pseudoOfferDue(offered: false), "A first word, even missed")
        var sprint = progress
        sprint.recordMode(.sprint, best: [ModeStat.words: 0], add: [ModeStat.games: 1], device: "d")
        XCTAssertTrue(sprint.pseudoOfferDue(offered: false), "A first Sprint game, even with no word")
        var shown = progress
        shown.attempts.append(Attempt(cardID: "z", mode: .daily, correct: false, timeMs: 1000, points: 0, date: Date(), dailyKey: "2026-11-28"))
        XCTAssertTrue(shown.pseudoOfferDue(offered: false), "A Mot du jour finished, even shown by the last hint")
        progress.attempts.append(Attempt(cardID: "y", mode: .daily, correct: true, timeMs: 1000, points: 50, date: Date()))
        XCTAssertTrue(progress.pseudoOfferDue(offered: false))
        XCTAssertFalse(progress.pseudoOfferDue(offered: true), "Offered once only")
        progress.username = "Camille"
        XCTAssertFalse(progress.pseudoOfferDue(offered: false), "A chosen pseudo")
    }
}
