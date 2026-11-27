package com.agilepixel.tsundoku.books

import android.content.Context
import com.agilepixel.tsundoku.auth.AuthOutcome
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.auth.SignedInUser
import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.Isbn
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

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
