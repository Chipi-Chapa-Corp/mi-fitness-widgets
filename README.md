<div align="center">
  <img src="docs/icon.svg" width="88" height="88" alt="S5 Widgets">
  <h1>S5 Widgets</h1>
  <p><strong>Minimal matte Android widgets for Xiaomi Watch S5 via Health Connect.</strong></p>

  <p>
    <a href="https://github.com/Chipi-Chapa-Corp/mi-fitness-widgets/releases/latest/download/s5-widgets-android.apk"><img src="docs/download-android.svg" width="216" alt="Download for Android (APK)"></a>
  </p>

  <p>
    <a href="https://github.com/Chipi-Chapa-Corp/mi-fitness-widgets/releases">All Releases</a>
  </p>
</div>

<br>

<p align="center">
  <img src="docs/screenshots/widgets.webp" width="100%" alt="S5 Widgets in dark and light matte themes across One UI wallpapers">
</p>

<p align="center">
  <img src="docs/screenshots/setup.webp" width="48.5%" alt="Interactive Health Connect setup checklist and global style controls">&nbsp;&nbsp;<img src="docs/screenshots/customize.webp" width="48.5%" alt="Widget gallery and per-instance palette customizer">
</p>

<br>

## Features

- **4 signature matte widgets** — 24h Rhythm sunburst dial (`2×2`), frameless GPS Last Route (`2×2`), 7-night floating Sleep Bars with stage breakdown & wakes (`4×2`), and interactive dual-cutout Steps Calendar with daily progress rings & merged streak capsules (`4×3`).
- **Keeps stock Mi Fitness intact** — Reads locally from Android Health Connect so Pet Park, watchfaces, notifications, and firmware updates stay untouched.
- **Material You + curated palettes** — Live Android 12+ wallpaper colors plus `Sage`, `Mono`, `Sand`, and `Cobalt`, configurable globally, per widget type, or per placed instance.
- **Interactive calendar & Mi Fitness tap** — Tap any past day on the Steps Calendar to inspect its step count (tap the steps pill to open Mi Fitness); long-press → **Settings** customizes any widget on the fly.
- **Reliable background sync** — Dual 15-minute `WorkManager` + `AlarmManager` schedule with `READ_HEALTH_DATA_IN_BACKGROUND` and midnight/boot refresh.

## Build from source

```sh
./gradlew testDebugUnitTest assembleRelease
```

## License

[MIT](LICENSE).
