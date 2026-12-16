package ca.amandeep.bcbpscanner

import ca.amandeep.bcbpscanner.flightlog.FlightDetails
import ca.amandeep.bcbpscanner.flightlog.FlightLogBackup
import ca.amandeep.bcbpscanner.flightlog.FlightLogEntry
import ca.amandeep.bcbpscanner.flightlog.FlightLogMerger
import ca.amandeep.bcbpscanner.flightlog.FlightLogStore
import com.ncredinburgh.iata.Parser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class FlightLogBackupTest {
    @get:Rule val folder = TemporaryFolder()

    private val raw = "M2BATCH/BLAIR         EZZB222 SFOCDGAF 00083060Y018A0042 100ZZB222 CDGLHRAF 01006061Y004C0001 100"
    private val legs = FlightLogEntry.from(Parser().parse(raw))
    private val first = legs.first()
    private val legacy = first.copy(id = "older", barcode = null, fallback = FlightDetails(passenger = "BATCH/BLAIR", seat = "18A"))

    private fun roundTrip(flights: List<FlightLogEntry>) = FlightLogBackup.decode(FlightLogBackup.encode(flights).inputStream())

    @Test
    fun portableMultiLegBackupRestoresCorrectedDateAndEncryptsOnDisk() {
        val corrected = first.copy(date = first.dateInYear(2024))
        val flights = listOf(corrected, legs.last(), legacy.copy(from = "JFK", fallback = legacy.fallback.copy(securityIndicator = "1")))
        val restored = roundTrip(flights)
        assertEquals(flights, restored)
        assertEquals(LocalDate.of(2024, 2, 29), restored.first().date)
        assertEquals(raw, restored[1].barcode?.text)
        assertEquals(1, restored[1].barcode?.segmentIndex)
        val file = folder.newFile().apply { writeText("[]") }
        val store = FlightLogStore(file)
        val plan = FlightLogMerger.preview(store.read(), restored)
        assertEquals(3, plan.added)
        assertTrue(store.read().isEmpty())
        store.restore(plan)
        assertTrue(file.readText().startsWith("BPS1"))
        assertFalse(file.readText().contains("BATCH"))
        assertEquals(flights, FlightLogStore(file).read())
    }

    @Test
    fun repeatedBackupAndOlderCopyCannotUndoNewerSeatOrYear() {
        val local = first.copy(date = first.dateInYear(2020))
        val older = FlightLogEntry.from(Parser().parse(raw.replace("018A", "019C"))).first().copy(date = first.dateInYear(2024))
        val plan = FlightLogMerger.preview(listOf(local), roundTrip(listOf(older, legacy, local)))
        assertEquals(0, plan.added)
        assertEquals(0, plan.updated)
        assertEquals(3, plan.skipped)
        assertEquals(listOf(local), plan.flights)
    }

    @Test
    fun fillsLegacyGapsAndKeepsDifferentTravelersWithCollidingIds() {
        val corrected = first.copy(date = first.dateInYear(2020))
        val second = FlightLogEntry.from(Parser().parse(raw.replace("BLAIR", "AVERY"))).first().copy(id = legacy.id)
        val plan = FlightLogMerger.preview(listOf(legacy), roundTrip(listOf(corrected, second, second)))
        assertEquals(1, plan.updated)
        assertEquals(1, plan.added)
        assertEquals(1, plan.skipped)
        assertEquals(legacy.id, plan.flights.first().id)
        assertEquals(corrected.date, plan.flights.first().date)
        assertEquals(raw, plan.flights.first().barcode?.text)
        assertNotEquals(legacy.id, plan.flights.last().id)
        assertEquals("BATCH/AVERY", plan.flights.last().passenger)
        assertEquals(2, FlightLogMerger.preview(plan.flights, roundTrip(plan.flights)).skipped)
    }

    @Test
    fun invalidLastRecordOrUnknownVersionRejectsWholeFile() {
        val valid = FlightLogBackup.encode(legs).decodeToString()

        fun changed(key: String, value: Any): String {
            val root = JSONObject(valid)
            root.getJSONArray("flights").getJSONObject(1).put(key, value)
            return root.toString()
        }
        for (bad in listOf(
            "",
            "[]",
            "{}",
            valid.dropLast(1),
            valid + "garbage",
            JSONObject(valid).put("version", 99).toString(),
            changed("date", "2023-02-29"),
            changed("segmentIndex", 5),
            changed("barcode", "bad"),
            changed("from", "SFO"),
            changed("carrier", 23),
            changed("id", ""),
            changed("scannedDate", "2025-05-10"),
        )) {
            assertTrue(runCatching { FlightLogBackup.decode(bad.byteInputStream()) }.isFailure)
        }
    }

    @Test
    fun staleReviewCannotReplaceLaterEdits() {
        val file = folder.newFile().apply { writeText("[]") }
        val store = FlightLogStore(file)
        val plan = FlightLogMerger.preview(store.read(), legs)
        store.save(listOf(first))
        val saved = file.readBytes()
        assertTrue(runCatching { store.restore(plan) }.isFailure)
        assertTrue(saved.contentEquals(file.readBytes()))
        assertEquals(listOf(first), store.read())
    }
}
