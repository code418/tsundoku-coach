package com.agilepixel.tsundoku

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.agilepixel.tsundoku.core.pace.SessionTarget
import com.agilepixel.tsundoku.ui.today.TodayBook
import com.agilepixel.tsundoku.ui.today.TodayUiState
import com.agilepixel.tsundoku.widget.StoredTodayWidgets
import com.agilepixel.tsundoku.widget.TodayPageReceiver
import com.agilepixel.tsundoku.widget.TodayTargetReceiver
import java.time.LocalDate
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A helper for looking at the home screen widgets, not a test. It gives the widgets sample data
 * and asks the launcher to add them; accept the two prompts and look at the home screen. Skipped
 * unless asked for:
 *
 *   adb shell am instrument -w -e class com.agilepixel.tsundoku.WidgetPreviewHelper -e showWidgets true \
 *     com.agilepixel.tsundoku.test/androidx.test.runner.AndroidJUnitRunner
 */
@RunWith(AndroidJUnit4::class)
class WidgetPreviewHelper {
  @Test
  fun askTheLauncherToAddBothWidgetsWithSampleData() {
    assumeTrue(InstrumentationRegistry.getArguments().getString("showWidgets") == "true")
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val today = LocalDate.now()
    val book = TodayBook("b", "Jane Eyre", "Charlotte Brontë", null, 532, 162, SessionTarget(162, 184), today.plusDays(15))
    StoredTodayWidgets(context).show(today, TodayUiState(loading = false, reading = listOf(book)))

    val manager = AppWidgetManager.getInstance(context)
    val which = InstrumentationRegistry.getArguments().getString("widget")
    val receiver = if (which == "page") TodayPageReceiver::class.java else TodayTargetReceiver::class.java
    manager.requestPinAppWidget(ComponentName(context, receiver), null, null)
    Thread.sleep(1500)
  }
}
