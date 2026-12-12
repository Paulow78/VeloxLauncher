package com.paulow.veloxlauncher.data

import android.content.ComponentName
import android.os.UserHandle
import java.text.Normalizer
import java.util.Locale

data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
    val userHandle: UserHandle,
    val normalizedLabel: String = SearchMatcher.normalize(label),
    val firstLetter: String = computeFirstLetter(label)
) {
    val componentKey: String
        get() = "$packageName/$activityName"

    val componentName: ComponentName
        get() = ComponentName(packageName, activityName)

    companion object {
        fun computeFirstLetter(label: String): String {
            val clean = SearchMatcher.normalize(label).trim()
            val c = clean.firstOrNull()?.uppercaseChar() ?: '#'
            return if (c in 'A'..'Z') c.toString() else "#"
        }
    }
}

object SearchMatcher {
    private val DIACRITICS = Regex("\\p{InCombiningDiacriticalMarks}+")

    fun normalize(input: String): String {
        val decomposed = Normalizer.normalize(input.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return DIACRITICS.replace(decomposed, "").trim()
    }

    /**
     * Scores a candidate app label against a normalized query.
     * Higher score = better match; null = no match.
     * Priority: exact > prefix > word-boundary > acronym > substring.
     */
    fun score(normalizedLabel: String, normalizedQuery: String, packageName: String = ""): Int? {
        if (normalizedQuery.isEmpty()) return 0
        if (normalizedLabel == normalizedQuery) return 1000
        if (normalizedLabel.startsWith(normalizedQuery)) {
            return 800 - (normalizedLabel.length - normalizedQuery.length).coerceAtMost(200)
        }

        val words = normalizedLabel.split(' ', '-', '_', '.')
            .filter { it.isNotEmpty() }

        // Word-start match (e.g. "store" matches "Play Store")
        if (words.any { it.startsWith(normalizedQuery) }) {
            return 600 - normalizedLabel.length.coerceAtMost(150)
        }

        // Acronym match (e.g. "ps" matches "Play Store", "wa" matches "WhatsApp")
        if (normalizedQuery.length >= 2 && words.size >= normalizedQuery.length) {
            val acronym = words.map { it.first() }.joinToString("")
            if (acronym.startsWith(normalizedQuery)) {
                return 450
            }
        }

        // Substring match
        val idx = normalizedLabel.indexOf(normalizedQuery)
        if (idx >= 0) {
            return 300 - idx.coerceAtMost(100)
        }

        // Package fallback (e.g. "miui" or "chrome")
        if (packageName.isNotEmpty() && packageName.lowercase(Locale.ROOT).contains(normalizedQuery)) {
            return 100
        }

        return null
    }
}
