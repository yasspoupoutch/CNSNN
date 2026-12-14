import SwiftUI
import CNSNNCore

/// The square "C_" badge of the Mot d'or (notes/design/mot-dor/badges-c.png): Bronze to Légende.
struct GoldBadge: View {
    let badge: Int
    var sparkle = false
    var size: CGFloat = 22

    private var colors: [Color] {
        switch badge {
        case 1: [Color(red: 0.89, green: 0.64, blue: 0.45), Color(red: 0.60, green: 0.35, blue: 0.18), Color(red: 0.37, green: 0.20, blue: 0.09)]
        case 2: [Color(red: 0.96, green: 0.96, blue: 0.97), Color(red: 0.66, green: 0.69, blue: 0.73), Color(red: 0.39, green: 0.42, blue: 0.45)]
        case 3: [Color(red: 1.0, green: 0.89, blue: 0.60), Palette.accent, Color(red: 0.71, green: 0.48, blue: 0.07)]
        case 4: [Color(red: 0.91, green: 0.98, blue: 0.97), Color(red: 0.62, green: 0.85, blue: 0.81), Color(red: 0.31, green: 0.54, blue: 0.53)]
        case 5: [Color(red: 0.72, green: 0.95, blue: 1.0), Color(red: 0.85, green: 0.78, blue: 1.0), Color(red: 0.50, green: 0.91, blue: 1.0)]
        default: [Color(red: 0.29, green: 0.23, blue: 0.61), Color(red: 0.10, green: 0.07, blue: 0.19), Color(red: 0.04, green: 0.03, blue: 0.08)]
        }
    }
    private var letter: Color {
        switch badge {
        case 1: Color(red: 1.0, green: 0.95, blue: 0.90)
        case 2: Color(red: 0.17, green: 0.19, blue: 0.21)
        case 3: Color(red: 0.23, green: 0.15, blue: 0.02)
        case 4: Color(red: 0.07, green: 0.23, blue: 0.22)
        case 5: Color(red: 0.06, green: 0.11, blue: 0.20)
        default: Palette.accent
        }
    }
    private var dash: Color { badge == 4 || badge >= 6 ? Palette.mint : letter }

    var body: some View {
        let radius = size * 0.27
        ZStack {
            RoundedRectangle(cornerRadius: radius, style: .continuous)
                .fill(LinearGradient(colors: colors, startPoint: .topLeading, endPoint: .bottomTrailing))
            RoundedRectangle(cornerRadius: radius, style: .continuous)
                .fill(LinearGradient(colors: [.white.opacity(0.35), .clear, .clear], startPoint: .topLeading, endPoint: .bottomTrailing))
            HStack(alignment: .lastTextBaseline, spacing: size * 0.02) {
                Text("C").font(Typo.wordmark(size * 0.6)).foregroundStyle(letter)
                Capsule().fill(dash).frame(width: size * 0.22, height: max(1.5, size * 0.07)).offset(y: -size * 0.04)
            }.offset(x: -size * 0.04, y: -size * 0.03)
        }
        .frame(width: size, height: size)
        .overlay(RoundedRectangle(cornerRadius: radius, style: .continuous)
            .strokeBorder(badge >= 6 ? Palette.accent : .white.opacity(0.35), lineWidth: max(1, size * 0.03)))
        .shadow(color: badge >= 5 ? (badge >= 6 ? Palette.accent : Color.cyan).opacity(0.45) : .clear, radius: size * 0.2)
        .overlay(alignment: .topTrailing) {
            if sparkle { Text("✨").font(.system(size: size * 0.5)).offset(x: size * 0.3, y: -size * 0.3) }
        }
        .accessibilityElement().accessibilityLabel("Badge Mot d’or " + GoldWord.badgeNames[min(max(badge, 1), 6) - 1] + (sparkle ? ", Mot d’or trouvé" : ""))
    }
}

/// On the Mot du jour's result, in place of the duel prompt (notes/mot-dor/C-ecran-de-fin-vrai-design.png):
/// the week's way to the Mot d'or, the gift on Sunday, and the word itself once the 7 days are played.
struct GoldWeekPanel: View {
    @Environment(AppState.self) private var state
    let today: String
    @State private var found = false
    @State private var playing = false
    @State private var reminderOn = Reminders.isEnabled
    /// 1.7.1 (Yasin: "des animations plutôt que du texte"): the week fills day by day, then the gift jumps.
    @State private var reveal = 7
    @State private var giftJump = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    private static let letters = ["L", "M", "M", "J", "V", "S", "D"]

    var body: some View {
        let lost = state.progress.attempts.contains { $0.mode == .daily && $0.dailyKey == today && $0.onTime && !$0.correct }
        let status = GoldWord.status(state.progress, today: today, frozen: state.official?.frozenDays(today: today, lostToday: lost) ?? [])
        let played = Set(state.progress.attempts.filter { $0.mode == .daily && $0.onTime }.compactMap(\.dailyKey))
        let newcomer = GoldWord.joinedThisWeek(state.progress, today: today)
        VStack(alignment: .leading, spacing: 12) {
            Text("VERS LE MOT D’OR").font(Typo.kicker).tracking(1.4).foregroundStyle(Palette.accent)
            ZStack {
                Rectangle().fill(Color(white: 0.27)).frame(height: 2).padding(.horizontal, 18)
                HStack(spacing: 0) {
                    ForEach(0..<7, id: \.self) { i in
                        if i > 0 { Spacer(minLength: 0) }
                        let key = status.week.indices.contains(i) ? status.week[i] : ""
                        day(i, played: played.contains(key) && i < reveal, frozen: status.frozen.contains(key) && i < reveal, today: i == status.weekday - 1,
                            before: newcomer && i < status.weekday - 1 && !played.contains(key))
                    }
                }
            }
            HStack(spacing: 0) {
                ForEach(0..<7, id: \.self) { i in
                    if i > 0 { Spacer(minLength: 0) }
                    Text(Self.letters[i]).scaledFont(12).foregroundStyle(Palette.tertiary).frame(width: 36)
                }
            }.accessibilityHidden(true)
            Text(line(status, newcomer: newcomer)).scaledFont(15).foregroundStyle(Palette.secondary).fixedSize(horizontal: false, vertical: true)
            footer
            if status.unlocked && !found {
                Button { Haptics.selection(); playing = true } label: { Text("Jouer le Mot d’or") }
                    .buttonStyle(PrimaryPillStyle(height: 48)).accessibilityIdentifier("gold.play")
            } else if state.isAdmin && !found {
                Button { playing = true } label: { Text("Tester le Mot d’or (admin)").scaledFont(13) }
                    .buttonStyle(PressStyle()).foregroundStyle(Palette.tertiary)
            }
        }
        .padding(16)
        .background(RoundedRectangle(cornerRadius: 26, style: .continuous).fill(Palette.fill1))
        .overlay(RoundedRectangle(cornerRadius: 26, style: .continuous).strokeBorder(Palette.line, lineWidth: 1))
        .accessibilityElement(children: .contain).accessibilityIdentifier("result.gold")
        .accessibilityLabel("Vers le Mot d’or : \(status.played) jours sur 7")
        .task {
            guard !reduceMotion, !RuntimeFlags.isTesting else { return }
            reveal = 0
            try? await Task.sleep(for: .seconds(0.35))
            for i in 1...7 {
                withAnimation(.spring(response: 0.3, dampingFraction: 0.6)) { reveal = i }
                if played.contains(status.week.indices.contains(i - 1) ? status.week[i - 1] : "") { Haptics.key() }
                try? await Task.sleep(for: .seconds(0.12))
            }
            withAnimation(.spring(response: 0.3, dampingFraction: 0.4)) { giftJump = true }
            try? await Task.sleep(for: .seconds(0.35))
            withAnimation(.spring(response: 0.4, dampingFraction: 0.5)) { giftJump = false }
        }
        .task(id: status.sunday) {
            guard let cloud = state.cloud, let uid = state.uid, status.unlocked || state.isAdmin else { return }
            found = await cloud.goldFound(uid: uid, sunday: status.sunday)
        }
        .fullScreenCover(isPresented: $playing) {
            GoldWordView(sunday: status.sunday, days: status.week) { found = true }
        }
    }

    /// Item 1 of the 1.6 retention plan: when the next word comes, the reminder if it is off, the freezes in stock.
    private var footer: some View {
        HStack(spacing: 10) {
            TimelineView(.periodic(from: .now, by: 30)) { context in
                Text("Prochain mot dans \(Self.countdown(from: context.date))").scaledFont(13).monospacedDigit().foregroundStyle(Palette.tertiary)
            }
            Spacer(minLength: 0)
            if let freezes = state.official?.freezes, freezes > 0 {
                Label("\(freezes) gel\(freezes > 1 ? "s" : "")", systemImage: "snowflake").scaledFont(13).foregroundStyle(Palette.secondary)
                    .accessibilityLabel("\(freezes) gel\(freezes > 1 ? "s" : "") de série : un jour manqué ne casse pas la série")
            }
            if !reminderOn {
                Button {
                    Haptics.selection()
                    Task {
                        guard await Reminders.enable() else { return }
                        reminderOn = true
                        state.remindersVersion += 1
                        state.refreshGlance(force: true)
                    }
                } label: { Label("Me le rappeler", systemImage: "bell").scaledFont(13).foregroundStyle(Palette.accent) }
                    .buttonStyle(PressStyle()).accessibilityIdentifier("gold.remind")
            }
        }
    }
    /// "5 h 12" or "12 min" until the next local midnight.
    static func countdown(from date: Date) -> String {
        let midnight = DailySchedule.calendar.startOfDay(for: date).addingTimeInterval(86_400)
        let next = DailySchedule.calendar.nextDate(after: date, matching: DateComponents(hour: 0, minute: 0), matchingPolicy: .nextTime) ?? midnight
        let minutes = max(1, Int(next.timeIntervalSince(date) / 60))
        return minutes >= 60 ? String(format: "%d h %02d", minutes / 60, minutes % 60) : "\(minutes) min"
    }

    @ViewBuilder private func day(_ i: Int, played: Bool, frozen: Bool = false, today: Bool, before: Bool = false) -> some View {
        if i == 6 {
            Circle().fill(Palette.sheetBottom).frame(width: 36, height: 36)
                .overlay(Circle().strokeBorder(Palette.accent, lineWidth: 2))
                .overlay(PictoView(picto: .gift, tint: Palette.foreground, size: 24))
                .scaleEffect(giftJump ? 1.3 : 1).rotationEffect(.degrees(giftJump ? -12 : 0))
                .shadow(color: Palette.accent.opacity(giftJump ? 0.7 : 0), radius: 10)
        } else if before {
            // Before the player's first day: not theirs to play, a quiet dashed ring instead of a grey "missed".
            Circle().strokeBorder(Color.white.opacity(0.18), style: StrokeStyle(lineWidth: 1.5, dash: [3, 3])).frame(width: 36, height: 36)
        } else {
            ZStack {
                if today { Circle().strokeBorder(Palette.accent, lineWidth: 2).frame(width: 44, height: 44) }
                Circle().fill(played ? Palette.accent : Color(white: 0.27)).frame(width: 36, height: 36)
                    .scaleEffect(played ? 1 : 0.92)
                if frozen && !played { Image(systemName: "snowflake").font(.system(size: 15, weight: .bold)).foregroundStyle(Palette.foreground) }
                if played { Image(systemName: "checkmark").font(.system(size: 15, weight: .heavy)).foregroundStyle(Palette.onAccent) }
            }.frame(width: 36, height: 36)
        }
    }

    private func line(_ s: GoldWord.Status, newcomer: Bool = false) -> AttributedString {
        var text: AttributedString
        if found { text = AttributedString("Mot d’or trouvé ! Votre badge brillera toute la semaine prochaine ✨") }
        else if s.unlocked { text = AttributedString("7 jours sur 7 : votre cadeau est là, le Mot d’or.") }
        else if newcomer && s.missed {
            // Wording to confirm with Yasin (1.7.1): no "jour manqué" for a player who arrived mid-week.
            text = AttributedString("Votre première semaine complète commence lundi : 7 jours sur 7, et le ")
            var gold = AttributedString("Mot d’or"); gold.foregroundColor = Palette.accent; gold.font = .system(size: 15, weight: .semibold)
            text += gold + AttributedString(" est à vous.")
        }
        else if s.missed { text = AttributedString("Un jour manqué cette semaine : le prochain Mot d’or, c’est dimanche prochain.") }
        else if s.weekday < 7 {
            text = AttributedString("Jour \(s.weekday)/7 : revenez demain pour le jour \(s.weekday + 1). Dimanche, un cadeau vous attend : le ")
            var gold = AttributedString("Mot d’or"); gold.foregroundColor = Palette.accent; gold.font = .system(size: 15, weight: .semibold)
            text += gold + AttributedString(".")
        }
        else {
            text = AttributedString("Jouez chaque jour jusqu’à dimanche : un cadeau vous attend, le ")
            var gold = AttributedString("Mot d’or"); gold.foregroundColor = Palette.accent; gold.font = .system(size: 15, weight: .semibold)
            text += gold + AttributedString(".")
        }
        return text
    }
}

/// The Mot d'or itself, like the game screen (notes/mot-dor/fenetre-mot-dor.png): its consonants in gold,
/// the theme, the hint on demand, the game's keyboard, as many guesses as needed and no clock.
struct GoldWordView: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    let sunday: String
    let days: [String]
    /// 1.7.1: the welcome Mot d'or (WelcomeGold): the player's own built-in hard word, played on the phone, unranked.
    var welcome: Card? = nil
    var onFound: () -> Void
    @State private var puzzle: GoldPuzzle?
    @State private var loading = true
    @State private var answer = ""
    @State private var cursor: Int?
    @State private var message: String?
    /// Hints taken, like the Mot du jour (Yasin, 6 Dec): 1 = the vowels lit on the keyboard, 2 = the sentence,
    /// then one vowel placed in the word per tap, never the whole word. No cost: the badge stays (his choice).
    @State private var hints = 0
    @State private var vowels = ""
    @State private var letterSteps = 0
    @State private var shown: String?
    @State private var hintBusy = false
    @State private var busy = false
    @State private var found = false
    @State private var shakes: CGFloat = 0

    var body: some View {
        ZStack {
            AmbientBackground(dimmed: !found)
            VStack(spacing: 0) {
                HStack {
                    CircleIconButton(symbol: "xmark", label: "Fermer") { dismiss() }
                    Spacer()
                    PictoView(picto: .gift, tint: Palette.foreground, size: 24)
                        .padding(.horizontal, 14).frame(minHeight: 36).background(Capsule().fill(Palette.accent.opacity(0.14)))
                }
                .overlay {
                    VStack(spacing: 1) {
                        Text("Mot d’or").scaledFont(16, .semibold).foregroundStyle(Palette.accent)
                        Text(welcome != nil ? "De bienvenue · essais illimités" : "Dimanche · essais illimités").scaledFont(12).foregroundStyle(Palette.tertiary)
                    }.lineLimit(1).accessibilityElement(children: .combine).accessibilityAddTraits(.isHeader)
                }
                .frame(minHeight: 48).padding(.horizontal, 16)
                if let puzzle {
                    GoldShimmerLetters(text: shown ?? puzzle.consonants, size: (shown ?? puzzle.consonants).count > 5 ? 64 : 88)
                        .padding(.top, 40)
                        .accessibilityLabel((shown == nil ? "Consonnes : " : "Lettres : ") + WordEngine.spoken(shown ?? puzzle.consonants))
                    Rectangle().fill(Palette.tertiary).frame(width: 36, height: 1.5).padding(.top, 22)
                    if hints >= 2 || found {
                        Text("« \(puzzle.hint) »").font(Typo.serifItalic(20)).multilineTextAlignment(.center)
                            .padding(.horizontal, 24).padding(.top, 22)
                    }
                    Text("Thème : " + puzzle.category).scaledFont(12).foregroundStyle(Palette.tertiary).padding(.top, 10)
                    if message == nil && hints == 1 && !found {
                        Text("Les voyelles du mot s’allument sur le clavier").scaledFont(12).foregroundStyle(Palette.accent).padding(.top, 6)
                    }
                    if let message { Text(message).scaledFont(12).foregroundStyle(found ? Palette.accent : Palette.secondary).multilineTextAlignment(.center).padding(.top, 6).padding(.horizontal, 24) }
                    Spacer(minLength: 12)
                    if found {
                        if let welcome {
                            HighlightedWord(word: welcome.wordFull.uppercased(), font: Typo.serif(40)).padding(.bottom, 10)
                        }
                        Text("Bravo, vous avez trouvé le Mot d’or !").font(Typo.serifItalic(26)).foregroundStyle(Palette.accent).multilineTextAlignment(.center)
                        // Wording to confirm with Yasin (1.7.1).
                        Text(welcome != nil ? "Le prochain vous attend le dimanche, après une semaine complète de mots du jour."
                             : "Votre badge brillera d’une étincelle ✨ toute la semaine prochaine.").scaledFont(15).foregroundStyle(Palette.secondary)
                            .multilineTextAlignment(.center).padding(.top, 8).padding(.horizontal, 24)
                        Spacer(minLength: 12)
                        Button("Terminer") { dismiss() }.buttonStyle(PrimaryPillStyle()).padding(.horizontal, 24).padding(.bottom, 24)
                    } else {
                        answerLine
                        Button {
                            Haptics.selection(); Task { await revealHint() }
                        } label: {
                            HStack(spacing: 8) {
                                Text(hintTitle).fontWeight(.bold)
                                if !hintAvailable { Text("révélés") }
                            }.scaledFont(13, .medium).foregroundStyle(Palette.foreground)
                                .padding(.horizontal, 16).frame(minHeight: 36).glassCapsule().hitTarget()
                        }.buttonStyle(PressStyle()).disabled(!hintAvailable || hintBusy).opacity(hintAvailable ? 1 : 0.5).padding(.vertical, 12)
                        .accessibilityIdentifier("gold.hint")
                        .accessibilityHint(hints == 0 ? "Allume les voyelles du mot sur le clavier." : hints == 1 ? "Affiche une phrase sur le mot." : hintAvailable ? "Place la voyelle suivante dans le mot." : "")
                        LetterKeyboard(lit: hints >= 1 ? vowels : "", press: { letter in edit { $0.insert(letter) } }, delete: { edit { $0.deleteBackward() } },
                                       moveCursor: { steps in edit { $0.move(by: steps) } }, submit: { Task { await submit() } })
                            // The same margins as in every other game: it ran off both sides (Yasin's iPhone, 6 Dec).
                            .padding(.horizontal, 16).padding(.bottom, 6).readableWidth()
                    }
                } else if loading {
                    Spacer(); ProgressView().tint(Palette.secondary).controlSize(.large); Spacer()
                } else {
                    Spacer()
                    Text("Le Mot d’or n’est pas disponible pour le moment.").scaledFont(15).foregroundStyle(Palette.secondary).padding(24)
                    Spacer()
                }
            }
        }
        .task {
            if let welcome {
                puzzle = GoldPuzzle(consonants: WordEngine.consonants(welcome.wordFull), category: welcome.category.rawValue, hint: welcome.hint)
            } else if let demo = GoldWordView.demo { puzzle = demo } else { puzzle = try? await state.cloud?.goldPuzzle(sunday: sunday) }
            loading = false
            await restoreHints()
        }
    }

    /// A test hook (--gold-screen): the screen with a made-up puzzle, no server, to capture it on every size.
    static var demo: GoldPuzzle? {
        ProcessInfo.processInfo.arguments.contains("--gold-screen") ? GoldPuzzle(consonants: "SLDT", category: "Métiers", hint: "Il monte la garde.") : nil
    }

    private var hintsKey: String { welcome != nil ? "cnsnn.goldHints.welcome" : "cnsnn.goldHints.\(sunday)" }
    private var hintAvailable: Bool { hints < 2 || hints - 2 < letterSteps }
    /// "Indice", "Indice 2", then "Lettre" for each vowel placed; "Indices" once all are out.
    private var hintTitle: String { !hintAvailable ? "Indices" : hints == 0 ? "Indice" : hints == 1 ? "Indice 2" : "Lettre" }

    private func revealHint() async {
        guard hintAvailable, !hintBusy else { return }
        hintBusy = true
        defer { hintBusy = false }
        do {
            try await take(hints + 1)
            UserDefaults.standard.set(hints, forKey: hintsKey)
        } catch {
            Diagnostics.report(error)
            message = "Pas de connexion. Réessayez dans un instant."
        }
    }

    /// Takes hint number `n` (1 vowels, 2 sentence, 3… a placed step). A Sunday without published vowels
    /// goes straight to the sentence.
    private func take(_ n: Int) async throws {
        if let welcome {
            let placed = WordEngine.placedVowels(welcome.wordFull)
            if n == 1 { vowels = WordEngine.vowels(welcome.wordFull); letterSteps = placed.steps.count }
            else if n >= 3, placed.steps.indices.contains(n - 3) { withAnimation(CNSNNTheme.ease) { shown = placed.steps[n - 3] } }
            withAnimation(CNSNNTheme.ease) { hints = n }
            return
        }
        if n == 1 {
            if GoldWordView.demo != nil { vowels = "AO"; letterSteps = 1 }
            else if let v = try await state.cloud?.goldVowels(sunday: sunday) { vowels = v.vowels; letterSteps = v.letters }
            else { withAnimation(CNSNNTheme.ease) { hints = 2 }; return }
        } else if n >= 3 {
            let k = n - 2
            let step: String?
            if GoldWordView.demo != nil { step = "SOLDT" } else { step = try await state.cloud?.goldLetters(sunday: sunday, k: k) }
            guard let step else { return }
            withAnimation(CNSNNTheme.ease) { shown = step }
        }
        withAnimation(CNSNNTheme.ease) { hints = n }
    }

    /// The hints taken before leaving the screen come back (kept per Sunday on this phone).
    private func restoreHints() async {
        let saved = UserDefaults.standard.integer(forKey: hintsKey)
        guard saved > 0, puzzle != nil, GoldWordView.demo == nil || welcome != nil else { return }
        try? await take(1)
        if saved >= 2 && hints < 2 { hints = 2 }
        if saved >= 3 { try? await take(saved) }
    }

    private var answerLine: some View {
        HStack(spacing: 2) {
            if answer.isEmpty { Text("le Mot d’or").font(Typo.serifItalic(22)).foregroundStyle(Palette.tertiary) }
            else { AnswerLetters(answer: answer, wrong: message != nil && !busy, cursor: cursor) }
            if TypedAnswer(text: answer, cursor: cursor).inside == nil { Caret() }
        }
        .lineLimit(1).minimumScaleFactor(0.3)
        .frame(maxWidth: .infinity, minHeight: 56)
        .overlay(alignment: .bottom) { Rectangle().fill(Palette.tertiary).frame(height: 1) }
        .padding(.horizontal, 24)
        .modifier(Shake(animatableData: shakes))
        .accessibilityElement(children: .ignore).accessibilityLabel("Votre réponse").accessibilityValue(answer.isEmpty ? "vide" : answer)
    }

    private func edit(_ change: (inout TypedAnswer) -> Void) {
        guard !busy else { return }
        var typed = TypedAnswer(text: answer, cursor: cursor)
        change(&typed)
        answer = typed.text; cursor = typed.cursor
        message = nil
    }

    private func submit() async {
        if let welcome {
            guard !busy, WordEngine.normalize(answer).count >= 3 else { return }
            if WordEngine.normalize(answer) == WordEngine.normalize(welcome.wordFull) {
                Haptics.success(); found = true; message = nil; onFound()
            } else {
                Haptics.failure(); message = "Ce n’est pas le mot. Essayez encore !"
                withAnimation(.linear(duration: 0.4)) { shakes += 1 }
            }
            return
        }
        guard !busy, let cloud = state.cloud, let uid = state.uid, WordEngine.normalize(answer).count >= 3 else { return }
        busy = true
        defer { busy = false }
        do {
            if try await cloud.guessGold(uid: uid, sunday: sunday, days: days, answer: answer) {
                Haptics.success(); found = true; message = nil; onFound()
            } else {
                Haptics.failure(); message = "Ce n’est pas le mot. Essayez encore !"
                withAnimation(.linear(duration: 0.4)) { shakes += 1 }
            }
        } catch {
            Diagnostics.report(error)
            message = "Pas de connexion. Réessayez dans un instant."
        }
    }
}

/// The Mot d'or consonants in real gold (notes/mot-dor/scintillement, Yasin's pick B « Étincelles »): metal gold letters
/// with a glow that follows their shape (no box behind) and small four-point stars that light up one after another
/// ON the letters. Still (gold + glow only) with Reduce Motion.
struct GoldShimmerLetters: View {
    let text: String
    let size: CGFloat
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var points: [CGPoint] = []
    @State private var measured: CGSize = .zero

    static let metal = LinearGradient(stops: [
        .init(color: Color(red: 0.69, green: 0.48, blue: 0.13), location: 0),
        .init(color: Color(red: 1.00, green: 0.78, blue: 0.36), location: 0.22),
        .init(color: Color(red: 1.00, green: 0.91, blue: 0.65), location: 0.34),
        .init(color: Color(red: 0.91, green: 0.66, blue: 0.24), location: 0.50),
        .init(color: Color(red: 1.00, green: 0.82, blue: 0.48), location: 0.68),
        .init(color: Color(red: 0.66, green: 0.45, blue: 0.12), location: 1),
    ], startPoint: .topLeading, endPoint: .bottomTrailing)
    static let starEvery = 0.38
    static let starLife = 0.9

    private var letters: some View { BoardLetters(text: text, size: size) }

    var body: some View {
        TimelineView(.animation(paused: reduceMotion)) { timeline in
            let t = timeline.date.timeIntervalSinceReferenceDate
            letters
                .foregroundStyle(Self.metal)
                .shadow(color: Palette.accent.opacity(0.45), radius: 14)
                .overlay { if !reduceMotion { sparkles(at: t) } }
        }
        .background { GeometryReader { geo in Color.clear.onAppear { sample(geo.size) }.onChange(of: geo.size) { _, s in sample(s) } } }
        .onChange(of: text) { _, _ in sample(measured) }
    }

    /// Up to three stars at a time, each one at a spot inside a letter, growing, turning and fading in 0.9 s.
    private func sparkles(at t: TimeInterval) -> some View {
        Canvas { ctx, _ in
            guard !points.isEmpty else { return }
            let current = Int(t / Self.starEvery)
            for slot in (current - 2)...current {
                let age = t - Double(slot) * Self.starEvery
                guard age >= 0, age < Self.starLife else { continue }
                let k = age / Self.starLife
                let a = sin(k * .pi)
                var h = UInt64(bitPattern: Int64(slot)) &* 0x9E3779B97F4A7C15
                h ^= h >> 31
                let p = points[Int(h % UInt64(points.count))]
                let r = (size / 88) * (7 + Double((h >> 8) % 7)) * a
                let glow = Path(ellipseIn: CGRect(x: p.x - r * 1.6, y: p.y - r * 1.6, width: r * 3.2, height: r * 3.2))
                ctx.fill(glow, with: .radialGradient(Gradient(colors: [Color(red: 1, green: 0.94, blue: 0.78).opacity(0.9 * a), .clear]),
                                                     center: p, startRadius: 0, endRadius: r * 1.6))
                var star = Path()
                let rot = Double((h >> 16) % 100) / 100 + k * 1.2
                for i in 0..<8 {
                    let ang = rot + Double(i) * .pi / 4
                    let len = i.isMultiple(of: 2) ? r : r * 0.18
                    let q = CGPoint(x: p.x + cos(ang) * len, y: p.y + sin(ang) * len)
                    if i == 0 { star.move(to: q) } else { star.addLine(to: q) }
                }
                star.closeSubpath()
                ctx.fill(star, with: .color(Color(red: 1, green: 0.98, blue: 0.92).opacity(a)))
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    /// Spots inside the glyphs, read once from a white render of the letters at the size they are shown.
    @MainActor private func sample(_ box: CGSize) {
        measured = box
        guard box.width > 0, box.height > 0, !reduceMotion else { return }
        let renderer = ImageRenderer(content: letters.foregroundStyle(.white).frame(width: box.width, height: box.height))
        renderer.scale = 1
        guard let image = renderer.cgImage else { return }
        let w = image.width, h = image.height
        var pixels = [UInt8](repeating: 0, count: w * h * 4)
        guard let ctx = CGContext(data: &pixels, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w * 4,
                                  space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else { return }
        ctx.draw(image, in: CGRect(x: 0, y: 0, width: w, height: h))
        var found: [CGPoint] = []
        let sx = box.width / CGFloat(w), sy = box.height / CGFloat(h)
        for y in stride(from: 0, to: h, by: 3) {
            for x in stride(from: 0, to: w, by: 3) where pixels[(y * w + x) * 4 + 3] > 200 {
                found.append(CGPoint(x: CGFloat(x) * sx, y: CGFloat(y) * sy))
            }
        }
        points = found
    }
}
