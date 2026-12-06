import { readFileSync } from 'node:fs';
import { before, after, beforeEach, test } from 'node:test';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { doc, setDoc, updateDoc, getDocs, deleteDoc, collection, query, where, orderBy, limit, serverTimestamp } from 'firebase/firestore';

let env;
before(async () => { env = await initializeTestEnvironment({ projectId: 'demo-cnsnn-defi', firestore: { rules: readFileSync('firestore.rules', 'utf8') } }); });
after(async () => { await env?.cleanup(); });
beforeEach(async () => { await env.clearFirestore(); });

const user = (uid) => env.authenticatedContext(uid).firestore();
const seed = (path, data) => env.withSecurityRulesDisabled(async (c) => { await setDoc(doc(c.firestore(), path), data); });
const today = () => new Date().toISOString().slice(0, 10);
const shift = (day, n) => new Date(Date.parse(day) + n * 86400000).toISOString().slice(0, 10);
const dayIndex = (day) => Math.floor(Date.parse(day) / 86400000);
const result = (uid, day, timeMs, over = {}) => ({ uid, username: uid === 'alice' ? 'Alice' : 'Bob', day, timeMs, hints: 0, rank: dayIndex(day) * 10000000 + timeMs, at: serverTimestamp(), ...over });

async function players() {
  await seed('users/alice', { uid: 'alice', username: 'Alice' });
  await seed('users/bob', { uid: 'bob', username: 'Bob' });
}

for (const name of ['gridResults', 'phraseResults']) {
  test(`${name}: one result per player and per day, written once`, async () => {
    await players();
    const day = today();
    const db = user('alice');
    await assertSucceeds(setDoc(doc(db, `${name}/alice_${day}`), result('alice', day, 45000, { hints: 2, avatar: 3, sign: 'gift' })));
    // Written once: no second try, no change of time.
    await assertFails(setDoc(doc(db, `${name}/alice_${day}`), result('alice', day, 30000)));
    await assertFails(updateDoc(doc(db, `${name}/alice_${day}`), { timeMs: 30000, rank: dayIndex(day) * 10000000 + 30000 }));
    // A new colour or a rename, and nothing else.
    await assertSucceeds(updateDoc(doc(db, `${name}/alice_${day}`), { avatar: 5 }));
    // Everyone signed in reads the ranking.
    const top = await getDocs(query(collection(user('bob'), name), where('rank', '>=', dayIndex(day) * 10000000), where('rank', '<', (dayIndex(day) + 1) * 10000000), orderBy('rank'), limit(25)));
    if (top.size !== 1) throw new Error('ranking');
  });

  test(`${name}: refuses other days, other players, odd times and wrong ranks`, async () => {
    await players();
    const day = today();
    const db = user('alice');
    await assertFails(setDoc(doc(db, `${name}/alice_${shift(day, -3)}`), result('alice', shift(day, -3), 45000)));
    await assertFails(setDoc(doc(db, `${name}/alice_${shift(day, 3)}`), result('alice', shift(day, 3), 45000)));
    await assertFails(setDoc(doc(db, `${name}/bob_${day}`), result('bob', day, 45000)));
    await assertFails(setDoc(doc(db, `${name}/alice_${day}`), result('alice', day, 1000)));
    await assertFails(setDoc(doc(db, `${name}/alice_${day}`), result('alice', day, 4000000)));
    await assertFails(setDoc(doc(db, `${name}/alice_${day}`), result('alice', day, 45000, { rank: 1 })));
    await assertFails(setDoc(doc(db, `${name}/alice_${day}`), result('alice', day, 45000, { username: 'Alicia' })));
    await assertFails(setDoc(doc(db, `${name}/alice_${day}`), result('alice', day, 45000, { hints: -1 })));
    await assertFails(setDoc(doc(db, `${name}/alice_${day}`), result('alice', day, 45000, { extra: true })));
    await assertFails(setDoc(doc(db, `${name}/x_${day}`), result('alice', day, 45000)));
    await seed('banned/alice', { at: 1 });
    await assertFails(setDoc(doc(db, `${name}/alice_${day}`), result('alice', day, 45000)));
  });

  test(`${name}: a missed day of the week caught up with 5 minutes more`, async () => {
    await players();
    const db = user('alice');
    const day = shift(today(), -2);
    const weekEnd = Date.parse(day) + (7 - (dayIndex(day) + 3) % 7) * 86400000 + 12 * 3600000;
    await assertFails(setDoc(doc(db, `${name}/alice_${day}`), result('alice', day, 45000)));
    if (Date.now() < weekEnd) await assertSucceeds(setDoc(doc(db, `${name}/alice_${day}`), result('alice', day, 345000)));
    else await assertFails(setDoc(doc(db, `${name}/alice_${day}`), result('alice', day, 345000)));
    // Never a day of another week.
    await assertFails(setDoc(doc(db, `${name}/alice_${shift(today(), -8)}`), result('alice', shift(today(), -8), 345000)));
  });

  test(`${name}: kept until the player leaves`, async () => {
    await players();
    const day = today();
    await assertSucceeds(setDoc(doc(user('alice'), `${name}/alice_${day}`), result('alice', day, 45000)));
    await assertFails(deleteDoc(doc(user('alice'), `${name}/alice_${day}`)));
    await assertFails(deleteDoc(doc(user('bob'), `${name}/alice_${day}`)));
  });
}
