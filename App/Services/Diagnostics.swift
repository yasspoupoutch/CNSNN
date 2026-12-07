import Foundation
import os
import FirebaseCore
import FirebaseCrashlytics

/// Every server failure the app meets goes to Crashlytics as a non-fatal report, under a name that says where it
/// happened ("CNSNN.AppState.refreshOfficial", Yasin 5 Dec 2026: "pour que si qqn a un problème on sache d'où ça
/// vient"). Once per place and kind of error per launch, without pseudo or e-mail: only the error and its origin.
/// Expected answers (a taken pseudo, no network, a full quota already shown to the player) are not reported.
enum Diagnostics {
    private static let reported = OSAllocatedUnfairLock(initialState: Set<String>())

    static func report(_ error: Error, file: String = #fileID, line: Int = #line, function: String = #function) {
        // Before Firebase starts (tests, no configuration), Crashlytics is not ready: nothing to send.
        guard FirebaseApp.app() != nil, !(error is CancellationError) else { return }
        if let cloud = error as? CloudError, cloud != .offline { return }
        if CloudError.code(error) == .network { return }
        let underlying = error as NSError
        let place = (file.split(separator: "/").last.map(String.init) ?? file).replacingOccurrences(of: ".swift", with: "")
            + "." + (function.split(separator: "(").first.map(String.init) ?? function)
        let key = "\(place)|\(underlying.domain)|\(underlying.code)"
        let isNew = reported.withLock { $0.insert(key).inserted }
        guard isNew else { return }
        // The domain names the place, so each origin is its own issue in the Crashlytics console.
        let wrapped = NSError(domain: "CNSNN.\(place)", code: underlying.code, userInfo: [
            NSUnderlyingErrorKey: underlying,
            NSLocalizedDescriptionKey: "\(underlying.domain) \(underlying.code) à \(place) (ligne \(line))",
            "origine": "\(file):\(line)",
            "erreur": "\(underlying.domain) \(underlying.code)",
        ])
        Crashlytics.crashlytics().record(error: wrapped)
    }
}
