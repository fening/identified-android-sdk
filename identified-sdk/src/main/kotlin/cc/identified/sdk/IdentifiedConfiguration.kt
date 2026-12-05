package cc.identified.sdk

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/**
 * Only pass the short-lived session token created by your backend. Never an API key.
 *
 * [returnButtonTitle] labels the button on the last screen that hands the subject back to your
 * app. Null follows the hosted flow: "Done" once verified, otherwise "Return to" your business
 * name as set in the console.
 */
@Parcelize
public data class IdentifiedConfiguration(
    public val sessionToken: String,
    public val baseUrl: String = "https://api.identified.cc",
    public val appearance: Appearance = Appearance(),
    public val returnButtonTitle: String? = null,
) : Parcelable

@Parcelize
public data class Palette(
    public val accent: Long,
    public val onAccent: Long,
    public val background: Long,
    public val surface: Long,
    public val textPrimary: Long,
    public val textSecondary: Long,
    public val border: Long,
    public val error: Long,
    public val success: Long,
    public val warning: Long,
) : Parcelable {
    public companion object {
        /** The hosted flow: a white page, tonal grey cards and one olive accent. */
        public val Light: Palette =
            Palette(
                0xFF5B7A31,
                0xFFFFFFFF,
                0xFFFFFFFF,
                0xFFF6F6F6,
                0xFF1B1C18,
                0xFF5F6061,
                0xFFCACACA,
                0xFFB3261E,
                0xFF3B6E1F,
                0xFF855400,
            )
        /** Used only when a host opts into DARK or SYSTEM; the default is light. */
        public val Dark: Palette =
            Palette(
                0xFFA9C47F,
                0xFF1B1C18,
                0xFF121310,
                0xFF1E1F1B,
                0xFFF2F2EE,
                0xFFB4B5AE,
                0xFF45463F,
                0xFFF2B8B5,
                0xFF9CCB7A,
                0xFFF0C06B,
            )
    }
}

public enum class ColorSchemePreference {
    SYSTEM,
    LIGHT,
    DARK,
}

/**
 * ARGB colours, Android font-family name or font asset path, dimensions in dp. The defaults
 * reproduce the hosted flow: white pages, light Figtree headings and olive pill buttons.
 * [cornerRadius] shapes fields and cards; buttons are always pills.
 */
@Parcelize
public data class Appearance(
    public val light: Palette = Palette.Light,
    public val dark: Palette = Palette.Dark,
    public val fontFamily: String? = null,
    public val headingFontFamily: String? = null,
    public val cornerRadius: Float = 8f,
    public val showsLockup: Boolean = true,
    public val colorScheme: ColorSchemePreference = ColorSchemePreference.LIGHT,
) : Parcelable
