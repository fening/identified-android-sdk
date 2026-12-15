package cc.identified.sdk.core

import org.junit.Assert.*
import org.junit.Test

class CardRetakePolicyTest {
    @Test
    fun aCardlessPhotoMustBeRetaken() {
        assertEquals(CardPhotoCheck.RETAKE_REQUIRED, CardRetakePolicy.check(false, 0, exempt = false))
        assertEquals(CardPhotoCheck.RETAKE_REQUIRED, CardRetakePolicy.check(false, 1, exempt = false))
    }

    @Test
    fun afterTwoFailedRetakesThePhotoIsKeptForReview() {
        val check = CardRetakePolicy.check(false, CardRetakePolicy.RETAKES_BEFORE_REVIEW, exempt = false)
        assertEquals(CardPhotoCheck.KEEP_FOR_REVIEW, check)
        assertTrue(check.cardNotDetected)
    }

    @Test
    fun aPhotoWithACardIsAccepted() {
        assertEquals(CardPhotoCheck.ACCEPTED, CardRetakePolicy.check(true, 2, exempt = false))
        assertFalse(CardPhotoCheck.ACCEPTED.cardNotDetected)
    }

    @Test
    fun aStillThatCannotBeAnalysedIsNeverBlocked() {
        assertEquals(CardPhotoCheck.ACCEPTED, CardRetakePolicy.check(null, 0, exempt = false))
    }

    @Test
    fun aGhanaCardIsNotChecked() {
        assertTrue(CardRetakePolicy.isExempt("national_id", "GH"))
        assertTrue(CardRetakePolicy.isExempt("national_id", null))
        assertFalse(CardRetakePolicy.isExempt("national_id", "KE"))
        assertFalse(CardRetakePolicy.isExempt("drivers_license", "GH"))
        assertEquals(CardPhotoCheck.ACCEPTED, CardRetakePolicy.check(false, 0, exempt = true))
    }
}
