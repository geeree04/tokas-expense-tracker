# ToKas

A private expenses tracker for Android and Windows. It shows what came in, what was spent, what
was saved and what is left this month, on a home screen that follows the real day in Mauritius.

ToKas is being built one part at a time. **So far:** part 1, two empty apps that share one
engine, and part 2, the engine's months, totals and savings.

Every name and amount in this repository is made up.

## How it is put together

| Folder | What it is | Language |
|---|---|---|
| `engine` | All rules and sums. It knows nothing about screens, files or the internet | Java 17 |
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

## Privacy

- The Android app has no internet permission.
- Android's own backup is switched off, so entries are not copied to a cloud by themselves.
- `scripts/check-private-data.sh` refuses commits and pushes that hold statements, databases,
  email addresses, stray pictures or words from a private list kept outside the repository.

## Build and test

You need a JDK (17 or later) and the Android SDK.

```
git config core.hooksPath .githooks                # once per clone: switches the guard on
./gradlew :engine:test :screens:jvmTest            # tests
./gradlew :desktop:run                             # the Windows app
./gradlew :android:assembleDebug                   # the Android app
scripts/check-private-data-test.sh                 # tests of the guard
```
