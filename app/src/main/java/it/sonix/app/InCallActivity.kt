package it.sonix.app

import android.app.Activity
import android.os.Bundle
import android.telecom.Call
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class InCallActivity : Activity() {
    private lateinit var root: LinearLayout
    private val callCallbacks = mutableMapOf<Call, Call.Callback>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        callCallbacks.forEach { (call, callback) -> call.unregisterCallback(callback) }
        callCallbacks.clear()
        super.onDestroy()
    }

    private fun render() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setPadding(28, 48, 28, 32)
            setBackgroundColor(android.graphics.Color.rgb(5, 10, 18))
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        })
        refresh()
    }

    private fun refresh() {
        if (!::root.isInitialized) return
        val currentCalls = SonixInCallService.calls.sortedByDescending { it.state == Call.STATE_RINGING }
        currentCalls.forEach { call ->
            if (!callCallbacks.containsKey(call)) {
                val callback = object : Call.Callback() {
                    override fun onStateChanged(call: Call, state: Int) = runOnUiThread { refresh() }
                    override fun onDetailsChanged(call: Call, details: Call.Details) = runOnUiThread { refresh() }
                }
                callCallbacks[call] = callback
                call.registerCallback(callback)
            }
        }
        callCallbacks.keys.filter { it !in currentCalls }.toList().forEach { call ->
            call.unregisterCallback(callCallbacks.remove(call))
        }
        root.removeAllViews()
        val header = TextView(this).apply {
            text = "SONIX • CHIAMATE"
            textSize = 23f
            setTextColor(android.graphics.Color.WHITE)
            gravity = Gravity.CENTER
        }
        root.addView(header, LinearLayout.LayoutParams(-1, -2))
        if (currentCalls.isEmpty()) {
            root.addView(TextView(this).apply {
                text = "Nessuna chiamata attiva"
                textSize = 16f
                setTextColor(android.graphics.Color.LTGRAY)
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 36 })
            return
        }
        val audioRoutes = SonixInCallService.supportedAudioRoutes()
        val audioPanel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        if ((audioRoutes and android.telecom.CallAudioState.ROUTE_EARPIECE) != 0) {
            audioPanel.addView(actionButton("TELEFONO") {
                SonixInCallService.setAudioRoute(android.telecom.CallAudioState.ROUTE_EARPIECE)
            })
        }
        if ((audioRoutes and android.telecom.CallAudioState.ROUTE_SPEAKER) != 0) {
            audioPanel.addView(actionButton("VIVAVOCE") {
                SonixInCallService.setAudioRoute(android.telecom.CallAudioState.ROUTE_SPEAKER)
            })
        }
        if ((audioRoutes and android.telecom.CallAudioState.ROUTE_BLUETOOTH) != 0) {
            audioPanel.addView(actionButton("BLUETOOTH") {
                SonixInCallService.setAudioRoute(android.telecom.CallAudioState.ROUTE_BLUETOOTH)
            })
        }
        root.addView(audioPanel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 14 })
        currentCalls.forEachIndexed { index, call ->
            val number = call.details.handle?.schemeSpecificPart.orEmpty()
            val name = call.details.callerDisplayName?.takeIf { it.isNotBlank() }
                ?: CallIdentityResolver(this).displayName(number)
                ?: "Numero sconosciuto"
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(18, 18, 18, 18)
                setBackgroundColor(android.graphics.Color.rgb(15, 31, 45))
            }
            val title = TextView(this).apply {
                text = name
                textSize = 21f
                setTextColor(android.graphics.Color.WHITE)
            }
            val numberLabel = TextView(this).apply {
                text = number.takeIf { it.isNotBlank() } ?: "Numero non disponibile"
                textSize = 15f
                setTextColor(android.graphics.Color.rgb(90, 205, 235))
            }
            val status = TextView(this).apply {
                text = when (call.state) {
                    Call.STATE_RINGING -> if (index > 0 || currentCalls.any { it !== call && it.state == Call.STATE_ACTIVE }) "SECONDA CHIAMATA IN ARRIVO" else "Chiamata in arrivo"
                    Call.STATE_DIALING -> "Chiamata in uscita"
                    Call.STATE_ACTIVE -> "Chiamata in corso"
                    Call.STATE_HOLDING -> "In attesa"
                    Call.STATE_DISCONNECTED -> "Terminata"
                    else -> "Connessione…"
                }
                textSize = 14f
                setTextColor(android.graphics.Color.LTGRAY)
            }
            card.addView(title)
            card.addView(numberLabel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 4 })
            card.addView(status, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8 })
            if (call.state == Call.STATE_RINGING &&
                (index > 0 || currentCalls.any { it !== call && it.state == Call.STATE_ACTIVE })) {
                card.setBackgroundColor(android.graphics.Color.rgb(24, 67, 83))
                status.text = "▌  SECONDA CHIAMATA • SCEGLI SE RISPONDERE"
                status.setTextColor(android.graphics.Color.rgb(120, 230, 255))
            }
            if (call.state == Call.STATE_RINGING) {
                card.addView(actionButton("RISPONDI") { SonixInCallService.answer(call); refresh() })
                card.addView(actionButton("RIFIUTA") { SonixInCallService.reject(call); refresh() })
            } else {
                if (call.state == Call.STATE_ACTIVE) {
                    card.addView(actionButton("METTI IN ATTESA") { SonixInCallService.hold(call); refresh() })
                } else if (call.state == Call.STATE_HOLDING) {
                    card.addView(actionButton("RIPRENDI") { SonixInCallService.unhold(call); refresh() })
                }
                card.addView(actionButton("TERMINA CHIAMATA") { SonixInCallService.disconnect(call); refresh() })
            }
            root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 18 })
        }
    }

    private fun actionButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            setOnClickListener { action() }
        }
}
