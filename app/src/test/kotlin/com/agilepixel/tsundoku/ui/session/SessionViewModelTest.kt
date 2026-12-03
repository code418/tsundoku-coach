package com.agilepixel.tsundoku.ui.session

import androidx.lifecycle.SavedStateHandle
import com.agilepixel.tsundoku.books.FakeAuth
import com.agilepixel.tsundoku.books.FakeLibrary
import com.agilepixel.tsundoku.books.FakeReading
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.book.Chapter
import com.agilepixel.tsundoku.reading.SessionClock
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

  /** The phone's clock, which keeps counting while it sleeps. Moved on by hand. */
  private var now = 0L
  private val clock = SessionClock { now }

  private fun session(saved: SavedStateHandle = SavedStateHandle()) = SessionViewModel(FakeAuth(), library, reading, Today { today }, clock, saved)

  /** An untimed session: straight to "what page did you reach?". */
  private fun logging() = session().apply { load("b", timed = false) }

  /** A timed session, with the timer running from the moment it opens. */
  private fun timing(saved: SavedStateHandle = SavedStateHandle()) = session(saved).apply { load("b", timed = true) }

  /** What Android hands back after closing the app in the background: a copy of what was saved. */
  private fun SavedStateHandle.afterTheAppIsClosed() = SavedStateHandle(keys().associateWith { get<Any?>(it) })

  private val SessionViewModel.s
    get() = state.value

  private val main = UnconfinedTestDispatcher()

  /**
   * Lets the timer's next tick run. Timed tests move the main dispatcher on by hand rather than use
   * runTest: at its end runTest waits for every task to finish, and the timer never does.
   */
  private fun tick() = main.scheduler.advanceTimeBy(300)

  @Before fun setUp() = Dispatchers.setMain(main)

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
    val vm = session().apply { load("missing", timed = false) }
    assertEquals(SessionUiState.Problem.CouldNotLoad, vm.s.problem)
  }

  @Test
  fun `the timer counts time with the screen off`() {
    val vm = timing()
    now = 5 * 60_000L
    tick()
    assertEquals(5 * 60L, vm.s.elapsedSeconds)

    // The screen goes off and the phone sleeps: its clock moves on, but nothing in the app runs.
    now += 25 * 60_000L
    // The screen comes back on and the timer's next tick runs.
    tick()
    assertEquals(30 * 60L, vm.s.elapsedSeconds)

    vm.onFinishReading()
    vm.onSave()
    assertEquals(30, reading.logged.single().first.minutes)
  }

  @Test
  fun `time while paused is not counted`() {
    val vm = timing()
    now = 60_000L
    vm.onPause()
    assertEquals(60L, vm.s.elapsedSeconds)

    now += 10 * 60_000L
    vm.onResume()
    now += 60_000L
    tick()

    assertEquals(120L, vm.s.elapsedSeconds)
    vm.onPause()
  }

  @Test
  fun `the timed minutes are filled in and can be corrected before saving`() {
    val vm = timing()
    // The reader stopped after 35 minutes but forgot the timer for a while.
    now = 50 * 60_000L + 1_000
    vm.onFinishReading()
    assertEquals("timed sessions round up to whole minutes", "51", vm.s.minutes)

    vm.onMinutesChange("35")
    vm.onSave()

    assertEquals(35, reading.logged.single().first.minutes)
  }

  @Test
  fun `clearing the timed minutes saves the session without a time`() {
    val vm = timing()
    now = 20 * 60_000L
    vm.onFinishReading()

    vm.onMinutesChange("")
    vm.onSave()

    assertNull(reading.logged.single().first.minutes)
  }

  @Test
  fun `the timer carries on if Android closes the app while the reader reads`() {
    val saved = SavedStateHandle()
    timing(saved)
    now = 10 * 60_000L

    // Away in another app, Android closes this one. Twenty minutes later the reader comes back.
    now += 20 * 60_000L
    val vm = timing(saved.afterTheAppIsClosed())
    tick()

    assertTrue(vm.s.running)
    assertEquals(30 * 60L, vm.s.elapsedSeconds)
    vm.onPause()
  }

  @Test
  fun `a paused timer is still paused when the app comes back`() {
    val saved = SavedStateHandle()
    val first = timing(saved)
    now = 10 * 60_000L
    first.onPause()

    now += 60 * 60_000L
    val vm = timing(saved.afterTheAppIsClosed())
    tick()

    assertFalse(vm.s.running)
    assertEquals(10 * 60L, vm.s.elapsedSeconds)
  }

  @Test
  fun `a finished timed session is still waiting for its page when the app comes back`() {
    val saved = SavedStateHandle()
    val first = timing(saved)
    now = 25 * 60_000L
    first.onFinishReading()
    first.onMinutesChange("24")

    val vm = timing(saved.afterTheAppIsClosed())

    assertEquals(SessionUiState.Phase.Logging, vm.s.phase)
    assertEquals("24", vm.s.minutes)
  }

  @Test
  fun `minutes typed are kept only if they are a sensible length`() {
    assertEquals(25, SessionViewModel.typedMinutes("25"))
    assertNull(SessionViewModel.typedMinutes(""))
    assertNull(SessionViewModel.typedMinutes("0"))
    assertNull("longer than a day", SessionViewModel.typedMinutes("1441"))
  }
}
