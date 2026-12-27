package com.warhuman.alibi.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build

/**
 * Creates Alibi's notification channels eagerly and idempotently so channels appear
 * in OEM/Android notification settings during onboarding before the first call.
 */
object NotificationChannelHelper {
    const val CHANNEL_ID_ONGOING = "call_channel_ongoing_v2"
    const val CHANNEL_ID_INCOMING = "call_channel_incoming_v3"
    const val CHANNEL_ID_MISSED = "call_channel_missed_v1"

    private val LEGACY_CHANNEL_IDS = listOf(
        "call_channel",
        "call_channel_silent",
        "call_channel_incoming_v2"
    )

    private val initLock = Any()

    @Volatile
    private var channelsInitialized = false

    fun ensureChannelsCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || channelsInitialized) return
        synchronized(initLock) {
            if (channelsInitialized) return
            val manager = try {
                context.getSystemService(NotificationManager::class.java)
            } catch (_: Exception) {
                null
            } ?: return

            val created = runChannelSetup(
                apiLevel = Build.VERSION.SDK_INT,
                hasManager = true,
                deleteLegacyChannel = { legacyId -> manager.deleteNotificationChannel(legacyId) },
                resolveRingtoneUri = { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) },
                createChannels = { ringtoneUri ->
                    // Ongoing & Outgoing Calls Channel (IMPORTANCE_LOW -> Shade only, NO heads-up banner)
                    val ongoingChannel = NotificationChannel(
                        CHANNEL_ID_ONGOING,
                        "Ongoing & Outgoing Calls",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Notifications for ongoing and outgoing calls"
                        setSound(null, null)
                        enableLights(false)
                        enableVibration(false)
                        setShowBadge(false)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    }
                    manager.createNotificationChannel(ongoingChannel)

                    // Incoming Calls Channel (IMPORTANCE_HIGH -> Heads-up alert banner + Ringtone Sound & Vibration)
                    val audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()

                    val incomingChannel = NotificationChannel(
                        CHANNEL_ID_INCOMING,
                        "Incoming Calls",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Notifications for incoming calls"
                        setSound(ringtoneUri, audioAttributes)
                        enableLights(true)
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0, 1000, 500, 1000)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    }
                    manager.createNotificationChannel(incomingChannel)

                    // Missed Calls Channel (IMPORTANCE_DEFAULT -> Notification Shade)
                    val missedChannel = NotificationChannel(
                        CHANNEL_ID_MISSED,
                        "Missed Calls",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Notifications for missed calls"
                        enableLights(true)
                        enableVibration(true)
                        setShowBadge(true)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    }
                    manager.createNotificationChannel(missedChannel)
                }
            )
            if (created) {
                channelsInitialized = true
            }
        }
    }

    internal fun runChannelSetup(
        apiLevel: Int,
        hasManager: Boolean,
        legacyChannelIds: List<String> = LEGACY_CHANNEL_IDS,
        deleteLegacyChannel: (String) -> Unit,
        resolveRingtoneUri: () -> Uri?,
        createChannels: (Uri?) -> Unit
    ): Boolean {
        if (apiLevel < Build.VERSION_CODES.O || !hasManager) return false

        // Clean up legacy channels so Android system settings adopt the current channel rules.
        legacyChannelIds.forEach { legacyId ->
            try {
                deleteLegacyChannel(legacyId)
            } catch (_: Exception) {}
        }

        val ringtoneUri = try {
            resolveRingtoneUri()
        } catch (_: Exception) {
            null
        }

        return try {
            createChannels(ringtoneUri)
            true
        } catch (_: Exception) {
            false
        }
    }
}
