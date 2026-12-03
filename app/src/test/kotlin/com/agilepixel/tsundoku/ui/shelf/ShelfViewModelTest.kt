package com.agilepixel.tsundoku.ui.shelf

import com.agilepixel.tsundoku.books.FakeAuth
import com.agilepixel.tsundoku.books.FakeLibrary
import com.agilepixel.tsundoku.books.ShelfBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShelfViewModelTest {
  private val library =
    FakeLibrary().apply { shelfBooks.value = listOf(ShelfBook("b", "Jane Eyre", "Charlotte Brontë", null, ShelfBook.Status.UpNext, 100, false)) }

  @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `until the shelf has loaded it is not shown as empty`() = runTest {
    val vm = ShelfViewModel(FakeAuth(), library)

    // Not an empty list: that would flash "your shelf starts here" at a reader with books.
    assertNull(vm.books.value)

    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.books.collect {} }
    assertEquals(library.shelfBooks.value, vm.books.value)
  }
}
