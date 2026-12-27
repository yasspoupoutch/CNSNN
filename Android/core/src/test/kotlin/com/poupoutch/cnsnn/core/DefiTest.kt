package com.poupoutch.cnsnn.core

import org.junit.Assert
import org.junit.Test

private fun assertEquals(expected: Any?, actual: Any?, message: String? = null) = Assert.assertEquals(message, expected, actual)
private fun assertTrue(value: Boolean, message: String? = null) = Assert.assertTrue(message, value)
private fun assertFalse(value: Boolean) = Assert.assertFalse(value)
private fun assertNull(value: Any?, message: String? = null) = Assert.assertNull(message, value)

class DefiTest {
    private val all = DefiContent.grids + DefiContent.dated.values.map { it.first }

    @Test fun everyGridHoldsItsWordsAndTheMysteryWord() {
        for (grid in all) {
            assertEquals(36, grid.letters.length, grid.mystery)
            assertTrue(grid.letters.all { it in "BCDFGHJKLMNPQRSTVWXZ" }, grid.mystery)
            for ((index, word) in grid.words.withIndex()) {
                assertEquals(word.consonants, word.cells.map { grid.letter(it) }.joinToString(""), word.word)
                assertEquals(word.cells, DefiGrid.line(word.cells.first(), word.cells.last()), word.word)
                // Swiped either way, the word is found, and only once.
                assertEquals(index, grid.match(word.cells, emptySet()), word.word)
                assertEquals(index, grid.match(word.cells.reversed(), emptySet()), word.word)
                assertNull(grid.match(word.cells, setOf(index)), word.word)
            }
            assertEquals(WordEngine.consonants(grid.mystery).toList().sorted(), grid.freeCells.map { grid.letter(it) }.sorted(), grid.mystery)
            assertTrue(grid.mysteryMatches(grid.mystery.lowercase()))
            assertTrue(grid.words.size in 7..12, grid.mystery)
        }
    }

    @Test fun linesAreStraight() {
        assertEquals(listOf(0, 1, 2), DefiGrid.line(0, 2))
        assertEquals(listOf(0, 7, 14), DefiGrid.line(0, 14))
        assertEquals(listOf(5, 10, 15), DefiGrid.line(5, 15))
        assertEquals(listOf(30, 24, 18), DefiGrid.line(30, 18))
        assertNull(DefiGrid.line(0, 8))
    }

    @Test fun scheduleWalksTheListsAndKeepsTheHolidays() {
        assertEquals(DefiContent.grids[0], DefiSchedule.grid(DefiSchedule.START))
        assertEquals(DefiContent.grids[1], DefiSchedule.grid("2026-12-08"))
        assertEquals(DefiContent.phrases[0], DefiSchedule.phrase(DefiSchedule.START))
        assertEquals("CHEMINÉE", DefiSchedule.grid("2026-12-25").mystery)
        assertEquals("Noël au balcon, Pâques au tison", DefiSchedule.phrase("2026-12-24").text)
        assertEquals(DefiContent.grids.last(), DefiSchedule.grid("2026-12-06"))
    }

    /** Jamais la même grille ni la même phrase deux jours de suite (Yasin, 25 déc. 2026 : Noël les avait répétées).
     *  Seuls les jours de fête déjà livrés en 1.7.1 restent tolérés, pour garder un seul classement ces jours-là. */
    @Test fun noGridNorPhraseTwoDaysInARow() {
        val shipped = setOf("2026-12-25", "2027-01-01")
        var previous = DefiSchedule.START
        for (offset in 1L..800L) {
            val day = DailySchedule.shift(DefiSchedule.START, offset)
            if (day !in shipped) {
                assertTrue(DefiSchedule.grid(day).mystery != DefiSchedule.grid(previous).mystery, "grille répétée le $day")
                assertTrue(DefiSchedule.phrase(day).text != DefiSchedule.phrase(previous).text, "phrase répétée le $day")
            }
            previous = day
        }
    }

    @Test fun phraseBoardAndAnswer() {
        val phrase = DefiPhrase("Petit à petit, l'oiseau fait son nid", "Avec de la patience, on finit par y arriver")
        assertEquals("PTT – PTT LS FT SN ND", phrase.shown)
        assertEquals(7, phrase.wordCount)
        assertTrue(phrase.matches("petit a petit loiseau fait son nid"))
        assertFalse(phrase.matches("petit a petit"))
        assertEquals("PETIT À PTT LS FT SN ND", phrase.hinted(2))
        for (p in DefiContent.phrases) assertTrue(p.matches(p.text))
    }

    @Test fun progressStepsStreakAndRewards() {
        val day = "2026-12-09"
        var progress = Progress(attempts = listOf(Attempt(cardID = "x", mode = GameMode.DAILY, correct = true, timeMs = 1000, points = 0, date = java.time.Instant.EPOCH, dailyKey = day)))
        assertEquals(listOf(true, false, false), DefiProgress.steps(progress, day))
        progress = progress.copy(defi = mapOf(day to DefiDay(DefiResult(60_000), DefiResult(30_000, 1))))
        assertTrue(DefiProgress.complete(progress, day))
        assertEquals(1, DefiProgress.streak(progress, day))
        assertEquals(1, DefiProgress.streak(progress, "2026-12-10"))
        assertEquals(0, DefiProgress.streak(progress, "2026-12-11"))
        assertEquals(1, DefiProgress.completedDays(progress))
        assertEquals(VowelColor.MINT, VowelColor.next(1))
        assertEquals("2026-12-07", DefiProgress.week(day).first())
        assertEquals("2026-12-13", DefiProgress.week(day).last())
        val merged = DefiDay(DefiResult(50_000)).merged(DefiDay(DefiResult(40_000), DefiResult(10_000)))
        assertEquals(40_000, merged.grid?.timeMs)
        assertEquals(10_000, merged.phrase?.timeMs)
        val round = Progress.fromJson(progress.toJson())
        assertEquals(progress.defi, round.defi)
    }

    @Test fun rankOrdersTheDayThenTheTime() {
        val a = DefiSchedule.rank("2026-12-09", 45_000)!!
        val b = DefiSchedule.rank("2026-12-09", 46_000)!!
        val c = DefiSchedule.rank("2026-12-10", 4_000)!!
        assertTrue(a < b && b < c)
        assertEquals(DefiSchedule.dayBase("2026-12-09")!! + 45_000, a)
    }

    @Test fun wordHintSkipsWordsAlreadyTyped() {
        val phrase = DefiPhrase("La vérité sort de la bouche des enfants", "")
        assertEquals(1, phrase.rightWords("LA"))
        assertEquals(2, phrase.rightWords("la verite s"))
        assertEquals(0, phrase.rightWords("LE"))
        // Typed "LA": the first word hint gives VÉRITÉ, not LA again.
        assertEquals(2, phrase.nextWords(0, "LA"))
        assertEquals(1, phrase.nextWords(0, ""))
        assertEquals(3, phrase.nextWords(2, "LA"))
        assertEquals(8, phrase.nextWords(8, "LA"))
    }
}
