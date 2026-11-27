package com.agilepixel.tsundoku.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** The language and region the reader's phone is set to, for dates and weekday names. */
@Composable
fun currentLocale(): Locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.ROOT

/** A date written out in full for the reader's locale, e.g. "Sunday, 13 December 2026". */
@Composable
fun formatLongDate(date: LocalDate): String {
  val locale = currentLocale()
  return remember(date, locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(date) }
}

@Composable fun DayOfWeek.shortName(): String = getDisplayName(TextStyle.SHORT, currentLocale())

@Composable fun DayOfWeek.narrowName(): String = getDisplayName(TextStyle.NARROW, currentLocale())

@Composable fun DayOfWeek.fullName(): String = getDisplayName(TextStyle.FULL, currentLocale())

/** A calm message that something needs attention. Uses the soft bookmark tone, never an alarm colour. */
@Composable
fun GentleMessage(text: String, modifier: Modifier = Modifier) {
  Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSecondaryContainer,
    modifier = modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp)).padding(16.dp),
  )
}
