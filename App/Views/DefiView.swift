import SwiftUI
import CNSNNCore

/// The holidays of 1.7 (notes/grille-6x6/fetes/13-themes.png and noel-saint-valentin-images.png): pictures cut
/// out of one decor board per holiday, laid on the real cards of the home page and of the Défi tab. A holiday
/// shows only when its pictures ship in the app ("<holiday>_<spot>" in the assets). An admin previews them any
/// day with a long press on the Défi page title.
enum Holiday: String, CaseIterable {
    case noel, nouvelAn = "nouvelan", epiphanie
    static let previewKey = "cnsnn.previewHoliday"
    enum Spot: String {
        /// Along the top edge of a card (snow).
        case edge = "bord"
        /// Over the top left corner of the main card (Santa hat).
        case corner = "coin"
        /// Over its top right corner (holly).
        case corner2 = "coin2"
        /// In its bottom right corner (village).
        case scene = "scene"
        /// The top left of the page (fir branch), the top right (bauble), a few loose ones (snowflakes).
        case branch = "branche", hanging = "suspendu", particle = "particule"
        /// On the Défi tab, and on the Sprint card.
        case tab = "onglet", gift = "cadeau"
        /// The new year written in sparks, at the top of the home page and of the Défi tab (Nouvel An).
        case year = "annee"
    }
    /// Today's holiday (or the admin's preview), when its pictures ship in the app.
    static func of(_ day: String) -> Holiday? {
        let preview = UserDefaults.standard.string(forKey: previewKey).flatMap(Holiday.init(rawValue:))
        guard let holiday = preview ?? dated(day), holiday.has(.edge) else { return nil }
        return holiday
    }
    static func dated(_ day: String) -> Holiday? {
        switch String(day.suffix(5)) {
        case "12-24", "12-25": return .noel
        case "12-31", "01-01": return .nouvelAn
        case "01-06": return .epiphanie
        default: return nil
        }
    }
    /// The admin's preview: off, then each holiday with its pictures, then off again.
    static func nextPreview(after current: String) -> String {
        let ready = allCases.filter { $0.has(.edge) }.map(\.rawValue)
        guard let index = ready.firstIndex(of: current) else { return ready.first ?? "" }
        return index + 1 < ready.count ? ready[index + 1] : ""
    }
    /// Its name in the admin's preview row (Profil).
    var title: String {
        switch self {
        case .noel: return "Noël"
        case .nouvelAn: return "Nouvel An"
        case .epiphanie: return "Épiphanie"
        }
    }
    func image(_ spot: Spot) -> String { rawValue + "_" + spot.rawValue }
    func has(_ spot: Spot) -> Bool { UIImage(named: image(spot)) != nil }
    /// The washes of the home page's cards: Duel warm, Tournoi and Sprint cool (Noël: red and fir green).
    var warm: Color {
        switch self {
        case .noel: Color(red: 0.62, green: 0.10, blue: 0.16)
        case .nouvelAn: Color(red: 0.62, green: 0.46, blue: 0.12)
        case .epiphanie: Color(red: 0.66, green: 0.44, blue: 0.10)
        }
    }
    var cool: Color {
        switch self {
        case .noel: Color(red: 0.06, green: 0.42, blue: 0.30)
        case .nouvelAn: Color(red: 0.20, green: 0.22, blue: 0.62)
        case .epiphanie: Color(red: 0.42, green: 0.20, blue: 0.56)
        }
    }
}

/// A picture of the holiday's board laid over a view, never touching its layout or its taps.
struct HolidayPicture: View {
    var holiday: Holiday
    var spot: Holiday.Spot
    /// nil: the width it is given (a card's edge).
    var width: CGFloat?
    var body: some View {
        if holiday.has(spot) {
            Image(holiday.image(spot)).resizable().scaledToFit().frame(width: width)
                .allowsHitTesting(false).accessibilityHidden(true)
        }
    }
}

/// The Défi tab (1.7, notes/defi-onglet/onglet-defi-final.png): today's three steps, the week, the streak and
/// the next colour to unlock. A finished step folds into one line with its result and its place.
struct DefiView: View {
    @Environment(AppState.self) private var state
    var play: (GameRoute) -> Void
    @State private var today = DailySchedule.key()
    @State private var colors = false
    @AppStorage(Holiday.previewKey) private var preview = ""
    @AppStorage(EndlessGridCount.key) private var endlessDone = 0
    private var steps: [Bool] { DefiProgress.steps(state.progress, day: today) }
    private var holiday: Holiday? { _ = preview; return Holiday.of(today) }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                header
                week
                progressLine
                ForEach(order, id: \.self) { step in card(step) }
                // Once today's grid is done: as many more grids as the player wants (no ranking).
                if steps[1] { endlessRow }
                reward
            }.padding(.horizontal, 20).padding(.top, 8)
            .background(alignment: .top) { if let holiday { HolidayPicture(holiday: holiday, spot: .year, width: 250).offset(x: 50, y: -64) } }
        }
        .tabBarInset().scrollIndicators(.hidden)
        .background(alignment: .top) { if holiday == .noel { SnowFall().frame(height: 420).allowsHitTesting(false) } }
        .refreshable { await refreshPlaces(force: true) }
        .task(id: "\(today)-\(state.uid ?? "")-\(state.rankingsVersion)") { await refreshPlaces(force: false) }
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.didBecomeActiveNotification)) { _ in today = DailySchedule.key() }
        .sheet(isPresented: $colors) {
            VowelColorsView().environment(\.colorScheme, .dark)
                .presentationDetents([.medium, .large]).presentationDragIndicator(.visible)
                .presentationBackground { NightSheetBackground() }
        }
    }

    /// Steps still to play first, in the day's order; the finished ones fold at the top.
    private var order: [Int] { [0, 1, 2].filter { steps[$0] } + [0, 1, 2].filter { !steps[$0] } }

    private func refreshPlaces(force: Bool) async {
        await state.refreshHomeDayRank()
        await state.refreshDefiPlace(.grid, day: today, force: force)
        await state.refreshDefiPlace(.phrase, day: today, force: force)
    }

    // MARK: Header

    private var header: some View {
        HStack(alignment: .top) {
            VStack(alignment: .leading, spacing: 2) {
                Text(Format.day(today)).scaledFont(15).foregroundStyle(Palette.secondary)
                Text("Défi du jour").scaledFont(34, .bold).tracking(-0.6).accessibilityAddTraits(.isHeader)
                    .onLongPressGesture { if state.isAdmin { preview = Holiday.nextPreview(after: preview); Haptics.selection() } }
            }
            Spacer(minLength: 8)
            let streak = DefiProgress.streak(state.progress, today: today)
            if streak > 0 {
                HStack(spacing: 6) {
                    PictoView(picto: .streak, tint: Palette.foreground, size: 18)
                    Text(streak > 1 ? "\(streak) jours" : "1 jour").scaledFont(15, .bold).monospacedDigit()
                }
                .padding(.horizontal, 14).frame(minHeight: 40).glassCapsule()
                .accessibilityElement(children: .combine).accessibilityLabel("Série de \(streak) défis")
            }
        }.padding(.top, 6)
    }

    private var week: some View {
        let days = DefiProgress.week(today)
        let letters = ["L", "M", "M", "J", "V", "S", "D"]
        return HStack(spacing: 0) {
            ForEach(Array(days.enumerated()), id: \.offset) { index, day in
                let done = DefiProgress.steps(state.progress, day: day)
                let isToday = day == today
                VStack(spacing: 6) {
                    Text(letters[index]).scaledFont(13, isToday ? .bold : .regular)
                        .foregroundStyle(isToday ? Palette.foreground : Palette.tertiary)
                    HStack(spacing: 3) {
                        ForEach(0..<3, id: \.self) { i in
                            Circle().fill(done[i] ? Palette.mint : Palette.fill2).frame(width: 7, height: 7)
                        }
                    }
                    .padding(.horizontal, 5).padding(.vertical, 4)
                    .overlay(Capsule().strokeBorder(isToday ? Palette.accent : .clear, lineWidth: 1.5))
                }
                .frame(maxWidth: .infinity)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(Format.weekday(day) + ", \(done.filter { $0 }.count) sur 3")
            }
        }
    }

    private var progressLine: some View {
        // No "1 sur 3" any more: the week's dots already show it (Yasin, 5 Dec).
        HStack {
            TimelineView(.periodic(from: .now, by: 30)) { context in
                Text("Nouveau défi dans " + Format.nextWord(seconds: secondsToNextDay(from: context.date)))
                    .scaledFont(15).foregroundStyle(Palette.secondary).lineLimit(1).minimumScaleFactor(0.7)
            }
            Spacer(minLength: 0)
        }.padding(.horizontal, 2)
    }

    private func secondsToNextDay(from date: Date) -> Int {
        let calendar = DailySchedule.calendar
        let midnight = calendar.date(byAdding: .day, value: 1, to: calendar.startOfDay(for: date)) ?? date
        if DailySchedule.key(date) != today { Task { @MainActor in today = DailySchedule.key() } }
        return max(0, Int(midnight.timeIntervalSince(date)))
    }

    // MARK: Cards

    @ViewBuilder private func card(_ step: Int) -> some View {
        if steps[step] { doneRow(step) } else { openCard(step) }
    }

    private func doneRow(_ step: Int) -> some View {
        let (title, detail, place) = summary(step)
        return Button { open(step) } label: {
            // The title and the time · place on the first line, the word or phrase under them across the whole row:
            // a long phrase never squeezes the time again (Yasin, 5 Dec 23h30: "3" only).
            HStack(alignment: .firstTextBaseline, spacing: 12) {
                Image(systemName: "checkmark").font(.system(size: 15, weight: .bold)).foregroundStyle(Palette.mint)
                VStack(alignment: .leading, spacing: 2) {
                    HStack(alignment: .firstTextBaseline, spacing: 8) {
                        Text(title).scaledFont(17, .bold).foregroundStyle(Palette.foreground).lineLimit(1).minimumScaleFactor(0.85)
                            .layoutPriority(1)
                        Spacer(minLength: 0)
                        Text(place).scaledFont(14, .semibold).monospacedDigit().foregroundStyle(Palette.foreground.opacity(0.85))
                            .lineLimit(1).minimumScaleFactor(0.7)
                    }
                    if let detail { Text(detail).scaledFont(13).foregroundStyle(Palette.secondary).lineLimit(1).truncationMode(.tail) }
                }
            }
            .padding(.horizontal, 18).padding(.vertical, 14).frame(maxWidth: .infinity, alignment: .leading)
            .glassPanel(radius: 24, padding: 0)
        }
        .buttonStyle(PressStyle(scale: 0.99))
        .disabled(step == 0)
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("defi.done.\(step)")
    }

    /// Title, the word or phrase found, and "0:51 · 12e / 55 joueurs".
    private func summary(_ step: Int) -> (String, String?, String) {
        switch step {
        case 0:
            let attempt = state.progress.attempts.first { $0.mode == .daily && $0.dailyKey == today && $0.onTime }
            let word = attempt.flatMap { state.card(id: $0.cardID)?.wordFull.uppercased() }
            let time = attempt.map { $0.correct ? Format.clock($0.shownMs) : "Raté" } ?? ""
            let place = AppState.placeText(state.homeDayRank(day: today))
            return ("Mot du jour", word, [time, place].compactMap { $0 }.filter { !$0.isEmpty }.joined(separator: " · "))
        case 1:
            let grid = DefiSchedule.grid(forKey: today)
            let time = state.defiResult(.grid, day: today).map { Format.clock(min($0.timeMs, DefiSchedule.maxMs)) } ?? ""
            let place = AppState.placeText(state.defiPlace(.grid, day: today).map { (rank: Optional($0.rank), players: $0.players) })
            return ("Grille du jour", grid.mystery.uppercased(), [time, place].compactMap { $0 }.joined(separator: " · "))
        default:
            let phrase = DefiSchedule.phrase(forKey: today)
            let time = state.defiResult(.phrase, day: today).map { Format.clock(min($0.timeMs, DefiSchedule.maxMs)) } ?? ""
            let place = AppState.placeText(state.defiPlace(.phrase, day: today).map { (rank: Optional($0.rank), players: $0.players) })
            return ("Phrase du jour", phrase.text.uppercased(), [time, place].compactMap { $0 }.joined(separator: " · "))
        }
    }

    private func open(_ step: Int) {
        switch step {
        case 0: play(GameRoute(mode: .daily))
        case 1: play(GameRoute(mode: .classic, defi: .grid))
        default: play(GameRoute(mode: .classic, defi: .phrase))
        }
    }

    private func openCard(_ step: Int) -> some View {
        let first = order.first { !steps[$0] } == step
        return Button { Haptics.selection(); open(step) } label: {
            VStack(alignment: .leading, spacing: 14) {
                HStack(alignment: .center) {
                    SectionKicker(text: ["Mot du jour", "Grille du jour", "Phrase du jour"][step], color: Palette.foreground)
                    Spacer()
                    Text("À jouer").scaledFont(14, .semibold).foregroundStyle(Palette.onAccent)
                        .padding(.horizontal, 12).frame(minHeight: 30).background(Capsule().fill(Palette.accent))
                }
                switch step {
                case 0:
                    Text("Un mot à retrouver").scaledFont(24, .bold)
                    Text("Les voyelles ont disparu : à vous de les remettre.").scaledFont(15).foregroundStyle(Palette.secondary)
                case 1:
                    let grid = DefiSchedule.grid(forKey: today)
                    HStack(alignment: .center, spacing: 14) {
                        VStack(alignment: .leading, spacing: 6) {
                            Text("\(grid.words.count) mots cachés").scaledFont(24, .bold)
                            Text("puis un mot mystère avec les lettres restantes").scaledFont(15).foregroundStyle(Palette.secondary)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        Spacer(minLength: 0)
                        // Never the real grid or phrase before playing: the clock only starts on opening, so studying
                        // them here first gave a better rank (Yasin, 6 Dec). Same decoy and dots as the home cards.
                        MiniGrid(letters: HomeView.decoyGrid)
                    }
                default:
                    Text("· · ·").font(Typo.serif(38)).tracking(6).foregroundStyle(Palette.tertiary).accessibilityLabel("Phrase masquée")
                    Text("Une expression à retrouver").scaledFont(15).foregroundStyle(Palette.secondary)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .glassCard(radius: 30, padding: 20)
            .overlay(alignment: .top) {
                if let holiday { HolidayPicture(holiday: holiday, spot: .edge, width: nil).padding(.horizontal, 10).offset(y: -6) }
            }
            .overlay(alignment: .topLeading) {
                if let holiday, first { HolidayPicture(holiday: holiday, spot: .corner, width: 62).rotationEffect(.degrees(-18)).offset(x: -16, y: -26) }
            }
        }
        .buttonStyle(PressStyle(scale: 0.98))
        .accessibilityIdentifier("defi.open.\(step)")
    }

    // MARK: Grilles en illimité

    private var endlessRow: some View {
        Button { Haptics.selection(); play(GameRoute(mode: .classic, defi: .grid, endless: true)) } label: {
            HStack(spacing: 14) {
                Image(systemName: "infinity").font(.system(size: 22, weight: .bold)).foregroundStyle(Palette.accent)
                    .frame(width: 30)
                VStack(alignment: .leading, spacing: 2) {
                    Text("Grilles en illimité").scaledFont(17, .bold).foregroundStyle(Palette.foreground)
                    Text(endlessDone > 0 ? "\(Format.number(endlessDone)) " + (endlessDone > 1 ? "grilles terminées" : "grille terminée")
                                         : "Une nouvelle grille à chaque partie")
                        .scaledFont(13).foregroundStyle(Palette.secondary).lineLimit(1).minimumScaleFactor(0.8)
                }
                Spacer(minLength: 8)
                Image(systemName: "chevron.right").font(.system(size: 14, weight: .semibold)).foregroundStyle(Palette.tertiary)
            }
            .padding(.horizontal, 18).padding(.vertical, 14).frame(maxWidth: .infinity, alignment: .leading)
            .glassPanel(radius: 24, padding: 0)
        }
        .buttonStyle(PressStyle(scale: 0.99))
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("defi.endless")
    }

    // MARK: Reward

    private var reward: some View {
        let done = state.defiCompleted
        let next = VowelColor.next(done: done)
        let complete = steps.allSatisfy { $0 }
        let justUnlocked = complete ? VowelColor.allCases.last(where: { $0.defis == done && $0 != .gold }) : nil
        return Button { colors = true } label: {
            HStack(spacing: 14) {
                PictoView(picto: .gift, tint: Palette.accent, size: 26)
                Group {
                    if let justUnlocked {
                        Text("Couleur ") + Text(justUnlocked.title).fontWeight(.bold).foregroundColor(Palette.vowelColor(justUnlocked))
                            + Text(" débloquée !" + (next.map { " Prochaine : \($0.title) · \(done)/\($0.defis) jours" } ?? ""))
                    } else if let next {
                        Text(complete ? "Prochaine couleur : " : "Faites les 3 pour avancer vers votre prochaine couleur : ")
                            + Text(next.title).fontWeight(.bold).foregroundColor(Palette.vowelColor(next))
                            + Text(" · \(done)/\(next.defis) jours")
                    } else {
                        Text("Toutes les couleurs sont à vous. Choisissez-la dans Profil.")
                    }
                }
                .scaledFont(15).foregroundStyle(Palette.foreground).multilineTextAlignment(.leading)
                .fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 0)
            }
            .padding(18)
            .background(RoundedRectangle(cornerRadius: 24, style: .continuous).fill(Palette.accentSoft))
            .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).strokeBorder(Palette.accent.opacity(0.35), lineWidth: 1))
        }
        .buttonStyle(PressStyle(scale: 0.99))
        .accessibilityIdentifier("defi.reward")
    }
}

/// The grid's letters, small, on the Grille du jour card.
struct MiniGrid: View {
    let letters: String
    var body: some View {
        let chars = Array(letters)
        // Square cells of a fixed size, like DoneGrid: the 6 × 6 grid stays a square (Yasin, 6 Dec).
        VStack(spacing: 2) {
            ForEach(0..<DefiGrid.size, id: \.self) { row in
                HStack(spacing: 2) {
                    ForEach(0..<DefiGrid.size, id: \.self) { col in
                        Text(String(chars[row * DefiGrid.size + col])).font(.system(size: 11, weight: .bold)).frame(width: 17, height: 17)
                            .foregroundStyle(Palette.secondary)
                    }
                }
            }
        }
        .padding(6)
        .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Palette.fill1))
        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(Palette.glassBorder, lineWidth: 1))
        .accessibilityHidden(true)
    }
}

/// Today's grid once it is done (home card): the words' cells in mint, the mystery word's letters in gold.
struct DoneGrid: View {
    let grid: DefiGrid
    var body: some View {
        let chars = Array(grid.letters)
        let free = Set(grid.freeCells)
        VStack(spacing: 2) {
            ForEach(0..<DefiGrid.size, id: \.self) { row in
                HStack(spacing: 2) {
                    ForEach(0..<DefiGrid.size, id: \.self) { col in
                        let cell = row * DefiGrid.size + col
                        let gold = free.contains(cell)
                        Text(String(chars[cell])).font(.system(size: 11, weight: .bold))
                            .foregroundStyle(gold ? Palette.accent : Palette.secondary)
                            .frame(width: 17, height: 17)
                            .background(RoundedRectangle(cornerRadius: 4, style: .continuous).fill(gold ? Palette.accent.opacity(0.16) : Palette.mint.opacity(0.13)))
                    }
                }
            }
        }
        .padding(6)
        .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(Palette.fill1))
        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(Palette.glassBorder, lineWidth: 1))
        .accessibilityHidden(true)
    }
}

/// Falling snow behind the Défi page at Noël (still flakes when motion is reduced).
struct SnowFall: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    private static let flakes: [(x: Double, speed: Double, size: Double, phase: Double)] = (0..<36).map { i in
        let r = Double((i * 7919) % 1000) / 1000
        let s = Double((i * 104729) % 1000) / 1000
        return (x: Double(i) / 36 + r * 0.03, speed: 18 + s * 26, size: 2 + r * 3, phase: s)
    }
    var body: some View {
        // Still in interface tests, which wait for the app to be idle.
        let still = reduceMotion || ProcessInfo.processInfo.arguments.contains("--uitesting")
        TimelineView(.animation(paused: still)) { context in
            Canvas { canvas, size in
                let t = still ? 0 : context.date.timeIntervalSinceReferenceDate
                for flake in Self.flakes {
                    let y = (flake.phase * size.height + t * flake.speed).truncatingRemainder(dividingBy: size.height)
                    let x = flake.x * size.width + sin(t * 0.8 + flake.phase * 6) * 8
                    let fade = 1 - y / size.height
                    canvas.fill(Path(ellipseIn: CGRect(x: x, y: y, width: flake.size, height: flake.size)), with: .color(.white.opacity(0.75 * fade)))
                }
            }
        }
        .accessibilityHidden(true)
    }
}

/// Profil > Couleur des voyelles (notes/defi-du-jour/couleurs-a-debloquer.png): the colours unlocked with the
/// Défi du jour, a preview, and how many défis until the next one.
struct VowelColorsView: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    @AppStorage(CNSNNTheme.vowelColorKey) private var chosen = VowelColor.gold.rawValue
    var body: some View {
        let done = state.defiCompleted
        let selected = VowelColor.of(chosen)
        ScrollView {
            VStack(spacing: 18) {
                VStack(spacing: 4) {
                    Text("Mes couleurs").scaledFont(24, .bold).accessibilityAddTraits(.isHeader)
                    Text("\(done) \(done > 1 ? "jours complets" : "jour complet")").scaledFont(15).foregroundStyle(Palette.secondary)
                }.padding(.top, 22)
                preview(selected).padding(.top, 6)
                Text("Aperçu : les voyelles prennent votre couleur").scaledFont(13).foregroundStyle(Palette.tertiary)
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
                    ForEach(VowelColor.allCases, id: \.self) { color in tile(color, done: done, selected: selected == color) }
                }
                if let next = VowelColor.next(done: done) {
                    VStack(alignment: .leading, spacing: 8) {
                        SectionKicker(text: "Prochaine couleur", color: Palette.accent)
                        let left = next.defis - done
                        Text("\(next.title) dans \(left) \(left > 1 ? "jours complets" : "jour complet")").scaledFont(17, .semibold)
                        let previous = VowelColor.allCases.last(where: { $0.defis <= done })?.defis ?? 0
                        ProgressBar(value: Double(done - previous) / Double(max(1, next.defis - previous)), color: Palette.accent)
                    }.frame(maxWidth: .infinity, alignment: .leading).glassPanel(radius: 22, padding: 18)
                }
                Button("Terminé") { dismiss() }.buttonStyle(PrimaryPillStyle(height: 54)).padding(.top, 4)
            }.padding(.horizontal, 20).padding(.bottom, 24)
        }.scrollIndicators(.hidden)
    }
    private func preview(_ color: VowelColor) -> some View {
        var styled = AttributedString()
        for character in "PARAPLUIE" {
            var letter = AttributedString(String(character))
            letter.foregroundColor = Vowels.contains(character) ? Palette.vowelColor(color) : Palette.foreground
            styled += letter
        }
        return Text(styled).font(.system(size: 50, weight: .heavy)).lineLimit(1).minimumScaleFactor(0.5).accessibilityHidden(true)
    }
    private func tile(_ color: VowelColor, done: Int, selected: Bool) -> some View {
        let open = color.unlocked(done: done)
        return Button {
            guard open else { return }
            Haptics.selection()
            chosen = color.rawValue
        } label: {
            VStack(spacing: 4) {
                Text("A").font(.system(size: 40, weight: .heavy)).foregroundStyle(Palette.vowelColor(color).opacity(open ? 1 : 0.35))
                Text(color.title).scaledFont(15, .semibold).foregroundStyle(open ? Palette.foreground : Palette.tertiary)
                Text(selected ? "Choisie" : open ? "Débloquée" : "\(color.defis) jours").scaledFont(12)
                    .foregroundStyle(selected ? Palette.vowelColor(color) : Palette.tertiary)
            }
            .frame(maxWidth: .infinity).padding(.vertical, 14)
            .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(Palette.fill1))
            .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(selected ? Palette.vowelColor(color) : Palette.glassBorder, lineWidth: selected ? 2 : 1))
            .overlay(alignment: .topTrailing) {
                if !open { Image(systemName: "lock.fill").font(.system(size: 12)).foregroundStyle(Palette.tertiary).padding(10) }
            }
        }
        .buttonStyle(PressStyle(scale: 0.96))
        .accessibilityLabel(color.title + (selected ? ", choisie" : open ? "" : ", \(color.defis) jours complets"))
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}
