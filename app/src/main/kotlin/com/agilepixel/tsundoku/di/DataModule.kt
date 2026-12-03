package com.agilepixel.tsundoku.di

import android.content.Context
import android.os.SystemClock
import com.agilepixel.tsundoku.BuildConfig
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.auth.FirebaseAuthRepository
import com.agilepixel.tsundoku.auth.FirestoreReaderDataEraser
import com.agilepixel.tsundoku.auth.ReaderDataEraser
import com.agilepixel.tsundoku.books.BookSource
import com.agilepixel.tsundoku.books.ChapterNameSource
import com.agilepixel.tsundoku.books.FirestoreLibraryRepository
import com.agilepixel.tsundoku.books.FreeRelatedSource
import com.agilepixel.tsundoku.books.GoogleBooksSource
import com.agilepixel.tsundoku.books.LibraryRepository
import com.agilepixel.tsundoku.books.OpenLibraryChapterNames
import com.agilepixel.tsundoku.books.OpenLibrarySource
import com.agilepixel.tsundoku.books.RelatedSource
import com.agilepixel.tsundoku.reading.FirestoreReadingRepository
import com.agilepixel.tsundoku.reading.ReadingRepository
import com.agilepixel.tsundoku.reading.ReviewPreferences
import com.agilepixel.tsundoku.reading.StoredReviewPreferences
import com.agilepixel.tsundoku.related.FirestoreFlagRepository
import com.agilepixel.tsundoku.related.FlagRepository
import com.agilepixel.tsundoku.related.GeminiRelatedAdvisor
import com.agilepixel.tsundoku.related.RelatedAdvisor
import com.agilepixel.tsundoku.remind.Reminders
import com.agilepixel.tsundoku.remind.StoredReminders
import com.agilepixel.tsundoku.widget.StoredTodayWidgets
import com.agilepixel.tsundoku.widget.TodayWidgets
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import com.agilepixel.tsundoku.reading.SessionClock
import com.agilepixel.tsundoku.reading.Today
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import javax.inject.Named
import javax.inject.Singleton

/** Binds repository interfaces to their implementations. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
  @Binds @Singleton abstract fun bindAuthRepository(impl: FirebaseAuthRepository): AuthRepository

  @Binds @Singleton abstract fun bindReaderDataEraser(impl: FirestoreReaderDataEraser): ReaderDataEraser

  @Binds @Singleton abstract fun bindLibraryRepository(impl: FirestoreLibraryRepository): LibraryRepository

  @Binds @Singleton abstract fun bindReadingRepository(impl: FirestoreReadingRepository): ReadingRepository

  @Binds @Singleton abstract fun bindRelatedAdvisor(impl: GeminiRelatedAdvisor): RelatedAdvisor

  @Binds @Singleton abstract fun bindFlagRepository(impl: FirestoreFlagRepository): FlagRepository
}

/** Hands out the Firebase services the repositories are built on. */
@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {
  @Provides @Singleton fun provideFirebaseAuth(): FirebaseAuth = Firebase.auth

  @Provides @Singleton fun provideFirestore(): FirebaseFirestore = Firebase.firestore
}

@Module
@InstallIn(SingletonComponent::class)
object BookSourcesModule {
  /** Today's date for the reader, read fresh each time so the app is right after midnight. */
  @Provides fun provideToday(): Today = Today { LocalDate.now() }

  /** Keeps counting while the phone sleeps, so a session timed with the screen off is right. */
  @Provides fun provideSessionClock(): SessionClock = SessionClock { SystemClock.elapsedRealtime() }

  @Provides @Singleton fun provideChapterNameSource(): ChapterNameSource = OpenLibraryChapterNames()

  @Provides @Singleton fun provideRelatedSource(): RelatedSource = FreeRelatedSource()

  @Provides @Singleton fun provideTodayWidgets(@ApplicationContext context: Context): TodayWidgets = StoredTodayWidgets(context)

  @Provides @Singleton fun provideReminders(@ApplicationContext context: Context): Reminders = StoredReminders(context)

  @Provides
  @Singleton
  fun provideReviewPreferences(@ApplicationContext context: Context): ReviewPreferences = StoredReviewPreferences(context)

  /** The outside book databases, in the order they are asked. */
  @Provides
  @Singleton
  @Named("external")
  fun provideExternalSources(): List<@JvmSuppressWildcards BookSource> =
    listOf(OpenLibrarySource(), GoogleBooksSource(BuildConfig.GOOGLE_BOOKS_API_KEY))
}
