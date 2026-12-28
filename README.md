# Money Diary (Interest Diary + Debit Diary)

> **Google Play release (6.2):** follow [PLAY_STORE_STEPS.md](PLAY_STORE_STEPS.md). It replaces the build and install steps below. Target is Android 16 (API 36); two variants, `sms` and `nosms`.

An Android app with two diaries: **Interest Diary** tracks interest credits and principal returns from bonds (IndiaBonds, Wintwealth, GoldenPi, Federal Bank FD ...) and marks them received by reading bank SMS; **Debit Diary** tracks bills and payments (RD, EB bill, broadband, mobile recharge, rent, chit fund, CC bill ...). Both remind you at 8 PM.

- **GitHub repo:** https://github.com/saravananece37/BondReminder
- **Package name:** `com.bondreminder`
- **Current version:** 6.1 (delivered as `MoneyDiary_v9.zip`)
- **Platform:** Android 8.0+ (minSdk 26), built with Kotlin and Gradle, no extra libraries beyond AndroidX
- **Tested on:** Oppo K12 (ColorOS)

> Note: the code was written without a compiler in the authoring environment. The first GitHub build is the first real compile. If it fails, share the error log and it will be fixed.

---

## 1. Features

### Credits and reminders
| Feature | Details |
|---|---|
| Add credit | Person / bond name, note, amount, first credit date, broker, principal, repeat |
| Repeat | One time, monthly, quarterly, half-yearly, yearly, with an optional last credit date (bond end) |
| Edit / delete | Editing keeps all received history, notes and principal data |
| 8 PM notification | Fires at 8 PM on the credit date |
| SMS first | Before notifying, the app reads bank SMS. If the credit is found it is marked completed and you get "Credit received ✓". Otherwise you get "due today, not received yet" |
| Daily repeat | If a credit is due today or overdue and still unmarked, the reminder repeats every evening at 8 PM until you mark it or SMS finds it |
| Overdue limit | Overdue **interest** older than 30 days is no longer repeated (it is also no longer shown). Overdue **principal** keeps reminding |

### Marking received
- Manual "✓ Mark paid" on the card, with confirmation.
- **Future dates are blocked.** A credit before its date shows "Not due yet" and cannot be marked. The same applies to principal return dates.
- Undo is available. "Undo interest" removes the most recent received entry.
- Automatic via SMS (see section 3).

### Totals (header tiles)
- **Due this month**
- **Next 30 days**
- **Received so far** (interest actually received; the amount at the time of marking is remembered, so editing the amount later does not change history)
- **Principal returned**

The tiles follow the selected broker filter.

### Broker filter
Chips at the top: **All**, **IndiaBonds**, **Wintwealth**, any custom broker you typed, and **Not set** (for older entries). Each chip shows a count. The selection is remembered. Choose the broker in the form (dropdown, or "Other" to type a name).

### Monthly view
Switch **Credits / Monthly** above the list.
- Each month is a card showing received and pending interest, plus principal returned and to come.
- Tap a month to expand the list of bonds in it.
- Tap a row to mark it received (past dates only) or undo it. This lets you fill in older months.
- Principal rows open the principal list.
- Shows the next 12 months, plus earlier months.

### Principal with multiple return dates
- Form: "Principal invested", then **+ Add principal return date**, repeated as needed (for example ₹1,00,000 as 4 instalments on 4 dates).
- The amount is pre-filled with what is still unscheduled. The form refuses dates adding up to more than the principal.
- Card button **Principal** opens the list of return dates. Tap one to **Mark received**, **Undo received**, or **Delete**.
- Reminders at 8 PM (SMS first, then daily repeat if unreceived) work for principal dates too.
- When all instalments are received, interest on that bond stops.
- Card shows principal invested, returned, and to come, plus a chip such as "Principal in 12 days" or "Principal overdue 3d".

### Backup and restore
- **Backup** shares all data as text. **Restore** pastes it back and only adds items that are not already present.
- Data lives in the app's private storage and survives updates.

---

## 1A. New in version 6.0

### App lock
- **⚙ (top right) → Settings → "Lock app with my phone screen lock"**.
- Uses your phone's own PIN / pattern / fingerprint. Needs a screen lock set in phone settings first.
- The app asks to unlock when you open it, and again if you were away for more than 30 seconds. Moving between the two diaries does not ask again.

### Graphs (Interest Diary → **Charts** tab)
- Principal invested by broker, with returned and still-to-come totals.
- Interest for the next 12 months (green = received, blue = still to come).
- Principal returns for the next 12 months (green = received, purple = upcoming; overdue shows in the current month).
- The interest and principal charts follow the broker filter.

### More brokers, and your own
- Built-in: IndiaBonds, Wintwealth, GoldenPi, Federal Bank FD.
- Choose "Other (type new name)" once. The name is saved and appears in the dropdown for every new credit, and as a filter chip.

### Debit Diary (second pill in the header)
- Add: name, category, amount (optional, for bills that change every month), note, due date, repeat (monthly / quarterly / half-yearly / yearly) and an optional last payment date (RD, chit fund, loan).
- Categories: RD, EB Bill, Broadband Bill, Mobile Recharge, Rent, Chit Fund, CC Bill, Loan EMI, Insurance, plus any you type once (they join the dropdown).
- Reminder at 8 PM the evening before, 8 PM on the due date, then every evening until marked paid.
- **Mark paid** asks for the actual amount paid (useful for EB / CC bills). A bill can be marked paid before its due date.
- Category filter, Bills / Monthly tabs, 12-month chart and "this month by category".
- Backup / Restore buttons work on debit data only.
- Optional **"This month at a glance"**: income (Settings) + interest - debits = left. Only shown if you enter a monthly income.

### Income diary
Not added as a separate diary because there is only one income. A single "monthly income" field in Settings feeds the glance card above instead.

---

## 1B. New in version 6.1

- **Broker names merged.** `FederalBankFD`, `FederalBankFd` and "Federal Bank FD" are one broker. On first start the app renames the spelling on existing credits (nothing else is changed), so filters and charts add up.
- **Completed tab.** A credit with no interest and no principal left moves out of the active list into **Completed**. Tap it to see every interest and principal entry that was received. Tap a row to undo it (the credit becomes active again).
- **Charts show only what is active.** "Principal still invested" excludes returned money; the principal chart shows only what is still to come.
- **One-tap principal.** When a return date has arrived, the card shows **✓ Principal received**. It asks for the amount (pre-filled) and the date (today by default, never a future date).
- **Interest varies each month.** "Mark paid" now asks the amount actually received (pre-filled with the usual amount). Totals use what you enter.
- **TDS per credit.** Checkbox "TDS form submitted", the email id or website to submit to (tap it on the card to open the mail app or browser), and an optional reminder date. The reminder comes at 8 PM on that date and every evening until you tick TDS submitted. The card shows "TDS ✓" or "TDS pending" and has a quick "TDS: done" button.

---

## 2. Screens, quick tour

1. **Header:** name greeting (tap to set your name) and four total tiles.
2. **Add new credit** button opens the form. Below it are **Check SMS**, **Backup**, **Restore**.
3. **Broker chips**, then the **Credits / Monthly** switch.
4. **Credit cards** with chips (due status, repeat, principal status) and actions: Mark paid, Principal, Edit, Delete.

---

## 3. SMS matching, how it works

Used by the **Check SMS** button, the live SMS receiver, and the 8 PM check.

A message is treated as a credit when:
1. The sender is a name (like `AX-HDFCBK`), not a phone number.
2. The text contains "credited", "deposited", "received", or "Cr", and is not a debit-only message.
3. It contains an amount (`Rs`, `INR`, or `₹`) that **exactly equals** a credit amount or a principal instalment amount.
4. The SMS date is within **3 days before to 15 days after** the due date of an unreceived occurrence.

If several match, the closest date wins. The credit is marked received and a note such as "SMS from AX-HDFCBK on 07 Dec" is saved on the card.

**Check SMS** reads the last 45 days of inbox and lists everything it marked in a pop-up.

### Enabling SMS permission on Oppo / Android 13+
Apps installed from an APK get SMS permission blocked ("restricted settings"):
1. Tap **Check SMS** once so Android records the request.
2. Open **App info** for Interest Diary (the app also has an "Open app settings" button).
3. Tap **⋮** (top right), then **Allow restricted settings**.
4. **Permissions → SMS → Allow**.
5. Tap **Check SMS** again.

Also allow Auto-start and "Unrestricted" battery for the app so the 8 PM alarm is not killed. The alarm may shift by a few minutes.

---

## 4. Build and update steps

### Build (GitHub)
1. Unzip `MoneyDiary_v9.zip`.
2. Upload / commit all files to https://github.com/saravananece37/BondReminder, **including `debug.keystore`**.
3. Keep your existing GitHub Actions workflow file (it was not changed by the updates).
4. Run the build and download the APK.
5. Install it **over** the old app. Do **not** uninstall.

### Why updates now keep your data
Android updates in place only if the new APK has the same package name, the same signing key, and a higher version number.
- Package name: always `com.bondreminder`.
- Signing: `debug.keystore` is committed in the repo and used for both debug and release builds. **Never regenerate or delete it.**
- Version number: `versionCode` is calculated from the build time, so every new build is higher than the last one.
- After an update, alarms are set again automatically.

### If "App not installed" appears
Your installed copy was signed with a different key. Do this **once**:
1. In the old app, press **Backup** and save the text.
2. Uninstall, then install the new APK.
3. Press **Restore** and paste the backup.

After that, updates install in place.

---

## 5. Project structure

```
BondReminder/
├── build.gradle.kts            Gradle plugins (versions pinned in settings.gradle.kts: AGP 8.5.2, Kotlin 1.9.24)
├── settings.gradle.kts
├── gradle.properties
├── debug.keystore              signing key, keep it in the repo
└── app/
    ├── build.gradle.kts        versionName 6.1, auto versionCode, signing
    └── src/main/
        ├── AndroidManifest.xml permissions + receivers
        ├── res/ ...            theme, icon
        └── java/com/bondreminder/
            ├── BaseActivity.kt     shared look, app lock, settings
            ├── MainActivity.kt     Interest Diary screen
            ├── DebitActivity.kt    Debit Diary screen
            ├── DebitStore.kt       debit data and alarms
            ├── DebitReminderReceiver.kt  8 PM bill reminders
            ├── Charts.kt           bar charts
            ├── Store.kt            data, dates, alarms, SMS matching
            ├── ReminderReceiver.kt 8 PM alarm: SMS check, then notify
            ├── SmsReceiver.kt      live incoming SMS matching
            └── BootReceiver.kt     resets alarms after reboot / app update
```

### Permissions
`POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `READ_SMS`, `RECEIVE_SMS`. (App lock uses the phone's screen lock and needs no extra permission.)

### Stored data (per credit, JSON in app storage)
`id, person, note, amount, broker, principal, anchor (first date), repeat (months), until (end date), paid[] (received dates), paidAmt{} (amount received per date), lastMatch, prin[] (instalments: date, amt, got)`.
All newer fields are optional, so data from older versions loads without changes.

---

## 6. Version history

| Version | What changed |
|---|---|
| 4.1 / v5 zip | Starting point: reminders, SMS check, backup / restore, repeat credits |
| 5.0 / v6 | 8 PM alarms with SMS-first check; no marking future dates; monthly expandable view; "received so far" tile; principal returned; broker filter; in-place updates with auto version number; alarms reset after update; "Open app settings" help for SMS permission |
| 5.1 / v7 | Reminder repeats every evening until marked; principal with multiple return dates, each with reminders and SMS matching; Paste SMS removed; Check SMS shows a result pop-up |
| 6.0 / v8 | App renamed Money Diary; app lock; Charts tab; GoldenPi and Federal Bank FD plus user-added brokers in the dropdown; Debit Diary with reminders, filters, monthly view and charts; optional monthly income glance. Package name unchanged, so it updates over the old app |
| 6.1 / v9 | Broker names merged; Completed tab with full history; charts show only active money; one-tap principal received; amount asked when marking interest; TDS fields and reminder |

---

## 7. Assumptions and known limits

- "Monthly expand" is a month-wise breakdown with expandable months. "All row in broker filter" is an **All** chip plus one chip per broker.
- SMS can mark a credit up to 3 days **before** its date (the money has really arrived). Only manual marking is blocked for future dates.
- Matching is by exact amount, so two credits with the same amount on nearby dates may be ambiguous. The closest date wins.
- Alarms are not exact. Oppo battery settings may delay or kill them if the app is restricted.
- Interest does not change automatically when partial principal is returned. Interest stops only after all principal instalments are received.
- Old entries with no broker stay under "Not set" until edited.
- Debit Diary does not read SMS. Bills are marked paid by hand.
- The app name changed to Money Diary, but the package name `com.bondreminder` is the same, which is what lets it update in place with your data.
