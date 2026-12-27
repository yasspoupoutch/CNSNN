import XCTest
import UIKit

/// App Store screenshots, run only by the "CNSNN - Captures App Store" workflow
/// (.github/workflows/ios-screenshots.yml). `--screenshots` fills the app with an invented profile,
/// rankings and challenges (App/Services/ScreenshotDemo.swift); every word on screen is a public
/// Classique card.
final class CNSNNScreenshotTests: XCTestCase {
    @MainActor func testAppStoreScreenshots() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--screenshots", "--mode-seed=7", "--pseudo", "Camille"]
        app.launch()

        // Onboarding, as in CNSNNUITests.

        // 1. Accueil: today's word found, Léa's challenge, the modes and their records.
        let ranking = app.buttons["Classement"]
        XCTAssertTrue(ranking.waitForExistence(timeout: 10))
        dismissKeyboardIfNeeded(app)
        capture("01-accueil")

        // 2. A Classique game in progress: the consonants, and an answer begun with its vowels in gold.
        let classic = tile(app, "Classique")
        XCTAssertTrue(classic.waitForExistence(timeout: 5))
        classic.tap()
        let launch = app.buttons["Lancer une partie"]
        XCTAssertTrue(launch.waitForExistence(timeout: 5))
        launch.tap()
        let close = app.buttons["Fermer"]
        XCTAssertTrue(close.waitForExistence(timeout: 10))
        XCTAssertTrue(app.buttons["Valider"].waitForExistence(timeout: 5))
        for letter in ["P", "A", "P", "I", "L"] { app.buttons[letter].firstMatch.tap() }
        capture("02-partie")
        close.tap()

        // 3. Classement: today's Mot du jour, "vous" among the others.
        XCTAssertTrue(ranking.waitForExistence(timeout: 10))
        ranking.tap()
        // Each row reads as one element ("1er, Léa, sans faute, 0:21").
        let first = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", "Léa")).firstMatch
        XCTAssertTrue(first.waitForExistence(timeout: 10))
        capture("03-classement")

        // 4. Mes stats: the official totals, the level and the tiles.
        let mine = app.buttons["Mes stats"]
        XCTAssertTrue(mine.waitForExistence(timeout: 5))
        mine.tap()
        XCTAssertTrue(app.staticTexts["Statistiques"].waitForExistence(timeout: 5))
        capture("04-stats")

        // 5. Sprint in play, its clock running.
        app.buttons["Jouer"].firstMatch.tap()
        let sprint = tile(app, "Sprint")
        XCTAssertTrue(sprint.waitForExistence(timeout: 10))
        sprint.tap()
        let skip = app.buttons["Passer ce mot, 5 secondes de pénalité"]
        XCTAssertTrue(skip.waitForExistence(timeout: 10))
        capture("05-sprint", settle: 3)
        app.buttons["Quitter"].tap()
        let stop = app.buttons["Arrêter le sprint"]
        XCTAssertTrue(stop.waitForExistence(timeout: 5))
        stop.tap()
        let home = app.buttons["Accueil"]
        XCTAssertTrue(home.waitForExistence(timeout: 10))
        home.tap()

        // 6. Profil.
        let profile = app.buttons["Profil"]
        XCTAssertTrue(profile.waitForExistence(timeout: 10))
        profile.tap()
        XCTAssertTrue(app.staticTexts["Camille"].firstMatch.waitForExistence(timeout: 5))
        capture("06-profil")
    }

    /// The live duel's pictures (`--duel-demo`, App/State/LiveDuelSession.swift): the Duel screen and its ranking,
    /// the search, the 3-2-1, both players moving forward, the result, and the link for a friend.
    @MainActor func testDuelScreenshots() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--screenshots", "--duel-demo", "--mode-seed=7", "--pseudo", "Camille"]
        app.launch()
        XCTAssertTrue(app.buttons["Classement"].waitForExistence(timeout: 10))
        dismissKeyboardIfNeeded(app)

        let tile = app.buttons["duelCard"]
        XCTAssertTrue(tile.waitForExistence(timeout: 10))
        // The crowns: last week's number 1 on the daily card, the last tournament's winner on TOURNOI.
        XCTAssertTrue(app.descendants(matching: .any)["weekCrown"].firstMatch.waitForExistence(timeout: 10))
        capture("duel-09-couronne")
        app.swipeUp()
        capture("duel-00-accueil")

        // The weekly tournament (an invented one, TournamentDemo): my match of the day, then the bracket.
        let cup = app.buttons["tournamentCard"]
        XCTAssertTrue(cup.waitForExistence(timeout: 5))
        cup.tap()
        XCTAssertTrue(app.staticTexts.containing(NSPredicate(format: "label BEGINSWITH %@", "Si vous gagnez")).firstMatch.waitForExistence(timeout: 10))
        capture("duel-10-tournoi")
        app.swipeUp(); app.swipeUp()
        capture("duel-11-tableau")
        app.buttons["Fermer"].firstMatch.tap()
        XCTAssertTrue(tile.waitForExistence(timeout: 10))
        tile.tap()
        let random = app.buttons["liveRandom"]
        XCTAssertTrue(random.waitForExistence(timeout: 5))
        capture("duel-01-ecran")
        app.buttons["duelRanking"].tap()
        XCTAssertTrue(app.descendants(matching: .any)["duelMyLine"].firstMatch.waitForExistence(timeout: 5))
        capture("duel-12-classement")
        app.buttons["Retour"].tap()
        XCTAssertTrue(random.waitForExistence(timeout: 5))
        random.tap()
        XCTAssertTrue(app.staticTexts["Recherche d’un adversaire…"].waitForExistence(timeout: 10))
        capture("duel-02-recherche", settle: 1)
        let emote = app.buttons["emote-facile"]
        XCTAssertTrue(emote.waitForExistence(timeout: 10))
        // Not before the lightning is over.
        expectation(for: NSPredicate(format: "isHittable == true"), evaluatedWith: emote)
        waitForExpectations(timeout: 5)
        emote.tap()
        capture("duel-03-compte-a-rebours", settle: 0.8)
        XCTAssertTrue(app.buttons["Valider"].waitForExistence(timeout: 10))
        capture("duel-04-partie", settle: 6)
        capture("duel-05-partie-suite", settle: 6)
        XCTAssertTrue(app.buttons["rematch"].waitForExistence(timeout: 20))
        capture("duel-06-resultat")
        app.buttons["Quitter"].tap()

        let friend = app.buttons["liveFriend"]
        XCTAssertTrue(friend.waitForExistence(timeout: 5))
        friend.tap()
        let link = app.buttons["liveLink"]
        XCTAssertTrue(link.waitForExistence(timeout: 5))
        app.buttons["modeChrono"].tap()
        capture("duel-07-ami")
        link.tap()
        XCTAssertTrue(app.staticTexts["Envoyez ce code à un ami"].waitForExistence(timeout: 10))
        capture("duel-08-lien")
    }

    /// The minute's duel (`--duel-chrono`): the last 20 seconds, then its result.
    @MainActor func testDuelChronoScreenshots() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--screenshots", "--duel-demo", "--duel-chrono", "--mode-seed=7", "--pseudo", "Camille"]
        app.launch()
        XCTAssertTrue(app.buttons["Classement"].waitForExistence(timeout: 10))
        dismissKeyboardIfNeeded(app)
        let tile = app.buttons["duelCard"]
        XCTAssertTrue(tile.waitForExistence(timeout: 10))
        app.swipeUp()
        tile.tap()
        let random = app.buttons["liveRandom"]
        XCTAssertTrue(random.waitForExistence(timeout: 5))
        random.tap()
        XCTAssertTrue(app.buttons["duelSkip"].waitForExistence(timeout: 10))
        capture("duel-13-chrono", settle: 6)
        XCTAssertTrue(app.buttons["rematch"].waitForExistence(timeout: 40))
        capture("duel-14-chrono-resultat")
    }

    /// The App Store preview video: the workflow films the simulator during this test and keeps the
    /// 30 seconds that follow the "PREVIEW_START" line. Same invented data as the screenshots.
    @MainActor func testAppPreview() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--screenshots", "--mode-seed=7", "--pseudo", "Camille"]
        app.launch()
        XCTAssertTrue(app.buttons["Classement"].waitForExistence(timeout: 10))
        dismissKeyboardIfNeeded(app)
        Thread.sleep(forTimeInterval: 1)
        print("PREVIEW_START \(Date().timeIntervalSince1970)")

        // The home page, then a Classique game: PPLLN, typed letter by letter, is PAPILLON.
        Thread.sleep(forTimeInterval: 2.5)
        tile(app, "Classique").tap()
        let launch = app.buttons["Lancer une partie"]
        XCTAssertTrue(launch.waitForExistence(timeout: 5))
        launch.tap()
        XCTAssertTrue(app.buttons["Valider"].waitForExistence(timeout: 10))
        Thread.sleep(forTimeInterval: 1.5)
        type(app, "PAPILLON")
        app.buttons["Valider"].tap()
        Thread.sleep(forTimeInterval: 3)
        let home = app.buttons["Retour à l’accueil"]
        XCTAssertTrue(home.waitForExistence(timeout: 5))
        home.tap()

        // Sprint: MNGST is MANGOUSTE, then the clock runs on.
        let sprint = tile(app, "Sprint")
        XCTAssertTrue(sprint.waitForExistence(timeout: 10))
        sprint.tap()
        XCTAssertTrue(app.buttons["Valider"].waitForExistence(timeout: 10))
        Thread.sleep(forTimeInterval: 1)
        type(app, "MANGOUSTE")
        app.buttons["Valider"].tap()
        Thread.sleep(forTimeInterval: 3)
        app.buttons["Quitter"].tap()
        let stop = app.buttons["Arrêter le sprint"]
        XCTAssertTrue(stop.waitForExistence(timeout: 5))
        stop.tap()
        let back = app.buttons["Accueil"]
        XCTAssertTrue(back.waitForExistence(timeout: 10))
        back.tap()

        // Today's ranking, then the week's.
        let ranking = app.buttons["Classement"]
        XCTAssertTrue(ranking.waitForExistence(timeout: 10))
        ranking.tap()
        Thread.sleep(forTimeInterval: 3)
        let week = app.buttons["Semaine"]
        if week.waitForExistence(timeout: 3) { week.tap() }
        Thread.sleep(forTimeInterval: 3)
        print("PREVIEW_END \(Date().timeIntervalSince1970)")
    }

    /// The longest expression of the game on a small iPhone (mots-longs-ios.yml): the consonants on several
    /// lines, the vowels placed by the hints, the whole answer typed, then the word revealed. Nothing cut.
    @MainActor func testLongExpressions() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--classic-card=seed-questcequonafaitaubondieu", "--mode-seed=7", "--pseudo", "Camille"]
        app.launch()
        // One welcome screen since the automatic pseudo: no pseudo to type, no box to tick.
        XCTAssertTrue(app.buttons["Stats"].waitForExistence(timeout: 10))
        dismissKeyboardIfNeeded(app)

        let classic = tile(app, "Classique")
        XCTAssertTrue(classic.waitForExistence(timeout: 10))
        classic.tap()
        let launch = app.buttons["Lancer une partie"]
        XCTAssertTrue(launch.waitForExistence(timeout: 5))
        launch.tap()
        XCTAssertTrue(app.buttons["Valider"].waitForExistence(timeout: 10))
        capture("mots-longs-1-consonnes")
        let hint = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Indice'")).firstMatch
        for _ in 0..<2 where hint.exists { hint.tap(); Thread.sleep(forTimeInterval: 1) }
        let letter = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Lettre'")).firstMatch
        for _ in 0..<2 where letter.waitForExistence(timeout: 2) { letter.tap(); Thread.sleep(forTimeInterval: 1) }
        capture("mots-longs-2-lettres")
        type(app, "QUESTCEQUONAFAITAUBONDIEU")
        capture("mots-longs-3-reponse")
        app.buttons["Valider"].tap()
        capture("mots-longs-4-trouve", settle: 4)
    }

    /// Every main screen fits the device without scrolling: run by the "CNSNN - Écrans iPhone et iPad"
    /// workflow (.github/workflows/ios-ecrans.yml) on a small iPhone, a big iPhone and iPads (portrait,
    /// then landscape). The pictures are kept so a person can look at them.
    @MainActor func testScreenFit() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--screenshots", "--mode-seed=7", "--pseudo", "Camille"]
        app.launch()
        let iPad = UIDevice.current.userInterfaceIdiom == .pad
        if iPad { XCUIDevice.shared.orientation = .portrait }

        // 2. Home, the tab bar reachable.
        XCTAssertTrue(app.buttons["Classement"].waitForExistence(timeout: 10))
        assertOnScreen(app, app.buttons["Profil"], "barre d’onglets")
        capture("02-accueil")

        // 3. Classique: clue, letters and the whole keyboard on screen.
        playClassic(app, name: "03-classique")

        // 4. Sprint.
        let sprint = tile(app, "Sprint")
        XCTAssertTrue(sprint.waitForExistence(timeout: 10))
        sprint.tap()
        XCTAssertTrue(app.buttons["Valider"].waitForExistence(timeout: 10))
        assertKeyboardOnScreen(app)
        capture("04-sprint", settle: 2)
        // 1.7.2 (Yasin 22 Dec): 3 words passed, then the end card shows each one with its hint.
        let pass = app.buttons["Passer ce mot, 5 secondes de pénalité"]
        for _ in 0..<3 where pass.waitForExistence(timeout: 5) { pass.tap(); sleep(1) }
        app.buttons["Quitter"].tap()
        let stop = app.buttons["Arrêter le sprint"]
        XCTAssertTrue(stop.waitForExistence(timeout: 5))
        stop.tap()
        let home = app.buttons["Accueil"]
        XCTAssertTrue(home.waitForExistence(timeout: 10))
        capture("04b-sprint-fin-indices", settle: 3)
        home.tap()

        // 5. Profil.
        let profile = app.buttons["Profil"]
        XCTAssertTrue(profile.waitForExistence(timeout: 10))
        profile.tap()
        capture("05-profil")

        // 6. iPad turned sideways: home and a game again.
        guard iPad else { return }
        XCUIDevice.shared.orientation = .landscapeLeft
        app.buttons["Jouer"].firstMatch.tap()
        XCTAssertTrue(app.buttons["Classement"].waitForExistence(timeout: 10))
        assertOnScreen(app, app.buttons["Profil"], "barre d’onglets (paysage)")
        capture("06-accueil-paysage", settle: 2)
        playClassic(app, name: "07-classique-paysage")
        XCUIDevice.shared.orientation = .portrait
    }

    /// The Défi games on every screen size (Yasin, 5 Dec 2026, iPhone and Galaxy S9): the Grille du jour shows its
    /// grid, its last clue and the hint button without scrolling; once every word is found, the mystery word's
    /// answer line and the keyboard; the Phrase du jour its keyboard.
    @MainActor func testDefiFit() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--screenshots", "--mode-seed=7", "--pseudo", "Camille"]
        app.launch()
        if UIDevice.current.userInterfaceIdiom == .pad { XCUIDevice.shared.orientation = .portrait }
        openDefi(app, step: 1)
        XCTAssertTrue(app.buttons["grid.hint"].waitForExistence(timeout: 10))
        assertOnScreen(app, app.buttons["grid.hint"], "Grille : bouton Indice")
        assertOnScreen(app, app.descendants(matching: .any)["grid.clue.last"], "Grille : dernier indice")
        capture("20-grille")
        app.buttons["Fermer"].firstMatch.tap()
        openDefi(app, step: 2)
        XCTAssertTrue(app.buttons["Valider"].waitForExistence(timeout: 10))
        assertOnScreen(app, app.buttons["Valider"], "Phrase : Valider")
        capture("22-phrase")

        // Every word found: the answer line and Valider on screen.
        app.terminate()
        app.launchArguments += ["--grid-solved"]
        app.launch()
        openDefi(app, step: 1)
        let answer = app.descendants(matching: .any)["grid.answer"]
        XCTAssertTrue(answer.waitForExistence(timeout: 10))
        assertOnScreen(app, answer, "Mot mystère : ligne de réponse")
        assertOnScreen(app, app.buttons["Valider"], "Mot mystère : Valider")
        capture("21-grille-mot-mystere")
    }

    /// The home top cards and the Défi games with the LONGEST mystery word and phrase (`--defi-longest`), first before
    /// they are played (a long word typed in each answer), then once done: the 3 cards keep about the Mot du jour's
    /// height and the modes start on screen (Yasin, 5 Dec 23h23-23h40). Pictures 18-33, looked at before every build.
    @MainActor func testHomeDefiDone() {
        continueAfterFailure = false
        let app = XCUIApplication()
        let base = ["--uitesting", "--screenshots", "--mode-seed=7", "--pseudo", "Camille", "--defi-longest"]
        // 1. Before: the home cards, then a long word typed as the mystery word and the start of the phrase typed.
        app.launchArguments = base + ["--grid-solved"]
        app.launch()
        if UIDevice.current.userInterfaceIdiom == .pad { XCUIDevice.shared.orientation = .portrait }
        let tabs = app.buttons["home.tab.0"]
        XCTAssertTrue(tabs.waitForExistence(timeout: 10))
        sleep(1)
        showTopTab(app, 1); capture("18-accueil-phrase-avant")
        showTopTab(app, 2); capture("19-accueil-grille-avant")
        openDefi(app, step: 1)
        XCTAssertTrue(app.buttons["Valider"].waitForExistence(timeout: 10))
        typeIfPresent(app, "ABCDEFGHIJKLMNOP")
        capture("26-mot-mystere-long-tape")
        app.buttons["Fermer"].firstMatch.tap()
        openDefi(app, step: 2)
        XCTAssertTrue(app.buttons["Valider"].waitForExistence(timeout: 10))
        typeIfPresent(app, "A LA CHANDELEUR LHIVER SE MEURT OU PREND VIGUEUR")
        capture("27-phrase-longue-tapee")
        app.buttons["Fermer"].firstMatch.tap()
        app.terminate()
        // 2. Done: the 3 home cards, then the Défi tab.
        app.launchArguments = base + ["--defi-done"]
        app.launch()
        XCTAssertTrue(app.buttons["home.tab.0"].waitForExistence(timeout: 10))
        sleep(1)
        capture("30-accueil-mot-du-jour")
        showTopTab(app, 1); capture("31-accueil-phrase")
        showTopTab(app, 2); capture("32-accueil-grille")
        let tab = app.buttons["Défi"].firstMatch
        XCTAssertTrue(tab.waitForExistence(timeout: 10))
        tab.tap()
        sleep(1)
        capture("33-defi-fini")
        // 3. 1.7.2 (Yasin 22 Dec): the whole défi done, its result leads into Classique.
        let gridRow = app.descendants(matching: .any)["defi.done.1"]
        XCTAssertTrue(gridRow.waitForExistence(timeout: 10))
        gridRow.tap()
        let next = app.buttons["defi.result.next"]
        XCTAssertTrue(next.waitForExistence(timeout: 10))
        XCTAssertEqual(next.label, "Jouer en Classique")
        capture("34-fin-defi-jouer-en-classique")
        next.tap()
        sleep(2)
        capture("35-classique-apres-defi")
    }

    /// The end of a Grille: the place counted up in the middle of the screen, the result card blurred behind
    /// (Yasin, 6 Dec: it sat low and the card showed through). Picture 28.
    @MainActor func testDefiCelebration() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--screenshots", "--mode-seed=7", "--pseudo", "Camille", "--defi-celebrate"]
        app.launch()
        openDefi(app, step: 1)
        XCTAssertTrue(app.staticTexts["Vous êtes"].waitForExistence(timeout: 10), "classement non affiché")
        sleep(2)
        capture("28-grille-classement")
    }

    /// The top card's tab (0 Mot, 1 Phrase, 2 Grille), tapped like a player would.
    @MainActor private func showTopTab(_ app: XCUIApplication, _ index: Int) {
        let tab = app.buttons["home.tab.\(index)"]
        XCTAssertTrue(tab.waitForExistence(timeout: 10))
        tab.tap()
        sleep(1)
    }

    /// Taps letters on the game keyboard; a missing key is skipped.
    @MainActor private func typeIfPresent(_ app: XCUIApplication, _ letters: String) {
        for letter in letters {
            let key = app.buttons[letter == " " ? "Espace" : String(letter)].firstMatch
            if key.exists && key.isHittable { key.tap() }
        }
    }

    @MainActor private func openDefi(_ app: XCUIApplication, step: Int) {
        let tab = app.buttons["Défi"].firstMatch
        XCTAssertTrue(tab.waitForExistence(timeout: 10))
        tab.tap()
        let open = app.descendants(matching: .any)["defi.open.\(step)"]
        XCTAssertTrue(open.waitForExistence(timeout: 10), "défi \(step) absent")
        open.tap()
    }

    /// The real screens the reward mockups are drawn on (thread "Rendre les récompenses compréhensibles",
    /// 13 Dec 2026): home, a Classique word being typed, the word found, then Profil.
    @MainActor func testRewardScreens() {
        continueAfterFailure = true
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--screenshots", "--mode-seed=7", "--pseudo", "Camille"]
        app.launch()
        XCTAssertTrue(app.buttons["Classement"].waitForExistence(timeout: 10))
        capture("40-accueil")
        // The Mot du jour's end screen (today's word already found in the demo), then the ranking.
        let daily = app.descendants(matching: .any)["dailyResult"].firstMatch
        if daily.waitForExistence(timeout: 5) {
            daily.tap(); capture("48-mot-du-jour-fin", settle: 3)
            for name in ["Terminer", "Fermer", "OK"] where app.buttons[name].firstMatch.exists { app.buttons[name].firstMatch.tap(); break }
            Thread.sleep(forTimeInterval: 1)
        }
        let ranking = app.buttons["Classement"]
        if ranking.waitForExistence(timeout: 10) { ranking.tap(); capture("49-classement", settle: 2.5) }
        return
        let classic = tile(app, "Classique")
        XCTAssertTrue(classic.waitForExistence(timeout: 10))
        classic.tap()
        capture("41-classique-choix")
        let launch = app.buttons["Lancer une partie"]
        XCTAssertTrue(launch.waitForExistence(timeout: 5))
        launch.tap()
        XCTAssertTrue(app.buttons["Valider"].waitForExistence(timeout: 10))
        capture("42-classique-vide")
        for letter in ["P", "A", "P", "I", "L"] { app.buttons[letter].firstMatch.tap() }
        capture("43-classique-tape")
        for letter in ["L", "O", "N"] { app.buttons[letter].firstMatch.tap() }
        app.buttons["Valider"].tap()
        capture("44-classique-trouve", settle: 0.6)
        capture("45-classique-trouve-fin", settle: 2.5)
        for name in ["Fermer", "Accueil", "Terminer"] where app.buttons[name].firstMatch.exists {
            app.buttons[name].firstMatch.tap(); Thread.sleep(forTimeInterval: 1)
        }
        let profile = app.buttons["Profil"]
        if profile.waitForExistence(timeout: 10) { profile.tap(); capture("46-profil") }
        app.swipeUp(); capture("47-profil-bas")
    }

    @MainActor private func playClassic(_ app: XCUIApplication, name: String) {
        let classic = tile(app, "Classique")
        XCTAssertTrue(classic.waitForExistence(timeout: 10))
        classic.tap()
        let launch = app.buttons["Lancer une partie"]
        XCTAssertTrue(launch.waitForExistence(timeout: 5))
        launch.tap()
        let close = app.buttons["Fermer"]
        XCTAssertTrue(close.waitForExistence(timeout: 10))
        XCTAssertTrue(app.buttons["Valider"].waitForExistence(timeout: 5))
        for letter in ["P", "A", "P", "I", "L"] { app.buttons[letter].firstMatch.tap() }
        assertKeyboardOnScreen(app)
        assertOnScreen(app, close, "Fermer")
        capture(name)
        close.tap()
    }

    @MainActor private func assertKeyboardOnScreen(_ app: XCUIApplication) {
        for key in ["A", "P", "W", "Valider", "Effacer"] {
            assertOnScreen(app, app.buttons[key].firstMatch, "touche \(key)")
        }
    }

    /// The element is drawn whole inside the window, so nobody has to scroll to reach it.
    @MainActor private func assertOnScreen(_ app: XCUIApplication, _ element: XCUIElement, _ what: String,
                                           file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertTrue(element.waitForExistence(timeout: 5), "\(what) absent", file: file, line: line)
        let window = app.windows.firstMatch.frame
        let frame = element.frame
        XCTAssertTrue(window.insetBy(dx: -1, dy: -1).contains(frame),
                      "\(what) dépasse de l’écran : \(frame) hors de \(window)", file: file, line: line)
        XCTAssertTrue(element.isHittable, "\(what) pas touchable", file: file, line: line)
    }

    /// Types a word on the game's own keyboard, at a pace a viewer can follow.
    @MainActor private func type(_ app: XCUIApplication, _ word: String) {
        for letter in word {
            app.buttons[String(letter)].firstMatch.tap()
            Thread.sleep(forTimeInterval: 0.25)
        }
    }

    /// A mode tile of the home page ("Sprint. 90 secondes…").
    @MainActor private func tile(_ app: XCUIApplication, _ title: String) -> XCUIElement {
        app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", title + ".")).firstMatch
    }

    @MainActor private func dismissKeyboardIfNeeded(_ app: XCUIApplication) {
        guard app.keyboards.count > 0 else { return }
        app.swipeDown(velocity: .fast)
    }

    /// Waits for the animations to settle, then keeps the whole screen in the test results.
    /// The Mot d'or screen (its keyboard ran off both sides on Yasin's iPhone, 6 Dec): keyboard and hint on
    /// screen, then the three hints like the Mot du jour (vowels, sentence, one vowel placed).
    @MainActor func testGoldWordFit() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--screenshots", "--pseudo", "Camille", "--gold-screen"]
        app.launch()
        if UIDevice.current.userInterfaceIdiom == .pad { XCUIDevice.shared.orientation = .portrait }
        let hint = app.buttons["gold.hint"]
        XCTAssertTrue(hint.waitForExistence(timeout: 10))
        for key in ["A", "P", "Valider"] { assertOnScreen(app, app.buttons[key].firstMatch, "Mot d’or : touche \(key)") }
        assertOnScreen(app, hint, "Mot d’or : bouton Indice")
        capture("34-mot-dor")
        hint.tap(); sleep(1); hint.tap(); sleep(1); hint.tap()
        XCTAssertTrue(app.staticTexts["« Il monte la garde. »"].waitForExistence(timeout: 5))
        assertOnScreen(app, app.buttons["Valider"].firstMatch, "Mot d’or : Valider après les indices")
        capture("35-mot-dor-indices")
    }

    /// Build 59 feedback (Yasin 15 Dec): the badge coin (turning, front, under the finger), the buttons of the
    /// moments, the tutorial laid out from the top and its short "Bravo".
    /// 1.7.1 (build 60 feedback): a new player's home: locked cards on one line, "NOUVEAU"/"En cours" in the footer,
    /// the Mot d'or gift still to earn in the week.
    @MainActor func testNewPlayerHome() {
        continueAfterFailure = true
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--screenshots", "--pseudo", "Camille", "--new-player"]
        app.launch()
        XCTAssertTrue(app.buttons["Classement"].waitForExistence(timeout: 10))
        capture("57-accueil-nouveau-haut", settle: 1.5)
        app.swipeUp()
        capture("58-accueil-nouveau-modes", settle: 1)
        let gift = app.descendants(matching: .any)["gold.gift.locked"].firstMatch
        app.swipeDown()
        if gift.waitForExistence(timeout: 3) { gift.tap(); capture("59-cadeau-a-gagner", settle: 0.5) }
    }

    @MainActor func testMomentsAndTutorial() {
        continueAfterFailure = true
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--screenshots", "--pseudo", "Camille", "--moment-demo"]
        app.launch()
        capture("50-badge-tour", settle: 2.2)
        _ = app.buttons["badge.close"].waitForExistence(timeout: 15)
        capture("51-badge-face", settle: 1)
        let coin = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.35))
        coin.press(forDuration: 0.1, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.62, dy: 0.35)))
        capture("52-badge-doigt", settle: 0.15)
        let close = app.buttons["badge.close"]
        if close.waitForExistence(timeout: 8) { close.tap() }
        // 1.7.2: "Vos badges", the gauge climbs, the ladder runs to Légende and back.
        capture("52b-vos-badges", settle: 1.8)
        let ladderClose = app.buttons["badge.ladder.close"]
        if ladderClose.waitForExistence(timeout: 10) { sleep(6); ladderClose.tap() }
        XCTAssertTrue(app.buttons["moment.play"].waitForExistence(timeout: 8))
        capture("53-survie-debloquee", settle: 2.5)
        app.terminate()
        let tuto = XCUIApplication()
        tuto.launchArguments = ["--uitesting", "--tutorial"]
        tuto.launch()
        XCTAssertTrue(tuto.staticTexts["« La saison des fleurs. »"].waitForExistence(timeout: 8))
        capture("54-tuto-mot-1", settle: 0.5)
        for letter in "PRINTEMPS" { tuto.buttons[String(letter)].firstMatch.tap() }
        tuto.buttons["Valider"].firstMatch.tap()
        capture("55-tuto-bravo", settle: 0.2)
        XCTAssertTrue(tuto.buttons["tutorial.hint"].waitForExistence(timeout: 6))
        capture("56-tuto-mot-2", settle: 1)
    }

    @MainActor private func capture(_ name: String, settle: TimeInterval = 1.5) {
        Thread.sleep(forTimeInterval: settle)
        let attachment = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
