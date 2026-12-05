package cc.identified.sdk.ui

import android.provider.Settings
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cc.identified.sdk.R
import kotlinx.coroutines.delay

private enum class SelfieGuidePose(val drawing: Int, val caption: String) {
    STRAIGHT(R.drawable.identified_face_guide_center, "selfie.guide.center"),
    LEFT(R.drawable.identified_face_guide_left, "selfie.guide.left"),
    RIGHT(R.drawable.identified_face_guide_right, "selfie.guide.right"),
}

@Composable
internal fun SelfiePoseGuide() {
    val context = LocalContext.current
    val c = LocalCopy.current
    val summary = c.text("selfie.guide.a11y")
    val animate = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val illustration = Modifier.clearAndSetSemantics {
            contentDescription = summary
            role = Role.Image
        }
        if (animate) {
            var playback by remember { mutableIntStateOf(0) }
            var pose by remember { mutableStateOf(SelfieGuidePose.STRAIGHT) }
            LaunchedEffect(playback) {
                pose = SelfieGuidePose.STRAIGHT
                delay(1_100)
                pose = SelfieGuidePose.LEFT
                delay(950)
                pose = SelfieGuidePose.STRAIGHT
                delay(850)
                pose = SelfieGuidePose.RIGHT
                delay(950)
                pose = SelfieGuidePose.STRAIGHT
            }
            Crossfade(
                targetState = pose,
                modifier = illustration.fillMaxWidth(),
                animationSpec = tween(200),
                label = "Selfie pose",
            ) { shown ->
                PoseIllustration(shown, 124, Modifier.fillMaxWidth())
            }
            TextButton(onClick = { playback++ }) { Text(c.text("selfie.guide.replay")) }
        } else {
            Row(
                illustration.widthIn(max = 336.dp).fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SelfieGuidePose.entries.forEach { pose -> PoseIllustration(pose, 72, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun PoseIllustration(pose: SelfieGuidePose, diameter: Int, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(diameter.dp).background(heroWash(), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(pose.drawing),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(.85f),
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
            )
        }
        Text(
            LocalCopy.current.text(pose.caption),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
