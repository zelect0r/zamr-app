package dev.zelect0r.zamr.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Palette served to module webUIs at /internal/colors.css, the
 * KernelSU/APatch/MUI convention. Without these tokens pages fall back
 * to dark defaults and render almost invisible.
 */
object WebThemeCss {
    @Volatile
    var value: String = ""
}

/** Build a `:root { --token: #RRGGBB; }` stylesheet from a Compose scheme. */
fun buildThemeCss(scheme: ColorScheme): String = buildString {
    append(":root {\n")
    fun put(name: String, color: Color) {
        append("  --").append(name).append(": #")
        append((color.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0'))
        append(";\n")
    }
    put("primary", scheme.primary)
    put("onPrimary", scheme.onPrimary)
    put("primaryContainer", scheme.primaryContainer)
    put("onPrimaryContainer", scheme.onPrimaryContainer)
    put("secondary", scheme.secondary)
    put("onSecondary", scheme.onSecondary)
    put("secondaryContainer", scheme.secondaryContainer)
    put("onSecondaryContainer", scheme.onSecondaryContainer)
    put("tertiary", scheme.tertiary)
    put("onTertiary", scheme.onTertiary)
    put("background", scheme.background)
    put("onBackground", scheme.onBackground)
    put("surface", scheme.surface)
    put("onSurface", scheme.onSurface)
    put("surfaceVariant", scheme.surfaceVariant)
    put("onSurfaceVariant", scheme.onSurfaceVariant)
    put("error", scheme.error)
    put("onError", scheme.onError)
    put("errorContainer", scheme.errorContainer)
    put("onErrorContainer", scheme.onErrorContainer)
    put("outline", scheme.outline)
    put("outlineVariant", scheme.outlineVariant)
    put("surfaceContainerLowest", scheme.surfaceContainerLowest)
    put("surfaceContainerLow", scheme.surfaceContainerLow)
    put("surfaceContainer", scheme.surfaceContainer)
    put("surfaceContainerHigh", scheme.surfaceContainerHigh)
    put("surfaceContainerHighest", scheme.surfaceContainerHighest)
    put("inverseSurface", scheme.inverseSurface)
    put("inverseOnSurface", scheme.inverseOnSurface)
    put("scrim", scheme.scrim)
    append("}\n")
}
