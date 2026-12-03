package com.agilepixel.tsundoku.books

import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.Chapter
import com.agilepixel.tsundoku.core.book.Isbn
import com.agilepixel.tsundoku.core.book.SuggestedChapter
import java.time.LocalDate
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
  /** The last page the reader has read; 0 before they start. */
  val currentPage: Int = 0,
  val chapters: List<Chapter> = emptyList(),
  /** When the reader aims to finish, once they have started the book. */
  val finishBy: LocalDate? = null,
  val startedOn: LocalDate? = null,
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

/** Everything the reader can edit about one of their books. */
data class ShelfBookDetails(
  val id: String,
  /** Null for a book with no ISBN, which is kept private to the reader. */
  val isbn: Isbn?,
  /** Blank when the book has not been named yet. */
  val title: String,
  val authors: String,
  val pageCount: Int?,
  val chapters: List<Chapter>,
  val status: ShelfBook.Status = ShelfBook.Status.UpNext,
  /** The page the reader has reached in this book. */
  val currentPage: Int = 0,
)

/** The reader's edits to a book. */
data class BookEdit(
  val title: String,
  val authors: String,
  val pageCount: Int?,
  val chapters: List<Chapter>,
)

/** What happened to the reader's details beyond their own copy, which is always updated. */
enum class SaveOutcome {
  /** Saved for this reader only: the book has no ISBN, or there was nothing to share. */
  SavedForYou,

  /** The shared record now agrees with what the reader entered. */
  Shared,

  /**
   * The shared record holds something different. The reader's version applies to their own copy
   * now, and replaces the shared one once another reader enters the same.
   */
  AwaitingAgreement,
}

/** The library could not be reached or is refusing requests for now (for example a daily limit). */
class LibraryUnavailableException(cause: Throwable? = null) : Exception(cause)

/** A place a book can be looked up by ISBN. Returns null when it does not know the book. */
fun interface BookSource {
  /** @throws java.io.IOException when the source cannot be reached. */
  suspend fun find(isbn: Isbn): BookDetails?
}

/** Somewhere chapter names for a book can be found, to save the reader typing them. */
fun interface ChapterNameSource {
  /**
   * @return chapter names, with start pages only when they are for this exact edition. Empty when
   *   nothing useful is known.
   * @throws java.io.IOException when the source cannot be reached.
   */
  suspend fun suggest(isbn: Isbn): List<SuggestedChapter>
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
   * @param currentPage the page the reader has already reached, for a book they are partway through.
   * @throws LibraryUnavailableException when nothing could be saved.
   */
  suspend fun addToShelf(uid: String, book: BookDetails, inCatalogue: Boolean, currentPage: Int = 0)

  /** One book from the reader's shelf, for editing. Null if it is not there. */
  suspend fun shelfBook(uid: String, bookId: String): ShelfBookDetails?

  /**
   * Saves the reader's details for a book. Their own copy always takes the new values. For a
   * book with an ISBN the details are also offered to the shared catalogue: gaps are filled
   * straight away, and a different value replaces the shared one only when another reader has
   * entered the same.
   *
   * @throws LibraryUnavailableException when nothing could be saved.
   */
  suspend fun saveDetails(uid: String, bookId: String, edit: BookEdit): SaveOutcome

  /**
   * Stops reading a book for now. It goes back to "Up next" with the reader's place kept, and
   * loses its finish date until it is started again.
   *
   * @throws LibraryUnavailableException when nothing could be saved.
   */
  suspend fun setAside(uid: String, bookId: String)

  /**
   * Takes a book off the reader's shelf. Sessions already logged for it stay, since they are
   * reading the reader really did; anything they shared about the edition stays shared.
   *
   * @throws LibraryUnavailableException when nothing could be saved.
   */
  suspend fun removeFromShelf(uid: String, bookId: String)

  /** The reader's shelf, newest first, kept up to date. */
  fun shelf(uid: String): Flow<List<ShelfBook>>
}
