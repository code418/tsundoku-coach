package com.agilepixel.tsundoku.core.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChapterSuggestionsTest {
  private fun entry(label: String = "", title: String = "", page: String = "") = ContentsEntry(label, title, page)

  private fun edition(vararg entries: ContentsEntry, languages: Set<String> = setOf("eng")) = EditionContents(languages, entries.toList())

  private fun names(chapters: List<SuggestedChapter>) = chapters.map { it.title }

  // Shapes below are taken from real Open Library records (27 November 2026).

  @Test
  fun `a numbering label is dropped and the name kept`() {
    val hobbit = edition(entry("I", "An Unexpected Party", "3"), entry("II", "Roast Mutton", "28"), entry("III", "A Short Rest", "44"))

    assertEquals(listOf("An Unexpected Party", "Roast Mutton", "A Short Rest"), names(ChapterSuggestions.fromOtherEditions(listOf(hobbit))))
  }

  @Test
  fun `a number written inside the name is dropped`() {
    val sapiens = edition(entry(title = "1 An Animal of No Significance"), entry(title = "2. The Tree of Knowledge"), entry(title = "Chapter 3: A Day in the Life"))

    assertEquals(listOf("An Animal of No Significance", "The Tree of Knowledge", "A Day in the Life"), names(ChapterSuggestions.fromOtherEditions(listOf(sapiens))))
  }

  @Test
  fun `a name that starts with a word that looks like a numeral is left alone`() {
    val book = edition(entry(title = "I Am Legend"), entry(title = "Mix and Match"), entry(title = "Vivid Dreams"))

    assertEquals(listOf("I Am Legend", "Mix and Match", "Vivid Dreams"), names(ChapterSuggestions.fromOtherEditions(listOf(book))))
  }

  @Test
  fun `forewords and other pages around the story are dropped`() {
    val book =
      edition(
        entry(label = "LIST OF ILLUSTRATIONS", page = "xi"),
        entry(label = "FOREWORD TO THE SECOND EDITION", page = "xvii"),
        entry(title = "Foreword"),
        entry(title = "Preface"),
        entry(title = "Acknowledgements"),
        entry(title = "Timeline of History", page = "viii"),
        entry(label = "PROLOGUE", title = "Concerning Hobbits", page = "1"),
        entry("I", "A Long-expected Party", "21"),
        entry("II", "The Shadow of the Past", "42"),
        entry(title = "Notes"),
        entry(title = "Index"),
        entry(title = "Appendix A: Annals of the Kings"),
        entry(title = "About the Author"),
      )

    assertEquals(listOf("PROLOGUE Concerning Hobbits", "A Long-expected Party", "The Shadow of the Past"), names(ChapterSuggestions.fromOtherEditions(listOf(book))))
  }

  @Test
  fun `a foreword with more words in its label is still dropped`() {
    // Seen as label "FOREWORD TO THE SECOND EDITION": the pattern must not need an exact word.
    val book = edition(entry(title = "Foreword by the Translator"), entry(title = "One"), entry(title = "Two"), entry(title = "Three"))

    assertEquals(listOf("One", "Two", "Three"), names(ChapterSuggestions.fromOtherEditions(listOf(book))))
  }

  @Test
  fun `introductions, prologues and epilogues are kept because they are read`() {
    val book = edition(entry(title = "Introduction: My Story"), entry(title = "Prologue"), entry(title = "The Start"), entry(title = "Epilogue"))

    assertEquals(4, ChapterSuggestions.fromOtherEditions(listOf(book)).size)
  }

  @Test
  fun `part headings are dropped`() {
    val book =
      edition(
        entry(title = "Part One The Cognitive Revolution"),
        entry(title = "1 An Animal of No Significance", page = "3"),
        entry(title = "2 The Tree of Knowledge", page = "20"),
        entry(label = "BOOK ONE"),
        entry(title = "Part II: The Agricultural Revolution"),
        entry(title = "3 History's Biggest Fraud", page = "77"),
      )

    assertEquals(listOf("An Animal of No Significance", "The Tree of Knowledge", "History's Biggest Fraud"), names(ChapterSuggestions.fromOtherEditions(listOf(book))))
  }

  @Test
  fun `a chapter called something like Partings is not mistaken for a part heading`() {
    val book = edition(entry(title = "Partings"), entry(title = "Bookends"), entry(title = "Section Eight Blues"), entry(title = "Indexing the World"))

    assertEquals(4, ChapterSuggestions.fromOtherEditions(listOf(book)).size)
  }

  @Test
  fun `the edition with the most named chapters wins`() {
    val thin = edition(entry(title = "pt. 1. The fellowship"), entry(title = "pt. 2. The two towers"), entry(title = "pt. 3. The return"))
    val full = edition(entry("I", "One"), entry("II", "Two"), entry("III", "Three"), entry("IV", "Four"))

    assertEquals(listOf("One", "Two", "Three", "Four"), names(ChapterSuggestions.fromOtherEditions(listOf(thin, full))))
  }

  @Test
  fun `translations are passed over for an edition in the reader's language`() {
    val greek = edition(entry(title = "Το αγόρι που σώθηκε"), entry(title = "Το τζάμι που εξαφανίστηκε"), entry(title = "Τα γράμματα"), entry(title = "Ο κλειδοκράτορας"), languages = setOf("gre"))
    val english = edition(entry(title = "The Boy Who Lived"), entry(title = "The Vanishing Glass"), entry(title = "The Letters from No One"))

    assertEquals("The Boy Who Lived", ChapterSuggestions.fromOtherEditions(listOf(greek, english)).first().title)
    assertEquals("Το αγόρι που σώθηκε", ChapterSuggestions.fromOtherEditions(listOf(greek, english), languages = listOf("gre")).first().title)
  }

  @Test
  fun `languages are tried in order, falling back when the first has nothing`() {
    val english = edition(entry(title = "The Boy Who Lived"), entry(title = "The Vanishing Glass"), entry(title = "The Letters from No One"))
    val french = edition(entry(title = "Le survivant"), entry(title = "Une vitre disparaît"), entry(title = "Les lettres de nulle part"), languages = setOf("fre"))

    assertEquals("Le survivant", ChapterSuggestions.fromOtherEditions(listOf(english, french), languages = listOf("fre", "eng")).first().title)
    assertEquals("The Boy Who Lived", ChapterSuggestions.fromOtherEditions(listOf(english), languages = listOf("fre", "eng")).first().title)
    assertTrue(ChapterSuggestions.fromOtherEditions(listOf(english), languages = listOf("fre")).isEmpty())
  }

  @Test
  fun `an edition with no recorded language is accepted`() {
    val unlabelled = edition(entry(title = "One"), entry(title = "Two"), entry(title = "Three"), languages = emptySet())

    assertEquals(3, ChapterSuggestions.fromOtherEditions(listOf(unlabelled)).size)
  }

  @Test
  fun `page numbers are never borrowed from another edition`() {
    val other = edition(entry("I", "One", "3"), entry("II", "Two", "28"), entry("III", "Three", "44"))

    assertTrue(ChapterSuggestions.fromOtherEditions(listOf(other)).all { it.startPage == null })
  }

  @Test
  fun `page numbers are kept from the reader's own edition`() {
    val own = edition(entry(title = "Foreword", page = "ix"), entry("I", "One", "3"), entry("II", "Two", "28"), entry("III", "Three", "44"))

    assertEquals(listOf(SuggestedChapter("One", 3), SuggestedChapter("Two", 28), SuggestedChapter("Three", 44)), ChapterSuggestions.fromOwnEdition(own))
  }

  @Test
  fun `own-edition pages are dropped when any is missing or out of order`() {
    val gap = edition(entry("I", "One", "3"), entry("II", "Two", ""), entry("III", "Three", "44"))
    val disorder = edition(entry("I", "One", "30"), entry("II", "Two", "3"), entry("III", "Three", "44"))

    assertTrue(ChapterSuggestions.fromOwnEdition(gap).all { it.startPage == null })
    assertTrue(ChapterSuggestions.fromOwnEdition(disorder).all { it.startPage == null })
    assertEquals(listOf("One", "Two", "Three"), names(ChapterSuggestions.fromOwnEdition(gap)))
  }

  @Test
  fun `too few entries are not offered`() {
    val parts = edition(entry(title = "The Fellowship"), entry(title = "The Two Towers"))

    assertTrue(ChapterSuggestions.fromOtherEditions(listOf(parts)).isEmpty())
    assertTrue(ChapterSuggestions.fromOwnEdition(parts).isEmpty())
    assertTrue(ChapterSuggestions.fromOtherEditions(emptyList()).isEmpty())
  }

  @Test
  fun `numbered chapters without names are not offered from another edition`() {
    val numbered = edition(entry(label = "1"), entry(label = "2"), entry(label = "Chapter 3"), entry(label = "IV"))

    assertTrue(ChapterSuggestions.fromOtherEditions(listOf(numbered)).isEmpty())
  }

  @Test
  fun `names are trimmed to the stored length`() {
    val long = edition(entry(title = "x".repeat(120)), entry(title = "Two"), entry(title = "Three"))

    assertEquals(80, ChapterSuggestions.fromOtherEditions(listOf(long)).first().title.length)
  }

  @Test
  fun `maps and image credits are dropped`() {
    val book = edition(entry(title = "One"), entry(title = "Two"), entry(title = "Three"), entry(title = "Map of Wilderland"), entry(title = "Image Credits"))

    assertEquals(listOf("One", "Two", "Three"), names(ChapterSuggestions.fromOtherEditions(listOf(book))))
  }

  @Test
  fun `a page number recorded in the title field is treated as the page`() {
    // Real shape from Thinking, Fast and Slow: the name is in the label and the page in the title.
    val own =
      edition(
        entry(label = "Introduction", title = "3"),
        entry(label = "Part I. Two systems"),
        entry(label = "1. The characters of the story", title = "19"),
        entry(label = "2. Attention and effort", title = "31"),
        entry(label = "Notes", title = "449"),
        entry(label = "Index", title = "485"),
      )

    assertEquals(
      listOf(SuggestedChapter("Introduction", 3), SuggestedChapter("The characters of the story", 19), SuggestedChapter("Attention and effort", 31)),
      ChapterSuggestions.fromOwnEdition(own),
    )
  }

  @Test
  fun `a chapter that is numbered and named with a number is left alone`() {
    val book = edition(entry("1", "1984"), entry("2", "2001"), entry("3", "Fahrenheit"))

    assertEquals(listOf("1984", "2001", "Fahrenheit"), names(ChapterSuggestions.fromOtherEditions(listOf(book))))
  }

  @Test
  fun `reads an edition record`() {
    val json =
      """{"title": "Sapiens", "works": [{"key": "/works/OL17075811W"}], "languages": [{"key": "/languages/eng"}],
         "table_of_contents": [{"level": 0, "label": "", "title": "1 An Animal of No Significance", "pagenum": "3", "type": {"key": "/type/toc_item"}}]}"""

    val record = OpenLibraryContentsParser.parseEdition(json)!!

    assertEquals("/works/OL17075811W", record.workKey)
    assertEquals(setOf("eng"), record.contents.languages)
    assertEquals(listOf(ContentsEntry("", "1 An Animal of No Significance", "3")), record.contents.entries)
  }

  @Test
  fun `an edition record with no work or a strange work key gives no key`() {
    assertNull(OpenLibraryContentsParser.parseEdition("""{"title": "T"}""")!!.workKey)
    assertNull(OpenLibraryContentsParser.parseEdition("""{"works": [{"key": "/works/../../evil"}]}""")!!.workKey)
    assertNull(OpenLibraryContentsParser.parseEdition("not json"))
  }

  @Test
  fun `reads the editions of a work, keeping only those with contents`() {
    val json =
      """{"links": {}, "size": 3, "entries": [
        {"title": "A", "languages": [{"key": "/languages/gre"}], "table_of_contents": [{"title": "Ένα", "pagenum": "11"}]},
        {"title": "B"},
        {"title": "C", "table_of_contents": [{"label": "I", "title": "One", "pagenum": ""}, "Just a string"]}
      ]}"""

    val editions = OpenLibraryContentsParser.parseEditions(json)

    assertEquals(2, editions.size)
    assertEquals(setOf("gre"), editions[0].languages)
    assertEquals(listOf(ContentsEntry("I", "One", "")), editions[1].entries)
    assertTrue(OpenLibraryContentsParser.parseEditions("oops").isEmpty())
  }
}
