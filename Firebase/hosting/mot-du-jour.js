// The Mot du jour on the website: the same secret word as the apps, with the same server checks
// (CloudRepository.kt / FirebaseRepository.swift): the session is timed by the server, every guess is
// counted before it is checked, and a win is accepted only if it names the word (firestore.rules).
// A visitor plays with an anonymous account and no profile (`web: true`): never ranked, today only.
import { initializeApp } from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-app.js';
import { getAuth, signInAnonymously, connectAuthEmulator } from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-auth.js';
import {
  getFirestore, connectFirestoreEmulator, doc, getDoc, setDoc, updateDoc, collection, query, where, limit, getDocs, runTransaction, serverTimestamp,
} from 'https://www.gstatic.com/firebasejs/11.0.2/firebase-firestore.js';
import { normalize, dayKey, formatTime, hintCost, highlightVowels } from './mot-du-jour-core.mjs';

const $ = (id) => document.getElementById(id);
const MAX_GUESSES = 20;
let db, uid, day, session = {}, puzzle = {}, letterCount = 1, typed = '', busy = false, clock = null, offsetMs = 0;
const state = { vowels: '', sentence: '', shown: '' };

const say = (text = '') => { $('status').textContent = text; };
const show = (id) => { for (const s of ['intro', 'play', 'done']) $(s).hidden = s !== id; };

// ---- Clock: from the server start, plus the hints' time, as in the app.
function elapsedMs() { return Date.now() + offsetMs - session.startedAt; }
function tick() { $('chrono').textContent = formatTime(elapsedMs() + hintCost(session)); }

// ---- Keyboard: AZERTY like the apps; the vowels light up in gold after the first hint.
const rows = ['AZERTYUIOP', 'QSDFGHJKLM', 'WXCVBN'];
function drawKeyboard() {
  const k = $('keyboard'); k.innerHTML = '';
  rows.forEach((row, i) => {
    const line = document.createElement('div'); line.className = 'keys';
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
  if ($('play').hidden || busy) return;
  if (value === 'go') return submit();
  if (value === 'back') typed = typed.slice(0, -1);
  else if (typed.length < 40) typed += value;
  drawAnswer();
}
function drawAnswer() {
  $('answer').innerHTML = typed ? '' : '<span class="placeholder">votre réponse</span>';
  if (typed) $('answer').textContent = typed;
}
document.addEventListener('keydown', (e) => {
  if ($('play').hidden || e.metaKey || e.ctrlKey || e.altKey) return;
  if (e.key === 'Enter') { e.preventDefault(); press('go'); }
  else if (e.key === 'Backspace') { e.preventDefault(); press('back'); }
  else if (e.key === ' ' || e.key === '-') { e.preventDefault(); press(' '); }
  else if (e.key.length === 1) { const c = normalize(e.key); if (c) { e.preventDefault(); press(c); } }
});

// ---- Board: consonants, or the word with the placed vowels.
function drawBoard() {
  $('board').innerHTML = highlightVowels(state.shown || puzzle.consonants);
  $('sentence').hidden = !state.sentence; $('sentence').textContent = state.sentence ? `« ${state.sentence} »` : '';
  $('theme').textContent = puzzle.category ? `Thème : ${puzzle.category}` : '';
  const used = session.lettersUsed || 0;
  const label = !session.vowelsUsed && !session.hintUsed ? 'Voyelles +30 s'
    : !session.hintUsed ? 'Phrase +30 s'
    : used < letterCount - 1 ? 'Lettre +30 s' : 'Voir le mot';
  $('hint').textContent = label;
}

// ---- Start: anonymous account, today's puzzle, the server-timed session (or the one already open).
async function start() {
  $('start').disabled = true; say('');
  try {
    const config = await (await fetch('/__/firebase/init.json')).json();
    const app = initializeApp(config);
    db = getFirestore(app);
    const auth = getAuth(app);
    // Tests only (tests/web-daily.e2e.mjs): local emulators instead of the real project.
    if (location.hostname === 'localhost' && new URLSearchParams(location.search).has('emulateurs')) {
      connectFirestoreEmulator(db, '127.0.0.1', 8080); connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
    }
    // The same anonymous account comes back after a reload (kept by the browser), so the game resumes.
    await auth.authStateReady();
    uid = (auth.currentUser ?? (await signInAnonymously(auth)).user).uid;
    day = dayKey();
    const p = (await getDoc(doc(db, 'dailyPuzzles', day))).data();
    if (!p?.consonants) throw new Error('puzzle');
    puzzle = { consonants: p.consonants, category: p.category, difficulty: p.difficulty };
    $('level').textContent = p.difficulty ?? '';
    let s = await mySession();
    if (!s) {
      await setDoc(doc(db, 'dailySessions', `${uid}_${day}`), { userId: uid, day, cardId: `secret-${day}`, startedAt: serverTimestamp(), hintUsed: false, web: true });
      s = await mySession();
      // The server started the clock just now: follow its time, whatever the computer's clock says.
      offsetMs = s.startedAt.toMillis() - Date.now();
    }
    load(s);
    if (s.finishedAt) return finished();
    // Hints already taken (page reloaded): read what they opened.
    if (session.vowelsUsed || session.hintUsed) state.vowels = (await getDoc(doc(db, 'dailyVowels', day))).data()?.vowels ?? '';
    if (session.hintUsed) {
      state.sentence = (await getDoc(doc(db, 'dailyHints', day))).data()?.hint ?? '';
      await loadLetters();
    }
    show('play'); $('chrono').hidden = false; drawBoard(); drawKeyboard(); drawAnswer();
    clock = setInterval(tick, 250); tick();
  } catch (error) {
    console.error(error);
    $('start').disabled = false;
    say(error?.message === 'puzzle' ? 'Le mot du jour arrive, réessayez dans un instant.' : 'Pas de connexion. Vérifiez le réseau puis réessayez.');
    $('intro').querySelector('.small').textContent = $('status').textContent;
  }
}
// A query, not a direct read: the rules refuse to read a session that does not exist yet.
async function mySession() {
  const q = query(collection(db, 'dailySessions'), where('userId', '==', uid), where('day', '==', day), limit(1));
  const d = (await getDocs(q)).docs[0];
  return d ? d.data() : null;
}
function load(s) {
  session = { ...s, startedAt: s.startedAt.toMillis(), finishedAt: s.finishedAt?.toMillis() };
}
async function loadLetters() {
  letterCount = (await getDoc(doc(db, 'dailyVowels', day))).data()?.letters ?? 1;
  const k = session.lettersUsed || 0;
  if (k > 0) state.shown = (await getDoc(doc(db, 'dailyLetters', `${day}_${k}`))).data()?.shown ?? '';
}

// ---- Hints, in the apps' order: vowels, sentence, vowels placed one by one, then the word.
async function hint() {
  if (busy) return;
  busy = true; say('');
  const ref = doc(db, 'dailySessions', `${uid}_${day}`);
  try {
    if (!session.vowelsUsed && !session.hintUsed) {
      await updateDoc(ref, { vowelsUsed: true }); session.vowelsUsed = true;
      state.vowels = (await getDoc(doc(db, 'dailyVowels', day))).data()?.vowels ?? '';
      drawKeyboard();
    } else if (!session.hintUsed) {
      await updateDoc(ref, { hintUsed: true }); session.hintUsed = true;
      state.sentence = (await getDoc(doc(db, 'dailyHints', day))).data()?.hint ?? '';
      await loadLetters();
    } else if ((session.lettersUsed || 0) < letterCount - 1) {
      const k = (session.lettersUsed || 0) + 1;
      await updateDoc(ref, { lettersUsed: k }); session.lettersUsed = k;
      state.shown = (await getDoc(doc(db, 'dailyLetters', `${day}_${k}`))).data()?.shown ?? state.shown;
    } else {
      await updateDoc(ref, { finishedAt: serverTimestamp(), correct: false, wrongAnswers: session.guesses || 0, revealed: true });
      session.revealed = true;
      return await finished();
    }
    drawBoard();
  } catch (error) { console.error(error); say('Pas de connexion. Réessayez.'); }
  finally { busy = false; }
}

// ---- A guess: counted on the server first, then a win is tried; the rules refuse a wrong word.
async function submit() {
  const guess = normalize(typed);
  if (!guess || busy) return;
  busy = true; say('');
  const ref = doc(db, 'dailySessions', `${uid}_${day}`);
  try {
    const count = await runTransaction(db, async (t) => {
      const s = await t.get(ref);
      if (!s.exists() || s.data().finishedAt) return -1;
      const next = (s.data().guesses ?? 0) + 1;
      if (next > MAX_GUESSES) return 0;
      t.update(ref, { guesses: next, guess, guessAt: serverTimestamp() });
      return next;
    });
    if (count === -1) return await finished();
    if (count === 0) { say('Plus d’essai aujourd’hui. Utilisez les indices pour voir le mot.'); return; }
    session.guesses = count;
    try {
      await updateDoc(ref, { finishedAt: serverTimestamp(), correct: true, wrongAnswers: count - 1, answer: guess });
      return await finished();
    } catch (error) {
      if (error?.code !== 'permission-denied') throw error;
      $('answer').classList.remove('shake'); void $('answer').offsetWidth; $('answer').classList.add('shake');
      typed = ''; drawAnswer();
      say(count === 1 ? 'Ce n’est pas ça. Essayez encore !' : `Ce n’est pas ça (${count} essais).`);
    }
  } catch (error) {
    console.error(error);
    say(error?.code === 'permission-denied' ? 'Doucement : une réponse par seconde.' : 'Pas de connexion. Réessayez.');
  } finally { busy = false; }
}

// ---- The end: the word (open once the game is over), time and hints, then the apps.
async function finished() {
  clearInterval(clock);
  const s = await mySession(); load(s);
  const secret = (await getDoc(doc(db, 'dailySecrets', day))).data();
  const word = secret?.word ?? secret?.answer ?? '';
  if (!state.sentence && secret?.hint) state.sentence = secret.hint;
  show('done'); $('chrono').hidden = true;
  $('word').innerHTML = highlightVowels(word.toUpperCase());
  const time = formatTime(session.finishedAt - session.startedAt + hintCost(session));
  const errors = s.wrongAnswers > 0 ? (s.wrongAnswers === 1 ? '1 erreur' : `${s.wrongAnswers} erreurs`) : 'sans faute';
  if (s.correct) { $('doneLabel').textContent = 'Trouvé !'; $('summary').textContent = `${time} · ${errors}`; }
  else { $('doneLabel').textContent = 'C’était…'; $('summary').textContent = 'Retentez votre chance demain.'; }
  $('doneSentence').hidden = !state.sentence; $('doneSentence').textContent = state.sentence ? `« ${state.sentence} »` : '';
  nextWord(); setInterval(nextWord, 30000);
}
function nextWord() {
  const now = new Date(); const midnight = new Date(now); midnight.setHours(24, 0, 0, 0);
  const min = Math.ceil((midnight - now) / 60000);
  $('next').textContent = `Prochain mot dans ${Math.floor(min / 60)} h ${String(min % 60).padStart(2, '0')}`;
}

$('start').addEventListener('click', start);
$('hint').addEventListener('click', hint);
