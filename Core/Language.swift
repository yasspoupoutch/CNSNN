import Foundation

/// The language of the words (2.0). French is the game as it has always been; English plays the
/// English cards in Classique, Sprint and Survie. The online games (Mot du jour, duels, tournaments)
/// stay French: their words are shared between players.
public enum GameLanguage: String, CaseIterable, Codable, Sendable {
    case fr, en

    /// The name shown in the language picker, in the language itself.
    public var title: String {
        switch self {
        case .fr: "Français"
        case .en: "English"
        }
    }

    /// The built-in cards of this language, for Classique.
    public var builtInCards: [Card] {
        switch self {
        case .fr: SeedCards.all + ExtraCards.all
        case .en: EnglishCards.all
        }
    }

    /// The language stored on this device, French when none was chosen or the value is unknown.
    public static func stored(_ value: String?) -> GameLanguage { value.flatMap(GameLanguage.init(rawValue:)) ?? .fr }
}
