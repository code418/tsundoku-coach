# Tsundoku Coach: guide for coding agents

An Android app that trains people to read more, the way a couch-to-5k plan trains a runner. A reader scans a book's barcode, the app learns its page count and chapter page numbers, and each session it says "read up to page X". Session logs build a profile of the reader's ability and future sessions adapt to it.

The full design, including what was decided and why, is in [`docs/superpowers/specs/2026-11-27-tsundoku-coach-design.md`](docs/superpowers/specs/2026-11-27-tsundoku-coach-design.md). Read the relevant section before changing behaviour. Its "Build order" lists the milestones; Done so far: M0 (scaffold), the theme from M0.5, and from M2 the Firebase project and the Google sign-in gate. Also from M2: App Check in the app and tested Firestore rules. The Firestore database exists in `europe-west2` (London) with the rules deployed (last deployed 28 November 2026, including `longerDays`). Also done: M1 (book logic), M3 (scan or type an ISBN, look it up, add it to the Up next shelf) and M4 (book details: fill in or correct title, author, page count and chapters, with the second-reader rule for corrections). Chapter names can be suggested from Open Library (`ChapterSuggestions` in `core/`, `OpenLibraryChapterNames` in the app). The app is set up for translation (see Translation below). M5 (pacing) is built: start a book with reading days and a finish date, the Today screen with "read up to page X", the session timer and quick log, and the ability profile (`core/.../pace/`, `app/.../reading/`, `ui/today`, `ui/startbook`, `ui/session`). M6 (progression) is built: the aspirational goal, current pace and Plan screen (`ui/plan`), and next-read suggestions. A book can be set aside (back to Up next, place kept) or removed from the shelf, from Book details. Two home screen widgets show today's page (`app/.../widget/`). A reading log lists sessions and lets one logged by mistake be removed (`ui/log`); Book details shows where the shared record differs from the reader's. M7 (finishing a book) is built with free sources only: review links, next read, and related podcasts and Wikipedia pages (`ui/finished`, `core/.../related/`). From M8 (release prep): account deletion removes the reader's stored data (`ReaderDataEraser`), opt-in reminders (`core/.../remind/`, `app/.../remind/`), the launcher icon, Crashlytics, and a privacy policy draft in `docs/`. Also from M7: AI picks of related links (`RelatedPicker` in `core/`, `GeminiRelatedAdvisor` and `FirestoreFlagRepository` in `app/.../related/`) with "Flag as inaccurate". It is built but switched off: it does nothing until Firebase AI Logic is provisioned (done on 28 November 2026) and the Remote Config values `ai_related_enabled` and `ai_related_model` are set in the console. The Gemini call was tried once against the live project on 28 November 2026 with `gemini-3.5-flash-lite` and worked (`LiveGeminiCheck`, which only runs when asked for by name). Tried on a real phone (Pixel 8a, 28 November 2026) against the live project: Google sign-in, scanning a barcode, lookup, and adding a book all worked. The reminder job is checked by `ReminderWorkerTest` (run by hand; see its header) and the signed release build installs and starts on the emulator. Also on the phone: entering a page count (which wrote the shared record), starting a book, and the Today target. The signed release build was then installed on the same phone: Google sign-in worked and the shelf and Today target came back from the account. Not yet tried for real: logging sessions through to finishing a book. App Check is enabled in the console but not enforced; each phone's debug token must be registered before it is.

## Layout

| Path | What it holds |
|---|---|
| `core/` | Pure Kotlin, no Android. Book rules (ISBN, chapters), pacing, progression. |
| `app/` | The Android app: Compose UI, view models, repositories, dependency injection. |
| `firebase.json`, `.firebaserc` | Firebase project, sign-in and emulator config. |
| `firestore.rules` | Firestore security rules. The data model they assume is documented at the top of the file. |
| `firebase/` | Tests for the security rules. |
| `scripts/device-tests.sh` | Runs the on-device tests against local Firebase emulators. |
| `docs/superpowers/specs/` | Design documents. |
| `docs/research/` | Research notes, such as the survey of similar apps. |
| `docs/design/` | Artwork: the logo drafts. `logo-v3-c-taller.svg` is the chosen logo (the owner's own drawing, `logo-v3.svg`, with a taller pile). `python3 scripts/logo-to-icon.py docs/design/logo-v3-c-taller.svg` turns it into the launcher icon and the store icon; `ic_bookmark` stays as the notification and themed icon. |
| `docs/privacy-policy-draft.md` | Draft privacy policy, to keep in step with what the app stores and sends. |
| `docs/owner-todo.md` | What is waiting on the owner: road-testing notes, release steps, parked decisions. |
| `docs/play-release-checklist.md` | Hand check against Google Play's rules: permissions, reviewer sign-in, the Data safety form. |
| `hosting/` | The public privacy page, generated; do not edit by hand. |
| `docs/store/` | Draft Play Store listing text, the 512px icon and the feature graphic. |
| `gradle/libs.versions.toml` | Every dependency version. |

Application ID and package: `com.agilepixel.tsundoku`. Core logic lives under `com.agilepixel.tsundoku.core`.

## Commands

```bash
./gradlew :core:test            # logic tests, fast, no Android needed
./gradlew testDebugUnitTest     # app unit tests
./gradlew lintDebug             # Android lint
./gradlew assembleDebug         # build the debug APK
./gradlew :core:test assembleDebug testDebugUnitTest lintDebug   # everything, before committing
```

Security rules tests (needs Node and Java 21 or newer; they run in the local Firestore emulator and touch nothing live):

```bash
cd firebase && npm install && npm test
```

If the default `java` is older than 21, point `JAVA_HOME` at a newer one first, for example Android Studio's bundled JDK.

On-device tests (needs a connected Android device or emulator; they use local Firebase emulators and touch nothing live):

```bash
FIREBASE_JAVA_HOME=/path/to/jdk21-or-newer scripts/device-tests.sh
```

They run the real Firestore code against the real security rules, and save a light and dark picture of each screen to `app/build/outputs/connected_android_test_additional_output/`. That is the way to look at screens behind sign-in without signing in.

Requires JDK 17 and an Android SDK with platform 37.0. `local.properties` (not committed) must point at the SDK.

The build also needs `app/google-services.json`, which is not committed. With the Firebase CLI signed in to an account that can see the project, create it with:

```bash
firebase apps:sdkconfig ANDROID -o app/google-services.json
```

## Firebase

Project `tsundoku-coach-app` (see `.firebaserc`), on the free Spark plan. `firebase.json` holds the sign-in provider config; deploy changes with `firebase deploy --only auth`. Deploy rule changes with `npx firebase-tools@latest deploy --only firestore`, after the rules tests pass. Google sign-in only works for builds signed with a fingerprint registered on the Firebase Android app (`firebase apps:android:sha:create`); each developer's debug key and the release key need adding.

## Rules that come from the design

These are product decisions, not style preferences. Do not trade them away for convenience.

- **Tone: never bullying or judgemental.** No streaks, no "you missed", no "welcome back, it's been N days", no red or warning states for reading behaviour, no comparisons with other people. Copy describes what is next and celebrates what was done; it never mentions what was not done. Gaps in reading are not remarked on; the app re-paces silently.
- **Free tier first.** The app runs on Firebase's free Spark plan. No Cloud Functions, no paid APIs, no server code. Everything runs in the app, guarded by Firestore security rules and App Check. Keep Firestore reads and writes low: one document per book edition, cache on the device, no listeners on shared data. If a feature seems to need a server, stop and raise it.
- **Quota exhaustion must degrade calmly.** When Firestore refuses a request, keep working from the on-device copy and show a calm message. Never loop retries.
- **AI never supplies facts or links by itself.** It only picks and describes from candidates the app fetched. Anything AI-written is labelled and can be flagged as inaccurate by the reader.
- **Shared book data is edition-specific**, keyed by ISBN-13, because page numbers differ between editions. A reader's correction applies to their own copy at once and reaches the shared record only when a second reader agrees.
- **Sign-in is required** before any use, Google sign-in only for now.
- **Look and feel** borrows general fitness-app patterns (target card, session summary, charts) but nothing that identifies a specific app.
- **Visual style is "warm and bookish", in light and dark.** Paper-toned surfaces, deep green as the one strong accent, bookmark red used sparingly, EB Garamond (serif) for titles and the big page number, Work Sans (sans) for everything else. EB Garamond has fine strokes, so it is used only at 22sp and above and never lighter than Medium. Every screen must work in both light and dark mode.

## Translation

The app ships in British English and is set up so Google Play can translate it. Play's free automatic translation (Play Console > Grow users > Translations > App strings) works from the `strings.xml` inside the uploaded bundle, so that file is the single source of everything a reader sees. `TranslationReadinessTest` enforces the first four rules.

- **No text in code.** Every word a reader sees or a screen reader speaks comes from `app/src/main/res/values/strings.xml`. Sample data in `@Preview` functions is the only exception.
- **Wrap every placeholder**: `<xliff:g id="title" example="Jane Eyre">%1$s</xliff:g>`. Always numbered (`%1$s`, never `%s`), so translators can reorder them and cannot break them.
- **Counts use `<plurals>`** with `pluralStringResource`. "1 page" and "532 pages" differ, and some languages have six forms. A position such as "Chapter 3" is not a count.
- **Never build a sentence by joining strings.** One whole sentence per string, with placeholders. Short facts on a line may be joined with `R.string.fact_separator`, and authors with `R.string.author_separator`.
- **Give each string a comment** saying where it appears and what any placeholder holds. Translators see strings out of context. The note at the top of the file carries the tone rules; keep it current.
- **Mark what must not be translated** with `translatable="false"` (the app name). Keys, IDs and configuration never go in string resources; use `BuildConfig`.
- **Lay out with start and end, never left and right**, and use auto-mirrored icons for arrows, so right-to-left languages work. `ScreenshotsTest` captures key screens right-to-left; add new screens there.
- **Leave room.** Translated text is often a third longer. Let text wrap; do not fix widths or heights around English wording.
- **Format numbers and dates for the reader's locale**, not by hand.
- **Testing:** debug builds include two made-up languages, "English (XA)" (stretched, accented text that exposes hard-coded strings and tight layouts) and "Arabic (XB)" (right-to-left). Pick them in the phone's language settings.
- **Adding a translation to the repo** means adding a `values-xx/strings.xml`; the app's language list (`generateLocaleConfig`) updates itself. `res/resources.properties` records that the default text is `en-GB`.

## How to work here

- **Logic goes in `core/`, test-first.** Pacing, validation and anything else that can be expressed without Android belongs there with tests written before the code. `app/` should stay thin.
- **Versions live only in `gradle/libs.versions.toml`.** Look up current versions; do not pin from memory.
- **Compose BOM is held at 2026.09.00 on purpose.** Newer releases need compile SDK 37.1. Raise the BOM and `compileSdk` together.
- **Wrap every screen in `Surface` or `Scaffold`.** They set the text colour for what is inside. A plain `background` leaves text black, which is invisible in dark mode (this happened on the Today screen). Selections use the green (`primaryContainer`); the soft red is only for today's marker and gentle messages.
- **Use the theme, never literal colours.** Colours come from `MaterialTheme.colorScheme` and text styles from `MaterialTheme.typography` (`app/.../ui/theme/`). The role of each colour is described at the top of `Color.kt`. Dynamic (wallpaper) colour is off on purpose. `ColorContrastTest` must keep passing when a colour changes. Give every screen a light and a dark `@Preview`.
- **The data model lives at the top of `firestore.rules`.** Any new collection or field must be added there, in the validators, and in `firebase/tests/` before the app writes it; anything the rules do not mention is refused. Change the rules and their tests together, and try to break your own change before trusting it.
- **No lists in shared documents.** Security rules cannot check a list item by item, so list-like values are stored as single validated strings: chapter start pages as `"1,15,32"`, chapter titles one per line, authors as one display string. Convert at the repository boundary.
- **Shared facts need a proposal.** Page count and chapters on an edition can only be written alongside the reader's own proposal, and corrected only with a second reader's matching proposal. See the "Shared facts" note in `firestore.rules`.
- **App Check is installed at startup** (`AppCheckInstaller` in `app/src/debug` and `app/src/release`). Debug builds need their debug token registered in the Firebase console.
- **Books go through `LibraryRepository` and `BookFinder`** (`app/.../books/`). `BookFinder` asks our catalogue first, then Open Library, then Google Books, and stops as soon as title, author and page count are known. When a Firestore document shape changes, update `FirestoreLibraryRepository`, `firestore.rules`, the rules tests and `FirestoreLibraryRepositoryTest` together.
- **Do not write to Firestore straight after switching user.** Firestore picks up a new sign-in a moment later, and a write in that gap can be sent as the previous user and lost. The app does not switch users quickly, but tests do: see `signInAsNewReader` in `FirestoreLibraryRepositoryTest`.
- **Writes are treated as saved if the server is slow to answer** (`commit` in `FirestoreLibraryRepository`), so the app works offline. A later rejection of such a write is not shown to the reader.
- **Anything new that is stored for a reader must also be deleted by `FirestoreReaderDataEraser`**, and listed in `docs/privacy-policy-draft.md`. Its on-device test checks nothing is left behind.
- **Reminders are an invitation.** They are off by default, only on reading days, never mention time passed or pages owed, and stop after three go unanswered (`ReminderPolicy`). Do not add other notifications without the owner's say.
- **Do not run `assembleRelease` in the same command as `lintDebug`.** Lint reads a generated file the release build rewrites, and the two collide now and then (`lintAnalyzeDebugUnitTest FAILED`, file not found). Run the release build separately.
- **If the emulator drops offline when Gradle installs the tests**, install both packages with `adb install -r` and run a test class directly with `adb shell am instrument -w -e class <class> com.agilepixel.tsundoku.test/androidx.test.runner.AndroidJUnitRunner`.
- **Give the emulator half a minute after it starts** before running the on-device tests; started too soon it drops offline during install and the run reports 0 tests.
- **The AI switch lives in Remote Config**, not in code: `ai_related_enabled` (off by default) and `ai_related_model`. The model name is deliberately not in the app, so it can be changed or the feature turned off without a release. The AI is only ever shown a numbered list and may only answer with numbers from it (`RelatedPicker`); keep it that way.
- **The release build is signed with an upload key kept outside the repo.** `local.properties` (not committed) holds `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD` and `RELEASE_KEY_ALIAS`; without them the release build is left unsigned. The key and its password are secrets: never commit, print or share them. Its fingerprints are registered on the Firebase Android app. Once Play App Signing is on, Play's own signing fingerprint must be registered too.
- **The public privacy page is built from `docs/privacy-policy-draft.md`** by `python3 scripts/build-privacy-page.py` into `hosting/`, and deployed with `npx firebase-tools@latest deploy --only hosting` (owner's confirmation first). It is live at https://tsundoku-coach-app.web.app. Edit the Markdown, never the HTML.
- **Widgets draw from a snapshot, never the network.** The Today screen saves what it worked out (`TodayWidgets`), and a daily job refreshes it just after midnight while a widget is on the home screen. A snapshot from an earlier day is never shown as today's page; the widget invites the reader in. Signing out clears it. Widget text follows the same tone and translation rules as the app. To look at the widgets with sample data, run `WidgetPreviewHelper` (see its header).
- **Screens are stateless.** A screen takes its state and callbacks as parameters, with the view model wired up in `Navigation.kt`. This keeps previews and `ScreenshotsTest` simple; add each new screen to `ScreenshotsTest`.
- **Local addresses need care on Android 17.** Apps targeting SDK 37 cannot reach local-network addresses such as `10.0.2.2` without a runtime permission. On-device tests reach the emulators through `adb reverse` and `127.0.0.1` instead.
- **Sign-in goes through `AuthRepository`** (`app/.../auth/`). Screens never touch Firebase directly. Everything behind `AppRoot`'s sign-in gate can assume a signed-in reader.
- **Dependency injection is Hilt** (with KSP). Repositories are interfaces bound in `app/.../di/`.
- **Navigation is Navigation 3**; screens are entries in `Navigation.kt`.
- **User-facing text goes in string resources**, written to the tone rules above.
- **Creating or changing cloud resources** (the Firebase project, its plan, security rules deployment) needs the owner's confirmation first.
- Commit only when asked. Use Conventional Commits (`feat:`, `fix:`, `chore:`, `docs:`, `test:`).
