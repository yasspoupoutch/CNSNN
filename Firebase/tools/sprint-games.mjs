// Sprint: the players who played the most Sprint games (finished games, from the synced progress),
// with their phone record and their line in the Sprint ranking (best, start and send time, in Paris
// time). Read-only. Prints only pseudos (already public in the rankings) and numbers.
// Costs about one read per player with a pseudo plus one per Sprint ranking line.
// Usage: sprint-games.mjs [top=30]   Needs GOOGLE_APPLICATION_CREDENTIALS.
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';

initializeApp({ credential: applicationDefault(), projectId: 'cnsnn-9ctosy' });
const db = getFirestore();
const top = Number(process.argv[2] ?? 30);
const paris = (t) => t ? new Intl.DateTimeFormat('fr-FR', { timeZone: 'Europe/Paris', dateStyle: 'short', timeStyle: 'medium' }).format(t.toDate()) : '-';

const records = new Map((await db.collection('sprintRecords').get()).docs.map((d) => [d.id, d.data()]));
const users = (await db.collection('users').select('username').get()).docs.filter((d) => d.get('username'));
const progress = users.length ? await db.getAll(...users.map((u) => db.doc(`users/${u.id}/private/progress`)), { fieldMask: ['json'] }) : [];
const rows = users.map((u, i) => {
  let p = {};
  try { p = JSON.parse(progress[i].exists ? progress[i].get('json') ?? '{}' : '{}'); } catch { /* unreadable */ }
  const s = p.modes?.sprint;
  const line = records.get(u.id);
  return {
    pseudo: u.get('username'),
    games: Object.values(s?.counts?.games ?? {}).reduce((a, b) => a + b, 0),
    phone: s?.best?.words ?? 0,
    line: line?.best ?? 0,
    started: paris(line?.startedAt), sent: paris(line?.at),
    seconds: line?.startedAt && line?.at ? Math.round((line.at.toMillis() - line.startedAt.toMillis()) / 1000) : null,
    suspended: line?.suspended === true,
  };
});
const show = (r, n) => console.log(`${n}. ${r.pseudo} : ${r.games} parties, record téléphone ${r.phone}, classement ${r.line}` +
  (r.line ? ` (début ${r.started}, envoi ${r.sent}, écart ${r.seconds} s${r.suspended ? ', SUSPENDU' : ''})` : ''));

console.log(`\n=== Meilleurs scores Sprint (25 mots ou plus) ===`);
rows.filter((r) => r.line >= 25 || r.phone >= 25).sort((a, b) => b.line - a.line).forEach((r, i) => show(r, i + 1));
console.log(`\n=== Top ${top} : le plus de parties de Sprint ===`);
rows.filter((r) => r.games > 0).sort((a, b) => b.games - a.games).slice(0, top).forEach((r, i) => show(r, i + 1));
console.log(`\nJoueurs ayant fait au moins un Sprint : ${rows.filter((r) => r.games > 0).length}.`);
