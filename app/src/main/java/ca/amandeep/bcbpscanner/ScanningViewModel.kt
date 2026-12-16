package ca.amandeep.bcbpscanner

import android.Manifest
import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ca.amandeep.bcbpscanner.flightlog.FlightLogEntry
import ca.amandeep.bcbpscanner.flightlog.FlightLogStore
import ca.amandeep.bcbpscanner.ui.boardingpass.PosterStore
import com.ncredinburgh.iata.model.IataCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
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

    init {
        updateFlightLog(flightLog::read)
    }

    var flashOn: Boolean
        get() = flashOnFlow.value
        set(value) {
            flashOnFlow.value = value
        }

    val stateFlow = MutableStateFlow<State>(State.Stopped)

    @OptIn(ExperimentalSplittiesApi::class)
    var state: State
        get() = stateFlow.value
        set(value) {
            stateFlow.value =
                if (hasPermission(Manifest.permission.CAMERA)) {
                    value
                } else {
                    value.asStopped()
                }
        }

    sealed interface State {
        data object Stopped : State

        data object Detecting : State

        data object Importing : State

        data object FlightLog : State

        open class Detected(val code: IataCode) : State

        class DetectedAndStopped(code: IataCode) : Detected(code), State

        val isStopped: Boolean
            get() = this is Stopped || this is DetectedAndStopped || this is Importing || this is FlightLog

        fun asStopped() = when (this) {
            Importing, FlightLog -> this
            is Detected -> DetectedAndStopped(code)
            else -> Stopped
        }

        fun asDetecting() = when (this) {
            Importing, FlightLog -> this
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

    fun startImport() {
        state = State.Importing
    }

    fun cancelImport() {
        if (state == State.Importing) state = State.Detecting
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
        val displayedPass = state as? State.Detected ?: return
        dismissedPasses[displayedPass.code] = null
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
        state = when (state) {
            is State.DetectedAndStopped, State.Stopped, State.Importing -> State.DetectedAndStopped(barcode)
            State.FlightLog -> return
            else -> State.Detected(barcode)
        }
        barcode.flightSegments.firstOrNull()?.toCity?.let {
            PosterStore.get(getApplication()).request(it.trim().uppercase())
        }
        val flights = barcode.flightSegments.mapNotNull { FlightLogEntry.from(it, barcode.passengerName) }
        if (flights.isNotEmpty()) {
            updateFlightLog { flightLog.save(flights) }
        }
    }

    private companion object {
        // Allow for brief gaps in detection while a barcode is still in view.
        const val PASS_OUT_OF_VIEW_MS = 350L
    }
}
