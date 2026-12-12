package com.paulow.veloxlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchMatcherTest {

    @Test
    fun normalize_stripsFrenchAccentsAndCase() {
        assertEquals("telephone", SearchMatcher.normalize("Téléphone"))
        assertEquals("parametres", SearchMatcher.normalize("Paramètres"))
        assertEquals("meteo", SearchMatcher.normalize("Météo"))
    }

    @Test
    fun score_ranksExactAbovePrefixAboveWordAboveSubstring() {
        val exact = SearchMatcher.score("chrome", "chrome")!!
        val prefix = SearchMatcher.score("chromium", "chrome")
        val prefix2 = SearchMatcher.score("chrome beta", "chrome")!!
        val word = SearchMatcher.score("google chrome", "chrome")!!
        val sub = SearchMatcher.score("mychromecast", "chrome")!!

        assertNull(prefix)
        assertTrue(exact > prefix2)
        assertTrue(prefix2 > word)
        assertTrue(word > sub)
    }

    @Test
    fun score_matchesFrenchAccentedLabels() {
        val normLabel = SearchMatcher.normalize("Téléphone")
        val normQuery = SearchMatcher.normalize("tel")
        val score = SearchMatcher.score(normLabel, normQuery)
        assertNotNull(score)
        assertTrue(score!! >= 600)
    }

    @Test
    fun score_matchesAcronyms() {
        val normLabel = SearchMatcher.normalize("Play Store")
        val score = SearchMatcher.score(normLabel, "ps")
        assertNotNull(score)
        assertTrue(score!! >= 400)
    }

    @Test
    fun score_matchesPackageFallback() {
        val score = SearchMatcher.score("galerie", "miui", "com.miui.gallery")
        assertNotNull(score)
        assertEquals(100, score)
    }
}
