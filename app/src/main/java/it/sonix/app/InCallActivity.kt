package it.sonix.app

import android.app.Activity
import android.os.Bundle
import android.telecom.Call
import android.telecom.VideoProfile
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class InCallActivity : Activity() {
    private lateinit var title: TextView
    private lateinit var state: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 48, 32, 48)
            setBackgroundColor(android.graphics.Color.rgb(5, 10, 18))
        }
        title = TextView(this).apply {
            textSize = 26f
            setTextColor(android.graphics.Color.WHITE)
            gravity = Gravity.CENTER
        }
        state = TextView(this).apply {
            textSize = 16f
            setTextColor(android.graphics.Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        val answer = Button(this).apply {
            text = "RISPONDI"
            setOnClickListener {
                SonixInCallService.activeCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
                refresh()
            }
        }
        val hangUp = Button(this).apply {
            text = "TERMINA / RIFIUTA"
            setOnClickListener {
                SonixInCallService.activeCall?.disconnect()
                finish()
            }
        }
        root.addView(title, LinearLayout.LayoutParams(-1, -2))
        root.addView(state, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 24 })
        root.addView(answer, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 48 })
        root.addView(hangUp, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 16 })
        setContentView(root)
        refresh()
    }

    private fun refresh() {
        val call = SonixInCallService.activeCall ?: run {
            title.text = "SONIX"
            state.text = "Nessuna chiamata attiva"
            return
        }
        val number = call.details.handle?.schemeSpecificPart.orEmpty()
        title.text = call.details.callerDisplayName?.takeIf { it.isNotBlank() }
            ?: number.ifBlank { "Numero sconosciuto" }
        state.text = when (call.state) {
            Call.STATE_RINGING -> "Chiamata in arrivo"
            Call.STATE_DIALING -> "Chiamata in uscita"
            Call.STATE_ACTIVE -> "Chiamata in corso"
            Call.STATE_HOLDING -> "Chiamata in attesa"
            Call.STATE_DISCONNECTED -> "Chiamata terminata"
            else -> "Connessione…"
        }
    }
}
