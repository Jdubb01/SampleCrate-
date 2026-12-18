package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioAmber,
    onPrimary = StudioObsidian,
    primaryContainer = StudioAmberContainer,
    onPrimaryContainer = StudioAmberLight,
    secondary = CrateCyan,
    onSecondary = StudioObsidian,
    secondaryContainer = CrateCyanContainer,
    onSecondaryContainer = CrateCyan,
    tertiary = ElectricCoral,
    onTertiary = Color.White,
    tertiaryContainer = ElectricCoralContainer,
    onTertiaryContainer = ElectricCoral,
    background = StudioObsidian,
    onBackground = StudioTextPrimary,
    surface = StudioSurface,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioSurfaceHigh,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceHigh,
    surfaceContainerHigh = StudioSurfaceHighest,
    outline = StudioOutline,
    outlineVariant = StudioSurfaceHighest,
    error = ElectricCoral,
    onError = Color.White
)

private val StudioLightColorScheme = lightColorScheme(
    primary = SleeveAmber,
    onPrimary = Color.White,
    primaryContainer = SleeveAmberContainer,
    onPrimaryContainer = StudioObsidian,
    secondary = SleeveCyan,
    onSecondary = Color.White,
    secondaryContainer = SleeveCyanContainer,
    onSecondaryContainer = StudioObsidian,
    tertiary = SleeveCoral,
    onTertiary = Color.White,
    tertiaryContainer = SleeveCoralContainer,
    onTertiaryContainer = StudioObsidian,
    background = SleeveIvory,
    onBackground = SleeveTextPrimary,
    surface = SleeveSurface,
    onSurface = SleeveTextPrimary,
    surfaceVariant = SleeveSurfaceHigh,
    onSurfaceVariant = SleeveTextSecondary,
    outline = Color(0xFFC5BEB0)
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SampleCrateTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> StudioDarkColorScheme
        else -> StudioLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = StudioShapes,
        content = content
    )
}
