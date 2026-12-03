# Tsundoku Coach: design

## Context

A new Android app in an empty repo (`/home/richard/gits/reading`, no commits yet). It helps people who want to read more, or feel guilty about their unread books, by training them toward a reading goal the way couch-to-5k or a marathon plan trains a runner. "Tsundoku" is the Japanese word for buying books and letting them pile up unread.

Decided with Richard:

- **Main loop:** the reader scans a book's barcode; the app looks the book up to help identify it; the reader fills in whatever is missing. The app must end up knowing the **total page count** and the **page intervals between chapters**. Anything the reader adds is saved to a shared cloud database for future readers.
- **Corrections to shared data:** a reader's fix applies to their own copy immediately and is recorded as a proposal; the shared record changes once a second reader agrees or enters the same values.
- **Chapters are used for both** session boundaries (sessions end at chapter breaks where that fits the week's load) and progress (chapter N of M, pages to the end of this chapter, chapter milestones).
- **Finish line:** an aspirational goal the reader sets as a pace: "I want to read a book a week / every two weeks / a month".
- **A session:** both an optional in-app timer and a quick "I read to page X" entry.
- **Audience:** public Play Store release with accounts and cloud sync from day one.
- **Registration:** a reader must register before using the app, through Firebase Authentication, with Google sign-in only to start with.
- **Build approach:** native Android, Kotlin + Jetpack Compose, Firebase.
- **Name:** Tsundoku Coach, chosen by Richard over the earlier working title "Tsundoku Trainer" (Play availability not yet checked). Firebase account: the owner's Agile Pixel Google account.

Anti-goal: anything that adds guilt. No broken-streak shaming, no red "behind" warnings.

## Cost principle

Decided with Richard: to keep costs low, Firebase is used wherever possible and the app aims to stay within Firebase's free tier (the Spark plan) as far as it can until it gains momentum with other users.

What this rules in and out for the first version:

- **In (free on Spark):** Authentication, Firestore (about 50,000 reads and 20,000 writes a day, 1 GB stored), App Check, Crashlytics, Analytics, Cloud Messaging, Hosting (privacy policy page), Firebase AI Logic on Gemini's free tier, on-device ML Kit.
- **Out until momentum:** Cloud Functions and anything else that needs the pay-as-you-go Blaze plan, any paid search or AI API. So there is **no server code in the first version**; everything runs in the app, guarded by Firestore security rules and App Check.
- **Designing for the free limits:** one Firestore document per book edition with chapters and related links embedded (one read per scan); the reader's shelf and editions cached on the device; sessions written once each; no listeners on shared data.
- **The switch to Blaze** is a later, deliberate step with a budget alert, taken when usage nears the free limits or when the paid features below are wanted.
- **What hitting a free limit means:** the free plan has no billing, so going over a daily cap is refused, not charged. Scans, lookups and new sign-ins would fail for every reader until the daily reset. Requirements that follow:
  - The app keeps working from its on-device copy: a reader with their shelf cached can still see targets and log sessions, which sync later.
  - A refused request shows a calm "can't reach the library right now, your reading is saved on this phone" state, never an error dump, and is not retried in a loop.
  - Usage graphs in the Firebase console are checked regularly after launch; the move to Blaze with a budget alert happens before a busy day can hit a cap.
- **Moving to Blaze ends free AI.** Gemini's free tier only applies while the project is on Spark; on Blaze every call is billed, and a budget alert only warns, it does not stop spending. Because the AI picks are called straight from readers' phones, nothing server-side caps them. Requirements that follow:
  - The AI picks sit behind a remote off-switch (Firebase Remote Config, free) from the first version, so they can be turned off without an app update. With the switch off the app shows the unranked candidates.
  - The move to Blaze includes moving the AI call behind a Cloud Function with a hard monthly cap (functions become available on Blaze), or leaving the switch off until that is done.
  - Gemini's per-use prices are checked before that move.

## Firebase project (created 2026-11-27)

- Project ID `tsundoku-coach-app` (`tsundoku-coach` was already taken), display name "Tsundoku Coach", on the Spark plan, owned by Richard's Agile Pixel account.
- Android app `com.agilepixel.tsundoku` registered, with this machine's debug signing fingerprints. The release and Play signing fingerprints must be added before release or Google sign-in will fail in the published app.
- Google sign-in enabled through `firebase.json` (`firebase deploy --only auth`). The support email shown on Google's consent screen is the owner's account address, chosen by Richard; it can be changed in the Google Cloud console.
- Firestore database `(default)` created in `europe-west2` (London), chosen by Richard; the location is permanent. The security rules are deployed to it.
- Enabling auth made Firebase add a "Default Web App" to the project; it supplies the client ID that Android sign-in needs and should not be deleted.

## What the public book databases give us (tested 2026-11-27)

- **Open Library** (`https://openlibrary.org/isbn/{isbn}.json`, free, no key): title, authors (via work), publisher, cover IDs and `number_of_pages` came back reliably. `table_of_contents` exists as `[{level, label, title, pagenum}]` but is rare (11 of 200 editions of one famous title) and `pagenum` is often blank or roman numerals.
- **Google Books** (`volumes?q=isbn:`): title and `pageCount`, no chapter data. The keyless quota returned 429, so it needs our own API key and is a fallback only.

Consequence: total pages usually come from lookup; **chapter intervals are almost entirely crowd-sourced**, so the shared catalogue is the core asset of the app.

## Approaches considered

- **A. Native Kotlin + Compose + Firebase (chosen).** Best Android result, fastest to ship, tooling already in this workspace.
- **B. Kotlin Multiplatform.** Shares code with a future iOS app; more setup now. Kept open by putting the logic in a pure Kotlin module.
- **C. Flutter / React Native.** One codebase for both platforms, less native, different toolchain.

## Design

### The main loop: scan, identify, complete, share

1. **Scan** the barcode (ISBN-13, or ISBN-10 converted). Manual ISBN or title search as fallback; books with no ISBN can be added as private-only entries.
2. **Look up**, in order: our shared catalogue → Open Library → Google Books. Merge what is found and show the reader a "Is this your book?" card with cover, title, author, page count.
3. **Complete**: fields that are missing are shown as gaps to fill. For chapters the reader types each chapter's start page (title optional) from the contents page; the app derives the intervals and checks they are increasing and within the page count. Chapters can be skipped and added later; the book still works with page count only.
4. **Share**: new information is written to the shared catalogue so the next reader who scans that ISBN gets it instantly.

### Scanning ahead and the next read

Decided with Richard: a reader can scan multiple books in advance, and when a book is finished the app suggests the next read.

- **Batch scan:** the scanner stays open and each barcode is looked up in the background and added to the "Up next" shelf with a brief confirmation, so a whole pile can be scanned in one go. Books the lookup cannot identify are kept with their ISBN and flagged for the reader to complete later.
- **Details can wait:** a queued book needs only its identity. Missing page count or chapters are asked for when the book is started (page count is required to pace it; chapters remain optional).
- **Suggestion on finishing:** after the finish celebration the app proposes one book from "Up next" with a suggested finish date, plus two alternatives. The choice is fitted to their training (decided with Richard): it prefers a book whose length fits the next small step toward the reader's goal, offers something lighter after a book that was hard going, and favours books that already have page and chapter data. The reader can always pick any other book or none.
- **Tone:** the unread shelf is presented as what is coming up, never as a count of books not yet read.

### When a book is finished: review elsewhere, and what to explore next

Decided with Richard: on finishing, the reader is offered the option to log and review the book on services like Goodreads, and the app suggests podcasts or web articles related to the book. The suggestion list may be produced with AI provided the cost stays very low: this is a free app with no initial plans for a paid tier.

**Logging and reviewing elsewhere (researched 2026-11-27)**

- **Goodreads has no usable API.** It stopped issuing developer keys in December 2020 and third-party sources in 2026 report no public API. The app therefore cannot post a review for the reader. Instead a "Review on Goodreads" button opens the book's Goodreads page by ISBN (`https://www.goodreads.com/book/isbn/{isbn}`), in the Goodreads app if installed, where the reader marks it read and writes the review.
- **Hardcover** has a free GraphQL API that can set a book's status and rating with the reader's own API key. A later addition could log the finish there directly; first version uses a link like Goodreads.
- **StoryGraph**: no public API found; link only.
- The reader chooses which services appear (settings), so the finish screen shows only the ones they use. Optional private rating and note kept in the app (my addition; drop if unwanted).

**Related podcasts and articles**

- **Generated once per book, not per reader.** The list is stored on the shared edition record the first time any reader finishes that book, and every later reader gets it with no further lookups.
- **First version, free tier, no server:**
  - The app gathers candidates from free sources: Apple's podcast search (no key; tested, returns relevant episodes) and Wikipedia pages for the book and author.
  - Gemini on its free tier, called from the app through Firebase AI Logic with App Check, only **picks and describes** from those candidates (which five are most relevant, one line on why, no spoilers). It never supplies links itself, so it cannot invent them. Free-tier Gemini has no web search, which is why it is used this way.
  - If the free AI quota is exhausted the app shows the unranked candidates instead; nothing breaks.
  - Rules allow the list to be written to the shared record only when empty, and only with links on the expected domains.
  - A "Search for more" link opens a web search for the title and author.
- **Later, after the move to Blaze:** a server-side job that searches the wider web for author interviews, essays and discussions, checks every link resolves, and adds them to the same shared list under a hard monthly budget. **Provider not yet decided (Richard)**; comparison below.

**Flagging AI-provided information**

Decided with Richard: whenever a reader is shown information provided by AI, they can flag it as inaccurate, and an admin can review and correct it in the future.

- **AI content is always labelled** as such, and each AI-written item (today: the related-content picks and their one-line descriptions) has a "Flag as inaccurate" action with an optional short reason.
- **A flag** is saved to a `flags` collection: which book, which item, the text as shown, the optional reason, who flagged it and when. One flag per reader per item. The item is hidden for that reader straight away.
- **Admin review (my calls on the how):** admins are listed in an `admins` collection that only the project owner can edit; security rules let admins read all flags, edit or remove the flagged content on the shared record, and mark a flag resolved. In the first version the review is done in the Firebase console, which costs nothing and needs no extra screens; an in-app admin screen comes later if volume justifies it.
- A corrected or removed item is marked as admin-reviewed so it is not regenerated or overwritten by AI.
- This applies to any AI-provided information added later (for example wider-web article suggestions), not just today's.

**Provider cost/benefit for the later web-search job (prices gathered 2026-11-27; per-book figures are my estimates assuming about 3 searches per book, to be measured)**

| Option | Search fee | Est. per distinct book | For | Against |
|---|---|---|---|---|
| Gemini with Google Search, via Firebase | $14 per 1,000 searches, first 5,000 a month free (Gemini 3 and newer) | $0 for roughly the first 1,600 books a month, then about 4 to 5 cents | Same Google project and bill as the rest of the app, no extra key; Google's index; free allowance likely covers early usage entirely | Google's grounding terms may restrict storing results and require showing its search suggestions, which would conflict with caching once per book: must be checked. Token prices for the cheapest model not yet confirmed. Needs Blaze (already required) |
| Perplexity Sonar | $5 per 1,000 requests plus $1 per million tokens | about 0.5 to 1 cent | Cheapest all-in-one; one request searches and answers with citations | Pricing is mid-migration to a new API and came from third-party pages; second vendor and key |
| Search API (Brave, $5 per 1,000, about 1,000 free a month) plus Claude Haiku 5.5 to pick and describe | $5 per 1,000 queries | about 1 to 2 cents | Cheap, full control over queries and filtering, no dependence on one vendor's search tool | Most code to write and maintain; works from result snippets unless pages are fetched too |
| Claude Haiku 5.5 with built-in web search | $10 per 1,000 searches | about 3 to 5 cents | Simple single call; strong at following the "no spoilers, real links only" brief | No free allowance; second vendor and key |
| OpenAI small model with web search | $10 per 1,000 calls | about 3 to 5 cents (small-model token prices not confirmed) | Simple single call | No advantage over the options above; one call can trigger several billed searches |
| Claude Sonnet 5.5 / Opus 5.5 with web search | $10 per 1,000 searches | roughly 10 to 15 / 20 to 30 cents | Best curation judgement | Token cost dominates; hard to justify for a free app |
| No AI: podcasts from Apple, plus Wikipedia and a "search for more" link | none | $0 | Zero cost and zero risk; ships first regardless | No curated articles |

Reading of the table: because the list is made once per distinct book, every low-cost option is small money at realistic early scale (1,000 distinct books finished costs between about $5 and $50). The choice therefore turns more on terms, link quality and upkeep than on price. Given the Firebase-first principle, Gemini through Firebase is the natural lead (its 5,000 free searches a month would cover roughly 1,600 new books a month at no charge) provided its terms allow storing the results; otherwise Perplexity Sonar or Claude Haiku. The free-tier version above ships first either way and remains the fallback when a budget cap is hit.

### Shared catalogue (Firestore)

- `editions/{isbn13}`: title, authors, publisher, coverUrl, pageCount, `chapters: [{title, startPage}]`, per-field source (`openlibrary` / `google` / `community`), timestamps. Keyed by ISBN because page numbers differ between editions.
- `editions/{isbn13}/proposals/{uid}`: one proposal per reader, holding their values for page count and chapters.
- **Promotion without a server (free tier):** enforced by Firestore security rules instead of a Cloud Function. Each proposal carries a fingerprint of its values. The rules allow a reader to write a shared field only when (a) the field is currently empty and the write matches their own proposal, or (b) the write matches their own proposal and names a second reader whose stored proposal has the same fingerprint. Anything else is rejected. The app performs the write automatically when either condition is met.
- **Rules otherwise:** anyone signed in can read editions and write only their own proposal; shape and size of every field validated in rules.
- Because every reader has a Google account behind them, posing as a second reader to force a change takes real effort. App Check raises the bar further, and a server-side check can replace the rules after the move to Blaze.
- The reader's own copy (`users/{uid}/books/{isbn}`) stores their overrides, so their correction takes effect for them at once regardless of the shared record.
- App Check enabled to limit abuse from outside the app.

### Security rules as built (2026-11-27)

`firestore.rules` implements the catalogue, proposals, private reader data, flags and admins described above, with 58 emulator tests in `firebase/tests/`. Points where the build refined the design:

- **List-like values are stored as strings.** Rules cannot inspect a list item by item, so chapter start pages are `"1,15,32"`, chapter titles are one per line, and authors are one display string. This lets the rules validate them fully and keeps documents small.
- **No fingerprint field.** The rules compare a reader's proposal with the edition directly, so the separate fingerprint in the earlier design is not needed.
- **Chapter titles** follow whoever sets the start pages; afterwards they can only be filled in while empty, so an agreeing reader cannot rewrite them.
- **Identifying details** (title, authors, publisher, cover) can be completed but not rewritten by readers. Cover links must point at Open Library or Google Books.
- **Admins** can correct or delete an edition and resolve flags. The `admins` collection has no client write access at all.

Known limits, to revisit before a wide release:

- The first reader to add an edition sets its title, and readers cannot change it afterwards. A wrong or abusive title needs an admin. There is not yet a way for readers to report one.
- The rules cannot check that chapter start pages are in ascending order or fall within the page count; the app does that before writing.
- A reader can create many flags by inventing item ids. App Check is the only brake on this.
- Deleting an account does not yet delete the reader's stored data; the rules allow the app to do it, but the code is not written.
- Reading plans have no collection yet; it will be added with that feature.

### Scan and lookup as built (2026-11-27)

- **One scanner for one book or many.** The camera stays open. Each recognised barcode is looked up and shown as an "Is this your book?" card; the reader taps "Add to Up next" and the scanner is ready for the next book. This replaces a separate batch mode: a tap per book keeps wrong matches off the shelf. Typing the ISBN is always available.
- **Lookups stop early.** The catalogue is asked first, then Open Library, then Google Books, stopping once title, author and page count are known.
- **Google Books is off until it has a key.** It needs an API key in `local.properties` (`GOOGLE_BOOKS_API_KEY`); without one only Open Library is used.
- **Open Library's data is uneven.** A test lookup of a Penguin Jane Eyre returned a shouting title and a page count of 271. This is what the reader-correction step (M4) is for.
- **A book nobody recognises** can still be added; it sits on the shelf under its ISBN until the reader names it.
- **Sharing happens on "Add".** If the catalogue lacks the edition and the lookup identified it, the edition is shared then, with the reader's proposal for its page count and chapters. An edition already in the catalogue is not changed here; filling its gaps is M4.
- **A book already on the shelf is recognised** and not added again, so reading progress is never overwritten.

### Contributing details as built (2026-11-27)

- **Book details screen.** Tapping a book on the shelf opens its title, author, page count and a list of chapters (start page, optional name). The reader copies the start pages from the contents page.
- **Checks before saving:** page count from 1 to 20,000; every chapter has a start page; chapters in ascending page order; none after the last page; at most 400. Messages say what to put right, in plain words.
- **The reader's own copy always takes their values** and is what the app paces them with.
- **The shared record** is filled where it has gaps. Where it holds something different, the reader's version is recorded as their proposal and the screen says the shared record will change "once another reader enters the same as you". When a second reader does, it changes on their save.
- **Chapters are compared by start page.** Different chapter names alone are not a correction. Names can be added to shared chapters that have none; existing names are not replaced unless the start pages change.
- **Naming a book nobody recognised** shares it with the catalogue at that point.
- **Clearing a value** only clears the reader's own copy; nothing is ever removed from the shared record.
- **Suggest chapter names.** When a book has no chapters yet, a button looks them up on Open Library: from the reader's own edition (with pages) if it lists them, otherwise names only from another edition of the same work. Forewords, part headings and back matter are dropped automatically (Richard's decision on forewords); the reader checks the list, removes what is not in their copy and adds pages. Nothing is shared until they save. Details in `docs/research/2026-11-27-chapter-title-sources.md`.
- **Not built:** the reader cannot yet see what the shared record currently says next to their own version, and there is no notice when their proposal is later accepted.

### Language and translation (2026-11-27)

Decided with Richard: the app assumes English for now, or the reader's device language if different, and must be properly set up for translation through Google Play.

- **Chapter-name lookups** use the language Open Library records for the scanned edition. When it records none, the phone's language is tried first, then English.
- **The app's text is British English**, all of it in `strings.xml` with a comment per string, wrapped placeholders, plural forms for counts and tone notes for translators. A test keeps it that way. The rules are in `AGENTS.md` under Translation.
- **Right-to-left** layouts are supported and captured in the on-device screenshots.
- **How translation will happen:** Google Play Console can translate app strings automatically at no cost (Grow users > Translations > App strings), working from the bundle's `strings.xml`. It needs a bundle uploaded to a draft release first, and choosing a language there overwrites any existing translation for it. Play also offers free machine translation of the store listing in ten languages and paid human translation from about USD 0.07 a word. Source: https://support.google.com/googleplay/android-developer/answer/9844778
- **Not translated by any of this:** book titles, authors and chapter names (they come from the book), and the privacy policy.
- **To check before turning a language on:** read the result on a device, since automatic translations are not reviewed by a person, and the tone rules matter more here than in most apps.

### Pacing: "this session, read up to page X"

Decided with Richard: once a book has its page numbers, the app paces the reader by telling them how far to read in each session, and that distance is set by **a finish date for the book**. Progression comes from **the app suggesting the dates**, each book slightly more ambitious than the last.

- **Per book:** the reader starts a book with a finish date and their reading days (e.g. Mon, Wed, Fri, Sun; my assumption, asked once and reused).
- **Session target** = the remaining pages shared across the sessions left before the date in proportion to each day's capacity (see Tone and gaps), counted from the page they last stopped at, shown as "Read up to page 84 (end of chapter 6), 22 pages, about 30 min".
- **Chapter snapping:** the target moves to the nearest chapter boundary when that stays within about 20% of the even split; otherwise it is a plain page number. Without chapter data it is always a page number.
- **Re-pacing:** recalculated after every session. Reading further than the target is fine and lightens later sessions. A missed or short session is absorbed by the remaining ones with no warning.
- **Unrealistic pace:** if the required pages per session rise well above the reader's measured ability (starting value: 1.5×), the app moves the finish date itself, without comment.
- **Suggested dates (the training ramp):** the first book's date comes from a short baseline (first few sessions, or a gentle default of about 10 pages a session). Each later book's suggested date assumes a few percent more pages per session than the reader sustained on the previous one, with an easier book offered after a hard one. The reader can always change the date.
- **Aspirational goal** (decided with Richard): the reader sets a pace they aspire to, "I want to read a book a week / every two weeks / a month". It is where the training is heading, not a demand on day one.
  - The app shows where the reader is now in the same terms ("currently about a book every 5 weeks") and the suggested finish dates step toward the goal book by book, never faster than the ability profile supports.
  - Books differ in length, so the goal is converted to pages per week using a typical book length (the average of the reader's own shelf, about 300 pages until known). A 900-page book is given proportionally longer and does not count as falling behind. (My call.)
  - The goal can be changed or removed at any time; with no goal set the app just paces each book to the reader's ability.
  - Reaching the goal pace is celebrated; distance from it is shown only as progress made, never as a shortfall.
- Timed sessions measure pace (pages per minute), which turns page targets into time estimates.

### Pacing as built (2026-11-27)

- **Adding a book partway through** (Richard's request): an optional "Already started? Page you're on" box when adding, and again when starting, so pacing begins from where the reader is.
- **Starting a book:** the reader picks reading days, optionally the days with more time, and a finish date. The app suggests the date; the reader can choose their own or return to the suggestion.
- **Today:** one card per book being read, with the target page, the chapter it ends, pages and estimated minutes, a page-edge progress bar with a bookmark at the target, and a week chart (solid for read, outlined for planned, nothing for a day off).
- **A session:** "Start session" runs a timer with pause; "Log pages" skips it. Either way the only required entry is the page reached, pre-filled with the target. A summary follows.
- **After reading today** (3 December 2026): a book's card celebrates the pages read today and shows the next session's stopping point, planned from tomorrow, so today's reading is not asked for again and tonight's target is the one tomorrow morning shows. Reading more today is still welcome and counts.
- **Everything is recalculated from where the reader is today**, so there is no stored notion of a missed session. A finish date that has passed, or that would need more than one and a half times the reader's usual amount, is moved and saved without comment.
- **Targets are capped** at one and a half times what the reader usually manages on that weekday.
- **Growth** ("You now average 24 pages a session, up from 15") is shown only after eight days of reading and only when the figure has gone up.
- **Several books at once** each get their own card and target.
- **Changing the plan:** "Change days or date" under a book on the Today screen reopens the reading days and finish date. Saving keeps the reader's place and start date.
- **Reading log:** "See your reading log" on the Today screen lists every session, newest first. A session logged by mistake can be removed; if it was the latest in its book the reader's place goes back to where it began, and a book it had finished is being read again. Sessions cannot be edited, only removed and logged again.
- **Shared record:** Book details says how many pages or chapters other readers currently see, only when that differs from the reader's own.

### Progression and finishing as built (2026-11-27)

- **Goal:** on the Plan screen the reader completes "I'd like to read a book…" with every week, every two weeks or every month. Tapping the chosen one again removes it. The wording says it is a direction, not a deadline.
- **Current pace** is stated as "about a book every N days", using the average length of the reader's own books, and only once there is a log. Reaching the goal pace is celebrated; being short of it is never mentioned.
- **What's ahead:** books being read keep their dates; waiting books are lined up shortest first, each starting the day after the one before, with dates stepping 5% quicker per book while the reader is short of their goal, up to the goal's own pace and never past it. Every book is paced at the reader's ability as it is today: a book that starts weeks ahead is not eased back as if after a break. Tapping a book opens its details, where a missing page count can be added.
- **Finishing a book** opens a screen with the pages and days it took, buttons to the review sites the reader uses (Goodreads, Hardcover, StoryGraph, switchable on the You screen and remembered on the phone), the suggested next read with a date and up to two alternatives, and related links.
- **Related links come from free sources only for now:** Apple's podcast search and Wikipedia in the reader's language, kept only when they name the book or its author. A live check returned sensible results for three well-known books and nothing for a made-up title.
- **Different from the original plan:** related links are fetched fresh each time and not stored on the shared edition. Storing them once per book was to save AI cost, and there is no AI step yet.
- **Not built:** AI picking and describing the best links, its remote off-switch, and "Flag as inaccurate". These need Firebase AI Logic enabled on the project, which is a console step. Until then nothing on screen is AI-written, so there is nothing to flag. The security rules already accept flags.

### Release prep as built (2026-11-28)

- **Deleting an account** now deletes the reader's shelf, sessions, settings, their proposals for the books on their shelf, and any flags they raised, before the sign-in account itself. If any of that fails the account is kept so they can try again. Details already accepted into the shared catalogue stay.
- **Reminders:** off unless switched on from the You screen. One evening notification (19:00, fixed for now) on the reader's reading days, only when a book is in progress and nothing has been read that day. After three go unanswered the app stops until the reader next logs a session. The wording is an invitation: "A few pages today? Your book is ready when you are."
- **Launcher icon:** a cream bookmark on the app's green. A cartoon logo is being developed separately (`docs/design/`).
- **Crash reporting:** Firebase Crashlytics.
- **Privacy policy:** a draft in `docs/privacy-policy-draft.md`, with the points only the owner can settle marked.
- **Build memory** raised to 4 GB after combined builds failed intermittently.
- **Still to do before release:** publish the privacy policy at a public address; register release and Play signing fingerprints in Firebase; register App Check; deploy the current security rules; decide whether to shrink the release build (currently off); run the Play policy check; check the name on Google Play; translations.

### AI picks and flagging as built (2026-11-28)

- **Off until switched on.** The app asks nothing of AI until the owner provisions Firebase AI Logic and sets two Remote Config values in the console: `ai_related_enabled` (true) and `ai_related_model` (a current Gemini model name). The same switch turns it off again without a release. Until then the finished screen shows the plain list as before.
- **What the AI may do.** It is sent the book's title and author and a numbered list of the titles the app fetched, never the links. It may answer only with numbers from that list and one short line about each. The app throws away anything else: unknown numbers, repeated numbers, any line containing a link, anything over 160 characters, more than five picks. A reply it cannot use means the plain list stays.
- **Labelled.** When AI chose the list the section says so: "Chosen and described by AI from Apple Podcasts and Wikipedia results. It can get things wrong."
- **Flag as inaccurate** under each AI-chosen item, with an optional reason. The item is hidden for that reader at once and stays hidden; the flag (what was shown, the reason) is stored for an admin to review in the Firebase console. Flags are deleted with the account.
- **Only for books with an ISBN**, since flags are filed against an edition.
- **Differs from the plan:** picks are made per reader when they finish a book, not stored once on the shared edition record, so each finish costs one AI request. Admin correction of a flagged item therefore has nothing shared to correct yet; flags are a record of what went wrong. Storing picks on the edition needs new security rules and is the natural next step if usage grows.
- **Tried once against the real service** (28 November 2026, `gemini-3.5-flash-lite`, from the emulator): given four links for Jane Eyre, one of them an unrelated gardening podcast, it chose the three relevant ones and described each in a sentence. The first wording came back bland, a second gushing; the prompt now asks for a short, plain, modest note and forbids praise words, which gives lines such as "Listen to a discussion about the classic novel and its writer." It is still off in Remote Config.

### Leaving a book, and widgets, as built (2026-11-28)

- **Set aside for now** (on Book details, for a book being read): the book goes back to Up next with the reader's place kept and its finish date dropped. Starting it again asks for days and a date as usual and carries on from the same page.
- **Remove from shelf** (on Book details, any book, after a confirmation): the book comes off the reader's shelf. Sessions already logged stay in the reading log and still count towards the reader's pace, because that reading happened. What the reader shared about the edition stays shared.
- **Book details is reachable from the Today screen** by a link under each book, as well as from the shelf.
- **Home screen widgets:** "Today's reading" (3×2: "Read up to", the page, the book, a progress bar, pages to read) and "Today's page" (2×1: the page and the book). Both open the app when touched and use the app's own colours in light and dark. With more than one book on the go they show the first, as the Today screen does.
- **Keeping widgets right:** they show what the Today screen last worked out. A daily job just after midnight works it out again while a widget is on the home screen. If the figure on hand is from an earlier day the widget shows the book and "Open for today's page", never a page number that may be wrong. With nothing being read it says "Ready when you are".

### Tone and gaps

Decided with Richard: the app is never bullying or judgemental. If a reader cannot read for a period of time, this is generally not remarked upon; the app simply adapts. It understands that some days, such as weekends, allow more reading than others.

- **No remarks on absence.** No "you missed 3 sessions", no "welcome back, it's been 12 days", no streak counters, no red or warning states. Opening the app after a gap shows today's target as if nothing happened.
- **Silent re-pacing.** After a gap the remaining pages are spread over the sessions left. If that would push targets beyond the reader's proven ability, the app moves the finish date itself and simply shows the new date; the reader can change it back. (My call; this replaces the earlier "offer a later date" prompt.)
- **A long gap resets gently.** After a longer break (starting value: two weeks) the first targets back are smaller than before and build up again, as a returning runner would.
- **Days differ.** Targets are not an even split. Each day of the week has its own capacity, learned from the reader's logs and seeded by an optional setup question ("which days do you usually have more time?"). A weekend session might be 40 pages and a Tuesday one 12.
- **Unplanned reading counts.** Reading on a day with no session planned is logged the same way and lightens what remains.
- **Reminders** are opt-in, phrased as an invitation, and go quiet by themselves when the reader stops responding to them.
- **Copy rules** for every screen and notification: describe what is next, celebrate what was done, never mention what was not done. Stats only ever compare the reader with their own past in a positive direction.

### After the session: log, profile, adapt

Decided with Richard: when a session ends the reader logs how far they got; the app builds a profile of their ability from those logs and adapts future sessions around it.

- **Log:** the page reached is the only required input (pre-filled with the target, one tap if they hit it). Time comes from the timer when used, or an optional "about how long?" otherwise.
- **Ability profile** (per reader, recomputed from the session log, recent sessions weighted most; contents are my proposal):
  - typical pages per session, and the comfortable range
  - pages per minute, when time is known
  - how often and by how much targets are met, beaten or missed
  - which reading days actually happen (e.g. Sundays reliable, Wednesdays often skipped)
  - a per-book difficulty factor, since a dense book reads slower than a light one
- **Adaptation:** the profile feeds three things: the size of the next session targets for the current book (weighted toward reliable days), the trigger for offering a later finish date, and the suggested finish date for the next book.
- The profile is shown to the reader as encouragement ("you now average 24 pages a session, up from 15"), never as a score to fail.
- Chapters and books finished are the celebrated moments.

### Screens (first version)

1. **Add book**: scan → match card → fill gaps → chapter entry.
2. **Shelf**: up next / reading / finished; shows which books still lack page or chapter data.
3. **Today**: the current book and its target, "Read up to page X", with "Start session" and "Log pages".
4. **Session**: timer with pause, then "what page did you reach?", with chapter progress.
5. **Plan**: books laid out in order with their finish dates, the reader's current pace and their aspirational goal.
6. **Welcome and sign-in**: a short explanation of the app, "Continue with Google", then goal setup. Nothing else is reachable until signed in.
7. **Account and settings**: reminders, review services, sign out, delete account and data.

### Look and feel

Decided with Richard: the UI takes reasonable, but not copyright-infringing, influence from fitness apps such as Google Health, Strava, Apple Health, Fitbit and others.

- **Borrowed as general patterns** (common across the whole category, so nobody's property):
  - a Today screen led by one clear target card with a progress arc
  - a post-session summary card: pages, time, pace, chapter reached, like a workout summary
  - weekly bar charts and trend lines for pages and pace
  - personal bests and milestones ("longest session", "first 50-page day")
  - a history of sessions as a simple timeline
  - a plan view that reads like a training calendar
- **Not taken from any of them:** names, logos, icons, illustrations, wording, colour schemes, typefaces, exact screen layouts, or signature visuals that identify a specific app (for example Apple's three concentric coloured activity rings or Strava's orange). No screen should be mistakable for one of theirs.
- **Its own identity: "warm and bookish", chosen by Richard from three mocked-up styles, with a dark mode.** Paper tones, deep green as the one accent, bookmark red for today's marker, serif titles (EB Garamond) with a clean sans (Work Sans), chosen by Richard from five mocked-up pairings, and progress shown as a page edge with a bookmark. The dark scheme keeps the same warmth: a brown-black page, cream text and a lightened green. Built on Material 3 with dynamic colour off so the identity is consistent, and full accessibility (contrast checked by a test, large text, screen-reader labels on every chart). Mockups: https://claude.ai/artifact/K47r2BT7NZxiAi8BXdaJP2
- **Fitness-app habits deliberately left out** because they break the tone rules: streaks, leaderboards, comparisons with other people, "you're behind" nudges, closing-rings pressure.
- After the style is chosen, the palette, type and two further screens (Session summary, Shelf) are mocked up in it and agreed before the screens are built.

### Technical calls (mine; correct any you disagree with)

- **Application ID** `com.agilepixel.tsundoku` (set by Richard), app name "Tsundoku Coach". minSdk 26; compile/target the latest stable SDK (36 is installed locally).
- **UI:** Compose, Material 3, edge-to-edge, Navigation 3, single activity.
- **Data:** Firestore with its offline cache as the single store, behind repository interfaces. Personal data under `users/{uid}/books`, `/sessions` (append-only), `/plans`.
- **Accounts:** registration required before use (decided by Richard). Firebase Authentication with Google sign-in only, through Android's Credential Manager; no anonymous or email accounts in the first version, and the sign-in layer is kept separate so other providers can be added later. In-app sign-out and account deletion (a Play requirement). The Google sign-in setup needs the app's signing fingerprints registered in Firebase.
- **Scanning:** CameraX with ML Kit barcode scanning, so the camera can stay open for scanning several books in a row (needs the camera permission; Google's one-shot code scanner cannot do continuous scanning). **HTTP:** Ktor or Retrofit client for Open Library and Google Books, with a descriptive User-Agent as Open Library requests.
- **DI:** Hilt. **Background:** WorkManager for reminders.
- **No Cloud Functions in the first version** (they need the Blaze plan). Firestore rules and their tests live in `firebase/`.
- **Google Books** fallback uses a free API key restricted to the app.
- **Versions:** resolved at scaffold time from the template and current docs, held in `gradle/libs.versions.toml`; not pinned from memory.

### Modules

- `:core`: pure Kotlin/JVM, no Android. ISBN validation and conversion, merging lookup results, chapter-interval validation, session-target pacing, chapter snapping, re-pacing, pace estimation, finish-date suggestion. Built test-first.
- `:app`: Compose UI, view models, Firestore repositories, book API clients, auth.
- `firebase/`: Firestore security rules, indexes and emulator tests for the rules.

## Build order

Each milestone ends with a passing build and a commit. The main loop comes first.

- **M0. Scaffold.** Install the `android` CLI (not on the path); `android create empty-activity` into the repo root; `.gitignore`, version catalog, `:core` module, Hilt, lint and tests wired; `CLAUDE.md` with build commands; design saved to `docs/superpowers/specs/2026-11-27-tsundoku-coach-design.md`. First commit on `main` (includes existing `.agents/`, `.claude/`, `.mcp.json`, `skills-lock.json`; excludes `settings.local.json`).
- **M0.5. Visual direction.** Today screen mocked up in three styles for Richard to choose from; then Session summary and Shelf in the chosen style for approval; then the Compose theme and shared components (target card, progress arc, chart, summary card).
- **M1. Book core.** In `:core`, test-first: ISBN handling, lookup-result merging, chapter validation and interval derivation.
- **M2. Firebase.** Create the Firebase project and Android app on the free Spark plan (I will confirm project name and account with you first), Google sign-in gate (welcome screen, sign-in, sign-out, delete account), signing fingerprints registered, App Check, Firestore rules with emulator tests.
- **M3. Main loop, lookup half.** Scan (single and batch) → shared catalogue / Open Library / Google Books → match card → save to the reader's "Up next" shelf.
- **M4. Main loop, contribute half.** Gap-filling form, chapter entry, proposals, rules-based promotion, personal overrides. End-to-end check with two test accounts.
- **M5. Pacing.** In `:core`, test-first: session target from finish date and reading days, chapter snapping, re-pacing, unrealistic-pace detection. Then start-a-book flow (date and reading days), Shelf, Today with the "read up to page X" target, timer session, quick log, chapter progress, measured pace.
- **M6. Progression.** Next-read suggestion on finishing a book, suggested finish dates from measured pace with the book-to-book ramp, the aspirational goal (book a week / two weeks / month), Plan screen showing current pace against it, onboarding.
- **M7. Finishing a book.** Finish screen with review links (Goodreads, Hardcover, StoryGraph), related podcasts and Wikipedia candidates, Gemini free-tier ranking through Firebase AI Logic, shared caching on the edition record, AI labelling, "Flag as inaccurate" with the `flags` collection and admin rules. (The paid web-search job is not in the first version.)
- **M8. Release prep.** Reminders, icon and theme, privacy policy (must cover user-contributed book data), Crashlytics, Play policy check.

Skills to use while building: `superpowers:writing-plans` per milestone, `superpowers:test-driven-development`, `android-cli`, `navigation-3`, `edge-to-edge`, `testing-setup`, `firebase-auth-basics`, `firebase-firestore`, `firestore-rules-creation`, `firebase-crashlytics`, `play-policy-insights`.

## Verification

- `./gradlew :core:test`: ISBN-10/13 conversion and checksums; merge precedence; chapter lists rejected when out of order or beyond page count; session targets always sum to the remaining pages and end on the last page by the finish date; chapter snapping stays within tolerance; re-pacing after a short, missed or over-long session; weekend targets larger than weekday ones when the profile says so; a two-week gap produces smaller restart targets and a moved date with no "missed" state anywhere in the output; the date moves when the required pace passes the threshold; suggested dates rise gently book to book.
- `./gradlew test lint assembleDebug` clean at every milestone.
- Firebase emulator tests: a client cannot write a shared field that does not match its own proposal; a reader cannot touch another reader's data or proposal; the first proposal fills an empty field; a single differing proposal does not change a filled field; two matching proposals do.
- On an emulator (`android run`, `android layout`, `android screen capture`): scan or enter a real ISBN and see the match card; add chapters; sign in as a second reader, enter the same ISBN and see the chapters already present; propose a correction and confirm it applies only to that reader until a second agrees; run a timed session and a quick log; confirm Today and Plan update; log offline and confirm it syncs.

## Open items (not blocking setup)

- Name and package availability check on Play.
- Free versus paid: not discussed; first version assumed free.
- Photographing the contents page to read chapters automatically: later.
- Snapping tolerance, the 1.5× threshold and the book-to-book ramp are starting values to tune with real use.
