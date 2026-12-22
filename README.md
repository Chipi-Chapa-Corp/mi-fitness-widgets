# S5 Widgets

Minimal matte Android widgets for **Xiaomi Watch S5** (and any wearable writing to **Android Health Connect**), designed for Samsung One UI.

## Widgets

- **24h Rhythm** (`2×2`) — matte step disc, sleep arc, radial hourly step bars
- **Last Route** (`2×2`) — frameless GPS polyline with detached distance & duration pill
- **Sleep Bars** (`4×2`) — 7-night horizontal sleep timeline with detached average pill
- **Steps Calendar** (`4×3`) — dual-cutout monthly goal calendar with merged streak capsules and 4 trailing previous-month days

## Setup

1. Enable Health Connect write in **Mi Fitness** (`Profile → Third-party data → Health Connect`).
2. Install the APK, open **S5**, grant Health Connect & background read permissions, and set battery usage to **Unrestricted**.
3. Pin widgets from the app or One UI widget picker. Tapping any widget opens **Mi Fitness**; long-press → **Settings** customizes palette (`Material You`, `Sage`, `Mono`, `Sand`, `Cobalt`) and theme (`System`, `Light`, `Dark`) per instance.

## Build

```bash
./gradlew testDebugUnitTest assembleRelease
```
