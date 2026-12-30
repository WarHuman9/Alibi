package com.warhuman.alibi.telecom

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Thread-safe preferences manager for app-wide settings.
 * Operates on [Dispatchers.IO] and exposes reactive [StateFlow] streams.
 */
class AppPreferences private constructor(context: Context) {

    private val prefs: SharedPreferences = (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    // 1. Theme Mode: 0 = System Default, 1 = Force Light, 2 = Force Dark
    private val _themeMode = MutableStateFlow(prefs.getInt(KEY_THEME_MODE, 0))
    val themeMode: StateFlow<Int> = _themeMode.asStateFlow()

    // 2. Preferred SIM ID: hidden fresh-install "AUTOMATIC", "ASK_EACH_TIME", or dynamic PhoneAccountHandle.id
    private val _preferredSimId = MutableStateFlow(prefs.getString(KEY_PREFERRED_SIM_ID, AUTOMATIC) ?: AUTOMATIC)
    val preferredSimId: StateFlow<String> = _preferredSimId.asStateFlow()

    // Backward compatibility helper: 0 = ASK_EACH_TIME, 1 = Specific SIM / pending AUTOMATIC
    private val _preferredSimMode = MutableStateFlow(simModeFor(_preferredSimId.value))
    val preferredSimMode: StateFlow<Int> = _preferredSimMode.asStateFlow()

    // 3. Deep-Link Target: 0 = DIALPAD, 1 = SETUP_SCREEN, 2 = SEARCH_BAR, 3 = CONTACT_PROFILE
    private val _deepLinkTarget = MutableStateFlow(prefs.getInt(KEY_DEEP_LINK_TARGET, 0))
    val deepLinkTarget: StateFlow<Int> = _deepLinkTarget.asStateFlow()

    // 4. Proximity Sensor Enabled
    private val _proximityEnabled = MutableStateFlow(prefs.getBoolean(KEY_PROXIMITY_ENABLED, true))
    val proximityEnabled: StateFlow<Boolean> = _proximityEnabled.asStateFlow()

    // 5. Cloaking Watchdog Protection Enabled
    private val _cloakingEnabled = MutableStateFlow(prefs.getBoolean(KEY_CLOAKING_ENABLED, true))
    val cloakingEnabled: StateFlow<Boolean> = _cloakingEnabled.asStateFlow()

    // 6. Cloaking Timing Seconds (Default: 40)
    private val _cloakingTimingSeconds = MutableStateFlow(prefs.getInt(KEY_CLOAKING_TIMING, 40))
    val cloakingTimingSeconds: StateFlow<Int> = _cloakingTimingSeconds.asStateFlow()

    // 7. Active Call Screen Style: 0 = GRADIENT, 1 = DARK, 2 = MINIMAL
    private val _callScreenStyle = MutableStateFlow(prefs.getInt(KEY_CALL_SCREEN_STYLE, 0))
    val callScreenStyle: StateFlow<Int> = _callScreenStyle.asStateFlow()

    // 8. Acknowledged Device-Specific Setup Guides
    private val _acknowledgedSetupGuides = MutableStateFlow(loadAcknowledgedSetupGuides())
    val acknowledgedSetupGuides: StateFlow<Set<String>> = _acknowledgedSetupGuides.asStateFlow()

    // 9. Per-step tap counts for Device-Specific Setup fallback feedback
    private val _setupStepAttempts = MutableStateFlow(loadSetupStepAttempts())
    val setupStepAttempts: StateFlow<Map<String, Int>> = _setupStepAttempts.asStateFlow()

    fun setThemeMode(mode: Int) {
        _themeMode.value = mode
        scope.launch { prefs.edit { putInt(KEY_THEME_MODE, mode) } }
    }

    private val preferredSimLock = Any()
    private val preferredSimPersistenceLock = Any()
    private var preferredSimVersion: Long = 0L

    fun getPreferredSimVersion(): Long = synchronized(preferredSimLock) { preferredSimVersion }

    fun setPreferredSimId(simId: String) {
        synchronized(preferredSimLock) {
            preferredSimVersion++
            _preferredSimId.value = simId
            _preferredSimMode.value = simModeFor(simId)
        }
        persistPreferredSimId()
    }

    /**
     * Updates `preferredSimId` and executes [persistHandle] atomically with respect to
     * [persistSimHandleIfVersionMatches] so stale background seeding writes cannot overwrite
     * a newer user selection. Lock ordering is always
     * `preferredSimPersistenceLock -> preferredSimLock`, and [preferredSimLock] is never held
     * while [persistHandle] runs.
     */
    fun setPreferredSimIdAndPersistHandle(simId: String, persistHandle: () -> Unit) {
        synchronized(preferredSimPersistenceLock) {
            setPreferredSimId(simId)
            persistHandle()
        }
    }

    /**
     * Executes [action] only if `preferredSimVersion` still matches [expectedVersion],
     * serialized against [setPreferredSimIdAndPersistHandle].
     */
    fun persistSimHandleIfVersionMatches(expectedVersion: Long, action: () -> Unit): Boolean {
        return synchronized(preferredSimPersistenceLock) {
            if (getPreferredSimVersion() == expectedVersion) {
                action()
                true
            } else {
                false
            }
        }
    }

    fun compareAndSetPreferredSimId(
        expectedSimId: String,
        newSimId: String,
        expectedVersion: Long? = null
    ): Boolean = compareAndSetPreferredSimIdVersion(expectedSimId, newSimId, expectedVersion) != null

    /**
     * Atomically transitions `preferredSimId` when current value (and optional [expectedVersion])
     * matches, returning the new monotonic version on success or `null` if the CAS failed.
     * Never invokes external callbacks while holding [preferredSimLock].
     */
    fun compareAndSetPreferredSimIdVersion(
        expectedSimId: String,
        newSimId: String,
        expectedVersion: Long? = null
    ): Long? {
        val committedVersion = synchronized(preferredSimLock) {
            if (_preferredSimId.value == expectedSimId &&
                (expectedVersion == null || preferredSimVersion == expectedVersion)
            ) {
                preferredSimVersion++
                _preferredSimId.value = newSimId
                _preferredSimMode.value = simModeFor(newSimId)
                preferredSimVersion
            } else {
                null
            }
        }
        if (committedVersion != null) {
            persistPreferredSimId()
        }
        return committedVersion
    }

    private fun persistPreferredSimId() {
        scope.launch {
            synchronized(preferredSimLock) {
                prefs.edit { putString(KEY_PREFERRED_SIM_ID, _preferredSimId.value) }
            }
        }
    }

    private fun simModeFor(simId: String): Int = if (simId == ASK_EACH_TIME) 0 else 1

    fun setPreferredSimMode(mode: Int) {
        if (mode == 0) {
            setPreferredSimId(ASK_EACH_TIME)
        }
    }

    fun isAskEachTime(): Boolean = _preferredSimId.value == ASK_EACH_TIME

    fun isAutomaticSim(): Boolean = _preferredSimId.value == AUTOMATIC

    fun setDeepLinkTarget(target: Int) {
        _deepLinkTarget.value = target
        scope.launch { prefs.edit { putInt(KEY_DEEP_LINK_TARGET, target) } }
    }

    fun setProximityEnabled(enabled: Boolean) {
        _proximityEnabled.value = enabled
        scope.launch { prefs.edit { putBoolean(KEY_PROXIMITY_ENABLED, enabled) } }
    }

    fun setCloakingEnabled(enabled: Boolean) {
        _cloakingEnabled.value = enabled
        scope.launch { prefs.edit { putBoolean(KEY_CLOAKING_ENABLED, enabled) } }
    }

    fun setCloakingTimingSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(5, 300)
        _cloakingTimingSeconds.value = clamped
        scope.launch { prefs.edit { putInt(KEY_CLOAKING_TIMING, clamped) } }
    }

    fun setCallScreenStyle(style: Int) {
        _callScreenStyle.value = style
        scope.launch { prefs.edit { putInt(KEY_CALL_SCREEN_STYLE, style) } }
    }

    fun isSetupGuideAcknowledged(guideId: String): Boolean {
        return _acknowledgedSetupGuides.value.contains(guideId)
    }

    private val setupGuidesLock = Any()
    private val setupStepAttemptsLock = Any()

    fun acknowledgeSetupGuide(guideId: String) {
        _acknowledgedSetupGuides.update { it + guideId }
        scope.launch {
            synchronized(setupGuidesLock) {
                prefs.edit {
                    putStringSet(KEY_ACKNOWLEDGED_SETUP_GUIDES, HashSet(_acknowledgedSetupGuides.value))
                }
            }
        }
    }

    fun recordSetupStepAttempt(stepId: String) {
        _setupStepAttempts.update { current ->
            current + (stepId to ((current[stepId] ?: 0) + 1))
        }
        scope.launch {
            synchronized(setupStepAttemptsLock) {
                val encoded = _setupStepAttempts.value.entries
                    .mapTo(HashSet()) { (id, count) -> "$id:$count" }
                prefs.edit {
                    putStringSet(KEY_SETUP_STEP_ATTEMPTS, encoded)
                }
            }
        }
    }

    private fun loadSetupStepAttempts(): Map<String, Int> {
        val raw = prefs.getStringSet(KEY_SETUP_STEP_ATTEMPTS, null) ?: return emptyMap()
        return buildMap {
            raw.forEach { entry ->
                val separator = entry.lastIndexOf(':')
                if (separator > 0 && separator < entry.lastIndex) {
                    val id = entry.substring(0, separator)
                    val count = entry.substring(separator + 1).toIntOrNull()
                    if (count != null && count > 0) {
                        val existing = get(id)
                        if (existing == null || count > existing) {
                            put(id, count)
                        }
                    }
                }
            }
        }
    }

    private fun loadAcknowledgedSetupGuides(): Set<String> {
        return prefs.getStringSet(KEY_ACKNOWLEDGED_SETUP_GUIDES, null)?.toSet() ?: emptySet()
    }

    // Consecutive SIM tracking for smart default suggestion
    private var lastSimId: String? = prefs.getString(KEY_LAST_SIM_ID, null)
    private var consecutiveCount: Int = prefs.getInt(KEY_CONSECUTIVE_SIM_COUNT, 0)

    fun recordOutgoingSimUsage(simId: String) {
        if (simId == lastSimId) {
            consecutiveCount++
        } else {
            lastSimId = simId
            consecutiveCount = 1
        }
        scope.launch {
            prefs.edit {
                putString(KEY_LAST_SIM_ID, simId)
                putInt(KEY_CONSECUTIVE_SIM_COUNT, consecutiveCount)
            }
        }
    }

    fun getSuggestedDefaultSimId(): String? {
        return if (consecutiveCount >= 3) lastSimId else null
    }

    fun resetConsecutiveSimUsage() {
        consecutiveCount = 0
        lastSimId = null
        scope.launch {
            prefs.edit {
                remove(KEY_LAST_SIM_ID)
                remove(KEY_CONSECUTIVE_SIM_COUNT)
            }
        }
    }

    companion object {
        const val AUTOMATIC = "AUTOMATIC"
        const val ASK_EACH_TIME = "ASK_EACH_TIME"
        private const val PREFS_NAME = "alibi_app_preferences"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_PREFERRED_SIM_ID = "preferred_sim_id"
        private const val KEY_DEEP_LINK_TARGET = "deep_link_target"
        private const val KEY_PROXIMITY_ENABLED = "proximity_enabled"
        private const val KEY_CLOAKING_ENABLED = "cloaking_enabled"
        private const val KEY_CLOAKING_TIMING = "cloaking_timing"
        private const val KEY_CALL_SCREEN_STYLE = "call_screen_style"
        private const val KEY_LAST_SIM_ID = "last_sim_id"
        private const val KEY_CONSECUTIVE_SIM_COUNT = "consecutive_sim_count"
        private const val KEY_ACKNOWLEDGED_SETUP_GUIDES = "acknowledged_setup_guides"
        private const val KEY_SETUP_STEP_ATTEMPTS = "setup_step_attempts"

        @Volatile
        private var INSTANCE: AppPreferences? = null

        fun getInstance(context: Context): AppPreferences {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppPreferences(context.applicationContext ?: context).also { INSTANCE = it }
            }
        }

        internal fun createForTesting(context: Context): AppPreferences = AppPreferences(context)
    }
}
