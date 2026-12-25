package it.sonix.app

import android.Manifest
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.pm.PackageManager
import android.app.role.RoleManager
import android.content.Intent
import android.telecom.TelecomManager
import android.os.Build
import android.provider.CallLog
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import java.io.File
import java.util.concurrent.Executors
import dev.ihorshevchuk.piper.engine.PiperCreateOptions
import dev.ihorshevchuk.piper.engine.PiperEngine
import dev.ihorshevchuk.piper.player.PiperPlayer
import java.text.DateFormat
import java.util.Date
import java.text.Normalizer

private val Night = Color(0xFF050A12)
private val Cyan = Color(0xFF42D9FF)
private val Muted = Color(0xFF91A9B8)

class MainActivity : ComponentActivity() {
    private val voiceExecutor = Executors.newSingleThreadExecutor()
    private val piperPlayer = PiperPlayer()
    @Volatile private var piperEngine: PiperEngine? = null
    private val initialDialNumber = mutableStateOf("")
    private val isDefaultDialer = mutableStateOf(false)
    private var speechRecognizer: SpeechRecognizer? = null
    private var pendingCallNumber: String? = null
    private var pendingContactChoices: List<SonixContact> = emptyList()
    private var voiceLoopEnabled = false
    private val voiceHandler = Handler(Looper.getMainLooper())
    private var voiceStatusCallback: ((String) -> Unit)? = null
    private var systemTts: TextToSpeech? = null
    @Volatile private var systemTtsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initialDialNumber.value = intent?.data?.schemeSpecificPart.orEmpty()
        refreshDialerRoleStatus()
        systemTts = TextToSpeech(this) { result ->
            if (result == TextToSpeech.SUCCESS) {
                val tts = systemTts ?: return@TextToSpeech
                val offlineItalianVoice = tts.voices
                    ?.filter { it.locale.language == "it" && !it.isNetworkConnectionRequired }
                    ?.maxByOrNull { it.quality }
                if (offlineItalianVoice != null) {
                    tts.voice = offlineItalianVoice
                    systemTtsReady = true
                } else {
                    android.util.Log.w("SONIX-VOICE", "Nessuna voce italiana offline installata sul dispositivo")
                }
            }
        }
        setContent {
            MaterialTheme {
                SonixHome(
                    contactsRepository = ContactsRepository(this),
                    dialerRepository = DialerRepository(this),
                    favoritesRepository = FavoritesRepository(this),
                    initialDialNumber = initialDialNumber.value,
                    isDefaultDialer = isDefaultDialer.value,
                    onRequestDialerRole = { requestDefaultDialerRole() },
                    onStartVoice = { status -> startOfflineVoice(ContactsRepository(this), status) },
                    onTestVoice = { speakOffline("Ciao, sono SONIX. Sono pronta. Come posso aiutarti?") }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        initialDialNumber.value = intent.data?.schemeSpecificPart.orEmpty()
    }

    /** Usa Serena/Piper se il modello è presente; altrimenti solo una voce italiana locale già installata. */
    private fun speakOffline(text: String) {
        voiceExecutor.execute {
            try {
                val engine = piperEngine ?: run {
                    val voiceDir = File(filesDir, "sonix-voice").apply { mkdirs() }
                    val model = File(voiceDir, "it_IT-serena-high.onnx")
                    val config = File(voiceDir, "it_IT-serena-high.onnx.json")
                    if (!model.isFile || model.length() < 1_000_000L) copyAssetFile("it_IT-serena-high.onnx", model)
                    if (!config.isFile || config.length() < 100L) copyAssetFile("it_IT-serena-high.onnx.json", config)
                    val espeak = File(filesDir, "espeak-ng-data")
                    if (!File(espeak, "lang").isDirectory || !File(espeak, "voices").isDirectory) copyAssetDirectory("espeak-ng-data", espeak)
                    PiperEngine(PiperCreateOptions(modelPath = model.absolutePath, configPath = config.absolutePath, espeakDataPath = espeak.absolutePath), appFilesDir = filesDir).also { piperEngine = it }
                }
                piperPlayer.play(engine, text)
            } catch (error: Exception) {
                android.util.Log.w("SONIX-VOICE", "Modello Piper non disponibile; provo la voce italiana offline di Android", error)
                runOnUiThread {
                    if (systemTtsReady) {
                        systemTts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sonix-fallback-${System.currentTimeMillis()}")
                    } else {
                        android.util.Log.w("SONIX-VOICE", "Voce italiana offline non installata: sintesi vocale non disponibile")
                    }
                }
            }
        }
    }

    private fun copyAssetFile(assetPath: String, destination: File) {
        destination.parentFile?.mkdirs()
        assets.open(assetPath).use { input -> destination.outputStream().use { output -> input.copyTo(output) } }
    }

    private fun copyAssetDirectory(assetPath: String, destination: File) {
        destination.mkdirs()
        val children = assets.list(assetPath).orEmpty()
        if (children.isEmpty()) copyAssetFile(assetPath, destination)
        else children.forEach { child -> copyAssetDirectory("$assetPath/$child", File(destination, child)) }
    }

    private fun startOfflineVoice(repository: ContactsRepository, status: (String) -> Unit) {
        voiceLoopEnabled = true
        voiceStatusCallback = status
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        ) {
            voiceLoopEnabled = false
            status("Riconoscimento vocale offline non disponibile su questo dispositivo. Nessun servizio online verrà usato.")
            return
        }
        speechRecognizer?.destroy()
        val recognizer = try {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        } catch (_: Exception) {
            voiceLoopEnabled = false
            status("Impossibile avviare il riconoscimento vocale offline.")
            return
        }
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { status("Ti ascolto…") }
            override fun onBeginningOfSpeech() { status("Sto ascoltando…") }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { status("Elaboro il comando…") }
            override fun onError(error: Int) {
                recognizer.destroy()
                if (speechRecognizer === recognizer) speechRecognizer = null
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    voiceLoopEnabled = false
                    status("Permesso microfono non disponibile.")
                } else {
                    status("Ti ascolto. Ripeti il comando.")
                    scheduleVoiceRestart(repository, status, 650L)
                }
            }
            override fun onResults(results: Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                recognizer.destroy()
                if (speechRecognizer === recognizer) speechRecognizer = null
                handleVoiceCommand(spoken, repository, status)
                scheduleVoiceRestart(repository, status, 1800L)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        status("Avvio ascolto offline…")
        try {
            recognizer.startListening(intent)
        } catch (_: Exception) {
            recognizer.destroy()
            if (speechRecognizer === recognizer) speechRecognizer = null
            voiceLoopEnabled = false
            status("Il riconoscimento vocale offline non è riuscito ad avviarsi.")
        }
    }

    private fun scheduleVoiceRestart(
        repository: ContactsRepository,
        status: (String) -> Unit,
        delayMillis: Long
    ) {
        voiceHandler.removeCallbacksAndMessages(null)
        voiceHandler.postDelayed({
            if (voiceLoopEnabled && !isFinishing &&
                lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
                speechRecognizer == null
            ) {
                startOfflineVoice(repository, status)
            }
        }, delayMillis)
    }

    override fun onPause() {
        voiceHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        speechRecognizer = null
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        refreshDialerRoleStatus()
        if (voiceLoopEnabled && speechRecognizer == null) {
            val callback = voiceStatusCallback
            if (callback != null) {
                scheduleVoiceRestart(ContactsRepository(this), callback, 500L)
            }
        }
    }

    private fun handleVoiceCommand(spoken: String, repository: ContactsRepository, status: (String) -> Unit) {
        val command = normalizeVoice(spoken)
        if (command.isBlank()) {
            status("Non ho capito. Premi il microfono e riprova.")
            return
        }
        if (pendingCallNumber != null) {
            when {
                command.contains("procedi") || command.contains("confermo") -> {
                    val number = pendingCallNumber ?: return
                    pendingCallNumber = null
                    if (checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                        placeConfirmedCall(number, status)
                    } else {
                        pendingCallNumber = number
                        requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), 741)
                        status("Concedi il permesso telefono per avviare la chiamata.")
                    }
                }
                command.contains("non procedere") || command.contains("annulla") -> {
                    pendingCallNumber = null
                    speakOffline("Chiamata annullata.")
                    status("Chiamata annullata.")
                }
                else -> status("Per confermare dì procedi. Per annullare dì non procedere.")
            }
            return
        }
        if (pendingContactChoices.isNotEmpty()) {
            if (command.contains("annulla") || command.contains("cancella") || command.contains("lascia stare")) {
                pendingContactChoices = emptyList()
                status("Selezione contatto annullata.")
                speakOffline("Va bene, selezione annullata.")
                return
            }
            val selected = pendingContactChoices.filter { normalizeVoice(it.displayName) == command }
            when {
                selected.size == 1 -> {
                    val contact = selected.single()
                    pendingContactChoices = emptyList()
                    pendingCallNumber = contact.phoneNumber
                    speakOffline("Vuoi chiamare ${contact.displayName}? Per confermare pronuncia procedi, per annullare pronuncia non procedere.")
                    status("Conferma chiamata a ${contact.displayName}: dì procedi oppure non procedere.")
                }
                selected.size > 1 -> {
                    pendingContactChoices = emptyList()
                    status("Questo contatto ha più numeri. Apri la rubrica e scegli il numero da chiamare.")
                }
                else -> status("Non ho riconosciuto il nome completo. Pronuncia nome e cognome del contatto, oppure dì annulla.")
            }
            return
        }
        val target = command
            .removePrefix("per favore ")
            .removePrefix("chiama il numero ")
            .removePrefix("telefona a ")
            .removePrefix("chiama ")
            .trim()
        if (target == command) {
            status("Comando non riconosciuto. Prova: chiama seguito dal nome.")
            return
        }
        val isPhoneNumber = target.any { it.isDigit() } &&
            target.all { it.isDigit() || it == '+' || it == ' ' }

        // Diagnostica esplicita: non confondere un permesso mancante o una
        // rubrica vuota con un vero contatto inesistente.
        if (!isPhoneNumber && !repository.hasContactsPermission()) {
            status("Accesso alla rubrica non concesso. Apri le impostazioni di SONIX e abilita Contatti.")
            return
        }
        val allContacts = if (isPhoneNumber) emptyList() else repository.loadContacts()
        if (!isPhoneNumber && allContacts.isEmpty()) {
            status("SONIX ha accesso alla rubrica, ma non legge contatti con numero. Controlla che i contatti siano salvati sul telefono o sincronizzati.")
            return
        }
        val contacts = if (isPhoneNumber) emptyList() else repository.search(target, allContacts)
        val exactMatches = contacts.filter { normalizeVoice(it.displayName) == target }
        val candidates = exactMatches.ifEmpty { contacts }
        if (!isPhoneNumber && candidates.size > 1) {
            pendingContactChoices = candidates
            val names = candidates.map { it.displayName }.distinct().take(4).joinToString(", ")
            status("Ho trovato più contatti ($names). Pronuncia nome e cognome per scegliere quello giusto.")
            return
        }
        val match = candidates.singleOrNull()
        val number = if (isPhoneNumber) {
            target.filter { it.isDigit() || it == '+' }
        } else {
            match?.phoneNumber
        }
        if (number.isNullOrBlank()) {
            val heard = target.ifBlank { spoken }
            status("Non trovo «" + heard + "». Ho letto " + allContacts.size + " contatti con numero dalla rubrica. Controlla il nome pronunciato o il numero salvato.")
            android.util.Log.w("SONIX-CONTACTS", "Nessuna corrispondenza per '" + heard + "'; contatti caricati=" + allContacts.size)
            return
        }
        pendingCallNumber = number
        val who = match?.displayName ?: number
        speakOffline("Vuoi chiamare $who? Per confermare pronuncia procedi, per annullare pronuncia non procedere.")
        status("Conferma: premi il microfono e dì «procedi» oppure «non procedere».")
    }

    private fun normalizeVoice(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ITALY), Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
            .replace(Regex("[^a-z0-9+ ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun placeConfirmedCall(number: String, status: (String) -> Unit) {
        try {
            startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)))
            status("Chiamata avviata.")
        } catch (_: SecurityException) {
            status("Permesso chiamate non disponibile.")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 741) {
            val number = pendingCallNumber
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && number != null) {
                pendingCallNumber = null
                placeConfirmedCall(number) {}
            } else {
                pendingCallNumber = null
            }
        }
    }

    private fun refreshDialerRoleStatus() {
        isDefaultDialer.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_DIALER)
        } else {
            getSystemService(TelecomManager::class.java).defaultDialerPackage == packageName
        }
    }

    private fun requestDefaultDialerRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (!roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) return
            if (roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) {
                refreshDialerRoleStatus()
                return
            }
            startActivityForResult(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER), 740)
        } else {
            val intent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
            }
            startActivityForResult(intent, 740)
        }
    }

    override fun onDestroy() {
        voiceLoopEnabled = false
        voiceHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        speechRecognizer = null
        piperPlayer.stop()
        systemTtsReady = false
        systemTts?.stop()
        systemTts?.shutdown()
        systemTts = null
        piperEngine?.close()
        piperEngine = null
        voiceExecutor.shutdownNow()
        super.onDestroy()
    }
}

@Composable
private fun SonixHome(
    contactsRepository: ContactsRepository,
    dialerRepository: DialerRepository,
    favoritesRepository: FavoritesRepository,
    initialDialNumber: String,
    isDefaultDialer: Boolean,
    onRequestDialerRole: () -> Unit,
    onStartVoice: ((String) -> Unit) -> Unit,
    onTestVoice: () -> Unit
) {
    val selectedTab = remember { mutableStateOf("Home") }
    val hasContactsPermission = remember {
        mutableStateOf(contactsRepository.hasContactsPermission())
    }
    val contacts = remember { mutableStateOf(contactsRepository.loadContacts()) }
    val searchText = remember { mutableStateOf("") }
    val favorites = remember { mutableStateOf(favoritesRepository.load()) }
    val callLogPermission = remember { mutableStateOf(dialerRepository.hasCallLogPermission()) }
    val callLog = remember { mutableStateOf(dialerRepository.recentCalls()) }
    val callLogPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        callLogPermission.value = granted
        callLog.value = if (granted) dialerRepository.recentCalls() else emptyList()
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPermission.value = granted
        contacts.value = if (granted) contactsRepository.loadContacts() else emptyList()
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Night) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF071522), Night, Color(0xFF02050A))
                    )
                )
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SONIX", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold, letterSpacing = 5.sp)
                Text("OFFLINE FIRST", color = Cyan, fontSize = 11.sp, letterSpacing = 1.5.sp)
            }

            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("Home", "Telefono", "Contatti", "Registro").forEach { tab ->
                    Button(
                        onClick = { selectedTab.value = tab },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedTab.value == tab) Color(0xFF12516B) else Color(0xFF101D29)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) { Text(tab, fontSize = 10.sp, color = Color.White) }
                }
            }

            Spacer(Modifier.height(16.dp))
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab.value) {
                "Home" -> HomePanel(
                    onTestVoice = onTestVoice,
                    onRequestDialerRole = onRequestDialerRole,
                    onStartVoice = onStartVoice,
                    isDefaultDialer = isDefaultDialer,
                    hasContactsPermission = hasContactsPermission.value,
                    onRequestContactsPermission = {
                        permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    }
                )
                "Telefono" -> DialerPanel(
                    initialNumber = initialDialNumber,
                    contacts = contacts.value,
                    hasContactsPermission = hasContactsPermission.value,
                    onRequestContactsPermission = {
                        permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                    onDial = { dialerRepository.openDialer(it) }
                )
                "Contatti" -> ContactsPanel(
                    hasPermission = hasContactsPermission.value,
                    contacts = contacts.value,
                    query = searchText.value,
                    onQueryChange = { searchText.value = it },
                    onRequestPermission = {
                        permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                    onRefresh = { contacts.value = contactsRepository.loadContacts() },
                    repository = contactsRepository,
                    favorites = favorites.value,
                    onToggleFavorite = { contact, favorite ->
                        favorites.value = favoritesRepository.setFavorite(contact, favorite)
                    },
                    onDial = { dialerRepository.openDialer(it) }
                )
                else -> CallHistoryPanel(
                    dialerRepository = dialerRepository,
                    hasPermission = callLogPermission.value,
                    calls = callLog.value,
                    onRequestPermission = {
                        callLogPermissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
                    },
                    onRefresh = { callLog.value = dialerRepository.recentCalls() },
                    onDial = { dialerRepository.openDialer(it) }
                )
            }
            }
        }
    }
}

@Composable
private fun HomePanel(
    onTestVoice: () -> Unit,
    onRequestDialerRole: () -> Unit,
    onStartVoice: ((String) -> Unit) -> Unit,
    isDefaultDialer: Boolean,
    hasContactsPermission: Boolean,
    onRequestContactsPermission: () -> Unit
) {
    val voiceStatus = remember { mutableStateOf("Assistente vocale offline pronto") }
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartVoice { voiceStatus.value = it }
        else voiceStatus.value = "Permesso microfono negato."
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(hasContactsPermission) {
        if (!hasContactsPermission) {
            voiceStatus.value = "Per usare i comandi di chiamata, consenti prima l'accesso alla rubrica."
            onRequestContactsPermission()
            return@LaunchedEffect
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            onStartVoice { voiceStatus.value = it }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(20.dp))
        Box(
            modifier = Modifier.size(190.dp).background(
                Brush.radialGradient(listOf(Color(0xFF1A789B), Color(0xFF0B3049), Color(0xFF07111D))),
                CircleShape
            ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.size(128.dp).background(
                    Brush.radialGradient(listOf(Color(0xFFB7F4FF), Color(0xFF35CFFF), Color(0xFF12618B))),
                    CircleShape
                ),
                contentAlignment = Alignment.Center
            ) {
                Text("📞", color = Color(0xFF03101A), fontSize = 48.sp, fontWeight = FontWeight.Black)
            }
        }
        Text(
            "Sonix",
            color = Color.White,
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 3.sp
        )
        Spacer(Modifier.height(12.dp))
        Text("Sono pronta", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text("Assistente locale • nessuna connessione richiesta", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = {
                if (!hasContactsPermission) onRequestContactsPermission()
                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF12516B)),
            shape = RoundedCornerShape(18.dp)
        ) { Text("🎙 PARLA CON SONIX", color = Color.White, fontWeight = FontWeight.Bold) }
        Text(voiceStatus.value, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(14.dp))
        OutlinedButton(
            onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
            shape = RoundedCornerShape(18.dp)
        ) { Text("ATTIVA ANNUNCI CHIAMATE E MESSAGGI", color = Cyan, fontSize = 10.sp) }
        Text("SONIX annuncia chi ti chiama o chi ti scrive, senza leggere i messaggi e senza rispondere al posto tuo.", color = Muted, fontSize = 10.sp)
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onTestVoice,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D789A)),
            shape = RoundedCornerShape(18.dp)
        ) { Text("PROVA VOCE", color = Color.White, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(10.dp))
        Text(
            if (isDefaultDialer) "SONIX È L’APP TELEFONO PREDEFINITA" else "SONIX NON È ANCORA L’APP TELEFONO PREDEFINITA",
            color = if (isDefaultDialer) Color(0xFF66E6A3) else Muted,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = onRequestDialerRole, enabled = !isDefaultDialer) {
            Text(if (isDefaultDialer) "APP TELEFONO ATTIVA" else "IMPOSTA SONIX COME APP TELEFONO", color = Cyan, fontSize = 11.sp)
        }
    }
}

@Composable
private fun ContactsPanel(
    hasPermission: Boolean,
    contacts: List<SonixContact>,
    query: String,
    onQueryChange: (String) -> Unit,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    repository: ContactsRepository,
    favorites: Set<String>,
    onToggleFavorite: (SonixContact, Boolean) -> Unit,
    onDial: (String) -> Unit
) {
    val favoritesOnly = remember { mutableStateOf(false) }
    val filteredContacts = repository.search(query, contacts).filter {
        !favoritesOnly.value || favorites.contains("${it.id}:${it.phoneNumber}")
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Text("Rubrica", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (!hasPermission) {
            Text("Per mostrare i contatti sul telefono, SONIX ha bisogno del permesso Rubrica.", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRequestPermission) { Text("CONSENTI ACCESSO ALLA RUBRICA") }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { favoritesOnly.value = false }) {
                    Text("TUTTI", color = if (!favoritesOnly.value) Cyan else Muted, fontSize = 11.sp)
                }
                OutlinedButton(onClick = { favoritesOnly.value = true }) {
                    Text("★ PREFERITI", color = if (favoritesOnly.value) Cyan else Muted, fontSize = 11.sp)
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Cerca nome o numero") }
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${filteredContacts.size} contatti trovati", color = Muted, fontSize = 12.sp)
                Button(onClick = onRefresh) { Text("AGGIORNA") }
            }
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(filteredContacts, key = { "${it.id}:${it.phoneNumber}" }) { contact ->
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(contact.displayName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                if (favorites.contains("${contact.id}:${contact.phoneNumber}")) "★" else "☆",
                                color = Cyan,
                                fontSize = 22.sp,
                                modifier = Modifier
                            )
                            OutlinedButton(onClick = {
                                val key = "${contact.id}:${contact.phoneNumber}"
                                onToggleFavorite(contact, !favorites.contains(key))
                            }) { Text(if (favorites.contains("${contact.id}:${contact.phoneNumber}")) "RIMUOVI" else "PREFERITO", color = Cyan, fontSize = 9.sp) }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(contact.phoneNumber, color = Cyan, fontSize = 13.sp)
                            OutlinedButton(onClick = { onDial(contact.phoneNumber) }) {
                                Text("CHIAMA", color = Cyan, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}


private fun t9Digits(value: String): String {
    val normalized = Normalizer.normalize(value.uppercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace("\\p{Mn}+".toRegex(), "")
    val map = mapOf(
        'A' to '2', 'B' to '2', 'C' to '2',
        'D' to '3', 'E' to '3', 'F' to '3',
        'G' to '4', 'H' to '4', 'I' to '4',
        'J' to '5', 'K' to '5', 'L' to '5',
        'M' to '6', 'N' to '6', 'O' to '6',
        'P' to '7', 'Q' to '7', 'R' to '7', 'S' to '7',
        'T' to '8', 'U' to '8', 'V' to '8',
        'W' to '9', 'X' to '9', 'Y' to '9', 'Z' to '9'
    )
    return normalized.mapNotNull { character ->
        when {
            character.isDigit() -> character
            else -> map[character]
        }
    }.joinToString("")
}

/** Consente di trovare anche il cognome digitando le sue lettere sul tastierino. */
private fun t9NameMatches(name: String, digits: String): Boolean {
    if (digits.isBlank()) return false
    val words = Normalizer.normalize(name, Normalizer.Form.NFD)
        .replace("\\p{Mn}+".toRegex(), "")
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
    return words.any { t9Digits(it).startsWith(digits) } ||
        t9Digits(name).startsWith(digits)
}

@Composable
private fun DialerPanel(
    initialNumber: String,
    contacts: List<SonixContact>,
    hasContactsPermission: Boolean,
    onRequestContactsPermission: () -> Unit,
    onDial: (String) -> Unit
) {
    val number = remember(initialNumber) { mutableStateOf(initialNumber) }
    val typedDigits = number.value.filter { it.isDigit() }
    val matchingContacts = remember(typedDigits, contacts) {
        if (typedDigits.isBlank()) emptyList()
        else contacts.filter { contact ->
            t9NameMatches(contact.displayName, typedDigits) ||
                contact.phoneNumber.filter { it.isDigit() }.startsWith(typedDigits)
        }.take(5)
    }
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#")
    val rotations = listOf(-12f, 45f, 90f, -45f, 8f, -8f, 25f, -90f, 12f, -18f, 0f, 32f)

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "TASTIERINO",
            color = Cyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 5.sp
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(54.dp),
            contentAlignment = Alignment.Center
        ) {
            if (number.value.isBlank()) {
                Text("INSERISCI NUMERO", color = Muted.copy(alpha = 0.65f), fontSize = 11.sp, letterSpacing = 2.sp)
            }
            BasicTextField(
                value = number.value,
                onValueChange = { value ->
                    number.value = value.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }.take(40)
                },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = Color.White,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 3.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    shadow = Shadow(Cyan.copy(alpha = 0.75f), Offset.Zero, 18f)
                ),
                cursorBrush = SolidColor(Cyan),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            )
        }
        if (typedDigits.isNotBlank()) {
            if (!hasContactsPermission) {
                OutlinedButton(onClick = onRequestContactsPermission) {
                    Text("CONSENTI RICERCA CONTATTI", color = Cyan, fontSize = 10.sp)
                }
            } else if (matchingContacts.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                        .background(Color(0xFF102536), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    matchingContacts.forEach { contact ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onDial(contact.phoneNumber) }
                                .padding(vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(contact.displayName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(contact.phoneNumber, color = Muted, fontSize = 11.sp)
                            }
                            Text("CHIAMA", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        keys.forEachIndexed { index, key ->
            if (index % 3 == 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(69.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    (index until index + 3).forEach { keyIndex ->
                        val digit = keys[keyIndex]
                        FloatingKey(
                            digit = digit,
                            baseRotation = rotations[keyIndex],
                            phaseDelay = keyIndex * 170,
                            onClick = { number.value += digit },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "⌫",
                color = Color(0xFF7DEBFF),
                fontSize = 31.sp,
                modifier = Modifier.clickable { number.value = number.value.dropLast(1) }
                    .graphicsLayer { rotationZ = -18f }
            )
            Box(
                modifier = Modifier
                    .clickable { if (number.value.any { it.isDigit() || it == '+' || it == '*' || it == '#' }) onDial(number.value) }
                    .background(
                        Brush.radialGradient(listOf(Color(0xFF4DF5FF).copy(alpha = 0.35f), Color.Transparent)),
                        CircleShape
                    )
                    .padding(horizontal = 26.dp, vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "CHIAMATA",
                    color = Color(0xFF8CFFDA),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp,
                    style = androidx.compose.ui.text.TextStyle(
                        shadow = Shadow(Color(0xFF00FFB3), Offset.Zero, 20f)
                    )
                )
            }
        }
    }
}

@Composable
private fun FloatingKey(
    digit: String,
    baseRotation: Float,
    phaseDelay: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = rememberInfiniteTransition(label = "floating-key-$digit")
    val rotationSwing = motion.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2100 + phaseDelay, delayMillis = phaseDelay),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rotation-$digit"
    )
    val verticalDrift = motion.animateFloat(
        initialValue = -7f,
        targetValue = 7f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2700 + phaseDelay, delayMillis = phaseDelay / 2),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift-$digit"
    )
    val pulse = motion.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900 + phaseDelay, delayMillis = phaseDelay),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse-$digit"
    )

    val letters = when (digit) {
        "2" -> "ABC"
        "3" -> "DEF"
        "4" -> "GHI"
        "5" -> "JKL"
        "6" -> "MNO"
        "7" -> "PQRS"
        "8" -> "TUV"
        "9" -> "WXYZ"
        "0" -> "+"
        else -> ""
    }

    Box(
        modifier = modifier
            .height(68.dp)
            .graphicsLayer {
                rotationZ = baseRotation + rotationSwing.value
                translationY = verticalDrift.value * density
                scaleX = pulse.value
                scaleY = pulse.value
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                digit,
                color = if (digit == "*" || digit == "#") Color(0xFF76E8FF) else Color.White,
                fontSize = 39.sp,
                fontWeight = FontWeight.ExtraLight,
                letterSpacing = 1.sp,
                style = androidx.compose.ui.text.TextStyle(
                    shadow = Shadow(Cyan.copy(alpha = 0.95f), Offset.Zero, 22f)
                )
            )
            if (letters.isNotEmpty()) {
                Text(letters, color = Muted, fontSize = 8.sp, letterSpacing = 2.sp)
            }
        }
    }
}

@Composable
private fun CallHistoryPanel(
    dialerRepository: DialerRepository,
    hasPermission: Boolean,
    calls: List<SonixCall>,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onDial: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text("Registro chiamate", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (!hasPermission) {
            Text("Per leggere la cronologia serve il permesso Registro chiamate.", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRequestPermission) { Text("CONSENTI REGISTRO CHIAMATE") }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${calls.size} chiamate recenti", color = Muted, fontSize = 12.sp)
                Button(onClick = onRefresh) { Text("AGGIORNA") }
            }
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(calls, key = { it.id }) { call ->
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(call.name?.takeIf { it.isNotBlank() } ?: call.number.ifBlank { "Numero sconosciuto" },
                            color = Color.White, fontWeight = FontWeight.SemiBold)
                        val callType = when (call.type) {
                            CallLog.Calls.MISSED_TYPE -> "Persa"
                            CallLog.Calls.INCOMING_TYPE -> "Ricevuta"
                            CallLog.Calls.OUTGOING_TYPE -> "Effettuata"
                            CallLog.Calls.REJECTED_TYPE -> "Rifiutata"
                            else -> "Chiamata"
                        }
                        Text(
                            "$callType • ${call.number} • ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(call.date))} • ${call.durationSeconds}s",
                            color = Muted, fontSize = 11.sp
                        )
                        dialerRepository.suspiciousLabel(call, calls)?.let { warning ->
                            Text(
                                "⚠ $warning",
                                color = Color(0xFFFFC46B),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            OutlinedButton(onClick = { onDial(call.number) }) {
                                Text("RICHIAMA", color = Cyan, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceholderPanel(title: String, message: String) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(message, color = Muted, fontSize = 13.sp)
    }
}
