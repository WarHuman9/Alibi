package com.warhuman.alibi.telecom.session

import android.telecom.Call
import com.warhuman.alibi.service.SimulatedConnection
import com.warhuman.alibi.telecom.CallMetadata
import com.warhuman.alibi.telecom.SimulationPhase
import com.warhuman.alibi.util.ContactResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Implementation of [CallSession] for simulated calls.
 */
class SimulatedCallSession(
    private val connection: SimulatedConnection,
    override val id: String
) : CallSession {

    private val _metadata = MutableStateFlow(createInitialMetadata())
    override val metadata: StateFlow<CallMetadata> = _metadata.asStateFlow()
    private val sessionScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    init {
        sessionScope.launch {
            val resolvedName = ContactResolver.resolveName(connection.context, connection.request.phoneNumber, connection.request.callerDisplayName)
            _metadata.update { it.copy(name = resolvedName) }
        }
    }

    private fun createInitialMetadata(): CallMetadata {
        val request = connection.request
        val initialName = ContactResolver.resolveFast(request.phoneNumber, request.callerDisplayName)
        return CallMetadata(
            id = id,
            isSimulated = true,
            number = request.phoneNumber,
            name = initialName,
            state = if (request.direction == android.provider.CallLog.Calls.OUTGOING_TYPE) 
                Call.STATE_DIALING else Call.STATE_RINGING,
            phase = if (request.direction == android.provider.CallLog.Calls.OUTGOING_TYPE) 
                SimulationPhase.DIALING else SimulationPhase.RINGING,
            type = request.direction,
            startTime = request.startTime ?: System.currentTimeMillis(),
            simHandle = request.simHandle,
            features = request.features
        )
    }

    override fun answer() {
        connection.onAnswer()
    }

    override fun hangup() {
        cleanup()
        connection.terminate(userInitiated = true)
    }

    override fun hold() {
        connection.onHold()
    }

    override fun resume() {
        connection.onUnhold()
    }

    override fun cleanup() {
        sessionScope.cancel()
    }

    /**
     * Internal helper to update metadata from external controllers (like SimulationController).
     */
    fun updateState(state: Int, phase: SimulationPhase? = null, type: Int? = null) {
        _metadata.update { current ->
            current.copy(
                state = state,
                phase = phase ?: current.phase,
                type = type ?: current.type,
                isHolding = (state == Call.STATE_HOLDING),
                answerTime = if (state == Call.STATE_ACTIVE && current.answerTime == 0L) 
                    System.currentTimeMillis() else current.answerTime
            )
        }
    }
}
