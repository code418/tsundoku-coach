package com.agilepixel.tsundoku.core.book

/** The facts about an edition that readers supply and correct: its length and its chapters. */
data class BookFacts(val pageCount: Int? = null, val chapters: List<Chapter> = emptyList())

/** What a reader's value means for the shared record of one fact. */
enum class FactAction {
  /** Nothing to do: the reader has no value, or it already matches the shared one. */
  Leave,

  /** The shared record has no value yet, so the reader's goes straight in. */
  Fill,

  /**
   * The shared record holds a different value. It changes only if another reader has entered the
   * same value as this reader; until then the correction applies to this reader's copy alone.
   */
  NeedsAgreement,
}

data class ContributionPlan(
  val pageCount: FactAction,
  val chapterStarts: FactAction,
  /** The start pages already match, the shared record has no chapter titles, and the reader does. */
  val fillChapterTitles: Boolean,
)

/**
 * Decides how a reader's facts relate to the shared catalogue. This mirrors the "shared facts"
 * rule enforced by `firestore.rules`; the rules are what actually prevent a bad write.
 */
object Contribution {
  /** @param shared the catalogue's current facts, or null if it has no record of the edition. */
  fun plan(shared: BookFacts?, mine: BookFacts): ContributionPlan {
    val sharedStarts = shared?.chapters.orEmpty().map { it.startPage }
    val myStarts = mine.chapters.map { it.startPage }
    val startsAction = action(current = sharedStarts.takeIf { it.isNotEmpty() }, mine = myStarts.takeIf { it.isNotEmpty() })
    return ContributionPlan(
      pageCount = action(current = shared?.pageCount, mine = mine.pageCount),
      chapterStarts = startsAction,
      fillChapterTitles =
        startsAction == FactAction.Leave &&
          myStarts.isNotEmpty() &&
          myStarts == sharedStarts &&
          shared?.chapters.orEmpty().all { it.title.isBlank() } &&
          mine.chapters.any { it.title.isNotBlank() },
    )
  }

  private fun <T> action(current: T?, mine: T?): FactAction =
    when {
      mine == null || mine == current -> FactAction.Leave
      current == null -> FactAction.Fill
      else -> FactAction.NeedsAgreement
    }
}
