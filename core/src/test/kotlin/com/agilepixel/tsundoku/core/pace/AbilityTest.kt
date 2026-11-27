package com.agilepixel.tsundoku.core.pace

import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.TUESDAY
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AbilityTest {
  // Monday 2 November 2026.
  private val monday = LocalDate.of(2026, 11, 2)

  private fun session(daysAgo: Int, pages: Int, minutes: Int? = null) = ReadingSession("b", monday.minusDays(daysAgo.toLong()), 0, pages, minutes)

  @Test
  fun `no log means nothing is assumed about the reader`() {
    val profile = Ability.profile(emptyList())

    assertNull(profile.typicalPages)
    assertNull(profile.pagesPerMinute)
    assertEquals(10.0, profile.comfortablePages(monday))
    assertEquals(1.0, profile.factorFor(SATURDAY))
  }

  @Test
  fun `typical pages follow the log`() {
    assertEquals(20.0, Ability.profile(listOf(session(1, 20), session(2, 20), session(3, 20))).typicalPages)
  }

  @Test
  fun `recent days count for more than old ones`() {
    val improving = Ability.profile(listOf(session(1, 30), session(2, 30), session(10, 10), session(11, 10)))

    assertTrue(improving.typicalPages!! > 20.0, "leans towards the recent 30s, was ${improving.typicalPages}")
  }

  @Test
  fun `several sittings in one day count as that day's reading`() {
    val profile = Ability.profile(listOf(session(1, 8), session(1, 12), session(2, 20)))

    assertEquals(20.0, profile.typicalPages)
    assertEquals(2, profile.readingDays)
  }

  @Test
  fun `sessions with no pages are ignored`() {
    assertNull(Ability.profile(listOf(session(1, 0))).typicalPages)
  }

  @Test
  fun `a weekday that reliably carries more is learned`() {
    // Two Sundays of 40 pages and several weekdays of 10.
    val log = listOf(session(1, 40), session(8, 40), session(2, 10), session(3, 10), session(4, 10), session(5, 10))

    val profile = Ability.profile(log)

    assertEquals(SUNDAY, monday.minusDays(1).dayOfWeek)
    assertEquals(2.0, profile.factorFor(SUNDAY))
    assertEquals(1.0, profile.factorFor(TUESDAY), "a weekday seen only once is not judged")
  }

  @Test
  fun `days the reader says have more time are used until the log knows better`() {
    val seeded = Ability.profile(emptyList(), longerDays = setOf(SATURDAY, SUNDAY))
    assertEquals(1.5, seeded.factorFor(SATURDAY))

    // The log shows Sundays are in fact ordinary.
    val log = listOf(session(1, 10), session(8, 10), session(2, 10), session(3, 10))
    val learned = Ability.profile(log, longerDays = setOf(SATURDAY, SUNDAY))
    assertEquals(1.0, learned.factorFor(SUNDAY))
    assertEquals(1.5, learned.factorFor(SATURDAY), "still the reader's word for a day with no log")
  }

  @Test
  fun `reading speed comes only from timed sessions`() {
    val profile = Ability.profile(listOf(session(1, 20, minutes = 40), session(2, 30, minutes = 60), session(3, 500)))

    assertEquals(0.5, profile.pagesPerMinute)
    assertNull(Ability.profile(listOf(session(1, 20))).pagesPerMinute)
  }

  @Test
  fun `a long break eases the comfortable amount back, a short one does not`() {
    val profile = Ability.profile(listOf(session(3, 20), session(4, 20)))

    assertEquals(20.0, profile.comfortablePages(monday))
    assertEquals(20.0, profile.comfortablePages(monday.plusDays(9)), "13 days since the last session")
    assertEquals(12.0, profile.comfortablePages(monday.plusDays(11)), "14 days since the last session")
  }
}
