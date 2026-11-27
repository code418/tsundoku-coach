package com.agilepixel.tsundoku.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// "Warm and bookish": paper-toned surfaces, a deep green as the one strong accent, and a
// bookmark red used sparingly for today's marker. The roles map onto Material 3 like this:
//   primary    the green: targets, progress, main buttons
//   secondary  the bookmark red: today's marker and the bookmark on the progress bar
//   surface    the page; surfaceContainerLow is a card lying on it
//   outline    planned-but-not-yet-read marks; outlineVariant is hairlines and empty tracks

val LightColors: ColorScheme =
  lightColorScheme(
    primary = Color(0xFF1F5C4A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFE5DB),
    onPrimaryContainer = Color(0xFF0D3528),
    inversePrimary = Color(0xFF8CCBB3),
    secondary = Color(0xFFB23A2E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF8E4DF),
    onSecondaryContainer = Color(0xFF5A1810),
    tertiary = Color(0xFF7A5C1E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF3E3BE),
    onTertiaryContainer = Color(0xFF3D2C06),
    background = Color(0xFFF4EFE6),
    onBackground = Color(0xFF2A2622),
    surface = Color(0xFFF4EFE6),
    onSurface = Color(0xFF2A2622),
    surfaceVariant = Color(0xFFEFE8DB),
    onSurfaceVariant = Color(0xFF6B6258),
    surfaceTint = Color(0xFF1F5C4A),
    inverseSurface = Color(0xFF2A2622),
    inverseOnSurface = Color(0xFFF4EFE6),
    outline = Color(0xFF8A8073),
    outlineVariant = Color(0xFFE2D9CA),
    surfaceBright = Color(0xFFFFFCF6),
    surfaceDim = Color(0xFFE2DACB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFCF6),
    surfaceContainer = Color(0xFFFAF5EC),
    surfaceContainerHigh = Color(0xFFEFE8DB),
    surfaceContainerHighest = Color(0xFFE9E1D2),
  )

val DarkColors: ColorScheme =
  darkColorScheme(
    primary = Color(0xFF8CCBB3),
    onPrimary = Color(0xFF0D3528),
    primaryContainer = Color(0xFF235C4B),
    onPrimaryContainer = Color(0xFFCFE5DB),
    inversePrimary = Color(0xFF1F5C4A),
    secondary = Color(0xFFE0705F),
    onSecondary = Color(0xFF3A0F09),
    secondaryContainer = Color(0xFF3A211D),
    onSecondaryContainer = Color(0xFFF8D6CF),
    tertiary = Color(0xFFDDC27E),
    onTertiary = Color(0xFF3D2C06),
    tertiaryContainer = Color(0xFF574313),
    onTertiaryContainer = Color(0xFFF3E3BE),
    background = Color(0xFF1A1714),
    onBackground = Color(0xFFEDE6DA),
    surface = Color(0xFF1A1714),
    onSurface = Color(0xFFEDE6DA),
    surfaceVariant = Color(0xFF2E2923),
    onSurfaceVariant = Color(0xFFB0A596),
    surfaceTint = Color(0xFF8CCBB3),
    inverseSurface = Color(0xFFEDE6DA),
    inverseOnSurface = Color(0xFF2A2622),
    outline = Color(0xFF8A8073),
    outlineVariant = Color(0xFF3D362E),
    surfaceBright = Color(0xFF3D362E),
    surfaceDim = Color(0xFF1A1714),
    surfaceContainerLowest = Color(0xFF141210),
    surfaceContainerLow = Color(0xFF24201B),
    surfaceContainer = Color(0xFF28241F),
    surfaceContainerHigh = Color(0xFF2E2923),
    surfaceContainerHighest = Color(0xFF39332C),
  )
