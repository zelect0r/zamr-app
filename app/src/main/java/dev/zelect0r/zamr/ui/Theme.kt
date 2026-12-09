package dev.zelect0r.zamr.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** A selectable accent theme. */
data class ThemeOption(
    val name: String,
    val primary: Color,
    val secondary: Color,
)

private fun schemeFor(primary: Color, secondary: Color) = darkColorScheme(
    primary = primary,
    onPrimary = Color(0xFF081225),
    secondary = secondary,
    onSecondary = Color(0xFF04241A),
    background = Color(0xFF0B1020),
    onBackground = Color(0xFFEDF3FF),
    surface = Color(0xFF121A2D),
    onSurface = Color(0xFFEDF3FF),
    surfaceVariant = Color(0xFF17233D),
    onSurfaceVariant = Color(0xFFAAB7D0),
    outline = Color(0xFF263451),
    error = Color(0xFFA9576A),
    onError = Color(0xFFFFD9DF),
)

/** The 16 accent color themes offered to the user. */
val THEMES: List<ThemeOption> = listOf(
    ThemeOption("Blue", Color(0xFF73A7FF), Color(0xFF8CF0C5)),
    ThemeOption("Cyan", Color(0xFF4DD6E0), Color(0xFF8CE0F0)),
    ThemeOption("Teal", Color(0xFF3EC9A7), Color(0xFF8CF0D0)),
    ThemeOption("Green", Color(0xFF57D98C), Color(0xFFA8F0C8)),
    ThemeOption("Lime", Color(0xFFA8D95C), Color(0xFFD8F0A8)),
    ThemeOption("Amber", Color(0xFFF0C24D), Color(0xFFF0E5A8)),
    ThemeOption("Orange", Color(0xFFF09A4D), Color(0xFFF0D0A8)),
    ThemeOption("Deep orange", Color(0xFFF0744D), Color(0xFFF0B8A8)),
    ThemeOption("Red", Color(0xFFF06A6A), Color(0xFFF0B0A8)),
    ThemeOption("Rose", Color(0xFFF0729A), Color(0xFFF0A8C8)),
    ThemeOption("Pink", Color(0xFFF08AC8), Color(0xFFF0C8E0)),
    ThemeOption("Magenta", Color(0xFFC96AD9), Color(0xFFE0A8F0)),
    ThemeOption("Purple", Color(0xFF9A6FE0), Color(0xFFC8B0F0)),
    ThemeOption("Indigo", Color(0xFF7C8CE8), Color(0xFFB0C0F0)),
    ThemeOption("Slate", Color(0xFF8FA7C7), Color(0xFFB8D0E8)),
    ThemeOption("Steel", Color(0xFFA8B8CC), Color(0xFFD0D8E8)),
)

private val schemes: List<ColorScheme> = THEMES.map { schemeFor(it.primary, it.secondary) }

/** Returns the color scheme of the given theme index (clamped to the valid range). */
fun themeScheme(index: Int): ColorScheme = schemes.getOrElse(index) { schemes[0] }

@Composable
fun ZamrTheme(themeIndex: Int = 0, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = themeScheme(themeIndex),
        typography = Typography(),
        content = content,
    )
}
