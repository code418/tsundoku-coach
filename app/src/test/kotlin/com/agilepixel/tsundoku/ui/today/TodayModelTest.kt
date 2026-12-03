package com.agilepixel.tsundoku.ui.today

import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.book.Chapter
import com.agilepixel.tsundoku.core.pace.ReadingSession
import com.agilepixel.tsundoku.reading.ReaderProfile
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayModelTest {
  // Wednesday 4 November 2026.
  private val today = LocalDate.of(2026, 11, 4)
  private val reader = ReaderProfile()

  private fun book(
    id: String = "b",
    status: ShelfBook.Status = ShelfBook.Status.Reading,
    pageCount: Int? = 100,
    currentPage: Int = 0,
    finishBy: LocalDate? = today.plusDays(9),
    chapters: List<Chapter> = emptyList(),
  ) = ShelfBook(id, "Title $id", "Author", null, status, pageCount, chapters.isNotEmpty(), currentPage, chapters, finishBy)

  private fun session(daysAgo: Long, pages: Int, bookId: String = "b") = ReadingSession(bookId, today.minusDays(daysAgo), 0, pages)

  private fun build(shelf: List<ShelfBook>, sessions: List<ReadingSession> = emptyList(), profile: ReaderProfile = reader) =
    TodayModel.build(today, shelf, sessions, profile)

  @Test
  fun `a book being read gets today's stopping point`() {
    val (state, moved) = build(listOf(book(currentPage = 20)))

    val reading = state.reading.single()
    assertEquals(20, reading.target.fromPage)
    assertEquals(28, reading.target.toPage)
    assertTrue(moved.isEmpty())
    assertFalse(state.loading)
  }

  @Test
  fun `before any reading today, nothing is counted as read today`() {
    val (state, _) = build(listOf(book(currentPage = 20)), listOf(session(1, 20)))

    assertEquals(0, state.reading.single().pagesReadToday)
  }

  @Test
  fun `once the book has been read today, the card looks ahead to the next session`() {
    val readToday = listOf(ReadingSession("b", today, 20, 50))
    val (tonight, _) = build(listOf(book(currentPage = 50)), readToday)

    val reading = tonight.reading.single()
    assertEquals(30, reading.pagesReadToday)
    assertEquals(50, reading.target.fromPage)
    // Today's reading is not asked for again: tonight shows what tomorrow morning will.
    val (tomorrow, _) = TodayModel.build(today.plusDays(1), listOf(book(currentPage = 50)), readToday, reader)
    assertEquals(tomorrow.reading.single().target, reading.target)
    assertEquals("the week ahead plans the same", tomorrow.week[3].pagesPlanned, tonight.week[3].pagesPlanned)
  }

  @Test
  fun `reading another book today does not count for this one`() {
    val (state, _) = build(listOf(book("a", currentPage = 20), book("b", currentPage = 40)), listOf(ReadingSession("b", today, 30, 40)))

    assertEquals(0, state.reading.first { it.id == "a" }.pagesReadToday)
    assertEquals(10, state.reading.first { it.id == "b" }.pagesReadToday)
  }

  @Test
  fun `books that are waiting, finished or of unknown length have no target`() {
    val (state, _) = build(listOf(book("a", ShelfBook.Status.UpNext), book("b", ShelfBook.Status.Finished, currentPage = 100), book("c", pageCount = null)))

    assertTrue(state.reading.isEmpty())
    assertEquals(listOf("a"), state.readyToStart.map { it.id })
    assertFalse(state.shelfIsEmpty)
  }

  @Test
  fun `the chapter the reader is in is shown when chapters are known`() {
    val chapters = listOf(Chapter("One", 1), Chapter("Two", 31), Chapter("Three", 61))
    val (state, _) = build(listOf(book(currentPage = 40, chapters = chapters)))

    assertEquals(2, state.reading.single().currentChapter)
    assertEquals(3, state.reading.single().chapterCount)
  }

  @Test
  fun `a finish date that has passed is moved and reported for saving`() {
    val (state, moved) = build(listOf(book(currentPage = 50, finishBy = today.minusDays(5))))

    val newDate = state.reading.single().finishBy
    assertTrue(newDate.isAfter(today))
    assertEquals(listOf(MovedFinishDate("b", newDate)), moved)
  }

  @Test
  fun `after a long gap the screen simply shows the next target`() {
    val longAgo = (30L..34L).map { session(it, 10) }
    val (state, _) = build(listOf(book(currentPage = 50, finishBy = today.plusDays(2))), longAgo)

    val target = state.reading.single().target
    assertTrue("eased back, never more than the reader manages: ${target.pages}", target.pages in 1..9)
  }

  @Test
  fun `the week shows what was read and what is still planned`() {
    // Monday 12 pages, Tuesday nothing, today (Wednesday) not yet read.
    val (state, _) = build(listOf(book(currentPage = 12)), listOf(session(2, 12)))

    val week = state.week
    assertEquals(DayOfWeek.entries, week.map { it.day })
    assertEquals(12, week[0].pagesRead)
    assertEquals(0, week[0].pagesPlanned)
    assertEquals("a day with no reading is just empty", 0 to 0, week[1].pagesRead to week[1].pagesPlanned)
    assertTrue(week[2].isToday)
    assertEquals(state.reading.single().target.pages, week[2].pagesPlanned)
    assertTrue(week[3].pagesPlanned > 0)
    assertEquals(12, state.pagesThisWeek)
  }

  @Test
  fun `once today has been read its plan is no longer shown`() {
    val (state, _) = build(listOf(book(currentPage = 10)), listOf(session(0, 10)))

    val wednesday = state.week[2]
    assertEquals(10, wednesday.pagesRead)
    assertEquals(0, wednesday.pagesPlanned)
  }

  @Test
  fun `days off have nothing planned`() {
    val weekends = ReaderProfile(readingDays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))
    val (state, _) = build(listOf(book()), profile = weekends)

    assertEquals(0, state.week[2].pagesPlanned)
    assertEquals(0, state.week[3].pagesPlanned)
    assertTrue(state.week[5].pagesPlanned > 0)
    assertTrue("reading on a day off still gets a target", state.reading.single().target.pages > 0)
  }

  @Test
  fun `growth is mentioned only once there is enough to go on, and only when it is growth`() {
    val early = (20L..24L).map { session(it, 10) }
    val recent = (1L..5L).map { session(it, 24) }

    val (grown, _) = build(listOf(book()), early + recent)
    assertEquals(10, grown.typicalPagesAtStart)
    assertTrue(grown.typicalPagesNow!! > 10)

    val (tooSoon, _) = build(listOf(book()), recent)
    assertNull(tooSoon.typicalPagesNow)

    val (slower, _) = build(listOf(book()), (20L..24L).map { session(it, 24) } + (1L..5L).map { session(it, 10) })
    assertNull("reading less than before is never pointed out", slower.typicalPagesNow)
    assertNull(slower.typicalPagesAtStart)
  }

  @Test
  fun `an empty shelf is recognised`() {
    val (state, _) = build(emptyList())
    assertTrue(state.shelfIsEmpty)
    assertTrue(state.reading.isEmpty())
  }
}
