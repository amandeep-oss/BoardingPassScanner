package ca.amandeep.bcbpscanner

import android.view.LayoutInflater
import androidx.test.platform.app.InstrumentationRegistry
import com.google.mlkit.md.camera.FrameMetadata
import com.google.mlkit.md.camera.FrameProcessorBase
import com.google.mlkit.md.camera.GraphicOverlay
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.nio.ByteBuffer
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

class FrameProcessorTest {
    @Test
    fun recycledBuffersAndDetectionFailuresDoNotBreakTheNextFrame() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        lateinit var overlay: GraphicOverlay
        instrumentation.runOnMainSync {
            val view = LayoutInflater.from(instrumentation.targetContext).inflate(R.layout.camera, null)
            overlay = view.findViewById(R.id.camera_preview_graphic_overlay)
        }

        val ready = CompletableDeferred<Unit>()
        val events = ArrayBlockingQueue<Int>(4)
        val processor = object : FrameProcessorBase<Int>() {
            override suspend fun detectInImage(bytes: ByteArray, metadata: FrameMetadata): Int {
                ready.await()
                check(bytes[0].toInt() != 1)
                return bytes[0].toInt()
            }

            override fun onSuccess(results: Int, graphicOverlay: GraphicOverlay) {
                events.offer(results)
            }

            override fun onFailure(e: Exception) {
                events.offer(-1)
            }
        }

        val frame = ByteBuffer.allocate(64 * 64 * 3 / 2)
        val metadata = FrameMetadata(64, 64, 90)
        try {
            frame.put(0, 1)
            processor.process(frame, metadata, overlay)
            frame.put(0, 2)
            processor.process(frame, metadata, overlay)
            ready.complete(Unit)
            // If the processor used the camera's recycled buffer, this would return 2.
            assertEquals(-1, events.poll(5, TimeUnit.SECONDS))
            // Feed new frames until the completion handler releases the busy flag.
            frame.put(0, 3)
            for (attempt in 1..50) {
                processor.process(frame, metadata, overlay)
                if (events.poll(100, TimeUnit.MILLISECONDS) == 3) return
            }
            fail("Frame processor did not resume after failure")
        } finally {
            processor.stop()
        }
    }
}
