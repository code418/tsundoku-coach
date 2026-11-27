package com.agilepixel.tsundoku.core.remind

import java.time.DayOfWeek
import java.time.LocalDate

/** What the app knows when a reminder is due. */
data class ReminderFacts(
  /** The reader has asked for reminders. They are off unless switched on. */
  val enabled: Boolean,
  val today: LocalDate,
  val readingDays: Set<DayOfWeek>,
  val hasBookInProgress: Boolean,
  val lastReadDay: LocalDate?,
  /** Reminders shown since the reader last logged any reading. */
  val remindersSinceLastRead: Int,
)

/**
 * Decides whether to show a reading reminder. A reminder is an invitation on a day the reader
 * chose to read, and it gives up politely: after a few go unanswered the app stops asking until
 * the reader comes back of their own accord.
 */
object ReminderPolicy {
  /** Unanswered reminders after which the app goes quiet. */
  const val QUIET_AFTER = 3

  fun shouldRemind(facts: ReminderFacts): Boolean =
    facts.enabled &&
      facts.hasBookInProgress &&
      facts.today.dayOfWeek in facts.readingDays &&
      facts.lastReadDay != facts.today &&
      facts.remindersSinceLastRead < QUIET_AFTER
}
