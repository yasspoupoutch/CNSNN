// Review and rename offensive pseudos already taken (the apps refuse them only when a pseudo is chosen).
//
//   node tools/pseudos.mjs liste
//     Read-only. Prints, numbered, every pseudo refused by the filter (name-filter.mjs) or containing a
//     suspect word, with the first 6 characters of the player's id and whether they show in a ranking.
//     About one read per player (~600) plus one per leaderboard line.
//   node tools/pseudos.mjs renommer tools/pseudos-a-renommer.txt
//     Renames the players listed in the file (one id, or the first 6+ characters of one, per line;
//     "#" starts a comment) to "PseudoAChanger" + 4-5 digits, so they understand they must choose
//     another one in Profil. Changes the profile, the pseudo reservation, the leaderboard line, every
//     Mot du jour result, the Sprint line, the friend lists, friend codes, the tournament sign-ups of
//     the last and next weeks, and the crowns of meta/champions. Nothing else is changed.
//   Needs GOOGLE_APPLICATION_CREDENTIALS. Only admins (this service account) can do it.
import { readFile } from 'node:fs/promises';
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getFirestore, FieldValue } from 'firebase-admin/firestore';
import { isAllowed, needsReview } from './name-filter.mjs';

/** "PseudoAChanger" + 4-5 digits: at most 19 characters, accepted by the rules (2 to 20). */
export const replacementName = () => `PseudoAChanger${1000 + Math.floor(Math.random() * 99000)}`;

/** The ids named in the rename file: full ids or prefixes of at least 6 characters. */
export function parseList(text) {
  return text.split('\n').map((l) => l.replace(/#.*/, '').trim()).filter(Boolean).map((l) => {
    if (!/^[A-Za-z0-9]{6,128}$/.test(l)) throw new Error(`Ligne illisible : ${l}`);
    return l;
  });
}

/** Mondays (YYYY-MM-DD) of the tournaments that may still show the player: 3 weeks back, 1 ahead. */
export function recentMondays(now = Date.now()) {
  const d = new Date(now);
  const monday = Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate()) - ((d.getUTCDay() + 6) % 7) * 86_400_000;
  return [-3, -2, -1, 0, 1].map((w) => new Date(monday + w * 7 * 86_400_000).toISOString().slice(0, 10));
}

/** Gives the player a new pseudo everywhere it is copied (see the header). The pseudo must be free. */
export async function renamePlayer(db, uid, name) {
  const batch = db.batch();
  const now = FieldValue.serverTimestamp();
  batch.update(db.doc(`users/${uid}`), { username: name, updatedAt: now });
  batch.set(db.doc(`usernames/${name.toLowerCase()}`), { uid, createdAt: now });
  for (const r of (await db.collection('usernames').where('uid', '==', uid).get()).docs) batch.delete(r.ref);
  const optional = [db.doc(`leaderboard/${uid}`), db.doc(`sprintRecords/${uid}`), db.doc(`duelRanking/${uid}`), ...recentMondays().map((w) => db.doc(`tournaments/${w}/players/${uid}`))];
  for (const ref of optional) {
    const doc = await ref.get();
    if (doc.exists) batch.update(ref, ref.path.startsWith('tournaments/') ? { name } : { username: name });
  }
  for (const r of (await db.collection('dailyResults').where('userId', '==', uid).get()).docs) batch.update(r.ref, { username: name });
  for (const r of (await db.collection('friendCodes').where('uid', '==', uid).get()).docs) batch.update(r.ref, { username: name });
  // Friendships go both ways: each friend's list holds this player under the friend's own profile.
  for (const f of (await db.collection(`users/${uid}/friends`).get()).docs) {
    const back = db.doc(`users/${f.id}/friends/${uid}`);
    if ((await back.get()).exists) batch.update(back, { username: name });
  }
  const champions = await db.doc('meta/champions').get();
  if (champions.get('weekUid') === uid) batch.update(champions.ref, { weekName: name });
  if (champions.get('tournamentUid') === uid) batch.update(champions.ref, { tournamentName: name });
  await batch.commit();
}

async function main() {
  const [command, file] = process.argv.slice(2);
  initializeApp({ credential: applicationDefault(), projectId: 'cnsnn-9ctosy' });
  const db = getFirestore();
  const users = (await db.collection('users').select('username').get()).docs.map((d) => ({ uid: d.id, name: d.get('username') ?? '' }));

  if (command === 'liste') {
    const ranked = new Set((await db.collection('leaderboard').select().get()).docs.map((d) => d.id));
    const found = users.filter((u) => needsReview(u.name)).sort((a, b) => Number(isAllowed(a.name)) - Number(isAllowed(b.name)));
    console.log(`\n${users.length} pseudos vérifiés, ${found.length} à regarder.`);
    console.log('REFUSÉ = la nouvelle version de l’appli le refuserait ; à voir = mot suspect, souvent une fausse alerte.\n');
    found.forEach((u, i) => console.log(`${String(i + 1).padStart(3)}. ${u.name.padEnd(22)} ${isAllowed(u.name) ? 'à voir ' : 'REFUSÉ '} ${ranked.has(u.uid) ? 'au classement' : '             '}  id ${u.uid.slice(0, 6)}`));
    return;
  }
  if (command !== 'renommer' || !file) throw new Error('Usage : pseudos.mjs liste | renommer fichier.txt');

  const wanted = parseList(await readFile(file, 'utf8'));
  if (!wanted.length) { console.log('Aucun joueur dans la liste : rien à renommer.'); return; }
  const taken = new Set(users.map((u) => u.name.toLowerCase()));
  for (const id of wanted) {
    const matches = users.filter((u) => u.uid.startsWith(id));
    if (matches.length !== 1) { console.log(`${id} : ${matches.length ? 'plusieurs joueurs, donne plus de caractères' : 'aucun joueur'} -> ignoré`); continue; }
    const { uid, name: old } = matches[0];
    // Safe to run again: a player already renamed, or who chose an accepted pseudo since, is left alone.
    if (isAllowed(old)) { console.log(`${uid.slice(0, 6)} : « ${old} » est accepté -> laissé tel quel`); continue; }
    let name;
    do name = replacementName(); while (taken.has(name.toLowerCase()) || (await db.doc(`usernames/${name.toLowerCase()}`).get()).exists);
    taken.add(name.toLowerCase());

    await renamePlayer(db, uid, name);
    console.log(`${uid.slice(0, 6)} : « ${old} » -> ${name}`);
  }
}

if (import.meta.url === `file://${process.argv[1]}`) await main();
