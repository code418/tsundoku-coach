package com.agilepixel.tsundoku.books

import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.Isbn
import kotlinx.coroutines.flow.Flow

/** A book on the reader's own shelf. */
data class ShelfBook(
  val id: String,
  val title: String,
  val authors: String,
  val coverUrl: String?,
  val status: Status,
  val pageCount: Int?,
  val hasChapters: Boolean,
) {
  enum class Status {
    UpNext,
    Reading,
    Finished,
  }

  /** True when the lookup could not name the book, so the shelf holds only its ISBN. */
  val isUnidentified: Boolean
    get() = title == id
}

/** The library could not be reached or is refusing requests for now (for example a daily limit). */
class LibraryUnavailableException(cause: Throwable? = null) : Exception(cause)

/** A place a book can be looked up by ISBN. Returns null when it does not know the book. */
fun interface BookSource {
  /** @throws java.io.IOException when the source cannot be reached. */
  suspend fun find(isbn: Isbn): BookDetails?
}

/** The shared catalogue and the reader's shelf, both kept in Firestore. */
interface LibraryRepository {
  /**
   * Looks the edition up in the shared catalogue. Returns null when it is not there.
   *
   * @throws LibraryUnavailableException when the catalogue cannot be asked right now.
   */
  suspend fun findEdition(isbn: Isbn): BookDetails?

  /**
   * Puts the book on the reader's "Up next" shelf. If the catalogue does not have this edition
   * yet and the lookup found out what it is, the edition is shared for future readers too.
   *
   * @throws LibraryUnavailableException when nothing could be saved.
   */
  suspend fun addToShelf(uid: String, book: BookDetails, inCatalogue: Boolean)

  /** The reader's shelf, newest first, kept up to date. */
  fun shelf(uid: String): Flow<List<ShelfBook>>
}
