# How HoyoStamp is built

Kotlin, Jetpack Compose with Material 3 Expressive, WorkManager and Glance. There is no server.

| File | What it does |
|---|---|
| `CheckIn.kt` | Games, requests, and what HoYoLAB's answers mean |
| `Store.kt` | Encrypted session, settings and the latest stamp per game |
| `CheckInWorker.kt` | Background schedule and notifications |
| `HoyolabPage.kt` | HoYoLAB's website, for login and CAPTCHAs |
| `World.kt` | Colours, stamp shape and animated scene per game |
| `Screen.kt` | The interface, for every screen size |
| `YourGames.kt` | Sorting games and switching them off |
| `StampCard.kt` | The monthly card behind each stamp |
| `StampWidget.kt` | The home screen widget |
| `MainActivity.kt` | Connects the above |

## Decisions worth knowing

- **Direct requests, not page automation.** Hidden web pages are heavy and break often. HoYoLAB's website is used only for login and CAPTCHAs.
- **A CAPTCHA demand arrives with a success code.** `parseSign` checks for it first, or a blocked check-in would look claimed.
- **Least privilege.** Only the cookies needed to check in are stored. The one that can redeem codes is dropped.
- **Every 4 hours, not at an exact time.** Finished games make no request, so repeats are free, and no alarm permission is needed.
- **Scenes loop.** Time runs from 0 to 1 and wraps, so each motion must complete whole cycles. Only the visible scene animates. It redraws 30 times a second, not at the screen's full speed, to spare batteries and modest phones.
- **One icon, one meaning.** `Stamp.icon` decides for the whole app and the widget: a check is claimed, a clock is waiting, bars are paused, and "!" always means the user must act.
- **Motion explains a change.** Pausing puts the world to sleep, resuming stamps it again, and buttons slide in. At rest a paused scene draws nothing, and "remove animations" is respected.
- **Paused never hides a claim.** Today's check stays, with a pause mark on it, because both are true.
- **The icon is our own drawing.** Its gem only hints at in-game rewards; do not replace it with game artwork. Background, seals, check and gem are separate layers, so other platforms can reuse them.
- **A game is on or off, nothing in between.** Off means hidden and no check-ins. Two separate switches would allow odd mixes, such as a hidden game that still checks in. One game always stays on.
- **`Snapshot.stamps` leaves out games that are off**, so screens, widget and notifications need no check of their own.
- **Questions once a day.** After the check-ins, the worker asks HoYoLAB for the account name and GitHub for the newest release. A release counts only once its APK is attached. Failures are ignored until tomorrow.
- **`BrandPage` is for pages about the whole app** (setup, Your games, About). A page about one game wears that game's look.
- **Spacing:** 8 within a group, 24 before a button, 32 between groups.
- **Silence is a problem too.** If HoYoLAB gives no answer three times in a row, the game is marked and the user is told. Being offline does not count: the job waits for a connection.
- **The stamp spins from an up or down stroke only.** Sideways strokes change the game.
- **The stamp card counts, like HoYoLAB does.** HoYoLAB reports how many days were claimed, not which. A make-up check-in should simply add one.
- **One font, six voices.** Headings use one variable font with different weight, width and roundness per game. The games' own fonts are not licensed for this. Each game's check mark (`ic_check_*`) follows its voice.
- **Endpoints are unofficial** and can change without notice. They all live in the `Game` enum.

## Build and test

Needs JDK 21 and the Android SDK (platform 37.2).

```bash
./gradlew assembleDebug
```

```bash
./gradlew testDebugUnitTest
```

The tests also draw every screen into `app/build/screens`, including Galaxy Z Flip7 and Z Fold5 sizes, open and half folded.

With a device or emulator attached, this checks encryption, scheduling and login. It logs HoyoStamp out on that device.

```bash
./gradlew connectedDebugAndroidTest
```

## Release

Android accepts an update only if it is signed with the same key as the installed app. Create the key once, **back it up, and never commit it**.

```bash
keytool -genkeypair -keystore hoyostamp.keystore -alias hoyostamp -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=bananaOne"
```

In the repository on GitHub, open Settings, then Secrets and variables, then Actions. Add:

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | Output of `base64 -w0 hoyostamp.keystore` (on a Mac: `base64 -i hoyostamp.keystore`) |
| `KEYSTORE_PASSWORD` | The password you chose |

Raise `versionCode` and `versionName` in `app/build.gradle.kts`, describe the changes in `docs/release-notes.md`, then publish a release with a new tag such as `v1.1` on GitHub, or push that tag. GitHub builds the APK and adds it to the release a few minutes later.
