package cc.identified.sdk.ui

import cc.identified.sdk.core.*

internal data class ConsentSection(val title: String, val body: String, val more: List<String>)

internal object ConsentContent {
    fun brand(s: HostedSession, c: Copy) =
        s.branding?.displayName?.takeIf { it.isNotEmpty() } ?: c.text("consent.brand_fallback")

    fun summary(s: HostedSession, c: Copy): List<Pair<String, String>> {
        val scopes = FlowRouting.consentScopes(s)
        val collected = buildList {
            add(c.text("consent.summary.photos"))
            if ("biometric" in scopes) add(c.text("consent.summary.selfie"))
            if (DocType.proofOfAddress in s.requiredDocuments) add(c.text("consent.summary.address"))
            if (CheckType.contactEmail in s.requiredChecks) add(c.text("consent.summary.email"))
            if (CheckType.contactPhone in s.requiredChecks) add(c.text("consent.summary.phone"))
        }
        val description = if (collected.size > 1)
            c.text("consent.summary.and", collected.dropLast(1).joinToString(", "), collected.last())
        else collected.first()
        val country = IdCountries.country(s.idDetails?.idCountry)
        val checked = country.nationalId.registry?.let {
            c.text("consent.summary.registry", country.name(c.language), it)
        } ?: c.text("consent.summary.official")
        return buildList {
            add(c.text("consent.summary.collect") to description)
            add(c.text("consent.summary.checked") to checked)
            if ("background" in scopes) add(c.text("consent.summary.searched") to c.text("consent.summary.sources"))
            add(c.text("consent.summary.shared") to c.text("consent.summary.only", brand(s, c)))
            add(c.text("consent.summary.kept") to c.text("consent.summary.years"))
        }
    }

    fun sections(s: HostedSession, c: Copy): List<ConsentSection> {
        val scopes = FlowRouting.consentScopes(s)
        val biometric = "biometric" in scopes
        val background = "background" in scopes
        val poa = DocType.proofOfAddress in s.requiredDocuments
        val brand = brand(s, c)
        val sentenceBrand = brand.replaceFirstChar { it.titlecase() }
        fun texts(prefix: String, count: Int) = (1..count).map { c.text("$prefix$it") }
        return buildList {
            val labels = s.requiredDocuments.joinToString(", ") { docLabel(it, c) }
            add(
                ConsentSection(
                    c.text("consent.collect.title"),
                    if (labels.isEmpty()) c.text("consent.collect.none")
                    else
                        labels +
                            (if (biometric) c.text("consent.collect.liveness") else "") +
                            c.text("consent.collect.tail"),
                    texts("consent.collect.more", 2) +
                        (if (poa) listOf(c.text("consent.collect.more3")) else emptyList()),
                )
            )
            if (CheckType.contactEmail in s.requiredChecks)
                add(
                    ConsentSection(
                        c.text("consent.contact.title"),
                        c.text("consent.contact.body"),
                        listOf(c.text("consent.contact.more")),
                    )
                )
            if (CheckType.contactPhone in s.requiredChecks)
                add(
                    ConsentSection(
                        c.text("consent.phone.title"),
                        c.text("consent.phone.body"),
                        listOf(c.text("consent.phone.more")),
                    )
                )
            if (biometric)
                add(
                    ConsentSection(
                        c.text("consent.biometric.title"),
                        c.text("consent.biometric.body"),
                        texts("consent.biometric.more", 3),
                    )
                )
            if (background)
                add(
                    ConsentSection(
                        c.text("consent.background.title"),
                        c.text("consent.background.body"),
                        texts("consent.background.more", 5),
                    )
                )
            add(
                ConsentSection(
                    c.text("consent.review.title"),
                    c.text("consent.review.body"),
                    texts("consent.review.more", 2) +
                        (if (background) listOf(c.text("consent.review.more3")) else emptyList()) +
                        c.text("consent.review.more4", brand),
                )
            )
            add(
                ConsentSection(
                    c.text("consent.use.title"),
                    c.text(
                        "consent.use.body",
                        if (background) c.text("consent.use.and_background") else "",
                        brand,
                        brand,
                    ),
                    listOf(
                        c.text("consent.use.more1", brand),
                        c.text("consent.use.more4", brand),
                        c.text("consent.use.more2"),
                        c.text("consent.use.more3"),
                    ),
                )
            )
            add(
                ConsentSection(
                    c.text("consent.protection.title"),
                    c.text("consent.protection.body"),
                    texts("consent.protection.more", 4),
                )
            )
            add(
                ConsentSection(
                    c.text("consent.retention.title"),
                    c.text("consent.retention.body"),
                    listOf(
                        c.text("consent.retention.more1"),
                        c.text("consent.retention.more2", sentenceBrand, sentenceBrand, brand),
                        c.text("consent.retention.more3"),
                    ),
                )
            )
            add(
                ConsentSection(
                    c.text("consent.rights.title"),
                    c.text("consent.rights.body"),
                    listOf(
                        c.text("consent.rights.more1", brand),
                        c.text("consent.rights.more2", brand, brand),
                        c.text("consent.rights.more3"),
                        c.text("consent.rights.more4", brand),
                    ),
                )
            )
        }
    }

    fun agreedData(s: HostedSession, c: Copy): String {
        val scopes = FlowRouting.consentScopes(s)
        val items =
            listOf(c.text("consent.data.identity")) +
                (if ("biometric" in scopes) listOf(c.text("consent.data.biometric"))
                else emptyList()) +
                (if ("background" in scopes) listOf(c.text("consent.data.background"))
                else emptyList())
        return if (items.size == 1) c.text("consent.data.one", items[0])
        else c.text("consent.data.many", items.dropLast(1).joinToString(", "), items.last())
    }
}

internal fun docLabel(type: String, c: Copy) =
    when (type) {
        DocType.governmentId,
        DocType.licenseFront,
        DocType.licenseBack,
        DocType.selfie,
        DocType.proofOfAddress -> c.text("doc.$type")
        else -> type
    }
