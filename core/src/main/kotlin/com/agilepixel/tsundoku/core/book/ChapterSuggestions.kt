package com.agilepixel.tsundoku.core.book

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One line of a contents list as Open Library records it. */
data class ContentsEntry(val label: String, val title: String, val pageNumber: String)

/** The contents list of one edition, with the languages Open Library records for it (e.g. "eng"). */
data class EditionContents(val languages: Set<String>, val entries: List<ContentsEntry>)

/** A chapter name offered to the reader. [startPage] is only set when it is for their own edition. */
data class SuggestedChapter(val title: String, val startPage: Int? = null)

/**
 * Turns Open Library contents lists into chapter names to offer a reader.
 *
 * Chapter names are the same across editions of a book, but page numbers are not, so names may be
 * borrowed from another edition and page numbers never are.
 */
object ChapterSuggestions {
  /** Fewer entries than this is more likely a list of parts or stories than of chapters. */
  private const val MIN_CHAPTERS = 3
  private const val MAX_TITLE_LENGTH = Chapters.MAX_TITLE_LENGTH

  /**
   * Chapter names from the reader's own edition, with start pages where they are plain numbers
   * that make sense together. Empty if the edition lists too little to be useful.
   */
  fun fromOwnEdition(contents: EditionContents): List<SuggestedChapter> {
    val kept = chaptersOf(contents)
    if (kept.size < MIN_CHAPTERS) return emptyList()
    val pages = kept.map { it.pageNumber.trim().toIntOrNull() }
    val pagesUsable = pages.all { it != null && it >= 1 } && pages.filterNotNull().zipWithNext().all { (a, b) -> b > a }
    return kept.mapIndexed { index, entry -> SuggestedChapter(nameOf(entry), pages[index].takeIf { pagesUsable }) }
  }

  /**
   * Chapter names borrowed from another edition of the same work. [languages] are tried in order,
   * and the first that has an edition listing its chapters wins; within a language the edition
   * with the most named chapters is used. Editions that record no language count for any language.
   * Start pages are never set.
   */
  fun fromOtherEditions(editions: List<EditionContents>, languages: List<String> = listOf(OpenLibraryLanguage.ENGLISH)): List<SuggestedChapter> =
    languages.distinct().firstNotNullOfOrNull { language -> bestIn(editions, language).takeIf { it.isNotEmpty() } }.orEmpty()

  private fun bestIn(editions: List<EditionContents>, language: String): List<SuggestedChapter> =
    editions
      .filter { it.languages.isEmpty() || language in it.languages }
      .map { edition -> chaptersOf(edition).map { SuggestedChapter(nameOf(it)) } }
      .filter { chapters -> chapters.size >= MIN_CHAPTERS && chapters.any { it.title.isNotEmpty() } }
      .maxByOrNull { chapters -> chapters.count { it.title.isNotEmpty() } }
      .orEmpty()

  // --- Deciding what is a chapter ---------------------------------------------------------

  /** Pages around the story that readers do not count as chapters. They can add any back by hand. */
  private val frontOrBackMatter =
    Regex(
      "^(foreword\\b.*|preface\\b.*|acknowledge?ments?\\b.*|(table of )?contents|list of .*|illustrations|maps|" +
        "note on .*|a note on .*|about the authors?|also by .*|copyright.*|dedication|epigraph|" +
        "(half[- ]?)?title( page)?|index|bibliography|select(ed)? bibliography|notes|endnotes|" +
        "references|glossary|further reading|sources|(\\w+ )?credits|permissions|maps? of .*|" +
        "appendix.*|appendices|chronology|timeline.*)$",
      RegexOption.IGNORE_CASE,
    )

  private const val PART_WORD = "(part|book|section|volume)"
  private const val PART_NUMBER = "([ivxlcdm]+|\\d+|one|two|three|four|five|six|seven|eight|nine|ten)"

  /** "Part One", "Book II", "Part 2: The Road": a heading that groups chapters, clearly marked as one. */
  private val markedPartHeading = Regex("^$PART_WORD\\s+$PART_NUMBER\\s*([.:\\-–—].*)?$", RegexOption.IGNORE_CASE)

  /** "Part One The Cognitive Revolution": could be a part heading, or a chapter that happens to start this way. */
  private val possiblePartHeading = Regex("^$PART_WORD\\s+$PART_NUMBER\\s+\\S.*$", RegexOption.IGNORE_CASE)

  private fun chaptersOf(contents: EditionContents): List<ContentsEntry> {
    val entries = withMisplacedPagesMoved(contents.entries)
    val othersHavePages = entries.any { it.pageNumber.isNotBlank() }
    return entries.filter { isChapter(it, othersHavePages) }
  }

  /**
   * Some records hold the chapter name in the label and the page number in the title, with the
   * page field empty (seen on Thinking, Fast and Slow: label "2. Attention and effort", title
   * "31"). Those are put back where they belong.
   */
  private fun withMisplacedPagesMoved(entries: List<ContentsEntry>): List<ContentsEntry> =
    entries.map { entry ->
      val label = entry.label.clean()
      val title = entry.title.clean()
      val misplaced = entry.pageNumber.isBlank() && title.matches(Regex("\\d{1,5}")) && label.isNotEmpty() && !numberOnly.matches(label)
      if (misplaced) ContentsEntry(label = "", title = label, pageNumber = title) else entry
    }

  private fun isChapter(entry: ContentsEntry, othersHavePages: Boolean): Boolean {
    val label = entry.label.clean()
    val title = entry.title.clean()
    val whole = listOf(label, title).filter { it.isNotEmpty() }.joinToString(" ")
    if (whole.isEmpty()) return false
    if (frontOrBackMatter.matches(whole) || frontOrBackMatter.matches(label)) return false
    if (markedPartHeading.matches(whole) || markedPartHeading.matches(label)) return false
    // An unmarked "Part One Something" is taken as a part heading only when it is the odd one out
    // with no page number in a list that otherwise has them.
    if (possiblePartHeading.matches(whole) && othersHavePages && entry.pageNumber.isBlank()) return false
    return true
  }

  // --- Tidying names -------------------------------------------------------------------------

  /** A real roman numeral up to 3999, not merely a word made of the same letters. */
  private const val ROMAN = "(?=[ivxlcdm])m{0,3}(cm|cd|d?c{0,3})(xc|xl|l?x{0,3})(ix|iv|v?i{0,3})"
  private const val NUMERAL = "(\\d+|$ROMAN)"

  /** A label that only numbers the chapter: "3", "IV", "Chapter 3", "Ch. 3". */
  private val numberOnly = Regex("^((chapter|ch\\.?)\\s*)?$NUMERAL[.:)]?$", RegexOption.IGNORE_CASE)

  /** A number written at the front of the name itself: "3 Name", "3. Name", "Chapter 3: Name". */
  private val leadingNumber = Regex("^((chapter|ch\\.?)\\s*$NUMERAL|\\d+)\\s*[.:)\\-–—]?\\s+", RegexOption.IGNORE_CASE)

  /** The chapter's name without its number, since the app numbers chapters itself. May be empty. */
  private fun nameOf(entry: ContentsEntry): String {
    val label = entry.label.clean()
    val title = entry.title.clean()
    val name =
      when {
        // A lone numeral in the title field ("IV") is a number; a lone word ("Mix") is a name.
        title.isEmpty() -> if (numberOnly.matches(label)) "" else label
        label.isEmpty() -> if (title.matches(Regex("^((chapter|ch\\.?)\\s*)?\\d+[.:)]?$", RegexOption.IGNORE_CASE))) "" else title
        numberOnly.matches(label) -> title
        else -> "$label $title"
      }
    return name.replaceFirst(leadingNumber, "").take(MAX_TITLE_LENGTH).trim()
  }

  private fun String.clean() = replace(Regex("\\s+"), " ").trim()
}

/** Reads the Open Library replies needed to suggest chapter names. */
object OpenLibraryContentsParser {
  /** What an edition record (`/isbn/{isbn}.json`) says about its work, languages and contents. */
  data class EditionRecord(val workKey: String?, val contents: EditionContents)

  fun parseEdition(json: String): EditionRecord? {
    val edition = json.asObject() ?: return null
    val workKey = ((edition["works"] as? JsonArray)?.firstOrNull() as? JsonObject)?.text("key")
    return EditionRecord(workKey?.takeIf { it.matches(Regex("^/works/OL\\d+W$")) }, contentsOf(edition))
  }

  /** The contents lists found in a work's editions (`/works/{id}/editions.json`). */
  fun parseEditions(json: String): List<EditionContents> =
    (json.asObject()?.get("entries") as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::contentsOf) }.filter { it.entries.isNotEmpty() }

  private fun contentsOf(edition: JsonObject): EditionContents =
    EditionContents(
      languages =
        (edition["languages"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.text("key")?.substringAfterLast('/') }.toSet(),
      entries =
        (edition["table_of_contents"] as? JsonArray).orEmpty().mapNotNull { item ->
          (item as? JsonObject)?.let { ContentsEntry(it.text("label").orEmpty(), it.text("title").orEmpty(), it.text("pagenum").orEmpty()) }
        },
    )

  private val json = Json { ignoreUnknownKeys = true }

  private fun String.asObject(): JsonObject? =
    try {
      json.parseToJsonElement(this) as? JsonObject
    } catch (e: Exception) {
      null
    }

  private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

  private fun JsonArray?.orEmpty() = this ?: emptyList()
}
