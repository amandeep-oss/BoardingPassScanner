package ca.amandeep.bcbpscanner

import android.Manifest
import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ca.amandeep.bcbpscanner.flightlog.FlightLogEntry
import ca.amandeep.bcbpscanner.flightlog.FlightLogStore
import ca.amandeep.bcbpscanner.flightlog.FlightLogTransfer
import ca.amandeep.bcbpscanner.flightlog.ScannedFlight
import ca.amandeep.bcbpscanner.ui.boardingpass.PosterStore
import com.ncredinburgh.iata.model.IataCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import splitties.experimental.ExperimentalSplittiesApi
import splitties.permissions.hasPermission
import java.time.LocalDate

class ScanningViewModel(application: Application) : AndroidViewModel(application) {
    private val dismissedPasses = mutableMapOf<IataCode, Long?>()
    private val flightLog = FlightLogStore(application)
    private val flightLogMutex = Mutex()

    val flashOnFlow = MutableStateFlow(false)
    val savedFlights = MutableStateFlow<List<FlightLogEntry>>(emptyList())
    val flightLogError = MutableStateFlow<Int?>(null)

    internal val transfer = FlightLogTransfer(application.contentResolver, viewModelScope, flightLog, flightLogMutex) {
        savedFlights.value = it
    }

    init {
        updateFlightLog(flightLog::read)
    }

    var flashOn: Boolean
        get() = flashOnFlow.value
        set(value) {
            flashOnFlow.value = value
        }

    private val mutableState = MutableStateFlow<State>(State.Stopped)
    val stateFlow = mutableState.asStateFlow()

    @OptIn(ExperimentalSplittiesApi::class)
    var state: State
        get() = stateFlow.value
        private set(value) {
            mutableState.value =
                if (hasPermission(Manifest.permission.CAMERA)) {
                    value
                } else {
                    value.asStopped()
                }
        }

    sealed interface State {
        data object Stopped : State

        data object Detecting : State

        sealed interface Importing : State

        data object Picking : Importing

        data class Scanning(val current: Int, val total: Int) : Importing

        class NeedsCrop(val uri: Uri, val date: LocalDate?) : Importing

        class Cropping(val date: LocalDate?) : Importing

        class ImportError(val message: Int) : Importing

        data object Saving : Importing

        data object FlightLog : State

        class Imported(val pages: List<ScannedFlight>, val summary: ImportSummary?) : State

        open class Detected(val code: IataCode) : State {
            val pages = ScannedFlight.pages(code)
        }

        class DetectedAndStopped(code: IataCode) : Detected(code), State

        val isStopped: Boolean
            get() = this is Stopped || this is DetectedAndStopped || this is Importing || this is Imported || this is FlightLog

        fun asStopped() = when (this) {
            is Importing, FlightLog, is Imported -> this
            is Detected -> DetectedAndStopped(code)
            else -> Stopped
        }

        fun asDetecting() = when (this) {
            is Importing, FlightLog, is Imported -> this
            is DetectedAndStopped -> Detected(code)
            else -> Detecting
        }
    }

    fun setStateStopped() {
        dismissedPasses.replaceAll { _, _ -> null }
        state = state.asStopped()
    }

    fun setStateDetecting() {
        state = state.asDetecting()
    }

    private var importJob: Job? = null

    internal fun startPicking(): Boolean {
        if (state != State.Detecting && state != State.Stopped) return false
        state = State.Picking
        return true
    }

    internal fun startCrop(request: State.NeedsCrop): Boolean {
        if (state !== request) return false
        state = State.Cropping(request.date)
        return true
    }

    fun cancelImport() {
        if (state !is State.Importing || state == State.Saving) return
        importJob?.cancel()
        state = State.Detecting
    }

    data class ImportSummary(
        val added: Int,
        val duplicates: Int,
        val unreadable: Int,
        val incomplete: Int,
        val failed: Boolean = false,
    )

    internal fun importImages(images: List<Uri>, crop: State.Cropping? = null) {
        val previous = importJob
        if (state != State.Saving) previous?.cancel()
        importJob = viewModelScope.launch {
            previous?.join()
            val decoded = decodeImages(getApplication(), images, crop != null, crop?.date) { current ->
                state = State.Scanning(current, images.size)
            }
            state = when (decoded) {
                ImageImport.InvalidImage -> State.ImportError(R.string.barcode_fail_open_body)
                ImageImport.NoBarcode -> State.ImportError(R.string.barcode_fail_parse_body)
                is ImageImport.NeedsCrop -> State.NeedsCrop(decoded.uri, decoded.date)
                is ImageImport.Decoded -> saveImport(decoded, images.size > 1)
            }
        }
    }

    private suspend fun saveImport(batch: ImageImport.Decoded, multiple: Boolean): State.Imported {
        val pages = batch.pages
        if (pages.isEmpty()) return State.Imported(pages, ImportSummary(0, 0, batch.unreadable, 0))
        return flightLogMutex.withLock {
            state = State.Saving
            val result = try {
                withContext(Dispatchers.IO) { flightLog.importPages(pages) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                return@withLock State.Imported(pages, ImportSummary(0, 0, batch.unreadable, 0, failed = true))
            }
            savedFlights.value = result.flights
            val summary = if (multiple) {
                ImportSummary(result.added, result.matched - result.added, batch.unreadable, pages.size - result.matched)
            } else {
                null
            }
            State.Imported(result.pages, summary)
        }
    }

    fun viewImported() {
        val imported = state as? State.Imported ?: return
        state = State.Imported(imported.pages, null)
    }

    fun openFlightLog() {
        (state as? State.Detected)?.let { dismissedPasses[it.code] = null }
        state = State.FlightLog
        updateFlightLog(flightLog::read)
    }

    fun closeFlightLog() {
        state = State.Detecting
    }

    fun removeFlight(id: String) = updateFlightLog { flightLog.remove(id) }

    fun changeFlightDate(id: String, date: LocalDate) = updateFlightLog { flightLog.changeDate(id, date) }

    private fun updateFlightLog(update: () -> List<FlightLogEntry>) {
        viewModelScope.launch {
            flightLogMutex.withLock {
                try {
                    savedFlights.value = withContext(Dispatchers.IO) { update() }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: FlightLogStore.DuplicateFlightException) {
                    flightLogError.value = R.string.flight_log_duplicate
                } catch (_: Exception) {
                    flightLogError.value = R.string.flight_log_error
                }
            }
        }
    }

    fun dismissPass() {
        when (val current = state) {
            is State.Detected -> dismissedPasses[current.code] = null
            is State.Imported -> Unit
            else -> return
        }
        state = State.Detecting
    }

    fun nextScannablePass(visiblePasses: List<IataCode>): IataCode? {
        val now = SystemClock.elapsedRealtime()
        val dismissed = dismissedPasses.entries.iterator()
        while (dismissed.hasNext()) {
            val entry = dismissed.next()
            val absentSince = entry.value
            when {
                entry.key in visiblePasses -> entry.setValue(null)
                absentSince == null -> entry.setValue(now)
                now - absentSince >= PASS_OUT_OF_VIEW_MS -> dismissed.remove()
            }
        }

        return visiblePasses.firstOrNull { it !in dismissedPasses }
    }

    fun setDetected(barcode: IataCode) {
        if (state != State.Detecting) return
        val detected = State.Detected(barcode)
        state = detected
        barcode.flightSegments.firstOrNull()?.toCity?.let {
            PosterStore.get(getApplication()).request(it.trim().uppercase())
        }
        val flights = detected.pages.mapNotNull { FlightLogEntry.from(it) }
        if (flights.isNotEmpty()) {
            updateFlightLog { flightLog.save(flights) }
        }
    }

    private companion object {
        // Allow for brief gaps in detection while a barcode is still in view.
        const val PASS_OUT_OF_VIEW_MS = 350L
    }
}
