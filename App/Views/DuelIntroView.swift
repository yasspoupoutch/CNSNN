import SwiftUI
import CNSNNCore

/// An opponent was found (Yasin's choice of 24 Dec, "La ligne se brise"): a line of gold light opens across the page,
/// snaps into a lightning, and both names spring out of it, the opponent's upwards, the player's downwards. They stay
/// there while the 3-2-1 plays in the middle. The app's own background, letters and gold: nothing else.
/// The twin of Android's DuelIntro.kt (same numbers).
struct DuelArrivalView<Emotes: View>: View {
    @Environment(AppState.self) private var state
    @Environment(\.accessibilityReduceMotion) private var still
    @Environment(\.dynamicTypeSize) private var typeSize
    var mine: LiveDuel.Side
    var other: LiveDuel.Side
    /// The seconds left.
    var number: Int
    var rule: String
    /// With the line and its lightning (false: everything is in place at once, for a player who comes back late).
    var plays: Bool
    var myEmote: DuelEmote?
    var theirEmote: DuelEmote?
    @ViewBuilder var emotes: Emotes

    /// Kept from the first picture: when it began, and whether the lightning plays.
    @State private var start = Date()
    @State private var arrives: Bool?
    /// When the number last changed: the lightning answers each second.
    @State private var countedAt = -9.0

    var body: some View {
        let theirName = DuelName(text: other.name), myName = DuelName(text: "Vous")
        return TimelineView(.animation(minimumInterval: nil, paused: still)) { timeline in
            let at = DuelMoment(t: time(timeline.date), countedAt: countedAt, still: still)
            VStack(spacing: 0) {
                GeometryReader { room in
                    // Drawn for a page 402 wide with 530 between the title and the rule; everything follows the room there is.
                    page(at, unit: min(room.size.height / 530, room.size.width / 402, 1.35), size: room.size, theirName, myName)
                        .frame(width: room.size.width, height: room.size.height)
                }
                bottom(at)
            }
        }
        // Under the title.
        .padding(.top, 52)
        .accessibilityElement(children: .contain).accessibilityIdentifier("duelIntro")
        .onChange(of: arrives == true ? min(number, 3) : number) { _, _ in countedAt = time(Date()) }
        .task {
            arrives = plays; start = Date()
            if !plays || still { return }
            try? await Task.sleep(for: .seconds(DuelMoment.snapAt))
            if !Task.isCancelled { Haptics.burst(); DuelSound.strike() }
        }
    }

    private func time(_ date: Date) -> Double {
        let since = max(0, date.timeIntervalSince(start))
        return still ? DuelMoment.seconds : (arrives ?? plays) ? since : DuelMoment.seconds + since
    }

    private func page(_ at: DuelMoment, unit: CGFloat, size: CGSize, _ theirName: DuelName, _ myName: DuelName) -> some View {
        let part = DuelMoment.part, mix = DuelMoment.mix
        // It opens on the 3, never on what is left of a 4.
        let shown = (arrives ?? plays) && !still ? min(number, 3) : number
        let since = still ? 9 : at.t - max(countedAt, DuelMoment.count)
        return ZStack {
            Canvas { context, area in DuelLine(size: area, unit: Double(unit), at: at).draw(context) }
                .frame(width: size.width, height: size.height + 160 * unit).allowsHitTesting(false).accessibilityHidden(true)
            name(theirName, up: true, at, unit: unit, size: size, hidden: theirEmote != nil)
            name(myName, up: false, at, unit: unit, size: size, hidden: myEmote != nil)
            line(other, up: true, at, unit: unit, hidden: theirEmote != nil)
            line(mine, up: false, at, unit: unit, hidden: myEmote != nil)
            Text("\(shown)").font(Typo.serifFixed(unit * 185)).foregroundStyle(.white)
                .scaleEffect(mix(1.28, 1, DuelMoment.out(part(since, 0, 0.24)))).opacity(at.t < DuelMoment.count ? 0 : part(since, 0, 0.12))
            sticker(theirEmote, from: other, up: true, unit: unit)
            sticker(myEmote, from: mine, up: false, unit: unit)
        }
    }

    /// A player's name, as big as the page lets it: a long pseudo is smaller, never cut. It comes out from behind the lightning.
    private func name(_ name: DuelName, up: Bool, _ at: DuelMoment, unit: CGFloat, size: CGSize, hidden: Bool) -> some View {
        let part = DuelMoment.part, mix = DuelMoment.mix
        let fit = 100 * (size.width - 44) / name.width
        let big = min(104 * unit, fit), small = min(73 * unit, fit)
        let lag = up ? 0 : 0.05, k = DuelMoment.out(part(at.t, DuelMoment.snapAt + 0.01 + lag, 0.86 + lag))
        // A smaller name stands a little further from the lightning, which rises towards the edges.
        let rest = Double(137 * unit + (104 * unit - big) * 0.35), u = Double(unit)
        let away = mix(rest - 92 * u * (1 - k), max(163 * u, rest), at.apart)
        return Text(name.text).font(Typo.serifFixed(big)).foregroundStyle(Palette.foreground).lineLimit(1).fixedSize()
            .scaleEffect(mix(1, Double(small / big), at.apart)).offset(y: up ? -away : away)
            .opacity(part(at.t, DuelMoment.snapAt + 0.01 + lag, DuelMoment.snapAt + 0.11 + lag))
            .opacity(hidden ? 0 : 1).animation(.easeOut(duration: 0.2), value: hidden)
            .frame(width: size.width, height: size.height).clipShape(DuelHalf(up: up, unit: unit))
    }

    /// The avatar, the Éclairs and the badge, beyond the name.
    private func line(_ side: LiveDuel.Side, up: Bool, _ at: DuelMoment, unit: CGFloat, hidden: Bool) -> some View {
        let part = DuelMoment.part, lag = up ? 0 : 0.08
        let away = (DuelMoment.mix(228, 240, at.apart) - 20 * (1 - DuelMoment.out(part(at.t, 0.72 + lag, 1.05 + lag)))) * Double(unit)
        return HStack(spacing: 12) {
            AvatarView(name: side.name, colorIndex: state.avatar(of: side.uid), size: max(40 * unit, 30), sign: state.sign(of: side.uid))
            if let bolts = side.bolts { BoltText(DuelText.bolts(bolts), max(19 * unit, 16), .bold).foregroundStyle(Palette.foreground) }
            if let badge = state.champions?.badge(side.uid) { BadgeMark(badge: badge.badge, sparkle: badge.sparkle, size: 22) }
        }
        .accessibilityElement(children: .combine)
        .offset(y: up ? -away : away).opacity(part(at.t, 0.72 + lag, 0.95 + lag))
        .opacity(hidden ? 0 : 1).animation(.easeOut(duration: 0.2), value: hidden)
    }

    /// An emote sent during the countdown: Yoyo takes the player's place while it plays.
    private func sticker(_ emote: DuelEmote?, from side: LiveDuel.Side, up: Bool, unit: CGFloat) -> some View {
        ZStack {
            if let emote {
                EmoteMovie(emote: emote).id(emote.id)
                    .accessibilityElement(children: .ignore).accessibilityLabel("\(side.name) : \(emote.label)").accessibilityIdentifier("emoteBubble")
                    .transition(still ? .opacity : .asymmetric(insertion: .scale(scale: 0.4).combined(with: .opacity), removal: .opacity))
            }
        }
        .frame(width: 132 * unit, height: 132 * unit).allowsHitTesting(false)
        .animation(still ? .easeOut(duration: 0.2) : .spring(response: 0.34, dampingFraction: 0.58), value: emote)
        .offset(y: (up ? -196 : 196) * unit)
    }

    private func bottom(_ at: DuelMoment) -> some View {
        let k = DuelMoment.out(DuelMoment.part(at.t, 1.5, DuelMoment.seconds)), tall = typeSize < .xLarge
        return VStack(spacing: tall ? 14 : 8) {
            Text(rule).scaledFont(14).foregroundStyle(Palette.foreground.opacity(0.78)).multilineTextAlignment(.center)
            emotes.allowsHitTesting(at.t >= DuelMoment.seconds)
        }
        .padding(.horizontal, 16).padding(.top, 4).padding(.bottom, tall ? 14 : 8)
        .opacity(k).offset(y: 16 * (1 - k))
    }
}

/// A name and how wide it is in the game's letters at size 100, measured once.
private struct DuelName {
    let text: String
    let width: CGFloat
    init(text: String) {
        self.text = text
        let font = UIFont(name: "InstrumentSerif-Regular", size: 100) ?? .systemFont(ofSize: 100)
        width = max(1, (text as NSString).size(withAttributes: [.font: font]).width)
    }
}

/// What moves, at the time `t`.
struct DuelMoment {
    /// Before the 3-2-1; shorter than the first two of the five seconds before the duel starts.
    static let seconds = 2.0
    /// When the line snaps.
    static let snapAt = 0.46
    /// When the first number shows.
    static let count = 1.9

    let t: Double
    let still: Bool
    /// Since the line snapped.
    let since: Double
    /// From the arrival to the countdown: the names shrink a little and make room for the number.
    let apart: Double
    /// 1 when a number has just come, then fades.
    let beat: Double
    /// 0: a straight line; 1: the lightning. It leans back first, goes too far, then settles.
    let snap: Double

    init(t: Double, countedAt: Double, still: Bool) {
        self.t = t; self.still = still
        since = t - Self.snapAt
        apart = Self.inOut(Self.part(t, 1.6, Self.seconds))
        beat = still || t < Self.count ? 0 : exp(-5 * (t - max(countedAt, Self.count)))
        snap = since < 0 ? -0.05 * Self.part(t, 0.38, Self.snapAt) : 1 + 0.55 * exp(-9 * since) * cos(34 * since) - exp(-40 * since)
    }

    /// 0 before `from`, 1 after `to`.
    static func part(_ t: Double, _ from: Double, _ to: Double) -> Double { min(max((t - from) / (to - from), 0), 1) }
    static func out(_ x: Double) -> Double { 1 - pow(1 - x, 3) }
    static func inOut(_ x: Double) -> Double { x < 0.5 ? 4 * x * x * x : 1 - pow(2 - 2 * x, 3) / 2 }
    static func mix(_ a: Double, _ b: Double, _ k: Double) -> Double { a + (b - a) * k }
}

/// One picture of the line and its lightning.
private struct DuelLine {
    let size: CGSize
    let unit: Double
    let at: DuelMoment

    /// The four corners, from the right edge to the left one. `open`: how much of it is lit; `snap`: straight (0) or broken (1).
    static func corners(_ size: CGSize, unit: Double, open: Double = 1, snap: Double = 1, shiver: Double = 0) -> [CGPoint] {
        let middle = CGPoint(x: Double(size.width) / 2, y: Double(size.height) / 2), side = max(Double(size.width) / 2, 201 * unit) + 28 * unit
        func point(_ line: Double, _ x: Double, _ y: Double, _ moved: Double = 0) -> CGPoint {
            CGPoint(x: Double(middle.x) + DuelMoment.mix(line, x, snap) * open, y: Double(middle.y) + (y * snap + moved) * unit)
        }
        return [point(side, side, -134), point(34 * unit, -51 * unit, 8, shiver), point(-34 * unit, 61 * unit, -8, -shiver), point(-side, -side, 139)]
    }

    func draw(_ context: GraphicsContext) {
        let part = DuelMoment.part, open = DuelMoment.out(part(at.t, 0.06, 0.36)), since = at.since
        if open <= 0 { return }
        let middle = CGPoint(x: Double(size.width) / 2, y: Double(size.height) / 2)
        // The light it throws, wide and flat.
        let glow = (since < 0 ? 1 : 1.1 + 0.5 * exp(-5 * since) + 0.2 * at.beat) * 261 * unit
        let lit = since < 0 ? open * 0.7 : max(0.35 + 0.65 * exp(-2.6 * since), 0.35 + 0.5 * at.beat)
        var flat = context
        flat.opacity = min(lit, 1)
        flat.translateBy(x: middle.x, y: middle.y)
        flat.scaleBy(x: 1, y: 0.307)
        flat.fill(Path(ellipseIn: CGRect(x: -glow, y: -glow, width: 2 * glow, height: 2 * glow)),
                  with: .radialGradient(Gradient(colors: [Palette.accent.opacity(0.30), Palette.accent.opacity(0)]), center: .zero, startRadius: 0, endRadius: glow))

        let shiver = since < 0 || at.still ? 0 : (5 * exp(-6 * since) + 2.5 * at.beat) * sin(at.t * 90)
        var line = Path()
        line.addLines(Self.corners(size, unit: unit, open: open, snap: at.snap, shiver: shiver))
        let edge = Palette.accent.opacity(0.25)
        let gold = Gradient(stops: [.init(color: edge, location: 0), .init(color: Palette.accent, location: 0.3), .init(color: Color(red: 1, green: 0.957, blue: 0.847), location: 0.5),
                                    .init(color: Palette.accent, location: 0.7), .init(color: edge, location: 1)])
        let power = since < 0 ? 0.9 : DuelMoment.mix(1, 0.7 + 0.3 * at.beat, at.apart)
        for (width, alpha) in [(24.0, 0.10), (10.0, 0.24), (2.8, 1.0)] {
            var stroke = context
            stroke.opacity = alpha * power
            stroke.stroke(line, with: .linearGradient(gold, startPoint: .zero, endPoint: CGPoint(x: size.width, y: 0)), style: StrokeStyle(lineWidth: width * unit, lineJoin: .miter, miterLimit: 12))
        }

        // Quieter behind the number.
        if at.apart > 0 {
            let night = Color(red: 0.027, green: 0.031, blue: 0.055), radius = 114 * unit
            var shade = context
            shade.opacity = 0.5 * at.apart
            shade.fill(Path(ellipseIn: CGRect(x: Double(middle.x) - radius, y: Double(middle.y) - radius, width: 2 * radius, height: 2 * radius)),
                       with: .radialGradient(Gradient(stops: [.init(color: night, location: 0), .init(color: night, location: 0.5), .init(color: night.opacity(0), location: 1)]),
                                             center: middle, startRadius: 0, endRadius: radius))
        }
        if !at.still { dust(context, since) }
    }

    /// Specks of gold along the lightning, when it snaps.
    private func dust(_ context: GraphicsContext, _ since: Double) {
        for i in 0..<16 {
            let k = since - Double(i % 3) * 0.02
            if k < 0 || k > 0.9 { continue }
            let along = (Double(i) + 0.5) / 16, angle = Double(i) * 2.4 + 0.6
            let far = Double(70 + i * 37 % 80) * (1 - exp(-4 * k)) * unit, radius = 2.5 * unit * (1 - 0.6 * k / 0.9)
            let x = Double(size.width) * (1 - along) + cos(angle) * far
            let y = Double(size.height) / 2 + (-120 + 245 * along) * unit + sin(angle) * far * 0.75 + 60 * k * k * unit
            context.fill(Path(ellipseIn: CGRect(x: x - radius, y: y - radius, width: 2 * radius, height: 2 * radius)), with: .color(Color(red: 1, green: 0.875, blue: 0.612).opacity(1 - k / 0.9)))
        }
    }
}

/// What is on one side of the lightning only: a name comes out from behind it.
private struct DuelHalf: Shape {
    var up: Bool
    var unit: CGFloat
    func path(in rect: CGRect) -> Path {
        let edge = DuelLine.corners(rect.size, unit: Double(unit)), far = up ? -2 * rect.height : 3 * rect.height
        var path = Path()
        path.addLines(edge + [CGPoint(x: edge[3].x, y: far), CGPoint(x: edge[0].x, y: far)])
        path.closeSubpath()
        return path
    }
}
