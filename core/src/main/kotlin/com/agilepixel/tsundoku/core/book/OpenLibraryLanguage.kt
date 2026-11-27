package com.agilepixel.tsundoku.core.book

/**
 * Open Library labels editions with three-letter library language codes ("eng", "fre", "ger").
 * These mostly match the three-letter codes a phone reports for its language, except for about
 * twenty languages where libraries use an older form.
 */
object OpenLibraryLanguage {
  const val ENGLISH = "eng"

  /** Phone code to library code, for the languages where the two differ. */
  private val libraryForm =
    mapOf(
      "fra" to "fre",
      "deu" to "ger",
      "nld" to "dut",
      "zho" to "chi",
      "ces" to "cze",
      "ell" to "gre",
      "eus" to "baq",
      "fas" to "per",
      "hye" to "arm",
      "isl" to "ice",
      "kat" to "geo",
      "mkd" to "mac",
      "mri" to "mao",
      "msa" to "may",
      "mya" to "bur",
      "ron" to "rum",
      "slk" to "slo",
      "sqi" to "alb",
      "cym" to "wel",
      "bod" to "tib",
    )

  /**
   * The Open Library code for a phone's language, given its three-letter code (what
   * `Locale.getISO3Language()` returns). Falls back to English when the code is missing or odd.
   */
  fun fromDeviceLanguage(iso3: String?): String {
    val code = iso3?.trim()?.lowercase().orEmpty()
    if (!code.matches(Regex("[a-z]{3}"))) return ENGLISH
    return libraryForm[code] ?: code
  }
}
