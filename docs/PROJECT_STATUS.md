# NGO Manager — project status and handoff

Read this first in any new conversation. Keep it updated after every change.
Owner: Naanu (naanumv), MNS Technologies. Last updated: 2026-10-19.

## What it is
A native Android app (Kotlin, Jetpack Compose) that runs a whole NGO in one place: people,
positions and committees, finance, activities, meetings and voting, classes, notices, policies,
tasks, letters and reports. A platform for many NGOs; BVISM is the first organisation.
Full design: the "NGO Management App — Design" document in Claude (living plan).
Working name "NGO Manager"; the final visible name is still open.

## Agreed decisions
- Services: Firebase (Firestore database, Authentication, Cloud Messaging), Render for background
  jobs, GitHub for builds and updates (same update-without-Play system as MNS TTS).
- Sign-in: invite-only; Google sign-in or email and password; email must be confirmed; account
  linked to the member record by email. Admins never see passwords and cannot act as someone else
  ("View as" preview, permission check screen and test accounts instead).
- Platform admin (developer) registers organisations but cannot see their data without a
  temporary grant from the organisation owner.
- Nothing about an organisation is hard-coded: categories, committees, positions, duties,
  member fields and permissions are created by its admins.
- BVISM approved the platform approach on 2026-10-18, on condition of the highest security,
  privacy and accessibility.
- UI: Jetpack Compose with Material 3 (chosen over the View-based Ui.kt from MNS TTS for
  modern components, reliable large-text reflow and semantic accessibility; Ui.kt rules —
  headings, one focus per item, focus returning — still apply).
- Languages: English and Dhivehi via Android string files; missing texts fall back to English;
  in-app language choice (AppCompat) plus the phone's own language settings on Android 13+.

## Hard rules
- Package ID mv.mns.ngo is permanent.
- Every screen: real headings, one focus per item, labelled controls, works at the largest font
  and display size and with magnification; no fixed heights.
- Contrast at least 4.5:1 in light and dark (palette in ui/theme/Theme.kt).
- allowBackup stays off (organisation data must not go into phone backups).
- No permission is added unless a built feature uses it.

## Code map (app/src/main/java/mv/mns/ngo)
- MainActivity.kt — single activity, edge to edge, Compose.
- Languages.kt — supported languages, current choice, switching.
- ui/theme/Theme.kt — colours, light and dark.
- ui/Components.kt — SectionTitle (heading), Section (card), InfoRow (one-focus row).
- ui/welcome/WelcomeScreen.kt — first screen: introduction and language choice.
- Tests (app/src/test): LanguagesTest, WelcomeScreenTest (headings, merged rows, radio buttons,
  very large text) with Robolectric.

## Build
- GitHub Actions .github/workflows/build-apk.yml: unit tests, debug and release builds on every
  push to main. Artifact NGO-Manager-APK. versionCode = run number, versionName 0.1.<run>.
- compileSdk/targetSdk 36, minSdk 24, AGP 8.10.1, Kotlin 2.0.21, Gradle 8.11.1, Compose BOM 2025.01.00.
- Permanent signing: signing/ngo-release.jks (PKCS12, alias ngo), created once by
  .github/workflows/create-signing-key.yml and locked by the GitHub secret NGO_KEYSTORE_PASSWORD.
  With both present, CI builds a signed, R8-shrunk release APK; otherwise a debug APK.
  The key must never be replaced (updates would stop installing). Owner keeps a backup of the file
  and the password.
- Done 2026-10-19: key created (run 39156837171); build #4 is the first signed release APK (~1 MB).
- Test builds reach the owner through the MNS bot: admin panel → NGO Manager, or /ngo
  (Render setting NGO_GITHUB_TOKEN: Actions read-only on ngo-manager).

## Next steps
1. Feedback on build #2 from a low vision tester (large font + third-party app): pending.
2. Create the Firebase project (needs the key's SHA-1 and SHA-256 fingerprints, shown in the summary
   of the Create signing key run) and add sign-in.
3. Update system and Report a problem (from MNS TTS).
4. Phase 1 of the design: organisation setup, people, permissions, audit log, Home.

## Reminders
- MNS bot: with its next change, add a "Settings" view to Diagnostics listing every Render setting
  with a plain explanation and whether it is set and working (never its value).
