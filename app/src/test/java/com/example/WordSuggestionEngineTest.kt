package com.example

import com.example.domain.SuggestionCaseMode
import com.example.domain.WordSuggestionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordSuggestionEngineTest {

    @Test
    fun suggestPrefixInTitleCaseReturnsCapitalizedWords() {
        val suggestions = WordSuggestionEngine.suggest("hel", SuggestionCaseMode.TITLE_CASE)
        assertTrue(suggestions.isNotEmpty())
        assertTrue(suggestions.any { it == "Hello" })
        assertTrue(suggestions.all { it.first().isUpperCase() && it.drop(1).all { ch -> !ch.isUpperCase() } })
    }

    @Test
    fun suggestPrefixInAllCapsReturnsUppercaseWords() {
        val suggestions = WordSuggestionEngine.suggest("mor", SuggestionCaseMode.ALL_CAPS)
        assertTrue(suggestions.isNotEmpty())
        assertTrue(suggestions.any { it == "MORNING" })
        assertTrue(suggestions.all { it == it.uppercase() })
    }

    @Test
    fun suggestPrefixSupportsHinglishWords() {
        val suggestions = WordSuggestionEngine.suggest("ac", SuggestionCaseMode.LOWERCASE)
        assertTrue(suggestions.any { it == "acha" || it == "accha" })
    }

    @Test
    fun learnedWordsAppearAtTop() {
        WordSuggestionEngine.learnFromText("Vaishnavi Vaishnavi")
        val suggestions = WordSuggestionEngine.suggest("vai", SuggestionCaseMode.TITLE_CASE)
        assertEquals("Vaishnavi", suggestions.first())
    }

    @Test
    fun emptyOrSymbolPrefixReturnsNoSuggestions() {
        assertTrue(WordSuggestionEngine.suggest("", SuggestionCaseMode.TITLE_CASE).isEmpty())
        assertTrue(WordSuggestionEngine.suggest("12", SuggestionCaseMode.TITLE_CASE).isEmpty())
    }
}
