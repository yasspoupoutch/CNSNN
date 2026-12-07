// The pseudo filter is written four times (iPhone, Android, rules, tools): the lists must stay equal.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { anywhere, whole, isAllowed, needsReview } from '../tools/name-filter.mjs';
import { parseList, recentMondays, replacementName } from '../tools/pseudos.mjs';

const root = new URL('../../', import.meta.url);
const read = (p) => readFile(new URL(p, root), 'utf8');
const strings = (block) => [...block.matchAll(/"([^"]+)"/g)].map((m) => m[1]);
const sorted = (l) => [...l].sort();

test('iPhone, Android, rules and tools share the same lists', async () => {
  const swift = await read('Core/NameFilter.swift');
  const kotlin = await read('Android/core/src/main/kotlin/com/poupoutch/cnsnn/core/NameFilter.kt');
  const rules = await read('Firebase/firestore.rules');
  assert.deepEqual(sorted(strings(swift.match(/anywhere = \[([\s\S]*?)\]/)[1])), sorted(anywhere));
  assert.deepEqual(sorted(strings(swift.match(/whole = \[([\s\S]*?)\]/)[1])), sorted(whole));
  assert.deepEqual(sorted(strings(kotlin.match(/anywhere = listOf\(([\s\S]*?)\)/)[1])), sorted(anywhere));
  assert.deepEqual(sorted(strings(kotlin.match(/whole = setOf\(([\s\S]*?)\)/)[1])), sorted(whole));
  // Rules have no accent folding: "b[aâ]tard" is "batard".
  const alts = (re) => rules.match(re)[1].split('|').map((w) => w.replace(/\[(.)[^\]]*\]/g, '$1'));
  assert.deepEqual(sorted(alts(/matches\('\.\*\(([^)]*)\)\.\*'\)/)), sorted(anywhere));
  assert.deepEqual(sorted(alts(/!k\.matches\('\(([^)]*)\)'\)/)), sorted(whole));
});

test('offensive pseudos are refused, ordinary ones pass', () => {
  for (const n of ['ta gueule', 'TA GUEULE', 't@ gueul3', 'Ta mère', 'Débile', 'tg', 'Connard', 'S4lope', 'FDP']) assert.equal(isAllowed(n), false, n);
  for (const n of ['Monique', 'Computer', 'Nazim', 'Gueuleton', 'Culture', 'Tamara', 'Raton laveur', 'Constantin', 'Yasin']) assert.equal(isAllowed(n), true, n);
  assert.equal(needsReview('ta gueule'), true);
  assert.equal(needsReview('Poupoutch'), false);
});

test('rename helpers', () => {
  assert.deepEqual(parseList('# rien\nAbC123xyz\n\n  def456 # Yasin\n'), ['AbC123xyz', 'def456']);
  assert.throws(() => parseList('abc'));
  assert.deepEqual(recentMondays(Date.parse('2026-12-03T15:00:00Z')), ['2026-11-09', '2026-11-16', '2026-11-23', '2026-11-30', '2026-12-07']);
  for (let i = 0; i < 50; i++) { const n = replacementName(); assert.match(n, /^PseudoAChanger\d{4,5}$/); assert.ok(isAllowed(n) && n.length <= 20); }
});
