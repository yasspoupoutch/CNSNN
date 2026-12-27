import Foundation

/// 1.7.2 (Yasin 20-21 Dec 2026): what CNSNN says to the player at launch, written by Yasin from the Firebase
/// console in one document, `meta/app`, read at most every 6 hours (same as Android's AppNotice.kt):
///
///     ios:     { latest: "1.7.3", minimum: "" }      // minimum: only for a serious bug (forced update)
///     android: { latest: "1.7.3", minimum: "" }
///     message: { id: "noel-2026", title: "...", text: "...", signature: "...", button: "...",
///                platform: "ios" | "android" (empty: both), below: "1.7.3" (only older versions),
///                uids: [...] (only these players), until: "2026-12-31" (last day shown) }
///
/// A soft update is offered once per new version; a message once per id; a forced update stays until updated.
public struct AppConfig: Codable, Equatable, Sendable {
    public var latest: String?
    public var minimum: String?
    public var message: AppMessage?
    public init(latest: String? = nil, minimum: String? = nil, message: AppMessage? = nil) {
        self.latest = latest; self.minimum = minimum; self.message = message
    }
}

public struct AppMessage: Codable, Equatable, Sendable {
    public var id: String
    public var title: String
    public var text: String
    public var signature: String?
    public var button: String?
    public var platform: String?
    public var below: String?
    public var uids: [String]?
    public var until: String?
    public init(id: String, title: String, text: String, signature: String? = nil, button: String? = nil,
                platform: String? = nil, below: String? = nil, uids: [String]? = nil, until: String? = nil) {
        self.id = id; self.title = title; self.text = text; self.signature = signature; self.button = button
        self.platform = platform; self.below = below; self.uids = uids; self.until = until
    }
}

public enum AppNotice: Equatable, Sendable {
    /// The installed version is below `minimum`: a full screen, no way around it.
    case forced
    /// A newer version is in the store, not offered yet on this phone.
    case update(latest: String)
    /// Yasin's message, not shown yet on this phone.
    case message(AppMessage)
    /// 1.7.2 (Yasin 25 Dec 2026, variant B of notes/nouveautes-maj): once, to a player who played before this
    /// version, what is new further down the home page and already open for them.
    case whatsNew(duel: Bool, grids: Bool)

    /// -1, 0 or 1: "1.7.10" is after "1.7.9"; missing parts count as 0 ("1.8" == "1.8.0").
    public static func compare(_ a: String, _ b: String) -> Int {
        let x = a.split(separator: ".").map { Int($0.trimmingCharacters(in: .whitespaces)) ?? 0 }
        let y = b.split(separator: ".").map { Int($0.trimmingCharacters(in: .whitespaces)) ?? 0 }
        for i in 0..<max(x.count, y.count) {
            let l = i < x.count ? x[i] : 0, r = i < y.count ? y[i] : 0
            if l != r { return l < r ? -1 : 1 }
        }
        return 0
    }

    /// What to show now, if anything. `platform` is "ios" or "android"; `today` is yyyy-MM-dd;
    /// `updateSeen` the last version offered on this phone; `messagesSeen` the ids already shown;
    /// `whatsNew` the news still to show on this phone (needs no `meta/app`), after a message, before an update.
    public static func next(config: AppConfig?, version: String, platform: String, uid: String?, today: String,
                            updateSeen: String?, messagesSeen: Set<String>, whatsNew: AppNotice? = nil) -> AppNotice? {
        guard let config, !version.isEmpty else { return whatsNew }
        if let minimum = config.minimum?.trimmed, !minimum.isEmpty, compare(version, minimum) < 0 { return .forced }
        if let message = config.message, shows(message, version: version, platform: platform, uid: uid, today: today),
           !messagesSeen.contains(message.id) { return .message(message) }
        if let whatsNew { return whatsNew }
        if let latest = config.latest?.trimmed, !latest.isEmpty, compare(version, latest) < 0, updateSeen != latest {
            return .update(latest: latest)
        }
        return nil
    }

    /// The news to show to a player who played before 1.7.2: only what is open for them, nothing if neither is.
    public static func news(duelOpen: Bool, gridsOpen: Bool) -> AppNotice? {
        duelOpen || gridsOpen ? .whatsNew(duel: duelOpen, grids: gridsOpen) : nil
    }

    static func shows(_ m: AppMessage, version: String, platform: String, uid: String?, today: String) -> Bool {
        guard !m.id.trimmed.isEmpty, !m.title.trimmed.isEmpty || !m.text.trimmed.isEmpty else { return false }
        if let p = m.platform?.trimmed.lowercased(), !p.isEmpty, p != platform { return false }
        if let below = m.below?.trimmed, !below.isEmpty, compare(version, below) >= 0 { return false }
        if let uids = m.uids, !uids.isEmpty, !(uid.map(uids.contains) ?? false) { return false }
        if let until = m.until?.trimmed, !until.isEmpty, today > until { return false }
        return true
    }
}

private extension String {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
}
