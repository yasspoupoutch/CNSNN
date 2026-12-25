import SwiftUI
import CNSNNCore

struct GameView: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var session = GameSession()
    @State private var confirmSkip = false
    /// The last hint of the Mot du jour shows the word and ends the game: asked once.
    @State private var confirmReveal = false
    /// The Mot du jour's clock is the server's and keeps running: leaving a game in progress is asked first (audit 6 Dec).
    @State private var confirmLeave = false
    @State private var reporting = false
    @State private var reportReason = ""
    @State private var shakes: CGFloat = 0
    @State private var finishedHere = false
    let mode: GameMode
    var category: CNSNNCore.Category? = nil
    var difficulty: Difficulty? = nil
    /// Rattrapage: a missed daily word of the week (mode is .daily), counted in the week with 5 minutes more.
    var catchUpDay: String? = nil
    /// First-launch tutorial: this page with an example word (TR), explained step by step. Called with
    /// true on "À vous de jouer", false on "Passer".
    var tutorial: ((Bool) -> Void)? = nil
    /// Opens another game after this one closes (the "Jouer en Survie" of a mode opened here).
    var next: ((GameRoute) -> Void)? = nil
    @State private var demo = TutorialDemo()
    /// "Un indice ?" beside the Indice button, 30 s into the Mot du jour and 30 s after the first hint.
    @State private var hintNudge = false
    /// The found word bursting into letters (and the Mot du jour place), before the result sheet.
    @State private var celebration: UUID?
    @State private var sheetShown = true
    /// Gold vowels when this Mot du jour finishes the Défi du jour (ResultSheet asks for them).
    @State private var defiRain = false
    /// Where the board's letters sit on screen: the vowels land there, then the word bursts from there.
    @State private var boardFrame: CGRect = .zero
    /// The board's letters leave once the celebration has drawn its first image (never a moment with no word).
    @State private var boardHidden = false

    var body: some View {
        ZStack {
            AmbientBackground(dimmed: session.result == nil)
            VStack(spacing: 0) {
                topBar
                switch session.phase {
                case .loading: loadingState
                case .failed(let message): failedState(message)
                case .playing:
                    if let card = session.card { board(card) }
                    else if session.result == nil { emptyState }
                }
            }.padding(.horizontal, 16).padding(.top, 4).padding(.bottom, 6).readableWidth()
            if let result = session.result {
                Palette.dim.ignoresSafeArea().transition(.opacity)
                if sheetShown {
                VStack {
                    Spacer()
                    ResultSheet(result: result, card: session.card, mode: mode, firstTry: finishedHere && session.wrongAnswers == 0 && session.hintsTaken == 0,
                                usedHint: session.usedHint, usedVowels: session.usedVowels, letters: session.lettersUsed, revealedWord: session.revealedWord, standing: session.standing, pending: session.pendingOfficial, ranked: session.ranked,
                                catchUp: catchUpDay != nil, fresh: finishedHere, rain: { defiRain = true }, next: nextCard, close: { dismiss() })
                        .padding(.horizontal, 8)
                }.readableWidth().transition(.move(edge: .bottom))
                }
            }
            if defiRain { VowelRain(count: 110).ignoresSafeArea() }
            if let celebration, let card = session.card {
                let from = session.placed ?? card.wordNoVowels
                WordCelebration(word: card.wordFull.uppercased(), from: from.uppercased(), boardSize: from.count > 5 ? 64 : 88, origin: boardFrame, showsRank: mode == .daily && session.ranked && catchUpDay == nil,
                                standing: { session.standing },
                                bravo: { (Format.clock(DailyScore.scoreMs(timeMs: session.result?.timeMs ?? 0, usedHint: session.usedHint, usedVowels: session.usedVowels, letters: session.lettersUsed, correct: true)),
                                          state.official?.currentStreak() ?? state.progress.streak()) },
                                showSheet: { sheetShown = true },
                                started: { if self.celebration == celebration { boardHidden = true } },
                                ended: { if self.celebration == celebration { self.celebration = nil } })
                    .id(celebration)
            }
        }
        .animation(reduceMotion ? nil : CNSNNTheme.ease, value: session.result?.id)
        .animation(reduceMotion ? nil : CNSNNTheme.ease, value: sheetShown)
        .onChange(of: session.result?.id) { _, _ in
            // A word just found here (not one loaded from earlier, not shown by a hint): it bursts first.
            if session.result?.correct == true, session.celebrate, !reduceMotion, tutorial == nil {
                session.celebrate = false; sheetShown = false; boardHidden = false; celebration = UUID()
            } else { sheetShown = true; if session.result == nil { celebration = nil } }
        }
        .pseudoOfferOnResult(ready: tutorial == nil && session.result != nil && sheetShown)
        .reminderOfferOnResult(ready: mode == .daily && catchUpDay == nil && tutorial == nil && session.result != nil && sheetShown)
        // The board and keyboard share one screen, so the game caps text growth lower than the rest of the app.
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
        .alert("Signaler la carte", isPresented: $reporting) {
            TextField("Pourquoi ? (5 à 300 caractères)", text: $reportReason)
            Button("Envoyer") {
                guard let card = session.card else { return }
                Task {
                    do {
                        try await state.cloud?.report(cardID: card.id, reason: reportReason); reportReason = ""
                        Haptics.success(); AccessibilityNotification.Announcement("Signalement envoyé").post()
                    } catch { state.error = CloudError.message(error) }
                }
            }.disabled(!(5...300).contains(reportReason.count))
            Button("Annuler", role: .cancel) {}
        }
        // In the tutorial, the real Indice moves the bubble on.
        .onChange(of: session.hintsTaken) { _, taken in if tutorial != nil && taken > 0 { demo.hintShown = true } }
        .onChange(of: session.result?.id) { _, _ in
            guard mode == .daily, catchUpDay == nil, let result = session.result else { return }
            // Any finished daily (found, missed or revealed) offers the reminder once (1.6: before, only a found one).
            if ReminderOffer.shouldOffer() { state.reminderPending = true }
            guard result.correct else { return }
            if ReviewPrompt.shouldAsk(dailyWins: state.progress.dailyWins) { state.reviewPending = true }
        }
        .overlayPreferenceValue(TutorialAnchors.self) { anchors in
            if let tutorial {
                TutorialGameOverlay(anchors: anchors, demo: demo, finish: tutorial)
            }
        }
        .onAppear { WordSound.warm() }
        // A mode opened by the word just found (5th word: Survie…): its moment right here (Yasin, build 59).
        .inGameUnlocks(active: mode == .classic && tutorial == nil && catchUpDay == nil, next: next)
        .task { if tutorial != nil { session.loadTutorial(Tutorial.card) } else if session.card == nil && session.result == nil { session.load(mode: mode, category: category, difficulty: difficulty, catchUp: catchUpDay, state: state) } }
        // "Un indice ?" 30 s after the start, then again 30 s after each hint, until the word is revealed.
        .task(id: "\(session.card?.id ?? "")-\(session.hintsTaken)-\(session.hintAvailable)") {
            hintNudge = false
            guard mode == .daily, tutorial == nil, session.hintAvailable else { return }
            let firstHint = session.hintsTaken == 0
            let since = Date()
            while !Task.isCancelled, session.hintAvailable, session.result == nil {
                let waited = firstHint ? session.elapsedMs >= HintNudge.delayMs : Date().timeIntervalSince(since) * 1000 >= Double(HintNudge.delayMs)
                if session.phase == .playing, session.card != nil, waited { hintNudge = true; return }
                try? await Task.sleep(for: .seconds(1))
            }
        }
        .onChange(of: scenePhase) { _, phase in if phase == .active { session.resume() } else { session.pause() } }
        .confirmationDialog("Révéler le mot et terminer cette carte ?", isPresented: $confirmSkip, titleVisibility: .visible) {
            Button("Révéler le mot", role: .destructive) { finishedHere = true; session.finish(correct: false, mode: mode, state: state) }
        }
        .confirmationDialog(mode == .daily ? "Afficher le mot ? La partie se termine et vous serez classé après ceux qui l’ont trouvé." : "Afficher le mot ? Il comptera comme non trouvé.", isPresented: $confirmReveal, titleVisibility: .visible) {
            Button("Afficher le mot") { finishedHere = true; session.revealHint(state: state) }
        }
        .confirmationDialog("Quitter la partie ?", isPresented: $confirmLeave, titleVisibility: .visible) {
            Button("Quitter") { dismiss() }
            Button("Continuer", role: .cancel) {}
        } message: {
            Text("Le chrono continue de tourner jusqu’à ce que vous trouviez le mot.")
        }
    }

    // MARK: Top bar

    private var topBar: some View {
        HStack {
            CircleIconButton(symbol: "xmark", label: "Fermer") {
                if mode == .daily && session.ranked && session.result == nil && session.card != nil { confirmLeave = true } else { dismiss() }
            }
            Spacer()
            HStack(spacing: 8) {
                if state.cloud != nil, let card = session.card, !card.id.hasPrefix("seed-"), !card.id.hasPrefix("daily-"), !card.id.hasPrefix("secret-"), session.result == nil {
                    Button { reporting = true } label: {
                        Image(systemName: "flag").font(.system(size: 14, weight: .semibold)).foregroundStyle(Palette.secondary)
                            .frame(width: 36, height: 36).glassCapsule().hitTarget()
                    }.buttonStyle(PressStyle(scale: 0.92)).accessibilityLabel("Signaler cette carte")
                }
                TimelineView(.periodic(from: .now, by: 1)) { _ in
                    Text(session.phase == .playing ? Format.clock(session.result?.timeMs ?? session.elapsedMs) : "0:00")
                        .scaledFont(14, .bold).monospacedDigit().foregroundStyle(Palette.foreground)
                        .contentTransition(.numericText())
                        .padding(.horizontal, 13).frame(minHeight: 36).glassCapsule()
                        .accessibilityLabel("Chrono")
                }
                .tutorialTarget(.clock)
            }
        }
        .overlay {
            VStack(spacing: 1) {
                Text(catchUpDay.map { "Mot du " + Format.weekday($0) } ?? (mode == .daily ? "Mot du jour" : "Classique")).scaledFont(16, .semibold)
                if let card = session.card {
                    Text(card.difficulty.rawValue).scaledFont(12).foregroundStyle(Palette.tertiary)
                }
            }.lineLimit(1).accessibilityElement(children: .combine).accessibilityAddTraits(.isHeader)
        }
        .frame(minHeight: 48)
    }

    // MARK: Board

    @ViewBuilder private func board(_ card: Card) -> some View {
        let consonants = card.wordNoVowels
        VStack(spacing: 0) {
            if tutorial != nil {
                // The tutorial's example: the vowels slide in and out of TR.
                MorphWord(word: demo.word, from: demo.from, size: 80)
                    .id("\(demo.step)-\(demo.hintShown)")
                    .frame(minHeight: 96)
                    .padding(.top, 40)
            } else if let placed = session.placed {
                // The hints after the sentence: the word's vowels, in gold, take their places one by one.
                BoardLetters(text: placed, size: placed.count > 5 ? 64 : 88, gold: true)
                    .modifier(BoardSpot(frame: $boardFrame, hidden: celebration != nil && boardHidden))
                    .padding(.top, 40)
                    .contentTransition(.opacity)
                    .accessibilityLabel("Lettres : " + WordEngine.spoken(placed))
            } else {
                BoardLetters(text: consonants, size: consonants.count > 5 ? 64 : 88)
                    .modifier(BoardSpot(frame: $boardFrame, hidden: celebration != nil && boardHidden))
                    .padding(.top, 40)
                    .accessibilityLabel("Consonnes : " + WordEngine.spoken(consonants))
            }
            Rectangle().fill(Palette.tertiary).frame(width: 36, height: 1.5).padding(.top, 22)
            if session.usedHint {
                Text("« \(card.hint) »").font(Typo.serifItalic(20)).multilineTextAlignment(.center).lineSpacing(2)
                    .padding(.horizontal, 10).padding(.top, 22)
                    .transition(.opacity.combined(with: .offset(y: 8)))
            }
        }
        .tutorialTarget(.board)
        FlowLayout(spacing: 6) {
            ForEach(Array(session.wrongGuesses.enumerated()), id: \.offset) { _, guess in
                Text(WordEngine.normalize(guess)).scaledFont(12, .semibold).tracking(0.6)
                    .strikethrough().foregroundStyle(Palette.red)
                    .padding(.horizontal, 10).frame(minHeight: 26)
                    .background(Capsule().fill(Palette.redSoft))
                    .accessibilityLabel("Essai incorrect : \(guess)")
            }
        }.frame(minHeight: 26).padding(.top, 16)
        // The theme, near the consonants where the eyes are (the difficulty stays under the title).
        Text("Thème : " + card.category.rawValue).scaledFont(12).foregroundStyle(Palette.tertiary).lineLimit(1)
            .padding(.top, 6).tutorialTarget(.title)
        if mode == .daily && session.result == nil {
            Group {
                if session.checking {
                    Text("Vérification…").foregroundStyle(Palette.secondary)
                } else if let notice = session.notice {
                    Text(notice).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
                } else if let left = session.guessesNotice {
                    Text(left).foregroundStyle(Palette.secondary)
                } else if session.usedVowels && !session.usedHint {
                    Text("Les voyelles du mot s’allument sur le clavier").foregroundStyle(Palette.accent)
                } else if catchUpDay != nil {
                    Text("Rattrapage : compte dans la semaine avec 5 min en plus.").foregroundStyle(Palette.tertiary)
                }
            }.scaledFont(12).padding(.top, 6)
        } else if session.result == nil && session.usedVowels && !session.usedHint {
            // Classique: the same line after the first hint.
            Text("Les voyelles du mot s’allument sur le clavier").foregroundStyle(Palette.accent).scaledFont(12).padding(.top, 6)
        }
        Spacer(minLength: 12)
        answerLine
        HStack(spacing: 8) {
            // After a minute without the hint, a small bubble on its left points at it (no room above,
            // under the answer); the buttons slide right to make room.
            if hintNudge && session.hintAvailable && session.result == nil && tutorial == nil {
                HintNudge().transition(.opacity.combined(with: .scale(scale: 0.9, anchor: .trailing)))
            }
            // One tap per hint: the word's vowels light up on the keyboard, then the sentence, then (Mot du
            // jour) the vowels take their places in the word one by one, the last one showing the word.
            Button {
                Haptics.selection()
                if session.nextRevealsWord { confirmReveal = true; return }
                withAnimation(reduceMotion ? nil : CNSNNTheme.ease) { session.revealHint(state: state) }
            } label: {
                HStack(spacing: 8) {
                    Text(hintTitle).fontWeight(.bold)
                    if !session.hintAvailable { Text("révélés") }
                    else if session.ranked && !session.nextRevealsWord { Text(HintCost.text(nextHintMs)) }
                }.scaledFont(13, .medium).foregroundStyle(Palette.foreground)
                    .padding(.horizontal, 16).frame(minHeight: 36).glassCapsule().hitTarget()
            }.buttonStyle(PressStyle()).disabled(!session.hintAvailable || session.checking).opacity(session.hintAvailable ? 1 : 0.5)
            .accessibilityHint(session.hintsTaken == 0 ? "Allume les voyelles du mot sur le clavier." : !session.usedHint ? "Affiche une phrase sur le mot."
                               : session.nextRevealsWord ? "Affiche le mot et termine la partie." : session.hintAvailable ? "Place la voyelle suivante dans le mot." : "")
            .tutorialTarget(.hint)
            .animation(reduceMotion ? nil : CNSNNTheme.ease, value: hintNudge)
            // The Mot du jour has no Passer: the hints lead everyone to the word.
            if mode != .daily || tutorial != nil {
                Button { confirmSkip = true } label: {
                    Text("Passer").scaledFont(13, .medium).foregroundStyle(Palette.secondary)
                        .padding(.horizontal, 16).frame(minHeight: 36).glassCapsule().hitTarget()
                }.buttonStyle(PressStyle()).disabled(session.result != nil)
            }
        }.padding(.vertical, 12)
        LetterKeyboard(lit: session.vowels ?? "", press: press, delete: delete, moveCursor: { steps in edit { $0.move(by: steps) } }, submit: submit)
            .animation(reduceMotion ? nil : .easeOut(duration: 0.45), value: session.vowels)
            .onChange(of: session.vowels) { _, lit in
                guard let lit, !lit.isEmpty else { return }
                Haptics.success()
                AccessibilityNotification.Announcement("Voyelles du mot : " + lit.map(String.init).joined(separator: ", ")).post()
            }
    }

    /// "Indice", "Indice 2", then "Lettre" for each vowel placed, "Afficher le mot" for the last.
    private var hintTitle: String {
        if !session.hintAvailable { return "Indices" }
        if session.nextRevealsWord { return "Afficher le mot" }
        return session.usedHint ? "Lettre" : session.hintsTaken == 0 ? "Indice" : "Indice 2"
    }
    private var nextHintMs: Int { session.usedHint ? HintCost.letterMs : session.hintsTaken == 0 ? HintCost.vowelsMs : HintCost.sentenceMs }
    /// The placed word with its vowels in gold, like the answer.
    static func goldVowels(_ text: String) -> AttributedString {
        var out = AttributedString()
        for character in text {
            var letter = AttributedString(String(character))
            letter.foregroundColor = Vowels.contains(character) ? Palette.vowel : Palette.foreground
            out += letter
        }
        return out
    }

    private var answerLine: some View {
        HStack(spacing: 2) {
            if session.answer.isEmpty {
                Text("votre réponse").font(Typo.serifItalic(22)).foregroundStyle(Palette.tertiary)
            }
            if !session.answer.isEmpty {
                AnswerLetters(answer: session.answer, cursor: session.result == nil ? session.cursor : nil, place: session.result == nil ? place : nil)
            }
            if session.result == nil, TypedAnswer(text: session.answer, cursor: session.cursor).inside == nil { Caret() }
        }
        .lineLimit(1).minimumScaleFactor(0.3)
        .frame(maxWidth: .infinity, minHeight: 56)
        .overlay(alignment: .bottom) { Rectangle().fill(Palette.tertiary).frame(height: 1) }
        .padding(.horizontal, 24)
        .modifier(Shake(animatableData: shakes))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Votre réponse")
        .accessibilityValue(session.answer.isEmpty ? "vide" : session.answer)
    }

    private var loadingState: some View {
        VStack(spacing: 16) {
            Spacer()
            ProgressView().tint(Palette.secondary).controlSize(.large)
            Text("Lancement du chrono officiel…").scaledFont(15).foregroundStyle(Palette.secondary)
            Spacer()
        }.frame(maxWidth: .infinity).accessibilityElement(children: .combine)
    }

    private func failedState(_ message: String) -> some View {
        VStack(spacing: 16) {
            Spacer()
            Image(systemName: "wifi.exclamationmark").font(.system(size: 44, weight: .light)).foregroundStyle(Palette.secondary)
            Text("Mot du jour indisponible").scaledFont(22, .bold)
            Text(message + " Le mot reste caché tant que le chrono officiel n’a pas démarré.")
                .scaledFont(15).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
            Button("Réessayer") { Haptics.selection(); session.retry(state: state) }.buttonStyle(PrimaryPillStyle(height: 54)).padding(.top, 8)
            Button("Retour") { dismiss() }.buttonStyle(GlassPillStyle())
            Spacer()
        }.padding(.horizontal, 24)
    }

    private var emptyState: some View {
        VStack(spacing: 16) {
            Spacer()
            Image(systemName: "square.stack").font(.system(size: 44, weight: .light)).foregroundStyle(Palette.secondary)
            Text("Aucune carte").scaledFont(22, .bold)
            Text("Aucune carte disponible pour ces filtres. Revenez en arrière pour les modifier.")
                .scaledFont(15).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
            Button("Retour") { dismiss() }.buttonStyle(GlassPillStyle()).padding(.top, 8)
            Spacer()
        }.padding(.horizontal, 24)
    }

    // MARK: Actions

    private func press(_ letter: String) {
        guard session.result == nil else { return }
        edit { $0.insert(letter) }
    }
    private func delete() { edit { $0.deleteBackward() } }
    private func place(_ index: Int) { edit { $0.place(index) } }
    private func edit(_ change: (inout TypedAnswer) -> Void) {
        var typed = TypedAnswer(text: session.answer, cursor: session.cursor)
        change(&typed)
        session.answer = typed.text; session.cursor = typed.cursor
    }
    private func submit() {
        guard session.result == nil, !session.checking else { return }
        guard WordEngine.normalize(session.answer).count >= 1 else { shake(); return }
        let before = session.wrongAnswers
        Task {
            await session.submit(mode: mode, state: state)
            if session.result != nil {
                finishedHere = true
            } else if session.wrongAnswers > before {
                shake()
                session.answer = ""
                if let feedback = session.feedback { AccessibilityNotification.Announcement(feedback).post() }
            } else if let notice = session.notice {
                AccessibilityNotification.Announcement(notice).post()
            }
        }
    }
    private func shake() {
        withAnimation(reduceMotion ? nil : .linear(duration: 0.42)) { shakes += 1 }
    }
    private func nextCard() {
        finishedHere = false
        session.load(mode: mode, category: category, difficulty: difficulty, state: state)
    }
}

// MARK: - Result sheet

private struct ResultSheet: View {
    @Environment(AppState.self) private var state
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var revealed = false
    @State private var glow = false
    var result: Attempt
    var card: Card?
    var mode: GameMode
    var firstTry: Bool
    var usedHint: Bool
    var usedVowels = false
    /// Vowels placed in the word by the hints after the sentence.
    var letters = 0
    /// The last hint showed the word: ranked after every found word, on its time.
    var revealedWord = false
    var standing: DailyStanding?
    var pending: Bool
    var ranked: Bool
    var catchUp = false
    /// Just played here (not a result reopened): the whole Défi may have been finished by this word.
    var fresh = false
    /// Gold vowels over the whole screen (the game's), when this word finishes the Défi du jour.
    var rain: () -> Void = {}
    var next: () -> Void
    var close: () -> Void
    /// The Défi du jour finished by this Mot du jour (Yasin 24 Dec, B): its steps tick on the sound, then the rain.
    @State private var ticks = 0
    private var completesDefi: Bool {
        mode == .daily && !catchUp && fresh && DefiProgress.complete(state.progress, day: result.dailyKey ?? state.defiToday)
    }

    /// The hints' price ("+30 s", "+1 min") or "non".
    private var hintsTile: String {
        let ms = DailyScore.penaltyMs(usedHint: usedHint, usedVowels: usedVowels, letters: letters)
        return ms == 0 ? "non" : HintCost.text(ms)
    }
    private var hintsLabel: String { (usedHint && usedVowels) || letters > 0 ? "indices" : "indice" }

    var body: some View {
        VStack(spacing: 0) {
            Text(kicker).font(Typo.serifItalic(24)).foregroundStyle(result.correct ? Palette.mint : Palette.red)
            if let card {
                VowelReveal(word: card.wordFull.uppercased(), correct: result.correct, revealed: revealed)
                    .background {
                        // A brief golden glow once the last vowel is in place.
                        RadialGradient(colors: [Palette.accent.opacity(0.45), .clear], center: .center, startRadius: 0, endRadius: 140)
                            .scaleEffect(x: 1.6, y: 0.8).opacity(glow ? 1 : 0).allowsHitTesting(false)
                    }
                    .padding(.top, 10)
                    .accessibilityElement(children: .ignore).accessibilityLabel(card.wordFull)
                Text("« \(card.hint) »").scaledFont(15).foregroundStyle(Palette.secondary).multilineTextAlignment(.center).padding(.top, 6)
            }
            HStack(spacing: 10) {
                if catchUp {
                    // Counted in the week: the real time, the hints, then 5 minutes more.
                    tile(Format.clock(DailyScore.catchUpScoreMs(timeMs: result.timeMs, usedHint: usedHint, usedVowels: usedVowels, letters: letters, correct: result.correct)), "compté", Palette.foreground)
                    tile(hintsTile, hintsLabel, Palette.foreground)
                    tile("\(CatchUp.toPlay(state.catchUpDays()))", "à rattraper", Palette.foreground)
                } else if mode == .daily {
                    // The ranked time: the vowels add 30 s, the sentence 30 s more, a lost word counts ten.
                    if revealedWord {
                        // Shown by the last hint: classed after the found words, on its own time.
                        tile(Format.clock(result.timeMs), "mot révélé", Palette.foreground)
                    } else {
                        tile(Format.clock(DailyScore.scoreMs(timeMs: result.timeMs, usedHint: usedHint, usedVowels: usedVowels, letters: letters, correct: result.correct)), result.correct ? "temps" : "compté", Palette.foreground)
                    }
                    tile(hintsTile, hintsLabel, Palette.foreground)
                    tile("\(state.official?.currentStreak() ?? state.progress.streak())", "jours de série", Palette.foreground)
                } else {
                    tile(Format.clock(result.timeMs), "temps", Palette.foreground)
                    tile("\(state.progress.classicStreak)", "de suite", Palette.foreground)
                    tile(Format.number(state.progress.correctAnswers), "mots trouvés", Palette.foreground)
                }
            }.padding(.top, 18)
            if catchUp {
                if pending { officialLine.padding(.top, 12) }
            } else if mode == .daily && ranked {
                officialLine.padding(.top, 12)
            } else if !catchUp, result.correct, result.timeMs == state.progress.bestTimeMs {
                Label("Votre meilleur temps", systemImage: "trophy").scaledFont(13, .semibold).foregroundStyle(Palette.mint).padding(.top, 12)
            }
            // 1.7.1: Classique's collection, the found word's category and its stars (a new one pops).
            if mode == .classic && !catchUp && result.correct, let card { CategoryStarLine(cardID: card.id) }
            // 1.7.1 (Yasin 13 Dec): the Mot d'or moved to the home page; here, what brings the player back
            // tomorrow (the way to the welcome Mot d'or the first days, then the next badge, and the countdown).
            if mode == .daily && !catchUp {
                NextGoalPanel(found: state.progress.dailyWins).padding(.top, 18)
            }
            HStack(spacing: 10) {
                if !catchUp {
                    ShareResultLink(attempt: result, card: card, mode: mode) {
                        Text("Partager")
                    }.buttonStyle(GlassPillStyle(height: 54))
                }
                // 1.7.1 (Yasin 13 Dec): today's word leads straight into the Phrase, else the Grille, while one is left.
                // 1.7.2 (Yasin 22 Dec): a new player (fewer than 5 Classique words) just continues into Classique.
                let beginner: Bool = Self.continuesToClassic(daily: mode == .daily, catchUp: catchUp, beginner: state.isClassicBeginner)
                let defiNext: DefiKind? = Self.defiAfter(daily: mode == .daily, catchUp: catchUp, beginner: beginner, progress: state.progress, day: result.dailyKey ?? state.defiToday)
                Button(Self.nextTitle(beginner: beginner, defiNext: defiNext, daily: mode == .daily)) {
                    Haptics.selection()
                    if beginner { state.classicAfterGame = true }
                    else if let defiNext { state.defiAfterDaily = defiNext }
                    // Today's word: straight to the day's ranking.
                    else if mode == .daily && ranked && !catchUp { state.leaderboardRequest += 1 }
                    if mode == .daily { close() } else { next() }
                }
                    .accessibilityIdentifier("result.next")
                    .buttonStyle(PrimaryPillStyle(height: 54)).layoutPriority(1)
            }.padding(.top, 20)
            if catchUp {
                Text(pending ? "Votre partie est gardée sur cet iPhone et sera validée au retour du réseau."
                     : result.correct ? "Mot rattrapé : il compte au classement de la semaine avec 5 min en plus." : "Ce jour compte comme joué, sans mot trouvé.")
                    .scaledFont(13).foregroundStyle(Palette.tertiary).multilineTextAlignment(.center).padding(.top, 14)
            } else if mode == .classic {
                Button("Retour à l’accueil", action: close).scaledFont(15, .medium).foregroundStyle(Palette.secondary).padding(.top, 14)
            } else {
                if completesDefi {
                    // In place of the line below: the three steps tick, then "Défi du jour terminé, bravo !".
                    DefiTicks(done: ticks).padding(.top, 14)
                    Text("Défi du jour terminé, bravo !").scaledFont(14, .semibold).foregroundStyle(Palette.mint).padding(.top, 8)
                        .opacity(ticks < 3 ? 0 : 1)
                } else {
                    Text(pending ? "Votre partie est gardée sur cet iPhone et sera validée au retour du réseau." : "Votre défi du jour est enregistré. À demain !")
                        .scaledFont(13).foregroundStyle(Palette.tertiary).multilineTextAlignment(.center).padding(.top, 14)
                }
                // The form lives in Profil: this keeps it in sight once a day.
                Button("Une idée de mot ? Proposez-la") { Haptics.selection(); state.proposeRequest += 1; close() }
                    .scaledFont(13, .semibold).foregroundStyle(Palette.secondary).hitTarget().padding(.top, 6)
                    .accessibilityIdentifier("result.propose")
            }
        }
        .padding(.horizontal, 22).padding(.vertical, 26)
        .background {
            let shape = RoundedRectangle(cornerRadius: 48, style: .continuous)
            shape.fill(.ultraThinMaterial).overlay(shape.fill(LinearGradient(colors: [Palette.sheetTop, Palette.sheetBottom], startPoint: .top, endPoint: .bottom)))
                .overlay(shape.strokeBorder(LinearGradient(colors: [Palette.glassHighlight, Palette.glassBorder], startPoint: .top, endPoint: .bottom), lineWidth: 1))
                .shadow(color: Palette.glassShadow, radius: 30, y: -20)
        }
        .onAppear { reveal(card?.wordFull.uppercased() ?? "") }
        .task { await cheer() }
    }

    /// After the word's own reveal on this sheet: the 3-vowel sound, a tick on each of its notes, the rain on its boom.
    @MainActor private func cheer() async {
        guard completesDefi, ticks == 0 else { return }
        guard !reduceMotion, !RuntimeFlags.isTesting else { ticks = 3; return }
        try? await Task.sleep(for: .seconds(1.2))
        // Its own sound, not the found word's (Yasin 25 Dec): a kalimba note per tick, the choir on the rain.
        DefiSound.play()
        var clock = 0.0
        for (index, note) in DefiSound.ticks.enumerated() {
            try? await Task.sleep(for: .seconds(note - clock)); clock = note
            withAnimation(.spring(response: 0.3, dampingFraction: 0.5)) { ticks = index + 1 }
            Haptics.key()
        }
        try? await Task.sleep(for: .seconds(DefiSound.boom - clock))
        Haptics.burst()
        rain()
    }

    /// The Défi step still to play today, the Phrase first (nil once both are done).
    static func continuesToClassic(daily: Bool, catchUp: Bool, beginner: Bool) -> Bool {
        daily && !catchUp && beginner
    }
    static func defiAfter(daily: Bool, catchUp: Bool, beginner: Bool, progress: CNSNNCore.Progress, day: String) -> DefiKind? {
        guard daily, !catchUp, !beginner else { return nil }
        return defiLeft(progress, day: day)
    }
    /// The result's main button (a plain function: the chained conditions were slow to type-check).
    static func nextTitle(beginner: Bool, defiNext: DefiKind?, daily: Bool) -> String {
        if beginner { return "Continuer" }
        switch defiNext {
        case .phrase: return "Jouer la Phrase"
        case .grid: return "Jouer la Grille"
        default: return daily ? "Terminer" : "Mot suivant"
        }
    }
    static func defiLeft(_ progress: CNSNNCore.Progress, day: String) -> DefiKind? {
        let steps = DefiProgress.steps(progress, day: day)
        return !steps[2] ? .phrase : !steps[1] ? .grid : nil
    }

    /// The signature moment: consonants stay, the vowels slide into the gaps one by one,
    /// each with a light tap, then the word glows. Missed words get grey vowels, no fanfare.
    private func reveal(_ word: String) {
        revealed = true
        let vowels = word.filter(Vowels.contains).count
        guard result.correct, !reduceMotion, vowels > 0 else { return }
        Task { @MainActor in
            for index in 0..<vowels {
                try? await Task.sleep(for: .seconds(index == 0 ? VowelReveal.firstDelay : VowelReveal.step))
                Haptics.key()
            }
            try? await Task.sleep(for: .seconds(0.3))
            withAnimation(.easeOut(duration: 0.35)) { glow = true }
            try? await Task.sleep(for: .seconds(0.5))
            withAnimation(.easeIn(duration: 0.9)) { glow = false }
        }
    }

    /// Only real numbers: the percentile appears once the server has ranked the result.
    @ViewBuilder private var officialLine: some View {
        if pending {
            Label("Validation du temps officiel…", systemImage: "clock.arrow.circlepath").scaledFont(13, .semibold).foregroundStyle(Palette.secondary)
        } else if let standing, result.correct, let rank = standing.rank {
            VStack(spacing: 2) {
                if rank == 1 {
                    Label("Vous êtes le numéro 1 !", systemImage: "trophy.fill").scaledFont(17, .bold).foregroundStyle(Palette.mint)
                } else if let top = standing.topPercent {
                    Text("Top \(top) %").scaledFont(17, .bold).foregroundStyle(Palette.mint)
                }
                switch standing.reveal {
                case .place: Text(Format.ordinal(rank) + " sur \(standing.players) aujourd’hui").scaledFont(13).foregroundStyle(Palette.secondary)
                case .beaten(let beaten): Text("Vous avez battu \(beaten) % des joueurs aujourd’hui").scaledFont(13).foregroundStyle(Palette.secondary)
                // Far down the ranking: his own best progress instead of a place (Yasin 15 Dec, card).
                case .bravo: Text(DailyCheer.line(state.progress, today: result.dailyKey ?? DailySchedule.key()))
                    .scaledFont(13, .semibold).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
                }
            }.accessibilityElement(children: .combine)
        } else if let standing, !result.correct, standing.tried > 1 {
            Text("\(standing.tried) joueurs ont tenté ce mot aujourd’hui").scaledFont(13).foregroundStyle(Palette.secondary)
        }
    }

    private var kicker: String {
        if revealedWord { return mode == .daily ? "Voici le mot du jour." : "Voici le mot." }
        guard result.correct else { return "Pas cette fois…" }
        // "Bravo !" first: a far place in the ranking left only the time, nothing kind (Yasin 15 Dec, build 60).
        return firstTry ? "Du premier coup, sans indice." : "Bravo ! Trouvé en \(Format.clock(result.timeMs))."
    }

    private func tile(_ value: String, _ label: String, _ color: Color) -> some View {
        VStack(spacing: 2) {
            Text(value).scaledFont(22, .bold).monospacedDigit().foregroundStyle(color).lineLimit(1).minimumScaleFactor(0.6)
                .contentTransition(.numericText())
            Text(label).scaledFont(12).foregroundStyle(Palette.tertiary).lineLimit(1).minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity).padding(.vertical, 12)
        .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(Palette.fill1))
        .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(Palette.line, lineWidth: 1))
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Keyboard

/// AZERTY glass keyboard laid out like the iPhone's French one: same rows and key sizes, ⌫ at the right
/// end of the third row, a wide space bar with Valider where Return goes, no dead zone between keys (a
/// touch in a gap goes to the nearest key) and the letter popping up above the finger. Every key is
/// grey: only the first hint lights the word's vowels in gold.
struct LetterKeyboard: View {
    /// The letters lit in gold (the word's vowels, once the first hint is taken).
    var lit: String = ""
    var press: (String) -> Void
    var delete: () -> Void
    /// A long press on ⌫ erases the whole answer, when the screen offers it.
    var clear: (() -> Void)? = nil
    /// A slide on the space bar moves the caret, one letter every few points, as on the iPhone.
    var moveCursor: ((Int) -> Void)? = nil
    var submit: () -> Void
    /// Valider, in key widths: narrow enough that a thumb aiming at the space bar does not send the answer.
    static let submitUnits: CGFloat = 2.2
    private let rows = ["AZERTYUIOP", "QSDFGHJKLM", "WXCVBN"]
    /// One key with its share of the gaps: the touch area. The cap is drawn inside it.
    static let rowHeight: CGFloat = 57.5
    /// An iPad with a keyboard attached (or a Mac): typing on it works like the keys on screen.
    @FocusState private var hardwareKeys: Bool
    var body: some View {
        keys
            .focusable(interactions: .edit)
            .focused($hardwareKeys)
            .focusEffectDisabled()
            .onKeyPress(phases: [.down, .repeat]) { key in handle(key) }
            .onAppear { hardwareKeys = true }
    }

    /// Letters (accents dropped), space, ⌫, ⏎ and ← → from a hardware keyboard.
    private func handle(_ key: KeyPress) -> KeyPress.Result {
        if key.modifiers.contains(.command) || key.modifiers.contains(.control) { return .ignored }
        switch key.key {
        case .delete: delete(); return .handled
        case .return: if key.phase == .down { submit() }; return .handled
        case .leftArrow: if let moveCursor { moveCursor(-1); return .handled }; return .ignored
        case .rightArrow: if let moveCursor { moveCursor(1); return .handled }; return .ignored
        case .space: if key.phase == .down { press(" ") }; return .handled
        default: break
        }
        guard key.phase == .down else { return .ignored }
        let letter = key.characters.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "fr_FR")).uppercased()
        guard letter.unicodeScalars.count == 1, let scalar = letter.unicodeScalars.first, (65...90).contains(scalar.value) else { return .ignored }
        press(letter)
        return .handled
    }

    private var keys: some View {
        GeometryReader { geo in
            let unit = geo.size.width / 10
            VStack(spacing: 0) {
                letterRow(rows[0], unit)
                letterRow(rows[1], unit)
                HStack(spacing: 0) {
                    // Where the iPhone has ⇧: left empty, so W to N sit where the thumb expects them, and
                    // the slot of its ´ key stays empty before ⌫.
                    Color.clear.frame(width: unit * 1.6)
                    letterRow(rows[2], unit)
                    Spacer(minLength: 0)
                    KeyCap(label: "⌫", width: unit * 1.35, action: delete, longPress: clear)
                        .accessibilityLabel("Effacer")
                }
                HStack(spacing: 0) {
                    // Space for answers in several words (Les Aristochats); spaces are ignored when checking.
                    KeyCap(label: "espace", width: geo.size.width - unit * Self.submitUnits, action: { press(" ") }, slide: moveCursor)
                        .accessibilityLabel("Espace")
                    Button("Valider") { Haptics.selection(); submit() }
                        .buttonStyle(PrimaryPillStyle(height: Self.rowHeight - 10))
                        .padding(.horizontal, 3)
                        .frame(width: unit * Self.submitUnits, height: Self.rowHeight)
                }
            }
        }
        .frame(height: Self.rowHeight * 4)
        .padding(.horizontal, 3).padding(.vertical, 6)
        .glassCard(radius: 30, padding: 0)
        // Edge to edge like the iPhone's: A and P reach the sides of the screen (the game has 16 points of margin).
        .padding(.horizontal, -14)
        // The iPhone keeps a strip under its keys (globe, dictation): the keys sit as high as there.
        .padding(.bottom, 25)
    }

    private func letterRow(_ row: String, _ unit: CGFloat) -> some View {
        HStack(spacing: 0) {
            ForEach(Array(row), id: \.self) { letter in
                KeyCap(label: String(letter), vowel: lit.contains(letter), width: unit) { press(String(letter)) }
            }
        }
    }
}

/// One key: the whole cell takes the touch, the cap sits inside it with the iPhone's gaps around.
private struct KeyCap: View {
    var label: String
    var vowel = false
    var width: CGFloat
    var action: () -> Void
    var longPress: (() -> Void)? = nil
    /// Called with the letters to move by while the finger slides along the key (space bar).
    var slide: ((Int) -> Void)? = nil
    @State private var slid = 0
    var body: some View {
        Button { Haptics.key(); action() } label: {
            Group {
                if label == "⌫" { Image(systemName: "delete.left").font(.system(size: 20, weight: .regular)) }
                else { Text(label).font(.system(size: label.count > 1 ? 16 : 25, weight: .regular)) }
            }
            .foregroundStyle(vowel ? Palette.onAccent : Palette.foreground)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .buttonStyle(KeyStyle(vowel: vowel, popup: label.count == 1 && label != "⌫" ? label : nil))
        .simultaneousGesture(LongPressGesture(minimumDuration: 0.5).onEnded { _ in
            guard let longPress else { return }
            Haptics.retry(); longPress()
        }, including: longPress == nil ? .subviews : .all)
        .highPriorityGesture(DragGesture(minimumDistance: 10).onChanged { drag in
            guard let slide else { return }
            let steps = Int(drag.translation.width / 12)
            if steps != slid { Haptics.selection(); slide(steps - slid); slid = steps }
        }.onEnded { _ in slid = 0 }, including: slide == nil ? .subviews : .all)
        .frame(width: max(width, 0), height: LetterKeyboard.rowHeight)
    }
}

/// The cap, with the iPhone's popup: the letter shows larger above the finger while it is down.
private struct KeyStyle: ButtonStyle {
    var vowel: Bool
    /// The letter shown above the finger; nil for ⌫ and the space bar, which darken instead.
    var popup: String?
    func makeBody(configuration: Configuration) -> some View {
        let shape = RoundedRectangle(cornerRadius: 8, style: .continuous)
        let pressed = configuration.isPressed
        configuration.label
            .background {
                if vowel { shape.fill(LinearGradient(colors: [Palette.accentTop, Palette.accentBottom], startPoint: .top, endPoint: .bottom)) }
                else { shape.fill(pressed && popup == nil ? Palette.fill2 : Palette.fill1).overlay(shape.strokeBorder(Palette.glassBorder, lineWidth: 1)) }
            }
            .padding(.horizontal, 3).padding(.vertical, 6.25)
            .contentShape(Rectangle())
            .overlay(alignment: .bottom) {
                if let popup, pressed {
                    Text(popup).font(.system(size: 34, weight: .regular))
                        .foregroundStyle(vowel ? Palette.onAccent : Palette.foreground)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .background {
                            if vowel { shape.fill(LinearGradient(colors: [Palette.accentTop, Palette.accentBottom], startPoint: .top, endPoint: .bottom)) }
                            else { shape.fill(Palette.surface).overlay(shape.strokeBorder(Palette.glassBorder, lineWidth: 1)) }
                        }
                        .shadow(color: .black.opacity(0.35), radius: 6, y: 2)
                        .padding(.horizontal, -2)
                        .frame(height: 56)
                        .offset(y: -50)
                        .allowsHitTesting(false)
                        .accessibilityHidden(true)
                }
            }
    }
}

/// The typed answer as one text, vowels in gold: when a long answer has to shrink, every letter
/// shrinks by the same amount (separate texts each shrank on their own, wide letters like M more).
struct AnswerLetters: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    let answer: String
    /// A wrong answer kept on screen: all in red until the next key.
    var wrong = false
    /// Cursor inside the word, drawn in the same text so the whole line still shrinks evenly (at the end, the
    /// screen draws its own `Caret`).
    var cursor: Int? = nil
    /// A touch or a slide on the word puts the caret before the letter under the finger.
    var place: ((Int) -> Void)? = nil
    var body: some View {
        Group {
            if let inside = TypedAnswer(text: answer, cursor: cursor).inside {
                TimelineView(.periodic(from: .now, by: 0.5)) { context in
                    letters(caret: inside, visible: reduceMotion || Int(context.date.timeIntervalSinceReferenceDate * 2) % 2 == 0)
                }
            } else {
                letters(caret: nil, visible: false)
            }
        }
        .overlay {
            if let place {
                GeometryReader { geo in
                    Color.clear.contentShape(Rectangle())
                        .gesture(DragGesture(minimumDistance: 0).onChanged { drag in
                            guard geo.size.width > 0 else { return }
                            place(Int((drag.location.x / geo.size.width * CGFloat(answer.count)).rounded()))
                        })
                }
                .padding(.vertical, -12)
            }
        }
    }

    private func letters(caret: Int?, visible: Bool) -> some View {
        var line = AttributedString()
        for (index, character) in answer.enumerated() {
            if index == caret {
                var bar = AttributedString("|")
                bar.foregroundColor = visible ? Palette.foreground : .clear
                line += bar
            }
            var letter = AttributedString(String(character))
            letter.foregroundColor = wrong ? Palette.red : Vowels.contains(character) ? Palette.vowel : Palette.foreground
            line += letter
        }
        // The letter spacing does not shrink with the letters: a long expression gets a tighter one, so it
        // shrinks less and stays whole on the line (« QUESTCEQUONAFAITAUBONDIEU »).
        return Text(line).tracking(answer.count > 14 ? 1.5 : 4.4).scaledFont(30, .medium)
    }
}

struct Caret: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    var body: some View {
        TimelineView(.periodic(from: .now, by: 0.5)) { context in
            let visible = reduceMotion || Int(context.date.timeIntervalSinceReferenceDate * 2) % 2 == 0
            RoundedRectangle(cornerRadius: 2).fill(Palette.foreground).frame(width: 2.5, height: 30).opacity(visible ? 1 : 0).padding(.leading, 2)
        }
    }
}

struct Shake: GeometryEffect {
    var animatableData: CGFloat
    func effectValue(size: CGSize) -> ProjectionTransform {
        ProjectionTransform(CGAffineTransform(translationX: 10 * sin(animatableData * .pi * 4) * (1 - animatableData.truncatingRemainder(dividingBy: 1)), y: 0))
    }
}

/// Wraps children onto several lines, centred or from the leading edge.
struct FlowLayout: Layout {
    var spacing: CGFloat = 6
    var centred = true
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let rows = arrange(width: proposal.width ?? .infinity, subviews: subviews)
        let height = rows.reduce(0) { $0 + $1.height } + spacing * CGFloat(max(rows.count - 1, 0))
        return CGSize(width: proposal.width ?? rows.map(\.width).max() ?? 0, height: height)
    }
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var y = bounds.minY
        for row in arrange(width: bounds.width, subviews: subviews) {
            var x = centred ? bounds.midX - row.width / 2 : bounds.minX
            for index in row.indices {
                let size = subviews[index].sizeThatFits(.unspecified)
                subviews[index].place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
                x += size.width + spacing
            }
            y += row.height + spacing
        }
    }
    private func arrange(width: CGFloat, subviews: Subviews) -> [(indices: [Int], width: CGFloat, height: CGFloat)] {
        var rows: [(indices: [Int], width: CGFloat, height: CGFloat)] = []
        var current: (indices: [Int], width: CGFloat, height: CGFloat) = ([], 0, 0)
        for index in subviews.indices {
            let size = subviews[index].sizeThatFits(.unspecified)
            let needed = current.indices.isEmpty ? size.width : current.width + spacing + size.width
            if needed > width, !current.indices.isEmpty {
                rows.append(current); current = ([index], size.width, size.height)
            } else {
                current = (current.indices + [index], needed, max(current.height, size.height))
            }
        }
        if !current.indices.isEmpty { rows.append(current) }
        return rows
    }
}

/// The word with its vowels sliding into the gaps between the consonants.
/// The board's letters: the consonants, or the word with its vowels placed (in gold). An expression goes on
/// two or three lines, cut between its words (WordEngine.lines), and the letters shrink only when a line still
/// does not fit the screen: the whole board always shows, never cut (« Qu’est-ce qu’on a fait au Bon Dieu »).
struct BoardLetters: View {
    let text: String
    /// The size of a short board on one line; an expression on several lines is a little smaller.
    var size: CGFloat
    var tracking: CGFloat = 3
    var gold = false
    var body: some View {
        let lines = WordEngine.lines(text)
        let shown = lines.joined(separator: "\n")
        Group {
            if gold { Text(GameView.goldVowels(shown)) } else { Text(shown) }
        }
        .font(Typo.serif(lines.count > 1 ? min(size, 50) : size)).tracking(tracking)
        .multilineTextAlignment(.center)
        .lineLimit(lines.count).minimumScaleFactor(0.3)
    }
}

struct VowelReveal: View {
    static let firstDelay = 0.35
    static let step = 0.16
    var word: String
    var correct: Bool
    var revealed: Bool
    /// Largest letter size, and the width the whole word must fit in.
    var maxSize: CGFloat = 42
    var width: CGFloat = 318
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// Letters are separate views here (the vowels slide in), so the size is chosen for the
    /// whole word from its length, instead of each letter shrinking on its own. It does not
    /// change while the vowels slide in. A long expression goes on two or three lines, cut
    /// between its words, so it stays big enough to read (« QU’EST-CE QU’ON A / FAIT AU BON DIEU »).
    var body: some View {
        let lines = word.count > 16 ? WordEngine.lines(word, maxChars: 16) : [word]
        let longest = lines.map(\.count).max() ?? 1
        let size = min(maxSize, width / (CGFloat(max(longest, 1)) * 0.8))
        VStack(spacing: size * 0.12) {
            ForEach(Array(lines.enumerated()), id: \.offset) { number, line in
                // The vowels still slide in one after the other across the lines.
                letters(line, firstVowel: lines[..<number].reduce(0) { total, earlier in total + earlier.filter(Vowels.contains).count })
            }
        }
        .font(.system(size: size, weight: .heavy)).tracking(size * 0.06).fixedSize()
    }
    private func letters(_ line: String, firstVowel: Int) -> some View {
        let letters = Array(line.enumerated())
        return HStack(spacing: 0) {
            ForEach(letters, id: \.offset) { index, character in
                if Vowels.contains(character) {
                    let order = firstVowel + letters[..<index].filter { Vowels.contains($0.element) }.count
                    CollapseLayout(progress: revealed ? 1 : 0) {
                        Text(String(character))
                            .foregroundStyle(correct ? Palette.vowel : Palette.secondary)
                            .shadow(color: correct ? Palette.vowel.opacity(0.6) : .clear, radius: 12)
                    }
                    .opacity(revealed ? 1 : 0)
                    .animation(animation(order), value: revealed)
                } else {
                    Text(String(character)).foregroundStyle(Palette.foreground)
                }
            }
        }
    }
    private func animation(_ order: Int) -> Animation? {
        guard !reduceMotion else { return nil }
        let delay = Self.firstDelay + Double(order) * Self.step
        return correct ? .spring(response: 0.42, dampingFraction: 0.62).delay(delay) : .easeOut(duration: 0.5).delay(delay)
    }
}

/// "Un indice ?": a light bubble whose arrow points right at the Indice button. It blinks for its
/// first 5 seconds, then stays.
/// What each hint adds to the Mot du jour time (DailyScore): the vowels, the sentence, then each placed vowel.
enum HintCost {
    static let vowelsMs = DailyScore.vowelsPenaltyMs
    static let sentenceMs = DailyScore.hintPenaltyMs - DailyScore.vowelsPenaltyMs
    static let letterMs = DailyScore.letterPenaltyMs
    /// " · voyelles +30 s", " · indices +1 min 30 s" in the day's ranking, nothing without a hint.
    static func detail(usedHint: Bool, usedVowels: Bool, letters: Int = 0) -> String {
        let ms = DailyScore.penaltyMs(usedHint: usedHint, usedVowels: usedVowels, letters: letters)
        guard ms > 0 else { return "" }
        return (letters > 0 || (usedHint && usedVowels) ? " · indices " : usedHint ? " · indice " : " · voyelles ") + text(ms)
    }
    /// "+30 s", "+1 min", "+1 min 30 s".
    static func text(_ ms: Int) -> String {
        let minutes = ms / 60_000, seconds = ms % 60_000 / 1000
        return minutes == 0 ? "+\(seconds) s" : seconds == 0 ? "+\(minutes) min" : "+\(minutes) min \(seconds) s"
    }
}

private struct HintNudge: View {
    /// Before the first hint (from the start), and before the second (from the first).
    static let delayMs = 30_000
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var dim = false
    var body: some View {
        HStack(spacing: 0) {
            Text("Un indice ?").scaledFont(13, .semibold).foregroundStyle(Palette.ink)
                .padding(.horizontal, 12).padding(.vertical, 7)
                .background(Capsule().fill(Palette.foreground))
            Triangle(up: false).fill(Palette.foreground).frame(width: 12, height: 6)
                .rotationEffect(.degrees(-90)).frame(width: 6, height: 12)
        }
        .fixedSize()
        .opacity(dim ? 0.25 : 1)
        .shadow(color: .black.opacity(0.35), radius: 10, y: 4)
        .allowsHitTesting(false)
        .accessibilityLabel("Un indice ? Le bouton Indice est juste à droite.")
        .task {
            guard !reduceMotion else { return }
            for _ in 0..<5 {
                withAnimation(.easeInOut(duration: 0.5)) { dim = true }
                try? await Task.sleep(for: .milliseconds(500))
                withAnimation(.easeInOut(duration: 0.5)) { dim = false }
                try? await Task.sleep(for: .milliseconds(500))
            }
        }
    }
}

// MARK: - Celebration

/// A found word (Classique and Mot du jour), on the board itself: the missing vowels land one by one in gold
/// between the consonants, the word tenses a breath, then its letters burst and fall as confetti of the word's
/// own letters (vowels gold, consonants ivory, a few turquoise), a note per vowel and a soft boom (WordSound). On the ranked Mot du jour, the place
/// follows in big ("Vous êtes 12e"), then the result sheet comes up. A tap skips to the sheet. Same
/// timings and colours as Android's WordCelebration.
struct WordCelebration: View {
    let word: String
    /// What the board showed (the consonants, or the word with the vowels a hint placed) and its size.
    var from: String
    var boardSize: CGFloat
    /// The board's letters on screen (global): the word is completed and bursts there.
    var origin: CGRect = .zero
    /// The Mot du jour place, read live (the server ranks the result a moment after the finish).
    var showsRank: Bool
    var standing: () -> DailyStanding?
    /// The official time and the streak, for « Bien joué ! ».
    var bravo: () -> (time: String, streak: Int) = { ("", 0) }
    /// The sheet may come up now; `ended` removes this overlay once the confetti have fallen.
    var showSheet: () -> Void
    /// The first image is on screen: the board's own letters may leave.
    var started: () -> Void = {}
    var ended: () -> Void
    /// The Grille's mot mystère (Yasin 24 Dec, notes/animations-defi/, C): the gold discs of the grid (global centres, in
    /// the order of the word's consonants) first fly one by one onto the word's consonants, then the celebration plays.
    var arriving: [CGPoint] = []
    var discSize: CGFloat = 0
    @State private var start = Date()
    @State private var burst: [LetterBurst.Particle] = []
    /// How long the discs take to arrive (0 without discs): the celebration's own clock starts after it.
    private var lead: Double { arriving.isEmpty ? 0 : LetterBurst.flight(arriving.count) }
    @State private var place: (shown: Int, rank: Int, players: Int)?
    @State private var kind: RankReveal.Kind = .place
    @State private var pop = false
    @State private var sheetUp = false
    /// Behind the place: the game blurred and darkened, so the word and its clue don't mix with « Vous êtes 12e ».
    @State private var veil = false

    var body: some View {
        GeometryReader { geo in
            let letters = Array(word)
            let frame = geo.frame(in: .global)
            let center = origin.width > 0 ? CGPoint(x: origin.midX - frame.minX, y: origin.midY - frame.minY)
                                          : CGPoint(x: geo.size.width / 2, y: geo.size.height * 0.3)
            let morph = LetterBurst.Morph(word: letters, from: from, boardSize: boardSize, shownWidth: origin.width, width: geo.size.width - 40, center: center)
            ZStack { Rectangle().fill(.ultraThinMaterial); Palette.ink.opacity(0.5) }
                .frame(width: geo.size.width, height: geo.size.height)
                .opacity(veil ? 1 : 0)
            TimelineView(.animation) { timeline in
                let t = timeline.date.timeIntervalSince(start) - lead
                Canvas { context, size in
                    if t < 0 {
                        LetterBurst.drawFlight(in: &context, t: t + lead, morph: morph,
                                               from: arriving.map { CGPoint(x: $0.x - frame.minX, y: $0.y - frame.minY) }, disc: discSize)
                    } else {
                        LetterBurst.draw(in: &context, size: size, t: t, morph: morph, particles: burst)
                    }
                } symbols: {
                    LetterBurst.symbols(letters: letters, size: morph.size)
                    ForEach(Array(LetterBurst.discLetters(letters, count: arriving.count).enumerated()), id: \.offset) { index, letter in
                        Text(String(letter)).font(.system(size: max(discSize * 0.58, 1), weight: .heavy, design: .rounded))
                            .foregroundStyle(Palette.ink).tag("d\(index)")
                    }
                }
            }
            .onAppear {
                burst = LetterBurst.particles(morph: morph)
                // After this first image, never before: the board keeps the word on screen until then.
                Task { try? await Task.sleep(for: .milliseconds(50)); started() }
            }
            .task { await run(morph.timing) }
            if let place {
                RankReveal(kind: kind, shown: place.shown, players: place.players, pop: pop)
                    .position(x: geo.size.width / 2, y: max(center.y + 40, geo.size.height * 0.3))
                    .transition(.opacity.combined(with: .scale(scale: 0.85)))
            }
        }
        .ignoresSafeArea()
        .contentShape(Rectangle())
        .allowsHitTesting(!sheetUp)
        .onTapGesture { up(); ended() }
        .accessibilityHidden(true)
    }

    private func up() { guard !sheetUp else { return }; sheetUp = true; withAnimation(.easeOut(duration: 0.25)) { place = nil; veil = false }; showSheet() }

    @MainActor private func run(_ timing: LetterBurst.Timing) async {
        // A light tap as each vowel lands, a heavy one when the word bursts.
        var clock = 0.0
        // The discs first, a light tap as each one lands on the word.
        if lead > 0 {
            for index in arriving.indices {
                let landed = Double(index) * LetterBurst.flightStagger + LetterBurst.flightTime
                try? await Task.sleep(for: .seconds(landed - clock)); clock = landed
                Haptics.key()
            }
            try? await Task.sleep(for: .seconds(max(0, lead - clock)))
            clock = 0
        }
        // One sound, made for this number of vowels: they land on its notes, the word bursts on its boom.
        try? await Task.sleep(for: .seconds(LetterBurst.soundAt))
        clock = LetterBurst.soundAt
        WordSound.play(vowels: timing.vowels)
        for landing in timing.landings {
            try? await Task.sleep(for: .seconds(landing - clock)); clock = landing
            Haptics.key()
        }
        try? await Task.sleep(for: .seconds(timing.explode - clock))
        Haptics.burst()
        guard showsRank else {
            try? await Task.sleep(for: .seconds(0.5)); up()
            try? await Task.sleep(for: .seconds(timing.duration - timing.explode - 0.5)); ended()
            return
        }
        // Waits for the place (up to 3 s), then counts up to it from 9 below, slowing down at the end (suspense),
        // a tap each time and a stronger one when it lands. From 20 players, the slower half sees the share of
        // players beaten instead (counted the same way), the last quarter « Bien joué ! » (DailyStanding.reveal).
        var waited = 0.0
        while standing()?.rank == nil, waited < 3 { try? await Task.sleep(for: .seconds(0.1)); waited += 0.1 }
        guard !sheetUp, let found = standing(), let rank = found.rank else { up(); try? await Task.sleep(for: .seconds(1.5)); ended(); return }
        if waited < 0.5 { try? await Task.sleep(for: .seconds(0.5 - waited)) }
        let players = max(found.players, rank)
        withAnimation(.easeOut(duration: 0.35)) { veil = true }
        switch found.reveal {
        case .place: kind = .place
        case .beaten: kind = .beaten
        case .bravo: let (time, streak) = bravo(); kind = .bravo(time: time, streak: streak)
        }
        let values: [Int]
        switch found.reveal {
        case .place: values = RankReveal.steps(to: rank)
        case .beaten(let beaten): values = Array(max(0, beaten - 9)...beaten)
        case .bravo: values = [0]
        }
        withAnimation(.spring(response: 0.4, dampingFraction: 0.8)) { place = (values[0], rank, players) }
        Haptics.key()
        for index in values.indices.dropFirst() {
            try? await Task.sleep(for: .seconds(RankReveal.delay(index, of: values.count)))
            guard !sheetUp else { return }
            place = (values[index], rank, players)
            Haptics.key()
        }
        try? await Task.sleep(for: .seconds(0.1))
        guard !sheetUp else { return }
        Haptics.success()
        withAnimation(.spring(response: 0.25, dampingFraction: 0.45)) { pop = true }
        try? await Task.sleep(for: .seconds(0.25))
        withAnimation(.spring(response: 0.3, dampingFraction: 0.7)) { pop = false }
        // Long enough to read it (a tap still skips to the sheet).
        try? await Task.sleep(for: .seconds(RankReveal.hold))
        up()
        try? await Task.sleep(for: .seconds(0.5)); ended()
    }
}

/// Reads where the board's letters are, and hides them while the celebration draws them instead.
private struct BoardSpot: ViewModifier {
    @Binding var frame: CGRect
    var hidden: Bool
    func body(content: Content) -> some View {
        content
            .opacity(hidden ? 0 : 1)
            .background(GeometryReader { geo in
                Color.clear
                    .onAppear { frame = geo.frame(in: .global) }
                    .onChange(of: geo.frame(in: .global)) { _, new in frame = new }
            })
    }
}

/// "Vous êtes" / "12e" in big gold / "sur 87 joueurs aujourd'hui"; or "Vous avez battu" / "29 %" / "des joueurs
/// aujourd'hui"; or "Bien joué !" / "2:07" / "3 jours de suite" (DailyStanding.reveal).
struct RankReveal: View {
    enum Kind: Equatable { case place, beaten, bravo(time: String, streak: Int) }
    var kind: Kind
    var shown: Int
    var players: Int
    var pop: Bool
    /// How long the place stays once counted.
    static let hold = 2.2
    /// Up to the place, one by one from 9 below (from 1 for the top 10): 10 steps at most.
    static func steps(to rank: Int) -> [Int] { Array(max(1, rank - 9)...max(1, rank)) }
    /// The wait before the step `index` of `count`: quick at first, then slower and slower (0.05 s to 0.3 s), about 1 s in all.
    static func delay(_ index: Int, of count: Int) -> Double {
        let p = count > 1 ? Double(index) / Double(count - 1) : 1
        return 0.05 + 0.25 * p * p * p
    }
    var body: some View {
        VStack(spacing: 0) {
            Text(title).font(Typo.serifItalic(30)).foregroundStyle(Palette.foreground.opacity(0.85))
            HStack(alignment: .top, spacing: 2) {
                switch kind {
                case .place:
                    Text("\(shown)").font(.system(size: 120, weight: .heavy)).monospacedDigit().contentTransition(.numericText(countsDown: false))
                    Text(shown == 1 ? "er" : "e").font(.system(size: 44, weight: .heavy)).padding(.top, 16)
                case .beaten:
                    Text("\(shown) %").font(.system(size: 100, weight: .heavy)).monospacedDigit().contentTransition(.numericText(countsDown: false))
                case .bravo(let time, _):
                    Text(time).font(.system(size: 100, weight: .heavy)).monospacedDigit()
                }
            }
            .foregroundStyle(LinearGradient(colors: [Color(red: 1, green: 0.94, blue: 0.77), Palette.accent], startPoint: .top, endPoint: .bottom))
            .shadow(color: Palette.accent.opacity(0.45), radius: 24)
            .scaleEffect(pop ? 1.12 : 1)
            .lineLimit(1).minimumScaleFactor(0.5)
            Text(subtitle).font(.system(size: 16)).foregroundStyle(Palette.secondary)
        }
        .fixedSize()
    }
    private var title: String {
        switch kind { case .place: "Vous êtes"; case .beaten: "Vous avez battu"; case .bravo: "Bien joué !" }
    }
    private var subtitle: String {
        switch kind {
        case .place: "sur \(Format.number(players)) joueur\(players > 1 ? "s" : "") aujourd’hui"
        case .beaten: "des joueurs aujourd’hui"
        case .bravo(_, let streak): streak > 1 ? "\(streak) jours de suite" : "Mot trouvé"
        }
    }
}

/// The found word on the board and its confetti, drawn in one Canvas. Positions are a function of
/// time (linear drag and gravity), so nothing is stored per frame.
enum LetterBurst {
    static let tracking: CGFloat = 3
    /// When each missing vowel lands, when the word bursts, when the confetti are gone.
    struct Timing { let landings: [Double]; let explode: Double; let duration: Double; let vowels: Int }
    /// When the sound starts (its first note comes 0.03 s later), how long a vowel takes to land, the tension.
    static let soundAt = 0.07, firstLanding = 0.1, landGrow = 0.25, tense = 0.15, fall = 2.5

    /// The word on the board: the letters the board already showed (`shown`), the vowels still to land, the
    /// size at the start (the board's, shrunk if it was) and at the end (fitting the full word on the screen).
    struct Morph {
        let letters: [Character]
        let shown: [Bool]
        /// Each letter's width at size 1 (tracking apart), Instrument Serif like the board; 0 for the space where
        /// an expression goes to the next line.
        let widths: [CGFloat]
        /// The line of each letter: an expression goes on two or three lines like the board (WordEngine.lines).
        let line: [Int]
        let lineCount: Int
        let startSize: CGFloat, size: CGFloat
        let center: CGPoint
        let timing: Timing
        /// The order of each missing vowel (nil for a letter already shown).
        let landing: [Int?]

        init(word: [Character], from: String, boardSize: CGFloat, shownWidth: CGFloat, width: CGFloat, center: CGPoint) {
            letters = word
            // The board's dashes (a word with no consonant) are not letters of the word.
            let fromLetters = Array(LetterBurst.fold(from).filter { !$0.isWhitespace && !"–—".contains($0) })
            var next = 0, shown: [Bool] = []
            for letter in word {
                let match = !letter.isWhitespace && next < fromLetters.count && LetterBurst.fold(String(letter)).first == fromLetters[next]
                if match { next += 1 }
                shown.append(letter.isWhitespace || match || !Vowels.contains(letter))
            }
            self.shown = shown
            // The lines, cut between words like the board; the space ending a line takes no room.
            let parts = WordEngine.lines(String(word))
            var ends = Set<Int>(), position = 0
            for (number, part) in parts.enumerated() where number < parts.count - 1 { position += part.count; ends.insert(position); position += 1 }
            var lines: [Int] = [], current = 0
            for index in word.indices { lines.append(current); if ends.contains(index) { current += 1 } }
            line = lines
            lineCount = parts.count
            let font = UIFont(name: "InstrumentSerif-Regular", size: 100) ?? .systemFont(ofSize: 100)
            let measured = word.indices.map { ends.contains($0) ? 0 : (String(word[$0]) as NSString).size(withAttributes: [.font: font]).width / 100 }
            widths = measured
            // The widest line at size `size` (only the letters the board showed, or all of them).
            func widest(_ size: CGFloat, _ only: Bool) -> CGFloat {
                (0..<parts.count).map { number in
                    word.indices.filter { lines[$0] == number && !ends.contains($0) && (!only || shown[$0]) }
                        .reduce(0) { $0 + measured[$1] * size + LetterBurst.tracking }
                }.max() ?? 0
            }
            // The board shrinks its letters when they do not fit: start at the size it really showed.
            let natural = widest(boardSize, true)
            startSize = shownWidth > 0 && natural > 0 && parts.count == 1 ? min(boardSize, boardSize * shownWidth / natural) : min(boardSize, parts.count > 1 ? 50 : boardSize)
            // The full word fits the screen with room for the tension (it grows 8 %) and a landing vowel's bounce.
            let room = width / 1.12
            let unit = widest(1, false), tracks = widest(0, false)
            size = max(12, min(startSize, (room - tracks) / max(unit - tracks, 1)))
            self.center = center
            var order: [Int?] = [], count = 0
            for flag in shown { order.append(flag ? nil : count); if !flag { count += 1 } }
            landing = order
            // The vowels land on the notes of the sound made for their number, the word bursts on its boom.
            let notes = WordSound.landings[WordSound.version(count) - 1]
            let landings = (0..<count).map { LetterBurst.soundAt + notes[min($0, notes.count - 1)] }
            let explode = LetterBurst.soundAt + notes[notes.count - 1] + WordSound.boom
            timing = Timing(landings: landings, explode: explode, duration: explode + LetterBurst.fall, vowels: count)
        }

        /// How far a missing vowel has landed (0…1), and the size of the whole word, at time `t`.
        func grown(_ index: Int, _ t: Double) -> CGFloat {
            guard let order = landing[index] else { return 1 }
            return LetterBurst.smooth((t - timing.landings[order]) / LetterBurst.landGrow)
        }
        func size(at t: Double) -> CGFloat {
            let end = timing.explode - LetterBurst.tense
            let k = LetterBurst.smooth((t - LetterBurst.firstLanding) / max(end - LetterBurst.firstLanding, 0.01))
            return startSize + (size - startSize) * k
        }
        /// Each letter's centre at time `t`: the gaps open as the vowels grow, each line stays centred.
        func points(at t: Double) -> [CGPoint] {
            let s = size(at: t)
            let spans = letters.indices.map { widths[$0] == 0 ? 0 : (widths[$0] * s + LetterBurst.tracking) * grown($0, t) }
            var starts = [CGFloat](repeating: 0, count: lineCount)
            for number in 0..<lineCount {
                starts[number] = center.x - letters.indices.filter { line[$0] == number }.reduce(0) { $0 + spans[$1] } / 2
            }
            let height = s * 1.12
            return letters.indices.map { index in
                let number = line[index], x = starts[number]
                starts[number] += spans[index]
                return CGPoint(x: x + spans[index] / 2, y: center.y + (CGFloat(number) - CGFloat(lineCount - 1) / 2) * height)
            }
        }
    }

    struct Particle {
        let symbol: String
        let x: CGFloat, y: CGFloat, vx: CGFloat, vy: CGFloat
        /// Drag and gravity: the word's letters fall fast, the small ones float down.
        let drag: CGFloat, gravity: CGFloat
        let spin: CGFloat, turn: CGFloat, phase: CGFloat, scale: CGFloat
        let big: Bool
    }
    static let colors: [Color] = [Palette.accent, Palette.foreground, Palette.mint]

    static func fold(_ text: String) -> String { text.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: .init(identifier: "fr")).uppercased() }
    static func smooth(_ x: Double) -> CGFloat { let t = min(max(x, 0), 1); return CGFloat(t * t * (3 - 2 * t)) }
    /// A small overshoot as a vowel lands.
    static func back(_ x: Double) -> CGFloat { let t = min(max(x, 0), 1), c = 1.9; return CGFloat(1 + (c + 1) * pow(t - 1, 3) + c * pow(t - 1, 2)) }

    /// Only what is drawn: the gaps of an expression ("Qu’est-ce qu’on a fait au Bon Dieu") are no
    /// symbol (an empty symbol made SwiftUI's Canvas stop the app), and each tag is listed once, flat.
    struct Symbol: Identifiable { let id: String; let text: String; let size: CGFloat?; let color: Color }

    static func symbolTags(letters: [Character]) -> [Symbol] {
        var tags: [Symbol] = []
        for (index, letter) in letters.enumerated() where drawable(letter) {
            tags.append(Symbol(id: "w\(index)", text: String(letter), size: nil, color: Vowels.contains(letter) ? Palette.vowel : Palette.foreground))
        }
        for letter in Array(Set(letters.filter(drawable).map { String($0) })).sorted() {
            for color in colors.indices { tags.append(Symbol(id: "s\(letter)\(color)", text: letter, size: 24, color: colors[color])) }
        }
        return tags
    }

    static func drawable(_ letter: Character) -> Bool { !letter.isWhitespace }

    @ViewBuilder static func symbols(letters: [Character], size: CGFloat) -> some View {
        ForEach(symbolTags(letters: letters)) { symbol in
            Text(symbol.text).font(Typo.serif(max(symbol.size ?? size, 1))).foregroundStyle(symbol.color).tag(symbol.id)
        }
    }

    static func particles(morph: Morph) -> [Particle] {
        let letters = morph.letters, points = morph.points(at: morph.timing.explode)
        let perLetter = max(4, min(11, 100 / max(letters.count, 1)))
        var all: [Particle] = []
        let shown = letters.filter(drawable)
        for (index, letter) in letters.enumerated() where drawable(letter) {
            let x = points[index].x, y = points[index].y, dx = x - morph.center.x
            all.append(Particle(symbol: "w\(index)", x: x, y: y, vx: dx * 2.4 + .random(in: -80...80), vy: .random(in: -520 ... -260),
                                drag: 0.5, gravity: 1100, spin: 0, turn: .random(in: -5...5), phase: 0, scale: 1, big: true))
            for _ in 0..<perLetter {
                let angle = CGFloat.random(in: 0 ..< 2 * .pi), speed = CGFloat.random(in: 160...580)
                let pick = shown.randomElement() ?? letter, roll = Double.random(in: 0..<1)
                let color = roll < 0.15 ? 2 : (Vowels.contains(pick) ? 0 : 1)
                all.append(Particle(symbol: "s\(pick)\(color)", x: x + .random(in: -10...10), y: y + .random(in: -20...20),
                                    vx: cos(angle) * speed, vy: sin(angle) * speed - 220, drag: 2.6, gravity: 620,
                                    spin: .random(in: 0..<6), turn: .random(in: -6...6), phase: .random(in: 0..<6), scale: .random(in: 0.65...1.35), big: false))
            }
        }
        return all
    }

    /// The mot mystère's discs: each leaves the grid `flightStagger` after the one before, arcs up and lands on its
    /// consonant in `flightTime`, the gold disc fading into the word's letter as it goes.
    static let flightTime = 0.45, flightStagger = 0.07
    static func flight(_ discs: Int) -> Double { Double(max(discs, 1) - 1) * flightStagger + flightTime }
    /// The letters the discs carry: the word's consonants, in order (the board's letters, like `Morph.shown`).
    static func discLetters(_ letters: [Character], count: Int) -> [Character] {
        Array(letters.filter { drawable($0) && !Vowels.contains($0) }.prefix(count))
    }
    static func drawFlight(in context: inout GraphicsContext, t: Double, morph: Morph, from: [CGPoint], disc: CGFloat) {
        let targets = morph.points(at: 0), ratio = morph.startSize / morph.size
        let shown = morph.letters.indices.filter { morph.shown[$0] && drawable(morph.letters[$0]) }
        for (order, start) in from.enumerated() where order < shown.count {
            let index = shown[order], end = targets[index]
            let p = smooth((t - Double(order) * flightStagger) / flightTime)
            let x = start.x + (end.x - start.x) * p, y = start.y + (end.y - start.y) * p - sin(p * .pi) * 40
            if p < 1 {
                var round = context
                round.opacity = Double(1 - p)
                let r = disc / 2 * (1 - 0.35 * p) * (1 + 0.15 * sin(p * .pi))
                round.fill(Path(ellipseIn: CGRect(x: x - r, y: y - r, width: 2 * r, height: 2 * r)), with: .color(Palette.accent))
                if let letter = context.resolveSymbol(id: "d\(order)") { round.draw(letter, at: CGPoint(x: x, y: y)) }
            }
            if p > 0, let letter = context.resolveSymbol(id: "w\(index)") {
                var word = context
                word.opacity = Double(p)
                word.translateBy(x: x, y: y)
                word.scaleBy(x: ratio, y: ratio)
                word.draw(letter, at: .zero)
            }
        }
    }

    static func draw(in context: inout GraphicsContext, size: CGSize, t: Double, morph: Morph, particles: [Particle]) {
        let timing = morph.timing, center = morph.center
        if t < timing.explode {
            // The vowels land, then the word tenses: a golden glow, it grows a little and trembles.
            let tension = max(0, min(1, (t - (timing.explode - tense)) / tense))
            if tension > 0 {
                var glow = context
                glow.fill(Path(CGRect(origin: .zero, size: size)), with: .radialGradient(Gradient(colors: [Palette.accent.opacity(0.22 * tension), .clear]),
                          center: center, startRadius: 0, endRadius: 200))
            }
            let points = morph.points(at: t), ratio = morph.size(at: t) / morph.size, grow = 1 + 0.08 * tension, shake = 2.2 * tension
            for index in morph.letters.indices {
                guard let symbol = context.resolveSymbol(id: "w\(index)") else { continue }
                let scale = ratio * grow * (morph.landing[index] == nil ? 1 : back((t - timing.landings[morph.landing[index]!]) / landGrow))
                guard scale > 0.01 else { continue }
                var letter = context
                letter.translateBy(x: center.x + (points[index].x - center.x) * grow + .random(in: -1...1) * shake, y: center.y + (points[index].y - center.y) * grow + .random(in: -1...1) * shake)
                letter.scaleBy(x: scale, y: scale)
                letter.draw(symbol, at: .zero)
            }
            return
        }
        let s = t - timing.explode
        // A short flash where the word was.
        if s < 0.25 {
            var flash = context
            flash.opacity = 0.7 * (1 - s / 0.25)
            flash.fill(Path(CGRect(origin: .zero, size: size)), with: .radialGradient(Gradient(colors: [Color(red: 1, green: 0.95, blue: 0.77), Palette.accent.opacity(0.5), .clear]),
                       center: center, startRadius: 0, endRadius: 260))
        }
        let fade = max(0, min(1, (timing.duration - t) / 0.6))
        for particle in particles {
            guard let symbol = context.resolveSymbol(id: particle.symbol) else { continue }
            let k = particle.drag, e = exp(-k * s), travel = (1 - e) / k
            let x = particle.x + particle.vx * travel + (particle.big ? 0 : sin(s * 4 + particle.phase) * 8)
            let y = particle.y + particle.vy * travel + particle.gravity / k * (s - travel)
            guard y < size.height + 60 else { continue }
            var piece = context
            piece.opacity = fade
            piece.translateBy(x: x, y: y)
            piece.rotate(by: .radians(particle.spin + particle.turn * s))
            piece.scaleBy(x: particle.scale * (particle.big ? 1 : cos(s * 4 + particle.phase)), y: particle.scale)
            piece.draw(symbol, at: .zero)
        }
    }
}
