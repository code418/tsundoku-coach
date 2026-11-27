package com.agilepixel.tsundoku.auth

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AuthState {
  /** Not yet known whether someone is signed in. Shown as a blank page for a moment at launch. */
  data object Loading : AuthState

  data object SignedOut : AuthState

  data class SignedIn(val user: SignedInUser) : AuthState
}

/** Something to tell the reader. The screen turns each into calm, plain wording. */
enum class AuthMessage {
  SignInFailed,
  NoGoogleAccount,
  DeleteFailed,
}

data class AuthUiState(
  val auth: AuthState = AuthState.Loading,
  /** True while Google's sheet is open or Firebase is working, so buttons can be disabled. */
  val busy: Boolean = false,
  val message: AuthMessage? = null,
)

/** Decides whether the reader sees the welcome screen or the app, and runs sign-in and sign-out. */
@HiltViewModel
class AuthViewModel @Inject constructor(private val repository: AuthRepository) : ViewModel() {

  private val _state = MutableStateFlow(AuthUiState())
  val state: StateFlow<AuthUiState> = _state.asStateFlow()

  init {
    viewModelScope.launch {
      repository.user.collect { user ->
        _state.update { it.copy(auth = if (user == null) AuthState.SignedOut else AuthState.SignedIn(user)) }
      }
    }
  }

  fun signIn(context: Context) = run(onFailure = AuthMessage.SignInFailed) { repository.signInWithGoogle(context) }

  fun deleteAccount(context: Context) = run(onFailure = AuthMessage.DeleteFailed) { repository.deleteAccount(context) }

  fun signOut() {
    repository.signOut()
    _state.update { it.copy(message = null) }
  }

  fun dismissMessage() = _state.update { it.copy(message = null) }

  private fun run(onFailure: AuthMessage, action: suspend () -> AuthOutcome) {
    if (_state.value.busy) return
    _state.update { it.copy(busy = true, message = null) }
    viewModelScope.launch {
      val message =
        when (action()) {
          AuthOutcome.Success,
          AuthOutcome.Cancelled -> null
          AuthOutcome.NoGoogleAccount -> AuthMessage.NoGoogleAccount
          AuthOutcome.Failed -> onFailure
        }
      _state.update { it.copy(busy = false, message = message) }
    }
  }
}
