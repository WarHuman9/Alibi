package com.warhuman.alibi.util

import android.net.Uri
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationChannelHelperTest {

    @Test
    fun channelIds_matchExistingProductionIds() {
        assertEquals("call_channel_ongoing_v2", NotificationChannelHelper.CHANNEL_ID_ONGOING)
        assertEquals("call_channel_incoming_v3", NotificationChannelHelper.CHANNEL_ID_INCOMING)
        assertEquals("call_channel_missed_v1", NotificationChannelHelper.CHANNEL_ID_MISSED)
    }

    @Test
    fun runChannelSetup_belowOreo_isNoOpAndReturnsFalse() {
        var deleted = false
        var resolvedRingtone = false
        var created = false

        val result = NotificationChannelHelper.runChannelSetup(
            apiLevel = Build.VERSION_CODES.N_MR1,
            hasManager = true,
            deleteLegacyChannel = { deleted = true },
            resolveRingtoneUri = {
                resolvedRingtone = true
                null
            },
            createChannels = { created = true }
        )

        assertFalse(result)
        assertFalse(deleted)
        assertFalse(resolvedRingtone)
        assertFalse(created)
    }

    @Test
    fun runChannelSetup_withoutNotificationManager_isNoOpAndReturnsFalse() {
        var deleted = false
        var resolvedRingtone = false
        var created = false

        val result = NotificationChannelHelper.runChannelSetup(
            apiLevel = Build.VERSION_CODES.O,
            hasManager = false,
            deleteLegacyChannel = { deleted = true },
            resolveRingtoneUri = {
                resolvedRingtone = true
                null
            },
            createChannels = { created = true }
        )

        assertFalse(result)
        assertFalse(deleted)
        assertFalse(resolvedRingtone)
        assertFalse(created)
    }

    @Test
    fun runChannelSetup_ringtoneAndLegacyDeleteExceptions_stillCreatesChannelsWithNullUri() {
        var createdCalled = false
        var receivedUri: Uri? = Uri.EMPTY

        val result = NotificationChannelHelper.runChannelSetup(
            apiLevel = Build.VERSION_CODES.O,
            hasManager = true,
            deleteLegacyChannel = { throw RuntimeException("legacy delete failed") },
            resolveRingtoneUri = { throw SecurityException("ringtone lookup failed") },
            createChannels = { uri ->
                createdCalled = true
                receivedUri = uri
            }
        )

        assertTrue(result)
        assertTrue(createdCalled)
        assertNull(receivedUri)
    }

    @Test
    fun runChannelSetup_createChannelsException_returnsFalseSoCallerCanRetry() {
        val result = NotificationChannelHelper.runChannelSetup(
            apiLevel = Build.VERSION_CODES.O,
            hasManager = true,
            deleteLegacyChannel = {},
            resolveRingtoneUri = { null },
            createChannels = { throw IllegalStateException("transient binder failure") }
        )

        assertFalse(result)
    }
}
