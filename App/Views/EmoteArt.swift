import ImageIO
import SwiftUI
import CNSNNCore

// Yoyo's emotes, made by Yasin (App/Resources/Emotes, the same files as Android's assets/emotes): <id>.png the still
// picture of the buttons, <id>.webp the animation (320 px, transparent, played once), <id>.mp3 its sound.

@MainActor enum EmoteArt {
    static func url(_ emote: DuelEmote, _ kind: String) -> URL? { Bundle.main.url(forResource: emote.id, withExtension: kind, subdirectory: "Emotes") }
    private static var pictures: [String: UIImage] = [:]
    static func picture(_ emote: DuelEmote) -> UIImage {
        if let known = pictures[emote.id] { return known }
        let read = url(emote, "png").flatMap { UIImage(contentsOfFile: $0.path) } ?? UIImage()
        pictures[emote.id] = read
        return read
    }
}

struct EmotePicture: View {
    var emote: DuelEmote
    var body: some View { Image(uiImage: EmoteArt.picture(emote)).resizable().scaledToFit().accessibilityHidden(true) }
}

/// The animation, once. With reduced motion, or if it cannot be read: the still picture.
struct EmoteMovie: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    var emote: DuelEmote
    @State private var film = EmoteFilm()
    var body: some View {
        ZStack {
            if reduceMotion || film.failed { EmotePicture(emote: emote) }
            else if let frame = film.frame { Image(decorative: frame, scale: 1).resizable().scaledToFit() }
        }
        .onAppear { if !reduceMotion { film.play(emote) } }
        .onDisappear { film.stop() }
    }
}

@MainActor @Observable final class EmoteFilm {
    private(set) var frame: CGImage?
    private(set) var failed = false
    @ObservationIgnored private var playing = 0

    func play(_ emote: DuelEmote) {
        playing += 1
        let turn = playing
        guard let url = EmoteArt.url(emote, "webp") else { failed = true; return }
        // ImageIO calls back on the main queue, one picture at a time, until `stop` or the end.
        let status = CGAnimateImageAtURLWithBlock(url as CFURL, [kCGImageAnimationLoopCount: 1] as CFDictionary) { [weak self] _, image, stop in
            nonisolated(unsafe) let picture = image
            let goesOn = MainActor.assumeIsolated { () -> Bool in
                guard let self, self.playing == turn else { return false }
                self.frame = picture
                return true
            }
            if !goesOn { stop.pointee = true }
        }
        if status != noErr { failed = true }
    }
    func stop() { playing += 1 }
}
