package com.agilepixel.tsundoku

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

// The main areas, reached from the bottom bar.

@Serializable data object Today : NavKey

@Serializable data object Shelf : NavKey

@Serializable data object Plan : NavKey

@Serializable data object Account : NavKey

// Screens opened from within an area.

@Serializable data object AddBook : NavKey

@Serializable data class EditBook(val bookId: String) : NavKey

@Serializable data class StartBook(val bookId: String) : NavKey

/** A reading session. [timed] chooses between the timer and logging pages straight away. */
@Serializable data class Session(val bookId: String, val timed: Boolean) : NavKey

/** Every session the reader has logged. */
@Serializable data object ReadingLog : NavKey

/** Shown after the last page of a book. */
@Serializable data class Finished(val bookId: String) : NavKey
