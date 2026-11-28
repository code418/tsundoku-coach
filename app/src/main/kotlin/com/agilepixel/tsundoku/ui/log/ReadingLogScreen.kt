package com.agilepixel.tsundoku.ui.log

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.core.pace.ReadingSession
import com.agilepixel.tsundoku.reading.LoggedSession
import com.agilepixel.tsundoku.ui.common.GentleMessage
import com.agilepixel.tsundoku.ui.common.formatLongDate
import com.agilepixel.tsundoku.ui.theme.TsundokuTheme
import java.time.LocalDate

/** Every session the reader has logged, newest first. A session logged by mistake can be removed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingLogScreen(state: ReadingLogUiState, onBack: () -> Unit, onRemove: (LogEntry) -> Unit, modifier: Modifier = Modifier) {
  var removing by remember { mutableStateOf<LogEntry?>(null) }

  Scaffold(
    modifier = modifier,
    containerColor = MaterialTheme.colorScheme.surface,
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.log_title), style = MaterialTheme.typography.headlineSmall) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.add_back)) } },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
      )
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (state.removeFailed) item { GentleMessage(stringResource(R.string.log_remove_failed)) }
      if (!state.loading && state.entries.isEmpty()) {
        item { Text(stringResource(R.string.log_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp)) }
      }
      items(state.entries, key = { it.logged.id }) { entry ->
        Row(
          Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp)).padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(formatLongDate(entry.day), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (entry.bookTitle.isNotBlank()) Text(entry.bookTitle, style = MaterialTheme.typography.titleMedium)
            val facts =
              listOfNotNull(
                pluralStringResource(R.plurals.page_count, entry.pages, entry.pages),
                stringResource(R.string.log_page_range, entry.fromPage, entry.toPage),
                entry.minutes?.let { pluralStringResource(R.plurals.session_summary_minutes, it, it) },
              )
            Text(facts.joinToString(stringResource(R.string.fact_separator)), style = MaterialTheme.typography.bodyMedium)
          }
          TextButton(onClick = { removing = entry }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.log_remove), style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }
  }

  removing?.let { entry ->
    AlertDialog(
      onDismissRequest = { removing = null },
      title = { Text(stringResource(R.string.log_remove_title)) },
      text = { Text(stringResource(R.string.log_remove_body)) },
      confirmButton = {
        TextButton(
          onClick = {
            onRemove(entry)
            removing = null
          }
        ) {
          Text(stringResource(R.string.log_remove))
        }
      },
      dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.action_cancel)) } },
    )
  }
}

internal val previewLogState =
  ReadingLogUiState(
    loading = false,
    entries =
      listOf(
        LogEntry(LoggedSession("a", ReadingSession("b", LocalDate.of(2026, 11, 27), 162, 184, 30)), LocalDate.of(2026, 11, 27), "Jane Eyre", 162, 184, 22, 30),
        LogEntry(LoggedSession("b", ReadingSession("b", LocalDate.of(2026, 11, 25), 148, 162, null)), LocalDate.of(2026, 11, 25), "Jane Eyre", 148, 162, 14, null),
        LogEntry(LoggedSession("c", ReadingSession("b", LocalDate.of(2026, 11, 23), 136, 148, 20)), LocalDate.of(2026, 11, 23), "Jane Eyre", 136, 148, 12, 20),
      ),
  )

@Preview(name = "Reading log, light", showBackground = true)
@Preview(name = "Reading log, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LogPreview() {
  TsundokuTheme { ReadingLogScreen(previewLogState, {}, {}) }
}
