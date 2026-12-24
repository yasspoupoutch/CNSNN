import SwiftUI
import CNSNNCore

/// Who a player card is about, from the ranking line that was touched (nothing read for it but the Éclairs).
struct PlayerCardInfo: Identifiable, Equatable {
    let uid: String
    let name: String
    var avatar: Int? = nil
    var sign: String? = nil
    /// "3e du jour", "12e de la semaine"... nil where no place makes sense.
    var place: String? = nil
    var streak = 0
    /// Known already (the Éclairs ranking): not read again.
    var rating: DuelRating? = nil
    var id: String { uid }
}

/// The player card (Yasin 24 Dec, mockup notes/profil/propositions-2026-12-24.png): touch a pseudo in a ranking and
/// their card comes up: colour and sign, badge with the Mot d'or star, Éclairs and duel tally, and "Défier" for a
/// friend or an opponent already met. One read: the player's Éclairs line.
struct PlayerCardSheet: View {
    @Environment(AppState.self) private var state
    let info: PlayerCardInfo
    @State private var rating: DuelRating?
    @State private var read = false
    @State private var asking = false
    @State private var sending = false
    @State private var message: String?
    @State private var game: Challenge?
    @State private var befriending = false

    private var isMe: Bool { info.uid == state.uid }
    private var badge: (badge: Int, sparkle: Bool)? { state.champions?.badge(info.uid) }
    /// A friend: the usual 48-hour challenge. Someone met in a duel, not a friend: the "Revanche" of the last duel with them.
    private var friend: Bool { state.rankings.friends.contains { $0.uid == info.uid } }
    private var lastDuel: LiveDuel? {
        guard let uid = state.uid else { return nil }
        return state.duels.log.first { $0.theirs(uid).uid == info.uid && !$0.cardIds.isEmpty && !state.duels.revenged.contains($0.id) }
    }
    private var canChallenge: Bool { !isMe && !state.isSuspended && (friend || lastDuel != nil) }

    var body: some View {
        VStack(spacing: 0) {
            PlayerCardFace(info: info, badge: badge, rating: rating, ready: read)
            if canChallenge {
                Button { Haptics.selection(); asking = true } label: {
                    if sending { ProgressView().tint(Palette.onAccent) } else { BoltText("⚡ Défier " + info.name, 17, .semibold, bolt: Palette.onAccent).lineLimit(1) }
                }
                .buttonStyle(PrimaryPillStyle(height: 52)).disabled(sending).padding(.top, 16)
                .accessibilityIdentifier("playerCard.challenge")
            }
            // 1.7.3 (Yasin 24 Dec): a stranger gets a friend request; once accepted, Défier works for both.
            if !isMe && !friend && !state.isSuspended && state.uid != nil {
                friendButton.padding(.top, canChallenge ? 8 : 16)
            }
            if let message {
                Text(message).scaledFont(13).foregroundStyle(Palette.secondary).multilineTextAlignment(.center).padding(.top, 10)
            }
        }
        .padding(.horizontal, 20).padding(.top, 26).padding(.bottom, 12)
        .frame(maxHeight: .infinity, alignment: .top)
        .task(id: info.uid) {
            if !isMe { await state.refreshFriendRequests() }
            if let known = info.rating { rating = known; read = true; return }
            if isMe, state.duels.ready { rating = state.duels.rating; read = true; return }
            rating = try? await state.cloud?.duelRating(uid: info.uid)
            read = true
        }
        // The clock of a 48-hour challenge starts at once: said before, with the words of "Revanche".
        .alert("Défier \(info.name) ?", isPresented: $asking) {
            Button("Jouer") { challenge() }
            Button("Annuler", role: .cancel) {}
        } message: { Text("Vous jouez 5 mots tout de suite, puis \(info.name) a 48 h pour vous répondre.") }
        .fullScreenCover(item: $game) { ChallengeGameView(challenge: $0) }
    }

    @ViewBuilder private var friendButton: some View {
        if let asked = state.friendRequestsIn.first(where: { $0.from == info.uid }) {
            Button { befriend { try await state.acceptFriendRequest(asked) } } label: { Text("Accepter la demande") }
                .buttonStyle(GlassPillStyle(height: 46)).disabled(befriending).accessibilityIdentifier("playerCard.accept")
        } else if state.friendRequestsSent.contains(where: { $0.to == info.uid }) {
            Text("Demande envoyée").scaledFont(15, .semibold).foregroundStyle(Palette.secondary).frame(height: 46)
                .accessibilityIdentifier("playerCard.sent")
        } else {
            Button { befriend { try await state.sendFriendRequest(to: info.uid, name: info.name) } } label: { Text("Ajouter en ami") }
                .buttonStyle(GlassPillStyle(height: 46)).disabled(befriending).accessibilityIdentifier("playerCard.addFriend")
        }
    }
    private func befriend(_ action: @escaping () async throws -> Void) {
        guard !befriending else { return }
        Haptics.selection(); befriending = true; message = nil
        Task {
            defer { befriending = false }
            do { try await action() } catch { message = CloudError.message(error); Haptics.retry() }
        }
    }

    private func challenge() {
        guard !sending else { return }
        sending = true; message = nil
        Task {
            defer { sending = false }
            do {
                if friend { game = try await state.sendChallenge(to: info.uid, name: info.name) }
                else if let duel = lastDuel { game = try await state.duels.revenge(duel, state: state) }
            } catch { message = CloudError.message(error); Haptics.retry() }
        }
    }
}

/// The card itself, the same for the others and at the top of my Profil ("comme les autres te voient").
struct PlayerCardFace: View {
    let info: PlayerCardInfo
    let badge: (badge: Int, sparkle: Bool)?
    let rating: DuelRating?
    /// The Éclairs have been read (before that, no "0" shown by mistake).
    var ready = true
    /// My own card in Profil: the avatar opens its colour and sign.
    var editAvatar: (() -> Void)? = nil
    var body: some View {
        VStack(spacing: 0) {
            if let editAvatar {
                Button(action: editAvatar) {
                    avatar.overlay(alignment: .bottomTrailing) {
                        Image(systemName: "pencil").font(.system(size: 12, weight: .bold)).foregroundStyle(Palette.onAccent)
                            .frame(width: 26, height: 26).background(Circle().fill(Palette.accent))
                            .overlay(Circle().stroke(Palette.background, lineWidth: 2)).offset(x: 2, y: 2)
                    }
                }
                .buttonStyle(PressStyle(scale: 0.95))
                .accessibilityLabel("Couleur et signe de l’avatar").accessibilityIdentifier("profile.avatar")
            } else { avatar }
            HStack(spacing: 6) {
                Text(info.name).scaledFont(24, .heavy).tracking(-0.4).lineLimit(1).minimumScaleFactor(0.7)
                if badge?.sparkle == true { SparklePicto(size: 16).accessibilityLabel("Mot d’or trouvé") }
            }.padding(.top, 10)
            if let line = Self.subtitle(info) {
                Text(line).scaledFont(13).foregroundStyle(Palette.secondary).lineLimit(1).minimumScaleFactor(0.8).padding(.top, 2)
            }
            HStack(spacing: 8) {
                if let badge {
                    tile { DailyBadgeImage(level: badge.badge, size: 30) } label: { DailyBadge.name(badge.badge) }
                }
                tile { BoltText(ready ? "⚡ \(rating?.bolts ?? 0)" : "⚡ …", 18, .heavy).foregroundStyle(Palette.accent).monospacedDigit() } label: { "Éclairs" }
                tile { Text("\(rating?.wins ?? 0) · \(rating?.losses ?? 0)").scaledFont(18, .heavy).monospacedDigit() } label: { "V · D en duel" }
            }.padding(.top, 14)
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: editAvatar == nil ? .combine : .contain)
    }
    private var avatar: some View {
        AvatarView(name: info.name, colorIndex: info.avatar ?? 0, size: 84, sign: info.sign).shadow(color: Palette.glassShadow, radius: 14, y: 8)
    }
    /// "3e du jour · série de 12 jours 🔥" (wording OK Yasin 24 Dec).
    static func subtitle(_ info: PlayerCardInfo) -> String? {
        let parts = [info.place, info.streak > 0 ? "série de \(info.streak) jour\(info.streak > 1 ? "s" : "") 🔥" : nil].compactMap { $0 }
        return parts.isEmpty ? nil : parts.joined(separator: " · ")
    }
    private func tile<Top: View>(@ViewBuilder _ top: () -> Top, label: () -> String) -> some View {
        VStack(spacing: 4) {
            top().frame(height: 30)
            Text(label()).scaledFont(11.5).foregroundStyle(Palette.secondary).lineLimit(1).minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity).padding(.vertical, 10).padding(.horizontal, 6)
        .glassPanel(radius: 18, padding: 0)
    }
}

extension AppState {
    /// A card for a ranking line: the colour and sign as the line shows them.
    func card(_ uid: String, name: String, avatar: Int? = nil, sign: String? = nil, place: String? = nil, streak: Int = 0) -> PlayerCardInfo {
        PlayerCardInfo(uid: uid, name: name, avatar: self.avatar(of: uid, published: avatar),
                       sign: uid == self.uid ? AvatarSign.valid(CNSNNTheme.savedSign) : self.sign(of: uid, color: avatar, published: sign),
                       place: place, streak: streak)
    }
}

extension View {
    /// The player card as a sheet, in the night style of the other sheets.
    func playerCard(_ info: Binding<PlayerCardInfo?>) -> some View {
        sheet(item: info) { info in
            PlayerCardSheet(info: info).environment(\.colorScheme, .dark)
                .presentationDetents([.height(460)]).presentationDragIndicator(.visible)
                .presentationBackground { NightSheetBackground() }
        }
    }
}
