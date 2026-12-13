package ca.amandeep.bcbpscanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.net.Uri
import com.google.mlkit.md.camera.FrameMetadata
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.ncredinburgh.iata.Parser
import com.ncredinburgh.iata.model.IataCode
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import zxingcpp.BarcodeReader
import zxingcpp.BarcodeReader.Format
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.experimental.inv
import kotlin.math.sqrt

/** One instance per scan stream. Call from a worker thread, with one frame in flight. */
internal class BoardingPassDecoder(private val tryDownscale: Boolean = false) : AutoCloseable {
    private val parser = Parser()
    private val scanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_QR_CODE, Barcode.FORMAT_PDF417, Barcode.FORMAT_AZTEC)
            .build(),
    )
    private val reader by lazy {
        BarcodeReader(
            BarcodeReader.Options(
                formats = setOf(Format.DATA_MATRIX, Format.QR_CODE, Format.PDF_417, Format.AZTEC),
                tryDownscale = tryDownscale,
                tryRotate = true,
                tryInvert = true,
                tryHarder = true,
                textMode = BarcodeReader.TextMode.PLAIN,
            ),
        )
    }
    private var padded = ByteArray(0)
    private var luminance: Bitmap? = null

    suspend fun scanFile(context: Context, uri: Uri): IataCode? {
        // Preserve small modules in tall screenshots. ImageDecoder applies EXIF orientation.
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.isMutableRequired = true
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            val width = info.size.width
            val height = info.size.height
            // Bound both allocation and the number of tiles for extreme panoramas.
            val scale = minOf(sqrt(MAX_PIXELS / (width.toDouble() * height)), MAX_SIDE.toDouble() / maxOf(width, height))
            if (scale < 1) decoder.setTargetSize((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
        }
        currentCoroutineContext().ensureActive()
        if (bitmap.width < 16 || bitmap.height < 16) return null
        // Transparent PNGs often contain only black ink. Composite onto white paper.
        if (bitmap.hasAlpha()) Canvas(bitmap).drawColor(Color.WHITE, PorterDuff.Mode.DST_OVER)
        read(bitmap).firstOrNull()?.let { return it }
        // ML Kit operates on a smaller overview after the full-resolution pass.
        val scale = minOf(1.0, 1920.0 / maxOf(bitmap.width, bitmap.height))
        val overview = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(32),
            (bitmap.height * scale).toInt().coerceAtLeast(32),
            true,
        )
        return scanWithMlKit(InputImage.fromBitmap(overview, 0)).firstOrNull() ?: scanDetails(bitmap)
    }

    // Only after both full-frame readers miss. A scrolling screenshot can contain
    // one-pixel modules. Magnify overlapping regions without softening their edges.
    private suspend fun scanDetails(bitmap: Bitmap): IataCode? {
        val width = minOf(TILE, bitmap.width)
        val height = minOf(TILE, bitmap.height)
        val tile = Bitmap.createBitmap(width * ZOOM + 2 * BORDER, height * ZOOM + 2 * BORDER, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(tile)
        val details = BarcodeReader(reader.options.copy(binarizer = BarcodeReader.Binarizer.FIXED_THRESHOLD))
        val paint = Paint().apply { isFilterBitmap = false }
        try {
            val dest = Rect(BORDER, BORDER, BORDER + width * ZOOM, BORDER + height * ZOOM)
            for (top in offsets(bitmap.height)) {
                for (left in offsets(bitmap.width)) {
                    currentCoroutineContext().ensureActive()
                    val src = Rect(left, top, left + width, top + height)
                    canvas.drawColor(Color.WHITE)
                    paint.colorFilter = if (Color.luminance(bitmap.getPixel(src.left, src.top)) < 0.2f) INVERT else null
                    canvas.drawBitmap(bitmap, src, dest, paint)
                    details.read(tile).firstNotNullOfOrNull { parse(it.text) }?.let { return it }
                }
            }
        } finally {
            tile.recycle()
        }
        return null
    }

    private fun offsets(length: Int): List<Int> {
        val last = (length - TILE).coerceAtLeast(0)
        return (0 until last step STRIDE).toList() + last
    }

    suspend fun scanFrame(bytes: ByteArray, metadata: FrameMetadata): List<IataCode> {
        val width = metadata.width
        val height = metadata.height
        // NV21 starts with a tightly packed greyscale plane. No JPEG or RGB conversion.
        // A white quiet zone allows symbols flush against the edge to decode.
        val stride = (width + 2 * BORDER + 3) and -4
        val bitmap = luminance?.takeIf { it.width == stride && it.height == height + 2 * BORDER }
            ?: Bitmap.createBitmap(stride, height + 2 * BORDER, Bitmap.Config.ALPHA_8).also {
                luminance = it
                padded = ByteArray(it.byteCount) { -1 }
            }
        for (y in 0 until height) {
            bytes.copyInto(padded, (y + BORDER) * stride + BORDER, y * width, (y + 1) * width)
        }
        bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(padded))
        val passes = read(bitmap)
        if (passes.isNotEmpty()) return passes
        // PDF417 needs an explicit polarity reversal on dark screens.
        if (isDark(bytes, width * height)) {
            for (y in 0 until height) {
                val offset = (y + BORDER) * stride + BORDER
                for (i in offset until offset + width) padded[i] = padded[i].inv()
            }
            bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(padded))
            val inverted = read(bitmap)
            if (inverted.isNotEmpty()) return inverted
        }
        return scanWithMlKit(InputImage.fromByteArray(bytes, width, height, metadata.rotation, InputImage.IMAGE_FORMAT_NV21))
    }

    private fun isDark(bytes: ByteArray, size: Int): Boolean {
        val samples = 101
        // NV21 is unsigned. Positive signed bytes are luminances below 128.
        return (0 until samples).count { bytes[it * (size / samples)] >= 0 } > samples / 2
    }

    private fun read(bitmap: Bitmap) = reader.read(bitmap).mapNotNull { parse(it.text) }

    private suspend fun scanWithMlKit(image: InputImage): List<IataCode> {
        currentCoroutineContext().ensureActive()
        val barcodes = suspendCancellableCoroutine { continuation ->
            scanner.process(image).addOnCompleteListener { task ->
                continuation.resume(if (task.isSuccessful) task.result.orEmpty() else emptyList())
            }
        }
        return barcodes.mapNotNull { parse(it.rawValue) }
    }

    private fun parse(text: String?): IataCode? = try {
        text?.let(parser::parse)
    } catch (_: Exception) {
        null
    }

    override fun close() = scanner.close()

    private companion object {
        const val TILE = 768
        const val STRIDE = 512
        const val ZOOM = 2
        const val BORDER = 16
        val INVERT = ColorMatrixColorFilter(
            ColorMatrix().apply {
                setScale(-1f, -1f, -1f, 1f)
                array[4] = 255f
                array[9] = 255f
                array[14] = 255f
            },
        )
        const val MAX_SIDE = 16384
        const val MAX_PIXELS = 10_000_000
    }
}
