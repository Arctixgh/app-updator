package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `app name matches RelayHub and navigation tabs switch screens`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("RelayHub", context.getString(R.string.app_name))

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("update_status_card").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_releases").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("releases_refresh_button").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_diagnostics").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("clear_cache_button").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("github_owner_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("save_repo_button").assertIsDisplayed()
  }
}
