package com.warhuman.alibi.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactResolverTest {

    @Test
    fun normalizeKey_stripsFormattingAndNormalizesDigits() {
        val num1 = "+1 (555) 019-9100"
        val num2 = "+15550199100"

        val k1 = ContactResolver.normalizeKey(num1)
        val k2 = ContactResolver.normalizeKey(num2)

        assertEquals(k1, k2)
    }

    @Test
    fun isSameNumber_matchesFormattedAndUnformattedNumbers() {
        val num1 = "+1 (555) 019-9100"
        val num2 = "5550199100"

        assertTrue(ContactResolver.isSameNumber(num1, num2))
    }

    @Test
    fun resolveFast_returnsCachedOrDisplayNameOrNumber() {
        ContactResolver.clearCache()
        ContactResolver.warmupCache(listOf(Pair("+15550199100", "Alice Smith")))

        val resolvedFromCache = ContactResolver.resolveFast("+1 (555) 019-9100", null)
        assertEquals("Alice Smith", resolvedFromCache)

        val resolvedFromDisplayName = ContactResolver.resolveFast("+19999999999", "Bob Johnson")
        assertEquals("Bob Johnson", resolvedFromDisplayName)

        val resolvedFallback = ContactResolver.resolveFast("+18888888888", null)
        assertEquals("+18888888888", resolvedFallback)
    }

    @Test
    fun resolveFast_explicitDisplayNameUpdatesAndOverridesStaleCache() {
        ContactResolver.clearCache()
        ContactResolver.warmupCache(listOf(Pair("+15550199100", "Old Name")))

        val updated = ContactResolver.resolveFast("+15550199100", "New Name")
        assertEquals("New Name", updated)

        val subsequentLookup = ContactResolver.resolveFast("+15550199100", null)
        assertEquals("New Name", subsequentLookup)
    }
}