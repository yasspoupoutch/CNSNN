// End-to-end check of the home page (Mot du jour Web + Classique trial) in a real browser, computer and phone.
// No Firebase needed. Not part of `npm test` (it needs Playwright and Chromium):
//   node tests/site.e2e.mjs [captures/]
import { createServer } from 'node:http';
import { readFile, mkdir } from 'node:fs/promises';
import { extname } from 'node:path';
import { webcrypto as crypto } from 'node:crypto';
import assert from 'node:assert/strict';
import { chromium } from 'playwright';
import { START, WORDS } from '../hosting/mots-web.js';

const shots = process.argv[2];
if (shots) await mkdir(shots, { recursive: true });
const root = new URL('../hosting/', import.meta.url);
// Same Content-Security-Policy as tools/hosting.mjs puts on the home page, so a blocked script or style fails here too.
const csp = (await readFile(new URL('../tools/hosting.mjs', import.meta.url), 'utf8')).match(/'Content-Security-Policy': "([^"]+)"/)[1];
const types = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.mjs': 'text/javascript', '.css': 'text/css', '.png': 'image/png', '.jpg': 'image/jpeg', '.ttf': 'font/ttf', '.svg': 'image/svg+xml' };
const server = createServer(async (req, res) => {
  const path = new URL(req.url, 'http://x').pathname;
  try {
    const file = path.startsWith('/fonts/') ? new URL('../../App/Resources/Fonts/' + path.slice(7), import.meta.url) : new URL('.' + (path === '/' ? '/index.html' : path), root);
    const body = await readFile(file);
    res.setHeader('Content-Type', types[extname(file.pathname)] || 'application/octet-stream');
    if (path === '/') res.setHeader('Content-Security-Policy', csp);
    res.end(body);
  } catch { res.statusCode = 404; res.end(); }
}).listen(0);
const base = `http://127.0.0.1:${server.address().port}/`;

// Today's web word, decoded the same way as the page.
const p = Object.fromEntries(new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Paris', year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(new Date()).map((x) => [x.type, x.value]));
const [y, m, d] = START.split('-').map(Number);
const index = Math.round((Date.UTC(+p.year, +p.month - 1, +p.day) - Date.UTC(y, m - 1, d)) / 864e5);
const i = ((index % WORDS.length) + WORDS.length) % WORDS.length;
const raw = Buffer.from(WORDS[i], 'base64');
const key = await crypto.subtle.importKey('raw', await crypto.subtle.digest('SHA-256', new TextEncoder().encode('cnsnn-web:' + i)), 'AES-GCM', false, ['decrypt']);
const { w } = JSON.parse(new TextDecoder().decode(await crypto.subtle.decrypt({ name: 'AES-GCM', iv: raw.subarray(0, 12) }, key, raw.subarray(12))));
const consonants = [...w].filter((c) => !'AEIOUY'.includes(c)).join('');

const browser = await chromium.launch();
const errors = [];
// Store badges come from Apple and Google: block them so the test never depends on the network.
const page = async (viewport) => {
  const ctx = await browser.newContext({ viewport });
  await ctx.route(/applemarketingtools|play\.google\.com\/intl/, (r) => r.abort());
  const pg = await ctx.newPage();
  pg.on('pageerror', (e) => errors.push(e.message));
  pg.on('console', (msg) => { if (msg.type() === 'error' && !/Failed to load resource|upgrade-insecure-requests/.test(msg.text())) errors.push(msg.text()); });
  await pg.goto(base);
  return pg;
};

// Computer: the board shows only consonants, a wrong answer is refused, a hint costs 30 s, the right answer wins.
const desk = await page({ width: 1440, height: 900 });
await desk.waitForFunction(() => document.getElementById('b1').textContent.length > 0);
assert.equal(await desk.textContent('#b1'), consonants);
assert.equal(await desk.locator('h1').textContent(), 'CNSNN, le jeu de mots du jour sans voyelles');
if (shots) await desk.screenshot({ path: `${shots}/ordi-accueil.png` });
await desk.fill('#a1', 'xyz'); await desk.press('#a1', 'Enter');
assert.equal(await desk.isHidden('#done'), true);
await desk.click('#h1');
assert.match(await desk.textContent('#t1'), /^0:3\d$/);
await desk.fill('#a1', w.toLowerCase()); await desk.press('#a1', 'Enter');
await desk.waitForSelector('#done:not([hidden])');
assert.match(await desk.textContent('#dt'), /^Trouvé en 0:3\d !$/);
assert.equal(await desk.textContent('#streak'), '1 jour');
if (shots) { await desk.waitForTimeout(1500); await desk.screenshot({ path: `${shots}/ordi-trouve.png` }); }
// Reload: today's result is remembered, no second try.
await desk.reload();
await desk.waitForSelector('#done:not([hidden])');
assert.equal(await desk.textContent('#b1'), w);
// Classique: first word, then skip to the end of the 20.
await desk.fill('#a2', 'crocodile'); await desk.press('#a2', 'Enter');
await desk.waitForFunction(() => document.getElementById('cn').textContent === 'Mot 2');
for (let n = 2; n <= 20; n++) { await desk.click('#s2'); await desk.waitForFunction((k) => k === 20 ? !document.getElementById('clEnd').hidden : document.getElementById('cn').textContent === `Mot ${k + 1}`, n); }
assert.match(await desk.textContent('#ce'), /^Vous en avez trouvé 1 sur 20/);
if (shots) { await desk.evaluate(() => document.getElementById('classique').scrollIntoView()); await desk.waitForTimeout(500); await desk.screenshot({ path: `${shots}/ordi-classique-fin.png` }); }

// Phone: nothing wider than the screen, the game is on the first screen.
const phone = await page({ width: 390, height: 844 });
await phone.waitForFunction(() => document.getElementById('b1').textContent.length > 0);
assert.equal(await phone.evaluate(() => document.documentElement.scrollWidth), 390);
const box = await phone.locator('#a1').boundingBox();
assert.ok(box.y + box.height < 844, 'answer field on the first phone screen');
if (shots) { await phone.screenshot({ path: `${shots}/telephone-accueil.png` }); await phone.screenshot({ path: `${shots}/telephone-page.png`, fullPage: true }); }

assert.deepEqual(errors, []);
await browser.close();
server.close();
console.log(`OK : site testé sur ordi et téléphone (mot du jour web n° ${i + 1}/${WORDS.length}).`);
