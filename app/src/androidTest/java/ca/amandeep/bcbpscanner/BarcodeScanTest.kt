package ca.amandeep.bcbpscanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.google.mlkit.md.camera.FrameMetadata
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BarcodeScanTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val pass = "M1MORGAN/ALEX MR      EZZDEMO SFOCDGAF 00083344Y018A0042 100"
    private val formats = listOf(BarcodeFormat.QR_CODE, BarcodeFormat.AZTEC, BarcodeFormat.DATA_MATRIX, BarcodeFormat.PDF_417)
    private val negatives = setOf("blank", "noise", "invalid", "crop")

    // "pixel" is pixel-aligned. "tiny" deliberately tests fractional placement and antialiasing.
    private val cases =
        listOf(
            "center",
            "tl",
            "tr",
            "bl",
            "br",
            "top",
            "left",
            "right",
            "bottom",
            "tiny",
            "rotate",
            "tilt",
            "inverse",
            "faint",
            "mixed",
            "jpeg",
            "noise",
            "blank",
            "regular",
            "edge",
            "vertical",
            "upside",
            "oblique",
            "smallTilt",
            "offcenter",
            "reverse",
            "invalid",
            "pixel",
            "clear",
            "angle",
            "crop",
            "two",
        )

    private fun render(format: BarcodeFormat, name: String, camera: Boolean): Bitmap {
        val (w, h) = when {
            camera -> 1280 to 720
            name == "tall" -> 1080 to 8400
            name == "wide" -> 2400 to 1080
            name == "huge" -> 3600 to 3600
            else -> 1080 to 2400
        }
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paper = if (name == "inverse" || name == "reverse") {
            Color.BLACK
        } else if (name == "alpha") {
            Color.TRANSPARENT
        } else {
            Color.WHITE
        }
        val ink = Paint().apply {
            color = when (name) {
                "inverse", "reverse" -> Color.WHITE
                "faint" -> Color.LTGRAY
                else -> Color.BLACK
            }
            textSize = 28f
        }
        canvas.drawColor(paper)
        if (name == "blank") return bitmap
        for (i in 40 until h step 130) canvas.drawText("BOARDING PASS     18A       AF 083        SFO     CDG", 12f, i.toFloat(), ink)

        fun draw(text: String, type: BarcodeFormat, scale: Int, x: Float, y: Float, angle: Float) {
            val bits = MultiFormatWriter().encode(text, type, 1, 1, mapOf(EncodeHintType.MARGIN to 0))
            val width = bits.width * scale
            val height = bits.height * scale
            val vertical = angle == 90f
            val pad = when (angle) {
                12f, 36f -> 110
                else -> if (name == "edge") 0 else 8
            }
            val dx = (if (vertical) height else width) / 2 + pad
            val dy = (if (vertical) width else height) / 2 + pad
            canvas.save()
            canvas.translate((dx + x * (w - 2 * dx)).toInt().toFloat(), (dy + y * (h - 2 * dy)).toInt().toFloat())
            if (name == "crop") canvas.translate(w / 2f + width / 3f, 0f)
            canvas.rotate(angle)
            if (name == "pixel") {
                canvas.translate(
                    -(width / 2).toFloat(),
                    -(height / 2).toFloat(),
                )
            } else {
                canvas.translate(-width / 2f, -height / 2f)
            }
            canvas.drawRect(
                -24f,
                -24f,
                width + 24f,
                height + 24f,
                Paint().apply {
                    color = paper
                    blendMode = android.graphics.BlendMode.SRC
                },
            )
            for (r in 0 until bits.height) {
                for (c in 0 until bits.width) {
                    if (bits[c, r]) {
                        canvas.drawRect(c * scale.toFloat(), r * scale.toFloat(), (c + 1) * scale.toFloat(), (r + 1) * scale.toFloat(), ink)
                    }
                }
            }
            canvas.restore()
        }
        if (name == "mixed" || name == "noise") draw("https://example.org", BarcodeFormat.QR_CODE, 9, 0.25f, 0.25f, 0f)
        if (name == "two") draw(pass.replace("MORGAN", "TAYLOR"), BarcodeFormat.QR_CODE, 4, .2f, .2f, 0f)
        if (name != "noise") {
            val x = when (name) {
                "tl", "bl", "left" -> 0f
                "tr", "br", "right", "mixed", "tall", "edge" -> 1f
                "offcenter" -> .72f
                else -> .5f
            }
            val y = when (name) {
                "tl", "tr", "top" -> 0f
                "bl", "br", "bottom", "mixed", "tall", "edge" -> 1f
                "offcenter" -> .27f
                else -> .5f
            }
            val scale = when (name) {
                "center" -> if (format == BarcodeFormat.PDF_417) 4 else 9
                "tiny", "pixel" -> 1
                "clear", "angle", "photo", "exif", "huge" -> if (format == BarcodeFormat.PDF_417) 3 else 6
                "offcenter", "reverse", "regular", "vertical", "upside", "edge" -> if (format == BarcodeFormat.PDF_417) 3 else 5
                "tilt", "jpeg", "oblique" -> 3
                else -> 2
            }
            val angle = when (name) {
                "rotate", "vertical" -> 90f
                "angle" -> 8f
                "tilt", "smallTilt" -> 12f
                "oblique" -> 36f
                "upside" -> 180f
                else -> 0f
            }
            draw(if (name == "invalid") "M1NOT_A_PASS" else pass, format, scale, x, y, angle)
        }
        return bitmap
    }

    @Test
    fun scanMatrix() {
        val cameraDecoder = BoardingPassDecoder()
        val fileDecoder = BoardingPassDecoder(tryDownscale = true)
        val misses = mutableListOf<String>()
        val file = File.createTempFile("barcode", ".img", context.cacheDir)
        try {
            for (camera in listOf(true, false)) {
                val inputs = if (camera) cases - "jpeg" else cases + listOf("tall", "alpha", "photo", "exif", "wide", "huge")
                for (format in formats) {
                    for (name in inputs) {
                        val bitmap = render(format, name, camera)
                        val w = bitmap.width
                        val h = bitmap.height
                        val bytes = if (camera) {
                            val pixels = IntArray(w * h)
                            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                            ByteArray(w * h * 3 / 2) { if (it < pixels.size) pixels[it].toByte() else 128.toByte() }
                        } else {
                            val jpeg = name in listOf("jpeg", "photo", "exif")
                            val encoding = if (jpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
                            file.outputStream().use { check(bitmap.compress(encoding, 60, it)) }
                            if (name == "exif") {
                                ExifInterface(file).apply {
                                    setAttribute(ExifInterface.TAG_ORIENTATION, "6")
                                    saveAttributes()
                                }
                            }
                            null
                        }
                        bitmap.recycle()
                        val start = SystemClock.elapsedRealtime()
                        val code = runBlocking {
                            if (bytes != null) {
                                cameraDecoder.scanFrame(bytes, FrameMetadata(w, h, 90)).firstOrNull()
                            } else {
                                fileDecoder.scanFile(context, Uri.fromFile(file))
                            }
                        }
                        val ms = SystemClock.elapsedRealtime() - start
                        val label = "${if (camera) "camera" else "file"} $format $name"
                        Log.i("ScanMatrix", "$label ${code != null} $ms")
                        if (name in negatives) {
                            assertEquals(label, null, code)
                        } else if (code != null) {
                            if (name == "two") {
                                assertTrue(code.passengerName in listOf("MORGAN/ALEX MR", "TAYLOR/ALEX MR"))
                            } else {
                                assertEquals(label, "MORGAN/ALEX MR", code.passengerName)
                                assertEquals(label, pass, code.barcodeText)
                            }
                        } else {
                            // Degraded inputs are measured, but not all have enough signal to recover.
                            misses.add(label)
                        }
                    }
                }
            }
            val stress = setOf("tiny", "oblique", "tilt", "smallTilt", "pixel", "reverse", "jpeg")
            val unexpected = misses.filterNot { it.substringAfterLast(' ') in stress }
            assertTrue("Missed $unexpected", unexpected.isEmpty())
            // Even at one pixel per module a crisp screenshot should decode.
            assertTrue(misses.toString(), misses.none { it.startsWith("file ") && it.endsWith(" pixel") })
        } finally {
            file.delete()
            cameraDecoder.close()
            fileDecoder.close()
        }
    }
}
