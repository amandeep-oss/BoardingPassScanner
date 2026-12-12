package ca.amandeep.bcbpscanner.ui.boardingpass

import android.content.Context
import android.util.JsonReader
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

object AirportToNameMap {
    private var cities by mutableStateOf<Map<String, String>>(emptyMap())

    fun getCityForCode(code: String): String = cities[code.trim().uppercase(Locale.ROOT)].orEmpty()

    fun init(context: Context) {
        val assets = context.assets
        CoroutineScope(Dispatchers.IO).launch {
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
    }
}
