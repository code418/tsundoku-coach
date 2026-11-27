package com.agilepixel.tsundoku.core.pace

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.pow

/** One logged sitting: the reader went from [startPage] to [endPage] on [day], perhaps timed. */
data class ReadingSession(
  val bookId: String,
  val day: LocalDate,
  val startPage: Int,
  val endPage: Int,
  val minutes: Int? = null,
) {
  val pages: Int
    get() = (endPage - startPage).coerceAtLeast(0)
}

/**
 * What the reader has shown they can do, worked out from their session log. Everything here is
 * used to size targets kindly and to encourage; none of it is a score.
 */
data class AbilityProfile(
  /** Pages on a typical reading day, recent days counting most. Null until there is a log. */
  val typicalPages: Double? = null,
  /** Reading speed, from timed sessions. Null until one has been timed. */
  val pagesPerMinute: Double? = null,
  /** How much more or less than typical each weekday tends to carry (1.0 is typical). */
  val weekdayFactor: Map<DayOfWeek, Double> = emptyMap(),
  val lastReadingDay: LocalDate? = null,
  /** The number of days with any reading logged. */
  val readingDays: Int = 0,
) {
  fun factorFor(day: DayOfWeek): Double = weekdayFactor[day] ?: 1.0

  /**
   * Pages to plan around today. After a long break the first targets back are smaller, the way a
   * runner eases back in; the recent-weighted average then rebuilds as sessions are logged.
   */
  fun comfortablePages(today: LocalDate): Double {
    val base = typicalPages ?: Ability.STARTING_PAGES.toDouble()
    val gap = lastReadingDay?.let { ChronoUnit.DAYS.between(it, today) } ?: 0
    return if (gap >= Ability.LONG_BREAK_DAYS) Math.round(base * Ability.EASE_BACK * 100) / 100.0 else base
  }
}

object Ability {
  /** A gentle first target for someone with no log yet. */
  const val STARTING_PAGES = 10

  /** Days without reading after which targets ease back in. A starting value to tune. */
  const val LONG_BREAK_DAYS = 14
  const val EASE_BACK = 0.6

  /** A weekday marked "I usually have more time" before the log can say so. */
  const val LONGER_DAY_FACTOR = 1.5

  private const val RECENT_DAYS = 20
  private const val RECENCY = 0.85
  private const val MIN_DAYS_TO_LEARN_WEEKDAY = 2

  /**
   * @param longerDays weekdays the reader said usually have more time; used until the log has
   *   enough reading on that weekday to speak for itself.
   */
  fun profile(sessions: List<ReadingSession>, longerDays: Set<DayOfWeek> = emptySet()): AbilityProfile {
    val seeded = longerDays.associateWith { LONGER_DAY_FACTOR }
    // A day's reading is what matters, however many sittings it took.
    val pagesByDay = sessions.filter { it.pages > 0 }.groupBy { it.day }.mapValues { (_, list) -> list.sumOf { it.pages } }
    if (pagesByDay.isEmpty()) return AbilityProfile(weekdayFactor = seeded)

    val recent = pagesByDay.entries.sortedByDescending { it.key }.take(RECENT_DAYS)
    val weights = recent.indices.map { RECENCY.pow(it) }
    val typical = recent.mapIndexed { i, entry -> entry.value * weights[i] }.sum() / weights.sum()

    val plainAverage = recent.map { it.value }.average()
    val learned =
      recent
        .groupBy { it.key.dayOfWeek }
        .filterValues { it.size >= MIN_DAYS_TO_LEARN_WEEKDAY }
        .mapValues { (_, days) -> (days.map { it.value }.average() / plainAverage).coerceIn(0.5, 2.5) }

    val timed = sessions.filter { it.pages > 0 && (it.minutes ?: 0) > 0 }.sortedByDescending { it.day }.take(RECENT_DAYS)
    val speed = if (timed.isEmpty()) null else timed.sumOf { it.pages }.toDouble() / timed.sumOf { it.minutes!! }

    return AbilityProfile(
      // Rounded so tiny arithmetic noise cannot tip a page count over by one.
      typicalPages = Math.round(typical * 100) / 100.0,
      pagesPerMinute = speed,
      weekdayFactor = seeded + learned,
      lastReadingDay = pagesByDay.keys.max(),
      readingDays = pagesByDay.size,
    )
  }
}
