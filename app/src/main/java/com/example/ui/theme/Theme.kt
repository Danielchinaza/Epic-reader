package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val EpicDarkColorScheme = darkColorScheme(
    primary = BurnishedGold,
    onPrimary = OnGoldDark,
    primaryContainer = GoldHighlightDark,
    onPrimaryContainer = BurnishedGold,
    secondary = AntiqueBrass,
    onSecondary = OnGoldDark,
    secondaryContainer = VelvetCardHigh,
    onSecondaryContainer = WarmIvory,
    tertiary = MoonstoneAccent,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = WarmIvory,
    surface = VelvetSurface,
    onSurface = WarmIvory,
    surfaceVariant = VelvetCard,
    onSurfaceVariant = MutedParchment,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = VelvetSurface,
    surfaceContainer = VelvetCard,
    surfaceContainerHigh = VelvetCardHigh,
    outline = HairlineDark,
    outlineVariant = HairlineDark,
    error = SoftErrorDark,
    onError = ObsidianBg
)

private val EpicLightColorScheme = lightColorScheme(
    primary = DeepBronze,
    onPrimary = Color.White,
    primaryContainer = GoldHighlightLight,
    onPrimaryContainer = WarmInk,
    secondary = AntiqueBrass,
    onSecondary = WarmInk,
    secondaryContainer = VellumCardHigh,
    onSecondaryContainer = WarmInk,
    tertiary = MoonstoneAccent,
    onTertiary = Color.White,
    background = VellumBg,
    onBackground = WarmInk,
    surface = VellumSurface,
    onSurface = WarmInk,
    surfaceVariant = VellumCard,
    onSurfaceVariant = MutedInk,
    surfaceContainerLowest = VellumCard,
    surfaceContainerLow = VellumBg,
    surfaceContainer = VellumSurface,
    surfaceContainerHigh = VellumCardHigh,
    outline = HairlineLight,
    outlineVariant = HairlineLight,
    error = SoftErrorLight,
    onError = Color.White
)

@Composable
fun EpicReaderTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) EpicDarkColorScheme else EpicLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = EpicTypography,
        content = content
    )
}
