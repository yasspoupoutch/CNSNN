# CNSNN : Consonne, jeu de mots

Retrouver un mot à partir de ses seules consonnes. Un jeu de mots français sur iPhone, iPad et Android.

- **iPhone et iPad** : [CNSNN sur l'App Store](https://apps.apple.com/app/id6823569042), gratuit, iOS 17 ou plus récent.
- **Android** : [CNSNN sur Google Play](https://play.google.com/store/apps/details?id=com.poupoutch.cnsnn), gratuit, Android 8 ou plus récent.
- **Site** : https://jeuconsonne.fr

Version publiée : **1.7.1**, la même sur iOS et sur Android. La **1.7.2** est en test.

## Captures

Les captures des fiches App Store et Google Play sont prises dans l'app elle-même (simulateur iOS et émulateur Android, avec un profil et des joueurs inventés, jamais le vrai mot du jour). Elles sont sur la branche [`store-screenshots`](https://github.com/yasspoupoutch/CNSNN/tree/store-screenshots).

| | | |
|---|---|---|
| ![Une partie](https://github.com/yasspoupoutch/CNSNN/raw/store-screenshots/ios/dark/01-partie.png) | ![Le défi du jour](https://github.com/yasspoupoutch/CNSNN/raw/store-screenshots/ios/dark/02-defi.png) | ![Un duel](https://github.com/yasspoupoutch/CNSNN/raw/store-screenshots/ios/dark/03-duel.png) |
| ![La grille du jour](https://github.com/yasspoupoutch/CNSNN/raw/store-screenshots/ios/dark/04-grille.png) | ![Le classement](https://github.com/yasspoupoutch/CNSNN/raw/store-screenshots/ios/dark/05-classement.png) | ![L'accueil](https://github.com/yasspoupoutch/CNSNN/raw/store-screenshots/ios/dark/06-accueil.png) |

## Nouveautés de la 1.7.2 (en test)

- **Nouveau Duel** : un écran à lui, des **Éclairs** à gagner (+3 par victoire, un bonus contre plus fort), un classement des duels, la **revanche**, et le **Chrono 1 min** entre amis (le plus de mots en une minute). Des réactions animées de Yoyo pendant la partie. Le Duel est ouvert dès l'installation.
- **Carte joueur** : toucher un joueur dans un classement ouvre sa carte (badge, Éclairs, duels), avec **demande d'ami** et défi.
- **Photos de profil Yoyo** : la mascotte en portrait, quatre au départ, les autres gagnées avec les Défis du jour.
- **Grilles en illimité** : une nouvelle grille à chaque partie, par thème, pour s'entraîner. Elles prennent la place de Double sens sur l'accueil.
- **Défi du jour terminé** : les trois étapes se cochent une à une, avec une pluie de voyelles dorées et un son à elles. Le mot mystère de la Grille s'envole jusqu'à sa place.
- **Premiers pas** : les cinq premiers mots en Classique sont des mots simples du quotidien, « Jouer en Classique » après le Défi, et le rappel quotidien proposé dès le premier résultat.
- **Fenêtre de mise à jour** et messages de CNSNN, et une fenêtre « Du nouveau dans CNSNN ! » une fois après la mise à jour.
- Catégories des mots corrigées, Mot du jour validé même tapé très vite, et une nouvelle tentative automatique quand le serveur est plein.

## Nouveautés de la 1.7.1

- **Tutoriel jouable** : au premier lancement, on joue tout de suite trois mots de plus en plus difficiles, et le troisième apprend à utiliser l'indice.
- **Badges** : un seul badge, qui monte avec le nombre de mots du jour trouvés, visible aussi dans les classements. Un **Mot d'or de bienvenue** au troisième mot du jour trouvé.
- **Modes à débloquer** au fil des mots trouvés (Survie, puis Sprint et Double sens, puis Duel et Tournoi), avec une animation et un son.
- **Collection de catégories**, résultat de la semaine en animation et un Profil plus clair.
- Plus de 1 400 nouvelles cartes et de nouvelles catégories.

## Nouveautés de la 1.7

- **Onglet Défi** : en plus du Mot du jour, la **Grille du jour** (des mots cachés dans une grille de consonnes, retrouvés grâce à leurs indices, puis le mot mystère) et la **Phrase du jour** (un proverbe ou une expression sans ses voyelles), chacune avec son classement. Les amis passent dans Profil.
- **Thèmes de fêtes** : décors pour Noël, le Nouvel An et l'Épiphanie, les jours de la fête.
- **Couleur et avatar** au choix, visibles dans les classements.
- **Partage** du résultat du jour sans dévoiler le mot, avec le numéro du jour.
- **Tournoi en or** et étincelles sur l'écran du Mot d'or.
- Premier lancement plus court : on joue tout de suite, la question sur la mesure des publicités vient après la première partie.
- Android : réparation automatique des données après un problème de connexion, et rapports d'erreurs plus précis.

## Nouveautés de la 1.5

- Plus de 2 000 nouvelles cartes (plus de 4 800 au total), avec une difficulté recalculée selon les consonnes visibles.
- Des récompenses quand on trouve un mot : le mot éclate en confettis de ses propres lettres, avec des sons.
- Sprint : une pluie de voyelles quand on enchaîne les mots, et une animation « Nouveau record ».
- Classement : de nouvelles tuiles pour le jour, la semaine et les jours passés, et un nouveau tableau pour le tournoi de la semaine.
- Plein écran sur iPad et adaptation aux tablettes Android.
- Les expressions longues s'affichent sur plusieurs lignes sans déborder.
- Mesure facultative des installations venues des publicités, seulement si le joueur accepte.

## Technique

| | iOS | Android |
|---|---|---|
| Langage et interface | Swift 5, SwiftUI | Kotlin 2.1, Jetpack Compose |
| Système minimum | iOS 17 (iPhone et iPad) | Android 8 (API 26), cible API 36 |
| Extras | widget WidgetKit, Liquid Glass sur iOS 26 | Crashlytics |
| Mesure (facultative, avec consentement) | Firebase Analytics, sans IDFA | SDK Meta |

- **Serveur** : Firebase (Auth, Firestore, Hosting), sans Cloud Functions. La sécurité repose sur les règles Firestore, testées avec les émulateurs.
- **Contenu partagé** : les cartes et les duos sont écrits une seule fois (`Shared/*.tsv`), puis un script génère le code Swift et Kotlin.
- **Automatisation** : GitHub Actions et Codemagic compilent, testent et publient : TestFlight, App Store, Google Play, règles Firebase et site.

## Fonctionnalités

- **Mot du jour commun et secret** : le même mot pour tout le monde. L'app ne reçoit que les consonnes, le serveur vérifie chaque réponse et ne révèle le mot qu'à la fin de la partie. La difficulté suit le jour : facile le lundi et le mardi, moyen du mercredi au vendredi, difficile le week-end. Le chrono part et s'arrête sur l'horloge du serveur. Le score est le temps (+1 min avec l'indice, 10 min si raté), recalculé par les règles Firestore, une partie par jour, et une partie interrompue reprend avec son chrono d'origine. Chaque essai est compté par le serveur avant d'être vérifié : 20 essais par jour, un par seconde.
- **Résultat** : « Vous êtes le numéro 1 ! », ou Top 1 %, 5 %, 10 %, 25 % ou 50 % du jour, avec le rang (« 3e sur 120 aujourd'hui »).
- **Classements** : aujourd'hui (temps), semaine (les mots du jour manqués se rattrapent), Grille et Phrase du jour, Sprint, Duel (Éclairs), et **amis** (ajout par code de 6 caractères depuis Profil, ou par demande d'ami depuis la carte d'un joueur ; classés sur le mot du jour).
- **Défi du jour** (onglet Défi) : Mot, Grille et Phrase du jour, les mêmes pour tout le monde.
- **Classique** : plusieurs milliers de cartes intégrées et les cartes de la communauté approuvées, de nombreuses catégories et trois difficultés, sans répéter les cartes récentes.
- **Sprint** : 90 secondes, un mot après l'autre. Points selon la difficulté × combo (×1 à ×5) ; une erreur ou un mot passé remet le combo à ×1, passer coûte 5 secondes. Le chrono ne s'arrête jamais (verrouiller le téléphone ne fait pas gagner de temps) ; un Sprint interrompu par la fermeture de l'app est compté tel quel.
- **Survie** : 3 vies. Une erreur ou un mot passé coûte une vie ; une vie regagnée tous les 10 mots (3 au plus). Un niveau tous les 5 mots, avec de plus en plus de mots difficiles. Partie sauvegardée après chaque mot : on la reprend plus tard ou on l'abandonne.
- **Grilles en illimité** : une grille de consonnes 6×6 construite sur le téléphone à partir des cartes d'un thème, avec ses indices et son mot mystère. Pour s'entraîner, sans classement.
- **Double sens** (plus sur l'accueil depuis la 1.7.2) : 5 manches de deux mots aux mêmes consonnes (FRN : FARINE et FREIN), chacun avec son indice. Score selon les réponses, les erreurs et le temps.
- **Défis** : défier un ami par lien ou par code sur les mêmes cinq mots ; le plus rapide gagne.
- **Duel en direct** : contre un ami ou un joueur au hasard, au même moment, sur 5 mots, ou **Chrono 1 min** entre amis. Victoire : +3 Éclairs (+1 contre un joueur mieux classé), défaite : −1 ; trois duels comptés par jour contre la même personne. Revanche et réactions de Yoyo.
- **Tournoi de la semaine** : inscription, puis le plus rapide passe au tour suivant.
- **Records personnels** des trois modes dans Stats, synchronisés avec le compte (fusion par appareil : aucune partie perdue ni comptée deux fois). Ils n'entrent dans aucun classement.
- **Comptes** : invité automatique, puis compte e-mail sans perte de données. Connexion, mot de passe oublié, suppression du compte et de toutes ses données. Progression synchronisée entre appareils et conservée après réinstallation.
- **Propositions de cartes** : doublons impossibles (l'identifiant est le mot normalisé), 30 s entre deux propositions, 10 par 24 h, statuts en attente, approuvée ou refusée, signalements.
- **Fréquentation** (administrateurs, Profil → Fréquentation) : par jour, téléphones qui ont ouvert l’app ou joué, nouveaux appareils, parties par mode. Des totaux anonymes (`stats/{jour}`), sans nom ni identifiant ; environ une écriture par téléphone et par jour.
- **Modération** (administrateurs) : approuver ou refuser une carte, corriger son indice, sa catégorie ou sa difficulté, voir son auteur, traiter les signalements.
- **Tutoriel jouable** : au premier lancement, trois mots à jouer (PRINTEMPS avec son indice, ORANGE où l'on apprend l'indice, AVION), puis « Vous savez jouer ! ». Jamais le vrai mot du jour. « Passer » et « J'ai déjà un compte » dès le premier écran, « Revoir le tutoriel » dans Profil.
- **Rappel quotidien** : notification locale à l'heure choisie dans Profil, plus un rappel le soir si la série est en jeu.
- **Widget** écran d'accueil (petit et moyen) : mot du jour à jouer, trouvé ou raté, série et temps avant le prochain mot.
- **Design** Liquid Glass : effets natifs sur iOS 26, matériaux système sur iOS 17 à 25. Retours haptiques, Dynamic Type, cibles de 44 pt. Les réglages « Réduire les animations » et « Réduire la transparence » sont respectés.

## Versions de test

Les versions de test passent par TestFlight (workflow **CNSNN - iPhone TestFlight**) et par le test interne de Google Play (workflow **CNSNN - Google Play**, case `test_interne`). Publication sur les stores : `Docs/PUBLICATION.md`.

## Firebase

- Projet `cnsnn-9ctosy`, bundle `com.poupoutch.cnsnn`, connexions Anonyme et E-mail/mot de passe.
- La sécurité repose sur `Firebase/firestore.rules`. Pour publier les règles, lancer le workflow **CNSNN - Firebase** sur `main` avec `deploy` coché. Il utilise le secret `FIREBASE_SERVICE_ACCOUNT` et `Firebase/tools/deploy.mjs`.
- Index composites : voir `Firebase/firestore.indexes.json`. La clé du compte de service ne peut pas les créer : ils se créent dans la console Firebase.
- Nommer un administrateur : même workflow, champ `admin_uid` rempli avec l'UID du joueur.
- Détails, schéma des collections et limites : `Docs/FIREBASE.md`.

**Mots du jour secrets** : la liste (364 mots, `Firebase/daily/words*.enc.json`) n'est dans ce dépôt que chiffrée, et seul le compte de service Firebase peut la lire. Personne ne peut annoncer une victoire sans le bon mot, ni un temps plus court que celui du serveur, ni rejouer, ni truquer son total du mois. Détails dans `Docs/FIREBASE.md`.

## Site public

https://jeuconsonne.fr (aussi https://cnsnn-9ctosy.web.app) : présentation (sans APK : le plan gratuit refuse les fichiers exécutables), [règles de la communauté](https://cnsnn-9ctosy.web.app/regles), [politique de confidentialité](https://cnsnn-9ctosy.web.app/confidentialite) et [suppression de compte](https://cnsnn-9ctosy.web.app/suppression). Sources dans `Firebase/hosting`, publiées par le workflow **CNSNN - Firebase** (case `site`). Publication sur l'App Store et Google Play : `Docs/PUBLICATION.md`.

## Développer et tester

- **iOS** : ouvrir `CNSNN.xcodeproj` avec Xcode 26 ou plus récent (SDK iOS 26), schéma **CNSNN**. iOS 17 minimum, iPhone et iPad.
- **Android** : ouvrir `Android/` avec Android Studio (JDK 17). `./gradlew :core:test :app:assembleDebug` compile et teste.
- Le projet est généré par `python3 Scripts/generate_project.py`, puis vérifié par `python3 Scripts/verify_project.py`.
- **Tests des règles** (Node 22 et Java 21) : `cd Firebase && npm install && npm test`. Ils couvrent les profils, la synchro, le mot du jour, le classement, les amis, les cartes, la modération et la suppression.
- **Contenu** : `python3 Scripts/generate_content.py` vérifie `Shared/cards.tsv` et `Shared/duos.tsv` (orthographe normalisée, doublons, indices sans la réponse, mêmes consonnes pour un duo), écrit les fichiers des deux plateformes et des scénarios de jeu rejoués par les tests Swift et Kotlin. Le workflow Firebase vérifie qu'aucune carte ni aucun duo n'est un mot du jour secret.
- **Tests iOS** : workflow **CNSNN - iOS Simulator**. Il compile l'app et lance les tests unitaires, les tests de bout en bout contre les émulateurs Firebase avec les vraies règles (`Tests/Integration`) et, en option, les tests d'interface. **CNSNN - Écrans iPhone et iPad** vérifie que tout tient à l'écran.
- **Tests Android** : workflow **CNSNN - Android** (tests unitaires, tests sur émulateur avec Firebase local, petits écrans et tablettes).

## Organisation

| Dossier | Contenu |
|---|---|
| `Android/` | application Android (Kotlin, Compose) : `core/` pour le moteur, `app/` pour l'interface |
| `Core/` | moteur du jeu, cartes, planning du mot du jour, modèles, règles des modes (bibliothèque partagée avec le widget) |
| `Shared/` | cartes et duos Double sens ajoutés (TSV) : `python3 Scripts/generate_content.py` les vérifie et écrit le code Swift et Kotlin |
| `App/` | application SwiftUI : vues, état, accès Firebase, design system |
| `Widget/` | widget WidgetKit |
| `Firebase/` | règles, index, tests des règles, outils de publication |
| `Tests/` | tests unitaires, d'intégration Firebase et d'interface |
| `Store/` | textes et réglages des fiches App Store et Google Play |
| `Docs/` | architecture, Firebase, Mac/iPhone, recette |
| `Backend/` | fonctions serveur optionnelles (offre Blaze payante), non déployées |
