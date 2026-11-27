package com.agilepixel.tsundoku.ui.shelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.books.LibraryRepository
import com.agilepixel.tsundoku.books.ShelfBook
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ShelfViewModel @Inject constructor(auth: AuthRepository, library: LibraryRepository) : ViewModel() {
  /** The signed-in reader's shelf, newest first. */
  val books: StateFlow<List<ShelfBook>> =
    auth.user
      .flatMapLatest { user -> if (user == null) flowOf(emptyList()) else library.shelf(user.uid) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}
