package it.sonix.app

import android.Manifest
import android.os.Bundle
import android.content.pm.PackageManager
import android.app.role.RoleManager
import android.content.Intent
import android.telecom.TelecomManager
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import java.text.DateFormat
import java.util.Date

private val Night = Color(0xFF050A12)
private val Cyan = Color(0xFF42D9FF)
private val Muted = Color(0xFF91A9B8)

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) tts?.language = Locale.ITALY
        }
        setContent {
            MaterialTheme {
                SonixHome(
                    contactsRepository = ContactsRepository(this),
                    dialerRepository = DialerRepository(this),
                    favoritesRepository = FavoritesRepository(this),
                    onRequestDialerRole = { requestDefaultDialerRole() },
                    onTestVoice = {
                        tts?.speak(
                            "Ciao, sono SONIX. Sono pronta.",
                            TextToSpeech.QUEUE_FLUSH,
                            null,
                            "sonix_voice_test"
                        )
                    }
                )
            }
        }
    }

    private fun requestDefaultDialerRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager.isRoleAvailable(RoleManager.ROLE_DIALER) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
            ) {
                startActivityForResult(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER), 740)
            }
        } else {
            val intent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
            }
            startActivityForResult(intent, 740)
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}

@Composable
private fun SonixHome(
    contactsRepository: ContactsRepository,
    dialerRepository: DialerRepository,
    favoritesRepository: FavoritesRepository,
    onRequestDialerRole: () -> Unit,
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
                "Home" -> HomePanel(onTestVoice, onRequestDialerRole)
                "Telefono" -> DialerPanel(onDial = { dialerRepository.openDialer(it) })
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
private fun HomePanel(onTestVoice: () -> Unit, onRequestDialerRole: () -> Unit) {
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
                Text("S", color = Color(0xFF03101A), fontSize = 60.sp, fontWeight = FontWeight.Black)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("Sono pronta", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text("Assistente locale • nessuna connessione richiesta", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onTestVoice,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D789A)),
            shape = RoundedCornerShape(18.dp)
        ) { Text("PROVA VOCE", color = Color.White, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onRequestDialerRole) {
            Text("IMPOSTA SONIX COME APP TELEFONO", color = Cyan, fontSize = 11.sp)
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


@Composable
private fun DialerPanel(onDial: (String) -> Unit) {
    val number = remember { mutableStateOf("") }
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#")
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Tastierino", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = number.value,
            onValueChange = { value -> number.value = value.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }.take(30) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Numero da chiamare") }
        )
        Spacer(Modifier.height(12.dp))
        for (row in keys.chunked(3)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                row.forEach { key ->
                    OutlinedButton(
                        onClick = { number.value += key },
                        modifier = Modifier.weight(1f).height(54.dp)
                    ) { Text(key, color = Color.White, fontSize = 21.sp) }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(onClick = { number.value = number.value.dropLast(1) }, modifier = Modifier.weight(1f)) {
                Text("⌫", color = Cyan, fontSize = 18.sp)
            }
            Button(
                onClick = { onDial(number.value) },
                enabled = number.value.isNotBlank(),
                modifier = Modifier.weight(2f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087D56))
            ) { Text("APRI CHIAMATA", color = Color.White) }
        }
        Text(
            "La chiamata viene passata al servizio telefonico Android per la conferma.",
            color = Muted,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
private fun CallHistoryPanel(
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
                        Text(
                            "${call.number} • ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(call.date))} • ${call.durationSeconds}s",
                            color = Muted, fontSize = 11.sp
                        )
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
