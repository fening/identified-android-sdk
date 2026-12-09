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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import cc.identified.sdk.ui.GhanaPinField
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
}
