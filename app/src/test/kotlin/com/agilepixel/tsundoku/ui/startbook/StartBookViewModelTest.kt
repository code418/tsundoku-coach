package com.agilepixel.tsundoku.ui.startbook

import com.agilepixel.tsundoku.books.FakeAuth
import com.agilepixel.tsundoku.books.FakeLibrary
import com.agilepixel.tsundoku.books.FakeReading
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.reading.ReaderProfile
import com.agilepixel.tsundoku.reading.Today
import java.time.DayOfWeek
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
class StartBookViewModelTest {
  // Monday 2 November 2026.
  private val today = LocalDate.of(2026, 11, 2)
  private val library =
    FakeLibrary().apply {
      shelfBooks.value =
        listOf(
          ShelfBook("b", "Jane Eyre", "Charlotte Brontë", null, ShelfBook.Status.UpNext, 100, false),
          ShelfBook("started", "Persuasion", "Jane Austen", null, ShelfBook.Status.UpNext, 100, false, currentPage = 40),
          ShelfBook("unknown", "Mystery", "", null, ShelfBook.Status.UpNext, null, false),
        )
    }
  private val reading = FakeReading()

  private fun opened(id: String = "b") = StartBookViewModel(FakeAuth(), library, reading, Today { today }).apply { load(id) }

  private val StartBookViewModel.s
    get() = state.value

  @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `a finish date is suggested at a gentle pace for a new reader`() = runTest {
    val vm = opened()

    assertEquals("100 pages at 10 a day, every day", today.plusDays(9), vm.s.suggestedFinish)
    assertEquals(vm.s.suggestedFinish, vm.s.finishBy)
    assertEquals(DayOfWeek.entries.toSet(), vm.s.readingDays)
  }

  @Test
  fun `fewer reading days push the suggested date later`() = runTest {
    val vm = opened()
    val everyDay = vm.s.suggestedFinish!!

    vm.onToggleReadingDay(DayOfWeek.TUESDAY)
    vm.onToggleReadingDay(DayOfWeek.THURSDAY)

    assertTrue(vm.s.suggestedFinish!!.isAfter(everyDay))
    assertEquals(vm.s.suggestedFinish, vm.s.finishBy)
  }

  @Test
  fun `days marked as having more time bring the date forward`() = runTest {
    val vm = opened()
    val before = vm.s.suggestedFinish!!

    vm.onToggleLongerDay(DayOfWeek.SATURDAY)
    vm.onToggleLongerDay(DayOfWeek.SUNDAY)

    assertTrue(vm.s.suggestedFinish!!.isBefore(before))
  }

  @Test
  fun `a day that is not a reading day cannot be a longer day`() = runTest {
    val vm = opened()
    vm.onToggleLongerDay(DayOfWeek.SATURDAY)

    vm.onToggleReadingDay(DayOfWeek.SATURDAY)

    assertFalse(DayOfWeek.SATURDAY in vm.s.longerDays)
    vm.onToggleLongerDay(DayOfWeek.SATURDAY)
    assertFalse(DayOfWeek.SATURDAY in vm.s.longerDays)
  }

  @Test
  fun `the reader's own date is kept when they change their days`() = runTest {
    val vm = opened()
    val mine = today.plusDays(30)
    vm.onPickFinishDate(mine)

    vm.onToggleReadingDay(DayOfWeek.TUESDAY)

    assertEquals(mine, vm.s.finishBy)
    vm.onUseSuggestedDate()
    assertEquals(vm.s.suggestedFinish, vm.s.finishBy)
  }

  @Test
  fun `a date in the past is not accepted`() = runTest {
    val vm = opened()
    vm.onPickFinishDate(today.minusDays(3))
    assertEquals(today, vm.s.finishBy)
  }

  @Test
  fun `a book already partway through opens at that page and is paced from there`() = runTest {
    val vm = opened("started")

    assertEquals("40", vm.s.currentPage)
    assertEquals("60 pages left at 10 a day", today.plusDays(5), vm.s.suggestedFinish)
  }

  @Test
  fun `starting saves the reading days and marks the book as being read`() = runTest {
    val vm = opened()
    vm.onToggleReadingDay(DayOfWeek.TUESDAY)
    vm.onToggleLongerDay(DayOfWeek.SUNDAY)
    vm.onCurrentPageChange("12")

    vm.onStart()

    assertTrue(vm.s.started)
    val (id, finishBy, page) = reading.started.single()
    assertEquals("b", id)
    assertEquals(vm.s.finishBy, finishBy)
    assertEquals(12, page)
    assertEquals(DayOfWeek.entries.toSet() - DayOfWeek.TUESDAY, reading.profileFlow.value.readingDays)
    assertEquals(setOf(DayOfWeek.SUNDAY), reading.profileFlow.value.longerDays)
  }

  @Test
  fun `starting keeps the reader's goal`() = runTest {
    reading.profileFlow.value = ReaderProfile(goalDaysPerBook = 14)
    opened().onStart()
    assertEquals(14, reading.profileFlow.value.goalDaysPerBook)
  }

  @Test
  fun `at least one reading day is needed`() = runTest {
    val vm = opened()
    DayOfWeek.entries.forEach(vm::onToggleReadingDay)
    assertNull(vm.s.suggestedFinish)

    vm.onPickFinishDate(today.plusDays(10))
    vm.onStart()

    assertEquals(StartBookUiState.Problem.NoReadingDays, vm.s.problem)
    assertTrue(reading.started.isEmpty())
  }

  @Test
  fun `with no reading days left the reader is told why straight away`() = runTest {
    val vm = opened()

    // With no days there is no date, so the start button cannot be pressed to find out.
    DayOfWeek.entries.forEach(vm::onToggleReadingDay)
    assertNull(vm.s.finishBy)
    assertEquals(StartBookUiState.Problem.NoReadingDays, vm.s.problem)
    vm.onCurrentPageChange("12")
    assertEquals("typing elsewhere does not hide it", StartBookUiState.Problem.NoReadingDays, vm.s.problem)

    vm.onToggleReadingDay(DayOfWeek.SUNDAY)
    assertNull(vm.s.problem)
  }

  @Test
  fun `the page already reached cannot be the end of the book`() = runTest {
    val vm = opened()
    vm.onCurrentPageChange("100")
    vm.onStart()
    assertEquals(StartBookUiState.Problem.PageBeyondEnd, vm.s.problem)
  }

  @Test
  fun `a book of unknown length cannot be paced yet`() = runTest {
    val vm = opened("unknown")
    assertNull(vm.s.pageCount)
    assertNull(vm.s.finishBy)
    vm.onStart()
    assertTrue(reading.started.isEmpty())
  }

  @Test
  fun `a save that does not go through can be tried again`() = runTest {
    reading.refuse = true
    val vm = opened()
    vm.onStart()
    assertEquals(StartBookUiState.Problem.CouldNotSave, vm.s.problem)

    reading.refuse = false
    vm.onStart()
    assertTrue(vm.s.started)
  }

  // --- Changing the plan for a book already under way ---------------------------------------

  private fun withBookUnderWay() {
    library.shelfBooks.value += ShelfBook("reading", "Emma", "Jane Austen", null, ShelfBook.Status.Reading, 400, false, currentPage = 120, finishBy = today.plusDays(40))
  }

  @Test
  fun `a book under way opens with the date it already has`() = runTest {
    withBookUnderWay()
    val vm = opened("reading")

    assertTrue(vm.s.editing)
    assertEquals(today.plusDays(40), vm.s.finishBy)
    assertEquals("the suggestion is still offered alongside", today.plusDays(27), vm.s.suggestedFinish)
  }

  @Test
  fun `changing days and date for a book under way keeps the reader's place`() = runTest {
    withBookUnderWay()
    val vm = opened("reading")
    vm.onToggleReadingDay(DayOfWeek.TUESDAY)
    vm.onPickFinishDate(today.plusDays(60))

    vm.onStart()

    assertTrue(vm.s.started)
    assertEquals(listOf("reading" to today.plusDays(60)), reading.movedDates)
    assertTrue("it is not started again, so its page and start date are untouched", reading.started.isEmpty())
    assertEquals(DayOfWeek.entries.toSet() - DayOfWeek.TUESDAY, reading.profileFlow.value.readingDays)
  }

  @Test
  fun `a book under way can go back to the suggested date`() = runTest {
    withBookUnderWay()
    val vm = opened("reading")

    vm.onUseSuggestedDate()
    vm.onStart()

    assertEquals(listOf("reading" to today.plusDays(27)), reading.movedDates)
  }
}
