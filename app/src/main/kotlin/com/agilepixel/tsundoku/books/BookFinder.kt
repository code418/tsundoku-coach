package com.agilepixel.tsundoku.books

import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.Isbn
import com.agilepixel.tsundoku.core.book.mergeLookups
import java.io.IOException
import javax.inject.Inject
import javax.inject.Named

/** What a lookup produced. */
data class FoundBook(
  val details: BookDetails,
  /** Whether the shared catalogue already has this edition. */
  val inCatalogue: Boolean,
)

/** Nothing could be reached at all, so "not found" would be a guess. */
class LookupOfflineException : Exception()

/**
 * Identifies a book from its ISBN. Asks our own catalogue first, then the outside book databases
 * in order, stopping as soon as the essentials (title, author, page count) are known so that no
 * request is made that is not needed.
 */
class BookFinder
@Inject
constructor(
  private val library: LibraryRepository,
  @param:Named("external") private val externalSources: List<@JvmSuppressWildcards BookSource>,
) {
  /**
   * @return what is known; its details are empty when no source knows the book.
   * @throws LookupOfflineException when neither the catalogue nor any book database answered.
   */
  suspend fun find(isbn: Isbn): FoundBook {
    var anySourceAnswered = false

    val fromCatalogue =
      try {
        library.findEdition(isbn).also { anySourceAnswered = true }
      } catch (e: LibraryUnavailableException) {
        null
      }

    val results = mutableListOf(fromCatalogue)
    for (source in externalSources) {
      if (mergeLookups(isbn, results).hasEssentials()) break
      try {
        results += source.find(isbn)
        anySourceAnswered = true
      } catch (e: IOException) {
        // Try the next source.
      }
    }

    if (!anySourceAnswered) throw LookupOfflineException()
    return FoundBook(mergeLookups(isbn, results), inCatalogue = fromCatalogue != null)
  }

  private fun BookDetails.hasEssentials() = title != null && authors.isNotEmpty() && pageCount != null
}
