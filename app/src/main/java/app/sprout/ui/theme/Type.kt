package app.sprout.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.sprout.R
import app.sprout.core.Lang

/**
 * Typography, chosen for the hardest reading conditions this app will meet:
 * sunlight, a scratched screen protector, arm's length, and a reader who may
 * not read often.
 *
 * Atkinson Hyperlegible was drawn by the Braille Institute specifically to keep
 * similar letterforms distinguishable at low acuity. It covers Latin only, so
 * each Indic script gets its matching Noto face.
 *
 * Compose does not fall back across scripts within a FontFamily the way the
 * system text stack does. Rendering Tamil with a Latin-only family produces a
 * row of empty boxes rather than a graceful substitution, so the family is
 * selected per language at theme level instead.
 */
private val Latin = FontFamily(
    Font(R.font.atkinson_regular, FontWeight.Normal),
    Font(R.font.atkinson_bold, FontWeight.Bold),
)

private val Tamil = FontFamily(
    Font(R.font.noto_tamil_regular, FontWeight.Normal),
    Font(R.font.noto_tamil_bold, FontWeight.Bold),
)

private val Devanagari = FontFamily(
    Font(R.font.noto_devanagari_regular, FontWeight.Normal),
    Font(R.font.noto_devanagari_bold, FontWeight.Bold),
)

private val Telugu = FontFamily(
    Font(R.font.noto_telugu_regular, FontWeight.Normal),
    Font(R.font.noto_telugu_bold, FontWeight.Bold),
)

fun fontFamilyFor(lang: Lang): FontFamily = when (lang) {
    Lang.TAMIL -> Tamil
    Lang.HINDI -> Devanagari
    Lang.TELUGU -> Telugu
    Lang.ENGLISH -> Latin
}

/**
 * Base body size is 18sp, not the Material default of 16, and line height is
 * 1.55 rather than 1.4. Indic scripts stack vowel marks above and below the
 * base line, so the usual Latin-derived leading crowds them.
 */
private fun style(
    family: FontFamily,
    size: Int,
    weight: FontWeight = FontWeight.Normal,
    scale: Float = 1f,
) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = (size * scale).sp,
    lineHeight = (size * scale * 1.55).sp,
)

/**
 * @param scale user-chosen text size. Offered because the people this is built
 * for are disproportionately presbyopic, and sending them to Android's global
 * font setting to read one app is a worse answer than a slider here.
 */
fun typographyFor(lang: Lang, scale: Float = 1f): Typography {
    val f = fontFamilyFor(lang)
    fun s(size: Int, w: FontWeight = FontWeight.Normal) = style(f, size, w, scale)
    return Typography(
        displaySmall = s(34, FontWeight.Bold),
        headlineLarge = s(30, FontWeight.Bold),
        headlineMedium = s(26, FontWeight.Bold),
        headlineSmall = s(22, FontWeight.Bold),
        titleLarge = s(21, FontWeight.Bold),
        titleMedium = s(19, FontWeight.Bold),
        bodyLarge = s(18),
        bodyMedium = s(17),
        bodySmall = s(15),
        labelLarge = s(18, FontWeight.Bold),
        labelMedium = s(15, FontWeight.Bold),
    )
}
