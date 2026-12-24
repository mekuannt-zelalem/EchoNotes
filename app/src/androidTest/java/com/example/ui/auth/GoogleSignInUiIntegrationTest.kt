package com.example.ui.auth

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.MainActivity
import com.google.firebase.auth.FirebaseAuth
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Launches the real EchoNotes activity on a device, opens the Cloud Sync account
 * dialog and drives the "Continue with Google" button through Credential Manager.
 *
 * The test never selects a Google account: if the system account picker opens it
 * presses Back to cancel, and if the device/project is misconfigured the
 * Credential Manager error is reported straight back into the dialog. Either way
 * the dialog must surface an actionable error message instead of hanging.
 */
@RunWith(AndroidJUnit4::class)
class GoogleSignInUiIntegrationTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun continueWithGoogleShowsActionableErrorWhenCancelledOrMisconfigured() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // Ensure the dialog shows the signed-out Google sign-in flow.
        instrumentation.runOnMainSync {
            FirebaseAuth.getInstance().signOut()
        }

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForTag("auth_account_button", timeoutMillis = 30_000)
            composeRule.onNodeWithTag("auth_account_button").performClick()
            waitForTag("google_signin_button", timeoutMillis = 10_000)
            composeRule.onNodeWithTag("google_signin_button")
                .assertIsEnabled()
                .performClick()

            val startedAt = SystemClock.uptimeMillis()
            var backPressed = false
            val deadline = startedAt + 45_000
            while (SystemClock.uptimeMillis() < deadline) {
                val errorVisible = try {
                    composeRule.waitForIdle()
                    composeRule.onAllNodesWithTag("auth_error_message")
                        .fetchSemanticsNodes()
                        .isNotEmpty()
                } catch (_: IllegalStateException) {
                    // Another activity (the system Credential Manager picker) is in front,
                    // so EchoNotes' Compose hierarchy is temporarily unavailable.
                    false
                }
                if (errorVisible) break

                // Only press Back once another activity (the system Google account picker
                // or Play Services UI) is actually covering EchoNotes. Pressing it earlier
                // would dismiss our own AlertDialog instead of cancelling the picker.
                if (!backPressed &&
                    SystemClock.uptimeMillis() - startedAt >= 3_000 &&
                    scenario.state != Lifecycle.State.RESUMED
                ) {
                    instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                    backPressed = true
                }
                Thread.sleep(200)
            }

            waitForTag("auth_error_message", timeoutMillis = 15_000)
            composeRule.onNodeWithTag("auth_error_message").assertIsDisplayed()
            val text = composeRule.onNodeWithTag("auth_error_message")
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString(" ") { it.text }
            assertTrue("Expected a non-empty Google Sign-In error", text.isNotBlank())
            println("Google Sign-In error shown on device: $text")
        }
    }

    /**
     * Waits for a test tag to appear. Before the Activity's first Compose frame,
     * [fetchSemanticsNodes] throws "No compose hierarchies found"; treat that as not ready yet.
     */
    private fun waitForTag(tag: String, timeoutMillis: Long) {
        composeRule.waitUntil(timeoutMillis = timeoutMillis) {
            try {
                composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
            } catch (_: IllegalStateException) {
                false
            }
        }
    }
}
