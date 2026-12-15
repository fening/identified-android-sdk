package cc.identified.sdk.core

/**
 * What to do with an ID photo after checking it for a card. Mirrors the hosted
 * web flow and the iOS SDK: a photo with no card is retaken, and after
 * [CardRetakePolicy.RETAKES_BEFORE_REVIEW] failed retakes the applicant may keep
 * it. The upload then sends `card_not_detected=true` and the case goes to
 * manual review, so a detector that misses a real card never strands anyone.
 */
internal enum class CardPhotoCheck {
    /** A card was found, the photo could not be analysed, or no check applies. */
    ACCEPTED,
    /** No card: this photo cannot be kept; take another. */
    RETAKE_REQUIRED,
    /** Still no card after the retakes offered: keep it, flagged for review. */
    KEEP_FOR_REVIEW;

    val cardNotDetected: Boolean get() = this == KEEP_FOR_REVIEW
}

internal object CardRetakePolicy {
    const val RETAKES_BEFORE_REVIEW = 2

    /**
     * [cardFound] is null when the still could not be analysed, which never
     * blocks a capture. [previousMisses] counts card-less photos already taken
     * at this step.
     */
    fun check(cardFound: Boolean?, previousMisses: Int, exempt: Boolean): CardPhotoCheck {
        if (exempt || cardFound != false) return CardPhotoCheck.ACCEPTED
        return if (previousMisses < RETAKES_BEFORE_REVIEW) CardPhotoCheck.RETAKE_REQUIRED
        else CardPhotoCheck.KEEP_FOR_REVIEW
    }

    /**
     * A Ghana Card is checked against the NIA registry, not photographed, so its
     * card photos are not checked. Same rule as the hosted flow.
     */
    fun isExempt(idType: String?, idCountry: String?): Boolean {
        if (idType != "national_id") return false
        val country = idCountry?.trim().orEmpty()
        return country.isEmpty() || country.equals("GH", ignoreCase = true)
    }
}
