// The pseudo filter of the apps (Core/NameFilter.swift, Android NameFilter.kt, firestore.rules cleanName),
// for the tools that check pseudos already taken. tests/name-filter.test.mjs keeps the three lists equal.

/** Refused anywhere in the pseudo. */
export const anywhere = ['putain', 'salope', 'salaud', 'encul', 'niquer', 'niquetamere', 'niktamer', 'connard', 'connasse', 'conasse',
  'batard', 'merde', 'couille', 'pedophile', 'pedo', 'hitler', 'negre', 'bougnoul', 'youpin', 'bicot',
  'tapette', 'tafiole', 'gouine', 'porno', 'sexe', 'fuck', 'shit', 'bitch', 'cunt', 'nigg', 'whore', 'slut',
  'enfoir', 'filsdepute', 'fdp', 'daech',
  'tagueule', 'tamere', 'niquetoi', 'niktoi', 'petasse', 'pouffiasse', 'poufiasse', 'trouduc', 'branleu',
  'branlette', 'suceuse', 'suceur', 'tarlouze', 'fiotte', 'teub', 'nichon', 'chinetoque', 'chintok', 'bamboula',
  'siegheil', 'asshole', 'bastard', 'killyourself', 'violeur', 'abruti', 'debile', 'imbecile', 'cretin', 'salopard'];
/** Refused only as the whole pseudo: too common inside ordinary names (Computer, Monique, Nazim). */
export const whole = ['pute', 'lapute', 'con', 'lecon', 'nazi', 'bite', 'pd', 'ntm', 'nique', 'pede', 'viol', 'suce', 'sucemoi',
  'gueule', 'conne', 'cons', 'mongol', 'attarde', 'retard', 'cul', 'chatte', 'zob', 'dick', 'kys', 'kkk', 'raton',
  'tg', 'ftg', 'nik', 'idiot'];
/** Only for the review of existing pseudos: worth a human look, even inside a longer pseudo (false alarms expected). */
export const suspect = ['pute', 'nazi', 'bite', 'nique', 'nik', 'viol', 'suce', 'gueule', 'cul', 'chatte', 'zob', 'dick',
  'pd', 'ntm', 'sex', 'porn', 'zizi', 'kill', 'tuer', 'suicid', 'isis', 'terror', 'bomb', 'drogue', 'coke', 'weed',
  'mongol', 'retard', 'idiot', 'moche', 'teub', 'baise', 'baiz', 'arabe', 'juif', 'tamer', 'fdp', 'ptn', 'mrd'];

const leet = { 0: 'o', 1: 'i', 3: 'e', 4: 'a', 5: 's', 7: 't', '@': 'a', $: 's' };
/** Lower case letters only, accents dropped and look-alike digits read as letters. */
export const simplified = (name) => [...name.normalize('NFD').replace(/\p{M}+/gu, '').toLowerCase()]
  .map((c) => leet[c] ?? (/[a-z]/.test(c) ? c : '')).join('');

export const isAllowed = (name) => {
  const key = simplified(name);
  return !whole.includes(key) && !anywhere.some((w) => key.includes(w));
};
/** Refused by the filter, or containing a suspect word: to show a human before any change. */
export const needsReview = (name) => !isAllowed(name) || suspect.some((w) => simplified(name).includes(w));
