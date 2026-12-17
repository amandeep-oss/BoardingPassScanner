package ca.amandeep.bcbpscanner

import ca.amandeep.bcbpscanner.flightlog.FlightLogEntry
import ca.amandeep.bcbpscanner.flightlog.drive.DriveFiles
import ca.amandeep.bcbpscanner.flightlog.drive.DriveVault
import ca.amandeep.bcbpscanner.flightlog.drive.RemoteFile
import ca.amandeep.bcbpscanner.flightlog.drive.driveRequest
import com.ncredinburgh.iata.Parser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class DriveVaultTest {
    private val files = FakeDrive()
    private val vault = DriveVault(files, "preview")
    private val flights = FlightLogEntry.from(Parser().parse("M1BATCH/AVERY         EZZA111 LAXJFKAA 00451001Y010A0042 100"))

    @Test
    fun encryptsAndRestoresAfterReinstallWithSeparateKeys() {
        val first = vault.backup(flights).single()
        val next = vault.backup(flights).first()
        assertFalse(files.download(first.file.id).decodeToString().contains("AVERY"))
        assertFalse(files.download(first.file.id).contentEquals(files.download(next.file.id)))
        assertFalse(files.download(first.key!!.id).contentEquals(files.download(next.key!!.id)))
        val fresh = DriveVault(files, "preview")
        assertEquals(flights, fresh.restore(fresh.snapshots().first()))
        assertTrue(DriveVault(files, "regular").snapshots().isEmpty())
    }

    @Test
    fun refusesTamperedMissingOrSwappedFiles() {
        val first = vault.backup(flights).single()
        val next = vault.backup(flights).first()
        assertTrue(runCatching { vault.restore(first.copy(key = next.key)) }.isFailure)
        files.download(first.file.id)[15]++
        assertTrue(runCatching { vault.restore(first) }.isFailure)
        files.delete(next.key!!.id)
        assertTrue(runCatching { vault.restore(vault.snapshots().first()) }.isFailure)
    }

    @Test
    fun rotatesOnlyTheOldestPairsAndDeletesExactlyOne() {
        val regular = DriveVault(files, "regular")
        val separate = regular.backup(flights).single()
        val first = vault.backup(flights).single()
        repeat(6) { vault.backup(flights) }
        val current = vault.snapshots()
        assertEquals(5, current.size)
        assertFalse(first in current)
        assertEquals(12, files.list().size)
        vault.delete(current[2])
        assertEquals(current - current[2], vault.snapshots())
        assertEquals(10, files.list().size)
        assertEquals(flights, regular.restore(separate))
    }

    @Test
    fun failedVerificationOrEmptyLogNeverRotatesEarlierCopies() {
        repeat(5) { vault.backup(flights) }
        val earlier = vault.snapshots()
        assertTrue(runCatching { vault.backup(emptyList()) }.isFailure)
        assertEquals(earlier, vault.snapshots())
        files.failRead = true
        assertTrue(runCatching { vault.backup(flights) }.isFailure)
        files.failRead = false
        assertTrue(vault.snapshots().containsAll(earlier))
        earlier.forEach { assertEquals(flights, vault.restore(it)) }
    }

    @Test
    fun retryAfterLostResponsePreservesOnePairPerRevision() {
        for (suffix in listOf(".key", ".log")) {
            val revision = java.util.UUID.randomUUID().toString()
            val count = files.list().size
            files.lostResponse = suffix
            assertTrue(runCatching { vault.backup(flights, revision) }.isFailure)
            files.lostResponse = null
            val recovered = vault.backup(flights, revision)
            assertEquals(count + 2, files.list().size)
            assertEquals(flights, vault.restore(recovered.first()))
        }
    }

    @Test
    fun requestsOnlyAppSpecificStorageForTheChosenAccount() {
        val request = driveRequest("demo@example.com")
        assertEquals("demo@example.com", request.account?.name)
        assertEquals(listOf("https://www.googleapis.com/auth/drive.appdata"), request.requestedScopes.map { it.scopeUri })
    }

    private class FakeDrive : DriveFiles {
        private val data = mutableMapOf<RemoteFile, ByteArray>()
        private var counter = 0L
        var failRead = false
        var lostResponse: String? = null

        override fun list() = data.keys.toList()

        override fun create(name: String, bytes: ByteArray): RemoteFile {
            val id = ++counter
            val file = RemoteFile(id.toString(), name, Instant.ofEpochSecond(id))
            data[file] = bytes
            if (lostResponse?.let(name::endsWith) == true) throw IOException()
            return file
        }

        override fun download(id: String): ByteArray {
            if (failRead) throw IOException()
            return data.getValue(data.keys.single { it.id == id })
        }

        override fun delete(id: String) {
            data.remove(data.keys.single { it.id == id })
        }
    }
}
