package com.jeremysu0818.orbis

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jeremysu0818.orbis.MainActivity
import com.jeremysu0818.orbis.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end UI flows on a real device/emulator: launch, navigation,
 * adding transactions, budgets, recurring rules and deletion.
 *
 * Run with cleared app data for deterministic state:
 * `adb shell pm clear com.jeremysu0818.orbis` before the instrument run.
 */
@RunWith(AndroidJUnit4::class)
class AppFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    private fun str(resId: Int, vararg args: Any): String = ctx.getString(resId, *args)

    @Test
    fun launch_showsHomeShellWithSeededLedger() {
        composeRule.onNodeWithText(str(R.string.nav_home)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.nav_stats)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.nav_budgets)).assertIsDisplayed()
        composeRule.onNodeWithText(str(R.string.nav_settings)).assertIsDisplayed()
        // The default ledger is seeded on first launch.
        composeRule.onAllNodesWithText(str(R.string.default_ledger_name), useUnmergedTree = true)[0]
            .assertIsDisplayed()
    }

    @Test
    fun navigate_allTabsRender() {
        composeRule.onNodeWithText(str(R.string.nav_stats)).performClick()
        // The stats screen title shares its text with the nav label.
        composeRule.onAllNodesWithText(str(R.string.stats_title))[0]
            .assertIsDisplayed()

        composeRule.onNodeWithText(str(R.string.nav_budgets)).performClick()
        composeRule.onAllNodesWithText(str(R.string.budgets_title), useUnmergedTree = true)[0]
            .assertIsDisplayed()

        composeRule.onNodeWithText(str(R.string.nav_settings)).performClick()
        // The settings title shares its text with the nav label.
        composeRule.onAllNodesWithText(str(R.string.settings_title))[0]
            .assertIsDisplayed()

        composeRule.onNodeWithText(str(R.string.nav_home)).performClick()
        composeRule.onAllNodesWithText(
            str(R.string.recent_transactions),
            useUnmergedTree = true,
        )[0].assertIsDisplayed()
    }

    @Test
    fun addExpenseTransaction_appearsOnHome() {
        composeRule.onNodeWithTag("home_add_fab").performClick()

        // Amount
        composeRule.onNodeWithTag("amount_field").performTextInput("12.50")
        // First expense category chip (seeded "food" category).
        composeRule.onNodeWithText(str(R.string.cat_food)).performClick()
        // The IME can cover the bottom of the sheet; scroll the save action
        // into view before tapping so the click lands on the button.
        composeRule.onNodeWithTag("save_button").performScrollTo()
        composeRule.onNodeWithTag("save_button").performClick()

        // Snackbar confirms the save.
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(str(R.string.transaction_saved))
                .fetchSemanticsNodes().isNotEmpty()
        }
        // The sheet closed and the row is on the home list.
        composeRule.onNodeWithText(str(R.string.cat_food), useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun addRecurringTransaction_ruleShownOnBudgets() {
        composeRule.onNodeWithTag("home_add_fab").performClick()

        composeRule.onNodeWithTag("amount_field").performTextInput("99")
        // Enable the recurring switch.
        composeRule.onNodeWithTag("recurring_switch").performClick()
        composeRule.onNodeWithText(str(R.string.cat_transport)).performClick()
        // The recurring section makes the sheet taller than the viewport,
        // so the save button sits below the fold (and under the keyboard).
        // performClick() injects a real tap at the node's center, which
        // would miss; scroll it into view first, like a user would.
        composeRule.onNodeWithTag("save_button").performScrollTo()
        composeRule.onNodeWithTag("save_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(str(R.string.recurring_rule_created))
                .fetchSemanticsNodes().isNotEmpty()
        }

        // The rule appears under the Budgets screen.
        composeRule.onNodeWithText(str(R.string.nav_budgets)).performClick()
        composeRule.onAllNodesWithText(
            str(R.string.recurring_rules_title),
            useUnmergedTree = true,
        )[0].assertIsDisplayed()
        composeRule.onAllNodesWithText(
            str(R.string.interval_monthly),
            useUnmergedTree = true,
        )[0].assertIsDisplayed()
    }

    @Test
    fun addTotalBudget_showsProgressCard() {
        composeRule.onNodeWithText(str(R.string.nav_budgets)).performClick()
        composeRule.onNodeWithTag("budget_add_fab").performClick()

        // The dialog's only editable field is the amount (total scope default).
        composeRule.onNode(hasSetTextAction()).performTextInput("500")
        composeRule.onNodeWithText(str(R.string.action_save)).performClick()

        composeRule.onAllNodesWithText(str(R.string.budget_total), useUnmergedTree = true)[0]
            .assertIsDisplayed()
    }

    @Test
    fun reopenAddSheet_startsEmpty() {
        composeRule.onNodeWithTag("home_add_fab").performClick()
        composeRule.onNodeWithTag("amount_field").performTextInput("42")
        // Dismiss the sheet without saving.
        dismissEditorSheet()

        composeRule.onNodeWithTag("home_add_fab").performClick()
        // The editor must not leak the previous session's state.
        // (assertTextEquals would compare merged label text; read the
        // editable content directly instead.)
        val field = composeRule.onNodeWithTag("amount_field")
            .fetchSemanticsNode()
        assertEquals("", field.config[SemanticsProperties.EditableText].text)
        dismissEditorSheet()
    }

    /**
     * Closes the editor sheet. The first BACK only hides the keyboard while
     * a field is focused, so press again if the sheet is still composed.
     */
    private fun dismissEditorSheet() {
        Espresso.pressBack()
        composeRule.waitForIdle()
        if (composeRule.onAllNodesWithTag("amount_field")
                .fetchSemanticsNodes().isNotEmpty()
        ) {
            Espresso.pressBack()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun deleteTransaction_fromEditor_withConfirm() {
        // Add a transaction first (groceries category, unique to this test)
        // so there is something to delete.
        composeRule.onNodeWithTag("home_add_fab").performClick()
        composeRule.onNodeWithTag("amount_field").performTextInput("7.77")
        composeRule.onNodeWithText(str(R.string.cat_groceries)).performClick()
        composeRule.onNodeWithTag("save_button").performScrollTo()
        composeRule.onNodeWithTag("save_button").performClick()
        composeRule.waitForIdle()

        // Open it from the home list (touch input hits the clickable row).
        composeRule.onNodeWithText(str(R.string.cat_groceries), useUnmergedTree = true)
            .performTouchInput { click() }

        // The editor loads its transaction asynchronously; wait for edit mode
        // before pressing delete (a fixed idle check can race the DB flow).
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(str(R.string.action_delete))
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Editor opens in edit mode; press delete.
        composeRule.onNodeWithText(str(R.string.action_delete)).performClick()
        composeRule.onNodeWithText(str(R.string.delete_transaction_title)).assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(str(R.string.transaction_deleted))
                .fetchSemanticsNodes().isNotEmpty()
        }
        // Row is gone from the home list.
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(str(R.string.cat_groceries), useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        }
    }
}