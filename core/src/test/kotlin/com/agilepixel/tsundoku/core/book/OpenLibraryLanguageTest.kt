package com.agilepixel.tsundoku.core.book

import kotlin.test.Test
import kotlin.test.assertEquals

class OpenLibraryLanguageTest {
  @Test
  fun `most phone language codes are already what Open Library uses`() {
    assertEquals("eng", OpenLibraryLanguage.fromDeviceLanguage("eng"))
    assertEquals("spa", OpenLibraryLanguage.fromDeviceLanguage("spa"))
    assertEquals("ita", OpenLibraryLanguage.fromDeviceLanguage("ita"))
    assertEquals("jpn", OpenLibraryLanguage.fromDeviceLanguage("JPN"))
  }

  @Test
  fun `languages where libraries use an older code are converted`() {
    assertEquals("fre", OpenLibraryLanguage.fromDeviceLanguage("fra"))
    assertEquals("ger", OpenLibraryLanguage.fromDeviceLanguage("deu"))
    assertEquals("dut", OpenLibraryLanguage.fromDeviceLanguage("nld"))
    assertEquals("gre", OpenLibraryLanguage.fromDeviceLanguage("ell"))
    assertEquals("chi", OpenLibraryLanguage.fromDeviceLanguage("zho"))
    assertEquals("wel", OpenLibraryLanguage.fromDeviceLanguage("cym"))
  }

  @Test
  fun `a missing or malformed code means English`() {
    assertEquals("eng", OpenLibraryLanguage.fromDeviceLanguage(null))
    assertEquals("eng", OpenLibraryLanguage.fromDeviceLanguage(""))
    assertEquals("eng", OpenLibraryLanguage.fromDeviceLanguage("en"))
    assertEquals("eng", OpenLibraryLanguage.fromDeviceLanguage("../x"))
  }
}
