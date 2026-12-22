package it.sonix.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telecom.Call
import android.telecom.InCallService
import androidx.core.app.NotificationCompat

class SonixInCallService : InCallService() {
    companion object {
        @Volatile
        var activeCall: Call? = null
            private set
        const val CHANNEL_ID = "sonix_calls"
        const val NOTIFICATION_ID = 7301
    }

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            showCallNotification(call)
            if (state == Call.STATE_DISCONNECTED) {
                getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
            }
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            showCallNotification(call)
        }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        activeCall = call
        call.registerCallback(callback)
        showCallNotification(call)
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        if (activeCall === call) activeCall = null
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        super.onCallRemoved(call)
    }

    private fun showCallNotification(call: Call) {
        createChannel()
        val handle = call.details.handle
        val number = handle?.schemeSpecificPart.orEmpty()
        val displayName = call.details.callerDisplayName?.takeIf { it.isNotBlank() }
            ?: number.ifBlank { "Numero sconosciuto" }
        val incoming = call.state == Call.STATE_RINGING
        val openIntent = Intent(this, InCallActivity::class.java)
        val contentPendingIntent = PendingIntent.getActivity(
            this, 1, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle(if (incoming) "Chiamata in arrivo" else "SONIX • Chiamata")
            .setContentText(displayName)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(call.state != Call.STATE_DISCONNECTED)
            .setAutoCancel(false)
            .setContentIntent(contentPendingIntent)
            .setFullScreenIntent(contentPendingIntent, incoming)
            .build()
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Chiamate SONIX", NotificationManager.IMPORTANCE_HIGH)
                )
            }
        }
    }
}
