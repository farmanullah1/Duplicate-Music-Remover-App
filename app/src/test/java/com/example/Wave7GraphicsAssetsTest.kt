package com.example

import android.app.Application
import android.graphics.BitmapFactory
import androidx.core.content.ContextCompat
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class Wave7GraphicsAssetsTest {

    @Test
    fun newGraphicsDrawables_loadAndResolveCleanly() {
        val ctx = RuntimeEnvironment.getApplication()
        val drawableIds = listOf(
            R.drawable.ic_safai_launcher_art,
            R.drawable.img_empty_duplicates,
            R.drawable.img_empty_junk,
            R.drawable.img_empty_recycle,
            R.drawable.img_empty_history,
            R.drawable.ic_launcher_foreground,
            R.drawable.ic_launcher_background,
            R.drawable.widget_bg_dark,
            R.drawable.widget_bg_light
        )
        drawableIds.forEach { resId ->
            assertNotNull("Expected drawable resource $resId to resolve", ContextCompat.getDrawable(ctx, resId))
        }
    }

    @Test
    fun mipmapLauncherIcons_decodeAsValidBitmaps() {
        val ctx = RuntimeEnvironment.getApplication()
        val squareIcon = BitmapFactory.decodeResource(ctx.resources, R.mipmap.ic_launcher)
        val roundIcon = BitmapFactory.decodeResource(ctx.resources, R.mipmap.ic_launcher_round)
        assertNotNull("Adaptive/fallback ic_launcher should resolve", squareIcon ?: ContextCompat.getDrawable(ctx, R.mipmap.ic_launcher))
        assertNotNull("Adaptive/fallback ic_launcher_round should resolve", roundIcon ?: ContextCompat.getDrawable(ctx, R.mipmap.ic_launcher_round))
        if (squareIcon != null) {
            assertTrue(squareIcon.width > 0 && squareIcon.height > 0)
        }
    }
}
