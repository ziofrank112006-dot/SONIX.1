package it.sonix.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.net.Uri
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import androidx.core.app.NotificationCompat
import java.util.UUID
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

class SonixInCallService : InCallService() {
    companion object {
        private val liveCalls = CopyOnWriteArrayList<Call>()
        private val callTokens = IdentityHashMap<Call, String>()
        private val callsByToken = ConcurrentHashMap<String, Call>()
        val calls: List<Call> get() = liveCalls.toList()

        @Synchronized
        fun tokenFor(call: Call): String {
            return callTokens[call] ?: UUID.randomUUID().toString().also {
                callTokens[call] = it
                callsByToken[it] = call
            }
        }

        fun findCall(token: String?): Call? =
            token?.let { callsByToken[it] }

        @Synchronized
        fun forgetCall(call: Call) {
            callTokens.remove(call)?.let { callsByToken.remove(it) }
        }
        val activeCall: Call?
            get() = liveCalls.firstOrNull { it.state == Call.STATE_ACTIVE }
                ?: liveCalls.firstOrNull { it.state == Call.STATE_RINGING }
                ?: liveCalls.firstOrNull()

        const val CHANNEL_ID = "sonix_calls"
        const val NOTIFICATION_ID = 7301
        @Volatile private var serviceInstance: SonixInCallService? = null

        fun setAudioRoute(route: Int) {
            serviceInstance?.setAudioRoute(route)
        }

        fun supportedAudioRoutes(): Int =
            serviceInstance?.callAudioState?.supportedRouteMask ?: CallAudioState.ROUTE_EARPIECE

        fun answer(call: Call) = call.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY)
        fun reject(call: Call) = call.reject(false, null)
        fun disconnect(call: Call) = call.disconnect()
        fun hold(call: Call) = call.hold()
        fun unhold(call: Call) = call.unhold()
    }

    override fun onCreate() {
        super.onCreate()
        serviceInstance = this
    }

    override fun onDestroy() {
        if (serviceInstance === this) serviceInstance = null
        super.onDestroy()
    }

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            showCallNotification()
            if (state == Call.STATE_DISCONNECTED) {
                liveCalls.remove(call)
                forgetCall(call)
            }
        }
        override fun onDetailsChanged(call: Call, details: Call.Details) {
            showCallNotification()
        }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        liveCalls.addIfAbsent(call)
        call.registerCallback(callback)
        showCallNotification()
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        liveCalls.remove(call)
        forgetCall(call)
        showCallNotification()
        super.onCallRemoved(call)
    }

    private fun showCallNotification() {
        createChannel()
        val current = liveCalls.firstOrNull { it.state == Call.STATE_RINGING }
            ?: liveCalls.firstOrNull { it.state == Call.STATE_ACTIVE }
            ?: liveCalls.firstOrNull()
        val manager = getSystemService(NotificationManager::class.java)
        if (current == null) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        val number = current.details.handle?.schemeSpecificPart.orEmpty()
        val displayName = current.details.callerDisplayName?.takeIf { it.isNotBlank() }
            ?: CallIdentityResolver(this).displayName(number)
            ?: number.ifBlank { "Numero sconosciuto" }
        val incoming = current.state == Call.STATE_RINGING
        val openIntent = Intent(this, InCallActivity::class.java)
        val pending = PendingIntent.getActivity(
            this, 1, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val person = androidx.core.app.Person.Builder()
            .setName(displayName)
            .setImportant(true)
            .build()
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle(if (incoming) "Chiamata in arrivo" else "SONIX • Chiamata")
            .setContentText(
                listOf(displayName, number).filter { it.isNotBlank() }.distinct().joinToString(" • ") +
                    if (liveCalls.count { it.state == Call.STATE_RINGING } > 1 ||
                        (liveCalls.size > 1 && incoming && liveCalls.any { it !== current && it.state != Call.STATE_DISCONNECTED })
                    ) " • seconda chiamata" else ""
            )
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(pending)
            .setFullScreenIntent(pending, incoming)

        val callToken = tokenFor(current)
        if (incoming) {
            val answer = callActionPendingIntent(current, CallActionReceiver.ACTION_ANSWER)
            val reject = callActionPendingIntent(current, CallActionReceiver.ACTION_REJECT)
            builder.setStyle(NotificationCompat.CallStyle.forIncomingCall(person, reject, answer))
        } else {
            val hangUp = callActionPendingIntent(current, CallActionReceiver.ACTION_HANG_UP)
            builder.setStyle(NotificationCompat.CallStyle.forOngoingCall(person, hangUp))
        }
        manager.notify(NOTIFICATION_ID, builder.build())
    }

    private fun callActionPendingIntent(call: Call, action: String): PendingIntent {
        val token = tokenFor(call)
        val intent = Intent(this, CallActionReceiver::class.java)
            .setAction(action)
            .putExtra(CallActionReceiver.EXTRA_CALL_TOKEN, token)
            .setData(Uri.parse("sonix-call-action://$action/$token"))
        return PendingIntent.getBroadcast(
            this,
            token.hashCode() * 31 + action.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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
