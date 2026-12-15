package ca.amandeep.bcbpscanner.ui.boardingpass

import android.content.Context
import android.graphics.BitmapFactory
import android.util.AtomicFile
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private const val BASE = "https://public-content-hosting.amandeep.ca/apps/boarding-pass-scanner/posters/"
private const val MANIFEST = "manifest.json"
private const val MAX_BYTES = 512 * 1024
private const val DAY = 24 * 60 * 60 * 1000L
private val airportCode = Regex("[A-Z]{3}")
private val posterName = Regex("[a-z0-9-]{1,64}\\.[a-f0-9]{64}\\.webp")

internal fun parsePosters(json: String): Map<String, String> = buildMap {
    val root = JSONObject(json)
    require(root.getInt("version") == 1)
    val cities = root.getJSONObject("posters")
    for (city in cities.keys()) {
        val poster = cities.getJSONObject(city)
        val file = poster.getString("file")
        require(posterName.matches(file) && file.substringBefore('.') == city)
        val codes = poster.getJSONArray("airports")
        for (index in 0 until codes.length()) {
            val airport = codes.getString(index)
            require(airportCode.matches(airport) && put(airport, file) == null)
        }
    }
}

internal data class PosterResponse(val bytes: ByteArray, val etag: String?)

private fun download(file: String, etag: String?): PosterResponse? {
    val connection = URL(BASE + file).openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 4000
        connection.readTimeout = 5000
        if (etag != null) connection.setRequestProperty("If-None-Match", etag)
        if (connection.responseCode == HttpURLConnection.HTTP_NOT_MODIFIED && etag != null) return null
        require(connection.responseCode == HttpURLConnection.HTTP_OK && connection.contentLengthLong <= MAX_BYTES)
        val bytes = connection.inputStream.use { input ->
            val buffer = ByteArray(8192)
            val output = ByteArrayOutputStream()
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= MAX_BYTES)
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        return PosterResponse(bytes, connection.getHeaderField("ETag"))
    } finally {
        connection.disconnect()
    }
}

private fun File.save(bytes: ByteArray) {
    val atomic = AtomicFile(this)
    val stream = atomic.startWrite()
    try {
        stream.write(bytes)
        atomic.finishWrite(stream)
    } catch (error: IOException) {
        atomic.failWrite(stream)
        throw error
    }
}

// Closing a ticket cancels its wait without cancelling the shared download.
internal class PosterStore(
    private val directory: File,
    private val fetch: (String, String?) -> PosterResponse? = ::download,
    private val clock: () -> Long = System::currentTimeMillis,
    private val diskLimit: Long = 25L * 1024 * 1024,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val manifest = File(directory, MANIFEST)
    private val refreshLock = Mutex()
    private val diskLock = Mutex()
    private val memory = LruCache<String, ImageBitmap>(3)
    private val pending = mutableMapOf<String, Deferred<ImageBitmap?>>()

    @Volatile
    private var nextCheck = 0L
    private var tag: String? = null

    @Volatile
    private var catalog: Map<String, String>? = null

    fun start() {
        if (clock() >= nextCheck) scope.launch { refresh() }
    }

    internal suspend fun refresh(): Unit = refreshLock.withLock {
        val now = clock()
        if (now < nextCheck) return@withLock
        if (catalog == null && manifest.isFile) {
            runCatching {
                val cached = JSONObject(manifest.readText())
                catalog = parsePosters(cached.getString("body"))
                tag = cached.optString("etag").ifEmpty { null }
                val checked = cached.getLong("checked")
                if (now - checked in 0 until DAY) {
                    nextCheck = checked + DAY
                }
            }
        }
        if (now < nextCheck) return@withLock
        // Preserve the last valid catalog on an outage or malformed update.
        nextCheck = now + TimeUnit.MINUTES.toMillis(1)
        runCatching {
            val response = fetch(MANIFEST, tag)
            val cached = if (response != null) {
                val body = response.bytes.decodeToString()
                catalog = parsePosters(body)
                tag = response.etag
                JSONObject().put("body", body).put("etag", tag)
            } else {
                JSONObject(manifest.readText())
            }
            manifest.save(cached.put("checked", now).toString().toByteArray())
            nextCheck = now + DAY
        }
    }

    fun hasPoster(airport: String): Boolean = catalog?.containsKey(airport) == true

    fun cached(airport: String): ImageBitmap? = catalog?.get(airport)?.let(memory::get)

    fun request(airport: String): Deferred<ImageBitmap?> = scope.async {
        if (catalog == null) refresh() else start()
        val name = catalog?.get(airport) ?: return@async null
        memory.get(name)?.let { return@async it }
        val job = synchronized(pending) {
            pending[name] ?: scope.async {
                try {
                    load(name)
                } catch (_: IOException) {
                    null
                } catch (_: IllegalArgumentException) {
                    null
                }
            }.also { task ->
                pending[name] = task
                task.invokeOnCompletion { synchronized(pending) { pending.remove(name) } }
            }
        }
        job.await()
    }

    private suspend fun load(name: String): ImageBitmap? {
        memory.get(name)?.let { return it }
        val file = File(directory, name)
        val local = if (file.isFile) runCatching { decode(name, file.readBytes()) }.getOrNull() else null
        if (local != null) {
            file.setLastModified(clock())
            memory.put(name, local)
            return local
        }
        val bytes = fetch(name, null)?.bytes ?: return null
        val image = decode(name, bytes) ?: return null
        memory.put(name, image)
        diskLock.withLock {
            runCatching {
                file.save(bytes)
                file.setLastModified(clock())
                val files = directory.listFiles { f -> f.extension == "webp" }.orEmpty()
                var total = files.sumOf { it.length() }
                if (total > diskLimit) {
                    for (old in files.sortedBy { it.lastModified() }) {
                        val size = old.length()
                        if (old.delete()) total -= size
                        if (total <= diskLimit) break
                    }
                }
            }
        }
        return image
    }

    private fun decode(name: String, bytes: ByteArray): ImageBitmap? {
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
        if (hash != name.substringAfter('.').substringBefore('.')) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outMimeType != "image/webp" || bounds.outWidth != 1080 || bounds.outHeight != 432) return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()?.apply { prepareToDraw() }
    }

    companion object {
        private var instance: PosterStore? = null

        @Synchronized
        fun get(context: Context): PosterStore = instance ?: PosterStore(File(context.cacheDir, "city-posters")).also { instance = it }
    }
}
