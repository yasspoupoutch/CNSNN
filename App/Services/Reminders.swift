import Foundation
import UserNotifications
import WidgetKit
import CNSNNCore

/// Local daily reminders for the Mot du jour (no server needed) and the home screen widget data.
@MainActor enum Reminders {
    nonisolated static let enabledKey = "reminders.enabled"
    static let minutesKey = "reminders.minutes"
    nonisolated static let dailyPrefix = "cnsnn.daily."
    private static var prefix: String { dailyPrefix }
    private static var lastGlance: Glance?

    static var isEnabled: Bool { UserDefaults.standard.bool(forKey: enabledKey) }
    /// 1.7.1 (Yasin 14 Dec, "notification discrète"): Apple's provisional authorization. Without asking anything, the
    /// reminders go quietly to the Notification Center (no sound, no banner) until the player turns the reminder on;
    /// the notification itself offers to keep or stop them. No question added.
    nonisolated static let quietKey = "reminders.quiet"
    static var isQuiet: Bool { !isEnabled && UserDefaults.standard.bool(forKey: quietKey) }
    static func startQuiet() async {
        guard !RuntimeFlags.isTesting, !isEnabled else { return }
        let center = UNUserNotificationCenter.current()
        switch await center.notificationSettings().authorizationStatus {
        case .notDetermined:
            let granted = (try? await center.requestAuthorization(options: [.alert, .sound, .badge, .provisional])) ?? false
            UserDefaults.standard.set(granted, forKey: quietKey)
        case .provisional: UserDefaults.standard.set(true, forKey: quietKey)
        default: UserDefaults.standard.set(false, forKey: quietKey)
        }
    }
    /// Minutes after midnight, 12:00 by default.
    nonisolated static let defaultMinutes = 12 * 60
    static var minutes: Int {
        get { UserDefaults.standard.object(forKey: minutesKey) as? Int ?? defaultMinutes }
        set { UserDefaults.standard.set(newValue, forKey: minutesKey) }
    }

    /// Asks for permission when needed. Returns false when the player refused notifications.
    static func enable() async -> Bool {
        let center = UNUserNotificationCenter.current()
        let settings = await center.notificationSettings()
        var allowed = [.authorized, .ephemeral].contains(settings.authorizationStatus)
        // Quiet (provisional) so far: a yes now asks Apple for the real, audible notifications.
        if settings.authorizationStatus == .notDetermined || settings.authorizationStatus == .provisional {
            allowed = (try? await center.requestAuthorization(options: [.alert, .sound, .badge])) ?? false
        }
        UserDefaults.standard.set(allowed, forKey: enabledKey)
        return allowed
    }
    static func disable() {
        UserDefaults.standard.set(false, forKey: enabledKey)
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: identifiers)
    }

    /// Refreshes the widget and the next reminders after anything that changes the day's state.
    /// `force` reschedules even when nothing changed (app back in the foreground, settings changed).
    static func update(progress: CNSNNCore.Progress, streak: Int, force: Bool = false) {
        let glance = Glance(progress: progress, streak: streak)
        guard force || glance != lastGlance else { return }
        if glance != lastGlance {
            lastGlance = glance
            glance.save()
            WidgetCenter.shared.reloadAllTimelines()
        }
        schedule(glance: glance)
    }

    private static var identifiers: [String] { (0..<15).map { prefix + String($0) } + [prefix + "evening"] }

    /// The next fourteen days at the chosen time, skipping today once played, plus an evening
    /// warning when today's game would keep a streak alive.
    private static func schedule(glance: Glance) {
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: identifiers)
        guard isEnabled || isQuiet, !RuntimeFlags.isTesting else { return }
        let now = Date()
        let calendar = Calendar.current
        let playedToday = glance.playedToday(now)
        let streak = glance.currentStreak(now)
        // 14 days ahead (1.7.1): a player who does not open the app for a week still gets the second week.
        for offset in 0..<14 {
            guard let day = calendar.date(byAdding: .day, value: offset, to: now),
                  let fire = calendar.date(bySettingHour: minutes / 60, minute: minutes % 60, second: 0, of: day),
                  fire > now, !(offset == 0 && playedToday) else { continue }
            let content = UNMutableNotificationContent()
            content.title = "N’oubliez pas le mot du jour"
            // The Mot d'or week first (no word, no letter, no hint: only the week), else the streak.
            if offset == 0, let gold = GoldWord.noonText(glance.gold(today: DailySchedule.key(now))) {
                content.body = gold
            } else if offset == 0 && streak > 0 {
                content.body = "Gardez votre série de \(streak) jour\(streak > 1 ? "s" : "") : trouvez le mot avant ce soir."
            } else {
                content.body = "Nouveau mot, nouveau classement. Serez-vous le numéro 1 aujourd’hui ?"
            }
            content.sound = .default
            add(prefix + String(offset), content, at: fire, calendar: calendar)
        }
        let gold = GoldWord.eveningText(glance.gold(today: DailySchedule.key(now)))
        if !playedToday, streak > 0 || gold != nil, let evening = calendar.date(bySettingHour: 20, minute: 0, second: 0, of: now), evening > now {
            let content = UNMutableNotificationContent()
            content.title = gold?.title ?? "Votre série est en jeu"
            content.body = gold?.body ?? "\(streak) jour\(streak > 1 ? "s" : "") d’affilée : le mot du jour s’arrête à minuit."
            content.sound = .default
            add(prefix + "evening", content, at: evening, calendar: calendar)
        }
    }
    private static func add(_ id: String, _ content: UNMutableNotificationContent, at date: Date, calendar: Calendar) {
        let parts = calendar.dateComponents([.year, .month, .day, .hour, .minute], from: date)
        let request = UNNotificationRequest(identifier: id, content: content, trigger: UNCalendarNotificationTrigger(dateMatching: parts, repeats: false))
        UNUserNotificationCenter.current().add(request)
    }
}

/// The reminder is offered once, when a game is closed after a found daily word, to every player
/// who does not have it yet (new players and those from before 1.2). Refused, it is never asked again;
/// it stays in Profil either way.
enum ReminderOffer {
    static let offeredKey = "reminders.offered"

    enum Step: Equatable {
        /// Notifications never asked: Apple's prompt alone, a yes turns the reminder on.
        case systemPrompt
        /// Notifications already allowed (friend challenges): CNSNN asks in its own words.
        case askInApp
        /// Notifications refused in Réglages: nothing to offer.
        case unavailable
    }

    static func shouldOffer(defaults: UserDefaults = .standard) -> Bool {
        guard !RuntimeFlags.isTesting else { return false }
        return isDue(defaults: defaults)
    }
    /// The rule without the test guard, so the unit tests can check it.
    static func isDue(defaults: UserDefaults) -> Bool {
        !defaults.bool(forKey: Reminders.enabledKey) && !defaults.bool(forKey: offeredKey)
    }
    static func markOffered(defaults: UserDefaults = .standard) { defaults.set(true, forKey: offeredKey) }

    static func step(for status: UNAuthorizationStatus) -> Step {
        switch status {
        case .notDetermined, .provisional: .systemPrompt
        case .denied: .unavailable
        default: .askInApp
        }
    }
    /// Marks the offer as made, then says how to make it.
    @MainActor static func start() async -> Step {
        markOffered()
        return step(for: await UNUserNotificationCenter.current().notificationSettings().authorizationStatus)
    }

    static let title = "On vous prévient chaque jour ?"
    static func message(playedAt date: Date = Date()) -> String {
        "Un petit rappel vers \(ReminderTime.label(ReminderTime.minutes(playedAt: date))) pour le mot du jour (sauf si vous l’avez déjà joué), pour garder votre série et gagner vos badges. Vous pourrez changer l’heure dans Profil."
    }
    /// "Oui, me le rappeler": at the hour the player just played, not noon (1.7.1), that is when the habit already is.
    @MainActor static func turnOn(state: AppState) async {
        Reminders.minutes = ReminderTime.minutes(playedAt: Date())
        guard await Reminders.enable() else { return }
        state.remindersVersion += 1
        state.refreshGlance(force: true)
    }
}
