package com.agilepixel.tsundoku.core.book

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * Reads Open Library's answer to
 * `https://openlibrary.org/api/books?bibkeys=ISBN:{isbn}&format=json&jscmd=data`.
 *
 * Returns null when Open Library does not know the book or the reply cannot be read. Page counts
 * are usually present; chapter page numbers rarely are, and are kept only when usable.
 */
object OpenLibraryParser {
  fun parse(isbn: Isbn, json: String): BookDetails? {
    val book = json.asJsonObject()?.values?.firstOrNull() as? JsonObject ?: return null
    val pageCount = book.int("number_of_pages")?.takeIf { it in PAGE_COUNT_RANGE }
    return BookDetails(
        isbn = isbn,
        title = listOfNotNull(book.string("title"), book.string("subtitle")).joinToString(": ").ifEmpty { null },
        authors = book.names("authors"),
        publisher = book.names("publishers").firstOrNull(),
        coverUrl = (book["cover"] as? JsonObject)?.let { it.string("large") ?: it.string("medium") }?.asHttps(),
        pageCount = pageCount,
        chapters = chapters(book["table_of_contents"] as? JsonArray, pageCount),
      )
      .takeUnless { it.isEmpty }
  }

  /** Keeps contents entries that have an ordinary page number, and only if together they make sense. */
  private fun chapters(contents: JsonArray?, pageCount: Int?): List<Chapter> {
    val chapters =
      contents.orEmpty().mapNotNull { entry ->
        val item = entry as? JsonObject ?: return@mapNotNull null
        val page = item.string("pagenum")?.toIntOrNull() ?: return@mapNotNull null
        val title = listOfNotNull(item.string("label"), item.string("title")).joinToString(" ")
        Chapter(title, page)
      }
    return chapters.takeIf { Chapters.problemWith(it, pageCount) == null }.orEmpty()
  }
}

/**
 * Reads Google Books' answer to `https://www.googleapis.com/books/v1/volumes?q=isbn:{isbn}`.
 * Google Books has no chapter data.
 */
object GoogleBooksParser {
  fun parse(isbn: Isbn, json: String): BookDetails? {
    val items = json.asJsonObject()?.get("items") as? JsonArray ?: return null
    val info = (items.firstOrNull() as? JsonObject)?.get("volumeInfo") as? JsonObject ?: return null
    return BookDetails(
        isbn = isbn,
        title = listOfNotNull(info.string("title"), info.string("subtitle")).joinToString(": ").ifEmpty { null },
        authors = (info["authors"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.text() },
        publisher = info.string("publisher"),
        coverUrl = (info["imageLinks"] as? JsonObject)?.string("thumbnail")?.asHttps(),
        pageCount = info.int("pageCount")?.takeIf { it in PAGE_COUNT_RANGE },
      )
      .takeUnless { it.isEmpty }
  }
}

private val lenientJson = Json { ignoreUnknownKeys = true }

private fun String.asJsonObject(): JsonObject? =
  try {
    lenientJson.parseToJsonElement(this) as? JsonObject
  } catch (e: Exception) {
    null
  }

private fun JsonPrimitive.text(): String? = content.trim().takeIf { isString && it.isNotEmpty() }

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.text()

private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

/** Reads `[{"name": "..."}]`. */
private fun JsonObject.names(key: String): List<String> =
  (this[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.string("name") }

private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

private fun String.asHttps(): String = if (startsWith("http://")) "https://" + removePrefix("http://") else this
