package com.agilepixel.tsundoku.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.agilepixel.tsundoku.R

// Both fonts are variable fonts bundled with the app (SIL Open Font License, see docs/licenses).

private fun variable(resId: Int, weight: FontWeight) =
  Font(resId, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/** Serif for book titles, headings and the big page number. */
val Literata =
  FontFamily(
    variable(R.font.literata, FontWeight.Normal),
    variable(R.font.literata, FontWeight.Medium),
    variable(R.font.literata, FontWeight.SemiBold),
  )

/** Clean sans for everything else: body text, labels, numbers in charts. */
val Figtree =
  FontFamily(
    variable(R.font.figtree, FontWeight.Normal),
    variable(R.font.figtree, FontWeight.Medium),
    variable(R.font.figtree, FontWeight.SemiBold),
    variable(R.font.figtree, FontWeight.Bold),
  )

private fun serif(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Medium) =
  TextStyle(fontFamily = Literata, fontWeight = weight, fontSize = size.sp, lineHeight = lineHeight.sp)

private fun sans(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0) =
  TextStyle(
    fontFamily = Figtree,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
  )

val Typography =
  Typography(
    // The session target ("page 184") uses displayLarge.
    displayLarge = serif(56, 60),
    displayMedium = serif(44, 50),
    displaySmall = serif(36, 42),
    headlineLarge = serif(34, 40),
    headlineMedium = serif(28, 34),
    headlineSmall = serif(24, 30),
    titleLarge = serif(20, 26),
    titleMedium = serif(18, 24),
    titleSmall = sans(15, 20, FontWeight.SemiBold),
    bodyLarge = sans(16, 24),
    bodyMedium = sans(15, 22),
    bodySmall = sans(13, 18),
    labelLarge = sans(16, 20, FontWeight.SemiBold),
    labelMedium = sans(13, 16, FontWeight.SemiBold, tracking = 0.4),
    labelSmall = sans(12, 16, FontWeight.Medium, tracking = 0.4),
  )
