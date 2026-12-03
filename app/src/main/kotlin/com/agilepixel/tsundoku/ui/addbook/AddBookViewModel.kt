package com.agilepixel.tsundoku.ui.addbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.books.BookFinder
import com.agilepixel.tsundoku.books.FoundBook
import com.agilepixel.tsundoku.books.LibraryRepository
import com.agilepixel.tsundoku.books.LibraryUnavailableException
import com.agilepixel.tsundoku.books.LookupOfflineException
import com.agilepixel.tsundoku.core.book.Isbn
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the reader is in adding a book. */
sealed interface AddBookPhase {
  /** Waiting for a barcode or a typed ISBN. */
  data object Ready : AddBookPhase

  data class Looking(val isbn: Isbn) : AddBookPhase

  /** The lookup finished. [book]'s details are empty when no source recognised the ISBN. */
  data class Found(
    val book: FoundBook,
    val alreadyOnShelf: Boolean,
    val saving: Boolean = false,
    /** The last attempt to save did not go through; the reader can try again. */
    val saveFailed: Boolean = false,
    /** The page typed as "already read up to" is the end of the book or past it. */
    val startPageBeyondEnd: Boolean = false,
  ) : AddBookPhase

  /** What was typed is not a book's ISBN. */
  data object NotAnIsbn : AddBookPhase

  /** Nothing could be reached, so the book could not be looked up. */
  data class Offline(val isbn: Isbn) : AddBookPhase
}

data class AddBookUiState(
  val typedIsbn: String = "",
  /** For a book the reader is already partway through: the page they have reached. Empty means page 0. */
  val startPage: String = "",
  val phase: AddBookPhase = AddBookPhase.Ready,
  /** Titles added during this visit, newest first, so a pile can be scanned with confidence. */
  val added: List<String> = emptyList(),
)

/** Scan or type an ISBN, see what it is, and put it on the "Up next" shelf. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AddBookViewModel
@Inject
constructor(
  private val auth: AuthRepository,
  private val library: LibraryRepository,
  private val finder: BookFinder,
) : ViewModel() {

  private val _state = MutableStateFlow(AddBookUiState())
  val state: StateFlow<AddBookUiState> = _state.asStateFlow()

  /** Barcodes already dealt with this visit, so a book still in view is not offered twice. */
  private val handled = mutableSetOf<Isbn>()
  private var shelfIds: Set<String> = emptySet()

  init {
    viewModelScope.launch {
      auth.user.flatMapLatest { user -> if (user == null) emptyFlow() else library.shelf(user.uid) }.collect { books ->
        shelfIds = books.map { it.id }.toSet()
      }
    }
  }

  fun onStartPageChange(text: String) {
    _state.update { state ->
      val phase = (state.phase as? AddBookPhase.Found)?.copy(startPageBeyondEnd = false) ?: state.phase
      state.copy(startPage = text.filter(Char::isDigit).take(5), phase = phase)
    }
  }

  fun onTypedIsbnChange(text: String) {
    _state.update { it.copy(typedIsbn = text.take(20), phase = if (it.phase == AddBookPhase.NotAnIsbn) AddBookPhase.Ready else it.phase) }
  }

  /** The camera saw a barcode. Ignored unless the screen is free and the code is a new book. */
  fun onBarcode(raw: String) {
    val phase = _state.value.phase
    if (phase is AddBookPhase.Looking || phase is AddBookPhase.Found) return
    val isbn = Isbn.parse(raw) ?: return
    if (isbn in handled) return
    lookUp(isbn)
  }

  fun onSubmitTypedIsbn() {
    if (_state.value.phase is AddBookPhase.Looking) return
    val isbn = Isbn.parse(_state.value.typedIsbn)
    if (isbn == null) {
      _state.update { it.copy(phase = AddBookPhase.NotAnIsbn) }
    } else {
      lookUp(isbn)
    }
  }

  fun onRetryLookup() {
    (_state.value.phase as? AddBookPhase.Offline)?.let { lookUp(it.isbn) }
  }

  private fun lookUp(isbn: Isbn) {
    _state.update { it.copy(phase = AddBookPhase.Looking(isbn), startPage = "") }
    viewModelScope.launch {
      val phase =
        try {
          AddBookPhase.Found(finder.find(isbn), alreadyOnShelf = isbn.isbn13 in shelfIds)
        } catch (e: LookupOfflineException) {
          AddBookPhase.Offline(isbn)
        }
      _state.update { it.copy(phase = phase) }
    }
  }

  fun onAddToShelf() {
    val found = _state.value.phase as? AddBookPhase.Found ?: return
    if (found.saving || found.alreadyOnShelf) return
    val startPage = _state.value.startPage.toIntOrNull() ?: 0
    val pageCount = found.book.details.pageCount
    // At the last page the book is already read, and could never be started.
    if (pageCount != null && startPage >= pageCount) {
      _state.update { it.copy(phase = found.copy(startPageBeyondEnd = true)) }
      return
    }
    _state.update { it.copy(phase = found.copy(saving = true, saveFailed = false)) }
    viewModelScope.launch {
      val saved =
        try {
          val uid = auth.user.filterNotNull().first().uid
          library.addToShelf(uid, found.book.details, found.book.inCatalogue, startPage)
          true
        } catch (e: LibraryUnavailableException) {
          false
        }
      if (saved) {
        val isbn = found.book.details.isbn
        handled += isbn
        _state.update {
          it.copy(phase = AddBookPhase.Ready, typedIsbn = "", startPage = "", added = listOf(found.book.details.title ?: isbn.isbn13) + it.added)
        }
      } else {
        _state.update { it.copy(phase = found.copy(saving = false, saveFailed = true)) }
      }
    }
  }

  /** The reader closed the result without adding it. */
  fun onDismiss() {
    when (val phase = _state.value.phase) {
      is AddBookPhase.Found -> handled += phase.book.details.isbn
      is AddBookPhase.Offline -> handled += phase.isbn
      else -> Unit
    }
    _state.update { it.copy(phase = AddBookPhase.Ready, startPage = "") }
  }
}
