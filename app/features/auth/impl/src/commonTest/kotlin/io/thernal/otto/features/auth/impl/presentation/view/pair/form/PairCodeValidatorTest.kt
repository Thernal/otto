package io.thernal.otto.features.auth.impl.presentation.view.pair.form

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PairCodeValidatorTest {
    @Test
    fun `a person's invitation is a link to add, and pairs nothing`() {
        assertEquals(true, PairCodeValidator.isAddLink(" otto://join?code=$CODE&kid=$KID"))
        assertNull(PairCodeValidator.codeOf("otto://join?code=$CODE&kid=$KID"))
    }

    @Test
    fun `a bare code is the code`() {
        assertEquals(CODE, PairCodeValidator.codeOf(" $CODE "))
    }

    @Test
    fun `the QR link gives its code`() {
        assertEquals(CODE, PairCodeValidator.codeOf("otto://pair?code=$CODE"))
    }

    @Test
    fun `a link with more parameters still gives its code`() {
        assertEquals(CODE, PairCodeValidator.codeOf("otto://pair?v=1&code=$CODE"))
    }

    @Test
    fun `the QR link gives the Mac's key id and a bare code none`() {
        assertEquals(KID, PairCodeValidator.kidOf("otto://pair?code=$CODE&kid=$KID"))
        assertEquals(CODE, PairCodeValidator.codeOf("otto://pair?code=$CODE&kid=$KID"))
        assertNull(PairCodeValidator.kidOf(CODE))
        assertNull(PairCodeValidator.kidOf("otto://pair?code=$CODE"))
        assertNull(PairCodeValidator.kidOf("otto://pair?code=$CODE&kid=short"))
        assertNull(PairCodeValidator.kidOf("https://example.com/pair?code=$CODE&kid=$KID"))
    }

    @Test
    fun `a short or foreign text is no code`() {
        assertNull(PairCodeValidator.codeOf("K7Q4XP"))
        assertNull(PairCodeValidator.codeOf("https://example.com/pair?code=$CODE"))
        assertNull(PairCodeValidator.codeOf("q3xV9mZr0bTk2LwYp8nHc+"))
    }
}

private const val CODE = "q3xV9mZr0bTk2LwYp8nHcA"
private const val KID = "UHT9krFuwzMbIf4SSs3gnQ"
