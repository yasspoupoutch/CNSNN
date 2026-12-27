import XCTest
@testable import CNSNNCore

final class AppNoticeTests: XCTestCase {
    private func next(_ config: AppConfig?, version: String = "1.7.2", platform: String = "ios", uid: String? = "u1",
                      today: String = "2026-12-25", updateSeen: String? = nil, seen: Set<String> = []) -> AppNotice? {
        AppNotice.next(config: config, version: version, platform: platform, uid: uid, today: today, updateSeen: updateSeen, messagesSeen: seen)
    }

    func testVersionsCompareByNumbers() {
        XCTAssertEqual(AppNotice.compare("1.7.10", "1.7.9"), 1)
        XCTAssertEqual(AppNotice.compare("1.7.2", "1.7.3"), -1)
        XCTAssertEqual(AppNotice.compare("1.8", "1.8.0"), 0)
        XCTAssertEqual(AppNotice.compare("2.0", "1.9.9"), 1)
    }

    func testNothingWithoutConfigOrWhenUpToDate() {
        XCTAssertNil(next(nil))
        XCTAssertNil(next(AppConfig()))
        XCTAssertNil(next(AppConfig(latest: "1.7.2")))
        XCTAssertNil(next(AppConfig(latest: "1.7.1", minimum: "1.7.0")))
    }

    func testSoftUpdateOncePerNewVersion() {
        let config = AppConfig(latest: "1.7.3")
        XCTAssertEqual(next(config), .update(latest: "1.7.3"))
        XCTAssertNil(next(config, updateSeen: "1.7.3"))
        XCTAssertEqual(next(AppConfig(latest: "1.7.4"), updateSeen: "1.7.3"), .update(latest: "1.7.4"))
    }

    func testForcedUpdateBelowMinimumOnly() {
        XCTAssertEqual(next(AppConfig(latest: "1.7.3", minimum: "1.7.3"), updateSeen: "1.7.3"), .forced)
        XCTAssertNil(next(AppConfig(latest: "1.7.2", minimum: "1.7.2")))
        XCTAssertNil(next(AppConfig(minimum: " ")))
    }

    func testMessageOncePerIdBeforeTheSoftUpdate() {
        let m = AppMessage(id: "noel", title: "Joyeux Noël", text: "Merci !")
        let config = AppConfig(latest: "1.7.3", message: m)
        XCTAssertEqual(next(config), .message(m))
        XCTAssertEqual(next(config, seen: ["noel"]), .update(latest: "1.7.3"))
        XCTAssertEqual(next(AppConfig(minimum: "1.7.3", message: m)), .forced)
    }

    func testMessageTargets() {
        func shows(_ m: AppMessage, version: String = "1.7.2", platform: String = "ios", uid: String? = "u1") -> Bool {
            next(AppConfig(message: m), version: version, platform: platform, uid: uid) != nil
        }
        XCTAssertTrue(shows(AppMessage(id: "a", title: "T", text: "x", platform: "ios")))
        XCTAssertFalse(shows(AppMessage(id: "a", title: "T", text: "x", platform: "android")))
        XCTAssertTrue(shows(AppMessage(id: "a", title: "T", text: "x", platform: "")))
        XCTAssertTrue(shows(AppMessage(id: "a", title: "T", text: "x", below: "1.7.3")))
        XCTAssertFalse(shows(AppMessage(id: "a", title: "T", text: "x", below: "1.7.2")))
        XCTAssertTrue(shows(AppMessage(id: "a", title: "T", text: "x", uids: ["u1", "u2"])))
        XCTAssertFalse(shows(AppMessage(id: "a", title: "T", text: "x", uids: ["u2"])))
        XCTAssertFalse(shows(AppMessage(id: "a", title: "T", text: "x", uids: ["u2"]), uid: nil))
        XCTAssertTrue(shows(AppMessage(id: "a", title: "T", text: "x", until: "2026-12-25")))
        XCTAssertFalse(shows(AppMessage(id: "a", title: "T", text: "x", until: "2026-12-24")))
        XCTAssertFalse(shows(AppMessage(id: "", title: "T", text: "x")))
        XCTAssertFalse(shows(AppMessage(id: "a", title: " ", text: "")))
    }

    func testWhatsNewOnlyWhatIsOpenAfterMessageBeforeUpdate() {
        XCTAssertNil(AppNotice.news(duelOpen: false, gridsOpen: false))
        let news = AppNotice.news(duelOpen: true, gridsOpen: false)
        XCTAssertEqual(news, .whatsNew(duel: true, grids: false))
        let call = { (config: AppConfig?) in
            AppNotice.next(config: config, version: "1.7.2", platform: "ios", uid: "u1", today: "2026-12-25",
                           updateSeen: nil, messagesSeen: [], whatsNew: news)
        }
        XCTAssertEqual(call(nil), news)
        XCTAssertEqual(call(AppConfig(latest: "1.7.3")), news)
        let message = AppMessage(id: "noel", title: "T", text: "x")
        XCTAssertEqual(call(AppConfig(message: message)), .message(message))
        XCTAssertEqual(call(AppConfig(minimum: "1.7.3")), .forced)
    }
}
