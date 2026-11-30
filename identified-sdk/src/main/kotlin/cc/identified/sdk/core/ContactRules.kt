package cc.identified.sdk.core

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal enum class ContactChannel(val key: String, val check: String, val screen: FlowScreen, val route: Destination) {
    EMAIL("email", CheckType.contactEmail, FlowScreen.CONTACT_EMAIL, Destination.ContactEmail),
    PHONE("phone", CheckType.contactPhone, FlowScreen.CONTACT_PHONE, Destination.ContactPhone);

    fun normalizedDestination(value: String): String? {
        val trimmed = value.trim()
        if (this == EMAIL) return trimmed.takeIf(ContactRules::validEmail)
        val number = trimmed.filterNot { it.isWhitespace() || it in "()-" }
        return number.takeIf(internationalPhone::matches)
    }

    companion object {
        private val internationalPhone = Regex("""^\+[1-9][0-9]{6,14}$""")

        fun required(checks: List<String>) = entries.filter { it.check in checks }
    }
}

internal object ContactRules {
    const val resendDelayMillis = 30_000L

    fun validEmail(value: String): Boolean {
        val clean = value.trim()
        if (clean.length > 254 || clean.any(Char::isWhitespace)) return false
        val parts = clean.split('@')
        return parts.size == 2 && parts[0].isNotEmpty() && '.' in parts[1] && !parts[1].endsWith('.')
    }

    fun validCode(value: String): Boolean = value.length == 6 && value.all { it in '0'..'9' }

    fun normalizedCode(value: String): String = buildString {
        for (character in value) {
            val digit = Character.digit(character, 10)
            if (digit in 0..9 && length < 6) append('0' + digit)
        }
    }

    fun expiryMillis(value: String): Long? = try {
        val withoutFraction = value.replace(Regex("\\.\\d+Z$"), "Z")
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssX", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }.parse(withoutFraction)?.time
    } catch (_: Exception) { null }
}
