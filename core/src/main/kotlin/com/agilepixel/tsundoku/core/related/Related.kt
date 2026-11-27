package com.agilepixel.tsundoku.core.related

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Something to explore after finishing a book. */
data class RelatedLink(val kind: Kind, val title: String, /** The podcast's name, or "Wikipedia". */ val source: String, val url: String) {
  enum class Kind {
    Podcast,
    Article,
  }
}

/** Where a finished book can be logged and reviewed. None has an API the app may post to, so each is a link. */
enum class ReviewService(val key: String) {
  Goodreads("goodreads"),
  Hardcover("hardcover"),
  StoryGraph("storygraph");

  /** The page for this book, found by its ISBN. */
  fun urlFor(isbn13: String): String =
    when (this) {
      Goodreads -> "https://www.goodreads.com/book/isbn/$isbn13"
      Hardcover -> "https://hardcover.app/search?q=$isbn13"
      StoryGraph -> "https://app.thestorygraph.com/browse?search_term=$isbn13"
    }
}

/**
 * Reads replies from the free sources of related material. Links are only kept when they point at
 * the site that was asked, so a strange reply cannot send a reader somewhere unexpected.
 */
object RelatedParsers {
  private const val MAX_TITLE = 140

  /** Apple's podcast search: `https://itunes.apple.com/search?media=podcast&entity=podcastEpisode&term=…`. */
  fun applePodcasts(json: String): List<RelatedLink> =
    (parse(json)?.get("results") as? JsonArray).orEmpty().mapNotNull { item ->
      val episode = item as? JsonObject ?: return@mapNotNull null
      val title = episode.text("trackName") ?: return@mapNotNull null
      val url = episode.text("trackViewUrl")?.takeIf { it.startsWith("https://podcasts.apple.com/") } ?: return@mapNotNull null
      RelatedLink(RelatedLink.Kind.Podcast, title.take(MAX_TITLE), episode.text("collectionName").orEmpty().take(MAX_TITLE), url)
    }

  /**
   * Wikipedia's title search: `https://{lang}.wikipedia.org/w/api.php?action=opensearch&search=…`.
   * The reply is a list: the query, then matching titles, descriptions and links.
   */
  fun wikipedia(json: String): List<RelatedLink> {
    val reply = try { Json.parseToJsonElement(json) as? JsonArray } catch (e: Exception) { null } ?: return emptyList()
    val titles = (reply.getOrNull(1) as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.content.orEmpty() }
    val urls = (reply.getOrNull(3) as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.content.orEmpty() }
    return titles.zip(urls).mapNotNull { (title, url) ->
      if (title.isBlank() || !Regex("^https://[a-z-]{2,12}\\.wikipedia\\.org/wiki/.+").matches(url)) null
      else RelatedLink(RelatedLink.Kind.Article, title.take(MAX_TITLE), "Wikipedia", url)
    }
  }

  /**
   * Keeps what is plausibly about this book. Searches are loose, so an episode or page is kept
   * only if it names the book or its author.
   */
  fun relevantTo(links: List<RelatedLink>, bookTitle: String, author: String?): List<RelatedLink> {
    val needles = listOfNotNull(significant(bookTitle), author?.let(::surname)).filter { it.length >= 4 }
    if (needles.isEmpty()) return links
    return links.filter { link -> needles.any { link.title.contains(it, ignoreCase = true) } }.distinctBy { it.url }
  }

  /** The title without a subtitle or a leading article: "The Hobbit: or There and Back Again" gives "Hobbit". */
  private fun significant(title: String): String = title.substringBefore(":").trim().replace(Regex("^(the|a|an)\\s+", RegexOption.IGNORE_CASE), "")

  private fun surname(author: String): String = author.split(";", ",").first().trim().substringAfterLast(' ')

  private fun parse(json: String): JsonObject? = try { Json.parseToJsonElement(json) as? JsonObject } catch (e: Exception) { null }

  private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }

  private fun JsonArray?.orEmpty() = this ?: emptyList()
}
