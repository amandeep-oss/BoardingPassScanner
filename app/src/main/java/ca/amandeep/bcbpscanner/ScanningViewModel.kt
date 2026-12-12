package ca.amandeep.bcbpscanner

import android.Manifest
import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import com.ncredinburgh.iata.model.IataCode
import kotlinx.coroutines.flow.MutableStateFlow
import splitties.experimental.ExperimentalSplittiesApi
import splitties.permissions.hasPermission

class ScanningViewModel(application: Application) : AndroidViewModel(application) {
    private val dismissedPasses = mutableMapOf<IataCode, Long?>()

    val flashOnFlow = MutableStateFlow(false)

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

        open class Detected(val code: IataCode) : State

        class DetectedAndStopped(code: IataCode) : Detected(code), State

        data object Searching : State

        val isStopped: Boolean
            get() = this is Stopped || this is DetectedAndStopped || this is Importing

        fun asStopped() = when (this) {
            Importing -> this
            is Detected -> DetectedAndStopped(code)
            else -> Stopped
        }

        fun asDetecting() = when (this) {
            Importing -> this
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
            else -> State.Detected(barcode)
        }
    }

    private companion object {
        // Allow for brief gaps in detection while a barcode is still in view.
        const val PASS_OUT_OF_VIEW_MS = 350L
    }
}
