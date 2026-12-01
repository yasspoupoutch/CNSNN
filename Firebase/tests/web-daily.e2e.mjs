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
    res.setHeader('Content-Type', types[extname(path === '/' ? '/index.html' : path)] ?? 'application/octet-stream'); res.end(body);
  } catch { res.statusCode = 404; res.end(); }
}).listen(5055);

const browser = await chromium.launch();
async function open(viewport) {
  const page = await browser.newPage({ viewport, deviceScaleFactor: shots ? 2 : 1 });
  // The Firebase SDK the page loads from gstatic, served from node_modules (same CDN build files).
  await page.route('https://www.gstatic.com/firebasejs/**', async (route) => {
    const name = new URL(route.request().url()).pathname.split('/').pop();
    // Each file imports firebase-app.js at its own version: one URL for all, so there is one Firebase app.
    const body = (await readFile(new URL(`../node_modules/firebase/${name}`, import.meta.url), 'utf8')).replace(/firebasejs\/[0-9.]+\//g, 'firebasejs/11.0.2/');
    route.fulfill({ contentType: 'text/javascript', body });
  });
  page.on('pageerror', (e) => console.log('pageerror:', e.message));
  page.on('console', (m) => { if (m.type() === 'error') console.log('console:', m.text()); });
  await page.goto('http://localhost:5055/?emulateurs');
  await page.waitForTimeout(800);
  return page;
}
const shot = async (page, name, fullPage = false) => { if (shots) await page.screenshot({ path: `${shots}/${name}.png`, fullPage }); };
try {
  // ---- Phone: the app's home screen, then the app's game screen.
  const phone = await open({ width: 390, height: 844 });
  await shot(phone, 'tel-1-accueil');
  assert.equal(await phone.isVisible('.desk'), false);
  await phone.click('[data-mode="Sprint"]');
  await phone.waitForSelector('#sheet:not([hidden])');
  await shot(phone, 'tel-2-mode-dans-appli');
  await phone.click('#sheetClose');
  await phone.click('#todayPlay');
  await phone.waitForSelector('#play:not([hidden])');
  assert.equal(await phone.textContent('#board'), 'PRPL');
  await phone.waitForTimeout(2200);
  await shot(phone, 'tel-3-partie');
  // A wrong word, typed on the page's keyboard: refused by the rules.
  for (const c of 'PAPILLON') await phone.click(`#keyboard button:text-is("${c}")`);
  await phone.click('#keyboard button:text-is("Valider")');
  await phone.waitForFunction(() => document.getElementById('status').textContent.includes('pas ça'));
  // Hints: vowels (gold keys), then the sentence, then one placed vowel.
  await phone.click('#hint'); await phone.waitForSelector('.key.vowel');
  await phone.waitForTimeout(1100);
  await phone.click('#hint'); await phone.waitForSelector('#sentence:not([hidden])');
  await phone.click('#hint'); await phone.waitForFunction(() => document.getElementById('board').textContent === 'PARPL');
  await phone.waitForTimeout(1100);
  await shot(phone, 'tel-4-indices');
  for (const c of 'PARAPLUIE') await phone.click(`#keyboard button:text-is("${c}")`);
  await phone.click('#keyboard button:text-is("Valider")');
  await phone.waitForSelector('#done:not([hidden])', { timeout: 10000 });
  assert.equal(await phone.textContent('#word'), 'PARAPLUIE');
  assert.match(await phone.textContent('#summary'), /1 erreur/);
  await phone.waitForTimeout(900);
  await shot(phone, 'tel-5-trouve');
  await phone.click('#close');
  assert.equal(await phone.textContent('#todayWord'), 'PARAPLUIE');
  await shot(phone, 'tel-6-accueil-apres');
  // Reloading shows the finished game on the home card, without a new session.
  await phone.reload(); await phone.waitForFunction(() => document.getElementById('todayWord').textContent === 'PARAPLUIE');

  // ---- Computer: the website, the game in its hero, typed on the computer's keyboard.
  const desk = await open({ width: 1440, height: 900 });
  assert.equal(await desk.isVisible('.app'), false);
  await shot(desk, 'ordi-1-site', true);
  await desk.click('#start');
  await desk.waitForSelector('#play:not([hidden])');
  await desk.waitForTimeout(2200);
  await desk.click('#hint'); await desk.waitForFunction(() => document.getElementById('status').textContent.includes('Voyelles'));
  await shot(desk, 'ordi-2-partie');
  await desk.fill('#answer', 'parapluie'); await desk.keyboard.press('Enter');
  await desk.waitForSelector('#done:not([hidden])', { timeout: 10000 });
  assert.match(await desk.textContent('#summary'), /sans faute/);
  await desk.waitForTimeout(900);
  await shot(desk, 'ordi-3-trouve');

  const sessions = await db.collection('dailySessions').get();
  assert.equal(sessions.size, 2);
  for (const s of sessions.docs) assert.equal(s.get('web'), true);
  assert.equal((await db.collection('users').get()).size, 0);
  assert.equal((await db.collection('dailyResults').get()).size, 0);
  console.log('OK : mot du jour du site joué de bout en bout, sur téléphone et sur ordinateur.');
} finally { await browser.close(); server.close(); }
