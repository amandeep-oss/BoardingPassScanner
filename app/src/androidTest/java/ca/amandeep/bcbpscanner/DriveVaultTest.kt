package ca.amandeep.bcbpscanner

import ca.amandeep.bcbpscanner.flightlog.FlightLogBackup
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
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator

class DriveVaultTest {
    private val files = FakeDrive()
    private val vault = DriveVault(files, "preview")
    private val flights = FlightLogEntry.from(Parser().parse("M1BATCH/AVERY         EZZA111 LAXJFKAA 00451001Y010A0042 100"))

    // Reproduce the original v1 filename, per-file key, 12-byte IV and authenticated name.
    private fun legacyBackup() {
        val stem = "preview.v1.${UUID.randomUUID()}"
        val name = "$stem.${flights.size}.log"
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(name.encodeToByteArray())
        files.create("$stem.key", key.encoded)
        files.create(name, cipher.iv + cipher.doFinal(FlightLogBackup.encode(flights)))
    }

    @Test
    fun oneJsonFileRestoresAfterReinstall() {
        val first = vault.backup(flights).single()
        assertEquals(1, files.list().size)
        assertTrue(first.file.name.endsWith(".json"))
        assertTrue(files.download(first.file.id).contentEquals(FlightLogBackup.encode(flights)))
        val fresh = DriveVault(files, "preview")
        assertEquals(flights, fresh.restore(fresh.snapshots().single()))
        assertTrue(DriveVault(files, "regular").snapshots().isEmpty())
    }

    @Test
    fun refusesChangedJsonEvenWhenFlightCountAndFormatAreValid() {
        val first = vault.backup(flights).single()
        val bytes = files.download(first.file.id)
        val changed = bytes.decodeToString().replace("AVERY", "ALICE").encodeToByteArray()
        assertFalse(changed.contentEquals(bytes))
        changed.copyInto(bytes)
        assertTrue(runCatching { vault.restore(first) }.exceptionOrNull() is IOException)
    }

    @Test
    fun restoresLegacyAndRefusesTamperedMissingOrSwappedFiles() {
        legacyBackup()
        legacyBackup()
        val (next, first) = vault.snapshots()
        assertEquals(flights, vault.restore(first))
        assertTrue(runCatching { vault.restore(first.copy(legacyKey = next.legacyKey)) }.isFailure)
        files.download(first.file.id)[15]++
        assertTrue(runCatching { vault.restore(first) }.isFailure)
        files.delete(next.legacyKey!!.id)
        assertTrue(runCatching { vault.restore(vault.snapshots().first()) }.isFailure)
    }

    @Test
    fun mixedHistorySharesOneLimitAndRemovesKeysOnlyForLegacyFiles() {
        val regular = DriveVault(files, "regular")
        val separate = regular.backup(flights).single()
        legacyBackup()
        val oldest = vault.snapshots().single()
        legacyBackup()
        repeat(4) { vault.backup(flights) }
        val current = vault.snapshots()
        assertEquals(5, current.size)
        assertFalse(oldest in current)
        assertEquals(7, files.list().size)
        assertEquals(flights, vault.restore(current.last()))
        vault.delete(current.last())
        assertEquals(5, files.list().size)
        vault.delete(current.first())
        assertEquals(current.drop(1).dropLast(1), vault.snapshots())
        assertEquals(4, files.list().size)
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
    fun retryAfterLostResponsePreservesOneJsonPerRevision() {
        val revision = UUID.randomUUID().toString()
        files.lostResponse = ".json"
        assertTrue(runCatching { vault.backup(flights, revision) }.isFailure)
        files.lostResponse = null
        val recovered = vault.backup(flights, revision)
        assertEquals(1, files.list().size)
        assertEquals(flights, vault.restore(recovered.single()))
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
