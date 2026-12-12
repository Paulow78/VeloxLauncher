package com.paulow.veloxlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MathEvaluatorTest {

    @Test
    fun evaluate_handlesBasicAndPrecedence() {
        assertEquals("360", MathEvaluator.evaluate("24*15"))
        assertEquals("22", MathEvaluator.evaluate("2+4*5"))
        assertEquals("30", MathEvaluator.evaluate("(2+4)*5"))
        assertEquals("37.5", MathEvaluator.evaluate("75/2"))
    }

    @Test
    fun evaluate_handlesFrenchCommaAndSymbols() {
        assertEquals("10.5", MathEvaluator.evaluate("3,5×3"))
        assertEquals("25", MathEvaluator.evaluate("100÷4"))
    }

    @Test
    fun evaluate_rejectsPlainAppNamesAndDivisionByZero() {
        assertNull(MathEvaluator.evaluate("whatsapp"))
        assertNull(MathEvaluator.evaluate("10/0"))
        assertNull(MathEvaluator.evaluate("42"))
    }
}
