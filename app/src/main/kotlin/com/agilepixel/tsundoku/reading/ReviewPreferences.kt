package com.agilepixel.tsundoku.reading

import android.content.Context
import com.agilepixel.tsundoku.core.related.ReviewService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Which book-review sites the reader wants offered when they finish a book. Kept on this phone. */
interface ReviewPreferences {
  val enabled: StateFlow<Set<ReviewService>>

  fun setEnabled(service: ReviewService, enabled: Boolean)
}

class StoredReviewPreferences(context: Context) : ReviewPreferences {
  private val store = context.getSharedPreferences("review_services", Context.MODE_PRIVATE)
  private val _enabled = MutableStateFlow(ReviewService.entries.filter { store.getBoolean(it.key, true) }.toSet())
  override val enabled: StateFlow<Set<ReviewService>> = _enabled.asStateFlow()

  override fun setEnabled(service: ReviewService, enabled: Boolean) {
    store.edit().putBoolean(service.key, enabled).apply()
    _enabled.value = if (enabled) _enabled.value + service else _enabled.value - service
  }
}
