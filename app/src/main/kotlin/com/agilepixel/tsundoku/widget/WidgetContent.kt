package com.agilepixel.tsundoku.widget

import com.agilepixel.tsundoku.ui.today.TodayUiState
import java.time.LocalDate

/**
 * What the Today screen last worked out, kept on the phone so a home screen widget can show it
 * without asking the network. [day] says which day it was worked out for.
 */
data class WidgetSnapshot(
  val day: LocalDate,
  /** Blank when no book is being read. */
  val bookTitle: String,
  val toPage: Int,
  val pagesToRead: Int,
  val currentPage: Int,
  val pageCount: Int,
  val finishesBook: Boolean,
  val isReading: Boolean,
  /** True when the book has been read today, so [toPage] is where the next session stops. */
  val nextSession: Boolean = false,
) {
  companion object {
    /** The first book being read is the one the widgets show, as it is first on the Today screen. */
    fun from(day: LocalDate, state: TodayUiState): WidgetSnapshot {
      val book = state.reading.firstOrNull() ?: return WidgetSnapshot(day, "", 0, 0, 0, 0, finishesBook = false, isReading = false)
      return WidgetSnapshot(
        day,
        book.title,
        book.target.toPage,
        book.target.pages,
        book.currentPage,
        book.pageCount,
        book.target.finishesBook,
        isReading = true,
        nextSession = book.pagesReadToday > 0,
      )
    }
  }
}

/** What a widget shows. Like the rest of the app it says what is next and never what was not done. */
sealed interface WidgetContent {
  /** Today's stopping point. */
  data class Target(
    val bookTitle: String,
    val toPage: Int,
    val pagesToRead: Int,
    val currentPage: Int,
    val pageCount: Int,
    val finishesBook: Boolean,
    /** The book has been read today; this is the next session's stopping point. */
    val nextSession: Boolean = false,
  ) : WidgetContent {
    /** How far through the book the reader is, from 0 to 1. */
    val progress: Float
      get() = if (pageCount <= 0) 0f else (currentPage.toFloat() / pageCount).coerceIn(0f, 1f)
  }

  /**
   * A book is being read, but the target on hand was worked out on an earlier day and may have
   * changed. Better to invite the reader in than to show a page number that could be wrong.
   */
  data class OpenForToday(val bookTitle: String) : WidgetContent

  /** Nothing is being read at the moment. */
  data object NothingBeingRead : WidgetContent

  /** The app has not been opened and signed in to on this phone yet. */
  data object NotSetUp : WidgetContent

  companion object {
    fun of(snapshot: WidgetSnapshot?, today: LocalDate): WidgetContent =
      when {
        snapshot == null -> NotSetUp
        !snapshot.isReading -> NothingBeingRead
        snapshot.day != today -> OpenForToday(snapshot.bookTitle)
        else -> Target(snapshot.bookTitle, snapshot.toPage, snapshot.pagesToRead, snapshot.currentPage, snapshot.pageCount, snapshot.finishesBook, snapshot.nextSession)
      }
  }
}
