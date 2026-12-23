package it.sonix.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telecom.Call

class CallActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_ANSWER = "it.sonix.app.action.ANSWER_CALL"
        const val ACTION_REJECT = "it.sonix.app.action.REJECT_CALL"
        const val ACTION_HANG_UP = "it.sonix.app.action.HANG_UP"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_HANG_UP) {
            SonixInCallService.activeCall?.let { SonixInCallService.disconnect(it) }
            return
        }
        val ringing = SonixInCallService.calls.firstOrNull { it.state == Call.STATE_RINGING } ?: return
        when (intent.action) {
            ACTION_ANSWER -> SonixInCallService.answer(ringing)
            ACTION_REJECT -> SonixInCallService.reject(ringing)
        }
    }
}
