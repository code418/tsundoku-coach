package com.agilepixel.tsundoku.auth

import android.content.Context
import kotlinx.coroutines.flow.Flow

/** The reader who is signed in. */
data class SignedInUser(
  val uid: String,
  val displayName: String?,
  val email: String?,
)

/** How an attempt to sign in, or to delete the account, ended. */
sealed interface AuthOutcome {
  data object Success : AuthOutcome

  /** The reader closed the Google sheet. Not an error; nothing should be said about it. */
  data object Cancelled : AuthOutcome

  /** No Google account is set up on this phone. */
  data object NoGoogleAccount : AuthOutcome

  /** Anything else: no connection, a Google or Firebase fault. */
  data object Failed : AuthOutcome
}

/**
 * Sign-in for the app. Registration is required before any use, and Google is the only provider
 * for now; other providers can be added behind this interface without touching the screens.
 */
interface AuthRepository {
  /** Emits the signed-in reader, or null when nobody is signed in. Emits once straight away. */
  val user: Flow<SignedInUser?>

  /** Shows Google's account sheet. [activityContext] must be an Activity so the sheet can attach. */
  suspend fun signInWithGoogle(activityContext: Context): AuthOutcome

  fun signOut()

  /**
   * Deletes the reader's account and everything stored for them. Google is asked to confirm who
   * they are first, because Firebase refuses to delete an account that has not signed in recently.
   */
  suspend fun deleteAccount(activityContext: Context): AuthOutcome
}
