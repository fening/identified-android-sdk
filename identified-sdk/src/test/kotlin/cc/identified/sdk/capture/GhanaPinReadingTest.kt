package cc.identified.sdk.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GhanaPinReadingTest {
    private val pin = "GHA-123456789-0"
    private val otherPin = "GHA-123456789-A"

    @Test fun extractsThePrintedPersonalNumberWithOrWithoutDashes() {
        listOf(
            "Personal ID Number\nGHA-123456789-0",
            "PERSONAL ID NO. GHA1234567890",
            "PERSONAL ID NO. ＧＨＡ1234567890",
            "PERSONAL ID NO. gha – 123 456 789 − 0",
            "GHA123456789-0",
        ).forEach { assertEquals(pin, GhanaPinText.extract(it)) }
        assertEquals(otherPin, GhanaPinText.extract("GHA123456789A"))
        assertEquals(pin, GhanaPinText.extract("$pin\n$pin"))
    }

    @Test fun rejectsBarePartialOverlongOrAmbiguousCandidates() {
        listOf(
            "1234567890",
            "GHA-12345678-0",
            "GHA-123456789-01",
            "XXGHA1234567890",
            "9001011F3401011 GHA 1234567890",
            "$pin\n$otherPin",
        ).forEach { assertNull(GhanaPinText.extract(it)) }
    }

    @Test fun acceptsOnlyExplicitOptionalGhaDataFromAValidTd1Mrz() {
        val first = "IDGHAAB12345671GHA1234567890<<"
        val second = "9001011F3401011GHA<<<<<<<<<<<"
        assertEquals(pin, GhanaPinText.extract("$first\n${second}6\nSAMPLE<<APPLICANT<<<<<<<<<<<<<"))
        assertEquals(pin, GhanaPinText.extract("$first\n\n9001011F3401011GHA<<<<LLLKLLL<L6"))
        assertNull(GhanaPinText.extract("$first\n${second}3"))
        assertNull(GhanaPinText.extract("IDGHAAB12345671<<<<<<<<<<<<<<<\n${second}4"))
        assertNull(GhanaPinText.extract("IDGHAAB123456711234567890<<<<<\n${second}1"))
        assertNull(GhanaPinText.extract("IDGHAAB12345671GHA1234567890IK\n${second}3"))
        assertNull(GhanaPinText.extract("$otherPin\n$first\n${second}6"))
    }

    @Test fun automaticReadingRequiresTwoConsecutiveMatchingFrames() {
        val reading = GhanaPinReading()
        assertEquals(GhanaPinReading.Mode.AUTOMATIC, reading.takeFrame(0))
        assertNull(reading.finish(pin))
        assertNull(reading.takeFrame(449))
        assertEquals(GhanaPinReading.Mode.AUTOMATIC, reading.takeFrame(450))
        assertNull(reading.finish(null))
        assertEquals(GhanaPinReading.Mode.AUTOMATIC, reading.takeFrame(900))
        assertNull(reading.finish(pin))
        assertEquals(GhanaPinReading.Mode.AUTOMATIC, reading.takeFrame(1350))
        assertNull(reading.finish(otherPin))
        assertEquals(GhanaPinReading.Mode.AUTOMATIC, reading.takeFrame(1800))
        assertEquals(otherPin, reading.finish(otherPin))
    }

    @Test fun fallbackSlowsAutomaticReadingWithoutStoppingIt() {
        val reading = GhanaPinReading()
        assertFalse(reading.requestManual())
        assertEquals(GhanaPinReading.Mode.AUTOMATIC, reading.takeFrame(6800))
        assertNull(reading.finish(pin))
        reading.offerFallback()
        assertTrue(reading.fallback)
        assertNull(reading.takeFrame(7699))
        assertEquals(GhanaPinReading.Mode.AUTOMATIC, reading.takeFrame(7700))
        assertEquals(pin, reading.finish(pin))
    }

    @Test fun manualReadingTakesOverAndIgnoresAFrameAlreadyInFlight() {
        val reading = GhanaPinReading()
        assertEquals(GhanaPinReading.Mode.AUTOMATIC, reading.takeFrame(0))
        assertNull(reading.finish(pin))
        reading.offerFallback()
        assertEquals(GhanaPinReading.Mode.AUTOMATIC, reading.takeFrame(900))
        assertTrue(reading.requestManual())
        assertFalse(reading.requestManual())
        assertNull(reading.takeFrame(901))
        assertNull(reading.finish(pin))
        assertEquals(GhanaPinReading.Mode.MANUAL, reading.takeFrame(902))
        assertNull(reading.finish(null))
        assertFalse(reading.readingManually)
        assertNull(reading.takeFrame(3000))
        assertTrue(reading.requestManual())
        assertEquals(GhanaPinReading.Mode.MANUAL, reading.takeFrame(3001))
        assertEquals(otherPin, reading.finish(otherPin))
    }
}
