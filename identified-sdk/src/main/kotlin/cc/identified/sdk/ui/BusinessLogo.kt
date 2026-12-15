package cc.identified.sdk.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Loads the business logo for the header. The URL is public and versioned (a new upload
 * changes it), so a small in-memory cache keyed by URL is enough: the header is redrawn on
 * every screen and should not refetch. No credentials, cookies or redirects.
 */
internal object BusinessLogoLoader {
    private const val MAX_BYTES = 2L * 1024 * 1024
    private val cache = LruCache<String, Bitmap>(8)
    private val client = OkHttpClient.Builder()
        .cookieJar(CookieJar.NO_COOKIES)
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    fun cached(url: String): Bitmap? = cache.get(url)

    suspend fun load(url: String): Bitmap? {
        cache.get(url)?.let { return it }
        val address = url.toHttpUrlOrNull()?.takeIf { it.username.isEmpty() && it.password.isEmpty() } ?: return null
        val bitmap = withContext(Dispatchers.IO) {
            try {
                client.newCall(Request.Builder().url(address).build()).execute().use { response ->
                    val body = response.body ?: return@use null
                    if (!response.isSuccessful || body.contentLength() > MAX_BYTES) return@use null
                    val source = body.source()
                    if (source.request(MAX_BYTES + 1)) return@use null
                    val bytes = source.readByteArray()
                    // A 24dp tile needs nothing near a 4096px original.
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    while (bounds.outWidth / (sample * 2) >= 192 && bounds.outHeight / (sample * 2) >= 192) sample *= 2
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                }
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        } ?: return null
        cache.put(url, bitmap)
        return bitmap
    }
}
