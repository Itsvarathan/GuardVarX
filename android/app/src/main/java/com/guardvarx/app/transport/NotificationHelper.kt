package com.guardvarx.app.transport

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.guardvarx.app.MainActivity

/**
 * Handles Android System Notifications for GuardVarX:
 * - High-priority heads-up notifications for Connection Requests & Accepts
 * - Incoming Calls (Voice / Video)
 * - Encrypted Messages
 * Works whether the app is open (foreground) or closed/minimized (background).
 */
object NotificationHelper {
    const val CHANNEL_ALERTS = "guardvarx_alerts_channel"
    const val ID_REQ_BASE = 2000
    const val ID_ACCEPT_BASE = 3000
    const val ID_CALL_BASE = 4000
    const val ID_MSG_BASE = 5000

    fun createChannels(context: Context) {
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            CHANNEL_ALERTS,
            "GuardVarX Alerts & Requests",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Incoming connection requests, accepted connections, calls and messages"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 250, 150, 250)
            setSound(soundUri, audioAttr)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }

        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
    }

    fun showIncomingRequestNotification(context: Context, peerId: String, senderName: String, senderDevId: String) {
        createChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("extra_overlay", "incomingReq")
            putExtra("extra_peer_id", peerId)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            ID_REQ_BASE + peerId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Connection Request")
            .setContentText("$senderName ($senderDevId) sent you a connection request")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$senderName ($senderDevId) sent you a connection request. Tap to view and accept."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 250, 150, 250))
            .setContentIntent(pendingIntent)
            .build()

        try {
            val notifId = ID_REQ_BASE + (peerId.hashCode() and 0x7FFFFFFF) % 1000
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (_: SecurityException) {} catch (_: Exception) {}
    }

    fun showRequestAcceptedNotification(context: Context, peerId: String, senderName: String) {
        createChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("extra_screen", "pairing")
            putExtra("extra_peer_id", peerId)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            ID_ACCEPT_BASE + peerId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Connection Accepted!")
            .setContentText("$senderName accepted your connection request")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$senderName accepted your connection request. Tap to start secure pairing."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 200, 100, 200))
            .setContentIntent(pendingIntent)
            .build()

        try {
            val notifId = ID_ACCEPT_BASE + (peerId.hashCode() and 0x7FFFFFFF) % 1000
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (_: SecurityException) {} catch (_: Exception) {}
    }

    fun showCallInviteNotification(context: Context, peerId: String, senderName: String, isVideo: Boolean) {
        createChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("extra_screen", if (isVideo) "videoIn" else "callIn")
            putExtra("extra_peer_id", peerId)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            ID_CALL_BASE + peerId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle("Incoming ${if (isVideo) "Video" else "Voice"} Call")
            .setContentText("$senderName is calling you...")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 500, 200, 500, 200, 500))
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(ID_CALL_BASE, notification)
        } catch (_: SecurityException) {} catch (_: Exception) {}
    }

    fun showMessageNotification(context: Context, peerId: String, senderName: String, text: String) {
        createChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("extra_screen", "chat")
            putExtra("extra_peer_id", peerId)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            ID_MSG_BASE + peerId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(senderName)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setSound(soundUri)
            .setContentIntent(pendingIntent)
            .build()

        try {
            val notifId = ID_MSG_BASE + (peerId.hashCode() and 0x7FFFFFFF) % 1000
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (_: SecurityException) {} catch (_: Exception) {}
    }

    fun cancelNotification(context: Context, id: Int) {
        try {
            NotificationManagerCompat.from(context).cancel(id)
        } catch (_: Exception) {}
    }
}
