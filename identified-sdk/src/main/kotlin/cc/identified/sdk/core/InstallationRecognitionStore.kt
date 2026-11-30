package cc.identified.sdk.core

import java.io.File
import java.io.IOException
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** Tokens are scoped by the server and stored under the app's no-backup directory. */
internal class InstallationRecognitionStore(private val directory: File) {
    @Serializable
    private data class Lease(val token: String, val expiresAt: Long)

    suspend fun token(scope: String, now: Long = System.currentTimeMillis()): String =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                val file = location(scope)
                val lease = runCatching { CoreJson.decodeFromString<Lease>(file.readText()) }.getOrNull()
                if (lease != null && hex.matches(lease.token) && lease.expiresAt > now && lease.expiresAt <= now + lifetime) {
                    return@synchronized lease.token
                }
                val nonce = ByteArray(32).also(SecureRandom()::nextBytes)
                    .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
                if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Recognition storage unavailable")
                val temporary = File.createTempFile(".lease", ".tmp", directory)
                try {
                    temporary.writeText(CoreJson.encodeToString(Lease.serializer(), Lease(nonce, now + lifetime)))
                    if (!temporary.renameTo(file)) throw IOException("Could not update recognition storage")
                } finally {
                    temporary.delete()
                }
                nonce
            }
        }

    suspend fun forget(scope: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val file = location(scope)
            if (file.exists() && !file.delete()) throw IOException("Could not clear recognition storage")
        }
    }

    private fun location(scope: String): File {
        require(hex.matches(scope))
        return File(directory, scope)
    }

    private companion object {
        val lock = Any()
        val hex = Regex("[a-f0-9]{64}")
        const val lifetime = 30L * 24 * 60 * 60 * 1_000
    }
}
