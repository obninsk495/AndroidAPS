package app.aaps.pump.medtrum

import app.aaps.core.interfaces.pump.DetailedBolusInfo
import app.aaps.core.interfaces.pump.PumpEnactResult
import app.aaps.pump.medtrum.comm.enums.MedtrumPumpState
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

// No Android service is ever bound. The pump and the result are in-memory mocks.
class MedtrumHandoffAuditTest {
    private suspend fun probe(previouslyStopped: Boolean) {
        val pump = mock<MedtrumPump>()
        whenever(pump.lastConnectionFlow).thenReturn(MutableStateFlow(0L))
        whenever(pump.lastBolusTimeFlow).thenReturn(MutableStateFlow<Long?>(null))
        whenever(pump.lastBolusAmountFlow).thenReturn(MutableStateFlow<Double?>(null))
        whenever(pump.reservoirFlow).thenReturn(MutableStateFlow(0.0))
        whenever(pump.batteryFlow).thenReturn(MutableStateFlow<Int?>(null))
        whenever(pump.bolusErrorReason).thenReturn("offline")
        whenever(pump.pumpSNFromSP).thenReturn(1L)
        whenever(pump.pumpState).thenReturn(MedtrumPumpState.ACTIVE)
        whenever(pump.bolusStopped).thenReturn(previouslyStopped)
        whenever(pump.bolusAmountDelivered).thenReturn(0.25)
        val result = mock<PumpEnactResult>()
        val plugin = MedtrumPlugin(mock(), mock(), mock(), mock(), mock(), mock(), mock(), pump,
            mock(), { result }, mock(), mock(), mock(), mock())
        check(plugin.getService() == null)
        check(plugin.isInitialized())
        plugin.deliverTreatment(DetailedBolusInfo().apply { insulin = 1.0 })
        verify(result).success = false
        verify(result).enacted = false
        verify(result).bolusDelivered = 0.0
        verify(pump, never()).bolusStopped
        verify(pump, never()).bolusAmountDelivered
        verify(pump, never()).lastBolusAmount = org.mockito.kotlin.any<Double>()
        verify(pump, never()).lastBolusTime = org.mockito.kotlin.any<Long>()
    }

    @Test fun previousStopWithNoService() = runTest { probe(true) }
    @Test fun previousCompletionWithNoService() = runTest { probe(false) }

    @Test fun rejectedCommandCannotSucceedFromOldFlags() {
        check(!medtrumBolusSucceeded(false, true, true, true, true))
        check(!medtrumBolusSucceeded(false, true, false, false, true))
    }

    @Test fun requestedStopNeedsAcknowledgement() {
        check(!medtrumBolusSucceeded(true, false, true, false, true))
        check(medtrumBolusSucceeded(true, false, true, true, false))
    }

    @Test fun progressNeedsCompletionAndMatchingAmount() {
        check(!medtrumBolusSucceeded(true, false, false, false, true))
        check(!medtrumBolusSucceeded(true, true, false, false, false))
        check(medtrumBolusSucceeded(true, true, false, false, true))
    }
}
