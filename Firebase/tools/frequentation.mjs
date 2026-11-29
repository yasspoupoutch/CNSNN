// Attendance summary, counts only (no pseudo, no email, no id), so the log can be read as is: new
// accounts per week and per day, whether they come back (next day, within 7 days, several days, last
// 7 days), active players per day, the anonymous daily counters (stats/{day}: opens and new phones per
// platform, games per mode) and the challenges / duels / invite links created. A day of activity is a
// daily word result or a Classique word played (dates from the synced progress). Read-only. Costs about
// one read per account plus one per daily result and one per day of counters (a few thousand reads).
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore } from 'firebase-admin/firestore';
import { shiftDay } from './daily.mjs';

initializeApp({ credential: applicationDefault(), projectId: 'cnsnn-9ctosy' });
const db = getFirestore();
const APPLE_EPOCH = 978307200;
const paris = (d) => d.toLocaleDateString('sv-SE', { timeZone: 'Europe/Paris' });
const today = paris(new Date());
const monday = (day) => { const d = new Date(day + 'T12:00:00Z'); return shiftDay(day, -((d.getUTCDay() + 6) % 7)); };
const diffDays = (a, b) => Math.round((Date.parse(b + 'T12:00:00Z') - Date.parse(a + 'T12:00:00Z')) / 86400000);
const pct = (n, d) => (d ? `${Math.round((100 * n) / d)} %` : '-');
const pad = (s, n) => String(s).padStart(n);

// Accounts (Auth, no Firestore read).
const accounts = new Map();
let pageToken;
do {
  const page = await getAuth().listUsers(1000, pageToken);
  for (const u of page.users) accounts.set(u.uid, u);
  pageToken = page.pageToken;
} while (pageToken);

const profiles = (await db.collection('users').select('createdAt').get()).docs;
const named = new Set(profiles.map((p) => p.id));
const activity = new Map(); // uid -> Set of days
const mark = (uid, day) => { if (!activity.has(uid)) activity.set(uid, new Set()); activity.get(uid).add(day); };
const perMode = new Map(); // uid -> {daily, classic, sprint, survival, duo}

for (const d of (await db.collection('dailyResults').select('userId', 'day', 'finishedAt').get()).docs) {
  const uid = d.get('userId');
  const fin = d.get('finishedAt');
  mark(uid, fin?.toDate ? paris(fin.toDate()) : d.get('day'));
  const m = perMode.get(uid) ?? {}; m.daily = (m.daily ?? 0) + 1; perMode.set(uid, m);
}
const progress = profiles.length ? await db.getAll(...profiles.map((p) => db.doc(`users/${p.id}/private/progress`)), { fieldMask: ['json'] }) : [];
progress.forEach((doc, i) => {
  const uid = profiles[i].id;
  let p = {};
  try { p = JSON.parse(doc.exists ? doc.get('json') ?? '{}' : '{}'); } catch { /* unreadable */ }
  const m = perMode.get(uid) ?? {};
  for (const a of p.attempts ?? []) {
    if (typeof a.date === 'number') mark(uid, paris(new Date((a.date + APPLE_EPOCH) * 1000)));
    if (a.mode === 'classic') m.classic = (m.classic ?? 0) + 1;
  }
  const games = (key) => Object.values(p.modes?.[key]?.counts?.games ?? {}).reduce((a, b) => a + b, 0);
  m.sprint = games('sprint'); m.survival = games('survival'); m.duo = games('duo');
  perMode.set(uid, m);
});

// Cohorts by week of account creation (Paris).
const created = (uid) => {
  const prof = profiles.find((p) => p.id === uid);
  const t = prof?.get('createdAt')?.toDate?.() ?? new Date(accounts.get(uid).metadata.creationTime);
  return paris(t);
};
const rows = [...accounts.keys()].map((uid) => {
  const day = created(uid);
  const days = [...(activity.get(uid) ?? [])].sort();
  const after = days.map((d) => diffDays(day, d));
  return {
    day, week: monday(day), pseudo: named.has(uid), email: !!accounts.get(uid).email,
    played: days.length > 0,
    d1: after.includes(1), d2to7: after.some((x) => x >= 1 && x <= 7), multi: days.length >= 2,
    days3: days.length >= 3, last7: days.some((d) => diffDays(d, today) <= 7 && diffDays(d, today) >= 1),
    activeDays: days.length, old: diffDays(day, today),
  };
});

console.log(`=== Comptes au ${today} : ${rows.length} (avec pseudo ${rows.filter((r) => r.pseudo).length}, compte e-mail ${rows.filter((r) => r.email).length}, invités ${rows.filter((r) => !r.email).length})`);
console.log('A joué = au moins 1 mot du jour ou 1 mot en Classique. J+1 = revenu le lendemain. J+1..7 = revenu dans la semaine. 2j+/3j+ = jours de jeu différents. 7 derniers jours = a joué depuis le ' + shiftDay(today, -7) + '.');
console.log('Semaine du   Comptes  Pseudo  A joué   J+1     J+1..7   2j+     3j+     7 derniers j');
const weeks = [...new Set(rows.map((r) => r.week))].sort();
for (const w of weeks) {
  const c = rows.filter((r) => r.week === w);
  const ok = c.filter((r) => r.old >= 1), ok7 = c.filter((r) => r.old >= 7);
  console.log(`${w}  ${pad(c.length, 7)}  ${pad(c.filter((r) => r.pseudo).length, 6)}  ${pad(pct(c.filter((r) => r.played).length, c.length), 6)}  ${pad(pct(ok.filter((r) => r.d1).length, ok.length), 6)}  ${pad(pct(ok7.filter((r) => r.d2to7).length, ok7.length), 7)}  ${pad(pct(c.filter((r) => r.multi).length, c.length), 6)}  ${pad(pct(c.filter((r) => r.days3).length, c.length), 6)}  ${pad(pct(c.filter((r) => r.last7).length, c.length), 6)}`);
}
console.log('(J+1 compte seulement les comptes d\'au moins 1 jour, J+1..7 ceux d\'au moins 7 jours.)');

console.log('\n=== Nouveaux comptes par jour (21 derniers jours) et joueurs actifs ce jour-là');
const activeOn = (day) => [...activity.values()].filter((s) => s.has(day)).length;
for (let i = 21; i >= 0; i--) {
  const day = shiftDay(today, -i);
  const c = rows.filter((r) => r.day === day);
  console.log(`${day}  nouveaux ${pad(c.length, 3)} (pseudo ${pad(c.filter((r) => r.pseudo).length, 3)}, ont joué ${pad(c.filter((r) => r.played).length, 3)})  actifs ${pad(activeOn(day), 3)}`);
}

console.log('\n=== Joueurs UNIQUES (comptes différents, pas le cumul des jours) : 14 derniers jours');
for (let i = 13; i >= 0; i--) { const day = shiftDay(today, -i); console.log(`${day}  ${pad(activeOn(day), 4)} joueurs uniques`); }
console.log('\n=== Joueurs UNIQUES par semaine (lundi -> dimanche, un joueur venu 3 jours compte 1 fois)');
const thisMonday = monday(today);
for (let i = 5; i >= 0; i--) {
  const w = shiftDay(thisMonday, -7 * i), end = shiftDay(w, 6);
  const uniq = [...activity.values()].filter((s) => [...s].some((d) => d >= w && d <= end)).length;
  const sumDays = [...Array(7).keys()].reduce((a, k) => a + activeOn(shiftDay(w, k)), 0);
  console.log(`semaine du ${w}  ${pad(uniq, 4)} joueurs uniques  (cumul des jours ${sumDays})${w === thisMonday ? '  <- en cours' : ''}`);
}
for (const n of [7, 30]) {
  const from = shiftDay(today, -(n - 1));
  console.log(`${n} derniers jours (${from} -> ${today}) : ${[...activity.values()].filter((s) => [...s].some((d) => d >= from && d <= today)).length} joueurs uniques`);
}

const dist = rows.reduce((m, r) => { const k = r.activeDays >= 10 ? '10+' : r.activeDays >= 4 ? '4-9' : String(r.activeDays); m[k] = (m[k] ?? 0) + 1; return m; }, {});
console.log('\n=== Jours de jeu différents par compte : ' + ['0', '1', '2', '3', '4-9', '10+'].map((k) => `${k}: ${dist[k] ?? 0}`).join(', '));

const modes = ['daily', 'classic', 'sprint', 'survival', 'duo'];
const ms = [...perMode.values()];
console.log('\n=== Modes (tous les temps) : joueurs qui y ont joué / parties');
for (const k of modes) console.log(`${k.padEnd(9)} ${pad(ms.filter((m) => (m[k] ?? 0) > 0).length, 4)} joueurs  ${pad(ms.reduce((a, m) => a + (m[k] ?? 0), 0), 6)} parties`);

console.log('\n=== Compteurs anonymes par jour (stats/{day}, depuis les téléphones à jour)');
const statDocs = (await db.collection('stats').get()).docs.sort((a, b) => a.id.localeCompare(b.id));
const keys = ['opensIos', 'opensAndroid', 'newIos', 'newAndroid', 'players', 'newPlayers', 'daily', 'classic', 'sprint', 'survival', 'duo', 'challenge'];
console.log('Jour        ' + keys.map((k) => k.padStart(12)).join(''));
const tot = {};
for (const d of statDocs) {
  console.log(d.id.padEnd(12) + keys.map((k) => pad(d.get(k) ?? 0, 12)).join(''));
  for (const k of keys) tot[k] = (tot[k] ?? 0) + (d.get(k) ?? 0);
}
console.log('TOTAL'.padEnd(12) + keys.map((k) => pad(tot[k] ?? 0, 12)).join(''));

console.log('\n=== Défis et duels créés');
for (const name of ['challenges', 'challengeInvites', 'duels']) {
  console.log(`${name}: ${(await db.collection(name).count().get()).data().count}`);
}
for (const name of ['challenges', 'duels']) {
  const recent = await db.collection(name).where('createdAt', '>=', new Date(Date.now() - 7 * 86400000)).count().get().then((s) => s.data().count, () => '?');
  console.log(`${name} 7 derniers jours: ${recent}`);
}
