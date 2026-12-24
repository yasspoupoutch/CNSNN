import SwiftUI
import CNSNNCore

/// 1.7.2 (Yasin 20-21 Dec 2026, notes/mise-a-jour): what CNSNN says at launch, from `meta/app` (Core/AppNotice.swift).
/// A new version or Yasin's message: a card from the bottom, once. A forced update: the whole screen, no way around it.
struct AppNoticeView: View {
    let notice: AppNotice
    var close: () -> Void
    @Environment(\.openURL) private var openURL
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var shown = false

    var body: some View {
        ZStack(alignment: .bottom) {
            if case .forced = notice {
                LinearGradient(colors: [Palette.backgroundTop, Palette.background], startPoint: .top, endPoint: .bottom).ignoresSafeArea()
                content.padding(.horizontal, 28).frame(maxHeight: .infinity)
            } else {
                Palette.dim.ignoresSafeArea().opacity(shown ? 1 : 0).onTapGesture { done() }
                content
                    .padding(.horizontal, 22).padding(.top, 22).padding(.bottom, 26)
                    .frame(maxWidth: .infinity)
                    .background(UnevenRoundedRectangle(topLeadingRadius: 30, topTrailingRadius: 30, style: .continuous)
                        .fill(LinearGradient(colors: [Palette.sheetTop, Palette.sheetBottom], startPoint: .top, endPoint: .bottom))
                        .overlay(UnevenRoundedRectangle(topLeadingRadius: 30, topTrailingRadius: 30, style: .continuous).strokeBorder(Palette.glassBorder, lineWidth: 1))
                        .ignoresSafeArea(edges: .bottom))
                    .offset(y: shown ? 0 : 500)
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("appNotice")
        .onAppear { withAnimation(reduceMotion ? nil : CNSNNTheme.spring) { shown = true } }
    }

    private var content: some View {
        VStack(spacing: 8) {
            yoyo
            Text(title).scaledFont(22, .heavy).foregroundStyle(Palette.foreground).multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
            if !text.isEmpty {
                Text(text).scaledFont(15).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if case .message(let message) = notice, let signature = message.signature, !signature.isEmpty {
                Text(signature).scaledFont(13).foregroundStyle(Palette.tertiary)
            }
            VStack(spacing: 4) {
                Button { Haptics.selection(); primary() } label: { Text(button) }
                    .buttonStyle(PrimaryPillStyle(height: 50)).accessibilityIdentifier("appNotice.primary")
                if case .update = notice {
                    Button { done() } label: { Text("Plus tard").scaledFont(14).foregroundStyle(Palette.secondary).frame(minHeight: 44) }
                        .buttonStyle(PressStyle()).accessibilityIdentifier("appNotice.later")
                }
            }
            .padding(.top, 12)
        }
        .frame(maxWidth: 420)
    }

    private var yoyo: some View {
        let id: String = { if case .update = notice { return "facile" }; return "eureka" }()
        return Group {
            if let emote = DuelEmotes.all.first(where: { $0.id == id }) { EmotePicture(emote: emote) }
        }
        .frame(width: notice == .forced ? 130 : 96, height: notice == .forced ? 130 : 96)
    }
    private var title: String {
        switch notice {
        case .forced: return "Une nouvelle version vous attend"
        case .update: return "Nouvelle version de CNSNN"
        case .message(let m): return m.title
        }
    }
    private var text: String {
        switch notice {
        case .forced: return "Mettez CNSNN à jour pour continuer à jouer. Votre progression est gardée."
        case .update: return "Elle est prête dans le store, avec plein de nouveautés."
        case .message(let m): return m.text
        }
    }
    private var button: String {
        switch notice {
        case .forced, .update: return "Mettre à jour"
        case .message(let m): return (m.button?.isEmpty == false ? m.button : nil) ?? "Super !"
        }
    }
    private func primary() {
        switch notice {
        case .forced: openURL(Site.appStore)
        case .update: openURL(Site.appStore); close()
        case .message: done()
        }
    }
    private func done() {
        guard notice != .forced else { return }
        withAnimation(reduceMotion ? nil : CNSNNTheme.ease) { shown = false }
        Task { try? await Task.sleep(for: .seconds(0.25)); close() }
    }
}
