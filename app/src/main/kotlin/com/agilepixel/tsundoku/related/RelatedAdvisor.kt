package com.agilepixel.tsundoku.related

import android.util.Log
import com.agilepixel.tsundoku.core.related.RelatedLink
import com.agilepixel.tsundoku.core.related.RelatedPick
import com.agilepixel.tsundoku.core.related.RelatedPicker
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.remoteconfig.remoteConfig
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** Chooses and describes the most relevant of the related links the app has fetched. */
fun interface RelatedAdvisor {
  /**
   * The best of [candidates] with a line about each, or null when AI is switched off, out of
   * quota or unreachable. Never throws: the caller then shows the plain list.
   */
  suspend fun pick(title: String, author: String?, candidates: List<RelatedLink>): List<RelatedPick>?
}

/**
 * Gemini on its free tier, called from the app through Firebase AI Logic and guarded by App Check.
 *
 * It is off unless the owner switches it on from the Firebase console (Remote Config), which is
 * also how it is switched off again without releasing a new version:
 * - `ai_related_enabled` (boolean, off by default)
 * - `ai_related_model` (the Gemini model's name; nothing is asked while this is empty)
 *
 * One request per finished book, so usage stays far inside the free allowance.
 */
@Singleton
class GeminiRelatedAdvisor @Inject constructor() : RelatedAdvisor {
  override suspend fun pick(title: String, author: String?, candidates: List<RelatedLink>): List<RelatedPick>? {
    if (candidates.size < 2) return null
    return try {
      val config = Firebase.remoteConfig
      config.setDefaultsAsync(mapOf(KEY_ENABLED to false, KEY_MODEL to "")).await()
      // Remote Config fetches at most every 12 hours by itself; between times this is instant.
      withTimeoutOrNull(CONFIG_TIMEOUT_MS) { config.fetchAndActivate().await() }
      val modelName = config.getString(KEY_MODEL).trim()
      if (!config.getBoolean(KEY_ENABLED) || modelName.isEmpty()) return null

      ask(modelName, title, author, candidates)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      // Switched off in the console, out of free quota, offline: all the same to the reader.
      Log.i(TAG, "AI picks unavailable", e)
      null
    }
  }

  /** The request itself, with the model named. Throws if the service refuses or cannot be reached. */
  internal suspend fun ask(modelName: String, title: String, author: String?, candidates: List<RelatedLink>): List<RelatedPick>? {
    val model = Firebase.ai(backend = GenerativeBackend.googleAI(), useLimitedUseAppCheckTokens = true).generativeModel(modelName)
    val prompt = RelatedPicker.prompt(title, author, candidates, Locale.getDefault().toLanguageTag())
    val reply = withTimeoutOrNull(REPLY_TIMEOUT_MS) { model.generateContent(prompt).text } ?: return null
    return RelatedPicker.parse(reply, candidates)
  }

  private companion object {
    const val TAG = "RelatedAdvisor"
    const val KEY_ENABLED = "ai_related_enabled"
    const val KEY_MODEL = "ai_related_model"
    const val CONFIG_TIMEOUT_MS = 4_000L
    const val REPLY_TIMEOUT_MS = 20_000L
  }
}
