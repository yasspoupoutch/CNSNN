import Foundation

/// The language of the words (2.0). French is the game as it has always been; English plays the
/// English cards in Classique, Sprint and Survie, and its own Mot du jour, rankings and Sprint ranking,
/// apart from the French ones (Yasin 24 Dec: en_ collections, a progress of its own). Duels and
/// tournaments stay French for now.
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

    /// The language stored on this device, French when the value is unknown.
    public static func stored(_ value: String?) -> GameLanguage { value.flatMap(GameLanguage.init(rawValue:)) ?? .fr }
    /// The phone's language when the player never chose one (Yasin, 24 Dec): English phones play in English,
    /// every other phone in French.
    public static func phone(_ preferred: [String]) -> GameLanguage { preferred.first?.lowercased().hasPrefix("en") == true ? .en : .fr }
    /// The player's choice if any, else the phone's language.
    public static func resolve(stored value: String?, preferred: [String]) -> GameLanguage {
        value.flatMap(GameLanguage.init(rawValue:)) ?? phone(preferred)
    }
}
