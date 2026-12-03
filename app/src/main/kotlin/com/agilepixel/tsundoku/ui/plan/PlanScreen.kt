package com.agilepixel.tsundoku.ui.plan

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.ui.common.GentleMessage
import com.agilepixel.tsundoku.ui.common.formatLongDate
import com.agilepixel.tsundoku.ui.theme.TsundokuTheme
import java.time.LocalDate

/** The longer view: the pace the reader aspires to, where they are now, and the books ahead with dates. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen(state: PlanUiState, onChooseGoal: (Int) -> Unit, onOpenBook: (String) -> Unit, modifier: Modifier = Modifier) {
  Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
    Column(
      modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      Text(stringResource(R.string.plan_title), style = MaterialTheme.typography.headlineLarge)
      if (state.loading) return@Column

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.plan_goal_heading), style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(7 to R.string.plan_goal_week, 14 to R.string.plan_goal_fortnight, 30 to R.string.plan_goal_month).forEach { (days, label) ->
            FilterChip(
              selected = state.goalDaysPerBook == days,
              onClick = { onChooseGoal(days) },
              label = { Text(stringResource(label), style = MaterialTheme.typography.labelLarge) },
              modifier = Modifier.heightIn(min = 48.dp),
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                  selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
          }
        }
        Text(stringResource(R.string.plan_goal_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (state.saveFailed) GentleMessage(stringResource(R.string.plan_goal_save_failed))
      }

      Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(18.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          state.currentDaysPerBook?.let { pluralStringResource(R.plurals.plan_current_pace, it, it) } ?: stringResource(R.string.plan_pace_unknown),
          style = MaterialTheme.typography.bodyLarge,
        )
        if (state.goalReached) Text(stringResource(R.string.plan_goal_reached), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
      }

      Text(stringResource(R.string.plan_books_heading), style = MaterialTheme.typography.titleLarge)
      if (state.books.isEmpty()) {
        Text(stringResource(R.string.plan_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      state.books.forEach { book ->
        // Opens the book's details, where a missing page count can be filled in.
        val title = book.title.ifBlank { stringResource(R.string.shelf_unidentified, book.id) }
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .clickable(onClickLabel = stringResource(R.string.shelf_open_details, book.title.ifBlank { book.id })) { onOpenBook(book.id) }
              .heightIn(min = 48.dp)
              .padding(vertical = 6.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          if (book.reading) Text(stringResource(R.string.plan_reading_now), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
          Text(title, style = MaterialTheme.typography.titleLarge)
          Text(
            book.finishBy?.let { stringResource(R.string.plan_finish_by, formatLongDate(it)) } ?: stringResource(R.string.plan_needs_pages),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

internal val previewPlanState =
  PlanUiState(
    loading = false,
    goalDaysPerBook = 14,
    currentDaysPerBook = 35,
    books =
      listOf(
        PlanBook("a", "Jane Eyre", reading = true, finishBy = LocalDate.of(2026, 12, 13)),
        PlanBook("b", "Fantastic Mr. Fox", reading = false, finishBy = LocalDate.of(2026, 12, 18)),
        PlanBook("c", "The Fellowship of the Ring", reading = false, finishBy = LocalDate.of(2027, 1, 24)),
        PlanBook("9790000000001", "", reading = false, finishBy = null),
      ),
  )

@Preview(name = "Plan, light", showBackground = true)
@Preview(name = "Plan, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PlanPreview() {
  TsundokuTheme { PlanScreen(previewPlanState, {}, {}) }
}
