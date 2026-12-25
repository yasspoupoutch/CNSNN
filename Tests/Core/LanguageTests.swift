import XCTest
@testable import CNSNNCore

/// 2.0: the English cards and the language of Sprint and Survie.
final class LanguageTests: XCTestCase {
    func testEnglishCardsAreReady() {
        let cards = EnglishCards.all
        XCTAssertGreaterThanOrEqual(cards.count, 2000)
        XCTAssertEqual(Set(cards.map(\.id)).count, cards.count, "One card per word")
        for card in cards {
            XCTAssertTrue(card.id.hasPrefix("en-"), card.id)
            XCTAssertFalse(WordEngine.consonants(card.wordFull).isEmpty, card.wordFull)
            XCTAssertFalse(WordEngine.vowels(card.wordFull).isEmpty, card.wordFull)
            XCTAssertNotEqual(card.category, .football, card.wordFull)
        }
        let french = Set(ModeCatalogue.cards.map(\.id))
        XCTAssertTrue(french.isDisjoint(with: cards.map(\.id)))
    }

    func testSprintAndSurvieDrawTheChosenLanguage() {
        XCTAssertTrue(SprintGame(seed: 7, language: .en).card?.id.hasPrefix("en-") == true)
        XCTAssertTrue(SurvivalGame(seed: 7, language: .en).card?.id.hasPrefix("en-") == true)
        XCTAssertFalse(SprintGame(seed: 7).card?.id.hasPrefix("en-") ?? true)
        // A French game is saved exactly as before 2.0, and an older save stays French.
        let saved = try! JSONEncoder().encode(SprintGame(seed: 7))
        XCTAssertFalse(String(decoding: saved, as: UTF8.self).contains("language"))
        XCTAssertNil(try! JSONDecoder().decode(SprintGame.self, from: saved).language)
        var english = SurvivalGame(seed: 7, language: .en)
        english.skip()
        let reloaded = try! JSONDecoder().decode(SurvivalGame.self, from: JSONEncoder().encode(english))
        XCTAssertEqual(reloaded.language, .en)
        XCTAssertTrue(reloaded.card?.id.hasPrefix("en-") == true)
    }

    func testEnglishDoubleSensAndPhrases() {
        XCTAssertGreaterThanOrEqual(EnglishDuos.all.count, 30)
        for duo in EnglishDuos.all {
            XCTAssertEqual(WordEngine.consonants(duo.first.word), WordEngine.consonants(duo.second.word), duo.id)
            XCTAssertTrue(duo.id.hasPrefix("en-duo-"), duo.id)
        }
        let game = DuoGame(seed: 3, language: .en)
        XCTAssertTrue(game.duos.allSatisfy { $0.id.hasPrefix("en-duo-") })
        XCTAssertFalse(DuoGame(seed: 3).duos.contains { $0.id.hasPrefix("en-") })
        XCTAssertGreaterThanOrEqual(DefiContent.englishPhrases.count, 50)
        XCTAssertGreaterThanOrEqual(DefiContent.englishGrids.count, 50)
    }

    func testStoredLanguage() {
        XCTAssertEqual(GameLanguage.stored(nil), .fr)
        XCTAssertEqual(GameLanguage.stored("en"), .en)
        XCTAssertEqual(GameLanguage.stored("xx"), .fr)
        XCTAssertEqual(GameLanguage.en.builtInCards.count, EnglishCards.all.count)
        // No choice yet: the phone's language.
        XCTAssertEqual(GameLanguage.resolve(stored: nil, preferred: ["en-GB", "fr-FR"]), .en)
        XCTAssertEqual(GameLanguage.resolve(stored: nil, preferred: ["fr-FR"]), .fr)
        XCTAssertEqual(GameLanguage.resolve(stored: nil, preferred: ["es-ES"]), .fr)
        XCTAssertEqual(GameLanguage.resolve(stored: nil, preferred: []), .fr)
        XCTAssertEqual(GameLanguage.resolve(stored: "fr", preferred: ["en-US"]), .fr)
    }
}
