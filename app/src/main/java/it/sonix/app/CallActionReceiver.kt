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
        const val EXTRA_CALL_TOKEN = "it.sonix.app.extra.CALL_TOKEN"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val target = SonixInCallService.findCall(intent.getStringExtra(EXTRA_CALL_TOKEN)) ?: return
        when (intent.action) {
            ACTION_ANSWER -> if (target.state == Call.STATE_RINGING) SonixInCallService.answer(target)
            ACTION_REJECT -> if (target.state == Call.STATE_RINGING) SonixInCallService.reject(target)
            ACTION_HANG_UP -> if (target.state != Call.STATE_DISCONNECTED) SonixInCallService.disconnect(target)
        }
    }
}
