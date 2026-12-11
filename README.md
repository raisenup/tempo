# tempo

Offline-first Android time tracker built around a playlist and vinyl player metaphor instead of a rigid calendar.

## Features

- **Queue (Day Timeline)**: Hourly schedule with `DayBarStrip` date navigation, live `Now` indicator, non-overlapping block placement with 15-minute snap and drag-and-drop, `ModalBottomSheet` editor (category chips, `15m`–`2h` presets or custom `10`–`600m` duration, optional title), `Play Now` for today's pending blocks, and read-only history for past days.
- **Vinyl Player**: Animated vinyl disc interface backed by a timestamp-based state machine (`FOCUS`, `LAG +xx:xx`, `IDLE`, `Lead`), supporting `Done`, `Skip` (resets unfinished run time), long-press `Full Stop`, and automatic stop after 30 minutes of continuous `IDLE`.
- **Background Controls**: `TempoPlaybackService` foreground service with custom `RemoteViews` + system `Chronometer` notification in the shade and lock screen (`Done`, `Pause / Resume`, and contextual `Skip` / `Stop`).
- **Daily Review**: `Day`, `Week`, and `Month` analytics computed from local tasks and time segments — focus totals, planning balance (`On Beat` / `Lag` / `Lead`), `Plan vs Fact` bars, 7-day focus chart, monthly heatmap with day drill-down, and category breakdown.
- **Customization**: `Dark`, `Midnight`, and `Light` themes, optional `High Contrast` mode, auto or fixed vinyl disc accent color, `Auto-start next track` toggle, and customizable category presets.

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material 3
- **Persistence**: Room (SQLite, offline-first), KSP
- **Async & Architecture**: Kotlin Coroutines & Flow, UDF (`TempoViewModel` + immutable `TempoUiState`)
- **Platform**: Android (`minSdk 26`, `targetSdk 37`, Java 11)
- **Testing**: JUnit 4, `kotlinx-coroutines-test`

## Architecture

- `domain/`: Pure Kotlin time-tracking state machine (`TempoEngine`), collision-free interval scheduler (`DaySchedulePlanner`), and period aggregator (`ReviewAnalyticsEngine`).
- `data/`: Room entities, DAOs, schema migrations, and transactional `RoomTempoRepository`.
- `feature/`: UDF `TempoViewModel` and stateless Compose screens (`PlayerScreen`, `QueueScreen`, `ReviewScreen`, `SettingsScreen`).
- `notification/`: `TempoPlaybackService`, notification channel setup, and `Chronometer` formatting (`PlaybackNotificationFormatter`).

## Build & Test

```bash
# Run JVM unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Run Android Lint
./gradlew lintDebug
```
