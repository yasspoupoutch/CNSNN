// Gives a player back the pseudo of the account they lost, once its history was moved onto the new one
// (account-transfer.mjs). Asked by Yasin on 23 December 2026: "Hibiscus2🌺" takes back "Hibiscus 🌺".
// The old account must be empty (no Mot du jour result, no totals line): it gets a "PseudoAChanger" pseudo.
// Then the player is renamed everywhere the pseudo is copied (renamePlayer in pseudos.mjs).
// Usage: take-pseudo.mjs "current pseudo" "wanted pseudo" [appliquer]   Needs GOOGLE_APPLICATION_CREDENTIALS.
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
import { isAllowed } from './name-filter.mjs';
import { renamePlayer, replacementName } from './pseudos.mjs';

const [current, wanted, mode] = process.argv.slice(2);
const apply = mode === 'appliquer';
initializeApp({ credential: applicationDefault(), projectId: 'cnsnn-9ctosy' });
const db = getFirestore();
const stop = (m) => { console.error(`${m} : rien fait.`); process.exit(1); };

const players = (await db.collection('users').where('username', '==', current).get()).docs;
if (players.length !== 1) stop(`${players.length} compte(s) avec le pseudo ${current}`);
const uid = players[0].id;
if (!wanted || !isAllowed(wanted)) stop(`Pseudo ${wanted} refusé par le filtre`);
const key = wanted.toLowerCase();
if (key.includes('/')) stop('Pseudo impossible');

const held = await db.doc(`usernames/${key}`).get();
const holder = held.exists ? held.get('uid') : null;
if (holder && holder !== uid) {
  const results = await db.collection('dailyResults').where('userId', '==', holder).limit(1).get();
  const board = await db.doc(`leaderboard/${holder}`).get();
  if (!results.empty || board.exists) stop(`${wanted} appartient à un compte qui a encore des résultats`);
  let other;
  do other = replacementName(); while ((await db.doc(`usernames/${other.toLowerCase()}`).get()).exists);
  console.log(`Ancien compte vide (${holder.slice(0, 6)}) : « ${wanted} » -> ${other}.`);
  if (apply) await renamePlayer(db, holder, other);
}
console.log(`${uid.slice(0, 6)} : « ${current} » -> « ${wanted} ».`);
if (apply) await renamePlayer(db, uid, wanted);
console.log(apply ? 'Pseudo changé.' : 'Simulation seulement (rien écrit).');
