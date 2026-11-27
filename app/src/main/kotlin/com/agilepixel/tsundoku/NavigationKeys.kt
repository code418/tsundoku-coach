package com.agilepixel.tsundoku

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Shelf : NavKey

@Serializable data object AddBook : NavKey

@Serializable data class EditBook(val bookId: String) : NavKey

@Serializable data object Account : NavKey
