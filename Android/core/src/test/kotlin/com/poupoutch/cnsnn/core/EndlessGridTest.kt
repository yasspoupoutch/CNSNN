package com.poupoutch.cnsnn.core

import org.junit.Assert
import org.junit.Test

class EndlessGridTest {
    /** Same checks as every Grille du jour, on many seeds: the words, their single reading, the mystery word. */
    @Test fun everyGridFollowsTheGridRules() {
        val fallback = DefiContent.grids.toSet()
        for (seed in 0uL until 300uL) {
            val grid = EndlessGrid.make(seed)
            Assert.assertFalse("$seed", grid in fallback)
            Assert.assertEquals(36, grid.letters.length)
            Assert.assertTrue(grid.letters, grid.letters.all { it in "BCDFGHJKLMNPQRSTVWXZ" })
            Assert.assertTrue(grid.words.size in 7..12)
            Assert.assertEquals(grid.words.size, grid.words.map { it.consonants }.toSet().size)
            for ((index, word) in grid.words.withIndex()) {
                Assert.assertEquals(word.consonants, word.cells.map { grid.letter(it) }.joinToString(""))
                Assert.assertEquals(word.cells, DefiGrid.line(word.cells.first(), word.cells.last()))
                Assert.assertEquals(index, grid.match(word.cells, emptySet()))
                Assert.assertEquals(index, grid.match(word.cells.reversed(), emptySet()))
                Assert.assertTrue(word.clue.isNotBlank())
            }
            Assert.assertEquals(WordEngine.consonants(grid.mystery).toList().sorted(), grid.freeCells.map { grid.letter(it) }.sorted())
            Assert.assertTrue(grid.mysteryMatches(grid.mystery.lowercase()))
            Assert.assertTrue(grid.mystery !in grid.words.map { it.word })
            Assert.assertTrue(grid.theme in EndlessGrid.themes.map { it.label })
        }
    }

    @Test fun sameSeedSameGridAndSeedsDiffer() {
        Assert.assertEquals(EndlessGrid.make(42uL), EndlessGrid.make(42uL))
        Assert.assertEquals(300, (0uL until 300uL).map { EndlessGrid.make(it).letters }.toSet().size)
    }

    /**
     * The iPhone builds the very same grids (Tests/Core/EndlessGridTests.swift holds the same values). Built from the
     * first Grilles du jour's words, which never change, so new Classique cards don't change these values.
     */
    @Test fun sameGridsAsTheIPhone() {
        val pools = fixedPools()
        for ((seed, mystery, letters) in vectors) {
            val grid = EndlessGrid.build(seed, pools, pools.indices.map { "T$it" })!!
            Assert.assertEquals(mystery, grid.mystery)
            Assert.assertEquals(letters, grid.letters)
        }
    }

    companion object {
        /** One pool per Grille du jour among the first 9: its words and its mystery word, as cards. */
        fun fixedPools(): List<List<Card>> = DefiContent.grids.take(9).map { grid ->
            (grid.words.map { it.word to it.clue } + (grid.mystery to grid.clue)).map { (word, clue) ->
                Card(word, word, clue, Category.GENERAL, Difficulty.EASY)
            }
        }
    }

    private val vectors = listOf<Triple<ULong, String, String>>(
        Triple(0uL, "TICKET", "CFTLTTSPCTTRPRJCTRBCHCFFNNRCMKDSFLMD"),
        Triple(1uL, "CHOCOLAT", "PLLHTMSKGVRFVRGLSLCLTNNBGNTRVHBNHMMC"),
        Triple(42uL, "CHOCOLAT", "MHTPLLFBSTCKLNLNSRGHGNLVVMRBCHRMVGNT"),
        Triple(2026uL, "CHOCOLAT", "NGNRMTHGBRCHCLTRFFLLTNHCSDNMRGBSCTTC"),
        Triple(18446744073709551615uL, "COQUILLAGE", "QGCCRGCRRTCVRQVNNDLNTTHPLLTCTHBLNLRN"),
    )
}
