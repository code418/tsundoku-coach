package com.agilepixel.tsundoku

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Keeps the app ready for translation. All text a reader sees must come from `strings.xml`, which
 * is what translators and Google Play's automatic translation work from.
 */
class TranslationReadinessTest {
  // Unit tests run with the module folder (app/) as the working directory.
  private val sources = File("src/main/kotlin").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
  private val strings = File("src/main/res/values/strings.xml").readText()

  @Test
  fun `the files being checked are found`() {
    assertTrue("no Kotlin sources found; has the project layout changed?", sources.size > 10)
    assertTrue(strings.contains("<resources"))
  }

  @Test
  fun `screens take their text from string resources, not from literals in code`() {
    // Text shown to a reader: Text("…"), text = "…", a label or a spoken description.
    val literalText = Regex("""(\bText\(\s*"[^"$]*[A-Za-z]{2,}|\b(text|label|title|contentDescription|placeholder)\s*=\s*"[^"]*[A-Za-z]{2,})""")
    val offenders =
      sources.flatMap { file ->
        file.readLines().mapIndexedNotNull { index, line ->
          val code = line.substringBefore("//")
          if (literalText.containsMatchIn(code) && !isPreviewOrSample(file, index)) "${file.path}:${index + 1}: ${line.trim()}" else null
        }
      }
    assertTrue("Move this text into strings.xml:\n" + offenders.joinToString("\n"), offenders.isEmpty())
  }

  /** Sample data for design-time previews never reaches a reader. */
  private fun isPreviewOrSample(file: File, lineIndex: Int): Boolean {
    val lines = file.readLines()
    val firstPreview = lines.indexOfFirst { it.contains("@Preview") || Regex("""^\s*(private|internal) val preview""").containsMatchIn(it) }
    return firstPreview in 0..lineIndex
  }

  @Test
  fun `every placeholder is wrapped so translators cannot break it`() {
    val unwrapped =
      Regex("""<(string|item)[^>]*>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL).findAll(strings).mapNotNull { match ->
        val withoutTags = match.groupValues[2].replace(Regex("""<xliff:g[^>]*>.*?</xliff:g>""", RegexOption.DOT_MATCHES_ALL), "")
        match.value.take(90).takeIf { Regex("""%(\d+\$)?[sd]""").containsMatchIn(withoutTags) }
      }.toList()
    assertTrue("Wrap these placeholders in <xliff:g id=\"…\" example=\"…\">:\n" + unwrapped.joinToString("\n"), unwrapped.isEmpty())
  }

  @Test
  fun `placeholders are numbered so translators can reorder them`() {
    val unnumbered = Regex("""%[sd]""").findAll(strings).count()
    assertTrue("Use %1\$s / %1\$d, not %s / %d", unnumbered == 0)
  }

  @Test
  fun `counts of things use plural forms`() {
    // A plain string with a number followed by a countable noun reads wrongly for 1, and in
    // languages with several plural forms. Positions ("Chapter 3") are fine.
    val countNoun = Regex("""<string[^>]*>[^<]*<xliff:g[^>]*>%\d+\${'$'}d</xliff:g>\s+(pages?|books?|chapters?|sessions?|minutes?|days?|added)\b""")
    val offenders = countNoun.findAll(strings).map { it.value.take(100) }.toList()
    assertTrue("Use <plurals> for:\n" + offenders.joinToString("\n"), offenders.isEmpty())
  }
}
