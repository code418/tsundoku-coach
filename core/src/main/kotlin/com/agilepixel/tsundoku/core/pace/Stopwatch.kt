package com.agilepixel.tsundoku.core.pace

/**
 * The reading time of one session, kept across pauses.
 *
 * It holds no clock of its own: each call is given the time now, read from a clock that keeps
 * counting while the phone sleeps. Elapsed time is worked out from those readings rather than added
 * up tick by tick, so time when nothing in the app was running, such as with the screen off, still
 * counts.
 */
data class Stopwatch(
  /** Time from earlier stretches, up to the last pause. */
  val bankedMillis: Long = 0,
  /** When the current stretch began, or null while paused. */
  val startedAtMillis: Long? = null,
) {
  val running: Boolean
    get() = startedAtMillis != null

  fun start(nowMillis: Long): Stopwatch = if (running) this else copy(startedAtMillis = nowMillis)

  fun pause(nowMillis: Long): Stopwatch = if (running) Stopwatch(bankedMillis = elapsedMillis(nowMillis)) else this

  fun elapsedMillis(nowMillis: Long): Long = bankedMillis + (startedAtMillis?.let { nowMillis - it } ?: 0)

  /** Whole seconds, rounded down. */
  fun elapsedSeconds(nowMillis: Long): Long = elapsedMillis(nowMillis) / 1000
}
