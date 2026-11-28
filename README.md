# Tsundoku Coach

*Tsundoku* (積ん読): buying books and letting them pile up unread.

Tsundoku Coach is an Android app for people who want to read more, or who feel guilty about the books they own and have not read. It treats reading like training for a 5k: small, paced sessions that build up over time, with no judgement when life gets in the way.

**Status:** in development. The main loop works end to end against local test services: add a book, get a paced target, log sessions, finish, and pick the next read. It has not yet been released or tried by real readers. The name was chosen from several variations; its availability on Google Play has not been checked yet.

## How it works

1. **Scan a book's barcode.** The app looks the book up and asks the reader to fill in anything missing, including the page each chapter starts on.
2. **Shared catalogue.** What a reader adds is saved for everyone, so the next person to scan that edition gets it straight away.
3. **Get a target.** Each session the app says how far to read, for example "read up to page 84, the end of chapter 6", paced to a finish date for the book.
4. **Log how far you got.** The app learns what the reader can manage, on which days, and adapts future sessions.
5. **Build up.** The reader sets an aspiration such as a book a month, and each new book is paced a little more ambitiously than the last.
6. **Finish.** The app suggests the next book from those scanned in advance, links out to review sites, and offers related podcasts and articles.

The app never remarks on missed sessions or gaps. It adjusts and carries on.

## Building

Requirements: JDK 17 and the Android SDK (platform 37.0). The build also needs the Firebase config file, which is not committed; with the Firebase CLI signed in, run `firebase apps:sdkconfig ANDROID -o app/google-services.json` once.

```bash
./gradlew assembleDebug      # build the debug app
./gradlew :core:test         # run the logic tests
./gradlew testDebugUnitTest  # run the app's unit tests
./gradlew lintDebug          # run Android lint
```

The debug APK is written to `app/build/outputs/apk/debug/`. Opening the folder in Android Studio also works.

## Project layout

| Path | Contents |
|---|---|
| `app/` | The Android app (Kotlin, Jetpack Compose, Material 3, Hilt, Navigation 3) |
| `core/` | Reading and pacing logic in plain Kotlin, independent of Android |
| `docs/superpowers/specs/` | Design documents |
| `docs/research/` | Research notes |
| `firestore.rules`, `firebase/` | Database security rules and their tests |
| `scripts/` | Helper scripts, such as the on-device test runner |
| `AGENTS.md` | Working guide for AI coding agents and contributors |

## Technology

Kotlin and Jetpack Compose on Android (minimum Android 8.0), with Firebase for sign-in and storage. The app is designed to run within Firebase's free tier.

## Documentation

- [Design](docs/superpowers/specs/2026-11-27-tsundoku-coach-design.md): what the app does, the decisions behind it, and the build order.
- [Similar apps](docs/research/2026-11-27-similar-apps.md): what else exists and where this app differs.
- [Chapter title sources](docs/research/2026-11-27-chapter-title-sources.md): which free APIs can pre-fill chapter names.
- [Privacy policy draft](docs/privacy-policy-draft.md): what the app stores and sends, awaiting the owner's review.
- [AGENTS.md](AGENTS.md): conventions and rules for working in this codebase.
