import Foundation
import CNSNNCore

protocol ProgressRepository {
    func load() throws -> CNSNNCore.Progress
    func save(_ progress: CNSNNCore.Progress) throws
}
struct LocalRepository: ProgressRepository {
    var scope: String = "guest"
    var directoryOverride: URL?
    /// 2.0: the English games are kept in their own file, apart from the French ones (same name + "-en").
    var language: GameLanguage = .fr
    private var url: URL {
        get throws {
            let directory = try directoryOverride ?? FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask, appropriateFor: nil, create: true)
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            let safeScope = scope.filter { $0.isLetter || $0.isNumber || $0 == "-" || $0 == "_" }
            return directory.appendingPathComponent("cnsnn-progress-v1-\(safeScope)\(language == .fr ? "" : "-" + language.rawValue).json")
        }
    }
    func load() throws -> CNSNNCore.Progress {
        let file = try url
        guard FileManager.default.fileExists(atPath: file.path) else { return CNSNNCore.Progress() }
        return try JSONDecoder().decode(CNSNNCore.Progress.self, from: Data(contentsOf: file))
    }
    func save(_ progress: CNSNNCore.Progress) throws {
        try JSONEncoder().encode(progress).write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }
    /// Removes this scope's file (account deletion).
    func erase() {
        guard let file = try? url else { return }
        try? FileManager.default.removeItem(at: file)
    }
}

struct MemoryRepository: ProgressRepository {
    func load() throws -> CNSNNCore.Progress { CNSNNCore.Progress() }
    func save(_ progress: CNSNNCore.Progress) throws {}
}

enum RuntimeFlags {
    static var isTesting: Bool {
        ProcessInfo.processInfo.arguments.contains("--uitesting") || ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] != nil
    }
    /// Interface tests: `--pseudo Camille` plays as a player who chose "Camille" instead of "Joueur4821".
    static var testPseudo: String? {
        let arguments = ProcessInfo.processInfo.arguments
        guard isTesting, let index = arguments.firstIndex(of: "--pseudo"), index + 1 < arguments.count else { return nil }
        return arguments[index + 1]
    }
}
