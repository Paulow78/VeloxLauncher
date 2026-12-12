package com.paulow.veloxlauncher.data

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Lightweight recursive-descent calculator for instant math evaluation in the app drawer search bar.
 * Supports +, -, *, /, x, ×, ÷, %, parentheses, and decimal numbers (comma or dot).
 */
object MathEvaluator {

    private val HAS_OPERATOR = Regex("[+\\-*/x×÷%]")
    private val ALLOWED_CHARS = Regex("^[0-9.,+\\-*/x×÷%()\\s]+$")

    fun evaluate(rawInput: String): String? {
        val cleaned = rawInput.trim()
            .replace(',', '.')
            .replace('×', '*')
            .replace('x', '*')
            .replace('X', '*')
            .replace('÷', '/')
            .replace(" ", "")

        if (cleaned.length < 3) return null
        if (!HAS_OPERATOR.containsMatchIn(cleaned)) return null
        if (!ALLOWED_CHARS.matches(cleaned)) return null

        return try {
            val parser = Parser(cleaned)
            val result = parser.parseExpression()
            if (parser.pos != cleaned.length || result.isNaN() || result.isInfinite()) {
                return null
            }
            formatResult(result)
        } catch (_: Throwable) {
            null
        }
    }

    private fun formatResult(value: Double): String {
        val bd = BigDecimal.valueOf(value)
            .setScale(6, RoundingMode.HALF_UP)
            .stripTrailingZeros()
        return bd.toPlainString()
    }

    private class Parser(private val s: String) {
        var pos = 0

        fun parseExpression(): Double {
            var x = parseTerm()
            while (pos < s.length) {
                when (s[pos]) {
                    '+' -> {
                        pos++
                        x += parseTerm()
                    }
                    '-' -> {
                        pos++
                        x -= parseTerm()
                    }
                    else -> return x
                }
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (pos < s.length) {
                when (s[pos]) {
                    '*' -> {
                        pos++
                        x *= parseFactor()
                    }
                    '/' -> {
                        pos++
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException("Division by zero")
                        x /= d
                    }
                    '%' -> {
                        pos++
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException("Modulo by zero")
                        x %= d
                    }
                    else -> return x
                }
            }
            return x
        }

        private fun parseFactor(): Double {
            if (pos >= s.length) throw IllegalArgumentException("Unexpected end")
            when (s[pos]) {
                '+' -> {
                    pos++
                    return parseFactor()
                }
                '-' -> {
                    pos++
                    return -parseFactor()
                }
                '(' -> {
                    pos++
                    val x = parseExpression()
                    if (pos >= s.length || s[pos] != ')') {
                        throw IllegalArgumentException("Missing closing paren")
                    }
                    pos++
                    return x
                }
            }

            val start = pos
            var dotSeen = false
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) {
                if (s[pos] == '.') {
                    if (dotSeen) throw IllegalArgumentException("Multiple dots")
                    dotSeen = true
                }
                pos++
            }
            if (start == pos) throw IllegalArgumentException("Expected number")
            return s.substring(start, pos).toDouble()
        }
    }
}
