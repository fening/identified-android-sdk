package cc.identified.sdk.core

import java.util.Date
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test

/** The issuing-country list and number rules, kept in step with the web's idCountries.ts. */
class IdCountriesTest {
    @Test
    fun ghanaPinFormattingSupportsTypingAndPasting() {
        assertEquals("", IDDetailsInput.formatGhanaCardPin(""))
        assertEquals("G", IDDetailsInput.formatGhanaCardPin("g"))
        assertEquals("GHA", IDDetailsInput.formatGhanaCardPin("gha-"))
        assertEquals("GHA-1", IDDetailsInput.formatGhanaCardPin("1"))
        assertEquals("GHA-123456789", IDDetailsInput.formatGhanaCardPin("GHA-123456789"))
        assertEquals("GHA-123456789-0", IDDetailsInput.formatGhanaCardPin("GHA-1234567890"))
        assertEquals("GHA-123456789-A", IDDetailsInput.formatGhanaCardPin("gha – 123456789 – a"))
        assertEquals("AC1234567", IDDetailsInput.formatGhanaCardPin("AC1234567"))
        assertEquals("12345678901", IDDetailsInput.formatGhanaCardPin("12345678901"))
    }

    @Test
    fun formattingKeepsTheCursorBehindTheTypedCharacter() {
        assertEquals(5, IDDetailsInput.cursorAfterFormat("7", 1, "GHA-7"))
        assertEquals(15, IDDetailsInput.cursorAfterFormat("GHA-7000000015", 14, "GHA-700000001-5"))
        // A digit added or removed in the middle leaves the cursor there.
        assertEquals(6, IDDetailsInput.cursorAfterFormat("GHA-7200000015", 6, "GHA-720000001-5"))
        assertEquals(5, IDDetailsInput.cursorAfterFormat("GHA-70000001-5", 5, "GHA-700000015"))
        assertEquals(0, IDDetailsInput.cursorAfterFormat("", 0, ""))
    }

    @Test
    fun listsEveryAfricanCountryOnceWithGhanaAsTheDefault() {
        assertEquals(54, IdCountries.all.size)
        assertEquals(IdCountries.all.size, IdCountries.all.map { it.code }.toSet().size)
        assertTrue(IdCountries.all.all { it.code.matches(Regex("^[A-Z]{2}$")) })
        assertEquals("GH", IdCountries.defaultCode)
        assertEquals("GH", IdCountries.country(null).code)
        assertEquals("GH", IdCountries.country("XX").code)
        assertEquals("NG", IdCountries.country(" ng ").code)
    }

    @Test
    fun sortsByNameInTheChosenLanguage() {
        val names = IdCountries.sorted("en").map { it.name("en") }
        assertEquals("Algeria", names.first())
        assertEquals(names.sortedWith(java.text.Collator.getInstance(java.util.Locale.ENGLISH)), names)
    }

    @Test
    fun checksNumbersOnlyWhereTheFormatIsKnown() {
        val dob = Date()
        assertNull(IDDetailsInput.validate(dob, "national_id", "12345678901", "NG"))
        assertEquals(
            IDDetailsInput.Problem.INVALID_NATIONAL_NUMBER,
            IDDetailsInput.validate(dob, "national_id", "1234", "NG"),
        )
        assertNull(IDDetailsInput.validate(dob, "national_id", "1234567890123", "ZA"))
        assertNull(IDDetailsInput.validate(dob, "national_id", "1234567890123456", "RW"))
        assertNull(IDDetailsInput.validate(dob, "national_id", "12345678901234", "EG"))
        // No known format: any non-empty number is accepted.
        assertNull(IDDetailsInput.validate(dob, "national_id", "A1", "KE"))
        // Ghana keeps its own card check, and is the default when no country is given.
        assertEquals(
            IDDetailsInput.Problem.INVALID_GHANA_CARD,
            IDDetailsInput.validate(dob, "national_id", "123", "GH"),
        )
        assertNull(IDDetailsInput.validate(dob, "national_id", "GHA-123456789-0", null))
        // Only a national ID is checked against the country.
        assertNull(IDDetailsInput.validate(dob, "passport", "1234", "NG"))
    }

    @Test
    fun namesTheNationalIdByCountry() {
        assertEquals("Ghana Card", IDDetailsInput.label("national_id", "GH"))
        assertEquals("National ID (NIN)", IDDetailsInput.label("national_id", "NG"))
        assertEquals("Passport", IDDetailsInput.label("passport", "NG"))
    }

    @Test
    fun sendsAndResumesTheIssuingCountry() {
        val metadata =
            MetadataPatch.idDetails("1990-01-05", "national_id", "12345678901", "National ID (NIN)", idCountry = "NG")[
                    "metadata"]!!
                .jsonObject
        assertEquals("NG", metadata["id_country"]!!.jsonPrimitive.content)
        assertFalse(
            MetadataPatch.idDetails("d", "passport", "n", "Passport")["metadata"]!!.jsonObject.containsKey("id_country")
        )
        val details = CoreJson.decodeFromString<HostedSession.IDDetails>("""{"id_type":"national_id","id_country":"NG"}""")
        assertEquals("NG", details.idCountry)
    }
}
