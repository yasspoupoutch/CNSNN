// Secret Mot du jour: the word list lives in this public repository only encrypted, and the
// answers live in Firestore where the rules reveal them only to players who finished the day.
//
//   node tools/daily.mjs public-key                 prints the public key of the service account (CI)
//   node tools/daily.mjs encrypt words.tsv [name]   encrypts a list into daily/<name>.enc.json (local, default words)
//   node tools/daily.mjs seed [--dry]               decrypts the lists and publishes the next 364 days (CI)
//   node tools/daily.mjs overlap words.txt [key.pem] fails if a card or duo of the app is a secret word (CI)
//   node tools/daily.mjs encrypt-changes changes.json  encrypts day replacements into daily/changes.enc.json (local)
//   node tools/daily.mjs preview key.pem            prints today and the next 14 days, encrypted for key.pem (CI)
//   node tools/daily.mjs replace                    publishes the replacements of daily/changes.enc.json (CI)
//   node tools/daily.mjs list key.pem               prints every word of every list, encrypted for key.pem (CI)
//   node tools/daily.mjs encrypt-trap piege.json    encrypts a trap day into daily/piege-<day>.enc.json (local)
//   node tools/daily.mjs trap [piege.json]          publishes the trap days still ahead (CI)
//   node tools/daily.mjs trap-report day            after a trap day: who typed another account's word (CI)
//
// 2.0 English (Yasin 24 Dec): add --en to encrypt, seed, preview, list and replace to work on the English
// Mot du jour instead: lists in daily/en/, published to en_dailyPuzzles, en_dailySecrets... (firestore.rules).
// The English words are never mixed with the French ones, and English has no Mot d'or nor trap day.
//
// words.tsv: one word per line, tab separated: F|M|D, category, word, hint. Every daily/words*.enc.json
// is used: a new list adds words without needing the older ones in clear. The monthly run of the
// Firebase workflow keeps 364 days published ahead, preferring words never played.
// Only the service account key (GitHub secret FIREBASE_SERVICE_ACCOUNT) can decrypt the list.
import { readFile, writeFile, readdir } from 'node:fs/promises';
import { pathToFileURL } from 'node:url';
import { createPublicKey, publicEncrypt, privateDecrypt, randomBytes, createCipheriv, createDecipheriv, constants } from 'node:crypto';

const projectId = 'cnsnn-9ctosy';
const direct = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;
const english = direct && process.argv.includes('--en');
// The collections' prefix: '' for French, 'en_' for English.
const P = english ? 'en_' : '';
const listDir = new URL(english ? '../daily/en/' : '../daily/', import.meta.url);
const publicKeyFile = new URL('../daily/public.pem', import.meta.url);
// The first secret day (firestore.rules refuses free wins from it on).
export const firstDay = '2026-10-14';
// Days published ahead of today.
export const scheduledDays = 364;
const categories = ['Général', 'Football', 'Cinéma', 'Géographie', 'Animaux', 'Objets'];
const difficulties = { F: 'Facile', M: 'Moyen', D: 'Difficile' };

// Same as Core/WordEngine.swift: accents dropped, Œ and Æ expanded, letters only, Y is a vowel.
export function normalize(value) {
  return value.replace(/œ/g, 'oe').replace(/Œ/g, 'OE').replace(/æ/g, 'ae').replace(/Æ/g, 'AE')
    .normalize('NFD').replace(/[̀-ͯ]/g, '').toUpperCase().replace(/[^A-Z]/g, '');
}
export const consonants = (value) => normalize(value).replace(/[AEIOUY]/g, '');
// Same as Core/WordEngine.swift vowels: each vowel of the word once, in alphabetical order (first hint).
export const vowels = (value) => [...'AEIOUY'].filter((v) => normalize(value).includes(v)).join('');
// Same as Core/WordEngine.swift placedVowels: the hints after the sentence place the word's vowels one
// by one, in order (ŒUVRE: OVR, OEVR, OEUVR). The last one is the word itself, revealed at the end.
export function placedVowels(value) {
  const letters = [...normalize(value)];
  const total = letters.filter((c) => 'AEIOUY'.includes(c)).length;
  const steps = [];
  for (let k = 1; k < total; k++) {
    let seen = 0;
    steps.push(letters.filter((c) => !'AEIOUY'.includes(c) || ++seen <= k).join(''));
  }
  return { letters: Math.max(total, 1), steps };
}

// Same table as Core/GameRules.swift DailySchedule.difficulty and firestore.rules dailyBase.
export function difficultyOf(day) {
  const n = Math.round((Date.parse(`${day}T12:00:00Z`) - Date.parse('2024-01-01T12:00:00Z')) / 86400000);
  const w = ((n % 7) + 7) % 7;
  return w <= 1 ? 'Facile' : w <= 4 ? 'Moyen' : 'Difficile';
}
export function shiftDay(day, offset) {
  const d = new Date(`${day}T12:00:00Z`); d.setUTCDate(d.getUTCDate() + offset); return d.toISOString().slice(0, 10);
}
// The word changes at each player's local midnight: the furthest ahead (UTC+14) plays first.
export function latestDay(date = new Date()) {
  return new Date(date.getTime() + 14 * 3600000).toISOString().slice(0, 10);
}

export function parseList(tsv) {
  const words = tsv.split('\n').filter((l) => l.trim()).map((line, i) => {
    const [d, category, word, hint] = line.split('\t');
    const entry = { word: word?.trim(), hint: hint?.trim(), category, difficulty: difficulties[d] };
    if (!entry.difficulty || !categories.includes(category) || !entry.word || !entry.hint) throw new Error(`Ligne ${i + 1} invalide`);
    if (!singleWord(entry)) throw new Error(`Ligne ${i + 1} : un seul mot par mot du jour`);
    return entry;
  });
  validate(words);
  return words;
}
export function validate(words) {
  const seen = new Set();
  for (const w of words) {
    const answer = normalize(w.word);
    if (answer.length < 3 || answer.length > 40 || !consonants(w.word)) throw new Error(`Mot invalide : ${w.word}`);
    if (w.hint.length < 5 || w.hint.length > 160) throw new Error(`Indice invalide : ${w.word}`);
    if (seen.has(answer)) throw new Error(`Doublon : ${w.word}`);
    seen.add(answer);
  }
}

// The Mot du jour is one word: an answer with a space (an expression) stays out of the schedule.
export const singleWord = (w) => !/\s/.test(w.word.trim());

// The game is general knowledge: no football word in the Mot du jour, it shuts too many players out.
export const footballShare = 0;
export function limitFootball(words) {
  const out = [];
  for (const level of Object.values(difficulties)) {
    const pool = words.filter((w) => w.difficulty === level);
    const others = pool.filter((w) => w.category !== 'Football');
    const allowed = Math.floor(others.length * footballShare / (1 - footballShare));
    out.push(...others, ...shuffle(pool.filter((w) => w.category === 'Football'), `${level} football`).slice(0, allowed));
  }
  return out;
}

// A word judged too hard can be replaced on a given day without an app update.
// changes.json: { "days": [{ day, word, hint, category, difficulty }], "drop": ["word"] }. A replaced
// or dropped word never comes back, and the monthly seed keeps the replacements of the days ahead.
export function parseChanges(changes) {
  const days = changes.days ?? [], drop = changes.drop ?? [];
  for (const d of days) {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(d.day ?? '') || !singleWord(d) || !categories.includes(d.category) || d.category === 'Football'
      || d.difficulty !== difficultyOf(d.day)) throw new Error(`Remplacement invalide : ${d.day}`);
  }
  validate(days);
  if (new Set(days.map((d) => d.day)).size !== days.length) throw new Error('Deux remplacements le même jour');
  return { days, drop: new Set([...drop.map(normalize), ...days.map((d) => normalize(d.word))]) };
}
export function applyChanges(words, days, changes) {
  const kept = words.filter((w) => !changes.drop.has(normalize(w.word)));
  const byDay = new Map(changes.days.map((d) => [d.day, d]));
  return { words: kept, days: days.map((d) => (byDay.has(d.day) ? { ...byDay.get(d.day) } : d)) };
}

// Several lists become one; a word already in an earlier list is skipped.
export function combine(lists) {
  const seen = new Set(), words = [];
  let skipped = 0;
  for (const w of lists.flat()) {
    const answer = normalize(w.word);
    if (seen.has(answer)) { skipped++; continue; }
    seen.add(answer); words.push(w);
  }
  return { words, skipped };
}

// Each difficulty walks its own shuffled pool, so the categories vary from day to day. Words never
// played come first; played ones (answer -> last day) come back last, the longest ago first.
export function schedule(words, start = firstDay, days = scheduledDays, played = new Map()) {
  const pools = {};
  for (const level of Object.values(difficulties)) {
    const shuffled = shuffle(words.filter((w) => w.difficulty === level), level);
    const fresh = shuffled.filter((w) => !played.has(normalize(w.word)));
    const again = shuffled.filter((w) => played.has(normalize(w.word))).sort((a, b) => played.get(normalize(a.word)).localeCompare(played.get(normalize(b.word))));
    pools[level] = [...fresh, ...again];
  }
  const used = { Facile: 0, Moyen: 0, Difficile: 0 };
  const out = [];
  for (let i = 0; i < days; i++) {
    const day = shiftDay(start, i), level = difficultyOf(day), pool = pools[level];
    if (!pool.length) throw new Error(`Aucun mot ${level}`);
    out.push({ day, ...pool[used[level]++ % pool.length] });
  }
  return out;
}
function shuffle(list, seedText) {
  let seed = [...seedText].reduce((h, c) => (Math.imul(h, 31) + c.charCodeAt(0)) >>> 0, 2026);
  const random = () => { seed = (seed + 0x6d2b79f5) >>> 0; let t = seed; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; };
  const out = [...list];
  for (let i = out.length - 1; i > 0; i--) { const j = Math.floor(random() * (i + 1)); [out[i], out[j]] = [out[j], out[i]]; }
  return out;
}

// Hybrid encryption: AES-256-GCM for the list, RSA-OAEP-SHA256 for the AES key.
export function encrypt(words, publicKey) {
  const key = randomBytes(32), iv = randomBytes(12);
  const cipher = createCipheriv('aes-256-gcm', key, iv);
  const data = Buffer.concat([cipher.update(JSON.stringify(words), 'utf8'), cipher.final()]);
  const wrapped = publicEncrypt({ key: publicKey, padding: constants.RSA_PKCS1_OAEP_PADDING, oaepHash: 'sha256' }, key);
  return { version: 1, count: words.length, key: wrapped.toString('base64'), iv: iv.toString('base64'), tag: cipher.getAuthTag().toString('base64'), data: data.toString('base64') };
}
export function decrypt(box, privateKey) {
  const key = privateDecrypt({ key: privateKey, padding: constants.RSA_PKCS1_OAEP_PADDING, oaepHash: 'sha256' }, Buffer.from(box.key, 'base64'));
  const decipher = createDecipheriv('aes-256-gcm', key, Buffer.from(box.iv, 'base64'));
  decipher.setAuthTag(Buffer.from(box.tag, 'base64'));
  return JSON.parse(Buffer.concat([decipher.update(Buffer.from(box.data, 'base64')), decipher.final()]).toString('utf8'));
}

async function serviceAccount() {
  const path = process.env.GOOGLE_APPLICATION_CREDENTIALS;
  if (!path) throw new Error('GOOGLE_APPLICATION_CREDENTIALS manquant');
  return JSON.parse(await readFile(path, 'utf8'));
}

async function readChanges(privateKey) {
  const file = new URL('changes.enc.json', listDir);
  const box = await readFile(file, 'utf8').catch(() => null);
  return parseChanges(box ? decrypt(JSON.parse(box), privateKey) : {});
}
async function firestore() {
  const { initializeApp, applicationDefault } = await import('firebase-admin/app');
  const { getFirestore } = await import('firebase-admin/firestore');
  initializeApp({ credential: applicationDefault(), projectId });
  return getFirestore();
}
// The vowels lit on the keyboard, how many vowels the word places, and the word with its first k placed.
function publishVowels(batch, db, day, word) {
  const placed = placedVowels(word);
  batch.set(db.doc(`${P}dailyVowels/${day}`), { vowels: vowels(word), letters: placed.letters });
  placed.steps.forEach((shown, i) => batch.set(db.doc(`${P}dailyLetters/${day}_${i + 1}`), { shown }));
}
function publish(batch, db, d) {
  batch.set(db.doc(`${P}dailyPuzzles/${d.day}`), { consonants: consonants(d.word), category: d.category, difficulty: d.difficulty });
  batch.set(db.doc(`${P}dailyHints/${d.day}`), { hint: d.hint });
  publishVowels(batch, db, d.day, d.word);
  batch.set(db.doc(`${P}dailySecrets/${d.day}`), { answer: normalize(d.word), word: d.word, hint: d.hint, category: d.category, difficulty: d.difficulty });
}

// ---- Trap day (1.7.1, Yasin 11 Dec): the same consonants for everyone, a different word per account, so a
// player who types the word someone else whispered is refused (and seen in trap-report). Old apps all play
// variant 0. piege.json: { day, category, variants: [{ word, hint }, ...] (2 or 3), assign: { uid: k } }.
export function parseTrap(t) {
  const variants = t.variants ?? [];
  if (!/^\d{4}-\d{2}-\d{2}$/.test(t.day ?? '')) throw new Error('Jour piège invalide');
  if (variants.length < 2 || variants.length > 3) throw new Error('Un jour piège a 2 ou 3 mots');
  if (!categories.includes(t.category) || t.category === 'Football') throw new Error('Catégorie invalide');
  const entries = variants.map((v) => ({ day: t.day, word: v.word, hint: v.hint, category: t.category, difficulty: difficultyOf(t.day) }));
  if (!entries.every(singleWord)) throw new Error('Un seul mot par variante');
  validate(entries);
  if (new Set(entries.map((e) => consonants(e.word))).size !== 1) throw new Error('Les mots d’un jour piège ont les mêmes consonnes');
  const assign = t.assign ?? {};
  for (const [uid, k] of Object.entries(assign)) {
    if (!/^[A-Za-z0-9]{20,40}$/.test(uid) || !Number.isInteger(k) || k < 0 || k >= variants.length) throw new Error(`Attribution invalide : ${uid}`);
  }
  return { day: t.day, entries, assign };
}
// Same as firestore.rules uidBucket / variantOf, Core/DailyVariant.swift and Android DailyVariant.kt.
export function uidBucket(uid) {
  const last = uid.at(-1) ?? '';
  return /[0-9A-K]/.test(last) ? 0 : /[L-Za-f]/.test(last) ? 1 : 2;
}
export const variantOf = (trap, uid) => trap.assign[uid] ?? uidBucket(uid) % trap.entries.length;
// Every document of the day: variant 0 in the usual fields (what older apps read), the others in lists.
export function trapDocs(trap) {
  const [first] = trap.entries, placed = trap.entries.map((e) => placedVowels(e.word));
  const docs = {
    [`dailyPuzzles/${trap.day}`]: { consonants: consonants(first.word), category: first.category, difficulty: first.difficulty, variants: trap.entries.length, assign: trap.assign },
    [`dailyHints/${trap.day}`]: { hint: first.hint, hints: trap.entries.map((e) => e.hint) },
    [`dailyVowels/${trap.day}`]: { vowels: vowels(first.word), letters: placed[0].letters, variants: trap.entries.map((e, i) => ({ vowels: vowels(e.word), letters: placed[i].letters })) },
    [`dailySecrets/${trap.day}`]: { answer: normalize(first.word), word: first.word, hint: first.hint, category: first.category, difficulty: first.difficulty,
      answers: trap.entries.map((e) => normalize(e.word)), words: trap.entries.map((e) => e.word), hints: trap.entries.map((e) => e.hint) },
  };
  const steps = Math.max(...placed.map((p) => p.steps.length));
  for (let k = 1; k <= steps; k++) docs[`dailyLetters/${trap.day}_${k}`] = { shown: placed[0].steps[k - 1] ?? '', variants: placed.map((p) => p.steps[k - 1] ?? '') };
  return docs;
}
async function readTraps(privateKey, plainFile) {
  if (plainFile) return [parseTrap(JSON.parse(await readFile(plainFile, 'utf8')))];
  const files = (await readdir(listDir)).filter((name) => /^piege-.*\.enc\.json$/.test(name)).sort();
  return Promise.all(files.map(async (name) => parseTrap(decrypt(JSON.parse(await readFile(new URL(name, listDir), 'utf8')), privateKey))));
}
// Only a day not started anywhere yet: nobody may be playing the usual word when it changes.
async function publishTraps(plainFile) {
  if (english) throw new Error('Pas de jour piège en anglais');
  const { private_key: privateKey } = await serviceAccount();
  const traps = (await readTraps(privateKey, plainFile)).filter((t) => t.day > latestDay());
  if (!traps.length) { console.log('Aucun jour piège à venir.'); return; }
  const db = await firestore();
  for (const trap of traps) {
    const batch = db.batch();
    const docs = trapDocs(trap);
    for (const [path, data] of Object.entries(docs)) batch.set(db.doc(path), data);
    // The usual word's placed vowels beyond the trap's go away (they would give a word nobody plays).
    for (let k = 1; k <= 20; k++) if (!docs[`dailyLetters/${trap.day}_${k}`]) batch.delete(db.doc(`${P}dailyLetters/${trap.day}_${k}`));
    await batch.commit();
    console.log(`Jour piège ${trap.day} publié : ${trap.entries.length} mots, ${Object.keys(trap.assign).length} compte(s) attribué(s) à la main.`);
  }
}
// After the day: every player with their word, their guesses in order and their times, and a ⚠ when a
// guess is the word of another variant (whispered?). Printed in clear: the day is over, the words are public.
async function trapReport(day) {
  if (!day || day > shiftDay(latestDay(), -2)) throw new Error('Le bilan se fait une fois le jour fini partout');
  const db = await firestore();
  const secret = (await db.doc(`${P}dailySecrets/${day}`).get()).data();
  if (!secret?.answers) throw new Error(`${day} n’est pas un jour piège`);
  const names = new Map((await db.collection(P + 'dailyResults').where('day', '==', day).get()).docs.map((d) => [d.get('userId'), d.get('username')]));
  const sessions = (await db.collection(P + 'dailySessions').where('day', '==', day).get()).docs.map((d) => d.data()).filter((s) => !s.web);
  sessions.sort((a, b) => a.startedAt.toMillis() - b.startedAt.toMillis());
  const paris = (t) => t ? t.toDate().toLocaleTimeString('fr-FR', { timeZone: 'Europe/Paris' }) : '—';
  let flagged = 0;
  for (const s of sessions) {
    const v = s.variant ?? 0, own = secret.answers[v];
    const tried = s.tried ?? (s.guess ? [s.guess] : []);
    const others = tried.filter((g) => g !== own && secret.answers.includes(g));
    if (others.length) flagged++;
    const time = s.finishedAt ? `${((s.finishedAt.toMillis() - s.startedAt.toMillis()) / 1000).toFixed(1)} s` : 'pas fini';
    console.log(`${others.length ? '⚠' : ' '} ${names.get(s.userId) ?? s.userId} : ${secret.words[v]} · début ${paris(s.startedAt)} fin ${paris(s.finishedAt)} · ${time}`
      + ` · indices ${s.hintUsed ? 'phrase' : s.vowelsUsed ? 'voyelles' : 'aucun'} · essais ${tried.join(', ') || '—'}${others.length ? ` · MOT D’UN AUTRE : ${others.join(', ')}` : ''}`);
  }
  console.log(`${sessions.length} partie(s), ${flagged} avec le mot d’un autre compte.`);
}

async function seed(dry) {
  const { private_key: privateKey } = await serviceAccount();
  const files = (await readdir(listDir)).filter((name) => /^words.*\.enc\.json$/.test(name)).sort();
  const lists = await Promise.all(files.map(async (name) => decrypt(JSON.parse(await readFile(new URL(name, listDir), 'utf8')), privateKey)));
  const { words: all, skipped } = combine(lists);
  const single = all.filter(singleWord);
  const changes = await readChanges(privateKey);
  const words = applyChanges(limitFootball(single), [], changes).words;
  validate(words);
  const { FieldPath } = await import('firebase-admin/firestore');
  const db = await firestore();
  const today = latestDay();
  // Words already played (today included) wait for the others before coming back.
  const past = await db.collection(P + 'dailySecrets').where(FieldPath.documentId(), '<=', today).get();
  const played = new Map(past.docs.map((d) => [d.get('answer'), d.id]));
  // Today (in the time zone furthest ahead) and past days are never rewritten: someone may be playing them.
  const scheduled = applyChanges(words, schedule(words, shiftDay(today, 1), scheduledDays, played), changes).days;
  // A trap day ahead keeps its words (published by `trap`).
  const traps = new Set((await db.collection(P + 'dailyPuzzles').where('variants', '>', 1).get()).docs.map((d) => d.id));
  const days = scheduled.filter((d) => !traps.has(d.day));
  const repeats = days.filter((d) => played.has(normalize(d.word))).length;
  const football = single.length - limitFootball(single).length;
  const pools = Object.values(difficulties).map((level) => `${words.filter((w) => w.difficulty === level).length} ${level.toLowerCase()}s`).join(', ');
  console.log(`${files.length} liste(s), ${words.length} mots gardés : ${pools} (${skipped} doublon(s), ${all.length - single.length} expression(s) de plusieurs mots, ${football} mot(s) de football et ${single.length - football - words.length} mot(s) retiré(s) écartés), ${played.size} déjà joués.`);
  console.log(`${days.length} jours à publier, du ${days[0]?.day} au ${days.at(-1)?.day}, dont ${repeats} mot(s) déjà joué(s).`);
  // The vowel hints came later: today and the past days (still caught up this week) get theirs from
  // their secret, without touching anything else of a day someone may be playing.
  const missing = past.docs.filter((d) => typeof d.get('word') === 'string');
  console.log(`${missing.length} jour(s) déjà publiés reçoivent leurs voyelles et leurs lettres placées.`);
  if (dry) return;
  for (let i = 0; i < missing.length; i += 100) {
    const batch = db.batch();
    for (const d of missing.slice(i, i + 100)) publishVowels(batch, db, d.id, d.get('word'));
    await batch.commit();
  }
  for (let i = 0; i < days.length; i += 50) {
    const batch = db.batch();
    for (const d of days.slice(i, i + 50)) publish(batch, db, d);
    await batch.commit();
  }
  console.log(english ? 'Mots du jour anglais publiés.' : 'Mots du jour publiés.');
  if (!english) await seedGold(db, privateKey, today, dry);
}

// The Mot d'or's hints, like the Mot du jour's (1.7, Yasin 6 Dec): the vowels lit on the keyboard, then the
// sentence (goldWords), then the word with its first k vowels placed, but never the whole word: placedVowels
// stops one vowel short, so the hints cannot give the answer away. `letters`: how many placed steps there are.
export function goldHints(word) {
  const placed = placedVowels(word);
  return { vowels: vowels(word), letters: placed.steps.length, steps: placed.steps };
}
function publishGoldHints(batch, db, sunday, word) {
  const hints = goldHints(word);
  batch.set(db.doc(`goldVowels/${sunday}`), { vowels: hints.vowels, letters: hints.letters });
  hints.steps.forEach((shown, i) => batch.set(db.doc(`goldLetters/${sunday}_${i + 1}`), { shown }));
}

// ---- Mot d'or: one very hard word per Sunday (daily/gold.enc.json, never a Mot du jour nor a card),
// for the players who played the Mot du jour on each day of that week. goldWords is read by the app,
// goldSecrets (the answer) by nobody: firestore.rules compares the guess to it.
export function nextSundays(day, count) {
  const out = [];
  let d = shiftDay(day, 1);
  while (out.length < count) {
    if (new Date(d + 'T12:00:00Z').getUTCDay() === 0) out.push(d);
    d = shiftDay(d, 1);
  }
  return out;
}
export function scheduleGold(words, sundays, played = new Map()) {
  const shuffled = shuffle(words, 'mot-dor');
  const fresh = shuffled.filter((w) => !played.has(normalize(w.word)));
  const again = shuffled.filter((w) => played.has(normalize(w.word)));
  const queue = [...fresh, ...again];
  return sundays.map((day, i) => ({ ...queue[i % queue.length], day }));
}
async function seedGold(db, privateKey, today, dry) {
  const words = decrypt(JSON.parse(await readFile(new URL('gold.enc.json', listDir), 'utf8')), privateKey);
  validate(words);
  const past = (await db.collection('goldSecrets').get()).docs.filter((d) => d.id <= today);
  const days = scheduleGold(words, nextSundays(today, 53), new Map(past.map((d) => [d.get('answer'), d.id])));
  console.log(`Mot d'or : ${words.length} mots, ${days.length} dimanches à publier, du ${days[0].day} au ${days.at(-1).day}.`);
  if (dry) return;
  // Today's and past Sundays (never rewritten) get their hints from their secret too (1.7).
  const old = past.filter((d) => typeof d.get('word') === 'string');
  // A Firestore batch holds 500 writes at most: the hints add up to ~4 per Sunday, so write in chunks.
  const writes = [];
  const batch = { set: (ref, data) => writes.push([ref, data]) };
  for (const d of days) {
    batch.set(db.doc(`goldWords/${d.day}`), { consonants: consonants(d.word), category: d.category, hint: d.hint });
    batch.set(db.doc(`goldSecrets/${d.day}`), { answer: normalize(d.word), word: d.word });
    publishGoldHints(batch, db, d.day, d.word);
  }
  for (const d of old) publishGoldHints(batch, db, d.id, d.get('word'));
  for (let i = 0; i < writes.length; i += 400) {
    const chunk = db.batch();
    for (const [ref, data] of writes.slice(i, i + 400)) chunk.set(ref, data);
    await chunk.commit();
  }
  console.log(`Mots d’or publiés (indices compris, et ceux de ${old.length} dimanche(s) déjà commencé(s)).`);
}

// The days still being played somewhere (the earliest time zone's today) and the next 14, with how many
// players finished each one, printed only encrypted for the given public key (the logs may become public).
async function preview(keyFile) {
  const db = await firestore();
  const start = shiftDay(latestDay(), -1);
  const out = [];
  for (let i = 0; i < 16; i++) {
    const day = shiftDay(start, i);
    const secret = (await db.doc(`${P}dailySecrets/${day}`).get()).data();
    const results = i < 3 ? (await db.collection(P + 'dailyResults').where('day', '==', day).count().get()).data().count : 0;
    out.push({ day, word: secret?.word, hint: secret?.hint, category: secret?.category, difficulty: secret?.difficulty, results });
  }
  console.log(JSON.stringify(encrypt(out, await readFile(keyFile, 'utf8'))));
}

// Every word of every list (word, category, difficulty, hint and the list it comes from), to proofread
// categories and hints. Printed only encrypted for the given public key: the logs may become public.
async function listWords(keyFile) {
  const { private_key: privateKey } = await serviceAccount();
  const files = (await readdir(listDir)).filter((name) => /^words.*\.enc\.json$/.test(name)).sort();
  const out = [];
  for (const name of files) {
    for (const w of decrypt(JSON.parse(await readFile(new URL(name, listDir), 'utf8')), privateKey)) out.push({ list: name, ...w });
  }
  console.log(`${out.length} mots dans ${files.length} liste(s).`);
  console.log(JSON.stringify(encrypt(out, await readFile(keyFile, 'utf8'))));
}

// Publishes the replacements of the days not over yet. Who started a replaced day without finishing
// it starts again on the new word (the old consonants would no longer accept any answer).
async function replace() {
  const { private_key: privateKey } = await serviceAccount();
  const changes = await readChanges(privateKey);
  const days = changes.days.filter((d) => d.day >= shiftDay(latestDay(), -1));
  if (!days.length) { console.log('Aucun remplacement à publier.'); return; }
  const db = await firestore();
  const answers = new Map((await db.collection(P + 'dailySecrets').get()).docs.map((d) => [d.get('answer'), d.id]));
  for (const d of days) {
    const other = answers.get(normalize(d.word));
    // A word already planned later moves to its new day: the next seed gives that later day another word.
    if (other && other !== d.day && other <= shiftDay(latestDay(), 1)) throw new Error(`Le remplacement du ${d.day} est déjà le mot du ${other}`);
    if (other && other !== d.day) console.log(`Le mot du ${d.day} était prévu le ${other} : ce jour-là en recevra un autre au prochain seed.`);
  }
  for (const d of days) {
    const batch = db.batch();
    publish(batch, db, d);
    const sessions = await db.collection(P + 'dailySessions').where('day', '==', d.day).get();
    const open = sessions.docs.filter((s) => !s.get('finishedAt'));
    for (const s of open) batch.delete(s.ref);
    await batch.commit();
    console.log(`${d.day} remplacé : ${open.length} partie(s) en cours relancée(s), ${sessions.size - open.length} terminée(s) gardée(s).`);
  }
}

// The app ships its Classique cards and Double sens words in clear: none of them may be a secret
// daily word, or anyone could read the answer of that day. Only the number of clashes is printed
// (the logs may become public); with a public key, the clashing words are printed encrypted for it.
async function overlap(wordsFile, reportKeyFile) {
  const { private_key: privateKey } = await serviceAccount();
  // The Mot d'or words are secret too.
  const files = (await readdir(listDir)).filter((name) => /^(words.*|gold)\.enc\.json$/.test(name)).sort();
  const lists = await Promise.all(files.map(async (name) => decrypt(JSON.parse(await readFile(new URL(name, listDir), 'utf8')), privateKey)));
  const secret = new Set(combine(lists).words.map((w) => normalize(w.word)));
  const shipped = (await readFile(wordsFile, 'utf8')).split('\n').map((line) => line.trim().split(' ').at(-1)).filter(Boolean);
  const clashes = [...new Set(shipped.filter((word) => secret.has(normalize(word))))];
  console.log(`${shipped.length} mots de l'app comparés à ${secret.size} mots du jour secrets : ${clashes.length} en commun.`);
  if (!clashes.length) return;
  if (reportKeyFile) console.log(JSON.stringify(encrypt(clashes, await readFile(reportKeyFile, 'utf8'))));
  process.exitCode = 1;
}

// Command line only when run directly, not when another tool imports the functions above.
const [command, arg, arg2] = direct ? process.argv.slice(2).filter((a) => a !== '--en') : [];
if (command === 'public-key') {
  const { private_key: privateKey, client_email: email } = await serviceAccount();
  console.log(`Clé publique de ${email} :`);
  console.log(createPublicKey(privateKey).export({ type: 'spki', format: 'pem' }));
} else if (command === 'encrypt') {
  const words = parseList(await readFile(arg, 'utf8'));
  const name = `${arg2 ?? 'words'}.enc.json`;
  if (!/^(words[\w-]*|gold)\.enc\.json$/.test(name)) throw new Error('Le nom doit commencer par words (ou être gold)');
  await writeFile(new URL(name, listDir), JSON.stringify(encrypt(words, await readFile(publicKeyFile, 'utf8')), null, 1) + '\n');
  console.log(`${words.length} mots chiffrés dans daily/${name}`);
} else if (command === 'seed') {
  await seed(arg === '--dry');
} else if (command === 'overlap') {
  await overlap(arg, arg2);
} else if (command === 'encrypt-changes') {
  const changes = JSON.parse(await readFile(arg, 'utf8'));
  parseChanges(changes);
  await writeFile(new URL('changes.enc.json', listDir), JSON.stringify(encrypt(changes, await readFile(publicKeyFile, 'utf8')), null, 1) + '\n');
  console.log(`${changes.days?.length ?? 0} remplacement(s) chiffré(s) dans daily/changes.enc.json`);
} else if (command === 'preview') {
  await preview(arg);
} else if (command === 'list') {
  await listWords(arg);
} else if (command === 'replace') {
  await replace();
} else if (command === 'encrypt-trap') {
  const trap = JSON.parse(await readFile(arg, 'utf8'));
  parseTrap(trap);
  await writeFile(new URL(`piege-${trap.day}.enc.json`, listDir), JSON.stringify(encrypt(trap, await readFile(publicKeyFile, 'utf8')), null, 1) + '\n');
  console.log(`Jour piège ${trap.day} chiffré dans daily/piege-${trap.day}.enc.json`);
} else if (command === 'trap') {
  await publishTraps(arg);
} else if (command === 'trap-report') {
  await trapReport(arg);
} else if (command) {
  console.error(`Commande inconnue : ${command}`); process.exit(1);
}
