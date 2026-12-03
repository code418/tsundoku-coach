package com.agilepixel.tsundoku.ui.editbook

import com.agilepixel.tsundoku.books.ChapterNameSource
import com.agilepixel.tsundoku.books.FakeAuth
import com.agilepixel.tsundoku.books.FakeLibrary
import com.agilepixel.tsundoku.books.JANE_EYRE
import com.agilepixel.tsundoku.books.SaveOutcome
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.books.ShelfBookDetails
import com.agilepixel.tsundoku.core.book.Chapter
import com.agilepixel.tsundoku.core.book.SuggestedChapter
import java.io.IOException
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
class EditBookViewModelTest {
  private val id = JANE_EYRE.isbn13
  private val library =
    FakeLibrary().apply {
      details[id] = ShelfBookDetails(id, JANE_EYRE, "JANE EYRE; ED.", "Charlotte Brontë", 271, listOf(Chapter("One", 1), Chapter("Two", 15)))
    }

  private var suggestions: List<SuggestedChapter> = emptyList()
  private var namesUnreachable = false
  private val names = ChapterNameSource { if (namesUnreachable) throw IOException("unreachable") else suggestions }

  private fun loaded() = EditBookViewModel(FakeAuth(), library, names).apply { load(id) }

  /** The same book with no chapters yet, which is when names can be suggested. */
  private fun loadedWithoutChapters(): EditBookViewModel {
    library.details[id] = library.details.getValue(id).copy(chapters = emptyList())
    return loaded()
  }

  private val EditBookViewModel.s
    get() = state.value

  @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `opens with what is already known`() = runTest {
    val vm = loaded()

    assertFalse(vm.s.loading)
    assertEquals("JANE EYRE; ED.", vm.s.title)
    assertEquals("271", vm.s.pageCount)
    assertEquals(listOf("1" to "One", "15" to "Two"), vm.s.chapters.map { it.startPage to it.title })
    assertEquals(id, vm.s.isbn)
  }

  @Test
  fun `a book that cannot be loaded says so`() = runTest {
    library.unavailable = true
    assertEquals(EditProblem.CouldNotLoad, loaded().s.problem)
  }

  @Test
  fun `corrections are saved as typed`() = runTest {
    val vm = loaded()
    vm.onTitleChange("Jane Eyre")
    vm.onPageCountChange("532")
    vm.onAddChapter()
    val added = vm.s.chapters.last().key
    vm.onChapterPageChange(added, "32")
    vm.onChapterTitleChange(added, "Three")

    vm.onSave()

    val (bookId, edit) = library.edits.single()
    assertEquals(id, bookId)
    assertEquals("Jane Eyre", edit.title)
    assertEquals(532, edit.pageCount)
    assertEquals(listOf(Chapter("One", 1), Chapter("Two", 15), Chapter("Three", 32)), edit.chapters)
    assertEquals(SaveOutcome.Shared, vm.s.outcome)
  }

  @Test
  fun `only a real change counts as unsaved`() = runTest {
    val vm = loaded()
    assertFalse("nothing typed yet", vm.s.hasUnsavedChanges)

    vm.onAddChapter()
    assertFalse("an empty chapter row holds nothing to lose", vm.s.hasUnsavedChanges)

    vm.onPageCountChange("532")
    assertTrue(vm.s.hasUnsavedChanges)
    vm.onPageCountChange("271")
    assertFalse("typed back to what it was", vm.s.hasUnsavedChanges)

    vm.onChapterTitleChange(vm.s.chapters.first().key, "Chapter One")
    assertTrue(vm.s.hasUnsavedChanges)
  }

  @Test
  fun `once saved there is nothing to lose by leaving`() = runTest {
    val vm = loaded()
    vm.onPageCountChange("532")

    vm.onSave()

    assertFalse(vm.s.hasUnsavedChanges)
  }

  @Test
  fun `a save that does not go through still has changes to lose`() = runTest {
    library.refuseSaves = true
    val vm = loaded()
    vm.onPageCountChange("532")

    vm.onSave()

    assertTrue(vm.s.hasUnsavedChanges)
  }

  @Test
  fun `the outcome tells the reader when a second reader is needed`() = runTest {
    library.saveOutcome = SaveOutcome.AwaitingAgreement
    val vm = loaded()
    vm.onPageCountChange("532")

    vm.onSave()

    assertEquals(SaveOutcome.AwaitingAgreement, vm.s.outcome)
  }

  @Test
  fun `page fields only accept digits`() = runTest {
    val vm = loaded()

    vm.onPageCountChange("5a3 2pages")
    vm.onChapterPageChange(vm.s.chapters.first().key, "p. 3")

    assertEquals("532", vm.s.pageCount)
    assertEquals("3", vm.s.chapters.first().startPage)
  }

  @Test
  fun `the page count can be cleared`() = runTest {
    val vm = loaded()
    vm.onPageCountChange("")
    vm.onSave()

    assertNull(library.edits.single().second.pageCount)
  }

  @Test
  fun `a page count of zero is not accepted`() = runTest {
    val vm = loaded()
    vm.onPageCountChange("0")

    vm.onSave()

    assertEquals(EditProblem.PageCountNotANumber, vm.s.problem)
    assertTrue(library.edits.isEmpty())
  }

  @Test
  fun `the page count cannot be below the page the reader has reached`() = runTest {
    library.details[id] = library.details.getValue(id).copy(status = ShelfBook.Status.Reading, currentPage = 240)
    val vm = loaded()
    vm.onPageCountChange("200")

    vm.onSave()

    assertEquals(EditProblem.PageCountBeforePlace, vm.s.problem)
    assertEquals(240, vm.s.pageReached)
    assertTrue(library.edits.isEmpty())

    vm.onPageCountChange("240")
    vm.onSave()
    assertNull("the book can end on the page reached", vm.s.problem)
  }

  @Test
  fun `a finished book's page count can be corrected freely`() = runTest {
    library.details[id] = library.details.getValue(id).copy(status = ShelfBook.Status.Finished, currentPage = 271)
    val vm = loaded()
    vm.onPageCountChange("250")

    vm.onSave()

    assertNull(vm.s.problem)
    assertEquals(250, library.edits.single().second.pageCount)
  }

  @Test
  fun `chapters must be in page order`() = runTest {
    val vm = loaded()
    vm.onChapterPageChange(vm.s.chapters.last().key, "1")

    vm.onSave()

    assertEquals(EditProblem.ChaptersOutOfOrder, vm.s.problem)
    assertTrue(library.edits.isEmpty())
  }

  @Test
  fun `a chapter cannot start after the last page`() = runTest {
    val vm = loaded()
    vm.onChapterPageChange(vm.s.chapters.last().key, "300")

    vm.onSave()

    assertEquals(EditProblem.ChapterAfterLastPage, vm.s.problem)
  }

  @Test
  fun `a chapter with a title needs a page, but an empty row is ignored`() = runTest {
    val vm = loaded()
    vm.onAddChapter()
    vm.onSave()
    assertEquals("an untouched extra row is dropped", 2, library.edits.single().second.chapters.size)

    vm.onChapterTitleChange(vm.s.chapters.last().key, "Three")
    vm.onSave()
    assertEquals(EditProblem.ChapterPageNotANumber, vm.s.problem)
  }

  @Test
  fun `removing a chapter removes only that one`() = runTest {
    val vm = loaded()
    vm.onRemoveChapter(vm.s.chapters.first().key)
    vm.onSave()

    assertEquals(listOf(Chapter("Two", 15)), library.edits.single().second.chapters)
  }

  @Test
  fun `a message clears as soon as the reader edits`() = runTest {
    val vm = loaded()
    vm.onPageCountChange("0")
    vm.onSave()

    vm.onPageCountChange("532")

    assertNull(vm.s.problem)
  }

  @Test
  fun `a save that does not go through keeps the form to try again`() = runTest {
    library.refuseSaves = true
    val vm = loaded()
    vm.onPageCountChange("532")

    vm.onSave()
    assertEquals(EditProblem.CouldNotSave, vm.s.problem)
    assertFalse(vm.s.saving)
    assertEquals("532", vm.s.pageCount)

    library.refuseSaves = false
    vm.onSave()
    assertEquals(SaveOutcome.Shared, vm.s.outcome)
  }

  @Test
  fun `suggested names are filled in with the pages left for the reader`() = runTest {
    suggestions = listOf(SuggestedChapter("An Unexpected Party"), SuggestedChapter("Roast Mutton"), SuggestedChapter("A Short Rest"))
    val vm = loadedWithoutChapters()
    assertTrue(vm.s.canSuggestChapters)

    vm.onSuggestChapters()

    assertEquals(listOf("" to "An Unexpected Party", "" to "Roast Mutton", "" to "A Short Rest"), vm.s.chapters.map { it.startPage to it.title })
    assertEquals(SuggestionState.Filled(3, withPages = false), vm.s.suggestion)
    assertTrue("nothing is saved until the reader saves", library.edits.isEmpty())
  }

  @Test
  fun `pages come too when they are for the reader's own edition`() = runTest {
    suggestions = listOf(SuggestedChapter("One", 3), SuggestedChapter("Two", 28), SuggestedChapter("Three", 44))
    val vm = loadedWithoutChapters()

    vm.onSuggestChapters()

    assertEquals(listOf("3", "28", "44"), vm.s.chapters.map { it.startPage })
    assertEquals(SuggestionState.Filled(3, withPages = true), vm.s.suggestion)
  }

  @Test
  fun `suggested names cannot be saved until each has its page`() = runTest {
    suggestions = listOf(SuggestedChapter("One"), SuggestedChapter("Two"), SuggestedChapter("Three"))
    val vm = loadedWithoutChapters()
    vm.onSuggestChapters()

    vm.onSave()

    assertEquals(EditProblem.ChapterPageNotANumber, vm.s.problem)
    assertTrue(library.edits.isEmpty())
  }

  @Test
  fun `suggestions are not offered once the reader has chapters`() = runTest {
    suggestions = listOf(SuggestedChapter("One"), SuggestedChapter("Two"), SuggestedChapter("Three"))
    val vm = loaded()
    assertFalse(vm.s.canSuggestChapters)

    vm.onSuggestChapters()

    assertEquals("the reader's own chapters are untouched", listOf("One", "Two"), vm.s.chapters.map { it.title })
  }

  @Test
  fun `finding nothing says so and leaves the list empty`() = runTest {
    val vm = loadedWithoutChapters()

    vm.onSuggestChapters()

    assertEquals(SuggestionState.NothingFound, vm.s.suggestion)
    assertTrue(vm.s.chapters.isEmpty())
  }

  @Test
  fun `an unreachable source can be tried again`() = runTest {
    namesUnreachable = true
    suggestions = listOf(SuggestedChapter("One"), SuggestedChapter("Two"), SuggestedChapter("Three"))
    val vm = loadedWithoutChapters()

    vm.onSuggestChapters()
    assertEquals(SuggestionState.CouldNotReach, vm.s.suggestion)
    assertTrue(vm.s.canSuggestChapters)

    namesUnreachable = false
    vm.onSuggestChapters()
    assertEquals(3, vm.s.chapters.size)
  }

  @Test
  fun `a book with no ISBN has nothing to look up`() = runTest {
    library.details["my-notebook"] = ShelfBookDetails("my-notebook", null, "My Notebook", "", null, emptyList())
    val vm = EditBookViewModel(FakeAuth(), library, names).apply { load("my-notebook") }

    assertFalse(vm.s.canSuggestChapters)
  }

  @Test
  fun `the reader is shown where the shared record differs from theirs`() = runTest {
    library.editions[JANE_EYRE] = com.agilepixel.tsundoku.books.janeEyre(pageCount = 532).copy(chapters = listOf(Chapter("", 1), Chapter("", 15), Chapter("", 32)))
    val vm = loaded()

    assertEquals(532, vm.s.sharedPageCount)
    assertTrue("theirs says 271", vm.s.pageCountDiffersFromShared)
    assertTrue("theirs has two chapters, the shared record three", vm.s.chaptersDifferFromShared)

    vm.onPageCountChange("532")
    assertFalse(vm.s.pageCountDiffersFromShared)
  }

  @Test
  fun `nothing is said when the shared record is unknown or cannot be reached`() = runTest {
    val vm = loaded()
    assertNull(vm.s.sharedPageCount)
    assertFalse(vm.s.pageCountDiffersFromShared)
    assertFalse(vm.s.chaptersDifferFromShared)
  }

  // --- Setting a book aside, or removing it ---------------------------------------------------

  @Test
  fun `a book being read can be set aside, and the screen then closes`() = runTest {
    library.details[id] = library.details.getValue(id).copy(status = ShelfBook.Status.Reading)
    val vm = loaded()
    assertTrue(vm.s.beingRead)

    vm.onSetAside()

    assertEquals(listOf(id), library.setAside)
    assertTrue(vm.s.left)
  }

  @Test
  fun `a waiting book is not offered setting aside`() = runTest {
    assertFalse(loaded().s.beingRead)
  }

  @Test
  fun `a book can be removed from the shelf`() = runTest {
    val vm = loaded()

    vm.onRemove()

    assertEquals(listOf(id), library.removed)
    assertTrue(vm.s.left)
  }

  @Test
  fun `if removing does not go through the book stays and a calm message is shown`() = runTest {
    library.refuseSaves = true
    val vm = loaded()

    vm.onRemove()

    assertFalse(vm.s.left)
    assertEquals(EditProblem.CouldNotSave, vm.s.problem)
  }
}
