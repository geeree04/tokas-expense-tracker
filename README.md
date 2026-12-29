# ToKas

A private expenses tracker for Android and Windows. It shows what came in, what was spent, what
was saved and what is left this month, on a home screen that follows the real day in Mauritius.

![The home screen by day, at sunset, after sunset and at night](docs/home.png)

![The window on a computer, by day and at night](docs/wide.png)

![Adding an expense by day, at sunset and at night](docs/add.png)

![Goal, regular bills and wallet by day, at sunset and at night](docs/plan.png)

![Photographing a receipt instead of typing](docs/receipt.png)

![Saying a payment by day and at night](docs/voice.png)

![Picking the apps whose payment notifications are read](docs/notices.png)

![What a bank statement brought](docs/statement.png)

![Payments that wait to be checked](docs/inbox.png)

![Money left at the end of a month](docs/month-end.png)

![What can be seen before unlocking](docs/lock.png)

![A past month by day and at night](docs/months.png)

![When the backup needs a new sign-in](docs/backup.png)

**Version 0.5** keeps a phone and a computer the same through your own Google Drive, which is also
the backup. Version 0.4 answers questions in words, uses the width of a computer's window and has an
installer for Windows. Version 0.3 fills most of a month by itself: it reads the payment notifications of your
bank and the PDF of a statement, guesses what each payment was for, and asks before it counts
anything. Version 0.2 brought receipts, Juice and voice, and version 0.1 is the tracker by hand:
salary, expenses, savings, regular bills, a goal, the wallet, every past month and the lock.

[How to install and use it](docs/guide.md)

Every name and amount in this repository is made up.

## How it is put together

| Folder | What it is | Language |
|---|---|---|
| `engine` | All rules and sums. It knows nothing about screens, files or the internet | Java 17 |
| `model` | Guesses what a payment was for, and the Python code that trains it | Java 17, Python |
| `store` | How entries are saved, written once for both systems | Java 17 |
| `store-android`, `store-desktop` | The encrypted database file on each system | Java 17 |
| `ai` | Lets an AI model on this computer say a question in simpler words | Java 17 |
| `sync` | Keeps the devices of one person the same, through their own Google Drive | Java 17 |
| `screens` | The screens that both apps show | Kotlin, Compose Multiplatform |
| `android` | The Android app (Android 8 or later) | Kotlin |
| `desktop` | The Windows app | Kotlin |

The arrows only point one way: the apps use the screens, and the screens use the engine. So the
engine can be tested in a second, without a phone.

### The sums

`MonthSummary` turns a list of entries into one month: money in, spent, saved, the total of each
category, and `left = money in - spent - saved`. Money put aside is not spent, but it is no longer
there to spend. The app never keeps a total: it always adds up the entries again, so a total can
never disagree with them.

Entries are Java records, so they cannot change. An edit is a new entry with the same id.

Amounts are whole cents in a `long`, never a `double`, because 0.1 + 0.2 is not exactly 0.3 in
floating point.

### Adding by hand

`QuickText` reads a short line such as "bus 40" or "taxi 350 juice yesterday", also with common
French and Creole words. It reports only what it is sure of: with two numbers and no "Rs", the
amount stays empty. `EntryForm` holds the rules of the screen without any buttons, for example that
words never change what was chosen by hand. What comes back often, such as the bus, is offered as a
button, so it takes three taps.

`TokasModel` stands between the screens and the storage. It works on one background thread, and
shows a change only after the disk has it.

### Regular bills, the goal and the wallet

A `RegularBill` adds itself as an expense on its day; the 31st becomes the last day of a shorter
month. The id of that expense is made from the bill and the month. So it can never be added twice,
and after someone deletes it, it stays away.

`GoalCheck` subtracts what was spent, the bills still to come and the goal from the money that came
in. When less than a tenth of the money in is left, the home screen warns.

`CashCount` remembers what was in the wallet and works out what should be in it now. Money from the
ATM only changes place; it is spent when something is paid with it.

### The inbox

What the app reads by itself becomes a `Draft`. It counts nowhere until someone taps "Add it". When
the amount cannot be read, the app asks; it never guesses.

`Matcher` keeps one payment from being counted twice, for example when Juice and the bank statement
both show it: same amount, at most two days apart. It only asks, and never joins two by itself. A
source reports a payment once, so two bus tickets on one statement stay two. A real payment takes
the place of the regular bill it belongs to. It also works the other way round: whoever writes down
a payment that was read before sees that ToKas already has it.

### Receipts

The camera app or the photo picker gives one photo, so ToKas needs no permission for either. ML Kit
reads its text on the phone, and the photo is deleted. `Rows` turns a tilted photo straight and puts
"TOTAL" and its amount back on one row. `Receipt` then looks for the amount to pay, the day and the
shop. If the total is faded, two totals disagree, or cash minus change gives something else, the
amount stays empty and the app asks.

### Juice

Share a confirmation from Juice, or a screenshot of it, and choose ToKas. `JuicePayment` looks for
words such as "Amount" and "Reference" and not for places, because the layout may change. A failed
or pending payment, money that came in, or anything that is not about Juice is refused. The PDF and
a screenshot of one payment have the same reference, so they become one draft.

Who was paid may be a person. So only the name of a shop and the payer's own remark are kept, never
the name, phone or account number of someone else.

For a quick note by hand, hold the icon of ToKas and tap "Paid by Juice". It can be dragged to the
home screen as a button of its own.

### Payment notifications

Pick your bank under Plan, and a payment that it reports waits in the inbox. Android hands the
notifications of all apps to `NoticeService`; those of an app that was not picked are dropped
without looking at their text. `PaymentNotice` needs a word that says money went out, an amount in
rupees, and no word such as "failed", "received" or "code". Only a shop is kept, never the name of
a person. The balance is not kept either.

### Bank statements

Choose the PDF of a statement under Plan, or share it with ToKas on the phone. PDFBox takes out the
words with their places, and `StatementTable` finds the payments in them. It looks for days,
amounts and column names, because every bank has its own table.

A statement proves itself: each payment has to lead from one balance to the next. When one row does
not fit, nothing at all is added. A test damages a made-up statement 3,000 times, and no wrong
payment ever comes out.

The id of a payment is made from its day, amount and the balance after it. So the same statement,
or another one with some of the same days, adds nothing twice. What was written down by hand before
is found by `Matcher`, and one tap answers for all of them. Names in the text may be people, so
only shops that took a card are kept. If the PDF has a password, it is used once and not saved.

### What it was for

A bakery is food, also when the bank writes "SUNRISE BAKERY 0042". `Categories` looks in three
places: what you chose before for the same words, then a list of known words, then a small model.
So one correction is enough.

The model is trained in Python by [`train.py`](model/training/train.py) with 2,800
made-up phrases, and runs in plain Java on the phone itself. It looks at pieces of two to five
letters, so it also knows "supermaket". If it knows no word of the text, the app asks. ONNX Runtime would have made the Android app 150 MB larger
for a model of 0.2 MB, so it is only used in a test, which checks that both give the same
answers. The [report](model/training/report.md) measures it with phrases that it did not learn, even
with words that it never saw, and shows what it gets wrong. Most often it then asks.

### Questions in words

![An answer with the payments it was made from, and a question that was not understood](docs/ask.png)

Ask "How much did I spend on food last month?" and the sum comes from the entries, with the payments
it was made from. There are three steps, and only one of them can use an AI model:

1. `PlainQuestions` reads the usual questions by rules, in English and with some French and Creole
   words. It has to understand every word. "Everything except food" has a word it does not know, so
   it gives up instead of adding up the food.
2. On a computer with [Ollama](https://ollama.com), `AnyQuestions` lets the model on that computer
   say the question again in simpler words. The rules then read those. The model never sees an entry
   or an amount, and it never answers.
3. `Answer` adds up the entries in Java.

The first try with a real model (`qwen3.5:4b` on a laptop) read 7 of 24 made-up questions wrongly, for
example "bus" as all of transport. Now the app refuses a simpler question that drops or adds a thing, a
time, a category or a way of paying. In the second try, with 35 questions, 18 of the 20 that can be
answered were read rightly, the other 17 got no answer, and none was read wrongly.

So a model that makes something up leads to "I don't know" and not to a wrong amount. The page also
says how it understood the question. "Nothing written down" is not shown as Rs 0. Phones use the
rules alone. ToKas never downloads a model, and works without one.

### Voice

Tap the microphone and say "fifty rupees bus" or "cinquante roupies bus". The words are filled in
like a typed line, so the amount is on the screen before anything is saved. `NumberWords` turns
numbers in words into digits. It leaves "un" and "neuf" alone when no rupees follow, because they
also mean "a" and "new".

The phone turns speech into text by itself. ToKas only uses the reader of Android 12 and later that
works without internet, and shows no microphone where there is none. The usual reader may send the
sound to a server, so it is never used instead. Creole works when typed; the free models get most
of its spoken words wrong.

### The end of a month

When a month ends with money left, `MonthEnd` offers once to put it into savings, on the last day of
that month. The id of that entry is made from the month. "Leave it" saves and deletes it at once, so
the answer is remembered like any deleted entry and needs no table of its own.

### The lock

`AppLock` decides when the app is locked: at the start, and after more than 30 seconds away. The
phone itself asks for the fingerprint or PIN, and the app only hears yes or no. While it is locked,
the other screens are not drawn underneath, so a screen reader finds nothing either.

The lock keeps out someone who holds the unlocked phone. Against a copied file, the encryption helps.

### The look

`Sky` works out from the date and time what the sky over Mauritius looks like: the lagoon by day,
purple at sunset, dark with the first stars, then the night with its ring. The sunrise goes the
same way back. Sunrise and sunset are calculated for Port Louis, without internet or location.

Everything moves on one clock that is read only while drawing, 30 times a second. A test checks
for every half minute of a day that all text has enough contrast.

### All parts together

`WholeMonthTest` uses the real screens, sums and encrypted file through a made-up month, from the
salary to the last day. It starts the app again for every day, so what was not saved is gone.
`EveryWayTest` enters one payment by voice, Juice and receipt, in every order, and counts it once.
`AskEveryMonthTest` asks about every month and category of a made-up year and compares the answers
with what the screens show. `QuietMonthTest` types nothing: notifications, a regular bill, the PDF of a statement and the trained
model fill a month, and what is left at the end is what the bank and the wallet hold together.

### On a computer

From 840 units of width on, `TwoColumns` puts side by side what is one below the other on a phone.
Both apps use the same screens, so a wide tablet gets the two columns too. Amounts can be typed on
the keyboard, and Enter saves.

`ToKas.exe --made-up-year` shows the app with twelve made-up months. They are kept in memory only,
and the real data is not opened.

`scripts/check-installer.ps1` installs the app from its installer, opens it both ways, removes it
again and looks for shortcuts and files that were left behind. GitHub runs it for every change.

### The storage

`EntryStore` is an interface, so the rest of the app does not know that there is a database.
`StoreContract` is one set of tests that the in-memory stand-in, the Windows database and the
Android database all have to pass.

The file is encrypted by SQLCipher with a random 256-bit key. The key is wrapped by the Android
Keystore on a phone, and by the Windows account (DPAPI) on a computer. When a key does not fit, or
a file is damaged, the app refuses to open it and never deletes or replaces it.

### The same on every device

This is off until you sign in to Google on the Plan page. After that it runs by itself: a few seconds
after a change, when the app opens, and every five minutes while it is open.

A `Snapshot` is everything that the devices should agree on. Two of them can always be merged: for
each entry the newest change wins, and deleting is a change too. The result is the same no matter
who merges, in which order or how often. `SnapshotTest` checks that with thousands of random
snapshots, and with three made-up devices whose clocks are wrong and that are often offline.

Each device writes only its own file and reads those of the others. So two devices that sync at the
same moment cannot overwrite each other. `DriveCloud` keeps the files in the hidden folder that
Google Drive has for the app. That folder is protected by the Google account of the person, and not
encrypted against Google itself.

A clock that was wrong once must not win for ever. So a change is always dated later than the one it
replaces. An expense that a regular bill adds gets a fixed early date, so a second device that also
adds it never undoes a correction.

**The sign-in** asks for one permission only, `drive.appdata`: the hidden folder of this app. ToKas
cannot see any other file, and it never sees the password.

- On Android, Google Play services shows the page and keeps the permission (`AndroidGoogle`).
  Google recognises the app by its name and its signature.
- On Windows, `BrowserSignIn` opens Google in the usual browser. The answer comes back to a small
  server that listens only on this computer, only while it waits. PKCE makes the answer useless to
  any other program. The lasting permission is saved encrypted by the Windows account.

There is no client secret in the code, because a secret inside an app that anyone can open is none.
The client ID in `gradle.properties` is public in every app that signs in. A copy of this project
needs its own: put it in `tokas.googleClientId`. Without one, the Windows app has no backup card.

`BackupTest` runs two made-up devices with the real screens against a stand-in for Google Drive.
`BrowserSignInTest` plays Google, with refusals, wrong answers and a lost connection.

## Privacy

- Nothing leaves the device before you sign in to Google. Then the entries go to the hidden folder
  of the app in your own Google Drive, and nowhere else. There is no server of ToKas.
- The Android app has the internet permission for this. The text reader on it would use that to send
  statistics to Google, so the part that sends is taken out. A check looks into the finished app for
  that part and for permissions that a library brings along.
- Photos of receipts, shared confirmations and bank statements are read on the phone and not kept.
- Notifications are read only after you allow it in Android's settings, and only of the apps you
  pick. None is picked at the start.
- The microphone is asked for when it is first tapped, and listens only until the line is said.
- It asks for the fingerprint or PIN of the phone, and the list of recent apps shows no amounts.
- Android's own backup is switched off, so entries are not copied to a cloud by themselves.
- `scripts/check-private-data.sh` refuses commits and pushes that hold statements, databases,
  email addresses, stray pictures or words from a private list kept outside the repository.

## Licences

The fonts [Figtree](licenses/Figtree-OFL.txt) and [Inter Tight](licenses/InterTight-OFL.txt) are
under the SIL Open Font License. The icons are from [Phosphor](licenses/Phosphor-MIT.txt), under
the MIT licence. Apache PDFBox and PdfBox-Android are under the Apache License 2.0, and Bouncy
Castle is under its own MIT licence. Google ML Kit is free to use under Google's own terms and is not open source.

## Build and test

You need a JDK (17 or later). The Android app and its tests also need the Android SDK.

```
git config core.hooksPath .githooks                # once per clone: switches the guard on
./gradlew :engine:test :model:test :store:test :store-desktop:test :sync:test :ai:test :screens:jvmTest :desktop:test  # tests
./gradlew :store-android:connectedDebugAndroidTest # tests on a phone or a simulated one
./gradlew :desktop:run                             # the Windows app
./gradlew :desktop:run --args=--made-up-year       # the same with a made-up year
./gradlew :desktop:packageMsi                      # its installer (on Windows)
./gradlew :android:assembleDebug                   # the Android app
scripts/check-private-data-test.sh                 # tests of the guard
scripts/check-android-permissions.sh               # no other permission slipped in, no statistics?
python3 scripts/check-android-apis.py              # does the app only use what Android 8 has?
```
