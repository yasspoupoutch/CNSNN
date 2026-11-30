import SwiftUI

/// CONSONNE pictograms: one round stroke on a 32-point grid, one gold detail.
/// They replace the SF Symbols of the game's own ideas (modes, duel, tournament), so the whole app speaks
/// with one hand. Utility icons (close, back, share) stay standard.
/// The points come from the SVG drawings in notes/design/pictos-1.6 (sampled, then simplified).
enum Picto: CaseIterable {
    case duel, tournament, classic, sprint, survival, duo
}

struct PictoStroke {
    enum Role { case tint, gold, faint }
    var role: Role
    var closed: Bool
    var points: [CGFloat]
}

struct PictoView: View {
    var picto: Picto
    var tint: Color
    var size: CGFloat = 22

    var body: some View {
        Canvas { context, canvas in
            let scale = canvas.width / 32
            for stroke in picto.strokes {
                var path = Path()
                let p = stroke.points
                path.move(to: CGPoint(x: p[0] * scale, y: p[1] * scale))
                var i = 2
                while i + 1 < p.count {
                    path.addLine(to: CGPoint(x: p[i] * scale, y: p[i + 1] * scale))
                    i += 2
                }
                if stroke.closed { path.closeSubpath() }
                let color: Color = switch stroke.role {
                case .tint: tint
                case .gold: Palette.accent
                case .faint: tint.opacity(0.4)
                }
                context.stroke(path, with: .color(color), style: StrokeStyle(lineWidth: 2.7 * scale, lineCap: .round, lineJoin: .round))
            }
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

extension Picto {
    var strokes: [PictoStroke] {
        switch self {
        case .duel: [
            PictoStroke(role: .tint, closed: true, points: [4.61, 12.78, 10.82, 11.48, 11.21, 11.48, 11.62, 11.55, 12.02, 11.69, 12.39, 11.9, 12.73, 12.17, 13.01, 12.48, 13.22, 12.83, 13.47, 13.56, 15.35, 22.49, 15.37, 22.88, 15.32, 23.28, 15.2, 23.69, 15.01, 24.07, 14.76, 24.42, 14.45, 24.71, 14.11, 24.95, 13.75, 25.12, 13.39, 25.22, 7.18, 26.52, 6.79, 26.52, 6.38, 26.45, 5.98, 26.31, 5.61, 26.1, 5.27, 25.83, 4.99, 25.52, 4.78, 25.17, 4.53, 24.44, 2.72, 15.89, 2.63, 15.12, 2.68, 14.72, 2.8, 14.31, 2.99, 13.93, 3.24, 13.58, 3.89, 13.05, 4.25, 12.88, 4.61, 12.78]),
            PictoStroke(role: .tint, closed: true, points: [21.52, 11.53, 27.72, 12.87, 28.08, 13.03, 28.42, 13.26, 28.73, 13.55, 28.99, 13.89, 29.18, 14.27, 29.31, 14.68, 29.37, 15.08, 29.36, 15.47, 29.29, 15.85, 27.38, 24.77, 27.24, 25.13, 27.03, 25.48, 26.76, 25.8, 26.43, 26.08, 25.66, 26.44, 25.25, 26.51, 24.85, 26.52, 24.48, 26.47, 18.28, 25.13, 17.92, 24.97, 17.58, 24.74, 17.27, 24.45, 17.01, 24.11, 16.82, 23.73, 16.69, 23.32, 16.63, 22.92, 16.64, 22.53, 16.71, 22.15, 18.44, 13.99, 18.62, 13.23, 18.76, 12.87, 18.97, 12.52, 19.24, 12.2, 19.57, 11.92, 19.95, 11.71, 20.34, 11.56, 20.75, 11.49, 21.15, 11.48, 21.52, 11.53]),
            PictoStroke(role: .gold, closed: false, points: [16, 3.5, 16, 8]),
            PictoStroke(role: .gold, closed: false, points: [11.5, 5, 13.6, 9]),
            PictoStroke(role: .gold, closed: false, points: [20.5, 5, 18.4, 9])
        ]
        case .tournament: [
            PictoStroke(role: .tint, closed: false, points: [4, 26, 28, 26]),
            PictoStroke(role: .tint, closed: false, points: [6.5, 26, 6.5, 18, 12.5, 18, 12.5, 26]),
            PictoStroke(role: .tint, closed: false, points: [12.5, 26, 12.5, 13.28, 12.62, 13, 19.38, 13, 19.5, 13.28, 19.5, 26]),
            PictoStroke(role: .tint, closed: false, points: [19.5, 26, 19.53, 20.5, 25.47, 20.5, 25.5, 26]),
            PictoStroke(role: .gold, closed: false, points: [13.5, 8, 18.5, 8])
        ]
        case .classic: [
            PictoStroke(role: .tint, closed: false, points: [19, 8.5, 17.98, 7.88, 16.88, 7.41, 15.72, 7.12, 14.93, 7.02, 13.73, 7.02, 12.94, 7.12, 11.78, 7.42, 10.68, 7.88, 9.99, 8.28, 9.04, 9, 8.21, 9.86, 7.51, 10.83, 6.96, 11.89, 6.58, 13.03, 6.38, 14.2, 6.34, 15, 6.38, 15.8, 6.58, 16.97, 6.96, 18.11, 7.51, 19.17, 8.21, 20.14, 9.04, 21, 9.99, 21.72, 10.68, 22.12, 11.78, 22.58, 12.94, 22.88, 13.73, 22.98, 14.93, 22.98, 15.72, 22.88, 16.88, 22.59, 17.98, 22.12, 19, 21.5]),
            PictoStroke(role: .gold, closed: false, points: [22, 24.5, 29, 24.5])
        ]
        case .sprint: [
            PictoStroke(role: .gold, closed: true, points: [28, 17.5, 27.97, 18.27, 27.86, 19.05, 27.67, 19.84, 27.4, 20.63, 27.08, 21.35, 26.68, 22.05, 26.22, 22.71, 25.69, 23.33, 25.1, 23.89, 24.47, 24.4, 23.79, 24.84, 23.09, 25.21, 22.34, 25.51, 21.55, 25.75, 20.36, 25.96, 19.59, 26, 18.44, 25.93, 17.65, 25.8, 16.86, 25.58, 16.09, 25.29, 15.38, 24.94, 14.7, 24.51, 14.05, 24.03, 13.45, 23.47, 12.91, 22.87, 12.43, 22.22, 12.02, 21.53, 11.67, 20.82, 11.39, 20.04, 11.18, 19.25, 11.05, 18.46, 11, 17.69, 11.02, 16.93, 11.11, 16.15, 11.28, 15.35, 11.52, 14.56, 11.84, 13.82, 12.21, 13.12, 12.66, 12.45, 13.17, 11.82, 13.75, 11.24, 14.37, 10.72, 15.38, 10.06, 16.09, 9.71, 16.86, 9.42, 17.65, 9.2, 19.22, 9, 20.36, 9.04, 21.15, 9.16, 21.94, 9.36, 22.73, 9.64, 23.44, 9.97, 24.13, 10.37, 24.79, 10.85, 25.4, 11.38, 25.96, 11.98, 26.46, 12.62, 26.89, 13.3, 27.25, 14, 27.55, 14.76, 27.86, 15.95, 27.97, 16.73, 28, 17.5]),
            PictoStroke(role: .tint, closed: false, points: [19.5, 17.5, 19.5, 12.5]),
            PictoStroke(role: .tint, closed: false, points: [17, 5.5, 22, 5.5]),
            PictoStroke(role: .tint, closed: false, points: [19.5, 5.5, 19.5, 9]),
            PictoStroke(role: .tint, closed: false, points: [2.5, 13, 8, 13]),
            PictoStroke(role: .tint, closed: false, points: [1.5, 18, 7.5, 18]),
            PictoStroke(role: .tint, closed: false, points: [2.5, 23, 8.5, 23])
        ]
        case .survival: [
            PictoStroke(role: .tint, closed: true, points: [16, 21, 14.3, 19.97, 12.65, 18.85, 11.37, 17.9, 9.84, 16.63, 8.41, 15.25, 7.37, 14.04, 6.47, 12.73, 5.94, 11.66, 5.59, 10.52, 5.42, 8.94, 5.42, 8.15, 5.47, 7.75, 5.79, 6.6, 6.36, 5.55, 7.14, 4.66, 7.77, 4.16, 8.83, 3.61, 9.98, 3.31, 11.17, 3.27, 11.96, 3.39, 13.08, 3.79, 13.77, 4.19, 14.09, 4.43, 14.93, 5.27, 15.17, 5.59, 15.57, 6.28, 15.86, 7.02, 15.96, 7.4, 16.04, 7.41, 16.14, 7.02, 16.43, 6.28, 16.83, 5.59, 17.33, 4.97, 18.23, 4.19, 19.28, 3.63, 20.04, 3.4, 20.83, 3.27, 22.02, 3.31, 22.8, 3.49, 23.54, 3.77, 24.23, 4.16, 24.55, 4.4, 25.14, 4.94, 25.64, 5.55, 26.21, 6.6, 26.45, 7.36, 26.58, 8.15, 26.58, 8.94, 26.41, 10.52, 26.2, 11.29, 25.9, 12.03, 25.53, 12.73, 24.87, 13.73, 23.59, 15.25, 22.16, 16.63, 21.25, 17.4, 18.7, 19.31, 17.37, 20.18, 16, 21]),
            PictoStroke(role: .gold, closed: false, points: [4, 27.5, 9.5, 27.5]),
            PictoStroke(role: .gold, closed: false, points: [13.2, 27.5, 18.8, 27.5]),
            PictoStroke(role: .faint, closed: false, points: [22.5, 27.5, 28, 27.5])
        ]
        case .duo: [
            PictoStroke(role: .tint, closed: false, points: [5, 10, 26, 10]),
            PictoStroke(role: .tint, closed: false, points: [21.5, 5.5, 26, 10, 21.5, 14.5]),
            PictoStroke(role: .gold, closed: false, points: [27, 22, 6, 22]),
            PictoStroke(role: .gold, closed: false, points: [10.5, 17.5, 6, 22, 10.5, 26.5])
        ]
        }
    }
}
