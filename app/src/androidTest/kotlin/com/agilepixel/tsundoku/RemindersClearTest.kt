package com.agilepixel.tsundoku

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import com.agilepixel.tsundoku.remind.StoredReminders
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Signing out or deleting the account must stop reminders and forget what they knew of the reader. */
@RunWith(AndroidJUnit4::class)
class RemindersClearTest {
  private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
  private val store = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

  @After
  fun tidy() {
    StoredReminders(context).clear()
    store.edit().clear().commit()
  }

  @Test
  fun clearingStopsRemindersAndForgetsTheReader() {
    val reminders = StoredReminders(context)
    reminders.setEnabled(true)
    reminders.update(DayOfWeek.entries.toSet(), hasBookInProgress = true, lastReadDay = LocalDate.now().minusDays(2))

    reminders.clear()

    assertFalse(reminders.enabled.value)
    assertFalse("a fresh look at the setting finds it off", StoredReminders(context).enabled.value)
    assertTrue("nothing about the reader's days is kept: ${store.all}", store.all.isEmpty())
    val work = WorkManager.getInstance(context).getWorkInfosForUniqueWork("reading-reminder").get()
    assertTrue("the daily job is cancelled: $work", work.all { it.state.isFinished })
  }
}
