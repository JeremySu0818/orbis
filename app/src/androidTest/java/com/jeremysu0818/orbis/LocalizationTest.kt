package com.jeremysu0818.orbis

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jeremysu0818.orbis.MainActivity
import com.jeremysu0818.orbis.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * In-app language switching and theme switching verified on-device.
 *
 * The language test switches to Traditional Chinese, asserts the recreated
 * UI renders zh-TW strings, then restores the system language so other
 * tests keep running in the device default locale.
 */
@RunWith(AndroidJUnit4::class)
class LocalizationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    private fun str(resId: Int, vararg args: Any): String = ctx.getString(resId, *args)

    private fun openSettings() {
        composeRule.onNodeWithText(str(R.string.nav_settings)).performClick()
        // The settings title shares its text with the nav label.
        composeRule.onAllNodesWithText(str(R.string.settings_title))[0]
            .assertIsDisplayed()
    }

    /** Waits until at least one node with [text] exists (recreate-safe). */
    private fun waitUntilText(text: String) {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun switchLanguageToZhTW_andRestore() {
        openSettings()

        // Language row; summary shows the current language label
        // ("system" by default).
        composeRule.onNodeWithText(str(R.string.language_system), useUnmergedTree = true)
            .performTouchInput { click() }

        // Language dialog: pick 繁體中文.
        composeRule.onNodeWithText("繁體中文", useUnmergedTree = true)
            .performTouchInput { click() }

        // The activity recreates; the nav bar now renders zh-TW.
        waitUntilText("首頁")
        for (label in listOf("首頁", "統計", "預算", "設定")) {
            composeRule.onAllNodesWithText(label)[0].assertIsDisplayed()
        }

        // Restore the system language (settings now render in zh-TW).
        // The row summary ("繁體中文") is unique; the section label and row
        // title both read "語言".
        composeRule.onNodeWithText("繁體中文", useUnmergedTree = true)
            .performTouchInput { click() }
        composeRule.onNodeWithText("系統語言", useUnmergedTree = true)
            .performTouchInput { click() }

        waitUntilText(str(R.string.nav_home))
        composeRule.onNodeWithText(str(R.string.nav_home)).assertIsDisplayed()
    }

    @Test
    fun switchThemeToDark_stillRenders() {
        openSettings()

        // Theme row; summary shows the current theme label.
        composeRule.onNodeWithText(str(R.string.theme_system), useUnmergedTree = true)
            .performTouchInput { click() }

        // Theme dialog: pick Dark.
        composeRule.onNodeWithText(str(R.string.theme_dark), useUnmergedTree = true)
            .performTouchInput { click() }

        // Dialog closes and the app remains fully rendered (dark colors).
        composeRule.onNodeWithText(str(R.string.nav_home)).assertIsDisplayed()
        composeRule.onAllNodesWithText(str(R.string.nav_settings))[0]
            .assertIsDisplayed()
    }
}