// Full read-only player analysis with the read-only key (env CNSNN_SA_JSON, roles Datastore Viewer +
// Monitoring Viewer). Prints aggregates only (no pseudo, no email, no id). Usage:
//   node tools/analyse.mjs quota   -> today's Firestore reads (Monitoring), exits 3 if over 40k
//   node tools/analyse.mjs         -> quota check, then the full analysis (~1 read per document)
import { initializeApp, cert } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';

const sa = JSON.parse(process.env.CNSNN_SA_JSON ?? 'null');
if (!sa?.client_email) { console.error('CNSNN_SA_JSON absente ou illisible'); process.exit(2); }
const app = initializeApp({ credential: cert(sa), projectId: sa.project_id });
const db = getFirestore();

const paris = (d) => d.toLocaleDateString('sv-SE', { timeZone: 'Europe/Paris' });
const today = paris(new Date());
const shift = (day, n) => { const d = new Date(day + 'T12:00:00Z'); d.setUTCDate(d.getUTCDate() + n); return d.toISOString().slice(0, 10); };
const diff = (a, b) => Math.round((Date.parse(b + 'T12:00:00Z') - Date.parse(a + 'T12:00:00Z')) / 86400000);
const monday = (day) => shift(day, -((new Date(day + 'T12:00:00Z').getUTCDay() + 6) % 7));
const pct = (n, d) => (d ? `${Math.round((100 * n) / d)}%` : '-');
const pad = (s, n) => String(s).padStart(n);
const APPLE_EPOCH = 978307200;

// ---- Quota: Firestore document reads since the last reset (midnight Pacific = 9h Paris).
export async function readsToday() {
  const { access_token: token } = await app.options.credential.getAccessToken();
  const now = new Date();
  const pac = new Date(now.toLocaleString('en-US', { timeZone: 'America/Los_Angeles' }));
  const start = new Date(now.getTime() - ((pac.getHours() * 60 + pac.getMinutes()) * 60 + pac.getSeconds()) * 1000);
  const out = {};
  for (const [k, type] of [['reads', 'document/read_ops_count'], ['writes', 'document/write_ops_count']]) {
    const q = new URLSearchParams({
      filter: `metric.type="firestore.googleapis.com/${type}"`,
      'interval.startTime': start.toISOString(), 'interval.endTime': now.toISOString(),
      'aggregation.alignmentPeriod': `${Math.max(60, Math.ceil((now - start) / 1000))}s`,
      'aggregation.perSeriesAligner': 'ALIGN_SUM', 'aggregation.crossSeriesReducer': 'REDUCE_SUM',
    });
    const r = await fetch(`https://monitoring.googleapis.com/v3/projects/${sa.project_id}/timeSeries?${q}`, { headers: { Authorization: `Bearer ${token}` } });
    const j = await r.json();
    if (!r.ok) throw new Error(`Monitoring ${r.status}: ${j.error?.message ?? ''}`.slice(0, 300));
    out[k] = (j.timeSeries ?? []).flatMap((s) => s.points).reduce((a, p) => a + Number(p.value.int64Value ?? 0), 0);
  }
  return out;
}

const q = await readsToday().catch((e) => ({ error: e.message }));
console.log('Quota du jour (depuis 9h Paris) :', JSON.stringify(q));
if (process.argv[2] === 'quota') process.exit(q.reads > 40000 ? 3 : 0);
if (q.reads > 40000) { console.log('Plus de 40k lectures : analyse reportée.'); process.exit(3); }

// ---- Read everything once.
const all = async (name, ...fields) => (await (fields.length ? db.collection(name).select(...fields) : db.collection(name)).get()).docs;
const users = await all('users', 'createdAt', 'username');
const created = new Map(users.map((u) => [u.id, paris(u.get('createdAt')?.toDate?.() ?? u.createTime.toDate())]));
const activity = new Map(); // uid -> Map(day -> Set(kinds))
const mark = (uid, day, kind) => {
  if (!uid || !day) return;
  if (!activity.has(uid)) activity.set(uid, new Map());
  const m = activity.get(uid); if (!m.has(day)) m.set(day, new Set()); m.get(day).add(kind);
};
const dailies = await all('dailyResults', 'userId', 'day', 'finishedAt', 'correct', 'revealed', 'catchUp', 'timeMs', 'usedHint', 'usedVowels', 'wrongAnswers');
for (const d of dailies) mark(d.get('userId'), d.get('finishedAt')?.toDate ? paris(d.get('finishedAt').toDate()) : d.get('day'), 'daily');
for (const [name, field] of [['gridResults', 'uid'], ['phraseResults', 'uid']]) {
  for (const d of await all(name, field, 'day')) mark(d.get(field), d.get('day'), name === 'gridResults' ? 'grille' : 'phrase');
}
const duels = await all('duels', 'from', 'to', 'createdAt');
for (const d of duels) { const day = d.get('createdAt')?.toDate ? paris(d.get('createdAt').toDate()) : null; mark(d.get('from'), day, 'duel'); if (d.get('to')) mark(d.get('to'), day, 'duel'); }
const challenges = await all('challenges', 'from', 'to', 'createdAt');
for (const d of challenges) { const day = d.get('createdAt')?.toDate ? paris(d.get('createdAt').toDate()) : null; mark(d.get('from'), day, 'defi'); if (d.get('to')) mark(d.get('to'), day, 'defi'); }

const modesOf = new Map(); // uid -> {classic, sprint, survival, duo}
const firstDayClassic = new Map();
const refs = users.map((u) => db.doc(`users/${u.id}/private/progress`));
for (let i = 0; i < refs.length; i += 300) {
  const docs = await db.getAll(...refs.slice(i, i + 300), { fieldMask: ['json'] });
  docs.forEach((doc, k) => {
    const uid = users[i + k].id; let p = {};
    try { p = JSON.parse(doc.exists ? doc.get('json') ?? '{}' : '{}'); } catch { /* unreadable */ }
    const m = { classic: 0 };
    for (const a of p.attempts ?? []) {
      if (typeof a.date !== 'number') continue;
      const day = paris(new Date((a.date + APPLE_EPOCH) * 1000));
      if (a.mode === 'classic') { m.classic++; mark(uid, day, 'classic'); if (day === created.get(uid)) firstDayClassic.set(uid, (firstDayClassic.get(uid) ?? 0) + 1); }
      else mark(uid, day, 'daily');
    }
    const games = (key) => Object.values(p.modes?.[key]?.counts?.games ?? {}).reduce((a, b) => a + b, 0);
    m.sprint = games('sprint'); m.survival = games('survival'); m.duo = games('duo');
    modesOf.set(uid, m);
  });
}

// ---- Per player.
const players = users.map((u) => {
  const c = created.get(u.id);
  const days = [...(activity.get(u.id)?.keys() ?? [])].filter((d) => d >= c).sort();
  const off = days.map((d) => diff(c, d));
  const kinds = new Set([...(activity.get(u.id)?.values() ?? [])].flatMap((s) => [...s]));
  const m = modesOf.get(u.id) ?? {};
  for (const k of ['sprint', 'survival', 'duo']) if (m[k] > 0) kinds.add(k);
  return {
    c, age: diff(c, today), days, n: days.length, last: off.length ? Math.max(...off) : -1,
    d1: off.includes(1), d7: off.includes(7), d2to7: off.some((x) => x >= 2 && x <= 7), d1to7: off.some((x) => x >= 1 && x <= 7),
    kinds, m, firstDay: activity.get(u.id)?.get(c) ?? new Set(), fdClassic: firstDayClassic.get(u.id) ?? 0,
    era: c < '2026-12-03' ? '<=1.5' : c < '2026-12-08' ? '1.6' : '1.7 (Android 20%)',
  };
});
const ret = (list, key, minAge) => { const ok = list.filter((p) => p.age >= minAge); return `${pad(pct(ok.filter((p) => p[key]).length, ok.length), 4)} (${ok.length})`; };

console.log(`\n=== ${today} : ${users.length} comptes, ${dailies.length} résultats du jour, ${duels.length} duels, ${challenges.length} défis`);
console.log(`A joué au moins 1 fois : ${pct(players.filter((p) => p.n > 0).length, players.length)}`);

console.log('\n=== Rétention par semaine d\'inscription : J+1 | J+7 | revenu J+1..7 | 3 jours+ | actif 7 derniers jours');
const weeks = [...new Set(players.map((p) => monday(p.c)))].sort();
for (const w of weeks) {
  const c = players.filter((p) => monday(p.c) === w);
  console.log(`${w} ${pad(c.length, 4)} comptes  J+1 ${ret(c, 'd1', 1)}  J+7 ${ret(c, 'd7', 7)}  J1-7 ${ret(c, 'd1to7', 7)}  3j+ ${pad(pct(c.filter((p) => p.n >= 3).length, c.length), 4)}  actifs7j ${pad(pct(c.filter((p) => p.days.some((d) => diff(d, today) <= 6)).length, c.length), 4)}`);
}

console.log('\n=== Par version (date d\'inscription) : J+1 | J+7');
for (const e of ['<=1.5', '1.6', '1.7 (Android 20%)']) { const c = players.filter((p) => p.era === e); console.log(`${e.padEnd(18)} ${pad(c.length, 4)} comptes  J+1 ${ret(c, 'd1', 1)}  J+7 ${ret(c, 'd7', 7)}`); }

console.log('\n=== Inscrits des 14 derniers jours, par jour : comptes | ont joué | J+1');
for (let i = 14; i >= 1; i--) { const day = shift(today, -i); const c = players.filter((p) => p.c === day); console.log(`${day} ${pad(c.length, 4)}  joué ${pad(pct(c.filter((p) => p.n > 0).length, c.length), 4)}  J+1 ${ret(c, 'd1', 1)}`); }

const old = players.filter((p) => p.age >= 14 && p.n > 0);
console.log(`\n=== Quand ils partent (comptes de 14 j+ ayant joué, ${old.length}) : dernier jour actif après inscription`);
const buckets = [['J0 seulement', (x) => x === 0], ['J1', (x) => x === 1], ['J2-3', (x) => x >= 2 && x <= 3], ['J4-7', (x) => x >= 4 && x <= 7], ['J8-13', (x) => x >= 8 && x <= 13], ['J14+', (x) => x >= 14]];
for (const [label, f] of buckets) console.log(`${label.padEnd(13)} ${pct(old.filter((p) => f(p.last)).length, old.length)}`);

console.log('\n=== Premier jour -> J+1 (comptes d\'au moins 1 jour)');
const aged = players.filter((p) => p.age >= 1);
const split = (label, f) => { const a = aged.filter(f), b = aged.filter((p) => !f(p)); console.log(`${label.padEnd(40)} oui ${ret(a, 'd1', 1)}  non ${ret(b, 'd1', 1)}`); };
split('A joué le mot du jour le 1er jour', (p) => p.firstDay.has('daily'));
split('A joué Classique le 1er jour', (p) => p.firstDay.has('classic'));
split('A fait 10+ mots Classique le 1er jour', (p) => p.fdClassic >= 10);
split('A fait un duel le 1er jour', (p) => p.firstDay.has('duel'));
split('A joué Grille/Phrase le 1er jour', (p) => p.firstDay.has('grille') || p.firstDay.has('phrase'));

console.log('\n=== Modes : joueurs | parties | % de ces joueurs revenus 3 jours+ (comptes de 7 j+)');
const ever = players.filter((p) => p.age >= 7 && p.n > 0);
for (const k of ['daily', 'classic', 'sprint', 'survival', 'duo', 'duel', 'defi', 'grille', 'phrase']) {
  const c = ever.filter((p) => p.kinds.has(k)); const games = ['classic', 'sprint', 'survival', 'duo'].includes(k) ? players.reduce((a, p) => a + (p.m[k] ?? 0), 0) : '';
  console.log(`${k.padEnd(9)} ${pad(players.filter((p) => p.kinds.has(k)).length, 5)} joueurs ${pad(games, 7)}  3j+ ${pct(c.filter((p) => p.n >= 3).length, c.length)} (${c.length})`);
}
console.log(`(référence : tous les joueurs de 7 j+ : 3j+ ${pct(ever.filter((p) => p.n >= 3).length, ever.length)})`);
const duoOnly = players.filter((p) => p.m.duo > 0);
console.log(`Double sens : ${duoOnly.length} joueurs, ${duoOnly.reduce((a, p) => a + p.m.duo, 0)} parties, ${duoOnly.filter((p) => p.m.duo >= 5).length} joueurs avec 5 parties+`);

console.log('\n=== Mot du jour');
const byDay = new Map(); for (const d of dailies) { const k = d.get('day'); if (!byDay.has(k)) byDay.set(k, []); byDay.get(k).push(d); }
for (const day of [...byDay.keys()].sort().slice(-14)) {
  const r = byDay.get(day).filter((d) => !d.get('catchUp'));
  const t = r.filter((d) => d.get('correct') && !d.get('revealed')).map((d) => d.get('timeMs')).sort((a, b) => a - b);
  console.log(`${day} ${pad(r.length, 4)} joueurs  trouvé ${pad(pct(t.length, r.length), 4)}  temps médian ${t.length ? Math.round(t[t.length >> 1] / 1000) + ' s' : '-'}  indice ${pct(r.filter((d) => d.get('usedHint')).length, r.length)}  rattrapages ${byDay.get(day).length - r.length}`);
}

console.log('\n=== Actifs uniques par jour (14 derniers jours) et par semaine');
const activeOn = (day) => players.filter((p) => p.days.includes(day)).length;
console.log([...Array(14).keys()].reverse().map((i) => `${shift(today, -i).slice(5)}:${activeOn(shift(today, -i))}`).join('  '));
for (let i = 5; i >= 0; i--) { const w = shift(monday(today), -7 * i), e = shift(w, 6); console.log(`semaine ${w} : ${players.filter((p) => p.days.some((d) => d >= w && d <= e)).length} joueurs uniques`); }

console.log('\n=== Compteurs anonymes stats/{day} (14 derniers jours)');
const keys = ['opensIos', 'opensAndroid', 'newIos', 'newAndroid', 'players', 'newPlayers', 'daily', 'classic', 'sprint', 'survival', 'duo', 'challenge'];
console.log('jour       ' + keys.map((k) => k.slice(0, 9).padStart(10)).join(''));
for (const d of (await db.collection('stats').where('__name__', '>=', shift(today, -14)).get()).docs) console.log(d.id.padEnd(11) + keys.map((k) => pad(d.get(k) ?? 0, 10)).join(''));
