package cc.identified.sdk.core

import org.junit.Assert.*
import org.junit.Test

class ContactRulesTest {
    @Test fun validatesEmailAndSixDigitCode() {
        assertTrue(ContactRules.validEmail(" person@example.test "))
        assertFalse(ContactRules.validEmail("bad address@example.test"))
        assertFalse(ContactRules.validEmail("missing-at"))
        assertTrue(ContactRules.validCode("012345"))
        assertFalse(ContactRules.validCode("12345A"))
        assertEquals("012345", ContactRules.normalizedCode("٠١٢٣٤٥"))
        assertEquals("123456", ContactRules.normalizedCode("1 2 3 4 5 6 7"))
    }

    @Test fun parsesServerExpiryWithFractionalSeconds() {
        assertEquals(1795466040000L, ContactRules.expiryMillis("2026-11-23T20:34:00.123456789Z"))
        assertNull(ContactRules.expiryMillis("not a date"))
    }
}
