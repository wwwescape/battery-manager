<p align="center">
  <img src="assets/logo.svg" alt="Battery Manager logo" width="120" />
</p>

<h1 align="center">Battery Manager</h1>

<p align="center">
  See how, where and why your battery is used, what to change, and how much each change saves.
  Built with Material 3 Expressive to feel at home alongside Google's own Pixel apps. No
  backend, no analytics, no internet access.
</p>

<p align="center">
  <a href="https://github.com/wwwescape/battery-manager/releases"><img src="https://img.shields.io/github/v/release/wwwescape/battery-manager.svg?style=flat-square" alt="GitHub release" /></a>
  <a href="https://github.com/wwwescape/battery-manager/commits/master"><img src="https://img.shields.io/github/last-commit/wwwescape/battery-manager.svg?style=flat-square" alt="GitHub last commit" /></a>
  <a href="https://github.com/wwwescape/battery-manager"><img src="https://img.shields.io/github/languages/code-size/wwwescape/battery-manager.svg?color=red&style=flat-square" alt="GitHub code size" /></a>
</p>

## Features

- **Overview** — the level, time left and current draw; a chart of the battery level with
  screen-on and charging times (touch it to see which app was open); and where the battery went.
- **Apps** — every app by battery, background activity, data or location, over 24 hours, 3 days
  or 7 days. Each app has a page with what it did, why it costs battery, and what to do about it.
- **Fixes, ranked by saving** — each suggestion shows its estimated saving per day and extra time
  per charge, the measured reason for it, how to do it, and what you give up.
- **One tap to act** — phone-wide settings can be changed in the app, with Undo, once you allow
  it. Everything about another app opens on the exact Android page.
- **Did it help?** — compares the real drain before and after each change you make.
- **Battery health** — capacity against new, charge cycles, temperature, your charging habits, and
  tips to make the battery last for years.
- **Detailed mode (optional)** — Android's own battery accounting for every app, including wake
  locks, GPS, Bluetooth scans and mobile radio, after a one-time command from a computer.
- **Fast-drain warning (optional)** — one quiet notification when the battery falls fast with the
  screen off.
- **Honest numbers** — estimates are marked as estimates, and there are no "boost" buttons.
- **Material 3 Expressive design** — light, dark and system themes, dynamic color (Material You),
  16+ curated color themes, adjustable contrast, and Pure Black / Absolute Black modes.

## How It Works

Android tells ordinary apps the battery level, but not which app used it. Battery Manager takes a
short reading about every 15 minutes and combines it with Android's record of when the screen was
on and which app was open. That gives an estimate per app for screen-on use. Background work is
shown as facts (data, running time, permissions) rather than as a made-up percentage.

Savings multiply what each app did on your phone by what that typically costs on a current phone.
In Detailed mode they're capped by what Android says the app used.

## Installation

Download the APK from the [latest release](https://github.com/wwwescape/battery-manager/releases/latest)
and install it. Turn on **Usage access** when asked; without it the app shows the battery, but not
the apps. If the switch is greyed out, open **App info → ⋮ → Allow restricted settings** first.
**Notifications** (for the fast-drain warning) and **Modify system settings** (to fix brightness
and screen timeout in one tap) are optional.

Requires Android 8.0 (API 26) or newer.

### Detailed mode

Turn on USB debugging, connect the phone to a computer with
[SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools), and run:

```bash
adb shell pm grant com.wwwescape.batterymanager android.permission.DUMP
adb shell pm grant com.wwwescape.batterymanager android.permission.BATTERY_STATS
adb shell pm grant com.wwwescape.batterymanager android.permission.PACKAGE_USAGE_STATS
adb shell pm grant com.wwwescape.batterymanager android.permission.INTERACT_ACROSS_USERS
```

All four are needed, even when the **Usage access** switch is already on. Android's report covers
every user and work profile on the phone, which is why it asks for the last one; the app uses it
for nothing else.

This fifth one is optional. It lets **Fix now** change phone-wide settings such as the always-on
display:

```bash
adb shell pm grant com.wwwescape.batterymanager android.permission.WRITE_SECURE_SETTINGS
```

The same commands can be copied from **Settings → Detailed mode**.

## Privacy

Battery Manager collects nothing and has no internet permission. The battery history stays on the
device for 60 days, is excluded from backups, and can be cleared in Settings.

| Permission | Why |
|---|---|
| Usage access | When each app was open or running, and its data use |
| See all installed apps | Any app can be the one draining the battery |
| Notifications (optional) | The fast-drain warning |
| Run at startup | Keeps the 15-minute reading going after a restart |
| Request app removal | Opens Android's own uninstall question |
| Modify system settings (optional) | Fix brightness and screen timeout in one tap |
| `DUMP`, `BATTERY_STATS`, `INTERACT_ACROSS_USERS` (optional, adb only) | Read Android's battery accounting in Detailed mode |
| `WRITE_SECURE_SETTINGS` (optional, adb only) | Fix other phone-wide settings in one tap |

## Development

### Prerequisites

- [Android Studio](https://developer.android.com/studio) (Narwhal or newer)
- JDK 17+ (bundled with Android Studio)
- An Android device or emulator running Android 8.0 (API 26) or newer

### Build & run

```bash
git clone https://github.com/wwwescape/battery-manager.git
cd battery-manager
./gradlew installDebug
```

Or open the project in Android Studio and run the `app` configuration.

### Test

```bash
./gradlew lint testDebugUnitTest
```

JVM unit tests cover the app timeline, the drain calculation, the before-and-after comparison, the
`batterystats` parser, the fix rules and savings, and battery health.

### Release a new version

Bump `versionCode` and `versionName` in `app/build.gradle.kts`, commit, then:

```bash
git tag v0.1.0
git push origin v0.1.0
```

The tag push builds a signed release APK and AAB and attaches them to a new GitHub Release (see
[release.yml](.github/workflows/release.yml)). It needs the `KEYSTORE_BASE64`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` repository secrets, which are kept locally in
the gitignored `keystore.properties`.

### Icons

The mark is based on the Material Symbols "battery_profile" glyph. Regenerate the launcher, themed,
splash and status-bar icons, `assets/logo.svg` and the Play Store PNGs with
`python scripts/generate_icons.py` (needs `pip install resvg-py`).

### Project layout

```
app/       Kotlin, Jetpack Compose (Material 3), single module
  data/history/  Battery readings (samples.csv), the 15-minute job, drain calculation, alert
  data/usage/    App and screen timeline, data use (Usage access)
  data/detailed/ Android's batterystats: reading and parsing (Detailed mode)
  data/report/   Everything above combined, per app and per range
  data/fixes/    Fix rules, savings, and the settings the app can change itself
  data/health/   Capacity and charging habits
  data/settings/ Settings (DataStore)
  ui/            Compose screens (overview, apps, fixes, health, detailed, settings), theme
  util/          Formatting, app icons, settings shortcuts
scripts/   generate_icons.py builds every icon from the Material Symbols glyph
design/    Play Store icon assets
assets/    README assets
```

## License

GPL-3.0 — see [LICENSE](LICENSE).

## Support

If you find Battery Manager useful, consider buying me a coffee:

[<img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me A Coffee" height="40" />](https://buymeacoffee.com/wwwescape)
