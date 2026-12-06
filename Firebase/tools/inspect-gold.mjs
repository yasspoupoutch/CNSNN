// READ-ONLY: a player's Mot d'or week (pseudos as arguments): daily results Mon-Sun, freezes, gold result. No write.
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
initializeApp({ credential: applicationDefault(), projectId: 'cnsnn-9ctosy' });
const db = getFirestore();
const t = (v) => (v?.toDate ? v.toDate().toISOString() : v ?? '-');
const sunday = process.env.SUNDAY || '2026-12-06';
const week = Array.from({ length: 7 }, (_, i) => { const d = new Date(sunday + 'T12:00:00Z'); d.setUTCDate(d.getUTCDate() - 6 + i); return d.toISOString().slice(0, 10); });
for (const pseudo of process.argv.slice(2)) {
  console.log(`\n===== ${pseudo} =====`);
  const res = await db.collection('usernames').doc(pseudo.toLowerCase()).get();
  if (!res.exists) { console.log('pseudo non réservé'); continue; }
  const uid = res.get('uid');
  const lb = await db.collection('leaderboard').doc(uid).get();
  console.log(`leaderboard : existe=${lb.exists} série=${lb.get('streak')} gels=${lb.get('freezes')} frozen=${JSON.stringify(lb.get('frozen') ?? [])} dernierGagné=${lb.get('lastWinDay')} maj=${t(lb.get('updatedAt'))}`);
  for (const day of week) {
    const d = await db.collection('dailyResults').doc(`${uid}_${day}`).get();
    console.log(`  ${day} : ${d.exists ? `joué trouvé=${d.get('correct')} rattrapé=${d.get('catchUp') ?? false} fini=${t(d.get('finishedAt'))}` : 'ABSENT'}`);
  }
  const g = await db.collection('goldResults').doc(`${uid}_${sunday}`).get();
  console.log(`goldResults ${sunday} : ${g.exists ? 'trouvé ' + t(g.get('at')) : 'absent'}`);
  const prog = await db.collection('users').doc(uid).collection('private').doc('progress').get();
  console.log(`progression : maj=${t(prog.get('updatedAt'))}`);
  try {
    const p = JSON.parse(prog.get('json') ?? '{}');
    const att = (p.attempts ?? []).filter((a) => a.dailyKey && week.includes(a.dailyKey));
    for (const a of att) console.log(`  progression : ${a.dailyKey} mode=${a.mode} onTime=${a.onTime} correct=${a.correct}`);
  } catch (e) { console.log('progression illisible (chiffrée ?)'); }
}
