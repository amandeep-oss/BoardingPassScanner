package ca.amandeep.bcbpscanner.ui.boardingpass

import android.content.Context
import android.content.res.AssetManager
import android.location.Location
import android.util.JsonReader
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.DataInputStream
import java.security.MessageDigest
import java.util.Locale

object AirportToNameMap {
    private var cities by mutableStateOf<Map<String, String>>(emptyMap())

    private data class Airport(val latitude: Double, val longitude: Double)

    private var airports by mutableStateOf<Map<String, Airport>>(emptyMap())

    fun distanceMeters(from: String, to: String): Float? {
        val start = airports[from] ?: return null
        val end = airports[to] ?: return null
        if (start == end) return null
        val result = FloatArray(1)
        Location.distanceBetween(start.latitude, start.longitude, end.latitude, end.longitude, result)
        return result[0]
    }

    fun getCityForCode(code: String): String = cities[code.trim().uppercase(Locale.ROOT)].orEmpty()

    internal fun loadCities(assets: AssetManager) {
        // Publish once so a pass opened during startup also receives its city labels.
        cities = JsonReader(assets.open("airport-cities.json").bufferedReader()).use { reader ->
            reader.beginObject()
            val result = buildMap {
                while (reader.hasNext()) {
                    put(reader.nextName(), reader.nextString())
                }
            }
            reader.endObject()
            result
        }
    }

    fun init(context: Context) {
        val assets = context.assets
        CoroutineScope(Dispatchers.IO).launch {
            loadCities(assets)
            val codes = cities.keys.sorted()
            airports = DataInputStream(assets.open("airport-coordinates.bin").buffered()).use { input ->
                // The generator indexes positions by sorted city code. Reject mismatched assets.
                val digest = MessageDigest.getInstance("SHA-256").digest(codes.joinToString("").toByteArray())
                val header = ByteArray(digest.size)
                input.readFully(header)
                if (!header.contentEquals(digest)) return@use emptyMap()
                buildMap {
                    for (code in codes) {
                        val latitude = input.readShort()
                        val longitude = input.readShort()
                        if (latitude != Short.MIN_VALUE) {
                            put(code, Airport(latitude / 100.0, longitude / 100.0))
                        }
                    }
                }
            }
        }
    }
}
