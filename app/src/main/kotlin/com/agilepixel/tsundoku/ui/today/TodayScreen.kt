package com.agilepixel.tsundoku.ui.today

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.books.ShelfBook
import com.agilepixel.tsundoku.core.pace.SessionTarget
import com.agilepixel.tsundoku.ui.common.formatLongDate
import com.agilepixel.tsundoku.ui.common.fullName
import com.agilepixel.tsundoku.ui.common.narrowName
import com.agilepixel.tsundoku.ui.shelf.BookCover
import com.agilepixel.tsundoku.ui.theme.TsundokuTheme
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * The home screen: for each book being read, how far to read this session. Everything on it
 * looks forward or celebrates; nothing reports what was not done.
 */
@Composable
fun TodayScreen(
  state: TodayUiState,
  today: LocalDate,
  onStartSession: (String) -> Unit,
  onLogPages: (String) -> Unit,
  onChangePlan: (String) -> Unit,
  onOpenBook: (String) -> Unit,
  onOpenLog: () -> Unit,
  onStartBook: (String) -> Unit,
  onOpenShelf: () -> Unit,
  onAddBook: () -> Unit,
  modifier: Modifier = Modifier,
) {
  // Surface sets the text colour for everything inside; a bare background would leave text black in dark mode.
  Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
  Column(
    modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(formatLongDate(today), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(stringResource(R.string.today_title), style = MaterialTheme.typography.headlineLarge)
    }

    if (state.loading) return@Column

    state.reading.forEach { book -> ReadingBook(book, onStartSession = { onStartSession(book.id) }, onLogPages = { onLogPages(book.id) }, onChangePlan = { onChangePlan(book.id) }, onOpenBook = { onOpenBook(book.id) }) }

    if (state.reading.isEmpty()) {
      Idle(state, onStartBook, onOpenShelf, onAddBook)
    } else {
      Week(state, onOpenLog)
    }
  }  }
}

@Composable
private fun ReadingBook(book: TodayBook, onStartSession: () -> Unit, onLogPages: () -> Unit, onChangePlan: () -> Unit, onOpenBook: () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
      BookCover(title = book.title, coverUrl = book.coverUrl, modifier = Modifier.width(44.dp).height(64.dp))
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(book.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val facts = listOfNotNull(
          book.authors.takeIf { it.isNotBlank() },
          if (book.currentChapter != null && book.chapterCount != null) stringResource(R.string.today_chapter_of, book.currentChapter, book.chapterCount) else null,
        )
        if (facts.isNotEmpty()) {
          Text(facts.joinToString(stringResource(R.string.fact_separator)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }

    Column(
      modifier =
        Modifier.padding(horizontal = 16.dp)
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(18.dp))
          .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
          .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Once the book has been read today, celebrate that and look ahead to the next session.
      val readToday = book.pagesReadToday > 0
      if (readToday) {
        Text(
          pluralStringResource(R.plurals.today_read_today, book.pagesReadToday, book.pagesReadToday),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          stringResource(if (readToday) R.string.today_next_target_label else R.string.today_target_label),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(R.string.today_target_page, book.target.toPage), style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
        Text(targetFacts(book.target), style = MaterialTheme.typography.bodyMedium)
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val description =
          stringResource(
            if (readToday) R.string.today_progress_description_next else R.string.today_progress_description,
            book.currentPage,
            book.pageCount,
            book.target.toPage,
          )
        PageEdgeProgress(
          read = book.currentPage / book.pageCount.toFloat(),
          target = book.target.toPage / book.pageCount.toFloat(),
          modifier = Modifier.fillMaxWidth().height(26.dp).semantics { contentDescription = description },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(stringResource(R.string.today_position, book.currentPage), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text(pluralStringResource(R.plurals.page_count, book.pageCount, book.pageCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = onStartSession, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
          Text(stringResource(R.string.today_start_session), style = MaterialTheme.typography.labelLarge)
        }
        OutlinedButton(onClick = onLogPages, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 52.dp)) {
          Text(stringResource(R.string.today_log_pages), style = MaterialTheme.typography.labelLarge)
        }
      }
    }

    Column(Modifier.padding(horizontal = 24.dp)) {
      Text(
        stringResource(R.string.today_finish_date, formatLongDate(book.finishBy)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      TextButton(onClick = onChangePlan, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.today_change_plan), style = MaterialTheme.typography.labelLarge)
      }
      TextButton(onClick = onOpenBook, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.today_book_details), style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

/** "The end of chapter 14 · 22 pages · about 30 min". */
@Composable
private fun targetFacts(target: SessionTarget): String =
  listOfNotNull(
      when {
        target.finishesBook -> stringResource(R.string.today_target_book_end)
        target.chapterNumber != null -> stringResource(R.string.today_target_chapter_end, target.chapterNumber!!)
        else -> null
      },
      pluralStringResource(R.plurals.page_count, target.pages, target.pages),
      target.estimatedMinutes?.let { pluralStringResource(R.plurals.about_minutes, it, it) },
    )
    .joinToString(stringResource(R.string.fact_separator))

/**
 * Progress drawn as the edge of a book's pages with a bookmark at today's stopping point. The
 * app's own motif, used instead of the rings that fitness apps are known for.
 */
@Composable
private fun PageEdgeProgress(read: Float, target: Float, modifier: Modifier = Modifier) {
  val track = MaterialTheme.colorScheme.outlineVariant
  val done = MaterialTheme.colorScheme.primary
  val today = MaterialTheme.colorScheme.primaryContainer
  val bookmark = MaterialTheme.colorScheme.secondary
  val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
  Canvas(modifier) {
    val barTop = size.height * 0.4f
    val barHeight = size.height * 0.38f
    // In right-to-left languages the book fills from the right.
    fun x(fraction: Float) = if (rightToLeft) size.width * (1 - fraction) else size.width * fraction
    fun bar(from: Float, to: Float, color: androidx.compose.ui.graphics.Color) {
      val left = minOf(x(from), x(to))
      drawRect(color, topLeft = Offset(left, barTop), size = Size(kotlin.math.abs(x(to) - x(from)), barHeight))
    }
    bar(0f, 1f, track)
    bar(read.coerceIn(0f, 1f), target.coerceIn(0f, 1f), today)
    bar(0f, read.coerceIn(0f, 1f), done)
    val markWidth = 12.dp.toPx()
    val centre = x(target.coerceIn(0f, 1f)).coerceIn(markWidth / 2, size.width - markWidth / 2)
    val markHeight = size.height * 0.92f
    drawPath(
      Path().apply {
        moveTo(centre - markWidth / 2, 0f)
        lineTo(centre + markWidth / 2, 0f)
        lineTo(centre + markWidth / 2, markHeight)
        lineTo(centre, markHeight * 0.76f)
        lineTo(centre - markWidth / 2, markHeight)
        close()
      },
      bookmark,
    )
  }
}

@Composable
private fun Week(state: TodayUiState, onOpenLog: () -> Unit) {
  Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
      Text(stringResource(R.string.today_week_heading), style = MaterialTheme.typography.titleMedium)
      if (state.pagesThisWeek > 0) {
        Text(
          pluralStringResource(R.plurals.today_week_pages, state.pagesThisWeek, state.pagesThisWeek),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    val tallest = state.week.maxOfOrNull { maxOf(it.pagesRead, it.pagesPlanned) }?.coerceAtLeast(1) ?: 1
    Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
      state.week.forEach { day -> DayBar(day, tallest, Modifier.weight(1f)) }
    }
    if (state.typicalPagesNow != null && state.typicalPagesAtStart != null) {
      Text(pluralStringResource(R.plurals.today_growth, state.typicalPagesNow, state.typicalPagesNow, state.typicalPagesAtStart), style = MaterialTheme.typography.bodyMedium)
    }
    TextButton(onClick = onOpenLog, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) {
      Text(stringResource(R.string.log_open), style = MaterialTheme.typography.labelLarge)
    }
  }
}

/** One day: a solid bar for pages read, an outline for pages planned, and nothing at all for a day off. */
@Composable
private fun DayBar(day: WeekDay, tallest: Int, modifier: Modifier = Modifier) {
  val name = day.day.fullName()
  val description =
    when {
      day.pagesRead > 0 -> pluralStringResource(R.plurals.week_day_read, day.pagesRead, day.pagesRead, name)
      day.pagesPlanned > 0 -> pluralStringResource(R.plurals.week_day_planned, day.pagesPlanned, day.pagesPlanned, name)
      else -> name
    }
  Column(
    modifier = modifier.fillMaxSize().clearAndSetSemantics { contentDescription = description },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
  ) {
    val shape = RoundedCornerShape(4.dp)
    val pages = maxOf(day.pagesRead, day.pagesPlanned)
    val barHeight = if (pages == 0) 2.dp else (80 * pages / tallest).coerceAtLeast(6).dp
    Box(
      Modifier.fillMaxWidth()
        .height(barHeight)
        .then(
          when {
            day.pagesRead > 0 -> Modifier.background(MaterialTheme.colorScheme.primary, shape)
            day.isToday -> Modifier.background(MaterialTheme.colorScheme.secondaryContainer, shape).border(2.dp, MaterialTheme.colorScheme.secondary, shape)
            day.pagesPlanned > 0 -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, shape)
            else -> Modifier.background(MaterialTheme.colorScheme.outlineVariant)
          }
        )
    )
    Text(
      day.day.narrowName(),
      style = MaterialTheme.typography.labelSmall,
      fontWeight = if (day.isToday) FontWeight.Bold else null,
      color = if (day.isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun Idle(state: TodayUiState, onStartBook: (String) -> Unit, onOpenShelf: () -> Unit, onAddBook: () -> Unit) {
  Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.today_idle_title), style = MaterialTheme.typography.headlineSmall)
    Text(
      stringResource(if (state.shelfIsEmpty) R.string.today_idle_no_books else R.string.today_idle_body),
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (state.readyToStart.isNotEmpty()) {
      Text(stringResource(R.string.today_ready_heading), style = MaterialTheme.typography.titleMedium)
      state.readyToStart.take(3).forEach { book ->
        Row(
          Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp)).padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          BookCover(title = book.title, coverUrl = book.coverUrl, modifier = Modifier.width(36.dp).height(54.dp))
          Column(Modifier.weight(1f)) {
            Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            book.pageCount?.let {
              Text(pluralStringResource(R.plurals.page_count, it, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
          Button(onClick = { onStartBook(book.id) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.today_start_book), style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }
    if (state.shelfIsEmpty) {
      Button(onClick = onAddBook, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(R.string.shelf_add_book), style = MaterialTheme.typography.labelLarge)
      }
    } else {
      TextButton(onClick = onOpenShelf, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.today_open_shelf), style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

internal val previewToday: LocalDate = LocalDate.of(2026, 11, 27)

internal val previewTodayState =
  TodayUiState(
    loading = false,
    reading =
      listOf(
        TodayBook(
          id = "9780141441146",
          title = "Jane Eyre",
          authors = "Charlotte Brontë",
          coverUrl = null,
          pageCount = 532,
          currentPage = 162,
          target = SessionTarget(fromPage = 162, toPage = 184, chapterNumber = 14, estimatedMinutes = 30),
          finishBy = LocalDate.of(2026, 12, 13),
          currentChapter = 14,
          chapterCount = 38,
        )
      ),
    shelfIsEmpty = false,
    week =
      listOf(12 to 0, 0 to 0, 14 to 0, 0 to 0, 0 to 22, 0 to 40, 0 to 36).mapIndexed { index, (read, planned) ->
        WeekDay(DayOfWeek.of(index + 1), read, planned, isToday = index == 4)
      },
    pagesThisWeek = 26,
    typicalPagesNow = 24,
    typicalPagesAtStart = 15,
  )

/** The same day after a session that reached the stopping point. */
internal val previewReadTodayState =
  previewTodayState.copy(
    reading =
      previewTodayState.reading.map {
        it.copy(currentPage = 184, target = SessionTarget(fromPage = 184, toPage = 206, chapterNumber = 15, estimatedMinutes = 30), currentChapter = 15, pagesReadToday = 22)
      },
    week = previewTodayState.week.map { if (it.isToday) it.copy(pagesRead = 22, pagesPlanned = 0) else it },
    pagesThisWeek = 48,
  )

internal val previewIdleState =
  TodayUiState(
    loading = false,
    shelfIsEmpty = false,
    readyToStart =
      listOf(
        ShelfBook("9780140328721", "Fantastic Mr. Fox", "Roald Dahl", null, ShelfBook.Status.UpNext, 96, false),
        ShelfBook("9780141441146", "Jane Eyre", "Charlotte Brontë", null, ShelfBook.Status.UpNext, 532, true),
      ),
  )

@Preview(name = "Today, light", showBackground = true)
@Preview(name = "Today, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TodayPreview() {
  TsundokuTheme { TodayScreen(previewTodayState, previewToday, {}, {}, {}, {}, {}, {}, {}, {}) }
}

@Preview(name = "Today, read today, light", showBackground = true)
@Preview(name = "Today, read today, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReadTodayPreview() {
  TsundokuTheme { TodayScreen(previewReadTodayState, previewToday, {}, {}, {}, {}, {}, {}, {}, {}) }
}

@Preview(name = "Today, nothing started", showBackground = true)
@Composable
private fun IdlePreview() {
  TsundokuTheme { TodayScreen(previewIdleState, previewToday, {}, {}, {}, {}, {}, {}, {}, {}) }
}
