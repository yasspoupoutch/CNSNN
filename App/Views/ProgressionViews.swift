import SwiftUI
import AVFoundation
import CNSNNCore

// 1.7.1 progression (notes/modes-a-debloquer/maquette.html, Yasin's OK 12 Dec: "l'animation est très bien
// on touche pas", the lock as a pictogram): locked modes on the home page and the moment a mode opens or a
// word milestone is reached. Android: ui/Progression.kt, same timings and sound.

/// The CONSONNE padlock: one round stroke, the keyhole in gold. `open` (0…1) lifts and turns the shackle.
struct LockPicto: View {
    var tint: Color = Palette.secondary
    var size: CGFloat = 20
    var open: CGFloat = 0
    var body: some View {
        Canvas { context, canvas in
            let s = canvas.width / 24
            let style = StrokeStyle(lineWidth: 2 * s, lineCap: .round, lineJoin: .round)
            var shackle = Path()
            shackle.move(to: CGPoint(x: 7.5 * s, y: 11 * s))
            shackle.addLine(to: CGPoint(x: 7.5 * s, y: 7.5 * s))
            shackle.addArc(center: CGPoint(x: 12 * s, y: 7.5 * s), radius: 4.5 * s, startAngle: .degrees(180), endAngle: .degrees(0), clockwise: false)
            shackle.addLine(to: CGPoint(x: 16.5 * s, y: 11 * s))
            let lift = CGAffineTransform(translationX: 0, y: -4 * s * open)
                .concatenating(CGAffineTransform(translationX: -16.5 * s, y: -11 * s))
                .concatenating(CGAffineTransform(rotationAngle: -0.45 * open))
                .concatenating(CGAffineTransform(translationX: 16.5 * s, y: 11 * s))
            context.stroke(shackle.applying(lift), with: .color(tint), style: style)
            let body = Path(roundedRect: CGRect(x: 4.5 * s, y: 11 * s, width: 15 * s, height: 11.5 * s), cornerRadius: 3.2 * s, style: .continuous)
            context.stroke(body, with: .color(tint), style: style)
            var hole = Path()
            hole.move(to: CGPoint(x: 12 * s, y: 15.3 * s)); hole.addLine(to: CGPoint(x: 12 * s, y: 17.9 * s))
            context.stroke(hole, with: .color(Palette.accent), style: StrokeStyle(lineWidth: 2.4 * s, lineCap: .round))
        }
        .frame(width: size, height: size * 26 / 24)
        .accessibilityHidden(true)
    }
}

/// "Encore 4 mots" and a gold bar, at the bottom of a locked card.
struct LockedFooter: View {
    let left: Int
    let total: Int
    var body: some View {
        HStack(spacing: 8) {
            Text("Encore \(left) mot\(left > 1 ? "s" : "")").scaledFont(12, .semibold).foregroundStyle(Palette.accent)
                .fixedSize(horizontal: false, vertical: true)
            GeometryReader { geo in
                Capsule().fill(Color.white.opacity(0.12))
                    .overlay(alignment: .leading) {
                        Capsule().fill(Palette.accent).frame(width: geo.size.width * CGFloat(max(0, total - left)) / CGFloat(max(1, total)))
                    }
            }.frame(height: 4).frame(minWidth: 24)
        }
    }
}

/// A card still locked: its content dimmed, a dashed edge, the padlock in the corner.
struct LockedLook: ViewModifier {
    let locked: Bool
    var radius: CGFloat = 26
    func body(content: Content) -> some View {
        if locked {
            content
                .overlay(alignment: .topTrailing) { LockPicto(size: 18).padding(14) }
                .overlay(RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .strokeBorder(Color.white.opacity(0.16), style: StrokeStyle(lineWidth: 1, dash: [5, 4])))
        } else {
            content
        }
    }
}

/// A card that just opened: a gold edge with a soft halo, "NOUVEAU" on its top edge (mockup step 4).
struct FreshLook: ViewModifier {
    let fresh: Bool
    var radius: CGFloat = 26
    func body(content: Content) -> some View {
        if fresh {
            content
                .overlay(RoundedRectangle(cornerRadius: radius, style: .continuous).strokeBorder(Palette.accent, lineWidth: 2)
                    .shadow(color: Palette.accent.opacity(0.4), radius: 10))
                .overlay(alignment: .topTrailing) {
                    Text("NOUVEAU").scaledFont(10, .heavy).tracking(0.8).foregroundStyle(Palette.onAccent)
                        .padding(.horizontal, 7).padding(.vertical, 3)
                        .background(Capsule().fill(Palette.accent)).offset(x: -12, y: -9)
                }
        } else {
            content
        }
    }
}

extension Unlockable {
    var picto: Picto {
        switch self {
        case .survival: .survival
        case .sprint: .sprint
        case .duel: .duel
        case .tournament: .tournament
        }
    }
    var tint: Color {
        switch self {
        case .survival: PlayMode.survival.tint
        case .sprint: PlayMode.sprint.tint
        case .duel: Palette.duelText
        case .tournament: Palette.foreground
        }
    }
}

/// The unlock sound (App/Resources/unlock.m4a, Android res/raw/unlock.m4a; FluidR3 instruments, CC BY 3.0):
/// small knocks while the padlock shakes, the opening on `UnlockTiming.open`. Ambient, like the word's sound.
@MainActor enum UnlockSound {
    private static var player: AVAudioPlayer?
    /// Loads and primes the file ahead, so that starting it costs nothing.
    static func prepare() {
        guard player == nil, !RuntimeFlags.isTesting, let url = Bundle.main.url(forResource: "unlock", withExtension: "m4a") else { return }
        try? AVAudioSession.sharedInstance().setCategory(.ambient, options: .mixWithOthers)
        guard let new = try? AVAudioPlayer(contentsOf: url) else { return }
        new.prepareToPlay()
        player = new
    }
    /// Starts the sound a fixed moment from now and returns the instant it will be HEARD (output latency included,
    /// Bluetooth too): the animation runs on that instant, so each move lands on its hit (Yasin 12 Dec: "faut que ce
    /// soit synchro", the sound came about 1 s after the padlock in the mockup).
    static func play() -> ContinuousClock.Instant {
        prepare()
        guard let player else { return .now }
        let lead = 0.12
        player.currentTime = 0
        player.play(atTime: player.deviceCurrentTime + lead)
        let latency = AVAudioSession.sharedInstance().outputLatency
        return .now + .milliseconds(Int((lead + latency) * 1000))
    }
}

/// The mockup's timings (seconds from the moment's start), matched by the sound file.
enum UnlockTiming {
    static let pop = 0.6          // the medal arrives
    static let shakes = [1.32, 1.56, 1.8]
    /// The padlock's tilt at each knock, as in the mockup: the swing PEAKS on the knock.
    static let tilts = [-12.0, 10.0, -6.0]
    static let open = 2.04        // the shackle lifts, the mode's pictogram appears, sparks
    static let text = 2.28
}

/// The moment itself, over the whole screen: the medal pops, the padlock shakes three times and opens on the
/// mode's pictogram (or the milestone's number), then the title and the buttons.
struct ProgressionMomentView: View {
    let moment: Progression.Moment
    let wordsFound: Int
    /// "Jouer en Survie"… (nil: a milestone, only "Continuer").
    var play: (() -> Void)?
    var close: () -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var medal = false
    @State private var shake = 0.0
    @State private var opened = false
    @State private var textIn = false
    @State private var sparks = false

    var body: some View {
        ZStack {
            Rectangle().fill(.ultraThinMaterial).overlay(Color(red: 0.03, green: 0.03, blue: 0.05).opacity(0.86)).ignoresSafeArea()
            VStack(spacing: 14) {
                ZStack {
                    RoundedRectangle(cornerRadius: 34, style: .continuous)
                        .fill(LinearGradient(colors: [Color(red: 0.23, green: 0.08, blue: 0.13), Color(red: 0.08, green: 0.08, blue: 0.1)], startPoint: .topLeading, endPoint: .bottomTrailing))
                        .overlay(RoundedRectangle(cornerRadius: 34, style: .continuous).strokeBorder(Palette.accent, lineWidth: 2))
                        .shadow(color: Palette.accent.opacity(0.35), radius: 25)
                    reward.scaleEffect(opened ? 1 : 0.4).opacity(opened ? 1 : 0)
                    LockPicto(tint: Palette.accent, size: 64, open: opened ? 1 : 0)
                        .rotationEffect(.degrees(shake), anchor: .bottom)
                        .opacity(opened ? 0 : 1)
                    ForEach(0..<6, id: \.self) { i in
                        let angle = Double(i) / 6 * 2 * .pi - .pi / 2
                        Circle().fill(Palette.accent).frame(width: 8, height: 8)
                            .offset(x: sparks ? cos(angle) * 95 : 0, y: sparks ? sin(angle) * 95 : 0)
                            .opacity(sparks ? 0 : (opened ? 1 : 0))
                            .scaleEffect(sparks ? 0.3 : 1)
                    }
                }
                .frame(width: 130, height: 130)
                .scaleEffect(medal ? 1 : 0.2).rotationEffect(.degrees(medal ? 0 : -20)).opacity(medal ? 1 : 0)
                VStack(spacing: 6) {
                    Text(title).scaledFont(26, .heavy).foregroundStyle(Palette.foreground).multilineTextAlignment(.center)
                    Text(subtitle).scaledFont(14).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
                    if let play {
                        Button { Haptics.selection(); play() } label: { Text(playLabel) }
                            .buttonStyle(PrimaryPillStyle(height: 48)).fixedSize().padding(.top, 8)
                            .accessibilityIdentifier("moment.play")
                        Button { close() } label: { Text("Plus tard").scaledFont(14).foregroundStyle(Palette.secondary).frame(minHeight: 44) }
                            .buttonStyle(PressStyle()).accessibilityIdentifier("moment.close")
                    } else {
                        Button { Haptics.selection(); close() } label: { Text("Continuer") }
                            .buttonStyle(PrimaryPillStyle(height: 48)).fixedSize().padding(.top, 8)
                            .accessibilityIdentifier("moment.close")
                    }
                }
                .opacity(textIn ? 1 : 0).offset(y: textIn ? 0 : 10)
            }
            .padding(24)
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("progression.moment")
        .task { await run() }
    }

    @ViewBuilder private var reward: some View {
        switch moment {
        case .unlocked(let item): PictoView(picto: item.picto, tint: item.tint, size: 64)
        case .milestone(let words): Text(Format.number(words)).font(Typo.serif(words >= 1000 ? 38 : 48)).foregroundStyle(Palette.accent)
                .minimumScaleFactor(0.5).lineLimit(1).padding(10)
        case .badge(let badge): GoldBadge(badge: badge, size: 70)
        }
    }
    private var title: String {
        switch moment {
        case .unlocked(.duel), .unlocked(.tournament): "Duel et Tournoi débloqués"
        case .unlocked(.sprint): "Sprint débloqué"
        case .unlocked(let item): "\(item.title) débloquée"
        case .milestone(let words): "\(Format.number(words)) mots trouvés"
        case .badge(let badge): "Badge " + GoldWord.badgeNames[min(max(badge, 1), 6) - 1]
        }
    }
    private var subtitle: String {
        switch moment {
        case .unlocked: "\(Format.number(wordsFound)) mots trouvés"
        case .milestone(let words): Progression.nextMilestone(words: words).map { "Prochain palier : \(Format.number($0)) mots" } ?? "Le dernier palier !"
        case .badge(let badge): badge >= 6 ? "Le plus haut badge du Mot d’or" : "Prochain : " + GoldWord.badgeNames[badge] + " à \(GoldWord.badgeWeeks[badge]) semaines complètes"
        }
    }
    private var playLabel: String {
        switch moment {
        case .unlocked(.duel), .unlocked(.tournament): "Lancer un duel"
        case .unlocked(let item): "Jouer en \(item.title)"
        case .milestone, .badge: "Continuer"
        }
    }

    private func run() async {
        let start = UnlockSound.play()
        if reduceMotion {
            medal = true; opened = true; textIn = true
            Haptics.success()
            return
        }
        // Every step waits for its time on the SOUND's clock (absolute, never chained: no drift).
        func at(_ t: Double) async { try? await Task.sleep(until: start + .milliseconds(Int(t * 1000)), clock: .continuous) }
        await at(0)
        withAnimation(.spring(response: 0.45, dampingFraction: 0.6)) { medal = true }
        for (t, tilt) in zip(UnlockTiming.shakes, UnlockTiming.tilts) {
            await at(t - 0.07)
            withAnimation(.easeIn(duration: 0.07)) { shake = tilt }
            await at(t + 0.02)
            withAnimation(.easeOut(duration: 0.12)) { shake = 0 }
        }
        await at(UnlockTiming.open)
        Haptics.success()
        withAnimation(.spring(response: 0.35, dampingFraction: 0.55)) { opened = true }
        withAnimation(.easeOut(duration: 0.8)) { sparks = true }
        await at(UnlockTiming.text)
        withAnimation(.easeOut(duration: 0.5)) { textIn = true }
    }
}

/// A milestone, small, under the Classique title: "34 mots trouvés · prochain palier 50".
struct MilestoneLine: View {
    let words: Int
    var body: some View {
        let next = Progression.nextMilestone(words: words)
        let reached = Progression.milestone(words: words)
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(Format.wordsFound(words))
                Spacer()
                if let next { Text("Prochain palier : \(Format.number(next))") }
            }.scaledFont(13).foregroundStyle(Palette.secondary)
            if let next {
                ProgressBar(value: Double(words - reached) / Double(max(1, next - reached)), color: Palette.accent)
            }
        }
    }
}

/// A Mot d'or badge in a ranking row: a tap opens the ladder (Yasin 7 Dec: nobody knows what the badges mean).
struct TappableBadge: View {
    let badge: Int
    var sparkle = false
    var size: CGFloat = 20
    @State private var open = false
    var body: some View {
        Button { Haptics.selection(); open = true } label: {
            GoldBadge(badge: badge, sparkle: sparkle, size: size).padding(6).contentShape(Rectangle()).padding(-6)
        }
        .buttonStyle(PressStyle(scale: 0.9))
        .accessibilityHint("Voir les badges du Mot d’or")
        .sheet(isPresented: $open) {
            BadgeLadderSheet(highlight: badge).presentationDetents([.medium, .large]).presentationDragIndicator(.visible)
        }
    }
}

/// The six badges, turning over one by one, the tapped one in gold. Wording to confirm with Yasin (1.7.1).
struct BadgeLadderSheet: View {
    let highlight: Int
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var shown = 0
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Text("Les badges du Mot d’or").scaledFont(22, .bold).accessibilityAddTraits(.isHeader)
                HStack(spacing: 6) {
                    ForEach(0..<7, id: \.self) { i in
                        Circle().fill(Palette.accent).frame(width: 14, height: 14)
                            .overlay(Image(systemName: "checkmark").font(.system(size: 7, weight: .heavy)).foregroundStyle(Palette.onAccent))
                    }
                    Image(systemName: "arrow.right").scaledFont(12).foregroundStyle(Palette.secondary)
                    PictoView(picto: .gift, tint: Palette.accent, size: 20)
                }.accessibilityHidden(true)
                Text("Jouez le Mot du jour 7 jours sur 7 : le dimanche, le Mot d’or s’ouvre et votre semaine compte pour le badge.")
                    .scaledFont(14).foregroundStyle(Palette.secondary).fixedSize(horizontal: false, vertical: true)
                ForEach(1...6, id: \.self) { badge in
                    HStack(spacing: 14) {
                        GoldBadge(badge: badge, size: 40)
                            .rotation3DEffect(.degrees(badge <= shown ? 0 : 90), axis: (x: 0, y: 1, z: 0))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(GoldWord.badgeNames[badge - 1]).scaledFont(16, .bold)
                                .foregroundStyle(badge == highlight ? Palette.accent : Palette.foreground)
                            let weeks = GoldWord.badgeWeeks[badge - 1]
                            Text("\(weeks) semaine\(weeks > 1 ? "s" : "") complète\(weeks > 1 ? "s" : "")").scaledFont(13).foregroundStyle(Palette.secondary)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(10)
                    .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(badge == highlight ? Palette.accent.opacity(0.12) : Palette.fill1))
                    .accessibilityElement(children: .combine)
                }
                HStack(spacing: 8) {
                    Text("✨").accessibilityHidden(true)
                    Text("L’étincelle : le Mot d’or de la semaine trouvé.").scaledFont(13).foregroundStyle(Palette.secondary)
                }
            }
            .padding(22)
        }
        .task {
            guard !reduceMotion else { shown = 6; return }
            for i in 1...6 {
                try? await Task.sleep(for: .seconds(0.09))
                withAnimation(.spring(response: 0.4, dampingFraction: 0.7)) { shown = i }
            }
        }
    }
}

/// 1.7.1 (Yasin 13 Dec, notes/modes-a-debloquer/fin-mot-du-jour-options.png): at the end of the Mot du jour,
/// in place of the Mot d'or week, what makes the player come back tomorrow. The first days (A): the way to
/// the welcome Mot d'or, 3 segments, today's one filling. After (B): the gauge to the next badge. Then the
/// countdown to the next word. Nothing about tomorrow's word. Android: NextGoalPanel in ui/Progression.kt.
struct NextGoalPanel: View {
    /// Mots du jour found, today's included.
    let found: Int
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var filled = false

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if WelcomeGold.showsWay(found: found) { welcomeWay } else { nextBadge }
            TimelineView(.periodic(from: .now, by: 1)) { context in
                Text("Prochain mot dans ") + Text(Self.countdown(to: Self.midnight(after: context.date), from: context.date)).monospacedDigit().foregroundColor(Palette.foreground).bold()
            }
            .scaledFont(13).foregroundStyle(Palette.secondary).frame(maxWidth: .infinity)
        }
        .padding(14)
        .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(Palette.accent.opacity(0.07)))
        .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(Palette.accent.opacity(0.28), lineWidth: 1))
        .task {
            try? await Task.sleep(for: .seconds(reduceMotion ? 0 : 1.2))
            withAnimation(.easeOut(duration: 0.7)) { filled = true }
        }
        .accessibilityElement(children: .combine)
    }

    private var welcomeWay: some View {
        let left = max(0, WelcomeGold.wordsNeeded - found)
        return VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 12) {
                PictoView(picto: .gift, tint: Palette.accent, size: 34)
                VStack(alignment: .leading, spacing: 2) {
                    Text("Mot d’or de bienvenue").scaledFont(15, .bold)
                    Text(left == 0 ? "Il vous attend sur l’accueil" : "Encore \(left) mot\(left > 1 ? "s" : "") du jour pour l’ouvrir")
                        .scaledFont(13).foregroundStyle(Palette.secondary)
                }
                Spacer(minLength: 0)
            }
            HStack(spacing: 6) {
                ForEach(0..<WelcomeGold.wordsNeeded, id: \.self) { i in
                    // Today's segment fills on screen, the ones before are already full.
                    let full = i < found - 1 || (i == found - 1 && filled)
                    Capsule().fill(Palette.fill1).frame(height: 8)
                        .overlay(alignment: .leading) {
                            GeometryReader { geo in
                                Capsule().fill(Palette.accent).frame(width: full ? geo.size.width : 0)
                                    .shadow(color: Palette.accent.opacity(0.6), radius: 5)
                            }
                        }
                }
            }
        }
    }

    @ViewBuilder private var nextBadge: some View {
        if let next = DailyBadge.next(found: found) {
            let before = Double(max(0, found - 1 - next.from)), now = Double(found - next.from), span = Double(max(1, next.need - next.from))
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 12) {
                    GoldBadge(badge: DailyBadge.metal(next.level), size: 34).saturation(0.6).brightness(-0.15)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(DailyBadge.name(next.level)).scaledFont(15, .bold)
                        Text("\(found) mots du jour sur \(next.need)").scaledFont(13).foregroundStyle(Palette.secondary)
                    }
                    Spacer(minLength: 0)
                }
                ProgressBar(value: (filled ? now : before) / span, color: Palette.accent)
            }
        } else {
            HStack(spacing: 12) {
                GoldBadge(badge: 6, size: 34)
                Text("Tous les badges sont à vous.").scaledFont(15, .bold)
            }
        }
    }

    /// The next word comes at midnight, Paris time (DailySchedule.calendar), as on the home card.
    static func midnight(after date: Date) -> Date {
        let calendar = DailySchedule.calendar
        return calendar.date(byAdding: .day, value: 1, to: calendar.startOfDay(for: date)) ?? date
    }
    /// "4:59:12".
    static func countdown(to date: Date, from now: Date) -> String {
        let s = max(0, Int(date.timeIntervalSince(now)))
        return "\(s / 3600):" + String(format: "%02d:%02d", s / 60 % 60, s % 60)
    }
}

/// The home page's streak, "12 jours". 1.7.1 (Yasin 14 Dec): when it grew since it was last shown, the old
/// number shows first, then the flame jumps and glows and the number rolls to the new one (+1).
/// Android: StreakPill in ui/Progression.kt.
struct StreakPill: View {
    let streak: Int
    static let shownKey = "cnsnn.streakShown"
    @AppStorage(StreakPill.shownKey) private var shown = -1
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var displayed: Int?
    @State private var pop = false

    var body: some View {
        let value = displayed ?? streak
        HStack(spacing: 8) {
            PictoView(picto: .streak, tint: Palette.secondary, size: 17, gold: value > 0 ? Palette.accent : Palette.secondary)
                .scaleEffect(pop ? 1.45 : 1).rotationEffect(.degrees(pop ? -8 : 0))
                .shadow(color: Palette.accent.opacity(pop ? 0.9 : 0), radius: pop ? 10 : 0)
            Text("\(value) jour\(value > 1 ? "s" : "")").scaledFont(14, .semibold).monospacedDigit()
                .contentTransition(.numericText(value: Double(value)))
                .foregroundStyle(pop ? Palette.accent : Palette.foreground)
        }
        .padding(.horizontal, 14).frame(minHeight: 36).glassCapsule()
        .accessibilityElement(children: .combine).accessibilityLabel("Série quotidienne : \(streak) jours")
        .task(id: streak) { await celebrate() }
    }

    private func celebrate() async {
        // First sight (fresh install, update) or a streak that did not grow by one: shown as it is.
        guard shown >= 0, streak == shown + 1, !reduceMotion, !RuntimeFlags.isTesting else { shown = streak; displayed = nil; return }
        displayed = shown
        try? await Task.sleep(for: .seconds(0.6))
        guard !Task.isCancelled else { return }
        Haptics.success()
        withAnimation(.spring(response: 0.35, dampingFraction: 0.5)) { pop = true; displayed = streak }
        shown = streak
        try? await Task.sleep(for: .seconds(0.7))
        withAnimation(.easeOut(duration: 0.5)) { pop = false }
        displayed = nil
    }
}
