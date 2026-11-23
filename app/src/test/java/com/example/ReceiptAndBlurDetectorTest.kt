package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.quality.ReceiptAndBlurDetector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ReceiptAndBlurDetectorTest {

    @Test
    fun syntheticWhiteReceiptWithDarkTextLinesIsFlaggedAsReceipt() {
        val bmp = Bitmap.createBitmap(160, 240, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)

        // Draw crisp black horizontal segmented text bands across rows
        for (rowIdx in 0 until 12) {
            val yStart = 20 + rowIdx * 16
            for (y in yStart until (yStart + 6)) {
                for (segment in 0 until 6) {
                    val xStart = 12 + segment * 22
                    for (x in xStart until (xStart + 10)) {
                        bmp.setPixel(x, y, Color.rgb(20, 20, 20))
                    }
                }
            }
        }

        val res = ReceiptAndBlurDetector.analyzeBitmap(bmp, "IMG_20261123_receipt.jpg")
        bmp.recycle()

        assertTrue("Expected synthetic receipt bitmap to be flagged, got $res", res.isReceiptOrDoc)
        assertTrue("Expected high confidence, got ${res.confidence}", res.confidence >= 55)
    }

    @Test
    fun colorfulSmoothLandscapePhotoIsNotFlaggedAsReceipt() {
        val bmp = Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888)
        for (y in 0 until 120) {
            for (x in 0 until 200) {
                val px = if (y < 60) {
                    // Saturated blue sky gradient
                    Color.rgb(40 + x / 4, 140, 245)
                } else {
                    // Saturated green meadow
                    Color.rgb(40, 160 + (y - 60), 50)
                }
                bmp.setPixel(x, y, px)
            }
        }

        val res = ReceiptAndBlurDetector.analyzeBitmap(bmp, "DSC_0412.jpg")
        bmp.recycle()

        assertFalse("Expected colorful landscape photo not to be flagged as receipt, got $res", res.isReceiptOrDoc)
    }
}
