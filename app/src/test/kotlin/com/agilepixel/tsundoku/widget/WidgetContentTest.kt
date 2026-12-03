package com.agilepixel.tsundoku.widget

import com.agilepixel.tsundoku.core.pace.SessionTarget
import com.agilepixel.tsundoku.ui.today.TodayBook
import com.agilepixel.tsundoku.ui.today.TodayUiState
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetContentTest {
  private val today = LocalDate.of(2026, 11, 28)
  private val janeEyre = TodayBook("b", "Jane Eyre", "Charlotte Brontë", null, 532, 162, SessionTarget(162, 184), today.plusDays(15))
  private val reading = TodayUiState(loading = false, reading = listOf(janeEyre, janeEyre.copy(id = "c", title = "Emma")))

  @Test
  fun `shows today's stopping point for the first book being read`() {
    val content = WidgetContent.of(WidgetSnapshot.from(today, reading), today)

    assertEquals(WidgetContent.Target("Jane Eyre", toPage = 184, pagesToRead = 22, currentPage = 162, pageCount = 532, finishesBook = false), content)
    assertEquals(162f / 532, (content as WidgetContent.Target).progress, 0.0001f)
  }

  @Test
  fun `once the book has been read today, the page shown is the next session's`() {
    val readToday = TodayUiState(loading = false, reading = listOf(janeEyre.copy(currentPage = 184, target = SessionTarget(184, 206), pagesReadToday = 22)))

    val content = WidgetContent.of(WidgetSnapshot.from(today, readToday), today) as WidgetContent.Target

    assertEquals(206, content.toPage)
    assertEquals(true, content.nextSession)
  }

  @Test
  fun `a target worked out on an earlier day is not shown as today's`() {
    val content = WidgetContent.of(WidgetSnapshot.from(today.minusDays(1), reading), today)
    assertEquals(WidgetContent.OpenForToday("Jane Eyre"), content)
  }

  @Test
  fun `with nothing being read it says so, whatever the day`() {
    val idle = WidgetSnapshot.from(today.minusDays(9), TodayUiState(loading = false))
    assertEquals(WidgetContent.NothingBeingRead, WidgetContent.of(idle, today))
  }

  @Test
  fun `before the app has been set up there is nothing to show`() {
    assertEquals(WidgetContent.NotSetUp, WidgetContent.of(null, today))
  }
}
