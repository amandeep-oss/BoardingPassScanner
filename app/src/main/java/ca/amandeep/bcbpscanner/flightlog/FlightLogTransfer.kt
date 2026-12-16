package ca.amandeep.bcbpscanner.flightlog

import android.content.ContentResolver
import android.net.Uri
import ca.amandeep.bcbpscanner.R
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

    class Busy(val label: Int) : TransferState

    class Preview(val plan: RestorePlan) : TransferState

    class Message(val text: Int) : TransferState
}

// Owned by ScanningViewModel. Only the file picker needs an Activity.
internal class FlightLogTransfer(
    private val resolver: ContentResolver,
    private val scope: CoroutineScope,
    private val store: FlightLogStore,
    private val mutex: Mutex,
    private val onRestored: (List<FlightLogEntry>) -> Unit,
) {
    private val current = MutableStateFlow<TransferState>(TransferState.Idle)
    val state = current.asStateFlow()

    fun dismiss() {
        if (current.value !is TransferState.Busy) current.value = TransferState.Idle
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

    fun confirm() {
        val plan = (current.value as? TransferState.Preview)?.plan ?: return
        runTransfer(R.string.saving_flights, R.string.backup_restore_error) {
            mutex.withLock {
                onRestored(withContext(Dispatchers.IO) { store.restore(plan) })
            }
            TransferState.Message(R.string.backup_restored)
        }
    }

    private fun runTransfer(label: Int, error: Int, operation: suspend () -> TransferState) {
        if (current.value is TransferState.Busy) return
        current.value = TransferState.Busy(label)
        scope.launch {
            current.value = try {
                operation()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                TransferState.Message(error)
            }
        }
    }
}
