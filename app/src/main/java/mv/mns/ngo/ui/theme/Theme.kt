package mv.mns.ngo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import mv.mns.ngo.ui.Display
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// One brand palette for every screen. All text colours keep at least 4.5:1 contrast with
// their background (WCAG AA), in light and dark. Cards sit on a tinted page so they stand
// out without relying on shadows, which low vision users often cannot see.

private val Light = lightColorScheme(
    primary = Color(0xFF2F4AA8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE1FF),
    onPrimaryContainer = Color(0xFF0B1A4F),
    secondary = Color(0xFF006A60),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFEFF1F8),
    onBackground = Color(0xFF1A1C22),
    surface = Color(0xFFEFF1F8),
    onSurface = Color(0xFF1A1C22),
    onSurfaceVariant = Color(0xFF454856),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    // Quiet buttons (all but a page's main action) and their words.
    secondaryContainer = Color(0xFFDCE1FF),
    onSecondaryContainer = Color(0xFF0B1A4F),
    // Material's own defaults are purple; every colour is the app's (2026-12-12 design pass: one calm palette).
    surfaceVariant = Color(0xFFE2E5F0),
    outline = Color(0xFF6E7285),
    outlineVariant = Color(0xFFD5D8E5),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFCE8E6),
    onErrorContainer = Color(0xFF5C1410),
    tertiary = Color(0xFF1B6B35),
    onTertiary = Color(0xFFFFFFFF)
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB6C4FF),
    onPrimary = Color(0xFF102A75),
    primaryContainer = Color(0xFF2A3F8F),
    onPrimaryContainer = Color(0xFFDCE1FF),
    secondary = Color(0xFF7FD6C9),
    onSecondary = Color(0xFF003731),
    background = Color(0xFF101218),
    onBackground = Color(0xFFE3E5EE),
    surface = Color(0xFF101218),
    onSurface = Color(0xFFE3E5EE),
    onSurfaceVariant = Color(0xFFC4C6D4),
    surfaceContainerHighest = Color(0xFF1E2230),
    // Cards a step lighter than the page.
    surfaceContainerHigh = Color(0xFF1C202B),
    // Quiet buttons: a soft slate, so a page of them rests the eyes and the one main action (primary) stands out
    // (2026-12-12 design pass: a wall of bright blue buttons tired the eyes).
    secondaryContainer = Color(0xFF2C3450),
    onSecondaryContainer = Color(0xFFDCE1FF),
    surfaceVariant = Color(0xFF2A2E3B),
    outline = Color(0xFF9094A6),
    outlineVariant = Color(0xFF353A4A),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF5C1410),
    errorContainer = Color(0xFF4A1C18),
    onErrorContainer = Color(0xFFFFDAD5),
    tertiary = Color(0xFF7DDC98),
    onTertiary = Color(0xFF00391A)
)

// High contrast (Settings -> Accessibility), for low vision: the page and boxes in pure white or
// black, every text at full strength (no grey helper text), and strong outlines and lines.
private val LightHighContrast = Light.copy(
    primary = Color(0xFF14267A),
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    onSurface = Color(0xFF000000),
    onSurfaceVariant = Color(0xFF000000),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    outline = Color(0xFF000000),
    outlineVariant = Color(0xFF3A3D48),
    secondaryContainer = Color(0xFFE2E5F0),
    onSecondaryContainer = Color(0xFF000000),
    error = Color(0xFF8C0009),
    errorContainer = Color(0xFFFFFFFF),
    onErrorContainer = Color(0xFF8C0009)
)

private val DarkHighContrast = Dark.copy(
    primary = Color(0xFFDDE3FF),
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    onSurface = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFF000000),
    outline = Color(0xFFFFFFFF),
    outlineVariant = Color(0xFFC8CBD8),
    surfaceContainerHigh = Color(0xFF000000),
    secondaryContainer = Color(0xFF262A38),
    onSecondaryContainer = Color(0xFFFFFFFF),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF000000),
    onErrorContainer = Color(0xFFFFB4AB)
)

// Headings a little stronger, and gently rounded shapes (2026-11-17: a neater, more modern look).
private val Type = androidx.compose.material3.Typography().let { t ->
    t.copy(
        headlineMedium = t.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
        headlineSmall = t.headlineSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    )
}
private val Rounded = androidx.compose.material3.Shapes(
    small = androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(12f)),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(16f)),
    large = androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(24f))
)

/**
 * The app's look: light or dark as the phone is, high contrast when chosen, and the person's own
 * text size on top of the phone's (Display.textScale).
 */
@Composable
fun NgoTheme(dark: Boolean = when (Display.theme) {
    Display.LIGHT -> false
    Display.DARK -> true
    else -> isSystemInDarkTheme()
}, content: @Composable () -> Unit) {
    val colors = when {
        Display.highContrast && dark -> DarkHighContrast
        Display.highContrast -> LightHighContrast
        dark -> Dark
        else -> Light
    }
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * Display.textScale)) {
        MaterialTheme(colorScheme = colors, typography = Type, shapes = Rounded, content = content)
    }
}

/**
 * Colours that carry meaning (owner, 2026-11-08), always next to words saying the same, never alone: [Tones.good] for
 * money that can be used or a plan with money left, [Tones.warn] for money held or something to look at. Highlights
 * (2026-12-12 design pass) sit on a soft background of their own colour with a thin edge, calm rather than loud; in high
 * contrast on the page itself, with a stronger edge. Each text keeps at least 4.5:1 contrast with what it sits on
 * (checked in DesignTest).
 */
internal data class TonePalette(val good: Color, val goodBack: Color, val warn: Color, val warnBack: Color)

internal object Palettes {
    val light = TonePalette(Color(0xFF1B6B35), Color(0xFFE3F3E7), Color(0xFF7A4700), Color(0xFFFFF1DB))
    val dark = TonePalette(Color(0xFF7DDC98), Color(0xFF16301F), Color(0xFFFFB95C), Color(0xFF352712))
    val lightHigh = TonePalette(Color(0xFF0B4F22), Color(0xFFFFFFFF), Color(0xFF6B3A00), Color(0xFFFFFFFF))
    val darkHigh = TonePalette(Color(0xFF9CF0B2), Color(0xFF000000), Color(0xFFFFD08A), Color(0xFF000000))

    /** The colour schemes, for checking their contrast. */
    val schemes get() = listOf(Light, Dark, LightHighContrast, DarkHighContrast)
}

object Tones {
    @Composable
    private fun palette(): TonePalette {
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        return when {
            Display.highContrast && dark -> Palettes.darkHigh
            Display.highContrast -> Palettes.lightHigh
            dark -> Palettes.dark
            else -> Palettes.light
        }
    }

    @Composable fun good(): Color = palette().good
    @Composable fun goodBack(): Color = palette().goodBack
    @Composable fun warn(): Color = palette().warn
    @Composable fun warnBack(): Color = palette().warnBack
}
