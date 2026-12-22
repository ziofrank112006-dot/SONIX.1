package it.sonix.app

import android.Manifest
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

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
    onTestVoice: () -> Unit
) {
    val selectedTab = remember { mutableStateOf("Home") }
    val hasContactsPermission = remember {
        mutableStateOf(contactsRepository.hasContactsPermission())
    }
    val contacts = remember { mutableStateOf(contactsRepository.loadContacts()) }
    val searchText = remember { mutableStateOf("") }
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

            Spacer(Modifier.height(22.dp))
            when (selectedTab.value) {
                "Home" -> HomePanel(onTestVoice)
                "Contatti" -> ContactsPanel(
                    hasPermission = hasContactsPermission.value,
                    contacts = contacts.value,
                    query = searchText.value,
                    onQueryChange = { searchText.value = it },
                    onRequestPermission = {
                        permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                    onRefresh = { contacts.value = contactsRepository.loadContacts() },
                    repository = contactsRepository
                )
                "Telefono" -> PlaceholderPanel("Tastierino telefonico", "Il tastierino e le chiamate reali sono ancora da collegare.")
                else -> PlaceholderPanel("Registro chiamate", "La cronologia reale delle chiamate è ancora da collegare.")
            }
        }
    }
}

@Composable
private fun HomePanel(onTestVoice: () -> Unit) {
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
    repository: ContactsRepository
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text("Rubrica", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (!hasPermission) {
            Text("Per mostrare i contatti sul telefono, SONIX ha bisogno del permesso Rubrica.", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRequestPermission) { Text("CONSENTI ACCESSO ALLA RUBRICA") }
        } else {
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
                Text("${repository.search(query, contacts).size} contatti trovati", color = Muted, fontSize = 12.sp)
                Button(onClick = onRefresh) { Text("AGGIORNA") }
            }
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(repository.search(query, contacts), key = { "${it.id}:${it.phoneNumber}" }) { contact ->
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                        Text(contact.displayName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(contact.phoneNumber, color = Cyan, fontSize = 13.sp)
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
