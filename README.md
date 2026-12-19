# Ledger — Android app (milestone 3: offline-first sync)

Personal finance tracker that detects bank debit/credit SMS alerts and lets you review them.

## What works now
- Kotlin + Jetpack Compose UI, 4 tabs: **Overview**, **Transactions**, **Inbox**, **Settings**
- Room/SQLite local database (amounts stored in paise, no float errors)
- Manual income/expense entry, edit and delete
- Live incoming bank-SMS detection → **review inbox** (approve / edit / reject)
- Duplicate guard (bank reference hash, plus same amount/type within ±3 min)
- Monthly overview: income, expenses, balance, spending by category
- Search + filters (type, month, all-time)
- Supabase schema with row-level security in `backend/supabase_schema.sql`
- Stores extracted fields only; raw SMS text is never saved. OTP/CVV/PIN-style messages are ignored.

## New in milestone 2
- **Notification reading** for Google Pay, PhonePe, Paytm, BHIM, CRED and a few bank apps (edit `WATCHED` in `notif/LedgerNotificationListener.kt` to change the list)
- **"What was this for?" prompt:** every detected transaction posts a notification with an inline reply box. Type a reason (e.g. "lunch") and it is saved straight to the ledger; "Not a transaction" rejects it. Tapping the notification opens the Inbox.
- Duplicate guard now covers SMS, notification and manual entries (same amount within 3 minutes)
- Category is guessed again from your reason
- **Export CSV** (Settings tab), importable into the web app

## New in milestone 3
- **Offline-first cloud sync** with your own Supabase project: everything is saved on the phone first; WorkManager uploads and downloads changes automatically whenever the phone has internet (and every 15 minutes in the background)
- Edits on the web app appear on the phone and the other way round; deletions sync too; the newest edit wins
- **GitHub build:** `.github/workflows/build-apk.yml` builds the APK in the cloud and publishes it as a release named "latest", so you can download it on the phone
- A fixed signing key (`app/debug.keystore`) so every build can update the installed app without uninstalling

## Not yet built
Budgets in the app, recurring expenses, CSV import on the phone, charts beyond category bars.

## Run it
1. Android Studio (Ladybug or newer), JDK 17, Android SDK Platform 35.
2. **File → Open** the `LedgerAndroid` folder, wait for Gradle sync.
3. Connect your phone (USB debugging) → Run.
4. Settings tab → grant SMS permission, switch on **Notification access** for Ledger, and allow notifications.
   Android 13+ blocks this for sideloaded apps until you open
   *Settings → Apps → Ledger → ⋮ → Allow restricted settings*.

Test without a real bank SMS: Android Studio → Running Devices → emulator ⋯ → Phone → send SMS
from a sender like `AX-HDFCBK` with text such as:
`Rs.450.00 debited from A/c XX1234 on 12-12-26 to VPA zomato@icici UPI Ref 123456789012. Avl bal Rs 5000`

## Notes
- `applicationId` is `in.ledger.personal`. Kotlin code uses package `app.ledger` because `in` is a reserved Kotlin keyword.
- SMS parsing is best-effort across Indian banks; every detected item is reviewed by you before it counts.
- Google Play restricts SMS permissions; this app is intended for private sideloading.

## Next milestone
Supabase Auth + sync using `uuid`, `updatedAt` and `syncedAt` already on each local row, then the Next.js dashboard.
