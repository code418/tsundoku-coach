# Tsundoku Coach privacy policy (draft)

> **Draft for the owner to review. Not yet published and not legal advice.** It describes what the app does as built on 28 November 2026. Items marked **[TO CONFIRM]** need a decision or a fact only the owner has. Google Play requires a published policy at a public web address before release; it also has to match the Data safety form in Play Console.

**Who we are:** Tsundoku Coach is provided by Agile Pixel Ltd **[TO CONFIRM: legal name, registered address, company number]**. Contact: **[TO CONFIRM: a support or privacy email address]**.

**Last updated:** **[TO CONFIRM on publication]**

## The short version

- You sign in with your Google account. We keep your books, your reading sessions and your reading settings so the app can pace you and so they survive a change of phone.
- Details you add about a book (its page count and chapter page numbers) are shared with other readers of the same edition. Nothing about you is attached to what they see.
- We do not sell your data, show adverts, or track you across other apps.
- You can delete your account and everything stored for you from inside the app at any time.

## What we collect and why

| What | Why | Where it is kept |
|---|---|---|
| Your Google account's name, email address and account identifier | To sign you in and keep your data yours | Firebase Authentication |
| The books on your shelf, your place in each, finish dates, and any rating or note | To show your shelf and work out what to read next | Cloud Firestore, private to you |
| Your reading sessions: book, pages, date, and minutes if you time them | To learn your pace and adapt future targets | Cloud Firestore, private to you |
| Your reading days, days with more time, and reading goal | To plan sessions around your week | Cloud Firestore, private to you |
| Page counts and chapter page numbers you enter for a book | To pace you, and to help other readers of that edition | Cloud Firestore; see "Shared book details" |
| Which review sites you want offered, and your reminder setting | To remember your choices | On your phone only |
| Reports you send that an AI-written suggestion was inaccurate: the text shown and any reason you give | So we can check and correct it | Cloud Firestore, visible to you and our reviewers |
| Crash reports: what went wrong, the phone model and Android version | To find and fix faults | Firebase Crashlytics |

We do not collect your location, contacts, photos, or anything you read inside a book.

## Shared book details

When you add or correct a book's title, author, page count or chapter page numbers, that information goes into a catalogue shared with every reader of the same edition. Other readers see the book details only, never who supplied them.

To decide when a correction should replace what the catalogue holds, the app records what each reader proposed against that reader's account identifier. Signed-in users of the app could in principle see those identifiers, which are random codes that do not reveal your name or email. Your proposals are deleted when you delete your account. Details that were accepted into the shared catalogue remain, because they are facts about a book and say nothing about you.

## The camera

The app uses your camera only to read book barcodes, on your phone. No pictures or video are saved or sent anywhere. You can refuse camera access and type a book's number instead.

## Other services the app talks to

- **Google Firebase** (Authentication, Cloud Firestore, App Check, Crashlytics) stores and protects the data above on our behalf. Reader data is held in Google's London region (europe-west2). **[TO CONFIRM: Authentication and Crashlytics data locations, which Google sets separately.]**
- **Open Library** (and Google Books, if enabled) receive a book's ISBN when you scan or type it, to look the book up. They are not told who you are.
- **Apple's podcast search and Wikipedia** receive a book's title and author when you finish it, to find related listening and reading. They are not told who you are.
- **Google's Gemini service** (only if AI suggestions are switched on **[TO CONFIRM before enabling]**) receives a finished book's title and author and the titles of the podcasts and articles found, to choose and describe the most relevant. It is not told who you are. Anything it writes is labelled as AI-written in the app.
- **Goodreads, Hardcover and StoryGraph** open in your browser or their own app only if you tap their button. What you do there is covered by their policies.

Each of these services can see your phone's internet address when the app contacts it, as any website can.

## Notifications

Reading reminders are off unless you switch them on. They are created on your phone; nothing is sent to us to produce them.

## How long we keep it

We keep your data for as long as you have an account. **[TO CONFIRM: whether inactive accounts are ever removed, and after how long.]** Crash reports are kept by Firebase for 90 days.

## Deleting your data

In the app, open **You** and choose **Delete account**. After Google confirms it is you, the app deletes your shelf, sessions, settings, proposals and any flags you raised, and then your account. This cannot be undone.

If you cannot use the app, contact us at the address above and we will delete your data for you.

## Your rights

If you are in the UK or the EU you have the right to see the data we hold about you, to have it corrected or deleted, to object to how it is used, and to complain to your data protection authority (in the UK, the Information Commissioner's Office). To use these rights, contact us at the address above. **[TO CONFIRM: lawful basis wording, expected to be performance of a contract for the core service and legitimate interests for crash reports; and whether Agile Pixel is registered with the ICO.]**

## Children

The app is not directed at children under 13 **[TO CONFIRM: intended audience and age rating]**.

## Changes

We will update this page when the app changes how it handles data, and say so in the app's release notes.

---

### Notes for the owner (remove before publishing)

- **AI suggestions are built but switched off.** The Gemini and flag entries above describe what happens once they are switched on; remove the Gemini entry if they never are. Firebase Remote Config is also used (it fetches the on/off setting and stores nothing about the reader beyond an installation identifier **[TO CONFIRM wording]**).
- **Planned features that would change this policy:** analytics, if ever added.
- **Play Console Data safety form:** the table above maps to "Personal info" (name, email, user ID), "App activity" (in-app actions: reading sessions), "App info and performance" (crash logs). Data is encrypted in transit; users can request deletion.
- **Published as a draft** at https://tsundoku-coach-app.web.app (the deletion section is at `#deleting-your-data`, for Play's account-deletion link). Rebuild and redeploy after editing: see AGENTS.md. The page asks search engines not to index it while it is a draft; remove that line from `scripts/build-privacy-page.py` when it is final.
