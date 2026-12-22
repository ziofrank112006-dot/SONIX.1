package it.sonix.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import androidx.core.content.ContextCompat

data class SonixCall(
    val id: String,
    val number: String,
    val name: String?,
    val type: Int,
    val date: Long,
    val durationSeconds: Long
)

class DialerRepository(private val context: Context) {
    fun hasCallLogPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
            PackageManager.PERMISSION_GRANTED

    fun recentCalls(limit: Int = 100): List<SonixCall> {
        if (!hasCallLogPermission()) return emptyList()
        val result = mutableListOf<SonixCall>()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION
        )
        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val id = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
                val number = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val name = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val type = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val date = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val duration = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
                while (cursor.moveToNext() && result.size < limit) {
                    result += SonixCall(
                        id = cursor.getString(id),
                        number = cursor.getString(number).orEmpty(),
                        name = cursor.getString(name),
                        type = cursor.getInt(type),
                        date = cursor.getLong(date),
                        durationSeconds = cursor.getLong(duration)
                    )
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        }
        return result
    }

    /**
     * Heuristica locale e prudente: segnala soltanto numeri non riconosciuti
     * che compaiono almeno tre volte nel registro degli ultimi 30 giorni.
     * Non blocca mai le chiamate e non consulta database online.
     */
    fun suspiciousLabel(call: SonixCall, calls: List<SonixCall>, nowMillis: Long = System.currentTimeMillis()): String? {
        if (!call.name.isNullOrBlank() || call.number.isBlank()) return null
        val cutoff = nowMillis - 30L * 24L * 60L * 60L * 1000L
        val repeated = calls.count {
            it.number == call.number &&
                it.date >= cutoff &&
                it.type in setOf(
                    CallLog.Calls.INCOMING_TYPE,
                    CallLog.Calls.MISSED_TYPE,
                    CallLog.Calls.REJECTED_TYPE
                )
        }
        return if (repeated >= 3) "Possibile numero insistente • $repeated chiamate in 30 giorni" else null
    }

    fun openDialer(number: String) {
        val clean = number.trim()
        if (clean.isBlank()) return
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", clean, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
