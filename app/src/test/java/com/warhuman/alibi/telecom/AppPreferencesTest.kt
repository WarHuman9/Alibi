package com.warhuman.alibi.telecom

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPreferencesTest {

    @Test
    fun preferenceDefaults_areCorrect() {
        assertEquals("AUTOMATIC", AppPreferences.AUTOMATIC)
        assertEquals("ASK_EACH_TIME", AppPreferences.ASK_EACH_TIME)
    }

    @Test
    fun preferredSimId_defaultsToAutomaticAndTransitionsCorrectly() {
        val fakePrefs = InMemorySharedPreferences()
        val appPrefs = AppPreferences.createForTesting(fakeContext(fakePrefs))

        assertEquals(AppPreferences.AUTOMATIC, appPrefs.preferredSimId.value)
        assertEquals(1, appPrefs.preferredSimMode.value)
        assertTrue(appPrefs.isAutomaticSim())
        assertFalse(appPrefs.isAskEachTime())

        appPrefs.setPreferredSimId(AppPreferences.ASK_EACH_TIME)
        assertEquals(AppPreferences.ASK_EACH_TIME, appPrefs.preferredSimId.value)
        assertFalse(appPrefs.isAutomaticSim())
        assertTrue(appPrefs.isAskEachTime())
        assertEquals(0, appPrefs.preferredSimMode.value)

        appPrefs.setPreferredSimId("sim_1")
        assertEquals("sim_1", appPrefs.preferredSimId.value)
        assertFalse(appPrefs.isAutomaticSim())
        assertFalse(appPrefs.isAskEachTime())
        assertEquals(1, appPrefs.preferredSimMode.value)

        appPrefs.setPreferredSimMode(0)
        assertEquals(AppPreferences.ASK_EACH_TIME, appPrefs.preferredSimId.value)
        assertTrue(appPrefs.isAskEachTime())
        assertEquals(0, appPrefs.preferredSimMode.value)

        val deadline = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < deadline) {
            if (fakePrefs.getString("preferred_sim_id", null) == AppPreferences.ASK_EACH_TIME) {
                break
            }
            Thread.sleep(10L)
        }
        assertEquals(AppPreferences.ASK_EACH_TIME, fakePrefs.getString("preferred_sim_id", null))

        val reloaded = AppPreferences.createForTesting(fakeContext(fakePrefs))
        assertEquals(AppPreferences.ASK_EACH_TIME, reloaded.preferredSimId.value)
        assertEquals(0, reloaded.preferredSimMode.value)
    }

    @Test
    fun compareAndSetPreferredSimId_onlyUpdatesWhenExpectedMatches() {
        val fakePrefs = InMemorySharedPreferences()
        val appPrefs = AppPreferences.createForTesting(fakeContext(fakePrefs))

        assertTrue(appPrefs.compareAndSetPreferredSimId(AppPreferences.AUTOMATIC, "sim_1"))
        assertEquals("sim_1", appPrefs.preferredSimId.value)
        assertEquals(1, appPrefs.preferredSimMode.value)

        // Should fail without mutating state or overwriting persisted storage.
        assertFalse(appPrefs.compareAndSetPreferredSimId(AppPreferences.AUTOMATIC, AppPreferences.ASK_EACH_TIME))
        assertEquals("sim_1", appPrefs.preferredSimId.value)
        assertEquals(1, appPrefs.preferredSimMode.value)

        val deadline = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < deadline) {
            if (fakePrefs.getString("preferred_sim_id", null) == "sim_1") {
                break
            }
            Thread.sleep(10L)
        }
        assertEquals("sim_1", fakePrefs.getString("preferred_sim_id", null))
    }

    @Test
    fun compareAndSetPreferredSimIdVersion_rejectsStaleVersionAfterUserUpdate() {
        val fakePrefs = InMemorySharedPreferences()
        val appPrefs = AppPreferences.createForTesting(fakeContext(fakePrefs))

        val initialVersion = appPrefs.getPreferredSimVersion()
        val committedVersion = appPrefs.compareAndSetPreferredSimIdVersion(
            expectedSimId = AppPreferences.AUTOMATIC,
            newSimId = "sim_1",
            expectedVersion = initialVersion
        )
        assertTrue(committedVersion != null && committedVersion > initialVersion)
        assertEquals("sim_1", appPrefs.preferredSimId.value)

        // Simulate user updating preference after CAS commit.
        appPrefs.setPreferredSimId("sim_2")
        assertTrue(appPrefs.getPreferredSimVersion() > committedVersion!!)

        // Stale rollback using committedVersion must not overwrite the user's selection.
        assertFalse(
            appPrefs.compareAndSetPreferredSimId(
                expectedSimId = "sim_1",
                newSimId = AppPreferences.AUTOMATIC,
                expectedVersion = committedVersion
            )
        )
        assertEquals("sim_2", appPrefs.preferredSimId.value)
        assertEquals(1, appPrefs.preferredSimMode.value)
    }

    @Test
    fun setPreferredSimId_concurrentUpdatesKeepModeAndPersistenceConsistent() = runBlocking {
        val fakePrefs = InMemorySharedPreferences()
        val appPrefs = AppPreferences.createForTesting(fakeContext(fakePrefs))
        val values = listOf(AppPreferences.ASK_EACH_TIME, "sim_1", AppPreferences.ASK_EACH_TIME, "sim_2")

        (1..200).map { i ->
            async(Dispatchers.Default) {
                appPrefs.setPreferredSimId(values[i % values.size])
            }
        }.awaitAll()

        val finalId = appPrefs.preferredSimId.value
        val expectedMode = if (finalId == AppPreferences.ASK_EACH_TIME) 0 else 1
        assertEquals(expectedMode, appPrefs.preferredSimMode.value)

        val deadline = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < deadline) {
            if (fakePrefs.getString("preferred_sim_id", null) == finalId) {
                break
            }
            Thread.sleep(10L)
        }
        assertEquals(finalId, fakePrefs.getString("preferred_sim_id", null))
    }

    @Test
    fun acknowledgeSetupGuide_preservesAllIdsAcrossConcurrentAndSequentialCalls() = runBlocking {
        val fakePrefs = InMemorySharedPreferences(
            initialValues = mapOf("acknowledged_setup_guides" to setOf("initial_guide"))
        )
        val appPrefs = AppPreferences.createForTesting(fakeContext(fakePrefs))

        val guideIds = listOf(
            "guide_a",
            "custom_guide_1",
            "custom_guide_2",
            "custom_guide_3",
            "custom_guide_4"
        )

        guideIds.map { id ->
            async(Dispatchers.Default) {
                appPrefs.acknowledgeSetupGuide(id)
            }
        }.awaitAll()

        val expected = (guideIds + "initial_guide").toSet()
        assertEquals(expected, appPrefs.acknowledgedSetupGuides.value)
        assertTrue(appPrefs.isSetupGuideAcknowledged("initial_guide"))
        assertFalse(appPrefs.isSetupGuideAcknowledged("unknown_guide"))

        // Wait briefly for IO persistence coroutines to finish and verify no stale overwrite occurred.
        val deadline = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < deadline) {
            if (fakePrefs.getStringSet("acknowledged_setup_guides", null) == expected) {
                break
            }
            Thread.sleep(10L)
        }
        assertEquals(expected, fakePrefs.getStringSet("acknowledged_setup_guides", null))
    }

    @Test
    fun recordSetupStepAttempt_persistsSequentialAndConcurrentCountsAcrossInstances() = runBlocking {
        val fakePrefs = InMemorySharedPreferences()
        val appPrefs = AppPreferences.createForTesting(fakeContext(fakePrefs))

        appPrefs.recordSetupStepAttempt("miui_autostart")
        appPrefs.recordSetupStepAttempt("miui_autostart")

        listOf("miui_other_permissions", "miui_other_permissions", "step:with:colon").map { stepId ->
            async(Dispatchers.Default) {
                appPrefs.recordSetupStepAttempt(stepId)
            }
        }.awaitAll()

        val expected = mapOf(
            "miui_autostart" to 2,
            "miui_other_permissions" to 2,
            "step:with:colon" to 1
        )
        assertEquals(expected, appPrefs.setupStepAttempts.value)

        val expectedEncoded = expected.entries.mapTo(HashSet()) { (id, count) -> "$id:$count" }
        val deadline = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < deadline) {
            if (fakePrefs.getStringSet("setup_step_attempts", null) == expectedEncoded) {
                break
            }
            Thread.sleep(10L)
        }
        assertEquals(expectedEncoded, fakePrefs.getStringSet("setup_step_attempts", null))

        val reloaded = AppPreferences.createForTesting(fakeContext(fakePrefs))
        assertEquals(expected, reloaded.setupStepAttempts.value)
    }

    @Test
    fun loadSetupStepAttempts_ignoresMalformedEntriesAndKeepsMaxForDuplicateIds() {
        val fakePrefs = InMemorySharedPreferences(
            initialValues = mapOf(
                "setup_step_attempts" to setOf(
                    "missing_separator",
                    ":3",
                    "empty_count:",
                    "non_numeric:abc",
                    "zero_count:0",
                    "negative_count:-2",
                    "miui_autostart:1",
                    "miui_autostart:4",
                    "miui_autostart:2",
                    "step:with:colon:1",
                    "step:with:colon:3"
                )
            )
        )

        val appPrefs = AppPreferences.createForTesting(fakeContext(fakePrefs))
        assertEquals(
            mapOf(
                "miui_autostart" to 4,
                "step:with:colon" to 3
            ),
            appPrefs.setupStepAttempts.value
        )
    }

    private fun fakeContext(prefs: SharedPreferences): Context {
        return object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
        }
    }

    private class InMemorySharedPreferences(
        initialValues: Map<String, Any?> = emptyMap()
    ) : SharedPreferences {
        private val lock = Any()
        private val data = initialValues.toMutableMap()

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
                    if (clearAll) {
                        data.clear()
                    }
                    removals.forEach { data.remove(it) }
                    pending.forEach { (k, v) ->
                        if (v == null) data.remove(k) else data[k] = v
                    }
                }
            }
        }
    }
}
