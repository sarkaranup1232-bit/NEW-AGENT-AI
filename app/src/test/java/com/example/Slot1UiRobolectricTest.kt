package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AiModelOption
import com.example.data.repository.AssistantRepository
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-420dpi")
class Slot1UiRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun compactAssistantOverlaySheet_launchesAndDisplaysShareScreenPillAndControls() {
    composeTestRule.waitForIdle()

    // Open + Quick Tools sheet -> Compact UI
    composeTestRule.onNodeWithTag("attachment_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Compact UI").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("compact_assistant_overlay").assertIsDisplayed()
    composeTestRule.onNodeWithTag("compact_share_screen_pill").assertIsDisplayed()
    composeTestRule.onNodeWithText("Share screen with Mousomi Live").assertIsDisplayed()
    composeTestRule.onNodeWithTag("compact_prompt_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("compact_expand_toggle_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Full App").assertIsDisplayed()
    composeTestRule.onNodeWithTag("compact_global_stop_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("compact_close_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("hero_greeting").assertIsDisplayed()

    // Also verify launching Compact Overlay from the navigation drawer
    composeTestRule.onNodeWithTag("menu_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("drawer_compact_overlay").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("compact_assistant_overlay").assertIsDisplayed()
    composeTestRule.onNodeWithTag("compact_close_button").performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun settingsScreen_displaysVerifiedModelsQuotaMemoryStopAllAndBatteryOptimization() {
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("settings_verify_models_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_quota_dashboard").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_memory_switch").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_agent_automation_switch").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_global_stop_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_default_assistant").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_battery_optimization").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("settings_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("hero_greeting").assertIsDisplayed()
  }

  @Test
  fun homeScreen_displaysRecentConversationsSectionWhenThreadsExist() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val repo = AssistantRepository.getInstance(app)
    val convId = runBlocking {
      repo.createConversation(title = "Bengali Science Summary", model = AiModelOption.GEMINI_FLASH)
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("home_recent_conversations_section").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("home_recent_conversations_section").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_recent_chat_$convId").performScrollTo().assertIsDisplayed()

    runBlocking { repo.deleteConversation(convId) }
    composeTestRule.waitForIdle()
  }
}
