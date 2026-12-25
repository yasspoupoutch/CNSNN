#!/usr/bin/env python3
"""Défi du jour (1.7) : grilles de consonnes et phrases du jour, communes à l'iPhone et à Android.

    python3 Scripts/generate_defi.py                       réécrit Core/DefiContent.swift et DefiContent.kt
    python3 Scripts/generate_defi.py --check               échoue si un fichier généré n'est plus à jour
    python3 Scripts/generate_defi.py --secret LISTE.json   vérifie qu'aucun mot ne soit un mot du jour secret (liste hors dépôt)

Sources : Shared/grilles.txt (thèmes), Shared/proverbes.tsv (phrases), Shared/fetes.json (jours de fête).
Chaque grille 6x6 ne contient que des consonnes : chaque mot y est posé en ligne droite (8 directions),
et les cases restantes, mélangées, sont exactement les consonnes du mot mystère.
"""
import itertools
import json
import random
import sys
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SHARED = ROOT / 'Shared'
SWIFT = ROOT / 'Core/DefiContent.swift'
KOTLIN = ROOT / 'Android/core/src/main/kotlin/com/poupoutch/cnsnn/core/DefiContent.kt'
N = 6
DIRS = [(0, 1), (1, 0), (1, 1), (-1, 1), (0, -1), (-1, 0), (-1, -1), (1, -1)]
MIN_WORDS, MAX_WORDS = 7, 12
# Jours de fête de la 1.7 (les autres fêtes viendront en 1.8) : date -> nom dans Shared/fetes.json.
FETES = {'2026-12-24': 'Noël', '2026-12-25': 'Noël', '2026-12-31': 'Nouvel An', '2027-01-01': 'Nouvel An',
         '2027-01-06': 'Épiphanie', '2027-02-02': 'Chandeleur', '2027-02-09': 'Mardi gras', '2027-02-14': 'Saint-Valentin'}


def normalize(value):
    value = value.replace('œ', 'oe').replace('Œ', 'OE').replace('æ', 'ae').replace('Æ', 'AE')
    value = ''.join(c for c in unicodedata.normalize('NFD', value) if not unicodedata.combining(c))
    return ''.join(c for c in value.upper() if 'A' <= c <= 'Z')


def skel(value):
    return ''.join(c for c in normalize(value) if c not in 'AEIOUY')


def read_grids(name='grilles.txt'):
    themes, cur = [], None
    for line in (SHARED / name).read_text(encoding='utf-8').splitlines():
        line = line.strip()
        if not line or line.startswith('#'):
            continue
        if line.startswith('='):
            mystery, clue, theme = [p.strip() for p in line[1:].split('|')]
            cur = {'mystery': mystery, 'clue': clue, 'theme': theme, 'words': []}
            themes.append(cur)
        else:
            word, clue = [p.strip() for p in line.split('|')]
            cur['words'].append((word, clue))
    return themes


def place(words, mystery, seed):
    """Pose les mots un à un dans un ordre tiré au sort, en sautant ceux qui ne tiennent pas, jusqu'à ce que
    les cases libres soient juste assez nombreuses pour le mot mystère. None si ça ne tombe pas juste."""
    fk = skel(mystery)
    r = random.Random(seed)
    grid = [''] * (N * N)
    paths = {}
    order = sorted(words, key=lambda w: (-len(skel(w[0])), r.random()))
    # Les plus longs d'abord, mélangés un peu pour varier.
    order = order[:4] + r.sample(order[4:], len(order) - 4)
    for word, _ in order:
        if len(paths) >= MAX_WORDS:
            break
        k = skel(word)
        free_now = grid.count('')
        for _ in range(200):
            dr, dc = r.choice(DIRS)
            r0, c0 = r.randrange(N), r.randrange(N)
            r1, c1 = r0 + dr * (len(k) - 1), c0 + dc * (len(k) - 1)
            if not (0 <= r1 < N and 0 <= c1 < N):
                continue
            path = [(r0 + dr * i) * N + c0 + dc * i for i in range(len(k))]
            if any(grid[p] and grid[p] != k[i] for i, p in enumerate(path)):
                continue
            new_cells = sum(1 for p in path if not grid[p])
            if new_cells == 0 or free_now - new_cells < len(fk):
                continue
            for i, p in enumerate(path):
                grid[p] = k[i]
            paths[word] = path
            break
        if grid.count('') == len(fk):
            break
    free = [i for i, c in enumerate(grid) if not c]
    if len(free) != len(fk) or len(paths) < MIN_WORDS:
        return None
    mix = list(fk)
    for _ in range(20):
        r.shuffle(mix)
        if ''.join(mix) != fk:
            break
    for p, c in zip(free, mix):
        grid[p] = c
    letters = ''.join(grid)
    # Chaque mot ne doit se lire qu'à un seul endroit de la grille : sinon le joueur trouverait un
    # « faux » emplacement que l'appli refuserait.
    for word in paths:
        if count_lines(letters, skel(word)) != 1:
            return None
    return letters, paths, free


def count_lines(letters, k):
    found = set()
    for start in range(N * N):
        for dr, dc in DIRS:
            r0, c0 = divmod(start, N)
            path = [(r0 + dr * i, c0 + dc * i) for i in range(len(k))]
            if all(0 <= a < N and 0 <= b < N for a, b in path) and ''.join(letters[a * N + b] for a, b in path) == k:
                found.add(frozenset(a * N + b for a, b in path))
    return len(found)


def build(theme, secret):
    words = [(w, c) for w, c in theme['words'] if normalize(w) not in secret and 2 <= len(skel(w)) <= 6]
    seen, unique = set(), []
    for w, c in words:
        if skel(w) not in seen:
            seen.add(skel(w)); unique.append((w, c))
    base = sum(map(ord, theme['mystery']))
    for seed in range(20000):
        res = place(unique, theme['mystery'], base * 100000 + seed)
        if res:
            letters, paths, free = res
            ordered = [(w, c, paths[w]) for w, c in theme['words'] if w in paths]
            return {'theme': theme['theme'], 'mystery': theme['mystery'], 'clue': theme['clue'], 'letters': letters,
                    'words': ordered, 'free': free}
    raise SystemExit(f"Grille impossible : {theme['mystery']}")


def fixed(name, e):
    """Une grille de fête déjà tirée et validée (Shared/fetes.json : lettres et cases du mot mystère)."""
    letters, free = e[7], e[8]
    words = []
    for word, clue in e[4]:
        k = skel(word)
        spots = []
        for start in range(N * N):
            for dr, dc in DIRS:
                r0, c0 = divmod(start, N)
                cells = [(r0 + dr * i) * N + c0 + dc * i for i in range(len(k))]
                if all(0 <= r0 + dr * i < N and 0 <= c0 + dc * i < N for i in range(len(k))) and ''.join(letters[c] for c in cells) == k:
                    spots.append(cells)
        if not spots:
            raise SystemExit(f'{name} : {word} introuvable dans la grille')
        # Le même mot lisible à deux endroits : jamais sur les cases du mot mystère.
        words.append((word, clue, [c for c in spots if not set(c) & set(free)] or spots))
    # Parmi les places possibles, celles qui couvrent toutes les cases hors mot mystère.
    need = set(range(N * N)) - set(free)
    for choice in itertools.product(*[w[2] for w in words]):
        if set().union(*map(set, choice)) == need:
            words = [(w, c, cells) for (w, c, _), cells in zip(words, choice)]
            break
    else:
        raise SystemExit(f'{name} : grille incohérente')
    if sorted(''.join(letters[c] for c in free)) != sorted(skel(e[2])):
        raise SystemExit(f'{name} : les cases libres ne font pas {e[2]}')
    return {'theme': name, 'mystery': e[2], 'clue': e[3], 'letters': letters, 'words': words, 'free': free}


def read_phrases(name='proverbes.tsv'):
    rows = []
    for i, line in enumerate((SHARED / name).read_text(encoding='utf-8').splitlines()):
        if i == 0 or not line.strip():
            continue
        _, moral, phrase = line.split('\t')
        rows.append((phrase.strip(), moral.strip()))
    return rows


def swift_str(s):
    return '"' + s.replace('\\', '\\\\').replace('"', '\\"') + '"'


def kotlin_str(s):
    return '"' + s.replace('\\', '\\\\').replace('"', '\\"').replace('$', '\\$') + '"'


def render(grids, phrases, dated, english=(), english_grids=()):
    def grid_swift(g):
        words = ', '.join(f'DefiWord(word: {swift_str(w)}, clue: {swift_str(c)}, cells: {p})' for w, c, p in g['words'])
        return (f'        DefiGrid(theme: {swift_str(g["theme"])}, mystery: {swift_str(g["mystery"])}, clue: {swift_str(g["clue"])}, '
                f'letters: {swift_str(g["letters"])}, words: [{words}])')

    def grid_kotlin(g):
        words = ', '.join(f'DefiWord({kotlin_str(w)}, {kotlin_str(c)}, listOf({", ".join(map(str, p))}))' for w, c, p in g['words'])
        return (f'        DefiGrid({kotlin_str(g["theme"])}, {kotlin_str(g["mystery"])}, {kotlin_str(g["clue"])}, '
                f'{kotlin_str(g["letters"])}, listOf({words}))')

    head = '// Fichier généré par Scripts/generate_defi.py depuis Shared/grilles.txt, proverbes.tsv et fetes.json : ne pas modifier à la main.\n'
    sw = head + 'import Foundation\n\npublic enum DefiContent {\n    /// Les grilles ordinaires, une par jour à tour de rôle depuis `DefiSchedule.start`.\n    public static let grids: [DefiGrid] = [\n'
    sw += ',\n'.join(grid_swift(g) for g in grids) + '\n    ]\n'
    sw += '    /// Les phrases ordinaires (proverbe, morale), une par jour à tour de rôle.\n    public static let phrases: [DefiPhrase] = [\n'
    sw += ',\n'.join(f'        DefiPhrase(text: {swift_str(p)}, moral: {swift_str(m)})' for p, m in phrases) + '\n    ]\n'
    sw += '    /// Les jours de fête : leur grille et leur phrase à thème.\n    public static let dated: [String: (grid: DefiGrid, phrase: DefiPhrase)] = [\n'
    sw += ',\n'.join(f'        {swift_str(d)}: ({grid_swift(g).strip()}, DefiPhrase(text: {swift_str(p)}, moral: {swift_str(m)}))' for d, (g, p, m) in dated.items())
    sw += '\n    ]\n'
    sw += '    /// 2.0: the English phrases (proverb, moral), from Shared/en/proverbs.tsv.\n    public static let englishPhrases: [DefiPhrase] = [\n'
    sw += ',\n'.join(f'        DefiPhrase(text: {swift_str(p)}, moral: {swift_str(m)})' for p, m in english) + '\n    ]\n'
    sw += '    /// 2.0: the English grids, from Shared/en/grids.txt.\n    public static let englishGrids: [DefiGrid] = [\n'
    sw += ',\n'.join(grid_swift(g) for g in english_grids) + '\n    ]\n}\n'
    kt = head + 'package com.poupoutch.cnsnn.core\n\nobject DefiContent {\n    /** Les grilles ordinaires, une par jour à tour de rôle depuis DefiSchedule.START. */\n    val grids: List<DefiGrid> = listOf(\n'
    kt += ',\n'.join(grid_kotlin(g) for g in grids) + '\n    )\n'
    kt += '    /** Les phrases ordinaires (proverbe, morale), une par jour à tour de rôle. */\n    val phrases: List<DefiPhrase> = listOf(\n'
    kt += ',\n'.join(f'        DefiPhrase({kotlin_str(p)}, {kotlin_str(m)})' for p, m in phrases) + '\n    )\n'
    kt += '    /** Les jours de fête : leur grille et leur phrase à thème. */\n    val dated: Map<String, Pair<DefiGrid, DefiPhrase>> = mapOf(\n'
    kt += ',\n'.join(f'        {kotlin_str(d)} to Pair({grid_kotlin(g).strip()}, DefiPhrase({kotlin_str(p)}, {kotlin_str(m)}))' for d, (g, p, m) in dated.items())
    kt += '\n    )\n'
    kt += '    /** 2.0: the English phrases (proverb, moral), from Shared/en/proverbs.tsv. */\n    val englishPhrases: List<DefiPhrase> = listOf(\n'
    kt += ',\n'.join(f'        DefiPhrase({kotlin_str(p)}, {kotlin_str(m)})' for p, m in english) + '\n    )\n'
    kt += '    /** 2.0: the English grids, from Shared/en/grids.txt. */\n    val englishGrids: List<DefiGrid> = listOf(\n'
    kt += ',\n'.join(grid_kotlin(g) for g in english_grids) + '\n    )\n}\n'
    return sw, kt


def main():
    args = sys.argv[1:]
    secret = set()
    if '--secret' in args:
        data = json.loads(Path(args[args.index('--secret') + 1]).read_text(encoding='utf-8'))
        secret = {normalize(e['word']) for e in data}
    themes = read_grids()
    grids = [build(t, secret) for t in themes]
    phrases = read_phrases()
    fetes = {e[1]: e for e in json.loads((SHARED / 'fetes.json').read_text(encoding='utf-8'))}
    built, dated = {}, {}
    for day, name in FETES.items():
        e = fetes[name]
        if name not in built:
            built[name] = fixed(name, e)
        dated[day] = (built[name], e[5], e[6])
    english = read_phrases('en/proverbs.tsv')
    if len(english) < 50:
        raise SystemExit(f'{len(english)} phrases anglaises : il en faut au moins 50')
    english_grids = [build(t, set()) for t in read_grids('en/grids.txt')]
    if len(english_grids) < 50:
        raise SystemExit(f'{len(english_grids)} grilles anglaises : il en faut au moins 50')
    sw, kt = render(grids, phrases, dated, english, english_grids)
    if '--check' in args:
        if SWIFT.read_text(encoding='utf-8') != sw or KOTLIN.read_text(encoding='utf-8') != kt:
            raise SystemExit('Défi : fichiers générés pas à jour, lancer python3 Scripts/generate_defi.py')
        return
    SWIFT.write_text(sw, encoding='utf-8')
    KOTLIN.write_text(kt, encoding='utf-8')
    for g in grids + list(built.values()) + english_grids:
        print(f"{g['mystery']:<14} {len(g['words'])} mots  " + ' '.join(w for w, _, _ in g['words']))
    print(f'{len(grids)} grilles, {len(phrases)} phrases, {len(dated)} jours de fête, '
          f'{len(english_grids)} grilles et {len(english)} phrases anglaises')


if __name__ == '__main__':
    main()
