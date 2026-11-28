package com.agilepixel.tsundoku.ui.startbook

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.ui.common.GentleMessage
import com.agilepixel.tsundoku.ui.common.formatLongDate
import com.agilepixel.tsundoku.ui.common.shortName
import com.agilepixel.tsundoku.ui.theme.TsundokuTheme
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Before a book is begun: which days the reader reads, and when they would like to finish. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartBookScreen(
  state: StartBookUiState,
  onBack: () -> Unit,
  onToggleReadingDay: (DayOfWeek) -> Unit,
  onToggleLongerDay: (DayOfWeek) -> Unit,
  onCurrentPageChange: (String) -> Unit,
  onPickFinishDate: (LocalDate) -> Unit,
  onUseSuggestedDate: () -> Unit,
  onAddDetails: () -> Unit,
  onStart: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier,
    containerColor = MaterialTheme.colorScheme.surface,
    topBar = {
      TopAppBar(
        title = { Text(stringResource(if (state.editing) R.string.start_title_editing else R.string.start_title), style = MaterialTheme.typography.headlineSmall) },
        navigationIcon = {
          IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.add_back)) }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
      )
    },
  ) { padding ->
    when {
      state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
      state.problem == StartBookUiState.Problem.CouldNotLoad ->
        Column(Modifier.padding(padding).padding(24.dp)) { Text(stringResource(R.string.start_could_not_load), style = MaterialTheme.typography.bodyLarge) }
      state.pageCount == null ->
        Column(Modifier.padding(padding).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
          Text(stringResource(R.string.start_needs_pages_title), style = MaterialTheme.typography.headlineSmall)
          Text(stringResource(R.string.start_needs_pages_body), style = MaterialTheme.typography.bodyLarge)
          Button(onClick = onAddDetails, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.start_add_details), style = MaterialTheme.typography.labelLarge)
          }
        }
      else -> Form(state, onToggleReadingDay, onToggleLongerDay, onCurrentPageChange, onPickFinishDate, onUseSuggestedDate, onStart, Modifier.padding(padding))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Form(
  state: StartBookUiState,
  onToggleReadingDay: (DayOfWeek) -> Unit,
  onToggleLongerDay: (DayOfWeek) -> Unit,
  onCurrentPageChange: (String) -> Unit,
  onPickFinishDate: (LocalDate) -> Unit,
  onUseSuggestedDate: () -> Unit,
  onStart: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var pickingDate by rememberSaveable { mutableStateOf(false) }

  Column(
    modifier = modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    if (state.title.isNotBlank()) Text(state.title, style = MaterialTheme.typography.headlineMedium)

    Section(stringResource(R.string.start_days_heading), stringResource(R.string.start_days_hint)) {
      DayChips(selected = state.readingDays, enabled = DayOfWeek.entries.toSet(), onToggle = onToggleReadingDay)
    }

    Section(stringResource(R.string.start_longer_heading), stringResource(R.string.start_longer_hint)) {
      DayChips(selected = state.longerDays, enabled = state.readingDays, onToggle = onToggleLongerDay)
    }

    // The reader's place in a book under way comes from their sessions, not from here.
    if (!state.editing) OutlinedTextField(
      value = state.currentPage,
      onValueChange = onCurrentPageChange,
      label = { Text(stringResource(R.string.start_page_label)) },
      supportingText = { Text(stringResource(R.string.start_page_hint)) },
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
      modifier = Modifier.fillMaxWidth(),
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(stringResource(R.string.start_finish_heading), style = MaterialTheme.typography.titleLarge)
      state.finishBy?.let { Text(formatLongDate(it), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary) }
      val ownDate = state.finishBy != null && state.finishBy != state.suggestedFinish
      if (state.finishBy != null) {
        Text(
          stringResource(if (ownDate) R.string.start_finish_own else R.string.start_finish_suggested),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { pickingDate = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 48.dp)) {
          Text(stringResource(R.string.start_change_date), style = MaterialTheme.typography.labelLarge)
        }
        if (ownDate && state.suggestedFinish != null) {
          TextButton(onClick = onUseSuggestedDate, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.start_use_suggested), style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }

    state.problem?.let { problem ->
      GentleMessage(
        stringResource(
          when (problem) {
            StartBookUiState.Problem.NoReadingDays -> R.string.start_problem_no_days
            StartBookUiState.Problem.PageBeyondEnd -> R.string.start_problem_page
            StartBookUiState.Problem.CouldNotSave -> R.string.start_problem_save
            StartBookUiState.Problem.CouldNotLoad -> R.string.start_could_not_load
          }
        )
      )
    }

    Button(
      onClick = onStart,
      enabled = !state.saving && state.finishBy != null,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
      Text(stringResource(if (state.saving) R.string.start_saving else if (state.editing) R.string.start_button_editing else R.string.start_button), style = MaterialTheme.typography.labelLarge)
    }
  }

  if (pickingDate) {
    val today = state.today ?: LocalDate.now()
    val pickerState =
      rememberDatePickerState(
        initialSelectedDateMillis = (state.finishBy ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates =
          object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isBefore(today)
          },
      )
    DatePickerDialog(
      onDismissRequest = { pickingDate = false },
      confirmButton = {
        TextButton(
          onClick = {
            pickerState.selectedDateMillis?.let { onPickFinishDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
            pickingDate = false
          }
        ) {
          Text(stringResource(R.string.action_ok))
        }
      },
      dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.action_cancel)) } },
    ) {
      DatePicker(state = pickerState)
    }
  }
}

@Composable
private fun Section(heading: String, hint: String, content: @Composable () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(heading, style = MaterialTheme.typography.titleLarge)
    Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    content()
  }
}

/** Seven day buttons, Monday first. Days not in [enabled] cannot be chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayChips(selected: Set<DayOfWeek>, enabled: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit) {
  FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    DayOfWeek.entries.forEach { day ->
      FilterChip(
        selected = day in selected,
        enabled = day in enabled,
        onClick = { onToggle(day) },
        label = { Text(day.shortName(), style = MaterialTheme.typography.labelLarge) },
        modifier = Modifier.heightIn(min = 48.dp),
        // Green for "chosen"; the soft red is kept for today's marker.
        colors =
          FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
          ),
      )
    }
  }
}

internal val previewStartState =
  StartBookUiState(
    loading = false,
    title = "Jane Eyre",
    pageCount = 532,
    readingDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
    longerDays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
    suggestedFinish = LocalDate.of(2027, 1, 10),
    finishBy = LocalDate.of(2027, 1, 10),
    today = LocalDate.of(2026, 11, 27),
  )

@Preview(name = "Start a book, light", showBackground = true, heightDp = 900)
@Preview(name = "Start a book, dark", showBackground = true, heightDp = 900, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun StartPreview() {
  TsundokuTheme { StartBookScreen(previewStartState, {}, {}, {}, {}, {}, {}, {}, {}) }
}
