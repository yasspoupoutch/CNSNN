import SwiftUI
import CNSNNCore

/// An opponent was found: both halves of the screen slam together, a big lightning strikes between them, each player
/// on their side; then it opens on the 3-2-1. The twin of Android's DuelIntro.kt (same numbers).
struct DuelIntroView: View {
    /// Shorter than the first two of the five seconds before the duel starts.
    static let seconds = 2.25
    private static let strike = 0.22

    @Environment(AppState.self) private var state
    @Environment(\.accessibilityReduceMotion) private var still
    var mine: LiveDuel.Side
    var other: LiveDuel.Side
    var done: () -> Void
    @State private var start = Date()

    var body: some View {
        TimelineView(.animation) { timeline in
            GeometryReader { geo in scene(max(0, timeline.date.timeIntervalSince(start)), size: geo.size) }
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
        .accessibilityElement(children: .ignore).accessibilityLabel("\(mine.name) contre \(other.name)").accessibilityIdentifier("duelIntro")
        .task {
            start = Date()
            try? await Task.sleep(for: .seconds(Self.strike))
            if Task.isCancelled { return }
            Haptics.burst()
            try? await Task.sleep(for: .seconds(Self.seconds - Self.strike))
            if !Task.isCancelled { done() }
        }
    }

    private func scene(_ t: Double, size: CGSize) -> some View {
        let leaving = pow(Self.part(t, 1.95, Self.seconds), 3)
        // Reduced motion: everything in place, a fade in and out.
        let gone = still ? 0 : leaving
        let shut = still ? 1 : Self.out(Self.part(t, 0, 0.24))
        let faces = still ? 1 : Self.back(Self.part(t, 0.34, 0.72))
        let alpha = still ? Self.part(t, 0, 0.2) * (1 - Self.part(t, 1.95, Self.seconds)) : 1
        let shown = alpha * (still ? 1 : Self.part(t, 0.34, 0.46))
        let shake = still ? 0 : sin(t * 90) * 6 * Self.part(t, 0.22, 0.24) * (1 - Self.part(t, 0.24, 0.52))
        let drift = still ? 0 : max(0, t - 0.72) * 7
        let w = Double(size.width), h = Double(size.height)
        let slide = (1 - shut + gone) * w * 1.1
        // Smaller on a short iPhone, so the name stays beside the lightning.
        let face = min(104, h * 0.135)
        let left = Palette.avatar(state.avatar(of: mine.uid)), right = Palette.avatar(state.avatar(of: other.uid))
        return ZStack {
            Canvas { context, _ in
                Self.half(context, size: size, color: left, mine: true, x: -slide)
                Self.half(context, size: size, color: right, mine: false, x: slide)
                Self.lightning(context, size: size, reach: still ? 1 : Self.part(t, 0.20, 0.34), white: still ? 0 : 1 - Self.part(t, 0.30, 0.62),
                               glow: 0.75 + 0.25 * (still ? 0 : sin(t * 23)), gone: gone)
                if !still && t > Self.strike {
                    context.fill(Path(CGRect(origin: .zero, size: size)), with: .color(.white.opacity(0.55 * (1 - Self.part(t, 0.22, 0.5)))))
                }
            }
            .offset(x: shake).opacity(alpha)
            player(mine, align: .leading, face: face, width: w * 0.38)
                .offset(x: -(1 - faces) * w * 0.6 - gone * w + drift)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                .padding(.leading, 22).padding(.top, h * 0.12).opacity(shown)
            player(other, align: .trailing, face: face, width: w * 0.46)
                .offset(x: (1 - faces) * w * 0.6 + gone * w - drift)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing)
                .padding(.trailing, 22).padding(.bottom, h * 0.12).opacity(shown)
        }
    }

    private func player(_ side: LiveDuel.Side, align: HorizontalAlignment, face: Double, width: Double) -> some View {
        VStack(alignment: align, spacing: 0) {
            AvatarView(name: side.name, colorIndex: state.avatar(of: side.uid), size: face, sign: state.sign(of: side.uid))
            // One line whatever the pseudo: smaller when it is long.
            Text(side.name).font(.system(size: 30, weight: .black)).lineLimit(1).minimumScaleFactor(0.43).foregroundStyle(.white).padding(.top, 10)
            if let bolts = side.bolts { Text(DuelText.bolts(bolts)).font(.system(size: 19, weight: .bold)).foregroundStyle(Palette.accent) }
        }
        .frame(width: width, alignment: align == .leading ? .leading : .trailing)
    }

    // MARK: Drawing

    /// The lightning, in parts of the screen: its left edge down to the tip, then its right edge back up.
    private static let bolt: [(Double, Double)] = [(0.72, -0.03), (0.28, 0.56), (0.50, 0.53), (0.14, 1.03), (0.74, 0.43), (0.51, 0.465), (0.94, -0.03)]
    /// Down the middle of the lightning, where both halves meet.
    private static let middle: [(Double, Double)] = [(0.83, -0.05), (0.395, 0.5125), (0.62, 0.48), (0.14, 1.05)]
    private static let night = Color(red: 0.047, green: 0.043, blue: 0.102)

    /// One player's half, in their avatar's colour turned to night. The outside edge is far away, so nothing shows while it shakes.
    private static func half(_ base: GraphicsContext, size: CGSize, color: Color, mine: Bool, x: Double) {
        var context = base
        context.translateBy(x: x, y: 0)
        let w = Double(size.width), h = Double(size.height), far = mine ? -0.3 : 1.3
        var path = Path()
        path.move(to: CGPoint(x: far * w, y: -0.05 * h))
        for (px, py) in middle { path.addLine(to: CGPoint(x: px * w, y: py * h)) }
        path.addLine(to: CGPoint(x: far * w, y: 1.05 * h))
        path.closeSubpath()
        context.fill(path, with: .color(night))
        context.fill(path, with: .linearGradient(Gradient(colors: [color.opacity(0.8), color.opacity(0.16)]),
                                                 startPoint: mine ? .zero : CGPoint(x: w, y: h), endPoint: CGPoint(x: w * 0.5, y: h * 0.5)))
    }

    private static func lightning(_ base: GraphicsContext, size: CGSize, reach: Double, white: Double, glow: Double, gone: Double) {
        if reach <= 0 || gone >= 1 { return }
        let w = Double(size.width), h = Double(size.height), fade = 1 - gone
        var path = Path()
        for (i, point) in bolt.enumerated() {
            let at = CGPoint(x: point.0 * w, y: point.1 * h)
            if i == 0 { path.move(to: at) } else { path.addLine(to: at) }
        }
        path.closeSubpath()
        var context = base
        context.clip(to: Path(CGRect(x: -w, y: 0, width: 3 * w, height: h * reach)))
        context.translateBy(x: w / 2, y: 0)
        context.scaleBy(x: 1 + 0.35 * gone, y: 1)
        context.translateBy(x: -w / 2, y: 0)
        for ring in 1...9 {
            context.stroke(path, with: .color(Palette.accent.opacity(0.055 * glow * fade)), style: StrokeStyle(lineWidth: Double(ring) * 9, lineJoin: .round))
        }
        context.fill(path, with: .linearGradient(Gradient(colors: [Color(red: 1, green: 0.914, blue: 0.659), Palette.accent, Palette.accentBottom].map { $0.opacity(fade) }),
                                                 startPoint: .zero, endPoint: CGPoint(x: 0, y: h)))
        context.fill(path, with: .color(.white.opacity(white * fade)))
        context.stroke(path, with: .color(.white.opacity(0.85 * fade)), style: StrokeStyle(lineWidth: 3, lineJoin: .round))
    }

    /// 0 before `from`, 1 after `to`.
    private static func part(_ t: Double, _ from: Double, _ to: Double) -> Double { min(max((t - from) / (to - from), 0), 1) }
    private static func out(_ x: Double) -> Double { 1 - pow(1 - x, 3) }
    /// Goes a little too far, then comes back.
    private static func back(_ x: Double) -> Double { 1 + 2.7 * pow(x - 1, 3) + 1.7 * pow(x - 1, 2) }
}
