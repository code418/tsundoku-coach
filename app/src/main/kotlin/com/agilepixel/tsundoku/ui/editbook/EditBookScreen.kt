package com.agilepixel.tsundoku.ui.editbook

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.books.SaveOutcome
import com.agilepixel.tsundoku.ui.theme.TsundokuTheme

/**
 * Fill in or correct a book's details. Page count and chapter start pages are what the app needs
 * to pace the reader; what is entered here is also offered to other readers of the same edition.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditBookScreen(
  state: EditBookUiState,
  onBack: () -> Unit,
  onTitleChange: (String) -> Unit,
  onAuthorsChange: (String) -> Unit,
  onPageCountChange: (String) -> Unit,
  onAddChapter: () -> Unit,
  onRemoveChapter: (Long) -> Unit,
  onChapterPageChange: (Long, String) -> Unit,
  onChapterTitleChange: (Long, String) -> Unit,
  onSuggestChapters: () -> Unit,
  onSave: () -> Unit,
  onSetAside: () -> Unit,
  onRemove: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var confirmingRemove by rememberSaveable { mutableStateOf(false) }
  // Going back would throw away what the reader typed, so ask first; with nothing typed, just go.
  var confirmingLeave by rememberSaveable { mutableStateOf(false) }
  BackHandler(enabled = state.hasUnsavedChanges) { confirmingLeave = true }
  if (confirmingLeave) {
    AlertDialog(
      onDismissRequest = { confirmingLeave = false },
      title = { Text(stringResource(R.string.edit_leave_title)) },
      text = { Text(stringResource(R.string.edit_leave_body)) },
      confirmButton = {
        TextButton(
          onClick = {
            confirmingLeave = false
            onBack()
          }
        ) {
          Text(stringResource(R.string.edit_leave_confirm))
        }
      },
      dismissButton = { TextButton(onClick = { confirmingLeave = false }) { Text(stringResource(R.string.edit_leave_stay)) } },
    )
  }
  if (confirmingRemove) {
    AlertDialog(
      onDismissRequest = { confirmingRemove = false },
      title = { Text(stringResource(R.string.edit_remove_title)) },
      text = { Text(stringResource(R.string.edit_remove_body)) },
      confirmButton = {
        TextButton(
          onClick = {
            confirmingRemove = false
            onRemove()
          }
        ) {
          Text(stringResource(R.string.edit_remove_confirm))
        }
      },
      dismissButton = { TextButton(onClick = { confirmingRemove = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
  }

  Scaffold(
    modifier = modifier,
    containerColor = MaterialTheme.colorScheme.surface,
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.edit_title), style = MaterialTheme.typography.headlineSmall) },
        navigationIcon = {
          IconButton(onClick = { if (state.hasUnsavedChanges) confirmingLeave = true else onBack() }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.add_back))
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
      )
    },
  ) { padding ->
    when {
      state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
      state.outcome != null -> Saved(state.outcome, onBack, Modifier.padding(padding))
      state.problem == EditProblem.CouldNotLoad ->
        Column(Modifier.fillMaxSize().padding(padding).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
          Text(stringResource(R.string.edit_could_not_load), style = MaterialTheme.typography.bodyLarge)
          OutlinedButton(onClick = onBack, shape = RoundedCornerShape(12.dp)) { Text(stringResource(R.string.add_back)) }
        }
      else ->
        Form(
          state,
          onTitleChange,
          onAuthorsChange,
          onPageCountChange,
          onAddChapter,
          onRemoveChapter,
          onChapterPageChange,
          onChapterTitleChange,
          onSuggestChapters,
          onSave,
          onSetAside,
          onShowRemove = { confirmingRemove = true },
          Modifier.padding(padding),
        )
    }
  }
}

@Composable
private fun Form(
  state: EditBookUiState,
  onTitleChange: (String) -> Unit,
  onAuthorsChange: (String) -> Unit,
  onPageCountChange: (String) -> Unit,
  onAddChapter: () -> Unit,
  onRemoveChapter: (Long) -> Unit,
  onChapterPageChange: (Long, String) -> Unit,
  onChapterTitleChange: (Long, String) -> Unit,
  onSuggestChapters: () -> Unit,
  onSave: () -> Unit,
  onSetAside: () -> Unit,
  onShowRemove: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)
  val digits = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)

  Column(
    modifier = modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    OutlinedTextField(
      value = state.title,
      onValueChange = onTitleChange,
      label = { Text(stringResource(R.string.edit_field_title)) },
      singleLine = true,
      keyboardOptions = words,
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
      value = state.authors,
      onValueChange = onAuthorsChange,
      label = { Text(stringResource(R.string.edit_field_authors)) },
      singleLine = true,
      keyboardOptions = words,
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
      value = state.pageCount,
      onValueChange = onPageCountChange,
      label = { Text(stringResource(R.string.edit_field_page_count)) },
      supportingText = {
        val shared = state.sharedPageCount
        Text(
          if (shared != null && state.pageCountDiffersFromShared) pluralStringResource(R.plurals.edit_shared_page_count, shared, shared)
          else stringResource(R.string.edit_field_page_count_hint)
        )
      },
      singleLine = true,
      keyboardOptions = digits,
      modifier = Modifier.fillMaxWidth(),
    )

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(stringResource(R.string.edit_chapters_heading), style = MaterialTheme.typography.titleLarge)
      Text(
        stringResource(R.string.edit_chapters_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    val sharedChapters = state.sharedChapterCount
    if (sharedChapters != null && state.chaptersDifferFromShared) {
      Text(
        pluralStringResource(R.plurals.edit_shared_chapter_count, sharedChapters, sharedChapters),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    when (val suggestion = state.suggestion) {
      SuggestionState.NotAsked -> Unit
      SuggestionState.Looking -> Note(stringResource(R.string.edit_suggest_looking))
      is SuggestionState.Filled ->
        Note(
          pluralStringResource(
            if (suggestion.withPages) R.plurals.edit_suggest_filled_with_pages else R.plurals.edit_suggest_filled,
            suggestion.count,
            suggestion.count,
          )
        )
      SuggestionState.NothingFound -> Note(stringResource(R.string.edit_suggest_nothing))
      SuggestionState.CouldNotReach -> Note(stringResource(R.string.edit_suggest_unreachable))
    }

    state.chapters.forEachIndexed { index, row ->
      key(row.key) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = row.startPage,
            onValueChange = { onChapterPageChange(row.key, it) },
            label = { Text(stringResource(R.string.edit_chapter_page)) },
            singleLine = true,
            keyboardOptions = digits,
            modifier = Modifier.width(96.dp),
          )
          OutlinedTextField(
            value = row.title,
            onValueChange = { onChapterTitleChange(row.key, it) },
            label = { Text(stringResource(R.string.edit_chapter_name, index + 1)) },
            singleLine = true,
            keyboardOptions = words,
            modifier = Modifier.weight(1f),
          )
          IconButton(onClick = { onRemoveChapter(row.key) }) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.edit_chapter_remove, index + 1))
          }
        }
      }
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(onClick = onAddChapter, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(Icons.Filled.Add, contentDescription = null)
        Text(stringResource(R.string.edit_chapter_add), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
      }
      if (state.canSuggestChapters && state.suggestion != SuggestionState.NothingFound) {
        OutlinedButton(onClick = onSuggestChapters, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 48.dp)) {
          Text(stringResource(R.string.edit_suggest), style = MaterialTheme.typography.labelLarge)
        }
      }
    }

    state.problem?.let { problem ->
      Text(
        if (problem == EditProblem.PageCountBeforePlace) stringResource(problem.textRes(), state.pageReached) else stringResource(problem.textRes()),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier =
          Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp)).padding(16.dp),
      )
    }

    Button(
      onClick = onSave,
      enabled = !state.saving,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
      Text(stringResource(if (state.saving) R.string.edit_saving else R.string.edit_save), style = MaterialTheme.typography.labelLarge)
    }
    state.isbn?.let {
      Text(
        stringResource(R.string.edit_shared_note, it),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    // Leaving a book: set it aside for later, or take it off the shelf.
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(stringResource(R.string.edit_leave_heading), style = MaterialTheme.typography.titleLarge)
      if (state.beingRead) {
        TextButton(onClick = onSetAside, enabled = !state.saving, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) {
          Text(stringResource(R.string.edit_set_aside), style = MaterialTheme.typography.labelLarge)
        }
        Text(stringResource(R.string.edit_set_aside_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      TextButton(onClick = onShowRemove, enabled = !state.saving, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.edit_remove), style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

/** A quiet line of information about the chapter list. */
@Composable
private fun Note(text: String) {
  Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onPrimaryContainer,
    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)).padding(16.dp),
  )
}

@Composable
private fun Saved(outcome: SaveOutcome, onDone: () -> Unit, modifier: Modifier = Modifier) {
  Column(modifier = modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
    Text(stringResource(R.string.edit_saved_title), style = MaterialTheme.typography.headlineMedium)
    Text(
      stringResource(
        when (outcome) {
          SaveOutcome.Shared -> R.string.edit_saved_shared
          SaveOutcome.AwaitingAgreement -> R.string.edit_saved_awaiting
          SaveOutcome.SavedForYou -> R.string.edit_saved_for_you
        }
      ),
      style = MaterialTheme.typography.bodyLarge,
    )
    Button(onClick = onDone, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
      Text(stringResource(R.string.edit_done), style = MaterialTheme.typography.labelLarge)
    }
  }
}

private fun EditProblem.textRes(): Int =
  when (this) {
    EditProblem.PageCountNotANumber -> R.string.edit_problem_page_count
    EditProblem.PageCountBeforePlace -> R.string.edit_problem_page_count_before_place
    EditProblem.ChapterPageNotANumber -> R.string.edit_problem_chapter_page
    EditProblem.ChaptersOutOfOrder -> R.string.edit_problem_chapter_order
    EditProblem.ChapterAfterLastPage -> R.string.edit_problem_chapter_beyond
    EditProblem.TooManyChapters -> R.string.edit_problem_too_many
    EditProblem.CouldNotLoad -> R.string.edit_could_not_load
    EditProblem.CouldNotSave -> R.string.edit_problem_save
  }

@Composable
private fun PreviewScreen(state: EditBookUiState) {
  TsundokuTheme { EditBookScreen(state, {}, {}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}) }
}

private val previewState =
  EditBookUiState(
    loading = false,
    isbn = "9780141441146",
    title = "Jane Eyre",
    authors = "Charlotte Brontë",
    pageCount = "532",
    chapters = listOf(ChapterRow(0, "1", "Gateshead"), ChapterRow(1, "15", ""), ChapterRow(2, "", "")),
    beingRead = true,
  )

@Preview(name = "Edit book, light", showBackground = true)
@Preview(name = "Edit book, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EditPreview() = PreviewScreen(previewState)

@Preview(name = "Edit book: problem", showBackground = true)
@Composable
private fun ProblemPreview() = PreviewScreen(previewState.copy(problem = EditProblem.ChaptersOutOfOrder))

@Preview(name = "Edit book: saved, waiting", showBackground = true)
@Composable
private fun SavedPreview() = PreviewScreen(previewState.copy(outcome = SaveOutcome.AwaitingAgreement))
