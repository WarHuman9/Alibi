package com.warhuman.alibi.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.PhoneAccountHandle
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.warhuman.alibi.telecom.AppPreferences
import com.warhuman.alibi.telecom.TelecomHelper
import com.warhuman.alibi.telecom.TelecomPrefs
import com.warhuman.alibi.util.RoleHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds

data class SystemStatus(
    val isDialerRoleHeld: Boolean = false,
    val isCallLogGranted: Boolean = false,
    val isNotificationsGranted: Boolean = false,
    val isFullScreenIntentGranted: Boolean = false,
    val isPhonePermissionsGranted: Boolean = false,
    val isContactsPermissionGranted: Boolean = false,
    val isCallPermissionGranted: Boolean = false,
    val isRegistryWarmedUp: Boolean = false,
    val isRepairing: Boolean = false,
    val isLegacyCleanedUp: Boolean = false,
    val isDetectingDefaultSim: Boolean = false,
    val isStatusInitialized: Boolean = false,
) {
    val isFullyIntegrated: Boolean
        get() = isDialerRoleHeld && isCallLogGranted && isNotificationsGranted && isFullScreenIntentGranted && isRegistryWarmedUp
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val context = getApplication<Application>()
    private val telecomHelper = TelecomHelper(context)
    private val telecomPrefs = TelecomPrefs(context)
    private val appPrefs = AppPreferences.getInstance(context)
    private val seedSimMutex = Mutex()

    private val _systemStatus = MutableStateFlow(SystemStatus())
    val systemStatus = _systemStatus.asStateFlow()

    private val _deeplinkNumber = MutableStateFlow<String?>(null)
    val deeplinkNumber = _deeplinkNumber.asStateFlow()

    init {
        // Initial registration attempt on background thread to keep Main thread frame budget clean
        viewModelScope.launch(Dispatchers.IO) {
            telecomHelper.registerPhoneAccount()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun seedSimPrefsIfNeeded() {
        seedAutomaticSimPreference(
            seedSimMutex = seedSimMutex,
            appPrefs = appPrefs,
            onDetectingChanged = { detecting ->
                _systemStatus.update { it.copy(isDetectingDefaultSim = detecting) }
            },
            loadCallCapableSims = { telecomHelper.getCallCapableSims() },
            resolveDefaultSimId = { simAccounts -> telecomHelper.getDefaultCallingSimId(simAccounts) },
            persistSimHandle = { handle, label, persistIfCurrent ->
                persistIfCurrent {
                    telecomPrefs.setPersistedSimHandle(handle, label)
                }
            }
        )
    }

    fun retryAutomaticSimDetection() {
        if (!appPrefs.isAutomaticSim() || !_systemStatus.value.isPhonePermissionsGranted) return
        viewModelScope.launch {
            seedSimPrefsIfNeeded()
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshStatus() {
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) {
                val isRoleHeld = RoleHelper.isDialerRoleHeld(context)
                val isCallLogGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
                val isNotificationsGranted = if (Build.VERSION.SDK_INT >= 33) {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                } else true
                
                val hasPhoneState = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
                val hasPhoneNumbers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_NUMBERS) == PackageManager.PERMISSION_GRANTED
                } else true
                val isPhoneGranted = hasPhoneState && hasPhoneNumbers
                
                val isContactsGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
                val isCallPermissionGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

                val isFsiGranted = RoleHelper.canUseFullScreenIntent(context)
                val isWarmedUp = telecomHelper.isAccountRegistered()
                
                _systemStatus.update { current ->
                    current.copy(
                        isDialerRoleHeld = isRoleHeld,
                        isCallLogGranted = isCallLogGranted,
                        isNotificationsGranted = isNotificationsGranted,
                        isFullScreenIntentGranted = isFsiGranted,
                        isPhonePermissionsGranted = isPhoneGranted,
                        isContactsPermissionGranted = isContactsGranted,
                        isCallPermissionGranted = isCallPermissionGranted,
                        isRegistryWarmedUp = isWarmedUp,
                        isStatusInitialized = true
                    )
                }
                return@withContext _systemStatus.value
            }

            if (status.isPhonePermissionsGranted) {
                seedSimPrefsIfNeeded()
            }

            if (status.isDialerRoleHeld) {
                telecomHelper.cleanupLegacyAccounts()
            }
        }
    }

    fun triggerRepair() {
        if (_systemStatus.value.isRepairing) return
        
        _systemStatus.update { it.copy(isRepairing = true) }
        
        viewModelScope.launch {
            try {
                repeat(15) {
                    telecomHelper.registerPhoneAccount()
                    val isWarmed = telecomHelper.isAccountRegistered()
                    if (isWarmed) {
                        _systemStatus.update { it.copy(isRegistryWarmedUp = true, isRepairing = false) }
                        return@launch
                    }
                    delay(1.seconds)
                }
            } finally {
                _systemStatus.update { it.copy(isRepairing = false) }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun updateRoleStatus(isHeld: Boolean) {
        _systemStatus.update { it.copy(isDialerRoleHeld = isHeld) }
        if (isHeld) {
            viewModelScope.launch {
                telecomHelper.cleanupLegacyAccounts()
                if (_systemStatus.value.isPhonePermissionsGranted) {
                    seedSimPrefsIfNeeded()
                }
            }
        }
    }

    fun updatePhonePermissionsStatus(isGranted: Boolean) {
        _systemStatus.update { it.copy(isPhonePermissionsGranted = isGranted) }
        if (isGranted) {
            viewModelScope.launch {
                telecomHelper.registerPhoneAccount()
                seedSimPrefsIfNeeded()
            }
        }
    }

    fun updateContactsPermissionStatus(isGranted: Boolean) {
        _systemStatus.update { it.copy(isContactsPermissionGranted = isGranted) }
    }

    fun updateCallPermissionStatus(isGranted: Boolean) {
        _systemStatus.update { it.copy(isCallPermissionGranted = isGranted) }
    }

    fun updateCallLogPermissionStatus(isGranted: Boolean) {
        _systemStatus.update { it.copy(isCallLogGranted = isGranted) }
    }

    fun updateNotificationsPermissionStatus(isGranted: Boolean) {
        _systemStatus.update { it.copy(isNotificationsGranted = isGranted) }
    }

    fun onTelecomInitialization() {
        viewModelScope.launch {
            telecomHelper.registerPhoneAccount()
        }
    }
    
    @SuppressLint("MissingPermission")
    fun cleanupLegacy() {
        if (_systemStatus.value.isLegacyCleanedUp) return
        
        viewModelScope.launch {
            telecomHelper.cleanupLegacyAccounts()
            _systemStatus.update { it.copy(isLegacyCleanedUp = true) }
        }
    }

    fun onDeeplinkReceived(number: String) {
        _deeplinkNumber.value = number
    }

    fun consumeDeeplink() {
        _deeplinkNumber.value = null
    }
}

internal suspend fun seedAutomaticSimPreference(
    seedSimMutex: Mutex,
    appPrefs: AppPreferences,
    onDetectingChanged: (Boolean) -> Unit,
    loadCallCapableSims: suspend () -> List<TelecomHelper.SimAccount>,
    resolveDefaultSimId: (List<TelecomHelper.SimAccount>) -> String?,
    persistSimHandle: (PhoneAccountHandle?, String?, persistIfCurrent: (() -> Unit) -> Boolean) -> Unit,
    simIdOf: (TelecomHelper.SimAccount) -> String? = { it.handle.id },
    dispatcher: CoroutineDispatcher = Dispatchers.IO
) = withContext(dispatcher) {
    seedSimMutex.withLock {
        if (!appPrefs.isAutomaticSim()) return@withLock
        var emittedDetecting = false
        try {
            val simAccounts = loadCallCapableSims()
            if (simAccounts.isEmpty()) return@withLock
            onDetectingChanged(true)
            emittedDetecting = true

            val detectedDefaultId = resolveDefaultSimId(simAccounts)
            ensureActive()
            val matchedSim = detectedDefaultId?.let { id ->
                simAccounts.find { simIdOf(it) == id }
            }

            val targetId: String
            val targetHandle: PhoneAccountHandle?
            val targetLabel: String?
            if (matchedSim != null) {
                targetId = simIdOf(matchedSim) ?: return@withLock
                targetHandle = matchedSim.handle
                targetLabel = matchedSim.label
            } else {
                targetId = AppPreferences.ASK_EACH_TIME
                targetHandle = null
                targetLabel = null
            }

            val committedVersion = appPrefs.compareAndSetPreferredSimIdVersion(
                expectedSimId = AppPreferences.AUTOMATIC,
                newSimId = targetId
            ) ?: return@withLock

            val persistIfCurrent: (() -> Unit) -> Boolean = { action ->
                appPrefs.persistSimHandleIfVersionMatches(committedVersion, action)
            }
            try {
                persistSimHandle(targetHandle, targetLabel, persistIfCurrent)
            } catch (t: Throwable) {
                appPrefs.compareAndSetPreferredSimId(
                    expectedSimId = targetId,
                    newSimId = AppPreferences.AUTOMATIC,
                    expectedVersion = committedVersion
                )
                throw t
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Keep AUTOMATIC so detection retries when permissions or system state resolve
        } finally {
            if (emittedDetecting) {
                onDetectingChanged(false)
            }
        }
    }
}
