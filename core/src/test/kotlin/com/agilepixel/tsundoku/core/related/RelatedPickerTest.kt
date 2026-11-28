package com.agilepixel.tsundoku.core.related

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RelatedPickerTest {
  private val wiki = RelatedLink(RelatedLink.Kind.Article, "Jane Eyre", "Wikipedia", "https://en.wikipedia.org/wiki/Jane_Eyre")
  private val author = RelatedLink(RelatedLink.Kind.Article, "Charlotte Brontë", "Wikipedia", "https://en.wikipedia.org/wiki/Charlotte_Bront%C3%AB")
  private val podcast = RelatedLink(RelatedLink.Kind.Podcast, "Jane Eyre", "In Our Time", "https://podcasts.apple.com/1")
  private val candidates = listOf(wiki, author, podcast)

  @Test
  fun `the prompt lists the candidates by number and never their links`() {
    val prompt = RelatedPicker.prompt("Jane Eyre", "Charlotte Brontë", candidates, "en-GB")

    assertTrue("1. " in prompt && "3. " in prompt)
    assertTrue("In Our Time" in prompt)
    assertFalse("https://" in prompt, "links stay in the app, so the reply cannot alter them")
    assertTrue("en-GB" in prompt)
  }

  @Test
  fun `picks come back in the order chosen with their descriptions`() {
    val picks = RelatedPicker.parse("""[{"n":3,"why":"A discussion of the novel's themes."},{"n":1,"why":"Background on the book."}]""", candidates)

    assertEquals(listOf(podcast, wiki), picks?.map { it.link })
    assertEquals("A discussion of the novel's themes.", picks?.first()?.description)
  }

  @Test
  fun `a reply wrapped in a code fence is still read`() {
    val picks = RelatedPicker.parse("```json\n[{\"n\":2,\"why\":\"About the author.\"}]\n```", candidates)
    assertEquals(listOf(author), picks?.map { it.link })
  }

  @Test
  fun `only numbers from the list are accepted, once each`() {
    val picks = RelatedPicker.parse("""[{"n":9,"why":"x"},{"n":0,"why":"x"},{"n":1,"why":"one"},{"n":1,"why":"again"},{"n":"2","why":"text number"}]""", candidates)
    assertEquals(listOf(wiki), picks?.map { it.link })
  }

  @Test
  fun `a description that carries a link or runs on is dropped or cut`() {
    val picks =
      RelatedPicker.parse(
        """[{"n":1,"why":"See https://example.com for more"},{"n":2,"why":"visit www.example.com"},{"n":3,"why":"${"long ".repeat(80)}"}]""",
        candidates,
      )!!

    assertNull(picks[0].description, "the app never shows a link the model wrote")
    assertNull(picks[1].description)
    assertTrue(picks[2].description!!.length <= RelatedPicker.MAX_DESCRIPTION)
  }

  @Test
  fun `a link invented in the reply is ignored`() {
    val picks = RelatedPicker.parse("""[{"n":1,"why":"ok","url":"https://evil.example"}]""", candidates)
    assertEquals("https://en.wikipedia.org/wiki/Jane_Eyre", picks?.single()?.link?.url)
  }

  @Test
  fun `no more than five are kept`() {
    val many = (1..9).map { RelatedLink(RelatedLink.Kind.Podcast, "Episode $it", "Show", "https://podcasts.apple.com/$it") }
    val reply = (1..9).joinToString(",", "[", "]") { """{"n":$it,"why":"w"}""" }
    assertEquals(5, RelatedPicker.parse(reply, many)?.size)
  }

  @Test
  fun `a reply that cannot be used gives nothing, so the plain list is shown instead`() {
    assertNull(RelatedPicker.parse("I think the best ones are the first two.", candidates))
    assertNull(RelatedPicker.parse("[]", candidates))
    assertNull(RelatedPicker.parse("""{"n":1}""", candidates))
    assertNull(RelatedPicker.parse("""[{"n":42,"why":"x"}]""", candidates))
  }

  @Test
  fun `each link has a stable id that fits the flag rules`() {
    val id = RelatedPicker.itemId(wiki.url)

    assertEquals(id, RelatedPicker.itemId(wiki.url))
    assertTrue(Regex("^[A-Za-z0-9-]{1,64}$").matches(id))
    assertFalse(id == RelatedPicker.itemId(podcast.url))
  }
}
