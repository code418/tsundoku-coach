package com.agilepixel.tsundoku.ui.log

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.books.LibraryRepository
import com.agilepixel.tsundoku.books.LibraryUnavailableException
import com.agilepixel.tsundoku.reading.LoggedSession
import com.agilepixel.tsundoku.reading.ReadingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One session in the reading log. */
data class LogEntry(
  val logged: LoggedSession,
  val day: LocalDate,
  /** The book's title, or blank if it is no longer on the shelf or has no name yet. */
  val bookTitle: String,
  val fromPage: Int,
  val toPage: Int,
  val pages: Int,
  val minutes: Int?,
)

data class ReadingLogUiState(val loading: Boolean = true, val entries: List<LogEntry> = emptyList(), val removeFailed: Boolean = false)

/** The reader's sessions, newest first, where one logged by mistake can be removed. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReadingLogViewModel @Inject constructor(private val auth: AuthRepository, library: LibraryRepository, private val reading: ReadingRepository) : ViewModel() {

  private val removeFailed = MutableStateFlow(false)

  val state: StateFlow<ReadingLogUiState> =
    auth.user
      .flatMapLatest { user ->
        if (user == null) {
          flowOf(ReadingLogUiState())
        } else {
          combine(reading.sessionLog(user.uid), library.shelf(user.uid), removeFailed) { log, shelf, failed ->
            val titles = shelf.associate { it.id to if (it.isUnidentified) "" else it.title }
            ReadingLogUiState(
              loading = false,
              entries = log.map { LogEntry(it, it.session.day, titles[it.session.bookId].orEmpty(), it.session.startPage, it.session.endPage, it.session.pages, it.session.minutes) },
              removeFailed = failed,
            )
          }
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReadingLogUiState())

  fun onRemove(entry: LogEntry) {
    viewModelScope.launch {
      removeFailed.value =
        try {
          reading.removeSession(auth.user.filterNotNull().first().uid, entry.logged)
          false
        } catch (e: LibraryUnavailableException) {
          true
        }
    }
  }
}
