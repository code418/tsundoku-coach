package com.agilepixel.tsundoku.core.remind

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReminderPolicyTest {
  // Monday 2 November 2026.
  private val monday = LocalDate.of(2026, 11, 2)
  private val readingDay =
    ReminderFacts(enabled = true, today = monday, readingDays = setOf(DayOfWeek.MONDAY, DayOfWeek.SATURDAY), hasBookInProgress = true, lastReadDay = monday.minusDays(2), remindersSinceLastRead = 0)

  @Test
  fun `a reminder is shown on a reading day with a book on the go`() {
    assertTrue(ReminderPolicy.shouldRemind(readingDay))
  }

  @Test
  fun `reminders are off unless the reader has asked for them`() {
    assertFalse(ReminderPolicy.shouldRemind(readingDay.copy(enabled = false)))
  }

  @Test
  fun `no reminder on a day off`() {
    assertFalse(ReminderPolicy.shouldRemind(readingDay.copy(today = monday.plusDays(1))))
  }

  @Test
  fun `no reminder when the reader has already read today`() {
    assertFalse(ReminderPolicy.shouldRemind(readingDay.copy(lastReadDay = monday)))
  }

  @Test
  fun `no reminder when there is no book being read`() {
    assertFalse(ReminderPolicy.shouldRemind(readingDay.copy(hasBookInProgress = false)))
  }

  @Test
  fun `after three unanswered reminders the app goes quiet`() {
    assertTrue(ReminderPolicy.shouldRemind(readingDay.copy(remindersSinceLastRead = 2)))
    assertFalse(ReminderPolicy.shouldRemind(readingDay.copy(remindersSinceLastRead = 3)))
    assertFalse(ReminderPolicy.shouldRemind(readingDay.copy(remindersSinceLastRead = 9, lastReadDay = monday.minusDays(40))))
  }

  @Test
  fun `a reader who has never logged anything can still be reminded`() {
    assertTrue(ReminderPolicy.shouldRemind(readingDay.copy(lastReadDay = null)))
  }
}
