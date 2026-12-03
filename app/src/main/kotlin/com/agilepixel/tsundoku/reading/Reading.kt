package com.agilepixel.tsundoku.reading

import android.util.Log
import com.agilepixel.tsundoku.books.LibraryUnavailableException
import com.agilepixel.tsundoku.books.toStoredTimestamp
import com.agilepixel.tsundoku.core.pace.ReadingSession
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.WriteBatch
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** Supplies today's date. A seam so pacing can be tested on any date. */
fun interface Today {
  fun date(): LocalDate
}

/**
 * Supplies the time for timing a reading session, in milliseconds. It must keep counting while the
 * phone sleeps with the screen off (`SystemClock.elapsedRealtime`, not `System.nanoTime`). A seam
 * so the timer can be tested.
 */
fun interface SessionClock {
  fun millis(): Long
}

/** The reader's own settings for how they read. */
data class ReaderProfile(
  /** The pace they aspire to: a book every 7, 14 or 30 days. Null when they have set no goal. */
  val goalDaysPerBook: Int? = null,
  /** The days of the week they usually read. Empty until they have said. */
  val readingDays: Set<DayOfWeek> = emptySet(),
  /** Days they said usually have more time. */
  val longerDays: Set<DayOfWeek> = emptySet(),
) {
  /** The days to plan around: every day until the reader has chosen. */
  val effectiveReadingDays: Set<DayOfWeek>
    get() = readingDays.ifEmpty { DayOfWeek.entries.toSet() }
}

/** A session as stored, with the id needed to remove it. */
data class LoggedSession(val id: String, val session: ReadingSession)

/** The reader's sessions, reading settings and progress through their books. */
interface ReadingRepository {
  fun profile(uid: String): Flow<ReaderProfile>

  /** @throws LibraryUnavailableException when it could not be saved. */
  suspend fun saveProfile(uid: String, profile: ReaderProfile)

  /** The reader's recent sessions, newest first, kept up to date. */
  fun sessions(uid: String): Flow<List<ReadingSession>>

  /** The same sessions with their ids, for the reading log where one can be removed. */
  fun sessionLog(uid: String): Flow<List<LoggedSession>>

  /**
   * Removes a session logged by mistake. If it was the latest for its book, the reader's place
   * goes back to where that session began, and a book it had finished is being read again.
   */
  suspend fun removeSession(uid: String, logged: LoggedSession)

  /** Marks a book as being read, with the date the reader aims to finish it. */
  suspend fun startBook(uid: String, bookId: String, finishBy: LocalDate, currentPage: Int)

  /** Changes a book's finish date. Used when the reader picks a new one, or when pacing moves it. */
  suspend fun setFinishBy(uid: String, bookId: String, finishBy: LocalDate)

  /**
   * Records a session and moves the reader's place in the book to where they stopped.
   *
   * @param targetPage what the app suggested, kept for learning how targets land.
   * @param finishedBook true when they reached the last page.
   */
  suspend fun logSession(uid: String, session: ReadingSession, targetPage: Int?, finishedBook: Boolean)
}

/** Firestore-backed. Document shapes must match the data model at the top of `firestore.rules`. */
@Singleton
class FirestoreReadingRepository @Inject constructor(private val db: FirebaseFirestore) : ReadingRepository {

  private fun user(uid: String) = db.collection("users").document(uid)

  private fun book(uid: String, bookId: String) = user(uid).collection("books").document(bookId)

  override fun profile(uid: String): Flow<ReaderProfile> = callbackFlow {
    val registration =
      user(uid).addSnapshotListener { snapshot, error ->
        if (error != null) {
          Log.w(TAG, "Profile listener stopped", error)
          return@addSnapshotListener
        }
        trySend(
          ReaderProfile(
            goalDaysPerBook = snapshot?.getLong("goalDaysPerBook")?.toInt(),
            readingDays = decodeDays(snapshot?.getString("readingDays")),
            longerDays = decodeDays(snapshot?.getString("longerDays")),
          )
        )
      }
    awaitClose { registration.remove() }
  }

  override suspend fun saveProfile(uid: String, profile: ReaderProfile) {
    val fields =
      mapOf(
        "goalDaysPerBook" to (profile.goalDaysPerBook ?: FieldValue.delete()),
        "readingDays" to (encodeDays(profile.readingDays) ?: FieldValue.delete()),
        "longerDays" to (encodeDays(profile.longerDays) ?: FieldValue.delete()),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
    try {
      // The profile document is created the first time anything is saved to it.
      val exists = withTimeoutOrNull(TIMEOUT_MS) { user(uid).get().await() }?.exists() ?: throw LibraryUnavailableException()
      val write =
        if (exists) user(uid).update(fields)
        else user(uid).set(fields.filterValues { it != FieldValue.delete() } + mapOf("createdAt" to FieldValue.serverTimestamp()))
      withTimeoutOrNull(TIMEOUT_MS) { write.await() }
    } catch (e: FirebaseFirestoreException) {
      throw LibraryUnavailableException(e)
    }
  }

  override fun sessions(uid: String): Flow<List<ReadingSession>> = sessionLog(uid).map { log -> log.map { it.session } }

  override fun sessionLog(uid: String): Flow<List<LoggedSession>> = callbackFlow {
    val registration =
      user(uid).collection("sessions").orderBy("loggedAt", Query.Direction.DESCENDING).limit(RECENT_SESSIONS).addSnapshotListener { snapshot, error ->
        if (error != null) {
          Log.w(TAG, "Sessions listener stopped", error)
          return@addSnapshotListener
        }
        trySend(
          snapshot?.documents.orEmpty().mapNotNull { doc ->
            val day = runCatching { LocalDate.parse(doc.getString("day")) }.getOrNull() ?: return@mapNotNull null
            LoggedSession(doc.id, ReadingSession(
              bookId = doc.getString("bookId").orEmpty(),
              day = day,
              startPage = doc.getLong("startPage")?.toInt() ?: 0,
              endPage = doc.getLong("endPage")?.toInt() ?: 0,
              minutes = doc.getLong("minutes")?.toInt(),
            ))
          }
        )
      }
    awaitClose { registration.remove() }
  }

  override suspend fun removeSession(uid: String, logged: LoggedSession) {
    val session = logged.session
    val batch = db.batch().delete(user(uid).collection("sessions").document(logged.id))
    try {
      val book = withTimeoutOrNull(TIMEOUT_MS) { book(uid, session.bookId).get().await() }
      // Only step the reader back if nothing has been read in the book since this session.
      if (book != null && book.exists() && book.getLong("currentPage")?.toInt() == session.endPage) {
        batch.update(
          book.reference,
          mapOf("currentPage" to session.startPage, "status" to "reading", "finishedAt" to FieldValue.delete(), "updatedAt" to FieldValue.serverTimestamp()),
        )
      }
    } catch (e: FirebaseFirestoreException) {
      throw LibraryUnavailableException(e)
    }
    commit(batch)
  }

  override suspend fun startBook(uid: String, bookId: String, finishBy: LocalDate, currentPage: Int) =
    commit(
      db.batch().update(
        book(uid, bookId),
        mapOf(
          "status" to "reading",
          "currentPage" to currentPage,
          "finishBy" to finishBy.toStoredTimestamp(),
          "startedAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      )
    )

  override suspend fun setFinishBy(uid: String, bookId: String, finishBy: LocalDate) =
    commit(db.batch().update(book(uid, bookId), mapOf("finishBy" to finishBy.toStoredTimestamp(), "updatedAt" to FieldValue.serverTimestamp())))

  override suspend fun logSession(uid: String, session: ReadingSession, targetPage: Int?, finishedBook: Boolean) {
    val batch = db.batch()
    batch.set(
      user(uid).collection("sessions").document(),
      buildMap {
        put("bookId", session.bookId)
        put("startPage", session.startPage)
        put("endPage", session.endPage)
        put("day", session.day.toString())
        session.minutes?.let { put("minutes", it.coerceIn(0, MAX_MINUTES)) }
        targetPage?.let { put("targetPage", it) }
        put("loggedAt", FieldValue.serverTimestamp())
      },
    )
    batch.update(
      book(uid, session.bookId),
      buildMap {
        put("currentPage", session.endPage)
        put("updatedAt", FieldValue.serverTimestamp())
        if (finishedBook) {
          put("status", "finished")
          put("finishedAt", FieldValue.serverTimestamp())
        } else {
          // Logging pages in a book that was only waiting on the shelf means it is being read.
          put("status", "reading")
        }
      },
    )
    commit(batch)
  }

  /** As elsewhere: a slow answer means the write is held on the device and sent later. */
  private suspend fun commit(batch: WriteBatch) {
    try {
      withTimeoutOrNull(TIMEOUT_MS) { batch.commit().await() }
    } catch (e: FirebaseFirestoreException) {
      throw LibraryUnavailableException(e)
    }
  }

  private companion object {
    const val TAG = "Reading"
    const val TIMEOUT_MS = 5000L
    const val RECENT_SESSIONS = 200L
    const val MAX_MINUTES = 1440

    /** Stored as "0,2,4,6" with 0 for Monday, the form the security rules validate. */
    fun encodeDays(days: Set<DayOfWeek>): String? = days.map { it.value - 1 }.sorted().joinToString(",").ifEmpty { null }

    fun decodeDays(stored: String?): Set<DayOfWeek> =
      stored.orEmpty().split(",").mapNotNull { it.trim().toIntOrNull()?.takeIf { n -> n in 0..6 }?.let { n -> DayOfWeek.of(n + 1) } }.toSet()
  }
}
