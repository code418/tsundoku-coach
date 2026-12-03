package com.agilepixel.tsundoku.ui.startbook

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.books.LibraryRepository
import com.agilepixel.tsundoku.books.LibraryUnavailableException
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.pace.Ability
import com.agilepixel.tsundoku.core.pace.AbilityProfile
import com.agilepixel.tsundoku.core.pace.Pacing
import com.agilepixel.tsundoku.core.pace.Progression
import com.agilepixel.tsundoku.reading.ReaderProfile
import com.agilepixel.tsundoku.reading.ReadingRepository
import com.agilepixel.tsundoku.reading.Today
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StartBookUiState(
  val loading: Boolean = true,
  /** True when the book is already being read and the reader is changing its days or date. */
  val editing: Boolean = false,
  val title: String = "",
  /** Null when the book's length is not known yet; it cannot be paced until it is. */
  val pageCount: Int? = null,
  /** The page the reader has already reached, as typed. Empty means they have not begun. */
  val currentPage: String = "",
  val readingDays: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
  val longerDays: Set<DayOfWeek> = emptySet(),
  /** The date the app proposes, from the reader's pace and the days chosen. */
  val suggestedFinish: LocalDate? = null,
  /** The date that will be used: the suggestion, unless the reader has picked their own. */
  val finishBy: LocalDate? = null,
  val today: LocalDate? = null,
  val problem: Problem? = null,
  val saving: Boolean = false,
  val started: Boolean = false,
) {
  enum class Problem {
    CouldNotLoad,
    NoReadingDays,
    PageBeyondEnd,
    CouldNotSave,
  }
}

/** Choose reading days and a finish date, then begin a book. */
@HiltViewModel
class StartBookViewModel
@Inject
constructor(
  private val auth: AuthRepository,
  private val library: LibraryRepository,
  private val reading: ReadingRepository,
  private val today: Today,
) : ViewModel() {

  private val _state = MutableStateFlow(StartBookUiState())
  val state: StateFlow<StartBookUiState> = _state.asStateFlow()

  private var bookId: String? = null
  private var ability = AbilityProfile()
  private var reader = ReaderProfile()
  private var stretch = 1.0
  private var pickedOwnDate = false

  fun load(bookId: String) {
    if (this.bookId == bookId) return
    this.bookId = bookId
    viewModelScope.launch {
      try {
        val uid = uid()
        val shelf = library.shelf(uid).first()
        val book = shelf.firstOrNull { it.id == bookId } ?: return@launch fail(StartBookUiState.Problem.CouldNotLoad)
        reader = reading.profile(uid).first()
        ability = Ability.profile(reading.sessions(uid).first(), reader.longerDays)
        val typicalBook = Progression.typicalBookPages(shelf.mapNotNull { it.pageCount })
        stretch = Progression.stretch(reader.goalDaysPerBook, Progression.currentDaysPerBook(ability, reader.effectiveReadingDays, typicalBook))
        val editing = book.status == ShelfBook.Status.Reading
        // A book under way keeps the date it has until the reader chooses another.
        pickedOwnDate = editing && book.finishBy != null
        _state.value =
          StartBookUiState(
              loading = false,
              editing = editing,
              finishBy = book.finishBy.takeIf { editing },
              title = if (book.isUnidentified) "" else book.title,
              pageCount = book.pageCount,
              currentPage = book.currentPage.takeIf { it > 0 }?.toString().orEmpty(),
              readingDays = reader.effectiveReadingDays,
              longerDays = reader.longerDays,
              today = today.date(),
            )
            .withSuggestion()
      } catch (e: LibraryUnavailableException) {
        fail(StartBookUiState.Problem.CouldNotLoad)
      }
    }
  }

  fun onToggleReadingDay(day: DayOfWeek) =
    _state.update { state ->
      val days = if (day in state.readingDays) state.readingDays - day else state.readingDays + day
      // With no days there is no date and the start button is off, so say why at once.
      val problem = if (days.isEmpty()) StartBookUiState.Problem.NoReadingDays else null
      // A day that is no longer a reading day cannot be a longer one either.
      state.copy(readingDays = days, longerDays = state.longerDays intersect days, problem = problem).withSuggestion()
    }

  fun onToggleLongerDay(day: DayOfWeek) =
    _state.update { state ->
      if (day !in state.readingDays) return@update state
      state.copy(longerDays = if (day in state.longerDays) state.longerDays - day else state.longerDays + day).withSuggestion()
    }

  fun onCurrentPageChange(text: String) =
    _state.update {
      val stillNoDays = if (it.readingDays.isEmpty()) StartBookUiState.Problem.NoReadingDays else null
      it.copy(currentPage = text.filter(Char::isDigit).take(5), problem = stillNoDays).withSuggestion()
    }

  /** The reader chose their own finish date. It is kept even if they then change their days. */
  fun onPickFinishDate(date: LocalDate) {
    val earliest = today.date()
    pickedOwnDate = true
    _state.update { it.copy(finishBy = if (date.isBefore(earliest)) earliest else date) }
  }

  fun onUseSuggestedDate() {
    pickedOwnDate = false
    _state.update { it.withSuggestion() }
  }

  fun onStart() {
    val current = _state.value
    val id = bookId ?: return
    val pageCount = current.pageCount ?: return
    val finishBy = current.finishBy ?: return
    if (current.saving) return
    if (current.readingDays.isEmpty()) return fail(StartBookUiState.Problem.NoReadingDays)
    val page = current.currentPage.toIntOrNull() ?: 0
    if (page >= pageCount) return fail(StartBookUiState.Problem.PageBeyondEnd)

    _state.update { it.copy(saving = true, problem = null) }
    viewModelScope.launch {
      try {
        val uid = uid()
        reading.saveProfile(uid, reader.copy(readingDays = current.readingDays, longerDays = current.longerDays))
        // Changing the plan for a book under way must not move the reader's place or its start date.
        if (current.editing) reading.setFinishBy(uid, id, finishBy) else reading.startBook(uid, id, finishBy, page)
        _state.update { it.copy(saving = false, started = true) }
      } catch (e: LibraryUnavailableException) {
        _state.update { it.copy(saving = false, problem = StartBookUiState.Problem.CouldNotSave) }
      }
    }
  }

  private fun StartBookUiState.withSuggestion(): StartBookUiState {
    val pages = pageCount ?: return this
    val date = today ?: return this
    if (readingDays.isEmpty()) return copy(suggestedFinish = null, finishBy = if (pickedOwnDate) finishBy else null)
    val left = (pages - (currentPage.toIntOrNull() ?: 0)).coerceAtLeast(1)
    // Days the reader has just marked as longer count straight away, before any log exists for them.
    val withSeeds = ability.copy(weekdayFactor = longerDays.associateWith { Ability.LONGER_DAY_FACTOR } + ability.weekdayFactor.filterKeys { it !in longerDays || ability.readingDays > 0 })
    val suggested = Pacing.suggestedFinishDate(date, left, readingDays, withSeeds, stretch)
    return copy(suggestedFinish = suggested, finishBy = if (pickedOwnDate) finishBy else suggested)
  }

  private fun fail(problem: StartBookUiState.Problem) = _state.update { it.copy(loading = false, problem = problem) }

  private suspend fun uid() = auth.user.filterNotNull().first().uid
}
