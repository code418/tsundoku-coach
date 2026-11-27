package com.agilepixel.tsundoku.core.book

/** A chapter with the pages it covers, worked out from where the next one starts. */
data class ChapterSpan(val title: String, val startPage: Int, val endPage: Int) {
  val pages: Int
    get() = endPage - startPage + 1
}

/** Why a list of chapters cannot be used. */
enum class ChapterProblem {
  /** More chapters than the app stores for one book. */
  TooMany,

  /** A start page below 1. */
  PageBelowOne,

  /** A chapter starts on or before the page the previous one starts on. */
  NotAscending,

  /** A chapter starts after the book's last page. */
  BeyondLastPage,
}

object Chapters {
  /** Matches the limit in the Firestore security rules. */
  const val MAX_CHAPTERS = 400
  private const val MAX_TITLE_LENGTH = 45

  /** Checks start pages are usable. Returns null when they are. [pageCount] may be unknown. */
  fun problemWith(chapters: List<Chapter>, pageCount: Int?): ChapterProblem? {
    if (chapters.size > MAX_CHAPTERS) return ChapterProblem.TooMany
    if (chapters.any { it.startPage < 1 }) return ChapterProblem.PageBelowOne
    if (chapters.zipWithNext().any { (a, b) -> b.startPage <= a.startPage }) return ChapterProblem.NotAscending
    if (pageCount != null && chapters.any { it.startPage > pageCount }) return ChapterProblem.BeyondLastPage
    return null
  }

  /**
   * The page range of each chapter. Each runs to the page before the next begins, and the last
   * runs to the end of the book. [chapters] must already have passed [problemWith].
   */
  fun spans(chapters: List<Chapter>, pageCount: Int): List<ChapterSpan> =
    chapters.mapIndexed { index, chapter ->
      val end = chapters.getOrNull(index + 1)?.let { it.startPage - 1 } ?: pageCount
      ChapterSpan(chapter.title, chapter.startPage, end)
    }

  // Stored form. Security rules cannot check a list item by item, so chapters are kept as two
  // strings the rules can validate whole: start pages as "1,15,32" and titles one per line.

  fun encodeStarts(chapters: List<Chapter>): String = chapters.joinToString(",") { it.startPage.toString() }

  fun encodeTitles(chapters: List<Chapter>): String = chapters.joinToString("\n") { it.title.asStoredTitle() }

  /** Rebuilds chapters from the stored strings. Returns an empty list if [starts] is malformed. */
  fun decode(starts: String?, titles: String?): List<Chapter> {
    if (starts.isNullOrBlank()) return emptyList()
    val pages = starts.split(",").map { it.toIntOrNull() ?: return emptyList() }
    val names = titles?.split("\n").orEmpty()
    return pages.mapIndexed { index, page -> Chapter(names.getOrNull(index).orEmpty(), page) }
  }

  /** One line, trimmed, and short enough that 400 of them fit the stored limit. */
  private fun String.asStoredTitle(): String = replace(Regex("\\s+"), " ").trim().take(MAX_TITLE_LENGTH)
}
