package com.agilepixel.tsundoku.ui.session

import com.agilepixel.tsundoku.books.FakeAuth
import com.agilepixel.tsundoku.books.FakeLibrary
import com.agilepixel.tsundoku.books.FakeReading
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.book.Chapter
import com.agilepixel.tsundoku.reading.Today
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModelTest {
  private val today = LocalDate.of(2026, 11, 4)
  private val chapters = listOf(Chapter("One", 1), Chapter("Two", 31), Chapter("Three", 61))
  private val library =
    FakeLibrary().apply {
      shelfBooks.value = listOf(ShelfBook("b", "Jane Eyre", "Charlotte Brontë", null, ShelfBook.Status.Reading, 100, true, 20, chapters, today.plusDays(7)))
    }
  private val reading = FakeReading()

  /** An untimed session: straight to "what page did you reach?". */
  private fun logging() = SessionViewModel(FakeAuth(), library, reading, Today { today }).apply { load("b", timed = false) }

  private val SessionViewModel.s
    get() = state.value

  @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `opens with today's target already filled in`() = runTest {
    val vm = logging()

    assertEquals(SessionUiState.Phase.Logging, vm.s.phase)
    assertEquals(20, vm.s.fromPage)
    assertEquals("80 pages over 8 days is 10, and chapter one ends on page 30", 30, vm.s.targetPage)
    assertEquals("30", vm.s.reachedPage)
    assertEquals(1, vm.s.targetChapter)
  }

  @Test
  fun `hitting the target takes one tap and is saved as a session`() = runTest {
    val vm = logging()

    vm.onSave()

    val (session, target, finished) = reading.logged.single()
    assertEquals(20 to 30, session.startPage to session.endPage)
    assertEquals(today, session.day)
    assertNull("no time was entered", session.minutes)
    assertEquals(30, target)
    assertFalse(finished)
    assertEquals(SessionUiState.Phase.Summary, vm.s.phase)
  }

  @Test
  fun `the summary celebrates what was done`() = runTest {
    val vm = logging()
    vm.onMinutesChange("20")

    vm.onSave()

    val summary = vm.s.summary!!
    assertEquals(10, summary.pages)
    assertEquals(20, summary.minutes)
    assertEquals(30, summary.pagesPerHour)
    assertEquals(1, summary.chapterFinished)
    assertEquals("One", summary.chapterTitle)
    assertTrue(summary.reachedTarget)
  }

  @Test
  fun `stopping short of the target is logged like any other session`() = runTest {
    val vm = logging()
    vm.onReachedPageChange("24")

    vm.onSave()

    assertEquals(24, reading.logged.single().first.endPage)
    val summary = vm.s.summary!!
    assertEquals(4, summary.pages)
    assertFalse(summary.reachedTarget)
    assertNull("not at a chapter end", summary.chapterFinished)
  }

  @Test
  fun `reaching the last page finishes the book`() = runTest {
    val vm = logging()
    vm.onReachedPageChange("100")

    vm.onSave()

    assertTrue(reading.logged.single().third)
    assertTrue(vm.s.summary!!.finishedBook)
    assertEquals(3, vm.s.summary!!.chapterFinished)
  }

  @Test
  fun `the page reached has to be after where the session began`() = runTest {
    val vm = logging()

    vm.onReachedPageChange("20")
    vm.onSave()
    assertEquals(SessionUiState.Problem.PageNotForward, vm.s.problem)

    vm.onReachedPageChange("")
    vm.onSave()
    assertEquals(SessionUiState.Problem.PageNotForward, vm.s.problem)
    assertTrue(reading.logged.isEmpty())
  }

  @Test
  fun `the page reached cannot be past the end of the book`() = runTest {
    val vm = logging()
    vm.onReachedPageChange("101")

    vm.onSave()

    assertEquals(SessionUiState.Problem.PageBeyondEnd, vm.s.problem)
  }

  @Test
  fun `a save that does not go through keeps what was typed`() = runTest {
    reading.refuse = true
    val vm = logging()
    vm.onReachedPageChange("28")

    vm.onSave()
    assertEquals(SessionUiState.Problem.CouldNotSave, vm.s.problem)
    assertEquals("28", vm.s.reachedPage)

    reading.refuse = false
    vm.onSave()
    assertEquals(28, reading.logged.single().first.endPage)
  }

  @Test
  fun `a book that is not on the shelf cannot be opened`() = runTest {
    val vm = SessionViewModel(FakeAuth(), library, reading, Today { today }).apply { load("missing", timed = false) }
    assertEquals(SessionUiState.Problem.CouldNotLoad, vm.s.problem)
  }

  @Test
  fun `timed sessions round up to whole minutes and untimed ones use what was typed`() {
    assertEquals(1, SessionViewModel.minutesFor(timed = true, elapsedSeconds = 5, typed = ""))
    assertEquals(21, SessionViewModel.minutesFor(timed = true, elapsedSeconds = 20 * 60 + 1, typed = ""))
    assertEquals(25, SessionViewModel.minutesFor(timed = false, elapsedSeconds = 0, typed = "25"))
    assertNull(SessionViewModel.minutesFor(timed = false, elapsedSeconds = 0, typed = ""))
    assertNull(SessionViewModel.minutesFor(timed = false, elapsedSeconds = 0, typed = "0"))
  }
}
