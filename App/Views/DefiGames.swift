import SwiftUI
import CNSNNCore

/// A Grille or Phrase in progress, kept on the phone: leaving the game neither restarts the clock nor loses
/// the words found.
struct DefiRun: Codable {
    var day: String
    var startedAt: Date
    var hints = 0
    var found: [Int] = []
    /// Phrase: the words shown in full (nil in a run saved before 5 Dec: one per word hint).
    var words: Int?
    /// A missed day of the week played later: 5 minutes more on the clock from the start, like the Mot du jour.
    var catchUp: Bool?
    /// Grilles en illimité: `day` then holds the grid's seed.
    var endless: Bool?
    static func key(_ kind: DefiKind, catchUp: Bool = false, endless: Bool = false) -> String {
        "cnsnn.defiRun." + kind.rawValue + (endless ? ".illimite" : catchUp ? ".rattrapage" : "")
    }
    static func load(_ kind: DefiKind, day: String, catchUp: Bool = false) -> DefiRun {
        if let data = UserDefaults.standard.data(forKey: key(kind, catchUp: catchUp)), let run = try? JSONDecoder().decode(DefiRun.self, from: data), run.day == day { return run }
        let run = DefiRun(day: day, startedAt: Date(), catchUp: catchUp ? true : nil)
        run.save(kind)
        return run
    }
    func save(_ kind: DefiKind) {
        if let data = try? JSONEncoder().encode(self) { UserDefaults.standard.set(data, forKey: Self.key(kind, catchUp: catchUp == true, endless: endless == true)) }
    }
    /// The unlimited grid in progress (left before the end: the same grid comes back), else a new one.
    static func loadEndless() -> DefiRun {
        if let data = UserDefaults.standard.data(forKey: key(.grid, endless: true)), let run = try? JSONDecoder().decode(DefiRun.self, from: data),
           UInt64(run.day) != nil { return run }
        let run = DefiRun(day: String(ModeRandom.seed()), startedAt: Date(), endless: true)
        run.save(.grid)
        return run
    }
    /// Finished: the next unlimited grid will be a new one.
    static func clearEndless() { UserDefaults.standard.removeObject(forKey: key(.grid, endless: true)) }
    func elapsedMs(_ now: Date = Date()) -> Int { max(0, Int(now.timeIntervalSince(startedAt) * 1000)) }
    /// The time counted: the clock plus 20 s per hint.
    func totalMs(_ now: Date = Date()) -> Int {
        min(elapsedMs(now) + hints * DefiSchedule.hintMs + (catchUp == true ? DailyScore.catchUpPenaltyMs : 0), DefiSchedule.maxMs)
    }
}

/// The top of a Défi game: close, title, clock (hints already counted in).
private struct DefiTopBar: View {
    var title: String
    var subtitle: String
    var time: () -> Int
    var close: () -> Void
    var body: some View {
        HStack {
            CircleIconButton(symbol: "xmark", label: "Fermer", action: close)
            Spacer()
            TimelineView(.periodic(from: .now, by: 1)) { _ in
                Text(Format.clock(time())).scaledFont(14, .bold).monospacedDigit().foregroundStyle(Palette.foreground)
                    .padding(.horizontal, 13).frame(minHeight: 36).glassCapsule()
                    .accessibilityLabel("Chrono")
            }
        }
        .overlay {
            VStack(spacing: 1) {
                Text(title).scaledFont(16, .semibold)
                Text(subtitle).scaledFont(12).foregroundStyle(Palette.tertiary)
            }.lineLimit(1).accessibilityElement(children: .combine).accessibilityAddTraits(.isHeader)
        }
        .frame(minHeight: 48)
    }
}

// MARK: - Grid board

/// The 6 × 6 consonants. A slide along a row, a column or a diagonal selects a line; found words stay
/// under a gold capsule (the "surligneur").
struct GridBoard: View {
    let letters: String
    /// Cells of each word found, in reading order.
    var found: [[Int]]
    /// Cells shown in gold (a hint, the tutorial's target, the mystery's letters).
    var glow: Set<Int> = []
    /// Cells dimmed (the words' cells once the mystery is to find).
    var dimmed: Set<Int> = []
    var enabled = true
    var select: ([Int]) -> Void
    @State private var start: Int?
    @State private var selection: [Int] = []
    private let size = DefiGrid.size

    var body: some View {
        GeometryReader { geo in
            let side = min(geo.size.width, geo.size.height)
            let cell = side / CGFloat(size)
            ZStack(alignment: .topLeading) {
                // The mystery word to find: only its letters stay in gold, on full gold discs; the words found go grey
                // and quiet (Yasin, 5 Dec, notes/grille-6x6/mot-mystere-lettres-or.png, left).
                let mystery = !dimmed.isEmpty
                Canvas { context, _ in
                    for cells in found {
                        if mystery { capsule(context, cells, cell: cell, fill: Color.white.opacity(0.04), stroke: Color.white.opacity(0.16)) }
                        else { capsule(context, cells, cell: cell, fill: Palette.accent.opacity(0.2), stroke: Palette.accent) }
                    }
                    if selection.count > 0 { capsule(context, selection, cell: cell, fill: Color.white.opacity(0.16), stroke: Color.white.opacity(0.5)) }
                }
                let chars = Array(letters)
                let inFound = Set(found.flatMap { $0 })
                ForEach(0..<(size * size), id: \.self) { index in
                    Text(String(chars[index]))
                        .font(.system(size: cell * 0.44, weight: .semibold, design: .rounded))
                        .fontWeight(mystery && glow.contains(index) ? .heavy : .semibold)
                        .foregroundStyle(mystery ? (glow.contains(index) ? Palette.ink : Palette.secondary)
                                         : glow.contains(index) || inFound.contains(index) ? Palette.accent : Palette.foreground)
                        .opacity(dimmed.contains(index) ? 0.3 : 1)
                        .frame(width: cell, height: cell)
                        .background {
                            if glow.contains(index) {
                                if mystery {
                                    Circle().fill(Palette.accent).padding(cell * 0.12).shadow(color: Palette.accent.opacity(0.55), radius: cell * 0.18)
                                } else {
                                    Circle().strokeBorder(Palette.accent, lineWidth: 2).padding(cell * 0.1)
                                }
                            }
                        }
                        .position(x: (CGFloat(index % size) + 0.5) * cell, y: (CGFloat(index / size) + 0.5) * cell)
                }
            }
            .frame(width: side, height: side)
            .contentShape(Rectangle())
            .gesture(DragGesture(minimumDistance: 0)
                .onChanged { drag in
                    guard enabled else { return }
                    if start == nil {
                        start = cellAt(drag.startLocation, cell: cell)
                        Haptics.key()
                    }
                    guard let start else { return }
                    let line = snapped(from: start, to: drag.location, cell: cell)
                    if line != selection {
                        if line.count != selection.count { Haptics.selection() }
                        selection = line
                    }
                }
                .onEnded { _ in
                    let picked = selection
                    start = nil
                    selection = []
                    if enabled, picked.count > 1 { select(picked) }
                })
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .aspectRatio(1, contentMode: .fit)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Grille de consonnes")
        .accessibilityValue(letters.chunked(size))
    }

    private func cellAt(_ point: CGPoint, cell: CGFloat) -> Int {
        let col = min(size - 1, max(0, Int(point.x / cell)))
        let row = min(size - 1, max(0, Int(point.y / cell)))
        return row * size + col
    }

    /// The line from the first cell towards the finger, snapped to the nearest of the 8 directions.
    private func snapped(from start: Int, to point: CGPoint, cell: CGFloat) -> [Int] {
        let sr = start / size, sc = start % size
        let dx = point.x / cell - (CGFloat(sc) + 0.5)
        let dy = point.y / cell - (CGFloat(sr) + 0.5)
        guard hypot(dx, dy) > 0.45 else { return [start] }
        let octant = Int((atan2(dy, dx) / (.pi / 4)).rounded())
        let directions = [(0, 1), (1, 1), (1, 0), (1, -1), (0, -1), (-1, -1), (-1, 0), (-1, 1)]
        let (rowStep, colStep) = directions[((octant % 8) + 8) % 8]
        let along = (dx * CGFloat(colStep) + dy * CGFloat(rowStep)) / CGFloat(rowStep * rowStep + colStep * colStep)
        var steps = max(0, Int(along.rounded()))
        while steps > 0 {
            let r = sr + rowStep * steps, c = sc + colStep * steps
            if (0..<size).contains(r) && (0..<size).contains(c) { break }
            steps -= 1
        }
        return (0...steps).map { (sr + rowStep * $0) * size + sc + colStep * $0 }
    }

    private func capsule(_ context: GraphicsContext, _ cells: [Int], cell: CGFloat, fill: Color, stroke: Color) {
        guard let first = cells.first, let last = cells.last else { return }
        func center(_ i: Int) -> CGPoint { CGPoint(x: (CGFloat(i % size) + 0.5) * cell, y: (CGFloat(i / size) + 0.5) * cell) }
        let a = center(first), b = center(last)
        let height = cell * 0.74
        let length = hypot(b.x - a.x, b.y - a.y) + height
        let rect = CGRect(x: -length / 2, y: -height / 2, width: length, height: height)
        let transform = CGAffineTransform(translationX: (a.x + b.x) / 2, y: (a.y + b.y) / 2).rotated(by: atan2(b.y - a.y, b.x - a.x))
        let path = Path(roundedRect: rect, cornerRadius: height / 2).applying(transform)
        context.fill(path, with: .color(fill))
        context.stroke(path, with: .color(stroke), lineWidth: 1.6)
    }
}

private extension String {
    /// "BLPTHC, MSNKRV, …" for VoiceOver.
    func chunked(_ n: Int) -> String {
        let chars = Array(self)
        return stride(from: 0, to: chars.count, by: n).map { String(chars[$0..<min($0 + n, chars.count)]) }.joined(separator: ", ")
    }
}

// MARK: - Grille du jour

struct GridGameView: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    /// Called with the next step of the Défi to open once this game has closed (nil: back to the page).
    var next: (GameRoute?) -> Void
    /// A missed day of this week, caught up (nil: today).
    var catchUpDay: String?
    /// Grilles en illimité: a grid built from the Classique cards, no ranking.
    var endless = false
    @AppStorage("cnsnn.gridTutorialSeen") private var tutorialSeen = false
    @AppStorage(EndlessGridCount.key) private var endlessDone = 0
    @State private var day: String
    init(catchUpDay: String? = nil, endless: Bool = false, next: @escaping (GameRoute?) -> Void) {
        self.catchUpDay = catchUpDay
        self.endless = endless
        self.next = next
        _day = State(initialValue: catchUpDay ?? DailySchedule.key())
    }
    @State private var run = DefiRun(day: "", startedAt: Date())
    @State private var hinted: Int?
    /// Shared by every clue of the list, so they all keep the same size.
    @State private var clueScale: CGFloat = 1
    @State private var answer = ""
    @State private var wrong = false
    @State private var shakes: CGFloat = 0
    @State private var mysteryHints = 0
    /// Asked before the hint that shows the whole word (Yasin, 5 Dec).
    @State private var confirmReveal = false
    /// Where the caret is in the mystery word (nil: at the end), moved like in the other games (Yasin, 5 Dec).
    @State private var cursor: Int?
    /// Height of what sits under the grid (the clue card, or the mystery word): the grid takes what is left.
    @State private var belowHeight: CGFloat = 0
    @State private var finished: DefiResult?
    @State private var loaded = false
    /// Built once when the game opens (a few milliseconds), not at every redraw.
    @State private var endlessGrid: DefiGrid?
    private var grid: DefiGrid { endlessGrid ?? DefiSchedule.grid(forKey: day) }
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// The mot mystère just found: its discs fly onto the word, which bursts like a found word, then the result.
    @State private var celebration: DefiResult?
    /// The discs and the answer line leave the screen to the celebration, which draws them from its first image.
    @State private var flying = false
    @State private var gridFrame: CGRect = .zero
    @State private var answerFrame: CGRect = .zero
    private var foundSet: Set<Int> { Set(run.found) }
    private var allFound: Bool { run.found.count >= grid.words.count }

    var body: some View {
        ZStack {
            AmbientBackground(dimmed: finished == nil)
            if endless {
                if let finished { EndlessResultView(grid: grid, result: finished, done: endlessDone, next: finish) } else if loaded { game }
            } else if !tutorialSeen && !RuntimeFlags.isTesting && finished == nil && state.defiResult(.grid, day: day) == nil {
                GridTutorial { tutorialSeen = true; run = DefiRun.load(.grid, day: day, catchUp: catchUpDay != nil).keeping(grid.words.count).restarted(.grid) }
                    .transition(.opacity)
            } else if let result = finished ?? state.defiResult(.grid, day: day) {
                DefiResultView(kind: .grid, answer: grid.mystery.uppercased(), detail: grid.clue, result: result, celebrate: finished != nil,
                               catchUpDay: catchUpDay, next: finish)
            } else if loaded {
                game
            }
            if let celebration {
                let word = grid.mystery.uppercased()
                let discs = mysteryDiscs(word)
                WordCelebration(word: word, from: String(LetterBurst.discLetters(Array(word), count: .max)), boardSize: 40,
                                origin: answerFrame, showsRank: false, standing: { nil },
                                showSheet: { if finished == nil { finished = celebration } },
                                started: { flying = true },
                                ended: { self.celebration = nil },
                                arriving: discs.centers, discSize: discs.size)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .transition(.identity)
            }
        }
        .animation(CNSNNTheme.ease, value: tutorialSeen)
        .animation(CNSNNTheme.ease, value: finished)
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
        .task {
            // Played from the home page: the Défi tab needs no discovery any more (Yasin 15 Dec, build 60).
            UserDefaults.standard.set(true, forKey: DefiIntroOverlay.seenKey)
            WordSound.warm()
            if endless {
                let saved = DefiRun.loadEndless()
                let made = EndlessGrid.make(seed: UInt64(saved.day) ?? 0)
                endlessGrid = made
                run = saved.keeping(made.words.count)
                loaded = true
                return
            }
            run = DefiRun.load(.grid, day: day, catchUp: catchUpDay != nil).keeping(grid.words.count)
            // Screen test only (CNSNNScreenshotTests.testDefiFit): every word found, to check the mystery-word screen.
            if RuntimeFlags.isTesting, ProcessInfo.processInfo.arguments.contains("--grid-solved") { run.found = Array(grid.words.indices) }
            loaded = true
            // Screen test only (testDefiCelebration): the mystery word given at once, to see the place counted up.
            if RuntimeFlags.isTesting, ProcessInfo.processInfo.arguments.contains("--defi-celebrate") {
                run.found = Array(grid.words.indices); answer = grid.mystery; submitMystery()
            }
        }
    }

    private func finish(_ continueDefi: Bool) {
        if endless {
            next(continueDefi ? GameRoute(mode: .classic, defi: .grid, endless: true) : nil)
            dismiss()
            return
        }
        let phraseLeft = catchUpDay == nil && state.defiResult(.phrase, day: day) == nil
        var route: GameRoute? = nil
        if continueDefi { route = phraseLeft ? GameRoute(mode: .classic, defi: .phrase) : DefiResultView.afterDefi(state.progress, day: day) }
        next(route)
        dismiss()
    }

    private var game: some View {
        VStack(spacing: 0) {
            DefiTopBar(title: endless ? "Grilles en illimité" : "Grille du jour", subtitle: grid.theme, time: { run.totalMs() }, close: { dismiss() })
            // Everything on one screen, without scrolling (Yasin, iPhone and Galaxy S9, 5 Dec): the grid takes the
            // height the clues leave, between 200 and 310 points (still big enough to slide a finger on), and
            // shrinks once every word is found. The ScrollView only helps on the very longest clue lists.
            GeometryReader { geo in
                let compact = geo.size.height < 660
                let room = geo.size.height - belowHeight - 22
                let side = allFound ? min(200, max(140, room)) : min(380, geo.size.width, max(200, room))
                ScrollView {
                    VStack(spacing: compact ? 8 : 10) {
                        GridBoard(letters: grid.letters, found: run.found.map { grid.words[$0].cells },
                                  glow: allFound ? (flying ? [] : Set(grid.freeCells)) : Set(hinted.map { [grid.words[$0].cells[0]] } ?? []),
                                  dimmed: allFound ? Set(grid.words.flatMap(\.cells)) : [],
                                  enabled: !allFound, select: pick)
                            .frame(width: side, height: side)
                            .background(GeometryReader { board in
                                Color.clear.onAppear { gridFrame = board.frame(in: .global) }
                                    .onChange(of: board.frame(in: .global)) { _, new in gridFrame = new }
                            })
                            .padding(.top, 4)
                            .animation(CNSNNTheme.ease, value: side)
                        Group { if allFound { mystery } else { clues(compact: compact) } }
                            .background(GeometryReader { below in
                                Color.clear.onAppear { belowHeight = below.size.height }
                                    .onChange(of: below.size.height) { _, height in belowHeight = height }
                            })
                    }.padding(.bottom, 8).frame(maxWidth: .infinity)
                }.scrollIndicators(.hidden).scrollBounceBehavior(.basedOnSize)
                // Back to the top when the mystery word starts: the small grid, the clue and the answer line all show.
                .id(allFound)
            }
            if allFound {
                LetterKeyboard(press: { letter in
                    wrong = false
                    guard letter != " " else { return }
                    editMystery { $0.insert(letter) }; Haptics.key()
                }, delete: { wrong = false; editMystery { $0.deleteBackward() } },
                   clear: { answer = ""; cursor = nil },
                   moveCursor: { steps in editMystery { $0.move(by: steps) } }, submit: submitMystery)
            }
        }.padding(.horizontal, 16).padding(.top, 4).padding(.bottom, 6).readableWidth()
    }

    /// The prototype Yasin validated (notes/grille-6x6/grille.html): one glass card, "MOTS CACHÉS 0/9" on top,
    /// then one line per hidden word: its clue, and a "_" per consonant to find; once found, a mint check and the
    /// whole word with its vowels in gold.
    /// The hint button sits in the card's header, next to the count (validated mockup, 5 Dec), to save a line.
    private func clues(compact: Bool) -> some View {
            VStack(spacing: 0) {
                HStack(spacing: 8) {
                    Text("MOTS CACHÉS").scaledFont(13, .bold).tracking(2.2).foregroundStyle(Palette.secondary)
                    (Text("\(run.found.count)").foregroundColor(Palette.mint) + Text("/\(grid.words.count)"))
                        .scaledFont(15, .bold).monospacedDigit()
                        .accessibilityElement(children: .ignore).accessibilityLabel("\(run.found.count) mots trouvés sur \(grid.words.count)")
                    Spacer(minLength: 4)
                    Button { hint() } label: {
                        Text("Indice +20 s").scaledFont(13, .semibold).padding(.horizontal, 12).frame(minHeight: 30).glassCapsule()
                    }.buttonStyle(PressStyle(scale: 0.95)).accessibilityIdentifier("grid.hint").accessibilityLabel("Indice, plus 20 secondes")
                }
                .padding(.bottom, 4)
                ForEach(grid.words.indices, id: \.self) { index in
                    let word = grid.words[index]
                    let done = foundSet.contains(index)
                    if index > 0 { Rectangle().fill(Color.white.opacity(0.06)).frame(height: 1) }
                    HStack(alignment: .center, spacing: 12) {
                        // One line per clue, a long one in smaller letters, so the grid gets the room (Yasin chose the
                        // compact list, 5 Dec, notes/grille-6x6/grille-plus-grande-A-B.png).
                        let size: CGFloat = compact ? 12.5 : 13.5
                        // One line and ONE size for every clue (Yasin, 6 Dec: mixed sizes "gâche tout"): the whole list
                        // shrinks together until its longest clue fits, down to 80 %; beyond that, a clue still too long goes on
                        // two lines rather than ending with "…" (Yasin, 9 Dec: clues cut on iPhone 12 Pro / 15 Pro).
                        Text(word.clue).scaledFont(size * clueScale).lineLimit(clueScale > 0.8 ? 1 : 2)
                            .fixedSize(horizontal: false, vertical: true)
                            .background {
                                ViewThatFits(in: .horizontal) {
                                    Text(word.clue).scaledFont(size * clueScale).lineLimit(1).hidden()
                                    Color.clear.task(id: clueScale) { if clueScale > 0.8 { clueScale = max(0.8, clueScale - 0.04) } }
                                }
                            }
                        .foregroundStyle(done ? Palette.secondary : hinted == index ? Palette.accent : Palette.foreground.opacity(0.88))
                        .frame(maxWidth: .infinity, alignment: .leading)
                        if done {
                            HStack(spacing: 6) {
                                Text("✓").foregroundStyle(Palette.mint)
                                Text(GameView.goldVowels(word.word.uppercased())).tracking(2)
                            }.scaledFont(compact ? 13 : 14, .bold).lineLimit(1)
                        } else {
                            Text(Array(repeating: "_", count: word.cells.count).joined(separator: " ")).scaledFont(compact ? 13 : 14, .bold).tracking(2)
                                .lineLimit(1).foregroundStyle(Palette.secondary).accessibilityLabel("\(word.cells.count) consonnes")
                        }
                    }
                    .padding(.vertical, compact ? 3 : 4)
                    .accessibilityElement(children: .combine)
                    .accessibilityIdentifier(index == grid.words.count - 1 ? "grid.clue.last" : "grid.clue.\(index)")
                }
            }
            .padding(.top, 10).padding(.horizontal, 16).padding(.bottom, 4)
            .background(RoundedRectangle(cornerRadius: 26, style: .continuous).fill(Color.white.opacity(0.055)))
            .overlay(RoundedRectangle(cornerRadius: 26, style: .continuous).strokeBorder(Color.white.opacity(0.10), lineWidth: 1))
    }

    private var mystery: some View {
        VStack(spacing: 10) {
            SectionKicker(text: "Mot mystère", color: Palette.accent)
            Text(grid.clue).scaledFont(16).multilineTextAlignment(.center).foregroundStyle(Palette.secondary)
            Text("\(grid.freeCells.count) lettres dorées, dans le désordre").scaledFont(12).foregroundStyle(Palette.tertiary)
            // Where the word goes, as in the prototype: "votre réponse" on a line until the first letter.
            HStack(spacing: 0) {
                if answer.isEmpty {
                    Text("votre réponse").font(Typo.serifItalic(24)).foregroundStyle(Palette.tertiary)
                    Caret()
                } else {
                    AnswerLetters(answer: answer, wrong: wrong, cursor: cursor, place: { index in editMystery { $0.place(index) } })
                    if TypedAnswer(text: answer, cursor: cursor).inside == nil && celebration == nil { Caret() }
                }
            }
            .opacity(flying ? 0 : 1)
            .frame(maxWidth: .infinity, minHeight: 40)
            .background(GeometryReader { line in
                Color.clear.onAppear { answerFrame = line.frame(in: .global) }
                    .onChange(of: line.frame(in: .global)) { _, new in answerFrame = new }
            })
            .padding(.bottom, 6)
            .overlay(alignment: .bottom) { Rectangle().fill(Palette.foreground.opacity(0.55)).frame(height: 1).padding(.horizontal, 30) }
            .modifier(Shake(animatableData: shakes))
            .accessibilityElement(children: .ignore)
            .accessibilityIdentifier("grid.answer")
            .accessibilityLabel(answer.isEmpty ? "Votre réponse, vide. Tapez le mot mystère sur le clavier." : "Votre réponse : " + answer)
            // Like the Mot du jour: when the next hint would be the last letter, it shows the word (Yasin, 5 Dec).
            Button {
                if revealsWord && rightLetters < WordEngine.normalize(grid.mystery).count { confirmReveal = true } else { mysteryHint() }
            } label: {
                Text(revealsWord ? "Afficher le mot (+20 s)" : "Indice (+20 s)").scaledFont(14, .semibold).padding(.horizontal, 14).frame(minHeight: 36).glassCapsule()
            }.buttonStyle(PressStyle(scale: 0.95)).accessibilityIdentifier("grid.mysteryHint")
        }.frame(maxWidth: .infinity)
        .confirmationDialog("Afficher le mot ? La grille se termine, avec 20 s de plus.", isPresented: $confirmReveal, titleVisibility: .visible) {
            Button("Afficher le mot") { mysteryHint() }
            Button("Continuer", role: .cancel) {}
        }
    }

    private func pick(_ selection: [Int]) {
        guard let index = grid.match(selection, found: foundSet) else { Haptics.retry(); return }
        Haptics.success()
        run.found.append(index)
        if hinted == index { hinted = nil }
        run.save(.grid)
        if allFound { AccessibilityNotification.Announcement("Tous les mots sont trouvés. À vous de trouver le mot mystère.").post() }
    }

    /// First the start of a word (its first letter in gold), then the whole word.
    private func hint() {
        Haptics.selection()
        run.hints += 1
        if let hinted, !foundSet.contains(hinted) {
            run.found.append(hinted)
            self.hinted = nil
        } else {
            hinted = grid.words.indices.first { !foundSet.contains($0) }
        }
        run.save(.grid)
    }

    /// The mystery word's first letters, one more each time.
    /// How many letters typed so far are already right, from the start.
    private var rightLetters: Int {
        zip(WordEngine.normalize(answer), WordEngine.normalize(grid.mystery)).prefix { $0 == $1 }.count
    }
    /// The next hint would give the last letter (or the word is already typed whole): it shows the word instead.
    private var revealsWord: Bool { max(mysteryHints, rightLetters) + 1 >= WordEngine.normalize(grid.mystery).count }

    private func editMystery(_ change: (inout TypedAnswer) -> Void) {
        var typed = TypedAnswer(text: answer, cursor: cursor, limit: 20)
        change(&typed)
        answer = typed.text; cursor = typed.cursor
    }

    private func mysteryHint() {
        Haptics.selection()
        // The word already typed whole and right: nothing to give, it is just sent (no penalty).
        if rightLetters >= WordEngine.normalize(grid.mystery).count { submitMystery(); return }
        let reveal = revealsWord
        run.hints += 1
        run.save(.grid)
        if reveal { answer = WordEngine.normalize(grid.mystery); cursor = nil; wrong = false; submitMystery(); return }
        // The next letter after what is already right: "C" typed for CALENDRIER gives "CA", never "C" again
        // (Yasin's test, 4 Dec: a hint after a right start used to show nothing and still cost 20 s).
        let target = Array(WordEngine.normalize(grid.mystery))
        let typed = Array(WordEngine.normalize(answer))
        let right = zip(typed, target).prefix { $0 == $1 }.count
        mysteryHints = min(target.count, max(mysteryHints, right) + 1)
        answer = String(target.prefix(mysteryHints)); cursor = nil
        wrong = false
    }

    /// The gold discs' centres on screen, in the order of the word's consonants (each consonant takes the first free
    /// disc with its letter), and their size: the same discs as GridBoard draws.
    private func mysteryDiscs(_ word: String) -> (centers: [CGPoint], size: CGFloat) {
        let cell = gridFrame.width / CGFloat(DefiGrid.size), letters = Array(grid.letters)
        var free = grid.freeCells, centers: [CGPoint] = []
        for consonant in LetterBurst.discLetters(Array(word), count: .max) {
            guard !free.isEmpty else { break }
            let at = free.firstIndex { LetterBurst.fold(String(letters[$0])) == LetterBurst.fold(String(consonant)) } ?? 0
            let index = free.remove(at: at)
            centers.append(CGPoint(x: gridFrame.minX + (CGFloat(index % DefiGrid.size) + 0.5) * cell,
                                   y: gridFrame.minY + (CGFloat(index / DefiGrid.size) + 0.5) * cell))
        }
        return (centers, cell * 0.76)
    }

    private func submitMystery() {
        guard !answer.isEmpty, celebration == nil else { return }
        if grid.mysteryMatches(answer) {
            Haptics.success()
            let result = DefiResult(timeMs: run.totalMs(), hints: run.hints)
            if endless {
                DefiRun.clearEndless()
                endlessDone += 1
            } else {
                state.recordDefi(.grid, day: day, timeMs: result.timeMs, hints: run.hints)
            }
            // The discs fly onto the word, which bursts (Yasin 24 Dec, C), then the result; at once with Reduce Motion.
            if reduceMotion || RuntimeFlags.isTesting || gridFrame == .zero || answerFrame == .zero { finished = result } else { celebration = result }
        } else {
            Haptics.failure()
            wrong = true
            withAnimation(.linear(duration: 0.4)) { shakes += 1 }
        }
    }
}

private extension DefiRun {
    /// After the tutorial, the clock starts now (the tutorial does not count).
    /// A run saved by another version of the app (another grid that day): only the words this grid has, once each.
    func keeping(_ words: Int) -> DefiRun {
        var run = self, seen = Set<Int>()
        run.found = found.filter { (0..<words).contains($0) && seen.insert($0).inserted }
        return run
    }
    func restarted(_ kind: DefiKind) -> DefiRun {
        guard found.isEmpty && hints == 0 else { return self }
        let run = DefiRun(day: day, startedAt: Date(), catchUp: catchUp)
        run.save(kind)
        return run
    }
}

/// How many unlimited grids this phone has finished (practice only: kept on the phone, never sent).
enum EndlessGridCount {
    static let key = "cnsnn.endlessGrids"
}

/// The end of an unlimited grid: the mystery word, the time, and the next grid straight away.
struct EndlessResultView: View {
    var grid: DefiGrid
    var result: DefiResult
    var done: Int
    var next: (Bool) -> Void
    var body: some View {
        VStack(spacing: 0) {
            Spacer()
            VStack(spacing: 14) {
                SectionKicker(text: "Grilles en illimité", color: Palette.accent)
                HighlightedWord(word: grid.mystery.uppercased(), font: Typo.serif(46))
                Text(grid.clue).scaledFont(15).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
                HStack(spacing: 12) {
                    stat(Format.clock(result.timeMs), (result.hints ?? 0) > 0 ? "dont \((result.hints ?? 0) * 20) s d’indices" : "sans indice")
                    stat(Format.number(done), done > 1 ? "grilles terminées" : "grille terminée")
                }.padding(.top, 6)
                HStack(spacing: 10) {
                    Button("Terminer") { next(false) }.buttonStyle(GlassPillStyle(height: 54))
                    Button("Grille suivante") { Haptics.selection(); next(true) }.buttonStyle(PrimaryPillStyle(height: 54)).layoutPriority(1)
                        .accessibilityIdentifier("endless.next")
                }.padding(.top, 10)
            }
            .frame(maxWidth: .infinity)
            .glassCard(radius: 34, padding: 22)
            .padding(.horizontal, 8).padding(.bottom, 8)
        }
        .readableWidth()
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
    private func stat(_ value: String, _ label: String) -> some View {
        VStack(spacing: 2) {
            Text(value).scaledFont(26, .bold).monospacedDigit().lineLimit(1).minimumScaleFactor(0.6)
            Text(label).scaledFont(12).foregroundStyle(Palette.secondary).lineLimit(2).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity, minHeight: 64)
        .glassPanel(radius: 22, padding: 12)
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Grid tutorial

/// The first Grille: played on an example (MAISON in a row, JARDIN on a diagonal, CHAT from right to left).
struct GridTutorial: View {
    var done: () -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var step = 0
    @State private var found: [[Int]] = []
    @State private var missed = false
    static let letters = "BLPTHC" + "MSNKRV" + "GJFLPB" + "TCRSML" + "NVPDBG" + "FLRSNT"
    static let steps: [(cells: [Int], text: String, word: String)] = [
        ([6, 7, 8], "Glissez le doigt sur M S N pour trouver MAISON.", "MAISON"),
        ([13, 20, 27, 34], "Les mots vont aussi en diagonale : trouvez JARDIN (J R D N).", "JARDIN"),
        ([5, 4, 3], "Et parfois à l’envers : trouvez CHAT (C H T), de droite à gauche.", "CHAT"),
    ]
    var body: some View {
        VStack(spacing: 16) {
            HStack {
                CircleIconButton(symbol: "xmark", label: "Fermer") { dismiss() }
                Spacer()
                Button("Passer") { done() }.scaledFont(15, .semibold).foregroundStyle(Palette.secondary).hitTarget()
            }.frame(minHeight: 48)
            SectionKicker(text: "Comment jouer", color: Palette.accent)
            Group {
                if step < Self.steps.count {
                    Text(Self.steps[step].text)
                } else {
                    Text("Bravo ! Dans la vraie grille, les lettres qui restent forment le mot mystère.")
                }
            }
            .scaledFont(19, .semibold).multilineTextAlignment(.center).frame(minHeight: 60)
            .id(step).transition(.opacity)
            GridBoard(letters: Self.letters, found: found, glow: step < Self.steps.count ? Set(Self.steps[step].cells) : [],
                      enabled: step < Self.steps.count, select: pick)
                .frame(maxWidth: 360)
                .modifier(Shake(animatableData: missed ? 1 : 0))
            Spacer(minLength: 0)
            if step >= Self.steps.count {
                Button("Jouer la grille du jour", action: done).buttonStyle(PrimaryPillStyle(height: 56))
                    .accessibilityIdentifier("grid.tutorial.play")
            }
        }
        .padding(.horizontal, 20).padding(.top, 4).padding(.bottom, 12).readableWidth()
        .animation(CNSNNTheme.ease, value: step)
    }
    private func pick(_ selection: [Int]) {
        guard step < Self.steps.count else { return }
        let target = Self.steps[step].cells
        if selection == target || selection == target.reversed() {
            Haptics.success()
            found.append(target)
            step += 1
        } else {
            Haptics.retry()
            withAnimation(.linear(duration: 0.4)) { missed.toggle() }
        }
    }
}

// MARK: - Phrase du jour

struct PhraseGameView: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    var next: (GameRoute?) -> Void
    /// A missed day of this week, caught up (nil: today).
    var catchUpDay: String?
    @State private var day: String
    init(catchUpDay: String? = nil, next: @escaping (GameRoute?) -> Void) {
        self.catchUpDay = catchUpDay
        self.next = next
        _day = State(initialValue: catchUpDay ?? DailySchedule.key())
    }
    @State private var run = DefiRun(day: "", startedAt: Date())
    @State private var cursor: Int?
    @State private var answer = ""
    @State private var wrong = false
    @State private var shakes: CGFloat = 0
    @State private var finished: DefiResult?
    @State private var loaded = false
    private var phrase: DefiPhrase { DefiSchedule.phrase(forKey: day) }

    var body: some View {
        ZStack {
            AmbientBackground(dimmed: finished == nil)
            if let result = finished ?? state.defiResult(.phrase, day: day) {
                DefiResultView(kind: .phrase, answer: phrase.text, detail: phrase.moral, result: result, celebrate: finished != nil,
                               catchUpDay: catchUpDay, next: finish)
            } else if loaded {
                game
            }
        }
        .animation(CNSNNTheme.ease, value: finished)
        .dynamicTypeSize(...DynamicTypeSize.xxxLarge)
        .task {
            // Played from the home page: the Défi tab needs no discovery any more (Yasin 15 Dec, build 60).
            UserDefaults.standard.set(true, forKey: DefiIntroOverlay.seenKey)
            run = DefiRun.load(.phrase, day: day, catchUp: catchUpDay != nil)
            loaded = true
        }
    }

    private func finish(_ continueDefi: Bool) {
        let gridLeft = catchUpDay == nil && state.defiResult(.grid, day: day) == nil
        var route: GameRoute? = nil
        if continueDefi { route = gridLeft ? GameRoute(mode: .classic, defi: .grid) : DefiResultView.afterDefi(state.progress, day: day) }
        next(route)
        dismiss()
    }

    private var game: some View {
        VStack(spacing: 0) {
            DefiTopBar(title: "Phrase du jour", subtitle: "\(phrase.wordCount) mots", time: { run.totalMs() }, close: { dismiss() })
            ScrollView {
                VStack(spacing: 14) {
                    // Like the Mot du jour (Yasin, 4 Dec): first the consonants alone, the 1st hint gives the moral,
                    // then each hint one more word in full.
                    let words = shownWords
                    // The words given by a hint with their vowels in gold, like every other mode (Yasin, 5 Dec).
                    Text(GameView.goldVowels(phrase.hinted(words)))
                        .font(Typo.serif(40)).tracking(2).multilineTextAlignment(.center)
                        .lineLimit(4).minimumScaleFactor(0.4)
                        .frame(maxWidth: .infinity).padding(.top, 18)
                        .accessibilityLabel("Consonnes : " + phrase.hinted(words))
                    if run.hints >= 1 {
                        VStack(spacing: 4) {
                            SectionKicker(text: "La morale", color: Palette.accent)
                            Text(phrase.moral).scaledFont(16).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
                        }.transition(.opacity)
                    }
                    Button { hint() } label: {
                        Text(run.hints == 0 ? "Indice : la morale (+20 s)" : run.hints == 1 ? "Indice : un mot (+20 s)" : "Encore un mot (+20 s)").scaledFont(14, .semibold)
                            .padding(.horizontal, 14).frame(minHeight: 36).glassCapsule()
                    }.buttonStyle(PressStyle(scale: 0.95)).disabled(run.hints >= 1 && shownWords >= phrase.wordCount)
                        .accessibilityIdentifier("phrase.hint")
                }.padding(.horizontal, 4)
            }.scrollIndicators(.hidden).scrollBounceBehavior(.basedOnSize)
            typed
                .frame(minHeight: 70).modifier(Shake(animatableData: shakes))
                .padding(.vertical, 8)
            LetterKeyboard(press: { letter in
                wrong = false
                edit { $0.insert(letter) }; Haptics.key()
            }, delete: { wrong = false; edit { $0.deleteBackward() } },
               clear: { answer = ""; cursor = nil },
               moveCursor: { steps in edit { $0.move(by: steps) } }, submit: submit)
        }.padding(.horizontal, 16).padding(.top, 4).padding(.bottom, 6).readableWidth()
    }

    private func edit(_ change: (inout TypedAnswer) -> Void) {
        var typed = TypedAnswer(text: answer, cursor: cursor, limit: 80)
        change(&typed)
        answer = typed.text; cursor = typed.cursor
    }

    /// What the player typed, word by word on as many lines as needed, the vowels in their colour. The caret
    /// moves with the space bar or the arrows, or a touch on a letter puts it there (Yasin, 5 Dec).
    private var typed: some View {
        let inside = TypedAnswer(text: answer, cursor: cursor).inside
        let caretAt = inside ?? answer.count
        // Each word with the index of its first letter; the space after it is the index after its last letter.
        var words: [(start: Int, letters: [Character])] = []
        var current: [Character] = [], start = 0
        for (index, character) in answer.enumerated() {
            if character == " " { words.append((start, current)); current = []; start = index + 1 } else { current.append(character) }
        }
        words.append((start, current))
        // A word typed without spaces may be longer than the screen: shown in pieces of 14 letters, one under the
        // other, instead of running off both sides (iPhone SE capture, 6 Dec).
        words = words.flatMap { word -> [(start: Int, letters: [Character])] in
            word.letters.count <= 14 ? [word] : stride(from: 0, to: word.letters.count, by: 14).map { offset in
                (start: word.start + offset, letters: Array(word.letters[offset..<min(offset + 14, word.letters.count)]))
            }
        }
        return Group {
            if answer.isEmpty {
                HStack(spacing: 0) { Caret(); Text("Tapez la phrase").scaledFont(20, .medium).foregroundStyle(Palette.tertiary) }
            } else {
                FlowLayout(spacing: 12) {
                    ForEach(words.indices, id: \.self) { number in
                        let word = words[number]
                        HStack(spacing: 0) {
                            ForEach(word.letters.indices, id: \.self) { offset in
                                let index = word.start + offset
                                if index == caretAt { Caret().scaleEffect(0.8) }
                                Text(String(word.letters[offset])).scaledFont(24, .medium).tracking(1.5)
                                    .foregroundStyle(wrong ? Palette.red : Vowels.contains(word.letters[offset]) ? Palette.vowel : Palette.foreground)
                                    .overlay {
                                        GeometryReader { geo in
                                            Color.clear.contentShape(Rectangle())
                                                .onTapGesture { point in edit { $0.place(point.x > geo.size.width / 2 ? index + 1 : index) } }
                                        }
                                    }
                            }
                            // At the end of a piece, the caret only when the next piece is not the rest of the same word.
                            if caretAt == word.start + word.letters.count && (number + 1 == words.count || words[number + 1].start != caretAt) {
                                Caret().scaleEffect(0.8)
                            }
                        }
                        .frame(minWidth: 8, minHeight: 32)
                    }
                }
            }
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(answer.isEmpty ? "Votre réponse, vide" : "Votre réponse : " + answer)
    }

    private var shownWords: Int { run.words ?? max(0, run.hints - 1) }

    /// The 1st hint gives the moral; each next one the word after those shown or already typed right.
    private func hint() {
        Haptics.selection()
        withAnimation(CNSNNTheme.ease) {
            if run.hints >= 1 { run.words = phrase.nextWords(shown: shownWords, answer: answer) }
            run.hints += 1
        }
        run.save(.phrase)
    }

    private func submit() {
        guard !answer.isEmpty else { return }
        if phrase.matches(answer) {
            Haptics.success()
            let result = DefiResult(timeMs: run.totalMs(), hints: run.hints)
            state.recordDefi(.phrase, day: day, timeMs: result.timeMs, hints: run.hints)
            finished = result
        } else {
            Haptics.failure()
            wrong = true
            withAnimation(.linear(duration: 0.4)) { shakes += 1 }
        }
    }
}

// MARK: - Result

/// The end of a Grille or a Phrase: the answer, the time and the place among today's players.
/// The place among today's players, counted up from 9 below and slowing down, a tap each step and a stronger one
/// when it lands, then held: the same as the end of the Mot du jour (GameView's celebration). A tap skips it.
struct DefiRankCelebration: View {
    var place: () -> (rank: Int, players: Int)?
    var done: () -> Void
    @State private var shown: (value: Int, players: Int)?
    @State private var pop = false
    var body: some View {
        // Over the whole screen, the result card blurred behind, the place in the very middle (Yasin, 6 Dec: it sat low
        // and the card showed through).
        GeometryReader { geo in
            ZStack {
                Rectangle().fill(.ultraThinMaterial)
                Palette.ink.opacity(0.45)
                if let shown {
                    RankReveal(kind: .place, shown: shown.value, players: shown.players, pop: pop)
                        .position(x: geo.size.width / 2, y: geo.size.height / 2)
                        .transition(.opacity.combined(with: .scale(scale: 0.85)))
                }
            }
        }
        .ignoresSafeArea()
        .contentShape(Rectangle())
        .onTapGesture { done() }
        .task {
            var waited = 0.0
            while place() == nil, waited < 3 { try? await Task.sleep(for: .seconds(0.1)); waited += 0.1 }
            guard let found = place(), found.rank > 0 else { done(); return }
            let values = RankReveal.steps(to: found.rank)
            let players = max(found.players, found.rank)
            withAnimation(.spring(response: 0.4, dampingFraction: 0.8)) { shown = (values[0], players) }
            Haptics.key()
            for index in values.indices.dropFirst() {
                try? await Task.sleep(for: .seconds(RankReveal.delay(index, of: values.count)))
                shown = (values[index], players)
                Haptics.key()
            }
            try? await Task.sleep(for: .seconds(0.1))
            Haptics.success()
            withAnimation(.spring(response: 0.25, dampingFraction: 0.45)) { pop = true }
            try? await Task.sleep(for: .seconds(0.25))
            withAnimation(.spring(response: 0.3, dampingFraction: 0.7)) { pop = false }
            try? await Task.sleep(for: .seconds(RankReveal.hold))
            done()
        }
    }
}

struct DefiResultView: View {
    @Environment(AppState.self) private var state
    var kind: DefiKind
    var answer: String
    var detail: String
    var result: DefiResult
    /// Just finished (not reopened): the place counted up first, like the end of the Mot du jour (Yasin, 5 Dec).
    var celebrate = false
    /// A missed day caught up: its own day's place, and no "Continuer le défi".
    var catchUpDay: String? = nil
    var next: (Bool) -> Void
    @State private var celebrated = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// The whole Défi just finished (Yasin 24 Dec, notes/animations-defi/, B): the three steps tick one by one on the
    /// notes of the found-word sound, then gold vowels rain on its boom.
    @State private var ticks = 0
    @State private var rain = false
    private var day: String { catchUpDay ?? state.defiToday }
    /// Once the whole day's défi is done, "Jouer en Classique" starts a Classique game (all themes).
    static func afterDefi(_ progress: CNSNNCore.Progress, day: String) -> GameRoute? {
        if DefiProgress.done(progress, day: day) == 3 { return GameRoute(mode: .classic) }
        return nil
    }
    private var stepsLeft: Int { catchUpDay != nil ? 0 : 3 - DefiProgress.done(state.progress, day: day) }
    private var completesDefi: Bool { celebrate && catchUpDay == nil && stepsLeft == 0 }
    var body: some View {
        let stepsLeft = self.stepsLeft
        VStack(spacing: 0) {
            Spacer()
            VStack(spacing: 14) {
                SectionKicker(text: kind.title, color: Palette.accent)
                if kind == .grid {
                    HighlightedWord(word: answer.uppercased(), font: Typo.serif(46))
                } else {
                    Text(answer).font(Typo.serif(32)).multilineTextAlignment(.center).lineLimit(4).minimumScaleFactor(0.5)
                }
                Text(detail).scaledFont(15).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
                HStack(spacing: 12) {
                    stat(Format.clock(result.timeMs), (result.hints ?? 0) > 0 ? "dont \((result.hints ?? 0) * 20) s d’indices" : "sans indice")
                    stat(state.defiPlace(kind, day: day).map { Format.ordinal($0.rank) } ?? "…",
                         state.defiPlace(kind, day: day).map { "sur \(Format.number($0.players)) " + ($0.players > 1 ? "joueurs" : "joueur") } ?? (state.uid == nil ? "hors connexion" : "classement"))
                }.padding(.top, 6)
                if completesDefi { DefiTicks(done: ticks).padding(.top, 4) }
                Text(catchUpDay.map { "Rattrapé pour le " + Format.weekday($0) + ", 5 min comprises" }
                     ?? (stepsLeft == 0 ? "Défi du jour terminé, bravo !" : "Encore \(stepsLeft) sur 3 pour finir le défi du jour"))
                    .scaledFont(14, .semibold).foregroundStyle(stepsLeft == 0 ? Palette.mint : Palette.secondary).padding(.top, 4)
                    .opacity(completesDefi && ticks < 3 ? 0 : 1)
                buttons(stepsLeft: stepsLeft).padding(.top, 10)
                if stepsLeft > 0, state.isClassicBeginner { classicLink }
            }
            .frame(maxWidth: .infinity)
            .glassCard(radius: 34, padding: 22)
            .padding(.horizontal, 8).padding(.bottom, 8)
        }
        .readableWidth()
        .blur(radius: celebrate && !celebrated ? 12 : 0)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .overlay {
            if celebrate && !celebrated {
                DefiRankCelebration(place: { state.defiPlace(kind, day: day) }) {
                    withAnimation(.easeOut(duration: 0.35)) { celebrated = true }
                    Task { await cheer() }
                }
                    .transition(.opacity)
            }
        }
        .overlay { if rain { VowelRain(count: 110).ignoresSafeArea() } }
        .task { await state.refreshDefiPlace(kind, day: day) }
    }
    /// The end buttons, in their own view so the body type-checks quickly (1.7.2).
    @ViewBuilder private func buttons(stepsLeft: Int) -> some View {
        HStack(spacing: 10) {
            if stepsLeft > 0 {
                Button("Plus tard") { next(false) }.buttonStyle(GlassPillStyle(height: 54))
                Button("Continuer le défi") { Haptics.selection(); next(true) }.buttonStyle(PrimaryPillStyle(height: 54)).layoutPriority(1)
                    .accessibilityIdentifier("defi.result.next")
            } else if catchUpDay == nil {
                // 1.7.2 (Yasin 22 Dec): the day's défi done, Classique comes next, so a new player
                // doesn't leave after the Mot du jour, the Phrase and the Grille without one Classique word.
                Button("Terminer") { next(false) }.buttonStyle(GlassPillStyle(height: 54))
                Button("Jouer en Classique") { Haptics.selection(); next(true) }.buttonStyle(PrimaryPillStyle(height: 54)).layoutPriority(1)
                    .accessibilityIdentifier("defi.result.next")
            } else {
                Button("Terminer") { next(false) }.buttonStyle(PrimaryPillStyle(height: 54))
                    .accessibilityIdentifier("defi.result.next")
            }
        }
    }
    /// 1.7.2 (Yasin 22 Dec): a new player who stops the défi here still gets Classique offered.
    private var classicLink: some View {
        Button("Jouer un mot en Classique") {
            Haptics.selection()
            state.classicAfterGame = true
            next(false)
        }
        .scaledFont(15, .semibold).foregroundStyle(Palette.accent).hitTarget()
        .accessibilityIdentifier("defi.result.classic")
    }
    @MainActor private func cheer() async {
        guard completesDefi, ticks == 0 else { return }
        guard !reduceMotion, !RuntimeFlags.isTesting else { ticks = 3; return }
        try? await Task.sleep(for: .seconds(0.35))
        // The 3-vowel sound: a tick on each of its notes, the rain on its boom.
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
        rain = true
        try? await Task.sleep(for: .seconds(5))
        rain = false
    }

    private func stat(_ value: String, _ label: String) -> some View {
        VStack(spacing: 2) {
            Text(value).scaledFont(26, .bold).monospacedDigit().lineLimit(1).minimumScaleFactor(0.6)
            Text(label).scaledFont(12).foregroundStyle(Palette.secondary).lineLimit(2).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity, minHeight: 64)
        .glassPanel(radius: 22, padding: 12)
        .accessibilityElement(children: .combine)
    }
}

/// The three steps of the Défi, ticked one by one when it is finished (here and on the Mot du jour's result sheet).
struct DefiTicks: View {
    var done: Int
    var body: some View {
        HStack(spacing: 8) {
            ForEach(0..<3, id: \.self) { index in
                let on = index < done
                HStack(spacing: 5) {
                    ZStack {
                        Circle().strokeBorder(Palette.foreground.opacity(0.3), lineWidth: 1.5)
                        if on {
                            Circle().fill(Palette.mint)
                            Image(systemName: "checkmark").font(.system(size: 9, weight: .black)).foregroundStyle(Palette.ink)
                        }
                    }
                    .frame(width: 18, height: 18)
                    .scaleEffect(on ? 1 : 0.85)
                    Text(["Mot", "Grille", "Phrase"][index]).scaledFont(13, .semibold).foregroundStyle(on ? Palette.foreground : Palette.secondary)
                }
                .padding(.horizontal, 10).frame(minHeight: 30)
                .background(Capsule().fill(Color.white.opacity(0.06)))
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Mot du jour, Grille et Phrase réussis")
    }
}

// MARK: - 1.7 intro

/// Once, the first time 1.7 opens: one light line and a halo on the Défi tab, which the player taps to go on.
struct DefiIntroOverlay: View {
    static let seenKey = "cnsnn.defiIntroSeen"
    var anchor: Anchor<CGRect>?
    var open: () -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var pulse = false
    var body: some View {
        GeometryReader { geo in
            let rect = anchor.map { geo[$0] } ?? .zero
            let hole = rect.insetBy(dx: -6, dy: -6)
            ZStack(alignment: .topLeading) {
                Path { path in
                    path.addRect(CGRect(origin: .zero, size: geo.size).insetBy(dx: -200, dy: -200))
                    path.addRoundedRect(in: hole, cornerSize: CGSize(width: hole.height / 2, height: hole.height / 2))
                }
                .fill(Color.black.opacity(0.62), style: FillStyle(eoFill: true))
                .contentShape(Rectangle())
                .onTapGesture { location in if hole.contains(location) { open() } }
                if anchor != nil {
                    Capsule().strokeBorder(Palette.accent, lineWidth: 2.5)
                        .frame(width: hole.width, height: hole.height)
                        .scaleEffect(pulse ? 1.12 : 1).opacity(pulse ? 0.4 : 1)
                        .position(x: hole.midX, y: hole.midY)
                        .allowsHitTesting(false)
                    VStack(alignment: .leading, spacing: 8) {
                        SectionKicker(text: "Nouveau", color: Palette.accent)
                        Text("Le Défi du jour").scaledFont(22, .bold)
                        Text("Chaque jour : le Mot du jour, une Grille et une Phrase. Touchez Défi pour commencer.")
                            .scaledFont(15).foregroundStyle(Palette.secondary).fixedSize(horizontal: false, vertical: true)
                    }
                    .frame(maxWidth: 340, alignment: .leading)
                    .glassCard(radius: 26, padding: 18)
                    .frame(width: geo.size.width)
                    .position(x: geo.size.width / 2, y: max(120, rect.minY - 110))
                    .allowsHitTesting(false)
                }
            }
        }
        .ignoresSafeArea()
        .onAppear {
            guard !reduceMotion else { return }
            withAnimation(.easeInOut(duration: 1).repeatForever(autoreverses: true)) { pulse = true }
        }
        .accessibilityElement(children: .contain)
        .accessibilityAction(named: "Ouvrir Défi", open)
    }
}
