package com.agilepixel.tsundoku.books

import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.GoogleBooksParser
import com.agilepixel.tsundoku.core.book.Isbn
import com.agilepixel.tsundoku.core.book.OpenLibraryParser
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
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
