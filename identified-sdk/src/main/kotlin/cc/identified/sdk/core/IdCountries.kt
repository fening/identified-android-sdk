package cc.identified.sdk.core

import java.text.Collator
import java.util.Locale

/** What a country's national ID is called and how its number looks. */
internal data class NationalIdSpec(
    val label: String,
    val labelFr: String,
    val numberLabel: String,
    val numberLabelFr: String,
    val hint: String,
    val hintFr: String,
    /** Set only where the format is certain; other countries take free text. */
    val pattern: String?,
    val caseInsensitive: Boolean,
    /** The registry that issues the ID, named in copy. */
    val registry: String?,
)

internal data class IdCountry(val code: String, val name: String, val nameFr: String, val nationalId: NationalIdSpec) {
    private fun fr(language: String) = language.startsWith("fr")

    fun name(language: String) = if (fr(language)) nameFr else name

    fun nationalIdLabel(language: String) = if (fr(language)) nationalId.labelFr else nationalId.label

    fun numberLabel(language: String) = if (fr(language)) nationalId.numberLabelFr else nationalId.numberLabel

    fun hint(language: String) = if (fr(language)) nationalId.hintFr else nationalId.hint
}

/**
 * The countries a subject can pick as the issuer of their ID: every African country, Ghana by
 * default. A copy of `frontend/src/lib/idCountries.ts` and the backend's `africanIDCountries`;
 * keep the three in step. The backend treats `national_id` as a Ghana Card only for GH or no
 * country.
 */
internal object IdCountries {
    const val defaultCode = "GH"

    private val generic = NationalIdSpec("National ID card", "Carte nationale d’identité", "ID number", "Numéro de la pièce", "Enter the number exactly as it is printed on your card.", "Saisissez le numéro tel qu’il figure sur votre carte.", null, false, null)

    private val specific =
        mapOf(
            "GH" to NationalIdSpec("Ghana Card", "Ghana Card", "Ghana Card PIN", "Numéro de Ghana Card", "Format: GHA-XXXXXXXXX-X (as printed on your Ghana Card)", "Format GHA-XXXXXXXXX-X, tel qu’il figure sur votre Ghana Card", "^GHA-\\d{9}-[0-9A-Za-z]\$", true, "NIA"),
            "NG" to NationalIdSpec("National ID (NIN)", "Carte d’identité nationale (NIN)", "NIN", "NIN", "11 digits, on your NIN slip or ID card.", "11 chiffres, sur votre fiche NIN ou votre carte.", "^\\d{11}\$", false, "NIMC"),
            "KE" to NationalIdSpec("National ID or Maisha Card", "Carte d’identité ou Maisha Card", "ID number", "Numéro d’identité", "The number on the front of your card.", "Le numéro au recto de votre carte.", null, false, "IPRS"),
            "ZA" to NationalIdSpec("Smart ID card", "Carte d’identité Smart ID", "ID number", "Numéro d’identité", "13 digits, starting with your date of birth.", "13 chiffres, commençant par votre date de naissance.", "^\\d{13}\$", false, "Home Affairs"),
            "RW" to NationalIdSpec("National ID", "Carte d’identité nationale", "ID number", "Numéro d’identité", "16 digits, on the front of your card.", "16 chiffres, au recto de votre carte.", "^\\d{16}\$", false, "NIDA"),
            "EG" to NationalIdSpec("National ID card", "Carte d’identité nationale", "National ID number", "Numéro national", "14 digits, on the front of your card.", "14 chiffres, au recto de votre carte.", "^\\d{14}\$", false, null),
            "CI" to NationalIdSpec("Carte nationale d’identité", "Carte nationale d’identité", "NNI", "NNI", "Your national identification number, on the front of the card.", "Votre numéro national d’identification, au recto de la carte.", null, false, "ONECI"),
        )

    val all: List<IdCountry> =
        listOf(
            IdCountry("DZ", "Algeria", "Algérie", generic),
            IdCountry("AO", "Angola", "Angola", generic),
            IdCountry("BJ", "Benin", "Bénin", generic),
            IdCountry("BW", "Botswana", "Botswana", generic),
            IdCountry("BF", "Burkina Faso", "Burkina Faso", generic),
            IdCountry("BI", "Burundi", "Burundi", generic),
            IdCountry("CV", "Cabo Verde", "Cap-Vert", generic),
            IdCountry("CM", "Cameroon", "Cameroun", generic),
            IdCountry("CF", "Central African Republic", "République centrafricaine", generic),
            IdCountry("TD", "Chad", "Tchad", generic),
            IdCountry("KM", "Comoros", "Comores", generic),
            IdCountry("CG", "Congo", "Congo", generic),
            IdCountry("CD", "Congo (DRC)", "Congo (RDC)", generic),
            IdCountry("CI", "Côte d’Ivoire", "Côte d’Ivoire", specific.getValue("CI")),
            IdCountry("DJ", "Djibouti", "Djibouti", generic),
            IdCountry("EG", "Egypt", "Égypte", specific.getValue("EG")),
            IdCountry("GQ", "Equatorial Guinea", "Guinée équatoriale", generic),
            IdCountry("ER", "Eritrea", "Érythrée", generic),
            IdCountry("SZ", "Eswatini", "Eswatini", generic),
            IdCountry("ET", "Ethiopia", "Éthiopie", generic),
            IdCountry("GA", "Gabon", "Gabon", generic),
            IdCountry("GM", "Gambia", "Gambie", generic),
            IdCountry("GH", "Ghana", "Ghana", specific.getValue("GH")),
            IdCountry("GN", "Guinea", "Guinée", generic),
            IdCountry("GW", "Guinea-Bissau", "Guinée-Bissau", generic),
            IdCountry("KE", "Kenya", "Kenya", specific.getValue("KE")),
            IdCountry("LS", "Lesotho", "Lesotho", generic),
            IdCountry("LR", "Liberia", "Liberia", generic),
            IdCountry("LY", "Libya", "Libye", generic),
            IdCountry("MG", "Madagascar", "Madagascar", generic),
            IdCountry("MW", "Malawi", "Malawi", generic),
            IdCountry("ML", "Mali", "Mali", generic),
            IdCountry("MR", "Mauritania", "Mauritanie", generic),
            IdCountry("MU", "Mauritius", "Maurice", generic),
            IdCountry("MA", "Morocco", "Maroc", generic),
            IdCountry("MZ", "Mozambique", "Mozambique", generic),
            IdCountry("NA", "Namibia", "Namibie", generic),
            IdCountry("NE", "Niger", "Niger", generic),
            IdCountry("NG", "Nigeria", "Nigeria", specific.getValue("NG")),
            IdCountry("RW", "Rwanda", "Rwanda", specific.getValue("RW")),
            IdCountry("ST", "São Tomé and Príncipe", "Sao Tomé-et-Principe", generic),
            IdCountry("SN", "Senegal", "Sénégal", generic),
            IdCountry("SC", "Seychelles", "Seychelles", generic),
            IdCountry("SL", "Sierra Leone", "Sierra Leone", generic),
            IdCountry("SO", "Somalia", "Somalie", generic),
            IdCountry("ZA", "South Africa", "Afrique du Sud", specific.getValue("ZA")),
            IdCountry("SS", "South Sudan", "Soudan du Sud", generic),
            IdCountry("SD", "Sudan", "Soudan", generic),
            IdCountry("TZ", "Tanzania", "Tanzanie", generic),
            IdCountry("TG", "Togo", "Togo", generic),
            IdCountry("TN", "Tunisia", "Tunisie", generic),
            IdCountry("UG", "Uganda", "Ouganda", generic),
            IdCountry("ZM", "Zambia", "Zambie", generic),
            IdCountry("ZW", "Zimbabwe", "Zimbabwe", generic),
        )

    /** The country for a saved or typed code; an unknown code is Ghana. */
    fun country(code: String?): IdCountry {
        val normalized = code.orEmpty().trim().uppercase(Locale.ROOT)
        return all.firstOrNull { it.code == normalized } ?: all.first { it.code == defaultCode }
    }

    /** Countries sorted by their name in the flow's language. */
    fun sorted(language: String): List<IdCountry> {
        val order = Collator.getInstance(Locale.forLanguageTag(language))
        return all.sortedWith { left, right -> order.compare(left.name(language), right.name(language)) }
    }

    /** Whether a national ID number fits the country's format, where one is known. */
    fun isValidNationalNumber(value: String, country: IdCountry): Boolean {
        val pattern = country.nationalId.pattern ?: return true
        val options = if (country.nationalId.caseInsensitive) setOf(RegexOption.IGNORE_CASE) else emptySet()
        return Regex(pattern, options).matches(value.trim())
    }
}
