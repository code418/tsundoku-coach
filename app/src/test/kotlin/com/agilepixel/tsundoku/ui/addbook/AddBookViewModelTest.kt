package com.agilepixel.tsundoku.ui.addbook

import com.agilepixel.tsundoku.books.BookFinder
import com.agilepixel.tsundoku.books.FakeAuth
import com.agilepixel.tsundoku.books.FakeLibrary
import com.agilepixel.tsundoku.books.FakeSource
import com.agilepixel.tsundoku.books.JANE_EYRE
import com.agilepixel.tsundoku.books.MR_FOX
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.books.janeEyre
import com.agilepixel.tsundoku.core.book.BookDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class AddBookViewModelTest {
  private val library = FakeLibrary()
  private val openLibrary =
    FakeSource(mapOf(JANE_EYRE to janeEyre(), MR_FOX to BookDetails(MR_FOX, title = "Fantastic Mr. Fox", authors = listOf("Roald Dahl"), pageCount = 96)))

  private fun viewModel() = AddBookViewModel(FakeAuth(), library, BookFinder(library, listOf(openLibrary)))

  private val AddBookViewModel.phase
    get() = state.value.phase

  private val AddBookViewModel.found
    get() = phase as AddBookPhase.Found

  @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `scanning a book shows what it is`() = runTest {
    val vm = viewModel()

    vm.onBarcode(JANE_EYRE.isbn13)

    assertEquals("Jane Eyre", vm.found.book.details.title)
    assertFalse(vm.found.alreadyOnShelf)
  }

  @Test
  fun `barcodes that are not books are ignored`() = runTest {
    val vm = viewModel()

    vm.onBarcode("4006381333931")
    vm.onBarcode("hello")

    assertEquals(AddBookPhase.Ready, vm.phase)
    assertEquals(0, library.findCalls)
  }

  @Test
  fun `adding puts the book on the shelf and is ready for the next one`() = runTest {
    val vm = viewModel()
    vm.onBarcode(JANE_EYRE.isbn13)

    vm.onAddToShelf()

    assertEquals(AddBookPhase.Ready, vm.phase)
    assertEquals(listOf("Jane Eyre"), vm.state.value.added)
    val (uid, book, inCatalogue) = library.saved.single()
    assertEquals("ada", uid)
    assertEquals(JANE_EYRE, book.isbn)
    assertFalse(inCatalogue)
  }

  @Test
  fun `a pile of books can be scanned one after another`() = runTest {
    val vm = viewModel()

    vm.onBarcode(JANE_EYRE.isbn13)
    vm.onAddToShelf()
    vm.onBarcode(MR_FOX.isbn13)
    vm.onAddToShelf()

    assertEquals(listOf("Fantastic Mr. Fox", "Jane Eyre"), vm.state.value.added)
    assertEquals(2, library.saved.size)
  }

  @Test
  fun `a book still in front of the camera is not offered again after adding`() = runTest {
    val vm = viewModel()
    vm.onBarcode(JANE_EYRE.isbn13)
    vm.onAddToShelf()
    val lookupsSoFar = library.findCalls

    vm.onBarcode(JANE_EYRE.isbn13)

    assertEquals(AddBookPhase.Ready, vm.phase)
    assertEquals(lookupsSoFar, library.findCalls)
  }

  @Test
  fun `a dismissed book is not offered again by the camera but can still be typed`() = runTest {
    val vm = viewModel()
    vm.onBarcode(JANE_EYRE.isbn13)
    vm.onDismiss()

    vm.onBarcode(JANE_EYRE.isbn13)
    assertEquals(AddBookPhase.Ready, vm.phase)

    vm.onTypedIsbnChange("978-0-14-144114-6")
    vm.onSubmitTypedIsbn()
    assertEquals("Jane Eyre", vm.found.book.details.title)
  }

  @Test
  fun `a second barcode does not replace the book being shown`() = runTest {
    val vm = viewModel()
    vm.onBarcode(JANE_EYRE.isbn13)

    vm.onBarcode(MR_FOX.isbn13)

    assertEquals(JANE_EYRE, vm.found.book.details.isbn)
  }

  @Test
  fun `typing something that is not an ISBN says so, and clears when edited`() = runTest {
    val vm = viewModel()
    vm.onTypedIsbnChange("12345")

    vm.onSubmitTypedIsbn()
    assertEquals(AddBookPhase.NotAnIsbn, vm.phase)

    vm.onTypedIsbnChange("123456")
    assertEquals(AddBookPhase.Ready, vm.phase)
  }

  @Test
  fun `a book already on the shelf is recognised and not added twice`() = runTest {
    library.shelfBooks.value = listOf(ShelfBook(JANE_EYRE.isbn13, "Jane Eyre", "Charlotte Brontë", null, ShelfBook.Status.Reading, 532, false))
    val vm = viewModel()
    vm.onBarcode(JANE_EYRE.isbn13)

    assertTrue(vm.found.alreadyOnShelf)
    vm.onAddToShelf()

    assertTrue("reading progress must not be overwritten", library.saved.isEmpty())
  }

  @Test
  fun `a book nobody knows can still be added under its ISBN`() = runTest {
    val vm = viewModel()
    val unknown = "9790000000001"
    vm.onBarcode(unknown)
    assertTrue(vm.found.book.details.isEmpty)

    vm.onAddToShelf()

    assertEquals(listOf(unknown), vm.state.value.added)
  }

  @Test
  fun `with nothing reachable the lookup can be retried`() = runTest {
    library.unavailable = true
    openLibrary.unreachable = true
    val vm = viewModel()

    vm.onBarcode(JANE_EYRE.isbn13)
    assertEquals(AddBookPhase.Offline(JANE_EYRE), vm.phase)

    openLibrary.unreachable = false
    vm.onRetryLookup()
    assertEquals("Jane Eyre", vm.found.book.details.title)
  }

  @Test
  fun `a save that does not go through keeps the book on screen to try again`() = runTest {
    library.refuseSaves = true
    val vm = viewModel()
    vm.onBarcode(JANE_EYRE.isbn13)

    vm.onAddToShelf()
    assertTrue(vm.found.saveFailed)
    assertFalse(vm.found.saving)

    library.refuseSaves = false
    vm.onAddToShelf()
    assertEquals(listOf("Jane Eyre"), vm.state.value.added)
  }

  @Test
  fun `a book already partway through is added at the page the reader has reached`() = runTest {
    val vm = viewModel()
    vm.onBarcode(JANE_EYRE.isbn13)
    vm.onStartPageChange("p. 162")

    vm.onAddToShelf()

    assertEquals(listOf(162), library.startPages)
    assertEquals("the box is cleared for the next book", "", vm.state.value.startPage)
  }

  @Test
  fun `a book not yet begun starts from page zero`() = runTest {
    val vm = viewModel()
    vm.onBarcode(JANE_EYRE.isbn13)

    vm.onAddToShelf()

    assertEquals(listOf(0), library.startPages)
  }

  @Test
  fun `a starting page past the end of the book is not accepted`() = runTest {
    val vm = viewModel()
    vm.onBarcode(JANE_EYRE.isbn13)
    vm.onStartPageChange("600")

    vm.onAddToShelf()
    assertTrue(vm.found.startPageBeyondEnd)
    assertTrue(library.saved.isEmpty())

    vm.onStartPageChange("60")
    assertFalse(vm.found.startPageBeyondEnd)
    vm.onAddToShelf()
    assertEquals(listOf(60), library.startPages)
  }

  @Test
  fun `the last page is not a place to start from, since the book would already be read`() = runTest {
    val vm = viewModel()
    vm.onBarcode(MR_FOX.isbn13)
    vm.onStartPageChange("96")

    vm.onAddToShelf()

    assertTrue(vm.found.startPageBeyondEnd)
    assertTrue(library.saved.isEmpty())
  }

  @Test
  fun `the starting page does not carry over to a different book`() = runTest {
    val vm = viewModel()
    vm.onBarcode(JANE_EYRE.isbn13)
    vm.onStartPageChange("162")
    vm.onDismiss()

    vm.onBarcode(MR_FOX.isbn13)

    assertEquals("", vm.state.value.startPage)
  }
}
