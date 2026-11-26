package app.sprout.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import app.sprout.core.Lang

private val LightScheme = lightColorScheme(
    primary = Palette.Primary,
    onPrimary = Palette.OnPrimary,
    primaryContainer = Palette.PrimarySoft,
    onPrimaryContainer = Palette.PrimaryPressed,
    secondary = Palette.Primary,
    onSecondary = Palette.OnPrimary,
    secondaryContainer = Palette.PrimarySoft,
    onSecondaryContainer = Palette.Ink,
    tertiary = Palette.Accent,
    onTertiary = Palette.OnAccent,
    background = Palette.Background,
    onBackground = Palette.Ink,
    surface = Palette.Surface,
    onSurface = Palette.Ink,
    surfaceVariant = Palette.SurfaceRaised,
    onSurfaceVariant = Palette.InkSoft,
    outline = Palette.Line,
    outlineVariant = Palette.Line,
    error = Palette.Danger,
    onError = Palette.OnDanger,
    errorContainer = Palette.DangerSoft,
    onErrorContainer = Palette.Danger,
)

private val DarkScheme = darkColorScheme(
    primary = Palette.DarkPrimary,
    onPrimary = Palette.DarkOnPrimary,
    primaryContainer = Palette.DarkPrimarySoft,
    onPrimaryContainer = Palette.DarkInk,
    secondary = Palette.DarkPrimary,
    onSecondary = Palette.DarkOnPrimary,
    secondaryContainer = Palette.DarkPrimarySoft,
    onSecondaryContainer = Palette.DarkInk,
    tertiary = Palette.Accent,
    onTertiary = Palette.OnAccent,
    background = Palette.DarkBackground,
    onBackground = Palette.DarkInk,
    surface = Palette.DarkSurface,
    onSurface = Palette.DarkInk,
    surfaceVariant = Palette.DarkSurfaceRaised,
    onSurfaceVariant = Palette.DarkInkSoft,
    outline = Palette.DarkLine,
    outlineVariant = Palette.DarkLine,
    error = Palette.Danger,
    onError = Palette.OnDanger,
    errorContainer = Palette.DarkSurfaceRaised,
    onErrorContainer = Palette.Danger,
)

@Composable
fun SproutTheme(
    lang: Lang = Lang.ENGLISH,
    /** User-chosen text scale, 1.0 normal. Reading comfort is a setting here. */
    textScale: Float = 1f,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val scheme = if (darkTheme) DarkScheme else LightScheme
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    // No dynamic colour on purpose. Material You would hand this app whatever
    // accent the wallpaper produces; the palette here was picked for sunlight
    // contrast, not for taste.
    MaterialTheme(
        colorScheme = scheme,
        typography = typographyFor(lang, textScale),
        content = content,
    )
}
