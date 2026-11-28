package com.agilepixel.tsundoku.core.related

import java.security.MessageDigest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** A link chosen by AI from the ones the app fetched, with the line it wrote about it. */
data class RelatedPick(val link: RelatedLink, /** AI-written. Null if it wrote nothing usable. */ val description: String?) {
  /** Identifies this item when a reader flags it. */
  val itemId: String
    get() = RelatedPicker.itemId(link.url)
}

/**
 * What the AI is asked and how its reply is checked. The AI never supplies a fact or a link: it is
 * shown a numbered list of links the app already fetched, and may only answer with numbers from
 * that list and a short line about each. Anything else in its reply is thrown away.
 */
object RelatedPicker {
  const val MAX_PICKS = 5
  const val MAX_DESCRIPTION = 160

  fun prompt(bookTitle: String, author: String?, candidates: List<RelatedLink>, languageTag: String): String {
    val list =
      candidates.withIndex().joinToString("\n") { (i, link) ->
        val kind = if (link.kind == RelatedLink.Kind.Podcast) "podcast episode" else "article"
        "${i + 1}. [$kind] ${clean(link.title)}" + if (link.source.isBlank()) "" else " (${clean(link.source)})"
      }
    val book = "\"${clean(bookTitle)}\"" + if (author.isNullOrBlank()) "" else " by ${clean(author)}"
    return """
      A reader has just finished the book $book. Below is a numbered list of things they could explore next.
      Choose up to $MAX_PICKS that are most clearly about this book or its author, best first. Leave out any that look unrelated.
      For each, write a short note of at most 14 words saying why a reader of this book might enjoy it, in the language with tag $languageTag.
      Write the note as a friend would: do not begin with "This", and do not repeat the item's title, the word "Wikipedia" or the show's name.
      Keep it plain and modest: no praise words such as fascinating, brilliant or masterpiece, and promise nothing the title does not say.
      Go only by the titles given. Do not reveal the plot, do not state facts that are not in the list, and do not include links.
      Reply with JSON only, in this shape: [{"n": 2, "why": "..."}]

      $list
      """
      .trimIndent()
  }

  /** The picks in [reply], or null if it holds none that can be used. */
  fun parse(reply: String, candidates: List<RelatedLink>): List<RelatedPick>? {
    val start = reply.indexOf('[')
    val end = reply.lastIndexOf(']')
    if (start < 0 || end <= start) return null
    val items = try { Json.parseToJsonElement(reply.substring(start, end + 1)) as? JsonArray } catch (e: Exception) { null } ?: return null
    val picks =
      items
        .mapNotNull { item ->
          val entry = item as? JsonObject ?: return@mapNotNull null
          val number = (entry["n"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: return@mapNotNull null
          val link = candidates.getOrNull(number - 1) ?: return@mapNotNull null
          RelatedPick(link, description((entry["why"] as? JsonPrimitive)?.takeIf { it.isString }?.content))
        }
        .distinctBy { it.link.url }
        .take(MAX_PICKS)
    return picks.takeIf { it.isNotEmpty() }
  }

  /** Letters, digits and hyphens only, as the flag rules require; the same link always gives the same id. */
  fun itemId(url: String): String =
    "r-" + MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).take(12).joinToString("") { "%02x".format(it) }

  private fun description(text: String?): String? {
    val line = text?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
    if (line.isEmpty() || Regex("https?:|www\\.", RegexOption.IGNORE_CASE).containsMatchIn(line)) return null
    return if (line.length <= MAX_DESCRIPTION) line else line.take(MAX_DESCRIPTION - 1).trimEnd() + "…"
  }

  /** Titles come from outside, so line breaks are removed before they go into the prompt. */
  private fun clean(text: String) = text.replace(Regex("\\s+"), " ").trim().take(140)
}
