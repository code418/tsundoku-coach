package com.agilepixel.tsundoku.ui.editbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.books.BookEdit
import com.agilepixel.tsundoku.books.ChapterNameSource
import com.agilepixel.tsundoku.books.LibraryRepository
import com.agilepixel.tsundoku.books.LibraryUnavailableException
import com.agilepixel.tsundoku.books.SaveOutcome
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.book.Chapter
import com.agilepixel.tsundoku.core.book.ChapterProblem
import com.agilepixel.tsundoku.core.book.Chapters
import com.agilepixel.tsundoku.core.book.Isbn
import com.agilepixel.tsundoku.core.book.PAGE_COUNT_RANGE
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One chapter as the reader is typing it. [key] keeps a row steady while others are added or removed. */
data class ChapterRow(val key: Long, val startPage: String = "", val title: String = "")

/** Something the reader needs to put right, or to know, before the details can be saved. */
enum class EditProblem {
  PageCountNotANumber,
  /** The page count is below the page the reader has already reached. */
  PageCountBeforePlace,
  ChapterPageNotANumber,
  ChaptersOutOfOrder,
  ChapterAfterLastPage,
  TooManyChapters,
  CouldNotLoad,
  CouldNotSave,
}

data class EditBookUiState(
  val loading: Boolean = true,
  /** The ISBN, shown for reference. Null for a book kept private to the reader. */
  val isbn: String? = null,
  val title: String = "",
  val authors: String = "",
  val pageCount: String = "",
  val chapters: List<ChapterRow> = emptyList(),
  val problem: EditProblem? = null,
  val saving: Boolean = false,
  /** Set once saved; the screen then says what happened and offers to go back. */
  val outcome: SaveOutcome? = null,
  val suggestion: SuggestionState = SuggestionState.NotAsked,
  /** What the shared record holds for this edition, so the reader can see where theirs differs. Null if unknown. */
  /** True while the reader is reading this book, which is when it can be set aside. */
  val beingRead: Boolean = false,
  /** The page the reader has reached in a book not yet finished; the page count cannot go below it. */
  val pageReached: Int = 0,
  /** Set once the book has been set aside or removed, so the screen can close. */
  val left: Boolean = false,
  val sharedPageCount: Int? = null,
  val sharedChapterCount: Int? = null,
  /** What the form held when it opened, so leaving can tell whether anything typed would be lost. */
  val opened: Fields? = null,
) {
  /** The parts of the form that matter for saving, with empty chapter rows and stray spaces left out. */
  data class Fields(val title: String, val authors: String, val pageCount: String, val chapters: List<Pair<String, String>>)

  val fields: Fields
    get() = Fields(title.trim(), authors.trim(), pageCount, chapters.filterNot { it.startPage.isBlank() && it.title.isBlank() }.map { it.startPage to it.title.trim() })

  /** True when leaving now would throw away something the reader typed. */
  val hasUnsavedChanges: Boolean
    get() = opened != null && outcome == null && !left && fields != opened

  /** True when the shared record has a page count and it is not what the reader has typed. */
  val pageCountDiffersFromShared: Boolean
    get() = sharedPageCount != null && pageCount.toIntOrNull() != sharedPageCount

  /** True when the shared record has chapters and a different number of them from the reader's list. */
  val chaptersDifferFromShared: Boolean
    get() = sharedChapterCount != null && chapters.count { it.startPage.isNotBlank() } != sharedChapterCount
  /** Chapter names can be suggested for a book with an ISBN whose chapter list is still empty. */
  val canSuggestChapters: Boolean
    get() = isbn != null && chapters.none { it.startPage.isNotBlank() || it.title.isNotBlank() } && suggestion != SuggestionState.Looking
}

/** Where the reader is with asking for chapter names. */
sealed interface SuggestionState {
  data object NotAsked : SuggestionState

  data object Looking : SuggestionState

  /** Names were filled in. [withPages] is true when the start pages came too (the reader's own edition). */
  data class Filled(val count: Int, val withPages: Boolean) : SuggestionState

  /** No names are known for this book. */
  data object NothingFound : SuggestionState

  data object CouldNotReach : SuggestionState
}

/** Lets the reader fill in or correct a book's title, author, page count and chapter start pages. */
@HiltViewModel
class EditBookViewModel
@Inject
constructor(
  private val auth: AuthRepository,
  private val library: LibraryRepository,
  private val chapterNames: ChapterNameSource,
) : ViewModel() {

  private val _state = MutableStateFlow(EditBookUiState())
  val state: StateFlow<EditBookUiState> = _state.asStateFlow()

  private var bookId: String? = null
  private var nextKey = 0L

  fun load(bookId: String) {
    if (this.bookId == bookId) return
    this.bookId = bookId
    viewModelScope.launch {
      val book =
        try {
          library.shelfBook(uid(), bookId)
        } catch (e: LibraryUnavailableException) {
          null
        }
      _state.value =
        if (book == null) {
          EditBookUiState(loading = false, problem = EditProblem.CouldNotLoad)
        } else {
          EditBookUiState(
            loading = false,
            isbn = book.isbn?.isbn13,
            title = book.title,
            authors = book.authors,
            pageCount = book.pageCount?.toString().orEmpty(),
            chapters = book.chapters.map { ChapterRow(nextKey++, it.startPage.toString(), it.title) },
            beingRead = book.status == ShelfBook.Status.Reading,
            pageReached = book.currentPage.takeIf { book.status != ShelfBook.Status.Finished } ?: 0,
          )
            .let { it.copy(opened = it.fields) }
        }
      // One extra read, so the reader can see what others currently see. Not worth failing over.
      book?.isbn?.let { isbn ->
        val shared = try { library.findEdition(isbn) } catch (e: LibraryUnavailableException) { null }
        if (shared != null) _state.update { it.copy(sharedPageCount = shared.pageCount, sharedChapterCount = shared.chapters.size.takeIf { n -> n > 0 }) }
      }
    }
  }

  fun onTitleChange(text: String) = edit { copy(title = text.take(300)) }

  fun onAuthorsChange(text: String) = edit { copy(authors = text.take(300)) }

  fun onPageCountChange(text: String) = edit { copy(pageCount = text.filter(Char::isDigit).take(5)) }

  fun onAddChapter() = edit { copy(chapters = chapters + ChapterRow(nextKey++)) }

  fun onRemoveChapter(key: Long) = edit { copy(chapters = chapters.filterNot { it.key == key }) }

  fun onChapterPageChange(key: Long, text: String) =
    edit { copy(chapters = chapters.map { if (it.key == key) it.copy(startPage = text.filter(Char::isDigit).take(5)) else it }) }

  fun onChapterTitleChange(key: Long, text: String) =
    edit { copy(chapters = chapters.map { if (it.key == key) it.copy(title = text.take(Chapters.MAX_TITLE_LENGTH)) else it }) }

  /**
   * Looks for this book's chapter names and fills them in for the reader to check. Start pages are
   * left empty unless they are known for this exact edition. Nothing is saved until the reader saves.
   */
  fun onSuggestChapters() {
    val current = _state.value
    val isbn = current.isbn?.let(Isbn::parse) ?: return
    if (!current.canSuggestChapters) return
    _state.update { it.copy(suggestion = SuggestionState.Looking, problem = null) }
    viewModelScope.launch {
      val suggested =
        try {
          chapterNames.suggest(isbn)
        } catch (e: IOException) {
          _state.update { it.copy(suggestion = SuggestionState.CouldNotReach) }
          return@launch
        }
      _state.update { state ->
        when {
          suggested.isEmpty() -> state.copy(suggestion = SuggestionState.NothingFound)
          // The reader started typing while we were looking. Their work wins.
          state.chapters.any { it.startPage.isNotBlank() || it.title.isNotBlank() } -> state.copy(suggestion = SuggestionState.NotAsked)
          else ->
            state.copy(
              chapters = suggested.take(Chapters.MAX_CHAPTERS).map { ChapterRow(nextKey++, it.startPage?.toString().orEmpty(), it.title) },
              suggestion = SuggestionState.Filled(suggested.size.coerceAtMost(Chapters.MAX_CHAPTERS), withPages = suggested.all { it.startPage != null }),
            )
        }
      }
    }
  }

  /** Any edit clears the last message, since it may no longer apply. */
  private fun edit(change: EditBookUiState.() -> EditBookUiState) = _state.update { it.change().copy(problem = null) }

  fun onSave() {
    val current = _state.value
    val id = bookId ?: return
    if (current.loading || current.saving) return

    val pageCount = current.pageCount.toIntOrNull()
    if (current.pageCount.isNotEmpty() && (pageCount == null || pageCount !in PAGE_COUNT_RANGE)) {
      return fail(EditProblem.PageCountNotANumber)
    }
    // A book shorter than the reader's place would drop out of Today with no way to finish it.
    if (pageCount != null && pageCount < current.pageReached) return fail(EditProblem.PageCountBeforePlace)
    // A row left completely empty is ignored; a row with a title but no page is a mistake.
    val rows = current.chapters.filterNot { it.startPage.isBlank() && it.title.isBlank() }
    val chapters = rows.map { Chapter(it.title, it.startPage.toIntOrNull() ?: return fail(EditProblem.ChapterPageNotANumber)) }
    when (Chapters.problemWith(chapters, pageCount)) {
      ChapterProblem.PageBelowOne -> return fail(EditProblem.ChapterPageNotANumber)
      ChapterProblem.NotAscending -> return fail(EditProblem.ChaptersOutOfOrder)
      ChapterProblem.BeyondLastPage -> return fail(EditProblem.ChapterAfterLastPage)
      ChapterProblem.TooMany -> return fail(EditProblem.TooManyChapters)
      null -> Unit
    }

    _state.update { it.copy(saving = true, problem = null) }
    viewModelScope.launch {
      try {
        val outcome = library.saveDetails(uid(), id, BookEdit(current.title, current.authors, pageCount, chapters))
        _state.update { it.copy(saving = false, outcome = outcome) }
      } catch (e: LibraryUnavailableException) {
        _state.update { it.copy(saving = false, problem = EditProblem.CouldNotSave) }
      }
    }
  }

  /** Stops reading the book for now; it goes back to Up next with the reader's place kept. */
  fun onSetAside() = leave { uid, id -> library.setAside(uid, id) }

  /** Takes the book off the shelf. */
  fun onRemove() = leave { uid, id -> library.removeFromShelf(uid, id) }

  private fun leave(action: suspend (String, String) -> Unit) {
    val id = bookId ?: return
    if (_state.value.saving) return
    _state.update { it.copy(saving = true, problem = null) }
    viewModelScope.launch {
      try {
        action(uid(), id)
        _state.update { it.copy(saving = false, left = true) }
      } catch (e: LibraryUnavailableException) {
        _state.update { it.copy(saving = false, problem = EditProblem.CouldNotSave) }
      }
    }
  }

  private fun fail(problem: EditProblem) = _state.update { it.copy(problem = problem) }

  private suspend fun uid() = auth.user.filterNotNull().first().uid
}
