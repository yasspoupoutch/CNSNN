// Monday report (read-only key CNSNN_SA_JSON), as a visual HTML page for Yasin plus a short text.
//   node tools/lundi.mjs [out.html]   (default out: rapport-lundi.html in the current folder)
// Page: unique players per week since the start, active players and new accounts per day, then quota
// estimate, modes this week vs last, what new players did before leaving, possible cheating, new pseudos.
// Cost: ~1 read per user + per progress doc + per daily/grid/phrase result (about 7-8k at 1 000 accounts).
// Exit 3 = postponed (today already looks heavy; reads reset at 9h Paris). Never prints emails or keys.
import { writeFileSync, mkdirSync } from 'node:fs';
import { dirname } from 'node:path';
import { initializeApp, cert } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
import { suspect, simplified } from './name-filter.mjs';

const sa = JSON.parse(process.env.CNSNN_SA_JSON ?? 'null');
if (!sa?.client_email) { console.error('CNSNN_SA_JSON absente ou illisible'); process.exit(2); }
initializeApp({ credential: cert(sa), projectId: sa.project_id });
const db = getFirestore();
const out = process.argv[2] ?? 'rapport-lundi.html';
mkdirSync(dirname(out), { recursive: true });
// Must END before 9h Paris (it uses yesterday's leftover quota; at 9h the players get a fresh quota).
// From 8h45 to 9h: start nothing (exit 4 = no read done, try again after 9h05).
const hm = new Date().toLocaleTimeString('en-GB', { timeZone: 'Europe/Paris', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' });
if (hm >= '08:45' && hm < '09:00') { console.log(`TROP PRÈS DE 9H (${hm}) : rien lu. Relancer après 9h05.`); process.exit(4); }
const pause = (ms) => new Promise((r) => setTimeout(r, ms)); // spreads the reads to avoid rate-limit bursts
const paris = (d) => d.toLocaleDateString('sv-SE', { timeZone: 'Europe/Paris' });
const shift = (day, n) => { const d = new Date(day + 'T12:00:00Z'); d.setUTCDate(d.getUTCDate() + n); return d.toISOString().slice(0, 10); };
const monday = (day) => shift(day, -((new Date(day + 'T12:00:00Z').getUTCDay() + 6) % 7));
const today = paris(new Date());
const READS_PER_PLAYER = 165; // calibrated on the Firebase console, 27 Nov 2026
const count = async (q) => (await q.count().get()).data().count;
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
const fr = (day) => new Date(day + 'T12:00:00Z').toLocaleDateString('fr-FR', { day: 'numeric', month: 'short', timeZone: 'UTC' });

// 1. Quota (estimated: the exact counter needs billing).
const todayPlayers = await count(db.collection('dailyResults').where('day', '==', today));
if (todayPlayers * READS_PER_PLAYER > 40000) { console.log(`REPORTÉ : déjà ~${todayPlayers * READS_PER_PLAYER} lectures estimées aujourd'hui.`); process.exit(3); }

// 2. Activity since the start: a day of play = a daily word, a Classique word, a Grille or a Phrase.
await pause(300);
const users = (await db.collection('users').select('createdAt', 'username').get()).docs;
const created = new Map(users.map((u) => [u.id, paris(u.get('createdAt')?.toDate?.() ?? u.createTime.toDate())]));
const active = new Map(); // day -> Set(uid)
const mark = (uid, day) => { if (!uid || !day || day > today) return; if (!active.has(day)) active.set(day, new Set()); active.get(day).add(uid); };
await pause(300);
const dailies = (await db.collection('dailyResults').select('userId', 'username', 'day', 'correct', 'revealed', 'catchUp', 'timeMs', 'finishedAt', 'suspended', 'usedHint', 'usedVowels', 'usedLetters', 'wrongAnswers').get()).docs.map((d) => d.data());
for (const r of dailies) mark(r.userId, r.finishedAt?.toDate ? paris(r.finishedAt.toDate()) : r.day);
const defiEvents = []; // {uid, t, k}: Grille / Phrase done, for the "before leaving" section
for (const [c, f] of [['gridResults', 'uid'], ['phraseResults', 'uid']]) for (const d of (await db.collection(c).select(f, 'day', 'at').get()).docs) {
  mark(d.get(f), d.get('day'));
  if (d.get('at')?.toMillis) defiEvents.push({ uid: d.get(f), t: d.get('at').toMillis(), k: c === 'gridResults' ? 'grille' : 'phrase' });
}
const prog = new Map(); // uid -> what the player's saved progress tells (Classique words, daily started, mode games)
for (let i = 0; i < users.length; i += 300) {
  if (i) await pause(400);
  const docs = await db.getAll(...users.slice(i, i + 300).map((u) => db.doc(`users/${u.id}/private/progress`)), { fieldMask: ['json'] });
  docs.forEach((d, k) => { let j = {}; try { j = JSON.parse(d.get('json') ?? '{}'); } catch { /* unreadable */ }
    for (const a of j.attempts ?? []) if (typeof a.date === 'number') mark(users[i + k].id, paris(new Date((a.date + 978307200) * 1000)));
    const games = (key) => Object.values(j.modes?.[key]?.counts?.games ?? {}).reduce((x, y) => x + y, 0);
    prog.set(users[i + k].id, {
      classic: (j.attempts ?? []).filter((a) => a.mode === 'classic' && typeof a.date === 'number').map((a) => ({ t: (a.date + 978307200) * 1000, ok: !!a.correct })),
      started: j.dailyStartedAt ?? {}, sprint: games('sprint'), survival: games('survival'), duo: games('duo'),
    }); });
}
const first = [...created.values()].sort()[0];
const days = []; for (let d = first; d <= today; d = shift(d, 1)) days.push(d);
const newPer = new Map(); for (const c of created.values()) newPer.set(c, (newPer.get(c) ?? 0) + 1);
const perDay = days.map((d) => ({ d, a: active.get(d)?.size ?? 0, n: newPer.get(d) ?? 0 }));
const weeks = [...new Set(days.map(monday))].map((w) => {
  const set = new Set(); for (let k = 0; k < 7; k++) for (const u of active.get(shift(w, k)) ?? []) set.add(u);
  return { w, a: set.size, n: days.filter((d) => monday(d) === w).reduce((s, d) => s + (newPer.get(d) ?? 0), 0), cur: w === monday(today) };
});
const done = weeks.filter((w) => !w.cur), last = done.at(-1), prev = done.at(-2);
// Retention per sign-up day, for plateformes.mjs (lives vs normal days). No extra reads.
// j1 = played the day after, j7 = played between day+7 and day+13, again = played any later day.
{
  const byDay = new Map();
  for (const [uid, c] of created) {
    const o = byDay.get(c) ?? { n: 0, j1: 0, j7: 0, again: 0 };
    o.n++;
    if (active.get(shift(c, 1))?.has(uid)) o.j1++;
    let w = false, a = false;
    for (let k = 1; shift(c, k) <= today; k++) { if (active.get(shift(c, k))?.has(uid)) { a = true; if (k >= 7 && k <= 13) w = true; } }
    if (w) o.j7++; if (a) o.again++;
    byDay.set(c, o);
  }
  const hours = {}; // "2026-11-25T23" (Paris) -> accounts created in that hour, to measure each TikTok live
  const hourOf = (d) => d.toLocaleString('en-GB', { timeZone: 'Europe/Paris', hour: '2-digit', hourCycle: 'h23' });
  for (const u of users) { const d = u.get('createdAt')?.toDate?.() ?? u.createTime.toDate(); const k = `${paris(d)}T${hourOf(d)}`; hours[k] = (hours[k] ?? 0) + 1; }
  writeFileSync(out.replace(/[^/]*$/, '') + 'cohortes.json', JSON.stringify({ today, days: Object.fromEntries([...byDay].sort()), hours }));
}

// 3. Last week (Monday -> Sunday) vs the week before, from the anonymous counters.
const lastWeek = [...Array(7).keys()].map((k) => shift(last.w, k));
const weekBefore = lastWeek.map((d) => shift(d, -7));
const stats = new Map((await db.collection('stats').where('__name__', '>=', weekBefore[0]).get()).docs.map((d) => [d.id, d.data()]));
const sum = (ds, k) => ds.reduce((a, d) => a + (stats.get(d)?.[k] ?? 0), 0);
const peak = Math.max(...lastWeek.map((d) => active.get(d)?.size ?? 0));
const quotaPct = Math.round((peak * READS_PER_PLAYER) / 500);
const grid = await count(db.collection('gridResults').where('day', '>=', lastWeek[0]).where('day', '<=', lastWeek[6]));
const phrase = await count(db.collection('phraseResults').where('day', '>=', lastWeek[0]).where('day', '<=', lastWeek[6]));
const modes = [['daily', 'Mot du jour', 'parties'], ['classic', 'Classique', 'mots joués'], ['sprint', 'Sprint', 'parties'], ['survival', 'Survie', 'parties'], ['duo', 'Double sens', 'parties']]
  .map(([k, n, u]) => ({ n, u, a: sum(lastWeek, k), b: sum(weekBefore, k) }));

// 4. Possible cheating on the daily word, last week.
const res = dailies.filter((r) => r.day >= lastWeek[0] && r.day <= lastWeek[6] && !r.catchUp && !r.suspended && r.finishedAt?.toDate);
const byFast = new Map(); for (const r of res) if (r.correct && !r.revealed && r.timeMs < 2000) byFast.set(r.username, (byFast.get(r.username) ?? 0) + 1);
const after = new Map();
for (const day of lastWeek) {
  const list = res.filter((r) => r.day === day && r.correct && !r.revealed).sort((x, y) => x.finishedAt.toMillis() - y.finishedAt.toMillis());
  for (let i = 1; i < list.length; i++) {
    const a = list[i - 1], b = list[i];
    if (b.finishedAt.toMillis() - a.finishedAt.toMillis() < 600000 && b.timeMs < a.timeMs / 2 && b.userId !== a.userId) {
      const k = `${b.username} finit juste après ${a.username}, 2 fois plus vite`; after.set(k, (after.get(k) ?? 0) + 1);
    }
  }
}
const cheats = [...[...byFast].filter(([, n]) => n >= 2).map(([u, n]) => `${u} : ${n} mots du jour trouvés en moins de 2 s`),
  ...[...after].filter(([, n]) => n >= 3).map(([k, n]) => `${k} (${n} jours)`)];

// 5. New pseudos of last week, flagged ones (possible false positives).
const newUsers = users.filter((u) => created.get(u.id) >= lastWeek[0] && created.get(u.id) <= lastWeek[6]).map((u) => u.get('username')).filter(Boolean);
const named = newUsers.filter((u) => !/^Joueur[0-9]{4,5}$/.test(u));
const flagged = named.filter((u) => suspect.some((w) => simplified(u).includes(w)));

// 6. What the new players did before leaving. Cohort: accounts created Monday -> Saturday of last week
// (Sunday's had no full day to come back). "Revenu" = played again any day after the sign-up day.
// Only the sign-up day is compared, for both groups. The tutorial is only stored on the phone, not online:
// it ends on the real daily word, so "a fait le mot du jour" is the closest sign of a finished tutorial.
const cohortDays = lastWeek.slice(0, 6);
const duels = (await db.collection('duels').where('createdAt', '>=', new Date(shift(lastWeek[0], -1) + 'T00:00:00Z')).select('from', 'to', 'createdAt').get()).docs;
const cohort = users.filter((u) => cohortDays.includes(created.get(u.id))).map((u) => {
  const c = created.get(u.id), uid = u.id, ev = [];
  const on = (t) => paris(new Date(t)) === c;
  for (const r of dailies) if (r.userId === uid && r.finishedAt?.toMillis && on(r.finishedAt.toMillis()))
    ev.push({ t: r.finishedAt.toMillis(), k: r.correct && !r.revealed ? 'daily_ok' : r.revealed ? 'daily_giveup' : 'daily_ko' });
  for (const e of defiEvents) if (e.uid === uid && on(e.t)) ev.push(e);
  for (const d of duels) { const t = d.get('createdAt')?.toMillis?.(); if (t && on(t) && (d.get('from') === uid || d.get('to') === uid)) ev.push({ t, k: 'duel' }); }
  const p = prog.get(uid) ?? { classic: [], started: {}, sprint: 0, survival: 0, duo: 0 };
  for (const a of p.classic) if (on(a.t)) ev.push({ t: a.t, k: a.ok ? 'classic_ok' : 'classic_ko' });
  const dailyDone = ev.some((e) => e.k.startsWith('daily'));
  const st = p.started[c];
  if (!dailyDone && typeof st === 'number') ev.push({ t: (st + 978307200) * 1000, k: 'daily_open' });
  ev.sort((a, b) => a.t - b.t);
  const back = [...active.entries()].some(([d, set]) => d > c && set.has(uid));
  const cl = ev.filter((e) => e.k.startsWith('classic'));
  const d0 = dailies.find((r) => r.userId === uid && !r.catchUp && r.finishedAt?.toMillis && on(r.finishedAt.toMillis()));
  return { back, ev, d0, last: ev.at(-1)?.k ?? 'rien', minutes: ev.length > 1 ? (ev.at(-1).t - ev[0].t) / 60000 : 0,
    daily: ev.find((e) => e.k.startsWith('daily'))?.k ?? null, cl: cl.length, clOk: cl.filter((e) => e.k === 'classic_ok').length,
    grille: ev.some((e) => e.k === 'grille'), phrase: ev.some((e) => e.k === 'phrase'), duel: ev.some((e) => e.k === 'duel'),
    modes: p.sprint + p.survival + p.duo > 0 };
});
const gone = cohort.filter((x) => !x.back), stay = cohort.filter((x) => x.back);
const pc = (list, f) => (list.length ? Math.round((100 * list.filter(f).length) / list.length) : 0);
const med = (arr) => { const a = [...arr].sort((x, y) => x - y); return a.length ? a[Math.floor((a.length - 1) / 2)] : 0; };
const rate = (list) => { const t = list.reduce((s, x) => s + x.cl, 0); return t ? Math.round((100 * list.reduce((s, x) => s + x.clOk, 0)) / t) : 0; };
const before = [
  ['N’ont rien joué du tout', (l) => `${pc(l, (x) => !x.ev.length)} %`],
  ['Ont fini le mot du jour (≈ tuto fini)', (l) => `${pc(l, (x) => x.daily && x.daily !== 'daily_open')} %`],
  ['… et l’ont trouvé', (l) => `${pc(l, (x) => x.daily === 'daily_ok')} %`],
  ['Ont ouvert le mot du jour sans le finir', (l) => `${pc(l, (x) => x.daily === 'daily_open')} %`],
  ['Ont joué au moins 1 mot Classique', (l) => `${pc(l, (x) => x.cl > 0)} %`],
  ['Mots Classique joués (médiane)', (l) => `${med(l.map((x) => x.cl))}`],
  ['Mots Classique trouvés', (l) => `${rate(l)} %`],
  ['Dernier mot Classique raté', (l) => `${pc(l.filter((x) => x.cl), (x) => x.ev.filter((e) => e.k.startsWith('classic')).at(-1).k === 'classic_ko')} %`],
  ['Grille du jour', (l) => `${pc(l, (x) => x.grille)} %`],
  ['Phrase du jour', (l) => `${pc(l, (x) => x.phrase)} %`],
  ['Duel', (l) => `${pc(l, (x) => x.duel)} %`],
  ['Sprint, Survie ou Double sens (une fois au moins)', (l) => `${pc(l, (x) => x.modes)} %`],
  ['Temps entre la 1re et la dernière action (médiane)', (l) => `${Math.round(med(l.filter((x) => x.ev.length).map((x) => x.minutes)))} min`],
];
const lastLabels = { rien: 'Rien joué', daily_open: 'Mot du jour ouvert, pas fini', daily_ok: 'Mot du jour trouvé', daily_giveup: 'Mot du jour : a abandonné', daily_ko: 'Mot du jour raté',
  classic_ok: 'Mot Classique trouvé', classic_ko: 'Mot Classique raté', grille: 'Grille du jour', phrase: 'Phrase du jour', duel: 'Duel' };
const lastRows = Object.entries(lastLabels).map(([k, n]) => ({ n, a: pc(gone, (x) => x.last === k), b: pc(stay, (x) => x.last === k) })).filter((r) => r.a || r.b).sort((x, y) => y.a - x.a);
// Was the first daily word too easy? Return rate by how the sign-up day's daily word went.
const f0 = cohort.filter((x) => x.d0?.correct && !x.d0.revealed);
const helped = (r) => r.usedHint || r.usedVowels || r.usedLetters;
const easyRows = [
  ['Trouvé en moins de 15 s', f0.filter((x) => x.d0.timeMs < 15000)], ['Trouvé en 15 à 60 s', f0.filter((x) => x.d0.timeMs >= 15000 && x.d0.timeMs < 60000)],
  ['Trouvé en 1 à 3 min', f0.filter((x) => x.d0.timeMs >= 60000 && x.d0.timeMs < 180000)], ['Trouvé en plus de 3 min', f0.filter((x) => x.d0.timeMs >= 180000)],
  ['Trouvé sans aucune aide', f0.filter((x) => !helped(x.d0))], ['Trouvé avec indice(s)', f0.filter((x) => helped(x.d0))],
  ['Trouvé sans aucune erreur', f0.filter((x) => !x.d0.wrongAnswers)], ['Trouvé après 1 ou 2 erreurs', f0.filter((x) => x.d0.wrongAnswers >= 1 && x.d0.wrongAnswers <= 2)],
  ['Trouvé après 3 erreurs ou plus', f0.filter((x) => x.d0.wrongAnswers >= 3)], ['Pas trouvé ou abandonné', cohort.filter((x) => x.d0 && !(x.d0.correct && !x.d0.revealed))],
];
const leaveText = gone.length ? `${gone.length} des ${cohort.length} nouveaux comptes (lundi→samedi) ne sont pas revenus. Leur dernière action le 1er jour : ${lastRows.slice(0, 3).map((r) => `${r.n.toLowerCase()} ${r.a} %`).join(', ')}.` : '';

// ---- Charts: static SVG, one measure each, hover tooltips through <title>.
function bars(rows, key, label, color, { h = 220, labelEvery = 1, highlight } = {}) {
  const W = 760, top = 26, bottom = 30, left = 8, n = rows.length, max = Math.max(...rows.map((r) => r[key]), 1);
  const bw = (W - left) / n, inner = Math.max(2, bw - 3);
  const y = (v) => top + (h - top - bottom) * (1 - v / max);
  let s = `<svg viewBox="0 0 ${W} ${h}" role="img" aria-label="${esc(label)}">`;
  s += `<line x1="0" x2="${W}" y1="${h - bottom}" y2="${h - bottom}" class="ax"/>`;
  rows.forEach((r, i) => {
    const x = left + i * bw, v = r[key], yy = y(v), hh = h - bottom - yy;
    const op = highlight && !highlight(r) ? ' style="opacity:.45"' : '';
    s += `<g><rect x="${x.toFixed(1)}" y="${yy.toFixed(1)}" width="${inner.toFixed(1)}" height="${Math.max(hh, v ? 2 : 0).toFixed(1)}" rx="${Math.min(4, inner / 2).toFixed(1)}" fill="${color}"${op}/><title>${esc(r.t)} : ${v}</title></g>`;
    if (r.short && (i % labelEvery === 0 || i === n - 1)) s += `<text x="${(x + inner / 2).toFixed(1)}" y="${h - 10}" class="tk">${esc(r.short)}</text>`;
  });
  const mi = rows.reduce((b, r, i) => (r[key] > rows[b][key] ? i : b), 0);
  s += `<text x="${(left + mi * bw + inner / 2).toFixed(1)}" y="${(y(rows[mi][key]) - 7).toFixed(1)}" class="vl">${rows[mi][key]}</text>`;
  const li = n - 1; if (li !== mi) s += `<text x="${(left + li * bw + inner / 2).toFixed(1)}" y="${(y(rows[li][key]) - 7).toFixed(1)}" class="vl">${rows[li][key]}</text>`;
  return s + '</svg>';
}
const wRows = weeks.map((w) => ({ ...w, t: `Semaine du ${fr(w.w)}${w.cur ? ' (en cours)' : ''}`, short: fr(w.w) }));
const dRows = perDay.map((r) => ({ ...r, t: fr(r.d), short: r.d.endsWith('-01') || r.d === first ? fr(r.d) : '' }));
const every = Math.ceil(wRows.length / 8);
const change = (a, b) => (b ? `${a >= b ? '+' : ''}${Math.round((100 * (a - b)) / b)} %` : '');
const trend = last.a > prev.a * 1.1 ? 'ça monte' : last.a < prev.a * 0.9 ? 'ça baisse' : 'c’est stable';
const alerts = [quotaPct >= 80 && `Quota : un jour à ${quotaPct} % des lectures gratuites.`, cheats.length && 'Triche possible à regarder (en bas).', flagged.length && `${flagged.length} pseudo(s) à vérifier.`].filter(Boolean);

// 7. Locked modes (1.7.1: Survie after 5 Classique words found, Sprint/Double sens 10, Duel/Tournoi 15).
// Compares sign-ups since Saturday 19 Dec (1.7.1 for everyone: Android 100 %, iOS released to all) with the
// week before (12-18 Dec; 1.7.1 was already at 20 % on Android from 15 Dec), as Yasin asked. J+1 only for days
// whose next day is over. No app version per player:
// "after" includes people still on an old version. Only day 0 (sign-up day) and J+1 are compared.
const lockRows = (() => {
  const grp = (from, to) => users.filter((u) => { const c = created.get(u.id); return c >= from && c <= to && c < today; }).map((u) => {
    const c = created.get(u.id), p = prog.get(u.id) ?? { classic: [], sprint: 0, survival: 0, duo: 0 };
    const found = p.classic.filter((a) => a.ok && paris(new Date(a.t)) === c).length;
    const played = p.classic.filter((a) => paris(new Date(a.t)) === c).length;
    return { found, played, j1: c <= shift(today, -2) ? !!active.get(shift(c, 1))?.has(u.id) : null, modes: p.sprint + p.survival + p.duo > 0 };
  });
  const sum = (g) => { const n = g.length || 1, pc = (f) => Math.round((100 * g.filter(f).length) / n);
    const k = g.filter((x) => x.j1 !== null); return { n: g.length, nj1: k.length, j1: k.length ? Math.round((100 * k.filter((x) => x.j1).length) / k.length) : '–', med: g.length ? [...g.map((x) => x.played)].sort((a, b) => a - b)[Math.floor(g.length / 2)] : 0,
      r5: pc((x) => x.found >= 5), r10: pc((x) => x.found >= 10), r15: pc((x) => x.found >= 15), modes: pc((x) => x.modes), zero: pc((x) => x.played === 0) }; };
  return { before: sum(grp('2026-12-12', '2026-12-18')), after: sum(grp('2026-12-19', '2099-12-31')) };
})();
const lockLine = `Modes verrouillés : J+1 ${lockRows.before.j1} % semaine du 12 (${lockRows.before.n} comptes) contre ${lockRows.after.j1} % depuis samedi 19 (${lockRows.after.nj1} comptes) ; atteignent 5 mots le 1er jour ${lockRows.before.r5} % → ${lockRows.after.r5} %.`;

const html = `<!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Rapport CNSNN du lundi</title>
<meta name="claude:search" content="Rapport hebdomadaire d'une appli de jeu de mots : joueurs uniques par semaine et par jour depuis le lancement, nouveaux comptes, quota, modes joués, triche possible et pseudos à vérifier. Tableau de bord sombre et doré en graphiques à barres.">
<link href="https://fonts.googleapis.com/css2?family=Instrument+Serif&family=Inter:wght@400;600;700&display=swap" rel="stylesheet">
<style>
:root{color-scheme:dark;--bg:#0b0b10;--card:#15141c;--ink:#f4f1ea;--sec:#a6a3b8;--gold:#FFC65B;--aqua:#59E6C6;--red:#ff6b6b}
*{box-sizing:border-box;min-width:0}body{margin:0;background:var(--bg);color:var(--ink);font:16px/1.5 Inter,sans-serif}
main{max-width:860px;margin:auto;padding:24px 16px 48px}
h1{font:400 42px/1.05 "Instrument Serif",serif;margin:0 0 6px}h2{font:400 28px/1.1 "Instrument Serif",serif;margin:34px 0 4px}
.sub{color:var(--sec);margin:0 0 18px}
.tiles{display:grid;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:10px}
.tile{background:var(--card);border-radius:18px;padding:14px 16px}.tile b{display:block;font:400 40px/1 "Instrument Serif",serif;color:var(--gold)}.tile span{color:var(--sec);font-size:14px}
.card{background:var(--card);border-radius:18px;padding:14px 12px 6px;margin-top:10px}
svg{width:100%;height:auto;display:block}.ax{stroke:#3a3846;stroke-width:1}.tk{fill:var(--sec);font-size:12px;text-anchor:middle}.vl{fill:var(--ink);font-size:13px;font-weight:700;text-anchor:middle}
rect:hover{opacity:1!important;filter:brightness(1.25)}
.alert{background:rgba(255,107,107,.12);border:1px solid var(--red);border-radius:14px;padding:10px 14px;margin:14px 0 0}
table{width:100%;border-collapse:collapse;font-size:15px}td,th{padding:8px 6px;border-bottom:1px solid #26242f;text-align:left}th{color:var(--sec);font-weight:600}.n{text-align:right;font-variant-numeric:tabular-nums}
.up{color:var(--aqua)}.down{color:var(--red)}ul{padding-left:20px}li{margin:4px 0}.note{color:var(--sec);font-size:13px}
</style></head><body><main>
<h1>Semaine du ${fr(last.w)} : ${trend}</h1>
<p class="sub">${last.a} joueurs différents, contre ${prev.a} la semaine d’avant (${change(last.a, prev.a)}). Rapport du ${fr(today)}</p>
${alerts.length ? `<div class="alert"><b>À regarder :</b> ${alerts.map(esc).join(' ')}</div>` : ''}
<div class="tiles" style="margin-top:14px">
 <div class="tile"><b>${last.a}</b><span>joueurs différents la semaine dernière</span></div>
 <div class="tile"><b>${last.n}</b><span>nouveaux comptes (semaine d’avant ${prev.n})</span></div>
 <div class="tile"><b>${peak}</b><span>joueurs le meilleur jour</span></div>
 <div class="tile"><b>${quotaPct} %</b><span>du quota gratuit ce jour-là (estimé)</span></div>
</div>
<h2>Joueurs différents par semaine</h2><p class="sub">Depuis le lancement. La dernière barre, plus pâle, est la semaine en cours.</p>
<div class="card">${bars(wRows, 'a', 'Joueurs différents par semaine', 'var(--gold)', { labelEvery: every, highlight: (r) => !r.cur })}</div>
<h2>Joueurs par jour</h2><p class="sub">Un joueur = au moins un mot du jour, un mot Classique, une Grille ou une Phrase ce jour-là.</p>
<div class="card">${bars(dRows, 'a', 'Joueurs par jour', 'var(--gold)')}</div>
<h2>Nouveaux comptes par jour</h2><p class="sub">Les pics viennent des lives TikTok et des pubs.</p>
<div class="card">${bars(dRows, 'n', 'Nouveaux comptes par jour', 'var(--aqua)', { h: 170 })}</div>
<h2>Modes</h2><p class="sub">Semaine dernière contre la semaine d’avant. Classique compte chaque mot, les autres chaque partie finie.</p>
<div class="card"><table><tr><th>Mode</th><th class="n">Semaine dernière</th><th class="n">Évolution</th></tr>
${modes.map((m) => `<tr><td>${m.n} <span class="note">(${m.u})</span></td><td class="n">${m.a}</td><td class="n ${m.a >= m.b ? 'up' : 'down'}">${change(m.a, m.b)}</td></tr>`).join('')}
<tr><td>Grille du jour</td><td class="n">${grid}</td><td class="n"></td></tr><tr><td>Phrase du jour</td><td class="n">${phrase}</td><td class="n"></td></tr></table></div>
<h2>Ce que faisaient les joueurs avant de partir</h2>
<p class="sub">Nouveaux comptes du ${fr(cohortDays[0])} au ${fr(cohortDays[5])} (${cohort.length}) : ${gone.length} partis après le 1er jour, ${stay.length} revenus. On compare seulement leur 1er jour.</p>
<div class="card"><table><tr><th>Le 1er jour</th><th class="n">Partis</th><th class="n">Revenus</th></tr>
${before.map(([n, f]) => `<tr><td>${esc(n)}</td><td class="n">${f(gone)}</td><td class="n">${f(stay)}</td></tr>`).join('')}</table></div>
<div class="card"><table><tr><th>Où ils s’arrêtent (dernière action du 1er jour)</th><th class="n">Partis</th><th class="n">Revenus</th></tr>
${lastRows.map((r) => `<tr><td>${esc(r.n)}</td><td class="n">${r.a} %</td><td class="n">${r.b} %</td></tr>`).join('')}</table></div>
<div class="card"><table><tr><th>Mot du jour du 1er jour : trop facile ?</th><th class="n">Joueurs</th><th class="n">Revenus</th></tr>
${easyRows.map(([n, l]) => `<tr><td>${esc(n)}</td><td class="n">${l.length}</td><td class="n">${pc(l, (x) => x.back)} %</td></tr>`).join('')}</table>
<p class="note">Si « trop facile » faisait fuir, les joueurs rapides et sans aide reviendraient moins. Moins de 30 joueurs dans une ligne : ne pas en tirer de conclusion.</p></div>
<p class="note">Ce que les données ne disent pas : l’écran exact où ils ferment l’appli, et le tuto (gardé seulement sur le téléphone ; il finit sur le vrai mot du jour, d’où le « ≈ »). Sprint, Survie et Double sens n’ont pas de date : compté s’ils y ont joué au moins une fois, donc pour les revenus ça inclut les jours suivants (à ne pas comparer).</p>

<h2>Triche possible</h2><p class="sub">Ce n’est jamais une preuve : c’est toi qui décides.</p>
<div class="card" style="padding:12px 16px">${cheats.length ? `<ul>${cheats.map((c) => `<li>${esc(c)}</li>`).join('')}</ul>` : 'Rien de suspect cette semaine.'}</div>
<h2>Pseudos</h2>
<div class="card" style="padding:12px 16px">${newUsers.length} nouveaux comptes, ${named.length} pseudos choisis. À vérifier : ${flagged.length ? flagged.map(esc).join(', ') : 'aucun'}.<p class="note">Le filtre signale aussi des faux positifs. Ne renomme rien sans ton accord.</p></div>
<p class="note">Quota estimé à ${READS_PER_PLAYER} lectures par joueur : Google ne donne le chiffre exact qu’aux comptes payants.</p>
<h2>Modes verrouillés : bonne ou mauvaise idée ?</h2><p class="sub">Depuis la 1.7.1, Survie s’ouvre à 5 mots Classique trouvés, Sprint et Double sens à 10, Duel et Tournoi à 15. Nouveaux comptes depuis samedi 19 déc. (1.7.1 pour tous) contre la semaine d’avant (12–18 déc.).</p>
<div class="card"><table><tr><th>Le 1er jour</th><th class="n">12–18 déc.</th><th class="n">Depuis le 19</th></tr>
<tr><td>Nouveaux comptes comparés</td><td class="n">${lockRows.before.n}</td><td class="n">${lockRows.after.n}</td></tr>
<tr><td>Reviennent le lendemain (J+1)</td><td class="n">${lockRows.before.j1} %</td><td class="n">${lockRows.after.j1} %<br><span class="note">sur ${lockRows.after.nj1} comptes</span></td></tr>
<tr><td>Mots Classique joués (médiane)</td><td class="n">${lockRows.before.med}</td><td class="n">${lockRows.after.med}</td></tr>
<tr><td>Aucun mot Classique</td><td class="n">${lockRows.before.zero} %</td><td class="n">${lockRows.after.zero} %</td></tr>
<tr><td>Atteignent 5 mots trouvés (Survie)</td><td class="n">${lockRows.before.r5} %</td><td class="n">${lockRows.after.r5} %</td></tr>
<tr><td>Atteignent 10 (Sprint, Double sens)</td><td class="n">${lockRows.before.r10} %</td><td class="n">${lockRows.after.r10} %</td></tr>
<tr><td>Atteignent 15 (Duel, Tournoi)</td><td class="n">${lockRows.before.r15} %</td><td class="n">${lockRows.after.r15} %</td></tr>
<tr><td>Ont déjà joué Sprint, Survie ou Double sens</td><td class="n">${lockRows.before.modes} %</td><td class="n">${lockRows.after.modes} %</td></tr>
</table><p class="note" style="margin:6px">Limites : c’est une tendance sur très peu de jours (à revoir chaque lundi), la semaine d’avant avait déjà un peu de 1.7.1 sur Android aucune version d’appli enregistrée par joueur (certains « après » ont encore l’ancienne version), le tuto 1.7.1 fait jouer 3 mots Classique (ça gonfle les mots du 1er jour « après »), les pubs Meta ont commencé le 19 déc. (autre public), et la dernière ligne compte toute la vie du compte (avantage aux plus anciens).</p></div>
</main></body></html>`;
writeFileSync(out, html);
console.log(`Semaine du ${last.w} : ${last.a} joueurs (avant ${prev.a}), ${last.n} nouveaux comptes, pic ${peak}/jour, quota ~${quotaPct} %.`);
console.log('Alertes : ' + (alerts.length ? alerts.join(' ') : 'aucune'));
if (leaveText) console.log('Avant de partir : ' + leaveText);
console.log(lockLine);
console.log('Page : ' + out);
