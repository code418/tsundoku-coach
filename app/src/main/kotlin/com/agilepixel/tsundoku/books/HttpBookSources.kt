package com.agilepixel.tsundoku.books

import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.ChapterSuggestions
import com.agilepixel.tsundoku.core.book.GoogleBooksParser
import com.agilepixel.tsundoku.core.book.Isbn
import com.agilepixel.tsundoku.core.book.OpenLibraryContentsParser
import com.agilepixel.tsundoku.core.book.OpenLibraryLanguage
import com.agilepixel.tsundoku.core.book.OpenLibraryParser
import com.agilepixel.tsundoku.core.book.SuggestedChapter
import com.agilepixel.tsundoku.core.related.RelatedLink
import com.agilepixel.tsundoku.core.related.RelatedParsers
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val USER_AGENT = "TsundokuCoach/1.0 (Android app)"
private const val TIMEOUT_MS = 8000

/** Fetches a small JSON document. Any failure to get a 200 reply is an [IOException]. */
private suspend fun fetch(url: String): String =
  withContext(Dispatchers.IO) {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
      connection.connectTimeout = TIMEOUT_MS
      connection.readTimeout = TIMEOUT_MS
      // Open Library asks apps to identify themselves.
      connection.setRequestProperty("User-Agent", USER_AGENT)
      connection.setRequestProperty("Accept", "application/json")
      if (connection.responseCode != HttpURLConnection.HTTP_OK) {
        throw IOException("HTTP ${connection.responseCode} from ${connection.url.host}")
      }
      connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
      connection.disconnect()
    }
  }

/** Open Library: free, no key. Good for titles, authors, covers and page counts. */
class OpenLibrarySource : BookSource {
  override suspend fun find(isbn: Isbn): BookDetails? =
    OpenLibraryParser.parse(isbn, fetch("https://openlibrary.org/api/books?bibkeys=ISBN:${isbn.isbn13}&format=json&jscmd=data"))
}

/**
 * Google Books: a fallback for books Open Library is missing. It needs an API key; without one
 * Google refuses most requests, so with no key this source simply reports that it knows nothing.
 */
class GoogleBooksSource(private val apiKey: String) : BookSource {
  override suspend fun find(isbn: Isbn): BookDetails? {
    if (apiKey.isBlank()) return null
    return GoogleBooksParser.parse(isbn, fetch("https://www.googleapis.com/books/v1/volumes?q=isbn:${isbn.isbn13}&key=$apiKey"))
  }
}

/**
 * Chapter names from Open Library. The reader's own edition is used when it lists its contents;
 * otherwise names are borrowed from another edition of the same work, since names are the same
 * across editions even though page numbers are not. Two requests at most, made only on request.
 */
class OpenLibraryChapterNames(
  /** The phone's current language as a three-letter code, read each time so a change is picked up. */
  private val deviceLanguage: () -> String? = { runCatching { Locale.getDefault().isO3Language }.getOrNull() },
) : ChapterNameSource {
  override suspend fun suggest(isbn: Isbn): List<SuggestedChapter> {
    val edition = OpenLibraryContentsParser.parseEdition(fetchOrNullIfMissing("https://openlibrary.org/isbn/${isbn.isbn13}.json") ?: return emptyList()) ?: return emptyList()
    ChapterSuggestions.fromOwnEdition(edition.contents).takeIf { it.isNotEmpty() }?.let { return it }

    val workKey = edition.workKey ?: return emptyList()
    val editions = OpenLibraryContentsParser.parseEditions(fetch("https://openlibrary.org$workKey/editions.json?limit=$MAX_EDITIONS"))
    // The language of the reader's copy when Open Library records it. Otherwise assume the
    // phone's language, then English, which is also what an English-language phone gives.
    val languages =
      edition.contents.languages.toList().ifEmpty {
        listOf(OpenLibraryLanguage.fromDeviceLanguage(deviceLanguage()), OpenLibraryLanguage.ENGLISH)
      }
    return ChapterSuggestions.fromOtherEditions(editions, languages)
  }

  /** Open Library answers 404 for an ISBN it does not have, which is "nothing known", not a failure. */
  private suspend fun fetchOrNullIfMissing(url: String): String? =
    try {
      fetch(url)
    } catch (e: IOException) {
      if (e.message?.startsWith("HTTP 404") == true) null else throw e
    }

  private companion object {
    /** Enough to cover almost every work without downloading thousands of records for the most reprinted. */
    const val MAX_EDITIONS = 300
  }
}

/** Finds podcasts and articles about a book the reader has finished. */
fun interface RelatedSource {
  /** Never throws: with nothing reachable it simply finds nothing. */
  suspend fun find(title: String, author: String?): List<RelatedLink>
}

/**
 * Related material from free sources that need no key: Apple's podcast search and Wikipedia.
 * Fetched when a reader finishes a book. Nothing is invented: every link is one a source returned.
 */
class FreeRelatedSource(private val deviceLanguage: () -> String = { Locale.getDefault().language }) : RelatedSource {
  override suspend fun find(title: String, author: String?): List<RelatedLink> {
    if (title.isBlank()) return emptyList()
    val query = URLEncoder.encode(listOfNotNull(title, author).joinToString(" "), "UTF-8")
    val podcasts = attempt { RelatedParsers.applePodcasts(fetch("https://itunes.apple.com/search?media=podcast&entity=podcastEpisode&limit=12&term=$query")) }
    // Wikipedia in the reader's language, which for most readers of this app today is English.
    val wiki = deviceLanguage().lowercase().takeIf { it.matches(Regex("[a-z]{2,3}")) } ?: "en"
    val articles = attempt { RelatedParsers.wikipedia(fetch("https://$wiki.wikipedia.org/w/api.php?action=opensearch&limit=4&format=json&search=${URLEncoder.encode(title, "UTF-8")}")) }
    val relevant = RelatedParsers.relevantTo(podcasts + articles, title, author)
    return relevant.filter { it.kind == RelatedLink.Kind.Article }.take(MAX_ARTICLES) + relevant.filter { it.kind == RelatedLink.Kind.Podcast }.take(MAX_PODCASTS)
  }

  private suspend fun attempt(block: suspend () -> List<RelatedLink>): List<RelatedLink> =
    try {
      block()
    } catch (e: IOException) {
      emptyList()
    }

  private companion object {
    const val MAX_ARTICLES = 2
    const val MAX_PODCASTS = 4
  }
}
