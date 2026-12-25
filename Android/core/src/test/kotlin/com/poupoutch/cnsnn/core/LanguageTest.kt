package com.poupoutch.cnsnn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.0: the English cards and the language of Sprint and Survie (same checks as Tests/Core/LanguageTests.swift). */
class LanguageTest {
    @Test fun englishCardsAreReady() {
        val cards = EnglishCards.all
        assertTrue(cards.size >= 2000)
        assertEquals(cards.size, cards.map { it.id }.toSet().size)
        for (card in cards) {
            assertTrue(card.id, card.id.startsWith("en-"))
            assertTrue(card.wordFull, WordEngine.consonants(card.wordFull).isNotEmpty())
            assertTrue(card.wordFull, WordEngine.vowels(card.wordFull).isNotEmpty())
            assertTrue(card.wordFull, card.category != Category.FOOTBALL)
        }
        val french = ModeCatalogue.cards.map { it.id }.toSet()
        assertTrue(cards.none { it.id in french })
    }

    @Test fun sprintAndSurvieDrawTheChosenLanguage() {
        assertTrue(SprintGame(7uL, language = GameLanguage.EN).card!!.id.startsWith("en-"))
        assertTrue(SurvivalGame(7uL, language = GameLanguage.EN).card!!.id.startsWith("en-"))
        assertFalse(SprintGame(7uL).card!!.id.startsWith("en-"))
        // The same first card as the iPhone from the same seed.
        assertEquals(ModeCatalogue.english.size, EnglishCards.all.size)
        val english = SurvivalGame(7uL, language = GameLanguage.EN)
        english.skip()
        val copy = ProgressJson.decodeFromString(SurvivalGame.serializer(), ProgressJson.encodeToString(SurvivalGame.serializer(), english))
        assertEquals(GameLanguage.EN, copy.language)
        assertTrue(copy.card!!.id.startsWith("en-"))
        // A game saved before 2.0 has no language: it stays French.
        val french = ProgressJson.encodeToString(SprintGame.serializer(), SprintGame(7uL)).replace(",\"language\":\"fr\"", "")
        assertEquals(GameLanguage.FR, ProgressJson.decodeFromString(SprintGame.serializer(), french).language)
    }

    @Test fun englishDoubleSensAndPhrases() {
        assertTrue(EnglishDuos.all.size >= 30)
        for (duo in EnglishDuos.all) {
            assertEquals(duo.id, WordEngine.consonants(duo.first.word), WordEngine.consonants(duo.second.word))
            assertTrue(duo.id, duo.id.startsWith("en-duo-"))
        }
        assertTrue(DuoGame(3uL, language = GameLanguage.EN).duos.all { it.id.startsWith("en-duo-") })
        assertTrue(DuoGame(3uL).duos.none { it.id.startsWith("en-") })
        assertTrue(DefiContent.englishPhrases.size >= 50)
        assertTrue(DefiContent.englishGrids.size >= 50)
    }

    @Test fun storedLanguage() {
        assertEquals(GameLanguage.FR, GameLanguage.stored(null))
        assertEquals(GameLanguage.EN, GameLanguage.stored("en"))
        assertEquals(GameLanguage.FR, GameLanguage.stored("xx"))
        assertEquals(GameLanguage.EN, GameLanguage.resolve(null, "en"))
        assertEquals(GameLanguage.FR, GameLanguage.resolve(null, "fr"))
        assertEquals(GameLanguage.FR, GameLanguage.resolve(null, "es"))
        assertEquals(GameLanguage.FR, GameLanguage.resolve(null, null))
        assertEquals(GameLanguage.FR, GameLanguage.resolve("fr", "en"))
    }
}
