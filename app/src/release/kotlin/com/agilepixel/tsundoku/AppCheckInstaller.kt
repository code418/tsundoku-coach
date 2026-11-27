package com.agilepixel.tsundoku

import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * Release builds prove themselves to Firebase with Play Integrity: Google confirms the request
 * comes from the genuine app, installed from Google Play, on a real device.
 */
internal fun installAppCheck() {
  Firebase.appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
}
