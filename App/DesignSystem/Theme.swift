import SwiftUI
import CNSNNCore
import UIKit
import AVFoundation

/// Design tokens from the Claude Design "CNSNN — Liquid Glass" prototype (dark theme).
enum Palette {
    static let background = Color(red: 0.024, green: 0.027, blue: 0.047)
    static let backgroundTop = Color(red: 0.071, green: 0.078, blue: 0.149)
    static let foreground = Color(red: 0.957, green: 0.961, blue: 0.973)
    static let secondary = foreground.opacity(0.64)
    /// 0.56 keeps small text above a 4.5:1 contrast ratio on the dark background.
    static let tertiary = foreground.opacity(0.56)
    static let focusRing = foreground.opacity(0.6)
    static let fill1 = Color.white.opacity(0.08)
    static let fill2 = Color.white.opacity(0.14)
    static let glassTop = Color.white.opacity(0.14)
    static let glassBottom = Color.white.opacity(0.05)
    static let glassBorder = Color.white.opacity(0.16)
    static let glassHighlight = Color.white.opacity(0.38)
    static let glassShadow = Color.black.opacity(0.3)
    static let line = Color.white.opacity(0.07)
    static let accent = Color(red: 1.0, green: 0.777, blue: 0.355)
    static let accentTop = Color(red: 1.0, green: 0.837, blue: 0.45)
    static let accentBottom = Color(red: 0.963, green: 0.721, blue: 0.303)
    static let accentSoft = accent.opacity(0.14)
    static let onAccent = Color(red: 0.102, green: 0.078, blue: 0.024)
    static let mint = Color(red: 0.352, green: 0.902, blue: 0.775)
    /// The vowels' colour: gold, or one the player unlocked with the Défi du jour (1.7, chosen in Profil).
    static var vowel: Color { vowelColor(VowelColor.of(UserDefaults.standard.string(forKey: CNSNNTheme.vowelColorKey))) }
    static func vowelColor(_ color: VowelColor) -> Color {
        switch color {
        case .gold: accent
        case .mint: mint
        case .coral: Color(red: 1.0, green: 0.478, blue: 0.408)
        case .lavender: Color(red: 0.698, green: 0.588, blue: 1.0)
        case .sky: Color(red: 0.431, green: 0.745, blue: 1.0)
        case .platinum: Color(red: 0.882, green: 0.894, blue: 0.925)
        }
    }
    static let red = Color(red: 1.0, green: 0.529, blue: 0.523)
    static let redSoft = Color(red: 0.992, green: 0.448, blue: 0.451).opacity(0.16)
    static let tabOn = Color.white.opacity(0.17)
    static let dim = Color.black.opacity(0.42)
    // 1.7.1 (Yasin 13 Dec: "les fenêtres grises ne sont pas belles"): every sheet in the app's night violet,
    // as on the home page's background (notes/modes-a-debloquer/maquette-collection-profil.png).
    static let sheetTop = Color(red: 0.180, green: 0.149, blue: 0.376).opacity(0.92)
    static let sheetBottom = Color(red: 0.063, green: 0.071, blue: 0.157).opacity(0.96)
    static let surface = Color(red: 0.09, green: 0.094, blue: 0.122)
    static let ink = Color(red: 0.043, green: 0.047, blue: 0.063)
    static let avatars: [Color] = [
        Color(red: 0.954, green: 0.726, blue: 0.299), Color(red: 0.288, green: 0.85, blue: 0.725),
        Color(red: 0.668, green: 0.598, blue: 1.0), Color(red: 0.951, green: 0.541, blue: 0.743),
        Color(red: 0.366, green: 0.753, blue: 0.963),
    ]
    static func avatar(_ index: Int) -> Color { avatars[((index % avatars.count) + avatars.count) % avatars.count] }
}

enum CNSNNTheme {
    static let background = Palette.background
    static let surface = Palette.surface
    static let accent = Palette.accent
    static let spring = Animation.spring(response: 0.32, dampingFraction: 0.84)
    static let ease = Animation.timingCurve(0.2, 0.9, 0.25, 1, duration: 0.45)
    static let avatarKey = "cnsnn.avatarIndex"
    /// The colour chosen in Profil (the first one until the player picks another), published with the rankings.
    static var savedAvatar: Int { UserDefaults.standard.integer(forKey: avatarKey) }
    /// The sign chosen in Profil (`AvatarSign`), nil for the pseudo's initial.
    static let signKey = "cnsnn.avatarSign"
    /// The vowels' colour chosen in Profil (VowelColor raw value), gold when absent.
    static let vowelColorKey = "cnsnn.vowelColor"
    static var savedSign: String? { AvatarSign.valid(UserDefaults.standard.string(forKey: signKey)) }
    /// Widest the content gets: on a wide screen (the unfolded iPhone Duo) it stays phone-shaped, centered.
    static let readableWidth: CGFloat = 560
    /// On an iPad (or any wide window), the column grows: the game fills more of the screen
    /// without stretching cards and keys across a 13-inch display.
    static let wideReadableWidth: CGFloat = 680
}

extension View {
    /// Caps the width (560 pt, 680 pt in a wide window such as an iPad's) and centers it; no effect on a phone.
    func readableWidth() -> some View { modifier(ReadableWidth()) }
}

private struct ReadableWidth: ViewModifier {
    @Environment(\.horizontalSizeClass) private var sizeClass
    func body(content: Content) -> some View {
        content
            .frame(maxWidth: sizeClass == .regular ? CNSNNTheme.wideReadableWidth : CNSNNTheme.readableWidth)
            .frame(maxWidth: .infinity)
    }
}

/// iPad: below this window size (Stage Manager, side by side) the board and keyboard stop fitting, so
/// the window cannot be made smaller. iPhone: nothing happens.
struct MinimumWindowSize: UIViewRepresentable {
    static let size = CGSize(width: 375, height: 600)
    func makeUIView(context: Context) -> Probe { Probe() }
    func updateUIView(_ view: Probe, context: Context) {}
    final class Probe: UIView {
        override init(frame: CGRect) { super.init(frame: frame); isUserInteractionEnabled = false; isAccessibilityElement = false }
        required init?(coder: NSCoder) { fatalError("init(coder:) is not used") }
        override func didMoveToWindow() {
            super.didMoveToWindow()
            guard UIDevice.current.userInterfaceIdiom == .pad, let scene = window?.windowScene else { return }
            scene.sizeRestrictions?.minimumSize = MinimumWindowSize.size
        }
    }
}

enum Typo {
    /// Instrument Serif (SIL OFL), bundled in App/Resources/Fonts. Falls back to the system font if missing.
    static func serif(_ size: CGFloat, relativeTo style: Font.TextStyle = .largeTitle) -> Font {
        .custom("InstrumentSerif-Regular", size: size, relativeTo: style)
    }
    static func serifItalic(_ size: CGFloat, relativeTo style: Font.TextStyle = .title3) -> Font {
        .custom("InstrumentSerif-Italic", size: size, relativeTo: style)
    }
    /// For letters that already fill the page: they follow its size, not the text size setting.
    static func serifFixed(_ size: CGFloat) -> Font { .custom("InstrumentSerif-Regular", fixedSize: size) }
    static let kicker = Font.system(size: 12, weight: .bold)
    /// Fraunces Black (SIL OFL, soft and "wonky" cut), reserved for the game's name.
    static func wordmark(_ size: CGFloat) -> Font { .custom("Fraunces-Black", fixedSize: size) }
}

/// System font at the prototype's point size that still follows the user's text size setting.
struct ScaledSystemFont: ViewModifier {
    @ScaledMetric private var size: CGFloat
    private let weight: Font.Weight
    init(size: CGFloat, weight: Font.Weight) {
        _size = ScaledMetric(wrappedValue: size, relativeTo: Self.style(for: size))
        self.weight = weight
    }
    func body(content: Content) -> some View { content.font(.system(size: size, weight: weight)) }
    /// The text style whose default size is closest, so each size grows at the system's pace.
    static func style(for size: CGFloat) -> Font.TextStyle {
        switch size {
        case ..<11.5: .caption2
        case ..<12.5: .caption
        case ..<13.5: .footnote
        case ..<15.5: .subheadline
        case ..<16.5: .callout
        case ..<19.5: .body
        case ..<21: .title3
        case ..<25: .title2
        case ..<31: .title
        default: .largeTitle
        }
    }
}

extension View {
    func scaledFont(_ size: CGFloat, _ weight: Font.Weight = .regular) -> some View {
        modifier(ScaledSystemFont(size: size, weight: weight))
    }
    /// Grows the tappable area to Apple's 44 pt minimum without changing how the control looks.
    func hitTarget() -> some View {
        frame(minWidth: 44, minHeight: 44).contentShape(Rectangle())
    }
}

/// Generators are kept and prepared, so every tap answers without the first-use delay.
@MainActor enum Haptics {
    private static let selectionGenerator = UISelectionFeedbackGenerator()
    private static let notificationGenerator = UINotificationFeedbackGenerator()
    private static let softGenerator = UIImpactFeedbackGenerator(style: .soft)
    private static let keyGenerator = UIImpactFeedbackGenerator(style: .light)
    static func selection() { selectionGenerator.selectionChanged(); selectionGenerator.prepare() }
    static func success() { notificationGenerator.notificationOccurred(.success); notificationGenerator.prepare() }
    static func failure() { notificationGenerator.notificationOccurred(.warning); notificationGenerator.prepare() }
    static func retry() { softGenerator.impactOccurred(); softGenerator.prepare() }
    /// Letter keys: a very light tap, like the system keyboard.
    static func key() { keyGenerator.impactOccurred(intensity: 0.55); keyGenerator.prepare() }
    private static let heavyGenerator = UIImpactFeedbackGenerator(style: .heavy)
    /// The found word bursting into letters.
    static func burst() { heavyGenerator.impactOccurred(); heavyGenerator.prepare() }
}

/// The "match found" sound of a live duel (App/Resources/duel-found.m4a, the same file as Android's
/// res/raw/duel_found.m4a): a rising pad, four quick notes and a "gling". Ambient: silent with the
/// ring/silent switch, mixed with music.
@MainActor enum DuelSound {
    private static var player: AVAudioPlayer?
    static func found() {
        guard !RuntimeFlags.isTesting, let url = Bundle.main.url(forResource: "duel-found", withExtension: "m4a") else { return }
        try? AVAudioSession.sharedInstance().setCategory(.ambient)
        guard let player = try? AVAudioPlayer(contentsOf: url) else { return }
        player.play()
        Self.player = player
    }
    private static var bolt: AVAudioPlayer?
    /// The lightning strikes between both players (App/Resources/duel-strike.m4a, Android's res/raw/duel_strike): the
    /// found word's own boom, deeper.
    static func strike() {
        warmWord()
        guard let bolt else { return }
        try? AVAudioSession.sharedInstance().setCategory(.ambient, options: .mixWithOthers)
        bolt.currentTime = 0
        bolt.play()
    }
    private static var word: AVAudioPlayer?
    /// The opponent found a word: the shortest of the found word's sounds, low. Loaded when the duel opens, with the lightning's.
    static func warmWord() {
        if !RuntimeFlags.isTesting, bolt == nil, let url = Bundle.main.url(forResource: "duel-strike", withExtension: "m4a") {
            bolt = try? AVAudioPlayer(contentsOf: url)
            bolt?.prepareToPlay()
        }
        guard !RuntimeFlags.isTesting, word == nil, let url = Bundle.main.url(forResource: "word-found1", withExtension: "m4a") else { return }
        word = try? AVAudioPlayer(contentsOf: url)
        word?.volume = 0.35
        word?.prepareToPlay()
    }
    static func scored() {
        warmWord()
        guard let word else { return }
        try? AVAudioSession.sharedInstance().setCategory(.ambient, options: .mixWithOthers)
        word.currentTime = 0
        word.play()
    }
    private static var emotePlayer: AVAudioPlayer?
    /// An emote's own sound (App/Resources/Emotes/<id>.mp3). One at a time: the newest takes over.
    static func emote(_ emote: DuelEmote, volume: Float) {
        guard !RuntimeFlags.isTesting, let url = EmoteArt.url(emote, "mp3"), let player = try? AVAudioPlayer(contentsOf: url) else { return }
        try? AVAudioSession.sharedInstance().setCategory(.ambient, options: .mixWithOthers)
        player.volume = volume
        player.play()
        emotePlayer = player
    }
}

/// The found word's sound (App/Resources/word-found1…8.m4a, the same files as Android's res/raw/word_found1…8):
/// Mixkit's "Christmas reveal tones" in one version per number of vowels to land (fewer notes for fewer vowels,
/// lower notes added before for more), with a soft boom (FluidR3 taiko, CC BY 3.0) where the word bursts. The
/// animation follows the sound: each vowel lands on its note (`landings`), the word bursts on the boom (`boom`).
/// Soft on purpose. Ambient: silent with the ring/silent switch, mixed with music.
@MainActor enum WordSound {
    /// When each note plays in sound n (n vowels, 1…8), from the start of its file.
    nonisolated static let landings: [[Double]] = [[0.03], [0.03, 0.274], [0.03, 0.157, 0.401], [0.03, 0.113, 0.24, 0.484],
                                                   [0.03, 0.14, 0.223, 0.35, 0.594], [0.03, 0.14, 0.25, 0.333, 0.46, 0.704],
                                                   [0.03, 0.14, 0.25, 0.36, 0.443, 0.57, 0.814], [0.03, 0.14, 0.25, 0.36, 0.47, 0.553, 0.68, 0.924]]
    /// From the last note to the boom.
    nonisolated static let boom = 0.15
    nonisolated static func version(_ vowels: Int) -> Int { min(max(vowels, 1), landings.count) }
    private static var players: [Int: AVAudioPlayer] = [:]
    /// Loads the 8 sounds once, when a game opens: playing one then starts at once (loading it at the
    /// moment the word is found made the animation skip its first images).
    static func warm() {
        // Tests: no sound. On a build machine's simulator without an audio output (Codemagic), loading or playing
        // one blocked the main thread about 90 s (HALC_ProxyIOContext::_StartIO failed), so the Sprint clock ran
        // out mid-test and the game screens never went idle (4 Dec 2026).
        guard !RuntimeFlags.isTesting, players.isEmpty else { return }
        for n in 1...landings.count {
            guard let url = Bundle.main.url(forResource: "word-found\(n)", withExtension: "m4a"),
                  let player = try? AVAudioPlayer(contentsOf: url) else { continue }
            player.prepareToPlay()
            players[n] = player
        }
    }
    static func play(vowels: Int) {
        warm()
        guard let player = players[version(vowels)] else { return }
        try? AVAudioSession.sharedInstance().setCategory(.ambient, options: .mixWithOthers)
        player.currentTime = 0
        player.play()
    }
}

/// The Sprint notes, made in code (no sound file; Android's SprintSound makes the same ones): each word
/// in a row plays a note one step higher on a bright pentatonic scale, a mistake a soft low note, ×5
/// and ×8 a small chord, a beaten record three rising notes. Ambient: silent with the ring/silent
/// switch, mixed with music.
@MainActor enum SprintSound {
    /// Steps of the scale, in semitones above C5.
    static let scale = [0, 2, 4, 7, 9, 12, 14, 16, 19, 21, 24, 26, 28]
    private static var cache: [String: Data] = [:]
    private static var players: [AVAudioPlayer] = []

    /// The n-th word in a row (1 for the first).
    static func note(_ n: Int) { play("n\(n)") { tone(pitch(n), at: 0, length: 0.35, volume: 0.16) } }
    static func chord(_ n: Int) {
        let base = scale[min(max(n, 1), scale.count) - 1] - 12
        play("c\(n)") { [0, 4, 7, 12].enumerated().flatMap { index, step in tone(hz(base + step), at: Double(index) * 0.035, length: 0.7, volume: 0.07) } }
    }
    static func record() { play("r") { [0, 4, 7, 12].enumerated().flatMap { index, step in tone(hz(step + 7), at: Double(index) * 0.09, length: 0.45, volume: 0.11) } } }
    static func miss() { play("m") { tone(150, at: 0, length: 0.25, volume: 0.18) } }

    private static func pitch(_ n: Int) -> Double { hz(scale[min(max(n, 1), scale.count) - 1]) }
    private static func hz(_ semitones: Int) -> Double { 523.25 * pow(2, Double(semitones) / 12) }

    /// One note: a sine and a soft triangle an octave up, a quick attack and a bell-like fade. The
    /// result is a list of (sample index, value) pairs mixed by `play`.
    private static func tone(_ frequency: Double, at offset: Double, length: Double, volume: Double) -> [(Int, Double)] {
        let rate = 44_100.0, start = Int(offset * rate), count = Int((length + 0.05) * rate)
        return (0..<count).map { index in
            let time = Double(index) / rate
            let envelope = time < 0.008 ? time / 0.008 : max(0, exp(log(0.0001 / 1) * (time - 0.008) / (length - 0.008)))
            let phase = 2 * frequency * time
            let triangle = 2 * abs(2 * (phase - floor(phase + 0.5))) - 1
            return (start + index, volume * envelope * (sin(2 * .pi * frequency * time) + 0.18 * triangle))
        }
    }

    private static func play(_ key: String, make: () -> [(Int, Double)]) {
        guard !RuntimeFlags.isTesting else { return }
        let data: Data
        if let cached = cache[key] {
            data = cached
        } else {
            let samples = make()
            var mix = [Double](repeating: 0, count: (samples.map(\.0).max() ?? 0) + 1)
            for (index, value) in samples { mix[index] += value }
            data = wav(mix.map { Int16(max(-1, min(1, $0)) * 32_767) })
            cache[key] = data
        }
        try? AVAudioSession.sharedInstance().setCategory(.ambient, options: .mixWithOthers)
        guard let player = try? AVAudioPlayer(data: data) else { return }
        player.play()
        players.removeAll { !$0.isPlaying }
        players.append(player)
    }

    /// 16-bit mono PCM at 44.1 kHz in a WAV container, which AVAudioPlayer reads from memory.
    private static func wav(_ samples: [Int16]) -> Data {
        var data = Data()
        func put<T>(_ value: T) { withUnsafeBytes(of: value) { data.append(contentsOf: $0) } }
        let bytes = UInt32(samples.count * 2)
        data.append(contentsOf: Array("RIFF".utf8)); put(UInt32(36 + bytes).littleEndian); data.append(contentsOf: Array("WAVEfmt ".utf8))
        put(UInt32(16).littleEndian); put(UInt16(1).littleEndian); put(UInt16(1).littleEndian)
        put(UInt32(44_100).littleEndian); put(UInt32(88_200).littleEndian); put(UInt16(2).littleEndian); put(UInt16(16).littleEndian)
        data.append(contentsOf: Array("data".utf8)); put(bytes.littleEndian)
        for sample in samples { put(sample.littleEndian) }
        return data
    }
}

enum Vowels {
    static func contains(_ character: Character) -> Bool {
        let folded = String(character).folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "fr_FR")).uppercased()
        return folded.contains { "AEIOUY".contains($0) } || "ŒÆœæ".contains(character)
    }
}

// MARK: - Background

/// Slow drifting colour blobs behind the glass, as in the prototype.
struct AmbientBackground: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var drift = false
    private struct Blob {
        var color: Color, x: CGFloat, y: CGFloat, size: CGFloat
        var dx: CGFloat, dy: CGFloat, from: CGFloat, to: CGFloat, duration: Double
    }
    /// Two cool tones only: gold belongs to the vowels.
    private let blobs = [
        Blob(color: Color(red: 0.349, green: 0.244, blue: 0.779), x: -80, y: -60, size: 360, dx: 90, dy: 140, from: 1, to: 1.25, duration: 16),
        Blob(color: Color(red: 0.0, green: 0.492, blue: 0.526), x: 170, y: 420, size: 360, dx: -110, dy: -120, from: 1.1, to: 0.9, duration: 19),
    ]
    /// Dimmer behind the game board, so the consonants are what the eye finds.
    var dimmed = false
    var body: some View {
        GeometryReader { geo in
            let scale = geo.size.width / 390
            ZStack(alignment: .topLeading) {
                RadialGradient(colors: [Palette.backgroundTop, Palette.background], center: UnitPoint(x: 0.5, y: 0), startRadius: 0, endRadius: geo.size.height * 0.7)
                ForEach(blobs.indices, id: \.self) { index in
                    let blob = blobs[index]
                    // A radial fade looks like the blurred disc of the prototype without a live blur pass every frame.
                    Circle().fill(RadialGradient(colors: [blob.color, blob.color.opacity(0.55), blob.color.opacity(0)], center: .center,
                                                 startRadius: 0, endRadius: (blob.size / 2 + 70) * scale))
                        .frame(width: (blob.size + 140) * scale, height: (blob.size + 140) * scale)
                        .padding(-70 * scale)
                        .opacity(dimmed ? 0.28 : 0.5)
                        .scaleEffect(drift ? blob.to : blob.from)
                        .offset(x: (blob.x + (drift ? blob.dx : 0)) * scale, y: (blob.y + (drift ? blob.dy : 0)) * scale)
                        .animation(reduceMotion ? nil : .easeInOut(duration: blob.duration).repeatForever(autoreverses: true), value: drift)
                }
            }
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
        .accessibilityHidden(true)
        .animation(CNSNNTheme.ease, value: dimmed)
        .onAppear { if !reduceMotion && !RuntimeFlags.isTesting && !ProcessInfo.processInfo.isLowPowerModeEnabled { drift = true } }
    }
}

// MARK: - Glass surfaces

struct GlassSurface: ViewModifier {
    var radius: CGFloat
    var padding: CGFloat
    var prominent: Bool
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    func body(content: Content) -> some View {
        let shape = RoundedRectangle(cornerRadius: radius, style: .continuous)
        content.padding(padding)
            .background {
                if reduceTransparency {
                    shape.fill(Palette.surface)
                } else if prominent {
                    shape.fill(.ultraThinMaterial)
                        .overlay(shape.fill(LinearGradient(colors: [Palette.glassTop, Palette.glassBottom], startPoint: .top, endPoint: .bottom)))
                } else {
                    shape.fill(.ultraThinMaterial.opacity(0.6)).overlay(shape.fill(Palette.fill1))
                }
            }
            .overlay(shape.strokeBorder(LinearGradient(colors: [Palette.glassHighlight, Palette.glassBorder, Palette.glassBorder], startPoint: .top, endPoint: .bottom), lineWidth: 1))
            .shadow(color: prominent ? Palette.glassShadow : .clear, radius: 20, y: 14)
    }
}

extension View {
    /// Main liquid-glass card (gradient, blur, top highlight, drop shadow).
    func glassCard(radius: CGFloat = 34, padding: CGFloat = 20) -> some View {
        modifier(GlassSurface(radius: radius, padding: padding, prominent: true))
    }
    /// Quieter frosted panel used for secondary blocks, tiles and lists.
    func glassPanel(radius: CGFloat = 26, padding: CGFloat = 18) -> some View {
        modifier(GlassSurface(radius: radius, padding: padding, prominent: false))
    }
    /// Small glass capsule (pills, chips, icon buttons). Native Liquid Glass on iOS 26 and later.
    func glassCapsule(interactive: Bool = false) -> some View {
        modifier(CapsuleGlass(interactive: interactive))
    }
}

struct CapsuleGlass: ViewModifier {
    var interactive: Bool
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    func body(content: Content) -> some View {
        if #available(iOS 26.0, *), !reduceTransparency {
            content.glassEffect(interactive ? .regular.interactive() : .regular, in: Capsule())
        } else {
            content
                .background(Capsule().fill(reduceTransparency ? AnyShapeStyle(Palette.surface) : AnyShapeStyle(.ultraThinMaterial.opacity(0.6))).overlay(Capsule().fill(Palette.fill2)))
                .overlay(Capsule().strokeBorder(LinearGradient(colors: [Palette.glassHighlight, Palette.glassBorder], startPoint: .top, endPoint: .bottom), lineWidth: 1))
        }
    }
}

// MARK: - Buttons

struct PressStyle: ButtonStyle {
    var scale: CGFloat = 0.97
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.opacity(configuration.isPressed ? 0.88 : 1)
            .scaleEffect(configuration.isPressed && !reduceMotion ? scale : 1)
            .animation(reduceMotion ? nil : CNSNNTheme.spring, value: configuration.isPressed)
    }
}

/// Gold pill, the prototype's primary action.
struct PrimaryPillStyle: ButtonStyle {
    var height: CGFloat = 56
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaledFont(17, .semibold)
            .foregroundStyle(Palette.onAccent)
            .frame(maxWidth: .infinity).frame(minHeight: height)
            .background(Capsule().fill(Palette.accent))
            .overlay(Capsule().strokeBorder(LinearGradient(colors: [.white.opacity(0.6), .clear], startPoint: .top, endPoint: .center), lineWidth: 1))
            .shadow(color: Palette.accent.opacity(isEnabled ? 0.3 : 0), radius: 15, y: 10)
            .opacity(isEnabled ? 1 : 0.4)
            .scaleEffect(configuration.isPressed && !reduceMotion ? 0.97 : 1)
            .animation(reduceMotion ? nil : CNSNNTheme.spring, value: configuration.isPressed)
    }
}

/// Glass pill, the prototype's secondary action.
struct GlassPillStyle: ButtonStyle {
    var height: CGFloat = 52
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaledFont(16, .semibold)
            .foregroundStyle(Palette.foreground)
            .frame(maxWidth: .infinity).frame(minHeight: height)
            .glassCapsule()
            .opacity(isEnabled ? 1 : 0.4)
            .scaleEffect(configuration.isPressed && !reduceMotion ? 0.97 : 1)
            .animation(reduceMotion ? nil : CNSNNTheme.spring, value: configuration.isPressed)
    }
}

struct CircleIconButton: View {
    var symbol: String
    var label: String
    var action: () -> Void
    var body: some View {
        Button { Haptics.selection(); action() } label: {
            Image(systemName: symbol).font(.system(size: 17, weight: .semibold))
                .foregroundStyle(Palette.foreground)
                .frame(width: 44, height: 44)
                .glassCapsule()
        }.buttonStyle(PressStyle(scale: 0.92)).accessibilityLabel(label)
    }
}

/// Selectable chip (categories, difficulties, filters).
struct Chip: View {
    var title: String
    var selected: Bool
    var action: () -> Void
    var body: some View {
        Button { Haptics.selection(); action() } label: {
            // One line, never squeezed: a chip that wrapped cut « Général » in two.
            Text(title).scaledFont(14, .medium).lineLimit(1).fixedSize(horizontal: true, vertical: false)
                .foregroundStyle(selected ? Palette.background : Palette.foreground)
                .padding(.horizontal, 14).frame(minHeight: 36)
                .background(Capsule().fill(selected ? Palette.foreground : Palette.fill1))
                .overlay(Capsule().strokeBorder(selected ? .clear : Palette.glassBorder, lineWidth: 1))
                .hitTarget()
        }.buttonStyle(PressStyle(scale: 0.95))
            .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

struct SectionKicker: View {
    var text: String
    var color: Color = Palette.tertiary
    var body: some View {
        Text(text.uppercased()).scaledFont(12, .bold).tracking(1.8).foregroundStyle(color)
    }
}

/// What a player can put in their avatar instead of the pseudo's initial (1.7): a CONSONNE letter or
/// pictogram. Some unlock with the Défi du jour. Same ids on Android (`AvatarSign.kt`) and in firestore.rules.
/// What a player can put in their avatar instead of the pseudo's initial: Yoyo in a pose (the duel emotes' drawings,
/// framed on the face: Resources/Emotes/avatar-<id>.png). Four are free, the others unlock with the Défi du jour.
/// Same ids on Android; firestore.rules accepts any [A-Za-z]{1,16}. An old sign (C, N, streak…) or one from a newer
/// app is unknown here and shows the initial.
enum AvatarSign {
    struct Choice: Identifiable { let id: String; let label: String; let defis: Int }
    static let all: [Choice] = [
        Choice(id: "facile", label: "Yoyo à lunettes", defis: 0), Choice(id: "mdr", label: "Yoyo mort de rire", defis: 0),
        Choice(id: "pleure", label: "Yoyo qui pleure", defis: 0), Choice(id: "respect", label: "Yoyo qui salue", defis: 0),
        Choice(id: "eureka", label: "Yoyo eurêka", defis: 3), Choice(id: "reflexion", label: "Yoyo qui réfléchit", defis: 7),
        Choice(id: "quoi", label: "Yoyo surpris", defis: 15), Choice(id: "tictac", label: "Yoyo pressé", defis: 30),
        Choice(id: "rage", label: "Yoyo en rage", defis: 50),
    ]
    /// A sign this app knows how to draw (an unknown one, from a newer app, shows the initial).
    static func valid(_ id: String?) -> String? { id.flatMap { id in all.contains { $0.id == id } ? id : nil } }
    /// Défis du jour completed (the three steps of a day), kept up to date by AppState.
    @MainActor static var defisDone = 0
    @MainActor private static var pictures: [String: UIImage] = [:]
    @MainActor static func picture(_ id: String) -> UIImage {
        if let known = pictures[id] { return known }
        let read = Bundle.main.url(forResource: "avatar-" + id, withExtension: "png", subdirectory: "Emotes")
            .flatMap { UIImage(contentsOfFile: $0.path) } ?? UIImage()
        pictures[id] = read
        return read
    }
}

struct AvatarView: View {
    var name: String
    var colorIndex: Int
    var size: CGFloat
    var sign: String? = nil
    var body: some View {
        content
            .frame(width: size, height: size)
            .background(Circle().fill(Palette.avatar(colorIndex)))
            .clipShape(Circle())
            .overlay(Circle().strokeBorder(LinearGradient(colors: [.white.opacity(0.55), .clear], startPoint: .top, endPoint: .center), lineWidth: 1.5))
            .accessibilityHidden(true)
    }
    @ViewBuilder private var content: some View {
        if let id = AvatarSign.valid(sign) {
            Image(uiImage: AvatarSign.picture(id)).resizable().scaledToFill()
        } else {
            Text(String(name.trimmingCharacters(in: .whitespaces).first ?? "?").uppercased())
                .font(.system(size: size * 0.43, weight: .bold))
                .foregroundStyle(Palette.ink)
        }
    }
}

// MARK: - Animated word (vowels slide in and out)

/// Sizes its single child to a fraction of its ideal width so a letter can collapse to nothing.
struct CollapseLayout: Layout {
    var progress: CGFloat
    var animatableData: CGFloat {
        get { progress }
        set { progress = newValue }
    }
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        guard let child = subviews.first else { return .zero }
        let size = child.sizeThatFits(.unspecified)
        return CGSize(width: size.width * progress, height: size.height)
    }
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        guard let child = subviews.first else { return }
        child.place(at: CGPoint(x: bounds.midX, y: bounds.midY), anchor: .center, proposal: ProposedViewSize(child.sizeThatFits(.unspecified)))
    }
}

/// The prototype's wordmark: consonants stay, vowels appear in gold then vanish again.
/// The cycle starts when the word appears, so the vowels always arrive in view.
/// `once`: the vowels slide in a single time and stay (opening screen).
struct VowelWord: View {
    var word: String
    var font: Font
    var delay: Double = 0
    var once = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var appeared = Date()
    var body: some View {
        TimelineView(.animation(minimumInterval: 1 / 30, paused: reduceMotion || RuntimeFlags.isTesting)) { context in
            let time = context.date.timeIntervalSince(appeared)
            HStack(spacing: 0) {
                ForEach(Array(word.enumerated()), id: \.offset) { index, character in
                    if Vowels.contains(character) {
                        let start = time - delay - Double(index) * (once ? Self.introStagger : 0.12)
                        let progress = reduceMotion || RuntimeFlags.isTesting ? 1 : (once ? Self.intro(start) : Self.progress(start))
                        CollapseLayout(progress: progress) { Text(String(character)).foregroundStyle(Palette.accent) }
                            .opacity(progress).clipped()
                    } else {
                        Text(String(character))
                    }
                }
            }.font(font).lineLimit(1).fixedSize()
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(word.capitalized)
    }
    /// Opening screen: each vowel slides in quickly, one after the other, and stays.
    static let introStagger = 0.07
    static func intro(_ time: Double) -> CGFloat {
        let t = min(max((time - 0.2) / 0.35, 0), 1)
        return CGFloat(t * t * (3 - 2 * t))
    }
    /// Opening screen length: the last vowel of `word` has settled, plus a short pause to read it.
    static func introDuration(_ word: String) -> Double {
        let last = Array(word).lastIndex(where: Vowels.contains) ?? 0
        return 0.2 + Double(last) * introStagger + 0.35 + 0.45
    }
    /// Same keyframes as the prototype's `vowelIn` (5 s cycle).
    static func progress(_ time: Double) -> CGFloat {
        let phase = (time.truncatingRemainder(dividingBy: 5) + 5).truncatingRemainder(dividingBy: 5) / 5
        func smooth(_ x: Double) -> CGFloat { let t = min(max(x, 0), 1); return CGFloat(t * t * (3 - 2 * t)) }
        switch phase {
        case ..<0.22: return 0
        case ..<0.38: return smooth((phase - 0.22) / 0.16)
        case ..<0.82: return 1
        default: return 1 - smooth((phase - 0.82) / 0.18)
        }
    }
}

/// A word with vowels highlighted in gold. One single Text, so when it shrinks to fit,
/// every letter shrinks by the same amount.
struct HighlightedWord: View {
    var word: String
    var font: Font
    /// More than one line for a phrase (Phrase du jour card); a word stays on one.
    var lines: Int = 1
    /// Watched, so a word already on screen takes the colour chosen in Profil at once (Yasin 14 Dec, build 58: the
    /// Mot du jour kept its old vowels after choosing Corail, while the champions' names changed).
    @AppStorage(CNSNNTheme.vowelColorKey) private var vowelKey = VowelColor.gold.rawValue
    var body: some View {
        let vowel = Palette.vowelColor(VowelColor.of(vowelKey))
        var styled = AttributedString()
        for character in word {
            var letter = AttributedString(String(character))
            letter.foregroundColor = Vowels.contains(character) ? vowel : Palette.foreground
            styled += letter
        }
        return Text(styled).font(font).lineLimit(lines).minimumScaleFactor(0.5)
            .accessibilityLabel(word)
    }
}

struct Toast: View {
    var text: String
    var body: some View {
        Text(text).scaledFont(14, .semibold).foregroundStyle(Palette.foreground)
            .padding(.horizontal, 18).frame(minHeight: 40)
            .background(Capsule().fill(.ultraThinMaterial).overlay(Capsule().fill(LinearGradient(colors: [Palette.sheetTop, Palette.sheetBottom], startPoint: .top, endPoint: .bottom))))
            .overlay(Capsule().strokeBorder(Palette.glassBorder, lineWidth: 1))
            .shadow(color: Palette.glassShadow, radius: 15, y: 10)
    }
}

enum Format {
    /// Time left before the next daily word, calm: "20 h", then "45 min" in the last hour.
    static func nextWord(seconds: Int) -> String {
        let s = max(0, seconds)
        return s >= 3600 ? "\(s / 3600) h" : "\(max(1, (s + 59) / 60)) min"
    }
    /// 1:05, then 1:02:05 past an hour (a daily word opened the night before and found the next evening).
    static func clock(_ ms: Int) -> String {
        let total = max(0, ms / 1000)
        if total >= 3600 { return "\(total / 3600):" + String(format: "%02d:%02d", total % 3600 / 60, total % 60) }
        return "\(total / 60):" + String(format: "%02d", total % 60)
    }
    /// A result: "1,8 s" under 10 seconds (tenths cut, never rounded up to "10,0 s"), then like clock.
    static func time(_ ms: Int) -> String {
        let t = max(0, ms)
        return t < 10_000 ? "\(t / 1000),\(t % 1000 / 100) s" : clock(t)
    }
    static func number(_ value: Int) -> String {
        value.formatted(.number.locale(Locale(identifier: "fr_FR")))
    }
    /// "0 mot trouvé", "1 mot trouvé", "459 mots trouvés" (French: plural from 2).
    static func wordsFound(_ value: Int) -> String { number(value) + (value > 1 ? " mots trouvés" : " mot trouvé") }
    /// 1er, 2e, 3e…
    static func ordinal(_ value: Int) -> String { value == 1 ? "1er" : "\(number(value))e" }
    static func seconds(_ ms: Int?) -> String { ms.map { String(format: "%.1f s", Double($0) / 1000) } ?? "—" }
    /// "Mardi 21 octobre" for a yyyy-MM-dd key.
    static func day(_ key: String) -> String {
        let text = dayText(key, "EEEE d MMMM")
        return text.prefix(1).uppercased() + text.dropFirst()
    }
    /// "14:00", in the phone's time zone.
    static func hour(_ date: Date) -> String {
        date.formatted(.dateTime.hour(.twoDigits(amPM: .omitted)).minute().locale(Locale(identifier: "fr_FR")))
    }
    /// "mardi" for a yyyy-MM-dd key.
    static func weekday(_ key: String) -> String { dayText(key, "EEEE") }
    private static func dayText(_ key: String, _ pattern: String) -> String {
        let utc = TimeZone(identifier: "UTC")
        let parser = DateFormatter(); parser.dateFormat = "yyyy-MM-dd"; parser.timeZone = utc; parser.locale = Locale(identifier: "en_US_POSIX")
        guard let date = parser.date(from: key) else { return key }
        let format = DateFormatter(); format.locale = Locale(identifier: "fr_FR"); format.timeZone = utc; format.dateFormat = pattern
        return format.string(from: date)
    }
    /// The week's words found out of its days so far: "5/7 jours", "1/3 jour".
    static func weekDays(_ week: DailyScore.Week, on day: String = DailySchedule.key()) -> String {
        "\(week.found)/\(DailyScore.dayOfWeek(day)) " + (week.found > 1 ? "jours" : "jour")
    }
}

/// 1.7.1: the background of every sheet (Classique, challenges, Profil…): night violet with a glass edge on
/// top, in place of the grey material.
struct NightSheetBackground: View {
    var body: some View {
        LinearGradient(colors: [Palette.sheetTop, Palette.sheetBottom], startPoint: .top, endPoint: .bottom)
            .overlay(alignment: .top) {
                LinearGradient(colors: [Palette.glassHighlight.opacity(0.6), .clear], startPoint: .top, endPoint: .bottom).frame(height: 1.5)
            }
            .background(.ultraThinMaterial)
            .ignoresSafeArea()
    }
}
