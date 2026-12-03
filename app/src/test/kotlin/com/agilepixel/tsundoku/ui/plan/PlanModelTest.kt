package com.agilepixel.tsundoku.ui.plan

import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.pace.ReadingSession
import com.agilepixel.tsundoku.reading.ReaderProfile
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanModelTest {
  private val today = LocalDate.of(2026, 11, 2)

  private fun book(id: String, status: ShelfBook.Status, pages: Int?, currentPage: Int = 0, finishBy: LocalDate? = null) =
    ShelfBook(id, if (pages == null && id.startsWith("97")) id else "Title $id", "", null, status, pages, false, currentPage, emptyList(), finishBy)

  /** Twenty pages a day for the last five days. */
  private val steadyLog = (1L..5L).map { ReadingSession("x", today.minusDays(it), 0, 20) }

  private fun build(shelf: List<ShelfBook>, sessions: List<ReadingSession> = steadyLog, reader: ReaderProfile = ReaderProfile()) =
    PlanModel.build(today, shelf, sessions, reader)

  @Test
  fun `books being read come first with their own dates`() {
    val plan = build(listOf(book("next", ShelfBook.Status.UpNext, 100), book("now", ShelfBook.Status.Reading, 200, 50, today.plusDays(10))))

    assertEquals(listOf("now", "next"), plan.books.map { it.id })
    assertEquals(today.plusDays(10), plan.books[0].finishBy)
    assertTrue(plan.books[0].reading)
  }

  @Test
  fun `waiting books follow one after another at the reader's pace`() {
    val plan = build(listOf(book("a", ShelfBook.Status.UpNext, 100), book("b", ShelfBook.Status.UpNext, 200)))

    // 20 pages a day: 100 pages takes 5 days, then 200 pages takes 10 more.
    assertEquals(today.plusDays(4), plan.books[0].finishBy)
    assertEquals(today.plusDays(14), plan.books[1].finishBy)
  }

  @Test
  fun `waiting books start after the book being read is due to finish`() {
    val plan = build(listOf(book("now", ShelfBook.Status.Reading, 200, 0, today.plusDays(9)), book("next", ShelfBook.Status.UpNext, 100)))

    assertEquals(today.plusDays(14), plan.books[1].finishBy)
  }

  @Test
  fun `shorter books are planned first`() {
    val plan = build(listOf(book("long", ShelfBook.Status.UpNext, 600), book("short", ShelfBook.Status.UpNext, 120)))
    assertEquals(listOf("short", "long"), plan.books.map { it.id })
  }

  @Test
  fun `books of unknown length are listed last without a date`() {
    val plan = build(listOf(book("9790000000001", ShelfBook.Status.UpNext, null), book("known", ShelfBook.Status.UpNext, 100)))

    assertEquals(listOf("known", "9790000000001"), plan.books.map { it.id })
    assertNull(plan.books[1].finishBy)
    assertEquals("an unidentified book has no title to show", "", plan.books[1].title)
  }

  @Test
  fun `finished books are not part of the plan`() {
    assertTrue(build(listOf(book("done", ShelfBook.Status.Finished, 100, 100))).books.isEmpty())
  }

  @Test
  fun `current pace is the days a typical book from the shelf takes`() {
    // 140 pages a week; the shelf's books average 280 pages.
    val plan = build(listOf(book("a", ShelfBook.Status.UpNext, 200), book("b", ShelfBook.Status.UpNext, 360)))
    assertEquals(14, plan.currentDaysPerBook)
  }

  @Test
  fun `with no log there is no pace to state and a gentle default paces the plan`() {
    val plan = build(listOf(book("a", ShelfBook.Status.UpNext, 100)), sessions = emptyList())

    assertNull(plan.currentDaysPerBook)
    assertEquals(today.plusDays(9), plan.books.single().finishBy)
  }

  @Test
  fun `a goal faster than the current pace brings dates forward a little`() {
    val shelf = listOf(book("a", ShelfBook.Status.UpNext, 300), book("b", ShelfBook.Status.UpNext, 300))
    val level = build(shelf)
    val stretched = build(shelf, reader = ReaderProfile(goalDaysPerBook = 7))

    assertFalse(stretched.goalReached)
    assertTrue(stretched.books.last().finishBy!!.isBefore(level.books.last().finishBy))
    // A small step, not a leap: 300 pages at 21 a day instead of 20.
    assertEquals(level.books.first().finishBy, stretched.books.first().finishBy)
  }

  @Test
  fun `books further down the queue are not slowed as if the reader had stopped`() {
    val plan = build((1..4).map { book("b$it", ShelfBook.Status.UpNext, 300) })

    // 20 pages a day: every 300-page book is 15 days, however far ahead it starts.
    assertEquals(listOf(15L, 15L, 15L, 15L), daysEach(plan))
  }

  private fun daysEach(plan: PlanUiState): List<Long> {
    val finishes = listOf(today.minusDays(1)) + plan.books.map { it.finishBy!! }
    return finishes.zipWithNext { before, finish -> java.time.temporal.ChronoUnit.DAYS.between(before, finish) }
  }

  @Test
  fun `however long the queue, no book is planned quicker than the goal`() {
    // 20 pages a day makes a 300-page book 15 days; the goal is 14.
    val shelf = (1..8).map { book("b$it", ShelfBook.Status.UpNext, 300) }
    val plan = build(shelf, reader = ReaderProfile(goalDaysPerBook = 14))

    val daysEach = daysEach(plan)
    assertTrue("each book gets at least the goal's 14 days: $daysEach", daysEach.all { it >= 14 })
  }

  @Test
  fun `a goal already met is recognised and adds no pressure`() {
    val shelf = listOf(book("a", ShelfBook.Status.UpNext, 280))
    val plan = build(shelf, reader = ReaderProfile(goalDaysPerBook = 14))

    assertTrue(plan.goalReached)
    assertEquals(build(shelf).books.single().finishBy, plan.books.single().finishBy)
  }
}
