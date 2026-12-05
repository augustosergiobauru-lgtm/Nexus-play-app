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
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class NexusLiveSlot(val item: NexusCatalog.Item, val url: String)

private val MultiGold = NexusTheme.Gold
private val MultiPanel = NexusTheme.Surface

/** Each tile owns its authorized playback session; only the chosen tile has audio. */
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
    BackHandler(onBack = onClose)
    BoxWithConstraints(Modifier.fillMaxSize().background(NexusTheme.Background).safeDrawingPadding().padding(horizontal = 16.dp, vertical = 6.dp)) {
        val narrow = maxWidth < 650.dp
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.ArrowBack, "Voltar à TV ao vivo", tint = MultiGold)
                }
                Text("TELA DIVIDIDA", color = MultiGold, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                Text("  •  " + slots.size + " canais", color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
                if (!narrow) Text("Toque no vídeo para escolher o som", color = Color.LightGray, fontSize = 11.sp)
            }
            if (narrow) {
                Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MultiTiles(slots, selectedSlot, audioSlot,
                        onSelect = { index -> selectedSlot = index; if (slots[index] != null) audioSlot = index },
                        onProgress = { item, progress -> history.record(item.id, item.title, progress) },
                        modifier = Modifier.fillMaxWidth().weight(0.6f))
                    MultiChannelPicker(slots, selectedSlot, channels, categories, categoryId, categoryMenu,
                        onMenu = { categoryMenu = it }, onCategory = onCategory, busy = busy, error = error,
                        more = more, onMore = onMore, onPick = { channel -> audioSlot = selectedSlot; onPick(selectedSlot, channel) },
                        modifier = Modifier.fillMaxWidth().weight(0.4f))
                }
            } else {
                Row(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MultiTiles(slots, selectedSlot, audioSlot,
                        onSelect = { index -> selectedSlot = index; if (slots[index] != null) audioSlot = index },
                        onProgress = { item, progress -> history.record(item.id, item.title, progress) },
                        modifier = Modifier.weight(0.74f).fillMaxHeight())
                    MultiChannelPicker(slots, selectedSlot, channels, categories, categoryId, categoryMenu,
                        onMenu = { categoryMenu = it }, onCategory = onCategory, busy = busy, error = error,
                        more = more, onMore = onMore, onPick = { channel -> audioSlot = selectedSlot; onPick(selectedSlot, channel) },
                        modifier = Modifier.weight(0.26f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun MultiTiles(
    slots: List<NexusLiveSlot?>, selectedSlot: Int, audioSlot: Int,
    onSelect: (Int) -> Unit, onProgress: (NexusCatalog.Item, Long) -> Unit, modifier: Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        slots.indices.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { index ->
                    val slot = slots[index]
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clickable { onSelect(index) }) {
                        val videoHeight = (maxWidth * 9f / 16f).coerceAtMost((maxHeight - 38.dp).coerceAtLeast(0.dp))
                        val videoWidth = (videoHeight * 16f / 9f).coerceAtMost(maxWidth)
                        val shape = RoundedCornerShape(12.dp)
                        Column(Modifier.align(Alignment.Center).fillMaxWidth().height(videoHeight + 38.dp)
                            .clip(shape).background(MultiPanel)
                            .border(if (selectedSlot == index) 2.dp else 1.dp,
                                if (selectedSlot == index) MultiGold else Color(0xFF393939), shape)) {
                            Box(Modifier.fillMaxWidth().height(videoHeight).background(Color.Black), contentAlignment = Alignment.Center) {
                                if (slot != null) {
                                    Box(Modifier.width(videoWidth).fillMaxHeight()) {
                                        key(slot.url) {
                                            NexusPlayer(slot.url, Modifier.fillMaxSize(), isLive = true,
                                                audioEnabled = audioSlot == index, showControls = false, pipEligible = false,
                                                onProgress = { onProgress(slot.item, it) })
                                        }
                                    }
                                } else {
                                    Text("Escolha um canal", color = Color.LightGray, fontSize = 12.sp)
                                }
                                Text("TELA " + (index + 1), Modifier.align(Alignment.TopStart)
                                    .background(Color.Black.copy(alpha = .72f), RoundedCornerShape(bottomEnd = 8.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                    color = if (selectedSlot == index) MultiGold else Color.LightGray,
                                    fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(Modifier.fillMaxWidth().height(38.dp).padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(slot?.item?.title ?: "Selecione na lista", Modifier.weight(1f), color = Color.White,
                                    fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (slot != null && audioSlot == index) {
                                    Icon(Icons.Default.VolumeUp, "Áudio desta tela", tint = MultiGold, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiChannelPicker(
    slots: List<NexusLiveSlot?>, selectedSlot: Int, channels: List<NexusCatalog.Item>,
    categories: List<NexusCatalog.Category>, categoryId: String?, categoryMenu: Boolean,
    onMenu: (Boolean) -> Unit, onCategory: (String?) -> Unit, busy: Boolean, error: String?,
    more: Boolean, onMore: () -> Unit, onPick: (NexusCatalog.Item) -> Unit, modifier: Modifier
) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(MultiPanel).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("CANAIS  /  TELA " + (selectedSlot + 1), color = MultiGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Box {
            OutlinedButton(onClick = { onMenu(true) }, modifier = Modifier.fillMaxWidth().height(38.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(categories.firstOrNull { it.id == categoryId }?.name ?: "Todas as categorias",
                    fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(expanded = categoryMenu, onDismissRequest = { onMenu(false) },
                modifier = Modifier.heightIn(max = 320.dp)) {
                DropdownMenuItem(text = { Text("Todos os canais") },
                    onClick = { onCategory(null); onMenu(false) })
                categories.forEach { category ->
                    DropdownMenuItem(text = { Text(category.name) },
                        onClick = { onCategory(category.id); onMenu(false) })
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = MultiGold)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            items(channels, key = { it.id }) { channel ->
                val chosen = slots[selectedSlot]?.item?.id == channel.id
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (chosen) NexusTheme.GoldSoft else Color.Transparent)
                    .clickable { onPick(channel) }.heightIn(min = 42.dp).padding(horizontal = 5.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF292929)),
                        contentAlignment = Alignment.Center) {
                        if (channel.logoUrl.isNullOrBlank()) Icon(Icons.Default.LiveTv, null,
                            tint = MultiGold, modifier = Modifier.size(17.dp))
                        else coil.compose.AsyncImage(model = channel.logoUrl, contentDescription = null,
                            contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(2.dp))
                    }
                    Text(channel.title, Modifier.padding(start = 8.dp), color = if (chosen) MultiGold else Color.White,
                        fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (more) item {
                TextButton(onClick = onMore) { Text("Carregar mais canais", fontSize = 11.sp) }
            }
        }
    }
}
