import SwiftUI
import CNSNNCore

/// Looking for an opponent: a word has lost its vowels, the player touches them one after the other, then the next
/// word comes (for fun: nothing is counted anywhere). The twin of Android's DuelSearch (same numbers).
struct DuelSearchView: View {
    /// When the minute began.
    var since: Date

    @Environment(\.accessibilityReduceMotion) private var still
    @State private var start = Date()
    @State private var words = DuelWarmup.pool.shuffled()
    /// The word being completed, since when, and when each of its vowels came (seconds from `start`).
    @State private var turn = 0
    @State private var began = 0.0
    @State private var placed: [Double] = []
    @State private var wrong: (key: Character, at: Double)?

    /// Seconds between the last vowel and the next word.
    private static let next = 1.05

    var body: some View {
        TimelineView(.animation) { timeline in
            GeometryReader { geo in scene(max(0, timeline.date.timeIntervalSince(start)), size: geo.size) }
        }
        .onAppear { WordSound.warm() }
        .accessibilityIdentifier("duelSearch")
    }

    private var card: Card { words[turn % words.count] }
    private var word: String { card.wordFull.uppercased() }
    /// When the word was completed.
    private var done: Double? { placed.count == DuelWarmup.gaps(word).count ? placed.last : nil }

    private func press(_ key: Character) {
        let letters = Array(word), gaps = DuelWarmup.gaps(word), now = Date().timeIntervalSince(start)
        guard placed.count < gaps.count else { return }
        guard DuelWarmup.key(letters[gaps[placed.count]]) == key else { wrong = (key, now); Haptics.selection(); return }
        placed.append(now); wrong = nil
        guard placed.count == gaps.count else { Haptics.selection(); return }
        Haptics.success(); WordSound.play(vowels: gaps.count)
        let finished = turn
        Task {
            try? await Task.sleep(for: .seconds(Self.next))
            guard turn == finished else { return }
            turn += 1; began = Date().timeIntervalSince(start); placed = []; wrong = nil
        }
    }

    private func scene(_ t: Double, size: CGSize) -> some View {
        let w = Double(size.width), short = size.height < 560
        let leave = done.map { Self.part(t, $0 + Self.next - 0.22, $0 + Self.next) } ?? 0
        let gap = 8.0, key = min(60, (w - gap * 5) / 6)
        return VStack(spacing: 0) {
            minute.padding(.top, short ? 4 : 22)
            Spacer(minLength: 0)
            Text(card.category.rawValue).scaledFont(15, .semibold).foregroundStyle(Palette.duelFaint).opacity((still ? 1 : Self.part(t, began, began + 0.25)) * (1 - leave))
            wordRow(t, glyph: min(92, (w - 16) / (Double(word.count) * 0.60))).padding(.top, 6).offset(y: -34 * leave).opacity(1 - leave)
            Text(done == nil ? "Touchez les voyelles qui manquent" : "Bien joué !").scaledFont(15, done == nil ? .regular : .bold).foregroundStyle(done == nil ? Palette.secondary : Palette.accent)
                .multilineTextAlignment(.center).padding(.top, 18).opacity(1 - leave)
            Spacer(minLength: 0)
            // The six vowels, under the thumbs.
            HStack(spacing: gap) {
                ForEach(Array("AEIOUY"), id: \.self) { vowel in vowelKey(vowel, t: t, size: key) }
            }
            .padding(.bottom, short ? 14 : 46)
        }
        .frame(width: w, height: size.height)
    }

    private func vowelKey(_ vowel: Character, t: Double, size: Double) -> some View {
        let miss = wrong.map { $0.key == vowel ? 1 - Self.part(t, $0.at, $0.at + 0.45) : 0 } ?? 0
        let color = miss > 0 ? Palette.red : Palette.accent, shape = RoundedRectangle(cornerRadius: 18, style: .continuous)
        return Button { press(vowel) } label: {
            Text(String(vowel)).font(Typo.serif(size * 0.62)).dynamicTypeSize(.large).foregroundStyle(miss > 0 ? Palette.red : Color(red: 1, green: 0.914, blue: 0.722))
                .frame(width: size, height: size * 1.12)
                .background(shape.fill(LinearGradient(colors: [color.opacity(0.30), color.opacity(0.14)], startPoint: .top, endPoint: .bottom)))
                .overlay(shape.strokeBorder(color.opacity(0.75), lineWidth: 1.5)).contentShape(shape)
        }
        .buttonStyle(.plain).disabled(done != nil).offset(x: still ? 0 : sin(miss * 22) * 7 * miss)
        .accessibilityLabel("Voyelle \(String(vowel))")
    }

    /// The consonants in white, a gold line for each vowel to find; the vowels fall in place in gold.
    private func wordRow(_ t: Double, glyph: Double) -> some View {
        let letters = Array(word), gaps = DuelWarmup.gaps(word)
        let said = letters.indices.map { i in (gaps.firstIndex(of: i) ?? -1) < placed.count ? String(letters[i]) : "voyelle" }.joined(separator: ", ")
        return HStack(spacing: 0) {
            ForEach(letters.indices, id: \.self) { i in
                // One after the other when the word comes, then a small wave when it is complete.
                let come = still ? 1 : Self.part(t, began + Double(i) * 0.045, began + 0.3 + Double(i) * 0.045)
                let wave = done.map { still ? 0 : sin(Self.part(t, $0 + 0.1 + Double(i) * 0.04, $0 + 0.42 + Double(i) * 0.04) * .pi) } ?? 0
                ZStack {
                    if let order = gaps.firstIndex(of: i) { slot(String(letters[i]), order: order, t: t, come: come, glyph: glyph) }
                    else {
                        ZStack {
                            Text(String(letters[i])).foregroundStyle(.white)
                            Text(String(letters[i])).foregroundStyle(Palette.accent).opacity(wave)
                        }
                        .font(Typo.serif(glyph)).lineLimit(1).fixedSize().offset(y: glyph * 0.4 * (1 - Self.back(come))).opacity(come)
                    }
                }
                .frame(width: glyph * 0.60, height: glyph * 1.25).offset(y: -glyph * 0.16 * wave)
            }
        }
        .dynamicTypeSize(.large)
        .accessibilityElement(children: .ignore).accessibilityLabel("Mot à compléter : \(said)")
    }
    private func slot(_ letter: String, order: Int, t: Double, come: Double, glyph: Double) -> some View {
        let at = order < placed.count ? placed[order] : nil
        let now = order == placed.count, beat = now && !still ? 0.5 + 0.5 * sin(t * 5) : 0
        let miss = now ? wrong.map { 1 - Self.part(t, $0.at, $0.at + 0.45) } ?? 0 : 0
        let shown = at.map { 1 - Self.part(t, $0, $0 + 0.2) } ?? come, color = miss > 0 ? Palette.red : Palette.accent
        let fall = at.map { still ? 1 : Self.part(t, $0, $0 + 0.32) } ?? 0
        return ZStack {
            if now {
                RoundedRectangle(cornerRadius: glyph * 0.12, style: .continuous).fill(color.opacity(0.10 + 0.10 * beat)).frame(width: glyph * 0.52, height: glyph * 0.98)
                    .offset(x: sin(miss * 22) * 5 * miss).opacity(shown)
            }
            Capsule().fill(color.opacity(now ? 1 : 0.45)).frame(width: glyph * 0.42, height: 3.5).offset(y: glyph * 0.48).opacity(shown)
            if at != nil {
                Text(letter).font(Typo.serif(glyph)).foregroundStyle(Palette.accent).lineLimit(1).fixedSize()
                    .offset(y: -glyph * 0.75 * (1 - Self.back(fall))).opacity(min(1, fall * 3))
            }
        }
    }

    /// The search itself, above: the minute as a ring.
    private var minute: some View {
        let left = max(0, LiveDuelRules.searchMs - Int(Date().timeIntervalSince(since) * 1000))
        return HStack(spacing: 10) {
            ZStack {
                Circle().stroke(.white.opacity(0.12), lineWidth: 4)
                Circle().trim(from: 0, to: CGFloat(left) / CGFloat(LiveDuelRules.searchMs)).stroke(Palette.accent, style: StrokeStyle(lineWidth: 4, lineCap: .round)).rotationEffect(.degrees(-90))
                Text("\((left + 999) / 1000)").font(.system(size: 16, weight: .bold)).monospacedDigit()
            }
            .frame(width: 40, height: 40)
            VStack(alignment: .leading, spacing: 2) {
                Text("Recherche d’un adversaire…").scaledFont(16, .bold).fixedSize(horizontal: false, vertical: true)
                Text("Un joueur de votre niveau, si possible").scaledFont(13).foregroundStyle(Palette.duelFaint).fixedSize(horizontal: false, vertical: true)
            }
        }
        .padding(.leading, 11).padding(.trailing, 20).padding(.vertical, 10)
        .background(Capsule().fill(Palette.duelBlue.opacity(0.14))).overlay(Capsule().strokeBorder(Palette.duelBlue.opacity(0.36), lineWidth: 1))
        .accessibilityElement(children: .combine)
    }

    private static func part(_ t: Double, _ from: Double, _ to: Double) -> Double { min(max((t - from) / (to - from), 0), 1) }
    /// Goes a little too far, then comes back.
    private static func back(_ x: Double) -> Double { 1 + 2.7 * pow(x - 1, 3) + 1.7 * pow(x - 1, 2) }
}

/// The minute is over and nobody came: players who can answer within 48 hours, then searching again or a friend by link.
/// The twin of Android's DuelNobody.
struct DuelNobodyView: View {
    @Environment(AppState.self) private var state
    /// A short iPhone, or big letters: smaller Yoyo, both buttons on one line, so the players stay in sight.
    var short: Bool
    var again: () -> Void
    var invite: () -> Void
    /// Yoyo plays at once, at the player's level (no Éclairs): real players stay first, he comes only now.
    var yoyo: () -> Void
    var play: (Challenge) -> Void

    @State private var friends: [(uid: String, name: String)] = []
    @State private var sending: String?
    @State private var notice: String?

    /// One player to challenge: a last opponent (with the duel to answer), or a friend.
    private struct Foe: Identifiable {
        var id: String
        var name: String
        var line: String
        var duel: LiveDuel?
    }
    private var last: [(duel: LiveDuel, result: LiveDuel.Result)] {
        guard let uid = state.uid else { return [] }
        return DuelLog.toChallenge(state.duels.log, uid: uid, now: ChallengeClock.nowMs, revenged: state.duels.revenged)
    }
    private var foes: [Foe] {
        guard let uid = state.uid else { return [] }
        let names = state.currentNames
        let known = last.map { item in
            let other = item.duel.theirs(uid)
            let line = switch item.result { case .won: "Dernier duel gagné"; case .lost: "Prenez votre revanche"; case .draw: "Égalité au dernier duel" }
            return Foe(id: other.uid, name: names[other.uid] ?? other.name, line: line, duel: item.duel)
        }
        let met = Set(state.duels.log.map { $0.theirs(uid).uid })
        let others = friends.filter { !met.contains($0.uid) }.map { Foe(id: $0.uid, name: names[$0.uid] ?? $0.name, line: "Dans vos amis", duel: nil) }
        return Array((known + others).prefix(3))
    }

    var body: some View {
        let foes = foes
        VStack(spacing: 0) {
            GeometryReader { geo in
                ScrollView {
                    VStack(spacing: 0) {
                        if let emote = DuelEmotes.of("pleure") { EmoteMovie(emote: emote).frame(width: short ? 76 : 150, height: short ? 76 : 150).accessibilityHidden(true) }
                        Text("Personne pour l’instant").font(Typo.serifItalic(short ? 25 : 32)).multilineTextAlignment(.center).padding(.top, 4).accessibilityAddTraits(.isHeader)
                        if foes.isEmpty {
                            Text("Invitez un ami : le duel démarre dès l’ouverture du lien.").scaledFont(15).foregroundStyle(Palette.secondary).multilineTextAlignment(.center)
                                .padding(.horizontal, 24).padding(.top, 8)
                        } else {
                            Text("Défiez un joueur que vous connaissez").scaledFont(short ? 13 : 15).foregroundStyle(Palette.secondary).multilineTextAlignment(.center).padding(.top, 6)
                            VStack(spacing: 0) {
                                ForEach(foes) { foe in
                                    if foe.id != foes.first?.id { Rectangle().fill(Palette.line).frame(height: 1) }
                                    row(foe)
                                }
                            }
                            .padding(.horizontal, 14).padding(.vertical, 4)
                            .background(RoundedRectangle(cornerRadius: 24, style: .continuous).fill(Palette.duelBlue.opacity(0.14)))
                            .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).strokeBorder(Palette.duelBlue.opacity(0.36), lineWidth: 1))
                            .padding(.top, short ? 10 : 18)
                            Text(notice ?? "5 mots maintenant, 48 h pour vous répondre.").scaledFont(13).foregroundStyle(notice == nil ? Palette.duelFaint : Palette.red).multilineTextAlignment(.center)
                                .padding(.horizontal, 16).padding(.top, 10)
                        }
                    }
                    .frame(maxWidth: .infinity, minHeight: geo.size.height)
                }
                .scrollIndicators(.hidden)
            }
            Button { Haptics.selection(); yoyo() } label: { Text(DuelText.yoyoPlay).lineLimit(1).minimumScaleFactor(0.7).padding(.horizontal, 14) }
                .buttonStyle(PrimaryPillStyle()).accessibilityIdentifier("playYoyo").padding(.top, short ? 6 : 10)
            if short {
                HStack(spacing: 10) { againButton; inviteButton("Inviter un ami") }.padding(.top, 8).padding(.bottom, 4)
            } else {
                VStack(spacing: 10) { againButton; inviteButton("Inviter un ami par lien") }.padding(.top, 10).padding(.bottom, 6)
            }
        }
        .accessibilityIdentifier("duelNobody")
        .task(id: state.uid) {
            guard let uid = state.uid, last.count < 3, let cloud = state.cloud else { return }
            friends = (try? await cloud.friends(uid: uid)) ?? []
        }
    }

    private var againButton: some View {
        Button { Haptics.selection(); again() } label: { Text("Chercher encore").lineLimit(1).minimumScaleFactor(0.7).padding(.horizontal, 10) }.buttonStyle(GlassPillStyle(height: 50))
    }
    private func inviteButton(_ title: String) -> some View {
        Button { Haptics.selection(); invite() } label: { Text(title).lineLimit(1).minimumScaleFactor(0.7).padding(.horizontal, 10) }.buttonStyle(GlassPillStyle(height: 50))
    }
    private func row(_ foe: Foe) -> some View {
        HStack(spacing: 12) {
            AvatarView(name: foe.name, colorIndex: state.avatar(of: foe.id), size: 44, sign: state.sign(of: foe.id))
            VStack(alignment: .leading, spacing: 2) {
                Text(foe.name).scaledFont(16, .bold).lineLimit(1)
                Text(foe.line).scaledFont(13).foregroundStyle(Palette.duelFaint)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Button { challenge(foe) } label: {
                ZStack { if sending == foe.id { ProgressView().tint(Palette.onAccent) } else { Text("Défier").scaledFont(14, .bold).foregroundStyle(Palette.onAccent).lineLimit(1) } }
                    .padding(.horizontal, 18).frame(minHeight: 44).background(Capsule().fill(Palette.accent.opacity(sending == nil || sending == foe.id ? 1 : 0.4)))
            }
            .buttonStyle(.plain).disabled(sending != nil).accessibilityLabel("Défier \(foe.name)").accessibilityIdentifier("challengeFoe")
        }
        .padding(.vertical, 8).frame(minHeight: 60)
    }
    private func challenge(_ foe: Foe) {
        Haptics.selection(); sending = foe.id; notice = nil
        Task {
            defer { sending = nil }
            do {
                if let duel = foe.duel { play(try await state.duels.revenge(duel, state: state)) } else { play(try await state.sendChallenge(to: foe.id, name: foe.name)) }
            } catch { notice = CloudError.message(error) }
        }
    }
}
