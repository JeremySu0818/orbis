# Orbis test report

Generated: 2026-12-06 14:00:46 UTC (re-run after the UI redesign)

All numbers below are parsed from the raw JUnit XML produced by the Gradle
test tasks; no test was hand-counted.

## Summary

| Suite | Tests | Passed | Failed | Errors | Skipped |
| --- | --- | --- | --- | --- | --- |
| JVM unit tests (`:app:testDebugUnitTest`) | 92 | 92 | 0 | 0 | 0 |
| On-device UI tests (`:app:connectedDebugAndroidTest`) | 9 | 9 | 0 | 0 | 0 |

## JVM unit tests (per class)

| Class | Tests | Result |
| --- | --- | --- |
| `com.jeremysu0818.orbis.domain.BudgetEngineTest` | 6 | all passed |
| `com.jeremysu0818.orbis.domain.RecurrenceEngineTest` | 17 | all passed |
| `com.jeremysu0818.orbis.domain.StatisticsTest` | 7 | all passed |
| `com.jeremysu0818.orbis.domain.color.ColorMathTest` | 10 | all passed |
| `com.jeremysu0818.orbis.domain.format.FormattersTest` | 8 | all passed |
| `com.jeremysu0818.orbis.domain.format.MoneyTest` | 15 | all passed |
| `com.jeremysu0818.orbis.domain.io.BackupCodecTest` | 8 | all passed |
| `com.jeremysu0818.orbis.domain.io.CsvTest` | 11 | all passed |
| `com.jeremysu0818.orbis.domain.io.JsonTest` | 10 | all passed |

## On-device UI tests (individual cases)

| Class | Test | Result |
| --- | --- | --- |
| `AppFlowTest` | addTotalBudget_showsProgressCard | PASS |
| `AppFlowTest` | navigate_allTabsRender | PASS |
| `AppFlowTest` | addExpenseTransaction_appearsOnHome | PASS |
| `AppFlowTest` | reopenAddSheet_startsEmpty | PASS |
| `AppFlowTest` | launch_showsHomeShellWithSeededLedger | PASS |
| `AppFlowTest` | addRecurringTransaction_ruleShownOnBudgets | PASS |
| `AppFlowTest` | deleteTransaction_fromEditor_withConfirm | PASS |
| `LocalizationTest` | switchThemeToDark_stillRenders | PASS |
| `LocalizationTest` | switchLanguageToZhTW_andRestore | PASS |

## Test device

- Model: sdk_gphone16k_x86_64
- Build: CP41.260831.015 dev-keys
- API level: 37

## What the on-device tests cover

- `launch_showsHomeShellWithSeededLedger` — first launch seeds the default ledger and renders the navigation shell.
- `navigate_allTabsRender` — every navigation destination renders.
- `addExpenseTransaction_appearsOnHome` — full add flow through the modal editor sheet.
- `addRecurringTransaction_ruleShownOnBudgets` — recurring rule creation and listing.
- `addTotalBudget_showsProgressCard` — budget creation and progress card.
- `reopenAddSheet_startsEmpty` — editor state is not leaked between sheet opens (regression test).
- `deleteTransaction_fromEditor_withConfirm` — delete with confirmation dialog and undo snackbar.
- `switchLanguageToZhTW_andRestore` — in-app language switch recreates the activity and renders 繁體中文, then restores.
- `switchThemeToDark_stillRenders` — in-app theme switch to dark.

## Manual verification performed on the emulator

- All four locales (en, 繁體中文, 日本語, 한국어) rendered from the in-app language setting:
  localized month/year ordering (`Dec 2026` / `2026年12月` / `2026年12月` / `2026년 12월`),
  currency defaults and zero-decimal currencies (JPY `¥0`, KRW `₩0`).
- Light and dark themes, plus dynamic color on/off (brand teal scheme) verified by screenshots.
- Release APK signed with the project keystore and verified with `apksigner verify --print-certs`.

## Redesign verification (2026-12-06)

Screenshot matrix captured and reviewed on the emulator (Pixel_10_Pro_XL, API 37):

- All screens (home, transactions + filter sheet, stats, budgets, settings, ledgers,
  categories, editor sheet, dialogs) in zh-TW light and dark, and in English.
- Dynamic color on/off and the theme dialog verified in both directions.
- Window-size pass: compact (bottom bar), 533dp (still compact — medium starts at 600dp),
  medium (collapsed `WideNavigationRail`), expanded landscape (two-pane home + max-width
  column), 3200x1800 (expanded two-pane confirmed).
- Editor flows re-verified by hand end-to-end: plain save, recurring rule save (rule listed
  on Budgets with its interval, first due occurrence materialized on Home), delete with
  confirmation, swipe-to-dismiss.

## Test harness notes

Two `AppFlowTest` cases failed on this emulator both before and after the redesign
(the pre-redesign baseline failed four of them). Root causes were harness artifacts, not
app regressions, and the tests were made environment-robust:

- `performClick()` injects a real tap at the node's screen center. With the keyboard open
  and the recurring section expanded, the editor's save button sits below the sheet fold,
  so the tap missed. `addRecurringTransaction_ruleShownOnBudgets` now calls
  `performScrollTo()` on the save button first, mirroring what a user does.
- The first `Espresso.pressBack()` only hides the keyboard while a field is focused, so
  `reopenAddSheet_startsEmpty` now presses again only if the sheet is still composed
  (`dismissEditorSheet()`), keeping the "reopen starts empty" contract intact.
