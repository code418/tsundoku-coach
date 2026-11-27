package com.agilepixel.tsundoku.core.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChaptersTest {
  private val three = listOf(Chapter("One", 1), Chapter("Two", 15), Chapter("Three", 32))

  @Test
  fun `ascending chapters within the book are fine`() {
    assertNull(Chapters.problemWith(three, pageCount = 60))
    assertNull(Chapters.problemWith(three, pageCount = null))
    assertNull(Chapters.problemWith(emptyList(), pageCount = 60))
  }

  @Test
  fun `a chapter must start after the one before`() {
    assertEquals(ChapterProblem.NotAscending, Chapters.problemWith(listOf(Chapter("A", 10), Chapter("B", 10)), 60))
    assertEquals(ChapterProblem.NotAscending, Chapters.problemWith(listOf(Chapter("A", 10), Chapter("B", 4)), 60))
  }

  @Test
  fun `a chapter cannot start before page one or after the last page`() {
    assertEquals(ChapterProblem.PageBelowOne, Chapters.problemWith(listOf(Chapter("A", 0)), 60))
    assertEquals(ChapterProblem.BeyondLastPage, Chapters.problemWith(listOf(Chapter("A", 61)), 60))
    assertNull(Chapters.problemWith(listOf(Chapter("A", 60)), 60))
  }

  @Test
  fun `there is a limit on the number of chapters`() {
    val many = (1..401).map { Chapter("", it) }
    assertEquals(ChapterProblem.TooMany, Chapters.problemWith(many, null))
    assertNull(Chapters.problemWith(many.take(400), null))
  }

  @Test
  fun `each chapter runs to the page before the next and the last runs to the end`() {
    val spans = Chapters.spans(three, pageCount = 60)

    assertEquals(listOf(1 to 14, 15 to 31, 32 to 60), spans.map { it.startPage to it.endPage })
    assertEquals(listOf(14, 17, 29), spans.map { it.pages })
    assertEquals(60, spans.sumOf { it.pages })
  }

  @Test
  fun `pages before the first chapter belong to no chapter`() {
    val spans = Chapters.spans(listOf(Chapter("One", 9), Chapter("Two", 20)), pageCount = 30)
    assertEquals(listOf(9 to 19, 20 to 30), spans.map { it.startPage to it.endPage })
  }

  @Test
  fun `chapters survive being stored and read back`() {
    val starts = Chapters.encodeStarts(three)
    val titles = Chapters.encodeTitles(three)

    assertEquals("1,15,32", starts)
    assertEquals("One\nTwo\nThree", titles)
    assertEquals(three, Chapters.decode(starts, titles))
  }

  @Test
  fun `the stored start pages match the pattern the security rules accept`() {
    val rulesPattern = Regex("^[0-9]{1,5}(,[0-9]{1,5})*$")
    assertTrue(rulesPattern.matches(Chapters.encodeStarts(three)))
    assertTrue(rulesPattern.matches(Chapters.encodeStarts(listOf(Chapter("", 20000)))))
  }

  @Test
  fun `titles are stored on one line each and kept short`() {
    val messy = listOf(Chapter("  The\nLong\tWay   Home ", 1), Chapter("x".repeat(200), 5))
    val lines = Chapters.encodeTitles(messy).split("\n")

    assertEquals(2, lines.size)
    assertEquals("The Long Way Home", lines[0])
    assertEquals(80, lines[1].length)
  }

  @Test
  fun `the most chapters with the longest titles fit the stored limit`() {
    val worst = (1..400).map { Chapter("x".repeat(500), it) }
    assertTrue(Chapters.encodeTitles(worst).length <= 20000)
    assertTrue(Chapters.encodeStarts((1..400).map { Chapter("", 19000 + it) }).length <= 2400)
  }

  @Test
  fun `a book with very many chapters has its names cut shorter so they still fit`() {
    val many = (1..400).map { Chapter("x".repeat(500), it) }
    val lines = Chapters.encodeTitles(many).split("\n")

    assertEquals(400, lines.size)
    assertEquals(49, lines.first().length)
  }

  @Test
  fun `chapters without titles read back with empty titles`() {
    assertEquals(listOf(Chapter("", 1), Chapter("", 15)), Chapters.decode("1,15", null))
    assertEquals(listOf(Chapter("One", 1), Chapter("", 15)), Chapters.decode("1,15", "One"))
  }

  @Test
  fun `nothing stored or something malformed reads back as no chapters`() {
    assertEquals(emptyList(), Chapters.decode(null, null))
    assertEquals(emptyList(), Chapters.decode("", "One"))
    assertEquals(emptyList(), Chapters.decode("1,x,3", null))
  }
}
