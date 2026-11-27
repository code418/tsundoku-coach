package com.agilepixel.tsundoku.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/**
 * The app's own look, in light and dark. Dynamic (wallpaper-based) colour is deliberately not
 * used, so the identity is the same on every phone.
 */
@Composable
fun TsundokuTrainerTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = if (darkTheme) DarkColors else LightColors,
    typography = Typography,
    content = content,
  )
}
