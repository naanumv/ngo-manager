package mv.mns.ngo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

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
    outlineVariant = Color(0xFFD5D8E5)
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
    outlineVariant = Color(0xFF353A4A)
)

@Composable
fun NgoTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
