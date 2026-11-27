package com.agilepixel.tsundoku.ui.finished

import com.agilepixel.tsundoku.books.FakeAuth
import com.agilepixel.tsundoku.books.FakeLibrary
import com.agilepixel.tsundoku.books.FakeReading
import com.agilepixel.tsundoku.books.RelatedSource
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.pace.ReadingSession
import com.agilepixel.tsundoku.core.related.RelatedLink
import com.agilepixel.tsundoku.core.related.ReviewService
import com.agilepixel.tsundoku.reading.ReviewPreferences
import com.agilepixel.tsundoku.reading.Today
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FinishedViewModelTest {
  private val today = LocalDate.of(2026, 11, 27)
  private val isbn = "9780141441146"
  private val library =
    FakeLibrary().apply {
      shelfBooks.value =
        listOf(
          ShelfBook(isbn, "Jane Eyre", "Charlotte Brontë", null, ShelfBook.Status.Finished, 300, false, 300, emptyList(), null, today.minusDays(13)),
          ShelfBook("9780140328721", "Fantastic Mr. Fox", "Roald Dahl", null, ShelfBook.Status.UpNext, 96, false),
          ShelfBook("9780261103573", "The Fellowship of the Ring", "J. R. R. Tolkien", null, ShelfBook.Status.UpNext, 340, true),
          ShelfBook("9790000000001", "9790000000001", "", null, ShelfBook.Status.UpNext, null, false),
        )
    }
  // Thirty pages on each of ten days.
  private val reading = FakeReading(sessions = (1L..10L).map { ReadingSession(isbn, today.minusDays(it), 0, 30) })
  private val prefs =
    object : ReviewPreferences {
      override val enabled = MutableStateFlow(setOf(ReviewService.Goodreads, ReviewService.StoryGraph))

      override fun setEnabled(service: ReviewService, enabled: Boolean) = Unit
    }
  private val podcast = RelatedLink(RelatedLink.Kind.Podcast, "On Jane Eyre", "Bookish", "https://podcasts.apple.com/1")
  private var askedFor: Pair<String, String?>? = null
  private val related = RelatedSource { title, author -> askedFor = title to author; listOf(podcast) }

  private fun opened(id: String = isbn) = FinishedViewModel(FakeAuth(), library, reading, related, prefs, Today { today }).apply { load(id) }

  @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `marks what was achieved`() = runTest {
    val s = opened().state.value

    assertEquals("Jane Eyre", s.title)
    assertEquals(300, s.pages)
    assertEquals(14, s.daysTaken)
    assertEquals(10, s.readingDays)
    assertFalse(s.loading)
  }

  @Test
  fun `offers only the review sites the reader uses, linked by ISBN`() = runTest {
    val links = opened().state.value.reviewLinks

    assertEquals(listOf(ReviewService.Goodreads, ReviewService.StoryGraph), links.map { it.first })
    assertTrue(links.all { isbn in it.second })
  }

  @Test
  fun `suggests a next read a little longer than the one just finished, with a date`() = runTest {
    val next = opened().state.value.nextReads

    assertEquals("The Fellowship of the Ring", next.first().title)
    assertTrue(next.first().suggestedFinish!!.isAfter(today))
    assertEquals("a book of unknown length is offered last, with no date", null, next.last().suggestedFinish)
    assertEquals(3, next.size)
  }

  @Test
  fun `looks for related podcasts and articles by title and author`() = runTest {
    val s = opened().state.value

    assertEquals("Jane Eyre" to "Charlotte Brontë", askedFor)
    assertEquals(listOf(podcast), s.related)
    assertFalse(s.findingRelated)
  }

  @Test
  fun `a book with no ISBN has no review links`() = runTest {
    library.shelfBooks.value = listOf(ShelfBook("my-notebook", "My Notebook", "", null, ShelfBook.Status.Finished, 80, false, 80))
    assertTrue(opened("my-notebook").state.value.reviewLinks.isEmpty())
  }
}
