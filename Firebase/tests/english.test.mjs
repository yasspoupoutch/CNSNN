// 2.0 English (Yasin 24 Dec): the English Mot du jour, rankings and Sprint live in en_ collections, with
// the same checks as the French ones, and neither language can move or open the other's documents.
import { readFileSync } from 'node:fs';
import { before, after, beforeEach, test } from 'node:test';
import assert from 'node:assert/strict';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { doc, setDoc, updateDoc, getDoc, serverTimestamp, writeBatch, Timestamp } from 'firebase/firestore';
import { sprintRank } from '../tools/sprint.mjs';

let env;
before(async () => { env = await initializeTestEnvironment({ projectId: 'demo-cnsnn-english', firestore: { rules: readFileSync('firestore.rules', 'utf8') } }); });
after(async () => { await env?.cleanup(); });
beforeEach(async () => { await env.clearFirestore(); });

const user = (uid = 'alice') => env.authenticatedContext(uid).firestore();
const seed = (path, data) => env.withSecurityRulesDisabled(async (c) => { await setDoc(doc(c.firestore(), path), data); });
const patch = (path, data) => env.withSecurityRulesDisabled(async (c) => { await updateDoc(doc(c.firestore(), path), data); });
const read = async (path) => { let d; await env.withSecurityRulesDisabled(async (c) => { d = (await getDoc(doc(c.firestore(), path))).data(); }); return d; };
function parisKey(date = new Date()) {
  const p = new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Paris', year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(date);
  const g = (t) => p.find((x) => x.type === t).value; return `${g('year')}-${g('month')}-${g('day')}`;
}
const dayIndex = (key) => Math.round(Date.parse(`${key}T00:00:00Z`) / 86400000);
const monthIndex = (key) => Number(key.slice(0, 4)) * 12 + Number(key.slice(5, 7)) - 1;
const weekIndex = (key) => Math.floor((dayIndex(key) + 3) / 7);

async function signUp(uid = 'alice', username = 'Alice') {
  const db = user(uid), b = writeBatch(db);
  b.set(doc(db, `usernames/${username.toLowerCase()}`), { uid, createdAt: serverTimestamp() });
  b.set(doc(db, `users/${uid}`), { uid, username, createdAt: serverTimestamp(), updatedAt: serverTimestamp(), score: 0, gamesPlayed: 0, correctAnswers: 0, bestTimeMs: null, currentStreak: 0 });
  await assertSucceeds(b.commit());
}
// Today's word in both languages: CHOCOLAT in French, HOUSE in English.
async function publishDay(day) {
  for (const [p, answer, word] of [['', 'CHOCOLAT', 'Chocolat'], ['en_', 'HOUSE', 'House']]) {
    await seed(`${p}dailyPuzzles/${day}`, { consonants: answer.replace(/[AEIOUY]/g, ''), category: 'Objets', difficulty: 'Facile' });
    await seed(`${p}dailyHints/${day}`, { hint: 'A clue of the day.' });
    await seed(`${p}dailySecrets/${day}`, { answer, word, hint: 'A clue of the day.', category: 'Objets', difficulty: 'Facile' });
  }
}
async function start(p, uid = 'alice', day = parisKey()) {
  const path = `${p}dailySessions/${uid}_${day}`;
  await assertSucceeds(setDoc(doc(user(uid), path), { userId: uid, day, cardId: `secret-${day}`, startedAt: serverTimestamp(), hintUsed: false }));
  await patch(path, { startedAt: Timestamp.fromMillis(Date.now() - 10000) });
  return path;
}
async function guess(path, word, uid = 'alice') {
  const s = await read(path);
  await assertSucceeds(updateDoc(doc(user(uid), path), { guesses: (s.guesses ?? 0) + 1, guess: word, guessAt: serverTimestamp() }));
  await patch(path, { guessAt: Timestamp.fromMillis(Date.now() - 5000) });
}
const win = (path, answer, uid = 'alice') => updateDoc(doc(user(uid), path), { finishedAt: serverTimestamp(), correct: true, wrongAnswers: 0, answer });
// The result and the first tally, as the app writes them, into `results` and `board`.
async function publishResult(results, board, sessionPath, uid = 'alice', day = parisKey()) {
  const s = await read(sessionPath);
  const timeMs = s.finishedAt.toMillis() - s.startedAt.toMillis(), scoreMs = timeMs + (s.hintUsed ? 60000 : 0);
  const r = { userId: uid, username: 'Alice', day, cardId: s.cardId, correct: true, usedHint: s.hintUsed, wrongAnswers: s.wrongAnswers, timeMs, scoreMs,
    rank: dayIndex(day) * 1000000 + scoreMs, startedAt: s.startedAt, finishedAt: s.finishedAt };
  const w = weekIndex(day), m = monthIndex(day);
  const t = { uid, username: 'Alice', played: 1, wins: 1, streak: 1, bestStreak: 1, bestTimeMs: timeMs, lastWinDay: day, lastResult: day, updatedAt: serverTimestamp(),
    month: m, monthSaved: 600000 - scoreMs, monthPlayed: 1, monthRank: m * 100000000 + 600000 - scoreMs,
    week: w, weekFound: 1, weekTimeMs: scoreMs, weekPlayed: 1, weekRank: w * 100000000 + 10000000 + (9999999 - scoreMs) };
  const db = user(uid), b = writeBatch(db);
  b.set(doc(db, `${results}/${uid}_${day}`), r); b.set(doc(db, `${board}/${uid}`), t);
  return b.commit();
}

test('English Mot du jour: its own word, session, result and totals, apart from the French ones', async () => {
  await signUp(); await publishDay(parisKey());
  const day = parisKey(), db = user();
  await assertSucceeds(getDoc(doc(db, `en_dailyPuzzles/${day}`)));
  await assertFails(getDoc(doc(db, `en_dailySecrets/${day}`)));
  // A French session opens neither the English clue nor the English word.
  const fr = await start('');
  await assertSucceeds(updateDoc(doc(db, fr), { hintUsed: true }));
  await assertSucceeds(getDoc(doc(db, `dailyHints/${day}`)));
  await assertFails(getDoc(doc(db, `en_dailyHints/${day}`)));
  const en = await start('en_');
  // The French word does not win the English day; the English one does.
  await guess(en, 'CHOCOLAT');
  await assertFails(win(en, 'CHOCOLAT'));
  await guess(en, 'HOUSE');
  await assertSucceeds(updateDoc(doc(db, en), { finishedAt: serverTimestamp(), correct: true, wrongAnswers: 1, answer: 'HOUSE' }));
  await assertSucceeds(getDoc(doc(db, `en_dailySecrets/${day}`)));
  await assertFails(getDoc(doc(db, `dailySecrets/${day}`)));
  // The English result goes with the English totals only.
  await assertFails(publishResult('en_dailyResults', 'leaderboard', en));
  await assertFails(publishResult('dailyResults', 'en_leaderboard', en));
  await assertSucceeds(publishResult('en_dailyResults', 'en_leaderboard', en));
  assert.equal((await read('en_leaderboard/alice')).wins, 1);
  assert.equal(await read('leaderboard/alice'), undefined);
  // The French day is still to play: winning it moves only the French totals.
  await guess(fr, 'CHOCOLAT');
  await assertSucceeds(win(fr, 'CHOCOLAT'));
  await assertSucceeds(publishResult('dailyResults', 'leaderboard', fr));
  assert.equal((await read('leaderboard/alice')).played, 1);
  assert.equal((await read('en_leaderboard/alice')).played, 1);
});

test('English Sprint ranking: a record comes from an English game only', async () => {
  await signUp();
  const db = user();
  await assertSucceeds(setDoc(doc(db, 'en_sprintRuns/alice'), { startedAt: serverTimestamp() }));
  const startedAt = Timestamp.fromMillis(Date.now() - 92000);
  await patch('en_sprintRuns/alice', { startedAt });
  const line = { uid: 'alice', username: 'Alice', best: 12, rank: sprintRank(12, startedAt.toMillis()), startedAt, at: serverTimestamp() };
  // No French game was started: the English game does not make a French record.
  await assertFails(setDoc(doc(db, 'sprintRecords/alice'), line));
  await assertSucceeds(setDoc(doc(db, 'en_sprintRecords/alice'), line));
  await assertSucceeds(updateDoc(doc(db, 'en_sprintRecords/alice'), { avatar: 3 }));
  await assertFails(getDoc(doc(user('bob'), 'en_sprintRuns/alice')));
  await assertSucceeds(getDoc(doc(user('bob'), 'en_sprintRecords/alice')));
});

test('English progress is synced apart, private to its owner', async () => {
  await signUp();
  const data = { json: '{}', schema: 1, updatedAt: serverTimestamp() };
  await assertSucceeds(setDoc(doc(user(), 'users/alice/private/progress_en'), data));
  await assertFails(setDoc(doc(user('bob'), 'users/alice/private/progress_en'), data));
  await assertFails(getDoc(doc(user('bob'), 'users/alice/private/progress_en')));
  await assertFails(setDoc(doc(user(), 'users/alice/private/progress_de'), data));
});
