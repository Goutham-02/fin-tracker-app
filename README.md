# Tracker

A lightweight, 100% offline personal expense tracker for Android (`com.tracker.app`), designed for under-3-second manual capture plus silent on-device SMS and UPI notification auto-capture.

---

## Key Design Choices & Assumptions

- **100% Offline**: `INTERNET` permission is intentionally omitted (and explicitly blocked via `tools:node="remove"` in `AndroidManifest.xml`). All parsing, categorization, storage, and backup run locally on your phone.
- **Bank Codes (`BankPatterns.kt`)**: Because `MY BANKS` was left open in `PROMPT.md`, [`BankPatterns.kt`](app/src/main/java/com/tracker/app/domain/parser/BankPatterns.kt) is pre-configured with the Indian DLT sender regex (`^[A-Z]{2}-[A-Z0-9]{3,8}(-[A-Z])?$`) and common Indian bank/UPI header codes (`HDFCBK`, `ICICIB`, `SBIINB`, `SBIUPI`, `AXISBK`, `KOTAKB`, `IDFCFB`, etc.).
- **Nightly Review Scheduling**: Uses a self-rescheduling `OneTimeWorkRequest` in WorkManager targeting your chosen review time (default `21:30`) so Doze/OEM delays do not drift the daily schedule.
- **Lightweight Packaging**: Uses bundled Material Symbols Rounded `ImageVector`s and native `AppWidgetProvider` (`RemoteViews`) instead of heavy icon/Glance libraries to keep the release APK compact.

---

## How to Install

### Option A: Using ADB
```bash
adb install -r deliverables/Tracker-release.apk
```

### Option B: Sideload on Phone
1. Copy `deliverables/Tracker-release.apk` to your phone.
2. Open the `.apk` from your Files app and allow installing unknown apps for your file manager when prompted.

---

## First-Run Permission Steps (Android 13+)

Because Tracker is sideloaded (not installed from the Play Store), Android 13+ locks sensitive permissions like SMS and Notification Access behind **Restricted Settings**. Follow these steps in order:

1. **Allow Restricted Settings** *(Android 13+)*
   - Open phone **Settings → Apps → Tracker** (or tap **Open App Info** inside Onboarding).
   - Tap the **⋮** menu in the top-right corner → **Allow restricted settings** (confirm with fingerprint/PIN).
2. **SMS Permissions** *(optional, for auto-capture)*
   - Return to Tracker and grant **SMS** permissions (`RECEIVE_SMS` / `READ_SMS`).
   - Optionally tap **Scan last 3 months of SMS** to import recent bank/UPI history.
3. **UPI Notification Access** *(optional, for Google Pay / PhonePe / BHIM)*
   - Tap **Enable Notification Access** → toggle **Tracker UPI Capture** ON.
   - Only notifications from `com.google.android.apps.nbu.paisa.user` (Google Pay), `com.phonepe.app` (PhonePe), and `in.org.npci.upiapp` (BHIM) are read.
4. **Notifications & Battery Optimization**
   - Allow notifications (`POST_NOTIFICATIONS`) for the persistent Quick-Add bar (`Today ₹X spent`) and Nightly Review alerts.
   - Tap **Disable Battery Optimization** (and enable **Auto-start** on Xiaomi/Oppo/Vivo/OnePlus devices) so the Quick-Add notification and nightly job stay reliable across reboots.

> Even with zero SMS/Notification permissions granted, Tracker works fully with manual 3-second Quick-Add, the Quick Settings tile, and the `+` home-screen widget.

---

## Adding a New Bank to `BankPatterns.kt`

1. Check the sender ID of your bank's transaction SMS (for example, `VM-MYBANK-S` → header code is `MYBANK`).
2. You can either:
   - Add `MYBANK` directly in the app under **Settings → Custom SMS bank sender codes**, **or**
   - Add `"MYBANK"` to `MY_BANKS` in [`app/src/main/java/com/tracker/app/domain/parser/BankPatterns.kt`](app/src/main/java/com/tracker/app/domain/parser/BankPatterns.kt) and rebuild:
     ```bash
     ./gradlew assembleRelease
     ```

---

## Important: Back Up Your Signing Keystore

> **Keep `./release.keystore` and `./keystore.properties` backed up in a safe place (e.g., encrypted cloud drive or password manager).**
>
> Both files are `.gitignore`d so they are never committed to Git. If you lose `release.keystore` or its credentials, Android will reject future APK updates with a signature mismatch and you will have to uninstall and reinstall the app (export a JSON backup from Settings before reinstalling).
