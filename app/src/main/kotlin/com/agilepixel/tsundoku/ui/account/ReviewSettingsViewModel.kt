package com.agilepixel.tsundoku.ui.account

import androidx.lifecycle.ViewModel
import com.agilepixel.tsundoku.core.related.ReviewService
import com.agilepixel.tsundoku.reading.ReviewPreferences
import com.agilepixel.tsundoku.remind.Reminders
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/** The reader's settings on the You screen: review sites and reading reminders. */
@HiltViewModel
class ReviewSettingsViewModel @Inject constructor(private val preferences: ReviewPreferences, private val reminders: Reminders) : ViewModel() {
  val enabled: StateFlow<Set<ReviewService>> = preferences.enabled
  val remindersOn: StateFlow<Boolean> = reminders.enabled

  fun onToggle(service: ReviewService, enabled: Boolean) = preferences.setEnabled(service, enabled)

  fun onSetReminders(enabled: Boolean) = reminders.setEnabled(enabled)
}
