package ca.amandeep.bcbpscanner

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import ca.amandeep.bcbpscanner.ui.boardingpass.PosterResponse
import ca.amandeep.bcbpscanner.ui.boardingpass.PosterStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

class PosterStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = File(context.cacheDir, "test-${UUID.randomUUID()}")
    private val bytes = artwork(Color.BLUE)
    private val file = name(bytes)
    private val requests = mutableListOf<Pair<String, String?>>()
    private var now = System.currentTimeMillis()
    private var manifest = catalog(file)
    private var payload = bytes
    private var offline = false
    private var unchanged = false

    @After
    fun cleanUp() {
        directory.deleteRecursively()
    }

    @Suppress("DEPRECATION")
    private fun artwork(color: Int): ByteArray {
        val image = Bitmap.createBitmap(1080, 432, Bitmap.Config.ARGB_8888)
        image.eraseColor(color)
        return ByteArrayOutputStream().apply { image.compress(Bitmap.CompressFormat.WEBP, 75, this) }.toByteArray()
    }

    private fun name(data: ByteArray) = "city.${MessageDigest.getInstance("SHA-256").digest(data).toHexString()}.webp"

    private fun catalog(name: String) =
        """{"version":1,"posters":{"city":{"airports":["ABC","DEF"],"file":"$name"}}}"""

    private fun store(limit: Long = 1024 * 1024) = PosterStore(
        directory,
        fetch = { path, tag ->
            requests.add(path to tag)
            if (offline) throw IOException("Offline")
            when {
                path != "manifest.json" -> PosterResponse(payload, null)
                unchanged -> null
                else -> PosterResponse(manifest.toByteArray(), "v1")
            }
        },
        clock = { now },
        diskLimit = limit,
    )

    @Test
    fun unknownAirportNeverLeavesDeviceAndSharedCityDownloadsOnce() = runBlocking {
        val store = store()
        assertNull(store.request("XYZ").await())
        val one = store.request("ABC")
        val two = store.request("DEF")
        assertNotNull(one.await())
        assertSame(one.await(), two.await())
        assertEquals(listOf("manifest.json", file), requests.map { it.first })
    }

    @Test
    fun offlineFirstUseRetriesAndDiskCacheSurvivesRestart() = runBlocking {
        val store = store()
        offline = true
        assertNull(store.request("ABC").await())
        offline = false
        now += 60_000
        assertNotNull(store.request("ABC").await())
        offline = true
        requests.clear()
        assertNotNull(store().request("DEF").await())
        assertEquals(0, requests.size)
        now += 86_400_000
        val restart = store()
        restart.refresh()
        assertNotNull(restart.request("ABC").await())
        assertEquals(listOf("manifest.json" to "v1"), requests)
    }

    @Test
    fun invalidImagesAndUntrustedFilenamesAreRejected() = runBlocking {
        manifest = catalog("https://example.com/$file")
        assertNull(store().request("ABC").await())
        assertEquals(listOf("manifest.json"), requests.map { it.first })
        manifest = catalog(file)
        payload = byteArrayOf(1, 2)
        assertNull(store().request("ABC").await())
        assertFalse(File(directory, file).exists())
        payload = bytes
        assertNotNull(store().request("ABC").await())
        File(directory, file).writeText("corrupted")
        assertNotNull(store().request("ABC").await())
        assertEquals(file, requests.last().first)
    }

    @Test
    fun revalidatesPreservesGoodDataAndEvictsOldVersion() = runBlocking {
        val store = store(bytes.size + 100L)
        assertNotNull(store.request("ABC").await())
        now += 86_400_000
        unchanged = true
        store.refresh()
        assertEquals("manifest.json" to "v1", requests.last())
        unchanged = false
        manifest = "invalid"
        now += 86_400_000
        store.refresh()
        assertNotNull(store.cached("ABC"))
        payload = artwork(Color.RED)
        manifest = catalog(name(payload))
        now += 60_000
        store.refresh()
        assertNull(store.cached("ABC"))
        assertNotNull(store.request("ABC").await())
        assertFalse(File(directory, file).exists())
        assertEquals(name(payload), requests.last().first)
    }
}
