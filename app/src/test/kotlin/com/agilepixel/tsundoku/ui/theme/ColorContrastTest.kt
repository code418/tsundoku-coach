package com.agilepixel.tsundoku.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards the accessibility of both colour schemes: text must stay readable on its background. */
class ColorContrastTest {

  private fun contrast(a: Color, b: Color): Float {
    val (lighter, darker) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (lighter + 0.05f) / (darker + 0.05f)
  }

  private fun assertReadable(name: String, foreground: Color, background: Color, minimum: Float = 4.5f) {
    val ratio = contrast(foreground, background)
    assertTrue("$name contrast is $ratio, needs at least $minimum", ratio >= minimum)
  }

  private fun checkScheme(label: String, c: ColorScheme) {
    // Body and secondary text on the page and on cards.
    assertReadable("$label onSurface on surface", c.onSurface, c.surface)
    assertReadable("$label onSurface on card", c.onSurface, c.surfaceContainerLow)
    assertReadable("$label onSurfaceVariant on surface", c.onSurfaceVariant, c.surface)
    assertReadable("$label onSurfaceVariant on card", c.onSurfaceVariant, c.surfaceContainerLow)
    // The accent used as text (the page target) and as a button.
    assertReadable("$label primary on surface", c.primary, c.surface)
    assertReadable("$label primary on card", c.primary, c.surfaceContainerLow)
    assertReadable("$label onPrimary on primary", c.onPrimary, c.primary)
    assertReadable("$label onPrimaryContainer on primaryContainer", c.onPrimaryContainer, c.primaryContainer)
    assertReadable("$label onSecondaryContainer on secondaryContainer", c.onSecondaryContainer, c.secondaryContainer)
    // Graphic marks only need 3:1.
    assertReadable("$label bookmark on surface", c.secondary, c.surface, minimum = 3f)
    assertReadable("$label planned mark on surface", c.outline, c.surface, minimum = 3f)
  }

  @Test fun lightSchemeIsReadable() = checkScheme("light", LightColors)

  @Test fun darkSchemeIsReadable() = checkScheme("dark", DarkColors)
}
