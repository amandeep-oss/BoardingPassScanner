package ca.amandeep.bcbpscanner

import androidx.test.platform.app.InstrumentationRegistry
import ca.amandeep.bcbpscanner.flightlog.FlightLogCipher
import ca.amandeep.bcbpscanner.flightlog.FlightLogEntry
import ca.amandeep.bcbpscanner.flightlog.FlightLogStore
import ca.amandeep.bcbpscanner.ui.boardingpass.AirportToNameMap
import com.ncredinburgh.iata.Parser
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class FlightDetailsTest {
    @get:Rule val folder = TemporaryFolder()

    private val raw = "M1LAURENT/SOFIA       EZZDEMO JFKCDGAF 00007346J004A0042 118>6001200000000000003 DL "

    private fun scan(text: String = raw) = FlightLogEntry.from(Parser().parse(text)).single()

    @Test
    fun savesDetailsAndKeepsTravelersSeparate() {
        val file = folder.newFile()
        file.writeText("[]")
        val store = FlightLogStore(file)
        val first = scan()
        assertEquals("LAURENT/SOFIA", first.passenger)
        assertEquals("ZZDEMO", first.bookingReference)
        assertEquals("3", first.securityIndicator)
        assertEquals("DL", first.marketingCarrier)
        val second = scan(raw.replace("LAURENT/SOFIA", "MORGAN/ALEX  ").replace("004A", "006C").replace("3 DL", "1 DL"))
        store.save(listOf(first, second, first))
        assertEquals(listOf(first, second), FlightLogStore(file).read())
        assertFalse(file.readText().contains("LAURENT"))
        assertFalse(file.readText().contains("ZZDEMO"))
        val record = JSONArray(FlightLogCipher().decrypt(file.readBytes()).decodeToString()).getJSONObject(0)
        assertEquals(raw, record.getString("barcode"))
        for (field in listOf("seat", "passenger", "bookingReference", "securityIndicator")) {
            assertFalse(record.has(field))
        }
        store.remove(first.id)
        assertEquals(listOf(second), store.read())
    }

    @Test
    fun enrichesOldEntryWithoutUndoingYearEdit() {
        val first = scan()
        val file = folder.newFile()
        file.writeText(
            """[{"id":"old","from":"JFK","to":"CDG","carrier":"AF","flightNumber":"7","date":"${first.date}"}]""",
        )
        val store = FlightLogStore(file)
        assertNull(store.read().single().passenger)
        assertTrue(file.readText().startsWith("BPS1"))
        assertNull(FlightLogStore(file).read().single().barcode)
        val corrected = LocalDate.of(2020, 12, 11)
        store.changeDate("old", corrected)
        store.save(listOf(first))
        assertEquals(first.copy(id = "old", date = corrected), store.read().single())
    }

    @Test
    fun keepsExactPayloadAndCorrectSegmentAfterReopeningAndDeleting() {
        val text = raw.replaceFirst("M1", "M2") + "ABCDEF CDGLHRAF 00012347Y012B0008 100^1A03XYZ  "
        val legs = FlightLogEntry.from(Parser().parse(text))
        val file = folder.newFile().apply { writeText("[]") }
        FlightLogStore(file).save(legs)
        val saved = FlightLogStore(file).read()
        assertEquals(listOf(0, 1), saved.map { it.barcode?.segmentIndex })
        assertEquals(listOf("4A", "12B"), saved.map { it.seat })
        assertEquals(listOf("ZZDEMO", "ABCDEF"), saved.map { it.bookingReference })
        assertEquals("3", saved.first().securityIndicator)
        assertEquals("LAURENT/SOFIA", saved.last().passenger)
        FlightLogStore(file).remove(saved.first().id)
        val remaining = FlightLogStore(file).read().single()
        assertEquals("12B", remaining.seat)
        assertEquals(text, remaining.barcode?.text)
        FlightLogStore(file).remove(remaining.id)
        assertEquals("[]", FlightLogCipher().decrypt(file.readBytes()).decodeToString())
    }

    @Test
    fun encryptsOldDetailsAndRejectsTamperingWithoutReplacingTheLog() {
        val file = folder.newFile()
        val legacy = """
            [{"id":"old","from":"JFK","to":"CDG","carrier":"AF","flightNumber":"7","date":"2025-12-12",
            "passenger":"LAURENT/SOFIA","seat":"5A","bookingReference":"ZZDEMO","securityIndicator":"1"}]
        """.trimIndent()
        file.writeText(legacy)
        val store = FlightLogStore(file)
        val entry = store.read().single()
        assertEquals("LAURENT/SOFIA", entry.passenger)
        val original = file.readBytes()
        assertFalse(original.decodeToString().contains("LAURENT"))
        assertEquals(entry, FlightLogStore(file).read().single())
        store.changeDate("old", LocalDate.of(2024, 12, 12))
        val damaged = file.readBytes()
        assertFalse(original.copyOfRange(4, 16).contentEquals(damaged.copyOfRange(4, 16)))
        damaged[damaged.lastIndex] = (damaged.last().toInt() xor 1).toByte()
        file.writeBytes(damaged)
        assertTrue(runCatching { store.remove("old") }.isFailure)
        assertTrue(damaged.contentEquals(file.readBytes()))
        file.writeBytes(original)
        assertEquals(entry, store.read().single())
    }

    @Test
    fun distanceAndLocalizedUnits() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val meters = runBlocking {
            withTimeout(5000) {
                while (AirportToNameMap.distanceMeters("JFK", "CDG") == null) delay(20)
                requireNotNull(AirportToNameMap.distanceMeters("JFK", "CDG"))
            }
        }
        assertTrue(meters in 5840000f..5870000f)
        assertEquals(meters, requireNotNull(AirportToNameMap.distanceMeters("CDG", "JFK")), 1f)
        assertTrue(requireNotNull(AirportToNameMap.distanceMeters("NYS", "TSS")) in 1000f..1200f)
        assertTrue(requireNotNull(AirportToNameMap.distanceMeters("JFK", "SYD")) in 15900000f..16100000f)
        assertTrue(requireNotNull(AirportToNameMap.distanceMeters("SVO", "ВЛМ")) in 170000f..220000f)
        assertEquals(AirportToNameMap.distanceMeters("JFK", "RMO"), AirportToNameMap.distanceMeters("JFK", "KIV"))
        assertNull(AirportToNameMap.distanceMeters("JFK", "JEM"))
        assertNull(AirportToNameMap.distanceMeters("JFK", "---"))
        assertNull(AirportToNameMap.distanceMeters("JFK", "JFK"))
        assertTrue(context.getString(R.string.boarding_pass_distance_miles, 3635).endsWith(" mi"))
        assertTrue(context.getString(R.string.boarding_pass_distance_km, 5850).endsWith(" km"))
    }
}
