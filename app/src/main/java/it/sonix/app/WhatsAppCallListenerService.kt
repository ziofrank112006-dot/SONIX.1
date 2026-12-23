package it.sonix.app

import android.app.Notification
import android.net.Uri
import android.provider.ContactsContract
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.io.File
import java.util.concurrent.Executors
import dev.ihorshevchuk.piper.engine.PiperCreateOptions
import dev.ihorshevchuk.piper.engine.PiperEngine
import dev.ihorshevchuk.piper.player.PiperPlayer

/**
 * Legge esclusivamente le notifiche di chiamata WhatsApp.
 * Non interagisce con i pulsanti di risposta/rifiuto e non apre WhatsApp.
 */
class WhatsAppCallListenerService : NotificationListenerService() {
    private var tts: TextToSpeech? = null
    private val ttsReady = AtomicBoolean(false)
    private val speechExecutor = Executors.newSingleThreadExecutor()
    private val piperPlayer = PiperPlayer()
    @Volatile private var piperEngine: PiperEngine? = null
    @Volatile private var lastAnnouncementKey: String? = null
    @Volatile private var lastAnnouncementAt: Long = 0L

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(applicationContext) { status ->
            if (status != TextToSpeech.SUCCESS) return@TextToSpeech
            val engine = tts ?: return@TextToSpeech
            val italianOffline = engine.voices
                ?.filter { it.locale.language == "it" && !it.isNetworkConnectionRequired }
                ?.maxByOrNull { it.quality }
            if (italianOffline != null) {
                engine.voice = italianOffline
                ttsReady.set(true)
            } else {
                Log.w(TAG, "Nessuna voce italiana offline disponibile per annunciare la chiamata WhatsApp")
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
        val combined = listOf(title, text, bigText).filter { it.isNotBlank() }.joinToString(" ")

        if (sbn.packageName == WHATSAPP_PACKAGE && isIncomingCallNotification(notification, combined)) {
            val now = System.currentTimeMillis()
            val key = "${sbn.key}:call:$title:$text"
            if (key != lastAnnouncementKey || now - lastAnnouncementAt >= 12_000L) {
                lastAnnouncementKey = key
                lastAnnouncementAt = now
                val caller = resolveContactName(extractCaller(title, text, bigText))
                val announcement = if (caller.isBlank())
                    "Ti sta chiamando un contatto WhatsApp, nome non disponibile."
                else "Ti sta chiamando $caller su WhatsApp."
                speakAnnouncement(announcement, "sonix-whatsapp-$now")
            }
            return
        }

        // Per i messaggi viene letto soltanto il mittente (titolo), mai il contenuto.
        if (!isMessageNotification(sbn, notification, combined)) return
        if (title.isBlank() || isGenericMessageTitle(title)) return
        val now = System.currentTimeMillis()
        val key = "${sbn.key}:message:$title:${sbn.postTime}"
        if (key == lastAnnouncementKey && now - lastAnnouncementAt < 12_000L) return
        lastAnnouncementKey = key
        lastAnnouncementAt = now
        val announcement = "Hai un messaggio da ${resolveContactName(title)}."
        speakAnnouncement(announcement, "sonix-message-$now")
    }


    /** Annuncia mittente e chiamate con la voce Piper Serena High inclusa nell'app. */
    private fun speakAnnouncement(text: String, utteranceId: String) {
        speechExecutor.execute {
            try {
                val engine = piperEngine ?: run {
                    val voiceDir = File(filesDir, "sonix-voice").apply { mkdirs() }
                    val model = File(voiceDir, "it_IT-serena-high.onnx")
                    val config = File(voiceDir, "it_IT-serena-high.onnx.json")
                    if (!model.isFile || model.length() < 1_000_000L) copyAssetFile("it_IT-serena-high.onnx", model)
                    if (!config.isFile || config.length() < 100L) copyAssetFile("it_IT-serena-high.onnx.json", config)
                    val espeak = File(filesDir, "espeak-ng-data")
                    if (!File(espeak, "lang").isDirectory || !File(espeak, "voices").isDirectory) {
                        copyAssetDirectory("espeak-ng-data", espeak)
                    }
                    PiperEngine(
                        PiperCreateOptions(
                            modelPath = model.absolutePath,
                            configPath = config.absolutePath,
                            espeakDataPath = espeak.absolutePath
                        ),
                        appFilesDir = filesDir
                    ).also { piperEngine = it }
                }
                piperPlayer.play(engine, text)
            } catch (error: Exception) {
                Log.w(TAG, "Piper non disponibile; provo TTS offline Android", error)
                if (ttsReady.get()) tts?.speak(text, TextToSpeech.QUEUE_ADD, null, utteranceId)
            }
        }
    }

    private fun copyAssetFile(assetPath: String, destination: File) {
        destination.parentFile?.mkdirs()
        assets.open(assetPath).use { input ->
            destination.outputStream().use { output -> input.copyTo(output) }
        }
    }

    private fun copyAssetDirectory(assetPath: String, destination: File) {
        destination.mkdirs()
        val children = assets.list(assetPath).orEmpty()
        if (children.isEmpty()) {
            copyAssetFile(assetPath, destination)
        } else {
            children.forEach { child -> copyAssetDirectory("$assetPath/$child", File(destination, child)) }
        }
    }

    private fun isMessageNotification(
        sbn: StatusBarNotification,
        notification: Notification,
        content: String
    ): Boolean {
        if (notification.category == Notification.CATEGORY_CALL) return false
        if (sbn.isOngoing || notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        val knownMessagingApp = sbn.packageName in MESSAGING_PACKAGES
        val messageCategory = notification.category == Notification.CATEGORY_MESSAGE
        if (!knownMessagingApp && !messageCategory) return false
        val value = content.lowercase(Locale.ITALY)
        return !listOf("chiamata", "videochiamata", "incoming call", "voice call", "video call").any { value.contains(it) }
    }

    private fun isGenericMessageTitle(title: String): Boolean =
        title.lowercase(Locale.ITALY) in setOf(
            "whatsapp", "whatsapp business", "messaggi", "messages",
            "telegram", "messenger", "instagram", "discord", "signal"
        )

    private fun resolveContactName(rawCaller: String): String {
        if (rawCaller.isBlank()) return ""
        val digits = rawCaller.filter { it.isDigit() }
        if (digits.length < 5 || !rawCaller.matches(Regex("[+0-9 ()-]+"))) return rawCaller
        return try {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(rawCaller)
            )
            contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
            } ?: rawCaller
        } catch (error: SecurityException) {
            Log.w(TAG, "Accesso rubrica non concesso: annuncio il dato mostrato da WhatsApp", error)
            rawCaller
        } catch (error: Exception) {
            Log.w(TAG, "Impossibile associare il numero WhatsApp a un contatto", error)
            rawCaller
        }
    }

    private fun isIncomingCallNotification(notification: Notification, content: String): Boolean {
        if (notification.category == Notification.CATEGORY_CALL) return true
        val value = content.lowercase(Locale.ITALY)
        val callWords = listOf(
            "chiamata", "videochiamata", "chiamata vocale", "chiamata video",
            "incoming call", "voice call", "video call", "calling"
        )
        return callWords.any { value.contains(it) }
    }

    private fun extractCaller(title: String, text: String, bigText: String): String {
        val genericTitles = setOf("whatsapp", "whatsapp business", "chiamata whatsapp", "whatsapp call")
        if (title.isNotBlank() && title.lowercase(Locale.ITALY) !in genericTitles &&
            !title.contains("chiamata in arrivo", ignoreCase = true) &&
            !title.contains("incoming call", ignoreCase = true)
        ) return title

        val all = listOf(text, bigText).filter { it.isNotBlank() }
        val patterns = listOf(
            Regex("(?:chiamata|videochiamata|voice call|video call|call)\\s+(?:da|from)\\s+(.+)", RegexOption.IGNORE_CASE),
            Regex("(?:da|from)\\s+(.+)", RegexOption.IGNORE_CASE)
        )
        for (value in all) {
            for (pattern in patterns) {
                val match = pattern.find(value)
                val candidate = match?.groupValues?.getOrNull(1)?.trim()?.trimEnd('.', '!', ',')
                if (!candidate.isNullOrBlank() && candidate.lowercase(Locale.ITALY) !in genericTitles) return candidate
            }
        }
        return ""
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        speechExecutor.shutdownNow()
        piperPlayer.stop()
        piperEngine?.close()
        piperEngine = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "SONIX-WHATSAPP"
        private const val WHATSAPP_PACKAGE = "com.whatsapp"
        private val MESSAGING_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging", "com.android.mms", "org.telegram.messenger", "com.facebook.orca", "com.instagram.android", "com.discord", "org.thoughtcrime.securesms", "com.viber.voip")
    }
}
