package com.agilepixel.tsundoku

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class TsundokuApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    // Must run before any other Firebase call so every request carries an App Check token.
    // The provider differs by build type; see AppCheckInstaller in src/debug and src/release.
    installAppCheck()
  }
}
