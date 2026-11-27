package com.agilepixel.tsundoku.ui.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.books.LibraryRepository
import com.agilepixel.tsundoku.books.LibraryUnavailableException
import com.agilepixel.tsundoku.reading.ReadingRepository
import com.agilepixel.tsundoku.reading.Today
import dagger.hilt.android.lifecycle.HiltViewModel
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

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlanViewModel
@Inject
constructor(
  private val auth: AuthRepository,
  library: LibraryRepository,
  private val reading: ReadingRepository,
  today: Today,
) : ViewModel() {

  private val saveFailed = MutableStateFlow(false)

  val state: StateFlow<PlanUiState> =
    auth.user
      .flatMapLatest { user ->
        if (user == null) {
          flowOf(PlanUiState())
        } else {
          combine(library.shelf(user.uid), reading.sessions(user.uid), reading.profile(user.uid), saveFailed) { shelf, sessions, profile, failed ->
            PlanModel.build(today.date(), shelf, sessions, profile).copy(saveFailed = failed)
          }
        }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlanUiState())

  /** Sets the pace the reader aspires to. Choosing the goal they already have removes it. */
  fun onChooseGoal(daysPerBook: Int) {
    viewModelScope.launch {
      try {
        val uid = auth.user.filterNotNull().first().uid
        val profile = reading.profile(uid).first()
        reading.saveProfile(uid, profile.copy(goalDaysPerBook = daysPerBook.takeUnless { it == profile.goalDaysPerBook }))
        saveFailed.value = false
      } catch (e: LibraryUnavailableException) {
        saveFailed.value = true
      }
    }
  }
}
