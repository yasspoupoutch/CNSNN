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
    /// "42 ⚡", the way every screen writes the Éclairs.
    static func bolts(_ count: Int) -> String { "\(count) ⚡" }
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

/// A player of a duel: the avatar, a crown above for the winner, an emote that pops beside it.
struct DuelFace<Below: View>: View {
    @Environment(AppState.self) private var state
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    var side: LiveDuel.Side
    var name: String
    var size: CGFloat
    var emote: DuelEmote?
    /// On which side of the avatar the emote pops: towards the middle of the screen, never over the word.
    var emoteOnLeft: Bool
    var crowned = false
    var faded = false
    @ViewBuilder var below: Below

    var body: some View {
        VStack(spacing: 0) {
            if crowned { Image(systemName: "crown.fill").font(.system(size: size * 0.26, weight: .semibold)).foregroundStyle(Palette.accent).padding(.bottom, 4).accessibilityLabel("Gagnant") }
            AvatarView(name: side.name, colorIndex: state.avatar(of: side.uid), size: size, sign: state.sign(of: side.uid))
                .opacity(faded ? 0.75 : 1)
                .overlay { if crowned { Circle().strokeBorder(Palette.accent, lineWidth: 3) } }
                .overlay(alignment: emoteOnLeft ? .topLeading : .topTrailing) {
                    ZStack {
                        if let emote {
                            EmoteBubble(emote: emote, from: side.name, size: size * 0.72)
                                .transition(reduceMotion ? .opacity : .scale(scale: 0.2, anchor: emoteOnLeft ? .bottomTrailing : .bottomLeading).combined(with: .opacity))
                        }
                    }
                    .animation(reduceMotion ? .easeOut(duration: 0.2) : .spring(response: 0.34, dampingFraction: 0.58), value: emote)
                    .offset(x: emoteOnLeft ? -size * 0.55 : size * 0.55, y: -size * 0.12)
                }
            if !name.isEmpty { Text(name).scaledFont(size > 70 ? 17 : 13, .bold).lineLimit(1).minimumScaleFactor(0.7).padding(.top, size > 70 ? 8 : 3) }
            below
        }
        .frame(width: size * 1.7)
    }
}
extension DuelFace where Below == EmptyView {
    init(side: LiveDuel.Side, name: String, size: CGFloat, emote: DuelEmote?, emoteOnLeft: Bool) {
        self.init(side: side, name: name, size: size, emote: emote, emoteOnLeft: emoteOnLeft) { EmptyView() }
    }
}

private struct EmoteBubble: View {
    var emote: DuelEmote
    var from: String
    var size: CGFloat
    var body: some View {
        Text(emote.emoji).font(.system(size: size * 0.56))
            .frame(width: size, height: size)
            .background(RoundedRectangle(cornerRadius: size * 0.4, style: .continuous).fill(.white))
            .accessibilityElement(children: .ignore).accessibilityLabel("\(from) : \(emote.label)").accessibilityIdentifier("emoteBubble")
    }
}

/// The emotes the player owns, small and side by side; faint until the next one can go.
struct EmoteRow: View {
    var emotes: [DuelEmote]
    var ready: Bool
    var size: CGFloat
    var send: (DuelEmote) -> Void
    var body: some View {
        HStack(spacing: size * 0.14) {
            ForEach(emotes) { emote in
                let shape = RoundedRectangle(cornerRadius: size * 0.34, style: .continuous)
                Button { Haptics.selection(); send(emote) } label: {
                    Text(emote.emoji).font(.system(size: size * 0.5)).frame(width: size, height: size)
                        .background(shape.fill(Palette.fill1)).overlay(shape.strokeBorder(Palette.line, lineWidth: 1))
                        .contentShape(shape)
                }
                .buttonStyle(PressStyle(scale: 0.86)).disabled(!ready).opacity(ready ? 1 : 0.4)
                .accessibilityLabel(emote.label).accessibilityIdentifier("emote-" + emote.id)
            }
        }
        .animation(.easeOut(duration: 0.2), value: ready)
    }
}
