import XCTest
final class CNSNNUITests: XCTestCase {
    @MainActor func testLocalOnboardingAndNavigation() {
        let app = XCUIApplication()
        // With Noël's pictures (1.7) on the home page, the tab bar and the Défi tab: everything still works.
        app.launchArguments = ["--uitesting", "--pseudo", "Camille", "-cnsnn.previewHoliday", "noel"]
        app.launch()
        let start = app.buttons["C’est parti"]
        XCTAssertTrue(start.waitForExistence(timeout: 5))
        start.tap()
        XCTAssertTrue(app.buttons["Stats"].waitForExistence(timeout:5))
        app.buttons["Stats"].tap()
        XCTAssertTrue(app.staticTexts["Statistiques"].waitForExistence(timeout:5))
        app.buttons["Profil"].tap()
        XCTAssertTrue(app.staticTexts["Camille"].waitForExistence(timeout:5))
        // Profil > Proposer un mot opens the form in a sheet.
        app.buttons["profile.propose"].tap()
        XCTAssertTrue(app.staticTexts["Mes propositions"].waitForExistence(timeout:5))
        app.swipeDown(velocity: .fast)
        XCTAssertTrue(app.buttons["profile.propose"].waitForExistence(timeout:5))
        // Profil > Mes amis (1.7; no server in UI tests: the offline line).
        app.buttons["profile.friends"].tap()
        XCTAssertTrue(app.staticTexts["friends.offline"].waitForExistence(timeout:5))
        // Its page scrolls and refreshes when pulled down: it closes with its own button.
        app.buttons["Fermer"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["friends.offline"].waitForNonExistence(timeout: 5))
        XCTAssertTrue(app.buttons["profile.friends"].isHittable)
        // The Défi tab: its three steps, none played yet.
        app.buttons["Défi"].tap()
        XCTAssertTrue(app.buttons["defi.open.1"].waitForExistence(timeout:5))
        XCTAssertTrue(app.buttons["defi.open.2"].exists)
        app.buttons["Jouer"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["Mot du jour"].waitForExistence(timeout:5))
    }

    /// 1.7: a player of the previous versions opens the new one with a phone already full (history, old crowns,
    /// a stale Grille run): the home page and every tab open without crashing (1.6 crashed on Android at launch).
    @MainActor func testReturningPlayerOpensEveryTab() {
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--returning-player"]
        app.launch()
        XCTAssertTrue(app.staticTexts["Bonjour,"].waitForExistence(timeout: 10))
        XCTAssertTrue(app.buttons["tournamentCard"].waitForExistence(timeout: 5))
        app.buttons["Défi"].tap()
        XCTAssertTrue(app.buttons["defi.open.1"].waitForExistence(timeout: 5))
        app.buttons["Stats"].tap()
        XCTAssertTrue(app.staticTexts["Statistiques"].waitForExistence(timeout: 5))
        app.buttons["Profil"].tap()
        XCTAssertTrue(app.buttons["profile.friends"].waitForExistence(timeout: 5))
        app.buttons["Jouer"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["Bonjour,"].waitForExistence(timeout: 5))
    }

    /// First launch: no pseudo to type, no box to tick. The player plays as "Joueur…", and accepts the
    /// community rules only when choosing a pseudo.
    @MainActor func testFirstLaunchWithAutomaticPseudo() {
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting"]
        app.launch()
        let start = app.buttons["C’est parti"]
        XCTAssertTrue(start.waitForExistence(timeout:5))
        XCTAssertTrue(app.buttons["existing-account"].exists)
        start.tap()
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH 'Joueur'")).firstMatch.waitForExistence(timeout:5))
        // No rules sheet at launch.
        XCTAssertFalse(app.buttons["rules.accept"].waitForExistence(timeout:2))
        let choose = app.buttons["home.choose-pseudo"]
        XCTAssertTrue(choose.waitForExistence(timeout:5))
        choose.tap()
        // The rules come first, then the pseudo box.
        let accept = app.buttons["rules.accept"]
        XCTAssertTrue(accept.waitForExistence(timeout:5))
        accept.tap()
        let alert = app.alerts["Choisir mon pseudo"]
        XCTAssertTrue(alert.waitForExistence(timeout:5))
        alert.textFields.firstMatch.typeText("Camille")
        alert.buttons["Enregistrer"].tap()
        XCTAssertTrue(app.staticTexts["Camille"].firstMatch.waitForExistence(timeout:5))
        XCTAssertFalse(app.buttons["home.choose-pseudo"].exists)
    }

    /// Back from a first game (a Double sens with no pair found), the automatic pseudo is offered once:
    /// keeping it needs nothing; changing it asks to accept the community rules first.
    @MainActor func testPseudoOfferedAfterFirstGame() {
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--mode-seed=42"]
        app.launch()
        let start = app.buttons["C’est parti"]
        XCTAssertTrue(start.waitForExistence(timeout: 5))
        start.tap()
        let duo = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Double sens.")).firstMatch
        XCTAssertTrue(duo.waitForExistence(timeout: 5))
        XCTAssertFalse(app.staticTexts["Votre pseudo"].exists, "Nothing asked before a first game")
        duo.tap()
        for round in 1...5 {
            let skipRound = app.buttons["Passer la manche et voir les mots"]
            XCTAssertTrue(skipRound.waitForExistence(timeout: 5))
            skipRound.tap()
            let go = app.buttons[round == 5 ? "Voir le résultat" : "Manche suivante"]
            XCTAssertTrue(go.waitForExistence(timeout: 5))
            go.tap()
        }
        XCTAssertTrue(app.staticTexts["Partie terminée"].waitForExistence(timeout: 5))
        // Right over the result, not back on the home page.
        XCTAssertTrue(app.staticTexts["Votre pseudo"].waitForExistence(timeout: 5))
        let save = app.buttons["pseudo-offer.save"]
        XCTAssertEqual(save.label, "Garder ce pseudo")
        XCTAssertFalse(app.buttons["pseudo-offer.accept"].exists, "No box to tick while the pseudo is kept")
        let field = app.textFields["pseudo-offer.field"]
        field.tap()
        field.press(forDuration: 1.2)
        if app.menuItems["Select All"].waitForExistence(timeout: 2) { app.menuItems["Select All"].tap() }
        else if app.menuItems["Tout sélectionner"].exists { app.menuItems["Tout sélectionner"].tap() }
        field.typeText(XCUIKeyboardKey.delete.rawValue)
        field.typeText("Camille")
        XCTAssertTrue(app.buttons["pseudo-offer.accept"].waitForExistence(timeout: 3), "Changing the pseudo asks to accept the rules")
        XCTAssertFalse(save.isEnabled)
        app.buttons["pseudo-offer.accept"].tap()
        XCTAssertEqual(save.label, "Enregistrer")
        save.tap()
        XCTAssertFalse(app.staticTexts["Votre pseudo"].waitForExistence(timeout: 3))
        let home = app.buttons["Accueil"]
        XCTAssertTrue(home.waitForExistence(timeout: 5))
        home.tap()
        XCTAssertTrue(app.staticTexts["Camille"].firstMatch.waitForExistence(timeout: 5))
    }

    /// New install: nothing asked at launch; the ads measurement question once, back on the home page after a
    /// first game (nothing sent before "Oui"), then the switch in Profil.
    @MainActor func testAdMeasurementQuestionAndProfileSwitch() {
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--ask-ads", "--pseudo", "Camille", "--mode-seed=42"]
        app.launch()
        let alert = app.alerts["Aider CNSNN à se faire connaître ?"]
        let start = app.buttons["C’est parti"]
        XCTAssertTrue(start.waitForExistence(timeout: 8))
        XCTAssertFalse(alert.exists, "Nothing asked before playing")
        start.tap()
        let duo = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Double sens.")).firstMatch
        XCTAssertTrue(duo.waitForExistence(timeout: 5))
        XCTAssertFalse(alert.exists, "Nothing asked before a first game")
        duo.tap()
        for round in 1...5 {
            let skipRound = app.buttons["Passer la manche et voir les mots"]
            XCTAssertTrue(skipRound.waitForExistence(timeout: 5))
            skipRound.tap()
            let go = app.buttons[round == 5 ? "Voir le résultat" : "Manche suivante"]
            XCTAssertTrue(go.waitForExistence(timeout: 5))
            go.tap()
        }
        XCTAssertTrue(app.staticTexts["Partie terminée"].waitForExistence(timeout: 5))
        app.buttons["Accueil"].tap()
        XCTAssertTrue(alert.waitForExistence(timeout: 8))
        alert.buttons["Non merci"].tap()
        XCTAssertFalse(alert.waitForExistence(timeout:2))
        XCTAssertTrue(app.buttons["Profil"].waitForExistence(timeout:5))
        app.buttons["Profil"].tap()
        let toggle = app.switches["profile.adMeasurement"]
        for _ in 0..<4 where !toggle.isHittable { app.swipeUp() }
        XCTAssertTrue(toggle.waitForExistence(timeout:5))
        XCTAssertEqual(toggle.value as? String, "0")
        // The switch itself sits at the right end of the row.
        toggle.coordinate(withNormalizedOffset: CGVector(dx: 0.93, dy: 0.5)).tap()
        XCTAssertEqual(toggle.value as? String, "1")
        // Asked once only: a relaunch goes straight to the game.
        app.terminate()
        app.launchArguments = ["--uitesting", "--pseudo", "Camille"]
        app.launch()
        XCTAssertFalse(app.alerts["Aider CNSNN à se faire connaître ?"].waitForExistence(timeout:3))
    }

    /// Survie, Sprint and Double sens from the home page: lives lost, a Sprint stopped, rounds skipped, results and records.
    @MainActor func testModesFromHome() {
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--mode-seed=42", "--pseudo", "Camille"]
        app.launch()
        let start = app.buttons["C’est parti"]
        XCTAssertTrue(start.waitForExistence(timeout: 5))
        start.tap()
        // The 1.7 home is taller (Défi cards with their week): a tile low on the page can sit under the tab bar,
        // where a tap would land on the tab bar. Scroll it into view first, as a player would.
        func tile(_ title: String) -> XCUIElement {
            let element = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", title + ".")).firstMatch
            guard element.waitForExistence(timeout: 5) else { return element }
            let bar = app.tabBars.firstMatch.exists ? app.tabBars.firstMatch.frame.minY : app.buttons["Profil"].firstMatch.frame.minY - 20
            var tries = 0
            while element.frame.maxY > bar - 8 && tries < 4 { app.swipeUp(velocity: .slow); tries += 1 }
            return element
        }

        // Survie: three skips cost the three lives.
        let survival = tile("Survie")
        XCTAssertTrue(survival.waitForExistence(timeout: 5))
        survival.tap()
        let skipLife = app.buttons["Passer ce mot, une vie en moins"]
        XCTAssertTrue(skipLife.waitForExistence(timeout: 5))
        for _ in 0..<3 { skipLife.tap() }
        XCTAssertTrue(app.staticTexts["Plus de vies…"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons["Rejouer"].exists)
        app.buttons["Accueil"].tap()

        // Sprint: a skip, then stopped; the game counts.
        let sprint = tile("Sprint")
        XCTAssertTrue(sprint.waitForExistence(timeout: 5))
        sprint.tap()
        let skipTime = app.buttons["Passer ce mot, 5 secondes de pénalité"]
        XCTAssertTrue(skipTime.waitForExistence(timeout: 5))
        skipTime.tap()
        // « C’était : … » shows on the answer line, in place of « votre réponse » (it was an empty bubble, 6 Dec 2026).
        let passed = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@ AND value BEGINSWITH %@", "Votre réponse", "C’était : ")).firstMatch
        XCTAssertTrue(passed.waitForExistence(timeout: 3))
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = "sprint-cetait"; shot.lifetime = .keepAlways; add(shot)
        app.buttons["Quitter"].tap()
        app.buttons["Arrêter le sprint"].tap()
        XCTAssertTrue(app.staticTexts["Sprint arrêté"].waitForExistence(timeout: 5))
        app.buttons["Accueil"].tap()

        // Double sens: five rounds given up, their words shown, then the results.
        let duo = tile("Double sens")
        XCTAssertTrue(duo.waitForExistence(timeout: 5))
        duo.tap()
        for round in 1...5 {
            let skipRound = app.buttons["Passer la manche et voir les mots"]
            XCTAssertTrue(skipRound.waitForExistence(timeout: 5))
            skipRound.tap()
            let go = app.buttons[round == 5 ? "Voir le résultat" : "Manche suivante"]
            XCTAssertTrue(go.waitForExistence(timeout: 5))
            go.tap()
        }
        XCTAssertTrue(app.staticTexts["Partie terminée"].waitForExistence(timeout: 5))
        app.buttons["Accueil"].tap()

        // The DUEL card opens the duel sheet (offline here: it says so).
        let challenge = app.buttons["duelCard"]
        XCTAssertTrue(challenge.waitForExistence(timeout: 5))
        challenge.tap()
        XCTAssertTrue(app.staticTexts["Mêmes 5 mots. Le plus rapide gagne."].waitForExistence(timeout: 5))
        XCTAssertTrue(app.staticTexts["Connectez-vous à Internet pour défier vos amis."].exists)
        app.swipeDown(velocity: .fast)

        // Stats opens on the rankings; the player's own page lists the records of the three modes.
        app.buttons["Stats"].tap()
        let mine = app.buttons["Mes stats"]
        XCTAssertTrue(mine.waitForExistence(timeout: 5))
        mine.tap()
        XCTAssertTrue(app.staticTexts["Records personnels"].waitForExistence(timeout: 5))
    }

    /// The whole home page (greeting, daily card, challenge, mode tiles) stays inside the screen once today's
    /// word is found, even with the longest word and a time in hours.
    @MainActor func testHomeFitsScreenWithDailyFound() {
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--daily-found", "--pseudo", "Camille"]
        app.launch()
        let start = app.buttons["C’est parti"]
        XCTAssertTrue(start.waitForExistence(timeout: 5))
        start.tap()

        let ranking = app.buttons["Classement"]
        XCTAssertTrue(ranking.waitForExistence(timeout: 5))
        // Since 30 November the time sits by the word and the 10 counted minutes on the line under it.
        let result = app.descendants(matching: .any)["dailyResult"]
        XCTAssertTrue(result.exists && result.label.contains("19:51:25"), "Un temps de plus d’une heure s’affiche en h:mm:ss")
        XCTAssertTrue(app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH %@", "Compté 10:00 au classement")).firstMatch.exists,
                      "avec les 10 min comptées au classement")
        let screen = app.windows.firstMatch.frame
        let elements: [(String, XCUIElement)] = [
            ("Bonjour", app.staticTexts["Bonjour,"]), ("Classement", ranking), ("Partager", app.buttons["Partager"]),
            ("Jouer aussi", app.staticTexts["JOUER AUSSI"]), ("Duel", app.buttons["duelCard"]), ("Tournoi", app.buttons["tournamentCard"]),
        ] + ["Classique", "Sprint"].map { title in
            (title, app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", title + ".")).firstMatch)
        }
        for (name, element) in elements {
            XCTAssertTrue(element.exists, name)
            XCTAssertGreaterThanOrEqual(element.frame.minX, screen.minX, "\(name) dépasse à gauche")
            XCTAssertLessThanOrEqual(element.frame.maxX, screen.maxX, "\(name) dépasse à droite")
        }

        // Classique shows every category and difficulty as a chip, all on screen, and the one tapped is selected.
        app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Classique.")).firstMatch.tap()
        let launch = app.buttons["Lancer une partie"]
        XCTAssertTrue(launch.waitForExistence(timeout: 5))
        XCTAssertEqual(app.buttons.matching(identifier: "Toutes").count, 2)
        for title in ["Général", "Cinéma", "Géographie", "Animaux", "Objets", "Facile", "Moyen", "Difficile"] {
            let chip = app.buttons[title]
            XCTAssertTrue(chip.isHittable, title)
            XCTAssertLessThanOrEqual(chip.frame.maxX, screen.maxX, "\(title) dépasse à droite")
        }
        XCTAssertTrue(app.buttons.matching(identifier: "Toutes").firstMatch.isSelected)
        let easy = app.buttons["Facile"]
        easy.tap()
        XCTAssertTrue(easy.isSelected)
        XCTAssertFalse(app.buttons.matching(identifier: "Toutes").element(boundBy: 1).isSelected)
        launch.tap()
        XCTAssertTrue(app.buttons["Valider"].waitForExistence(timeout: 10))

        // Classique hints: the vowels, the sentence, then the vowels placed one by one; the last one shows the word.
        func hint(_ title: String) -> XCUIElement { app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", title)).firstMatch }
        hint("Indice").tap()
        XCTAssertTrue(app.staticTexts["Les voyelles du mot s’allument sur le clavier"].waitForExistence(timeout: 3))
        XCTAssertTrue(hint("Indice 2").waitForExistence(timeout: 3))
        hint("Indice 2").tap()
        var placed = 0
        while placed < 10, hint("Lettre").waitForExistence(timeout: 2) { hint("Lettre").tap(); placed += 1 }
        XCTAssertTrue(hint("Afficher le mot").waitForExistence(timeout: 3))
        hint("Afficher le mot").tap()
        let confirm = app.sheets.buttons["Afficher le mot"].exists ? app.sheets.buttons["Afficher le mot"] : app.buttons.matching(identifier: "Afficher le mot").element(boundBy: 1)
        XCTAssertTrue(confirm.waitForExistence(timeout: 3))
        confirm.tap()
        XCTAssertTrue(app.staticTexts["Voici le mot."].waitForExistence(timeout: 5))
    }

    /// First-launch tutorial: the daily card and its Jouer button (tapped through the spotlight), then TR:
    /// TROU or AUTEUR, then Indice (tapped) with the theme and the clock. Profil > Revoir le tutoriel shows it again, and Passer closes it.
    @MainActor func testTutorial() {
        let app = XCUIApplication()
        app.launchArguments = ["--uitesting", "--tutorial", "--pseudo", "Camille"]
        app.launch()
        let start = app.buttons["C’est parti"]
        XCTAssertTrue(start.waitForExistence(timeout: 5))
        start.tap()

        XCTAssertTrue(app.staticTexts["Le mot du jour"].waitForExistence(timeout: 5))
        // Only Jouer, ringed in gold, goes on: it opens the real Mot du jour page.
        XCTAssertFalse(app.buttons["Suivant"].exists)
        let lit = app.buttons["tutorial.play"]
        XCTAssertTrue(lit.waitForExistence(timeout: 5))
        XCTAssertTrue(lit.isHittable)
        lit.tap()
        XCTAssertTrue(app.staticTexts["J’ai enlevé les voyelles"].waitForExistence(timeout: 5))
        XCTAssertTrue(app.buttons["Indice"].exists || app.staticTexts["Indice"].exists, "The real game page is behind")
        XCTAssertTrue(app.staticTexts["Consonnes : T, R"].exists)
        app.buttons["Suivant"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["Ça peut être TROU…"].waitForExistence(timeout: 5))
        app.buttons["Retour"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["J’ai enlevé les voyelles"].waitForExistence(timeout: 5))
        app.buttons["Suivant"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["Ça peut être TROU…"].waitForExistence(timeout: 5))
        app.buttons["Suivant"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["… ou AUTEUR…"].waitForExistence(timeout: 5))
        app.buttons["Suivant"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts["Si vous ne trouvez pas…"].waitForExistence(timeout: 5))
        // Indice blinks; the real button lights the word's vowels (A, E, U) on the keyboard.
        app.buttons["Indice"].firstMatch.tap()
        XCTAssertTrue(app.staticTexts.containing(NSPredicate(format: "label CONTAINS %@", "A, E et U s’allument")).firstMatch.waitForExistence(timeout: 5))
        app.buttons["À vous de jouer"].tap()
        wait(for: [expectation(for: NSPredicate(format: "exists == false"), evaluatedWith: app.buttons["tutorial.skip"])], timeout: 5)
        // The real daily game opens next.
        let close = app.buttons["Fermer"]
        XCTAssertTrue(close.waitForExistence(timeout: 8))
        XCTAssertFalse(app.staticTexts["« Il a écrit le livre. »"].exists)
        close.tap()

        app.buttons["Profil"].tap()
        let again = app.buttons["profile.tutorial"]
        XCTAssertTrue(again.waitForExistence(timeout: 5))
        again.tap()
        XCTAssertTrue(app.staticTexts["Le mot du jour"].waitForExistence(timeout: 5))
        app.buttons["tutorial.skip"].tap()
        wait(for: [expectation(for: NSPredicate(format: "exists == false"), evaluatedWith: app.staticTexts["Le mot du jour"])], timeout: 5)
    }
}
