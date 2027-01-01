package cc.identified.sdk.ui

import android.content.pm.PackageManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import cc.identified.sdk.R
import cc.identified.sdk.capture.GhanaPinCamera
import cc.identified.sdk.capture.GhanaPinScanButton
import cc.identified.sdk.core.IDDetailsInput

@Composable
internal fun GhanaPinField(label: String, number: String, scanEnabled: Boolean, onNumberChange: (String) -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val canScan = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA) }
    var cameraOpen by remember { mutableStateOf(false) }
    var filled by remember { mutableStateOf(false) }
    Field(
        label,
        number,
        "identified-id-number",
        onChange = {
            cameraOpen = false
            filled = false
            onNumberChange(it)
        },
        format = IDDetailsInput::formatGhanaCardPin,
        trailing = if (canScan) ({
            GhanaPinScanButton(enabled = scanEnabled) {
                focus.clearFocus()
                filled = false
                cameraOpen = !cameraOpen
            }
        }) else null,
    )
    Support(stringResource(R.string.identified_id_hint_ghana))
    if (cameraOpen && scanEnabled) {
        GhanaPinCamera(
            onClose = { cameraOpen = false },
            onPin = { pin ->
                if (cameraOpen) {
                    cameraOpen = false
                    onNumberChange(pin)
                    filled = true
                }
            },
        )
    }
    if (filled) {
        Text(
            stringResource(R.string.identified_pin_camera_filled),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
