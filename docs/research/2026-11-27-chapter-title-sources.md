# Free sources for pre-filling chapter titles

Research date: 27 November 2026.

**Question:** when a reader adds a book, can a free public API supply its chapter titles so they only have to type the page numbers?

**How this was tested:** live requests against each API for ten hand-picked books (novels, classics, popular non-fiction, a textbook), then a wider sample of 72 well-known works from Open Library's subject lists. No API key was used anywhere.

## Summary

- **Open Library is the only free source worth using, and the trick is to look at other editions of the same work.** The scanned edition itself rarely lists its contents, but a sibling edition often does, and chapter titles are the same across editions even though page numbers are not.
- **Expect it to help for roughly a quarter of books overall**, better for non-fiction (about half) and worse for fiction (about one in eight).
- **It can supply titles, not page numbers.** Page numbers from a different edition are wrong for the reader's copy and must not be used.
- **The Library of Congress, Crossref and Google Books do not help** for the books this app is aimed at.

## Results by source

### Open Library, the scanned edition (`/isbn/{isbn}.json` → `table_of_contents`)

Already used by the app. Three of the ten test books had a contents list on the exact edition (Harry Potter 1, Sapiens, Thinking, Fast and Slow), often with page numbers. Where present this is the best data there is, since the pages match the reader's copy.

### Open Library, other editions of the same work (`/works/{id}/editions.json`)

The edition record names its work; the work lists every edition; some of those carry `table_of_contents`.

| Book | Editions | With contents | Example |
|---|---|---|---|
| The Hobbit | 300+ | 8 | "I An Unexpected Party", "II Roast Mutton" |
| Harry Potter 1 | 300+ | 10 | Best match was a Greek edition |
| Sapiens | 86 | 3 | "1 An Animal of No Significance" |
| Thinking, Fast and Slow | 36 | 5 | "1 The Characters of the Story" |
| Atomic Habits | 42 | 1 | "1 The Surprising Power of Atomic Habits" |
| Introduction to Algorithms | 18 | 2 | "Growth of functions" |
| Jane Eyre, Pride and Prejudice | 300+ | 0 | Numbered chapters only |
| The Catcher in the Rye | 204 | 1 | Russian collection, not usable |
| A recent literary novel | 214 | 0 | |

Six of ten had something; five were usable in English.

Wider sample, counting works with at least one English (or unlabelled) edition listing five or more entries:

| Subject | Works with usable contents |
|---|---|
| Self-help | 7 of 12 |
| Popular science | 5 of 12 |
| Fiction | 2 of 12 |
| History | 2 of 12 |
| Biography | 2 of 12 |
| Fantasy | 1 of 12 |
| **Overall** | **19 of 72 (26%)** |

Caveats seen in the data:

- **Language.** The edition with the most entries is sometimes a translation. Editions must be filtered to the language of the reader's copy.
- **Not only chapters.** Lists include forewords, part headings ("Part One") and appendices, some with roman-numeral or blank page numbers.
- **Quality varies.** Some titles are truncated or carry the chapter number inside the title text.
- **Size.** A popular work can have hundreds of editions; the reply is large and may need a second page. It should be fetched only when wanted, not on every scan.
- **The sample skews towards famous books**, which have the most editions and so the best odds. Obscure books will do worse.

### Library of Congress (SRU catalogue, MARC field 505 "contents note")

Technically works with no key. Eight US ISBNs were tried, including the US editions of Sapiens, Atomic Habits, Thinking, Fast and Slow and The Hobbit: six were found, **none had a contents note**. UK ISBNs were mostly not found at all. Ruled out.

### Crossref (`/works?filter=isbn:{isbn},type:book-chapter`)

Returns chapter titles **with page ranges** for academic edited volumes (an example returned 11 chapters, e.g. pages 271-280). Returned nothing for all ten trade books. Useful only if the app ever targets academic readers.

### Google Books

No contents or chapter fields in its API. Not useful for this.

### Not tested, with reasons

- **Project Gutenberg and Standard Ebooks:** chapter headings could be read from the full text of public-domain books. Most classics have numbered, untitled chapters, where there is nothing to pre-fill.
- **Wikipedia:** some book articles list chapters, but as free text. Extracting them would need AI, with the risk of invented titles.
- **Asking an AI model directly:** it will produce plausible chapter lists for famous books and can be confidently wrong. Under the project's rule that AI never supplies facts by itself, this would need labelling, flagging and the reader's confirmation.
- **Audiobook chapter data, ISBNdb, WorldCat:** unofficial, paid, or key-gated.

## Recommendation

Add a "Suggest chapter names" step to the book details screen, using Open Library only:

1. If the scanned edition has contents, use it as now (titles and, where numeric, pages).
2. Otherwise fetch the work's other editions once, keep those in the same language, and take the one with the most titled entries.
3. Pre-fill **titles only**, with the page boxes empty, and say plainly that they came from another edition and should be checked against the reader's contents page.
4. Nothing is shared until the reader saves, so the existing second-reader rule and security rules are unchanged.

Cost: free, one or two extra requests per book, made only when the reader asks.

## Built (27 November 2026)

The recommendation above is implemented as a "Suggest chapter names" button on the book details screen. Decisions and findings from building it:

- **Forewords are dropped automatically** (Richard's decision); the reader can add anything back by hand. The same goes for prefaces, acknowledgements, lists of illustrations, maps, notes, indexes, bibliographies, appendices, credits and "about the author". Introductions, prologues, epilogues and afterwords are kept, since they are read.
- **Part headings are dropped too** ("Part One", "Book II: ..."). An unmarked heading such as "Part One The Cognitive Revolution" is dropped only when it is the one line without a page number in a list that otherwise has them. Section headings with no such wording (Atomic Habits' "The 1st Law: Make It Obvious") cannot be told apart from chapters and are left for the reader to remove.
- **Language:** the language Open Library records for the scanned edition is used. When it records none, the phone's language is tried first, then English (Richard's decision).
- **Chapter numbers are removed from names** ("1 An Animal of No Significance" becomes "An Animal of No Significance"), since the app numbers chapters itself.
- **Open Library's records are inconsistent.** One real record (Thinking, Fast and Slow) held chapter names in the label field and page numbers in the title field. The code handles that shape; others may turn up.
- **Chapter names can now be up to 80 characters** (was 45), after a real Harry Potter chapter name was cut short. Books with more than about 240 chapters get shorter names so the total still fits the stored limit.

Live results from the finished code:

| Book | Result |
|---|---|
| The Hobbit | 28 names from another edition, no pages |
| Harry Potter 1 | 17 names, no pages |
| Sapiens | 21 names with pages (own edition) |
| Thinking, Fast and Slow | 40 names with pages (own edition) |
| Atomic Habits | 32 names from another edition, including some section headings |
| Jane Eyre, The Catcher in the Rye, an unknown ISBN | nothing found |
