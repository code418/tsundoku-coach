package com.agilepixel.tsundoku

import com.agilepixel.tsundoku.related.FirestoreFlagRepository
import com.agilepixel.tsundoku.auth.FirestoreReaderDataEraser
import com.agilepixel.tsundoku.books.BookEdit
import com.agilepixel.tsundoku.books.FirestoreLibraryRepository
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.Isbn
import com.agilepixel.tsundoku.core.pace.ReadingSession
import com.agilepixel.tsundoku.reading.FirestoreReadingRepository
import com.agilepixel.tsundoku.reading.ReaderProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test

/**
 * Runs the reading storage (sessions, reading days, starting and finishing a book) against the
 * real security rules in the local emulators. Run with `scripts/device-tests.sh`.
 */
class FirestoreReadingRepositoryTest {
  private val library = FirestoreLibraryRepository(Firebase.firestore)
  private val reading = FirestoreReadingRepository(Firebase.firestore)
  private lateinit var uid: String
  private val isbn = Isbn.parse("9780141441146")!!
  private val id = isbn.isbn13
  private val today = LocalDate.of(2026, 11, 27)

  @Before
  fun signInWithABookOnTheShelf() = runBlocking {
    Firebase.auth.signOut()
    uid = Firebase.auth.signInAnonymously().await().user!!.uid
    // Wait until Firestore is using the new reader's identity; see FirestoreLibraryRepositoryTest.
    withTimeout(10_000) {
      while (true) {
        try {
          Firebase.firestore.collection("users").document(uid).get(Source.SERVER).await()
          break
        } catch (e: FirebaseFirestoreException) {
          delay(100)
        }
      }
    }
    library.addToShelf(uid, BookDetails(isbn, title = "Jane Eyre", authors = listOf("Charlotte Brontë"), pageCount = 532), inCatalogue = true, currentPage = 40)
  }

  private suspend fun book(matching: (ShelfBook) -> Boolean): ShelfBook =
    withTimeout(10_000) { library.shelf(uid).first { books -> books.any { it.id == id && matching(it) } }.first { it.id == id } }

  @Test
  fun aBookAddedPartwayThroughKeepsItsPage() = runBlocking {
    assertEquals(40, book { true }.currentPage)
  }

  @Test
  fun startingABookRecordsItsFinishDate() = runBlocking {
    reading.startBook(uid, id, today.plusDays(30), currentPage = 40)

    val started = book { it.status == ShelfBook.Status.Reading }
    assertEquals(today.plusDays(30), started.finishBy)
    assertEquals(40, started.currentPage)
  }

  @Test
  fun aSessionMovesTheReadersPlaceAndIsKeptInTheLog() = runBlocking {
    reading.startBook(uid, id, today.plusDays(30), currentPage = 40)

    reading.logSession(uid, ReadingSession(id, today, 40, 62, minutes = 30), targetPage = 60, finishedBook = false)

    assertEquals(62, book { it.currentPage == 62 }.currentPage)
    val logged = withTimeout(10_000) { reading.sessions(uid).first { it.isNotEmpty() } }.single()
    assertEquals(ReadingSession(id, today, 40, 62, 30), logged)
  }

  @Test
  fun aSessionWithNoTimeOrTargetIsAccepted() = runBlocking {
    reading.logSession(uid, ReadingSession(id, today, 40, 55), targetPage = null, finishedBook = false)

    val logged = withTimeout(10_000) { reading.sessions(uid).first { it.isNotEmpty() } }.single()
    assertNull(logged.minutes)
    assertEquals("logging pages in a waiting book means it is being read", ShelfBook.Status.Reading, book { it.currentPage == 55 }.status)
  }

  @Test
  fun reachingTheLastPageFinishesTheBook() = runBlocking {
    reading.startBook(uid, id, today.plusDays(30), currentPage = 40)

    reading.logSession(uid, ReadingSession(id, today, 500, 532), targetPage = 532, finishedBook = true)

    assertEquals(ShelfBook.Status.Finished, book { it.status == ShelfBook.Status.Finished }.status)
  }

  @Test
  fun theFinishDateCanBeMoved() = runBlocking {
    reading.startBook(uid, id, today.plusDays(30), currentPage = 40)

    reading.setFinishBy(uid, id, today.plusDays(45))

    assertEquals(today.plusDays(45), book { it.finishBy == today.plusDays(45) }.finishBy)
  }

  @Test
  fun readingDaysAndGoalAreSavedAndCanBeChanged() = runBlocking {
    val weekends = ReaderProfile(goalDaysPerBook = 14, readingDays = setOf(DayOfWeek.MONDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), longerDays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))

    reading.saveProfile(uid, weekends)
    assertEquals(weekends, withTimeout(10_000) { reading.profile(uid).first { it == weekends } })

    // A second save updates the existing profile, and clearing the goal removes it.
    val noGoal = weekends.copy(goalDaysPerBook = null, longerDays = emptySet())
    reading.saveProfile(uid, noGoal)
    assertEquals(noGoal, withTimeout(10_000) { reading.profile(uid).first { it == noGoal } })
  }

  @Test
  fun removingTheLatestSessionPutsTheReaderBackWhereItBegan() = runBlocking {
    reading.startBook(uid, id, today.plusDays(30), currentPage = 40)
    reading.logSession(uid, ReadingSession(id, today, 40, 62), targetPage = null, finishedBook = false)
    reading.logSession(uid, ReadingSession(id, today, 62, 532), targetPage = null, finishedBook = true)
    val log = withTimeout(10_000) { reading.sessionLog(uid).first { it.size == 2 } }

    // Removing an earlier session leaves the reader's place alone.
    reading.removeSession(uid, log.first { it.session.endPage == 62 })
    assertEquals(532, book { true }.currentPage)

    // Removing the latest one steps back, and the book is being read again.
    reading.removeSession(uid, log.first { it.session.endPage == 532 })
    val after = book { it.currentPage == 62 }
    assertEquals(ShelfBook.Status.Reading, after.status)
    assertEquals(0, withTimeout(10_000) { reading.sessionLog(uid).first { it.isEmpty() } }.size)
  }

  @Test
  fun deletingAnAccountRemovesEverythingStoredForTheReader() = runBlocking {
    val db = Firebase.firestore
    reading.startBook(uid, id, today.plusDays(30), currentPage = 40)
    reading.logSession(uid, ReadingSession(id, today, 40, 62, minutes = 30), targetPage = 60, finishedBook = false)
    reading.saveProfile(uid, ReaderProfile(goalDaysPerBook = 14))
    library.saveDetails(uid, id, BookEdit("Jane Eyre", "Charlotte Brontë", 532, emptyList()))
    val proposal = db.collection("editions").document(id).collection("proposals").document(uid)
    assertEquals(true, proposal.get(Source.SERVER).await().exists())

    FirestoreFlagRepository(db).flag(uid, id, "r-abc123", "A talk about the novel.", "")

    FirestoreReaderDataEraser(db).erase(uid)

    val user = db.collection("users").document(uid)
    assertEquals(false, user.get(Source.SERVER).await().exists())
    assertEquals(0, user.collection("books").get(Source.SERVER).await().size())
    assertEquals(0, user.collection("sessions").get(Source.SERVER).await().size())
    assertEquals(false, proposal.get(Source.SERVER).await().exists())
    assertEquals(0, db.collection("flags").whereEqualTo("uid", uid).get(Source.SERVER).await().size())
  }

  @Test
  fun aBookCanBeSetAsideAndThenRemoved() = runBlocking {
    reading.startBook(uid, id, today.plusDays(30), currentPage = 40)
    reading.logSession(uid, ReadingSession(id, today, 40, 62), targetPage = null, finishedBook = false)

    library.setAside(uid, id)
    val aside = book { it.status == ShelfBook.Status.UpNext }
    assertEquals("the reader's place is kept", 62, aside.currentPage)
    assertEquals(null, aside.finishBy)

    library.removeFromShelf(uid, id)
    withTimeout(10_000) { library.shelf(uid).first { shelf -> shelf.none { it.id == id } } }
    assertEquals("the reading already logged stays", 1, withTimeout(10_000) { reading.sessionLog(uid).first { it.isNotEmpty() } }.size)
  }

  @Test
  fun aFlagIsStoredAndTheItemIsRememberedAsFlagged() = runBlocking {
    val flags = FirestoreFlagRepository(Firebase.firestore)
    assertEquals(emptySet<String>(), flags.flagged(uid, id))

    flags.flag(uid, id, "r-abc123", "A talk about the novel.", "It is about a different book")
    flags.flag(uid, id, "r-def456", "Another line.", "")

    assertEquals(setOf("r-abc123", "r-def456"), flags.flagged(uid, id))
    val stored = Firebase.firestore.collection("flags").document("${uid}_${id}_r-abc123").get(Source.SERVER).await()
    assertEquals("open", stored.getString("status"))
    assertEquals("It is about a different book", stored.getString("reason"))
  }

  companion object {
    @JvmStatic
    @BeforeClass
    fun useEmulators() {
      // Ignored if another test class in this run has already pointed Firebase at the emulators.
      runCatching { Firebase.firestore.useEmulator("127.0.0.1", 8080) }
      runCatching { Firebase.auth.useEmulator("127.0.0.1", 9099) }
    }
  }
}
