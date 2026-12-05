// READ-ONLY look at a few players' accounts (pseudos given as arguments): no write, no e-mail printed.
// Needs GOOGLE_APPLICATION_CREDENTIALS.
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore } from 'firebase-admin/firestore';
import { anywhere, whole } from './name-filter.mjs';

initializeApp({ credential: applicationDefault(), projectId: 'cnsnn-9ctosy' });
const db = getFirestore();
const auth = getAuth();
const t = (v) => (v?.toDate ? v.toDate().toISOString() : v ?? '-');
const short = (uid) => uid.slice(0, 6) + '…';
function clean(n) {
  let k = String(n).toLowerCase();
  for (const [a, b] of [['0', 'o'], ['1', 'i'], ['3', 'e'], ['4', 'a'], ['5', 's'], ['7', 't'], ['@', 'a'], ['$', 's']]) k = k.split(a).join(b);
  k = k.replace(/[^a-zàâäçéèêëîïôöùûüÿ]/g, '');
  return !anywhere.some((w) => k.includes(w)) && !whole.includes(k);
}

for (const pseudo of process.argv.slice(2)) {
  console.log(`\n===== ${pseudo} =====`);
  const res = await db.collection('usernames').doc(pseudo.toLowerCase()).get();
  if (!res.exists) { console.log('pseudo non réservé'); continue; }
  const uid = res.get('uid');
  console.log(`uid ${short(uid)}  pseudo accepté par le filtre 1.7 : ${clean(pseudo)}`);
  try {
    const u = await auth.getUser(uid);
    console.log(`Auth: désactivé=${u.disabled} anonyme=${u.providerData.length === 0} fournisseurs=${u.providerData.map((p) => p.providerId).join(',') || 'invité'}`);
    console.log(`Auth: créé ${u.metadata.creationTime} | dernière connexion ${u.metadata.lastSignInTime} | dernier renouvellement ${u.metadata.lastRefreshTime} | jetons valides après ${u.tokensValidAfterTime}`);
  } catch (e) { console.log(`Auth: ERREUR ${e.code}`); }
  console.log(`deletedUsers (suppression en cours) : ${(await db.collection('deletedUsers').doc(uid).get()).exists}`);
  const user = await db.collection('users').doc(uid).get();
  console.log(`users : existe=${user.exists} pseudo=${user.get('username')} rulesVersion=${user.get('rulesVersion')} maj=${t(user.get('updatedAt'))} champs=${user.exists ? Object.keys(user.data()).sort().join(',') : '-'}`);
  const names = await db.collection('usernames').where('uid', '==', uid).get();
  console.log(`réservations de pseudo : ${names.docs.map((d) => d.id).join(', ')}`);
  const prog = await db.collection('users').doc(uid).collection('private').doc('progress').get();
  console.log(`progression : existe=${prog.exists} taille=${prog.get('json')?.length ?? 0} maj=${t(prog.get('updatedAt'))}`);
  const friends = await db.collection('users').doc(uid).collection('friends').get();
  const bad = friends.docs.filter((f) => !clean(f.get('username')));
  console.log(`amis : ${friends.size}, pseudos refusés par le filtre 1.7 : ${bad.map((f) => f.get('username')).join(', ') || 'aucun'}`);
  const lb = await db.collection('leaderboard').doc(uid).get();
  if (lb.exists) { const d = lb.data(); console.log(`leaderboard : pseudo=${d.username} joués=${d.played} gagnés=${d.wins} série=${d.streak} dernierGagné=${d.lastWinDay} semaine=${d.week} suspendu=${d.suspended ?? false} maj=${t(d.updatedAt)}`); }
  else console.log('leaderboard : absent');
  const sp = await db.collection('sprintRecords').doc(uid).get();
  console.log(`sprint : ${sp.exists ? `record ${sp.get('best')} le ${t(sp.get('at'))}` : 'absent'}`);
  const daily = await db.collection('dailyResults').where('userId', '==', uid).get();
  const days = daily.docs.map((d) => d.data()).sort((a, b) => String(a.day).localeCompare(String(b.day)));
  console.log(`mots du jour : ${days.length} au total`);
  for (const d of days.slice(-8)) console.log(`  ${d.day} trouvé=${d.correct} rattrapé=${d.catchUp ?? false} pseudo=${d.username} fini=${t(d.finishedAt)}`);
}
