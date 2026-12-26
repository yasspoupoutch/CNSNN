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
/// "NOUVEAU" inside the card, in the footer: on the card's top edge it hid the end of the name (build 60, S9).
struct FreshTag: View {
    var body: some View {
        Text("NOUVEAU").scaledFont(10, .heavy).tracking(0.8).foregroundStyle(Palette.onAccent)
            .padding(.horizontal, 7).padding(.vertical, 3)
            .background(Capsule().fill(Palette.accent))
    }
}

struct FreshLook: ViewModifier {
    let fresh: Bool
    var radius: CGFloat = 26
    func body(content: Content) -> some View {
        if fresh {
            content
                .overlay(RoundedRectangle(cornerRadius: radius, style: .continuous).strokeBorder(Palette.accent, lineWidth: 2)
                    .shadow(color: Palette.accent.opacity(0.4), radius: 10))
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
        case .duo: .defi
        case .duel: .duel
        case .tournament: .tournament
        }
    }
    var tint: Color {
        switch self {
        case .survival: PlayMode.survival.tint
        case .sprint: PlayMode.sprint.tint
        case .duo: Palette.accent
        case .duel: Palette.duelText
        case .tournament: Palette.foreground
        }
    }
}

/// 1.7.2 (Yasin 25 Dec, "H2 chœur"): the whole Défi done (App/Resources/defi-complete.m4a, Android res/raw/defi_complete.m4a;
/// FluidR3, CC BY 3.0): a kalimba note per tick at `ticks`, then choir, strings and timpani at `boom`, when the vowels rain.
@MainActor enum DefiSound {
    private static var player: AVAudioPlayer?
    static let ticks: [Double] = [0.43, 0.73, 1.03]
    static let boom = 1.38
    static func play() {
        guard !RuntimeFlags.isTesting else { return }
        if player == nil, let url = Bundle.main.url(forResource: "defi-complete", withExtension: "m4a") {
            try? AVAudioSession.sharedInstance().setCategory(.ambient, options: .mixWithOthers)
            player = try? AVAudioPlayer(contentsOf: url)
        }
        player?.currentTime = 0
        player?.play()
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
/// 1.7.1 (Yasin, build 59): a mode opened during a game (5th word in Classique: Survie…) is celebrated right
/// there, once the word's burst is over, not back on the home page; the way home then leaves it out
/// (AppState.unlockedInGame). Android: InGameUnlocks.
struct InGameUnlocks: ViewModifier {
    let active: Bool
    var next: ((GameRoute) -> Void)?
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var start: (unlocks: Set<String>, milestone: Int)?
    @State private var shown: Unlockable?
    func body(content: Content) -> some View {
        content
            .onAppear { if active && start == nil { start = state.progressionSnapshot() } }
            .onChange(of: state.wordsFound) { _, _ in
                guard let start else { return }
                let opened = state.progressionMoments(since: start).compactMap { moment -> Unlockable? in
                    if case .unlocked(let item) = moment, !state.unlockedInGame.contains(item.rawValue) { return item }
                    return nil
                }
                guard let item = opened.first else { return }
                for i in opened { state.unlockedInGame.insert(i.rawValue); state.freshlyOpened.formUnion(Progression.opened(i)) }
                Task {
                    try? await Task.sleep(for: .seconds(reduceMotion ? 0.4 : 1.8))
                    withAnimation(CNSNNTheme.ease) { shown = item }
                }
            }
            .overlay {
                if let item = shown {
                    ProgressionMomentView(moment: .unlocked(item), wordsFound: state.wordsFound, play: {
                        state.freshlyOpened.remove(item.rawValue)
                        switch item {
                        case .survival: next?(GameRoute(mode: .classic, play: .survival))
                        case .sprint: next?(GameRoute(mode: .classic, play: .sprint))
                        case .duo: next?(GameRoute(mode: .classic, defi: .grid, endless: true))
                        case .duel: state.challengeRequest += 1
                        case .tournament: next?(GameRoute(mode: .classic, tournament: true))
                        }
                        shown = nil
                        dismiss()
                    }, close: { withAnimation(CNSNNTheme.ease) { shown = nil } })
                    .transition(.opacity)
                }
            }
    }
}

extension View {
    func inGameUnlocks(active: Bool, next: ((GameRoute) -> Void)?) -> some View {
        modifier(InGameUnlocks(active: active, next: next))
    }
}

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
                            .buttonStyle(PrimaryPillStyle(height: 50)).frame(width: 240).padding(.top, 8)
                            .accessibilityIdentifier("moment.play")
                        Button { close() } label: { Text("Plus tard").scaledFont(14).foregroundStyle(Palette.secondary).frame(minHeight: 44) }
                            .buttonStyle(PressStyle()).accessibilityIdentifier("moment.close")
                    } else {
                        Button { Haptics.selection(); close() } label: { Text("Continuer") }
                            .buttonStyle(PrimaryPillStyle(height: 50)).frame(width: 240).padding(.top, 8)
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
        case .dailyBadge(let level): DailyBadgeImage(level: level, size: 80)
        }
    }
    private var title: String {
        switch moment {
        case .unlocked(.survival): "Survie débloquée"
        case .unlocked(.sprint), .unlocked(.duo): "Sprint et Grilles en illimité débloqués"
        case .unlocked(let item): "\(item.title) débloqué"
        case .milestone(let words): "\(Format.number(words)) mots trouvés"
        case .badge(let badge): "Badge " + GoldWord.badgeNames[min(max(badge, 1), 6) - 1]
        case .dailyBadge(let level): "Badge " + DailyBadge.name(level)
        }
    }
    private var subtitle: String {
        switch moment {
        case .unlocked: wordsFound == 1 ? "1 mot trouvé" : "\(Format.number(wordsFound)) mots trouvés"
        case .milestone(let words): Progression.nextMilestone(words: words).map { "Prochain palier : \(Format.number($0)) mots" } ?? "Le dernier palier !"
        case .badge(let badge): badge >= 6 ? "Le plus haut badge du Mot d’or" : "Prochain : " + GoldWord.badgeNames[badge] + " à \(GoldWord.badgeWeeks[badge]) semaines complètes"
        case .dailyBadge(let level): DailyBadgeRevealView.nextText(level)
        }
    }
    private var playLabel: String {
        switch moment {
        case .unlocked(.duel): "Lancer un duel"
        case .unlocked(.tournament): "Voir le tournoi"
        case .unlocked(.duo): "Jouer une grille"
        case .unlocked(let item): "Jouer en \(item.title)"
        case .milestone, .badge, .dailyBadge: "Continuer"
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

/// The badge alone, not tappable (Yasin 14 Dec: "Duel contre Poupoutch (badge)", no sheet during the 3-2-1).
struct BadgeMark: View {
    let badge: Int
    var sparkle = false
    var size: CGFloat = 26
    var body: some View {
        DailyBadgeImage(level: badge, size: size)
            .overlay(alignment: .topTrailing) {
                if sparkle { SparklePicto(size: size * 0.5).offset(x: size * 0.22, y: -size * 0.22) }
            }
            .accessibilityElement().accessibilityLabel("Badge " + DailyBadge.name(badge) + (sparkle ? ", Mot d’or trouvé" : ""))
    }
}

/// A player's badge in a ranking row (1.7.1: the badge of the Mots du jour, the only one; the gold sparkle when
/// they found last week's Mot d'or). A tap opens the ladder (Yasin 7 Dec: nobody knows what the badges mean).
struct TappableBadge: View {
    let badge: Int
    var sparkle = false
    var size: CGFloat = 20
    @State private var open = false
    var body: some View {
        Button { Haptics.selection(); open = true } label: {
            DailyBadgeImage(level: badge, size: size)
                .overlay(alignment: .topTrailing) {
                    if sparkle { SparklePicto(size: size * 0.5).offset(x: size * 0.22, y: -size * 0.22) }
                }
                .padding(6).contentShape(Rectangle()).padding(-6)
        }
        .buttonStyle(PressStyle(scale: 0.9))
        .accessibilityLabel("Badge " + DailyBadge.name(badge) + (sparkle ? ", Mot d’or trouvé" : ""))
        .accessibilityHint("Voir les badges")
        .sheet(isPresented: $open) {
            DailyBadgeLadderSheet(highlight: badge).presentationDetents([.large]).presentationDragIndicator(.visible)
                .presentationBackground { NightSheetBackground() }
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
                    SparklePicto(size: 14)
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

/// Three stars, the earned ones in gold.
struct StarsRow: View {
    let stars: Int
    var size: CGFloat = 14
    var body: some View {
        HStack(spacing: size * 0.2) {
            ForEach(0..<3, id: \.self) { i in
                Image(systemName: i < stars ? "star.fill" : "star").font(.system(size: size, weight: .semibold))
                    .foregroundStyle(i < stars ? Palette.accent : Palette.tertiary.opacity(0.6))
            }
        }
        .accessibilityElement().accessibilityLabel("\(stars) étoile\(stars > 1 ? "s" : "") sur 3")
    }
}

/// 1.7.1 (Yasin 13 Dec, notes/modes-a-debloquer/maquette-collection-profil.png): "Ma collection" in Profil.
/// The stars explained in three lines, then the 11 Classique categories with their stars and a gauge (never a
/// number); a full category turns gold. Android: CollectionSection in ui/Progression.kt.
struct CollectionSection: View {
    @Environment(AppState.self) private var state
    var body: some View {
        let found = CategoryCollection.found(state.progress)
        VStack(alignment: .leading, spacing: 12) {
            Text("Ma collection").scaledFont(20, .bold).accessibilityAddTraits(.isHeader)
            VStack(alignment: .leading, spacing: 4) {
                explain(1, "un quart des mots de la catégorie trouvés")
                explain(2, "la moitié")
                explain(3, "tous : la catégorie devient dorée")
            }
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
                ForEach(Category.choices) { category in
                    let total = CategoryCollection.totals[category] ?? 0
                    let have = found[category] ?? 0
                    let stars = CategoryCollection.stars(found: have, total: total)
                    VStack(alignment: .leading, spacing: 8) {
                        Text(category.rawValue).scaledFont(14, .semibold).lineLimit(1).minimumScaleFactor(0.8)
                            .foregroundStyle(stars == 3 ? Palette.onAccent : Palette.foreground)
                        StarsRow(stars: stars, size: 13)
                        ProgressBar(value: CategoryCollection.share(found: have, total: total), color: stars == 3 ? Palette.onAccent : Palette.accent)
                    }
                    .padding(12).frame(maxWidth: .infinity, alignment: .leading)
                    .background(RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .fill(stars == 3 ? AnyShapeStyle(LinearGradient(colors: [Palette.accentTop, Palette.accentBottom], startPoint: .top, endPoint: .bottom)) : AnyShapeStyle(Palette.fill1)))
                    .accessibilityElement(children: .combine)
                }
            }
        }
        .glassPanel(radius: 24, padding: 18)
    }
    private func explain(_ stars: Int, _ text: String) -> some View {
        HStack(spacing: 8) {
            StarsRow(stars: stars, size: 11)
            Text(text).scaledFont(13).foregroundStyle(Palette.secondary)
        }
    }
}

/// 1.7.1: on the Classique result, the found word's category and its stars; a star just earned pops in gold.
struct CategoryStarLine: View {
    let cardID: String
    @Environment(AppState.self) private var state
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var pop = false
    var body: some View {
        let earned = CategoryCollection.starJustEarned(state.progress, cardID: cardID)
        let category = earned?.category ?? state.cards.first { $0.id == cardID }.flatMap { card in Category.choices.first { $0.includes(card.category) } }
        if let category, let total = CategoryCollection.totals[category] {
            let stars = earned?.stars ?? CategoryCollection.stars(found: CategoryCollection.found(state.progress)[category] ?? 0, total: total)
            HStack(spacing: 10) {
                Text(category.rawValue).scaledFont(14, .semibold).foregroundStyle(Palette.secondary)
                StarsRow(stars: stars, size: 15)
                    .scaleEffect(pop ? 1.35 : 1).shadow(color: Palette.accent.opacity(pop ? 0.8 : 0), radius: pop ? 10 : 0)
                if earned != nil { Text(stars == 3 ? "Catégorie complète !" : "Nouvelle étoile !").scaledFont(13, .bold).foregroundStyle(Palette.accent) }
            }
            .padding(.top, 12)
            .task {
                guard earned != nil, !reduceMotion else { return }
                try? await Task.sleep(for: .seconds(1.0))
                Haptics.success()
                withAnimation(.spring(response: 0.3, dampingFraction: 0.45)) { pop = true }
                try? await Task.sleep(for: .seconds(0.5))
                withAnimation(.easeOut(duration: 0.4)) { pop = false }
            }
        }
    }
}

/// One of the 18 badges of the Mots du jour (Yasin's round C_ medals, App/Resources/Assets badge_01…18).
/// `locked`: darkened, with the padlock (Claude's recommendation on the mockup: dark + padlock).
struct DailyBadgeImage: View {
    let level: Int
    var size: CGFloat = 40
    var locked = false
    var body: some View {
        Image(String(format: "badge_%02d", min(max(level, 1), DailyBadge.tiers.count)))
            .resizable().interpolation(.high).scaledToFit()
            .frame(width: size, height: size)
            .brightness(locked ? -0.45 : 0).saturation(locked ? 0.35 : 1)
            .overlay { if locked { LockPicto(tint: Palette.secondary, size: size * 0.34) } }
            .accessibilityElement().accessibilityLabel("Badge " + DailyBadge.name(level) + (locked ? ", à gagner" : ""))
    }
}

/// The badge sound (App/Resources/badge.m4a, from the Bronze mockup, FluidR3 instruments): a whoosh that follows
/// the spin and the hit when the badge faces front, `DailyBadgeRevealView.hit` seconds in.
@MainActor enum BadgeSound {
    private static var player: AVAudioPlayer?
    static func play() -> ContinuousClock.Instant {
        if player == nil, !RuntimeFlags.isTesting, let url = Bundle.main.url(forResource: "badge", withExtension: "m4a") {
            try? AVAudioSession.sharedInstance().setCategory(.ambient, options: .mixWithOthers)
            player = try? AVAudioPlayer(contentsOf: url)
            player?.prepareToPlay()
        }
        guard let player else { return .now }
        let lead = 0.12
        player.currentTime = 0
        player.play(atTime: player.deviceCurrentTime + lead)
        return .now + .milliseconds(Int((lead + AVAudioSession.sharedInstance().outputLatency) * 1000))
    }
}

/// The badge as a thick coin turning on itself (Yasin 13 Dec mockup v7; build 59: "il n'est pas épais"): the metal
/// edge is a stack of darkened layers set behind the face along the coin's axis, so it shows as the coin turns; the
/// face is never mirrored (same face on both sides).
struct ThickCoin: View, Animatable {
    let level: Int
    var size: CGFloat
    var angle: Double
    var animatableData: Double { get { angle } set { angle = newValue } }
    private static let layers = 10
    var body: some View {
        let rad = angle * .pi / 180
        let depth = size * 0.08
        let mirror: CGFloat = cos(rad) < 0 ? -1 : 1
        ZStack {
            ForEach(0..<Self.layers, id: \.self) { i in
                let k = CGFloat(Self.layers - i) / CGFloat(Self.layers)
                DailyBadgeImage(level: level, size: size)
                    .brightness(-0.3).saturation(0.75)
                    .rotation3DEffect(.degrees(angle), axis: (x: 0, y: 1, z: 0), perspective: 0.5)
                    .offset(x: -CGFloat(sin(rad)) * depth * k * mirror)
            }
            DailyBadgeImage(level: level, size: size).scaleEffect(x: mirror, y: 1)
                .rotation3DEffect(.degrees(angle), axis: (x: 0, y: 1, z: 0), perspective: 0.5)
        }
    }
}

/// 1.7.2 (Yasin 26 Dec: "on avait choisi une animation bcp plus éclatante !"): the badge moment as approved on 13 Dec
/// (notes/modes-a-debloquer/bronze-complet.html): white flash, full-screen beam in the badge's metal with streaks while
/// the coin rises and spins, flash on the sound's hit, the beam opens into a dark world (ray, halo, rising dust, a
/// light ring), the name; then "Vos badges" (BadgeClimbView): the ladder rises, the gauge on the side climbs to the
/// new badge, which lights, the ladder runs up to Légende and back. Android: DailyBadgeReveal in ui/BadgeReveal.kt.
struct BadgeMetal {
    let r: Double, g: Double, b: Double
    func color(_ a: Double = 1) -> Color { Color(red: r, green: g, blue: b).opacity(a) }
    func mix(_ o: BadgeMetal, _ k: Double) -> BadgeMetal { BadgeMetal(r: r + (o.r - r) * k, g: g + (o.g - g) * k, b: b + (o.b - b) * k) }
    static let white = BadgeMetal(r: 1, g: 1, b: 1)
    static let black = BadgeMetal(r: 0.03, g: 0.02, b: 0.01)
    /// The light of each metal (Bronze, Argent, Or, Platine, Diamant, Légende), taken from the coins' rims.
    static func of(_ level: Int) -> BadgeMetal {
        switch (min(max(level, 1), DailyBadge.tiers.count) - 1) / 3 {
        case 0: return BadgeMetal(r: 0.91, g: 0.63, b: 0.44)
        case 1: return BadgeMetal(r: 0.83, g: 0.87, b: 0.90)
        case 2: return BadgeMetal(r: 0.97, g: 0.76, b: 0.29)
        case 3: return BadgeMetal(r: 0.75, g: 0.90, b: 0.92)
        case 4: return BadgeMetal(r: 0.66, g: 0.85, b: 1.0)
        default: return BadgeMetal(r: 0.94, g: 0.78, b: 0.47)
        }
    }
}

enum BadgeEase {
    static func clamp(_ x: Double) -> Double { min(1, max(0, x)) }
    static func out(_ x: Double) -> Double { 1 - pow(1 - clamp(x), 3) }
    static func inOut(_ x: Double) -> Double { let v = clamp(x); return v < 0.5 ? 4 * v * v * v : 1 - pow(-2 * v + 2, 3) / 2 }
    /// cubic-bezier(0.15, 0.6, 0.3, 1), the spin's slowing down.
    static func spin(_ x: Double) -> Double {
        let p = clamp(x)
        var u = p
        for _ in 0..<8 {
            let bx = 3 * (1 - u) * (1 - u) * u * 0.15 + 3 * (1 - u) * u * u * 0.3 + u * u * u
            let dx = 3 * (1 - u) * (1 - u) * 0.15 + 6 * (1 - u) * u * (0.3 - 0.15) + 3 * u * u * (1 - 0.3)
            if abs(dx) < 1e-6 { break }
            u = min(1, max(0, u - (bx - p) / dx))
        }
        return 3 * (1 - u) * (1 - u) * u * 0.6 + 3 * (1 - u) * u * u * 1 + u * u * u
    }
    /// A fixed pseudo-random number in 0..<1 for each index.
    static func rand(_ i: Int, _ salt: Double) -> Double { let v = sin(Double(i) * 12.9898 + salt * 78.233) * 43758.5453; return v - floor(v) }
}

/// Everything around the coin, drawn at time `t` (beam and streaks, world, ring, twinkles, flashes).
enum BadgeLight {
    static func draw(_ ctx: inout GraphicsContext, size: CGSize, t: Double, hit: Double, metal: BadgeMetal, coinY: CGFloat) {
        let w = size.width, h = size.height
        let b = BadgeEase.inOut((t - hit - 0.1) / 0.9)
        let beam = t < hit ? 1 : BadgeEase.clamp(1 - (t - hit - 0.05) / 0.6)
        if beam > 0 { drawBeam(&ctx, w: w, h: h, t: t, metal: metal, widen: b, alpha: beam) }
        let world = BadgeEase.clamp((t - hit - 0.05) / 0.6)
        if world > 0 { drawWorld(&ctx, w: w, h: h, t: t, metal: metal, coinY: coinY, alpha: world) }
        if t > hit + 0.1, b < 1 {
            let r = CGFloat(60 + b * 420)
            let rect = CGRect(x: w / 2 - r, y: coinY - r, width: 2 * r, height: 2 * r)
            ctx.stroke(Path(ellipseIn: rect), with: .color(metal.color(0.5 * (1 - b))), lineWidth: 10)
            ctx.stroke(Path(ellipseIn: rect), with: .color(metal.mix(.white, 0.8).color(1 - b)), lineWidth: 2)
        }
        if t > hit + 0.6 { drawTwinkles(&ctx, w: w, t: t, coinY: coinY) }
    }

    private static func drawBeam(_ ctx: inout GraphicsContext, w: CGFloat, h: CGFloat, t: Double, metal: BadgeMetal, widen: Double, alpha: Double) {
        var c = ctx
        c.opacity = alpha
        c.translateBy(x: w / 2, y: 0)
        c.scaleBy(x: CGFloat(1 + widen * 2.5), y: 1)
        c.translateBy(x: -w / 2, y: 0)
        let deep = BadgeMetal.black.mix(metal, 0.28), mid = BadgeMetal.black.mix(metal, 0.72)
        let stops: [Gradient.Stop] = [
            .init(color: BadgeMetal.black.color(), location: 0), .init(color: deep.color(), location: 0.22),
            .init(color: mid.color(), location: 0.38), .init(color: metal.color(), location: 0.46),
            .init(color: metal.mix(.white, 0.85).color(), location: 0.5), .init(color: metal.color(), location: 0.54),
            .init(color: mid.color(), location: 0.62), .init(color: deep.color(), location: 0.78),
            .init(color: BadgeMetal.black.color(), location: 1)]
        c.fill(Path(CGRect(x: 0, y: 0, width: w, height: h)),
               with: .linearGradient(Gradient(stops: stops), startPoint: .zero, endPoint: CGPoint(x: w, y: 0)))
        var s = ctx
        s.opacity = alpha
        for i in 0..<26 {
            let x = CGFloat(BadgeEase.rand(i, 1)) * w
            let len = CGFloat(0.08 + BadgeEase.rand(i, 2) * 0.18) * h
            let speed = 1.2 + BadgeEase.rand(i, 3) * 1.2
            let phase = BadgeEase.rand(i, 4)
            let y = CGFloat((t * speed + phase).truncatingRemainder(dividingBy: 1.3) - 0.3) * h
            let g = Gradient(colors: [Color(red: 1, green: 0.94, blue: 0.88).opacity(0), Color(red: 1, green: 0.94, blue: 0.88).opacity(0.9 * (0.35 + 0.65 * BadgeEase.rand(i, 5))), Color(red: 1, green: 0.94, blue: 0.88).opacity(0)])
            s.fill(Path(roundedRect: CGRect(x: x - 1, y: y, width: 2, height: len), cornerRadius: 1),
                   with: .linearGradient(g, startPoint: CGPoint(x: x, y: y), endPoint: CGPoint(x: x, y: y + len)))
        }
    }

    private static func drawWorld(_ ctx: inout GraphicsContext, w: CGFloat, h: CGFloat, t: Double, metal: BadgeMetal, coinY: CGFloat, alpha: Double) {
        var c = ctx
        c.opacity = alpha
        let center = CGPoint(x: w / 2, y: coinY)
        let bg = Gradient(colors: [BadgeMetal.black.mix(metal, 0.26).color(), BadgeMetal.black.mix(metal, 0.1).color(), BadgeMetal.black.color()])
        c.fill(Path(CGRect(x: 0, y: 0, width: w, height: h)), with: .radialGradient(bg, center: center, startRadius: 0, endRadius: max(w, h) * 0.62))
        let rw: CGFloat = 120
        let ray = Gradient(colors: [metal.color(0), metal.color(0.16), metal.mix(.white, 0.7).color(0.36), metal.color(0.16), metal.color(0)])
        c.fill(Path(CGRect(x: w / 2 - rw / 2, y: 0, width: rw, height: h)),
               with: .linearGradient(ray, startPoint: CGPoint(x: w / 2 - rw / 2, y: 0), endPoint: CGPoint(x: w / 2 + rw / 2, y: 0)))
        let r = CGFloat(190 * (1 + 0.05 * sin(t * 2.2)))
        c.fill(Path(ellipseIn: CGRect(x: center.x - r, y: center.y - r, width: 2 * r, height: 2 * r)),
               with: .radialGradient(Gradient(colors: [metal.color(0.3), metal.color(0)]), center: center, startRadius: 0, endRadius: r))
        for i in 0..<40 {
            let speed = 0.03 + BadgeEase.rand(i, 6) * 0.05
            let phase = BadgeEase.rand(i, 7)
            let y = h - CGFloat((t * speed + phase).truncatingRemainder(dividingBy: 1)) * h
            let x = CGFloat(0.15 + BadgeEase.rand(i, 8) * 0.7) * w + CGFloat(sin(t * 0.8 + phase * 10)) * 6
            let a = 0.3 + 0.7 * max(0, sin(t * 2 + phase * 10))
            c.fill(Path(ellipseIn: CGRect(x: x - 4, y: y - 4, width: 8, height: 8)), with: .color(metal.color(0.35 * a)))
            c.fill(Path(ellipseIn: CGRect(x: x - 1.3, y: y - 1.3, width: 2.6, height: 2.6)), with: .color(metal.mix(.white, 0.6).color(a)))
        }
    }

    private static func drawTwinkles(_ ctx: inout GraphicsContext, w: CGFloat, t: Double, coinY: CGFloat) {
        let spots: [(CGFloat, CGFloat)] = [(-92, -70), (88, -96), (104, 40), (-100, 60), (0, -128), (60, 92), (-58, -112)]
        for (i, spot) in spots.enumerated() {
            let v = max(0, sin(t * 2.6 + Double(i) * 1.3))
            let cx = w / 2 + spot.0 * 1.2, cy = coinY + spot.1 * 1.2
            let r = CGFloat(4 + 6 * v)
            var p = Path()
            p.move(to: CGPoint(x: cx, y: cy - r))
            p.addQuadCurve(to: CGPoint(x: cx + r, y: cy), control: CGPoint(x: cx + r * 0.12, y: cy - r * 0.12))
            p.addQuadCurve(to: CGPoint(x: cx, y: cy + r), control: CGPoint(x: cx + r * 0.12, y: cy + r * 0.12))
            p.addQuadCurve(to: CGPoint(x: cx - r, y: cy), control: CGPoint(x: cx - r * 0.12, y: cy + r * 0.12))
            p.addQuadCurve(to: CGPoint(x: cx, y: cy - r), control: CGPoint(x: cx - r * 0.12, y: cy - r * 0.12))
            ctx.fill(p, with: .color(Color(red: 1, green: 0.94, blue: 0.87).opacity(v * v)))
        }
    }
}

struct DailyBadgeRevealView: View {
    let level: Int
    var close: () -> Void
    /// The sound's hit (seconds after it starts): the badge faces front.
    static let hit = 2.2
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// When the sound starts (nil until the moment runs).
    @State private var start: Date?
    @State private var finger = 0.0
    /// The angle when a finger took the coin (nil: not held).
    @State private var dragFrom: Double?
    @State private var ladder = false
    @State private var climb = false

    static func nextText(_ level: Int) -> String {
        guard level < DailyBadge.tiers.count else { return "Le plus haut badge !" }
        let need = DailyBadge.tiers[level]
        return "Prochain : " + DailyBadge.name(level + 1) + " à \(need) mots du jour"
    }

    private func time(_ now: Date) -> Double {
        if reduceMotion { return Self.hit + 3 }
        guard let start else { return 0 }
        return max(0, now.timeIntervalSince(start))
    }

    var body: some View {
        TimelineView(.animation) { timeline in
            stage(time(timeline.date))
        }
        .ignoresSafeArea()
        .accessibilityElement(children: .contain)
        .sheet(isPresented: $ladder) {
            DailyBadgeLadderSheet(highlight: level).presentationDetents([.large]).presentationDragIndicator(.visible)
                .presentationBackground { NightSheetBackground() }
        }
        .overlay { if climb { BadgeClimbView(level: level, close: close) } }
        .task { await run() }
    }

    private func stage(_ t: Double) -> some View {
        GeometryReader { geo in
            let w = geo.size.width, h = geo.size.height
            let coinY = h * 0.36
            let metal = BadgeMetal.of(level)
            ZStack(alignment: .topLeading) {
                Color(red: 0.027, green: 0.024, blue: 0.03)
                Canvas { ctx, size in
                    BadgeLight.draw(&ctx, size: size, t: t, hit: Self.hit, metal: metal, coinY: coinY)
                }
                coin(t, h: h).position(x: w / 2, y: coinY + coinLift(t, h: h))
                texts(t, metal: metal).frame(width: w).position(x: w / 2, y: coinY + 245)
                flash(t, metal: metal, w: w, h: h)
            }
        }
    }

    private func coinLift(_ t: Double, h: CGFloat) -> CGFloat {
        let rise = BadgeEase.out((t - 0.1) / 1.1)
        let u = t - Self.hit
        let float = u > 0.3 ? sin(u * 1.8) * 4 : 0
        return CGFloat(1 - rise) * h * 0.45 + CGFloat(float)
    }

    private func textIn(_ t: Double) -> Double { BadgeEase.out((t - Self.hit - 0.6) / 0.4) }

    private func coin(_ t: Double, h: CGFloat) -> some View {
        let rise = BadgeEase.out((t - 0.1) / 1.1)
        let u = t - Self.hit
        let wobble = u > 0 ? 14 * exp(-u * 5) * sin(u * 18) : 0
        let land = u > 0 ? 1 + 0.12 * max(0, 1 - u / 0.5) : 1
        let spin = 1440 * BadgeEase.spin(t / Self.hit) + wobble + finger
        let ready = textIn(t) > 0.99
        return ThickCoin(level: level, size: 190, angle: spin)
            .scaleEffect(CGFloat((0.8 + 0.2 * rise) * land))
            .opacity(BadgeEase.clamp(t / 0.15))
            .contentShape(Circle())
            // Once revealed, the coin turns under the finger and settles facing front with its momentum.
            .gesture(DragGesture(minimumDistance: 2)
                .onChanged { drag in
                    guard ready else { return }
                    if dragFrom == nil { dragFrom = finger }
                    finger = (dragFrom ?? finger) + Double(drag.translation.width) * 0.9
                }
                .onEnded { drag in
                    guard ready, dragFrom != nil else { return }
                    dragFrom = nil
                    let flung = finger + Double(drag.predictedEndTranslation.width - drag.translation.width) * 0.9
                    settle(to: (flung / 360).rounded() * 360)
                    Haptics.selection()
                })
            .accessibilityHint("Faites tourner le badge du doigt")
    }

    /// The coin settles facing front after a fling (drawn by the timeline, so moved by hand).
    private func settle(to rest: Double) {
        let from = finger
        Task { @MainActor in
            let steps = 40
            for i in 1...steps {
                try? await Task.sleep(for: .milliseconds(18))
                let k = BadgeEase.out(Double(i) / Double(steps))
                finger = from + (rest - from) * k
            }
        }
    }

    private func texts(_ t: Double, metal: BadgeMetal) -> some View {
        let p = textIn(t)
        return VStack(spacing: 8) {
            Text(level == 1 ? "Votre premier badge" : "Nouveau badge").scaledFont(15, .semibold).foregroundStyle(Palette.secondary)
            Text(DailyBadge.name(level).uppercased()).font(Typo.serif(36)).tracking(8).foregroundStyle(metal.color())
                .scaleEffect(CGFloat(0.6 + 0.4 * p))
            Text(DailyBadge.tiers[level - 1] == 1 ? "1 mot du jour trouvé" : "\(DailyBadge.tiers[level - 1]) mots du jour trouvés")
                .scaledFont(14).foregroundStyle(Palette.foreground)
            Text(Self.nextText(level)).scaledFont(13).foregroundStyle(Palette.tertiary)
            Button { Haptics.selection(); climb = true } label: { Text("Continuer") }
                .buttonStyle(PrimaryPillStyle(height: 50)).frame(width: 240).padding(.top, 10)
                .accessibilityIdentifier("badge.close")
            Button { ladder = true } label: { Text("Voir tous les badges").scaledFont(14).foregroundStyle(Palette.secondary).frame(minHeight: 44) }
                .buttonStyle(PressStyle())
        }
        .multilineTextAlignment(.center)
        .padding(.horizontal, 24)
        .opacity(p).offset(y: CGFloat(12 * (1 - p)))
        .allowsHitTesting(p > 0.5)
    }

    private func flash(_ t: Double, metal: BadgeMetal, w: CGFloat, h: CGFloat) -> some View {
        let f1 = t < 0.05 ? 1 : BadgeEase.clamp(1 - (t - 0.05) / 0.35)
        let f2 = t < Self.hit ? 0 : BadgeEase.clamp(1 - (t - Self.hit - 0.05) / 0.35) * 0.7
        let colors = [Color.white, metal.mix(.white, 0.7).color(), metal.color(0.6), metal.color(0.3)]
        return RadialGradient(colors: colors, center: UnitPoint(x: 0.5, y: 0.45), startRadius: 0, endRadius: max(w, h) * 0.7)
            .opacity(max(f1, f2)).allowsHitTesting(false)
    }

    private func run() async {
        guard !reduceMotion else { return }
        let begin = BadgeSound.play()
        let lead = ContinuousClock.now.duration(to: begin)
        let seconds = Double(lead.components.seconds) + Double(lead.components.attoseconds) / 1e18
        start = Date().addingTimeInterval(seconds)
        try? await ContinuousClock().sleep(until: begin + .milliseconds(Int(Self.hit * 1000)))
        Haptics.success()
    }
}

/// "Vos badges" after a new badge: the 18 coins from Légende (top) to Bronze I, the gauge on the side climbs from
/// the last badge to the new one, which lights up; the ladder runs up to Légende and comes back. A tap skips the tour.
struct BadgeClimbView: View {
    let level: Int
    var close: () -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var start = Date()
    @State private var skippedAt: Double?
    private let rowH: CGFloat = 190
    private let topPad: CGFloat = 110
    // Yasin 26 Dec: the gauge must be seen climbing to the new tier (50 -> 75), stop there, then a pause.
    private let rise = 0.55, climb0 = 0.8, climb1 = 2.6, land = 2.6, up0 = 4.0, up1 = 6.2, down0 = 6.6, down1 = 8.2
    private var count: Int { DailyBadge.tiers.count }

    private func center(_ l: Int) -> CGFloat { topPad + CGFloat(count - l) * rowH + rowH / 2 }
    private func home(_ viewH: CGFloat) -> CGFloat { max(0, center(level) - viewH * 0.48) }

    private func scroll(_ t: Double, viewH: CGFloat) -> CGFloat {
        let home = home(viewH)
        guard let s = skippedAt else { return tour(t, home: home) }
        let k = CGFloat(BadgeEase.inOut((t - s) / 0.5))
        return home * k + tour(s, home: home) * (1 - k)
    }

    /// Up to Légende and back to the new badge.
    private func tour(_ t: Double, home: CGFloat) -> CGFloat {
        if t < up0 { return home }
        if t < up1 { return home * CGFloat(1 - BadgeEase.inOut((t - up0) / (up1 - up0))) }
        if t < down0 { return 0 }
        return home * CGFloat(BadgeEase.inOut((t - down0) / (down1 - down0)))
    }

    var body: some View {
        TimelineView(.animation) { timeline in
            let t = reduceMotion ? 9 : timeline.date.timeIntervalSince(start)
            GeometryReader { geo in
                ladder(t, size: geo.size)
            }
        }
        .ignoresSafeArea()
        .task {
            try? await Task.sleep(for: .seconds(land))
            Haptics.success()
        }
    }

    private func ladder(_ t: Double, size: CGSize) -> some View {
        let lift = BadgeEase.inOut(t / rise)
        let lit = BadgeEase.out((t - land) / 0.5)
        let done = BadgeEase.out((t - land - 0.6) / 0.4)
        let total = topPad + rowH * CGFloat(count) + 260
        return ZStack(alignment: .top) {
            RadialGradient(colors: [Color(red: 0.11, green: 0.08, blue: 0.05), Color(red: 0.03, green: 0.027, blue: 0.04)],
                           center: UnitPoint(x: 0.5, y: 0.7), startRadius: 0, endRadius: size.height * 0.7)
            ZStack(alignment: .top) {
                Canvas { ctx, _ in gauge(&ctx, t: t, lit: lit) }
                counter(t).frame(maxWidth: .infinity, alignment: .topLeading)
                VStack(spacing: 0) {
                    ForEach((1...count).reversed(), id: \.self) { l in row(l, lit: lit, t: t) }
                }
                .padding(.top, topPad)
            }
            .frame(width: size.width, height: total, alignment: .top)
            .offset(y: -scroll(t, viewH: size.height))
            .frame(width: size.width, height: size.height, alignment: .top)
            .clipped()
            Text("VOS BADGES").font(.system(size: 13, weight: .bold)).tracking(2).foregroundStyle(Palette.secondary)
                .padding(.top, 64).padding(.bottom, 36).frame(maxWidth: .infinity)
                .background(LinearGradient(colors: [Color(red: 0.03, green: 0.027, blue: 0.04), Color(red: 0.03, green: 0.027, blue: 0.04).opacity(0.95), .clear],
                                           startPoint: .top, endPoint: .bottom))
                .opacity(lift)
            VStack {
                Spacer()
                Button { Haptics.selection(); close() } label: { Text("Continuer") }
                    .buttonStyle(PrimaryPillStyle(height: 50)).frame(width: 240)
                    .accessibilityIdentifier("badge.ladder.close")
                    .padding(.top, 40).padding(.bottom, 44)
                    .frame(maxWidth: .infinity)
                    .background(LinearGradient(colors: [.clear, Color(red: 0.03, green: 0.027, blue: 0.04).opacity(0.95)], startPoint: .top, endPoint: .bottom))
                    .opacity(done).allowsHitTesting(done > 0.5)
            }
        }
        .frame(width: size.width, height: size.height)
        .contentShape(Rectangle())
        .onTapGesture {
            if t > 0.6, t < down1, skippedAt == nil { skippedAt = t }
        }
        .offset(y: CGFloat(1 - lift) * size.height)
        .accessibilityIdentifier("badge.ladder")
    }

    /// The count beside the gauge's tip: the last tier's words, then up to the new one.
    private func counter(_ t: Double) -> some View {
        let tiers = DailyBadge.tiers
        let fromWords = level > 1 ? tiers[level - 2] : 0
        let k = BadgeEase.inOut((t - climb0) / (climb1 - climb0))
        let words = Int(Double(fromWords) + Double(tiers[level - 1] - fromWords) * k)
        let from = level > 1 ? center(level - 1) : center(1) + rowH * 0.5
        let tipY = from + (center(level) - from) * CGFloat(k)
        let metal = BadgeMetal.of(level)
        let pop = t > land ? 1 + 0.3 * exp(-(t - land) * 6) : 1
        let shown = BadgeEase.clamp((t - climb0 + 0.3) / 0.3) * (1 - BadgeEase.out((t - up0) / 0.4))
        return VStack(alignment: .leading, spacing: 0) {
            Text("\(words)").font(Typo.serif(30)).foregroundStyle(t >= land ? metal.color() : metal.mix(.white, 0.5).color())
                .scaleEffect(CGFloat(pop), anchor: .leading)
            Text("mots du jour").font(.system(size: 11)).foregroundStyle(Palette.secondary)
        }
        .offset(x: 48, y: tipY - 22)
        .opacity(shown)
    }

    private func gauge(_ ctx: inout GraphicsContext, t: Double, lit: Double) {
        let metal = BadgeMetal.of(level)
        let x: CGFloat = 30
        let bottom = center(1) + rowH * 0.5
        let from = level > 1 ? center(level - 1) : bottom
        let k = CGFloat(BadgeEase.inOut((t - climb0) / (climb1 - climb0)))
        let fill = from + (center(level) - from) * k
        var track = Path(); track.move(to: CGPoint(x: x, y: center(count) - rowH * 0.3)); track.addLine(to: CGPoint(x: x, y: bottom))
        ctx.stroke(track, with: .color(.white.opacity(0.08)), style: StrokeStyle(lineWidth: 4, lineCap: .round))
        var bar = Path(); bar.move(to: CGPoint(x: x, y: fill)); bar.addLine(to: CGPoint(x: x, y: bottom))
        let g = Gradient(colors: [metal.mix(.white, 0.4).color(), BadgeMetal.black.mix(metal, 0.6).color()])
        ctx.stroke(bar, with: .linearGradient(g, startPoint: CGPoint(x: x, y: fill), endPoint: CGPoint(x: x, y: bottom)), style: StrokeStyle(lineWidth: 4, lineCap: .round))
        let glow = CGFloat(9 * (1 + 0.4 * (1 - lit) * Double(k)))
        ctx.fill(Path(ellipseIn: CGRect(x: x - glow, y: fill - glow, width: 2 * glow, height: 2 * glow)), with: .color(metal.mix(.white, 0.5).color(0.6)))
        for l in 1...count {
            let on = l < level || (l == level && t >= land)
            let m = BadgeMetal.of(l)
            let dot = CGRect(x: x - 8, y: center(l) - 8, width: 16, height: 16)
            ctx.fill(Path(ellipseIn: dot), with: .color(on ? m.color() : Color(red: 0.1, green: 0.094, blue: 0.11)))
            ctx.stroke(Path(ellipseIn: dot), with: .color(on ? m.mix(.white, 0.6).color() : Color(red: 0.23, green: 0.21, blue: 0.24)), lineWidth: 2)
        }
    }

    private func row(_ l: Int, lit: Double, t: Double) -> some View {
        let reached = l < level
        let isNew = l == level
        let pop = isNew && t > land ? 1 + 0.25 * exp(-(t - land) * 6) * cos((t - land) * 14) : 1
        let shining = reached || (isNew && lit > 0.5)
        let metal = BadgeMetal.of(l)
        return VStack(spacing: 4) {
            ZStack {
                if isNew {
                    Circle().fill(RadialGradient(colors: [metal.color(0.45 * lit), metal.color(0)], center: .center, startRadius: 0, endRadius: 100))
                        .frame(width: 200, height: 200)
                }
                DailyBadgeImage(level: l, size: 120, locked: !reached && !isNew)
                if isNew { DailyBadgeImage(level: l, size: 120, locked: true).opacity(1 - lit) }
            }
            .frame(height: 124)
            .scaleEffect(CGFloat(pop))
            Text(DailyBadge.name(l).uppercased()).font(Typo.serif(16)).tracking(4)
                .foregroundStyle(shining ? metal.color() : Color(red: 0.44, green: 0.42, blue: 0.45))
                .padding(.top, 6)
            Text(DailyBadge.tiers[l - 1] == 1 ? "1 mot du jour trouvé" : "\(DailyBadge.tiers[l - 1]) mots du jour trouvés")
                .font(.system(size: 12)).foregroundStyle(reached || isNew ? Palette.secondary : Color(red: 0.42, green: 0.4, blue: 0.44))
        }
        .frame(maxWidth: .infinity)
        .frame(height: rowH)
    }
}

/// 1.7.1: the 18 badges of the Mots du jour, the ones reached in full colour, the others darkened with the
/// padlock, each with what it takes. Opened from Profil and from a badge's moment.
struct DailyBadgeLadderSheet: View {
    var highlight: Int? = nil
    @Environment(AppState.self) private var state
    var body: some View {
        let reached = DailyBadge.level(found: state.progress.dailyWins)
        ScrollViewReader { proxy in
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    Text("Vos badges").scaledFont(24, .bold).accessibilityAddTraits(.isHeader)
                    Text("Chaque Mot du jour trouvé compte, même sans série. Les premiers viennent vite, les suivants demandent de la constance.")
                        .scaledFont(14).foregroundStyle(Palette.secondary).fixedSize(horizontal: false, vertical: true).padding(.bottom, 6)
                    ForEach(1...DailyBadge.tiers.count, id: \.self) { level in
                        let need = DailyBadge.tiers[level - 1]
                        HStack(spacing: 14) {
                            DailyBadgeImage(level: level, size: 56, locked: level > reached)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(DailyBadge.name(level)).scaledFont(16, .bold)
                                    .foregroundStyle(level == highlight ? Palette.accent : (level > reached ? Palette.secondary : Palette.foreground))
                                Text(need == 1 ? "1 mot du jour trouvé" : "\(need) mots du jour trouvés").scaledFont(13).foregroundStyle(Palette.tertiary)
                            }
                            Spacer(minLength: 0)
                            if level <= reached { Image(systemName: "checkmark.circle.fill").foregroundStyle(Palette.accent) }
                        }
                        .padding(10)
                        .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(level == highlight ? Palette.accent.opacity(0.12) : Palette.fill1))
                        .id(level)
                        .accessibilityElement(children: .combine)
                    }
                }
                .padding(22)
            }
            .onAppear { if let target = highlight ?? (reached > 0 ? reached : nil) { proxy.scrollTo(target, anchor: .center) } }
        }
    }
}

/// 1.7.1 (Yasin 13 Dec): the Mot d'or waits on the home page, in a gift. The welcome one from the 3rd Mot du jour
/// found (WelcomeGold, the player's own word), the Sunday one after a full week. Yasin 14 Dec (build 57): no block of
/// its own under the week (the card grew too much): the gift takes the place of a day of the week row, the day it was
/// earned, and the line under the row says to touch it. The gift drops in with a gold glow the first time, then sways
/// now and then until it is opened. Android: GoldGiftWeek.
struct GiftSlot {
    let welcome: Bool
    let open: () -> Void
    let cell: AnyView
    /// Still to earn (Yasin 15 Dec): the gift waits, dimmed, on the day it will open, `ahead` days after today.
    var ahead: Int? = nil
    /// The line shown under the week after a tap on a gift still to earn.
    var note: Text? = nil
    var caption: Text {
        Text("Touchez le cadeau : ") + Text(welcome ? "Mot d’or de bienvenue" : "Mot d’or du dimanche").foregroundColor(Palette.accent).bold()
    }
}

struct GoldGiftWeek<Content: View>: View {
    @Environment(AppState.self) private var state
    let today: String
    @ViewBuilder let content: (GiftSlot?) -> Content
    @AppStorage("cnsnn.welcomeGold.done") private var welcomeDone = false
    @AppStorage("cnsnn.welcomeGold.announced") private var announced = false
    @AppStorage("cnsnn.reminder.reoffered") private var reoffered = false
    @State private var sundayFound = true
    @State private var playing = false
    /// The gift that was opened, kept while its screen is up: once the welcome word is found `welcome` turns nil,
    /// and the screen must not switch to the Sunday word (Yasin 14 Dec, build 58: several Mots d'or in a row).
    @State private var opened: Card?
    @State private var drop: CGFloat = 1
    @State private var glow = 0.0
    @State private var sway = 0.0
    @State private var lockedTapped = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var welcome: Card? {
        guard WelcomeGold.isOpen(found: state.progress.dailyWins, done: welcomeDone,
                                 veteran: Progression.isVeteran(state.progress, veteranHere: state.veteranHere)) else { return nil }
        return WelcomeGold.card(seed: state.uid ?? state.progress.username)
    }
    private var status: GoldWord.Status {
        let lost = state.progress.attempts.contains { $0.mode == .daily && $0.dailyKey == today && $0.onTime && !$0.correct }
        return GoldWord.status(state.progress, today: today, frozen: state.official?.frozenDays(today: today, lostToday: lost) ?? [])
    }

    var body: some View {
        let welcome = welcome
        let sunday = welcome == nil && status.unlocked && !sundayFound
        let slot: GiftSlot? = (welcome != nil || sunday)
            ? GiftSlot(welcome: welcome != nil, open: { Haptics.selection(); opened = welcome; playing = true }, cell: AnyView(giftCell))
            : locked
        content(slot)
            .task(id: slot == nil || slot?.ahead != nil ? "none" : (welcome?.id ?? "sunday")) { if slot != nil && slot?.ahead == nil { await animate() } }
            .fullScreenCover(isPresented: $playing) {
                if let opened {
                    GoldWordView(sunday: "welcome", days: [], welcome: opened) { welcomeFound() }
                } else {
                    GoldWordView(sunday: status.sunday, days: status.week) { sundayFound = true }
                }
            }
            // Keyed on unlocked too (Yasin 20 Dec): the home stays mounted under the Mot du jour, so a task keyed
            // on the Sunday alone never ran again once Sunday's word made the week 7/7 (Android: LaunchedEffect keys).
            .task(id: status.sunday + (status.unlocked ? "|7" : "")) {
                guard status.unlocked, let cloud = state.cloud, let uid = state.uid else { return }
                sundayFound = await cloud.goldFound(uid: uid, sunday: status.sunday)
            }
    }

    /// The gift still to earn (Yasin 15 Dec: "je devrais le voir"), dimmed on the day it will open; a tap says
    /// how many days are left. A new player: on the day of the 3rd Mot du jour found. Everyone else: on Sunday,
    /// while the week is still complete.
    private var locked: GiftSlot? {
        let found = state.progress.dailyWins
        let playedToday = state.progress.attempts.contains { $0.mode == .daily && $0.dailyKey == today }
        let veteran = Progression.isVeteran(state.progress, veteranHere: state.veteranHere)
        let left: Int, ahead: Int, line: String
        if !veteran && !welcomeDone && found < WelcomeGold.wordsNeeded {
            left = WelcomeGold.wordsNeeded - found
            ahead = left - (playedToday ? 0 : 1)
            line = left == 1 ? "Trouvez encore 1 mot du jour" : "Trouvez encore \(left) mots du jour"
        } else {
            let week = status
            guard !week.missed, !week.unlocked, week.weekday < 7 || !playedToday else { return nil }
            left = week.left
            ahead = 7 - week.weekday
            line = left == 1 ? "Jouez encore 1 jour" : "Jouez encore \(left) jours de suite"
        }
        guard left > 0 else { return nil }
        return GiftSlot(welcome: !veteran && !welcomeDone, open: {
            Haptics.selection()
            withAnimation(.easeOut(duration: 0.2)) { lockedTapped = true }
            Task { try? await Task.sleep(for: .seconds(3)); withAnimation(.easeIn(duration: 0.3)) { lockedTapped = false } }
        }, cell: AnyView(lockedCell), ahead: ahead,
           note: lockedTapped ? Text(line + " pour obtenir le ") + Text("Mot d’or").foregroundColor(Palette.accent).bold() : nil)
    }

    private var lockedCell: some View {
        RoundedRectangle(cornerRadius: 10, style: .continuous).fill(Palette.accent.opacity(0.14)).frame(width: 30, height: 30)
            .overlay { RoundedRectangle(cornerRadius: 10, style: .continuous).strokeBorder(Palette.accent.opacity(0.45), lineWidth: 1) }
            .overlay { PictoView(picto: .gift, tint: Palette.accent.opacity(0.8), size: 20, gold: Palette.accent.opacity(0.8)) }
            .accessibilityIdentifier("gold.gift.locked")
    }

    /// The day's tile in gold with the app's gift picto, the size of the week's other days.
    private var giftCell: some View {
        RoundedRectangle(cornerRadius: 10, style: .continuous).fill(Palette.accent).frame(width: 30, height: 30)
            .overlay { PictoView(picto: .gift, tint: Palette.onAccent, size: 22, gold: Palette.onAccent) }
            .shadow(color: Palette.accent.opacity(0.35 + 0.5 * glow), radius: 6 + 10 * glow)
            .rotationEffect(.degrees(sway)).offset(y: -30 * drop)
            .accessibilityIdentifier("gold.gift")
    }

    /// The first time: the gift drops in, a gold glow and the badge sound's hit. Then a short sway every few seconds.
    private func animate() async {
        guard !reduceMotion, !RuntimeFlags.isTesting else { drop = 0; return }
        if !announced {
            announced = true
            drop = 1
            try? await Task.sleep(for: .seconds(0.4))
            withAnimation(.spring(response: 0.45, dampingFraction: 0.5)) { drop = 0 }
            Haptics.success()
            withAnimation(.easeOut(duration: 0.3)) { glow = 1 }
            try? await Task.sleep(for: .seconds(0.5))
            withAnimation(.easeInOut(duration: 1.2)) { glow = 0 }
        } else { drop = 0 }
        while !Task.isCancelled {
            try? await Task.sleep(for: .seconds(4))
            for angle in [-12.0, 10, -6, 0] {
                withAnimation(.spring(response: 0.18, dampingFraction: 0.5)) { sway = angle }
                try? await Task.sleep(for: .seconds(0.12))
            }
        }
    }

    /// Found: the gift goes away for good, and a player whose reminder is off is offered it once more at the
    /// next home return (Yasin 13 Dec: re-offer once, at the welcome Mot d'or).
    private func welcomeFound() {
        welcomeDone = true
        if !Reminders.isEnabled && !reoffered { reoffered = true; state.reminderPending = true }
    }
}

/// The gift on its own line, for a card without the week row (no account yet).
struct GoldGiftRow: View {
    let today: String
    var body: some View {
        GoldGiftWeek(today: today) { gift in
            if let gift, gift.ahead == nil {
                Button(action: gift.open) {
                    HStack(spacing: 14) {
                        gift.cell.frame(width: 52, height: 52)
                        gift.caption.scaledFont(13).foregroundStyle(Palette.secondary).multilineTextAlignment(.leading)
                        Spacer(minLength: 0)
                    }.padding(.top, 14)
                }.buttonStyle(PressStyle())
            }
        }
    }
}

/// 1.7.1 (Yasin 14 Dec, new Profil): the three rewards side by side (badge of the Mots du jour, Classique
/// collection, vowel colours), each a small tile with its gauge that opens the detail in a sheet.
/// Android: RewardTiles in ui/Progression.kt.
struct RewardTiles: View {
    @Environment(AppState.self) private var state
    @AppStorage(CNSNNTheme.vowelColorKey) private var chosen = VowelColor.gold.rawValue
    @State private var ladder = false
    @State private var collection = false
    @State private var colors = false
    var body: some View {
        let found = state.progress.dailyWins
        let level = DailyBadge.level(found: found)
        let next = DailyBadge.next(found: found)
        let have = CategoryCollection.found(state.progress)
        let stars = Category.choices.reduce(0) { sum, c in sum + CategoryCollection.stars(found: have[c] ?? 0, total: CategoryCollection.totals[c] ?? 0) }
        let maxStars = Category.choices.count * 3
        let done = state.defiCompleted
        let nextColor = VowelColor.next(done: done)
        let previous = VowelColor.allCases.last(where: { $0.defis <= done })?.defis ?? 0
        HStack(alignment: .top, spacing: 10) {
            tile(title: level == 0 ? "Badges" : DailyBadge.name(level),
                 detail: next.map { "\(DailyBadge.name($0.level)) " + ($0.need == 1 ? "au 1er mot du jour" : "à \($0.need) mots du jour") } ?? "Tous gagnés",
                 value: next.map { Double(found - $0.from) / Double(max(1, $0.need - $0.from)) } ?? 1,
                 id: "profile.badges", open: { ladder = true }) {
                DailyBadgeImage(level: max(level, 1), size: 40, locked: level == 0)
            }
            tile(title: "Collection", detail: "\(stars) étoile\(stars > 1 ? "s" : "") sur \(maxStars)",
                 value: Double(stars) / Double(max(1, maxStars)), id: "profile.collection", open: { collection = true }) {
                StarsRow(stars: min(3, Int((Double(stars) * 3 / Double(max(1, maxStars))).rounded(.up))), size: 13).frame(height: 40)
            }
            tile(title: "Couleurs",
                 detail: nextColor.map { c in let left = c.defis - done; return "\(c.title) dans \(left) défi\(left > 1 ? "s" : "")" } ?? "Toutes à vous",
                 value: nextColor.map { Double(done - previous) / Double(max(1, $0.defis - previous)) } ?? 1,
                 id: "profile.colors", open: { colors = true }) {
                HStack(spacing: 3) {
                    ForEach(VowelColor.allCases, id: \.self) { c in
                        Circle().fill(Palette.vowelColor(c).opacity(c.unlocked(done: done) ? 1 : 0.25))
                            .frame(width: 9, height: 9)
                            .overlay(Circle().stroke(Palette.foreground, lineWidth: c.rawValue == chosen ? 1.5 : 0))
                    }
                }.frame(height: 40)
            }
        }
        .sheet(isPresented: $ladder) {
            DailyBadgeLadderSheet().presentationDetents([.large]).presentationDragIndicator(.visible)
                .presentationBackground { NightSheetBackground() }
        }
        .sheet(isPresented: $collection) {
            ScrollView { CollectionSection().padding(.horizontal, 20).padding(.vertical, 24) }
                .scrollIndicators(.hidden).environment(\.colorScheme, .dark)
                .presentationDetents([.large]).presentationDragIndicator(.visible)
                .presentationBackground { NightSheetBackground() }
        }
        .sheet(isPresented: $colors) {
            VowelColorsView().environment(\.colorScheme, .dark)
                .presentationDetents([.medium, .large]).presentationDragIndicator(.visible)
                .presentationBackground { NightSheetBackground() }
        }
    }
    private func tile<Icon: View>(title: String, detail: String, value: Double, id: String, open: @escaping () -> Void, @ViewBuilder icon: () -> Icon) -> some View {
        Button { Haptics.selection(); open() } label: {
            VStack(alignment: .leading, spacing: 6) {
                icon()
                Text(title).scaledFont(14, .bold).foregroundStyle(Palette.foreground).lineLimit(1).minimumScaleFactor(0.75)
                Text(detail).scaledFont(11).foregroundStyle(Palette.secondary).lineLimit(2).minimumScaleFactor(0.85)
                    .multilineTextAlignment(.leading).fixedSize(horizontal: false, vertical: true)
                Spacer(minLength: 0)
                ProgressBar(value: min(1, max(0, value)), color: Palette.accent)
            }
            .padding(12).frame(maxWidth: .infinity, minHeight: 138, alignment: .topLeading)
            .glassPanel(radius: 20, padding: 0)
        }
        .buttonStyle(PressStyle(scale: 0.97))
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier(id)
    }
}

/// 1.7.2 (Yasin 27 Dec, mockup B "Les mots arrivent", notes/paliers-mots): the word milestone's sound
/// (App/Resources/milestone.m4a, Android res/raw/milestone.m4a; FluidR3, CC BY 3.0): a marimba note per wave of words
/// at `ticks`, a harp run, then timpani, horns and strings at `hit`, when the number bursts.
@MainActor enum MilestoneSound {
    private static var player: AVAudioPlayer?
    static let ticks: [Double] = (0..<14).map { 0.25 + 2.05 * pow(Double($0) / 13, 0.75) }
    static let hit = 2.5
    static let text = 3.05
    static func play() -> ContinuousClock.Instant {
        if player == nil, !RuntimeFlags.isTesting, let url = Bundle.main.url(forResource: "milestone", withExtension: "m4a") {
            try? AVAudioSession.sharedInstance().setCategory(.ambient, options: .mixWithOthers)
            player = try? AVAudioPlayer(contentsOf: url)
            player?.prepareToPlay()
        }
        guard let player else { return .now }
        let lead = 0.12
        player.currentTime = 0
        player.play(atTime: player.deviceCurrentTime + lead)
        return .now + .milliseconds(Int((lead + AVAudioSession.sharedInstance().outputLatency) * 1000))
    }
    static func stop() { player?.stop() }
}

/// 1.7.2 (Yasin 27 Dec, mockup B): a word milestone, every mode counted. The player's own words, in consonants, fly
/// to the middle on the sound's notes, the counter climbs with each arrival, then the number bursts in gold (ring,
/// sparks, vowel rain) and the 1.7.1 texts come. The badge keeps its coin and beam: here only the number shines.
/// Android: MilestoneReveal in ui/MilestoneReveal.kt, same timings.
struct MilestoneRevealView: View {
    let words: Int
    var close: () -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var start: Date?
    @State private var skipped = false
    /// The rain is over: the timeline stops redrawing.
    @State private var done = false
    private let flying: [Flying]
    private let sparks: [Spark]
    private let rain: [Drop]
    private let previous: Int

    /// Words shown when the player has fewer of their own (Sprint and Survie words are not kept).
    static let fallback = ["CHT", "LPN", "MSN", "PLG", "TRTR", "BLN", "FRMG", "CHVL", "PMM", "CRCDL", "STL", "JRDN", "SRS", "LVR", "BTX", "PPLN",
                           "MNTGN", "FLR", "NG", "VN", "TMT", "CHCLT", "RBR", "PSSN", "CLBR", "DRGN", "CRB", "SL", "PN", "BLLN", "GTX", "CRSSNT"]
    struct Flying { let text: String; let arrive: Double; let flight: Double; let angle: Double; let bend: Double; let turn: Double }
    struct Spark { let angle: Double; let speed: Double; let radius: Double; let gold: Bool; let letter: Int }
    struct Drop { let letter: Int; let x: Double; let delay: Double; let speed: Double; let turn: Double; let size: Double }
    private struct Seeded: RandomNumberGenerator {
        var state: UInt64
        mutating func next() -> UInt64 { state = state &* 6364136223846793005 &+ 1442695040888963407; return state }
    }

    init(words: Int, ownWords: [String], close: @escaping () -> Void) {
        self.words = words
        self.close = close
        previous = Progression.milestones.last { $0 < words } ?? 0
        var random = Seeded(state: UInt64(words) &+ 7)
        var pool: [String] = []
        for word in ownWords + Self.fallback where !pool.contains(word) { pool.append(word) }
        var list: [Flying] = []
        // 1 word on each of the first 4 notes, 2 on the next 4, then 3, then 4: 32 words, the last waves the densest.
        for (k, at) in MilestoneSound.ticks.enumerated() {
            for _ in 0..<(1 + k / 4) {
                list.append(Flying(text: pool[list.count % pool.count], arrive: at, flight: .random(in: 0.7...0.95, using: &random),
                                   angle: .random(in: 0...(2 * .pi), using: &random), bend: Bool.random(using: &random) ? 1.2 : -1.2,
                                   turn: .random(in: -0.3...0.3, using: &random)))
            }
        }
        flying = list
        sparks = (0..<46).map { i in
            Spark(angle: .random(in: 0...(2 * .pi), using: &random), speed: .random(in: 120...380, using: &random), radius: .random(in: 1.5...4, using: &random),
                  gold: Bool.random(using: &random), letter: Double.random(in: 0...1, using: &random) < 0.35 ? i % 6 : -1)
        }
        rain = (0..<44).map { i in
            Drop(letter: i % 5, x: .random(in: 0...1, using: &random), delay: .random(in: 0...0.7, using: &random), speed: .random(in: 0.55...1.05, using: &random),
                 turn: .random(in: -3...3, using: &random), size: .random(in: 0.6...1.4, using: &random))
        }
    }

    private func time(_ now: Date) -> Double {
        if reduceMotion || skipped { return MilestoneSound.text + 1 }
        guard let start else { return 0 }
        return max(0, now.timeIntervalSince(start))
    }
    private var numberSize: CGFloat { words >= 1000 ? 96 : 120 }
    private func count(arrived: Int) -> Int { previous + Int(Double(words - previous) * Double(arrived) * 0.98 / Double(flying.count)) }

    var body: some View {
        TimelineView(.animation(paused: done || reduceMotion || start == nil)) { timeline in
            let t = time(timeline.date)
            GeometryReader { geo in
                let h = geo.size.height
                ZStack(alignment: .top) {
                    Rectangle().fill(.ultraThinMaterial).overlay(Color(red: 0.03, green: 0.03, blue: 0.05).opacity(0.86))
                    Canvas { ctx, size in draw(&ctx, size: size, t: t) } symbols: { symbols }
                    texts.frame(width: geo.size.width).offset(y: h * 0.58).allowsHitTesting(t >= MilestoneSound.text)
                        .opacity(BadgeEase.out((t - MilestoneSound.text) / 0.5)).offset(y: 10 * (1 - BadgeEase.out((t - MilestoneSound.text) / 0.5)))
                }
                .contentShape(Rectangle())
                .onTapGesture { if t < MilestoneSound.text { skipped = true; MilestoneSound.stop() } }
            }
        }
        .ignoresSafeArea()
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("milestone.moment")
        .task { await run() }
    }

    @ViewBuilder private var symbols: some View {
        ForEach(Array(Set(flying.map(\.text))), id: \.self) { word in
            Text(word).font(.system(size: 20, weight: .black)).tracking(2).foregroundStyle(Palette.foreground).tag("w" + word)
            Text(word).font(.system(size: 20, weight: .black)).tracking(2).foregroundStyle(Palette.accent).tag("g" + word)
        }
        ForEach(0..<6, id: \.self) { i in
            Text(String(flying[i].text.prefix(1))).font(.system(size: 15, weight: .bold)).foregroundStyle(Palette.foreground).tag("l\(i)")
        }
        ForEach(Array("AEIOU".enumerated()), id: \.offset) { i, v in
            Text(String(v)).font(.custom("InstrumentSerif-Regular", fixedSize: 36)).foregroundStyle(Palette.accent).tag("v\(i)")
        }
    }

    private var texts: some View {
        VStack(spacing: 6) {
            Text("\(Format.number(words)) mots trouvés").scaledFont(26, .heavy).foregroundStyle(Palette.foreground).multilineTextAlignment(.center)
            Text(Progression.nextMilestone(words: words).map { "Prochain palier : \(Format.number($0)) mots" } ?? "Le dernier palier !")
                .scaledFont(14).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
            Button { Haptics.selection(); close() } label: { Text("Continuer") }
                .buttonStyle(PrimaryPillStyle(height: 50)).frame(width: 240).padding(.top, 8)
                .accessibilityIdentifier("moment.close")
        }
        .padding(.horizontal, 24)
    }

    private func draw(_ ctx: inout GraphicsContext, size: CGSize, t: Double) {
        let u = t - MilestoneSound.hit
        let center = CGPoint(x: size.width / 2, y: size.height * 0.4)
        let reach = max(size.width, size.height) * 0.62
        // 1. The words fly in on a curve, shrink and turn gold as they land; each arrival moves the counter.
        var arrived = 0
        for w in flying {
            let k = (t - (w.arrive - w.flight)) / w.flight
            if k >= 1 { arrived += 1; continue }
            if k < 0 { continue }
            let e = k * k * (3 - 2 * k), a = 1 - e
            let from = CGPoint(x: center.x + cos(w.angle) * reach * 0.75, y: center.y + sin(w.angle) * reach)
            let bend = CGPoint(x: center.x + cos(w.angle + w.bend) * size.width * 0.35, y: center.y + sin(w.angle + w.bend) * size.height * 0.25)
            let x = a * a * from.x + 2 * a * e * bend.x + e * e * center.x
            let y = a * a * from.y + 2 * a * e * bend.y + e * e * center.y
            guard let symbol = ctx.resolveSymbol(id: (k > 0.6 ? "g" : "w") + w.text) else { continue }
            var inner = ctx
            inner.opacity = min(1, k * 5) * (k > 0.85 ? (1 - k) / 0.15 : 1)
            inner.translateBy(x: x, y: y)
            inner.rotate(by: .radians(w.turn * (1 - e)))
            inner.scaleBy(x: 1.15 - 0.7 * e, y: 1.15 - 0.7 * e)
            inner.draw(symbol, at: .zero)
        }
        let pulse = MilestoneSound.ticks.map { at -> Double in let x = (t - at) / 0.2; return x >= 0 && x <= 1 ? 1 - x : 0 }.max() ?? 0
        if u < 0 { glow(&ctx, at: center, radius: 90 + pulse * 40 + Double(arrived) * 1.2, alpha: 0.08 + pulse * 0.25) }
        // 2. The burst on the hit: light, ring, sparks (some are the words' first letters), vowels raining.
        if u > 0 { burst(&ctx, size: size, center: center, u: u) }
        // 3. The number: white and growing while it counts, gold with a bounce from the hit.
        let value = u < 0 ? count(arrived: arrived) : words
        let grow = u < 0 ? 0.55 + 0.3 * Double(arrived) / Double(flying.count) + pulse * 0.06 : 1 + 0.3 * exp(-u * 7) * cos(u * 16)
        let number = Text(Format.number(value)).font(.custom("InstrumentSerif-Regular", fixedSize: numberSize))
            .foregroundStyle(u < 0 ? AnyShapeStyle(Palette.foreground) : AnyShapeStyle(LinearGradient(colors: [Palette.accentTop, Palette.accentBottom], startPoint: .top, endPoint: .bottom)))
        var inner = ctx
        inner.opacity = min(1, t / 0.2)
        inner.translateBy(x: center.x, y: center.y)
        inner.scaleBy(x: grow, y: grow)
        inner.draw(inner.resolve(number), at: .zero)
    }

    private func glow(_ ctx: inout GraphicsContext, at p: CGPoint, radius: Double, alpha: Double) {
        guard alpha > 0, radius > 0 else { return }
        let rect = CGRect(x: p.x - radius, y: p.y - radius, width: radius * 2, height: radius * 2)
        ctx.fill(Path(ellipseIn: rect), with: .radialGradient(Gradient(colors: [Palette.accent.opacity(min(1, alpha)), Palette.accent.opacity(0)]),
                                                              center: p, startRadius: 0, endRadius: radius))
    }

    private func burst(_ ctx: inout GraphicsContext, size: CGSize, center: CGPoint, u: Double) {
        if u < 0.5 { glow(&ctx, at: center, radius: size.width * 0.6, alpha: 0.45 * (1 - u / 0.5)) }
        if u < 1.1 {
            let k = u / 1.1, r = 40 + u * size.width * 0.55
            ctx.stroke(Path(ellipseIn: CGRect(x: center.x - r, y: center.y - r, width: r * 2, height: r * 2)),
                       with: .color(Palette.accentTop.opacity(0.9 * (1 - k))), lineWidth: 3 * (1 - k) + 0.5)
        }
        let k = u / 1.3
        if k >= 0, k <= 1 {
            for s in sparks {
                let d = s.speed * (1 - pow(1 - k, 3))
                let p = CGPoint(x: center.x + cos(s.angle) * d, y: center.y + sin(s.angle) * d + 60 * k * k)
                var inner = ctx
                inner.opacity = 1 - k
                if s.letter >= 0, let letter = ctx.resolveSymbol(id: "l\(s.letter)") {
                    inner.draw(letter, at: p)
                } else {
                    inner.fill(Path(ellipseIn: CGRect(x: p.x - s.radius, y: p.y - s.radius, width: s.radius * 2, height: s.radius * 2)),
                               with: .color(s.gold ? Palette.accent : Palette.foreground))
                }
            }
        }
        for r in rain {
            let f = u - r.delay
            guard f > 0 else { continue }
            let y = -30 + f * r.speed * size.height
            guard y < size.height + 30, let vowel = ctx.resolveSymbol(id: "v\(r.letter)") else { continue }
            var inner = ctx
            inner.opacity = min(1, f * 4) * (y > size.height * 0.8 ? max(0, 1 - (y - size.height * 0.8) / (size.height * 0.2)) : 1)
            inner.translateBy(x: r.x * size.width, y: y)
            inner.rotate(by: .radians(r.turn * f))
            inner.scaleBy(x: r.size, y: r.size)
            inner.draw(vowel, at: .zero)
        }
    }

    private func run() async {
        guard !reduceMotion else { Haptics.success(); return }
        let begin = MilestoneSound.play()
        let lead = ContinuousClock.now.duration(to: begin)
        start = Date().addingTimeInterval(Double(lead.components.seconds) + Double(lead.components.attoseconds) / 1e18)
        try? await ContinuousClock().sleep(until: begin + .milliseconds(Int(MilestoneSound.hit * 1000)))
        if !skipped { Haptics.success() }
        try? await ContinuousClock().sleep(until: begin + .milliseconds(Int((MilestoneSound.hit + 4.5) * 1000)))
        done = true
    }
}
