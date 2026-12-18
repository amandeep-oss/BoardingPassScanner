package ca.amandeep.bcbpscanner.flightlog.drive

import ca.amandeep.bcbpscanner.flightlog.FlightLogBackup
import ca.amandeep.bcbpscanner.flightlog.FlightLogEntry
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal data class RemoteFile(val id: String, val name: String, val created: Instant)

internal interface DriveFiles {
    fun list(): List<RemoteFile>

    fun create(name: String, bytes: ByteArray): RemoteFile

    fun download(id: String): ByteArray

    fun delete(id: String)
}

internal data class Snapshot(val file: RemoteFile, val count: Int, val legacyKey: RemoteFile? = null)

internal class DriveVault(private val drive: DriveFiles, packageName: String) {
    private val prefix = "$packageName.v2."
    private val legacyPrefix = "$packageName.v1."
    private val jsonName = Regex(Regex.escape(prefix) + """[a-f0-9-]{36}\.(\d{1,5})\.([a-f0-9]{64})\.json""")
    private val legacyName = Regex(Regex.escape(legacyPrefix) + """([a-f0-9-]{36})\.(\d{1,5})\.log""")

    fun snapshots(): List<Snapshot> {
        val files = drive.list()
        val byName = files.associateBy { it.name }
        return files.mapNotNull { file ->
            val json = jsonName.matchEntire(file.name)
            if (json != null) {
                Snapshot(file, json.groupValues[1].toInt())
            } else {
                val legacy = legacyName.matchEntire(file.name) ?: return@mapNotNull null
                val (uuid, count) = legacy.destructured
                Snapshot(file, count.toInt(), byName["$legacyPrefix$uuid.key"])
            }
        }.sortedByDescending { it.file.created }
    }

    // A checksum detects corruption, but cannot authenticate a writer with Drive access.
    private fun checksum(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()

    fun backup(entries: List<FlightLogEntry>, revision: String? = null): List<Snapshot> {
        val bytes = FlightLogBackup.encode(entries)
        val name = "$prefix${revision ?: UUID.randomUUID()}.${entries.size}.${checksum(bytes)}.json"
        // A retry may follow a successful POST whose response was lost.
        val previous = revision?.let { drive.list().firstOrNull { it.name == name } }
        val snapshot = Snapshot(previous ?: drive.create(name, bytes), entries.size)
        if (restore(snapshot) != entries) throw IOException("Backup verification failed")
        val all = snapshots()
        if (snapshot !in all) throw IOException("Backup not visible yet")
        all.drop(5).forEach { delete(it) }
        return all.take(5)
    }

    fun restore(snapshot: Snapshot): List<FlightLogEntry> {
        val name = snapshot.file.name
        val json = jsonName.matchEntire(name)
        val bytes = if (json != null) {
            drive.download(snapshot.file.id).also {
                if (checksum(it) != json.groupValues[2]) throw IOException("Backup checksum mismatch")
            }
        } else {
            require(legacyName.matches(name))
            decryptLegacy(snapshot)
        }
        return FlightLogBackup.decode(bytes.inputStream()).also { require(it.size == snapshot.count) }
    }

    private fun decryptLegacy(snapshot: Snapshot): ByteArray {
        val key = drive.download(requireNotNull(snapshot.legacyKey).id)
        val encrypted = drive.download(snapshot.file.id)
        require(key.size == 32 && encrypted.size > 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, encrypted, 0, 12))
        cipher.updateAAD(snapshot.file.name.encodeToByteArray())
        return cipher.doFinal(encrypted, 12, encrypted.size - 12)
    }

    fun delete(snapshot: Snapshot) {
        drive.delete(snapshot.file.id)
        snapshot.legacyKey?.let { drive.delete(it.id) }
    }
}
