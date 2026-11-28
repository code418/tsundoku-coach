package com.agilepixel.tsundoku.ui.finished

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.books.LibraryRepository
import com.agilepixel.tsundoku.books.LibraryUnavailableException
import com.agilepixel.tsundoku.books.RelatedSource
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.book.Isbn
import com.agilepixel.tsundoku.core.pace.Ability
import com.agilepixel.tsundoku.core.pace.FinishedBook
import com.agilepixel.tsundoku.core.pace.NextReadCandidate
import com.agilepixel.tsundoku.core.pace.Pacing
import com.agilepixel.tsundoku.core.pace.Progression
import com.agilepixel.tsundoku.core.related.RelatedLink
import com.agilepixel.tsundoku.core.related.RelatedPicker
import com.agilepixel.tsundoku.core.related.ReviewService
import com.agilepixel.tsundoku.reading.ReadingRepository
import com.agilepixel.tsundoku.related.FlagRepository
import com.agilepixel.tsundoku.related.RelatedAdvisor
import com.agilepixel.tsundoku.reading.ReviewPreferences
import com.agilepixel.tsundoku.reading.Today
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A waiting book offered as the next read, with the date the app would suggest for it. */
data class NextRead(val id: String, val title: String, val pageCount: Int?, val suggestedFinish: LocalDate?)

data class FinishedUiState(
  val loading: Boolean = true,
  val title: String = "",
  val pages: Int = 0,
  /** Days from starting the book to finishing it, counting both. Null if it was never formally started. */
  val daysTaken: Int? = null,
  /** The number of days on which the reader read it. */
  val readingDays: Int = 0,
  /** Where the reader can log and review the book, as (service, link). Empty for a book with no ISBN. */
  val reviewLinks: List<Pair<ReviewService, String>> = emptyList(),
  /** The best next book first, then up to two alternatives. */
  val nextReads: List<NextRead> = emptyList(),
  /** True while podcasts and articles are being looked for. */
  val findingRelated: Boolean = false,
  val related: List<RelatedLink> = emptyList(),
  /** True when AI chose and described [related]. The screen must then label it and offer flagging. */
  val aiChosen: Boolean = false,
  /** AI-written lines, by link. */
  val descriptions: Map<String, String> = emptyMap(),
  val flagFailed: Boolean = false,
)

/** After the last page: a moment to mark it, somewhere to review it, and what to read or explore next. */
@HiltViewModel
class FinishedViewModel
@Inject
constructor(
  private val auth: AuthRepository,
  private val library: LibraryRepository,
  private val reading: ReadingRepository,
  private val relatedSource: RelatedSource,
  private val advisor: RelatedAdvisor,
  private val flags: FlagRepository,
  private val reviewPreferences: ReviewPreferences,
  private val today: Today,
) : ViewModel() {

  private val _state = MutableStateFlow(FinishedUiState())
  val state: StateFlow<FinishedUiState> = _state.asStateFlow()

  private var bookId: String? = null

  fun load(bookId: String) {
    if (this.bookId == bookId) return
    this.bookId = bookId
    viewModelScope.launch {
      val uid = auth.user.filterNotNull().first().uid
      val shelf = library.shelf(uid).first()
      val book = shelf.firstOrNull { it.id == bookId } ?: return@launch _state.update { it.copy(loading = false) }
      val sessions = reading.sessions(uid).first()
      val reader = reading.profile(uid).first()
      val ability = Ability.profile(sessions, reader.longerDays)
      val date = today.date()

      val forThisBook = sessions.filter { it.bookId == bookId }
      val daysRead = forThisBook.map { it.day }.distinct().size
      val finished = FinishedBook(book.pageCount ?: 0, if (daysRead > 0) forThisBook.sumOf { it.pages }.toDouble() / daysRead else null)

      val waiting = shelf.filter { it.status == ShelfBook.Status.UpNext }
      val typicalBook = Progression.typicalBookPages(shelf.mapNotNull { it.pageCount })
      val stretch = Progression.stretch(reader.goalDaysPerBook, Progression.currentDaysPerBook(ability, reader.effectiveReadingDays, typicalBook))
      val nextReads =
        Progression.nextReads(waiting.map { NextReadCandidate(it.id, it.pageCount, it.hasChapters) }, finished, ability).mapNotNull { candidate ->
          val next = waiting.firstOrNull { it.id == candidate.id } ?: return@mapNotNull null
          NextRead(
            id = next.id,
            title = if (next.isUnidentified) "" else next.title,
            pageCount = next.pageCount,
            suggestedFinish = next.pageCount?.let { Pacing.suggestedFinishDate(date, (it - next.currentPage).coerceAtLeast(1), reader.effectiveReadingDays, ability, stretch) },
          )
        }

      val isbn = Isbn.parse(bookId)
      val title = if (book.isUnidentified) "" else book.title
      _state.value =
        FinishedUiState(
          loading = false,
          title = title,
          pages = book.pageCount ?: book.currentPage,
          daysTaken = book.startedOn?.let { (ChronoUnit.DAYS.between(it, date).toInt() + 1).coerceAtLeast(1) },
          readingDays = daysRead,
          reviewLinks = isbn?.let { reviewPreferences.enabled.value.sortedBy { s -> s.ordinal }.map { service -> service to service.urlFor(it.isbn13) } }.orEmpty(),
          nextReads = nextReads,
          findingRelated = title.isNotBlank(),
        )

      if (title.isNotBlank()) {
        val related = relatedSource.find(title, book.authors.takeIf { it.isNotBlank() })
        // The plain list is shown at once; AI picks replace it if and when they arrive.
        _state.update { it.copy(findingRelated = false, related = related) }
        // Flags are filed against an edition, so AI is only used for books with an ISBN.
        if (isbn != null) {
          val picks = advisor.pick(title, book.authors.takeIf { it.isNotBlank() }, related) ?: return@launch
          val hidden = flags.flagged(uid, isbn.isbn13)
          val shown = picks.filter { it.itemId !in hidden }
          _state.update { s -> s.copy(related = shown.map { it.link }, aiChosen = true, descriptions = shown.mapNotNull { p -> p.description?.let { p.link.url to it } }.toMap()) }
        }
      }
    }
  }

  /** The reader says an AI-chosen item is inaccurate. It is hidden for them at once and kept for an admin to review. */
  fun onFlag(link: RelatedLink, reason: String) {
    val isbn = bookId?.let(Isbn::parse) ?: return
    val shownText = _state.value.descriptions[link.url] ?: link.title
    _state.update { s -> s.copy(related = s.related - link, flagFailed = false) }
    viewModelScope.launch {
      try {
        flags.flag(auth.user.filterNotNull().first().uid, isbn.isbn13, RelatedPicker.itemId(link.url), shownText, reason)
      } catch (e: LibraryUnavailableException) {
        _state.update { it.copy(flagFailed = true) }
      }
    }
  }
}
