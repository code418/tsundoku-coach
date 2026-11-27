package com.agilepixel.tsundoku.core.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BookDetailsTest {
  private val isbn = Isbn.parse("9780141441146")!!

  @Test
  fun `the first source that has a piece of information wins`() {
    val catalogue = BookDetails(isbn, title = "Jane Eyre", pageCount = 532)
    val openLibrary = BookDetails(isbn, title = "JANE EYRE; ED. BY STEVIE DAVIES.", authors = listOf("Charlotte Brontë"), pageCount = 271)

    val merged = mergeLookups(isbn, listOf(catalogue, openLibrary))

    assertEquals("Jane Eyre", merged.title)
    assertEquals(532, merged.pageCount)
    assertEquals(listOf("Charlotte Brontë"), merged.authors)
  }

  @Test
  fun `gaps in a trusted source are filled from later ones`() {
    val catalogue = BookDetails(isbn, title = "Jane Eyre")
    val google = BookDetails(isbn, publisher = "Penguin", coverUrl = "https://books.google.com/x", pageCount = 532)

    val merged = mergeLookups(isbn, listOf(catalogue, null, google))

    assertEquals("Penguin", merged.publisher)
    assertEquals("https://books.google.com/x", merged.coverUrl)
    assertEquals(532, merged.pageCount)
  }

  @Test
  fun `blank values do not count as information`() {
    val first = BookDetails(isbn, title = "  ", authors = listOf(""), publisher = "")
    val second = BookDetails(isbn, title = " Jane Eyre ", authors = listOf(" Charlotte Brontë "))

    val merged = mergeLookups(isbn, listOf(first, second))

    assertEquals("Jane Eyre", merged.title)
    assertEquals(listOf("Charlotte Brontë"), merged.authors)
    assertEquals(null, merged.publisher)
  }

  @Test
  fun `chapters come whole from one source`() {
    val first = BookDetails(isbn, chapters = listOf(Chapter("One", 1), Chapter("Two", 15)))
    val second = BookDetails(isbn, chapters = listOf(Chapter("I", 3)))

    assertEquals(first.chapters, mergeLookups(isbn, listOf(first, second)).chapters)
  }

  @Test
  fun `an impossible page count is ignored`() {
    val merged = mergeLookups(isbn, listOf(BookDetails(isbn, pageCount = 0), BookDetails(isbn, pageCount = 532)))
    assertEquals(532, merged.pageCount)
  }

  @Test
  fun `nothing found leaves only the ISBN`() {
    val merged = mergeLookups(isbn, listOf(null, null))
    assertTrue(merged.isEmpty)
    assertEquals(listOf(BookField.Title, BookField.Authors, BookField.PageCount, BookField.Chapters), merged.missingFields())
  }

  @Test
  fun `missing fields lists only the gaps`() {
    val book = BookDetails(isbn, title = "Jane Eyre", authors = listOf("Charlotte Brontë"), pageCount = 532)
    assertEquals(listOf(BookField.Chapters), book.missingFields())
  }
}
