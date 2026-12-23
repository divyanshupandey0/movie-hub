package com.appmovie.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MovieHubColorScheme = darkColorScheme(
    primary = TextWhite,
    onPrimary = PureBlack,
    secondary = GlassDarkGrey,
    onSecondary = TextWhite,
    background = PureBlack,
    onBackground = TextWhite,
    surface = GlassCharcoal,
    onSurface = TextWhite,
    tertiary = GlassSoftGrey,
    surfaceVariant = GlassDarkGrey,
    onSurfaceVariant = GlassSoftGrey,
    outline = GlassMediumGrey
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = MovieHubColorScheme,
        typography = Typography,
        content = content
    )
}
