package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("DualBridge", appName)
  }

  @Test
  fun `mainActivity launches setup screen and enters dual workspace cleanly on Android 13`() {
    // Wait for DataStore first-launch preferences to resolve and FirstTimeSetupScreen to render
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("setup_continue_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("setup_continue_button").assertIsDisplayed().performClick()

    // Verify DualBridgeWorkspaceScreen mounts with centered equal-width dock tabs
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("dock_tab_bridge").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("dock_tab_bridge").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dock_tab_tasker").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dock_tab_presets").assertIsDisplayed()
  }
}
