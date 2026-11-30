package cc.identified.sdk.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class InstallationRecognitionStoreTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun reusesOnlyCurrentTokensForTheSameScope() = runBlocking<Unit> {
        val directory = temp.newFolder()
        val store = InstallationRecognitionStore(directory)
        val scope = "ab".repeat(32)
        val now = 1_800_000_000_000L
        val token = store.token(scope, now)
        assertTrue(Regex("[a-f0-9]{64}").matches(token))
        assertEquals(token, store.token(scope, now + 1_000L))
        assertNotEquals(token, store.token("cd".repeat(32), now))
        val renewed = store.token(scope, now + 30L * 24 * 60 * 60 * 1_000)
        assertNotEquals(token, renewed)
        store.forget(scope)
        store.forget(scope)
        assertFalse(directory.resolve(scope).exists())
    }
}
