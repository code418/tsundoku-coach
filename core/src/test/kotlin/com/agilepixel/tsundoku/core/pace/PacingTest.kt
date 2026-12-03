package com.agilepixel.tsundoku.core.pace

import com.agilepixel.tsundoku.core.book.Chapter
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PacingTest {
  // Monday 2 November 2026.
  private val monday = LocalDate.of(2026, 11, 2)
  private val everyDay = DayOfWeek.entries.toSet()
  private val fourDays = setOf(MONDAY, WEDNESDAY, FRIDAY, SUNDAY)
  private val noLog = AbilityProfile()

  private fun sessions(vararg pagesByOffset: Pair<Int, Int>, minutes: Int? = null): List<ReadingSession> {
    var page = 0
    return pagesByOffset.map { (daysAgo, pages) -> ReadingSession("b", monday.minusDays(daysAgo.toLong()), page, page + pages, minutes).also { page += pages } }
  }

  @Test
  fun `the pages left are shared evenly over the reading days that remain`() {
    val book = BookProgress(pageCount = 100, currentPage = 0)
    val schedule = ReadingSchedule(finishBy = monday.plusDays(9), readingDays = everyDay)

    assertEquals(10, Pacing.target(monday, book, schedule, noLog)!!.pages)
  }

  @Test
  fun `only the reader's reading days count`() {
    val schedule = ReadingSchedule(finishBy = monday.plusDays(6), readingDays = fourDays)

    assertEquals(listOf(monday, monday.plusDays(2), monday.plusDays(4), monday.plusDays(6)), Pacing.sessionDays(monday, schedule))
    assertEquals(25, Pacing.target(monday, BookProgress(100, 0), schedule, noLog)!!.pages)
  }

  @Test
  fun `planned pages always add up to exactly what is left and end on the last page`() {
    val book = BookProgress(pageCount = 317, currentPage = 41)
    val schedule = ReadingSchedule(monday.plusDays(20), fourDays)
    val profile = AbilityProfile(weekdayFactor = mapOf(SUNDAY to 2.0, WEDNESDAY to 0.5))

    val planned = Pacing.plannedPages(monday, book, schedule, profile)

    assertEquals(276, planned.sumOf { it.second })
    assertTrue(planned.all { it.second >= 0 })
    assertEquals(schedule.finishBy.let { d -> generateSequence(d) { it.minusDays(1) }.first { it.dayOfWeek in fourDays } }, planned.last().first)
  }

  @Test
  fun `days that usually carry more get a bigger share`() {
    val book = BookProgress(300, 0)
    val schedule = ReadingSchedule(monday.plusDays(6), setOf(MONDAY, SATURDAY, SUNDAY))
    val weekendReader = AbilityProfile(weekdayFactor = mapOf(SATURDAY to 2.0, SUNDAY to 2.0))

    val planned = Pacing.plannedPages(monday, book, schedule, weekendReader).toMap()

    assertEquals(60, planned[monday])
    assertEquals(120, planned[monday.plusDays(5)])
    assertEquals(120, planned[monday.plusDays(6)])
  }

  @Test
  fun `a target lands on a chapter break when one is close`() {
    val chapters = listOf(Chapter("One", 1), Chapter("Two", 12), Chapter("Three", 30))
    val book = BookProgress(100, 0, chapters)
    val schedule = ReadingSchedule(monday.plusDays(9), everyDay) // 10 pages a day

    val target = Pacing.target(monday, book, schedule, noLog)!!

    assertEquals(11, target.toPage, "chapter one ends on page 11, one page past the even share")
    assertEquals(1, target.chapterNumber)
    assertEquals(target.chapterTitle, "One")
  }

  @Test
  fun `a target stays a plain page number when no chapter break is close`() {
    val chapters = listOf(Chapter("One", 1), Chapter("Two", 40))
    val book = BookProgress(100, 0, chapters)

    val target = Pacing.target(monday, book, ReadingSchedule(monday.plusDays(9), everyDay), noLog)!!

    assertEquals(10, target.toPage)
    assertNull(target.chapterNumber)
  }

  @Test
  fun `without chapters the target is always a page number`() {
    val target = Pacing.target(monday, BookProgress(100, 20), ReadingSchedule(monday.plusDays(7), everyDay), noLog)!!

    assertEquals(20, target.fromPage)
    assertEquals(30, target.toPage)
    assertNull(target.chapterNumber)
  }

  @Test
  fun `a few pages left over at the end are folded into the last session`() {
    val book = BookProgress(pageCount = 101, currentPage = 90)
    val schedule = ReadingSchedule(monday.plusDays(1), everyDay) // would be 6 then 5

    val target = Pacing.target(monday, BookProgress(101, 91), ReadingSchedule(monday, everyDay), noLog)!!
    assertTrue(target.finishesBook)
    assertEquals(101, target.toPage)
    assertNotNull(Pacing.target(monday, book, schedule, noLog))
  }

  @Test
  fun `reading beyond the target simply lightens what remains`() {
    val schedule = ReadingSchedule(monday.plusDays(9), everyDay)
    val asPlanned = Pacing.target(monday.plusDays(1), BookProgress(100, 10), schedule, noLog)!!
    val afterReadingAhead = Pacing.target(monday.plusDays(1), BookProgress(100, 37), schedule, noLog)!!

    assertEquals(10, asPlanned.pages)
    assertEquals(7, afterReadingAhead.pages)
  }

  @Test
  fun `a short or skipped session is absorbed by the ones that remain`() {
    val schedule = ReadingSchedule(monday.plusDays(9), everyDay)
    // Three days in and only 4 pages read: 96 pages over 7 days.
    val target = Pacing.target(monday.plusDays(3), BookProgress(100, 4), schedule, noLog)!!

    assertEquals(14, target.pages)
  }

  @Test
  fun `reading on a day off still gets a target`() {
    val schedule = ReadingSchedule(monday.plusDays(13), setOf(WEDNESDAY, SUNDAY))

    val target = Pacing.target(monday, BookProgress(100, 0), schedule, noLog)!!

    assertEquals(25, target.pages, "the next planned session's share")
  }

  @Test
  fun `a finished book has no target`() {
    assertNull(Pacing.target(monday, BookProgress(100, 100), ReadingSchedule(monday.plusDays(3), everyDay), noLog))
  }

  @Test
  fun `a target never asks for far more than the reader has shown they manage`() {
    val profile = Ability.profile(sessions(1 to 10, 2 to 10, 3 to 10))
    // 300 pages by tomorrow would be 150 a day.
    val target = Pacing.target(monday, BookProgress(300, 0), ReadingSchedule(monday.plusDays(1), everyDay), profile)!!

    assertEquals(15, target.pages, "one and a half times their usual 10 pages")
  }

  @Test
  fun `time estimates come from measured speed and are rounded`() {
    val timed = Ability.profile(sessions(1 to 20, 2 to 20, minutes = 30))
    val target = Pacing.target(monday, BookProgress(200, 0), ReadingSchedule(monday.plusDays(9), everyDay), timed)!!

    assertEquals(20, target.pages)
    assertEquals(30, target.estimatedMinutes)
    assertNull(Pacing.target(monday, BookProgress(200, 0), ReadingSchedule(monday.plusDays(9), everyDay), noLog)!!.estimatedMinutes)
  }

  // --- The finish date -----------------------------------------------------------------

  @Test
  fun `a realistic finish date is left alone`() {
    val profile = Ability.profile(sessions(1 to 10, 2 to 10, 3 to 10))
    val schedule = ReadingSchedule(monday.plusDays(9), everyDay)

    assertEquals(schedule.finishBy, Pacing.adjustedFinishDate(monday, BookProgress(100, 0), schedule, profile))
    assertEquals(schedule.finishBy, Pacing.adjustedFinishDate(monday, BookProgress(140, 0), schedule, profile), "a little above usual is still fine")
  }

  @Test
  fun `a date needing far more than the reader manages moves to one their usual pace reaches`() {
    val profile = Ability.profile(sessions(1 to 10, 2 to 10, 3 to 10))
    val schedule = ReadingSchedule(monday.plusDays(9), everyDay) // 10 days x 10 pages = 100 comfortable

    val moved = Pacing.adjustedFinishDate(monday, BookProgress(300, 0), schedule, profile)

    assertEquals(monday.plusDays(29), moved, "300 pages at 10 a day")
  }

  @Test
  fun `a date that has passed moves forward, even with no log`() {
    val schedule = ReadingSchedule(monday.minusDays(3), everyDay)

    val moved = Pacing.adjustedFinishDate(monday, BookProgress(100, 50), schedule, noLog)

    assertEquals(monday.plusDays(4), moved, "50 pages at the gentle default of 10 a day")
  }

  @Test
  fun `the date never moves when there is no log to judge by`() {
    val schedule = ReadingSchedule(monday.plusDays(1), everyDay)
    assertEquals(schedule.finishBy, Pacing.adjustedFinishDate(monday, BookProgress(900, 0), schedule, noLog))
  }

  @Test
  fun `the date never moves earlier`() {
    val profile = Ability.profile(sessions(1 to 80, 2 to 80, 3 to 80))
    val schedule = ReadingSchedule(monday.plusDays(60), everyDay)
    assertEquals(schedule.finishBy, Pacing.adjustedFinishDate(monday, BookProgress(100, 0), schedule, profile))
  }

  @Test
  fun `after a long break the first targets back are smaller and the date moves to suit`() {
    // Reading 20 pages a day until three weeks ago.
    val profile = Ability.profile(sessions(21 to 20, 22 to 20, 23 to 20))
    val schedule = ReadingSchedule(monday.plusDays(4), everyDay)
    val book = BookProgress(200, 0)

    assertEquals(12.0, profile.comfortablePages(monday))
    val target = Pacing.target(monday, book, schedule, profile)!!
    assertEquals(18, target.pages, "eased back: 12 comfortable pages, at most half as much again")
    assertTrue(Pacing.adjustedFinishDate(monday, book, schedule, profile).isAfter(schedule.finishBy))
  }

  @Test
  fun `nothing in a target mentions what was not done`() {
    // The output types have no field for missed sessions, shortfalls or streaks; this pins that.
    val fields = SessionTarget::class.java.declaredFields.map { it.name.lowercase() }
    assertFalse(fields.any { "miss" in it || "behind" in it || "late" in it || "streak" in it || "short" in it })
  }

  // --- Suggesting a date ------------------------------------------------------------------

  @Test
  fun `a suggested date uses a gentle default before there is a log`() {
    assertEquals(monday.plusDays(9), Pacing.suggestedFinishDate(monday, 100, everyDay, noLog))
    assertEquals(monday.plusDays(16), Pacing.suggestedFinishDate(monday, 100, fourDays, noLog), "four reading days a week")
  }

  @Test
  fun `a suggested date follows the reader's pace, and a stretch makes it a little sooner`() {
    val profile = Ability.profile(sessions(1 to 20, 2 to 20, 3 to 20))

    assertEquals(monday.plusDays(14), Pacing.suggestedFinishDate(monday, 300, everyDay, profile))
    assertEquals(monday.plusDays(13), Pacing.suggestedFinishDate(monday, 300, everyDay, profile, stretch = 1.1))
  }

  @Test
  fun `a suggested date gives bigger days their due`() {
    val weekend = AbilityProfile(typicalPages = 10.0, weekdayFactor = mapOf(SATURDAY to 3.0, SUNDAY to 3.0))
    // Mon-Fri 50 pages, Sat 30, Sun 30 = 110 by the first Sunday.
    assertEquals(monday.plusDays(6), Pacing.suggestedFinishDate(monday, 110, everyDay, weekend))
  }

  @Test
  fun `a book that starts later is paced at the reader's pace today, not eased back as after a break`() {
    val profile = Ability.profile(sessions(1 to 20, 2 to 20, 3 to 20))
    val inAMonth = monday.plusDays(30)

    // 300 pages at 20 a day is 15 days, whenever the book begins.
    assertEquals(inAMonth.plusDays(14), Pacing.suggestedFinishDate(monday, 300, everyDay, profile, startingOn = inAMonth))
  }
}
