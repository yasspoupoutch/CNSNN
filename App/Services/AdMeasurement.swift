import Foundation
import FirebaseCore
import FirebaseAnalytics
import FacebookCore
import AppTrackingTransparency

/// Lets Google Ads count the installs that come from CNSNN's ads, only if the player said yes.
/// Minimal on purpose: FirebaseAnalyticsCore (no advertising identifier, no AdSupport, no ATT prompt),
/// IDFV and ad personalisation off in Info.plist, collection off until the answer, and no custom event:
/// only Firebase's automatic ones (first_open, sessions). Installs are then matched by Google with
/// GoogleAdsOnDeviceConversion (matching done on the iPhone, no identifier leaves it; without it an
/// iPhone install can't be linked to the ad click and Google Ads shows 0), Apple's SKAdNetwork and its estimates.
///
/// Meta (Facebook, Instagram) ads too, since 1.7 (Yasin, 6 Dec): the Meta SDK starts only after this same yes, and
/// iOS then asks its own "Autoriser le suivi ?" (without it, iOS blocks what Meta needs). The advertising identifier
/// goes to Meta only if the player also allows that second question. A no to the first question: no second one.
enum AdMeasurement {
    /// No value: never asked. true / false: the player's answer (changeable in Profil).
    static let key = "cnsnn.adMeasurement"
    static var answer: Bool? { UserDefaults.standard.object(forKey: key) as? Bool }
    static var isOn: Bool { answer == true }
    /// Only new players are asked, once, on the first screen; others can turn it on in Profil.
    static var shouldAsk: Bool {
        answer == nil && (!RuntimeFlags.isTesting || ProcessInfo.processInfo.arguments.contains("--ask-ads"))
    }
    static let question = "CNSNN fait un peu de publicité. Pour savoir si elle amène de nouveaux joueurs, l’app peut envoyer des statistiques d’utilisation à Google et prévenir Meta (Facebook, Instagram) quand elle est installée et ouverte. Ni pseudo, ni email. Vous pourrez changer d’avis dans Profil."
    static func set(_ on: Bool) {
        let wasOn = isOn
        UserDefaults.standard.set(on, forKey: key)
        apply()
        // A yes: iOS's own tracking question, once the alert is gone (it shows only while the app is active).
        if on && !RuntimeFlags.isTesting && ATTrackingManager.trackingAuthorizationStatus == .notDetermined {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) {
                ATTrackingManager.requestTrackingAuthorization { _ in DispatchQueue.main.async { apply() } }
            }
        }
        // Turning it off also wipes what Analytics kept on this iPhone.
        if wasOn && !on && FirebaseApp.app() != nil { Analytics.resetAnalyticsData() }
    }
    /// At launch (after FirebaseApp.configure) and whenever the answer changes.
    static func apply() {
        guard !RuntimeFlags.isTesting else { return }
        applyMeta()
        guard FirebaseApp.app() != nil else { return }
        let status: ConsentStatus = isOn ? .granted : .denied
        Analytics.setConsent([.analyticsStorage: status, .adStorage: status, .adUserData: status, .adPersonalization: .denied])
        Analytics.setAnalyticsCollectionEnabled(isOn)
    }

    /// Meta: started only after the yes; the advertising identifier only if iOS's tracking question was allowed too.
    private static func applyMeta() {
        let allowed = ATTrackingManager.trackingAuthorizationStatus == .authorized
        Settings.shared.isAutoLogAppEventsEnabled = isOn
        Settings.shared.isAdvertiserIDCollectionEnabled = isOn && allowed
        guard isOn else { return }
        ApplicationDelegate.shared.initializeSDK()
        AppEvents.shared.activateApp()
    }
}
