package com.agilepixel.tsundoku.auth

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.remind.Reminders
import com.agilepixel.tsundoku.widget.TodayWidgets
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await

/** Google sign-in through Android's Credential Manager, with the account held by Firebase. */
@Singleton
class FirebaseAuthRepository
@Inject
constructor(private val auth: FirebaseAuth, private val eraser: ReaderDataEraser, private val widgets: TodayWidgets, private val reminders: Reminders) : AuthRepository {

  override val user: Flow<SignedInUser?> =
    callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.toSignedInUser()) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
      }
      .distinctUntilChanged()

  override suspend fun signInWithGoogle(activityContext: Context): AuthOutcome =
    withGoogleCredential(activityContext) { credential -> auth.signInWithCredential(credential).await() }

  override fun signOut() {
    auth.signOut()
    // Nothing of the reader's should stay on the home screen, or keep inviting them to read, once they have signed out.
    widgets.clear()
    reminders.clear()
  }

  override suspend fun deleteAccount(activityContext: Context): AuthOutcome {
    val current = auth.currentUser ?: return AuthOutcome.Success
    val outcome =
      withGoogleCredential(activityContext) { credential ->
        current.reauthenticate(credential).await()
        // The reader's data goes first, while they can still be identified to the database. If
        // that fails the account is kept, so they can try again and nothing is orphaned.
        eraser.erase(current.uid)
        current.delete().await()
      }
    if (outcome == AuthOutcome.Success) {
      widgets.clear()
      reminders.clear()
      forgetGoogleChoice(activityContext)
    }
    return outcome
  }

  /** Asks Google which account to use, then hands the resulting Firebase credential to [use]. */
  private suspend fun withGoogleCredential(
    activityContext: Context,
    use: suspend (AuthCredential) -> Unit,
  ): AuthOutcome =
    try {
      val option =
        GetGoogleIdOption.Builder()
          .setServerClientId(activityContext.getString(R.string.default_web_client_id))
          // Show every Google account on the phone, not only ones that have used the app before.
          .setFilterByAuthorizedAccounts(false)
          .build()
      val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
      val credential = CredentialManager.create(activityContext).getCredential(activityContext, request).credential

      if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        use(GoogleAuthProvider.getCredential(idToken, null))
        AuthOutcome.Success
      } else {
        Log.w(TAG, "Unexpected credential type: ${credential.type}")
        AuthOutcome.Failed
      }
    } catch (e: GetCredentialCancellationException) {
      AuthOutcome.Cancelled
    } catch (e: NoCredentialException) {
      AuthOutcome.NoGoogleAccount
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Google sign-in step failed", e)
      AuthOutcome.Failed
    }

  /** So the next person to open the app on this phone is asked which account to use. */
  private suspend fun forgetGoogleChoice(context: Context) {
    try {
      CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Could not clear credential state", e)
    }
  }

  private fun FirebaseUser.toSignedInUser() = SignedInUser(uid = uid, displayName = displayName, email = email)

  private companion object {
    const val TAG = "Auth"
  }
}
