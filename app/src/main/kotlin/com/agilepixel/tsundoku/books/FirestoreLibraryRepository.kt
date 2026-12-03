package com.agilepixel.tsundoku.books

import android.util.Log
import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.BookFacts
import com.agilepixel.tsundoku.core.book.Contribution
import com.agilepixel.tsundoku.core.book.FactAction
import com.agilepixel.tsundoku.core.book.Chapters
import com.agilepixel.tsundoku.core.book.Isbn
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.WriteBatch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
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
    val snapshot = editionSnapshot(isbn)
    if (!snapshot.exists()) return null
    return BookDetails(
      isbn = isbn,
      title = snapshot.getString("title"),
      authors = snapshot.getString("authors").orEmpty().split("; ").filter { it.isNotBlank() },
      publisher = snapshot.getString("publisher"),
      coverUrl = snapshot.getString("coverUrl"),
      pageCount = snapshot.getLong("pageCount")?.toInt(),
      chapters = snapshot.chapters(),
    )
  }

  override suspend fun setAside(uid: String, bookId: String) =
    commitOrUnavailable(
      db.batch().update(shelfRef(uid, bookId), mapOf("status" to STATUS_UP_NEXT, "finishBy" to FieldValue.delete(), "updatedAt" to FieldValue.serverTimestamp()))
    )

  override suspend fun removeFromShelf(uid: String, bookId: String) = commitOrUnavailable(db.batch().delete(shelfRef(uid, bookId)))

  /**
   * One read of the shared edition. With no connection Firestore answers from its on-device copy
   * after a pause; if even that takes too long, the catalogue is treated as unreachable for now.
   */
  private suspend fun editionSnapshot(isbn: Isbn): DocumentSnapshot =
    try {
      withTimeoutOrNull(READ_TIMEOUT_MS) { db.collection(EDITIONS).document(isbn.isbn13).get().await() }
        ?: throw LibraryUnavailableException()
    } catch (e: FirebaseFirestoreException) {
      throw LibraryUnavailableException(e)
    }

  private fun DocumentSnapshot.chapters() = Chapters.decode(getString("chapterStarts"), getString("chapterTitles"))

  override suspend fun addToShelf(uid: String, book: BookDetails, inCatalogue: Boolean, currentPage: Int) {
    val shareEdition = !inCatalogue && book.title != null
    try {
      commit(db.batch().apply {
        if (shareEdition) shareEdition(uid, book)
        putOnShelf(uid, book, currentPage)
      })
    } catch (e: FirebaseFirestoreException) {
      if (shareEdition && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        // Most likely another reader added this edition a moment ago. Their record stands; just
        // put the book on this reader's shelf.
        Log.i(TAG, "Edition ${book.isbn} could not be shared; saving to the shelf only")
        try {
          commit(db.batch().apply { putOnShelf(uid, book, currentPage) })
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
      set(edition.collection(PROPOSALS).document(uid), facts + mapOf("updatedAt" to FieldValue.serverTimestamp()))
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

  private fun WriteBatch.putOnShelf(uid: String, book: BookDetails, currentPage: Int) {
    val isbn = book.isbn.isbn13
    set(
      db.collection(USERS).document(uid).collection(BOOKS).document(isbn),
      buildMap {
        // A book nobody could identify is kept under its ISBN until the reader names it.
        put("title", (book.title ?: isbn).take(MAX_TITLE))
        put("authors", book.authors.joinToString("; ").take(MAX_AUTHORS))
        put("status", STATUS_UP_NEXT)
        put("currentPage", currentPage.coerceIn(0, book.pageCount ?: MAX_PAGE))
        put("isbn", isbn)
        book.coverUrl?.takeIf { it.startsWith("https://") && it.length <= MAX_URL }?.let { put("coverUrl", it) }
        putAll(factFields(book))
        put("addedAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
      },
    )
  }

  private fun factFields(book: BookDetails) = factFields(BookFacts(book.pageCount, book.chapters))

  /** Page count and chapters in their stored form. Chapters that do not make sense are left out. */
  private fun factFields(facts: BookFacts): Map<String, Any> = buildMap {
    facts.pageCount?.let { put("pageCount", it) }
    if (facts.chapters.isNotEmpty() && Chapters.problemWith(facts.chapters, facts.pageCount) == null) {
      put("chapterStarts", Chapters.encodeStarts(facts.chapters))
      Chapters.encodeTitles(facts.chapters).takeIf { it.isNotBlank() }?.let { put("chapterTitles", it) }
    }
  }

  override suspend fun shelfBook(uid: String, bookId: String): ShelfBookDetails? {
    val snapshot =
      try {
        withTimeoutOrNull(READ_TIMEOUT_MS) { shelfRef(uid, bookId).get().await() } ?: throw LibraryUnavailableException()
      } catch (e: FirebaseFirestoreException) {
        throw LibraryUnavailableException(e)
      }
    if (!snapshot.exists()) return null
    return ShelfBookDetails(
      id = bookId,
      isbn = Isbn.parse(bookId),
      title = snapshot.getString("title").orEmpty().takeUnless { it == bookId }.orEmpty(),
      authors = snapshot.getString("authors").orEmpty(),
      pageCount = snapshot.getLong("pageCount")?.toInt(),
      chapters = snapshot.chapters(),
      status = statusOf(snapshot.getString("status")),
      currentPage = snapshot.getLong("currentPage")?.toInt() ?: 0,
    )
  }

  override suspend fun saveDetails(uid: String, bookId: String, edit: BookEdit): SaveOutcome {
    val isbn = Isbn.parse(bookId)
    val mine = BookFacts(edit.pageCount, edit.chapters)
    val myFacts = factFields(mine)

    // The reader's own copy always takes their values, whatever happens to the shared record.
    fun WriteBatch.updateOwnCopy() {
      update(
        shelfRef(uid, bookId),
        mapOf(
          "title" to edit.title.trim().ifEmpty { bookId }.take(MAX_TITLE),
          "authors" to edit.authors.trim().take(MAX_AUTHORS),
          "pageCount" to (myFacts["pageCount"] ?: FieldValue.delete()),
          "chapterStarts" to (myFacts["chapterStarts"] ?: FieldValue.delete()),
          "chapterTitles" to (myFacts["chapterTitles"] ?: FieldValue.delete()),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
    }

    if (isbn == null) {
      commitOrUnavailable(db.batch().apply { updateOwnCopy() })
      return SaveOutcome.SavedForYou
    }

    val edition = db.collection(EDITIONS).document(isbn.isbn13)
    fun WriteBatch.recordProposal() {
      set(edition.collection(PROPOSALS).document(uid), myFacts + mapOf("updatedAt" to FieldValue.serverTimestamp()))
    }

    val snapshot =
      try {
        editionSnapshot(isbn)
      } catch (e: LibraryUnavailableException) {
        // The catalogue cannot be consulted. Keep the reader's work; it is offered again next time.
        commitOrUnavailable(db.batch().apply { updateOwnCopy(); recordProposal() })
        return SaveOutcome.SavedForYou
      }

    val shared = if (snapshot.exists()) BookFacts(snapshot.getLong("pageCount")?.toInt(), snapshot.chapters()) else null
    val plan = Contribution.plan(shared, mine)
    val pageCountAgreedBy = if (plan.pageCount == FactAction.NeedsAgreement) readerAgreeing(isbn, uid, "pageCount", myFacts["pageCount"]) else null
    val chaptersAgreedBy =
      if (plan.chapterStarts == FactAction.NeedsAgreement) readerAgreeing(isbn, uid, "chapterStarts", myFacts["chapterStarts"]) else null

    val title = edit.title.trim()
    var touchesCatalogue = snapshot.exists()
    val shareWithCatalogue: (WriteBatch.() -> Unit)? =
      when {
        !snapshot.exists() && title.isEmpty() -> null
        !snapshot.exists() -> {
          touchesCatalogue = true
          {
            set(
              edition,
              mapOf("title" to title.take(MAX_TITLE), "authors" to edit.authors.trim().take(MAX_AUTHORS)) +
                myFacts +
                mapOf("createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()),
            )
          }
        }
        else -> {
          val changes = buildMap<String, Any> {
            if (snapshot.getString("authors").isNullOrBlank() && edit.authors.isNotBlank()) put("authors", edit.authors.trim().take(MAX_AUTHORS))
            val setPageCount = plan.pageCount == FactAction.Fill || pageCountAgreedBy != null
            if (setPageCount) myFacts["pageCount"]?.let { put("pageCount", it) }
            if (pageCountAgreedBy != null) put("pageCountAgreedBy", pageCountAgreedBy)
            val setChapters = plan.chapterStarts == FactAction.Fill || chaptersAgreedBy != null
            if (setChapters) {
              myFacts["chapterStarts"]?.let { put("chapterStarts", it) }
              // Titles travel with the reader who sets the start pages; with none, any old ones go.
              put("chapterTitles", myFacts["chapterTitles"] ?: FieldValue.delete())
            }
            if (chaptersAgreedBy != null) put("chaptersAgreedBy", chaptersAgreedBy)
            if (plan.fillChapterTitles) myFacts["chapterTitles"]?.let { put("chapterTitles", it) }
          }
          if (changes.isEmpty()) null else ({ update(edition, changes + mapOf("updatedAt" to FieldValue.serverTimestamp())) })
        }
      }

    val sharedAsPlanned =
      try {
        commit(db.batch().apply { updateOwnCopy(); recordProposal(); shareWithCatalogue?.invoke(this) })
        true
      } catch (e: FirebaseFirestoreException) {
        if (shareWithCatalogue == null || e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw LibraryUnavailableException(e)
        // The shared record changed under us (another reader got there first). Keep the reader's
        // own copy and proposal; the catalogue is left as the other reader made it.
        Log.i(TAG, "Edition $isbn could not be updated; saving the reader's copy and proposal only")
        commitOrUnavailable(db.batch().apply { updateOwnCopy(); recordProposal() })
        false
      }

    val waiting =
      (plan.pageCount == FactAction.NeedsAgreement && pageCountAgreedBy == null) ||
        (plan.chapterStarts == FactAction.NeedsAgreement && chaptersAgreedBy == null)
    return when {
      waiting || !sharedAsPlanned -> if (touchesCatalogue) SaveOutcome.AwaitingAgreement else SaveOutcome.SavedForYou
      touchesCatalogue && myFacts.isNotEmpty() -> SaveOutcome.Shared
      else -> SaveOutcome.SavedForYou
    }
  }

  /** Another reader whose proposal holds the same value for [field], if there is one. */
  private suspend fun readerAgreeing(isbn: Isbn, uid: String, field: String, value: Any?): String? {
    if (value == null) return null
    return try {
      withTimeoutOrNull(READ_TIMEOUT_MS) {
        db.collection(EDITIONS).document(isbn.isbn13).collection(PROPOSALS).whereEqualTo(field, value).limit(3).get().await()
      }
        ?.documents
        ?.firstOrNull { it.id != uid }
        ?.id
    } catch (e: FirebaseFirestoreException) {
      null
    }
  }

  private suspend fun commitOrUnavailable(batch: WriteBatch) {
    try {
      commit(batch)
    } catch (e: FirebaseFirestoreException) {
      throw LibraryUnavailableException(e)
    }
  }

  private fun statusOf(stored: String?) =
    when (stored) {
      "reading" -> ShelfBook.Status.Reading
      "finished" -> ShelfBook.Status.Finished
      else -> ShelfBook.Status.UpNext
    }

  private fun shelfRef(uid: String, bookId: String) = db.collection(USERS).document(uid).collection(BOOKS).document(bookId)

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
        statusOf(getString("status")),
      pageCount = getLong("pageCount")?.toInt(),
      hasChapters = !getString("chapterStarts").isNullOrEmpty(),
      currentPage = getLong("currentPage")?.toInt() ?: 0,
      chapters = chapters(),
      finishBy = getTimestamp("finishBy")?.toLocalDate(),
      startedOn = getTimestamp("startedAt")?.toLocalDate(),
    )

  private companion object {
    const val TAG = "Library"
    const val EDITIONS = "editions"
    const val USERS = "users"
    const val BOOKS = "books"
    const val PROPOSALS = "proposals"
    const val STATUS_UP_NEXT = "upNext"
    const val READ_TIMEOUT_MS = 6000L
    const val WRITE_TIMEOUT_MS = 4000L

    // Limits from firestore.rules.
    const val MAX_TITLE = 300
    const val MAX_AUTHORS = 300
    const val MAX_PUBLISHER = 200
    const val MAX_URL = 500
    const val MAX_PAGE = 20000

    /** The rules only accept shared cover links on the book databases the app uses. */
    fun isSharableCover(url: String) =
      url.length <= MAX_URL && (url.startsWith("https://covers.openlibrary.org/") || url.startsWith("https://books.google.com/"))
  }
}

/** Dates with no time of day (a finish date) are stored as noon UTC, so they read back as the same day anywhere. */
internal fun LocalDate.toStoredTimestamp(): Timestamp = Timestamp(atTime(12, 0).toEpochSecond(ZoneOffset.UTC), 0)

internal fun Timestamp.toLocalDate(): LocalDate = Instant.ofEpochSecond(seconds).atZone(ZoneOffset.UTC).toLocalDate()
