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

/// On the home page, under the Mot du jour: the week's way to the Mot d'or, then the word on Sunday.
struct GoldWordCard: View {
    @Environment(AppState.self) private var state
    let today: String
    @State private var found = false
    @State private var playing = false

    var body: some View {
        let status = GoldWord.status(state.progress, today: today)
        let mine = state.uid.flatMap { state.champions?.badge($0) }
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 10) {
                if let mine { GoldBadge(badge: mine.badge, sparkle: mine.sparkle, size: 30) }
                VStack(alignment: .leading, spacing: 2) {
                    Text("MOT D’OR").font(Typo.kicker).tracking(1.2).foregroundStyle(Palette.accent)
                    Text(line(status, mine: mine?.badge)).scaledFont(14).foregroundStyle(Palette.secondary)
                }
                Spacer(minLength: 0)
                if !status.unlocked {
                    Text("\(status.played)/7").scaledFont(15, .bold).monospacedDigit().foregroundStyle(status.missed ? Palette.tertiary : Palette.accent)
                }
            }
            HStack(spacing: 5) {
                ForEach(0..<7, id: \.self) { i in
                    Capsule().fill(fill(status, day: i)).frame(height: 6)
                }
            }.accessibilityHidden(true)
            if status.unlocked && !found {
                Button { Haptics.selection(); playing = true } label: { Text("Jouer le Mot d’or") }
                    .buttonStyle(PrimaryPillStyle(height: 48)).accessibilityIdentifier("gold.play")
            } else if state.isAdmin && !found {
                Button { playing = true } label: { Text("Tester le Mot d’or (admin)").scaledFont(13) }
                    .buttonStyle(PressStyle()).foregroundStyle(Palette.tertiary)
            }
        }
        .glassPanel(radius: 24, padding: 16)
        .accessibilityElement(children: .contain).accessibilityIdentifier("home.gold")
        .task(id: status.sunday) {
            guard let cloud = state.cloud, let uid = state.uid, status.unlocked || state.isAdmin else { return }
            found = await cloud.goldFound(uid: uid, sunday: status.sunday)
        }
        .sheet(isPresented: $playing) {
            GoldWordView(sunday: status.sunday, days: status.week) { found = true }
                .presentationDetents([.large]).presentationBackground(.ultraThinMaterial)
        }
    }

    private func line(_ s: GoldWord.Status, mine: Int?) -> String {
        if found { return "Trouvé ! Votre badge brillera toute la semaine prochaine ✨" }
        if s.unlocked { return "Débloqué : un mot très dur, rien que pour vous." }
        if s.missed { return mine == nil ? "Un jour manqué : rendez-vous lundi." : "Un jour manqué cette semaine." }
        return s.weekday == 7 ? "Jouez le mot du jour pour débloquer le Mot d’or." : "Jouez le mot du jour chaque jour : le Mot d’or s’ouvre dimanche."
    }
    private func fill(_ s: GoldWord.Status, day: Int) -> Color {
        let played = Set(state.progress.attempts.filter { $0.mode == .daily && $0.onTime }.compactMap(\.dailyKey))
        if s.week.indices.contains(day), played.contains(s.week[day]) { return Palette.accent }
        return day < s.weekday - 1 ? Palette.red.opacity(0.45) : Palette.fill2
    }
}

/// The Mot d'or itself: the consonants, a category, a hint on demand, as many guesses as needed.
struct GoldWordView: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    let sunday: String
    let days: [String]
    var onFound: () -> Void
    @State private var puzzle: GoldPuzzle?
    @State private var loading = true
    @State private var guess = ""
    @State private var message: String?
    @State private var showHint = false
    @State private var busy = false
    @State private var found = false
    @FocusState private var focused: Bool

    var body: some View {
        VStack(spacing: 18) {
            HStack {
                Text("MOT D’OR").font(Typo.kicker).tracking(1.4).foregroundStyle(Palette.accent)
                Spacer()
                Button { dismiss() } label: { Image(systemName: "xmark").scaledFont(15, .semibold) }
                    .buttonStyle(PressStyle()).foregroundStyle(Palette.secondary).accessibilityLabel("Fermer")
            }
            if let puzzle {
                Text(puzzle.category.uppercased()).font(Typo.kicker).tracking(1.2).foregroundStyle(Palette.tertiary)
                Text(spaced(puzzle.consonants)).font(Typo.wordmark(44)).foregroundStyle(Palette.foreground)
                    .minimumScaleFactor(0.5).lineLimit(1).accessibilityLabel("Consonnes : " + puzzle.consonants)
                if found {
                    Text("Bravo, vous avez trouvé le Mot d’or !").font(Typo.serifItalic(24)).foregroundStyle(Palette.accent).multilineTextAlignment(.center)
                    Text("Votre badge brillera d’une étincelle ✨ toute la semaine prochaine.").scaledFont(15).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
                    Button("Fermer") { dismiss() }.buttonStyle(PrimaryPillStyle())
                } else {
                    if showHint {
                        Text(puzzle.hint).scaledFont(15).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
                    } else {
                        Button { Haptics.selection(); showHint = true } label: { Label("Indice", systemImage: "lightbulb") }
                            .buttonStyle(GlassPillStyle(height: 40)).fixedSize()
                    }
                    TextField("Le mot", text: $guess)
                        .textInputAutocapitalization(.characters).autocorrectionDisabled().submitLabel(.done)
                        .focused($focused).onSubmit { Task { await submit() } }
                        .scaledFont(22, .semibold).multilineTextAlignment(.center)
                        .padding(.vertical, 12).glassPanel(radius: 18, padding: 6)
                        .accessibilityIdentifier("gold.field")
                    if let message { Text(message).scaledFont(14).foregroundStyle(Palette.red) }
                    Button { Task { await submit() } } label: { Text(busy ? "Vérification…" : "Valider") }
                        .buttonStyle(PrimaryPillStyle()).disabled(busy || WordEngine.normalize(guess).count < 3)
                }
            } else if loading {
                ProgressView().padding(.top, 40)
            } else {
                Text("Le Mot d’or n’est pas disponible pour le moment.").scaledFont(15).foregroundStyle(Palette.secondary)
            }
            Spacer()
        }
        .padding(24)
        .task {
            puzzle = try? await state.cloud?.goldPuzzle(sunday: sunday)
            loading = false
            focused = puzzle != nil
        }
    }

    private func spaced(_ text: String) -> String { text.map(String.init).joined(separator: " ") }
    private func submit() async {
        guard !busy, let cloud = state.cloud, let uid = state.uid else { return }
        busy = true; message = nil
        defer { busy = false }
        do {
            if try await cloud.guessGold(uid: uid, sunday: sunday, days: days, answer: guess) {
                Haptics.success(); found = true; focused = false; onFound()
            } else {
                Haptics.failure(); message = "Ce n’est pas le mot. Essayez encore !"
            }
        } catch {
            message = "Pas de connexion. Réessayez dans un instant."
        }
    }
}
