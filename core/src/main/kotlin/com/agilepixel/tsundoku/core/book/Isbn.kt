package com.agilepixel.tsundoku.core.book

/**
 * A validated book identifier, always held in its 13-digit form.
 *
 * Page numbers differ between editions of the same title, so the ISBN (which identifies one
 * edition) is the key for everything the app knows about a book.
 */
@JvmInline
value class Isbn private constructor(val isbn13: String) {

  override fun toString(): String = isbn13

  companion object {
    /**
     * Reads a scanned or typed code. Accepts ISBN-13 and ISBN-10 (converted to ISBN-13), with or
     * without hyphens and spaces. Returns null for anything that is not a valid book code,
     * including valid barcodes for non-book products.
     */
    fun parse(raw: String): Isbn? {
      val cleaned = raw.filterNot { it == '-' || it.isWhitespace() }.uppercase()
      return when (cleaned.length) {
        13 -> cleaned.takeIf(::isValidIsbn13)?.let(::Isbn)
        10 -> cleaned.takeIf(::isValidIsbn10)?.let { Isbn(isbn10To13(it)) }
        else -> null
      }
    }

    private fun isValidIsbn13(code: String): Boolean =
      code.all(Char::isDigit) &&
        (code.startsWith("978") || code.startsWith("979")) &&
        isbn13CheckDigit(code.take(12)) == code.last()

    private fun isbn13CheckDigit(first12: String): Char {
      val sum = first12.mapIndexed { index, c -> c.digitToInt() * if (index % 2 == 0) 1 else 3 }.sum()
      return ((10 - sum % 10) % 10).digitToChar()
    }

    private fun isValidIsbn10(code: String): Boolean {
      val body = code.take(9)
      val check = code.last()
      if (!body.all(Char::isDigit) || !(check.isDigit() || check == 'X')) return false
      val checkValue = if (check == 'X') 10 else check.digitToInt()
      val sum = body.mapIndexed { index, c -> c.digitToInt() * (10 - index) }.sum() + checkValue
      return sum % 11 == 0
    }

    private fun isbn10To13(isbn10: String): String {
      val first12 = "978" + isbn10.take(9)
      return first12 + isbn13CheckDigit(first12)
    }
  }
}
