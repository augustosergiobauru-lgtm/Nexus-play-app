package app.opentv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal data class NexusLiveSlot(val item: NexusCatalog.Item, val url: String)

/** Each tile owns its own authorized playback session; only the chosen tile has audio. */
@Composable
internal fun NexusMultiScreen(
    userId: String, slots: List<NexusLiveSlot?>, channels: List<NexusCatalog.Item>,
    categories: List<NexusCatalog.Category>, categoryId: String?,
    onCategory: (String?) -> Unit, more: Boolean, onMore: () -> Unit,
    busy: Boolean, error: String?, onPick: (Int, NexusCatalog.Item) -> Unit, onClose: () -> Unit
) {
    val context = LocalContext.current
    val history = remember(userId) { NexusWatchHistory(context, userId) }
    var selectedSlot by remember(slots.size) { mutableIntStateOf(0) }
    var audioSlot by remember(slots.size) { mutableIntStateOf(0) }
    var categoryMenu by remember { mutableStateOf(false) }
    val gold = Color(0xFFE5C465)
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, "Voltar à TV ao vivo", tint = gold) }
            Text("Tela dividida • ${slots.size} canais", color = gold, modifier = Modifier.weight(1f))
            Text("Toque em uma tela para escolher o som", color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(0.73f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in slots.indices.chunked(2)) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { index ->
                            val slot = slots[index]
                            Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF121212), RoundedCornerShape(8.dp))
                                .border(if (selectedSlot == index) 2.dp else 1.dp, if (selectedSlot == index) gold else Color.DarkGray, RoundedCornerShape(8.dp))
                                .clickable { selectedSlot = index; if (slot != null) audioSlot = index }) {
                                if (slot != null) {
                                    key(slot.url) {
                                        NexusPlayer(slot.url, Modifier.fillMaxSize(), isLive = true, audioEnabled = audioSlot == index,
                                            showControls = false, pipEligible = false,
                                            onProgress = { history.record(slot.item.id, slot.item.title, it) })
                                    }
                                    Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color.Black.copy(alpha = .75f)).padding(5.dp)) {
                                        Text(slot.item.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        if (audioSlot == index) Icon(Icons.Default.VolumeUp, "Som desta tela", tint = gold)
                                    }
                                } else Text("Tela ${index + 1} • Escolha um canal", color = Color.LightGray, modifier = Modifier.align(Alignment.Center))
                            }
                        }
                    }
                }
            }
            Column(Modifier.weight(0.27f).fillMaxHeight().background(Color(0xFF141414), RoundedCornerShape(8.dp)).padding(8.dp)) {
                Text("Canal para tela ${selectedSlot + 1}", color = gold)
                Box {
                    TextButton(onClick = { categoryMenu = true }) { Text(categories.firstOrNull { it.id == categoryId }?.name ?: "Todas as categorias", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                        DropdownMenuItem(text = { Text("Todos os canais") }, onClick = { onCategory(null); categoryMenu = false })
                        categories.forEach { category ->
                            DropdownMenuItem(text = { Text(category.name) }, onClick = { onCategory(category.id); categoryMenu = false })
                        }
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall) }
                LazyColumn(Modifier.weight(1f)) {
                    items(channels, key = { it.id }) { channel ->
                        Text(channel.title, Modifier.fillMaxWidth().clickable { audioSlot = selectedSlot; onPick(selectedSlot, channel) }.padding(10.dp),
                            color = if (slots[selectedSlot]?.item?.id == channel.id) gold else Color.White,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (more) item { TextButton(onClick = onMore) { Text("Carregar mais canais") } }
                }
            }
        }
    }
}
