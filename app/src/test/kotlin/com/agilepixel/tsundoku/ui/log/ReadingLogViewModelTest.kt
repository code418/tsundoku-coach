package com.agilepixel.tsundoku.ui.log

import com.agilepixel.tsundoku.books.FakeAuth
import com.agilepixel.tsundoku.books.FakeLibrary
import com.agilepixel.tsundoku.books.FakeReading
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.pace.ReadingSession
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReadingLogViewModelTest {
  private val day = LocalDate.of(2026, 11, 27)
  private val library = FakeLibrary().apply { shelfBooks.value = listOf(ShelfBook("b", "Jane Eyre", "", null, ShelfBook.Status.Reading, 532, false, 184)) }
  private val reading = FakeReading(sessions = listOf(ReadingSession("b", day, 162, 184, 30), ReadingSession("gone", day.minusDays(2), 0, 14)))

  @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun tearDown() = Dispatchers.resetMain()

  /** The state is only worked out while someone is watching, as on a real screen. */
  private fun kotlinx.coroutines.test.TestScope.watched(): ReadingLogViewModel {
    val vm = ReadingLogViewModel(FakeAuth(), library, reading)
    // Started eagerly, so the state is already worked out when the test reads it.
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
    return vm
  }

  @Test
  fun `lists sessions with their book and pages`() = runTest {
    val entries = watched().state.value.entries

    assertEquals(2, entries.size)
    assertEquals("Jane Eyre", entries[0].bookTitle)
    assertEquals(Triple(162, 184, 22), Triple(entries[0].fromPage, entries[0].toPage, entries[0].pages))
    assertEquals(30, entries[0].minutes)
    assertEquals("a session for a book no longer on the shelf is still listed", "", entries[1].bookTitle)
  }

  @Test
  fun `a session can be removed`() = runTest {
    val vm = watched()

    vm.onRemove(vm.state.value.entries.first())

    assertEquals(184, reading.removed.single().session.endPage)
    assertEquals(1, vm.state.value.entries.size)
    assertFalse(vm.state.value.removeFailed)
  }

  @Test
  fun `a removal that does not go through says so and keeps the session`() = runTest {
    reading.refuse = true
    val vm = watched()

    vm.onRemove(vm.state.value.entries.first())

    assertTrue(vm.state.value.removeFailed)
    assertEquals(2, vm.state.value.entries.size)
  }
}
