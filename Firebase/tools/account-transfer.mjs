// Moves a player's history from a lost account onto the new one they play on now (asked by Yasin on
// 23 December 2026 for Hibiscus, who lost "Hibiscus 🌺" and plays as "Hibiscus2🌺"). No e-mail needed:
// it is a copy between two accounts that the admin key makes.
// - Synced progress: the old copy is merged into the new one, as the apps merge two devices (history only
//   grows), so the phone takes the old games in at its next sync.
// - Mot du jour results: moved onto the new account under its pseudo (copied, then removed from the old one,
//   so a past day does not list the player twice). Days the new account already has are left alone.
// - Mot du jour tallies (leaderboard): played and won days added, best streak and best time kept.
// - Sprint record line: the best of the two, under the new pseudo.
// The old account keeps its pseudo and profile. Prints only counts.
// Usage: account-transfer.mjs "old pseudo" "new pseudo" [appliquer]   Needs GOOGLE_APPLICATION_CREDENTIALS.
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getFirestore, FieldValue } from 'firebase-admin/firestore';

const [oldName, newName, mode] = process.argv.slice(2);
const apply = mode === 'appliquer';
initializeApp({ credential: applicationDefault(), projectId: 'cnsnn-9ctosy' });
const db = getFirestore();

const one = async (name) => {
  const found = (await db.collection('users').where('username', '==', name).get()).docs;
  if (found.length !== 1) { console.error(`${found.length} compte(s) avec le pseudo ${name} : rien fait.`); process.exit(1); }
  return found[0].id;
};
const from = await one(oldName);
const to = await one(newName);
if (from === to) { console.error('Même compte : rien fait.'); process.exit(1); }

const normalize = (w) => String(w ?? '').normalize('NFD').replace(/\p{M}/gu, '').toUpperCase().replace(/[^A-Z]/g, '');
// Same rules as Progress.merged(with:) in Core/Models.swift (mine = the new account).
export function mergeProgress(mine, theirs) {
  const r = { ...mine, attempts: [...(mine.attempts ?? [])] };
  if (!r.username) r.username = theirs.username;
  const ids = new Set(r.attempts.map((a) => a.id));
  const days = new Set(r.attempts.map((a) => a.dailyKey).filter(Boolean));
  for (const a of theirs.attempts ?? []) {
    if (ids.has(a.id)) continue;
    if (a.dailyKey) { if (days.has(a.dailyKey)) continue; days.add(a.dailyKey); }
    ids.add(a.id); r.attempts.push(a);
  }
  r.attempts.sort((a, b) => a.date - b.date);
  r.dailyStarted = { ...(theirs.dailyStarted ?? {}), ...(mine.dailyStarted ?? {}) };
  r.dailyStartedAt = { ...(theirs.dailyStartedAt ?? {}), ...(mine.dailyStartedAt ?? {}) };
  if (theirs.dailyWords) {
    const w = { ...(mine.dailyWords ?? {}) };
    for (const [k, v] of Object.entries(theirs.dailyWords)) if (!w[k] || !w[k].wordFull) w[k] = v;
    r.dailyWords = w;
  }
  const subs = [...(mine.submissions ?? [])];
  for (const s of theirs.submissions ?? []) {
    const i = subs.findIndex((x) => normalize(x.card?.wordFull) === normalize(s.card?.wordFull));
    if (i < 0) subs.push(s);
    else if (subs[i].card?.status === 'pending' && s.card?.status !== 'pending') subs[i] = s;
  }
  r.submissions = subs;
  if (!r.recentCards?.length) r.recentCards = theirs.recentCards ?? [];
  if (theirs.rulesVersion != null && theirs.rulesVersion > (r.rulesVersion ?? 0)) r.rulesVersion = theirs.rulesVersion;
  if (theirs.modes) {
    const m = structuredClone(mine.modes ?? {});
    for (const [key, rec] of Object.entries(theirs.modes)) {
      const t = (m[key] ??= { best: {}, counts: {} });
      t.best ??= {}; t.counts ??= {};
      for (const [b, v] of Object.entries(rec.best ?? {})) t.best[b] = Math.max(t.best[b] ?? 0, v);
      for (const [c, devices] of Object.entries(rec.counts ?? {})) {
        t.counts[c] ??= {};
        for (const [d, v] of Object.entries(devices)) t.counts[c][d] = Math.max(t.counts[c][d] ?? 0, v);
      }
    }
    r.modes = m;
  }
  if (theirs.defi) r.defi = { ...theirs.defi, ...(mine.defi ?? {}) };
  if (theirs.seenCards) {
    const seen = new Set(); const out = [];
    for (const id of [...theirs.seenCards, ...(mine.seenCards ?? [])].reverse()) if (!seen.has(id)) { seen.add(id); out.push(id); }
    r.seenCards = out.slice(0, 2000).reverse();
  }
  return r;
}

// 1. Progress
const parse = (d) => { try { return JSON.parse(d.exists ? d.get('json') ?? '{}' : '{}'); } catch { return null; } };
const oldProgress = parse(await db.doc(`users/${from}/private/progress`).get());
if (!oldProgress) { console.error('Ancien historique illisible : rien fait.'); process.exit(1); }
const newRef = db.doc(`users/${to}/private/progress`);
await db.runTransaction(async (tx) => {
  const snap = await tx.get(newRef);
  const mine = parse(snap);
  if (!mine) throw new Error('Nouvel historique illisible.');
  const merged = mergeProgress(mine, oldProgress);
  const json = JSON.stringify(merged);
  console.log(`Historique : ${mine.attempts?.length ?? 0} -> ${merged.attempts.length} parties (${merged.attempts.filter((a) => a.mode === 'daily').length} Mots du jour), ${json.length} octets.`);
  if (json.length > 900_000) throw new Error('Historique trop gros.');
  if (apply) tx.set(newRef, { json, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
});

// 2. Mot du jour results
const oldResults = (await db.collection('dailyResults').where('userId', '==', from).get()).docs;
let moved = 0, kept = 0;
for (const d of oldResults) {
  const day = d.get('day');
  const target = db.doc(`dailyResults/${to}_${day}`);
  if ((await target.get()).exists) { kept++; continue; }
  if (apply) {
    const batch = db.batch();
    batch.set(target, { ...d.data(), userId: to, username: newName });
    batch.delete(d.ref);
    await batch.commit();
  }
  moved++;
}
console.log(`Mots du jour : ${moved} déplacé(s), ${kept} jour(s) déjà sur le nouveau compte.`);

// 3. Tallies
const oldBoard = await db.doc(`leaderboard/${from}`).get();
const newBoardRef = db.doc(`leaderboard/${to}`);
if (oldBoard.exists) {
  await db.runTransaction(async (tx) => {
    const n = await tx.get(newBoardRef);
    if (!n.exists) { console.log('Pas de ligne Mot du jour sur le nouveau compte : compteurs non touchés.'); return; }
    const o = oldBoard.data(), m = n.data();
    const best = [o.bestTimeMs, m.bestTimeMs].filter((v) => v != null);
    const fields = {
      played: (m.played ?? 0) + (o.played ?? 0), wins: (m.wins ?? 0) + (o.wins ?? 0),
      bestStreak: Math.max(m.bestStreak ?? 0, o.bestStreak ?? 0), bestTimeMs: best.length ? Math.min(...best) : null,
    };
    console.log(`Compteurs : joués ${m.played} -> ${fields.played}, trouvés ${m.wins} -> ${fields.wins}, meilleure série ${fields.bestStreak}.`);
    if (apply) { tx.update(newBoardRef, fields); tx.delete(oldBoard.ref); }
  });
}

// 4. Sprint record line
const oldSprint = await db.doc(`sprintRecords/${from}`).get();
if (oldSprint.exists) {
  const newSprintRef = db.doc(`sprintRecords/${to}`);
  const n = await newSprintRef.get();
  const better = !n.exists || (oldSprint.get('best') ?? 0) > (n.get('best') ?? 0);
  console.log(`Sprint : record ${oldSprint.get('best')} ${better ? 'repris' : 'déjà battu'} sur le nouveau compte.`);
  if (apply) {
    const batch = db.batch();
    if (better) batch.set(newSprintRef, { ...oldSprint.data(), uid: to, username: newName });
    batch.delete(oldSprint.ref);
    await batch.commit();
  }
}
console.log(apply ? 'Transfert fait.' : 'Simulation seulement (rien écrit).');
