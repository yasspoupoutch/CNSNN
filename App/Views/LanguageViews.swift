import SwiftUI
import CNSNNCore

/// 2.0: the language of the words. Closed for now: the picker only shows with `--languages`
/// (interface tests, TestFlight checks) until the English version opens to everyone.
enum LanguageGate {
    static let key = "cnsnn.language"
    /// Set once the player picked a language, so the first-launch question never comes back.
    static let chosenKey = "cnsnn.languageChosen"
    static var isOpen: Bool { ProcessInfo.processInfo.arguments.contains("--languages") }
    static var stored: GameLanguage { isOpen ? GameLanguage.stored(UserDefaults.standard.string(forKey: key)) : .fr }
    static func save(_ language: GameLanguage) {
        UserDefaults.standard.set(language.rawValue, forKey: key)
        UserDefaults.standard.set(true, forKey: chosenKey)
    }
    /// First launch only, and only while the languages are open.
    static var shouldAsk: Bool { isOpen && !UserDefaults.standard.bool(forKey: chosenKey) }
}

/// The language picker: at first launch, then from Profil > Aide, règles et confidentialité.
/// Both languages are written in their own words, so every player can read their choice.
struct LanguagePickerView: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    var body: some View {
        VStack(spacing: 18) {
            Text("Choisis ta langue\nChoose your language").scaledFont(24, .bold).multilineTextAlignment(.center)
                .padding(.top, 28).accessibilityAddTraits(.isHeader)
            VStack(spacing: 0) {
                ForEach(GameLanguage.allCases, id: \.self) { language in
                    if language != GameLanguage.allCases.first { Rectangle().fill(Palette.line).frame(height: 1) }
                    Button {
                        state.setLanguage(language)
                        dismiss()
                    } label: {
                        HStack(spacing: 14) {
                            Text(language.title).scaledFont(18, .semibold).foregroundStyle(Palette.foreground)
                            Spacer()
                            if state.language == language {
                                Image(systemName: "checkmark").font(.system(size: 16, weight: .bold)).foregroundStyle(Palette.mint)
                            }
                        }.padding(.horizontal, 18).frame(minHeight: 60).contentShape(Rectangle())
                    }
                    .accessibilityIdentifier("language." + language.rawValue)
                }
            }.glassPanel(radius: 24, padding: 0).buttonStyle(PressStyle(scale: 0.99))
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 20)
        .presentationDetents([.medium])
    }
}
