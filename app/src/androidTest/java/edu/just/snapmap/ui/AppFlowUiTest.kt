package edu.just.snapmap.ui

import android.Manifest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import edu.just.snapmap.MainActivity
import edu.just.snapmap.SnapmapApp
import edu.just.snapmap.testing.DemoAccount
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppFlowUiTest {
    private val container =
        (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SnapmapApp).container

    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(GrantPermissionRule.grant(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        .around(composeRule)

    @Before
    fun startAsGuest() {
        runBlocking { container.authRepository.signOut() }
        composeRule.waitForIdle()
    }

    private fun openLoginFromProfileButton() {
        composeRule.onNodeWithContentDescription("Profile").performClick()
        composeRule.waitUntilExactlyOneExists(hasText("Log in to add places and share photos."), TIMEOUT)
    }

    private fun clickButton(label: String) =
        composeRule.onAllNodesWithText(label).filterToOne(hasClickAction()).performClick()

    @Test
    fun guestOpeningProfileIsAskedToLogIn() {
        openLoginFromProfileButton()
        composeRule.onNodeWithText("Create account").assertExists()
    }

    @Test
    fun emptyLoginShowsFieldErrors() {
        openLoginFromProfileButton()
        clickButton("Log in")
        composeRule.onNodeWithText("Enter your email.").assertExists()
        composeRule.onNodeWithText("Enter your password.").assertExists()
    }

    @Test
    fun signUpFormValidatesAndLinksBackToLogin() {
        openLoginFromProfileButton()
        clickButton("Create account")
        composeRule.waitUntilExactlyOneExists(hasText("Join Snapmap to add places and share your photos."), TIMEOUT)
        composeRule.onNode(hasText("Email") and hasSetTextAction()).performTextInput("not-an-email")
        clickButton("Create account")
        composeRule.onNodeWithText("Enter a display name.").assertExists()
        composeRule.onNodeWithText("Enter a valid email, like name@example.com.").assertExists()
        clickButton("Log in")
        composeRule.waitUntilExactlyOneExists(hasText("Log in to add places and share photos."), TIMEOUT)
    }

    @Test
    fun memberLogsInSeesProfileAndLogsOut() {
        val (email, password) = DemoAccount.require()
        openLoginFromProfileButton()
        composeRule.onNode(hasText("Email") and hasSetTextAction()).performTextInput(email)
        composeRule.onNode(hasText("Password") and hasSetTextAction()).performTextInput(password)
        clickButton("Log in")

        composeRule.waitUntilExactlyOneExists(hasText("Your posts"), TIMEOUT)
        composeRule.onNodeWithText("Upload post").assertExists()

        composeRule.onNodeWithContentDescription("More options").performClick()
        clickButton("Log out")
        composeRule.waitUntilExactlyOneExists(hasText("Log out?"), TIMEOUT)
        clickButton("Log out")
        composeRule.waitUntilExactlyOneExists(hasText("Search places"), TIMEOUT)
    }

    private companion object {
        const val TIMEOUT = 15_000L
    }
}
