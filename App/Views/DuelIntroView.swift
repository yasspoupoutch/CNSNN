import SwiftUI
import CNSNNCore

/// An opponent was found: both halves of the screen slam together, the lightning strikes between them, the opponent
/// lands at the top, the player at the bottom; they stay there while the 3-2-1 plays in the middle.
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
    /// With the lightning's arrival (false: everything is in place at once, for a player who comes back late).
    var plays: Bool
    var myEmote: DuelEmote?
    var theirEmote: DuelEmote?
    var done: () -> Void
    @ViewBuilder var emotes: Emotes

    /// Kept from the first picture: when it began, and whether the lightning plays.
    @State private var start = Date()
    @State private var arrives: Bool?
    /// When the number last changed: the lightning answers each second.
    @State private var beatAt = -9.0
    /// The room between both players.
    @State private var zone = CGRect.zero

    var body: some View {
        GeometryReader { geo in
            let full = Double(geo.size.height + geo.safeAreaInsets.top + geo.safeAreaInsets.bottom)
            let tall = full >= (typeSize >= .xLarge ? 805 : 700)
            TimelineView(.animation(minimumInterval: nil, paused: still)) { timeline in
                let t = time(timeline.date)
                page(t, tall: tall).background(alignment: .topLeading) {
                    // The whole screen, under the status bar too.
                    Canvas { context, size in
                        let middle = zone.height > 0 ? Double(geo.safeAreaInsets.top + zone.midY) : full * 0.48
                        DuelStrike(size: size, middle: middle, room: zone.height > 0 ? Double(zone.height) : full * 0.32, t: t, beatAt: beatAt, still: still)
                            .draw(context, top: .of(state.avatar(of: other.uid)), bottom: .of(state.avatar(of: mine.uid)))
                    }
                    .frame(width: geo.size.width + geo.safeAreaInsets.leading + geo.safeAreaInsets.trailing, height: CGFloat(full))
                    .offset(x: -geo.safeAreaInsets.leading, y: -geo.safeAreaInsets.top)
                    .allowsHitTesting(false).accessibilityHidden(true)
                }
            }
        }
        .coordinateSpace(name: "duelArrival")
        .accessibilityElement(children: .contain).accessibilityIdentifier("duelIntro")
        .onChange(of: arrives == true ? min(number, 3) : number) { _, _ in
            let now = time(Date())
            if now > 1 { beatAt = now }
        }
        .task {
            arrives = plays; start = Date()
            if !plays || still { done(); return }
            try? await Task.sleep(for: .seconds(DuelStrike.at))
            if Task.isCancelled { return }
            Haptics.burst(); DuelSound.strike()
            try? await Task.sleep(for: .seconds(DuelStrike.seconds - DuelStrike.at))
            if !Task.isCancelled { done() }
        }
    }

    private func time(_ date: Date) -> Double {
        let since = max(0, date.timeIntervalSince(start))
        return still ? DuelStrike.seconds : (arrives ?? plays) ? since : DuelStrike.seconds + since
    }

    private func page(_ t: Double, tall: Bool) -> some View {
        let part = DuelStrike.part, back = DuelStrike.back
        let theirs = back(part(t, 0.34, 0.72)), ours = back(part(t, 0.40, 0.78))
        let seen = part(t, 1.9, 2.1), beat = still ? 0 : pow(1 - part(t, beatAt, beatAt + 0.3), 2)
        // It opens on the 3, never on what is left of a 4.
        let shown = (arrives ?? plays) && !still && t < DuelStrike.seconds ? min(number, 3) : number
        return VStack(spacing: 0) {
            player(other, name: other.name, tall: tall, emote: theirEmote).padding(.top, tall ? 58 : 50)
                .offset(y: -(1 - theirs) * 260).opacity(part(t, 0.34, 0.44))
            Text("\(shown)").font(.system(size: tall ? 128 : 96, weight: .black)).monospacedDigit().foregroundStyle(.white)
                .shadow(color: .black.opacity(0.6), radius: 15, y: 3)
                .scaleEffect((0.6 + 0.4 * back(seen)) * (1 + 0.16 * beat)).opacity(seen)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background {
                    GeometryReader { box in
                        let frame = box.frame(in: .named("duelArrival"))
                        Color.clear.onAppear { zone = frame }.onChange(of: frame) { _, new in zone = new }
                    }
                }
            player(mine, name: "Vous", tall: tall, emote: myEmote)
                .offset(y: (1 - ours) * 260).opacity(part(t, 0.40, 0.50))
            VStack(spacing: tall ? 14 : 8) {
                Text(rule).scaledFont(tall ? 14 : 12).foregroundStyle(.white.opacity(0.78)).multilineTextAlignment(.center)
                emotes.allowsHitTesting(t >= DuelStrike.seconds)
            }
            .padding(.top, tall ? 18 : 10).padding(.bottom, tall ? 14 : 8).opacity(part(t, 1.95, DuelStrike.seconds))
        }
        .padding(.horizontal, 16)
    }

    /// The face, the name and the Éclairs: one under the other, or side by side on a short iPhone.
    private func player(_ side: LiveDuel.Side, name: String, tall: Bool, emote: DuelEmote?) -> some View {
        let layout = tall ? AnyLayout(VStackLayout(spacing: 8)) : AnyLayout(HStackLayout(spacing: 0))
        return layout {
            DuelFace(side: side, name: "", size: tall ? 100 : 66, emote: emote)
            VStack(alignment: tall ? .center : .leading, spacing: 0) {
                // One line whatever the pseudo: smaller when it is long.
                Text(name).font(.system(size: tall ? 27 : 23, weight: .black)).lineLimit(1).minimumScaleFactor(0.48).foregroundStyle(.white)
                HStack(spacing: 6) {
                    if let bolts = side.bolts { BoltText(DuelText.bolts(bolts), 18, .bold).foregroundStyle(.white) }
                    if let badge = state.champions?.badge(side.uid) { BadgeMark(badge: badge.badge, sparkle: badge.sparkle, size: 22) }
                }
            }
        }
        .accessibilityElement(children: .combine)
    }
}

/// A player's side: a frank colour at the edge, deep near the lightning. A gold avatar gets an orange side, or the
/// gold lightning would be lost on it.
struct DuelSideColors {
    var edge: DuelTone
    var deep: DuelTone
    private static let all = [
        DuelSideColors(edge: DuelTone(0.910, 0.384, 0.173), deep: DuelTone(0.310, 0.078, 0.141)), DuelSideColors(edge: DuelTone(0.090, 0.663, 0.549), deep: DuelTone(0.024, 0.180, 0.220)),
        DuelSideColors(edge: DuelTone(0.478, 0.361, 1.0), deep: DuelTone(0.129, 0.075, 0.361)), DuelSideColors(edge: DuelTone(0.886, 0.278, 0.561), deep: DuelTone(0.271, 0.063, 0.259)),
        DuelSideColors(edge: DuelTone(0.173, 0.549, 0.910), deep: DuelTone(0.043, 0.153, 0.361)),
    ]
    static func of(_ avatar: Int) -> DuelSideColors { all[((avatar % all.count) + all.count) % all.count] }
}

/// A colour that can be mixed with another.
struct DuelTone {
    var red: Double, green: Double, blue: Double
    init(_ red: Double, _ green: Double, _ blue: Double) { self.red = red; self.green = green; self.blue = blue }
    func mixed(_ other: DuelTone, _ k: Double) -> DuelTone { DuelTone(red + (other.red - red) * k, green + (other.green - green) * k, blue + (other.blue - blue) * k) }
    var color: Color { Color(red: red, green: green, blue: blue) }
    static let night = DuelTone(0.047, 0.043, 0.102), white = DuelTone(1, 1, 1), cream = DuelTone(1, 0.914, 0.659), dark = DuelTone(0.478, 0.290, 0.071)
    /// `Palette.accent` and `Palette.accentBottom`.
    static let gold = DuelTone(1.0, 0.777, 0.355), goldBottom = DuelTone(0.963, 0.721, 0.303)
}

/// One picture of the lightning across the screen, from the right edge down to the left one, between both players.
struct DuelStrike {
    /// Before the 3-2-1; shorter than the first two of the five seconds before the duel starts.
    static let seconds = 2.25
    /// When it strikes.
    static let at = 0.22

    private let size: CGSize
    private let middle: Double
    private let t: Double
    private let beatAt: Double
    private let still: Bool
    private let shake: CGPoint
    private let center: CGPoint
    /// Half of what it covers: past both edges, and beside the players.
    private let half: CGPoint
    private let high: Double
    private let turn: Double
    /// The drawing's own frame is this wide for a height of 1, and its axis leans this much.
    private static let wide = 0.348
    private static let lean = atan2(0.8625 * wide, 1)

    init(size: CGSize, middle: Double, room: Double, t: Double, beatAt: Double, still: Bool) {
        self.size = size; self.middle = middle; self.t = t; self.beatAt = beatAt; self.still = still
        let shaking = still || t < Self.at ? 0 : pow(1 - Self.part(t, Self.at, Self.at + 0.45), 2) * 9
        shake = CGPoint(x: sin(t * 95) * shaking, y: cos(t * 81) * shaking)
        let w = Double(size.width)
        center = CGPoint(x: w / 2, y: middle)
        half = CGPoint(x: w * 0.56, y: room * 0.5 + w * 0.20)
        high = 2 * hypot(w * 0.56, room * 0.5 + w * 0.20) * cos(Self.lean)
        turn = atan2(w * 0.56, room * 0.5 + w * 0.20) - Self.lean
    }

    func draw(_ context: GraphicsContext, top: DuelSideColors, bottom: DuelSideColors) {
        let h = Double(size.height), part = Self.part
        let rest = part(t, 1.85, Self.seconds), beat = still ? 0 : 1 - part(t, beatAt, beatAt + 0.45)
        let slide = (1 - Self.out(part(t, 0, Self.at))) * h * 0.62
        side(context, top, up: true, slide: -slide, dim: rest)
        side(context, bottom, up: false, slide: slide, dim: rest)
        let power = 1 - 0.62 * rest + 0.42 * rest * beat
        lightning(context, reach: part(t, Self.at - 0.02, Self.at + 0.11), white: 1 - part(t, 0.30, 0.62), power: power,
                  glow: still ? 0.8 : 0.8 + 0.2 * sin(t * 23) + 0.5 * beat * rest)
        if !still { crackle(context); sparks(context) }
        if t > Self.at && t < 0.5 { context.fill(Path(CGRect(origin: .zero, size: size)), with: .color(.white.opacity(0.6 * (1 - part(t, Self.at, 0.5))))) }
    }

    /// A point of the drawing's own frame, on the screen.
    private func place(_ x: Double, _ y: Double) -> CGPoint {
        let dx = (x - 0.43125) * high * Self.wide, dy = (y - 0.5) * high
        return CGPoint(x: center.x + dx * cos(turn) - dy * sin(turn) + shake.x, y: center.y + dx * sin(turn) + dy * cos(turn) + shake.y)
    }
    private func path(_ points: [(Double, Double)]) -> Path {
        var path = Path()
        for (index, point) in points.enumerated() { if index == 0 { path.move(to: place(point.0, point.1)) } else { path.addLine(to: place(point.0, point.1)) } }
        path.closeSubpath()
        return path
    }
    private var tip: CGPoint { CGPoint(x: center.x - half.x, y: center.y + half.y) }
    private var from: CGPoint { CGPoint(x: center.x + half.x, y: center.y - half.y) }
    private func along(_ k: Double) -> CGPoint { CGPoint(x: from.x + (tip.x - from.x) * k, y: from.y + (tip.y - from.y) * k) }

    /// One player's half, down the middle of the lightning; its ends and the outside are far away.
    private func side(_ base: GraphicsContext, _ colors: DuelSideColors, up: Bool, slide: Double, dim: Double) {
        var context = base
        context.translateBy(x: 0, y: slide)
        let far = up ? -6.0 : 7.0
        let edge = colors.edge.mixed(.night, 0.22 * dim), deep = colors.deep.mixed(.night, 0.40 * dim)
        context.fill(path([(far, -2), (3, -2), (0.8625, -0.019), (0.31875, 0.5118), (0.6, 0.4811), (0, 1.019), (-2.1, 3), (far, 3)]),
                     with: .linearGradient(Gradient(colors: [edge.color, deep.color]), startPoint: CGPoint(x: 0, y: up ? 0 : size.height), endPoint: CGPoint(x: 0, y: middle)))
    }

    private func lightning(_ base: GraphicsContext, reach: Double, white: Double, power: Double, glow: Double) {
        if reach <= 0 { return }
        let bolt = path(BoltShape.corners(in: CGRect(x: 0, y: 0, width: 1, height: 1)).map { (Double($0.x), Double($0.y)) })
        var context = base
        let tall = Double(tip.y - from.y) + 120
        context.clip(to: Path(CGRect(x: -Double(size.width), y: Double(from.y) - 60, width: 3 * Double(size.width), height: tall * reach)))
        for ring in 1...9 { context.stroke(bolt, with: .color(Palette.accent.opacity(0.055 * glow * power)), style: StrokeStyle(lineWidth: Double(ring) * 8, lineJoin: .round)) }
        // Quieter behind the 3-2-1: a deeper gold, never grey.
        let golds = [DuelTone.cream, .gold, .goldBottom].map { DuelTone.dark.mixed($0, power).mixed(.white, white).color }
        context.fill(bolt, with: .linearGradient(Gradient(colors: golds), startPoint: from, endPoint: tip))
        context.stroke(bolt, with: .color(.white.opacity(0.85 * (0.35 + 0.65 * power))), style: StrokeStyle(lineWidth: 3, lineJoin: .round))
    }

    /// Thin arcs that run out of the lightning, in short bursts, then at each second.
    private func crackle(_ context: GraphicsContext) {
        var power = 0.0
        for burst in [Self.at + 0.10, 0.62, 1.02, 1.36, 1.70] where t >= burst { power = max(power, 1 - Self.part(t, burst, burst + 0.26)) }
        if t >= beatAt { power = max(power, 0.75 * (1 - Self.part(t, beatAt, beatAt + 0.26))) }
        if power <= 0 { return }
        var random = Dice(Int(t / 0.06))
        for n in 0..<6 {
            var point = along(0.10 + 0.80 * random.next())
            let out = n % 2 == 0 ? -1.0 : 1.0
            var arc = Path()
            arc.move(to: point)
            for _ in 0..<5 {
                point.x += (out * 0.6 + random.next() - 0.5) * 22
                point.y += (out * 0.7 + random.next() - 0.5) * 24
                arc.addLine(to: point)
            }
            context.stroke(arc, with: .color(Palette.accent.opacity(0.35 * power)), style: StrokeStyle(lineWidth: 6, lineJoin: .round))
            context.stroke(arc, with: .color(.white.opacity(0.9 * power)), style: StrokeStyle(lineWidth: 1.6, lineJoin: .round))
        }
    }

    /// A burst where it strikes, then a few that keep falling from it.
    private func sparks(_ context: GraphicsContext) {
        if t < Self.at { return }
        for i in 0..<54 {
            var random = Dice(i * 7919 + 11)
            let first = i < 34
            let life = first ? 0.75 + 0.35 * random.next() : 0.9 + 0.5 * random.next()
            var since = first ? t - Self.at - 0.05 : t - 0.5 - random.next() * 1.4
            if !first && since > 0 { since = since.truncatingRemainder(dividingBy: life * 1.35) }
            if since < 0 || since > life { continue }
            let k = since / life, start = along(0.06 + 0.88 * random.next()), angle = random.next() * 2 * .pi
            let far = (first ? 60 + 130 * random.next() : 16 + 38 * random.next()) * Self.out(k)
            let radius = (first ? 1.4 + 2.6 * random.next() : 1 + 1.6 * random.next()) * (1 - k * 0.7)
            let at = CGPoint(x: start.x + cos(angle) * far, y: start.y + sin(angle) * far + 46 * k * k)
            let color = i % 3 == 0 ? Color.white : Color(red: 1, green: 0.851, blue: 0.541)
            context.fill(Path(ellipseIn: CGRect(x: at.x - radius, y: at.y - radius, width: 2 * radius, height: 2 * radius)), with: .color(color.opacity((1 - k * k) * (first ? 1 : 0.85))))
        }
    }

    /// 0 before `from`, 1 after `to`.
    static func part(_ t: Double, _ from: Double, _ to: Double) -> Double { min(max((t - from) / (to - from), 0), 1) }
    static func out(_ x: Double) -> Double { 1 - pow(1 - x, 3) }
    /// Goes a little too far, then comes back.
    static func back(_ x: Double) -> Double { 1 + 2.7 * pow(x - 1, 3) + 1.7 * pow(x - 1, 2) }

    /// The same throws for the same seed, so a spark follows its own path from one picture to the next.
    private struct Dice {
        private var state: UInt64
        init(_ seed: Int) { state = UInt64(truncatingIfNeeded: seed) &* 0x9E37_79B9_7F4A_7C15 }
        /// 0..<1.
        mutating func next() -> Double {
            state &+= 0x9E37_79B9_7F4A_7C15
            var z = state
            z = (z ^ (z >> 30)) &* 0xBF58_476D_1CE4_E5B9
            z = (z ^ (z >> 27)) &* 0x94D0_49BB_1331_11EB
            return Double((z ^ (z >> 31)) >> 11) / Double(1 << 53)
        }
    }
}
