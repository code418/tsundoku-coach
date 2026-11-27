package com.agilepixel.tsundoku.di

import com.agilepixel.tsundoku.auth.AuthRepository
import com.agilepixel.tsundoku.auth.FirebaseAuthRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Binds repository interfaces to their implementations. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
  @Binds @Singleton abstract fun bindAuthRepository(impl: FirebaseAuthRepository): AuthRepository
}

/** Hands out the Firebase services the repositories are built on. */
@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {
  @Provides @Singleton fun provideFirebaseAuth(): FirebaseAuth = Firebase.auth
}
