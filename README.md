# Orbis

A fully offline, native Android expense tracker built with **Kotlin + Jetpack Compose** and
**Material 3 Expressive** (`MaterialExpressiveTheme` + `MotionScheme.expressive()` + the
expressive component set: `ShortNavigationBar`, `SearchBar`, `SingleChoiceSegmentedButtonRow`,
`SwipeToDismissBox`, `ModalBottomSheet`, `VerticalDragHandle`, …).

No WebView, no templates, no network calls, no fake data: every byte a user enters lives in a
local SQLite database on the device.

## Features

- **Multi-ledger** — create / rename / delete ledgers; per-ledger categories, budgets and rules.
- **Transactions** — income & expense, custom categories (icon + color), notes, date picker,
  swipe-to-delete with undo, full-text search and multi-facet filters
  (type, category, date range, amount range, sort order).
- **Budgets** — total or per-category, monthly or weekly, progress cards with over-budget states.
- **Recurring transactions** — rules (daily / weekly / monthly / yearly, optional end date);
  occurrences are materialized on app start/resume, with backlog skipping on creation.
- **Statistics** — month navigation, category donut chart and income/expense bar charts
  (custom `Canvas` drawing with proper semantics), averages and per-category breakdowns.
- **Import / export / backup** — RFC 4180 CSV import & export and full JSON backup/restore
  through the Storage Access Framework (no permissions required).
- **Localization** — English, 繁體中文, 日本語, 한국어. System locale or in-app override;
  localized dates, numbers, currencies and month/year ordering per locale.
- **Theming** — Material You dynamic color (Android 12+) or a built-in brand scheme derived
  from an OKLCH tonal palette; light / dark / system; WCAG contrast verified by unit tests.
- **Accessibility** — content descriptions, semantics on charts, 48dp touch targets,
  edge-to-edge with proper insets, adaptive layouts (bottom navigation on compact,
  navigation rail on medium+).

## Tech stack

| Concern | Choice |
| --- | --- |
| UI | Jetpack Compose, Material 3 1.5.0-alpha28 (Expressive), material-icons-extended |
| Architecture | Single-activity, MVVM, manual DI (`AppContainer`), unidirectional data flow via `ChangeBus` version counter + `Flow` |
| Storage | Framework `SQLiteOpenHelper` (no Room/KSP), `DataStore` preferences, `SharedPreferences` for boot-critical language |
| Money | `Long` minor units + `java.text`/`java.math` locale-aware formatting & parsing |
| Dates | epoch-day `Long`, timezone-independent |
| Colors | Pure-Kotlin OKLCH tonal palette (`BrandScheme.light()/dark()` → 48 Material color roles) |
| Tests | 92 JVM unit tests (domain, IO, colors, formatting) + 9 Compose instrumentation tests |

## Build

Requires JDK 21 (Gradle toolchain) and the Android SDK (compileSdk 37, build-tools 36).

```bash
./gradlew :app:assembleDebug        # debug APK
./gradlew :app:assembleRelease      # release APK (signed, see below)
./gradlew :app:testDebugUnitTest    # JVM unit tests
./gradlew :app:connectedDebugAndroidTest   # on-device UI tests
```

### Release signing

`keystore.properties` (repo root) points at `orbis-release.jks`:

```
storeFile=orbis-release.jks
storePassword=orbis2026
keyAlias=orbis
keyPassword=orbis2026
```

If the file is absent the release build falls back to debug signing so a fresh clone still
builds. Replace the keystore before shipping anywhere serious.

## Project layout

```
app/src/main/java/com/jeremysu0818/orbis/
├── data/          SQLite DB, DAOs, repositories, DataStore/SharedPreferences, backup codec
├── di/            AppContainer (manual DI) + AppEnvironment (settings + locale + formatters)
├── domain/        models, recurrence engine, budgets, statistics, CSV/JSON IO,
│                  money & locale formatting, OKLCH color math, brand scheme
├── ui/            theme, root shell & navigation, screens (home/transactions/budgets/
│                  stats/settings/ledgers/categories), shared components
└── util/          locale helpers (API 33+ LocaleManager, legacy attachBaseContext wrap)
```

## Notes

- Seeded category names are localized to the device locale at first database creation;
  afterwards they are ordinary user-editable data.
- Recurring occurrences materialize on start/resume (no WorkManager): the app stays fully
  offline and battery-neutral.
- The release build keeps `isMinifyEnabled = false` so the delivered APK is byte-for-byte
  verifiable without R8 mapping concerns; enable R8 if you ship to production.