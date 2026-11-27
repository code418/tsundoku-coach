package com.agilepixel.tsundoku.core.book

/** One chapter: what it is called and the page it starts on. */
data class Chapter(val title: String, val startPage: Int)

/**
 * What is known about one edition of a book. Any part may be missing: lookups are often
 * incomplete, and the reader fills the gaps.
 */
data class BookDetails(
  val isbn: Isbn,
  val title: String? = null,
  val authors: List<String> = emptyList(),
  val publisher: String? = null,
  val coverUrl: String? = null,
  val pageCount: Int? = null,
  val chapters: List<Chapter> = emptyList(),
) {
  /** True when nothing at all is known beyond the ISBN. */
  val isEmpty: Boolean
    get() = title == null && authors.isEmpty() && publisher == null && coverUrl == null && pageCount == null && chapters.isEmpty()

  /** The pieces the app still needs, most important first. */
  fun missingFields(): List<BookField> = buildList {
    if (title == null) add(BookField.Title)
    if (authors.isEmpty()) add(BookField.Authors)
    if (pageCount == null) add(BookField.PageCount)
    if (chapters.isEmpty()) add(BookField.Chapters)
  }
}

enum class BookField {
  Title,
  Authors,
  PageCount,
  Chapters,
}

/**
 * Combines lookups for the same book into one record. [results] are in order of trust: for each
 * piece of information the first source that has it wins, so our own catalogue (which readers
 * have checked against the physical book) should come before outside databases.
 */
fun mergeLookups(isbn: Isbn, results: List<BookDetails?>): BookDetails {
  val found = results.filterNotNull()
  return BookDetails(
    isbn = isbn,
    title = found.firstNotNullOfOrNull { it.title.clean() },
    authors = found.firstOrNull { it.authors.any(String::isNotBlank) }?.authors?.mapNotNull { it.clean() }.orEmpty(),
    publisher = found.firstNotNullOfOrNull { it.publisher.clean() },
    coverUrl = found.firstNotNullOfOrNull { it.coverUrl.clean() },
    pageCount = found.firstNotNullOfOrNull { details -> details.pageCount?.takeIf { it in PAGE_COUNT_RANGE } },
    chapters = found.firstOrNull { it.chapters.isNotEmpty() }?.chapters.orEmpty(),
  )
}

/** The page counts the app accepts. Matches the limit in the Firestore security rules. */
val PAGE_COUNT_RANGE = 1..20000

private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
