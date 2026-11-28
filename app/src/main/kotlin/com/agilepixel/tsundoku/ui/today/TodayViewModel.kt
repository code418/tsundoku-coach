package com.agilepixel.tsundoku.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.books.LibraryRepository
import com.agilepixel.tsundoku.books.LibraryUnavailableException
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.reading.ReadingRepository
import com.agilepixel.tsundoku.reading.Today
import com.agilepixel.tsundoku.remind.Reminders
import com.agilepixel.tsundoku.widget.TodayWidgets
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel
@Inject
constructor(
  auth: AuthRepository,
  library: LibraryRepository,
  private val reading: ReadingRepository,
  private val reminders: Reminders,
  private val widgets: TodayWidgets,
  today: Today,
) : ViewModel() {

  val state: StateFlow<TodayUiState> =
    auth.user
      .flatMapLatest { user ->
        if (user == null) {
          flowOf(TodayUiState())
        } else {
          combine(library.shelf(user.uid), reading.sessions(user.uid), reading.profile(user.uid)) { shelf, sessions, profile ->
              // Reminders decide from this snapshot, so they never need the network.
              reminders.update(profile.effectiveReadingDays, shelf.any { it.status == ShelfBook.Status.Reading }, sessions.maxOfOrNull { it.day })
              TodayModel.build(today.date(), shelf, sessions, profile)
            }
            // When pacing has moved a finish date, save it quietly so every screen agrees.
            .onEach { (_, moved) -> moved.forEach { saveMovedDate(user.uid, it) } }
            .onEach { (state, _) -> widgets.show(today.date(), state) }
            .map { it.first }
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TodayUiState())

  private fun saveMovedDate(uid: String, moved: MovedFinishDate) {
    viewModelScope.launch {
      try {
        reading.setFinishBy(uid, moved.bookId, moved.finishBy)
      } catch (e: LibraryUnavailableException) {
        // The screen already shows the new date; it will be saved next time.
      }
    }
  }
}
