package com.agilepixel.tsundoku.books

import android.util.Log
import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.Chapters
import com.agilepixel.tsundoku.core.book.Isbn
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.WriteBatch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Firestore-backed library. The document shapes written here must match the data model at the top
 * of `firestore.rules`; anything else is refused by the security rules.
 */
@Singleton
class FirestoreLibraryRepository @Inject constructor(private val db: FirebaseFirestore) : LibraryRepository {

  override suspend fun findEdition(isbn: Isbn): BookDetails? {
    val snapshot =
      try {
        // One read. With no connection Firestore answers from its on-device copy after a pause;
        // if even that takes too long, treat the catalogue as unreachable for now.
        withTimeoutOrNull(READ_TIMEOUT_MS) { db.collection(EDITIONS).document(isbn.isbn13).get().await() }
          ?: throw LibraryUnavailableException()
      } catch (e: FirebaseFirestoreException) {
        throw LibraryUnavailableException(e)
      }
    if (!snapshot.exists()) return null
    return BookDetails(
      isbn = isbn,
      title = snapshot.getString("title"),
      authors = snapshot.getString("authors").orEmpty().split("; ").filter { it.isNotBlank() },
      publisher = snapshot.getString("publisher"),
      coverUrl = snapshot.getString("coverUrl"),
      pageCount = snapshot.getLong("pageCount")?.toInt(),
      chapters = Chapters.decode(snapshot.getString("chapterStarts"), snapshot.getString("chapterTitles")),
    )
  }

  override suspend fun addToShelf(uid: String, book: BookDetails, inCatalogue: Boolean) {
    val shareEdition = !inCatalogue && book.title != null
    try {
      commit(db.batch().apply {
        if (shareEdition) shareEdition(uid, book)
        putOnShelf(uid, book)
      })
    } catch (e: FirebaseFirestoreException) {
      if (shareEdition && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        // Most likely another reader added this edition a moment ago. Their record stands; just
        // put the book on this reader's shelf.
        Log.i(TAG, "Edition ${book.isbn} could not be shared; saving to the shelf only")
        try {
          commit(db.batch().apply { putOnShelf(uid, book) })
        } catch (e2: FirebaseFirestoreException) {
          throw LibraryUnavailableException(e2)
        }
      } else {
        throw LibraryUnavailableException(e)
      }
    }
  }

  /**
   * Waits briefly for the server to accept the write. With no connection Firestore keeps the
   * write on the device and sends it later, so a slow answer is treated as saved.
   */
  private suspend fun commit(batch: WriteBatch) {
    withTimeoutOrNull(WRITE_TIMEOUT_MS) { batch.commit().await() }
  }

  /** Adds a new edition to the shared catalogue, with this reader's proposal for its facts. */
  private fun WriteBatch.shareEdition(uid: String, book: BookDetails) {
    val edition = db.collection(EDITIONS).document(book.isbn.isbn13)
    val facts = factFields(book)
    if (facts.isNotEmpty()) {
      set(edition.collection("proposals").document(uid), facts + mapOf("updatedAt" to FieldValue.serverTimestamp()))
    }
    set(
      edition,
      buildMap {
        put("title", book.title.orEmpty().take(MAX_TITLE))
        put("authors", book.authors.joinToString("; ").take(MAX_AUTHORS))
        book.publisher?.let { put("publisher", it.take(MAX_PUBLISHER)) }
        book.coverUrl?.takeIf(::isSharableCover)?.let { put("coverUrl", it) }
        putAll(facts)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
      },
    )
  }

  private fun WriteBatch.putOnShelf(uid: String, book: BookDetails) {
    val isbn = book.isbn.isbn13
    set(
      db.collection(USERS).document(uid).collection(BOOKS).document(isbn),
      buildMap {
        // A book nobody could identify is kept under its ISBN until the reader names it.
        put("title", (book.title ?: isbn).take(MAX_TITLE))
        put("authors", book.authors.joinToString("; ").take(MAX_AUTHORS))
        put("status", STATUS_UP_NEXT)
        put("currentPage", 0)
        put("isbn", isbn)
        book.coverUrl?.takeIf { it.startsWith("https://") && it.length <= MAX_URL }?.let { put("coverUrl", it) }
        putAll(factFields(book))
        put("addedAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
      },
    )
  }

  private fun factFields(book: BookDetails): Map<String, Any> = buildMap {
    book.pageCount?.let { put("pageCount", it) }
    if (book.chapters.isNotEmpty() && Chapters.problemWith(book.chapters, book.pageCount) == null) {
      put("chapterStarts", Chapters.encodeStarts(book.chapters))
      Chapters.encodeTitles(book.chapters).takeIf { it.isNotBlank() }?.let { put("chapterTitles", it) }
    }
  }

  override fun shelf(uid: String): Flow<List<ShelfBook>> = callbackFlow {
    val registration =
      db.collection(USERS)
        .document(uid)
        .collection(BOOKS)
        .orderBy("addedAt", Query.Direction.DESCENDING)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            Log.w(TAG, "Shelf listener stopped", error)
            return@addSnapshotListener
          }
          trySend(snapshot?.documents.orEmpty().map { it.toShelfBook() })
        }
    awaitClose { registration.remove() }
  }

  private fun DocumentSnapshot.toShelfBook() =
    ShelfBook(
      id = id,
      title = getString("title").orEmpty(),
      authors = getString("authors").orEmpty(),
      coverUrl = getString("coverUrl"),
      status =
        when (getString("status")) {
          "reading" -> ShelfBook.Status.Reading
          "finished" -> ShelfBook.Status.Finished
          else -> ShelfBook.Status.UpNext
        },
      pageCount = getLong("pageCount")?.toInt(),
      hasChapters = !getString("chapterStarts").isNullOrEmpty(),
    )

  private companion object {
    const val TAG = "Library"
    const val EDITIONS = "editions"
    const val USERS = "users"
    const val BOOKS = "books"
    const val STATUS_UP_NEXT = "upNext"
    const val READ_TIMEOUT_MS = 6000L
    const val WRITE_TIMEOUT_MS = 4000L

    // Limits from firestore.rules.
    const val MAX_TITLE = 300
    const val MAX_AUTHORS = 300
    const val MAX_PUBLISHER = 200
    const val MAX_URL = 500

    /** The rules only accept shared cover links on the book databases the app uses. */
    fun isSharableCover(url: String) =
      url.length <= MAX_URL && (url.startsWith("https://covers.openlibrary.org/") || url.startsWith("https://books.google.com/"))
  }
}
