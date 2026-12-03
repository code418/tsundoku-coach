package com.agilepixel.tsundoku.ui.shelf

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.ui.theme.TsundokuTheme

/** The reader's books. Presented as what is coming up, never as a count of what is unread. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfScreen(
  /** Null while the shelf is loading. */
  books: List<ShelfBook>?,
  onAddBook: () -> Unit,
  onOpenBook: (String) -> Unit,
  onStartBook: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier,
    containerColor = MaterialTheme.colorScheme.surface,
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.shelf_title), style = MaterialTheme.typography.headlineMedium) },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
      )
    },
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = onAddBook,
        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
        text = { Text(stringResource(R.string.shelf_add_book), style = MaterialTheme.typography.labelLarge) },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      )
    },
  ) { padding ->
    if (books == null) {
      // Still loading from the copy on the phone, usually for a moment. Nothing beats a wrong "empty".
    } else if (books.isEmpty()) {
      Column(
        modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
      ) {
        Text(stringResource(R.string.shelf_empty_title), style = MaterialTheme.typography.headlineSmall)
        Text(
          stringResource(R.string.shelf_empty_body),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(books, key = { it.id }) { book -> ShelfRow(book, onClick = { onOpenBook(book.id) }, onStart = { onStartBook(book.id) }) }
      }
    }
  }
}

@Composable
private fun ShelfRow(book: ShelfBook, onClick: () -> Unit, onStart: () -> Unit) {
  val openLabel = stringResource(R.string.shelf_open_details, if (book.isUnidentified) book.id else book.title)
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerLow)
        .clickable(onClickLabel = openLabel, onClick = onClick)
        .padding(12.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    BookCover(title = book.title, coverUrl = book.coverUrl, modifier = Modifier.width(48.dp).height(72.dp))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
      if (book.isUnidentified) {
        Text(stringResource(R.string.shelf_unidentified, book.id), style = MaterialTheme.typography.titleSmall)
      } else {
        Text(book.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (book.authors.isNotBlank()) {
          Text(
            book.authors,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Spacer(Modifier.height(2.dp))
      Text(
        text =
          listOfNotNull(
              when (book.status) {
                ShelfBook.Status.Reading -> stringResource(R.string.shelf_status_reading)
                ShelfBook.Status.Finished -> stringResource(R.string.shelf_status_finished)
                ShelfBook.Status.UpNext -> null
              },
              book.pageCount?.let { pluralStringResource(R.plurals.page_count, it, it) } ?: stringResource(R.string.shelf_needs_page_count),
            )
            .joinToString(stringResource(R.string.fact_separator)),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    // A waiting book can be begun from here; one already begun is on the Today screen.
    if (book.status == ShelfBook.Status.UpNext) {
      TextButton(onClick = onStart, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.today_start_book), style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

/** A book's cover, or a plain green spine-and-board when there is no image. */
@Composable
fun BookCover(title: String, coverUrl: String?, modifier: Modifier = Modifier) {
  val shape = RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 5.dp, bottomEnd = 5.dp)
  Box(modifier = modifier.clip(shape).background(MaterialTheme.colorScheme.primary)) {
    Box(Modifier.width(5.dp).fillMaxSize().background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.35f)))
    if (coverUrl != null) {
      AsyncImage(
        model = coverUrl,
        contentDescription = stringResource(R.string.book_cover_description, title),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

private val previewBooks =
  listOf(
    ShelfBook("9780141441146", "Jane Eyre", "Charlotte Brontë", null, ShelfBook.Status.Reading, 532, true),
    ShelfBook("9780140328721", "Fantastic Mr. Fox", "Roald Dahl", null, ShelfBook.Status.UpNext, 96, false),
    ShelfBook("9780261103573", "The Fellowship of the Ring", "J. R. R. Tolkien", null, ShelfBook.Status.UpNext, null, false),
    ShelfBook("9790000000001", "9790000000001", "", null, ShelfBook.Status.UpNext, null, false),
  )

@Preview(name = "Shelf, light", showBackground = true)
@Preview(name = "Shelf, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ShelfPreview() {
  TsundokuTheme { ShelfScreen(books = previewBooks, onAddBook = {}, onOpenBook = {}, onStartBook = {}) }
}

@Preview(name = "Empty shelf, light", showBackground = true)
@Preview(name = "Empty shelf, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EmptyShelfPreview() {
  TsundokuTheme { ShelfScreen(books = emptyList(), onAddBook = {}, onOpenBook = {}, onStartBook = {}) }
}
