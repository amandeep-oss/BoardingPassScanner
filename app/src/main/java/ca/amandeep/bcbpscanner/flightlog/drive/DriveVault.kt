package ca.amandeep.bcbpscanner.flightlog.drive

import ca.amandeep.bcbpscanner.flightlog.FlightLogBackup
import ca.amandeep.bcbpscanner.flightlog.FlightLogEntry
import java.io.IOException
import java.security.SecureRandom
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

internal data class Snapshot(val file: RemoteFile, val key: RemoteFile?, val count: Int)

// Each immutable snapshot has its own recovery key in a separate appDataFolder file.
// A second device can recover it through the same account. Google holds both files.
internal class DriveVault(private val drive: DriveFiles, packageName: String) {
    private val prefix = "$packageName.v1."
    private val pattern = Regex(Regex.escape(prefix) + """([a-f0-9-]{36})\.(\d{1,5})\.log""")

    fun snapshots(): List<Snapshot> {
        val files = drive.list()
        val byName = files.associateBy { it.name }
        return files.mapNotNull { file ->
            val match = pattern.matchEntire(file.name) ?: return@mapNotNull null
            val (uuid, count) = match.destructured
            Snapshot(file, byName["$prefix$uuid.key"], count.toInt())
        }.sortedByDescending { it.file.created }
    }

    fun backup(entries: List<FlightLogEntry>, revision: String? = null): List<Snapshot> {
        require(entries.isNotEmpty())
        val plain = FlightLogBackup.encode(entries)
        val stem = prefix + (revision ?: UUID.randomUUID().toString())
        val name = "$stem.${entries.size}.log"
        // A retry may follow a successful POST whose response was lost. Reuse that pair.
        val previous = if (revision == null) emptyList() else drive.list()
        val recovery = previous.firstOrNull { it.name == "$stem.key" }
        val file = previous.firstOrNull { it.name == name }
        val snapshot = if (file != null) {
            Snapshot(file, recovery, entries.size)
        } else {
            val key = recovery?.let { drive.download(it.id) } ?: ByteArray(32).also(SecureRandom()::nextBytes)
            require(key.size == 32)
            val keyFile = recovery ?: drive.create("$stem.key", key)
            Snapshot(drive.create(name, encrypt(plain, name, key)), keyFile, entries.size)
        }
        // Never rotate a known-good backup until both new files have been read back and verified.
        if (restore(snapshot) != entries) throw IOException("Backup verification failed")
        val all = snapshots()
        if (snapshot !in all) throw IOException("Backup not visible yet")
        all.drop(5).forEach { delete(it) }
        return all.take(5)
    }

    private fun encrypt(plain: ByteArray, name: String, key: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        cipher.updateAAD(name.encodeToByteArray())
        check(cipher.iv.size == 12)
        return cipher.iv + cipher.doFinal(plain)
    }

    fun restore(snapshot: Snapshot): List<FlightLogEntry> {
        val key = drive.download(requireNotNull(snapshot.key).id)
        val encrypted = drive.download(snapshot.file.id)
        require(key.size == 32 && encrypted.size > 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, encrypted, 0, 12))
        cipher.updateAAD(snapshot.file.name.encodeToByteArray())
        val plain = cipher.doFinal(encrypted, 12, encrypted.size - 12)
        return FlightLogBackup.decode(plain.inputStream()).also { require(it.size == snapshot.count) }
    }

    fun delete(snapshot: Snapshot) {
        drive.delete(snapshot.file.id)
        snapshot.key?.let { drive.delete(it.id) }
    }
}
