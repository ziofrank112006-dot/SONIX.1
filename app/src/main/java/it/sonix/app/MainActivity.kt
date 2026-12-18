package it.sonix.app

import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.ITALY
            }
        }
        setContent {
            MaterialTheme {
                SonixHome(onTestVoice = {
                    tts?.speak("Ciao, sono SONIX. Sono pronta.", TextToSpeech.QUEUE_FLUSH, null, "sonix_voice_test")
                })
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
private fun SonixHome(onTestVoice: () -> Unit) {
    val selectedTab = remember { mutableStateOf("Home") }
    Surface(modifier = Modifier.fillMaxSize(), color = Night) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF071522), Night, Color(0xFF02050A))))
                .padding(horizontal = 24.dp, vertical = 28.dp),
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

            Spacer(Modifier.height(52.dp))
            Box(
                modifier = Modifier.size(218.dp).background(
                    Brush.radialGradient(listOf(Color(0xFF1A789B), Color(0xFF0B3049), Color(0xFF07111D))),
                    CircleShape
                ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.size(142.dp).background(
                        Brush.radialGradient(listOf(Color(0xFFB7F4FF), Color(0xFF35CFFF), Color(0xFF12618B))),
                        CircleShape
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Text("S", color = Color(0xFF03101A), fontSize = 66.sp, fontWeight = FontWeight.Black)
                }
            }

            Spacer(Modifier.height(28.dp))
            Text("Sono pronta", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text("Assistente locale • nessuna connessione richiesta", color = Muted, fontSize = 12.sp)

            Spacer(Modifier.height(28.dp))
            Button(
                onClick = onTestVoice,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D789A)),
                shape = RoundedCornerShape(18.dp)
            ) { Text("PROVA VOCE", color = Color.White, fontWeight = FontWeight.Bold) }

            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Home", "Telefono", "Contatti", "Registro").forEach { tab ->
                    Button(
                        onClick = { selectedTab.value = tab },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedTab.value == tab) Color(0xFF12516B) else Color(0xFF101D29)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(tab, fontSize = 10.sp, color = Color.White) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (selectedTab.value == "Home") "Nucleo SONIX" else "${selectedTab.value} • modulo in preparazione",
                color = Muted,
                fontSize = 11.sp
            )
        }
    }
}
