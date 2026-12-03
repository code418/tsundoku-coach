# Owner's to-do list

Things only the owner can do, noted on 28 November 2026. The app is on the owner's phone (the signed release build) for road-testing; feedback will come at a later date. Nothing here blocks that.

## While road-testing

- [ ] **Read a book through.** Logging sessions, re-pacing after a gap, finishing a book and the "next read" suggestion have only run in tests, never on a real phone.
- [ ] **Time a session with the screen off.** On the phone the timer stopped while the screen was dark, so the time logged was short. Fixed on 3 December 2026 but not yet tried on the phone: start a timed session, turn the screen off for a few minutes, turn it on, and the timer should show the full time.
- [ ] **Try the reminder.** Switch it on under You; it should appear at 19:00 on a reading day when nothing has been read that day.
- [ ] **Note anything that feels wrong**: targets too big or small, wording, layout, wrong book details from the lookup.

## Before a public release

- [ ] **Back up the signing key.** Copy `~/.android/tsundoku-coach-upload.jks` and the `RELEASE_STORE_PASSWORD` line from `local.properties` somewhere safe. If both are lost, updates to the app on Play need Google to reset the key.
- [ ] **Company details in the privacy policy.** Legal name, registered address and company number go in `docs/privacy-policy-draft.md`; then rebuild and redeploy the page (see AGENTS.md). A solicitor's glance at the whole policy is worthwhile.
- [ ] **Upload to Play.** `./gradlew bundleRelease` makes the bundle. Listing text, icon, feature graphic and screenshots are in `docs/store/`; the form answers are in `docs/play-release-checklist.md`.
- [ ] **After turning on Play App Signing,** register Play's signing fingerprint on the Firebase Android app, or Google sign-in fails for installs from Play.
- [ ] **A review account for Play:** a Google account with a book or two on its shelf, given under App content > App access.
- [ ] **Translations:** Play Console > Grow users > Translations > App strings, after the first upload.
- [ ] **Check the name** "Tsundoku Coach" is free on Play and as a trade mark.

## App Check

- [ ] **Register debug tokens** for any phone running a debug build (Firebase console > App Check > Apps > Manage debug tokens). The token is printed in that phone's log; search for "DebugAppCheckProvider". It is a secret, so it is not written here.
- [ ] **Leave enforcement off until the app is installed from Play.** The release build proves itself with Play Integrity, which only passes for Play installs.

## Decisions parked

- [ ] **AI picks of related links** are built and were tried once against the live service, but are off for readers. To switch on: set `ai_related_enabled` (true) and `ai_related_model` (`gemini-3.5-flash-lite` was the one tested) in Remote Config, and remove the "to confirm" marker on the Gemini line of the privacy policy. To drop them: remove that line.
- [ ] **Google Books as a second lookup source** needs an API key in `local.properties` (`GOOGLE_BOOKS_API_KEY`); without it only Open Library is used.
- [ ] **Welcome screen artwork:** it shows a small red block above the app name; the chosen logo could go there.
- [ ] **Shrinking the release build** (R8) is off; turning it on makes a smaller download but needs testing.
