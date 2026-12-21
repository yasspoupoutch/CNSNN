// Home page: Mot du jour Web (the site's own word, different from the app's), Classique trial (20 fixed
// words), floating vowels, store links. Runs entirely in the browser: no Firebase, no account, no ranking.
import { START, WORDS } from './mots-web.js';

const $ = (id) => document.getElementById(id);
const V = /[AEIOUY]/;
const norm = (s) => s.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toUpperCase().replace(/[^A-Z]/g, '');
const cons = (w) => [...w].filter((c) => !V.test(c)).join('');
const fmt = (s) => Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0');
const rm = matchMedia('(prefers-reduced-motion: reduce)').matches;
const small = innerWidth < 760;

// ---- Paris day ----
const parisParts = (d = new Date()) => Object.fromEntries(new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Paris', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).formatToParts(d).map((p) => [p.type, p.value]));
const p0 = parisParts();
const today = `${p0.year}-${p0.month}-${p0.day}`;
const dayIndex = Math.round((Date.UTC(+p0.year, +p0.month - 1, +p0.day) - Date.UTC(...START.split('-').map((n, i) => +n - (i === 1 ? 1 : 0)))) / 864e5);
const yesterday = (() => { const d = new Date(Date.UTC(+p0.year, +p0.month - 1, +p0.day) - 864e5); return d.toISOString().slice(0, 10); })();
$('date').textContent = '· ' + new Intl.DateTimeFormat('fr-FR', { timeZone: 'Europe/Paris', weekday: 'long', day: 'numeric', month: 'long' }).format(new Date());

// ---- Floating vowels: one-way slow rise, each in its own lane ----
{
  const lanes = small ? [2, 62, 30, 78, 10, 50, 70, 20] : [1, 80, 14, 90, 6, 72, 20, 86, 3, 76, 12, 94];
  const L = 'AEIOUÉOAEIUE'.split('').slice(0, lanes.length);
  const items = L.map((c, i) => ({ c, x: lanes[i], y: i / L.length, s: small ? 70 + (i * 29) % 70 : 120 + (i * 53) % 160, o: small ? 0.15 : 0.09 + ((i * 7) % 4) / 100, sp: small ? 38 + (i * 11) % 16 : 45 + (i * 13) % 20, r: ((i * 29) % 40) - 20, rs: (i % 2 ? 1 : -1) * (4 + (i % 4) * 2) }));
  const vw = $('vw');
  vw.innerHTML = items.map((v) => `<b style="left:${v.x}%;top:0;font-size:${v.s}px;opacity:${v.o}"><i>${v.c}</i></b>`).join('');
  const els = [...vw.children];
  const t0 = performance.now();
  const frame = (now) => {
    const t = rm ? 0 : (now - t0) / 1000, H = innerHeight, y = scrollY;
    els.forEach((e, i) => {
      const v = items[i], span = H + v.s * 1.2;
      let p = (v.y * span - t * v.sp - y * 0.15) % span; if (p < 0) p += span;
      e.style.transform = `translate3d(0,${p - v.s}px,0) rotate(${v.r + t * v.rs}deg)`;
    });
    if (!rm) requestAnimationFrame(frame);
  };
  requestAnimationFrame(frame);
  let raf = 0;
  const onScroll = () => { raf = 0; const past = scrollY > innerHeight * 0.6; $('rail').classList.toggle('on', past); $('bar').classList.toggle('on', past); if (rm) frame(performance.now()); };
  addEventListener('scroll', () => { if (!raf) raf = requestAnimationFrame(onScroll); }, { passive: true });
  onScroll();
  document.addEventListener('focusin', (e) => { if (e.target.tagName === 'INPUT') $('bar').classList.add('typing'); });
  document.addEventListener('focusout', () => $('bar').classList.remove('typing'));
  // Logo: CNSNN, then the gold vowels drop in -> CONSONNE.
  const lg = $('logo');
  if (!rm) { lg.classList.add('pre'); setTimeout(() => { lg.classList.add('go'); lg.classList.remove('pre'); }, 900); }
  // Android: the bottom bar goes to Google Play.
  if (/Android/i.test(navigator.userAgent)) $('install').href = 'https://play.google.com/store/apps/details?id=com.poupoutch.cnsnn&referrer=utm_source%3Dsite%26utm_medium%3Dweb%26utm_campaign%3Dbarre';
}

// Store badges (served by this site): if one can't load, show its name as a plain button.
for (const img of document.querySelectorAll('.badge img')) {
  const fallback = () => { img.parentNode.classList.add('fb'); img.replaceWith(img.alt); };
  if (img.complete && !img.naturalWidth) fallback(); else img.addEventListener('error', fallback);
}

// ---- Found animation: vowels land in gold, the word tenses, its letters burst ----
function reveal(board, word, done) {
  board.innerHTML = [...word].map((c, i) => (V.test(c) ? `<s class="v" style="animation-delay:${rm ? 0 : i * 90}ms">${c}</s>` : `<s>${c}</s>`)).join('');
  setTimeout(() => {
    if (!rm) { board.classList.add('tense'); setTimeout(() => { board.classList.remove('tense'); burst(board); }, 350); }
    done?.();
  }, rm ? 0 : word.length * 90 + 500);
}
function burst(board) {
  const r = board.getBoundingClientRect(), letters = board.textContent;
  for (let i = 0; i < 36; i++) {
    const e = document.createElement('span');
    e.className = 'conf'; e.setAttribute('aria-hidden', 'true');
    e.textContent = letters[i % letters.length];
    e.style.color = V.test(e.textContent) ? 'var(--gold)' : i % 6 === 0 ? 'var(--mint)' : 'var(--ivory)';
    e.style.fontSize = 18 + Math.random() * 34 + 'px';
    const x0 = r.left + Math.random() * r.width, y0 = r.top + r.height / 2, a = Math.random() * Math.PI * 2, d = 120 + Math.random() * 320;
    document.body.append(e);
    e.animate([{ transform: `translate(${x0}px,${y0}px)`, opacity: 1 }, { transform: `translate(${x0 + Math.cos(a) * d}px,${y0 + Math.sin(a) * d * 0.6 + 220}px) rotate(${(Math.random() - 0.5) * 720}deg)`, opacity: 0 }], { duration: 1100 + Math.random() * 600, easing: 'cubic-bezier(.15,.7,.3,1)' }).onfinish = () => e.remove();
  }
}
const shake = (a) => { a.classList.remove('no'); void a.offsetWidth; a.classList.add('no'); };

// ---- Mot du jour Web ----
async function todaysWord() {
  const i = ((dayIndex % WORDS.length) + WORDS.length) % WORDS.length;
  const raw = Uint8Array.from(atob(WORDS[i]), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey('raw', await crypto.subtle.digest('SHA-256', new TextEncoder().encode('cnsnn-web:' + i)), 'AES-GCM', false, ['decrypt']);
  const plain = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: raw.slice(0, 12) }, key, raw.slice(12));
  return JSON.parse(new TextDecoder().decode(plain));
}
const store = { get() { try { return JSON.parse(localStorage.getItem('cnsnnWeb') || '{}'); } catch { return {}; } }, set(o) { try { localStorage.setItem('cnsnnWeb', JSON.stringify(o)); } catch {} } };

todaysWord().then(({ w, c }) => {
  const clue = `« ${c} »`;
  const vowels = [...w].filter((x) => V.test(x));
  let t0 = 0, pen = 0, tick = 0, hint = 0, over = false;
  const el = () => (t0 ? Math.floor((Date.now() - t0) / 1000) : 0) + pen;
  const draw = () => {
    const shown = hint >= 3 ? hint - 2 : 0;
    let k = 0;
    $('b1').innerHTML = [...w].map((x) => (!V.test(x) ? `<s>${x}</s>` : k++ < shown ? `<s style="color:var(--gold)">${x}</s>` : '')).join('');
    $('chips').innerHTML = hint >= 1 ? [...new Set(vowels)].map((v) => `<span>${v}</span>`).join('') : '';
    $('clue').textContent = hint >= 2 ? clue : '';
    $('h1').textContent = hint === 0 ? 'Indice : les voyelles +30 s' : hint === 1 ? 'Indice : la phrase +30 s' : hint - 2 < vowels.length - 1 ? 'Indice : placer une voyelle +30 s' : 'Voir le mot';
  };
  const start = () => { if (!t0 && !over) { t0 = Date.now(); tick = setInterval(() => ($('t1').textContent = fmt(el())), 250); } };
  const finish = (ok, s, h, animate = true) => {
    over = true; clearInterval(tick);
    $('playing').hidden = true; $('clue').textContent = clue; $('chips').innerHTML = '';
    const show = () => {
      $('done').hidden = false;
      $('dt').textContent = ok ? `Trouvé en ${fmt(s)} !` : `Le mot était ${w}.`;
      const o = store.get();
      let n = o.n || 0;
      if (o.last !== today) { n = o.last === yesterday ? n + 1 : 1; store.set({ last: today, n, res: { day: today, ok, s, h } }); }
      $('streak').textContent = n + (n > 1 ? ' jours' : ' jour');
      const text = `CNSNN · Mot du jour Web\n${ok ? 'Trouvé en ' + fmt(s) : 'Pas trouvé'} · ${h ? h + (h > 1 ? ' indices' : ' indice') : 'sans indice'}\nhttps://jeuconsonne.fr`;
      $('share').onclick = async () => {
        try { if (navigator.share) { await navigator.share({ text }); return; } } catch (e) { if (e.name === 'AbortError') return; }
        try { await navigator.clipboard.writeText(text); $('shareOk').textContent = 'Résultat copié, collez-le où vous voulez.'; } catch { $('shareOk').textContent = text; }
      };
      const cd = () => { const p = parisParts(); const left = (23 - +p.hour) * 60 + (59 - +p.minute); $('cd').textContent = `${Math.floor(left / 60)} h ${String(left % 60).padStart(2, '0')}`; if (parisParts().day !== p0.day) location.reload(); };
      cd(); setInterval(cd, 30000);
    };
    if (animate) reveal($('b1'), w, show); else { $('b1').innerHTML = [...w].map((x) => `<s${V.test(x) ? ' style="color:var(--gold)"' : ''}>${x}</s>`).join(''); show(); }
  };
  // Already played today in this browser: show the result directly.
  const saved = store.get();
  if (saved.last === today && saved.res?.day === today) { finish(saved.res.ok, saved.res.s, saved.res.h, false); return; }
  draw();
  start(); // the clock runs from the moment the page shows the word
  $('h1').onclick = () => { start(); if (hint >= 2 && hint - 2 >= vowels.length - 1) { finish(false, el(), hint); return; } hint++; pen += 30; $('t1').textContent = fmt(el()); draw(); };
  $('f1').onsubmit = (e) => { e.preventDefault(); start(); if (norm($('a1').value) === w) finish(true, el(), hint); else shake($('a1')); };
}).catch(() => { $('b1').textContent = 'CNSNN'; $('playing').hidden = true; $('clue').textContent = 'Le mot du jour n’a pas pu se charger. Rechargez la page.'; });

// ---- Classique trial: always the same 20 words ----
{
  const C = [['CROCODILE', 'Animaux'], ['BANANE', 'Fruits'], ['GUITARE', 'Musique'], ['CHOCOLAT', 'Cuisine'], ['MONTAGNE', 'Nature'], ['ORDINATEUR', 'Objets'], ['PAPILLON', 'Animaux'], ['BIBLIOTHEQUE', 'Lieux'], ['TELEPHONE', 'Objets'], ['FROMAGE', 'Cuisine'], ['ELEPHANT', 'Animaux'], ['BOULANGERIE', 'Lieux'], ['HELICOPTERE', 'Transports'], ['ANANAS', 'Fruits'], ['VOLCAN', 'Nature'], ['CHAUSSETTE', 'Vêtements'], ['DICTIONNAIRE', 'Objets'], ['TOMATE', 'Légumes'], ['ASTRONAUTE', 'Métiers'], ['PARACHUTE', 'Loisirs']];
  let ci = 0, found = 0, busy = false;
  const draw = () => {
    $('prog').innerHTML = C.map((_, i) => `<i class="${i < ci ? 'on' : ''}"></i>`).join('');
    $('pc').textContent = `${found} trouvé${found > 1 ? 's' : ''} · ${ci} joué${ci > 1 ? 's' : ''} sur 20`;
    if (ci >= C.length) { $('clPlay').hidden = true; $('clEnd').hidden = false; $('ce').textContent = `Vous en avez trouvé ${found} sur 20. Des milliers d’autres mots, le classement et les défis entre amis vous attendent dans l’appli.`; return; }
    $('cn').textContent = `Mot ${ci + 1}`; $('cc').textContent = C[ci][1];
    $('b2').innerHTML = [...cons(C[ci][0])].map((c) => `<s>${c}</s>`).join(''); $('a2').value = '';
  };
  const next = () => { ci++; busy = false; draw(); };
  $('f2').onsubmit = (e) => { e.preventDefault(); if (busy) return; if (norm($('a2').value) === C[ci][0]) { busy = true; found++; reveal($('b2'), C[ci][0], () => setTimeout(next, rm ? 300 : 900)); } else shake($('a2')); };
  $('h2').onclick = () => { const w = C[ci][0]; $('b2').innerHTML = [...cons(w)].map((c) => `<s>${c}</s>`).join('') + `<span style="font-size:.3em;color:var(--gold);letter-spacing:.2em;margin-left:.4em">${[...new Set([...w].filter((c) => V.test(c)))].join(' ')}</span>`; };
  $('s2').onclick = () => { if (busy) return; busy = true; reveal($('b2'), C[ci][0], () => setTimeout(next, rm ? 300 : 900)); };
  $('again').onclick = () => { ci = 0; found = 0; $('clPlay').hidden = false; $('clEnd').hidden = true; draw(); };
  draw();
}
