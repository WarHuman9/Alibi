package com.warhuman.alibi.ui

import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.telecom.PhoneAccountHandle
import com.warhuman.alibi.telecom.AppPreferences
import com.warhuman.alibi.telecom.TelecomHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.IdentityHashMap

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelSimSeedingTest {

    private fun fakeContext(prefs: SharedPreferences): Context = object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
    }

    private fun sim(id: String, label: String): Pair<String, TelecomHelper.SimAccount> {
        val handle = PhoneAccountHandle(ComponentName("com.warhuman.alibi", "CallService"), id)
        return id to TelecomHelper.SimAccount(handle = handle, label = label, address = null)
    }

    @Test
    fun seedAutomaticSimPreference_singleSimSelectsAndPersistsIt() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val appPrefs = AppPreferences.createForTesting(fakeContext(InMemorySharedPreferences()))
        val detectingEvents = mutableListOf<Boolean>()
        var persisted: Pair<PhoneAccountHandle?, String?>? = null
        val (id1, sim1) = sim("sim_1", "SIM 1")
        val ids = IdentityHashMap<TelecomHelper.SimAccount, String>().apply { put(sim1, id1) }

        seedAutomaticSimPreference(
            seedSimMutex = Mutex(),
            appPrefs = appPrefs,
            onDetectingChanged = { detectingEvents.add(it) },
            loadCallCapableSims = { listOf(sim1) },
            resolveDefaultSimId = { "sim_1" },
            persistSimHandle = { handle, label, persistIfCurrent ->
                persistIfCurrent { persisted = handle to label }
            },
            simIdOf = { ids[it] },
            dispatcher = dispatcher
        )

        assertEquals("sim_1", appPrefs.preferredSimId.value)
        assertEquals(1, appPrefs.preferredSimMode.value)
        assertSame(sim1.handle, persisted?.first)
        assertEquals("SIM 1", persisted?.second)
        assertEquals(listOf(true, false), detectingEvents)
    }

    @Test
    fun seedAutomaticSimPreference_dualSimWithDefaultSelectsMatchedSim() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val appPrefs = AppPreferences.createForTesting(fakeContext(InMemorySharedPreferences()))
        var persisted: Pair<PhoneAccountHandle?, String?>? = null
        val (id1, sim1) = sim("sim_1", "SIM 1")
        val (id2, sim2) = sim("sim_2", "SIM 2")
        val ids = IdentityHashMap<TelecomHelper.SimAccount, String>().apply {
            put(sim1, id1)
            put(sim2, id2)
        }

        seedAutomaticSimPreference(
            seedSimMutex = Mutex(),
            appPrefs = appPrefs,
            onDetectingChanged = {},
            loadCallCapableSims = { listOf(sim1, sim2) },
            resolveDefaultSimId = { "sim_2" },
            persistSimHandle = { handle, label, persistIfCurrent ->
                persistIfCurrent { persisted = handle to label }
            },
            simIdOf = { ids[it] },
            dispatcher = dispatcher
        )

        assertEquals("sim_2", appPrefs.preferredSimId.value)
        assertSame(sim2.handle, persisted?.first)
        assertEquals("SIM 2", persisted?.second)
    }

    @Test
    fun seedAutomaticSimPreference_dualSimWithoutDefaultFallsBackToAskEachTimeAndClearsHandle() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val appPrefs = AppPreferences.createForTesting(fakeContext(InMemorySharedPreferences()))
        var persistCalled = false
        val (_, staleSim) = sim("stale", "Stale")
        var persistedHandle: PhoneAccountHandle? = staleSim.handle
        var persistedLabel: String? = "Stale"
        val (id1, sim1) = sim("sim_1", "SIM 1")
        val (id2, sim2) = sim("sim_2", "SIM 2")
        val ids = IdentityHashMap<TelecomHelper.SimAccount, String>().apply {
            put(sim1, id1)
            put(sim2, id2)
        }

        seedAutomaticSimPreference(
            seedSimMutex = Mutex(),
            appPrefs = appPrefs,
            onDetectingChanged = {},
            loadCallCapableSims = { listOf(sim1, sim2) },
            resolveDefaultSimId = { null },
            persistSimHandle = { handle, label, persistIfCurrent ->
                persistIfCurrent {
                    persistCalled = true
                    persistedHandle = handle
                    persistedLabel = label
                }
            },
            simIdOf = { ids[it] },
            dispatcher = dispatcher
        )

        assertEquals(AppPreferences.ASK_EACH_TIME, appPrefs.preferredSimId.value)
        assertEquals(0, appPrefs.preferredSimMode.value)
        assertTrue(persistCalled)
        assertNull(persistedHandle)
        assertNull(persistedLabel)
    }

    @Test
    fun seedAutomaticSimPreference_emptySimsKeepsAutomaticAndSkipsDetectingFlash() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val appPrefs = AppPreferences.createForTesting(fakeContext(InMemorySharedPreferences()))
        val detectingEvents = mutableListOf<Boolean>()
        var persistCalled = false

        seedAutomaticSimPreference(
            seedSimMutex = Mutex(),
            appPrefs = appPrefs,
            onDetectingChanged = { detectingEvents.add(it) },
            loadCallCapableSims = { emptyList() },
            resolveDefaultSimId = { "sim_1" },
            persistSimHandle = { _, _, _ -> persistCalled = true },
            dispatcher = dispatcher
        )

        assertTrue(appPrefs.isAutomaticSim())
        assertFalse(persistCalled)
        assertTrue(detectingEvents.isEmpty())
    }

    @Test
    fun seedAutomaticSimPreference_lookupExceptionKeepsAutomaticWithoutDetectingFlash() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val appPrefs = AppPreferences.createForTesting(fakeContext(InMemorySharedPreferences()))
        val detectingEvents = mutableListOf<Boolean>()

        seedAutomaticSimPreference(
            seedSimMutex = Mutex(),
            appPrefs = appPrefs,
            onDetectingChanged = { detectingEvents.add(it) },
            loadCallCapableSims = { throw RuntimeException("Binder failure") },
            resolveDefaultSimId = { null },
            persistSimHandle = { _, _, _ -> },
            dispatcher = dispatcher
        )

        assertTrue(appPrefs.isAutomaticSim())
        assertTrue(detectingEvents.isEmpty())
    }

    @Test
    fun seedAutomaticSimPreference_defaultSimResolverExceptionKeepsAutomaticAndResetsDetectingFlag() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val appPrefs = AppPreferences.createForTesting(fakeContext(InMemorySharedPreferences()))
        val detectingEvents = mutableListOf<Boolean>()
        var persistCalled = false
        val (id1, sim1) = sim("sim_1", "SIM 1")
        val ids = IdentityHashMap<TelecomHelper.SimAccount, String>().apply { put(sim1, id1) }

        seedAutomaticSimPreference(
            seedSimMutex = Mutex(),
            appPrefs = appPrefs,
            onDetectingChanged = { detectingEvents.add(it) },
            loadCallCapableSims = { listOf(sim1) },
            resolveDefaultSimId = { throw SecurityException("Telecom lookup failed") },
            persistSimHandle = { _, _, _ -> persistCalled = true },
            simIdOf = { ids[it] },
            dispatcher = dispatcher
        )

        assertTrue(appPrefs.isAutomaticSim())
        assertFalse(persistCalled)
        assertEquals(listOf(true, false), detectingEvents)
    }

    @Test
    fun seedAutomaticSimPreference_preservesConcurrentUserSelection() = runBlocking {
        val appPrefs = AppPreferences.createForTesting(fakeContext(InMemorySharedPreferences()))
        val lookupStarted = CompletableDeferred<Unit>()
        val allowLookupToFinish = CompletableDeferred<Unit>()
        var persistCalled = false

        val (id1, sim1) = sim("sim_1", "SIM 1")
        val (id2, sim2) = sim("sim_2", "SIM 2")
        val ids = IdentityHashMap<TelecomHelper.SimAccount, String>().apply {
            put(sim1, id1)
            put(sim2, id2)
        }

        val seedingJob = launch(Dispatchers.Default) {
            seedAutomaticSimPreference(
                seedSimMutex = Mutex(),
                appPrefs = appPrefs,
                onDetectingChanged = {},
                loadCallCapableSims = {
                    lookupStarted.complete(Unit)
                    allowLookupToFinish.await()
                    listOf(sim1, sim2)
                },
                resolveDefaultSimId = { "sim_1" },
                persistSimHandle = { _, _, persistIfCurrent ->
                    persistIfCurrent { persistCalled = true }
                },
                simIdOf = { ids[it] },
                dispatcher = Dispatchers.Default
            )
        }

        lookupStarted.await()
        appPrefs.setPreferredSimId("sim_2")
        allowLookupToFinish.complete(Unit)
        seedingJob.join()

        assertEquals("sim_2", appPrefs.preferredSimId.value)
        assertEquals(1, appPrefs.preferredSimMode.value)
        assertFalse(persistCalled)
    }

    @Test(timeout = 5_000L)
    fun seedAutomaticSimPreference_rethrowsCancellationAndResetsDetectingFlag() = runBlocking {
        val appPrefs = AppPreferences.createForTesting(fakeContext(InMemorySharedPreferences()))
        val started = CompletableDeferred<Unit>()
        val releaseResolver = CompletableDeferred<Unit>()
        val detectingEvents = mutableListOf<Boolean>()
        var persistCalled = false
        val (id1, sim1) = sim("sim_1", "SIM 1")
        val ids = IdentityHashMap<TelecomHelper.SimAccount, String>().apply { put(sim1, id1) }

        val job = async(Dispatchers.Default) {
            seedAutomaticSimPreference(
                seedSimMutex = Mutex(),
                appPrefs = appPrefs,
                onDetectingChanged = { synchronized(detectingEvents) { detectingEvents.add(it) } },
                loadCallCapableSims = { listOf(sim1) },
                resolveDefaultSimId = {
                    started.complete(Unit)
                    runBlocking { releaseResolver.await() }
                    "sim_1"
                },
                persistSimHandle = { _, _, _ -> persistCalled = true },
                simIdOf = { ids[it] },
                dispatcher = Dispatchers.Default
            )
        }

        started.await()
        job.cancel()
        releaseResolver.complete(Unit)

        var caughtCancellation = false
        try {
            job.await()
        } catch (_: CancellationException) {
            caughtCancellation = true
        }

        assertTrue(caughtCancellation)
        assertTrue(appPrefs.isAutomaticSim())
        assertFalse(persistCalled)
        assertEquals(listOf(true, false), synchronized(detectingEvents) { detectingEvents.toList() })
    }

    @Test
    fun seedAutomaticSimPreference_persistHandleFailureRollsBackToAutomatic() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val appPrefs = AppPreferences.createForTesting(fakeContext(InMemorySharedPreferences()))
        val detectingEvents = mutableListOf<Boolean>()
        val (id1, sim1) = sim("sim_1", "SIM 1")
        val ids = IdentityHashMap<TelecomHelper.SimAccount, String>().apply { put(sim1, id1) }

        seedAutomaticSimPreference(
            seedSimMutex = Mutex(),
            appPrefs = appPrefs,
            onDetectingChanged = { detectingEvents.add(it) },
            loadCallCapableSims = { listOf(sim1) },
            resolveDefaultSimId = { "sim_1" },
            persistSimHandle = { _, _, _ -> throw RuntimeException("Persist failure") },
            simIdOf = { ids[it] },
            dispatcher = dispatcher
        )

        assertTrue(appPrefs.isAutomaticSim())
        assertEquals(1, appPrefs.preferredSimMode.value)
        assertEquals(listOf(true, false), detectingEvents)
    }

    @Test
    fun seedAutomaticSimPreference_userSelectionAfterCasCommitIsNotBlockedAndSkipsStalePersist() = runBlocking {
        val appPrefs = AppPreferences.createForTesting(fakeContext(InMemorySharedPreferences()))
        val persistStarted = CompletableDeferred<Unit>()
        val allowPersistToFinish = CompletableDeferred<Unit>()
        val userSelectionFinished = CompletableDeferred<Unit>()
        val persistedLock = Any()
        var lastPersistedHandle: PhoneAccountHandle? = null
        var lastPersistedLabel: String? = null

        val (id1, sim1) = sim("sim_1", "SIM 1")
        val (id2, sim2) = sim("sim_2", "SIM 2")
        val ids = IdentityHashMap<TelecomHelper.SimAccount, String>().apply {
            put(sim1, id1)
            put(sim2, id2)
        }

        val seedingJob = launch(Dispatchers.Default) {
            seedAutomaticSimPreference(
                seedSimMutex = Mutex(),
                appPrefs = appPrefs,
                onDetectingChanged = {},
                loadCallCapableSims = { listOf(sim1, sim2) },
                resolveDefaultSimId = { "sim_1" },
                persistSimHandle = { handle, label, persistIfCurrent ->
                    persistStarted.complete(Unit)
                    runBlocking { allowPersistToFinish.await() }
                    persistIfCurrent {
                        synchronized(persistedLock) {
                            lastPersistedHandle = handle
                            lastPersistedLabel = label
                        }
                    }
                },
                simIdOf = { ids[it] },
                dispatcher = Dispatchers.Default
            )
        }

        persistStarted.await()
        val userJob = launch(Dispatchers.Default) {
            // Must complete immediately without blocking on preferredSimLock held by persistSimHandle.
            appPrefs.setPreferredSimIdAndPersistHandle("sim_2") {
                synchronized(persistedLock) {
                    lastPersistedHandle = sim2.handle
                    lastPersistedLabel = sim2.label
                }
            }
            userSelectionFinished.complete(Unit)
        }

        userSelectionFinished.await()
        allowPersistToFinish.complete(Unit)
        seedingJob.join()
        userJob.join()

        assertEquals("sim_2", appPrefs.preferredSimId.value)
        assertEquals(1, appPrefs.preferredSimMode.value)
        assertSame(sim2.handle, synchronized(persistedLock) { lastPersistedHandle })
        assertEquals("SIM 2", synchronized(persistedLock) { lastPersistedLabel })
    }

    @Test
    fun seedAutomaticSimPreference_retriesAfterEmptySimListWhenSimsAppear() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val appPrefs = AppPreferences.createForTesting(fakeContext(InMemorySharedPreferences()))
        val mutex = Mutex()
        var persisted: Pair<PhoneAccountHandle?, String?>? = null
        val (id1, sim1) = sim("sim_1", "SIM 1")
        val ids = IdentityHashMap<TelecomHelper.SimAccount, String>().apply { put(sim1, id1) }

        // First attempt sees no SIMs (e.g., airplane mode or modem boot) and keeps AUTOMATIC.
        seedAutomaticSimPreference(
            seedSimMutex = mutex,
            appPrefs = appPrefs,
            onDetectingChanged = {},
            loadCallCapableSims = { emptyList() },
            resolveDefaultSimId = { null },
            persistSimHandle = { handle, label, persistIfCurrent ->
                persistIfCurrent { persisted = handle to label }
            },
            simIdOf = { ids[it] },
            dispatcher = dispatcher
        )
        assertTrue(appPrefs.isAutomaticSim())
        assertNull(persisted)

        // Retry once SIMs become available resolves and commits the default SIM.
        seedAutomaticSimPreference(
            seedSimMutex = mutex,
            appPrefs = appPrefs,
            onDetectingChanged = {},
            loadCallCapableSims = { listOf(sim1) },
            resolveDefaultSimId = { "sim_1" },
            persistSimHandle = { handle, label, persistIfCurrent ->
                persistIfCurrent { persisted = handle to label }
            },
            simIdOf = { ids[it] },
            dispatcher = dispatcher
        )
        assertEquals("sim_1", appPrefs.preferredSimId.value)
        assertEquals(1, appPrefs.preferredSimMode.value)
        assertSame(sim1.handle, persisted?.first)
        assertEquals("SIM 1", persisted?.second)
    }

    @Test
    fun seedAutomaticSimPreference_concurrentStalePersistNeverOverwritesUserSelection() = runBlocking {
        val (id1, sim1) = sim("sim_1", "SIM 1")
        val (id2, sim2) = sim("sim_2", "SIM 2")
        val ids = IdentityHashMap<TelecomHelper.SimAccount, String>().apply {
            put(sim1, id1)
            put(sim2, id2)
        }
        val persistedLock = Any()

        repeat(200) {
            val iterationPrefs = AppPreferences.createForTesting(fakeContext(InMemorySharedPreferences()))
            var persistedHandle: PhoneAccountHandle? = null
            var persistedLabel: String? = null
            val casCommitted = CompletableDeferred<Unit>()
            val proceed = CompletableDeferred<Unit>()

            val seedingJob = launch(Dispatchers.Default) {
                seedAutomaticSimPreference(
                    seedSimMutex = Mutex(),
                    appPrefs = iterationPrefs,
                    onDetectingChanged = {},
                    loadCallCapableSims = { listOf(sim1, sim2) },
                    resolveDefaultSimId = { null },
                    persistSimHandle = { handle, label, persistIfCurrent ->
                        casCommitted.complete(Unit)
                        runBlocking { proceed.await() }
                        persistIfCurrent {
                            synchronized(persistedLock) {
                                persistedHandle = handle
                                persistedLabel = label
                            }
                        }
                    },
                    simIdOf = { ids[it] },
                    dispatcher = Dispatchers.Default
                )
            }

            casCommitted.await()
            val userJob = launch(Dispatchers.Default) {
                iterationPrefs.setPreferredSimIdAndPersistHandle("sim_2") {
                    synchronized(persistedLock) {
                        persistedHandle = sim2.handle
                        persistedLabel = sim2.label
                    }
                }
            }
            proceed.complete(Unit)
            seedingJob.join()
            userJob.join()

            assertEquals("sim_2", iterationPrefs.preferredSimId.value)
            assertSame(sim2.handle, synchronized(persistedLock) { persistedHandle })
            assertEquals("SIM 2", synchronized(persistedLock) { persistedLabel })
        }
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val lock = Any()
        private val data = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = synchronized(lock) { data.toMutableMap() }
        override fun getString(key: String?, defValue: String?): String? =
            synchronized(lock) { data[key] as? String ?: defValue }

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            synchronized(lock) { (data[key] as? Set<String>)?.toMutableSet() ?: defValues }

        override fun getInt(key: String?, defValue: Int): Int =
            synchronized(lock) { data[key] as? Int ?: defValue }

        override fun getLong(key: String?, defValue: Long): Long =
            synchronized(lock) { data[key] as? Long ?: defValue }

        override fun getFloat(key: String?, defValue: Float): Float =
            synchronized(lock) { data[key] as? Float ?: defValue }

        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            synchronized(lock) { data[key] as? Boolean ?: defValue }

        override fun contains(key: String?): Boolean = synchronized(lock) { data.containsKey(key) }
        override fun edit(): SharedPreferences.Editor = EditorImpl()
        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) = Unit

        private inner class EditorImpl : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clearAll = false

            override fun putString(key: String, value: String?): SharedPreferences.Editor = apply {
                pending[key] = value
                removals.remove(key)
            }
            override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                pending[key] = values?.toSet()
                removals.remove(key)
            }
            override fun putInt(key: String, value: Int): SharedPreferences.Editor = apply {
                pending[key] = value
                removals.remove(key)
            }
            override fun putLong(key: String, value: Long): SharedPreferences.Editor = apply {
                pending[key] = value
                removals.remove(key)
            }
            override fun putFloat(key: String, value: Float): SharedPreferences.Editor = apply {
                pending[key] = value
                removals.remove(key)
            }
            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = apply {
                pending[key] = value
                removals.remove(key)
            }
            override fun remove(key: String): SharedPreferences.Editor = apply {
                removals.add(key)
                pending.remove(key)
            }
            override fun clear(): SharedPreferences.Editor = apply {
                clearAll = true
                pending.clear()
                removals.clear()
            }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                synchronized(lock) {
                    if (clearAll) data.clear()
                    removals.forEach { data.remove(it) }
                    pending.forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v }
                }
            }
        }
    }
}
