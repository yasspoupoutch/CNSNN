// 21 Dec 2026: the Spark read quota refused Mot du jour finishes from ~6h30 to 9h Paris. Every
// player who started the day's word in that window and could not finish it normally gets the word
// counted as FOUND in FIX_SECONDS (Yasin's decision), with the hints they really took (unless
// FIX_NO_PENALTY=1). Writes the session, the day's result and the leaderboard totals exactly as the
// app's publishDailyResult + tally would, correcting the late or lost finishes already tallied.
// Usage: node tools/fix-bloques.mjs [--apply]   (without --apply: reads only and prints the plan)
import { initializeApp, cert, applicationDefault } from 'firebase-admin/app';
import { getFirestore, Timestamp, FieldValue } from 'firebase-admin/firestore';

const DAY = process.env.FIX_DAY || '2026-12-21';
const FROM = process.env.FIX_FROM || '06:00';   // Paris, window of the starts
const TO = process.env.FIX_TO || '09:00';
const T = Number(process.env.FIX_SECONDS || 15) * 1000;
const NO_PENALTY = process.env.FIX_NO_PENALTY === '1';
const APPLY = process.argv.includes('--apply');
// Explicit sessions (first characters of their id), whatever their start or finish: FIX_IDS=xIf7Nx,NNZy9v
const IDS = (process.env.FIX_IDS || '').split(',').map((x) => x.trim()).filter(Boolean);

initializeApp({ credential: process.env.CNSNN_SA_JSON ? cert(JSON.parse(process.env.CNSNN_SA_JSON)) : applicationDefault() });
const db = getFirestore();

const dayMs = (k) => Date.UTC(+k.slice(0, 4), +k.slice(5, 7) - 1, +k.slice(8, 10));
const dayIndex = (k) => Math.floor(dayMs(k) / 86400000);
const key = (n) => new Date(n * 86400000).toISOString().slice(0, 10);
const weekIndex = (k) => Math.floor((dayIndex(k) + 3) / 7);
const monthIndex = (k) => +k.slice(0, 4) * 12 + +k.slice(5, 7) - 1;
const dailyScore = (t, hint, vowels, letters, correct) => correct ? Math.min(t + (hint ? 60000 : vowels ? 30000 : 0) + letters * 30000, 600000) : 600000;
const dailyRank = (k, score, correct) => dayIndex(k) * 1000000 + (correct ? score : 999999);
const revealedRank = (k, t) => dayIndex(k) * 1000000 + 600001 + Math.min(t, 399997);
const paris = (ts) => ts.toDate().toLocaleTimeString('fr-FR', { timeZone: 'Europe/Paris' });
const hm = (ts) => ts.toDate().toLocaleTimeString('fr-FR', { timeZone: 'Europe/Paris', hour: '2-digit', minute: '2-digit' });

const sessions = await db.collection('dailySessions').where('day', '==', DAY).get();
const winner = sessions.docs.map((d) => d.data()).find((s) => s.correct === true && s.answer && !s.variant);
if (!winner) throw new Error('Pas de bonne réponse trouvée pour ' + DAY);
const ANSWER = winner.answer;

const targets = [];
for (const d of sessions.docs) {
  const s = d.data();
  if (s.web || s.catchUp || (s.variant ?? 0) !== 0) continue;
  const time = s.finishedAt ? s.finishedAt.toMillis() - s.startedAt.toMillis() : null;
  if (IDS.length) {
    if (!IDS.some((p) => d.id.startsWith(p)) || (s.correct === true && time === T)) continue;
  } else {
    const h = hm(s.startedAt);
    if (h < FROM || h >= TO) continue;
    if (s.finishedAt && s.correct === true && time < 600000) continue; // finished normally
  }
  targets.push({ id: d.id, s });
}
console.log(`${DAY} : ${sessions.size} sessions, ${targets.length} joueurs à corriger, mot ${ANSWER.length} lettres, ${T / 1000} s${NO_PENALTY ? ' sans pénalité' : ' + indices pris'}${APPLY ? '' : ' (APERÇU, rien écrit)'}`);

for (const { id, s } of targets) {
  const uid = s.userId;
  const [resDoc, lbDoc, userDoc] = await Promise.all([
    db.doc(`dailyResults/${id}`).get(), db.doc(`leaderboard/${uid}`).get(), db.doc(`users/${uid}`).get()]);
  const oldR = resDoc.exists ? resDoc.data() : null;
  const lb = lbDoc.exists ? lbDoc.data() : null;
  const username = userDoc.data()?.username ?? oldR?.username ?? lb?.username ?? 'Joueur';
  const hint = NO_PENALTY ? false : s.hintUsed === true;
  const vowels = NO_PENALTY ? false : s.vowelsUsed === true;
  const letters = NO_PENALTY ? 0 : (s.lettersUsed ?? 0);
  const tried = s.tried ?? [];
  const wrong = tried.filter((w) => w !== ANSWER).length;
  const startedAt = s.startedAt;
  const finishedAt = Timestamp.fromMillis(startedAt.toMillis() + T);
  const timeMs = T;
  const scoreMs = dailyScore(timeMs, hint, vowels, letters, true);
  const rank = dailyRank(DAY, scoreMs, true);

  // Totals: start from the line as it was before today's result.
  let base = lb ? { ...lb } : null;
  let oldStreakBefore = null;
  if (oldR && base) {
    const oldScore = oldR.scoreMs;
    base.played -= 1;
    if (oldR.correct) base.wins -= 1;
    base.monthSaved -= 600000 - oldScore; base.monthPlayed -= 1;
    if ('week' in base) { base.weekPlayed -= 1; if (oldR.correct) { base.weekFound -= 1; base.weekTimeMs -= oldScore; } }
    if (!oldR.correct) {
      // The loss reset the streak: rebuild it from the days won before (frozen days count as played).
      const frozen = new Set(base.frozen ?? []);
      let n = 0, k = dayIndex(DAY) - 1;
      for (;;) {
        const kk = key(k);
        if (frozen.has(kk)) { k--; continue; }
        const r = await db.doc(`dailyResults/${uid}_${kk}`).get();
        if (!r.exists || r.data().correct !== true || r.data().catchUp === true) break;
        n++; k--;
      }
      oldStreakBefore = n; base.streak = n;
    }
  }
  const old = base;
  const lastWin = old?.lastWinDay ?? '';
  const laterWin = DAY > lastWin;
  let streak, freezes, frozen, lastWinDay, bestStreak;
  if (oldR?.correct) {
    // The late win already counted for the streak and the freezes.
    streak = old.streak; freezes = old.freezes; frozen = old.frozen; lastWinDay = old.lastWinDay; bestStreak = old.bestStreak;
  } else {
    const have = old?.freezes ?? 0;
    const previous = lastWin && dayIndex(DAY) - 1 === dayIndex(lastWin);
    const gap = lastWin ? dayIndex(DAY) - dayIndex(lastWin) - 1 : 0;
    const use = laterWin && gap >= 1 && gap <= Math.min(have, 2) ? gap : 0;
    streak = laterWin ? (previous || use > 0 ? (old?.streak ?? 0) + 1 : 1) : (old?.streak ?? 0);
    freezes = Math.min(2, have - use + (laterWin && streak % 7 === 0 ? 1 : 0));
    frozen = [...(old?.frozen ?? []), ...Array.from({ length: use }, (_, i) => key(dayIndex(DAY) - use + i))];
    lastWinDay = laterWin ? DAY : lastWin;
    bestStreak = Math.max(old?.bestStreak ?? 0, streak);
  }
  const month = monthIndex(DAY), week = weekIndex(DAY);
  const sameMonth = (old?.month ?? 0) === month, sameWeek = (old?.week ?? 0) === week;
  const monthSaved = (sameMonth ? old.monthSaved : 0) + 600000 - scoreMs;
  const weekFound = (sameWeek ? old.weekFound : 0) + 1;
  const weekTimeMs = (sameWeek ? old.weekTimeMs : 0) + scoreMs;
  const tally = {
    uid, username, played: (old?.played ?? 0) + 1, wins: (old?.wins ?? 0) + 1,
    streak, bestStreak, bestTimeMs: old?.bestTimeMs == null ? timeMs : Math.min(old.bestTimeMs, timeMs),
    lastWinDay, lastResult: DAY, updatedAt: FieldValue.serverTimestamp(),
    month, monthSaved, monthPlayed: (sameMonth ? old.monthPlayed : 0) + 1, monthRank: month * 100000000 + monthSaved,
    week, weekFound, weekTimeMs, weekPlayed: (sameWeek ? old.weekPlayed : 0) + 1,
    weekRank: week * 100000000 + weekFound * 10000000 + (9999999 - weekTimeMs),
    freezes, frozen,
  };
  if (lb?.avatar != null) tally.avatar = lb.avatar;
  if (lb?.sign != null) tally.sign = lb.sign;
  const result = { userId: uid, username, day: DAY, cardId: s.cardId, correct: true, usedHint: hint, wrongAnswers: wrong,
    timeMs, scoreMs, rank, startedAt, finishedAt };
  if (vowels) result.usedVowels = true;
  if (letters > 0) result.usedLetters = letters;
  if (tally.avatar != null) result.avatar = tally.avatar;
  if (tally.sign != null) result.sign = tally.sign;
  const session = { finishedAt, correct: true, wrongAnswers: wrong, answer: ANSWER, revealed: FieldValue.delete(),
    hintUsed: hint, vowelsUsed: vowels ? true : FieldValue.delete(), lettersUsed: letters > 0 ? letters : FieldValue.delete() };

  const before = oldR ? `${oldR.correct ? 'trouvé' : 'raté'} ${Math.round(oldR.timeMs / 1000)} s` : 'pas fini';
  console.log(`- ${username} (début ${paris(startedAt)}) : ${before} -> trouvé ${timeMs / 1000} s, score ${scoreMs / 1000} s ; série ${lb?.streak ?? 0}${oldStreakBefore != null ? ` (avant la défaite ${oldStreakBefore})` : ''} -> ${streak} ; semaine ${weekFound} mot(s)`);
  if (!APPLY) continue;
  const batch = db.batch();
  batch.update(db.doc(`dailySessions/${id}`), session);
  batch.set(db.doc(`dailyResults/${id}`), result);
  batch.set(db.doc(`leaderboard/${uid}`), { ...(lb ?? {}), ...tally });
  await batch.commit();
}
console.log(APPLY ? 'Écrit.' : 'Aperçu seulement : relancer avec --apply pour écrire.');
