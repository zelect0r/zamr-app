package dev.zelect0r.zamr.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** User-selectable appearance preset: follows system, dark, light, or AMOLED. */
enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light"),
    AMOLED("AMOLED"),
}

/** A selectable accent theme. */
data class ThemeOption(
    val name: String,
    val primary: Color,
    val secondary: Color,
)

/**
 * Picks a readable foreground color for an accent color: dark navy on
 * near-white accents, white on near-black accents, otherwise the given
 * default (preserves the existing look for regular accents).
 */
private fun onAccent(accent: Color, default: Color): Color {
    val lightness = 0.2126f * accent.red + 0.7152f * accent.green + 0.0722f * accent.blue
    return when {
        lightness >= 0.75f -> Color(0xFF081225)
        lightness <= 0.12f -> Color(0xFFFFFFFF)
        else -> default
    }
}

private fun darkSchemeFor(primary: Color, secondary: Color) = darkColorScheme(
    primary = primary,
    onPrimary = onAccent(primary, Color(0xFF081225)),
    secondary = secondary,
    onSecondary = onAccent(secondary, Color(0xFF04241A)),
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

private fun lightSchemeFor(primary: Color, secondary: Color) = lightColorScheme(
    primary = primary,
    onPrimary = onAccent(primary, Color(0xFFFFFFFF)),
    secondary = secondary,
    onSecondary = onAccent(secondary, Color(0xFFFFFFFF)),
    background = Color(0xFFF2F5FC),
    onBackground = Color(0xFF0B1020),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0B1020),
    surfaceVariant = Color(0xFFE3E9F4),
    onSurfaceVariant = Color(0xFF46536B),
    outline = Color(0xFF8A96AD),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
)

private fun amoledSchemeFor(primary: Color, secondary: Color) = darkColorScheme(
    primary = primary,
    onPrimary = onAccent(primary, Color(0xFF081225)),
    secondary = secondary,
    onSecondary = onAccent(secondary, Color(0xFF04241A)),
    background = Color(0xFF000000),
    onBackground = Color(0xFFE8EEFA),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFE8EEFA),
    surfaceVariant = Color(0xFF0E0E0E),
    onSurfaceVariant = Color(0xFF9AA7BF),
    outline = Color(0xFF1E2430),
    error = Color(0xFFB9576A),
    onError = Color(0xFFFFD9DF),
)

/** The 16 accent color themes offered to the user. */
val THEMES: List<ThemeOption> = listOf(
    ThemeOption("Red", Color(0xFFF06A6A), Color(0xFFF0B0A8)),
    ThemeOption("Deep orange", Color(0xFFF0744D), Color(0xFFF0B8A8)),
    ThemeOption("Orange", Color(0xFFF09A4D), Color(0xFFF0D0A8)),
    ThemeOption("Amber", Color(0xFFF0C24D), Color(0xFFF0E5A8)),
    ThemeOption("Lime", Color(0xFFA8D95C), Color(0xFFD8F0A8)),
    ThemeOption("Green", Color(0xFF57D98C), Color(0xFFA8F0C8)),
    ThemeOption("Teal", Color(0xFF3EC9A7), Color(0xFF8CF0D0)),
    ThemeOption("Cyan", Color(0xFF4DD6E0), Color(0xFF8CE0F0)),
    ThemeOption("Blue", Color(0xFF73A7FF), Color(0xFF8CF0C5)),
    ThemeOption("Indigo", Color(0xFF7C8CE8), Color(0xFFB0C0F0)),
    ThemeOption("Purple", Color(0xFF9A6FE0), Color(0xFFC8B0F0)),
    ThemeOption("Magenta", Color(0xFFC96AD9), Color(0xFFE0A8F0)),
    ThemeOption("Pink", Color(0xFFF08AC8), Color(0xFFF0C8E0)),
    ThemeOption("Rose", Color(0xFFF0729A), Color(0xFFF0A8C8)),
    ThemeOption("Slate", Color(0xFF8FA7C7), Color(0xFFB8D0E8)),
    ThemeOption("Steel", Color(0xFFA8B8CC), Color(0xFFD0D8E8)),
    ThemeOption("Black", Color(0xFF000000), Color(0xFF333333)),
    ThemeOption("White", Color(0xFFFFFFFF), Color(0xFFCCCCCC)),
    ThemeOption("Light blue", Color(0xFF4FC3F7), Color(0xFFB3E5FC)),
    ThemeOption("Light green", Color(0xFF8BC34A), Color(0xFFDCEDC8)),
    ThemeOption("Yellow", Color(0xFFFFD54F), Color(0xFFFFF9C4)),
    ThemeOption("Brown", Color(0xFF8D6E63), Color(0xFFD7CCC8)),
    ThemeOption("Grey", Color(0xFF9E9E9E), Color(0xFFE0E0E0)),
    ThemeOption("Blue grey", Color(0xFF607D8B), Color(0xFFCFD8DC)),
)

/**
 * Display order for the accent color picker (arranged by hue), referencing
 * [THEMES] indices so persisted `themeIndex` values stay stable.
 */
internal val THEME_DISPLAY_ORDER: List<Int> = listOf(
    0, 13, 11, 12, 10, 9, 8, 18, 7, 6, 5, 19, 4, 20, 3, 2, 1, 21, 14, 15, 22, 23, 16, 17,
)

/** Deep, saturated red used for destructive buttons regardless of the theme. */
val StrongErrorRed = Color(0xFFC62828)

private val darkSchemes: List<ColorScheme> = THEMES.map { darkSchemeFor(it.primary, it.secondary) }
private val lightSchemes: List<ColorScheme> = THEMES.map { lightSchemeFor(it.primary, it.secondary) }
private val amoledSchemes: List<ColorScheme> = THEMES.map { amoledSchemeFor(it.primary, it.secondary) }

/** Returns the (dark) color scheme of the given theme index (clamped). */
fun themeScheme(index: Int): ColorScheme = darkSchemes.getOrElse(index) { darkSchemes[0] }

/** Returns the accent (primary) color of the given theme index (clamped). */
fun themePrimary(index: Int): Color = THEMES.getOrElse(index) { THEMES[0] }.primary

@Composable
fun ZamrTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    themeIndex: Int = 0,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
    }
    val context = LocalContext.current
    val scheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val dynamic = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (themeMode == ThemeMode.AMOLED) {
                dynamic.copy(background = Color.Black, surface = Color.Black)
            } else {
                dynamic
            }
        }
        themeMode == ThemeMode.AMOLED -> amoledSchemes.getOrElse(themeIndex) { amoledSchemes[0] }
        !dark -> lightSchemes.getOrElse(themeIndex) { lightSchemes[0] }
        else -> darkSchemes.getOrElse(themeIndex) { darkSchemes[0] }
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = Typography(),
        content = content,
    )
}
