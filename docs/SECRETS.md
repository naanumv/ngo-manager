# Keys, secrets and settings: what each one is for

Read this before changing, replacing or deleting any key. It lists every secret and setting the
NGO Manager app and the MNS bot use, where it lives, what it does, what it can (and cannot) do, and
what breaks without it. **Values are never written here, in chat, in code or in screenshots.**
Keep this file updated whenever a key is added, replaced or removed.

Owner: Naanu (naanumv). Last updated: 2026-12-07.

## GitHub: repository naanumv/ngo-manager

Settings → Secrets and variables → Actions → Repository secrets.

| Name | What it is for | What it can do | Without it | Created / replace |
| --- | --- | --- | --- | --- |
| `NGO_KEYSTORE_PASSWORD` | Unlocks the app's signing key (`signing/ngo-release.jks`), so GitHub builds a signed release APK. | Signs the app. Whoever has the key file AND this password can make updates phones accept. | Only debug builds; updates stop installing over the signed app. | 2026-10-19. **Never replace or lose it**: a new key means every phone must uninstall and reinstall. Owner keeps a backup of the file and the password. |
| `FIREBASE_SERVICE_ACCOUNT` | Key of the robot account `github-rules-deploy-861@ngo-manager-9af98.iam.gserviceaccount.com`, used by "Test and install database rules" to install the tested rules. | Firebase Rules Admin, Cloud Datastore Index Admin, Service Usage Consumer. Cannot read or change any organisation's data. | Rules are still tested but not installed on the real database. | 2026-10-19. Replace yearly (Google Cloud → Service accounts → that account → Keys: add a new key, put it here, delete the old key). |
| `MNS_PUBLIC_TOKEN` | Lets "Publish update" (`.github/workflows/publish.yml`) put a tested APK in `naanumv/mns-public` as a release and write `ngo/update.json`, which phones read. | The same value as the bot's `GITHUB_PUBLIC_TOKEN` in Render (owner, 2026-12-07: one token for MNS Technologies' public files): only `mns-public`, Contents read and write, no expiry. | Publishing stops; builds and the app work as before. | 2026-12-07. If that token is ever replaced, put the new value in Render AND here AND in YouTubeProof's secret of the same name. |
| `NGO_DAILY_SECRET` | Lets the one schedule (`.github/workflows/bot-tick.yml`, hourly) wake the MNS bot (POST /ngo/tick) for NGO Manager's timed work: website forms, after-class and morning reminders. Moves to mns-public (every 30 minutes, free there), then this schedule is removed. | Only wakes the bot for that work. Reads nothing, changes nothing. | No reminders and no website forms checked (the workflow warns). | 2026-11-02. Must be **the same value** as the Render setting of the same name (and mns-public's). To replace: generate a new value in Render, then paste it in each place. |

## GitHub: repository naanumv/mns-public (public files)

| Name | What it is for | What it can do | Without it | Created / replace |
| --- | --- | --- | --- | --- |
| `NGO_DAILY_SECRET` | Lets the schedule `.github/workflows/bot-tick.yml` (every 30 minutes, free in this public repository) wake the MNS bot (POST /ngo/tick) for NGO Manager's timed work. The one schedule once it is here. | Only wakes the bot for that work. Reads nothing, changes nothing. | No reminders and no website forms checked (the schedule warns). | 2026-12-07. **The same value** as the Render setting and the ngo-manager secret of that name: replace all three together. |

## Render: service MNS-TTS-Bot (the MNS bot)

Render → MNS-TTS-Bot → Environment. The bot serves MNS TTS (subscriptions, licences) and sends
NGO Manager's notifications.

| Name | Kind | What it is for | Without it |
| --- | --- | --- | --- |
| `BOT_TOKEN` | Variable | The Telegram bot's own key, from @BotFather. | The bot does not start. |
| `WEBHOOK_SECRET` | Variable | Proves messages really come from Telegram. | The bot does not accept Telegram's messages. |
| `LICENCE_PRIVATE_KEY` | Variable | Signs MNS TTS licences and the subscription switch. Must match the key built into the MNS TTS app. | The bot does not start. **Never lose or replace it**: every licence depends on it. |
| `GOOGLE_APPLICATION_CREDENTIALS` | Variable, pointing to the Secret File `firebase-key.json` | The bot's own database (MNS TTS customers and licences). Separate from NGO Manager. | Data kept only in memory and lost on restart. |
| `GITHUB_PUBLIC_TOKEN` | Variable | Fine-grained token, only `mns-public`, Contents read and write: publishes the signed switch phones read. Its value is also NGO Manager's GitHub secret `MNS_PUBLIC_TOKEN`. | The switch is not published. |
| `GITHUB_ACTIONS_TOKEN` | Variable | Fine-grained token, only `YouTubeProof`, Actions read and write: Publish button for MNS TTS versions. | No publishing from the bot. |
| `NGO_GITHUB_TOKEN` | Variable | Fine-grained token "MNS bot - NGO Manager builds", only `ngo-manager`, Actions read and write (write since 2026-12-07: the Publish button starts "Publish update"): delivers NGO Manager test builds and publishes them (admin panel → NGO Manager, /ngo). | The bot cannot deliver or publish NGO Manager builds. |
| `ngo-firebase.json` | Secret File | Key of the service account `ngo-notifier@ngo-manager-9af98.iam.gserviceaccount.com`: NGO Manager notifications. Roles: Cloud Datastore Viewer (read only) and Firebase Cloud Messaging API Admin (send notifications). Cannot change any record. | No NGO Manager notifications; everything else works ("[NGO] Notifications off" in the log). |
| `NGO_DAILY_SECRET` | Variable | The same value as the GitHub secrets of that name (ngo-manager and mns-public): lets only NGO Manager's schedules start the daily and after-class reminders. | The reminders are refused. |

Optional settings with defaults (ADMIN_USER_ID, COLLECTION_PREFIX, PUBLIC_URL, PUBLIC_REPO, APP_REPO,
NGO_REPO) are explained at the top of the bot's `app.py`.

## Google Cloud / Firebase: project ngo-manager-9af98 (NGO Manager)

Google Cloud → IAM and admin → Service accounts.

| Account | Roles | Used by | Key lives in |
| --- | --- | --- | --- |
| `github-rules-deploy-861@…` | Firebase Rules Admin, Cloud Datastore Index Admin, Service Usage Consumer | GitHub: installing database rules | GitHub secret `FIREBASE_SERVICE_ACCOUNT` |
| `ngo-notifier@…` | Cloud Datastore Viewer, Firebase Cloud Messaging API Admin | MNS bot: notifications | Render Secret File `ngo-firebase.json` |
| `firebase-adminsdk-…` | Created by Firebase itself | Not used by us | No key made |
| `github-rules-deploy@…` (without -861) | None | Nothing (an earlier attempt) | No key; can be deleted |

`app/google-services.json` in the repository is the project's public settings file (its API key is
the project's address, not a secret). Platform admins are listed in the database at
`platformAdmins/{email}`, changed in the app (Platform) or the Firebase console.

## Rules of thumb

- A key is replaced by adding the new one first, putting it where it is used, checking it works,
  and only then deleting the old one.
- If a key may have leaked: delete it at once in Google Cloud / GitHub / Telegram (the source), then
  make a new one. Every key here has the smallest permission that still does its job.
- Moving the bot off Render: only the settings and the Secret File above move; nothing in Google
  Cloud or GitHub changes except `NGO_DAILY_SECRET` (same value in the new place) and the bot's
  address in `data/Push.kt` and the schedule `bot-tick.yml`.
