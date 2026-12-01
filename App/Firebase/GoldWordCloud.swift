import Foundation
import FirebaseFirestore
import CNSNNCore

/// The Mot d'or of a Sunday: its consonants, category and hint (goldWords, written by tools/daily.mjs).
struct GoldPuzzle: Equatable {
    var consonants: String
    var category: String
    var hint: String
}

/// Le Mot d'or (Core/GoldWord.swift, firestore.rules goldWords / goldResults).
extension FirebaseRepository {
    private var goldStore: Firestore { Firestore.firestore() }
    func goldPuzzle(sunday: String) async throws -> GoldPuzzle? {
        guard let d = try await goldStore.collection("goldWords").document(sunday).getDocument().data(),
              let consonants = d["consonants"] as? String else { return nil }
        return GoldPuzzle(consonants: consonants, category: d["category"] as? String ?? "", hint: d["hint"] as? String ?? "")
    }
    /// The player already found this Sunday's word (a missing result is refused to read: false).
    func goldFound(uid: String, sunday: String) async -> Bool {
        (try? await goldStore.collection("goldResults").document(uid + "_" + sunday).getDocument(source: .server).exists) ?? false
    }
    /// True: found. False: wrong word (the server refuses it). Throws when the network did not answer.
    func guessGold(uid: String, sunday: String, days: [String], answer: String) async throws -> Bool {
        let ref = goldStore.collection("goldResults").document(uid + "_" + sunday)
        let data: [String: Any] = ["userId": uid, "sunday": sunday, "days": days, "answer": WordEngine.normalize(answer), "at": FieldValue.serverTimestamp()]
        do {
            guard try await Self.awaitWrite(timeout: 12, { done in ref.setData(data, completion: done) }) else { throw CloudError.offline }
            return true
        } catch where CloudError.code(error) == .permissionDenied {
            return false
        }
    }
}
