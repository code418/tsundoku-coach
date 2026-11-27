package com.agilepixel.tsundoku.books

import com.agilepixel.tsundoku.core.book.BookDetails
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BookFinderTest {
  private val library = FakeLibrary()

  @Test
  fun `a complete catalogue entry needs no outside lookups`() = runTest {
    library.editions[JANE_EYRE] = janeEyre()
    val openLibrary = FakeSource()

    val found = BookFinder(library, listOf(openLibrary)).find(JANE_EYRE)

    assertEquals("Jane Eyre", found.details.title)
    assertTrue(found.inCatalogue)
    assertEquals(0, openLibrary.calls)
  }

  @Test
  fun `a book new to the catalogue is looked up outside`() = runTest {
    val openLibrary = FakeSource(mapOf(JANE_EYRE to janeEyre()))
    val google = FakeSource()

    val found = BookFinder(library, listOf(openLibrary, google)).find(JANE_EYRE)

    assertEquals(532, found.details.pageCount)
    assertFalse(found.inCatalogue)
    assertEquals("the second source is not needed once the essentials are known", 0, google.calls)
  }

  @Test
  fun `gaps in the catalogue are filled from outside without replacing what it has`() = runTest {
    library.editions[JANE_EYRE] = janeEyre(pageCount = null)
    val openLibrary = FakeSource(mapOf(JANE_EYRE to BookDetails(JANE_EYRE, title = "JANE EYRE; ED.", pageCount = 271)))

    val found = BookFinder(library, listOf(openLibrary)).find(JANE_EYRE)

    assertEquals("Jane Eyre", found.details.title)
    assertEquals(271, found.details.pageCount)
    assertTrue(found.inCatalogue)
  }

  @Test
  fun `the second source is asked when the first is missing something`() = runTest {
    val openLibrary = FakeSource(mapOf(JANE_EYRE to janeEyre(pageCount = null)))
    val google = FakeSource(mapOf(JANE_EYRE to BookDetails(JANE_EYRE, pageCount = 578)))

    val found = BookFinder(library, listOf(openLibrary, google)).find(JANE_EYRE)

    assertEquals(578, found.details.pageCount)
  }

  @Test
  fun `a book nobody knows comes back empty, not as an error`() = runTest {
    val found = BookFinder(library, listOf(FakeSource(), FakeSource())).find(JANE_EYRE)

    assertTrue(found.details.isEmpty)
    assertFalse(found.inCatalogue)
  }

  @Test
  fun `one unreachable source does not stop the others`() = runTest {
    val openLibrary = FakeSource(unreachable = true)
    val google = FakeSource(mapOf(JANE_EYRE to janeEyre()))

    assertEquals("Jane Eyre", BookFinder(library, listOf(openLibrary, google)).find(JANE_EYRE).details.title)
  }

  @Test
  fun `the catalogue being unavailable does not stop an outside lookup`() = runTest {
    library.unavailable = true
    val openLibrary = FakeSource(mapOf(JANE_EYRE to janeEyre()))

    val found = BookFinder(library, listOf(openLibrary)).find(JANE_EYRE)

    assertEquals("Jane Eyre", found.details.title)
    assertFalse(found.inCatalogue)
  }

  @Test
  fun `when nothing at all can be reached the lookup says so instead of guessing not found`() = runTest {
    library.unavailable = true
    try {
      BookFinder(library, listOf(FakeSource(unreachable = true))).find(JANE_EYRE)
      fail("expected LookupOfflineException")
    } catch (e: LookupOfflineException) {
      // expected
    }
  }
}
