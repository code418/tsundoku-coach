package com.agilepixel.tsundoku.ui.session

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.books.LibraryRepository
import com.agilepixel.tsundoku.books.LibraryUnavailableException
import com.agilepixel.tsundoku.core.book.Chapters
import com.agilepixel.tsundoku.core.pace.ReadingSession
import com.agilepixel.tsundoku.core.pace.Stopwatch
import com.agilepixel.tsundoku.reading.ReadingRepository
import com.agilepixel.tsundoku.reading.SessionClock
import com.agilepixel.tsundoku.reading.Today
import com.agilepixel.tsundoku.ui.today.TodayModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.ceil
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a finished session looked like, for the summary card. */
data class SessionSummary(
  val pages: Int,
  val reachedPage: Int,
  val minutes: Int?,
  /** Pages per hour, when the session was timed. */
  val pagesPerHour: Int?,
  /** The chapter just completed, if the reader stopped at the end of one. */
  val chapterFinished: Int? = null,
  val chapterTitle: String? = null,
  val reachedTarget: Boolean,
  val finishedBook: Boolean,
)

data class SessionUiState(
  val loading: Boolean = true,
  val bookTitle: String = "",
  val fromPage: Int = 0,
  val pageCount: Int = 0,
  /** Where the app suggests stopping, with the chapter it ends, if any. */
  val targetPage: Int? = null,
  val targetChapter: Int? = null,
  val targetMinutes: Int? = null,
  val phase: Phase = Phase.Timing,
  val elapsedSeconds: Long = 0,
  val running: Boolean = false,
  /** The page the reader says they reached, as typed. Starts as the target. */
  val reachedPage: String = "",
  /** Minutes read, as typed, when the session was not timed. Optional. */
  val minutes: String = "",
  val problem: Problem? = null,
  val saving: Boolean = false,
  val summary: SessionSummary? = null,
) {
  enum class Phase {
    /** The timer is showing. */
    Timing,

    /** Asking which page the reader reached. */
    Logging,

    /** The session is saved; showing how it went. */
    Summary,
  }

  enum class Problem {
    CouldNotLoad,
    /** The page typed is not after where they started. */
    PageNotForward,
    PageBeyondEnd,
    CouldNotSave,
  }
}

/**
 * One reading session: an optional timer, then "what page did you reach?", then a summary. The
 * only thing the reader must enter is the page.
 */
@HiltViewModel
class SessionViewModel
@Inject
constructor(
  private val auth: AuthRepository,
  private val library: LibraryRepository,
  private val reading: ReadingRepository,
  private val today: Today,
  private val clock: SessionClock,
  private val saved: SavedStateHandle,
) : ViewModel() {

  private val _state = MutableStateFlow(SessionUiState())
  val state: StateFlow<SessionUiState> = _state.asStateFlow()

  private var bookId: String? = null
  private var chapters = emptyList<com.agilepixel.tsundoku.core.book.Chapter>()
  private var ticker: Job? = null
  private var stopwatch = Stopwatch()

  fun load(bookId: String, timed: Boolean) {
    if (this.bookId == bookId) return
    this.bookId = bookId
    viewModelScope.launch {
      try {
        val uid = uid()
        val shelf = library.shelf(uid).first()
        val book = shelf.firstOrNull { it.id == bookId && it.pageCount != null } ?: return@launch fail(SessionUiState.Problem.CouldNotLoad)
        chapters = book.chapters
        // The same calculation the Today screen made, so the two always agree.
        val (todayState, _) = TodayModel.build(today.date(), shelf, reading.sessions(uid).first(), reading.profile(uid).first())
        val target = todayState.reading.firstOrNull { it.id == bookId }?.target
        _state.value =
          SessionUiState(
            loading = false,
            bookTitle = book.title,
            fromPage = book.currentPage,
            pageCount = book.pageCount!!,
            targetPage = target?.toPage,
            targetChapter = target?.chapterNumber,
            targetMinutes = target?.estimatedMinutes,
            phase = if (timed && saved.get<Boolean>(KEY_FINISHED) != true) SessionUiState.Phase.Timing else SessionUiState.Phase.Logging,
            // What the reader typed before Android closed the app, if it did.
            reachedPage = saved.get<String>(KEY_REACHED) ?: target?.toPage?.toString().orEmpty(),
            minutes = saved.get<String>(KEY_MINUTES).orEmpty(),
          )
        if (timed) startOrRestoreTimer()
      } catch (e: LibraryUnavailableException) {
        fail(SessionUiState.Problem.CouldNotLoad)
      }
    }
  }

  /**
   * Starts the timer, or picks it up where it was if Android closed the app during the session. The
   * clock keeps counting while the app is closed, so a timer that was running still counts that time.
   */
  private fun startOrRestoreTimer() {
    val banked = saved.get<Long>(KEY_BANKED) ?: return onResume()
    stopwatch = Stopwatch(bankedMillis = banked, startedAtMillis = saved.get<Long>(KEY_STARTED_AT))
    if (stopwatch.running) runTicker() else showElapsed()
  }

  fun onResume() {
    if (_state.value.running || _state.value.phase != SessionUiState.Phase.Timing) return
    stopwatch = stopwatch.start(clock.millis())
    saveTimer()
    runTicker()
  }

  private fun runTicker() {
    _state.update { it.copy(running = true) }
    // The ticks only refresh the display. The time comes from the clock, so ticks missed while the
    // phone slept with the screen off are made up on the next one.
    ticker =
      viewModelScope.launch {
        showElapsed()
        while (true) {
          delay(250)
          showElapsed()
        }
      }
  }

  fun onPause() {
    ticker?.cancel()
    stopwatch = stopwatch.pause(clock.millis())
    saveTimer()
    showElapsed()
    _state.update { it.copy(running = false) }
  }

  private fun showElapsed() {
    val seconds = stopwatch.elapsedSeconds(clock.millis())
    _state.update { it.copy(elapsedSeconds = seconds) }
  }

  private fun saveTimer() {
    saved[KEY_BANKED] = stopwatch.bankedMillis
    saved[KEY_STARTED_AT] = stopwatch.startedAtMillis
  }

  /** The reader has stopped reading; ask where they got to, with the time filled in to correct if need be. */
  fun onFinishReading() {
    onPause()
    saved[KEY_FINISHED] = true
    onMinutesChange(timedMinutes(_state.value.elapsedSeconds).toString())
    _state.update { it.copy(phase = SessionUiState.Phase.Logging) }
  }

  fun onReachedPageChange(text: String) {
    val page = text.filter(Char::isDigit).take(5)
    saved[KEY_REACHED] = page
    _state.update { it.copy(reachedPage = page, problem = null) }
  }

  fun onMinutesChange(text: String) {
    val minutes = text.filter(Char::isDigit).take(4)
    saved[KEY_MINUTES] = minutes
    _state.update { it.copy(minutes = minutes) }
  }

  fun onSave() {
    val current = _state.value
    val id = bookId ?: return
    if (current.saving || current.phase != SessionUiState.Phase.Logging) return
    val reached = current.reachedPage.toIntOrNull()
    if (reached == null || reached <= current.fromPage) return fail(SessionUiState.Problem.PageNotForward)
    if (reached > current.pageCount) return fail(SessionUiState.Problem.PageBeyondEnd)
    val minutes = typedMinutes(current.minutes)
    val finishedBook = reached >= current.pageCount

    _state.update { it.copy(saving = true, problem = null) }
    viewModelScope.launch {
      try {
        reading.logSession(uid(), ReadingSession(id, today.date(), current.fromPage, reached, minutes), current.targetPage, finishedBook)
        val pages = reached - current.fromPage
        val spans = if (chapters.isNotEmpty() && Chapters.problemWith(chapters, current.pageCount) == null) Chapters.spans(chapters, current.pageCount) else emptyList()
        val chapterIndex = spans.indexOfFirst { it.endPage == reached }
        _state.update {
          it.copy(
            saving = false,
            phase = SessionUiState.Phase.Summary,
            summary =
              SessionSummary(
                pages = pages,
                reachedPage = reached,
                minutes = minutes,
                pagesPerHour = minutes?.takeIf { m -> m > 0 }?.let { m -> pages * 60 / m },
                chapterFinished = chapterIndex.takeIf { i -> i >= 0 }?.plus(1),
                chapterTitle = spans.getOrNull(chapterIndex)?.title?.takeIf { t -> t.isNotBlank() },
                reachedTarget = current.targetPage != null && reached >= current.targetPage,
                finishedBook = finishedBook,
              ),
          )
        }
      } catch (e: LibraryUnavailableException) {
        _state.update { it.copy(saving = false, problem = SessionUiState.Problem.CouldNotSave) }
      }
    }
  }

  private fun fail(problem: SessionUiState.Problem) = _state.update { it.copy(loading = false, problem = problem) }

  private suspend fun uid() = auth.user.filterNotNull().first().uid

  override fun onCleared() {
    ticker?.cancel()
  }

  companion object {
    // What is kept if Android closes the app during a session.
    private const val KEY_BANKED = "timerBankedMillis"
    private const val KEY_STARTED_AT = "timerStartedAtMillis"
    private const val KEY_FINISHED = "finishedReading"
    private const val KEY_REACHED = "reachedPage"
    private const val KEY_MINUTES = "minutes"

    /** A timer's time in whole minutes, rounded up, to fill in for the reader. */
    fun timedMinutes(elapsedSeconds: Long): Int = ceil(elapsedSeconds / 60.0).toInt().coerceIn(1, 1440)

    /** The minutes the reader left in the box, if any. Saved with the session. */
    fun typedMinutes(typed: String): Int? = typed.toIntOrNull()?.takeIf { it in 1..1440 }
  }
}
