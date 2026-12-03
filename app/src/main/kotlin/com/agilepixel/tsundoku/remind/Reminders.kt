package com.agilepixel.tsundoku.remind

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.agilepixel.tsundoku.MainActivity
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.core.remind.ReminderFacts
import com.agilepixel.tsundoku.core.remind.ReminderPolicy
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Switching reading reminders on and off, and telling them what the reader has been doing. */
interface Reminders {
  val enabled: StateFlow<Boolean>

  fun setEnabled(enabled: Boolean)

  /**
   * Keeps the reminder's picture of the reader up to date. Called whenever the Today screen
   * recalculates, so a reminder never needs the network to decide whether to appear.
   */
  fun update(readingDays: Set<DayOfWeek>, hasBookInProgress: Boolean, lastReadDay: LocalDate?)

  /**
   * Called when the reader signs out or deletes their account: reminders stop, and what they knew
   * of the reader's days is forgotten, so nobody is invited to read by a phone that is signed out.
   */
  fun clear()
}

/** Reminder settings and state, kept on this phone, with the daily check scheduled through WorkManager. */
class StoredReminders(private val context: Context) : Reminders {
  private val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
  private val _enabled = MutableStateFlow(store.getBoolean(KEY_ENABLED, false))
  override val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

  override fun setEnabled(enabled: Boolean) {
    store.edit().putBoolean(KEY_ENABLED, enabled).putInt(KEY_UNANSWERED, 0).apply()
    _enabled.value = enabled
    val work = WorkManager.getInstance(context)
    if (enabled) {
      // Once a day, first at the next reminder hour. The worker decides each day whether to speak.
      val now = LocalDateTime.now()
      val next = now.toLocalDate().atTime(REMINDER_HOUR, 0).let { if (it.isAfter(now)) it else it.plusDays(1) }
      val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES).build()
      work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    } else {
      work.cancelUniqueWork(WORK_NAME)
    }
  }

  override fun update(readingDays: Set<DayOfWeek>, hasBookInProgress: Boolean, lastReadDay: LocalDate?) {
    val previous = store.getString(KEY_LAST_READ, null)
    val edit = store.edit().putString(KEY_DAYS, readingDays.joinToString(",") { it.value.toString() }).putBoolean(KEY_HAS_BOOK, hasBookInProgress).putString(KEY_LAST_READ, lastReadDay?.toString())
    // The reader has read since the last reminder: start counting unanswered reminders afresh.
    if (lastReadDay?.toString() != previous) edit.putInt(KEY_UNANSWERED, 0)
    edit.apply()
  }

  override fun clear() {
    store.edit().clear().apply()
    _enabled.value = false
    WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
  }

  internal fun facts(today: LocalDate) =
    ReminderFacts(
      enabled = store.getBoolean(KEY_ENABLED, false),
      today = today,
      readingDays = store.getString(KEY_DAYS, "").orEmpty().split(",").mapNotNull { it.toIntOrNull()?.takeIf { n -> n in 1..7 }?.let(DayOfWeek::of) }.toSet(),
      hasBookInProgress = store.getBoolean(KEY_HAS_BOOK, false),
      lastReadDay = store.getString(KEY_LAST_READ, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
      remindersSinceLastRead = store.getInt(KEY_UNANSWERED, 0),
    )

  internal fun countReminderShown() = store.edit().putInt(KEY_UNANSWERED, store.getInt(KEY_UNANSWERED, 0) + 1).apply()

  private companion object {
    const val STORE = "reminders"
    const val KEY_ENABLED = "enabled"
    const val KEY_DAYS = "reading_days"
    const val KEY_HAS_BOOK = "has_book"
    const val KEY_LAST_READ = "last_read"
    const val KEY_UNANSWERED = "unanswered"
    const val WORK_NAME = "reading-reminder"

    /** Early evening. A fixed time for now; a setting can come later. */
    const val REMINDER_HOUR = 19
  }
}

/** Runs once a day and shows the reminder if [ReminderPolicy] says today is a day for one. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
  override suspend fun doWork(): Result {
    val reminders = StoredReminders(applicationContext)
    if (!ReminderPolicy.shouldRemind(reminders.facts(LocalDate.now()))) return Result.success()
    if (ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return Result.success()

    val manager = NotificationManagerCompat.from(applicationContext)
    manager.createNotificationChannel(
      NotificationChannel(CHANNEL, applicationContext.getString(R.string.reminder_channel_name), NotificationManager.IMPORTANCE_LOW).apply {
        description = applicationContext.getString(R.string.reminder_channel_description)
      }
    )
    val open = PendingIntent.getActivity(applicationContext, 0, Intent(applicationContext, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val notification =
      NotificationCompat.Builder(applicationContext, CHANNEL)
        .setSmallIcon(R.drawable.ic_bookmark)
        .setContentTitle(applicationContext.getString(R.string.reminder_title))
        .setContentText(applicationContext.getString(R.string.reminder_text))
        .setContentIntent(open)
        .setAutoCancel(true)
        .build()
    manager.notify(NOTIFICATION_ID, notification)
    reminders.countReminderShown()
    return Result.success()
  }

  private companion object {
    const val CHANNEL = "reading-reminders"
    const val NOTIFICATION_ID = 1
  }
}
