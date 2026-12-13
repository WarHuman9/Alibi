package com.warhuman.alibi.telecom

import android.util.Log
import com.warhuman.alibi.telecom.session.CallSession
import com.warhuman.alibi.telecom.session.OptimisticCallSession
import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Thread-safe registry for all active [CallSession] objects.
 */
object CallRepository {
    private const val TAG = "CallRepository"
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    private val _sessions = MutableStateFlow<PersistentMap<String, CallSession>>(persistentMapOf())
    val sessions: StateFlow<PersistentMap<String, CallSession>> = _sessions.asStateFlow()

    fun findMatchingOptimisticSession(sessions: Map<String, CallSession> = _sessions.value, meta: CallMetadata): String? {
        return sessions.entries.find { (_, s) ->
            if (s !is OptimisticCallSession) return@find false
            val sMeta = s.metadata.value
            if (sMeta.isSimulated != meta.isSimulated) return@find false

            val sDigits = sMeta.number.filter { it.isDigit() }
            val metaDigits = meta.number.filter { it.isDigit() }

            if (sDigits.isNotBlank() && metaDigits.isNotBlank() && sDigits != "0" && metaDigits != "0") {
                sDigits == metaDigits || (sDigits.length >= 7 && metaDigits.length >= 7 && (sDigits.endsWith(metaDigits) || metaDigits.endsWith(sDigits)))
            } else {
                // Fallback for real call when system call details don't have number populated yet
                !meta.isSimulated && sMeta.isRealCall
            }
        }?.key
    }

    fun addSession(session: CallSession) {
        Log.d(TAG, "addSession: ${session.id}")
        
        _sessions.update { current ->
            // Concrete sessions (Real or Simulated) should replace any matching Optimistic sessions
            val isConcrete = session !is OptimisticCallSession
            val meta = session.metadata.value
            
            val optimisticId = if (isConcrete) {
                if (current[session.id] is OptimisticCallSession) {
                    session.id
                } else {
                    findMatchingOptimisticSession(current, meta)
                }
            } else null

            if (optimisticId != null) {
                Log.d(TAG, "Merging optimistic session $optimisticId into new session ${session.id}")
                current.removing(optimisticId).putting(session.id, session)
            } else {
                current.putting(session.id, session)
            }
        }

        // Safety Timeout for Optimistic sessions to prevent UI deadlocks
        if (session is OptimisticCallSession) {
            scope.launch {
                delay(10000L)
                _sessions.update { current ->
                    if (current[session.id] === session) {
                        Log.w(TAG, "Optimistic session ${session.id} timed out. Removing.")
                        current.removing(session.id)
                    } else current
                }
            }
        }
    }

    fun removeSession(id: String) {
        Log.d(TAG, "removeSession: $id")
        _sessions.update { it.removing(id) }
    }

    fun getSession(id: String): CallSession? {
        return _sessions.value[id]
    }

    fun clear() {
        Log.d(TAG, "clear all sessions")
        _sessions.value = persistentMapOf()
    }
}
