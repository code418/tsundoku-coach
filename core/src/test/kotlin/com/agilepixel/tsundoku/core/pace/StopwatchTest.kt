package com.agilepixel.tsundoku.core.pace

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StopwatchTest {
  private val minute = 60_000L

  @Test
  fun `a new stopwatch reads nothing and is not running`() {
    val watch = Stopwatch()

    assertEquals(0, watch.elapsedMillis(nowMillis = 5 * minute))
    assertFalse(watch.running)
  }

  @Test
  fun `counts all the time since it started, however long since the last reading`() {
    // Started, then the screen went off for half an hour: nothing read the clock in between.
    val watch = Stopwatch().start(nowMillis = 1_000)

    assertTrue(watch.running)
    assertEquals(30 * minute, watch.elapsedMillis(nowMillis = 1_000 + 30 * minute))
    assertEquals(30 * 60, watch.elapsedSeconds(nowMillis = 1_000 + 30 * minute))
  }

  @Test
  fun `time while paused is not counted, and resuming carries on from where it was`() {
    val paused = Stopwatch().start(nowMillis = 0).pause(nowMillis = 4 * minute)

    assertFalse(paused.running)
    assertEquals(4 * minute, paused.elapsedMillis(nowMillis = 20 * minute))

    val resumed = paused.start(nowMillis = 20 * minute)
    assertEquals(9 * minute, resumed.elapsedMillis(nowMillis = 25 * minute))
  }

  @Test
  fun `starting again while running does not restart the count`() {
    val watch = Stopwatch().start(nowMillis = 0).start(nowMillis = 3 * minute)

    assertEquals(5 * minute, watch.elapsedMillis(nowMillis = 5 * minute))
  }

  @Test
  fun `pausing again while paused changes nothing`() {
    val watch = Stopwatch().start(nowMillis = 0).pause(nowMillis = 2 * minute).pause(nowMillis = 9 * minute)

    assertEquals(2 * minute, watch.elapsedMillis(nowMillis = 9 * minute))
  }

  @Test
  fun `seconds are whole seconds, rounded down`() {
    val watch = Stopwatch().start(nowMillis = 0)

    assertEquals(59, watch.elapsedSeconds(nowMillis = 59_999))
  }
}
