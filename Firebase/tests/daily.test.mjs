import { test } from 'node:test';
import assert from 'node:assert/strict';
import { generateKeyPairSync } from 'node:crypto';
import { normalize, consonants, vowels, placedVowels, difficultyOf, schedule, encrypt, decrypt, validate, parseList, combine, singleWord, limitFootball, parseChanges, applyChanges, parseTrap, trapDocs, uidBucket, variantOf } from '../tools/daily.mjs';

const list = parseList([
 'F\tGénéral\tBonbon\tUne douceur sucrée.', 'F\tAnimaux\tŒuf\tUn indice assez long.',
 'M\tObjets\tÉventail\tOn l’agite pour se rafraîchir.', 'D\tCinéma\tÉvasion\tUne évasion célèbre.',
].join('\n'));

test('normalization matches the app', () => {
 assert.equal(normalize('Bienvenue chez les Ch’tis'), 'BIENVENUECHEZLESCHTIS');
 assert.equal(normalize('Cœur de lion'), 'COEURDELION');
 assert.equal(consonants('Pyjama'), 'PJM');
});
test('difficulty follows the weekday', () => {
 assert.equal(difficultyOf('2026-10-12'), 'Facile');   // Monday
 assert.equal(difficultyOf('2026-10-14'), 'Moyen');    // Wednesday
 assert.equal(difficultyOf('2026-10-18'), 'Difficile'); // Sunday
});
test('schedule gives each day a word of its difficulty', () => {
 const days = schedule(list, '2026-10-14', 28);
 assert.equal(days.length, 28);
 for (const d of days) assert.equal(d.difficulty, difficultyOf(d.day));
 assert.deepEqual(schedule(list, '2026-10-14', 28), days);
});
test('the list round-trips through encryption and rejects duplicates', () => {
 const { publicKey, privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
 const box = encrypt(list, publicKey.export({ type: 'spki', format: 'pem' }));
 assert.ok(!JSON.stringify(box).includes('Bonbon'));
 assert.deepEqual(decrypt(box, privateKey.export({ type: 'pkcs8', format: 'pem' })), list);
 assert.throws(() => validate([...list, { ...list[0], word: 'BONBON' }]));
});
test('played words come back last, the longest ago first', () => {
 const easy = parseList(['Bonbon','Carotte','Domino','Fenêtre','Girafe','Hibou','Jardin'].map((w) => `F\tGénéral\t${w}\tUn indice simple.`).concat(['M\tObjets\tÉventail\tOn l’agite.', 'D\tCinéma\tÉvasion\tUne évasion.']).join('\n'));
 // 2026-10-19 and 2026-10-20 are Monday and Tuesday: easy days.
 const first = schedule(easy, '2026-10-19', 2);
 const played = new Map([[normalize(first[0].word), '2026-10-12'], [normalize(first[1].word), '2026-10-05']]);
 const next = schedule(easy, '2026-10-19', 30, played).filter((d) => d.difficulty === 'Facile');
 const words = next.map((d) => normalize(d.word));
 assert.ok(!words.slice(0, 5).some((w) => played.has(w)));
 assert.equal(words[5], normalize(first[1].word));
 assert.equal(words[6], normalize(first[0].word));
});
test('lists combine without duplicates', () => {
 const { words, skipped } = combine([list, [{ ...list[0], word: 'BONBON' }, { word: 'Nouveau', hint: 'Un mot de plus.', category: 'Général', difficulty: 'Facile' }]]);
 assert.equal(words.length, list.length + 1);
 assert.equal(skipped, 1);
});

test('the Mot du jour is a single word', () => {
  assert.equal(singleWord({ word: 'Papillon' }), true);
  assert.equal(singleWord({ word: 'Arc-en-ciel' }), true);
  assert.equal(singleWord({ word: 'Coup de pied' }), false);
  assert.throws(() => parseList('F\tGénéral\tCoup de pied\tUn geste au football.'), /un seul mot/);
});

test('the Mot du jour has no football word', () => {
  const make = (category, n) => Array.from({ length: n }, (_, i) => ({ word: `${category}${i}`, hint: 'Un indice.', category, difficulty: 'Difficile' }));
  const kept = limitFootball([...make('Football', 30), ...make('Général', 45)]);
  assert.equal(kept.filter((w) => w.category === 'Football').length, 0);
  assert.equal(kept.filter((w) => w.category === 'Général').length, 45);
});
test('a too hard word is replaced on its day and never comes back', () => {
 const changes = parseChanges({ days: [{ day: '2026-10-18', word: 'Hérisson', hint: 'Un petit animal piquant.', category: 'Animaux', difficulty: 'Difficile' }], drop: ['Évasion'] });
 const { words, days } = applyChanges(list, schedule(list, '2026-10-14', 7), changes);
 assert.ok(!words.some((w) => normalize(w.word) === 'EVASION'));
 assert.equal(days.find((d) => d.day === '2026-10-18').word, 'Hérisson');
 assert.equal(days.length, 7);
 assert.throws(() => parseChanges({ days: [{ day: '2026-10-18', word: 'Hérisson', hint: 'Un petit animal piquant.', category: 'Animaux', difficulty: 'Facile' }] }));
 assert.throws(() => parseChanges({ days: [{ day: '2026-10-18', word: 'Cerf volant', hint: 'Il vole au bout d’un fil.', category: 'Objets', difficulty: 'Difficile' }] }));
});

test('vowels for the first hint: each once, alphabetical, same as WordEngine.vowels', () => {
  assert.equal(vowels('Amour'), 'AOU');
  assert.equal(vowels('Éléphant'), 'AE');
  assert.equal(vowels('œuf'), 'EOU');
  assert.equal(vowels('Penalty'), 'AEY');
  assert.equal(vowels('Rythme'), 'EY');
});

test('placed vowels: one by one in order, the last one is the word (same as WordEngine.placedVowels)', () => {
  assert.deepEqual(placedVowels('Œuvre'), { letters: 4, steps: ['OVR', 'OEVR', 'OEUVR'] });
  assert.deepEqual(placedVowels('Éléphant'), { letters: 3, steps: ['ELPHNT', 'ELEPHNT'] });
  assert.deepEqual(placedVowels('Bus'), { letters: 1, steps: [] });
});

// Trap day (1.7.1): same consonants, one word per account.
const trapInput = { day: '2026-12-23', category: 'Objets', assign: { Lyn0000000000000000000000001: 2 },
  variants: [{ word: 'Bâton', hint: 'On le tient pour marcher.' }, { word: 'Bouton', hint: 'On le recoud.' }, { word: 'Béton', hint: 'Gris et dur.' }] };
test('trap day: same consonants, docs per variant, variant 0 where old apps read', () => {
  const trap = parseTrap(trapInput);
  const docs = trapDocs(trap);
  assert.equal(docs['dailyPuzzles/2026-12-23'].consonants, 'BTN');
  assert.equal(docs['dailyPuzzles/2026-12-23'].variants, 3);
  assert.equal(docs['dailyPuzzles/2026-12-23'].difficulty, difficultyOf('2026-12-23'));
  assert.equal(docs['dailySecrets/2026-12-23'].answer, 'BATON');
  assert.deepEqual(docs['dailySecrets/2026-12-23'].answers, ['BATON', 'BOUTON', 'BETON']);
  assert.equal(docs['dailyHints/2026-12-23'].hint, 'On le tient pour marcher.');
  assert.deepEqual(docs['dailyVowels/2026-12-23'].variants.map((v) => v.letters), [2, 3, 2]);
  assert.deepEqual(docs['dailyLetters/2026-12-23_2'], { shown: '', variants: ['', 'BOUTN', ''] });
  assert.throws(() => parseTrap({ ...trapInput, variants: [...trapInput.variants, { word: 'Mouton', hint: 'Il fait bêê.' }].slice(1) }), /mêmes consonnes|2 ou 3/);
  assert.throws(() => parseTrap({ ...trapInput, variants: [{ word: 'Bâton', hint: 'On le tient pour marcher.' }, { word: 'Mur', hint: 'On le construit.' }] }), /mêmes consonnes/);
  assert.throws(() => parseTrap({ ...trapInput, assign: { Lyn0000000000000000000000001: 3 } }), /Attribution/);
});
test('trap day: variant from assign, else the uid last character (same as the rules and the apps)', () => {
  const trap = parseTrap(trapInput);
  assert.equal(variantOf(trap, 'Lyn0000000000000000000000001'), 2);
  assert.deepEqual(['x0', 'xK', 'xL', 'xZ', 'xa', 'xf', 'xg', 'xz'].map(uidBucket), [0, 0, 1, 1, 1, 1, 2, 2]);
  assert.equal(variantOf(trap, 'abcg'), 2);
  assert.equal(variantOf({ ...trap, entries: trap.entries.slice(0, 2) }, 'abcg'), 0);
});
