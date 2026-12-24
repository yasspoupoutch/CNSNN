package com.poupoutch.cnsnn.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The language of the words (2.0), same as Core/Language.swift. French is the game as it has always been;
 * English plays the English cards in Classique, Sprint and Survie, and its own Mot du jour, rankings and
 * Sprint ranking, apart from the French ones (Yasin 24 Dec: en_ collections, a progress of its own).
 * Duels and tournaments stay French for now.
 */
@Serializable
enum class GameLanguage(val code: String, val title: String) {
    @SerialName("fr") FR("fr", "Français"),
    @SerialName("en") EN("en", "English");

    /** The built-in cards of this language, for Classique. */
    val builtInCards: List<Card> get() = when (this) {
        FR -> SeedCards.all + ExtraCards.all
        EN -> EnglishCards.all
    }

    companion object {
        /** The language stored on this device, French when none was chosen or the value is unknown. */
        fun stored(value: String?): GameLanguage = entries.firstOrNull { it.code == value } ?: FR
        /** The phone's language when the player never chose one (Yasin, 24 Dec): English phones play in English. */
        fun phone(language: String?): GameLanguage = if (language?.lowercase()?.startsWith("en") == true) EN else FR
        /** The player's choice if any, else the phone's language. */
        fun resolve(stored: String?, phoneLanguage: String?): GameLanguage = entries.firstOrNull { it.code == stored } ?: phone(phoneLanguage)
    }
}
