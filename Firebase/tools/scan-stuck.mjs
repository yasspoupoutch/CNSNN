// READ-ONLY (Yasin's OK 2026-12-05 1h44): who stopped playing after 2-4/12. Pseudos only, no e-mail.
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore } from 'firebase-admin/firestore';
initializeApp({ credential: applicationDefault(), projectId: 'cnsnn-9ctosy' });
const db = getFirestore();
const days = ['2026-11-26','2026-11-27','2026-11-28','2026-11-29','2026-11-30','2026-12-01','2026-12-02','2026-12-03','2026-12-04','2026-12-05'];
const paris = (d) => new Date(d.getTime() + 3600000); // UTC+1
// 1) Anonymous per-day counters (only place with iOS/Android split).
for (const d of days.slice(4)) { const s = await db.collection('stats').doc(d).get(); console.log(`stats ${d}: ${JSON.stringify(s.data() ?? {})}`); }
// 2) Mots du jour finished, per day (Paris) and per hour.
const played = new Map(); const names = new Map(); const hours = new Map();
for (const d of days) {
  const snap = await db.collection('dailyResults').where('day', '==', d).select('userId', 'username', 'finishedAt', 'catchUp').get();
  for (const doc of snap.docs) {
    const u = doc.get('userId'); if (!played.has(u)) played.set(u, new Set()); played.get(u).add(d); names.set(u, doc.get('username'));
    const f = doc.get('finishedAt')?.toDate(); if (!f) continue;
    const p = paris(f).toISOString(); const key = p.slice(5, 10); const h = Number(p.slice(11, 13));
    if (!hours.has(key)) hours.set(key, new Array(24).fill(0)); hours.get(key)[h]++;
  }
}
console.log('\nMots du jour terminés par heure de Paris (0h..23h) :');
for (const [k, v] of [...hours].sort()) if (k >= '11-29') console.log(`${k} total ${String(v.reduce((a, b) => a + b, 0)).padStart(3)} | ${v.map((n) => String(n).padStart(2)).join(' ')}`);
// 3) Regulars (3+ days 26/11-3/12): days played + last connection renewal.
const refresh = new Map(); const anon = new Map(); let page;
do { const r = await getAuth().listUsers(1000, page); for (const u of r.users) { refresh.set(u.uid, u.metadata.lastRefreshTime); anon.set(u.uid, u.providerData.length === 0); } page = r.pageToken; } while (page);
const rows = [];
for (const [uid, set] of played) {
  if (days.slice(0, 8).filter((d) => set.has(d)).length < 3) continue;
  const rf = refresh.get(uid) ? paris(new Date(refresh.get(uid))).toISOString().slice(5, 16) : '-';
  rows.push({ name: names.get(uid), marks: days.map((d) => (set.has(d) ? 'X' : '.')).join(''), last: [...set].sort().pop(), rf, anon: anon.get(uid) });
}
rows.sort((a, b) => a.last.localeCompare(b.last) || a.rf.localeCompare(b.rf));
console.log('\nRéguliers. Jours 26/11→05/12 (X = joué) | dernier jour joué | dernier signe du téléphone (Paris) | type | pseudo');
for (const r of rows) console.log(`${r.marks} | ${r.last} | ${r.rf} | ${r.anon ? 'invité' : 'compte'} | ${r.name}`);
const stuck = rows.filter((r) => r.last < '2026-12-04' && r.rf > '12-03T15');
console.log(`\nRéguliers : ${rows.length}. Plus de Mot du jour depuis le 3/12 ou avant, mais téléphone actif après le 3/12 15h : ${stuck.length} (invités ${stuck.filter((r) => r.anon).length}) : ${stuck.map((r) => r.name).join(', ')}`);
