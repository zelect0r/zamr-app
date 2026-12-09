package dev.zelect0r.zamr.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val ZamrDarkColors = darkColorScheme(
    primary = Color(0xFF73A7FF),
    onPrimary = Color(0xFF081225),
    secondary = Color(0xFF8CF0C5),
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

@Composable
fun ZamrTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ZamrDarkColors,
        content = content,
    )
}
