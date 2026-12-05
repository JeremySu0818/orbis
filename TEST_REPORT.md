# Orbis test report

Generated: 2026-12-05 11:16:36 UTC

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
