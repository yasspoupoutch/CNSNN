// READ-ONLY: every field of a few players' leaderboard line, latest daily results, sprint record, profile (no e-mail).
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
initializeApp({ credential: applicationDefault(), projectId: 'cnsnn-9ctosy' });
const db = getFirestore();
const show = (o) => JSON.stringify(o, (k, v) => (v && v._seconds !== undefined ? new Date(v._seconds * 1000).toISOString() : v)).replace(/[{}]/g, ' ');
for (const pseudo of process.argv.slice(2)) {
  const res = await db.collection('usernames').doc(pseudo.toLowerCase()).get();
  if (!res.exists) { console.log(`${pseudo}: absent`); continue; }
  const uid = res.get('uid');
  console.log(`\n===== ${pseudo}`);
  for (const c of ['users', 'leaderboard', 'sprintRecords', 'sprintRuns', 'deletedUsers']) {
    const d = await db.collection(c).doc(uid).get();
    const data = d.data() ?? null; if (data) { delete data.uid; }
    console.log(`${c}: ${d.exists ? show(data) : 'absent'}`);
  }
  const codes = await db.collection('friendCodes').where('uid', '==', uid).get();
  console.log(`friendCodes: ${codes.size}`);
  const daily = (await db.collection('dailyResults').where('userId', '==', uid).get()).docs.map((d) => ({ id: d.id.replace(uid, 'UID'), ...d.data() }))
    .sort((a, b) => a.day.localeCompare(b.day)).slice(-3);
  for (const r of daily) { delete r.userId; console.log(`daily: ${show(r)}`); }
}
