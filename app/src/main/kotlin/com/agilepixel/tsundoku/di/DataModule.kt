package com.agilepixel.tsundoku.di

import com.agilepixel.tsundoku.data.DataRepository
import com.agilepixel.tsundoku.data.DefaultDataRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Binds repository interfaces to their implementations. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
  @Binds @Singleton abstract fun bindDataRepository(impl: DefaultDataRepository): DataRepository
}
