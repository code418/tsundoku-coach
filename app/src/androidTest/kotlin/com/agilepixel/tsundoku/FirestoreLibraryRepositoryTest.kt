package com.agilepixel.tsundoku

import com.agilepixel.tsundoku.books.BookEdit
import com.agilepixel.tsundoku.books.FirestoreLibraryRepository
import com.agilepixel.tsundoku.books.SaveOutcome
import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.Chapter
import com.agilepixel.tsundoku.core.book.Isbn
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test

/**
 * Runs the real storage code against the local Firebase emulators, which enforce the real
 * `firestore.rules`. This is what proves the app writes documents the rules accept.
 *
 * Needs an Android device or emulator connected, and Java 21 or newer for the Firebase emulators.
 * Run it with `scripts/device-tests.sh`.
 */
class FirestoreLibraryRepositoryTest {
  private val repository = FirestoreLibraryRepository(Firebase.firestore)
  private lateinit var uid: String

  // A different ISBN per run, so reruns against a long-lived emulator do not collide.
  private val isbn = uniqueIsbn()
  private val janeEyre =
    BookDetails(
      isbn = isbn,
      title = "Jane Eyre",
      authors = listOf("Charlotte Brontë", "Stevie Davies"),
      publisher = "Penguin",
      coverUrl = "https://covers.openlibrary.org/b/id/1-L.jpg",
      pageCount = 532,
      chapters = listOf(Chapter("One", 1), Chapter("Two", 15), Chapter("Three", 32)),
    )

  @Before fun signIn() = runBlocking { signInAsNewReader() }

  /**
   * Signs in as a brand new reader and waits until Firestore is using that reader's identity.
   * Firestore picks up a change of user a moment after sign-in; a write made in that gap can be
   * sent as the previous reader and lost, which is a hazard of switching users this quickly in a
   * test, not something a person does in the app.
   */
  private suspend fun signInAsNewReader() {
    Firebase.auth.signOut()
    uid = Firebase.auth.signInAnonymously().await().user!!.uid
    withTimeout(10_000) {
      while (true) {
        try {
          // Only the new reader may read their own profile, so success proves who Firestore thinks we are.
          Firebase.firestore.collection("users").document(uid).get(Source.SERVER).await()
          break
        } catch (e: FirebaseFirestoreException) {
          delay(100)
        }
      }
    }
  }

  @Test
  fun aBookNewToTheCatalogueIsSharedAndShelved() = runBlocking {
    assertNull(repository.findEdition(isbn))

    repository.addToShelf(uid, janeEyre, inCatalogue = false)

    assertEquals("the catalogue returns exactly what was shared", janeEyre, repository.findEdition(isbn))
    val shelved = shelf().single { it.id == isbn.isbn13 }
    assertEquals("Jane Eyre", shelved.title)
    assertEquals("Charlotte Brontë; Stevie Davies", shelved.authors)
    assertEquals(532, shelved.pageCount)
    assertTrue(shelved.hasChapters)
    assertFalse(shelved.isUnidentified)
  }

  @Test
  fun aBookWithOnlyATitleCanBeShared() = runBlocking {
    val bare = BookDetails(isbn, title = "Mystery Book")

    repository.addToShelf(uid, bare, inCatalogue = false)

    assertEquals(bare, repository.findEdition(isbn))
  }

  @Test
  fun anUnidentifiedBookGoesOnTheShelfButNotInTheCatalogue() = runBlocking {
    repository.addToShelf(uid, BookDetails(isbn), inCatalogue = false)

    assertNull(repository.findEdition(isbn))
    assertTrue(shelf().single { it.id == isbn.isbn13 }.isUnidentified)
  }

  @Test
  fun aSecondReaderCanShelveABookSomeoneElseJustShared() = runBlocking {
    repository.addToShelf(uid, janeEyre, inCatalogue = false)

    // A second reader who looked the book up before the first one shared it.
    signInAsNewReader()
    repository.addToShelf(uid, janeEyre.copy(title = "A Different Title", pageCount = 999), inCatalogue = false)

    assertEquals("the first reader's record stands", janeEyre, repository.findEdition(isbn))
    assertEquals("A Different Title", shelf().single { it.id == isbn.isbn13 }.title)
  }

  @Test
  fun aBookAlreadyInTheCatalogueIsOnlyShelved() = runBlocking {
    repository.addToShelf(uid, janeEyre, inCatalogue = true)

    assertNull("nothing is written to the catalogue", repository.findEdition(isbn))
    assertEquals(1, shelf().count { it.id == isbn.isbn13 })
  }

  // --- Contributing details -------------------------------------------------------------

  private val bare = BookDetails(isbn, title = "Jane Eyre", authors = listOf("Charlotte Brontë"))
  private val chapters = listOf(Chapter("One", 1), Chapter("Two", 15), Chapter("Three", 32))

  private fun edit(pageCount: Int?, chapters: List<Chapter> = emptyList(), title: String = "Jane Eyre") =
    BookEdit(title, "Charlotte Brontë", pageCount, chapters)

  /** Signs in as a new reader who has this book on their shelf. */
  private suspend fun newReaderWithBook(inCatalogue: Boolean = true): String {
    signInAsNewReader()
    repository.addToShelf(uid, bare, inCatalogue)
    return uid
  }

  @Test
  fun aReaderFillsInWhatTheCatalogueLacks() = runBlocking {
    repository.addToShelf(uid, bare, inCatalogue = false)

    val outcome = repository.saveDetails(uid, isbn.isbn13, edit(532, chapters))

    assertEquals(SaveOutcome.Shared, outcome)
    val shared = repository.findEdition(isbn)!!
    assertEquals(532, shared.pageCount)
    assertEquals(chapters, shared.chapters)
    val mine = repository.shelfBook(uid, isbn.isbn13)!!
    assertEquals(532, mine.pageCount)
    assertEquals(chapters, mine.chapters)
  }

  @Test
  fun aCorrectionAppliesToTheReaderAtOnceAndToEveryoneOnceASecondReaderAgrees() = runBlocking {
    repository.addToShelf(uid, bare.copy(pageCount = 271), inCatalogue = false)

    // A second reader corrects the page count. Their own copy changes; the shared record does not.
    newReaderWithBook()
    assertEquals(SaveOutcome.AwaitingAgreement, repository.saveDetails(uid, isbn.isbn13, edit(532)))
    assertEquals(532, repository.shelfBook(uid, isbn.isbn13)!!.pageCount)
    assertEquals(271, repository.findEdition(isbn)!!.pageCount)

    // A third reader enters the same value. Now the shared record changes.
    newReaderWithBook()
    assertEquals(SaveOutcome.Shared, repository.saveDetails(uid, isbn.isbn13, edit(532)))
    assertEquals(532, repository.findEdition(isbn)!!.pageCount)
  }

  @Test
  fun chapterCorrectionsNeedASecondReaderToo() = runBlocking {
    repository.addToShelf(uid, bare.copy(pageCount = 532, chapters = chapters), inCatalogue = false)
    val corrected = listOf(Chapter("Gateshead", 1), Chapter("Lowood", 16), Chapter("Thornfield", 33))

    newReaderWithBook()
    assertEquals(SaveOutcome.AwaitingAgreement, repository.saveDetails(uid, isbn.isbn13, edit(532, corrected)))
    assertEquals(chapters, repository.findEdition(isbn)!!.chapters)
    assertEquals(corrected, repository.shelfBook(uid, isbn.isbn13)!!.chapters)

    newReaderWithBook()
    val untitled = corrected.map { it.copy(title = "") }
    assertEquals(SaveOutcome.Shared, repository.saveDetails(uid, isbn.isbn13, edit(532, untitled)))
    assertEquals("start pages change; titles follow the reader who made the change", untitled, repository.findEdition(isbn)!!.chapters)
  }

  @Test
  fun chapterNamesCanBeAddedToChaptersThatHaveNone() = runBlocking {
    val untitled = chapters.map { it.copy(title = "") }
    repository.addToShelf(uid, bare.copy(pageCount = 532, chapters = untitled), inCatalogue = false)

    newReaderWithBook()
    assertEquals(SaveOutcome.Shared, repository.saveDetails(uid, isbn.isbn13, edit(532, chapters)))

    assertEquals(chapters, repository.findEdition(isbn)!!.chapters)
  }

  @Test
  fun namingAnUnidentifiedBookSharesIt() = runBlocking {
    repository.addToShelf(uid, BookDetails(isbn), inCatalogue = false)
    assertNull(repository.findEdition(isbn))
    assertEquals("", repository.shelfBook(uid, isbn.isbn13)!!.title)

    assertEquals(SaveOutcome.Shared, repository.saveDetails(uid, isbn.isbn13, edit(96, title = "Fantastic Mr. Fox")))

    val shared = repository.findEdition(isbn)!!
    assertEquals("Fantastic Mr. Fox", shared.title)
    assertEquals(96, shared.pageCount)
    assertEquals("Fantastic Mr. Fox", shelf().single { it.id == isbn.isbn13 }.title)
  }

  @Test
  fun clearingDetailsOnlyAffectsTheReadersOwnCopy() = runBlocking {
    repository.addToShelf(uid, bare.copy(pageCount = 532, chapters = chapters), inCatalogue = false)

    repository.saveDetails(uid, isbn.isbn13, edit(null))

    val mine = repository.shelfBook(uid, isbn.isbn13)!!
    assertNull(mine.pageCount)
    assertTrue(mine.chapters.isEmpty())
    assertEquals(532, repository.findEdition(isbn)!!.pageCount)
    assertEquals(chapters, repository.findEdition(isbn)!!.chapters)
  }

  private suspend fun shelf() = withTimeout(10_000) { repository.shelf(uid).first { books -> books.any { it.id == isbn.isbn13 } } }

  companion object {
    private var counter = (System.currentTimeMillis() % 1_000_000).toInt()

    @JvmStatic
    @BeforeClass
    fun useEmulators() {
      // The emulators run on the development machine; `adb reverse` forwards these device ports
      // to them. Going through 127.0.0.1 avoids Android 17's local-network permission, which an
      // address such as 10.0.2.2 would need.
      // Ignored if another test class in this run has already pointed Firebase at the emulators.
      runCatching { Firebase.firestore.useEmulator("127.0.0.1", 8080) }
      runCatching { Firebase.auth.useEmulator("127.0.0.1", 9099) }
    }

    /** A valid ISBN-13 built from a counter: 978 + nine digits + check digit. */
    private fun uniqueIsbn(): Isbn {
      val body = "978" + (counter++).toString().padStart(9, '0')
      val sum = body.mapIndexed { i, c -> c.digitToInt() * if (i % 2 == 0) 1 else 3 }.sum()
      return Isbn.parse(body + ((10 - sum % 10) % 10))!!
    }
  }
}
