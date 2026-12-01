// Pure helpers of the website's Mot du jour, shared with its tests (tests/web-daily.test.mjs).

/** Same as WordEngine.normalize (Core/WordEngine.swift) and tools/daily.mjs: capitals A-Z only. */
export function normalize(value) {
  return String(value).replace(/œ/g, 'oe').replace(/Œ/g, 'OE').replace(/æ/g, 'ae').replace(/Æ/g, 'AE')
    .normalize('NFD').replace(/[̀-ͯ]/g, '').toUpperCase().replace(/[^A-Z]/g, '');
}
export const isVowel = (c) => 'AEIOUY'.includes(c);
export const vowelsOf = (word) => [...'AEIOUY'].filter((v) => normalize(word).includes(v)).join('');

/** The day of the device, like DailySchedule.key: the apps use the phone's own time zone. */
export function dayKey(date = new Date()) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}
export function formatTime(ms) {
  const s = Math.max(0, Math.floor(ms / 1000));
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
}
/** Same as DailyScore.penaltyMs: the sentence (vowels included) 1 min, the vowels alone 30 s, each placed vowel 30 s. */
export function hintCost(s) {
  return (s.hintUsed ? 60_000 : s.vowelsUsed ? 30_000 : 0) + (s.lettersUsed || 0) * 30_000;
}
const escape = (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c] ?? c;
/** The vowels in gold (<b>), everything else as text. */
export function highlightVowels(text = '') {
  return [...String(text)].map((c) => isVowel(normalize(c)) && normalize(c).length === 1 ? `<b>${escape(c)}</b>` : escape(c)).join('');
}
