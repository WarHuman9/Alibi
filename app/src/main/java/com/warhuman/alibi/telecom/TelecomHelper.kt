package com.warhuman.alibi.telecom

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.Settings
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.Manifest
import android.annotation.SuppressLint
import androidx.annotation.RequiresPermission
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.warhuman.alibi.telecom.TelecomConstants.SIMULATED_ACCOUNT_ID
import com.warhuman.alibi.telecom.TelecomConstants.SIMULATED_ACCOUNT_LABEL

/**
 * Helper class to manage system-level Telecom interactions.
 * Handles phone account registration, SIM discovery, and initiating simulated calls.
 */
class TelecomHelper(private val context: Context) {

    private val telecomManager = try {
        context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    } catch (_: Throwable) {
        null
    }
    private val telephonyManager = try {
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    } catch (_: Throwable) {
        null
    }
    private val connectivityManager = try {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    } catch (_: Throwable) {
        null
    }
    
    private val componentName by lazy { ComponentName(context.packageName, "com.warhuman.alibi.service.SimulatedConnectionService") }
    private val phoneAccountHandle by lazy { PhoneAccountHandle(componentName, SIMULATED_ACCOUNT_ID) }

    /**
     * Checks if Airplane Mode is currently active on the device.
     */
    fun isAirplaneModeOn(): Boolean {
        return try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Checks if a specific handle is valid and capable of placing a real hardware phone call.
     */
    @SuppressLint("MissingPermission")
    fun isRealCallCapable(handle: PhoneAccountHandle?): Boolean {
        if (isAirplaneModeOn() || telecomManager == null) return false
        return try {
            val accounts = telecomManager.callCapablePhoneAccounts
                .filter { it.componentName?.packageName != context.packageName }
            if (handle == null) {
                accounts.isNotEmpty()
            } else {
                accounts.any { it == handle || it.id == handle.id }
            }
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Reactive Flow that emits live active SIM accounts, automatically updating on
     * Airplane Mode changes, SIM card state changes, or PhoneAccount registration events.
     */
    val liveSimAccounts: Flow<List<SimAccount>> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                this@callbackFlow.launch(Dispatchers.IO) {
                    trySend(getCallCapableSimsSync())
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction("android.intent.action.SIM_STATE_CHANGED")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                addAction(TelecomManager.ACTION_PHONE_ACCOUNT_REGISTERED)
                addAction(TelecomManager.ACTION_PHONE_ACCOUNT_UNREGISTERED)
            }
        }

        try {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        } catch (_: Throwable) {
            // Receiver registration safety
        }

        launch(Dispatchers.IO) {
            trySend(getCallCapableSimsSync())
        }

        awaitClose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Throwable) {}
        }
    }

    @SuppressLint("MissingPermission")
    private fun getCallCapableSimsSync(): List<SimAccount> {
        if (isAirplaneModeOn() || !hasPhonePermissions() || telecomManager == null) {
            return emptyList()
        }
        return try {
            val accounts = telecomManager.callCapablePhoneAccounts
                .filter { it.componentName?.packageName != context.packageName }

            accounts.mapIndexedNotNull { index, handle ->
                val account = telecomManager.getPhoneAccount(handle) ?: return@mapIndexedNotNull null
                val resolvedLabel = resolveSimLabel(handle) ?: "SIM ${index + 1}"
                SimAccount(
                    handle = handle,
                    label = resolvedLabel,
                    address = account.address?.schemeSpecificPart
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Checks if a specific permission is granted.
     */
    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Checks if the app has the necessary phone-related permissions.
     */
    fun hasPhonePermissions(): Boolean {
        val hasState = hasPermission(Manifest.permission.READ_PHONE_STATE)
        val hasNumbers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            hasPermission(Manifest.permission.READ_PHONE_NUMBERS)
        } else true
        return hasState && hasNumbers
    }

    data class SimAccount(
        val handle: PhoneAccountHandle,
        val label: String,
        val address: String?,
    )

    /**
     * Resolves the device's system default SIM for placing phone calls.
     * 1. Checks TelecomManager.getDefaultOutgoingPhoneAccount(SCHEME_TEL).
     * 2. If null, falls back to single call-capable SIM card if exactly 1 SIM is inserted.
     * 3. Otherwise returns null (dual SIM with no system default or 0 SIMs).
     */
    @SuppressLint("MissingPermission")
    fun getDefaultCallingSimId(simAccounts: List<SimAccount> = getCallCapableSimsSync()): String? {
        val manager = telecomManager ?: throw IllegalStateException("TelecomManager unavailable")
        return resolveDefaultCallingSimId(
            simAccounts = simAccounts,
            loadDefaultOutgoingHandle = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    manager.getDefaultOutgoingPhoneAccount(PhoneAccount.SCHEME_TEL)
                } else {
                    null
                }
            }
        )
    }

    data class NetworkSnapshot(
        val isHdCapable: Boolean,
        val isWifiCallingActive: Boolean
    )

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.READ_PHONE_STATE)
    suspend fun getNetworkSnapshot(): NetworkSnapshot = withContext(Dispatchers.IO) {
        val hasPhoneState = hasPermission(Manifest.permission.READ_PHONE_STATE)
        
        // Fallback: If permission is missing or telephony hardware is absent
        if (!hasPhoneState || telephonyManager == null) {
            return@withContext NetworkSnapshot(isHdCapable = false, isWifiCallingActive = false)
        }

        val isHd = when (val networkType = telephonyManager.dataNetworkType) {
            TelephonyManager.NETWORK_TYPE_LTE, TelephonyManager.NETWORK_TYPE_IWLAN -> true
            else -> (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) && (networkType == TelephonyManager.NETWORK_TYPE_NR)
        }

        var isWifiCalling = false
        if (connectivityManager != null) {
            val activeNetwork = connectivityManager.activeNetwork
            val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
            if (capabilities != null) {
                if (telephonyManager.dataNetworkType == TelephonyManager.NETWORK_TYPE_IWLAN) {
                    isWifiCalling = true
                }
            }
        }

        NetworkSnapshot(isHdCapable = isHd, isWifiCallingActive = isWifiCalling)
    }

    /**
     * Robustly resolves a human-readable SIM label for a given PhoneAccountHandle.
     * Tier 1: System PhoneAccount.label (e.g. carrier name or system label)
     * Tier 2: Option A Relative Index Mapping (sorted by subId) -> "SIM 1", "SIM 2"
     * Tier 3: Formatted ID fallback ("SIM $id")
     */
    fun resolveSimLabel(handle: PhoneAccountHandle?, fallbackLabel: String? = null): String? {
        if (handle == null) return null
        val id = handle.id
        if (id.isBlank() || id == "SIMULATED_ACCOUNT" || id.startsWith("REAL_")) return null

        // Tier 1: Try system PhoneAccount.label
        var resolvedLabel: String? = null
        if (telecomManager != null) {
            try {
                @SuppressLint("MissingPermission")
                val account = telecomManager.getPhoneAccount(handle)
                resolvedLabel = account?.label?.toString()?.takeIf { 
                    it.isNotBlank() && it != "SIMULATED_ACCOUNT" && it != "Alibi Simulated" 
                }
            } catch (_: Throwable) {
                // Permission or system lookup failure
            }
        }

        if (resolvedLabel != null) return resolvedLabel

        // Tier 2: Option A Relative Index Mapping (0-based sort by numeric ID)
        if (telecomManager != null) {
            try {
                @SuppressLint("MissingPermission")
                val sortedAccounts = telecomManager.callCapablePhoneAccounts
                    .filter { it.componentName?.packageName != context.packageName }
                    .sortedWith(compareBy<PhoneAccountHandle> { it.id.toLongOrNull() ?: Long.MAX_VALUE }.thenBy { it.id })

                val index = sortedAccounts.indexOfFirst { it == handle || it.id == id }
                if (index >= 0) return "SIM ${index + 1}"
            } catch (_: Throwable) {
                // System lookup failure
            }
        }

        // Tier 3: Persisted fallback (when supplied) before raw formatted ID fallback
        return resolveSimLabelFallback(id, fallbackLabel)
    }

    @SuppressLint("MissingPermission")
    @RequiresPermission(allOf = [Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_PHONE_NUMBERS])
    suspend fun getCallCapableSims(): List<SimAccount> = withContext(Dispatchers.IO) {
        getCallCapableSimsSync()
    }

    @Suppress("DEPRECATION")
    suspend fun registerPhoneAccount() = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!hasPhonePermissions() || telecomManager == null) {
                Log.w(TAG, "registerPhoneAccount: Aborted due to missing phone permissions or hardware")
                return@withContext
            }

            try {
                // Master Level: Idempotent Registration
                // Check if account already exists with correct configuration
                val currentAccount = telecomManager.getPhoneAccount(phoneAccountHandle)
                
                val needsUpdate = (currentAccount == null) || 
                    (currentAccount.label != SIMULATED_ACCOUNT_LABEL) ||
                    (!currentAccount.hasCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED))

                if (needsUpdate) {
                    val phoneAccount = PhoneAccount.builder(phoneAccountHandle, SIMULATED_ACCOUNT_LABEL)
                        .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
                        .addSupportedUriScheme(PhoneAccount.SCHEME_TEL)
                        .build()
                    
                    telecomManager.registerPhoneAccount(phoneAccount)
                    Log.d(TAG, "Idempotent registration: PhoneAccount created/updated")
                } else {
                    Log.d(TAG, "Idempotent registration: Account already valid, skipping")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to register PhoneAccount", e)
            }
        }
    }

    /**
     * Verifies if the simulated account is currently recognized and enabled by the system.
     */
    suspend fun isAccountRegistered(): Boolean = withContext(Dispatchers.IO) {
        if (!hasPhonePermissions() || telecomManager == null) return@withContext false
        try {
            val account = telecomManager.getPhoneAccount(phoneAccountHandle)
            account != null && account.isEnabled
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Purges legacy account IDs from the system registry.
     * This is intended to be called when the app is granted the Default Dialer role.
     */
    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.READ_PHONE_STATE)
    suspend fun cleanupLegacyAccounts() = withContext(Dispatchers.IO) {
        if (!hasPermission(Manifest.permission.READ_PHONE_STATE) || telecomManager == null) {
            Log.w(TAG, "Cleanup skipped: Missing READ_PHONE_STATE or hardware absent")
            return@withContext
        }

        try {
            val handles = telecomManager.callCapablePhoneAccounts
            var cleanupCount = 0
            
            handles.forEach { handle ->
                // Safety Guard: Only touch accounts belonging to OUR package
                if (handle.componentName?.packageName == context.packageName) {
                    // Purge if ID is in legacy list OR if it's not our stable ID
                    val isLegacy = TelecomConstants.LEGACY_ACCOUNT_IDS.contains(handle.id)
                    val isNotStable = handle.id != SIMULATED_ACCOUNT_ID
                    
                    if (isLegacy || isNotStable) {
                        telecomManager.unregisterPhoneAccount(handle)
                        cleanupCount++
                        Log.d(TAG, "Purged legacy account: ${handle.id}")
                    }
                }
            }
            if (cleanupCount > 0) Log.i(TAG, "Cleanup complete. Removed $cleanupCount ghost accounts.")
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException during legacy account cleanup: Permission might have been revoked mid-execution", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error during legacy account cleanup", e)
        }
    }

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.READ_PHONE_STATE)
    suspend fun startIncomingCall(
        phoneNumber: String,
        callType: Int = CallLog.Calls.INCOMING_TYPE,
        customStartTime: Long? = null,
        durationSeconds: Long? = null,
        mimicSimHandle: PhoneAccountHandle? = null,
        features: Int = 0,
        callerDisplayName: String? = null
    ): String? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (telecomManager == null) {
                Log.e(TAG, "startIncomingCall: Aborted - Telecom hardware absent")
                return@withContext null
            }

            val request = SimulatedCallRequest(
                phoneNumber = phoneNumber,
                direction = callType,
                startTime = customStartTime,
                duration = durationSeconds,
                simHandle = mimicSimHandle,
                features = features,
                autoAnswerDelay = 0,
                callerDisplayName = callerDisplayName
            )
            
            // Task 22: Atomic Metadata Injection
            CallStateManager.setSimulatedCallActive(request)
            
            val extras = request.toBundle().apply {
                putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, phoneAccountHandle)
                putParcelable(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS, Uri.fromParts("tel", phoneNumber, null))
            }
            
            try {
                telecomManager.addNewIncomingCall(phoneAccountHandle, extras)
                request.alibiId
            } catch (e: Exception) {
                Log.e(TAG, "Failed to add incoming call", e)
                // Cleanup optimistic call on failure
                CallStateManager.removeCall(request.alibiId)
                null
            }
        } else {
            null
        }
    }

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.CALL_PHONE)
    suspend fun startOutgoingCall(
        phoneNumber: String,
        autoAnswerDelay: Int = 0,
        customStartTime: Long? = null,
        durationSeconds: Long? = null,
        mimicSimHandle: PhoneAccountHandle? = null,
        features: Int = 0,
        callerDisplayName: String? = null
    ): String? = withContext(Dispatchers.IO) {
        if (telecomManager == null) {
            Log.e(TAG, "startOutgoingCall: Aborted - Telecom hardware absent")
            return@withContext null
        }

        val request = SimulatedCallRequest(
            phoneNumber = phoneNumber,
            direction = CallLog.Calls.OUTGOING_TYPE,
            startTime = customStartTime,
            duration = durationSeconds,
            simHandle = mimicSimHandle,
            features = features,
            autoAnswerDelay = autoAnswerDelay,
            callerDisplayName = callerDisplayName
        )
        
        // Task 22: Atomic Metadata Injection
        CallStateManager.setSimulatedCallActive(request)

        val extras = request.toBundle().apply {
            putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, phoneAccountHandle)
        }
        
        // Duplicate for OEMs (Samsung/Pixel) that look in nested bundle
        val outgoingExtras = Bundle().apply {
            putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, phoneAccountHandle)
            putAll(request.toBundle())
        }
        extras.putBundle(TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS, outgoingExtras)

        val uri = Uri.fromParts("tel", phoneNumber, null)
        try {
            if (hasPermission(Manifest.permission.CALL_PHONE)) {
                Log.d(TAG, "Placing simulated outgoing call via: $SIMULATED_ACCOUNT_ID")
                telecomManager.placeCall(uri, extras)
                request.alibiId
            } else {
                Log.e(TAG, "Missing CALL_PHONE permission for outgoing call")
                // Cleanup optimistic call on permission failure
                CallStateManager.removeCall(request.alibiId)
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to place outgoing call", e)
            // Task 15: Cleanup optimistic call on failure
            CallStateManager.removeCall(request.alibiId)
            null
        }
    }

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.CALL_PHONE)
    suspend fun placeRealCall(phoneNumber: String, simHandle: PhoneAccountHandle? = null, callId: String? = null) = withContext(Dispatchers.IO) {
        if (telecomManager == null) {
            Log.e(TAG, "placeRealCall: Aborted - Telecom hardware absent")
            return@withContext
        }

        val uri = Uri.fromParts("tel", phoneNumber, null)
        val extras = Bundle().apply {
            simHandle?.let {
                putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it)
            }
            callId?.let {
                putString(TelecomConstants.EXTRA_ALIBI_CALL_ID, it)
            }
        }
        try {
            if (hasPermission(Manifest.permission.CALL_PHONE)) {
                telecomManager.placeCall(uri, extras)
            } else {
                Log.e(TAG, "Missing CALL_PHONE permission for real call")
                throw SecurityException("Missing CALL_PHONE permission for real call")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to place real call", e)
            throw e
        }
    }

    companion object {
        private const val TAG = "TelecomHelper"
    }
}

internal fun resolveDefaultCallingSimId(
    simAccounts: List<TelecomHelper.SimAccount>,
    loadDefaultOutgoingHandle: () -> PhoneAccountHandle?,
    matchesHandle: (TelecomHelper.SimAccount, PhoneAccountHandle) -> Boolean = { account, defaultHandle ->
        account.handle == defaultHandle
    },
    simIdOf: (TelecomHelper.SimAccount) -> String? = { it.handle.id }
): String? {
    if (simAccounts.isEmpty()) return null
    val defaultAccountHandle = loadDefaultOutgoingHandle()
    if (defaultAccountHandle != null) {
        val matched = simAccounts.find { matchesHandle(it, defaultAccountHandle) }
        if (matched != null) {
            return simIdOf(matched)
        }
    }

    if (simAccounts.size == 1) {
        return simIdOf(simAccounts.first())
    }

    return null
}

internal fun resolveSimLabelFallback(id: String, fallbackLabel: String?): String {
    if (!fallbackLabel.isNullOrBlank()) return fallbackLabel
    return when {
        id.all { char -> char.isDigit() } -> "SIM $id"
        else -> id
    }
}
