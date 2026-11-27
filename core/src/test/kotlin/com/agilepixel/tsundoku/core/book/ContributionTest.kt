package com.agilepixel.tsundoku.core.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContributionTest {
  private val chapters = listOf(Chapter("One", 1), Chapter("Two", 15))
  private val untitled = listOf(Chapter("", 1), Chapter("", 15))

  @Test
  fun `an edition new to the catalogue takes whatever the reader knows`() {
    val plan = Contribution.plan(shared = null, mine = BookFacts(532, chapters))

    assertEquals(FactAction.Fill, plan.pageCount)
    assertEquals(FactAction.Fill, plan.chapterStarts)
  }

  @Test
  fun `a reader with nothing to add changes nothing`() {
    val plan = Contribution.plan(shared = BookFacts(532, chapters), mine = BookFacts())

    assertEquals(FactAction.Leave, plan.pageCount)
    assertEquals(FactAction.Leave, plan.chapterStarts)
    assertFalse(plan.fillChapterTitles)
  }

  @Test
  fun `gaps in the shared record are filled`() {
    val plan = Contribution.plan(shared = BookFacts(), mine = BookFacts(532, chapters))

    assertEquals(FactAction.Fill, plan.pageCount)
    assertEquals(FactAction.Fill, plan.chapterStarts)
  }

  @Test
  fun `matching values are left alone`() {
    val plan = Contribution.plan(shared = BookFacts(532, chapters), mine = BookFacts(532, chapters))

    assertEquals(FactAction.Leave, plan.pageCount)
    assertEquals(FactAction.Leave, plan.chapterStarts)
  }

  @Test
  fun `a different value needs a second reader`() {
    val plan = Contribution.plan(shared = BookFacts(271, chapters), mine = BookFacts(532, listOf(Chapter("One", 1), Chapter("Two", 16))))

    assertEquals(FactAction.NeedsAgreement, plan.pageCount)
    assertEquals(FactAction.NeedsAgreement, plan.chapterStarts)
  }

  @Test
  fun `each fact is judged separately`() {
    val plan = Contribution.plan(shared = BookFacts(271), mine = BookFacts(532, chapters))

    assertEquals(FactAction.NeedsAgreement, plan.pageCount)
    assertEquals(FactAction.Fill, plan.chapterStarts)
  }

  @Test
  fun `chapters are compared by start page, so different titles alone are not a correction`() {
    val renamed = listOf(Chapter("Gateshead", 1), Chapter("Lowood", 15))

    val plan = Contribution.plan(shared = BookFacts(532, chapters), mine = BookFacts(532, renamed))

    assertEquals(FactAction.Leave, plan.chapterStarts)
    assertFalse(plan.fillChapterTitles, "existing titles are not replaced")
  }

  @Test
  fun `titles are offered when the shared chapters have none`() {
    val plan = Contribution.plan(shared = BookFacts(532, untitled), mine = BookFacts(532, chapters))

    assertEquals(FactAction.Leave, plan.chapterStarts)
    assertTrue(plan.fillChapterTitles)
  }

  @Test
  fun `no titles to offer means none are filled`() {
    assertFalse(Contribution.plan(shared = BookFacts(532, untitled), mine = BookFacts(532, untitled)).fillChapterTitles)
  }
}
