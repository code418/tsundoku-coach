package com.agilepixel.tsundoku.ui.session

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.ui.common.GentleMessage
import com.agilepixel.tsundoku.ui.theme.TsundokuTheme
import com.agilepixel.tsundoku.ui.common.currentLocale

/** A reading session: the timer if wanted, then the page reached, then a summary of how it went. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(
  state: SessionUiState,
  onBack: () -> Unit,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onFinishReading: () -> Unit,
  onReachedPageChange: (String) -> Unit,
  onMinutesChange: (String) -> Unit,
  onSave: () -> Unit,
  onDone: (finishedBook: Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  // Going back with time on the timer would lose it, so ask first. A slip of the back gesture is easy.
  val timeAtStake = state.phase != SessionUiState.Phase.Summary && (state.running || state.elapsedSeconds > 0)
  var confirmingLeave by rememberSaveable { mutableStateOf(false) }
  BackHandler(enabled = timeAtStake) { confirmingLeave = true }
  if (confirmingLeave) {
    AlertDialog(
      onDismissRequest = { confirmingLeave = false },
      title = { Text(stringResource(R.string.session_leave_title)) },
      text = { Text(stringResource(R.string.session_leave_body)) },
      confirmButton = {
        TextButton(
          onClick = {
            confirmingLeave = false
            onBack()
          }
        ) {
          Text(stringResource(R.string.session_leave_confirm))
        }
      },
      dismissButton = { TextButton(onClick = { confirmingLeave = false }) { Text(stringResource(R.string.session_leave_stay)) } },
    )
  }

  Scaffold(
    modifier = modifier,
    containerColor = MaterialTheme.colorScheme.surface,
    topBar = {
      TopAppBar(
        title = { Text(state.bookTitle.ifBlank { stringResource(R.string.session_title) }, style = MaterialTheme.typography.headlineSmall, maxLines = 1) },
        navigationIcon = {
          if (state.phase != SessionUiState.Phase.Summary) {
            IconButton(onClick = { if (timeAtStake) confirmingLeave = true else onBack() }) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.add_back))
            }
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
      )
    },
  ) { padding ->
    val inner = Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(24.dp)
    when {
      state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
      state.problem == SessionUiState.Problem.CouldNotLoad -> Column(inner) { Text(stringResource(R.string.session_could_not_load), style = MaterialTheme.typography.bodyLarge) }
      state.phase == SessionUiState.Phase.Timing -> Timing(state, onPause, onResume, onFinishReading, inner)
      state.phase == SessionUiState.Phase.Logging -> Logging(state, onReachedPageChange, onMinutesChange, onSave, inner)
      else -> state.summary?.let { Summary(it, onDone, inner) }
    }
  }
}

@Composable
private fun Timing(state: SessionUiState, onPause: () -> Unit, onResume: () -> Unit, onFinishReading: () -> Unit, modifier: Modifier) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    state.targetPage?.let { Text(stringResource(R.string.session_target, it), style = MaterialTheme.typography.titleLarge) }
    Spacer(Modifier.height(24.dp))
    val minutes = (state.elapsedSeconds / 60).toInt()
    val seconds = (state.elapsedSeconds % 60).toInt()
    val spoken =
      stringResource(
        R.string.session_timer_description,
        pluralStringResource(R.plurals.session_summary_minutes, minutes, minutes),
        pluralStringResource(R.plurals.duration_seconds, seconds, seconds),
      )
    Text(
      String.format(currentLocale(), "%d:%02d", minutes, seconds),
      style = MaterialTheme.typography.displayLarge,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.semantics { contentDescription = spoken },
    )
    Spacer(Modifier.height(24.dp))
    OutlinedButton(
      onClick = if (state.running) onPause else onResume,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
      Text(stringResource(if (state.running) R.string.session_pause else R.string.session_resume), style = MaterialTheme.typography.labelLarge)
    }
    Button(onClick = onFinishReading, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
      Text(stringResource(R.string.session_finish), style = MaterialTheme.typography.labelLarge)
    }
  }
}

@Composable
private fun Logging(state: SessionUiState, onReachedPageChange: (String) -> Unit, onMinutesChange: (String) -> Unit, onSave: () -> Unit, modifier: Modifier) {
  val digits = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done)
  Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Text(stringResource(R.string.session_log_heading), style = MaterialTheme.typography.headlineMedium)
    Text(stringResource(R.string.session_started_from, state.fromPage), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(
      value = state.reachedPage,
      onValueChange = onReachedPageChange,
      label = { Text(stringResource(R.string.session_page_label)) },
      singleLine = true,
      textStyle = MaterialTheme.typography.headlineMedium,
      keyboardOptions = digits,
      modifier = Modifier.fillMaxWidth(),
    )
    // After a timed session this holds the timer's minutes, so a forgotten timer can be put right.
    OutlinedTextField(
      value = state.minutes,
      onValueChange = onMinutesChange,
      label = { Text(stringResource(R.string.session_minutes_label)) },
      singleLine = true,
      keyboardOptions = digits,
      modifier = Modifier.fillMaxWidth(),
    )
    when (state.problem) {
      SessionUiState.Problem.PageNotForward -> GentleMessage(stringResource(R.string.session_problem_forward, state.fromPage))
      SessionUiState.Problem.PageBeyondEnd -> GentleMessage(stringResource(R.string.session_problem_beyond, state.pageCount))
      SessionUiState.Problem.CouldNotSave -> GentleMessage(stringResource(R.string.session_problem_save))
      else -> Unit
    }
    Button(onClick = onSave, enabled = !state.saving, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
      Text(stringResource(if (state.saving) R.string.session_saving else R.string.session_save), style = MaterialTheme.typography.labelLarge)
    }
  }
}

/** Like the summary after a workout: what was done, stated plainly and warmly. */
@Composable
private fun Summary(summary: SessionSummary, onDone: (Boolean) -> Unit, modifier: Modifier) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
    Text(
      stringResource(if (summary.finishedBook) R.string.session_summary_book_title else R.string.session_summary_title),
      style = MaterialTheme.typography.headlineLarge,
    )
    Column(
      Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(18.dp)).padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(pluralStringResource(R.plurals.session_summary_pages, summary.pages, summary.pages), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
      Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        summary.minutes?.let { Text(pluralStringResource(R.plurals.session_summary_minutes, it, it), style = MaterialTheme.typography.titleMedium) }
        summary.pagesPerHour?.let { Text(pluralStringResource(R.plurals.session_summary_speed, it, it), style = MaterialTheme.typography.titleMedium) }
      }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      summary.chapterFinished?.let { number ->
        val line =
          summary.chapterTitle?.let { stringResource(R.string.session_summary_chapter_titled, number, it) }
            ?: stringResource(R.string.session_summary_chapter, number)
        Text(line, style = MaterialTheme.typography.bodyLarge)
      }
      if (summary.reachedTarget && !summary.finishedBook) Text(stringResource(R.string.session_summary_target), style = MaterialTheme.typography.bodyLarge)
      if (!summary.finishedBook) {
        Text(stringResource(R.string.session_summary_reached, summary.reachedPage), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
    Button(onClick = { onDone(summary.finishedBook) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
      Text(stringResource(R.string.session_done), style = MaterialTheme.typography.labelLarge)
    }
  }
}

internal val previewTiming =
  SessionUiState(loading = false, bookTitle = "Jane Eyre", fromPage = 162, pageCount = 532, targetPage = 184, phase = SessionUiState.Phase.Timing, elapsedSeconds = 754, running = true)

internal val previewLogging = previewTiming.copy(phase = SessionUiState.Phase.Logging, elapsedSeconds = 0, running = false, reachedPage = "184")

internal val previewSummary =
  previewTiming.copy(
    phase = SessionUiState.Phase.Summary,
    summary = SessionSummary(pages = 22, reachedPage = 184, minutes = 30, pagesPerHour = 44, chapterFinished = 14, chapterTitle = null, reachedTarget = true, finishedBook = false),
  )

@Composable
private fun PreviewScreen(state: SessionUiState) {
  TsundokuTheme { SessionScreen(state, {}, {}, {}, {}, {}, {}, {}, {}) }
}

@Preview(name = "Session: timing", showBackground = true)
@Composable
private fun TimingPreview() = PreviewScreen(previewTiming)

@Preview(name = "Session: logging", showBackground = true)
@Composable
private fun LoggingPreview() = PreviewScreen(previewLogging)

@Preview(name = "Session: summary, light", showBackground = true)
@Preview(name = "Session: summary, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SummaryPreview() = PreviewScreen(previewSummary)
