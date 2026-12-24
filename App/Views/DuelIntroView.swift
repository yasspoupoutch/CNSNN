import SwiftUI
import CNSNNCore

/// An opponent was found: on the countdown's own page, both players come from the sides to their places, a small
/// lightning strikes between them and leaves the "VS", then the 3-2-1. The twin of Android's DuelIntro.kt (same numbers).
/// `t` goes from 0 to `seconds`; past it, everything is in place.
struct DuelArrival {
    var t: Double
    /// The 3-2-1 keeps the end of the five seconds before the duel starts.
    static let seconds = 2.2
    /// The lightning touches the ground.
    static let hit = 0.78
    static let over = DuelArrival(t: 9)

    /// How far a player still is from their place, in parts of the way in; the second one comes just after.
    func away(second: Bool) -> Double { let from = second ? 0.16 : 0; return 1 - Self.back(Self.part(t, from, from + 0.5)) }
    /// Pushed aside for a moment by the lightning, 0 to 1.
    var push: Double { t < Self.hit ? 0 : Self.out(Self.part(t, Self.hit, Self.hit + 0.07)) * (1 - Self.out(Self.part(t, Self.hit + 0.07, Self.hit + 0.5))) }
    var title: Double { Self.part(t, 0.1, 0.35) * (1 - Self.part(t, 1.8, 2)) }
    var versus: Double { Self.part(t, 1.75, 2.05) }
    /// The number and what is under it.
    var number: Double { Self.part(t, 1.95, Self.seconds) }

    /// 0 before `from`, 1 after `to`.
    static func part(_ t: Double, _ from: Double, _ to: Double) -> Double { min(max((t - from) / (to - from), 0), 1) }
    static func out(_ x: Double) -> Double { 1 - pow(1 - x, 3) }
    /// Goes a little too far, then comes back.
    static func back(_ x: Double) -> Double { 1 + 2.7 * pow(x - 1, 3) + 1.7 * pow(x - 1, 2) }
}

/// The small lightning between both players, upright: the sign of the Éclairs. Drawn in the middle of its square.
struct ArrivalBolt: View {
    var arrival: DuelArrival
    var body: some View {
        if arrival.t >= DuelArrival.hit - 0.12 && arrival.t <= 2.05 {
            Canvas { context, size in Self.draw(context, size: size, t: arrival.t) }.allowsHitTesting(false).accessibilityHidden(true)
        }
    }

    private static func draw(_ base: GraphicsContext, size: CGSize, t: Double) {
        let part = DuelArrival.part, out = DuelArrival.out, hit = DuelArrival.hit
        let c = CGPoint(x: size.width / 2, y: size.height / 2), high = Double(size.height) * 0.5, unit = high / 20
        // The sign's own points, on a 24-unit grid, a little slimmer: it keeps clear of both faces.
        var bolt = Path()
        for (i, point) in [(13.0, 2.0), (3, 14), (12, 14), (11, 22), (21, 10), (12, 10)].enumerated() {
            let at = CGPoint(x: c.x + (point.0 - 12) * unit * 0.86, y: c.y + (point.1 - 12) * unit)
            if i == 0 { bolt.move(to: at) } else { bolt.addLine(to: at) }
        }
        bolt.closeSubpath()
        let reach = part(t, hit - 0.12, hit), struck = t > hit, leave = part(t, 1.72, 2.02), shown = 1 - leave
        // Its light, a ring and sparks where it struck.
        let glow = (0.34 + 0.05 * sin(t * 19)) * (struck ? 1 : reach) * shown + 0.4 * (1 - part(t, hit, hit + 0.4)) * part(t, hit - 0.02, hit)
        base.fill(Path(CGRect(origin: .zero, size: size)), with: .radialGradient(Gradient(colors: [Palette.accent.opacity(min(1, max(0, glow))), .clear]), center: c, startRadius: 0, endRadius: size.width / 2))
        let k = out(part(t, hit, hit + 0.55))
        if struck && k < 1 {
            base.stroke(disc(c, high * (0.25 + 0.62 * k)), with: .color(Color(red: 1, green: 0.914, blue: 0.722).opacity(0.7 * (1 - k))), lineWidth: 3.5 * (1 - k) + 0.2)
            for i in 0..<12 {
                let a = Double(i) * 30 * .pi / 180 + 0.26, d = high * (0.3 + (0.42 + Double(i * 5 % 4) * 0.09) * k)
                base.fill(disc(CGPoint(x: c.x + cos(a) * d, y: c.y + sin(a) * d + 16 * k * k), 3.6 * (1 - k)), with: .color(Palette.accent.opacity(1 - k)))
            }
        }
        var context = base
        let size1 = (struck ? 1 + 0.22 * (1 - out(part(t, hit, hit + 0.3))) : 1) * (1 - 0.6 * leave)
        context.translateBy(x: c.x, y: c.y); context.scaleBy(x: size1, y: size1); context.translateBy(x: -c.x, y: -c.y)
        context.clip(to: Path(CGRect(x: 0, y: 0, width: size.width, height: c.y - high / 2 + high * reach * 1.02)))
        context.stroke(bolt, with: .color(Palette.accent.opacity(0.35 * shown)), style: StrokeStyle(lineWidth: unit * 2.6, lineJoin: .round))
        context.fill(bolt, with: .linearGradient(Gradient(colors: [Color(red: 1, green: 0.914, blue: 0.659), Palette.accent, Palette.accentBottom].map { $0.opacity(shown) }),
                                                 startPoint: CGPoint(x: 0, y: c.y - high / 2), endPoint: CGPoint(x: 0, y: c.y + high / 2)))
        context.stroke(bolt, with: .color(Color(red: 1, green: 0.953, blue: 0.816).opacity(0.9 * shown)), style: StrokeStyle(lineWidth: unit * 0.55, lineJoin: .round))
        context.fill(bolt, with: .color(.white.opacity(0.9 * (1 - part(t, hit, hit + 0.3)) * shown)))
    }
    private static func disc(_ c: CGPoint, _ r: Double) -> Path { Path(ellipseIn: CGRect(x: c.x - r, y: c.y - r, width: 2 * r, height: 2 * r)) }
}
