package com.agilepixel.tsundoku.ui.editbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.books.BookEdit
import com.agilepixel.tsundoku.books.LibraryRepository
import com.agilepixel.tsundoku.books.LibraryUnavailableException
import com.agilepixel.tsundoku.books.SaveOutcome
import com.agilepixel.tsundoku.core.book.Chapter
import com.agilepixel.tsundoku.core.book.ChapterProblem
import com.agilepixel.tsundoku.core.book.Chapters
import com.agilepixel.tsundoku.core.book.PAGE_COUNT_RANGE
import dagger.hilt.android.lifecycle.HiltViewModel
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
)

/** Lets the reader fill in or correct a book's title, author, page count and chapter start pages. */
@HiltViewModel
class EditBookViewModel @Inject constructor(private val auth: AuthRepository, private val library: LibraryRepository) : ViewModel() {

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
          )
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
    edit { copy(chapters = chapters.map { if (it.key == key) it.copy(title = text.take(45)) else it }) }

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

  private fun fail(problem: EditProblem) = _state.update { it.copy(problem = problem) }

  private suspend fun uid() = auth.user.filterNotNull().first().uid
}
