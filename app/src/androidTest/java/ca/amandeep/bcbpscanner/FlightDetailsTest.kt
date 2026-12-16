package ca.amandeep.bcbpscanner

import androidx.test.platform.app.InstrumentationRegistry
import ca.amandeep.bcbpscanner.flightlog.FlightLogEntry
import ca.amandeep.bcbpscanner.flightlog.FlightLogStore
import ca.amandeep.bcbpscanner.ui.boardingpass.AirportToNameMap
import com.ncredinburgh.iata.Parser
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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

    private fun scan(): FlightLogEntry {
        val code = Parser().parse("M1LAURENT/SOFIA       EZZDEMO JFKCDGAF 00007346J004A0042 118>6001200000000000003 DL ")
        return requireNotNull(FlightLogEntry.from(code.flightSegments.single(), code.passengerName))
    }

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
        val second = first.copy(id = "second", passenger = "MORGAN/ALEX", seat = "6C", securityIndicator = "1")
        store.save(listOf(first, second, first))
        assertEquals(listOf(first, second), FlightLogStore(file).read())
        assertFalse(file.readText().contains("0000000000000"))
        assertFalse(file.readText().contains("cabinCode"))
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
        val corrected = LocalDate.of(2020, 12, 11)
        store.changeDate("old", corrected)
        store.save(listOf(first))
        assertEquals(first.copy(id = "old", date = corrected), store.read().single())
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
