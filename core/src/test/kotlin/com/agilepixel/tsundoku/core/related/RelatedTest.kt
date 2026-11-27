package com.agilepixel.tsundoku.core.related

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RelatedTest {
  // Trimmed from a real reply (27 November 2026).
  private val apple =
    """{"resultCount": 3, "results": [
      {"trackName": "The Fellowship of the Ring – Part 1", "collectionName": "Shelved By Genre", "trackViewUrl": "https://podcasts.apple.com/us/podcast/the-fellowship/id1?i=2"},
      {"trackName": "No link here", "collectionName": "X"},
      {"trackName": "Elsewhere", "collectionName": "Y", "trackViewUrl": "https://evil.example/podcast"}
    ]}"""

  @Test
  fun `reads podcast episodes and keeps only links to Apple Podcasts`() {
    val links = RelatedParsers.applePodcasts(apple)

    assertEquals(1, links.size)
    assertEquals(RelatedLink(RelatedLink.Kind.Podcast, "The Fellowship of the Ring – Part 1", "Shelved By Genre", "https://podcasts.apple.com/us/podcast/the-fellowship/id1?i=2"), links.single())
  }

  @Test
  fun `reads Wikipedia matches and keeps only links to Wikipedia`() {
    val reply =
      """["jane eyre", ["Jane Eyre", "Jane Eyre (1943 film)", "Odd"], ["", "", ""],
         ["https://en.wikipedia.org/wiki/Jane_Eyre", "https://en.wikipedia.org/wiki/Jane_Eyre_(1943_film)", "https://example.com/wiki/Odd"]]"""

    val links = RelatedParsers.wikipedia(reply)

    assertEquals(listOf("Jane Eyre", "Jane Eyre (1943 film)"), links.map { it.title })
    assertTrue(links.all { it.kind == RelatedLink.Kind.Article && it.source == "Wikipedia" })
  }

  @Test
  fun `replies that make no sense give nothing`() {
    assertTrue(RelatedParsers.applePodcasts("oops").isEmpty())
    assertTrue(RelatedParsers.applePodcasts("{}").isEmpty())
    assertTrue(RelatedParsers.wikipedia("{}").isEmpty())
    assertTrue(RelatedParsers.wikipedia("""["q"]""").isEmpty())
  }

  @Test
  fun `only material that names the book or its author is kept`() {
    val links =
      listOf(
        RelatedLink(RelatedLink.Kind.Podcast, "Why The Hobbit still feels like magic", "A", "https://podcasts.apple.com/1"),
        RelatedLink(RelatedLink.Kind.Podcast, "Tolkien and the Great War", "B", "https://podcasts.apple.com/2"),
        RelatedLink(RelatedLink.Kind.Podcast, "Ten gardening tips", "C", "https://podcasts.apple.com/3"),
        RelatedLink(RelatedLink.Kind.Podcast, "Why The Hobbit still feels like magic", "A", "https://podcasts.apple.com/1"),
      )

    val kept = RelatedParsers.relevantTo(links, "The Hobbit: or There and Back Again", "J. R. R. Tolkien")

    assertEquals(listOf("https://podcasts.apple.com/1", "https://podcasts.apple.com/2"), kept.map { it.url })
  }

  @Test
  fun `review links are built from the ISBN`() {
    assertEquals("https://www.goodreads.com/book/isbn/9780141441146", ReviewService.Goodreads.urlFor("9780141441146"))
    assertTrue(ReviewService.entries.all { it.urlFor("9780141441146").startsWith("https://") && "9780141441146" in it.urlFor("9780141441146") })
  }
}
