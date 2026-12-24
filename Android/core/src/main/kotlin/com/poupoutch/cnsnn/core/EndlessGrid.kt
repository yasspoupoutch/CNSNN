package com.poupoutch.cnsnn.core

/**
 * Grilles en illimité: a new 6 × 6 grid as often as the player wants, built on the phone from the Classique cards
 * of one theme (their clues become the grid's clues). Same rules as the Grille du jour (Scripts/generate_defi.py):
 * each word on a straight line in one of 8 directions, read at one place only, and the cells left over are exactly
 * the mystery word's consonants, shuffled. The same seed gives the same grid on the iPhone (Core/EndlessGrid.swift).
 * Practice only: no ranking, nothing sent to the server.
 */
object EndlessGrid {
    /** The themes drawn, in this order (Sports also takes the Football cards). Général and Verbes are too vague for a theme. */
    val themes = listOf(Category.CUISINE, Category.ANIMALS, Category.GEOGRAPHY, Category.CINEMA, Category.NATURE,
        Category.SCIENCE, Category.JOBS, Category.SPORTS, Category.OBJECTS)
    private const val N = DefiGrid.SIZE
    private val DIRS = listOf(0 to 1, 1 to 0, 1 to 1, -1 to 1, 0 to -1, -1 to 0, -1 to -1, 1 to -1)
    private const val MIN_WORDS = 7
    private const val MAX_WORDS = 12
    private const val CANDIDATES = 14

    /** Easy and medium cards of one word (no space, hyphen or apostrophe), by theme, in the catalogue's order. */
    private val pools: List<List<Card>> by lazy {
        themes.map { theme ->
            ModeCatalogue.cards.filter { card ->
                theme.includes(card.category) && card.difficulty != Difficulty.HARD && card.wordFull.all { it.isLetter() }
            }
        }
    }

    /** The grid of this seed: always one (a Grille du jour of the list in the very unlikely case nothing fits). */
    fun make(seed: ULong): DefiGrid =
        build(seed, pools, themes.map { it.label }) ?: DefiContent.grids[(seed % DefiContent.grids.size.toULong()).toInt()]

    /** The grid of this seed from these card pools, one per theme; null when 300 tries found none. */
    internal fun build(seed: ULong, pools: List<List<Card>>, labels: List<String>): DefiGrid? {
        val r = ModeRandom(seed)
        repeat(300) {
            val theme = r.int(pools.size)
            val pool = pools[theme]
            val mysteries = pool.filter { WordEngine.consonants(it.wordFull).length in 4..7 && WordEngine.normalize(it.wordFull).length <= 12 }
            if (mysteries.isEmpty()) return@repeat
            val mystery = mysteries[r.int(mysteries.size)]
            val key = WordEngine.consonants(mystery.wordFull)
            val words = candidates(pool.filter { WordEngine.consonants(it.wordFull).length in 2..6 && WordEngine.consonants(it.wordFull) != key }, r)
            repeat(30) {
                val placed = place(words, key, r)
                if (placed != null) {
                    return DefiGrid(labels[theme], mystery.wordFull.uppercase(), clue(mystery.hint), placed.first,
                        placed.second.map { (card, cells) -> DefiWord(card.wordFull.uppercase(), clue(card.hint), cells) })
                }
            }
        }
        return null
    }

    /** A card's hint as a grid clue: without its final full stop, like the Grille du jour's clues. */
    private fun clue(hint: String): String = hint.trim().removeSuffix(".").trim()

    /** Up to 14 cards drawn at random, each with its own consonants (two words read the same would be ambiguous). */
    private fun candidates(pool: List<Card>, r: ModeRandom): List<Card> {
        val order = pool.indices.toMutableList()
        shuffle(order, r)
        val seen = HashSet<String>()
        val picked = ArrayList<Card>()
        for (i in order) {
            if (picked.size == CANDIDATES) break
            if (seen.add(WordEngine.consonants(pool[i].wordFull))) picked.add(pool[i])
        }
        return picked
    }

    private fun <T> shuffle(list: MutableList<T>, r: ModeRandom) {
        for (i in list.size - 1 downTo 1) {
            val j = r.int(i + 1)
            val t = list[i]; list[i] = list[j]; list[j] = t
        }
    }

    /**
     * Places the words one by one, longest first (the 4 longest, then the rest in a random order), skipping those that
     * don't fit, until the free cells are just as many as the mystery word's consonants. Null when it doesn't add up.
     */
    private fun place(words: List<Card>, key: String, r: ModeRandom): Pair<String, List<Pair<Card, List<Int>>>>? {
        val grid = CharArray(N * N) { ' ' }
        val ties = words.map { r.next() }
        val sorted = words.indices.sortedWith(compareBy<Int>({ -WordEngine.consonants(words[it].wordFull).length }, { ties[it] }))
        val rest = sorted.drop(4).toMutableList()
        shuffle(rest, r)
        val order = sorted.take(4) + rest
        val paths = ArrayList<Pair<Int, List<Int>>>()
        for (index in order) {
            if (paths.size >= MAX_WORDS) break
            val k = WordEngine.consonants(words[index].wordFull)
            val freeNow = grid.count { it == ' ' }
            for (attempt in 0 until 200) {
                val (dr, dc) = DIRS[r.int(DIRS.size)]
                val r0 = r.int(N); val c0 = r.int(N)
                val r1 = r0 + dr * (k.length - 1); val c1 = c0 + dc * (k.length - 1)
                if (r1 !in 0 until N || c1 !in 0 until N) continue
                val path = k.indices.map { (r0 + dr * it) * N + c0 + dc * it }
                if (path.withIndex().any { (i, p) -> grid[p] != ' ' && grid[p] != k[i] }) continue
                val newCells = path.count { grid[it] == ' ' }
                if (newCells == 0 || freeNow - newCells < key.length) continue
                path.forEachIndexed { i, p -> grid[p] = k[i] }
                paths.add(index to path)
                break
            }
            if (grid.count { it == ' ' } == key.length) break
        }
        val free = grid.indices.filter { grid[it] == ' ' }
        if (free.size != key.length || paths.size < MIN_WORDS) return null
        val mix = key.toMutableList()
        for (i in 0 until 20) {
            shuffle(mix, r)
            if (mix.joinToString("") != key) break
        }
        free.forEachIndexed { i, p -> grid[p] = mix[i] }
        val letters = String(grid)
        // Each word must read at one place only: elsewhere the player would find a "wrong" spot the app refuses.
        if (paths.any { (index, _) -> lines(letters, WordEngine.consonants(words[index].wordFull)) != 1 }) return null
        // The clues in the cards' drawn order, not the placing order.
        return letters to paths.sortedBy { it.first }.map { (index, path) -> words[index] to path }
    }

    /** How many different straight lines read `k` (either way counts: the reversed reading is another direction). */
    private fun lines(letters: String, k: String): Int {
        val found = HashSet<Set<Int>>()
        for (start in 0 until N * N) {
            for ((dr, dc) in DIRS) {
                val r0 = start / N; val c0 = start % N
                val r1 = r0 + dr * (k.length - 1); val c1 = c0 + dc * (k.length - 1)
                if (r1 !in 0 until N || c1 !in 0 until N) continue
                val path = k.indices.map { (r0 + dr * it) * N + c0 + dc * it }
                if (path.withIndex().all { (i, p) -> letters[p] == k[i] }) found.add(path.toSet())
            }
        }
        return found.size
    }
}
