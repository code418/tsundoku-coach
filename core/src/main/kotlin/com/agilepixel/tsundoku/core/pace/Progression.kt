package com.agilepixel.tsundoku.core.pace

import java.time.DayOfWeek
import kotlin.math.abs

/** A book waiting on the "Up next" shelf, as far as choosing the next read is concerned. */
data class NextReadCandidate(val id: String, val pageCount: Int?, val hasChapters: Boolean)

/** The book the reader has just finished. */
data class FinishedBook(val pageCount: Int, /** Pages per reading day while reading it. */ val pagesPerReadingDay: Double?)

/**
 * The longer arc of training: the pace the reader aspires to, where they are now, and which book
 * suits them next. The goal is a direction, never a demand.
 */
object Progression {
  /** Used for "a book" until the reader's own shelf says how long their books are. */
  const val TYPICAL_BOOK_PAGES = 300

  /** How much sooner than the reader's usual pace a suggested date may be when they are working towards a goal. */
  const val STEP_UP = 1.05

  /** A book was hard going if it went this much slower than the reader's usual pace. */
  private const val HARD_GOING = 0.8

  /** The length a typical book on this reader's shelf has. */
  fun typicalBookPages(shelfPageCounts: List<Int>): Int =
    shelfPageCounts.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.toInt() ?: TYPICAL_BOOK_PAGES

  /** Pages the reader gets through in a usual week, or null before there is a log. */
  fun pagesPerWeek(profile: AbilityProfile, readingDays: Set<DayOfWeek>): Double? =
    profile.typicalPages?.let { typical -> readingDays.sumOf { typical * profile.factorFor(it) } }?.takeIf { it > 0 }

  /** How many days a typical book takes the reader at their current pace, or null before there is a log. */
  fun currentDaysPerBook(profile: AbilityProfile, readingDays: Set<DayOfWeek>, typicalBookPages: Int): Double? =
    pagesPerWeek(profile, readingDays)?.let { typicalBookPages / (it / 7.0) }

  /**
   * How far to nudge the next suggested finish date. A small step up while the reader is slower
   * than the pace they aspire to; level once they are there, or when they have set no goal.
   */
  fun stretch(goalDaysPerBook: Int?, currentDaysPerBook: Double?): Double =
    if (goalDaysPerBook != null && currentDaysPerBook != null && currentDaysPerBook > goalDaysPerBook) STEP_UP else 1.0

  /**
   * How much quicker than the reader's usual pace to plan each of the next [books], in order.
   * While the reader is short of their goal, each book steps up by [STEP_UP] on the one before,
   * until the plan reaches the goal's own pace; it never asks for more than that.
   */
  fun ramp(goalDaysPerBook: Int?, currentDaysPerBook: Double?, books: Int): List<Double> {
    if (stretch(goalDaysPerBook, currentDaysPerBook) == 1.0) return List(books) { 1.0 }
    val atGoal = currentDaysPerBook!! / goalDaysPerBook!!
    var pace = 1.0
    return List(books) {
      pace = minOf(pace * STEP_UP, atGoal)
      pace
    }
  }

  /** True once the reader's usual pace meets the pace they set out to reach. */
  fun goalReached(goalDaysPerBook: Int?, currentDaysPerBook: Double?): Boolean =
    goalDaysPerBook != null && currentDaysPerBook != null && currentDaysPerBook <= goalDaysPerBook

  /**
   * Orders the waiting books by how well they suit the reader next, best first.
   *
   * The best fit is a book a little longer than the one just finished, or noticeably shorter if
   * that one was hard going. Books whose length is known are preferred, since they can be paced,
   * and among equals one with chapter data wins.
   */
  fun nextReads(candidates: List<NextReadCandidate>, lastFinished: FinishedBook?, profile: AbilityProfile, limit: Int = 3): List<NextReadCandidate> {
    val usual = profile.typicalPages
    val wasHard = lastFinished?.pagesPerReadingDay != null && usual != null && lastFinished.pagesPerReadingDay < usual * HARD_GOING
    val idealLength =
      when {
        lastFinished == null -> null
        wasHard -> lastFinished.pageCount * 0.7
        else -> lastFinished.pageCount * 1.1
      }
    return candidates
      .sortedWith(
        compareBy<NextReadCandidate> { it.pageCount == null }
          // With nothing finished yet, start with the shortest: an early finish builds confidence.
          .thenBy { candidate -> candidate.pageCount?.let { if (idealLength == null) it.toDouble() else abs(it - idealLength) } ?: 0.0 }
          .thenBy { !it.hasChapters }
          .thenBy { it.id }
      )
      .take(limit)
  }
}
