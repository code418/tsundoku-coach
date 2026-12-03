package com.agilepixel.tsundoku.ui.editbook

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

/** Going back from Book details with changes not yet saved would lose them, so the reader is asked first. */
class EditBookLeaveTest {
  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

  private var backs = 0

  private val untouched = EditBookUiState(loading = false, isbn = "9780141441146", title = "Jane Eyre", pageCount = "532").let { it.copy(opened = it.fields) }
  private val changed = untouched.copy(pageCount = "540")

  private fun show(state: EditBookUiState) =
    compose.setContent { TsundokuTheme { EditBookScreen(state, onBack = { backs++ }, {}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}) } }

  private fun text(id: Int) = compose.activity.getString(id)

  private fun systemBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

  @Test
  fun backWithUnsavedChangesAsksFirst() {
    show(changed)

    systemBack()

    compose.onNodeWithText(text(R.string.edit_leave_title)).assertIsDisplayed()
    assertEquals(0, backs)
  }

  @Test
  fun keepEditingStaysOnTheForm() {
    show(changed)
    compose.onNodeWithContentDescription(text(R.string.add_back)).performClick()

    compose.onNodeWithText(text(R.string.edit_leave_stay)).performClick()

    compose.onNodeWithText(text(R.string.edit_leave_title)).assertDoesNotExist()
    assertEquals(0, backs)
  }

  @Test
  fun leavingGoesBack() {
    show(changed)
    systemBack()

    compose.onNodeWithText(text(R.string.edit_leave_confirm)).performClick()

    assertEquals(1, backs)
  }

  @Test
  fun withNothingChangedBackJustGoesBack() {
    show(untouched)

    compose.onNodeWithContentDescription(text(R.string.add_back)).performClick()

    compose.onNodeWithText(text(R.string.edit_leave_title)).assertDoesNotExist()
    assertEquals(1, backs)
  }
}
