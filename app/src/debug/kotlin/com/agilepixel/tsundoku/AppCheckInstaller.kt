package com.agilepixel.tsundoku

import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug builds prove themselves to Firebase with a debug token. On first run the token is printed
 * to Logcat (search for "DebugAppCheckProvider"); it must be added once in the Firebase console
 * under App Check > Apps > Manage debug tokens. Never ship this provider in a release build.
 */
internal fun installAppCheck() {
  Firebase.appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
}
