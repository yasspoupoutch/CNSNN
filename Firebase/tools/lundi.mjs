// Monday report (read-only key CNSNN_SA_JSON). Prints a short French report for Yasin: quota estimate,
// active players, modes played this week vs last, cheat suspects on the daily word, new pseudos to check.
// Cost: about 1 read per daily result of the last 14 days + new users of the week + 14 stats days (~2-3k).
// Exit 3 = postponed (today already looks heavy). Never prints emails or keys.
import { initializeApp, cert } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
import { suspect, simplified } from './name-filter.mjs';

const sa = JSON.parse(process.env.CNSNN_SA_JSON ?? 'null');
if (!sa?.client_email) { console.error('CNSNN_SA_JSON absente ou illisible'); process.exit(2); }
initializeApp({ credential: cert(sa), projectId: sa.project_id });
const db = getFirestore();
const paris = (d) => d.toLocaleDateString('sv-SE', { timeZone: 'Europe/Paris' });
const shift = (day, n) => { const d = new Date(day + 'T12:00:00Z'); d.setUTCDate(d.getUTCDate() + n); return d.toISOString().slice(0, 10); };
const today = paris(new Date());
const READS_PER_PLAYER = 165; // calibrated on the Firebase console, 27 Nov 2026
const count = async (q) => (await q.count().get()).data().count;

// 1. Quota (estimated: the exact counter needs billing). Reads restart at 9h Paris.
const todayPlayers = await count(db.collection('dailyResults').where('day', '==', today));
if (todayPlayers * READS_PER_PLAYER > 40000) { console.log(`REPORTÉ : déjà ~${todayPlayers * READS_PER_PLAYER} lectures estimées aujourd'hui.`); process.exit(3); }
const stats = new Map((await db.collection('stats').where('__name__', '>=', shift(today, -14)).get()).docs.map((d) => [d.id, d.data()]));
const lastWeek = [...Array(7).keys()].map((i) => shift(today, -7 + i)); // previous Monday -> Sunday
const weekBefore = lastWeek.map((d) => shift(d, -7));
const sum = (days, k) => days.reduce((a, d) => a + (stats.get(d)?.[k] ?? 0), 0);
const peak = Math.max(...lastWeek.map((d) => stats.get(d)?.players ?? 0));
const lines = [];
lines.push(`QUOTA : pic ${peak} joueurs/jour la semaine dernière ≈ ${Math.round((peak * READS_PER_PLAYER) / 500)} % des lectures gratuites (estimation, alerte à 80 %).`);
if (peak * READS_PER_PLAYER > 40000) lines.push('⚠️ ALERTE QUOTA : on a dépassé 80 % un jour cette semaine.');

// 2. Activity and modes, last week vs the week before.
lines.push(`JOUEURS : ${sum(lastWeek, 'newPlayers')} nouveaux (semaine d'avant ${sum(weekBefore, 'newPlayers')}), ouvertures iPhone ${sum(lastWeek, 'opensIos')} / Android ${sum(lastWeek, 'opensAndroid')}.`);
const modes = [['daily', 'Mot du jour'], ['classic', 'Classique'], ['sprint', 'Sprint'], ['survival', 'Survie'], ['duo', 'Double sens'], ['challenge', 'Défis']];
const grid = await count(db.collection('gridResults').where('day', '>=', lastWeek[0]).where('day', '<=', lastWeek[6]));
const phrase = await count(db.collection('phraseResults').where('day', '>=', lastWeek[0]).where('day', '<=', lastWeek[6]));
lines.push('MODES (parties, semaine dernière vs d\'avant) : ' + modes.map(([k, n]) => {
  const a = sum(lastWeek, k), b = sum(weekBefore, k); const ch = b ? Math.round((100 * (a - b)) / b) : 0;
  return `${n} ${a} (${ch >= 0 ? '+' : ''}${ch} %)`;
}).join(', ') + `, Grille ${grid}, Phrase ${phrase}.`);

// 3. Cheat suspects on the daily word, last 7 days.
const res = (await db.collection('dailyResults').where('day', '>=', lastWeek[0]).where('day', '<=', lastWeek[6])
  .select('userId', 'username', 'day', 'correct', 'revealed', 'catchUp', 'timeMs', 'usedHint', 'wrongAnswers', 'finishedAt', 'suspended').get()).docs.map((d) => d.data())
  .filter((r) => !r.catchUp && !r.suspended && r.finishedAt?.toDate);
const fast = res.filter((r) => r.correct && !r.revealed && r.timeMs < 2000);
const byFast = new Map(); for (const r of fast) byFast.set(r.username, (byFast.get(r.username) ?? 0) + 1);
const after = new Map(); // "A>B" -> days where B finished within 10 min after A, faster than A
for (const day of lastWeek) {
  const list = res.filter((r) => r.day === day && r.correct && !r.revealed).sort((x, y) => x.finishedAt.toMillis() - y.finishedAt.toMillis());
  for (let i = 1; i < list.length; i++) {
    const a = list[i - 1], b = list[i];
    if (b.finishedAt.toMillis() - a.finishedAt.toMillis() < 600000 && b.timeMs < a.timeMs / 2 && b.userId !== a.userId) {
      const k = `${b.username} juste après ${a.username}`; after.set(k, (after.get(k) ?? 0) + 1);
    }
  }
}
const sus = [...[...byFast].filter(([, n]) => n >= 2).map(([u, n]) => `${u} : ${n} mots trouvés en moins de 2 s`),
  ...[...after].filter(([, n]) => n >= 3).map(([k, n]) => `${k}, ${n} jours, 2 fois plus rapide`)];
lines.push('TRICHE POSSIBLE : ' + (sus.length ? sus.join(' ; ') : 'rien de suspect.'));

// 4. New pseudos of the week, flagged ones first.
const users = (await db.collection('users').where('createdAt', '>=', new Date(Date.parse(lastWeek[0] + 'T00:00:00+01:00'))).select('username').get()).docs.map((d) => d.get('username')).filter(Boolean);
const named = users.filter((u) => !/^Joueur[0-9]{4,5}$/.test(u));
const flagged = named.filter((u) => suspect.some((w) => simplified(u).includes(w)));
lines.push(`PSEUDOS : ${users.length} nouveaux comptes, ${named.length} pseudos choisis. À vérifier : ${flagged.length ? flagged.join(', ') : 'aucun'}.`);
console.log(lines.join('\n'));
