import SwiftUI
import CNSNNCore

// The pieces the Duel screen, the duel itself and its result share (notes/duel/nouvel-ecran), the twin of
// Android's DuelParts.kt.

extension Palette {
    /// The Duel screens' night blue, next to the gold of the Éclairs.
    static let duelBlue = Color(red: 0.447, green: 0.624, blue: 0.773)
    static let duelBlueText = Color(red: 0.812, green: 0.886, blue: 0.961)
    static let duelFaint = Color(red: 0.725, green: 0.714, blue: 0.784)
    /// My own line at the bottom of the ranking.
    static let duelMine = Color(red: 0.169, green: 0.227, blue: 0.333)
}

enum DuelText {
    /// Yoyo, when nobody was found (texts to confirm with Yasin; the same on Android).
    static let yoyoPlay = "Jouer contre Yoyo maintenant"
    static let yoyoNoBolts = "Contre Yoyo, c’est pour le plaisir : pas d’éclairs en jeu."
    /// "42 ⚡", the way every screen writes the Éclairs.
    static func bolts(_ count: Int) -> String { "\(count) ⚡" }
    /// The same text for VoiceOver: "42 éclairs" (the word may already follow the sign).
    static func spoken(_ text: String) -> String {
        guard text.contains("⚡") else { return text }
        let parts = text.replacingOccurrences(of: "⚡ éclair", with: "éclair").components(separatedBy: "⚡")
        return parts.dropFirst().reduce(parts[0]) { said, rest in
            let count = said.split(whereSeparator: { !$0.isNumber }).last.flatMap { Int($0) }
            return said + (said.last == " " && (count ?? 2) < 2 ? "éclair" : "éclairs") + rest
        }
    }
    /// "1er", "12e".
    static func place(_ rank: Int) -> String { rank == 1 ? "1er" : "\(rank)e" }
}

/// Night blue glass: my card on the Duel screen, both players during a duel.
struct DuelBlueSurface: ViewModifier {
    var radius: CGFloat = 24
    func body(content: Content) -> some View {
        let shape = RoundedRectangle(cornerRadius: radius, style: .continuous)
        content
            .background(shape.fill(LinearGradient(colors: [Palette.duelBlue.opacity(0.22), Palette.duelBlue.opacity(0.06)], startPoint: .topLeading, endPoint: .bottomTrailing)))
            .overlay(shape.strokeBorder(Palette.duelBlue.opacity(0.36), lineWidth: 1))
    }
}

/// A player of a duel: the avatar, a crown above for the winner, an emote that plays in its place.
struct DuelFace<Below: View>: View {
    @Environment(AppState.self) private var state
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    var side: LiveDuel.Side
    var name: String
    var size: CGFloat
    var emote: DuelEmote?
    var crowned = false
    var faded = false
    @ViewBuilder var below: Below

    var body: some View {
        VStack(spacing: 0) {
            if crowned { Image(systemName: "crown.fill").font(.system(size: size * 0.26, weight: .semibold)).foregroundStyle(Palette.accent).padding(.bottom, 4).accessibilityLabel("Gagnant") }
            AvatarView(name: side.name, colorIndex: state.avatar(of: side.uid), size: size, sign: state.sign(of: side.uid))
                .overlay { if crowned { Circle().strokeBorder(Palette.accent, lineWidth: 3) } }
                .opacity(emote != nil ? 0 : faded ? 0.75 : 1)
                .overlay {
                    // Yoyo takes the avatar's place while it plays, bigger, never over the word.
                    ZStack {
                        if let emote {
                            EmoteMovie(emote: emote).id(emote.id)
                                .accessibilityElement(children: .ignore).accessibilityLabel("\(side.name) : \(emote.label)").accessibilityIdentifier("emoteBubble")
                                .transition(reduceMotion ? .opacity : .asymmetric(insertion: .scale(scale: 0.4).combined(with: .opacity), removal: .opacity))
                        }
                    }
                    .frame(width: size * 1.65, height: size * 1.65).offset(y: -size * (size > 75 ? 0.24 : 0.14)).allowsHitTesting(false)
                }
                .animation(reduceMotion ? .easeOut(duration: 0.2) : .spring(response: 0.34, dampingFraction: 0.58), value: emote)
            if !name.isEmpty { Text(name).scaledFont(size > 70 ? 17 : 13, .bold).lineLimit(1).minimumScaleFactor(0.7).padding(.top, size > 70 ? 8 : 3) }
            below
        }
        .frame(width: size * 1.7)
    }
}
extension DuelFace where Below == EmptyView {
    init(side: LiveDuel.Side, name: String, size: CGFloat, emote: DuelEmote?) {
        self.init(side: side, name: name, size: size, emote: emote) { EmptyView() }
    }
}

/// The emotes the player owns, small and side by side (they slide when there are many); faint until the next one can go.
struct EmoteRow: View {
    var emotes: [DuelEmote]
    var ready: Bool
    var size: CGFloat
    var send: (DuelEmote) -> Void
    var body: some View {
        ViewThatFits(in: .horizontal) {
            row
            // The last one fades out: others are hidden after it.
            ScrollView(.horizontal) { row.padding(.trailing, 24) }.scrollIndicators(.hidden)
                .mask { HStack(spacing: 0) { Color.black; LinearGradient(colors: [.black, .clear], startPoint: .leading, endPoint: .trailing).frame(width: 30) } }
        }
        .animation(.easeOut(duration: 0.2), value: ready)
    }
    private var row: some View {
        HStack(spacing: size * 0.14) {
            ForEach(emotes) { emote in
                let shape = RoundedRectangle(cornerRadius: size * 0.34, style: .continuous)
                Button { Haptics.selection(); send(emote) } label: {
                    EmotePicture(emote: emote).frame(width: size * 0.9, height: size * 0.9).frame(width: size, height: size)
                        .background(shape.fill(Palette.fill1)).overlay(shape.strokeBorder(Palette.line, lineWidth: 1))
                        .contentShape(shape)
                }
                .buttonStyle(PressStyle(scale: 0.86)).disabled(!ready).opacity(ready ? 1 : 0.4)
                .accessibilityLabel(emote.label).accessibilityIdentifier("emote-" + emote.id)
            }
        }
    }
}
