package com.agilepixel.tsundoku.ui.today

import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.book.Chapters
import com.agilepixel.tsundoku.core.pace.Ability
import com.agilepixel.tsundoku.core.pace.AbilityProfile
import com.agilepixel.tsundoku.core.pace.BookProgress
import com.agilepixel.tsundoku.core.pace.Pacing
import com.agilepixel.tsundoku.core.pace.ReadingSchedule
import com.agilepixel.tsundoku.core.pace.ReadingSession
import com.agilepixel.tsundoku.core.pace.SessionTarget
import com.agilepixel.tsundoku.reading.ReaderProfile
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/** A book being read, with today's stopping point. */
data class TodayBook(
  val id: String,
  val title: String,
  val authors: String,
  val coverUrl: String?,
  val pageCount: Int,
  val currentPage: Int,
  val target: SessionTarget,
  val finishBy: LocalDate,
  /** The chapter the reader is in (1-based) and how many there are, when chapters are known. */
  val currentChapter: Int? = null,
  val chapterCount: Int? = null,
  /** Pages of this book read today. When above 0, [target] is for the next session, not today's. */
  val pagesReadToday: Int = 0,
)

/** One day of the current week: what was read, and what is planned for days still to come. */
data class WeekDay(val day: DayOfWeek, val pagesRead: Int, val pagesPlanned: Int, val isToday: Boolean)

data class TodayUiState(
  val loading: Boolean = true,
  val reading: List<TodayBook> = emptyList(),
  /** Books waiting that can be started straight away (their length is known), best first. */
  val readyToStart: List<ShelfBook> = emptyList(),
  /** True when the shelf has no books at all yet. */
  val shelfIsEmpty: Boolean = true,
  val week: List<WeekDay> = emptyList(),
  val pagesThisWeek: Int = 0,
  /** Pages on a typical reading day now, and when the reader began; shown only when it has grown. */
  val typicalPagesNow: Int? = null,
  val typicalPagesAtStart: Int? = null,
)

/** A finish date that pacing has moved, to be saved quietly. */
data class MovedFinishDate(val bookId: String, val finishBy: LocalDate)

object TodayModel {
  /** Days of reading needed before saying anything about improvement. */
  private const val DAYS_BEFORE_COMPARING = 8
  private const val EARLY_DAYS = 5

  /**
   * Everything the Today screen shows, worked out from scratch from where the reader is now.
   * Because nothing is carried over from yesterday, there is no such thing here as a missed
   * session: a gap just means today's numbers are computed from a later date.
   */
  fun build(today: LocalDate, shelf: List<ShelfBook>, sessions: List<ReadingSession>, reader: ReaderProfile): Pair<TodayUiState, List<MovedFinishDate>> {
    val ability = Ability.profile(sessions, reader.longerDays)
    val readingDays = reader.effectiveReadingDays
    val moved = mutableListOf<MovedFinishDate>()
    val readToday = sessions.filter { it.day == today }.groupBy { it.bookId }.mapValues { (_, s) -> s.sumOf { it.pages } }

    val reading =
      shelf
        .filter { it.status == ShelfBook.Status.Reading && it.pageCount != null && it.currentPage < it.pageCount }
        .mapNotNull { book ->
          val pagesReadToday = readToday[book.id] ?: 0
          val from = planFrom(today, pagesReadToday)
          val progress = BookProgress(book.pageCount!!, book.currentPage, book.chapters)
          val asked = ReadingSchedule(book.finishBy ?: Pacing.suggestedFinishDate(from, progress.pagesLeft, readingDays, ability), readingDays)
          val finishBy = Pacing.adjustedFinishDate(from, progress, asked, ability)
          if (finishBy != book.finishBy) moved += MovedFinishDate(book.id, finishBy)
          val target = Pacing.target(from, progress, asked.copy(finishBy = finishBy), ability) ?: return@mapNotNull null
          val spans = if (book.chapters.isNotEmpty() && Chapters.problemWith(book.chapters, book.pageCount) == null) Chapters.spans(book.chapters, book.pageCount) else emptyList()
          TodayBook(
            id = book.id,
            title = book.title,
            authors = book.authors,
            coverUrl = book.coverUrl,
            pageCount = book.pageCount,
            currentPage = book.currentPage,
            target = target,
            finishBy = finishBy,
            currentChapter = spans.indexOfFirst { book.currentPage + 1 in it.startPage..it.endPage }.takeIf { it >= 0 }?.plus(1),
            chapterCount = spans.size.takeIf { it > 0 },
            pagesReadToday = pagesReadToday,
          )
        }

    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val readByDay = sessions.filter { !it.day.isBefore(monday) && !it.day.isAfter(monday.plusDays(6)) }.groupBy { it.day }.mapValues { (_, s) -> s.sumOf { it.pages } }
    // What is still planned this week, across every book being read.
    val plannedByDay = mutableMapOf<LocalDate, Int>()
    reading.forEach { book ->
      val progress = BookProgress(book.pageCount, book.currentPage)
      Pacing.plannedPages(planFrom(today, book.pagesReadToday), progress, ReadingSchedule(book.finishBy, readingDays), ability).forEach { (day, pages) ->
        plannedByDay.merge(day, pages, Int::plus)
      }
    }
    // Today's bar shows the targets the reader actually sees, chapter snapping included.
    val notYetReadToday = reading.filter { it.pagesReadToday == 0 }
    if (today.dayOfWeek in readingDays && notYetReadToday.isNotEmpty()) plannedByDay[today] = notYetReadToday.sumOf { it.target.pages }
    val week =
      (0L..6L).map { offset ->
        val day = monday.plusDays(offset)
        val read = readByDay[day] ?: 0
        // Past days show only what happened. Today's plan disappears once something has been read.
        val planned = if (day.isBefore(today) || (day == today && read > 0)) 0 else plannedByDay[day] ?: 0
        WeekDay(day.dayOfWeek, read, planned, isToday = day == today)
      }

    val earliest = sessions.filter { it.pages > 0 }.groupBy { it.day }.entries.sortedBy { it.key }.take(EARLY_DAYS).flatMap { it.value }
    val showGrowth = ability.readingDays >= DAYS_BEFORE_COMPARING
    val now = ability.typicalPages?.roundToInt()
    val atStart = Ability.profile(earliest).typicalPages?.roundToInt()

    val state =
      TodayUiState(
        loading = false,
        reading = reading,
        readyToStart = shelf.filter { it.status == ShelfBook.Status.UpNext && it.pageCount != null }.sortedBy { it.pageCount },
        shelfIsEmpty = shelf.isEmpty(),
        week = week,
        pagesThisWeek = readByDay.values.sum(),
        typicalPagesNow = now.takeIf { showGrowth && atStart != null && now != null && now > atStart },
        typicalPagesAtStart = atStart.takeIf { showGrowth && now != null && atStart != null && now > atStart },
      )
    return state to moved
  }

  /**
   * The day a book's plan starts from. Once it has been read today, today's reading is done: the
   * plan starts tomorrow, so the target shown tonight is the next session's, the same one tomorrow
   * morning shows, rather than more reading asked of today.
   */
  private fun planFrom(today: LocalDate, pagesReadToday: Int): LocalDate = if (pagesReadToday > 0) today.plusDays(1) else today
}
