package com.agilepixel.tsundoku

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.agilepixel.tsundoku.core.related.RelatedLink
import com.agilepixel.tsundoku.related.GeminiRelatedAdvisor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Asks the real Gemini service once, to check the AI picks work end to end. It is skipped unless
 * asked for by name, because it uses the live project and its free quota:
 *
 *   ./gradlew connectedDebugAndroidTest \
 *     -Pandroid.testInstrumentationRunnerArguments.class=com.agilepixel.tsundoku.LiveGeminiCheck \
 *     -Pandroid.testInstrumentationRunnerArguments.liveModel=<a current Gemini model name>
 */
@RunWith(AndroidJUnit4::class)
class LiveGeminiCheck {
  @Test
  fun geminiPicksFromTheListItIsGiven() = runBlocking {
    val model = InstrumentationRegistry.getArguments().getString("liveModel").orEmpty()
    assumeTrue("Only runs when a model is named", model.isNotEmpty())
    val candidates =
      listOf(
        RelatedLink(RelatedLink.Kind.Article, "Jane Eyre", "Wikipedia", "https://en.wikipedia.org/wiki/Jane_Eyre"),
        RelatedLink(RelatedLink.Kind.Podcast, "Gardening in small spaces", "The Allotment Hour", "https://podcasts.apple.com/1"),
        RelatedLink(RelatedLink.Kind.Podcast, "Jane Eyre by Charlotte Brontë", "In Our Time", "https://podcasts.apple.com/2"),
        RelatedLink(RelatedLink.Kind.Article, "Charlotte Brontë", "Wikipedia", "https://en.wikipedia.org/wiki/Charlotte_Bront%C3%AB"),
      )

    val picks = GeminiRelatedAdvisor().ask(model, "Jane Eyre", "Charlotte Brontë", candidates)

    picks?.forEach { Log.i("LiveGeminiCheck", "PICK ${it.link.title} (${it.link.source}): ${it.description}") }
    assertNotNull("Gemini gave a reply the app could use", picks)
    assertTrue("every pick is one of the links it was given", picks!!.all { it.link in candidates })
  }
}
