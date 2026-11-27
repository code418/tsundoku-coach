package com.agilepixel.tsundoku.ui.addbook

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.books.FoundBook
import com.agilepixel.tsundoku.core.book.BookDetails
import com.agilepixel.tsundoku.core.book.Isbn
import com.agilepixel.tsundoku.ui.shelf.BookCover
import com.agilepixel.tsundoku.ui.theme.TsundokuTheme

/**
 * Scan a barcode or type an ISBN, confirm the book, and add it to "Up next". The camera stays
 * open between books so a whole pile can be added in one visit.
 *
 * [camera] is a slot so previews and tests can show the screen without a real camera.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBookScreen(
  state: AddBookUiState,
  onBack: () -> Unit,
  onTypedIsbnChange: (String) -> Unit,
  onSubmitTypedIsbn: () -> Unit,
  onStartPageChange: (String) -> Unit,
  onAddToShelf: () -> Unit,
  onDismiss: () -> Unit,
  onRetryLookup: () -> Unit,
  modifier: Modifier = Modifier,
  camera: @Composable (Modifier) -> Unit,
) {
  Scaffold(
    modifier = modifier,
    containerColor = MaterialTheme.colorScheme.surface,
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.add_title), style = MaterialTheme.typography.headlineSmall) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.add_back))
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
      )
    },
  ) { padding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      camera(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp)))

      when (val phase = state.phase) {
        AddBookPhase.Ready,
        AddBookPhase.NotAnIsbn ->
          TypedIsbn(
            text = state.typedIsbn,
            notAnIsbn = phase == AddBookPhase.NotAnIsbn,
            onChange = onTypedIsbnChange,
            onSubmit = onSubmitTypedIsbn,
          )
        is AddBookPhase.Looking -> Card { Looking() }
        is AddBookPhase.Found -> Card { FoundBookCard(phase, state.startPage, onStartPageChange, onAddToShelf, onDismiss) }
        is AddBookPhase.Offline -> Card { OfflineCard(onRetryLookup, onDismiss) }
      }

      if (state.added.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            pluralStringResource(R.plurals.add_added_count, state.added.size, state.added.size),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          state.added.take(5).forEach { title ->
            Text(
              stringResource(R.string.add_added, title),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TypedIsbn(text: String, notAnIsbn: Boolean, onChange: (String) -> Unit, onSubmit: () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
      OutlinedTextField(
        value = text,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.add_isbn_label)) },
        singleLine = true,
        isError = notAnIsbn,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        modifier = Modifier.weight(1f),
      )
      Button(onClick = onSubmit, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 52.dp)) {
        Text(stringResource(R.string.add_isbn_look_up), style = MaterialTheme.typography.labelLarge)
      }
    }
    if (notAnIsbn) {
      Text(
        stringResource(R.string.add_not_an_isbn),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(18.dp))
        .padding(20.dp)
  ) {
    content()
  }
}

@Composable
private fun Looking() {
  Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(modifier = Modifier.width(24.dp).height(24.dp), strokeWidth = 3.dp)
    Text(stringResource(R.string.add_looking), style = MaterialTheme.typography.bodyLarge)
  }
}

@Composable
private fun FoundBookCard(
  phase: AddBookPhase.Found,
  startPage: String,
  onStartPageChange: (String) -> Unit,
  onAddToShelf: () -> Unit,
  onDismiss: () -> Unit,
) {
  val book = phase.book.details
  Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    if (book.isEmpty) {
      Text(stringResource(R.string.add_unknown_title), style = MaterialTheme.typography.titleLarge)
      Text(stringResource(R.string.add_unknown_body, book.isbn.isbn13), style = MaterialTheme.typography.bodyMedium)
    } else {
      Text(
        stringResource(R.string.add_found_question),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        BookCover(title = book.title.orEmpty(), coverUrl = book.coverUrl, modifier = Modifier.width(64.dp).height(96.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(book.title ?: book.isbn.isbn13, style = MaterialTheme.typography.headlineSmall)
          if (book.authors.isNotEmpty()) {
            Text(book.authors.joinToString(stringResource(R.string.author_separator)), style = MaterialTheme.typography.bodyLarge)
          }
          Text(
            listOfNotNull(
                book.pageCount?.let { pluralStringResource(R.plurals.page_count, it, it) } ?: stringResource(R.string.add_found_no_pages),
                stringResource(R.string.add_found_chapters).takeIf { book.chapters.isNotEmpty() },
              )
              .joinToString(stringResource(R.string.fact_separator)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    if (phase.saveFailed) {
      Text(
        stringResource(R.string.add_save_failed),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier =
          Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp)).padding(12.dp),
      )
    }

    if (phase.alreadyOnShelf) {
      Text(stringResource(R.string.add_already_on_shelf), style = MaterialTheme.typography.bodyLarge)
      OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(R.string.add_close), style = MaterialTheme.typography.labelLarge)
      }
    } else {
      // For a book the reader has already begun, so pacing starts from where they are.
      OutlinedTextField(
        value = startPage,
        onValueChange = onStartPageChange,
        label = { Text(stringResource(R.string.add_start_page_label)) },
        supportingText = {
          Text(stringResource(if (phase.startPageBeyondEnd) R.string.add_start_page_beyond_end else R.string.add_start_page_hint))
        },
        isError = phase.startPageBeyondEnd,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
      )
      Button(
        onClick = onAddToShelf,
        enabled = !phase.saving,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
      ) {
        Text(
          stringResource(if (phase.saving) R.string.add_saving else R.string.add_to_up_next),
          style = MaterialTheme.typography.labelLarge,
        )
      }
      TextButton(onClick = onDismiss, enabled = !phase.saving, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(R.string.add_not_this), style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Composable
private fun OfflineCard(onRetry: () -> Unit, onDismiss: () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(stringResource(R.string.add_offline_title), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.add_offline_body), style = MaterialTheme.typography.bodyMedium)
    Button(onClick = onRetry, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
      Text(stringResource(R.string.add_try_again), style = MaterialTheme.typography.labelLarge)
    }
    TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
      Text(stringResource(R.string.add_close), style = MaterialTheme.typography.labelLarge)
    }
  }
}

/**
 * The camera area of the add-book screen: the live scanner once the reader has allowed the camera,
 * and before that a short explanation with a button to allow it.
 */
@Composable
fun ScannerOrPermission(onBarcode: (String) -> Unit, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  var granted by remember {
    mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
  }
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

  if (granted) {
    Box(modifier) {
      BarcodeCamera(onBarcode = onBarcode, modifier = Modifier.fillMaxSize())
      Text(
        stringResource(R.string.add_camera_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.inverseOnSurface,
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.75f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
      )
    }
  } else {
    CameraPermissionPrompt(onAllow = { launcher.launch(Manifest.permission.CAMERA) }, modifier = modifier)
  }
}

@Composable
private fun CameraPermissionPrompt(onAllow: () -> Unit, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
  ) {
    Text(stringResource(R.string.add_camera_why), style = MaterialTheme.typography.bodyMedium)
    Button(onClick = onAllow, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 48.dp)) {
      Text(stringResource(R.string.add_camera_allow), style = MaterialTheme.typography.labelLarge)
    }
  }
}

private val previewIsbn = Isbn.parse("9780141441146")!!
private val previewFound =
  AddBookPhase.Found(
    FoundBook(BookDetails(previewIsbn, title = "Jane Eyre", authors = listOf("Charlotte Brontë"), pageCount = 532), inCatalogue = false),
    alreadyOnShelf = false,
  )

@Composable
private fun PreviewScreen(state: AddBookUiState) {
  TsundokuTheme {
    AddBookScreen(
      state = state,
      onBack = {},
      onTypedIsbnChange = {},
      onSubmitTypedIsbn = {},
      onStartPageChange = {},
      onAddToShelf = {},
      onDismiss = {},
      onRetryLookup = {},
      camera = { CameraPermissionPrompt(onAllow = {}, modifier = it) },
    )
  }
}

@Preview(name = "Add book: found, light", showBackground = true)
@Preview(name = "Add book: found, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FoundPreview() = PreviewScreen(AddBookUiState(phase = previewFound, added = listOf("Fantastic Mr. Fox")))

@Preview(name = "Add book: ready", showBackground = true)
@Composable
private fun ReadyPreview() = PreviewScreen(AddBookUiState())

@Preview(name = "Add book: not found", showBackground = true)
@Composable
private fun UnknownPreview() =
  PreviewScreen(AddBookUiState(phase = AddBookPhase.Found(FoundBook(BookDetails(previewIsbn), inCatalogue = false), alreadyOnShelf = false)))

@Preview(name = "Add book: offline", showBackground = true)
@Composable
private fun OfflinePreview() = PreviewScreen(AddBookUiState(phase = AddBookPhase.Offline(previewIsbn)))
