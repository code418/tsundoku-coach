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

/**
 * Classic book serif for titles, headings and the big page number.
 *
 * EB Garamond is small for its point size and has fine strokes, so it is only used at 22sp and
 * above and never lighter than Medium. Keep it out of body text, labels and anything small.
 */
val EbGaramond =
  FontFamily(
    variable(R.font.eb_garamond, FontWeight.Medium),
    variable(R.font.eb_garamond, FontWeight.SemiBold),
  )

/** Clean sans for everything else: body text, labels, buttons, numbers in charts. */
val WorkSans =
  FontFamily(
    variable(R.font.work_sans, FontWeight.Normal),
    variable(R.font.work_sans, FontWeight.Medium),
    variable(R.font.work_sans, FontWeight.SemiBold),
    variable(R.font.work_sans, FontWeight.Bold),
  )

private fun serif(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Medium) =
  TextStyle(fontFamily = EbGaramond, fontWeight = weight, fontSize = size.sp, lineHeight = lineHeight.sp)

private fun sans(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0) =
  TextStyle(
    fontFamily = WorkSans,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
  )

val Typography =
  Typography(
    // The session target ("page 184") uses displayLarge.
    displayLarge = serif(68, 64),
    displayMedium = serif(54, 56),
    displaySmall = serif(44, 48),
    headlineLarge = serif(42, 46),
    headlineMedium = serif(34, 40),
    headlineSmall = serif(28, 34),
    titleLarge = serif(24, 30),
    titleMedium = serif(22, 28),
    titleSmall = sans(15, 20, FontWeight.SemiBold),
    bodyLarge = sans(16, 24),
    bodyMedium = sans(14, 21),
    bodySmall = sans(13, 18),
    labelLarge = sans(15, 20, FontWeight.SemiBold),
    labelMedium = sans(13, 16, FontWeight.SemiBold, tracking = 0.4),
    labelSmall = sans(12, 16, FontWeight.Medium, tracking = 0.4),
  )
