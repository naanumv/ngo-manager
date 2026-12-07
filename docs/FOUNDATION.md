# NGO Manager: the foundation (one centre, many doors)

Owner's direction (Naanu, from the first conversation, restated 2026-12-07): one central data centre for every NGO;
Android, iOS, Windows, Telegram bots and Mini Apps, email and AI all connected to it, every change live everywhere at
once, whichever door it came through. Status: agreed direction; choices marked "to agree" wait for the owner.

## What is already central
- One database (Firestore): every app sees every change live.
- Every permission is enforced by the database rules, so any platform, any bot, obeys the same rules.
- The MNS bot reads the same database and sends notifications; all timed work goes through one address
  (POST /ngo/tick) woken by one schedule.
- Secrets never in apps: only on the server.

## The weak point to fix first
The app's own logic (which days a class meets, who may do what, how attendance counts) lives in the Android app's
Kotlin code. For the reminders it had to be copied into the bot in Python (2026-12-07). With iOS, Windows and bots,
copies multiply and platforms drift apart. The foundation must have ONE copy of the logic.

## The plan
1. A shared core (proposed: Kotlin Multiplatform): the app's rules and logic in one Kotlin module, used unchanged by
   the Android app, the iOS and Windows apps (Compose Multiplatform), and the server. Removes the Python copy.
2. A central NGO Manager server (Kotlin, the same core): every action from outside the apps (bot commands, email,
   AI, schedules) goes through it, with the same permission checks as the apps. Hosting: to agree (Render's free
   hours are shared by LAILA, MNS TTS and NGO Manager; options: a small always-on instance, or Google Cloud Run).
3. Each organisation's own connections (agreed 2026-11-02): set by its admins in the app, keys write-only and used
   only by the server, never by the platform for anyone else.
   - Its own Telegram bot (its BotFather token): people link their Telegram to their app account with a one-time code
     and get exactly their app permissions. Examples: students ask to be excused; teachers mark attendance; a chair
     marks meeting attendance and runs a vote as a poll; notices and policies sent to group chats; finance records a
     transaction; lesson notes; replying to a message to send it on by email (with permission).
   - Its own email sender: Resend (free: 3,000 emails a month, 100 a day, 3 domains; Pro $20/month), sending from its
     own domain in any name ("Event committee").
   - Its own AI service key, for "Write with AI" in notices, meeting decisions and lesson notes, and its own speech
     services (DhivehiGPT has a developer API for Dhivehi speech-to-text).
4. iOS and Windows apps from the same core.

## AI without an API (owner, 2026-12-07)
DhivehiGPT's founder told the owner their API covers speech only, not writing. So the "AI connection" will also have a
website kind: the server drives the service's own website in a hidden browser, signed in with the organisation's own
account, sends the prompt and returns the reply to the app. Done with the service's agreement (the owner knows its
founder), kept apart in one place so a change to the website is fixed there alone, and needing a server that can run
a browser (not Render's free plan). Services with an API plug into the same connection.

## Order (owner, 2026-12-07: in the coming builds, step by step, each keeping the app working)
1. The shared core: the app's logic in one module; the bot's Python copy of the class days removed.
2. The central server and each organisation's connections (where it runs: options compared and agreed first).
3. Each organisation's own Telegram bot, feature by feature.
4. Email from the organisation's own domain.
5. Write with AI, and speech.
6. iOS and Windows apps from the same core.
Before each step: how established platforms do it (Telegram, Slack, WhatsApp Business, school and HR systems), so
ours is at least as safe and smart.
