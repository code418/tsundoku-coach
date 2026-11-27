package com.agilepixel.tsundoku.ui.account

import androidx.lifecycle.ViewModel
import com.agilepixel.tsundoku.core.related.ReviewService
import com.agilepixel.tsundoku.reading.ReviewPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/** Which review sites are offered when a book is finished. */
@HiltViewModel
class ReviewSettingsViewModel @Inject constructor(private val preferences: ReviewPreferences) : ViewModel() {
  val enabled: StateFlow<Set<ReviewService>> = preferences.enabled

  fun onToggle(service: ReviewService, enabled: Boolean) = preferences.setEnabled(service, enabled)
}
