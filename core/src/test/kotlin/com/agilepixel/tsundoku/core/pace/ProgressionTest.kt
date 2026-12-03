package com.agilepixel.tsundoku.core.pace

import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProgressionTest {
  private val everyDay = DayOfWeek.entries.toSet()
  private val reader = AbilityProfile(typicalPages = 20.0)

  private fun book(id: String, pages: Int?, chapters: Boolean = false) = NextReadCandidate(id, pages, chapters)

  @Test
  fun `a typical book is the average of the reader's own shelf, or 300 pages until that is known`() {
    assertEquals(300, Progression.typicalBookPages(emptyList()))
    assertEquals(400, Progression.typicalBookPages(listOf(200, 600)))
    assertEquals(250, Progression.typicalBookPages(listOf(250, 0)))
  }

  @Test
  fun `current pace is expressed as days per book`() {
    // 20 pages a day, every day, is 140 a week: a 280-page book takes two weeks.
    assertEquals(14.0, Progression.currentDaysPerBook(reader, everyDay, 280))
    assertNull(Progression.currentDaysPerBook(AbilityProfile(), everyDay, 280))
  }

  @Test
  fun `bigger reading days count for more in the weekly total`() {
    val weekender = AbilityProfile(typicalPages = 10.0, weekdayFactor = mapOf(SATURDAY to 2.0, SUNDAY to 2.0))
    assertEquals(50.0, Progression.pagesPerWeek(weekender, setOf(MONDAY, SATURDAY, SUNDAY)))
  }

  @Test
  fun `dates are nudged a little only while the reader is short of their goal`() {
    assertEquals(1.05, Progression.stretch(goalDaysPerBook = 14, currentDaysPerBook = 35.0))
    assertEquals(1.0, Progression.stretch(goalDaysPerBook = 14, currentDaysPerBook = 12.0))
    assertEquals(1.0, Progression.stretch(goalDaysPerBook = null, currentDaysPerBook = 35.0))
    assertEquals(1.0, Progression.stretch(goalDaysPerBook = 14, currentDaysPerBook = null))
  }

  @Test
  fun `book after book the pace steps up 5 percent at a time`() {
    val ramp = Progression.ramp(goalDaysPerBook = 7, currentDaysPerBook = 35.0, books = 3)
    assertEquals(listOf(1.05, 1.1025, 1.157625), ramp.map(::sixPlaces))
  }

  private fun sixPlaces(x: Double) = Math.round(x * 1_000_000) / 1_000_000.0

  @Test
  fun `the step up stops at the goal and never runs past it`() {
    // 16 days a book now, 14 wanted: 16/14 as fast again is the goal itself.
    val ramp = Progression.ramp(goalDaysPerBook = 14, currentDaysPerBook = 16.0, books = 6)
    val atGoal = sixPlaces(16.0 / 14)
    assertEquals(listOf(1.05, 1.1025, atGoal, atGoal, atGoal, atGoal), ramp.map(::sixPlaces))
  }

  @Test
  fun `with no goal, or the goal already met, every book is paced level`() {
    assertEquals(List(3) { 1.0 }, Progression.ramp(goalDaysPerBook = null, currentDaysPerBook = 35.0, books = 3))
    assertEquals(List(3) { 1.0 }, Progression.ramp(goalDaysPerBook = 14, currentDaysPerBook = 12.0, books = 3))
    assertEquals(List(3) { 1.0 }, Progression.ramp(goalDaysPerBook = 14, currentDaysPerBook = null, books = 3))
    assertEquals(emptyList(), Progression.ramp(goalDaysPerBook = 7, currentDaysPerBook = 35.0, books = 0))
  }

  @Test
  fun `the goal is reached when the usual pace meets it`() {
    assertTrue(Progression.goalReached(14, 14.0))
    assertFalse(Progression.goalReached(14, 20.0))
    assertFalse(Progression.goalReached(null, 5.0))
  }

  @Test
  fun `with nothing finished yet the shortest book comes first`() {
    val order = Progression.nextReads(listOf(book("long", 600), book("short", 120), book("medium", 300)), null, AbilityProfile())

    assertEquals(listOf("short", "medium", "long"), order.map { it.id })
  }

  @Test
  fun `after a comfortable book the next is a little longer`() {
    val finished = FinishedBook(pageCount = 300, pagesPerReadingDay = 20.0)

    val order = Progression.nextReads(listOf(book("shorter", 200), book("step-up", 340), book("epic", 900)), finished, reader)

    assertEquals("step-up", order.first().id)
  }

  @Test
  fun `after a book that was hard going something lighter is offered`() {
    val finished = FinishedBook(pageCount = 500, pagesPerReadingDay = 10.0) // half the usual pace

    val order = Progression.nextReads(listOf(book("another-long", 540), book("lighter", 320)), finished, reader)

    assertEquals("lighter", order.first().id)
  }

  @Test
  fun `books whose length is known come before those that cannot be paced yet`() {
    val order = Progression.nextReads(listOf(book("unknown", null), book("known", 800)), FinishedBook(200, 20.0), reader)

    assertEquals(listOf("known", "unknown"), order.map { it.id })
  }

  @Test
  fun `between equally suitable books, one with chapters wins`() {
    val order = Progression.nextReads(listOf(book("a-plain", 300), book("b-chapters", 300, chapters = true)), null, AbilityProfile())

    assertEquals("b-chapters", order.first().id)
  }

  @Test
  fun `one suggestion and two alternatives at most`() {
    val many = (1..10).map { book("b$it", 100 * it) }
    assertEquals(3, Progression.nextReads(many, null, AbilityProfile()).size)
    assertTrue(Progression.nextReads(emptyList(), null, AbilityProfile()).isEmpty())
  }
}
