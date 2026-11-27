package com.agilepixel.tsundoku.di

import com.agilepixel.tsundoku.BuildConfig
import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.auth.FirebaseAuthRepository
import com.agilepixel.tsundoku.books.BookSource
import com.agilepixel.tsundoku.books.ChapterNameSource
import com.agilepixel.tsundoku.books.FirestoreLibraryRepository
import com.agilepixel.tsundoku.books.GoogleBooksSource
import com.agilepixel.tsundoku.books.LibraryRepository
import com.agilepixel.tsundoku.books.OpenLibraryChapterNames
import com.agilepixel.tsundoku.books.OpenLibrarySource
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton

/** Binds repository interfaces to their implementations. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
  @Binds @Singleton abstract fun bindAuthRepository(impl: FirebaseAuthRepository): AuthRepository

  @Binds @Singleton abstract fun bindLibraryRepository(impl: FirestoreLibraryRepository): LibraryRepository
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
  @Provides @Singleton fun provideChapterNameSource(): ChapterNameSource = OpenLibraryChapterNames()

  /** The outside book databases, in the order they are asked. */
  @Provides
  @Singleton
  @Named("external")
  fun provideExternalSources(): List<@JvmSuppressWildcards BookSource> =
    listOf(OpenLibrarySource(), GoogleBooksSource(BuildConfig.GOOGLE_BOOKS_API_KEY))
}
