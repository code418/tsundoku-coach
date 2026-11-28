# Google Play release checklist

A hand check of the app as built on 28 November 2026 against the three areas Play reviews most often: permissions, sign-in for reviewers, and the Data safety form. It was done by reading the code and the built release package, not by Google's tooling, and it is not a guarantee of approval. Recheck it when the app changes what it stores, sends or asks permission for.

## 1. Permissions

Taken from the built release package, so it includes what libraries add.

| Permission | Asked by | Notes |
|---|---|---|
| `CAMERA` | The app | Barcode scanning only. Asked when the scanner opens; typing the ISBN works without it. The camera is declared as not required, so phones without one can install. |
| `POST_NOTIFICATIONS` | The app | Asked only when the reader switches reminders on. |
| `INTERNET`, `ACCESS_NETWORK_STATE` | The app, Firebase | Ordinary. |
| `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` | WorkManager (the daily reminder) | Ordinary. The app starts no foreground service itself, so no foreground service type needs declaring. |
| `USE_BIOMETRIC`, `USE_FINGERPRINT` | Google's sign-in library | The app never asks for a fingerprint. |
| `READ_GSERVICES` | Google Play services | Ordinary. |

**Result:** none of these is on Play's restricted list (SMS, call log, location, all-files access, exact alarms, installed-apps query and so on), so no permission declaration form is needed.

## 2. Sign-in for reviewers

The whole app is behind Google sign-in, so Play's reviewers cannot see it without an account.

- **To do:** in Play Console under App content > App access, choose "All or some functionality is restricted" and give a Google account made for review (address and password), with a note that sign-in is Google only and no other details are needed. Use an account with two-step verification off, or review will stall.
- **To do:** put a book or two on that account's shelf with one under way, so the Today screen is not empty.
- The release build only signs in if its signing fingerprint is registered in Firebase. With Play App Signing that is the fingerprint Play shows under Setup > App signing, not the upload key's.

## 3. Account deletion

Play requires that an app with accounts lets people delete them from inside the app and from a web page.

- **In the app:** done. You > Delete account removes the reader's data and then the account.
- **On the web:** https://tsundoku-coach-app.web.app/#deleting-your-data, part of the published draft policy. It needs a real contact address before it is usable.

## 4. Data safety form

What to declare, matching `docs/privacy-policy-draft.md`. Keep the two in step.

| Play's category | Collected | Shared | Why | Optional? |
|---|---|---|---|---|
| Personal info: name, email address, user IDs | Yes | No | App functionality, account management | Required |
| App activity: other user-generated content (book details a reader enters) | Yes | No (see note) | App functionality | Optional |
| App activity: other actions (reading sessions, shelf) | Yes | No | App functionality | Required |
| App info and performance: crash logs, diagnostics | Yes | No | Analytics (fault finding) | Required |
| Photos and videos, location, contacts, files, messages, financial, health, web history, device IDs for advertising | No | No | | |

- **Encrypted in transit:** yes. **Deletion can be requested:** yes.
- **Camera:** frames are read on the phone to find a barcode and never leave it, which Play does not count as collection.
- **Note on "shared":** Play does not count handing data to a service provider acting for the developer (Firebase) as sharing. Book page counts and chapters do reach other readers, but as facts about a book with nothing identifying the person; the account identifier stored beside each proposal is the one point to take advice on if in doubt.
- **Looking a book up** sends its ISBN, and finishing one sends its title and author, to Open Library, Apple and Wikipedia without anything identifying the reader.
- **If AI suggestions are switched on:** title and author also go to Google's Gemini service, and flags a reader sends are user-generated content the app collects. Play also expects apps showing AI-generated content to let users report it; "Flag as inaccurate" is that.

## 5. Other store requirements

- A privacy policy at a public web address: published as a draft at https://tsundoku-coach-app.web.app. It still needs the owner's company details and contact address.
- Signing: the release build is signed with an upload key (see AGENTS.md) and `./gradlew bundleRelease` produces the bundle to upload. Back the key and its password up somewhere safe; after turning on Play App Signing, register Play's signing fingerprint in Firebase or Google sign-in will fail for installs from Play.
- Target audience and content rating questionnaire. The app is not aimed at children.
- The app has no adverts and no purchases.
- New personal developer accounts must run a closed test with at least 12 testers for 14 days before production; check whether this applies to the account used.
- Store listing: the launcher icon is in place; a 512px icon, feature graphic and screenshots are still needed. `ScreenshotsTest` output can serve as a starting point for screenshots.
- The release build is not shrunk (R8 off), which is allowed but makes a larger download.
