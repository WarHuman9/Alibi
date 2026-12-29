package com.warhuman.alibi.compat

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DeviceCompatTest {

    private val appPackage = "com.warhuman.alibi"

    @Test
    fun isDefaultDialer_api29Plus_usesRoleManagerResult() {
        var telecomQueried = false
        val held = DeviceCompat.isDefaultDialer(
            apiLevel = Build.VERSION_CODES.Q,
            isDialerRoleHeld = { true },
            defaultDialerPackage = {
                telecomQueried = true
                null
            },
            packageName = { appPackage }
        )
        assertTrue(held)
        assertFalse(telecomQueried)

        val notHeld = DeviceCompat.isDefaultDialer(
            apiLevel = Build.VERSION_CODES.Q,
            isDialerRoleHeld = { false },
            defaultDialerPackage = { appPackage },
            packageName = { appPackage }
        )
        assertFalse(notHeld)

        val nullRoleManager = DeviceCompat.isDefaultDialer(
            apiLevel = Build.VERSION_CODES.Q,
            isDialerRoleHeld = { null },
            defaultDialerPackage = { appPackage },
            packageName = { appPackage }
        )
        assertFalse(nullRoleManager)
    }

    @Test
    fun isDefaultDialer_belowApi29_comparesDefaultDialerPackage() {
        var roleQueried = false
        val matching = DeviceCompat.isDefaultDialer(
            apiLevel = Build.VERSION_CODES.P,
            isDialerRoleHeld = {
                roleQueried = true
                true
            },
            defaultDialerPackage = { appPackage },
            packageName = { appPackage }
        )
        assertTrue(matching)
        assertFalse(roleQueried)

        val mismatched = DeviceCompat.isDefaultDialer(
            apiLevel = Build.VERSION_CODES.P,
            isDialerRoleHeld = { true },
            defaultDialerPackage = { "com.android.dialer" },
            packageName = { appPackage }
        )
        assertFalse(mismatched)

        val nullDefaultDialer = DeviceCompat.isDefaultDialer(
            apiLevel = Build.VERSION_CODES.P,
            isDialerRoleHeld = { true },
            defaultDialerPackage = { null },
            packageName = { null }
        )
        assertFalse(nullDefaultDialer)
    }

    @Test
    fun isDefaultDialer_returnsFalseOnException() {
        val roleException = DeviceCompat.isDefaultDialer(
            apiLevel = Build.VERSION_CODES.Q,
            isDialerRoleHeld = { throw SecurityException("Role check denied") },
            defaultDialerPackage = { appPackage },
            packageName = { appPackage }
        )
        assertFalse(roleException)

        val telecomException = DeviceCompat.isDefaultDialer(
            apiLevel = Build.VERSION_CODES.P,
            isDialerRoleHeld = { true },
            defaultDialerPackage = { throw SecurityException("Telecom check denied") },
            packageName = { appPackage }
        )
        assertFalse(telecomException)
    }

    @Test
    fun isDefaultDialer_propagatesFatalErrors() {
        try {
            DeviceCompat.isDefaultDialer(
                apiLevel = Build.VERSION_CODES.Q,
                isDialerRoleHeld = { throw AssertionError("Fatal error") },
                defaultDialerPackage = { appPackage },
                packageName = { appPackage }
            )
            fail("Expected Error to propagate")
        } catch (_: AssertionError) {
            // Expected
        }
    }

    @Test
    fun isDefaultDialer_contextUsesExpectedServiceHandlesExceptionsAndPropagatesError() {
        val cases = listOf(
            Build.VERSION_CODES.Q to Context.ROLE_SERVICE,
            Build.VERSION_CODES.P to Context.TELECOM_SERVICE
        )

        for ((apiLevel, expectedService) in cases) {
            val requestedServices = mutableListOf<String>()
            val nullServiceContext = object : ContextWrapper(null) {
                override fun getPackageName(): String = appPackage
                override fun getSystemService(name: String): Any? {
                    requestedServices.add(name)
                    return null
                }
            }
            assertFalse(DeviceCompat.isDefaultDialer(nullServiceContext, apiLevel))
            assertEquals(listOf(expectedService), requestedServices)

            val throwingContext = object : ContextWrapper(null) {
                override fun getPackageName(): String = appPackage
                override fun getSystemService(name: String): Any? {
                    throw SecurityException("Service unavailable")
                }
            }
            assertFalse(DeviceCompat.isDefaultDialer(throwingContext, apiLevel))

            val errorContext = object : ContextWrapper(null) {
                override fun getPackageName(): String = appPackage
                override fun getSystemService(name: String): Any? {
                    throw AssertionError("Fatal error")
                }
            }
            try {
                DeviceCompat.isDefaultDialer(errorContext, apiLevel)
                fail("Expected Error to propagate for API $apiLevel")
            } catch (_: AssertionError) {
                // Expected
            }
        }

        val publicNullServiceContext = object : ContextWrapper(null) {
            override fun getPackageName(): String = appPackage
            override fun getSystemService(name: String): Any? = null
        }
        assertFalse(DeviceCompat.isDefaultDialer(publicNullServiceContext))
    }
}
