package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-420dpi")
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun appName_andPackageId_matchMousomiAiConfiguration() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("MOUSOMI AI", context.getString(R.string.app_name))
    assertTrue(context.packageName.startsWith("com.aistudio.mousomiai"))
  }

  @Test
  fun homeScreen_displaysFlagshipMinimalistUiWithBalancedBoundsAndNoProhibitedClutter() {
    composeTestRule.waitForIdle()

    val rootBounds = composeTestRule.onRoot().getUnclippedBoundsInRoot()

    composeTestRule.onNodeWithTag("animated_edge_ring").assertIsDisplayed()

    val menuBounds = composeTestRule.onNodeWithTag("menu_button").assertIsDisplayed().getUnclippedBoundsInRoot()
    val modelBounds = composeTestRule.onNodeWithTag("model_selector_button").assertIsDisplayed().getUnclippedBoundsInRoot()
    val settingsBounds = composeTestRule.onNodeWithTag("settings_button").assertIsDisplayed().getUnclippedBoundsInRoot()

    assertTrue("Menu should be left of model selector", menuBounds.right <= modelBounds.left)
    assertTrue("Settings should be right of model selector", modelBounds.right <= settingsBounds.left)
    val rootCenterX = (rootBounds.left + rootBounds.right) / 2f
    val modelCenterX = (modelBounds.left + modelBounds.right) / 2f
    assertTrue(
      "Model selector pill should be centered within 4dp (diff=${abs(rootCenterX.value - modelCenterX.value)})",
      abs(rootCenterX.value - modelCenterX.value) <= 4f,
    )

    val logoBounds = composeTestRule.onNodeWithTag("hero_sparkle_logo").assertIsDisplayed().getUnclippedBoundsInRoot()
    val greetingBounds =
      composeTestRule.onNodeWithTag("hero_greeting")
        .assertIsDisplayed()
        .assertTextEquals("Hello, Anup!")
        .getUnclippedBoundsInRoot()
    val subtitleBounds =
      composeTestRule.onNodeWithTag("hero_subtitle")
        .assertIsDisplayed()
        .assertTextEquals("How can I help you today?")
        .getUnclippedBoundsInRoot()
    val underlineBounds = composeTestRule.onNodeWithTag("hero_underline").assertIsDisplayed().getUnclippedBoundsInRoot()

    assertTrue("Logo below header", modelBounds.bottom <= logoBounds.top)
    assertTrue("Greeting below logo", logoBounds.bottom <= greetingBounds.top)
    assertTrue("Subtitle below greeting", greetingBounds.bottom <= subtitleBounds.top)
    assertTrue("Underline below subtitle", subtitleBounds.bottom <= underlineBounds.top)

    val card1 = composeTestRule.onNodeWithTag("feature_card_create_image").assertIsDisplayed().getUnclippedBoundsInRoot()
    val card2 = composeTestRule.onNodeWithTag("feature_card_deep_research").assertIsDisplayed().getUnclippedBoundsInRoot()
    val card3 = composeTestRule.onNodeWithTag("feature_card_learning_mode").assertIsDisplayed().getUnclippedBoundsInRoot()
    val card4 = composeTestRule.onNodeWithTag("feature_card_write_code").assertIsDisplayed().getUnclippedBoundsInRoot()

    assertTrue("Feature grid below underline", underlineBounds.bottom <= card1.top)
    assertTrue("Row 1 side-by-side", card1.right < card2.left)
    assertTrue("Row 2 side-by-side", card3.right < card4.left)
    assertTrue("Row 2 below Row 1", card1.bottom < card3.top)
    assertTrue("Cards compact (<= 76dp)", (card1.bottom - card1.top) <= 76.dp)

    val searchPillBounds = composeTestRule.onNodeWithTag("quick_ai_search_pill").assertIsDisplayed().getUnclippedBoundsInRoot()
    val lensPillBounds = composeTestRule.onNodeWithTag("quick_visual_lens_pill").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue("Quick mode pills below feature cards", card3.bottom < searchPillBounds.top)
    assertTrue("Quick pills side-by-side", searchPillBounds.right < lensPillBounds.left)

    // Prohibited clutter must not exist
    composeTestRule.onNodeWithText("Quick Tools").assertDoesNotExist()
    composeTestRule.onNodeWithText("Upgrade").assertDoesNotExist()
    composeTestRule.onNodeWithTag("nav_home").assertDoesNotExist()
    composeTestRule.onNodeWithTag("nav_history").assertDoesNotExist()
    composeTestRule.onNodeWithTag("nav_tasks").assertDoesNotExist()
    composeTestRule.onNodeWithTag("nav_profile").assertDoesNotExist()
    composeTestRule.onNodeWithText("Source: Google Search (Preview)").assertDoesNotExist()

    // Floating Input Bar ("Ask Mousomi") & proportioned Live Orb
    composeTestRule.onNodeWithText("Ask Mousomi").assertIsDisplayed()
    val attachBounds = composeTestRule.onNodeWithTag("attachment_button").assertIsDisplayed().getUnclippedBoundsInRoot()
    val inputBounds = composeTestRule.onNodeWithTag("ask_gemini_input").assertIsDisplayed().getUnclippedBoundsInRoot()
    val micBounds = composeTestRule.onNodeWithTag("mic_button").assertIsDisplayed().getUnclippedBoundsInRoot()
    val orbBounds = composeTestRule.onNodeWithTag("live_orb_button").assertIsDisplayed().getUnclippedBoundsInRoot()

    assertTrue("Quick pills above input area", searchPillBounds.bottom <= attachBounds.top)
    assertTrue(
      "Attachment -> Input -> Mic -> Live Orb ordered left-to-right",
      attachBounds.right <= inputBounds.left &&
        inputBounds.right <= micBounds.left &&
        micBounds.right < orbBounds.left,
    )
    assertTrue("Input bar fits inside root bounds", orbBounds.bottom <= rootBounds.bottom)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w360dp-h740dp-320dpi")
  fun compactViewport_displaysAllHomeElementsWithoutOverlapOrClipping() {
    composeTestRule.waitForIdle()

    val card4 = composeTestRule.onNodeWithTag("feature_card_write_code").assertIsDisplayed().getUnclippedBoundsInRoot()
    val lensPill = composeTestRule.onNodeWithTag("quick_visual_lens_pill").assertIsDisplayed().getUnclippedBoundsInRoot()
    val orbBounds = composeTestRule.onNodeWithTag("live_orb_button").assertIsDisplayed().getUnclippedBoundsInRoot()
    val rootBounds = composeTestRule.onRoot().getUnclippedBoundsInRoot()

    assertTrue("Feature cards above quick pills on compact viewport", card4.bottom <= lensPill.top)
    assertTrue("Quick pills above orb/input on compact viewport", lensPill.bottom <= orbBounds.top)
    assertTrue("Orb fits inside compact screen height", orbBounds.bottom <= rootBounds.bottom)
  }

  @Test
  fun homeToSearchAndLens_navigatesCleanlyAndDisplaysAllCoreControls() {
    composeTestRule.waitForIdle()

    // Open AI Web Search from Home quick pill
    composeTestRule.onNodeWithTag("quick_ai_search_pill").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("search_research_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("search_tab_ai_mode").assertIsDisplayed()
    composeTestRule.onNodeWithTag("search_tab_web").assertIsDisplayed()
    composeTestRule.onNodeWithTag("search_tab_images").assertIsDisplayed()
    composeTestRule.onNodeWithTag("search_tab_videos").assertIsDisplayed()
    composeTestRule.onNodeWithTag("search_tab_apps").assertIsDisplayed()
    composeTestRule.onNodeWithTag("search_query_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("search_empty_card").assertIsDisplayed()

    // Open Visual Lens directly from Search screen Lens icon
    composeTestRule.onNodeWithTag("search_lens_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("lens_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("lens_top_gallery_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("lens_close_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("search_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("hero_greeting").assertIsDisplayed()
  }

  @Test
  fun homeToLiveAssistant_displaysAllControlsAndClosesCleanly() {
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("live_orb_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("live_assistant_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("animated_edge_ring").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_top_screen_share").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_session_status").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_speaker_toggle").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_state_listening").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_state_thinking").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_state_speaking").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_state_muted").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_state_disconnected").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_central_orb").assertIsDisplayed()
    composeTestRule.onNodeWithTag("share_screen_with_live_prompt").assertIsDisplayed()

    composeTestRule.onNodeWithTag("live_bottom_close").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("hero_greeting").assertIsDisplayed()
  }

  @Test
  fun settingsScreen_allowsApiKeyEntryAndNavigatesPermissionsAndServices() {
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()

    // Groq API key input & save
    composeTestRule.onNodeWithTag("settings_groq_key_input").performScrollTo().performTextInput("gsk_test_1234567890")
    composeTestRule.onNodeWithTag("settings_save_groq_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_grounding_switch").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("settings_permission_dashboard").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("permission_manager_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("permission_back_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_service_management").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("service_management_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("service_back_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("hero_greeting").assertIsDisplayed()
  }

  @Test
  fun modelSelector_switchesBetweenGeminiAndGroqModels() {
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("model_selector_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("model_option_groq_llama_70b").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Groq Llama 3.3 70B").assertIsDisplayed()

    composeTestRule.onNodeWithTag("model_selector_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("model_option_gemini_pro").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Gemini Pro").assertIsDisplayed()
  }
}
