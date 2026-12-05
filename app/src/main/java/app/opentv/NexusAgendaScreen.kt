package app.opentv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** No schedule is fabricated when the Nexus catalog has no EPG source. */
@Composable
internal fun NexusAgendaScreen(onBack: () -> Unit, onLive: () -> Unit) {
    val gold = Color(0xFFE5C465)
    MaterialTheme(colorScheme = darkColorScheme(primary = gold, onPrimary = Color.Black)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF09090B)).safeDrawingPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Voltar", tint = gold) }
                NexusBrandMark(Modifier.size(32.dp))
                Text("AGENDA", color = gold, fontWeight = FontWeight.Bold, modifier = Modifier.padding(12.dp))
                Spacer(Modifier.weight(1f))
                Text(java.text.DateFormat.getDateInstance(java.text.DateFormat.FULL).format(java.util.Date()), color = Color.LightGray)
            }
            Surface(Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp), shape = RoundedCornerShape(16.dp), color = Color(0xFF15151A)) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Filled.DateRange, null, tint = gold, modifier = Modifier.size(36.dp))
                    Text("Programação do dia", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("A programação ainda não está disponível no catálogo.", color = Color.LightGray)
                    Button(onClick = onLive, modifier = Modifier.padding(top = 12.dp)) { Text("Ver canais ao vivo") }
                }
            }
        }
    }
}
