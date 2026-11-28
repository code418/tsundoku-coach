package com.agilepixel.tsundoku

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.agilepixel.tsundoku.remind.ReminderWorker
import com.agilepixel.tsundoku.remind.StoredReminders
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the daily reminder job for real and looks at what reaches the notification shade.
 *
 * Skipped unless the app is already allowed to show notifications, which the normal test run does
 * not arrange. To run it: install both packages with `adb install -r`, then
 *
 *   adb shell pm grant com.agilepixel.tsundoku android.permission.POST_NOTIFICATIONS
 *   adb shell am instrument -w -e class com.agilepixel.tsundoku.ReminderWorkerTest \
 *     com.agilepixel.tsundoku.test/androidx.test.runner.AndroidJUnitRunner
 */
@RunWith(AndroidJUnit4::class)
class ReminderWorkerTest {
  private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
  private val shade = context.getSystemService(NotificationManager::class.java)
  private val store = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
  private val everyDay = DayOfWeek.entries.toSet()

  @Before
  fun allowNotifications() {
    // A test cannot grant this to the app by itself on Android 17, so it is granted from outside.
    assumeTrue("Needs notifications allowed", ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    clear()
  }

  @After
  fun clear() {
    store.edit().clear().commit()
    shade.cancelAll()
  }

  private fun runTheJob() = runBlocking { TestListenableWorkerBuilder<ReminderWorker>(context).build().doWork() }

  /** The shade is updated a moment after a notification is posted or cleared. */
  private fun shown(): List<String?> {
    Thread.sleep(700)
    return shade.activeNotifications.map { it.notification.extras.getString("android.title") }
  }

  @Test
  fun aReminderAppearsOnAReadingDayWithABookOnTheGo() {
    // Stored directly, so no daily job is scheduled on the test phone.
    store.edit().putBoolean("enabled", true).commit()
    StoredReminders(context).update(everyDay, hasBookInProgress = true, lastReadDay = LocalDate.now().minusDays(2))

    assertEquals(ListenableWorker.Result.success(), runTheJob())

    assertEquals(listOf(context.getString(R.string.reminder_title)), shown())
  }

  @Test
  fun nothingAppearsWhenRemindersAreOffOrTheReaderHasReadToday() {
    StoredReminders(context).update(everyDay, hasBookInProgress = true, lastReadDay = LocalDate.now().minusDays(2))
    runTheJob()
    assertEquals("off by default", emptyList<String>(), shown())

    store.edit().putBoolean("enabled", true).commit()
    StoredReminders(context).update(everyDay, hasBookInProgress = true, lastReadDay = LocalDate.now())
    runTheJob()
    assertEquals("already read today", emptyList<String>(), shown())
  }

  @Test
  fun afterThreeUnansweredRemindersItGoesQuiet() {
    store.edit().putBoolean("enabled", true).commit()
    StoredReminders(context).update(everyDay, hasBookInProgress = true, lastReadDay = LocalDate.now().minusDays(9))

    repeat(3) {
      runTheJob()
      assertEquals(1, shown().size)
      shade.cancelAll()
      Thread.sleep(700)
    }
    runTheJob()

    assertEquals("the fourth is not shown", emptyList<String>(), shown())
  }
}
