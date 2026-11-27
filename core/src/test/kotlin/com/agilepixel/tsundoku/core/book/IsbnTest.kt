package com.agilepixel.tsundoku.core.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IsbnTest {
  @Test
  fun `accepts a valid ISBN-13`() {
    assertEquals("9780140328721", Isbn.parse("9780140328721")?.isbn13)
  }

  @Test
  fun `ignores hyphens and spaces`() {
    assertEquals("9780140328721", Isbn.parse(" 978-0-14-032872-1 ")?.isbn13)
  }

  @Test
  fun `rejects an ISBN-13 with a wrong check digit`() {
    assertNull(Isbn.parse("9780140328722"))
  }

  @Test
  fun `converts a valid ISBN-10 to ISBN-13`() {
    assertEquals("9780140328721", Isbn.parse("0140328726")?.isbn13)
  }

  @Test
  fun `converts an ISBN-10 ending in X`() {
    assertEquals("9780804429573", Isbn.parse("080442957x")?.isbn13)
  }

  @Test
  fun `rejects an ISBN-10 with a wrong check digit`() {
    assertNull(Isbn.parse("0140328727"))
  }

  @Test
  fun `rejects a barcode that is not a book`() {
    // A valid EAN-13 for a non-book product: books always start 978 or 979.
    assertNull(Isbn.parse("4006381333931"))
  }

  @Test
  fun `rejects text that is not a number`() {
    assertNull(Isbn.parse("not a barcode"))
    assertNull(Isbn.parse(""))
    assertNull(Isbn.parse("97801403287"))
  }
}
