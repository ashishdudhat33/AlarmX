package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val BlackWhiteColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF222222),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFAAAAAA),
    background = Color(0xFF000000),
    surface = Color(0xFF121212),
    onBackground = Color.White,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF2C2C2C),
    onSurfaceVariant = Color(0xFFDDDDDD)
)

private val BlackWhiteLightColorScheme = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEEEEEE),
    onPrimaryContainer = Color.Black,
    secondary = Color(0xFF555555),
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFF5F5F5),
    onBackground = Color.Black,
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFE0E0E0),
    onSurfaceVariant = Color(0xFF333333)
)

private val DeepSlateColorScheme = darkColorScheme(
    primary = DeepSlatePrimary,
    onPrimary = DeepSlateOnPrimary,
    primaryContainer = DeepSlatePrimaryContainer,
    onPrimaryContainer = DeepSlateOnSurface,
    secondary = DeepSlateSecondary,
    background = DeepSlateBackground,
    surface = DeepSlateSurface,
    onBackground = DeepSlateOnSurface,
    onSurface = DeepSlateOnSurface,
    surfaceVariant = DeepSlateSurfaceVariant,
    onSurfaceVariant = DeepSlateOnSurfaceVariant
)

private val SkyBlueColorScheme = darkColorScheme(
    primary = SkyBluePrimary,
    secondary = SkyBlueSecondary,
    background = SkyBlueBackground,
    surface = SkyBlueSurface,
    onBackground = SkyBlueOnSurface,
    onSurface = SkyBlueOnSurface
)

private val CyberSunsetColorScheme = darkColorScheme(
    primary = CyberSunsetPrimary,
    secondary = CyberSunsetSecondary,
    background = CyberSunsetBackground,
    surface = CyberSunsetSurface,
    onBackground = CyberSunsetOnSurface,
    onSurface = CyberSunsetOnSurface
)

private val ForestZenColorScheme = darkColorScheme(
    primary = ForestZenPrimary,
    secondary = ForestZenSecondary,
    background = ForestZenBackground,
    surface = ForestZenSurface,
    onBackground = ForestZenOnSurface,
    onSurface = ForestZenOnSurface
)

private val WarmEspressoColorScheme = darkColorScheme(
    primary = WarmEspressoPrimary,
    secondary = WarmEspressoSecondary,
    background = WarmEspressoBackground,
    surface = WarmEspressoSurface,
    onBackground = WarmEspressoOnSurface,
    onSurface = WarmEspressoOnSurface
)

private val DeepSlateLightColorScheme = lightColorScheme(
    primary = Color(0xFF6750A4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEADDFF),
    onPrimaryContainer = Color(0xFF21005D),
    secondary = Color(0xFF625B71),
    background = Color(0xFFFEF7FF),
    surface = Color(0xFFF7F2FA),
    onBackground = Color(0xFF1D1B20),
    onSurface = Color(0xFF1D1B20),
    surfaceVariant = Color(0xFFE7E0EC),
    onSurfaceVariant = Color(0xFF49454F)
)

private val SkyBlueLightColorScheme = lightColorScheme(
    primary = Color(0xFF006699),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDE7FF),
    onPrimaryContainer = Color(0xFF001E30),
    secondary = Color(0xFF336077),
    background = Color(0xFFF4F9FC),
    surface = Color(0xFFE9EDF0),
    onBackground = Color(0xFF0C1D26),
    onSurface = Color(0xFF0C1D26)
)

private val CyberSunsetLightColorScheme = lightColorScheme(
    primary = Color(0xFFC00063),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9E2),
    onPrimaryContainer = Color(0xFF3E001D),
    secondary = Color(0xFF984061),
    background = Color(0xFFFFF7F8),
    surface = Color(0xFFFBECEE),
    onBackground = Color(0xFF201A1B),
    onSurface = Color(0xFF201A1B)
)

private val ForestZenLightColorScheme = lightColorScheme(
    primary = Color(0xFF3D6B00),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC0F87E),
    onPrimaryContainer = Color(0xFF0F2000),
    secondary = Color(0xFF556242),
    background = Color(0xFFF8FAF4),
    surface = Color(0xFFEDF2E6),
    onBackground = Color(0xFF191D13),
    onSurface = Color(0xFF191D13)
)

private val WarmEspressoLightColorScheme = lightColorScheme(
    primary = Color(0xFF855300),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDDB4),
    onPrimaryContainer = Color(0xFF2A1700),
    secondary = Color(0xFF705C4E),
    background = Color(0xFFFFF8F5),
    surface = Color(0xFFF6EDE8),
    onBackground = Color(0xFF201A17),
    onSurface = Color(0xFF201A17)
)

@Composable
fun MyApplicationTheme(
    themeName: String = "Black & White",
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        when (themeName) {
            "Deep Slate" -> DeepSlateColorScheme
            "Sky Blue" -> SkyBlueColorScheme
            "Cyber Sunset" -> CyberSunsetColorScheme
            "Forest Zen" -> ForestZenColorScheme
            "Warm Espresso" -> WarmEspressoColorScheme
            "Black & White" -> BlackWhiteColorScheme
            else -> BlackWhiteColorScheme
        }
    } else {
        when (themeName) {
            "Deep Slate" -> DeepSlateLightColorScheme
            "Sky Blue" -> SkyBlueLightColorScheme
            "Cyber Sunset" -> CyberSunsetLightColorScheme
            "Forest Zen" -> ForestZenLightColorScheme
            "Warm Espresso" -> WarmEspressoLightColorScheme
            "Black & White" -> BlackWhiteLightColorScheme
            else -> BlackWhiteLightColorScheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
