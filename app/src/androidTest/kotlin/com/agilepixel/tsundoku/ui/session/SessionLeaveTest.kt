package com.agilepixel.tsundoku.ui.session

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.ui.theme.TsundokuTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Going back from a session with time on the timer would lose that time, so the reader is asked first. */
class SessionLeaveTest {
  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

  private var backs = 0

  private fun show(state: SessionUiState) =
    compose.setContent { TsundokuTheme { SessionScreen(state, onBack = { backs++ }, {}, {}, {}, {}, {}, {}, {}) } }

  private fun text(id: Int) = compose.activity.getString(id)

  private fun systemBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

  @Test
  fun backWithTimeOnTheTimerAsksFirst() {
    show(previewTiming)

    systemBack()

    compose.onNodeWithText(text(R.string.session_leave_title)).assertIsDisplayed()
    assertEquals(0, backs)
  }

  @Test
  fun stayingKeepsTheSession() {
    show(previewTiming)
    compose.onNodeWithContentDescription(text(R.string.add_back)).performClick()

    compose.onNodeWithText(text(R.string.session_leave_stay)).performClick()

    compose.onNodeWithText(text(R.string.session_leave_title)).assertDoesNotExist()
    assertEquals(0, backs)
  }

  @Test
  fun leavingGoesBack() {
    show(previewTiming)
    systemBack()

    compose.onNodeWithText(text(R.string.session_leave_confirm)).performClick()

    assertEquals(1, backs)
  }

  @Test
  fun withNothingOnTheTimerBackJustGoesBack() {
    show(previewLogging)

    compose.onNodeWithContentDescription(text(R.string.add_back)).performClick()

    compose.onNodeWithText(text(R.string.session_leave_title)).assertDoesNotExist()
    assertEquals(1, backs)
  }
}
