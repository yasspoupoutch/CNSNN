import SwiftUI
import UserNotifications
import CNSNNCore

@main struct CNSNNApp: App {
    @State private var state: AppState
    @Environment(\.scenePhase) private var scenePhase
    init() {
        // Configure Firebase first so AppState can see a signed-in user on the very first frame.
        if !RuntimeFlags.isTesting { FirebaseRepository.configureIfPresent(); AdMeasurement.apply() }
        // UI test of the ads question: start as a fresh install.
        if ProcessInfo.processInfo.arguments.contains("--ask-ads") { UserDefaults.standard.removeObject(forKey: AdMeasurement.key) }
        let state = AppState()
        _state = State(initialValue: state)
        // 1.7.1: a tapped daily reminder opens the Mot du jour itself, not just the app.
        NotificationRouter.shared.state = state
        UNUserNotificationCenter.current().delegate = NotificationRouter.shared
    }
    var body: some Scene {
        WindowGroup {
            RootView().environment(state).preferredColorScheme(.dark)
                .background(MinimumWindowSize().allowsHitTesting(false).accessibilityHidden(true))
                // Above this size the glass cards stop fitting on a phone screen.
                .dynamicTypeSize(...DynamicTypeSize.accessibility2)
                .tint(CNSNNTheme.accent).task { await state.connectIfConfigured() }
                // A challenge link (https://…/d/CODE as a universal link, or cnsnn://d/CODE from the web page) is
                // joined from the challenge sheet; a friend link (…/a/CODE) adds that friend. Both handlers set the
                // same code, so one firing twice is harmless.
                .onOpenURL { open($0) }
                .onContinueUserActivity(NSUserActivityTypeBrowsingWeb) { activity in
                    if let url = activity.webpageURL { open(url) }
                }
        }
        .onChange(of: scenePhase) { _, phase in
            // A new day may have started: refresh the widget and the next reminders.
            // Another device may have saved games meanwhile: merge them in.
            // Rankings on screen read again too (the list shown re-reads when the version moves).
            // Anonymous attendance: counted on return, sent on leaving.
            if phase == .active { state.noteOpen(); Task { await Reminders.startQuiet(); state.refreshGlance(force: true) }; state.rankingsVersion += 1; Task { await state.returnToApp() } }
            if phase == .background { ChallengeWatch.schedule(); state.sendUsage() }
        }
        // Friend challenges: a short check when iOS grants a background refresh (see ChallengeWatch).
        .backgroundTask(.appRefresh(ChallengeWatch.identifier)) { await ChallengeWatch.run() }
    }
    private func open(_ url: URL) {
        if let code = FriendInvite.code(in: url.absoluteString) { state.friendInviteCode = code }
        else if let code = ChallengeInvite.code(in: url.absoluteString) { state.inviteCode = code }
    }
}

/// 1.7.1 (Yasin 13 Dec): the daily reminder, tapped, opens today's Mot du jour; other notifications (friend
/// challenges) keep opening the app as before. Banners still show when the app is open.
final class NotificationRouter: NSObject, UNUserNotificationCenterDelegate {
    static let shared = NotificationRouter()
    @MainActor weak var state: AppState?
    // Completion-handler versions on purpose (1.7.2): with the async ones, iOS got its "done" back on a
    // background thread and UIKit crashed the app ("Call must be made on main thread", Crashlytics 21 Dec).
    // Here the handler is always called on the main thread.
    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
                                withCompletionHandler completionHandler: @escaping () -> Void) {
        let daily = response.notification.request.identifier.hasPrefix(Reminders.dailyPrefix)
        DispatchQueue.main.async {
            MainActor.assumeIsolated { if daily { self.state?.dailyRequest += 1 } }
            completionHandler()
        }
    }
    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification,
                                withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        DispatchQueue.main.async { completionHandler([.banner, .sound]) }
    }
}
