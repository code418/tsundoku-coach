package com.agilepixel.tsundoku.auth

import com.agilepixel.tsundoku.core.book.Isbn
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.tasks.await

/** Removes everything stored for a reader, as part of deleting their account. */
fun interface ReaderDataEraser {
  /** @throws Exception if anything could not be removed; the account must then be left in place. */
  suspend fun erase(uid: String)
}

/**
 * Deletes the reader's shelf, sessions, settings, their proposals for the books on their shelf,
 * and any flags they raised. Details they contributed that were accepted into the shared
 * catalogue stay there: those hold facts about books and nothing about the reader.
 */
@Singleton
class FirestoreReaderDataEraser @Inject constructor(private val db: FirebaseFirestore) : ReaderDataEraser {
  override suspend fun erase(uid: String) {
    val user = db.collection("users").document(uid)
    // Asked of the server, not the on-device copy, so nothing saved from another phone is left behind.
    val books = user.collection("books").get(Source.SERVER).await().documents
    val sessions = user.collection("sessions").get(Source.SERVER).await().documents
    val flags = db.collection("flags").whereEqualTo("uid", uid).get(Source.SERVER).await().documents

    val proposals = books.mapNotNull { Isbn.parse(it.id) }.map { db.collection("editions").document(it.isbn13).collection("proposals").document(uid) }
    val everything: List<DocumentReference> = proposals + flags.map { it.reference } + sessions.map { it.reference } + books.map { it.reference } + user

    // Firestore accepts at most 500 changes in one batch.
    everything.chunked(BATCH_SIZE).forEach { chunk ->
      val batch = db.batch()
      chunk.forEach(batch::delete)
      batch.commit().await()
    }
  }

  private companion object {
    const val BATCH_SIZE = 400
  }
}
