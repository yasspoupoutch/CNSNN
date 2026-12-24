import SwiftUI
import CNSNNCore

struct ProfileView: View {
    @Environment(AppState.self) private var state
    @AppStorage(CNSNNTheme.avatarKey) private var avatar = 0
    @AppStorage(CNSNNTheme.signKey) private var sign: String?
    @State private var editingName = false
    @State private var name = ""
    @State private var nameTitle = "Modifier le pseudo"
    @State private var account = false
    @State private var propose = false
    @State private var moderation = false
    @State private var attendance = false
    @AppStorage(Holiday.previewKey) private var holidayPreview = ""
    @State private var friends = false
    @State private var look = false
    @State private var duel = false
    @State private var help = false
    /// What opens once the community rules are accepted (a player with the automatic pseudo accepts
    /// them the first time they choose a pseudo or propose a word).
    @State private var rulesNext: RulesNext?
    enum RulesNext: Identifiable { case rename, propose; var id: Self { self } }
    /// Signature at the bottom of the profile.
    private var credits: some View {
        VStack(spacing: 6) {
            HighlightedWord(word: "CONSONNE", font: Typo.wordmark(20))
            Text("Une application créée par Poupoutch").scaledFont(13, .medium).foregroundStyle(Palette.secondary)
            Text("Version " + (Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "")).scaledFont(12).foregroundStyle(Palette.tertiary)
            // Credit asked by the licence of the found word's boom (FluidR3 taiko, CC BY 3.0).
            Text("Sons : FluidR3, Frank Wen (CC BY 3.0)").scaledFont(11).foregroundStyle(Palette.tertiary)
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .combine)
    }
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Text("Profil").scaledFont(34, .bold).tracking(-0.6)
                    .padding(.horizontal, 2).padding(.top, 6).padding(.bottom, 4).accessibilityAddTraits(.isHeader)
                // 1.7.1 (Yasin 14 Dec, mockup notes/profil/nouveau-profil.html): everything on one screen. A compact
                // header (touch the avatar for its colour and sign), the rewards as three tiles opening their sheets,
                // then two short lists; the rare settings wait in "Aide, règles et confidentialité".
                // 1.7.3 (Yasin 24 Dec, mockup notes/profil/propositions-2026-12-24.png): my player card, the one the
                // others see when they touch my pseudo. Touch the avatar for its colour and sign.
                VStack(spacing: 0) {
                    PlayerCardFace(info: myCard, badge: state.champions?.badge(state.uid ?? ""), rating: state.duels.rating,
                                   ready: state.duels.ready || state.uid == nil) {
                        Haptics.selection(); look = true
                    }
                    Text("C’est ta carte, celle que les autres voient").scaledFont(11.5).foregroundStyle(Palette.tertiary).padding(.top, 10)
                }
                .overlay(alignment: .topTrailing) {
                    Button(NameFilter.isAutomatic(state.progress.username) ? "Choisir" : "Modifier") { needingRules(.rename) }
                        .scaledFont(13, .semibold).foregroundStyle(Palette.foreground)
                        .padding(.horizontal, 12).frame(height: 32).background(Capsule().fill(Palette.fill1))
                        .accessibilityLabel(NameFilter.isAutomatic(state.progress.username) ? "Choisir mon pseudo" : "Modifier le pseudo")
                        .accessibilityIdentifier("profile.rename")
                }
                .glassCard(radius: 28, padding: 16)
                .task(id: state.uid) { await state.duels.refresh(state: state); await state.refreshFriendRequests() }
                SectionKicker(text: "Mes récompenses").padding(.horizontal, 4).padding(.top, 4)
                RewardTiles()
                SectionKicker(text: "Jouer ensemble").padding(.horizontal, 4).padding(.top, 4)
                VStack(spacing: 0) {
                    if state.wordsLeft(.duel) == 0 {
                        Button { duel = true } label: { duelRow }.accessibilityIdentifier("profile.duels")
                        Rectangle().fill(Palette.line).frame(height: 1)
                    }
                    Button { friends = true } label: { row("Mes amis", symbol: "person.2", count: state.friendRequestsIn.count) }
                        .accessibilityIdentifier("profile.friends")
                    Rectangle().fill(Palette.line).frame(height: 1)
                    Button { needingRules(.propose) } label: { row("Proposer un mot", symbol: "plus.bubble") }
                        .accessibilityIdentifier("profile.propose")
                    Rectangle().fill(Palette.line).frame(height: 1)
                    ReminderSettings(inPanel: false)
                }.glassPanel(radius: 24, padding: 0).buttonStyle(PressStyle(scale: 0.99))
                if state.isSuspended {
                    Text(AppState.suspendedText).scaledFont(14).foregroundStyle(Palette.red).glassPanel(radius: 24, padding: 18)
                }
                SectionKicker(text: "Compte et aide").padding(.horizontal, 4).padding(.top, 4)
                VStack(spacing: 0) {
                    Button { account = true } label: { row(state.isAnonymous ? "Sauvegarder mon compte" : "Mon compte", symbol: "person.crop.circle.badge.checkmark") }
                    Rectangle().fill(Palette.line).frame(height: 1)
                    Button { help = true } label: { row("Aide, règles et confidentialité", symbol: "questionmark.circle") }
                        .accessibilityIdentifier("profile.help")
                }.glassPanel(radius: 24, padding: 0).buttonStyle(PressStyle(scale: 0.99))
                if state.isAdmin {
                    SectionKicker(text: "Admin").padding(.horizontal, 4).padding(.top, 4)
                    VStack(spacing: 0) {
                        Button { moderation = true } label: { row("Modération", symbol: "checkmark.shield") }
                        Rectangle().fill(Palette.line).frame(height: 1)
                        Button { attendance = true } label: { row("Fréquentation", symbol: "chart.bar") }
                        Rectangle().fill(Palette.line).frame(height: 1)
                        // Monday's weekly result, any day (Yasin 14 Dec: in place of the holidays' preview).
                        Button { Haptics.selection(); state.weeklyResultPreview += 1 } label: {
                            row("Aperçu du champion de la semaine", symbol: "crown")
                        }.accessibilityIdentifier("profile.weeklyPreview")
                    }.glassPanel(radius: 24, padding: 0).buttonStyle(PressStyle(scale: 0.99))
                }
                Text(state.uid == nil ? "Mode local : votre progression reste sur cet iPhone." : (state.isAnonymous ? "Compte invité sauvegardé en ligne. Créez un compte pour le retrouver sur un autre iPhone." : "Compte permanent : votre progression vous suit sur tous vos appareils."))
                    .font(.footnote).foregroundStyle(Palette.tertiary).padding(.horizontal, 4)
                credits.padding(.top, 18)
            }.padding(.horizontal, 20).padding(.top, 8)
        }.tabBarInset().scrollIndicators(.hidden)
            .sheet(isPresented: $account) { AccountView() }
            .fullScreenCover(isPresented: $duel) { DuelHubView() }
            .sheet(isPresented: $propose) {
                ProposeView().padding(.top, 12).environment(\.colorScheme, .dark)
                    .presentationDetents([.large]).presentationDragIndicator(.visible)
                    .presentationBackground { NightSheetBackground() }
            }
            // "Proposer un mot" on the daily result: opens once the game has closed.
            .onChange(of: state.proposeRequest) { _, _ in
                Task { try? await Task.sleep(for: .seconds(0.7)); needingRules(.propose) }
            }
            .onChange(of: state.renameRequest) { _, _ in
                Task { try? await Task.sleep(for: .seconds(0.5)); needingRules(.rename) }
            }
            .sheet(item: $rulesNext) { next in
                CommunityRulesView(accepting: true) {
                    Task { try? await Task.sleep(for: .seconds(0.6)); open(next) }
                }
            }
            .sheet(isPresented: $moderation) { NavigationStack { ModerationView() } }
            .sheet(isPresented: $attendance) { NavigationStack { AttendanceView() } }
            .sheet(isPresented: $friends) {
                FriendsView().environment(\.colorScheme, .dark)
                    .presentationDetents([.large]).presentationDragIndicator(.visible)
                    .presentationBackground { NightSheetBackground() }
            }
            .sheet(isPresented: $look) {
                AvatarLookSheet(avatar: $avatar, sign: $sign).environment(\.colorScheme, .dark)
                    .presentationDetents([.medium]).presentationDragIndicator(.visible)
                    .presentationBackground { NightSheetBackground() }
            }
            .sheet(isPresented: $help) {
                HelpSettingsView().environment(\.colorScheme, .dark)
                    .presentationDetents([.large]).presentationDragIndicator(.visible)
                    .presentationBackground { NightSheetBackground() }
            }
            .alert(nameTitle, isPresented: $editingName) {
                TextField("Pseudo", text: $name)
                Button("Enregistrer") { Task { await state.rename(name) } }
                Button("Annuler", role: .cancel) {}
            } message: { Text("Entre 2 et 20 caractères.") }
            .task {
                state.isAdmin = (try? await state.cloud?.isAdmin()) ?? state.isAdmin
                if let uid = state.uid { state.isSuspended = (try? await state.cloud?.isSuspended(uid: uid)) ?? state.isSuspended }
            }
    }
    private func needingRules(_ next: RulesNext) {
        if state.rulesAccepted { open(next) } else { rulesNext = next }
    }
    private func open(_ next: RulesNext) {
        switch next {
        case .rename:
            let automatic = NameFilter.isAutomatic(state.progress.username)
            name = automatic ? "" : state.progress.username
            nameTitle = automatic ? "Choisir mon pseudo" : "Modifier le pseudo"
            editingName = true
        case .propose: propose = true
        }
    }
    private var myCard: PlayerCardInfo {
        let streak = state.official?.currentStreak() ?? state.progress.streak()
        return PlayerCardInfo(uid: state.uid ?? "", name: state.progress.username, avatar: avatar, sign: AvatarSign.valid(sign),
                              place: Format.wordsFound(state.wordsFound), streak: streak)
    }
    /// "Mes duels": Éclairs and tally, and the rival met most often; opens the Duel screen (its last duels and Revanche).
    private var duelRow: some View {
        let rival = state.uid.flatMap { DuelLog.rival(state.duels.log, uid: $0, now: ChallengeClock.nowMs) }
        return HStack(spacing: 14) {
            Text("⚡").font(.system(size: 17)).frame(width: 24).accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 1) {
                Text("Mes duels").scaledFont(16, .semibold).foregroundStyle(Palette.foreground)
                if let rival {
                    Text("Ton rival : \(rival.name) · \(rival.wins) · \(rival.losses)").scaledFont(12).foregroundStyle(Palette.tertiary).lineLimit(1)
                }
            }
            Spacer()
            if let line = state.duels.rating {
                Text("⚡ \(line.bolts) · \(line.wins) V · \(line.losses) D").scaledFont(13, .semibold).monospacedDigit().foregroundStyle(Palette.secondary).lineLimit(1)
            }
            Image(systemName: "chevron.right").font(.system(size: 13, weight: .semibold)).foregroundStyle(Palette.tertiary)
        }.padding(.horizontal, 18).frame(minHeight: 58).contentShape(Rectangle())
    }
    private func row(_ title: String, symbol: String, count: Int = 0) -> some View {
        HStack(spacing: 14) {
            Image(systemName: symbol).font(.system(size: 17, weight: .semibold)).foregroundStyle(Palette.secondary).frame(width: 24)
            Text(title).scaledFont(16, .semibold).foregroundStyle(Palette.foreground)
            Spacer()
            // 1.7.3: friend requests waiting.
            if count > 0 {
                Text("\(count)").scaledFont(12, .bold).foregroundStyle(Palette.onAccent).frame(minWidth: 22, minHeight: 22)
                    .background(Capsule().fill(Palette.accent)).accessibilityLabel(count > 1 ? "\(count) demandes d’ami" : "1 demande d’ami")
            }
            Image(systemName: "chevron.right").font(.system(size: 13, weight: .semibold)).foregroundStyle(Palette.tertiary)
        }.padding(.horizontal, 18).frame(minHeight: 58).contentShape(Rectangle())
    }
}
/// Profil switch for the ads measurement asked on the first screen (see AdMeasurement).
private struct PanelIf: ViewModifier {
    let on: Bool
    func body(content: Content) -> some View {
        if on { content.glassPanel(radius: 24, padding: 0) } else { content }
    }
}

/// 1.7.1: touching the avatar of Profil opens its colour and its sign (they used to fill the profile page).
struct AvatarLookSheet: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    @Binding var avatar: Int
    @Binding var sign: String?
    var body: some View {
        VStack(spacing: 18) {
            AvatarView(name: state.progress.username, colorIndex: avatar, size: 88, sign: sign)
                .shadow(color: Palette.glassShadow, radius: 18, y: 12).padding(.top, 26)
            AvatarPicker(selection: $avatar).onChange(of: avatar) { state.publishAvatar() }
            SignPicker(name: state.progress.username, color: avatar, selection: $sign).onChange(of: sign) { state.publishAvatar() }
            Button("Terminé") { dismiss() }.buttonStyle(PrimaryPillStyle(height: 52)).padding(.top, 4)
        }.padding(.horizontal, 20).padding(.bottom, 20)
    }
}

/// 1.7.1: the rare settings of Profil, together in one sheet.
struct HelpSettingsView: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    @State private var privacy = false
    @State private var rules = false
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Text("Aide, règles et confidentialité").scaledFont(24, .bold).padding(.top, 24).padding(.horizontal, 4)
                    .accessibilityAddTraits(.isHeader)
                AdMeasurementSettings()
                VStack(spacing: 0) {
                    Button {
                        dismiss()
                        Task { try? await Task.sleep(for: .seconds(0.5)); state.tutorialRequest += 1 }
                    } label: { row("Revoir le tutoriel", symbol: "questionmark.circle") }
                        .accessibilityIdentifier("profile.tutorial")
                    Rectangle().fill(Palette.line).frame(height: 1)
                    Link(destination: Support.mail) { row("Contacter le support", symbol: "envelope") }
                    Rectangle().fill(Palette.line).frame(height: 1)
                    Button { privacy = true } label: { row("Confidentialité", symbol: "hand.raised") }
                    Rectangle().fill(Palette.line).frame(height: 1)
                    Button { rules = true } label: { row("Règles de la communauté", symbol: "person.2") }
                }.glassPanel(radius: 24, padding: 0).buttonStyle(PressStyle(scale: 0.99))
                Button("Terminé") { dismiss() }.buttonStyle(PrimaryPillStyle(height: 52)).padding(.top, 6)
            }.padding(.horizontal, 20).padding(.bottom, 24)
        }
        .scrollIndicators(.hidden)
        .sheet(isPresented: $privacy) { PrivacyView() }
        .sheet(isPresented: $rules) { CommunityRulesView() }
    }
    private func row(_ title: String, symbol: String) -> some View {
        HStack(spacing: 14) {
            Image(systemName: symbol).font(.system(size: 17, weight: .semibold)).foregroundStyle(Palette.secondary).frame(width: 24)
            Text(title).scaledFont(16, .semibold).foregroundStyle(Palette.foreground)
            Spacer()
            Image(systemName: "chevron.right").font(.system(size: 13, weight: .semibold)).foregroundStyle(Palette.tertiary)
        }.padding(.horizontal, 18).frame(minHeight: 58).contentShape(Rectangle())
    }
}

struct AdMeasurementSettings: View {
    @AppStorage(AdMeasurement.key) private var answer: Bool?
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Toggle(isOn: Binding(get: { answer == true }, set: { AdMeasurement.set($0) })) {
                HStack(spacing: 14) {
                    Image(systemName: "megaphone").font(.system(size: 17, weight: .semibold)).foregroundStyle(Palette.secondary).frame(width: 24)
                    Text("Mesure des publicités").scaledFont(16, .semibold).foregroundStyle(Palette.foreground)
                }
            }
            .tint(Palette.mint).padding(.horizontal, 18).frame(minHeight: 58)
            .accessibilityIdentifier("profile.adMeasurement")
            Text("Statistiques d’utilisation envoyées à Google, et Meta prévenu de l’installation, pour savoir si nos pubs amènent de nouveaux joueurs. Ni pseudo, ni email.")
                .font(.footnote).foregroundStyle(Palette.tertiary).padding(.horizontal, 18).padding(.bottom, 14)
        }
        .glassPanel(radius: 24, padding: 0)
    }
}
/// Daily Mot du jour reminder: a local notification at the chosen time, nothing sent by a server.
struct ReminderSettings: View {
    /// false inside the "Jouer ensemble" list of Profil, which draws the panel itself.
    var inPanel = true
    @Environment(AppState.self) private var state
    @State private var enabled = Reminders.isEnabled
    @State private var time = ReminderSettings.date(minutes: Reminders.minutes)
    @State private var refused = false
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Toggle(isOn: $enabled) {
                HStack(spacing: 14) {
                    Image(systemName: "bell.badge").font(.system(size: 17, weight: .semibold)).foregroundStyle(Palette.secondary).frame(width: 24)
                    Text("Rappel du mot du jour").scaledFont(16, .semibold).foregroundStyle(Palette.foreground)
                }
            }
            .tint(Palette.mint).padding(.horizontal, 18).frame(minHeight: 58)
            if enabled {
                Rectangle().fill(Palette.line).frame(height: 1)
                DatePicker("Heure", selection: $time, displayedComponents: .hourAndMinute)
                    .scaledFont(15).foregroundStyle(Palette.secondary).padding(.horizontal, 18).frame(minHeight: 52)
            }
            if refused {
                Text("Les notifications sont désactivées pour CNSNN. Autorisez-les dans Réglages > Notifications.")
                    .font(.footnote).foregroundStyle(Palette.tertiary).padding(.horizontal, 18).padding(.bottom, 14)
            }
        }
        .modifier(PanelIf(on: inPanel))
        // The Profil tab stays alive: the reminder may have been turned on elsewhere since (the offer
        // after the first daily word), so read it again when that happens.
        .onAppear(perform: sync)
        .onChange(of: state.remindersVersion) { _, _ in sync() }
        .onChange(of: enabled) { _, on in
            guard on != Reminders.isEnabled else { return }
            Task {
                if on {
                    let allowed = await Reminders.enable()
                    refused = !allowed
                    if !allowed { enabled = false }
                } else {
                    Reminders.disable()
                }
                state.refreshGlance(force: true)
            }
        }
        .onChange(of: time) { _, value in
            let parts = Calendar.current.dateComponents([.hour, .minute], from: value)
            Reminders.minutes = (parts.hour ?? 12) * 60 + (parts.minute ?? 0)
            state.refreshGlance(force: true)
        }
    }
    private func sync() {
        if enabled != Reminders.isEnabled { enabled = Reminders.isEnabled }
        time = ReminderSettings.date(minutes: Reminders.minutes)
    }
    private static func date(minutes: Int) -> Date {
        Calendar.current.date(bySettingHour: minutes / 60, minute: minutes % 60, second: 0, of: Date()) ?? Date()
    }
}

struct AccountView: View {
    @Environment(AppState.self) private var state
    @Environment(\.dismiss) private var dismiss
    @State private var email = ""
    @State private var password = ""
    @State private var busy = false
    @State private var message: String?
    @State private var login = false
    @State private var confirmDelete = false
    @State private var deletePassword = ""
    private var trimmedEmail: String { email.trimmingCharacters(in: .whitespacesAndNewlines) }
    var body: some View {
        NavigationStack {
            Form {
                if state.cloud == nil {
                    Section { Text("Le serveur n’est pas configuré. Votre progression reste enregistrée sur cet iPhone.") }
                } else if state.uid == nil {
                    Section { Text("Le serveur est injoignable pour le moment. Réessayez une fois connecté à Internet.") }
                } else if state.isAnonymous {
                    Section {
                        Picker("Compte", selection: $login) {
                            Text("Créer un compte").tag(false)
                            Text("J’ai déjà un compte").tag(true)
                        }.pickerStyle(.segmented)
                        TextField("Email", text: $email).keyboardType(.emailAddress).textContentType(.emailAddress).textInputAutocapitalization(.never).autocorrectionDisabled()
                        SecureField(login ? "Mot de passe" : "Mot de passe (8 caractères minimum)", text: $password).textContentType(login ? .password : .newPassword)
                        Button(login ? "Se connecter" : "Créer mon compte") { authenticate() }
                            .disabled(busy || state.isBusy || trimmedEmail.isEmpty || (login ? password.isEmpty : password.count < 8))
                        if login {
                            Button("Mot de passe oublié ?") { resetPassword() }.disabled(busy || trimmedEmail.isEmpty)
                        }
                    } footer: {
                        Text(login
                             ? "Vos parties d’entraînement de cet iPhone rejoignent ce compte. Les Mots du jour joués en invité restent sur le profil invité."
                             : "Votre compte invité devient permanent : même profil, mêmes stats, mêmes propositions. Vous pourrez le retrouver sur un autre iPhone ou après une réinstallation.")
                    }
                } else {
                    Section {
                        Label(state.email ?? "Compte permanent", systemImage: "checkmark.icloud")
                        Text("Votre progression est sauvegardée en ligne et suit votre compte sur tous vos appareils.").font(.footnote).foregroundStyle(.secondary)
                        Button("Se déconnecter") {
                            do { try state.signOut(); dismiss() }
                            catch { message = CloudError.message(error) }
                        }
                    }
                }
                if let message { Section { Text(message) } }
                if state.uid != nil {
                    Section {
                        Button(state.isAnonymous ? "Supprimer mes données" : "Supprimer mon compte", role: .destructive) { confirmDelete = true }.disabled(busy)
                    } footer: {
                        Text("Supprime votre profil, vos résultats, votre place au classement, vos amis, vos signalements et vos propositions non publiées. Les cartes déjà publiées restent dans le jeu, sans votre nom. Cette action est définitive.")
                    }
                }
            }
            .navigationTitle("Votre compte")
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Fermer") { dismiss() } } }
            .overlay { if busy { ProgressView().controlSize(.large) } }
            .alert(state.isAnonymous ? "Supprimer vos données ?" : "Supprimer votre compte ?", isPresented: $confirmDelete) {
                if !state.isAnonymous { SecureField("Mot de passe", text: $deletePassword) }
                Button("Supprimer", role: .destructive) { deleteAccount() }
                Button("Annuler", role: .cancel) { deletePassword = "" }
            } message: {
                Text(state.isAnonymous ? "Toutes vos parties et propositions seront effacées." : "Saisissez votre mot de passe pour confirmer. Toutes vos données seront effacées.")
            }
        }
    }
    private func resetPassword() {
        run {
            try await state.cloud?.resetPassword(email: trimmedEmail)
            message = "Si cette adresse correspond à un compte, vous recevrez un lien pour choisir un nouveau mot de passe."
        }
    }
    private func authenticate() {
        run {
            do {
                if login { try await state.signIn(email: trimmedEmail, password: password) }
                else { try await state.createAccount(email: trimmedEmail, password: password) }
                Haptics.success()
                dismiss()
            } catch where CloudError.code(error) == .emailInUse {
                // The address already has an account: offer to sign in to it instead.
                login = true
                throw error
            }
        }
    }
    private func deleteAccount() {
        let password = state.isAnonymous ? nil : deletePassword
        deletePassword = ""
        run {
            try await state.deleteAccount(password: password)
            dismiss()
        }
    }
    private func run(_ work: @escaping () async throws -> Void) {
        guard !busy else { return }
        busy = true; message = nil
        Task {
            defer { busy = false }
            do { try await work() } catch { message = CloudError.message(error) }
        }
    }
}

/// Where players reach the person running CNSNN.
enum Support {
    static let email = "jeucnsnn@gmail.com"
    static let mail = URL(string: "mailto:" + email + "?subject=CNSNN")!
}

/// What CNSNN stores and why, readable without leaving the app.
struct PrivacyView: View {
    @Environment(\.dismiss) private var dismiss
    private let sections: [(String, String)] = [
        ("Ce que nous enregistrons", "Votre pseudo, vos parties (mots du jour, temps, indices, séries), vos propositions de cartes, vos signalements et vos amis ajoutés par code. Si vous créez un compte, votre adresse email sert uniquement à vous connecter."),
        ("Ce qui est public", "Votre pseudo et vos résultats officiels apparaissent dans les classements. Les cartes que vous proposez ne montrent pas votre nom aux autres joueurs. Votre email n’est jamais affiché."),
        ("Statistiques anonymes", "L’app compte, chaque jour, combien de téléphones l’ont ouverte et combien de parties ont été jouées dans chaque mode. Ces totaux ne contiennent ni pseudo, ni identifiant, ni appareil : personne ne peut savoir qui a joué."),
        ("Mesure des publicités (si vous l’acceptez)", "CNSNN fait un peu de publicité sur Google, Facebook et Instagram. Si vous dites oui (au premier lancement ou dans Profil), Google Analytics for Firebase envoie des statistiques anonymes d’utilisation (ouverture de l’app, durée des sessions, modèle d’iPhone, pays), et le SDK de Meta prévient Meta que l’app est installée et ouverte, pour savoir si ces pubs amènent de nouveaux joueurs. L’identifiant publicitaire n’est envoyé à Meta que si vous l’autorisez aussi dans la question d’iOS « Autoriser le suivi ». Ni pseudo, ni email. Vous pouvez dire non ou changer d’avis à tout moment (Profil, ou Réglages > Confidentialité > Suivi)."),
        ("Où sont les données", "Sur les serveurs Firebase de Google (Authentication, Cloud Firestore et, si vous l’acceptez, Analytics), et sur votre iPhone. Aucune publicité dans l’app, aucun suivi entre apps, aucune revente de données."),
        ("Notifications et widget", "Le rappel du mot du jour et le widget sont calculés sur votre iPhone : rien n’est envoyé par un serveur."),
        ("Supprimer vos données", "Profil > Mon compte > Supprimer mon compte efface votre profil, vos résultats, votre place au classement, vos amis, vos signalements et vos propositions non publiées. Les cartes déjà publiées restent dans le jeu, sans votre nom."),
        ("Nous contacter", "Pour toute question ou demande sur vos données : " + Support.email + "."),
    ]
    var body: some View {
        NavigationStack {
            List {
                ForEach(sections, id: \.0) { section in
                    VStack(alignment: .leading, spacing: 6) {
                        Text(section.0).font(.headline)
                        Text(section.1).font(.subheadline).foregroundStyle(.secondary)
                    }.padding(.vertical, 4)
                }
                Link("Politique de confidentialité complète", destination: Site.privacy)
            }
            .navigationTitle("Confidentialité")
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Fermer") { dismiss() } } }
        }
    }
}
