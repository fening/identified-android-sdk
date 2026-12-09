package cc.identified.sdk.capture

import cc.identified.sdk.core.IDDetailsInput
import java.text.Normalizer
import java.util.Locale

/** Extracts a personal PIN from OCR text, never a positionally inferred MRZ document number. */
internal object GhanaPinText {
    private val dash = Regex("[\\p{Pd}−]")
    private val inlineSpace = Regex("[ \\t]")
    private val printedPin = Regex("(?<![A-Z0-9])GHA[ \\t-]*([0-9](?:[ \\t]*[0-9]){8})[ \\t-]*([A-Z0-9])(?![A-Z0-9])")
    private val compactPin = Regex("GHA[0-9]{9}[A-Z0-9]")
    private val td1Line = Regex("[A-Z0-9<]{30}")
    private val firstLineStart = Regex("^[IAC][A-Z<]GHA")
    private val secondLineStart = Regex("^[0-9]{7}[MFX<][0-9]{7}")
    private val uncertainFillers = Regex("([0-9]{7}[MFX<][0-9]{7}[A-Z<]{3})[<IKL]{9,13}([0-9])")
    private val weights = intArrayOf(7, 3, 1)

    fun extract(text: String): String? {
        val lines = Normalizer.normalize(text, Normalizer.Form.NFKC)
            .uppercase(Locale.ROOT).replace(dash, "-").lines()
        val compactLines = lines.map { it.replace(inlineSpace, "") }
        val pins = mutableSetOf<String>()
        for ((index, line) in lines.withIndex()) {
            // OCR may drop TD1 fillers. The nationality code beside optional digits is not a PIN.
            val compact = compactLines[index]
            if ('<' in line || secondLineStart.containsMatchIn(compact) ||
                (td1Line.matches(compact) && firstLineStart.containsMatchIn(compact))
            ) continue

            printedPin.findAll(line).mapTo(pins) { match -> IDDetailsInput.formatGhanaCardPin(match.value) }
        }
        for ((first, second) in compactLines.filter { it.isNotEmpty() }.zipWithNext()) {
            if (!td1Line.matches(first) || !firstLineStart.containsMatchIn(first)) continue
            // I, K and L can be OCR mistakes for TD1 filler markers. Accept the normalized
            // candidate only if the composite check digit still validates.
            val restored = uncertainFillers.matchEntire(second)?.let { match ->
                match.groupValues[1] + "<".repeat(11) + match.groupValues[2]
            }
            if (!validComposite(first, second) && (restored == null || !validComposite(first, restored))) continue

            // The first nine MRZ characters after the issuer hold the document serial.
            // An explicit GHA-prefixed person number may appear in the optional field.
            first.substring(15).split('<').filter { compactPin.matches(it) }
                .mapTo(pins, IDDetailsInput::formatGhanaCardPin)
        }
        return pins.singleOrNull()
    }

    private fun validComposite(first: String, second: String): Boolean {
        if (!td1Line.matches(second) || !secondLineStart.containsMatchIn(second)) return false
        val characters = first.substring(5) + second.substring(0, 7) + second.substring(8, 15) + second.substring(18, 29)
        val sum = characters.withIndex().sumOf { (index, character) ->
            val value = if (character == '<') 0 else character.digitToInt(36)
            value * weights[index % weights.size]
        }
        return second.last().digitToIntOrNull() == sum % 10
    }
}
