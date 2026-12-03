package com.agilepixel.tsundoku.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.agilepixel.tsundoku.MainActivity
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.ui.theme.DarkColors
import com.agilepixel.tsundoku.ui.theme.LightColors
import java.time.LocalDate

/** The app's own colours, light and dark, so the widgets match the app and not the wallpaper. */
private val WidgetColors = ColorProviders(light = LightColors, dark = DarkColors)

private fun content(context: Context) = WidgetContent.of(StoredTodayWidgets(context).snapshot(), LocalDate.now())

/** The larger widget: today's stopping point, the book, and how far through it the reader is. */
class TodayTargetWidget : GlanceAppWidget() {
  override val sizeMode = SizeMode.Single

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val content = content(context)
    provideContent { GlanceTheme(colors = WidgetColors) { WidgetFrame(padding = 16) { TargetBody(content, detailed = true) } } }
  }
}

/** The small widget: just the page to read up to, and the book. */
class TodayPageWidget : GlanceAppWidget() {
  override val sizeMode = SizeMode.Single

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val content = content(context)
    provideContent { GlanceTheme(colors = WidgetColors) { WidgetFrame(padding = 12) { TargetBody(content, detailed = false) } } }
  }
}

class TodayTargetReceiver : RefreshingReceiver() {
  override val glanceAppWidget: GlanceAppWidget = TodayTargetWidget()
}

class TodayPageReceiver : RefreshingReceiver() {
  override val glanceAppWidget: GlanceAppWidget = TodayPageWidget()
}

/** Runs the daily refresh while at least one widget of either kind is on the home screen. */
abstract class RefreshingReceiver : GlanceAppWidgetReceiver() {
  override fun onEnabled(context: Context) {
    super.onEnabled(context)
    WidgetRefreshWorker.schedule(context)
  }

  override fun onDisabled(context: Context) {
    super.onDisabled(context)
    val manager = AppWidgetManager.getInstance(context)
    val anyLeft = listOf(TodayTargetReceiver::class.java, TodayPageReceiver::class.java).any { manager.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
    if (!anyLeft) WidgetRefreshWorker.cancel(context)
  }
}

/** A paper-toned card that opens the app when touched. */
@Composable
private fun WidgetFrame(padding: Int, content: @Composable () -> Unit) {
  Column(
    modifier =
      GlanceModifier.fillMaxSize()
        // The app's paper tone. Glance's own widget background follows a tinted colour role.
        .background(GlanceTheme.colors.surface)
        .cornerRadius(24.dp)
        .padding(padding.dp)
        .clickable(actionStartActivity<MainActivity>()),
    verticalAlignment = Alignment.CenterVertically,
    horizontalAlignment = Alignment.Start,
  ) {
    content()
  }
}

@Composable
private fun TargetBody(content: WidgetContent, detailed: Boolean) {
  val context = LocalContext.current
  val soft = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp)
  val body = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp)
  val headline = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 20.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium)
  when (content) {
    is WidgetContent.Target -> {
      // The small widget is one row high: the page and the book are all that fit.
      if (detailed) Text(context.getString(if (content.nextSession) R.string.widget_next_read_up_to else R.string.widget_read_up_to), style = soft, maxLines = 1)
      Text(
        if (content.finishesBook) context.getString(R.string.widget_the_end) else context.getString(R.string.today_target_page, content.toPage),
        style = TextStyle(color = GlanceTheme.colors.primary, fontSize = if (detailed) 34.sp else 24.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium),
        maxLines = 1,
      )
      if (content.bookTitle.isNotBlank()) Text(content.bookTitle, style = if (detailed) body else soft, maxLines = 1)
      if (detailed) {
        Spacer(GlanceModifier.height(10.dp))
        LinearProgressIndicator(
          progress = content.progress,
          modifier = GlanceModifier.fillMaxWidth().height(6.dp),
          color = GlanceTheme.colors.primary,
          backgroundColor = GlanceTheme.colors.surfaceVariant,
        )
        Spacer(GlanceModifier.height(6.dp))
        Text(context.resources.getQuantityString(R.plurals.page_count, content.pagesToRead, content.pagesToRead), style = soft, maxLines = 1)
      }
    }
    is WidgetContent.OpenForToday -> {
      if (content.bookTitle.isNotBlank()) Text(content.bookTitle, style = headline, maxLines = if (detailed) 2 else 1)
      Text(context.getString(R.string.widget_open_for_today), style = soft, maxLines = 2)
    }
    WidgetContent.NothingBeingRead -> {
      Text(context.getString(R.string.today_idle_title), style = headline, maxLines = if (detailed) 2 else 1)
      Text(context.getString(R.string.widget_choose_a_book), style = soft)
    }
    WidgetContent.NotSetUp -> {
      Text(context.getString(R.string.app_name), style = headline, maxLines = if (detailed) 2 else 1)
      Text(context.getString(R.string.widget_open_to_begin), style = soft)
    }
  }
}
