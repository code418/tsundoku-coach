package com.agilepixel.tsundoku.core.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LookupParsersTest {
  private val isbn = Isbn.parse("9780141441146")!!

  // Trimmed from a real Open Library reply (27 November 2026).
  private val openLibraryReply =
    """
    {"ISBN:9780141441146": {
      "url": "https://openlibrary.org/books/OL1M/Jane_Eyre",
      "title": "Jane Eyre",
      "authors": [{"url": "http://openlibrary.org/authors/OL113362A", "name": "Charlotte Brontë"}],
      "number_of_pages": 532,
      "publishers": [{"name": "Penguin Books"}],
      "publish_date": "2006",
      "cover": {"small": "http://covers.openlibrary.org/b/id/1-S.jpg", "medium": "http://covers.openlibrary.org/b/id/1-M.jpg", "large": "http://covers.openlibrary.org/b/id/1-L.jpg"}
    }}
    """

  @Test
  fun `reads the basics from Open Library`() {
    val book = OpenLibraryParser.parse(isbn, openLibraryReply)!!

    assertEquals("Jane Eyre", book.title)
    assertEquals(listOf("Charlotte Brontë"), book.authors)
    assertEquals("Penguin Books", book.publisher)
    assertEquals(532, book.pageCount)
    assertEquals("https://covers.openlibrary.org/b/id/1-L.jpg", book.coverUrl)
    assertEquals(emptyList(), book.chapters)
  }

  @Test
  fun `an empty Open Library reply means the book is not known`() {
    assertNull(OpenLibraryParser.parse(isbn, "{}"))
  }

  @Test
  fun `a reply that is not JSON is treated as not known`() {
    assertNull(OpenLibraryParser.parse(isbn, "<html>Service unavailable</html>"))
    assertNull(OpenLibraryParser.parse(isbn, ""))
    assertNull(GoogleBooksParser.parse(isbn, "oops"))
  }

  @Test
  fun `keeps Open Library contents entries that have ordinary page numbers`() {
    val reply =
      """
      {"ISBN:9780141441146": {"title": "T", "number_of_pages": 300, "table_of_contents": [
        {"level": 1, "label": "FOREWORD", "title": "", "pagenum": "xi"},
        {"level": 1, "label": "PROLOGUE", "title": "Concerning Hobbits", "pagenum": "1"},
        {"level": 1, "label": "BOOK ONE", "title": "", "pagenum": ""},
        {"level": 2, "label": "I", "title": "A Long-expected Party", "pagenum": "21"}
      ]}}
      """

    val chapters = OpenLibraryParser.parse(isbn, reply)!!.chapters

    assertEquals(listOf(Chapter("PROLOGUE Concerning Hobbits", 1), Chapter("I A Long-expected Party", 21)), chapters)
  }

  @Test
  fun `drops Open Library contents whose page numbers make no sense together`() {
    val reply =
      """
      {"ISBN:9780141441146": {"title": "T", "number_of_pages": 300, "table_of_contents": [
        {"title": "One", "pagenum": "50"},
        {"title": "Two", "pagenum": "20"}
      ]}}
      """

    val book = OpenLibraryParser.parse(isbn, reply)!!

    assertEquals(emptyList(), book.chapters)
    assertEquals(300, book.pageCount)
  }

  @Test
  fun `ignores an impossible Open Library page count`() {
    assertNull(OpenLibraryParser.parse(isbn, """{"ISBN:1": {"title": "T", "number_of_pages": 0}}""")!!.pageCount)
  }

  @Test
  fun `reads the basics from Google Books`() {
    val reply =
      """
      {"kind": "books#volumes", "totalItems": 1, "items": [{"volumeInfo": {
        "title": "Jane Eyre", "subtitle": "An Autobiography", "authors": ["Charlotte Brontë"],
        "publisher": "Penguin UK", "pageCount": 578,
        "imageLinks": {"thumbnail": "http://books.google.com/books/content?id=x&img=1"}
      }}]}
      """

    val book = GoogleBooksParser.parse(isbn, reply)!!

    assertEquals("Jane Eyre: An Autobiography", book.title)
    assertEquals(listOf("Charlotte Brontë"), book.authors)
    assertEquals("Penguin UK", book.publisher)
    assertEquals(578, book.pageCount)
    assertEquals("https://books.google.com/books/content?id=x&img=1", book.coverUrl)
  }

  @Test
  fun `Google Books with no match or an error is treated as not known`() {
    assertNull(GoogleBooksParser.parse(isbn, """{"kind": "books#volumes", "totalItems": 0}"""))
    assertNull(GoogleBooksParser.parse(isbn, """{"error": {"code": 429, "message": "Quota exceeded"}}"""))
  }
}
