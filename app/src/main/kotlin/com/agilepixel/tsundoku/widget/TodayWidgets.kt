package com.agilepixel.tsundoku.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.books.LibraryRepository
import com.agilepixel.tsundoku.books.LibraryUnavailableException
import com.agilepixel.tsundoku.reading.ReadingRepository
import com.agilepixel.tsundoku.ui.today.TodayModel
import com.agilepixel.tsundoku.ui.today.TodayUiState
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Keeps the home screen widgets in step with the Today screen. */
interface TodayWidgets {
  /** Called whenever the Today screen is worked out afresh. */
  fun show(day: LocalDate, state: TodayUiState)

  /** Called when the reader signs out or deletes their account, so nothing of theirs stays on the home screen. */
  fun clear()
}

/** The widgets' copy of today's target, kept on this phone. */
class StoredTodayWidgets(private val context: Context) : TodayWidgets {
  private val store = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  override fun show(day: LocalDate, state: TodayUiState) {
    if (state.loading) return
    val snapshot = WidgetSnapshot.from(day, state)
    if (snapshot == snapshot()) return
    store
      .edit()
      .putString(KEY_DAY, snapshot.day.toString())
      .putString(KEY_TITLE, snapshot.bookTitle)
      .putInt(KEY_TO_PAGE, snapshot.toPage)
      .putInt(KEY_PAGES, snapshot.pagesToRead)
      .putInt(KEY_CURRENT, snapshot.currentPage)
      .putInt(KEY_PAGE_COUNT, snapshot.pageCount)
      .putBoolean(KEY_FINISHES, snapshot.finishesBook)
      .putBoolean(KEY_READING, snapshot.isReading)
      .putBoolean(KEY_NEXT_SESSION, snapshot.nextSession)
      .apply()
    redraw()
  }

  override fun clear() {
    if (!store.contains(KEY_DAY)) return
    store.edit().clear().apply()
    redraw()
  }

  internal fun snapshot(): WidgetSnapshot? {
    val day = store.getString(KEY_DAY, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    return WidgetSnapshot(
      day = day,
      bookTitle = store.getString(KEY_TITLE, "").orEmpty(),
      toPage = store.getInt(KEY_TO_PAGE, 0),
      pagesToRead = store.getInt(KEY_PAGES, 0),
      currentPage = store.getInt(KEY_CURRENT, 0),
      pageCount = store.getInt(KEY_PAGE_COUNT, 0),
      finishesBook = store.getBoolean(KEY_FINISHES, false),
      isReading = store.getBoolean(KEY_READING, false),
      nextSession = store.getBoolean(KEY_NEXT_SESSION, false),
    )
  }

  private fun redraw() {
    scope.launch {
      // With no widgets on the home screen these do nothing.
      runCatching { TodayTargetWidget().updateAll(context) }
      runCatching { TodayPageWidget().updateAll(context) }
    }
  }

  private companion object {
    const val STORE = "widgets"
    const val KEY_DAY = "day"
    const val KEY_TITLE = "title"
    const val KEY_TO_PAGE = "to_page"
    const val KEY_PAGES = "pages"
    const val KEY_CURRENT = "current_page"
    const val KEY_PAGE_COUNT = "page_count"
    const val KEY_FINISHES = "finishes_book"
    const val KEY_READING = "reading"
    const val KEY_NEXT_SESSION = "next_session"
  }
}

/** Lets the refresh job reach the app's repositories. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
  fun auth(): AuthRepository

  fun library(): LibraryRepository

  fun reading(): ReadingRepository

  fun widgets(): TodayWidgets
}

/**
 * Works out today's target once a day, just after midnight, so a widget shows the right page even
 * if the app has not been opened. It only runs while a widget is on the home screen, and reads the
 * reader's own shelf and sessions once, mostly from the copy already on the phone.
 */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
  override suspend fun doWork(): Result {
    val app = EntryPointAccessors.fromApplication(applicationContext, WidgetEntryPoint::class.java)
    val user = withTimeoutOrNull(TIMEOUT_MS) { app.auth().user.first() }
    if (user == null) {
      app.widgets().clear()
      return Result.success()
    }
    try {
      val state =
        withTimeoutOrNull(TIMEOUT_MS) {
          TodayModel.build(LocalDate.now(), app.library().shelf(user.uid).first(), app.reading().sessions(user.uid).first(), app.reading().profile(user.uid).first()).first
        }
      // If nothing could be read the widget keeps what it has; it already treats an old target with care.
      if (state != null) app.widgets().show(LocalDate.now(), state)
    } catch (e: LibraryUnavailableException) {
      // Same: try again tomorrow, never in a loop.
    }
    return Result.success()
  }

  companion object {
    private const val TIMEOUT_MS = 15_000L
    private const val WORK_NAME = "widget-refresh"

    /** Starts the daily refresh. Safe to call again; the existing schedule is kept. */
    fun schedule(context: Context) {
      val now = LocalDateTime.now()
      val justAfterMidnight = now.toLocalDate().plusDays(1).atTime(0, 10)
      val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(1, TimeUnit.DAYS).setInitialDelay(Duration.between(now, justAfterMidnight).toMinutes(), TimeUnit.MINUTES).build()
      WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
      WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
  }
}
