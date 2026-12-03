package com.agilepixel.tsundoku.ui.plan

import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.pace.Ability
import com.agilepixel.tsundoku.core.pace.Pacing
import com.agilepixel.tsundoku.core.pace.Progression
import com.agilepixel.tsundoku.core.pace.ReadingSession
import com.agilepixel.tsundoku.reading.ReaderProfile
import java.time.LocalDate
import kotlin.math.roundToInt

/** A book in the plan: being read, or waiting its turn. */
data class PlanBook(
  val id: String,
  val title: String,
  val reading: Boolean,
  /** When it should be finished at the reader's pace. Null when its length is not known. */
  val finishBy: LocalDate?,
)

data class PlanUiState(
  val loading: Boolean = true,
  /** The pace the reader aspires to, as days per book (7, 14 or 30), or null for no goal. */
  val goalDaysPerBook: Int? = null,
  /** How long a typical book takes them now, in days. Null until there is a log to go on. */
  val currentDaysPerBook: Int? = null,
  val goalReached: Boolean = false,
  val books: List<PlanBook> = emptyList(),
  val saveFailed: Boolean = false,
)

object PlanModel {
  val GOAL_CHOICES = listOf(7, 14, 30)

  /**
   * The books laid out in the order they will be read, each with a date. Books being read keep
   * their own dates; waiting books follow one after another at the reader's pace, with a small
   * step up from book to book while the reader is short of their goal.
   */
  fun build(today: LocalDate, shelf: List<ShelfBook>, sessions: List<ReadingSession>, reader: ReaderProfile): PlanUiState {
    val ability = Ability.profile(sessions, reader.longerDays)
    val days = reader.effectiveReadingDays
    val typicalBook = Progression.typicalBookPages(shelf.mapNotNull { it.pageCount })
    val current = Progression.currentDaysPerBook(ability, days, typicalBook)

    val reading =
      shelf
        .filter { it.status == ShelfBook.Status.Reading && it.pageCount != null && it.currentPage < it.pageCount }
        .map { PlanBook(it.id, it.title, reading = true, finishBy = it.finishBy ?: Pacing.suggestedFinishDate(today, it.pageCount!! - it.currentPage, days, ability)) }
        .sortedBy { it.finishBy }

    // Waiting books start the day after the last book before them is due to finish.
    var nextStart = reading.mapNotNull { it.finishBy }.maxOrNull()?.plusDays(1) ?: today
    val waiting = shelf.filter { it.status == ShelfBook.Status.UpNext }
    val known = waiting.filter { it.pageCount != null }.sortedBy { it.pageCount }
    val ramp = Progression.ramp(reader.goalDaysPerBook, current, known.size)
    val paced =
      known.zip(ramp) { book, pace ->
        // Paced at the reader's ability today: a later start is not a break in reading.
        val finish = Pacing.suggestedFinishDate(today, (book.pageCount!! - book.currentPage).coerceAtLeast(1), days, ability, pace, startingOn = nextStart)
        nextStart = finish.plusDays(1)
        PlanBook(book.id, book.title, reading = false, finishBy = finish)
      }
    val unpaced = waiting.filter { it.pageCount == null }.map { PlanBook(it.id, if (it.isUnidentified) "" else it.title, reading = false, finishBy = null) }

    return PlanUiState(
      loading = false,
      goalDaysPerBook = reader.goalDaysPerBook,
      currentDaysPerBook = current?.roundToInt()?.coerceAtLeast(1),
      goalReached = Progression.goalReached(reader.goalDaysPerBook, current),
      books = reading + paced + unpaced,
    )
  }
}
