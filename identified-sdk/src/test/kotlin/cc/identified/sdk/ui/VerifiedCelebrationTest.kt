package cc.identified.sdk.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keyframes from the mockup's "Verified shield" (identified-ui-white.html). */
class VerifiedCelebrationTest {
    @Test fun startsHiddenAndSettles() {
        assertEquals(0.0, VerifiedCelebration.burst(0.0).first, 1e-9)
        assertEquals(-40.0, VerifiedCelebration.burst(0.0).second, 1e-9)
        assertEquals(0.0, VerifiedCelebration.shield(0.2), 1e-9)
        assertEquals(0.0, VerifiedCelebration.tick(0.5), 1e-9)
        assertEquals(0.0, VerifiedCelebration.bit(1.0).opacity, 1e-9)
        val end = VerifiedCelebration.DURATION.toDouble()
        assertEquals(1.0, VerifiedCelebration.burst(end).first, 1e-9)
        assertEquals(0.0, VerifiedCelebration.burst(end).second, 1e-9)
        assertEquals(1.0, VerifiedCelebration.shield(end), 1e-9)
        assertEquals(1.0, VerifiedCelebration.tick(end), 1e-9)
        assertEquals(0.0, VerifiedCelebration.bit(end).opacity, 1e-9)
    }

    @Test fun shieldOvershootsAndConfettiShows() {
        assertEquals(1.12, VerifiedCelebration.shield(0.9), 1e-9)
        assertEquals(1.0, VerifiedCelebration.bit(2.0).opacity, 1e-9)
        assertTrue(VerifiedCelebration.burst(0.4).first > 1)
    }
}
