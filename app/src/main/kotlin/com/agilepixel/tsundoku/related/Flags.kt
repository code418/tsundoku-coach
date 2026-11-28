package com.agilepixel.tsundoku.related

import com.agilepixel.tsundoku.books.LibraryUnavailableException
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** A reader's reports that something AI-written was inaccurate, for an admin to review later. */
interface FlagRepository {
  /** Records the flag. [shownText] is what the reader saw. Throws [LibraryUnavailableException] if refused. */
  suspend fun flag(uid: String, isbn13: String, itemId: String, shownText: String, reason: String)

  /** The ids of items this reader has flagged for a book, so they stay hidden. Empty if it cannot be found out. */
  suspend fun flagged(uid: String, isbn13: String): Set<String>
}

/** Flags in Firestore, one document per reader per item. The shape is set by `firestore.rules`. */
@Singleton
class FirestoreFlagRepository @Inject constructor(private val db: FirebaseFirestore) : FlagRepository {
  override suspend fun flag(uid: String, isbn13: String, itemId: String, shownText: String, reason: String) {
    val data =
      buildMap<String, Any> {
        put("uid", uid)
        put("isbn", isbn13)
        put("itemId", itemId)
        put("shownText", shownText.take(MAX_SHOWN).ifBlank { "-" })
        reason.trim().take(MAX_REASON).takeIf { it.isNotEmpty() }?.let { put("reason", it) }
        put("createdAt", FieldValue.serverTimestamp())
        put("status", "open")
      }
    try {
      // If the server is slow to answer, the write is queued on the phone and counts as sent.
      withTimeoutOrNull(TIMEOUT_MS) { db.collection("flags").document("${uid}_${isbn13}_$itemId").set(data).await() }
    } catch (e: FirebaseFirestoreException) {
      throw LibraryUnavailableException(e)
    }
  }

  override suspend fun flagged(uid: String, isbn13: String): Set<String> =
    try {
      withTimeoutOrNull(TIMEOUT_MS) {
        db.collection("flags").whereEqualTo("uid", uid).whereEqualTo("isbn", isbn13).get().await().documents.mapNotNull { it.getString("itemId") }.toSet()
      } ?: emptySet()
    } catch (e: FirebaseFirestoreException) {
      emptySet()
    }

  private companion object {
    const val TIMEOUT_MS = 5_000L
    const val MAX_SHOWN = 1000
    const val MAX_REASON = 500
  }
}
