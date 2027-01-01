package cc.identified.sdk.capture

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import cc.identified.sdk.ui.GhanaPinField
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GhanaPinCameraTest {
    @get:Rule val cameraPermission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun livePreviewOffersManualReadAfterTheFlipCueAndClosesBackToManualEntry() {
        compose.setContent {
            var number by remember { mutableStateOf("") }
            Column(Modifier.padding(24.dp)) {
                GhanaPinField("Ghana Card PIN", number, scanEnabled = true) { number = it }
            }
        }

        compose.onNodeWithTag("identified-ghana-pin-scan").performClick()
        compose.onNodeWithText("Flip to the side with your GHA number.").assertIsDisplayed()
        compose.onNodeWithTag("identified-ghana-pin-read").assertDoesNotExist()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Opening camera…").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Camera unavailable. You can type the PIN.").assertDoesNotExist()
        compose.waitUntil(12_000) {
            compose.onAllNodesWithTag("identified-ghana-pin-read").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Flip to the side with your GHA number.").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close camera").performClick()
        compose.onNodeWithTag("identified-ghana-pin-camera").assertDoesNotExist()
        compose.onNodeWithTag("identified-id-number")
            .performTextInput("gha1234567890")
        compose.onNodeWithTag("identified-id-number").assertTextEquals("GHA-123456789-0")
    }

    /** A keyboard sends one key at a time, and the field adds "GHA-" and the dash in between. */
    @Test fun typingOneDigitAtATimeKeepsTheCursorAtTheEnd() {
        compose.setContent {
            var number by remember { mutableStateOf("") }
            GhanaPinField("Ghana Card PIN", number, scanEnabled = true) { number = it }
        }
        val field = compose.onNodeWithTag("identified-id-number")
        "7000000015".forEach { field.performTextInput(it.toString()) }
        field.assertTextEquals("GHA-700000001-5")
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun correctingADigitInTheMiddleKeepsTheCursorThere() {
        compose.setContent {
            var number by remember { mutableStateOf("GHA-700000001-5") }
            GhanaPinField("Ghana Card PIN", number, scanEnabled = true) { number = it }
        }
        val field = compose.onNodeWithTag("identified-id-number")
        field.performTextInputSelection(TextRange(5, 6))
        field.performTextInput("2")
        field.performTextInputSelection(TextRange(6, 8))
        field.performTextInput("3")
        field.performTextInput("4")
        field.assertTextEquals("GHA-723400001-5")
    }

    /** Fast keys can arrive before the field is drawn again; none of them may be dropped. */
    @OptIn(ExperimentalTestApi::class)
    @Test fun keysBetweenTwoFramesAllCount() {
        compose.setContent {
            var number by remember { mutableStateOf("GHA-70") }
            GhanaPinField("Ghana Card PIN", number, scanEnabled = true) { number = it }
        }
        val field = compose.onNodeWithTag("identified-id-number")
        field.performClick()
        field.performTextInputSelection(TextRange(6))
        field.performKeyInput {
            for (key in listOf(Key.Backspace, Key.Zero)) {
                keyDown(key)
                keyUp(key)
            }
        }
        field.assertTextEquals("GHA-70")
    }

    /** The scanner, or a new issuing country, sets the number from outside the field. */
    @Test fun aNumberSetFromOutsideShowsAndCanBeEdited() {
        var number by mutableStateOf("GHA-7")
        compose.setContent { GhanaPinField("Ghana Card PIN", number, scanEnabled = true) { number = it } }
        val field = compose.onNodeWithTag("identified-id-number")
        field.performTextInput("1")
        compose.runOnIdle { number = "GHA-70000000" }
        field.assertTextEquals("GHA-70000000")
        field.performTextInput("15")
        field.assertTextEquals("GHA-700000001-5")
        compose.runOnIdle { assertEquals("GHA-700000001-5", number); number = "" }
        field.assertTextEquals("")
    }
}
