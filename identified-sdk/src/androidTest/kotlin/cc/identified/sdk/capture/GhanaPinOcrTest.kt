package cc.identified.sdk.capture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GhanaPinOcrTest {
    @Test fun bundledRecognizerReadsOnlyTheSyntheticNumberInsideTheGuide() {
        val frame = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        val wordmark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 66f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        Canvas(frame).apply {
            drawColor(Color.WHITE)
            drawText("GHA1234567891", 100f, 110f, wordmark)
            drawText("Personal ID Number", 100f, 360f, wordmark)
            drawText("GHA1234567890", 100f, 465f, wordmark)
        }

        val crop = try {
            cropGhanaPinGuide(frame)
        } finally {
            frame.recycle()
        }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val text = Tasks.await(recognizer.process(InputImage.fromBitmap(crop, 0)), 20, TimeUnit.SECONDS)
            assertEquals("GHA-123456789-0", GhanaPinText.extract(text.text))
        } finally {
            recognizer.close()
            crop.recycle()
        }
    }
}
