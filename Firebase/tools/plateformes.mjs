// New phones per day, iPhone vs Android, for the Monday report (read-only key CNSNN_SA_JSON).
//   node tools/plateformes.mjs page.html
// Reads the anonymous counters stats/{day} (newIos / newAndroid = first opening of the app on a phone)
// for the last 35 days (35 reads) and inserts a section just before </main> of page.html.
// Counts phones that OPENED the app (up-to-date versions), not store downloads. Never fails the report.
import { readFileSync, writeFileSync } from 'node:fs';

const page = process.argv[2];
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

if (import.meta.url === `file://${process.argv[1]}`) {
  let out;
  try {
    const { initializeApp, cert } = await import('firebase-admin/app');
    const { getFirestore } = await import('firebase-admin/firestore');
    const sa = JSON.parse(process.env.CNSNN_SA_JSON ?? 'null');
    if (!sa?.client_email) throw new Error('CNSNN_SA_JSON absente ou illisible');
    initializeApp({ credential: cert(sa), projectId: sa.project_id });
    const db = getFirestore();
    const ids = Array.from({ length: 35 }, (_, i) => shift(today, i - 34));
    const snaps = await db.getAll(...ids.map((d) => db.doc(`stats/${d}`)));
    out = section(snaps.map((s, i) => ({ d: ids[i], ios: s.get('newIos') ?? 0, android: s.get('newAndroid') ?? 0 })));
  } catch (e) {
    out = { html: `<h2>Nouveaux téléphones : iPhone et Android</h2><div class="card" style="padding:12px 16px">Pas disponible cette fois : ${esc(String(e?.message ?? e).slice(0, 160))}.</div>`, line: 'Nouveaux téléphones : pas disponible.' };
  }
  const html = readFileSync(page, 'utf8');
  writeFileSync(page, html.includes('</main>') ? html.replace('</main>', out.html + '\n</main>') : html + out.html);
  console.log(out.line);
}
