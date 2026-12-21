// New phones per day, iPhone vs Android, for the Monday report (read-only key CNSNN_SA_JSON).
//   node tools/plateformes.mjs page.html
// Reads the anonymous counters stats/{day} (newIos / newAndroid = first opening of the app on a phone)
// for the last 35 days (35 reads) and inserts a section just before </main> of page.html.
// Counts phones that OPENED the app (up-to-date versions), not store downloads. Never fails the report.
// Then a "Lives TikTok" section: crosses lives-tiktok.json (date, hours, likes) with the same counters
// since 20 Nov (new phones, new players, players) to say how much each live brings. ~35-60 reads in all.
import { readFileSync, writeFileSync } from 'node:fs';

const page = process.argv[2];
const livesFile = new URL('./lives-tiktok.json', import.meta.url);
if (!page) { console.error('usage: node tools/plateformes.mjs <page.html>'); process.exit(2); }
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
const shift = (day, n) => { const d = new Date(day + 'T12:00:00Z'); d.setUTCDate(d.getUTCDate() + n); return d.toISOString().slice(0, 10); };
const fr = (day) => new Date(day + 'T12:00:00Z').toLocaleDateString('fr-FR', { day: 'numeric', month: 'short', timeZone: 'UTC' });
const today = new Date().toLocaleDateString('sv-SE', { timeZone: 'Europe/Paris' });
const thisMonday = shift(today, -((new Date(today + 'T12:00:00Z').getUTCDay() + 6) % 7));
const W1 = shift(thisMonday, -7), W0 = shift(thisMonday, -14);
const change = (a, b) => (b ? `${a >= b ? '+' : ''}${Math.round((100 * (a - b)) / b)} %` : '=');

export function section(rows) { // rows: [{ d, ios, android }] sorted by day
  const week = (start, k) => rows.filter((r) => r.d >= start && r.d <= shift(start, 6)).reduce((a, r) => a + r[k], 0);
  const iw = week(W1, 'ios'), ip = week(W0, 'ios'), aw = week(W1, 'android'), ap = week(W0, 'android');
  const days = rows.filter((r) => r.d > shift(today, -31));
  const max = Math.max(...days.map((r) => r.ios + r.android), 1), bw = 760 / Math.max(days.length, 1), H = 120;
  const svg = `<svg viewBox="0 0 760 180" role="img" aria-label="Nouveaux téléphones par jour, iPhone et Android"><line x1="0" x2="760" y1="150" y2="150" class="ax"/>${days.map((r, k) => {
    const x = k * bw, w = Math.max(2, bw - 3), hi = (H * r.ios) / max, ha = (H * r.android) / max;
    return `<g><rect x="${x.toFixed(1)}" y="${(150 - hi).toFixed(1)}" width="${w.toFixed(1)}" height="${hi.toFixed(1)}" fill="var(--gold)"/><rect x="${x.toFixed(1)}" y="${(150 - hi - ha).toFixed(1)}" width="${w.toFixed(1)}" height="${ha.toFixed(1)}" fill="var(--aqua)"/><title>${esc(fr(r.d))} : ${r.ios} iPhone, ${r.android} Android</title></g>${k % 7 === 0 || k === days.length - 1 ? `<text x="${(x + bw / 2).toFixed(1)}" y="170" class="tk">${esc(fr(r.d))}</text>` : ''}`;
  }).join('')}</svg>`;
  const html = `<h2>Nouveaux téléphones : iPhone et Android</h2><p class="sub">Téléphones qui ont ouvert l’appli pour la 1re fois (compteur Firebase), pas les simples téléchargements. Semaine du ${esc(fr(W1))} contre la semaine d’avant.</p>
<div class="tiles">
 <div class="tile"><b>${iw}</b><span>nouveaux iPhone (avant ${ip}, ${change(iw, ip)})</span></div>
 <div class="tile"><b style="color:var(--aqua)">${aw}</b><span>nouveaux Android (avant ${ap}, ${change(aw, ap)})</span></div>
</div>
<div class="card">${svg}<p class="note" style="margin:4px 6px 8px"><span style="color:var(--gold)">■</span> iPhone &nbsp; <span style="color:var(--aqua)">■</span> Android</p></div>`;
  return { html, line: `Nouveaux téléphones : ${iw} iPhone (avant ${ip}), ${aw} Android (avant ${ap}).` };
}

const median = (a) => { const b = [...a].sort((x, y) => x - y); return b.length ? (b.length % 2 ? b[(b.length - 1) / 2] : (b[b.length / 2 - 1] + b[b.length / 2]) / 2) : 0; };
export function livesSection(rows, lives, events = [], coh = null, hours = null) { // hours: accounts created per Paris hour // coh: cohortes.json days (from lundi.mjs) // rows: [{ d, ios, android, newPlayers, players }] since 20 Nov
  const by = Object.fromEntries(rows.map((r) => [r.d, { ...r, n: r.ios + r.android }]));
  const touched = new Set(lives.flatMap((l) => [l.date, shift(l.date, 1)]));
  const last = rows.at(-1)?.d ?? today;
  const calm = rows.filter((r) => !touched.has(r.d) && r.d < today);
  const base = median(calm.map((r) => r.ios + r.android)), baseP = median(calm.map((r) => r.newPlayers));
  const liveRows = lives.filter((l) => l.date >= rows[0]?.d && l.date < today).map((l) => {
    const a = by[l.date] ?? { n: 0, newPlayers: 0 }, b = by[shift(l.date, 1)] ?? { n: 0, newPlayers: 0 };
    const [h1, m1] = l.start.split(':').map(Number), [h2, m2] = l.end.split(':').map(Number);
    const min = ((h2 * 60 + m2) - (h1 * 60 + m1) + 1440) % 1440;
    const ov = touched.has(shift(l.date, -1)) || lives.some((x) => x.date === shift(l.date, 1));
    return { ...l, min, n: a.n + b.n, extra: Math.round(a.n + b.n - 2 * base), np: a.newPlayers + b.newPlayers, ov, partial: shift(l.date, 1) > last };
  });
  const ok = liveRows.filter((r) => !r.partial);
  const xs = ok.map((r) => r.likes), ys = ok.map((r) => r.extra), mx = xs.reduce((a, v) => a + v, 0) / (xs.length || 1), my = ys.reduce((a, v) => a + v, 0) / (ys.length || 1);
  const cov = xs.reduce((a, v, i) => a + (v - mx) * (ys[i] - my), 0), sx = Math.sqrt(xs.reduce((a, v) => a + (v - mx) ** 2, 0)), sy = Math.sqrt(ys.reduce((a, v) => a + (v - my) ** 2, 0));
  const r = sx && sy ? cov / (sx * sy) : 0;
  const rText = ok.length < 4 ? 'pas assez de lives pour conclure' : r > 0.6 ? 'oui, nettement : plus il y a de j’aime, plus il y a de nouveaux téléphones' : r > 0.3 ? 'un peu : le nombre de j’aime n’explique qu’une partie' : 'non : les j’aime ne prédisent pas les installations';
  const touchedDays = rows.filter((r) => touched.has(r.d) && r.d < today);
  const extraTotal = Math.round(touchedDays.reduce((a, r) => a + r.ios + r.android - base, 0));
  const per1000 = ok.length ? (ok.reduce((a, r) => a + Math.max(0, r.extra), 0) / Math.max(1, ok.reduce((a, r) => a + r.likes, 0) / 1000)).toFixed(1).replace('.', ',') : '–';
  const firstHalf = ok.slice(0, Math.ceil(ok.length / 2)), secondHalf = ok.slice(Math.ceil(ok.length / 2));
  const avg = (a) => (a.length ? Math.round(a.reduce((s, r) => s + r.extra, 0) / a.length) : 0);
  const bw = 760 / Math.max(rows.length, 1), max = Math.max(...rows.map((r) => r.ios + r.android), 1);
  const ev = (d) => events.filter((e) => e.from === d).map((e) => e.label).join(', ');
  const svg = `<svg viewBox="0 0 760 190" role="img" aria-label="Nouveaux téléphones par jour, jours de live en doré"><line x1="0" x2="760" y1="150" y2="150" class="ax"/><line x1="0" x2="760" y1="${(150 - (120 * base) / max).toFixed(1)}" y2="${(150 - (120 * base) / max).toFixed(1)}" stroke="var(--sec)" stroke-dasharray="4 4"/>${rows.map((r, k) => {
    const n = r.ios + r.android, h = (120 * n) / max, x = k * bw, lv = touched.has(r.d), e = ev(r.d);
    return `<g><rect x="${x.toFixed(1)}" y="${(150 - h).toFixed(1)}" width="${Math.max(2, bw - 3).toFixed(1)}" height="${Math.max(h, n ? 2 : 0).toFixed(1)}" rx="2" fill="${lv ? 'var(--gold)' : 'var(--aqua)'}"${lv ? '' : ' style="opacity:.55"'}/><title>${esc(fr(r.d))} : ${n} nouveaux téléphones${lv ? ' (live ou lendemain de live)' : ''}${e ? ' · ' + esc(e) : ''}</title></g>${e ? `<text x="${(x + bw / 2).toFixed(1)}" y="16" class="tk" style="fill:var(--red)">▼</text>` : ''}${k % 7 === 0 || k === rows.length - 1 ? `<text x="${(x + bw / 2).toFixed(1)}" y="170" class="tk">${esc(fr(r.d))}</text>` : ''}`;
  }).join('')}</svg>`;
  // Live window = start hour -> end + 2 h, counted in accounts created per hour, against the same hours
  // on evenings without a live (median). Gives "accounts during the live" rather than whole days.
  let winAvg = null;
  if (hours) {
    const slots = (date, l) => { const [h1] = l.start.split(':').map(Number), [h2] = l.end.split(':').map(Number);
      let len = ((h2 + 2) - h1 + 24) % 24; if (len === 0) len = 24; const out = [];
      for (let k = 0; k <= len; k++) { const h = h1 + k; out.push({ off: Math.floor(h / 24), h: h % 24 }); } return out; };
    const cnt = (date, sl) => sl.reduce((a, x) => a + (hours[`${shift(date, x.off)}T${String(x.h).padStart(2, '0')}`] ?? 0), 0);
    const liveDates = new Set(lives.map((l) => l.date));
    const calmEves = rows.map((r) => r.d).filter((d) => !liveDates.has(d) && shift(d, 1) < today);
    for (const l of liveRows) { const sl = slots(l.date, l); l.win = cnt(l.date, sl); l.winBase = median(calmEves.map((d) => cnt(d, sl))); l.winExtra = Math.round(l.win - l.winBase); }
    const okW = liveRows.filter((l) => !l.partial);
    winAvg = okW.length ? Math.round(okW.reduce((a, l) => a + l.winExtra, 0) / okW.length) : 0;
  }
  let retHtml = '', retLine = '';
  if (coh) {
    const pct = (a, b) => (b ? Math.round((100 * a) / b) : 0);
    const agg = (pred, minAge) => Object.entries(coh).filter(([d]) => d >= (rows[0]?.d ?? '') && pred(d) && d <= shift(today, -minAge)).reduce((o, [, v]) => ({ n: o.n + v.n, j1: o.j1 + v.j1, j7: o.j7 + v.j7, again: o.again + v.again }), { n: 0, j1: 0, j7: 0, again: 0 });
    const L1 = agg((d) => touched.has(d), 2), C1 = agg((d) => !touched.has(d), 2), L7 = agg((d) => touched.has(d), 14), C7 = agg((d) => !touched.has(d), 14);
    for (const l of liveRows) { const a = coh[l.date] ?? { n: 0, j1: 0 }, b = coh[shift(l.date, 1)] ?? { n: 0, j1: 0 }; l.acc = a.n + b.n; l.r1 = l.date <= shift(today, -3) ? pct(a.j1 + b.j1, a.n + b.n) + ' %' : '–'; }
    retHtml = `<div class="card"><table><tr><th>Les joueurs restent-ils ?</th><th class="n">Comptes</th><th class="n">Reviennent le lendemain</th><th class="n">Reviennent la 2e semaine</th><th class="n">Reviennent au moins 1 fois</th></tr>
<tr><td>Inscrits un jour de live (ou lendemain)</td><td class="n">${L1.n}</td><td class="n">${pct(L1.j1, L1.n)} %</td><td class="n">${pct(L7.j7, L7.n)} %</td><td class="n">${pct(L1.again, L1.n)} %</td></tr>
<tr><td>Inscrits un jour sans live</td><td class="n">${C1.n}</td><td class="n">${pct(C1.j1, C1.n)} %</td><td class="n">${pct(C7.j7, C7.n)} %</td><td class="n">${pct(C1.again, C1.n)} %</td></tr>
</table><p class="note" style="margin:6px">« 2e semaine » = a rejoué entre J+7 et J+13 (comptes de plus de 2 semaines seulement). Les jours sans live ont aussi les pubs et les amis invités : ce n’est pas un public « pur ».</p></div>`;
    retLine = ` Rétention : comptes des lives J+1 ${pct(L1.j1, L1.n)} % / 2e semaine ${pct(L7.j7, L7.n)} %, contre ${pct(C1.j1, C1.n)} % / ${pct(C7.j7, C7.n)} % les jours sans live.`;
  }
  const html = `<h2>Lives TikTok : combien ils rapportent</h2><p class="sub">Nouveaux téléphones le jour du live et le lendemain, comparés à un jour normal sans live (médiane : ${base} téléphones, ${baseP} nouveaux joueurs).</p>
<div class="tiles">
 ${winAvg !== null ? `<div class="tile"><b>+${winAvg}</b><span>comptes en plus en moyenne par live (pendant le live + 2 h, contre un soir sans live)</span></div>` : ''}
 <div class="tile"><b>${base}</b><span>nouveaux téléphones un jour sans live</span></div>
 <div class="tile"><b>+${Math.max(0, extraTotal)}</b><span>téléphones en plus grâce aux ${liveRows.length} lives depuis le ${esc(fr(rows[0]?.d ?? today))}</span></div>
 <div class="tile"><b>${per1000}</b><span>téléphones en plus pour 1 000 j’aime</span></div>
 <div class="tile"><b>${avg(firstHalf)} → ${avg(secondHalf)}</b><span>téléphones en plus par live (1re moitié → dernière moitié)</span></div>
</div>
<div class="card">${svg}<p class="note" style="margin:4px 6px 8px"><span style="color:var(--gold)">■</span> jour de live ou lendemain &nbsp; <span style="color:var(--aqua)">■</span> jour sans live &nbsp; pointillés = jour normal &nbsp; <span style="color:var(--red)">▼</span> début d’une pub ou d’un changement (${esc(events.map((e) => `${fr(e.from)} ${e.label}`).join(' ; '))})</p></div>
<div class="card"><table><tr><th>Live</th><th class="n">J’aime</th>${hours ? '<th class="n">Comptes pendant le live (+2 h)</th>' : ''}<th class="n">Téléphones en plus (jour + lendemain)</th>${coh ? '<th class="n">Reviennent le lendemain</th>' : ''}</tr>
${[...liveRows].reverse().map((l) => `<tr><td style="white-space:nowrap">${esc(fr(l.date))}${l.ov ? ' *' : ''}${l.partial ? ' (en cours)' : ''}<br><span class="note">${esc(l.start)}, ${Math.floor(l.min / 60)}h${String(l.min % 60).padStart(2, '0')}</span></td><td class="n">${(l.likes / 1000).toFixed(1).replace('.', ',')}k</td>${hours ? `<td class="n">${l.win}<br><span class="note">${l.winExtra >= 0 ? '+' : ''}${l.winExtra} vs soir normal</span></td>` : ''}<td class="n ${l.extra >= 0 ? 'up' : 'down'}">${l.extra >= 0 ? '+' : ''}${l.extra}<br><span class="note">${l.n} au total</span></td>${coh ? `<td class="n">${l.r1 ?? '–'}</td>` : ''}</tr>`).join('')}
</table><p class="note" style="margin:6px">* lives sur des jours qui se suivent : leurs lendemains se chevauchent, le « en plus » est approximatif. Les j’aime prédisent-ils les installations ? ${esc(rText)} (corrélation ${r.toFixed(2).replace('.', ',')}).</p></div>${retHtml}`;
  const best = [...ok].sort((a, b) => b.extra - a.extra)[0];
  return { html, line: `Lives : ${liveRows.length} lives, ~${Math.max(0, extraTotal)} téléphones en plus au total, ${per1000} pour 1 000 j’aime, ${winAvg !== null ? `en moyenne +${winAvg} comptes par live (fenêtre live + 2 h), ` : ''}moyenne ${avg(firstHalf)} → ${avg(secondHalf)} téléphones par live (jour + lendemain)${best ? `, meilleur le ${fr(best.date)} (+${best.extra})` : ''} ; j’aime vs installations : ${rText}.${retLine}` };
}

if (import.meta.url === `file://${process.argv[1]}`) {
  let out;
  try {
    const { initializeApp, cert } = await import('firebase-admin/app');
    const { getFirestore } = await import('firebase-admin/firestore');
    const sa = JSON.parse(process.env.CNSNN_SA_JSON ?? 'null');
    if (!sa?.client_email) throw new Error('CNSNN_SA_JSON absente ou illisible');
    initializeApp({ credential: cert(sa), projectId: sa.project_id });
    const db = getFirestore();
    const START = '2026-11-20';
    const ids = []; for (let d = START; d <= today; d = shift(d, 1)) ids.push(d);
    const snaps = await db.getAll(...ids.map((d) => db.doc(`stats/${d}`)));
    const rows = snaps.map((s, i) => ({ d: ids[i], ios: s.get('newIos') ?? 0, android: s.get('newAndroid') ?? 0, newPlayers: s.get('newPlayers') ?? 0, players: s.get('players') ?? 0 }));
    out = section(rows);
    try {
      const { lives, events } = JSON.parse(readFileSync(livesFile, 'utf8'));
      let coh = null, hours = null; try { const c = JSON.parse(readFileSync(page.replace(/[^/]*$/, '') + 'cohortes.json', 'utf8')); coh = c.days; hours = c.hours ?? null; } catch { /* lundi.mjs not run first */ }
      const l = livesSection(rows, lives, events, coh, hours);
      out = { html: out.html + '\n' + l.html, line: out.line + '\n' + l.line };
    } catch (e) { out.line += '\nLives : pas disponible (' + String(e?.message ?? e).slice(0, 120) + ').'; }
  } catch (e) {
    out = { html: `<h2>Nouveaux téléphones : iPhone et Android</h2><div class="card" style="padding:12px 16px">Pas disponible cette fois : ${esc(String(e?.message ?? e).slice(0, 160))}.</div>`, line: 'Nouveaux téléphones : pas disponible.' };
  }
  const html = readFileSync(page, 'utf8');
  writeFileSync(page, html.includes('</main>') ? html.replace('</main>', out.html + '\n</main>') : html + out.html);
  console.log(out.line);
}
