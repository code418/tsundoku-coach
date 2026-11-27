package com.agilepixel.tsundoku.auth

import android.content.Context
import android.content.ContextWrapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

  private val reader = SignedInUser(uid = "u1", displayName = "Ada", email = "ada@example.com")

  // A stand-in for the Activity; the fake repository never touches it.
  private val context: Context = ContextWrapper(null)

  @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `starts signed out when nobody is signed in`() = runTest {
    val viewModel = AuthViewModel(FakeAuthRepository())
    assertEquals(AuthState.SignedOut, viewModel.state.value.auth)
  }

  @Test
  fun `starts signed in when a reader already is`() = runTest {
    val viewModel = AuthViewModel(FakeAuthRepository(initial = reader))
    assertEquals(AuthState.SignedIn(reader), viewModel.state.value.auth)
  }

  @Test
  fun `successful sign-in moves to signed in with no message`() = runTest {
    val repository = FakeAuthRepository(signInOutcome = AuthOutcome.Success, userAfterSignIn = reader)
    val viewModel = AuthViewModel(repository)

    viewModel.signIn(context)

    assertEquals(AuthState.SignedIn(reader), viewModel.state.value.auth)
    assertNull(viewModel.state.value.message)
  }

  @Test
  fun `closing the Google sheet says nothing`() = runTest {
    val viewModel = AuthViewModel(FakeAuthRepository(signInOutcome = AuthOutcome.Cancelled))

    viewModel.signIn(context)

    assertEquals(AuthState.SignedOut, viewModel.state.value.auth)
    assertNull(viewModel.state.value.message)
  }

  @Test
  fun `a failed sign-in shows a message and stays signed out`() = runTest {
    val viewModel = AuthViewModel(FakeAuthRepository(signInOutcome = AuthOutcome.Failed))

    viewModel.signIn(context)

    assertEquals(AuthState.SignedOut, viewModel.state.value.auth)
    assertEquals(AuthMessage.SignInFailed, viewModel.state.value.message)
  }

  @Test
  fun `a phone with no Google account gets its own message`() = runTest {
    val viewModel = AuthViewModel(FakeAuthRepository(signInOutcome = AuthOutcome.NoGoogleAccount))

    viewModel.signIn(context)

    assertEquals(AuthMessage.NoGoogleAccount, viewModel.state.value.message)
  }

  @Test
  fun `a message clears when the reader tries again`() = runTest {
    val repository = FakeAuthRepository(signInOutcome = AuthOutcome.Failed)
    val viewModel = AuthViewModel(repository)
    viewModel.signIn(context)

    repository.signInOutcome = AuthOutcome.Cancelled
    viewModel.signIn(context)

    assertNull(viewModel.state.value.message)
  }

  @Test
  fun `signing out returns to signed out`() = runTest {
    val viewModel = AuthViewModel(FakeAuthRepository(initial = reader))

    viewModel.signOut()

    assertEquals(AuthState.SignedOut, viewModel.state.value.auth)
  }

  @Test
  fun `deleting the account returns to signed out`() = runTest {
    val viewModel = AuthViewModel(FakeAuthRepository(initial = reader, deleteOutcome = AuthOutcome.Success))

    viewModel.deleteAccount(context)

    assertEquals(AuthState.SignedOut, viewModel.state.value.auth)
    assertNull(viewModel.state.value.message)
  }

  @Test
  fun `a failed delete keeps the reader signed in and says so`() = runTest {
    val viewModel = AuthViewModel(FakeAuthRepository(initial = reader, deleteOutcome = AuthOutcome.Failed))

    viewModel.deleteAccount(context)

    assertEquals(AuthState.SignedIn(reader), viewModel.state.value.auth)
    assertEquals(AuthMessage.DeleteFailed, viewModel.state.value.message)
  }
}

private class FakeAuthRepository(
  initial: SignedInUser? = null,
  var signInOutcome: AuthOutcome = AuthOutcome.Success,
  private val userAfterSignIn: SignedInUser? = null,
  private val deleteOutcome: AuthOutcome = AuthOutcome.Success,
) : AuthRepository {
  override val user = MutableStateFlow(initial)

  override suspend fun signInWithGoogle(activityContext: Context): AuthOutcome {
    if (signInOutcome == AuthOutcome.Success) user.value = userAfterSignIn
    return signInOutcome
  }

  override fun signOut() {
    user.value = null
  }

  override suspend fun deleteAccount(activityContext: Context): AuthOutcome {
    if (deleteOutcome == AuthOutcome.Success) user.value = null
    return deleteOutcome
  }
}
