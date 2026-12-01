// End-to-end check of the website's Mot du jour against the local emulators, in a real browser.
// Not part of `npm test` (it needs Playwright and Chromium):
//   npx firebase emulators:exec --only firestore,auth --project demo-cnsnn "node tests/web-daily.e2e.mjs [captures/]"
import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { extname } from 'node:path';
import assert from 'node:assert/strict';
import { initializeApp } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
import { chromium } from 'playwright';
import { dayKey } from '../hosting/mot-du-jour-core.mjs';

process.env.FIRESTORE_EMULATOR_HOST ??= '127.0.0.1:8080';
const shots = process.argv[2];
const db = getFirestore(initializeApp({ projectId: 'demo-cnsnn' }));
const day = dayKey();
await db.doc(`dailyPuzzles/${day}`).set({ consonants: 'PRPL', category: 'Objets', difficulty: 'Difficile' });
await db.doc(`dailyVowels/${day}`).set({ vowels: 'AEIU', letters: 4 });
await db.doc(`dailyHints/${day}`).set({ hint: 'Votre petit toit portatif, que l’on ouvre dès que les nuages menacent.' });
await db.doc(`dailyLetters/${day}_1`).set({ shown: 'PARPL' });
await db.doc(`dailySecrets/${day}`).set({ word: 'Parapluie', answer: 'PARAPLUIE', hint: 'Votre petit toit portatif, que l’on ouvre dès que les nuages menacent.', category: 'Objets', difficulty: 'Difficile' });

const root = new URL('../hosting/', import.meta.url);
const types = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.mjs': 'text/javascript', '.css': 'text/css', '.png': 'image/png', '.ttf': 'font/ttf', '.json': 'application/json' };
const server = createServer(async (req, res) => {
  const path = new URL(req.url, 'http://x').pathname;
  if (path === '/__/firebase/init.json') { res.setHeader('Content-Type', 'application/json'); return res.end(JSON.stringify({ projectId: 'demo-cnsnn', apiKey: 'demo-key', authDomain: 'localhost' })); }
  try {
    const file = path.startsWith('/fonts/') ? new URL('../../App/Resources/Fonts/' + path.slice(7), import.meta.url) : new URL('.' + (path === '/' ? '/index.html' : path), root);
    const body = await readFile(file);
    res.setHeader('Content-Type', types[extname(path)] ?? 'application/octet-stream'); res.end(body);
  } catch { res.statusCode = 404; res.end(); }
}).listen(5055);

const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 390, height: 844 }, deviceScaleFactor: shots ? 2 : 1 });
// The Firebase SDK the page loads from gstatic, served from node_modules (same CDN build files).
await page.route('https://www.gstatic.com/firebasejs/**', async (route) => {
  const name = new URL(route.request().url()).pathname.split('/').pop();
  // Each file imports firebase-app.js at its own version: one URL for all, so there is one Firebase app.
  const body = (await readFile(new URL(`../node_modules/firebase/${name}`, import.meta.url), 'utf8')).replace(/firebasejs\/[0-9.]+\//g, 'firebasejs/11.0.2/');
  route.fulfill({ contentType: 'text/javascript', body });
});
page.on('console', (m) => console.log('console:', m.type(), m.text()));
page.on('pageerror', (e) => console.log('pageerror:', e.message));
const shot = async (name) => { if (shots) await page.screenshot({ path: `${shots}/${name}.png`, fullPage: false }); };
try {
  await page.goto('http://localhost:5055/mot-du-jour.html?emulateurs');
  await page.waitForTimeout(600);
  await shot('1-accueil');
  await page.click('#start');
  await page.waitForSelector('#play:not([hidden])');
  assert.equal(await page.textContent('#board'), 'PRPL');
  await page.waitForTimeout(2200);
  await shot('2-partie');
  // A wrong word, typed on the page's keyboard: refused by the rules.
  for (const c of 'PAPILLON') await page.click(`#keyboard button:text-is("${c}")`);
  await page.click('#keyboard button:text-is("Valider")');
  await page.waitForFunction(() => document.getElementById('status').textContent.includes('pas ça'));
  // Hints: vowels (gold keys), then the sentence, then one placed vowel.
  await page.click('#hint'); await page.waitForSelector('.key.vowel');
  await page.waitForTimeout(1100);
  await page.click('#hint'); await page.waitForSelector('#sentence:not([hidden])');
  await page.click('#hint'); await page.waitForFunction(() => document.getElementById('board').textContent === 'PARPL');
  await page.waitForTimeout(1100);
  await shot('3-indices');
  // The right word, typed on the computer's keyboard, accents ignored.
  await page.keyboard.type('parapluie');
  await page.keyboard.press('Enter');
  await page.waitForSelector('#done:not([hidden])', { timeout: 10000 });
  assert.equal(await page.textContent('#word'), 'PARAPLUIE');
  assert.match(await page.textContent('#summary'), /1 erreur/);
  await page.waitForTimeout(900);
  await shot('4-trouve');
  // Reloading shows the finished game, not a new one.
  await page.reload(); await page.click('#start');
  await page.waitForSelector('#done:not([hidden])');
  const sessions = await db.collection('dailySessions').get();
  assert.equal(sessions.size, 1);
  assert.equal(sessions.docs[0].get('web'), true);
  assert.equal((await db.collection('users').get()).size, 0);
  assert.equal((await db.collection('dailyResults').get()).size, 0);
  console.log('OK : mot du jour du site joué de bout en bout.');
} finally { await browser.close(); server.close(); }
