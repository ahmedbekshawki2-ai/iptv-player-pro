package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.local.AppThemeMode

private val IptvDarkColorScheme = darkColorScheme(
    primary = ElectricSapphire,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF172B5E),
    onPrimaryContainer = BrightCyanBlue,
    secondary = RoyalViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2B1D54),
    onSecondaryContainer = SoftLavender,
    tertiary = EmeraldOnline,
    onTertiary = Color.White,
    background = ObsidianBlack,
    onBackground = TextPrimaryDark,
    surface = DeepMidnight,
    onSurface = TextPrimaryDark,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = DeepMidnight,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceCard,
    surfaceContainerHighest = SurfaceHighest,
    outline = OutlineSubtleDark,
    outlineVariant = Color(0xFF1A2744),
    error = LivePulseRed,
    onError = Color.White
)

private val IptvAmoledColorScheme = IptvDarkColorScheme.copy(
    background = PureBlack,
    surface = PureBlack,
    surfaceContainerLowest = PureBlack,
    surfaceContainerLow = AmoledSurface,
    surfaceContainer = AmoledSurface,
    surfaceContainerHigh = AmoledCard,
    surfaceContainerHighest = Color(0xFF18223A)
)

private val IptvLightColorScheme = lightColorScheme(
    primary = DeepSapphire,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = DeepViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE9FE),
    onSecondaryContainer = Color(0xFF4C1D95),
    tertiary = EmeraldOnline,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    error = LivePulseRed,
    onError = Color.White
)

val IptvShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun IptvPlayerProTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.DARK -> IptvDarkColorScheme
        AppThemeMode.AMOLED -> IptvAmoledColorScheme
        AppThemeMode.LIGHT -> IptvLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = IptvShapes,
        content = content
    )
}
