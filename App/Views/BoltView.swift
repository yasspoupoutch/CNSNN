import SwiftUI
import UIKit

// CNSNN's own lightning, the sign of the Éclairs: one drawing everywhere, from the small one after a number to the big
// one that cuts the screen when an opponent arrives. Never the phone's emoji, which changes from one brand to another.
// The twin of Android's Bolt.kt (same points).

struct BoltShape: Shape {
    /// The small sign's width for a height of 1.
    static let width: CGFloat = 0.62
    /// In parts of its frame: the left edge down to the tip, then the right edge back up. Shape "B · Massif" chosen by
    /// Yasin on 25 Dec 2026: the first one was too thin next to the points and on "Trouver un adversaire".
    private static let points: [(CGFloat, CGFloat)] = [(0.532, 0), (0.016, 0.628), (0.403, 0.628), (0.21, 1), (0.984, 0.319), (0.613, 0.319), (0.919, 0)]
    /// The outline filling `rect`.
    static func corners(in rect: CGRect) -> [CGPoint] {
        points.map { CGPoint(x: rect.minX + $0.0 * rect.width, y: rect.minY + $0.1 * rect.height) }
    }
    func path(in rect: CGRect) -> Path {
        var path = Path()
        for (index, corner) in Self.corners(in: rect).enumerated() { if index == 0 { path.move(to: corner) } else { path.addLine(to: corner) } }
        path.closeSubpath()
        return path
    }
}

/// The lightning alone, `size` high, in one colour with soft corners.
struct BoltSign: View {
    var size: CGFloat
    var color: Color = Palette.accent
    var body: some View {
        ZStack {
            BoltShape().fill(color)
            BoltShape().stroke(color, style: StrokeStyle(lineWidth: size * 0.05, lineJoin: .round))
        }
        .frame(width: size * BoltShape.width, height: size).accessibilityHidden(true)
    }
}

/// A text where each "⚡" is CNSNN's own lightning (`bolt`: its colour); it grows with the letters. Read aloud: "42 éclairs".
struct BoltText: View {
    private let text: String
    private let weight: Font.Weight
    private let bolt: Color
    @ScaledMetric private var size: CGFloat
    init(_ text: String, _ size: CGFloat, _ weight: Font.Weight = .regular, bolt: Color = Palette.accent) {
        self.text = text
        self.weight = weight
        self.bolt = bolt
        _size = ScaledMetric(wrappedValue: size, relativeTo: ScaledSystemFont.style(for: size))
    }
    var body: some View {
        drawn.font(.system(size: size, weight: weight)).accessibilityLabel(DuelText.spoken(text))
    }
    @MainActor private var drawn: Text {
        let parts = text.components(separatedBy: "⚡")
        let sign = Text(Image(uiImage: BoltMark.image(height: size * 0.95))).foregroundStyle(bolt).baselineOffset(-size * 0.12)
        return parts.dropFirst().reduce(Text(verbatim: parts[0])) { $0 + sign + Text(verbatim: $1) }
    }
}

/// The lightning as a picture that can stand inside a text and takes its colour.
@MainActor
enum BoltMark {
    private static var made: [CGFloat: UIImage] = [:]
    static func image(height: CGFloat) -> UIImage {
        let height = max(1, height.rounded())
        if let image = made[height] { return image }
        let line = height * 0.05
        let size = CGSize(width: height * BoltShape.width, height: height)
        let image = UIGraphicsImageRenderer(size: size).image { _ in
            let path = UIBezierPath()
            for (index, corner) in BoltShape.corners(in: CGRect(origin: .zero, size: size).insetBy(dx: line / 2, dy: line / 2)).enumerated() {
                if index == 0 { path.move(to: corner) } else { path.addLine(to: corner) }
            }
            path.close()
            path.lineWidth = line
            path.lineJoinStyle = .round
            UIColor.black.set()
            path.fill()
            path.stroke()
        }.withRenderingMode(.alwaysTemplate)
        made[height] = image
        return image
    }
}
