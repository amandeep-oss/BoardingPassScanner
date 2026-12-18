package ca.amandeep.bcbpscanner.flightlog

import android.app.Application
import android.net.Uri
import ca.amandeep.bcbpscanner.R
import ca.amandeep.bcbpscanner.flightlog.drive.DriveBackup
import ca.amandeep.bcbpscanner.flightlog.drive.NeedsConsent
import ca.amandeep.bcbpscanner.flightlog.drive.Snapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal sealed interface TransferState {
    data object Idle : TransferState

    class Busy(val label: Int, val history: History?) : TransferState

    class History(val snapshots: List<Snapshot>) : TransferState

    class Preview(val plan: RestorePlan) : TransferState

    class Review(val history: History, val snapshot: Snapshot, val plan: RestorePlan) : TransferState

    class Message(val text: Int, val history: History? = null) : TransferState
}

// Owned by ScanningViewModel. Only the file picker needs an Activity.
internal class FlightLogTransfer(
    application: Application,
    private val scope: CoroutineScope,
    private val store: FlightLogStore,
    private val mutex: Mutex,
    private val onRestored: (List<FlightLogEntry>) -> Unit,
) {
    private val resolver = application.contentResolver
    val drive = DriveBackup(application)
    private val current = MutableStateFlow<TransferState>(TransferState.Idle)
    val state = current.asStateFlow()

    fun dismiss() {
        current.value = when (val state = current.value) {
            is TransferState.Busy -> return
            is TransferState.Review -> state.history
            is TransferState.Message -> state.history ?: TransferState.Idle
            else -> TransferState.Idle
        }
    }

    fun export(uri: Uri) = runTransfer(R.string.backup_exporting, R.string.backup_write_error) {
        withContext(Dispatchers.IO) {
            val bytes = FlightLogBackup.encode(store.read())
            requireNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
        }
        TransferState.Message(R.string.backup_exported)
    }

    fun preview(uri: Uri) = runTransfer(R.string.backup_reading, R.string.backup_read_error) {
        val plan = withContext(Dispatchers.IO) {
            val incoming = requireNotNull(resolver.openInputStream(uri)).use(FlightLogBackup::decode)
            FlightLogMerger.preview(store.read(), incoming)
        }
        TransferState.Preview(plan)
    }

    fun message(text: Int) {
        if (current.value == TransferState.Idle) current.value = TransferState.Message(text)
    }

    fun history() = runTransfer(R.string.drive_busy, R.string.drive_error) {
        val snapshots = withContext(Dispatchers.IO) { drive.access { it.snapshots() } }
        drive.rememberLatest(snapshots)
        if (snapshots.isEmpty()) TransferState.Message(R.string.drive_never) else TransferState.History(snapshots)
    }

    fun backup() = runTransfer(R.string.drive_busy, R.string.drive_error) {
        val saved = withContext(Dispatchers.IO) { drive.upload(background = false) }
        check(saved.isNotEmpty())
        TransferState.Message(R.string.drive_saved)
    }

    fun delete(snapshot: Snapshot) = runTransfer(R.string.drive_busy, R.string.drive_error) {
        val remaining = withContext(Dispatchers.IO) {
            drive.access {
                it.delete(snapshot)
                it.snapshots()
            }
        }
        drive.rememberLatest(remaining)
        TransferState.Message(R.string.drive_deleted, remaining.takeIf { it.isNotEmpty() }?.let { TransferState.History(it) })
    }

    fun preview(snapshot: Snapshot) {
        val history = current.value as? TransferState.History ?: return
        runTransfer(R.string.backup_reading, R.string.drive_restore_error) {
            val plan = withContext(Dispatchers.IO) {
                val incoming = drive.access { it.restore(snapshot) }
                FlightLogMerger.preview(store.read(), incoming)
            }
            TransferState.Review(history, snapshot, plan)
        }
    }

    fun confirm() {
        val state = current.value
        val plan = when (state) {
            is TransferState.Preview -> state.plan
            is TransferState.Review -> state.plan
            else -> return
        }
        runTransfer(R.string.saving_flights, R.string.backup_restore_error) {
            mutex.withLock {
                onRestored(withContext(Dispatchers.IO) { store.restore(plan) })
            }
            TransferState.Message(if (state is TransferState.Review) R.string.drive_restored else R.string.backup_restored)
        }
    }

    private fun runTransfer(label: Int, error: Int, operation: suspend () -> TransferState) {
        if (current.value is TransferState.Busy) return
        val history = current.value as? TransferState.History
        current.value = TransferState.Busy(label, history)
        scope.launch {
            current.value = try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: NeedsConsent) {
                TransferState.Message(R.string.drive_reauth)
            } catch (_: Exception) {
                TransferState.Message(error, history)
            }
        }
    }
}
