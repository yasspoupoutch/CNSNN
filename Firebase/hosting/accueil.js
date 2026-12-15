// Home page: the website on a computer, the app's home screen on a phone, and the Mot du jour in both.
// The game is the same as in the apps (CloudRepository.kt / FirebaseRepository.swift): the session is
// timed by the server, every guess is counted before it is checked, and a win is accepted only if it
// names the word (firestore.rules). A visitor plays with an anonymous account and no profile
// (`web: true`): never ranked, today only. Nothing is read and no account is made before a tap.
import { initializeApp } from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-app.js';
import { getAuth, signInAnonymously, connectAuthEmulator } from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-auth.js';
import {
  getFirestore, connectFirestoreEmulator, doc, getDoc, setDoc, updateDoc, collection, query, where, limit, getDocs, runTransaction, serverTimestamp,
} from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-firestore.js';
import { normalize, dayKey, formatTime, hintCost, highlightVowels } from './mot-du-jour-core.mjs';

const $ = (id) => document.getElementById(id);
const MAX_GUESSES = 20;
const APP_STORE = 'https://apps.apple.com/app/id6823569042';
const PLAY = 'https://play.google.com/store/apps/details?id=com.poupoutch.cnsnn';
const phone = matchMedia('(max-width: 760px)');
const ua = navigator.userAgent;
const iOS = /iPhone|iPad|iPod/.test(ua) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
const android = /android/i.test(ua);

let db, auth, uid, day, session = null, puzzle = {}, letterCount = 1, busy = false, clock = null, offsetMs = 0, nextTimer = null;
const state = { vowels: '', sentence: '', shown: '', word: '' };

const say = (text = '') => { $('status').textContent = text; };
const show = (id) => { for (const s of ['intro', 'play', 'done']) $(s).hidden = s !== id; };

// ---- Layout: the game sits in the website's hero on a computer, full screen over the app on a phone.
function layout() {
  const input = $('answer');
  if (phone.matches) {
    document.body.append($('game'));
    // The page's own keyboard, as in the app: the phone's keyboard stays closed.
    input.readOnly = true; input.setAttribute('inputmode', 'none');
  } else {
    $('deskSlot').append($('game'));
    document.body.classList.remove('playing');
    input.readOnly = false; input.removeAttribute('inputmode');
  }
}
phone.addEventListener('change', layout);
layout();

// ---- Firebase, only when needed. The emulators are for the tests (tests/web-daily.e2e.mjs).
async function connect() {
  if (db) return;
  const config = await (await fetch('/__/firebase/init.json')).json();
  const app = initializeApp(config);
  db = getFirestore(app); auth = getAuth(app);
  if (location.hostname === 'localhost' && new URLSearchParams(location.search).has('emulateurs')) {
    connectFirestoreEmulator(db, '127.0.0.1', 8080); connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
  }
  await auth.authStateReady();
}
const ref = () => doc(db, 'dailySessions', `${uid}_${day}`);
// A query, not a direct read: the rules refuse to read a session that does not exist yet.
async function mySession() {
  const q = query(collection(db, 'dailySessions'), where('userId', '==', uid), where('day', '==', day), limit(1));
  const d = (await getDocs(q)).docs[0];
  if (!d) return null;
  const s = d.data();
  return { ...s, startedAt: s.startedAt.toMillis(), finishedAt: s.finishedAt?.toMillis() };
}

// ---- Clock: from the server start, plus the hints' time, as in the app.
const tick = () => { $('chrono').textContent = formatTime(Date.now() + offsetMs - session.startedAt + hintCost(session)); };

// ---- The app's AZERTY keyboard (phone); the vowels light up in gold after the first hint.
function drawKeyboard() {
  const k = $('keyboard'); k.innerHTML = '';
  ['AZERTYUIOP', 'QSDFGHJKLM', 'WXCVBN'].forEach((row, i) => {
    const line = document.createElement('div'); line.className = 'keys' + (i === 2 ? ' row3' : '');
    for (const c of row) line.append(key(c, c, state.vowels.includes(c) ? 'vowel' : ''));
    if (i === 2) line.append(key('⌫', 'back', 'wide', 'Effacer'));
    k.append(line);
  });
  const last = document.createElement('div'); last.className = 'keys';
  last.append(key('espace', ' ', 'space'), key('Valider', 'go', 'go'));
  k.append(last);
}
function key(label, value, kind = '', aria) {
  const b = document.createElement('button'); b.type = 'button'; b.className = 'key ' + kind; b.textContent = label;
  if (aria) b.setAttribute('aria-label', aria);
  b.addEventListener('click', () => press(value));
  return b;
}
function press(value) {
  const input = $('answer');
  if ($('play').hidden || busy) return;
  if (value === 'go') return submit();
  input.value = value === 'back' ? input.value.slice(0, -1) : (input.value + value).slice(0, 40);
}
// A computer keyboard on a phone-sized window (tablets with keyboards): typed into the same field.
document.addEventListener('keydown', (e) => {
  if (!phone.matches || !document.body.classList.contains('playing') || $('play').hidden || e.metaKey || e.ctrlKey || e.altKey) return;
  if (e.key === 'Enter') { e.preventDefault(); press('go'); }
  else if (e.key === 'Backspace') { e.preventDefault(); press('back'); }
  else if (e.key === ' ' || e.key === '-') { e.preventDefault(); press(' '); }
  else if (e.key.length === 1) { const c = normalize(e.key); if (c.length === 1) { e.preventDefault(); press(c); } }
});
$('answerForm').addEventListener('submit', (e) => { e.preventDefault(); submit(); });

// ---- Board: the consonants, or the word with the placed vowels.
function drawBoard() {
  $('board').innerHTML = highlightVowels(state.shown || puzzle.consonants);
  $('sentence').hidden = !state.sentence; $('sentence').textContent = state.sentence ? `«\u00a0${state.sentence}\u00a0»` : '';
  $('theme').textContent = puzzle.category ? `Thème : ${puzzle.category}` : '';
  const used = session.lettersUsed || 0;
  $('hint').textContent = !session.vowelsUsed && !session.hintUsed ? 'Voyelles +30 s'
    : !session.hintUsed ? 'Phrase +30 s'
    : used < letterCount - 1 ? 'Lettre +30 s' : 'Voir le mot';
}
async function readPuzzle() {
  const p = (await getDoc(doc(db, 'dailyPuzzles', day))).data();
  if (!p?.consonants) throw new Error('puzzle');
  puzzle = { consonants: p.consonants, category: p.category, difficulty: p.difficulty };
  $('level').textContent = p.difficulty ?? '';
}
async function loadLetters() {
  letterCount = (await getDoc(doc(db, 'dailyVowels', day))).data()?.letters ?? 1;
  const k = session.lettersUsed || 0;
  if (k > 0) state.shown = (await getDoc(doc(db, 'dailyLetters', `${day}_${k}`))).data()?.shown ?? '';
}

// ---- Start: anonymous account, today's puzzle, the server-timed session (or the one already open).
async function start() {
  $('start').disabled = true; $('todayPlay').disabled = true; say('');
  try {
    await connect();
    uid = (auth.currentUser ?? (await signInAnonymously(auth)).user).uid;
    day = dayKey();
    await readPuzzle();
    session = await mySession();
    if (!session) {
      await setDoc(ref(), { userId: uid, day, cardId: `secret-${day}`, startedAt: serverTimestamp(), hintUsed: false, web: true });
      session = await mySession();
      // The server started the clock just now: follow its time, whatever this device's clock says.
      offsetMs = session.startedAt - Date.now();
    }
    if (session.finishedAt) return await finished();
    // Hints already taken (page reloaded): read what they opened.
    if (session.vowelsUsed || session.hintUsed) state.vowels = (await getDoc(doc(db, 'dailyVowels', day))).data()?.vowels ?? '';
    if (session.hintUsed) {
      state.sentence = (await getDoc(doc(db, 'dailyHints', day))).data()?.hint ?? '';
      await loadLetters();
    }
    show('play'); $('chrono').hidden = false; drawBoard(); drawKeyboard();
    clearInterval(clock); clock = setInterval(tick, 250); tick();
    if (!phone.matches) $('answer').focus();
  } catch (error) {
    console.error(error);
    const text = error?.message === 'puzzle' ? 'Le mot du jour arrive, réessayez dans un instant.' : 'Pas de connexion. Vérifiez le réseau puis réessayez.';
    $('introNote').textContent = text; $('todayFoot').textContent = text;
    show('intro');
  } finally { $('start').disabled = false; $('todayPlay').disabled = false; }
}

// ---- Hints, in the apps' order: vowels, sentence, vowels placed one by one, then the word.
async function hint() {
  if (busy) return;
  busy = true; say('');
  try {
    if (!session.vowelsUsed && !session.hintUsed) {
      await updateDoc(ref(), { vowelsUsed: true }); session.vowelsUsed = true;
      state.vowels = (await getDoc(doc(db, 'dailyVowels', day))).data()?.vowels ?? '';
      drawKeyboard();
      if (!phone.matches && state.vowels) say(`Voyelles du mot : ${[...state.vowels].join(' ')}`);
    } else if (!session.hintUsed) {
      await updateDoc(ref(), { hintUsed: true }); session.hintUsed = true;
      state.sentence = (await getDoc(doc(db, 'dailyHints', day))).data()?.hint ?? '';
      await loadLetters();
    } else if ((session.lettersUsed || 0) < letterCount - 1) {
      const k = (session.lettersUsed || 0) + 1;
      await updateDoc(ref(), { lettersUsed: k }); session.lettersUsed = k;
      state.shown = (await getDoc(doc(db, 'dailyLetters', `${day}_${k}`))).data()?.shown ?? state.shown;
    } else {
      await updateDoc(ref(), { finishedAt: serverTimestamp(), correct: false, wrongAnswers: session.guesses || 0, revealed: true });
      return await finished();
    }
    drawBoard();
  } catch (error) { console.error(error); say('Pas de connexion. Réessayez.'); }
  finally { busy = false; }
}

// ---- A guess: counted on the server first, then a win is tried; the rules refuse a wrong word.
async function submit() {
  const guess = normalize($('answer').value);
  if (!guess || busy || !session) return;
  busy = true; say('');
  try {
    const count = await runTransaction(db, async (t) => {
      const s = await t.get(ref());
      if (!s.exists() || s.data().finishedAt) return -1;
      const next = (s.data().guesses ?? 0) + 1;
      if (next > MAX_GUESSES) return 0;
      t.update(ref(), { guesses: next, guess, guessAt: serverTimestamp() });
      return next;
    });
    if (count === -1) return await finished();
    if (count === 0) { say('Plus d’essai aujourd’hui : les indices peuvent montrer le mot.'); return; }
    session.guesses = count;
    try {
      await updateDoc(ref(), { finishedAt: serverTimestamp(), correct: true, wrongAnswers: count - 1, answer: guess });
      return await finished();
    } catch (error) {
      if (error?.code !== 'permission-denied') throw error;
      const input = $('answer');
      input.classList.remove('shake'); void input.offsetWidth; input.classList.add('shake');
      if (navigator.vibrate) navigator.vibrate(60);
      input.value = '';
      say(count === 1 ? 'Ce n’est pas ça. Essayez encore !' : `Ce n’est pas ça (${count} essais).`);
    }
  } catch (error) {
    console.error(error);
    say(error?.code === 'permission-denied' ? 'Doucement : une réponse par seconde.' : 'Pas de connexion. Réessayez.');
  } finally { busy = false; }
}

// ---- The end: the word (open once the game is over), time and hints, then the apps.
function summaryOf(s) {
  if (!s.correct) return { time: '', line: 'Retentez votre chance demain.' };
  const time = formatTime(s.finishedAt - s.startedAt + hintCost(s));
  const errors = s.wrongAnswers > 0 ? (s.wrongAnswers === 1 ? '1 erreur' : `${s.wrongAnswers} erreurs`) : 'sans faute';
  return { time, line: `${time} · ${errors}` };
}
async function finished() {
  clearInterval(clock);
  session = await mySession();
  const secret = (await getDoc(doc(db, 'dailySecrets', day))).data();
  state.word = (secret?.word ?? secret?.answer ?? '').toUpperCase();
  if (!state.sentence && secret?.hint) state.sentence = secret.hint;
  show('done'); $('chrono').hidden = true;
  $('word').innerHTML = highlightVowels(state.word);
  $('doneLabel').textContent = session.correct ? 'Trouvé !' : 'C’était…';
  $('summary').textContent = summaryOf(session).line;
  $('doneSentence').hidden = !state.sentence; $('doneSentence').textContent = state.sentence ? `«\u00a0${state.sentence}\u00a0»` : '';
  $('doneStores').innerHTML = storeLinks().map(([href, label]) => `<a href="${href}">${label}</a>`).join('');
  clearInterval(nextTimer); nextWord(); nextTimer = setInterval(nextWord, 30000);
  drawToday();
}
function nextWord() {
  const now = new Date(); const midnight = new Date(now); midnight.setHours(24, 0, 0, 0);
  const min = Math.ceil((midnight - now) / 60000);
  const text = `Nouveau mot dans ${Math.floor(min / 60)} h ${String(min % 60).padStart(2, '0')}`;
  $('next').textContent = text;
  if (session?.finishedAt) $('todayFoot').textContent = text;
}

// ---- The app's Mot du jour card (phone home screen).
function drawToday() {
  const done = !!session?.finishedAt;
  $('todayFound').hidden = !(done && session.correct);
  if (done) {
    const { time } = summaryOf(session);
    $('todayWord').innerHTML = highlightVowels(state.word);
    const errors = !session.wrongAnswers ? 'sans faute' : session.wrongAnswers === 1 ? '1 erreur' : `${session.wrongAnswers} erreurs`;
    $('todaySide').innerHTML = time ? `<div class="time">${time}</div><div class="sub2">${errors}</div>` : '';
    $('todayPlay').textContent = 'Voir le classement dans l’appli';
  } else if (session) {
    $('todayWord').textContent = puzzle.consonants ?? '';
    $('todaySide').innerHTML = '';
    $('todayFoot').textContent = 'Partie en cours : le chrono tourne.';
    $('todayPlay').textContent = 'Reprendre';
  }
}
$('todayPlay').addEventListener('click', () => {
  if (session?.finishedAt) return sheet('Le classement', 'Votre temps entre au classement du jour quand vous jouez dans l’appli CNSNN, gratuite sur iPhone et Android.');
  document.body.classList.add('playing');
  if ($('play').hidden) start();
});
$('close').addEventListener('click', () => { document.body.classList.remove('playing'); drawToday(); });
$('start').addEventListener('click', start);
$('hint').addEventListener('click', hint);

// ---- Everything else is in the app: a sheet with the store of this phone first.
function storeLinks() {
  if (iOS) return [[APP_STORE, 'Ouvrir l’App Store']];
  if (android) return [[PLAY, 'Ouvrir Google Play']];
  return [[APP_STORE, 'App Store'], [PLAY, 'Google Play']];
}
function sheet(title, text) {
  $('sheetTitle').textContent = title; $('sheetText').textContent = text;
  $('sheetButtons').innerHTML = storeLinks().map(([href, label], i) => `<a class="${i ? 'alt' : ''}" href="${href}">${label}</a>`).join('');
  $('sheet').hidden = false; $('sheetBg').hidden = false;
}
const closeSheet = () => { $('sheet').hidden = true; $('sheetBg').hidden = true; };
$('sheetClose').addEventListener('click', closeSheet);
$('sheetBg').addEventListener('click', closeSheet);
for (const b of document.querySelectorAll('.app [data-mode]')) {
  const mode = b.dataset.mode;
  b.addEventListener('click', () => sheet(mode, ['Stats', 'Profil'].includes(mode)
    ? 'Vos statistiques, vos amis et votre profil sont dans l’appli CNSNN, gratuite sur iPhone et Android.'
    : mode === 'Défi' ? 'La Grille du jour et la Phrase du jour se jouent dans l’onglet Défi de l’appli CNSNN, gratuite sur iPhone et Android.'
    : `${mode} se joue dans l’appli CNSNN, gratuite sur iPhone et Android.`));
}

// ---- A returning visitor (same browser): show today's game as it stands, without making any account.
(async () => {
  try {
    await connect();
    if (!auth.currentUser) return;
    uid = auth.currentUser.uid; day = dayKey();
    const s = await mySession();
    if (!s) return;
    await readPuzzle();
    session = s;
    if (s.finishedAt) await finished(); else drawToday();
  } catch (error) { console.error(error); }
})();
