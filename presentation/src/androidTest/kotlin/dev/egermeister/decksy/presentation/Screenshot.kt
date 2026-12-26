package dev.egermeister.decksy.presentation

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

internal fun ComposeTestRule.screenshot(name: String, settle: Boolean = true) {
    if (settle) mainClock.advanceTimeBy(1_000)
    waitForIdle()
    // RenderThread ripples use wall time, independently of the Compose clock.
    android.os.SystemClock.sleep(600)
    val directory = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
    File(directory, name).outputStream().use { output ->
        onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, output)
    }
}
