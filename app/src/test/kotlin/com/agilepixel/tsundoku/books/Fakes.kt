package com.agilepixel.tsundoku.books

import android.content.Context
import com.agilepixel.tsundoku.auth.AuthOutcome
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.auth.SignedInUser
import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.Isbn
import com.agilepixel.tsundoku.core.pace.ReadingSession
import com.agilepixel.tsundoku.reading.LoggedSession
import com.agilepixel.tsundoku.reading.ReaderProfile
import com.agilepixel.tsundoku.reading.ReadingRepository
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

val JANE_EYRE: Isbn = Isbn.parse("9780141441146")!!
val MR_FOX: Isbn = Isbn.parse("9780140328721")!!

fun janeEyre(pageCount: Int? = 532) =
  BookDetails(JANE_EYRE, title = "Jane Eyre", authors = listOf("Charlotte Brontë"), pageCount = pageCount)

class FakeLibrary : LibraryRepository {
  val editions = mutableMapOf<Isbn, BookDetails>()
  var unavailable = false
  var refuseSaves = false
  val saved = mutableListOf<Triple<String, BookDetails, Boolean>>()
  val shelfBooks = MutableStateFlow<List<ShelfBook>>(emptyList())
  var findCalls = 0

  override suspend fun findEdition(isbn: Isbn): BookDetails? {
    findCalls++
    if (unavailable) throw LibraryUnavailableException()
    return editions[isbn]
  }

  val startPages = mutableListOf<Int>()

  override suspend fun addToShelf(uid: String, book: BookDetails, inCatalogue: Boolean, currentPage: Int) {
    if (refuseSaves) throw LibraryUnavailableException()
    saved += Triple(uid, book, inCatalogue)
    startPages += currentPage
  }

  override fun shelf(uid: String): Flow<List<ShelfBook>> = shelfBooks

  val details = mutableMapOf<String, ShelfBookDetails>()
  val edits = mutableListOf<Pair<String, BookEdit>>()
  var saveOutcome = SaveOutcome.Shared

  override suspend fun shelfBook(uid: String, bookId: String): ShelfBookDetails? {
    if (unavailable) throw LibraryUnavailableException()
    return details[bookId]
  }

  val setAside = mutableListOf<String>()
  val removed = mutableListOf<String>()

  override suspend fun setAside(uid: String, bookId: String) {
    if (refuseSaves) throw LibraryUnavailableException()
    setAside += bookId
  }

  override suspend fun removeFromShelf(uid: String, bookId: String) {
    if (refuseSaves) throw LibraryUnavailableException()
    removed += bookId
  }

  override suspend fun saveDetails(uid: String, bookId: String, edit: BookEdit): SaveOutcome {
    if (refuseSaves) throw LibraryUnavailableException()
    edits += bookId to edit
    return saveOutcome
  }
}

/** A book database that knows some books, or is unreachable. */
class FakeSource(private val books: Map<Isbn, BookDetails> = emptyMap(), var unreachable: Boolean = false) : BookSource {
  var calls = 0

  override suspend fun find(isbn: Isbn): BookDetails? {
    calls++
    if (unreachable) throw IOException("unreachable")
    return books[isbn]
  }
}

class FakeAuth(user: SignedInUser? = SignedInUser("ada", "Ada", "ada@example.com")) : AuthRepository {
  override val user = MutableStateFlow(user)

  override suspend fun signInWithGoogle(activityContext: Context) = AuthOutcome.Success

  override fun signOut() {
    user.value = null
  }

  override suspend fun deleteAccount(activityContext: Context) = AuthOutcome.Success
}

class FakeReading(profile: ReaderProfile = ReaderProfile(), sessions: List<ReadingSession> = emptyList()) : ReadingRepository {
  val profileFlow = MutableStateFlow(profile)
  val sessionsFlow = MutableStateFlow(sessions)
  var refuse = false
  val started = mutableListOf<Triple<String, LocalDate, Int>>()
  val movedDates = mutableListOf<Pair<String, LocalDate>>()
  val logged = mutableListOf<Triple<ReadingSession, Int?, Boolean>>()

  override fun profile(uid: String): Flow<ReaderProfile> = profileFlow

  override suspend fun saveProfile(uid: String, profile: ReaderProfile) {
    if (refuse) throw LibraryUnavailableException()
    profileFlow.value = profile
  }

  override fun sessions(uid: String): Flow<List<ReadingSession>> = sessionsFlow

  val removed = mutableListOf<LoggedSession>()

  override fun sessionLog(uid: String): Flow<List<LoggedSession>> = sessionsFlow.map { list -> list.mapIndexed { i, s -> LoggedSession("s$i", s) } }

  override suspend fun removeSession(uid: String, logged: LoggedSession) {
    if (refuse) throw LibraryUnavailableException()
    removed += logged
    sessionsFlow.value = sessionsFlow.value - logged.session
  }

  override suspend fun startBook(uid: String, bookId: String, finishBy: LocalDate, currentPage: Int) {
    if (refuse) throw LibraryUnavailableException()
    started += Triple(bookId, finishBy, currentPage)
  }

  override suspend fun setFinishBy(uid: String, bookId: String, finishBy: LocalDate) {
    movedDates += bookId to finishBy
  }

  override suspend fun logSession(uid: String, session: ReadingSession, targetPage: Int?, finishedBook: Boolean) {
    if (refuse) throw LibraryUnavailableException()
    logged += Triple(session, targetPage, finishedBook)
  }
}
