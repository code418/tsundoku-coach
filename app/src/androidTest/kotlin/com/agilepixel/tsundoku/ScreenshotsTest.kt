package com.agilepixel.tsundoku

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import com.agilepixel.tsundoku.books.FoundBook
import com.agilepixel.tsundoku.books.SaveOutcome
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.Isbn
import com.agilepixel.tsundoku.ui.addbook.AddBookPhase
import com.agilepixel.tsundoku.ui.addbook.AddBookScreen
import com.agilepixel.tsundoku.ui.addbook.AddBookUiState
import com.agilepixel.tsundoku.ui.editbook.ChapterRow
import com.agilepixel.tsundoku.ui.editbook.EditBookScreen
import com.agilepixel.tsundoku.ui.editbook.EditBookUiState
import com.agilepixel.tsundoku.ui.editbook.EditProblem
import com.agilepixel.tsundoku.ui.editbook.SuggestionState
import com.agilepixel.tsundoku.ui.finished.FinishedScreen
import com.agilepixel.tsundoku.ui.finished.previewFinishedAiState
import com.agilepixel.tsundoku.ui.finished.previewFinishedState
import com.agilepixel.tsundoku.ui.log.ReadingLogScreen
import com.agilepixel.tsundoku.ui.log.previewLogState
import com.agilepixel.tsundoku.ui.plan.PlanScreen
import com.agilepixel.tsundoku.ui.plan.previewPlanState
import com.agilepixel.tsundoku.ui.session.SessionScreen
import com.agilepixel.tsundoku.ui.session.previewLogging
import com.agilepixel.tsundoku.ui.session.previewSummary
import com.agilepixel.tsundoku.ui.session.previewTiming
import com.agilepixel.tsundoku.ui.shelf.ShelfScreen
import com.agilepixel.tsundoku.ui.startbook.StartBookScreen
import com.agilepixel.tsundoku.ui.startbook.previewStartState
import com.agilepixel.tsundoku.ui.today.TodayScreen
import com.agilepixel.tsundoku.ui.today.previewIdleState
import com.agilepixel.tsundoku.ui.today.previewReadTodayState
import com.agilepixel.tsundoku.ui.today.previewToday
import com.agilepixel.tsundoku.ui.today.previewTodayState
import com.agilepixel.tsundoku.ui.theme.TsundokuTheme
import java.io.File
import org.junit.Rule
import org.junit.Test

/**
 * Renders screens on a real device with sample data and saves a picture of each, in light and
 * dark. After a run they are in `app/build/outputs/connected_android_test_additional_output/`. A way to look at screens that sit behind sign-in.
 */
class ScreenshotsTest {
  @get:Rule val compose = createComposeRule()

  private val isbn = Isbn.parse("9780141441146")!!
  private val books =
    listOf(
      ShelfBook("9780141441146", "Jane Eyre", "Charlotte Brontë", null, ShelfBook.Status.Reading, 532, true),
      ShelfBook("9780140328721", "Fantastic Mr. Fox", "Roald Dahl", null, ShelfBook.Status.UpNext, 96, false),
      ShelfBook("9780261103573", "The Fellowship of the Ring", "J. R. R. Tolkien", null, ShelfBook.Status.UpNext, null, false),
      ShelfBook("9790000000001", "9790000000001", "", null, ShelfBook.Status.UpNext, null, false),
    )
  private val found =
    AddBookPhase.Found(
      FoundBook(BookDetails(isbn, title = "Jane Eyre", authors = listOf("Charlotte Brontë"), pageCount = 532), inCatalogue = false),
      alreadyOnShelf = false,
    )

  @Test fun shelf() = capture("shelf") { ShelfScreen(books = books, onAddBook = {}, onOpenBook = {}, onStartBook = {}) }

  @Test fun emptyShelf() = capture("shelf_empty") { ShelfScreen(books = emptyList(), onAddBook = {}, onOpenBook = {}, onStartBook = {}) }

  @Test fun addBookFound() = capture("add_found") { AddBook(AddBookUiState(phase = found, added = listOf("Fantastic Mr. Fox"))) }

  @Test fun addBookReady() = capture("add_ready") { AddBook(AddBookUiState(typedIsbn = "12345", phase = AddBookPhase.NotAnIsbn)) }

  @Test
  fun addBookUnknown() =
    capture("add_unknown") {
      AddBook(AddBookUiState(phase = AddBookPhase.Found(FoundBook(BookDetails(isbn), inCatalogue = false), alreadyOnShelf = false)))
    }

  @Test fun addBookOffline() = capture("add_offline") { AddBook(AddBookUiState(phase = AddBookPhase.Offline(isbn))) }

  private val editing =
    EditBookUiState(
      loading = false,
      isbn = "9780141441146",
      title = "Jane Eyre",
      authors = "Charlotte Brontë",
      pageCount = "532",
      chapters = listOf(ChapterRow(0, "1", "Gateshead"), ChapterRow(1, "15", ""), ChapterRow(2, "", "")),
    )

  @Test fun editBook() = capture("edit") { EditBook(editing) }

  @Test fun editBookNoChapters() = capture("edit_no_chapters") { EditBook(editing.copy(chapters = emptyList())) }

  @Test
  fun editBookSuggested() =
    capture("edit_suggested") {
      EditBook(
        editing.copy(
          title = "The Hobbit",
          authors = "J. R. R. Tolkien",
          pageCount = "310",
          chapters = listOf(ChapterRow(0, "", "An Unexpected Party"), ChapterRow(1, "", "Roast Mutton"), ChapterRow(2, "", "A Short Rest")),
          suggestion = SuggestionState.Filled(3, withPages = false),
        )
      )
    }

  @Test fun editBookProblem() = capture("edit_problem") { EditBook(editing.copy(problem = EditProblem.ChaptersOutOfOrder)) }

  @Test fun editBookSavedWaiting() = capture("edit_saved_waiting") { EditBook(editing.copy(outcome = SaveOutcome.AwaitingAgreement)) }

  @Composable
  private fun EditBook(state: EditBookUiState) {
    EditBookScreen(state, {}, {}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
  }

  @Test fun today() = capture("today") { TodayScreen(previewTodayState, previewToday, {}, {}, {}, {}, {}, {}, {}, {}) }

  @Test fun todayReadToday() = capture("today_read_today") { TodayScreen(previewReadTodayState, previewToday, {}, {}, {}, {}, {}, {}, {}, {}) }

  @Test fun todayIdle() = capture("today_idle") { TodayScreen(previewIdleState, previewToday, {}, {}, {}, {}, {}, {}, {}, {}) }

  @Test fun startBook() = capture("start") { StartBookScreen(previewStartState, {}, {}, {}, {}, {}, {}, {}, {}) }

  @Test fun sessionTiming() = capture("session_timing") { SessionScreen(previewTiming, {}, {}, {}, {}, {}, {}, {}, {}) }

  @Test fun sessionLogging() = capture("session_logging") { SessionScreen(previewLogging, {}, {}, {}, {}, {}, {}, {}, {}) }

  @Test fun sessionSummary() = capture("session_summary") { SessionScreen(previewSummary, {}, {}, {}, {}, {}, {}, {}, {}) }

  @Test fun todayRightToLeft() = capture("rtl_today") { RightToLeft { TodayScreen(previewTodayState, previewToday, {}, {}, {}, {}, {}, {}, {}, {}) } }

  @Test fun readingLog() = capture("log") { ReadingLogScreen(previewLogState, {}, {}) }

  @Test fun plan() = capture("plan") { PlanScreen(previewPlanState, {}, {}) }

  @Test fun finished() = capture("finished") { FinishedScreen(previewFinishedState, {}, {}, { _, _ -> }, {}) }

  @Test fun finishedWithAiPicks() = capture("finished_ai") { FinishedScreen(previewFinishedAiState, {}, {}, { _, _ -> }, {}) }

  // Right-to-left, as in Arabic or Hebrew: the layout must mirror without anything overlapping.

  @Test fun shelfRightToLeft() = capture("rtl_shelf") { RightToLeft { ShelfScreen(books = books, onAddBook = {}, onOpenBook = {}, onStartBook = {}) } }

  @Test fun addBookRightToLeft() = capture("rtl_add_found") { RightToLeft { AddBook(AddBookUiState(phase = found, added = listOf("Fantastic Mr. Fox"))) } }

  @Test fun editBookRightToLeft() = capture("rtl_edit") { RightToLeft { EditBook(editing) } }

  @Composable
  private fun RightToLeft(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
  }

  @Composable
  private fun AddBook(state: AddBookUiState) {
    AddBookScreen(
      state = state,
      onBack = {},
      onTypedIsbnChange = {},
      onSubmitTypedIsbn = {},
      onStartPageChange = {},
      onAddToShelf = {},
      onDismiss = {},
      onRetryLookup = {},
      camera = { modifier -> Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)) },
    )
  }

  /** Shows [content] in light then dark, saving `<name>_light.png` and `<name>_dark.png`. */
  private fun capture(name: String, content: @Composable () -> Unit) {
    val darkState = androidx.compose.runtime.mutableStateOf(false)
    compose.setContent { TsundokuTheme(darkTheme = darkState.value) { content() } }
    for (isDark in listOf(false, true)) {
      darkState.value = isDark
      compose.waitForIdle()
      // The build tool collects files from this folder into app/build/outputs after the run.
      val folder =
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let(::File)
          ?: InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir("screenshots")!!
      folder.mkdirs()
      File(folder, "${name}_${if (isDark) "dark" else "light"}.png").outputStream().use {
        compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
      }
    }
  }
}
