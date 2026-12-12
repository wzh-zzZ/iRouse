package app.irouse.android

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ArtworkTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun launcherAndSmallMarksHaveDistinctSilhouettes() {
        val launcher = context.getDrawable(context.applicationInfo.icon) as AdaptiveIconDrawable
        val badge = render(launcher, 144, "launcher")
        assertTrue(Color.alpha(badge.getPixel(72, 72)) == 255)
        if (Build.VERSION.SDK_INT >= 33) {
            val themed = render(checkNotNull(launcher.monochrome), 108, "themed")
            assertTrue(themed.coverage() in .05f.. .25f)
        }
        val notification = render(checkNotNull(context.getDrawable(R.drawable.ic_notice)), 24, "notice")
        assertTrue(notification.coverage() in .24f.. .65f)
        if (export) render(launcher, 1024, "launcher-large")
    }

    private val export get() = InstrumentationRegistry.getArguments().getString("exportIcons") == "true"

    private fun render(drawable: Drawable, side: Int, name: String): Bitmap {
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, side, side)
        drawable.draw(Canvas(bitmap))
        if (export) File(context.cacheDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return bitmap
    }

    private fun Bitmap.coverage(): Float {
        var ink = 0
        for (x in 0 until width) for (y in 0 until height) {
            if (Color.alpha(getPixel(x, y)) > 127) ink++
        }
        return ink.toFloat() / (width * height)
    }
}
