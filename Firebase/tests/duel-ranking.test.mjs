import { readFileSync } from 'node:fs';
import { before, after, beforeEach, test } from 'node:test';
import assert from 'node:assert/strict';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import * as fs from 'firebase/firestore';
import { deleteAccountData } from '../hosting/account.mjs';

// The duels of one minute, the emotes, the rematch and the Éclairs (Core/LiveDuel.swift, Core/DuelRanking.swift).

const { doc, setDoc, updateDoc, getDoc, getDocs, deleteDoc, collection, query, orderBy, limit, serverTimestamp, Timestamp, writeBatch } = fs;
let env;
before(async () => { env = await initializeTestEnvironment({ projectId: 'demo-cnsnn-duel-ranking', firestore: { rules: readFileSync('firestore.rules', 'utf8') } }); });
after(async () => { await env?.cleanup(); });
beforeEach(async () => { await env.clearFirestore(); });

const user = (uid) => env.authenticatedContext(uid).firestore();
const seed = (path, data) => env.withSecurityRulesDisabled(async (c) => { await setDoc(doc(c.firestore(), path), data); });
const patch = (path, data) => env.withSecurityRulesDisabled(async (c) => { await updateDoc(doc(c.firestore(), path), data); });
const read = async (path) => { let d; await env.withSecurityRulesDisabled(async (c) => { d = (await getDoc(doc(c.firestore(), path))).data(); }); return d; };
const five = ['CLAFOUTIS', 'GIRAFE', 'PARAPLUIE', 'MARSEILLE', 'TITANIC'];
const forty = Array.from({ length: 40 }, (_, i) => `extra-${1000 + i}`);
const ago = (ms) => Timestamp.fromMillis(Date.now() - ms);
const today = () => new Date().toISOString().slice(0, 10);

async function players() {
  await seed('users/alice', { uid: 'alice', username: 'Alice' });
  await seed('users/bob', { uid: 'bob', username: 'Bob' });
  await seed('users/carol', { uid: 'carol', username: 'Carol' });
}
const base = { from: 'alice', fromName: 'Alice', to: 'bob', toName: 'Bob' };
const chrono = (over = {}) => ({ ...base, code: 'ABC234', mode: 'chrono', cardIds: forty, createdAt: ago(60000), readyAt: ago(35000), ...over });
// A finished duel of 5 words: Alice in 40 s, Bob in 60 s.
const won = (over = {}) => ({ ...base, code: 'ABC234', cardIds: five, createdAt: ago(130000), readyAt: ago(125000), fromBolts: 0, toBolts: 0,
  fromDone: 5, fromSkips: 0, fromFinishedAt: ago(80000), toDone: 5, toSkips: 0, toFinishedAt: ago(60000), ...over });

test('a duel of one minute has its own invite key, which older versions do not open', async () => {
  await players();
  await seed('duelRanking/alice', { username: 'Alice', bolts: 12 });
  const a = user('alice'), b = user('bob');
  const create = (over = {}, key = 'chrono', code = 'ABC234') => {
    const batch = writeBatch(a);
    batch.set(doc(a, 'duels/d1'), { from: 'alice', fromName: 'Alice', to: '', toName: '', code, mode: 'chrono', fromBolts: 12, cardIds: forty, createdAt: serverTimestamp(), ...over });
    batch.set(doc(a, `challengeInvites/${code}`), { [key]: 'd1', from: 'alice', createdAt: serverTimestamp() });
    return batch.commit();
  };
  await assertFails(create({}, 'duel'));
  await assertFails(create({ cardIds: five }));
  await assertFails(create({ cardIds: [...forty.slice(1), forty[1]] }));
  await assertFails(create({ mode: 'autre' }));
  await assertFails(create({ fromBolts: 200 }));
  await assertSucceeds(create());
  await assertFails(updateDoc(doc(b, 'duels/d1'), { to: 'bob', toName: 'Bob', readyAt: serverTimestamp(), toBolts: 3 }));
  await assertSucceeds(updateDoc(doc(b, 'duels/d1'), { to: 'bob', toName: 'Bob', readyAt: serverTimestamp(), toBolts: 0 }));
});

test('one minute: totals go up at a human pace, the finish waits for the end', async () => {
  await players();
  await seed('duels/d1', chrono());
  const a = user('alice'), b = user('bob');
  const move = (side, done, skips, errors, last = false) => ({ [`${side}Done`]: done, [`${side}Skips`]: skips, [`${side}Errors`]: errors, ...(last ? { [`${side}FinishedAt`]: serverTimestamp() } : {}) });
  await assertSucceeds(updateDoc(doc(a, 'duels/d1'), move('from', 3, 1, 2)));
  await assertFails(updateDoc(doc(a, 'duels/d1'), move('from', 2, 1, 2)));
  await assertFails(updateDoc(doc(a, 'duels/d1'), move('from', 4, 1, 1)));
  await assertFails(updateDoc(doc(a, 'duels/d1'), move('from', 4, 5, 2)));
  await assertFails(updateDoc(doc(a, 'duels/d1'), move('to', 4, 0, 0)));
  // 30 s played: 22 words found is too many, 18 is possible.
  await assertFails(updateDoc(doc(a, 'duels/d1'), move('from', 23, 1, 2)));
  await assertSucceeds(updateDoc(doc(a, 'duels/d1'), move('from', 19, 1, 2)));
  await assertFails(updateDoc(doc(a, 'duels/d1'), move('from', 19, 1, 2, true)));
  await patch('duels/d1', { readyAt: ago(66000) });
  await assertSucceeds(updateDoc(doc(a, 'duels/d1'), move('from', 19, 1, 2, true)));
  await assertFails(updateDoc(doc(a, 'duels/d1'), move('from', 20, 1, 2)));
  await patch('duels/d1', { readyAt: ago(70000) });
  await assertFails(updateDoc(doc(b, 'duels/d1'), move('to', 5, 0, 0)));
});

test('emotes: one side, one at a time, never too fast', async () => {
  await players();
  await seed('duels/d1', chrono());
  const a = user('alice');
  const emote = (id, side = 'from', at = serverTimestamp()) => ({ [`${side}Emote`]: id, [`${side}EmoteAt`]: at });
  await assertFails(updateDoc(doc(a, 'duels/d1'), emote('Un texte libre')));
  await assertFails(updateDoc(doc(a, 'duels/d1'), emote('langue', 'to')));
  await assertFails(updateDoc(doc(a, 'duels/d1'), emote('langue', 'from', ago(0))));
  await assertFails(updateDoc(doc(user('carol'), 'duels/d1'), emote('langue')));
  await assertSucceeds(updateDoc(doc(a, 'duels/d1'), emote('langue')));
  await assertFails(updateDoc(doc(a, 'duels/d1'), emote('dur')));
  await patch('duels/d1', { fromEmoteAt: ago(5000) });
  await assertSucceeds(updateDoc(doc(a, 'duels/d1'), emote('dur')));
  // Still possible on the result, not much later.
  await patch('duels/d1', { fromFinishedAt: ago(5000), fromEmoteAt: ago(5000) });
  await assertSucceeds(updateDoc(doc(a, 'duels/d1'), emote('facile')));
  await patch('duels/d1', { readyAt: ago(21 * 60000), fromEmoteAt: ago(20 * 60000) });
  await assertFails(updateDoc(doc(a, 'duels/d1'), emote('facile')));
});

const rematch = (db, uid, over = {}, id = 'd2') => {
  const mine = uid === 'alice';
  const batch = writeBatch(db);
  batch.set(doc(db, `duels/${id}`), { from: uid, fromName: mine ? 'Alice' : 'Bob', to: mine ? 'bob' : 'alice', toName: mine ? 'Bob' : 'Alice', rematch: 'd1',
    fromBolts: 0, cardIds: five, createdAt: serverTimestamp(), ...over });
  batch.update(doc(db, 'duels/d1'), { again: id });
  return batch.commit();
};

test('a rematch joins the same two players and starts once accepted', async () => {
  await players();
  await seed('duels/d1', won());
  const a = user('alice'), b = user('bob'), c = user('carol');
  await assertFails(rematch(a, 'alice', { to: 'carol', toName: 'Carol' }));
  await assertFails(rematch(a, 'alice', { readyAt: serverTimestamp() }));
  await assertFails(rematch(c, 'alice'));
  await assertFails(setDoc(doc(a, 'duels/d9'), { ...base, rematch: 'd1', cardIds: five, createdAt: serverTimestamp() }));
  await assertSucceeds(rematch(b, 'bob', { mode: 'chrono', cardIds: forty }));
  // Asked once: the other one accepts it instead of asking too.
  await assertFails(rematch(a, 'alice', {}, 'd3'));
  await assertFails(updateDoc(doc(b, 'duels/d2'), { readyAt: serverTimestamp() }));
  await assertSucceeds(updateDoc(doc(a, 'duels/d2'), { readyAt: serverTimestamp(), toBolts: 0 }));
  await assertFails(deleteDoc(doc(b, 'duels/d2')));
});

test('a rematch nobody accepted can be withdrawn, then asked again', async () => {
  await players();
  await seed('duels/d1', won());
  const a = user('alice'), b = user('bob');
  await assertSucceeds(rematch(a, 'alice'));
  await patch('duels/d2', { createdAt: ago(50000) });
  await assertFails(updateDoc(doc(b, 'duels/d2'), { readyAt: serverTimestamp() }));
  await assertFails(deleteDoc(doc(b, 'duels/d2')));
  await assertSucceeds(deleteDoc(doc(a, 'duels/d2')));
  await assertSucceeds(rematch(b, 'bob', {}, 'd3'));
});

test('a revenge over 48 h: the opponent of a duel, friend or not, once per duel', async () => {
  await players();
  await seed('duels/d1', won());
  const revenge = (db, uid, over = {}, id = 'c1') => {
    const mine = uid === 'alice';
    const batch = writeBatch(db);
    batch.set(doc(db, `challenges/${id}`), { from: uid, fromName: mine ? 'Alice' : 'Bob', to: mine ? 'bob' : 'alice', toName: mine ? 'Bob' : 'Alice', duel: 'd1',
      cardIds: five, createdAt: serverTimestamp(), fromStartedAt: serverTimestamp(), ...over });
    batch.update(doc(db, 'duels/d1'), { [`${mine ? 'from' : 'to'}Defi`]: id });
    return batch.commit();
  };
  await assertFails(revenge(user('alice'), 'alice', { to: 'carol', toName: 'Carol' }));
  await assertFails(revenge(user('carol'), 'alice'));
  await assertSucceeds(revenge(user('alice'), 'alice'));
  await assertFails(revenge(user('alice'), 'alice', {}, 'c2'));
  await assertSucceeds(revenge(user('bob'), 'bob', {}, 'c3'));
  // The opponent plays it like any challenge.
  await assertSucceeds(updateDoc(doc(user('bob'), 'challenges/c1'), { toStartedAt: serverTimestamp() }));
});

const line = (over = {}) => ({ username: 'Alice', bolts: 3, best: 3, wins: 1, losses: 0, day: today(), today: { bob: 1 }, last: 'd1', at: serverTimestamp(), ...over });
function count(db, uid, rating, side = uid === 'alice' ? 'from' : 'to', mark = true) {
  const batch = writeBatch(db);
  batch.set(doc(db, `duelRanking/${uid}`), rating);
  if (mark) batch.update(doc(db, `duels/${rating.last}`), { [`${side}Counted`]: true });
  return batch.commit();
}

test('Éclairs: a proven win, once, and nothing invented', async () => {
  await players();
  await seed('duels/d1', won());
  const a = user('alice'), b = user('bob');
  await assertFails(setDoc(doc(a, 'duelRanking/alice'), line()));
  await assertFails(count(a, 'alice', line(), 'from', false));
  await assertFails(count(a, 'alice', line({ bolts: 4, best: 4 })));
  await assertFails(count(a, 'alice', line({ best: 50 })));
  await assertFails(count(a, 'alice', line({ wins: 2 })));
  await assertFails(count(a, 'alice', line({ username: 'Alicia' })));
  await assertFails(count(a, 'alice', line({ day: '2026-01-01' })));
  await assertFails(count(a, 'alice', line({ today: {} })));
  await assertFails(count(user('carol'), 'carol', line({ username: 'Carol', today: { alice: 1 } }), 'from'));
  // Bob lost: he cannot claim the win, but his defeat counts (never below 0).
  await assertFails(count(b, 'bob', line({ username: 'Bob', today: { alice: 1 } })));
  await assertFails(count(b, 'bob', line({ username: 'Bob', bolts: -1, best: 0, wins: 0, losses: 1, today: { alice: 1 } })));
  await assertSucceeds(count(b, 'bob', line({ username: 'Bob', bolts: 0, best: 0, wins: 0, losses: 1, today: { alice: 1 } })));
  await assertSucceeds(count(a, 'alice', line({ avatar: 2 })));
  await assertFails(count(a, 'alice', line({ bolts: 6, best: 6, wins: 2, today: { bob: 2 } })));
  assert.equal((await getDocs(query(collection(b, 'duelRanking'), orderBy('bolts', 'desc'), limit(50)))).docs[0].id, 'alice');
  await assertFails(updateDoc(doc(a, 'duelRanking/alice'), { bolts: 100 }));
  await assertFails(updateDoc(doc(a, 'duelRanking/alice'), { username: 'Bob' }));
  await patch('users/alice', { username: 'Alicia' });
  await assertSucceeds(updateDoc(doc(a, 'duelRanking/alice'), { username: 'Alicia', avatar: 3 }));
});

test('Éclairs: one more against a stronger player, three duels a day against the same one', async () => {
  await players();
  const a = user('alice');
  await seed('duelRanking/alice', { username: 'Alice', bolts: 9, best: 20, wins: 3, losses: 4, day: today(), today: { bob: 2 }, last: 'x', at: ago(1000) });
  await seed('duels/d1', won({ fromBolts: 9, toBolts: 30 }));
  await assertFails(count(a, 'alice', line({ bolts: 12, best: 20, wins: 4, losses: 4, today: { bob: 3 } })));
  await assertSucceeds(count(a, 'alice', line({ bolts: 13, best: 20, wins: 4, losses: 4, today: { bob: 3 } })));
  await seed('duels/d2', won());
  await assertFails(count(a, 'alice', line({ bolts: 16, best: 20, wins: 5, losses: 4, today: { bob: 4 }, last: 'd2' })));
  await assertFails(count(a, 'alice', line({ bolts: 16, best: 20, wins: 5, losses: 4, today: { bob: 1 }, last: 'd2' })));
  // The duel can still be marked, so the app stops asking.
  await assertSucceeds(updateDoc(doc(a, 'duels/d2'), { fromCounted: true }));
  // Another day: the count starts again.
  await patch('duelRanking/alice', { day: '2026-01-01' });
  await seed('duels/d3', won());
  await assertSucceeds(count(a, 'alice', line({ bolts: 16, best: 20, wins: 5, losses: 4, today: { bob: 1 }, last: 'd3' })));
});

test('Éclairs: who won, in every case', async () => {
  await players();
  const a = user('alice');
  const wins = async (duel) => { await env.clearFirestore(); await players(); await seed('duels/d1', duel); return count(a, 'alice', line()); };
  const none = { toDone: 3, toSkips: 0 };
  const open = won(); delete open.toFinishedAt;
  await assertFails(wins(won({ fromSkips: 1, toFinishedAt: ago(61000) })));
  await assertSucceeds(wins(won({ fromSkips: 1, toFinishedAt: ago(59000) })));
  await assertSucceeds(wins({ ...open, ...none }));
  // Bob is still on his words and can still do better: Alice passed two words.
  await assertFails(wins({ ...open, ...none, fromSkips: 2, fromFinishedAt: ago(10000) }));
  await assertSucceeds(wins({ ...open, fromDone: 1, toQuit: true }));
  await assertFails(wins(won({ fromQuit: true })));
  // One minute.
  await assertFails(wins(chrono({ fromDone: 9, fromSkips: 0, toDone: 8, toSkips: 0 })));
  await assertSucceeds(wins(chrono({ readyAt: ago(70000), fromDone: 9, fromSkips: 0, toDone: 8, toSkips: 0 })));
  await assertFails(wins(chrono({ readyAt: ago(70000), fromDone: 9, fromSkips: 3, toDone: 8, toSkips: 0 })));
  await assertFails(wins(chrono({ readyAt: ago(70000), fromDone: 9, fromSkips: 1, toDone: 8, toSkips: 0 })));
  await assertSucceeds(wins(chrono({ readyAt: ago(70000), fromDone: 9, fromSkips: 1, toDone: 8, toSkips: 0, toErrors: 1 })));
});

test('the waiting line carries the true Éclairs', async () => {
  await players();
  await seed('duelRanking/bob', { username: 'Bob', bolts: 30 });
  const a = user('alice'), b = user('bob');
  const place = (over = {}) => ({ name: 'Bob', at: serverTimestamp(), duel: '', ...over });
  await assertFails(setDoc(doc(b, 'duelQueue/bob'), place({ bolts: 3 })));
  await assertSucceeds(setDoc(doc(b, 'duelQueue/bob'), place()));
  await assertSucceeds(setDoc(doc(b, 'duelQueue/bob'), place({ bolts: 30 })));
  const take = (over = {}) => {
    const batch = writeBatch(a);
    batch.set(doc(a, 'duels/r1'), { ...base, random: true, fromBolts: 0, toBolts: 30, cardIds: five, createdAt: serverTimestamp(), readyAt: serverTimestamp(), ...over });
    batch.update(doc(a, 'duelQueue/bob'), { duel: 'r1' });
    return batch.commit();
  };
  await assertFails(take({ toBolts: 300 }));
  await assertFails(take({ mode: 'chrono', cardIds: forty }));
  await assertSucceeds(take());
});

test('web deletion removes the ranking line', async () => {
  await players();
  await seed('duelRanking/alice', { username: 'Alice', bolts: 3 });
  await assertFails(deleteDoc(doc(user('alice'), 'duelRanking/alice')));
  await deleteAccountData(user('alice'), 'alice', fs);
  assert.equal(await read('duelRanking/alice'), undefined);
});
