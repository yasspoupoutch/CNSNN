// 21 Dec 2026: during the quota block, the Grille/Phrase du jour times were saved on the phones but never
// published to the day's rankings (publishDefi reads first, and never retries). Publishes them from each
// player's synced progress (users/{uid}/private/progress json: defi[day].grid/phrase). Players: everyone
// who started the Mot du jour before FIX_TO (Paris). Usage: node tools/fix-defis.mjs [--apply]
import { initializeApp, cert, applicationDefault } from 'firebase-admin/app';
import { getFirestore, FieldValue } from 'firebase-admin/firestore';
const DAY = process.env.FIX_DAY || '2026-12-21';
const TO = process.env.FIX_TO || '09:05';
const APPLY = process.argv.includes('--apply');
initializeApp({ credential: process.env.CNSNN_SA_JSON ? cert(JSON.parse(process.env.CNSNN_SA_JSON)) : applicationDefault() });
const db = getFirestore();
const dayIndex = (k) => Math.floor(Date.UTC(+k.slice(0, 4), +k.slice(5, 7) - 1, +k.slice(8, 10)) / 86400000);
const hm = (ts) => ts.toDate().toLocaleTimeString('fr-FR', { timeZone: 'Europe/Paris', hour: '2-digit', minute: '2-digit' });
const sessions = await db.collection('dailySessions').where('day', '==', DAY).get();
const uids = [...new Set(sessions.docs.map((d) => d.data()).filter((s) => !s.web && hm(s.startedAt) < TO).map((s) => s.userId))];
let n = 0;
for (const uid of uids) {
  const [prog, grid, phrase, lb, user] = await db.getAll(db.doc(`users/${uid}/private/progress`), db.doc(`gridResults/${uid}_${DAY}`),
    db.doc(`phraseResults/${uid}_${DAY}`), db.doc(`leaderboard/${uid}`), db.doc(`users/${uid}`));
  let defi = null;
  try { defi = JSON.parse(prog.data()?.json ?? '{}').defi?.[DAY] ?? null; } catch { }
  if (!defi) continue;
  const username = user.data()?.username ?? 'Joueur';
  for (const [kind, col, doc] of [['grid', 'gridResults', grid], ['phrase', 'phraseResults', phrase]]) {
    const r = defi[kind];
    if (!r || doc.exists) continue;
    const timeMs = Math.min(Math.max(r.timeMs, 3000), 3600000);
    const line = { uid, username, day: DAY, timeMs, hints: Math.min(Math.max(r.hints ?? 0, 0), 40), rank: dayIndex(DAY) * 10000000 + timeMs, at: FieldValue.serverTimestamp() };
    const l = lb.data() ?? {};
    if (l.avatar != null) line.avatar = l.avatar;
    if (l.sign != null) line.sign = l.sign;
    n++;
    console.log(`- ${username} : ${kind === 'grid' ? 'Grille' : 'Phrase'} ${Math.round(timeMs / 1000)} s${APPLY ? ' publiée' : ' à publier'}`);
    if (APPLY) await db.doc(`${col}/${uid}_${DAY}`).set(line);
  }
}
console.log(`${uids.length} joueurs regardés, ${n} temps ${APPLY ? 'publiés' : 'à publier (aperçu)'}.`);
