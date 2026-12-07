// READ-ONLY: dump one tournament week (players + rounds + runs). Args: week pseudo
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
initializeApp({ credential: applicationDefault(), projectId: 'cnsnn-9ctosy' });
const db = getFirestore();
const [week, pseudo] = process.argv.slice(2);
const fmt = (v) => (v?.toDate ? v.toDate().toISOString() : Array.isArray(v) ? `[${v.length}]` : typeof v === 'object' && v ? JSON.stringify(v).slice(0, 120) : v);
const line = (d) => d.id + ' ' + Object.entries(d.data()).map(([k, v]) => `${k}=${fmt(v)}`).join(' ');
const t = db.collection('tournaments').doc(week);
const top = await t.get();
console.log('TOURNOI', week, top.exists ? JSON.stringify(top.data()).slice(0, 400) : '(pas de doc)');
const uidRes = pseudo ? await db.collection('usernames').doc(pseudo.toLowerCase()).get() : null;
const uid = uidRes?.get('uid');
console.log('uid cherché', pseudo, uid ? uid.slice(0, 6) + '…' : 'introuvable');
for (const c of await t.listCollections()) {
  const s = await c.get();
  console.log(`\n== ${c.id} (${s.size}) ==`);
  for (const d of s.docs) {
    const mine = uid && (d.id.includes(uid) || d.get('uid') === uid);
    console.log((mine ? '>>> ' : '') + line(d).replace(/[A-Za-z0-9]{28}/g, (m) => m.slice(0, 6) + '…'));
  }
}
