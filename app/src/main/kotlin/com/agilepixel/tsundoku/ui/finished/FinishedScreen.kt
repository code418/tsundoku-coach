package com.agilepixel.tsundoku.ui.finished

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.core.related.RelatedLink
import com.agilepixel.tsundoku.core.related.ReviewService
import com.agilepixel.tsundoku.ui.common.formatLongDate
import com.agilepixel.tsundoku.ui.theme.TsundokuTheme
import java.time.LocalDate

/** Shown after the last page of a book: the achievement, where to review it, and what could come next. */
@Composable
fun FinishedScreen(
  state: FinishedUiState,
  onOpenLink: (String) -> Unit,
  onStartBook: (String) -> Unit,
  onDone: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
    Column(
      modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
      if (state.loading) return@Column

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          if (state.title.isBlank()) stringResource(R.string.finished_title_plain) else stringResource(R.string.finished_title, state.title),
          style = MaterialTheme.typography.headlineLarge,
        )
        val facts =
          listOfNotNull(
            pluralStringResource(R.plurals.page_count, state.pages, state.pages),
            state.daysTaken?.let { pluralStringResource(R.plurals.finished_days, it, it) },
          )
        Text(facts.joinToString(" "), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
      }

      if (state.reviewLinks.isNotEmpty()) {
        Section(stringResource(R.string.finished_review_heading), stringResource(R.string.finished_review_hint)) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.reviewLinks.forEach { (service, url) ->
              OutlinedButton(onClick = { onOpenLink(url) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(service.labelRes()), style = MaterialTheme.typography.labelLarge)
              }
            }
          }
        }
      }

      Section(stringResource(R.string.finished_next_heading), if (state.nextReads.isEmpty()) stringResource(R.string.finished_no_next) else stringResource(R.string.finished_next_hint)) {
        state.nextReads.forEachIndexed { index, next ->
          if (index == 1) Text(stringResource(R.string.finished_other_heading), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Row(
            Modifier.fillMaxWidth()
              .background(if (index == 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp))
              .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(next.title.ifBlank { stringResource(R.string.shelf_unidentified, next.id) }, style = MaterialTheme.typography.titleLarge)
              val line =
                listOfNotNull(
                    next.pageCount?.let { pluralStringResource(R.plurals.page_count, it, it) },
                    next.suggestedFinish?.let { stringResource(R.string.plan_finish_by, formatLongDate(it)) },
                  )
                  .joinToString(stringResource(R.string.fact_separator))
              if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium)
            }
            Button(onClick = { onStartBook(next.id) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 48.dp)) {
              Text(stringResource(R.string.finished_start), style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }

      if (state.findingRelated || state.related.isNotEmpty()) {
        Section(stringResource(R.string.finished_related_heading), if (state.findingRelated) stringResource(R.string.finished_related_finding) else stringResource(R.string.finished_related_note)) {
          state.related.forEach { link ->
            Column(
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button) { onOpenLink(link.url) }
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              val kind = stringResource(if (link.kind == RelatedLink.Kind.Podcast) R.string.finished_kind_podcast else R.string.finished_kind_article)
              Text(
                listOf(kind, link.source).filter { it.isNotBlank() }.joinToString(stringResource(R.string.fact_separator)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(link.title, style = MaterialTheme.typography.bodyLarge)
            }
          }
        }
      }

      Button(onClick = onDone, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(stringResource(R.string.finished_done), style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Composable
private fun Section(heading: String, hint: String, content: @Composable () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(heading, style = MaterialTheme.typography.titleLarge)
    Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    content()
  }
}

internal fun ReviewService.labelRes(): Int =
  when (this) {
    ReviewService.Goodreads -> R.string.review_goodreads
    ReviewService.Hardcover -> R.string.review_hardcover
    ReviewService.StoryGraph -> R.string.review_storygraph
  }

internal val previewFinishedState =
  FinishedUiState(
    loading = false,
    title = "Jane Eyre",
    pages = 532,
    daysTaken = 31,
    readingDays = 22,
    reviewLinks = ReviewService.entries.map { it to it.urlFor("9780141441146") },
    nextReads =
      listOf(
        NextRead("a", "The Fellowship of the Ring", 576, LocalDate.of(2027, 1, 24)),
        NextRead("b", "Fantastic Mr. Fox", 96, LocalDate.of(2026, 12, 4)),
      ),
    related =
      listOf(
        RelatedLink(RelatedLink.Kind.Article, "Jane Eyre", "Wikipedia", "https://en.wikipedia.org/wiki/Jane_Eyre"),
        RelatedLink(RelatedLink.Kind.Podcast, "Jane Eyre by Charlotte Brontë", "In Our Time", "https://podcasts.apple.com/1"),
      ),
  )

@Preview(name = "Finished, light", showBackground = true, heightDp = 1100)
@Preview(name = "Finished, dark", showBackground = true, heightDp = 1100, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FinishedPreview() {
  TsundokuTheme { FinishedScreen(previewFinishedState, {}, {}, {}) }
}
