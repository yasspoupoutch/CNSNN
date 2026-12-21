// Google Play section for the Monday report (read-only key CNSNN_SA_JSON, invited in Play Console with
// "view app information and download bulk reports").
//   node tools/play.mjs gs://pubsite_prod_XXXX page.html     (reads the Play Console bulk-report bucket)
//   node tools/play.mjs ./dossier-local page.html            (same files on disk, for tests)
// Inserts a "Google Play (Android)" section just before </main> of page.html (the page lundi.mjs wrote).
// Covers last full week (Mon-Sun, as lundi.mjs) vs the week before: installs, uninstalls, store listing
// visitors and conversion, where installs come from, crashes/ANR, rating, latest reviews.
// Never fails the report: if the bucket can't be read yet, the section says so and the exit code is 0.
// Play files are monthly CSV in UTF-16, refreshed daily with ~2 days of delay.
import { readFileSync, writeFileSync, readdirSync, statSync } from 'node:fs';
import { join, relative } from 'node:path';

const [src, page] = process.argv.slice(2);
if (!src || !page) { console.error('usage: node tools/play.mjs <gs://bucket|dossier> <page.html>'); process.exit(2); }
const PKG = 'com.poupoutch.cnsnn';
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
const shift = (day, n) => { const d = new Date(day + 'T12:00:00Z'); d.setUTCDate(d.getUTCDate() + n); return d.toISOString().slice(0, 10); };
const today = new Date().toLocaleDateString('sv-SE', { timeZone: 'Europe/Paris' });
const thisMonday = shift(today, -((new Date(today + 'T12:00:00Z').getUTCDay() + 6) % 7));
const W1 = shift(thisMonday, -7), W0 = shift(thisMonday, -14); // last week starts W1, the week before W0
const fr = (day) => new Date(day + 'T12:00:00Z').toLocaleDateString('fr-FR', { day: 'numeric', month: 'short', timeZone: 'UTC' });
const months = [...new Set([shift(today, -45), shift(today, -15), today].map((d) => d.slice(0, 7).replace('-', '')))];

// ---- File access (bucket or local folder).
async function source() {
  if (!src.startsWith('gs://')) {
    const walk = (d) => readdirSync(d).flatMap((f) => (statSync(join(d, f)).isDirectory() ? walk(join(d, f)) : [join(d, f)]));
    const files = walk(src).map((f) => relative(src, f));
    return { files, read: async (f) => readFileSync(join(src, f)) };
  }
  const { Storage } = await import('@google-cloud/storage');
  const sa = JSON.parse(process.env.CNSNN_SA_JSON ?? 'null');
  if (!sa?.client_email) throw new Error('CNSNN_SA_JSON absente ou illisible');
  const bucket = new Storage({ credentials: sa, projectId: sa.project_id }).bucket(src.slice(5).replace(/\/.*$/, ''));
  const files = [];
  for (const prefix of ['stats/installs/', 'stats/store_performance/', 'stats/crashes/', 'stats/ratings/', 'reviews/']) {
    const [list] = await bucket.getFiles({ prefix });
    files.push(...list.map((f) => f.name));
  }
  return { files, read: async (f) => (await bucket.file(f).download())[0] };
}

// ---- CSV (Play writes UTF-16LE with BOM; some files are UTF-8).
function decode(buf) {
  if (buf[0] === 0xff && buf[1] === 0xfe) return buf.subarray(2).toString('utf16le');
  if (buf[0] === 0xfe && buf[1] === 0xff) return Buffer.from(buf.subarray(2)).swap16().toString('utf16le');
  if (buf.length > 1 && buf[1] === 0) return buf.toString('utf16le');
  return buf.toString('utf8').replace(/^\uFEFF/, '');
}
function csv(text) {
  const rows = []; let row = [], f = '', q = false;
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (q) { if (c === '"') { if (text[i + 1] === '"') { f += '"'; i++; } else q = false; } else f += c; }
    else if (c === '"') q = true;
    else if (c === ',') { row.push(f); f = ''; }
    else if (c === '\n' || c === '\r') { if (c === '\r' && text[i + 1] === '\n') i++; row.push(f); rows.push(row); row = []; f = ''; }
    else f += c;
  }
  if (f || row.length) { row.push(f); rows.push(row); }
  const head = (rows.shift() ?? []).map((h) => h.trim().toLowerCase());
  return rows.filter((r) => r.length > 1).map((r) => Object.fromEntries(head.map((h, i) => [h, (r[i] ?? '').trim()])));
}
const col = (r, ...names) => { for (const n of names) { const k = Object.keys(r).find((h) => h === n || h.startsWith(n)); if (k !== undefined && r[k] !== '') return r[k]; } return ''; };
const num = (v) => { const x = parseFloat(String(v).replace(/[%\s]/g, '').replace(',', '.')); return Number.isFinite(x) ? x : 0; };

async function load(s, folder, suffix) {
  const out = [];
  for (const m of months) {
    const f = s.files.find((x) => x.startsWith(folder) && x.includes(PKG) && x.includes(`_${m}`) && x.endsWith(suffix));
    if (f) out.push(...csv(decode(await s.read(f))));
  }
  return out;
}
const inWeek = (d, start) => d >= start && d <= shift(start, 6);
const sum = (rows, start, key) => rows.filter((r) => inWeek(r.d, start)).reduce((a, r) => a + r[key], 0);
const change = (a, b) => (b ? `${a >= b ? '+' : ''}${Math.round((100 * (a - b)) / b)} %` : '');

let section, lines = [];
try {
  const s = await source();
  const inst = (await load(s, 'stats/installs/', '_overview.csv')).map((r) => ({
    d: col(r, 'date'),
    i: num(col(r, 'daily user installs', 'install events', 'daily device installs')),
    u: num(col(r, 'daily user uninstalls', 'uninstall events', 'daily device uninstalls')),
    act: num(col(r, 'active device installs', 'total user installs')),
  })).filter((r) => r.d);
  const crash = (await load(s, 'stats/crashes/', '_overview.csv')).map((r) => ({ d: col(r, 'date'), c: num(col(r, 'daily crashes')), a: num(col(r, 'daily anrs')) })).filter((r) => r.d);
  const rate = (await load(s, 'stats/ratings/', '_overview.csv')).map((r) => ({ d: col(r, 'date'), day: num(col(r, 'daily average rating')), all: num(col(r, 'total average rating')) })).filter((r) => r.d);
  const traffic = (await load(s, 'stats/store_performance/', '_traffic_source.csv')).map((r) => ({
    d: col(r, 'date'), src: col(r, 'traffic source', 'source'),
    v: num(col(r, 'store listing visitors', 'visitors')), a: num(col(r, 'store listing acquisitions', 'acquisitions')),
  })).filter((r) => r.d);
  const reviews = [];
  for (const m of months) {
    const f = s.files.find((x) => x.startsWith('reviews/') && x.includes(PKG) && x.includes(`_${m}`) && x.endsWith('.csv'));
    if (f) reviews.push(...csv(decode(await s.read(f))));
  }
  if (!inst.length && !traffic.length) throw new Error('aucun fichier de statistiques trouvé pour ' + PKG);

  const iw = sum(inst, W1, 'i'), ip = sum(inst, W0, 'i'), uw = sum(inst, W1, 'u'), up = sum(inst, W0, 'u');
  const vw = sum(traffic, W1, 'v'), vp = sum(traffic, W0, 'v'), aw = sum(traffic, W1, 'a'), ap = sum(traffic, W0, 'a');
  const conv = (a, v) => (v ? Math.round((100 * a) / v) : 0);
  const cw = sum(crash, W1, 'c'), anr = sum(crash, W1, 'a');
  const lastRate = rate.filter((r) => r.all).at(-1);
  const lastDay = inst.map((r) => r.d).sort().at(-1) ?? '';
  const active = inst.find((r) => r.d === lastDay)?.act ?? 0;
  const srcRows = Object.entries(traffic.filter((r) => inWeek(r.d, W1)).reduce((m, r) => ((m[r.src] = m[r.src] ?? { v: 0, a: 0 }), (m[r.src].v += r.v), (m[r.src].a += r.a), m), {}))
    .sort((a, b) => b[1].a - a[1].a).slice(0, 6);
  const srcName = (n) => ({ 'google play search': 'Recherche Play', 'google play explore': 'Parcours Play (suggestions)', 'third-party referrals': 'Liens externes et pubs' }[n.toLowerCase()] ?? n);
  const revs = reviews.map((r) => ({ t: col(r, 'review submit date and time', 'review last update date and time'), st: num(col(r, 'star rating')), txt: col(r, 'review text'), title: col(r, 'review title') }))
    .filter((r) => r.t && (r.txt || r.title)).sort((a, b) => b.t.localeCompare(a.t)).slice(0, 5);
  const days30 = inst.filter((r) => r.d > shift(today, -31)).sort((a, b) => a.d.localeCompare(b.d));
  const max = Math.max(...days30.map((r) => r.i), 1), bw = 760 / Math.max(days30.length, 1);
  const svg = `<svg viewBox="0 0 760 180" role="img" aria-label="Installations Android par jour"><line x1="0" x2="760" y1="150" y2="150" class="ax"/>${days30.map((r, k) => {
    const h = (120 * r.i) / max, x = k * bw;
    return `<g><rect x="${x.toFixed(1)}" y="${(150 - h).toFixed(1)}" width="${Math.max(2, bw - 3).toFixed(1)}" height="${Math.max(h, r.i ? 2 : 0).toFixed(1)}" rx="3" fill="var(--aqua)"/><title>${esc(fr(r.d))} : ${r.i} installations, ${r.u} désinstallations</title></g>${k % 7 === 0 || k === days30.length - 1 ? `<text x="${(x + bw / 2).toFixed(1)}" y="170" class="tk">${esc(fr(r.d))}</text>` : ''}`;
  }).join('')}</svg>`;
  const late = lastDay && lastDay < shift(W1, 6) ? `<p class="note">Play a du retard : dernières données du ${esc(fr(lastDay))}, la semaine n’est pas complète.</p>` : '';

  section = `<h2>Google Play (Android)</h2><p class="sub">Semaine du ${esc(fr(W1))} contre la semaine d’avant. Chiffres de Play Console, qui ont environ 2 jours de retard.</p>
<div class="tiles">
 <div class="tile"><b>${iw}</b><span>installations (avant ${ip}, ${change(iw, ip) || '='})</span></div>
 <div class="tile"><b>${uw}</b><span>désinstallations (avant ${up})</span></div>
 <div class="tile"><b>${conv(aw, vw)} %</b><span>des visiteurs de la fiche installent (avant ${conv(ap, vp)} %)</span></div>
 <div class="tile"><b>${lastRate ? lastRate.all.toFixed(2).replace('.', ',') : '–'}</b><span>note moyenne sur Play</span></div>
</div>
<div class="card">${svg}</div>${late}
<div class="card"><table><tr><th>D’où viennent les installations</th><th class="n">Visiteurs</th><th class="n">Installations</th></tr>
${srcRows.map(([n, v]) => `<tr><td>${esc(srcName(n))}</td><td class="n">${v.v}</td><td class="n">${v.a}</td></tr>`).join('') || '<tr><td colspan="3">Pas de données cette semaine.</td></tr>'}
</table></div>
<div class="card" style="padding:12px 16px">Plantages : <b>${cw}</b>, blocages (ANR) : <b>${anr}</b> sur la semaine. ${active ? `Appareils où l’appli est installée : <b>${active}</b>.` : ''}
${revs.length ? `<p style="margin:10px 0 4px"><b>Derniers avis</b></p><ul>${revs.map((r) => `<li>${'★'.repeat(r.st)}${'☆'.repeat(Math.max(0, 5 - r.st))} ${esc([r.title, r.txt].filter(Boolean).join(' : ').slice(0, 220))}</li>`).join('')}</ul>` : ''}</div>`;
  lines = [`Play : ${iw} installations (avant ${ip}), ${uw} désinstallations, conversion fiche ${conv(aw, vw)} % (avant ${conv(ap, vp)} %), plantages ${cw}, ANR ${anr}${lastRate ? `, note ${lastRate.all.toFixed(2)}` : ''}.`];
} catch (e) {
  const why = /403|permission|forbidden|access/i.test(String(e?.message)) ? 'l’accès de la clé n’est pas encore actif (Google peut mettre jusqu’à 24 h)' : String(e?.message ?? e).slice(0, 160);
  section = `<h2>Google Play (Android)</h2><div class="card" style="padding:12px 16px">Données Play pas disponibles cette fois : ${esc(why)}.</div>`;
  lines = ['Play : pas disponible (' + why + ').'];
}

const html = readFileSync(page, 'utf8');
writeFileSync(page, html.includes('</main>') ? html.replace('</main>', section + '\n</main>') : html + section);
console.log(lines.join('\n'));
