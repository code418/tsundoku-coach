package com.agilepixel.tsundoku.core.pace

import com.agilepixel.tsundoku.core.book.Chapter
import com.agilepixel.tsundoku.core.book.Chapters
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Where the reader is in a book. [currentPage] is the last page they have read (0 before starting). */
data class BookProgress(val pageCount: Int, val currentPage: Int, val chapters: List<Chapter> = emptyList()) {
  val pagesLeft: Int
    get() = (pageCount - currentPage).coerceAtLeast(0)

  val isFinished: Boolean
    get() = currentPage >= pageCount
}

/** When the reader wants the book finished, and which days of the week they read. */
data class ReadingSchedule(val finishBy: LocalDate, val readingDays: Set<DayOfWeek>)

/** "This session, read up to page [toPage]." */
data class SessionTarget(
  val fromPage: Int,
  val toPage: Int,
  /** Set when [toPage] is the last page of a chapter: its position (1-based) and name. */
  val chapterNumber: Int? = null,
  val chapterTitle: String? = null,
  /** Roughly how long it will take, when the reader's speed is known. */
  val estimatedMinutes: Int? = null,
  /** True when [toPage] is the end of the book. */
  val finishesBook: Boolean = false,
) {
  val pages: Int
    get() = toPage - fromPage
}

/**
 * Turns a finish date into a kind, concrete stopping point for each session.
 *
 * The pages left are shared across the reading days that remain, in proportion to how much each
 * weekday tends to carry, and the stopping point is nudged to a chapter break when one is close.
 * Nothing here knows about "missed" sessions: every calculation starts from where the reader is
 * today, so a gap simply means the remaining pages are shared out again.
 */
object Pacing {
  /** How far, as a share of the session, the stopping point may move to land on a chapter break. */
  const val SNAP_TOLERANCE = 0.2

  /** The finish date moves when a session would need more than this many times what the reader manages. */
  const val STRETCH_LIMIT = 1.5

  private const val MAX_DAYS_AHEAD = 365L * 5

  /** The reading days from [today] to the finish date, both included. */
  fun sessionDays(today: LocalDate, schedule: ReadingSchedule): List<LocalDate> {
    if (schedule.finishBy.isBefore(today)) return emptyList()
    return generateSequence(today) { it.plusDays(1) }
      .takeWhile { !it.isAfter(schedule.finishBy) }
      .filter { it.dayOfWeek in schedule.readingDays }
      .toList()
  }

  /**
   * Pages planned for each remaining reading day, today first. Used to draw the week ahead; the
   * first entry is the basis of today's target before chapter snapping.
   */
  fun plannedPages(today: LocalDate, book: BookProgress, schedule: ReadingSchedule, profile: AbilityProfile): List<Pair<LocalDate, Int>> {
    val days = sessionDays(today, schedule)
    if (days.isEmpty() || book.isFinished) return emptyList()
    val weights = days.map { profile.factorFor(it.dayOfWeek) }
    val total = weights.sum()
    var left = book.pagesLeft
    return days.mapIndexed { index, day ->
      val share = if (index == days.lastIndex) left else ceil(book.pagesLeft * weights[index] / total).toInt().coerceIn(0, left)
      left -= share
      day to share
    }
  }

  /**
   * Today's target. Reading on a day that is not one of the reader's usual days still gets a
   * target (the next planned session's share), because unplanned reading counts.
   */
  fun target(today: LocalDate, book: BookProgress, schedule: ReadingSchedule, profile: AbilityProfile): SessionTarget? {
    if (book.isFinished) return null
    val planned = plannedPages(today, book, schedule, profile).firstOrNull()?.second ?: book.pagesLeft
    // Never ask for far more than the reader has shown they manage; the date moves instead.
    val ceiling = profile.typicalPages?.let { ceil(profile.comfortablePages(today) * profile.factorFor(today.dayOfWeek) * STRETCH_LIMIT).toInt() }
    val share = planned.coerceAtMost(ceiling ?: planned).coerceIn(1, book.pagesLeft)
    val ideal = book.currentPage + share

    val spans = if (book.chapters.isNotEmpty() && Chapters.problemWith(book.chapters, book.pageCount) == null) Chapters.spans(book.chapters, book.pageCount) else emptyList()
    val tolerance = max(2.0, share * SNAP_TOLERANCE)
    val snapped = spans.withIndex().filter { it.value.endPage > book.currentPage }.minByOrNull { abs(it.value.endPage - ideal) }?.takeIf { abs(it.value.endPage - ideal) <= tolerance }
    // A handful of pages left over at the end is not worth a session of its own.
    val toPage =
      when {
        snapped != null -> snapped.value.endPage
        book.pageCount - ideal <= tolerance -> book.pageCount
        else -> ideal
      }
    val chapterAtEnd = snapped ?: spans.withIndex().firstOrNull { it.value.endPage == toPage }
    val pages = toPage - book.currentPage
    return SessionTarget(
      fromPage = book.currentPage,
      toPage = toPage,
      chapterNumber = chapterAtEnd?.let { it.index + 1 },
      chapterTitle = chapterAtEnd?.value?.title?.takeIf { it.isNotBlank() },
      estimatedMinutes = profile.pagesPerMinute?.let { roundToFive(pages / it) },
      finishesBook = toPage >= book.pageCount,
    )
  }

  /**
   * The finish date to use from today. It stays as the reader set it unless it has passed, or the
   * pages left would need sessions well beyond what the reader has shown they manage; then it
   * moves to the earliest date their usual pace reaches. It never moves earlier.
   */
  fun adjustedFinishDate(today: LocalDate, book: BookProgress, schedule: ReadingSchedule, profile: AbilityProfile): LocalDate {
    if (book.isFinished || schedule.readingDays.isEmpty()) return schedule.finishBy
    val days = sessionDays(today, schedule)
    val comfortable = profile.comfortablePages(today)
    val capacity = days.sumOf { comfortable * profile.factorFor(it.dayOfWeek) }
    val needsMoving = days.isEmpty() || (profile.typicalPages != null && book.pagesLeft > capacity * STRETCH_LIMIT)
    return if (needsMoving) earliestComfortableDate(today, book.pagesLeft, schedule.readingDays, profile, comfortable) else schedule.finishBy
  }

  /**
   * A finish date to suggest for a book, at the reader's usual pace times [stretch] (slightly above
   * 1 to nudge them on, 1 to keep it level). Before there is any log a gentle default is used.
   *
   * A book planned to begin later, on [startingOn], is still paced at the reader's ability as it is
   * [today]: a future start is not a break in reading, so nothing is eased back for it.
   */
  fun suggestedFinishDate(today: LocalDate, pagesLeft: Int, readingDays: Set<DayOfWeek>, profile: AbilityProfile, stretch: Double = 1.0, startingOn: LocalDate = today): LocalDate =
    earliestComfortableDate(startingOn, pagesLeft, readingDays, profile, profile.comfortablePages(today) * stretch)

  private fun earliestComfortableDate(today: LocalDate, pagesLeft: Int, readingDays: Set<DayOfWeek>, profile: AbilityProfile, pagesPerSession: Double): LocalDate {
    if (readingDays.isEmpty() || pagesLeft <= 0) return today
    var covered = 0.0
    var day = today
    repeat(MAX_DAYS_AHEAD.toInt()) {
      if (day.dayOfWeek in readingDays) covered += pagesPerSession * profile.factorFor(day.dayOfWeek)
      if (covered >= pagesLeft) return day
      day = day.plusDays(1)
    }
    return day
  }

  private fun roundToFive(minutes: Double): Int = max(5, (minutes / 5).roundToInt() * 5)
}
