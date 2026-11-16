You are an expert Android engineer. Build a complete, production-quality, LIGHTWEIGHT personal expense tracker app and deliver a signed release APK that I can sideload onto my phone. Work autonomously, in the phases below, and make sure the project compiles after every phase.

=== APP IDENTITY ===
- App name: Tracker
- Package: com.tracker.app
- Personal use only, sideloaded (NOT for Play Store), so SMS and notification-access permissions are allowed.
- UPI APPS I USE: Google Pay, PhonePe, BHIM.
- MY BANKS: [FILL IN, e.g. HDFC, SBI, ICICI]. If left blank, use a generic sender filter and keep all bank codes in BankPatterns.kt so they're easy to extend.
- Currency: INR (₹), Indian number formatting (1,23,456.00).

=== CORE PRINCIPLE ===
Capturing an expense takes under 3 seconds. The app never nags. It asks questions only once a day, at night, and only if something is truly unclassified. Everything runs on-device.

=== TECH STACK (keep it small) ===
- Kotlin, Jetpack Compose, Material 3.
- Room (SQLite) for storage, DataStore for settings, WorkManager for the nightly job.
- Manual dependency injection or a simple service locator. No Hilt, no heavy libraries.
- Charts: draw the donut and bar charts with Compose Canvas (no chart library).
- minSdk 26, targetSdk = latest stable, compileSdk = latest stable.
- Do NOT declare the INTERNET permission. The app is 100% offline and private. No analytics, no network calls.
- Release build: R8 minify + resource shrinking on. Target APK size under 8 MB.

=== FEATURES ===

1. QUICK-ADD (always available)
   a. A persistent ongoing notification (foreground service, type specialUse, with the required subtype property declared in the manifest). It shows "Today ₹X spent" and two actions:
      - "Add": opens a small translucent bottom-sheet activity (see ADD SHEET in the design system).
      - Inline reply (RemoteInput): the user types a one-liner like "coffee 120" directly in the notification and sends.
   b. Smart one-liner parser: handles "coffee 120", "120 coffee", "uber 340 yesterday", "₹1.2k rent", "lunch 250 on 12 nov". Extract text, amount and optional date; default date is now.
   c. Restart the notification service on boot (BOOT_COMPLETED) and after app update.
   d. Also add a Quick Settings tile and a home-screen widget (a "+" button) that open the same bottom-sheet.
   e. A settings toggle to show or hide the persistent notification, and a POST_NOTIFICATIONS prompt on Android 13+.

2. SMS AUTO-CAPTURE
   - A BroadcastReceiver on SMS_RECEIVED (RECEIVE_SMS) plus READ_SMS for the historical scan.
   - Sender filter: accept only transactional sender IDs. Indian senders look like "VM-HDFCBK-S", "AX-ICICIB", "JD-SBIUPI-T". Match on regex ^[A-Z]{2}-[A-Z0-9]{3,8}(-[A-Z])?$ AND a keyword list of known bank/UPI header codes kept in BankPatterns.kt.
   - Parse with regex, fully on-device: amount, direction (debit/credit), merchant or payee (UPI VPA, "to X", "at X", "Info: ..."), account/card last 4 digits, date, reference number (UPI Ref / RRN), available balance.
   - Classify each SMS into: EXPENSE, INCOME, REFUND, TRANSFER, or IGNORE.
       IGNORE: OTPs ("OTP", "one time password", "do not share"), promos/offers, loan or card offers, statement-ready notices, payment-due reminders, balance-only alerts, failed/declined transactions.
       REVERSAL/REFUND: "reversed", "refund" → REFUND, linked to the original expense when the reference matches.
       TRANSFER: credit card bill payments, transfers between my own accounts or wallets, wallet top-ups. Exclude TRANSFER from spending totals.
   - If an SMS looks like a transaction but nothing matches, store it in a "Couldn't parse" queue for the nightly review. Never silently drop it.
   - After saving, show a quiet notification: "₹340 · Swiggy · Food" with actions Undo and Change category.
   - First-run historical import: offer to scan the last 3 months of SMS in a background coroutine, with a progress indicator.
   - Never store or display the raw SMS body except in the parser queue and an optional "view original" on a transaction detail.

2b. UPI APP NOTIFICATION CAPTURE (complements SMS)
   - Implement a NotificationListenerService that listens ONLY to these packages (keep them in one constant and double-check against current Play Store listings):
       Google Pay: com.google.android.apps.nbu.paisa.user
       PhonePe: com.phonepe.app
       BHIM: in.org.npci.upiapp
   - Parse payment-confirmation notifications for amount, payee name, and direction (paid / received / refund). Ignore promos, cashback offers, reminders, and "payment pending/failed" notices.
   - Merge with the bank SMS for the same payment: same amount within a 5-minute window, or the same UPI reference when present. Result is ONE transaction. Prefer the notification's readable payee name and the SMS's account last-4 and reference number. Mark source = SMS+NOTIFICATION.
   - Never store notification content beyond the parsed fields.
   - Add an onboarding step for Notification Access, and note that on Android 13+ the user must first allow restricted settings for sideloaded apps.
   - If neither SMS nor notification access is granted, the app still works fully with manual quick-add.

3. DEDUPE (all sources)
   Same reference number, OR same amount within a 10-minute window across manual / SMS / notification entries → merge into one record. Use database transactions. Show the merged source on the detail sheet.

4. AUTO-CATEGORIZATION (layered, cheapest first)
   Layer 1: Learned rules (text/merchant → category, from my past corrections). They always win.
   Layer 2: Built-in keyword dictionary for Indian merchants (swiggy, zomato, blinkit, zepto, bigbasket, uber, ola, rapido, irctc, redbus, metro, petrol, fuel, jio, airtel, bsnl, electricity, bescom, netflix, spotify, hotstar, prime, amazon, flipkart, myntra, pharmacy, apollo, 1mg, rent, emi, etc.).
   Layer 3: Fuzzy match against my past entries (normalized, lowercase, token similarity ≥ 0.8).
   Layer 4: Otherwise mark UNCATEGORIZED with confidence 0.
   Clean merchant names ("SWIGGY*BLR 8827" → "Swiggy") before matching and display.
   Whenever I assign or change a category, save it as a learned rule so the app asks less over time.

5. NIGHTLY REVIEW
   - WorkManager periodic job at a user-set time (default 9:30 PM). Handle Doze and OEM delays.
   - If there are UNCATEGORIZED items or unparsed SMS, post ONE notification: "3 expenses need a category".
   - Tapping opens the Review screen: one card per item with category chips. One tap assigns and moves to the next. Include "Skip" and "Not an expense" (marks IGNORE or TRANSFER).
   - If nothing is pending, stay silent.

6. SCREENS (bottom navigation: Home, Activity, Insights, Settings)
   - Home: see the design system below.
   - Activity: grouped by day, search, filters (category, date range, amount, source), swipe left = delete (with Undo), swipe right = edit.
   - Insights: month switcher, category breakdown with percentages, daily bar chart, comparison with last month, top 5 merchants.
   - Review: the nightly card flow.
   - Settings: categories (add/edit/delete, icon, color), monthly budget (overall and per category), review time, notification toggle, theme (Dark default / Light / System), SMS sender list, export CSV, local backup/restore (JSON via Storage Access Framework), privacy mode (hide amounts), optional biometric app lock.
   - Onboarding (max 3 screens): permissions walkthrough. Include a clear step for "Allow restricted settings" (Android 13+: Settings → Apps → Tracker → ⋮ → Allow restricted settings) BEFORE requesting SMS and notification access, and a step to disable battery optimization / allow auto-start for this app.

7. EXTRA FEATURES (include if time allows, in this order)
   Budget alerts at 80% and 100%; recurring/subscription detection (same merchant, similar amount, monthly) with upcoming-bill reminders; account tagging from last 4 digits; weekly summary notification with one insight ("Food is up 30% vs last month"); cash wallet with ATM-withdrawal flow.

=== UI / UX DESIGN SYSTEM (Google Pay inspired, dark-first) ===
Goal: calm, minimal, fast, "best in class". It should feel like a first-party Google app. Every screen has ONE clear primary action. Remove anything that doesn't earn its place.

THEME
- Dark mode is the DEFAULT. Use Material 3 with a custom dark scheme (soft surfaces, not pure white-on-black):
    Background #131314, Surface #1E1F20, Cards/surface-variant #282A2C, Outline #444746,
    Text primary #E3E3E3, Text secondary #9AA0A6,
    Primary (accent blue) #8AB4F8, On-primary #062E6F,
    Income/positive #81C995, Expense/negative #F28B82, Warning #FDD663.
- Light theme mirrors Google's: background #FFFFFF, surface #F8F9FA, primary #1A73E8.
- Do NOT use Material You dynamic color by default (optional toggle only). Keep the palette consistent.

SHAPE, SPACING, TYPE
- Large rounded corners: cards 24dp, sheets 28dp, buttons and chips fully pill-shaped. 8dp spacing grid, generous whitespace.
- Typography: a clean geometric sans (bundle open-source "Outfit" or "Plus Jakarta Sans", fall back to Roboto Flex). Amounts use tabular figures. Hero amount is very large (48 to 56sp, medium weight), labels small and muted.
- Icons: Material Symbols Rounded. Category icons sit in tonal colored circular avatars.
- Flat design with tonal elevation only. No heavy shadows; at most one very subtle gradient on the hero card.

HOME
- Top: greeting, month switcher chip (e.g. "December ▾"), settings icon.
- Hero card: "Spent this month" + huge ₹ amount, thin budget progress bar, line "₹X today · ₹Y left of budget". Tap → Insights.
- Horizontal row of 4 to 5 category circle shortcuts (top categories this month) with amounts below; tap filters Activity.
- "Recent activity" list: circular avatar (merchant initial or category icon) · merchant name (bold) · category + time (muted) · amount right-aligned (red for expense, green for income). No dividers, use spacing. Tapping a row opens a details/edit bottom sheet.
- A "Needs a category" banner card appears ONLY when something is pending, with a single "Review" pill button.
- Extended FAB "＋ Add" bottom-right.

ADD SHEET (the most important screen, 3-second flow)
- Bottom sheet, 28dp top corners. Big centered "₹" amount with a custom numeric keypad (haptic tick on key press). Under it a single-line note field ("What was it for?").
- While typing the note, show live auto-suggested category chips (top 3); one tap to override. Full-width pill "Save" button. Saving shows a snackbar with Undo.
- Accepts one-liners ("coffee 120") in the note field; if an amount is detected, pre-fill the keypad.

OTHER SCREENS
- Activity: sticky date headers ("Today", "Yesterday", "Mon, 28 Nov"), pill filter chips (All, Expenses, Income, categories), search icon expands inline.
- Insights: donut with the total in its center, category list with tonal progress bars, daily bar chart, "vs last month" delta chips (↑12% red, ↓8% green).
- Review: one card at a time with large amount, merchant, date, and a grid of category pills. Final state: "All caught up ✓".
- Settings: grouped cards with switches and clear subtitles. No clutter, no jargon.

MOTION AND POLISH
- Edge-to-edge, predictive back, 60fps. Subtle fade-through/shared-element transitions, hero-amount count-up (under 400ms), haptics on save and swipe.
- Friendly empty states (simple icon + one line). Skeleton placeholders instead of spinners.
- Accessibility: min 48dp touch targets, AA contrast in both themes, content descriptions, font scaling up to 200%.
- Privacy mode: tap the hero amount to mask all amounts ("₹ ••••").

=== DATA MODEL (Room) ===
- Transaction(id, amount (Long, paise), type [EXPENSE|INCOME|REFUND|TRANSFER], note, merchant, categoryId?, timestamp, source [MANUAL|SMS|NOTIFICATION|SMS+NOTIFICATION|SMS+MANUAL], confidence, accountLast4?, refNo?)
- Category(id, name, icon, colorHex, isDefault, isExcludedFromTotals)
- Rule(keyword, categoryId, hitCount, updatedAt)
- Budget(month, categoryId?, limitPaise)
- PendingParse(id, sender, body, receivedAt)
Default categories: Food & Dining, Groceries, Transport, Shopping, Bills & Utilities, Rent, Entertainment, Subscriptions, Health, Travel, Education, Other, Income, Transfers (excluded from totals).
Index timestamp, categoryId and refNo.

=== PERMISSIONS ===
RECEIVE_SMS, READ_SMS, BIND_NOTIFICATION_LISTENER_SERVICE, POST_NOTIFICATIONS, FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE, RECEIVE_BOOT_COMPLETED, USE_BIOMETRIC, REQUEST_IGNORE_BATTERY_OPTIMIZATIONS. Nothing else. No INTERNET.

=== QUALITY REQUIREMENTS ===
- Unit tests for the SMS parser with AT LEAST 25 realistic, anonymized sample messages covering: UPI debit, UPI credit, card spend, ATM withdrawal, NEFT/IMPS, EMI debit, credit card bill payment, wallet top-up, refund/reversal, failed transaction, OTP, promo, balance alert. Put the samples in a test resource file so I can add my own. Iterate until all pass.
- Unit tests for the notification parser (at least 10 samples per UPI app), the one-liner parser, the classifier layers, and the dedupe/merge logic.
- Handle process death, rotation, Doze, and app updates.
- Smooth on low-end phones, including lists of 5,000+ transactions (lazy lists with stable keys or Paging).
- Clean architecture (data / domain / ui packages), no dead code.

=== BUILD AND DELIVERY (important) ===
1. Generate a release keystore with keytool (alias "Tracker", validity 10000 days) at ./release.keystore, store credentials in ./keystore.properties (git-ignored), and wire a signingConfig for the release build type.
2. Run ./gradlew assembleRelease. Fix every error and any warning that matters.
3. Verify the APK with apksigner verify, and confirm it installs: adb install -r app/build/outputs/apk/release/app-release.apk (if a device or emulator is available; otherwise say so).
4. Copy the final APK to ./deliverables/Tracker-release.apk and print its absolute path and size.
5. Write a short README: how to install, first-run permission steps (restricted settings, notification access, battery optimization), how to add a new bank to BankPatterns.kt, and a reminder to back up release.keystore and keystore.properties (without them I can't update the app later without reinstalling).

=== PHASES (compile and test after each) ===
1. Project setup, design system (theme, typography, shared components), Room schema, default categories, Home + Add sheet.
2. Quick-add: notification, inline reply, one-liner parser, tile, widget, boot restart.
3. Classifier layers + learned rules.
4. SMS receiver, parser, dedupe, historical import, "Couldn't parse" queue + tests.
5. UPI app notification listener + merge logic + tests.
6. Nightly review worker + Review screen.
7. Activity, Insights, budgets, settings, export/backup, onboarding.
8. Extra features, polish, signed release APK, README.

Start now. Do not ask me questions unless something is blocking. If a decision is ambiguous, choose the simplest option that keeps the app lightweight and note the assumption in the README.