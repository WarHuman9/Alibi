package com.warhuman.alibi.util

import android.os.Handler
import android.os.Looper
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.util.Log
import com.warhuman.alibi.telecom.CallStateManager

/**
 * Handles audio route management (earpiece/speaker) for calls.
 * Task 10: Decoupled from CallService.
 */
class CallAudioRouteManager(private val service: InCallService) {
    private val TAG = "CallAudioRouteManager"
    private val mainHandler = Handler(Looper.getMainLooper())

    fun setSpeaker(enabled: Boolean) {
        try {
            clearPendingTransitions()
            Log.d(TAG, "Setting speaker: $enabled")
            @Suppress("DEPRECATION")
            service.setAudioRoute(if (enabled) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set speaker route", e)
        }
    }

    fun setMuted(muted: Boolean) {
        try {
            Log.d(TAG, "Setting mute: $muted")
            service.setMuted(muted)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set muted state", e)
        }
    }

    /**
     * Schedules a delayed switch to earpiece for real calls.
     * This is often needed because the system might take a moment to stabilize the audio path.
     */
    fun scheduleEarpieceTransition(delayMillis: Long = 200) {
        clearPendingTransitions()
        Log.d(TAG, "Scheduling audio route to EARPIECE in ${delayMillis}ms.")
        mainHandler.postDelayed({
            try {
                if (!CallStateManager.isSpeakerOn.value) {
                    @Suppress("DEPRECATION")
                    service.setAudioRoute(CallAudioState.ROUTE_EARPIECE)
                    Log.d(TAG, "Delayed audio route set to EARPIECE.")
                } else {
                    Log.d(TAG, "Skipped delayed earpiece transition: Speaker is enabled by user.")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to set audio route in delayed handler", e)
            }
        }, delayMillis)
    }

    fun clearPendingTransitions() {
        mainHandler.removeCallbacksAndMessages(null)
    }
}
