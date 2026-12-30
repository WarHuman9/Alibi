package com.warhuman.alibi.telecom

import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.telecom.PhoneAccountHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.util.IdentityHashMap

class TelecomHelperDefaultSimTest {

    private fun sim(id: String, label: String): Pair<String, TelecomHelper.SimAccount> {
        val handle = PhoneAccountHandle(ComponentName("com.warhuman.alibi", "CallService"), id)
        return id to TelecomHelper.SimAccount(handle = handle, label = label, address = null)
    }

    @Test
    fun resolveDefaultCallingSimId_singleSimWithoutSystemDefaultFallsBackToOnlySim() {
        val (id1, sim1) = sim("sim_1", "SIM 1")
        val ids = IdentityHashMap<TelecomHelper.SimAccount, String>().apply { put(sim1, id1) }

        val resolved = resolveDefaultCallingSimId(
            simAccounts = listOf(sim1),
            loadDefaultOutgoingHandle = { null },
            matchesHandle = { account, defaultHandle -> account.handle === defaultHandle },
            simIdOf = { ids[it] }
        )

        assertEquals("sim_1", resolved)
    }

    @Test
    fun resolveDefaultCallingSimId_dualSimWithMatchedDefaultReturnsMatchedSimId() {
        val (id1, sim1) = sim("sim_1", "SIM 1")
        val (id2, sim2) = sim("sim_2", "SIM 2")
        val ids = IdentityHashMap<TelecomHelper.SimAccount, String>().apply {
            put(sim1, id1)
            put(sim2, id2)
        }

        val resolved = resolveDefaultCallingSimId(
            simAccounts = listOf(sim1, sim2),
            loadDefaultOutgoingHandle = { sim2.handle },
            matchesHandle = { account, defaultHandle -> account.handle === defaultHandle },
            simIdOf = { ids[it] }
        )

        assertEquals("sim_2", resolved)
    }

    @Test
    fun resolveDefaultCallingSimId_dualSimWithoutDefaultReturnsNull() {
        val (id1, sim1) = sim("sim_1", "SIM 1")
        val (id2, sim2) = sim("sim_2", "SIM 2")
        val ids = IdentityHashMap<TelecomHelper.SimAccount, String>().apply {
            put(sim1, id1)
            put(sim2, id2)
        }

        val resolved = resolveDefaultCallingSimId(
            simAccounts = listOf(sim1, sim2),
            loadDefaultOutgoingHandle = { null },
            matchesHandle = { account, defaultHandle -> account.handle === defaultHandle },
            simIdOf = { ids[it] }
        )

        assertNull(resolved)
    }

    @Test
    fun resolveDefaultCallingSimId_lookupExceptionPropagates() {
        val (_, sim1) = sim("sim_1", "SIM 1")

        try {
            resolveDefaultCallingSimId(
                simAccounts = listOf(sim1),
                loadDefaultOutgoingHandle = { throw SecurityException("Binder failure") }
            )
            fail("Expected SecurityException to propagate")
        } catch (_: SecurityException) {
            // Expected
        }
    }

    @Test
    fun getDefaultCallingSimId_missingTelecomManagerThrowsIllegalStateException() {
        val context: Context = object : ContextWrapper(null) {
            override fun getSystemService(name: String): Any? = null
        }
        val helper = TelecomHelper(context)

        try {
            helper.getDefaultCallingSimId(emptyList())
            fail("Expected IllegalStateException when TelecomManager is unavailable")
        } catch (_: IllegalStateException) {
            // Expected
        }
    }

    @Test
    fun resolveDefaultCallingSimId_emptySimsDoesNotInvokeDefaultHandleLookup() {
        var lookupCalled = false

        val resolved = resolveDefaultCallingSimId(
            simAccounts = emptyList(),
            loadDefaultOutgoingHandle = {
                lookupCalled = true
                null
            }
        )

        assertNull(resolved)
        assertEquals(false, lookupCalled)
    }

    @Test
    fun resolveSimLabelFallback_prefersPersistedFallbackOverRawIdFormatting() {
        assertEquals("Jio 5G", resolveSimLabelFallback(id = "12345", fallbackLabel = "Jio 5G"))
        assertEquals("Work SIM", resolveSimLabelFallback(id = "iccid_abc", fallbackLabel = "Work SIM"))
        assertEquals("SIM 12345", resolveSimLabelFallback(id = "12345", fallbackLabel = null))
        assertEquals("SIM 12345", resolveSimLabelFallback(id = "12345", fallbackLabel = "   "))
        assertEquals("iccid_abc", resolveSimLabelFallback(id = "iccid_abc", fallbackLabel = null))
    }
}
