package com.agilepixel.tsundoku

import com.agilepixel.tsundoku.books.FirestoreLibraryRepository
import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.Chapter
import com.agilepixel.tsundoku.core.book.Isbn
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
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

  @Before
  fun signIn() = runBlocking {
    Firebase.auth.signOut()
    uid = Firebase.auth.signInAnonymously().await().user!!.uid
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
    Firebase.auth.signOut()
    uid = Firebase.auth.signInAnonymously().await().user!!.uid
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

  private suspend fun shelf() = withTimeout(10_000) { repository.shelf(uid).first { books -> books.any { it.id == isbn.isbn13 } } }

  companion object {
    private var counter = (System.currentTimeMillis() % 1_000_000).toInt()

    @JvmStatic
    @BeforeClass
    fun useEmulators() {
      // The emulators run on the development machine; `adb reverse` forwards these device ports
      // to them. Going through 127.0.0.1 avoids Android 17's local-network permission, which an
      // address such as 10.0.2.2 would need.
      Firebase.firestore.useEmulator("127.0.0.1", 8080)
      Firebase.auth.useEmulator("127.0.0.1", 9099)
    }

    /** A valid ISBN-13 built from a counter: 978 + nine digits + check digit. */
    private fun uniqueIsbn(): Isbn {
      val body = "978" + (counter++).toString().padStart(9, '0')
      val sum = body.mapIndexed { i, c -> c.digitToInt() * if (i % 2 == 0) 1 else 3 }.sum()
      return Isbn.parse(body + ((10 - sum % 10) % 10))!!
    }
  }
}
