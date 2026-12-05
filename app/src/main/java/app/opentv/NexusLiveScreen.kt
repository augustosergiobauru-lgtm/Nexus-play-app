package app.opentv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LiveGold = Color(0xFFD4B76A)
private val LivePanel = Color(0xFF141414)

/** Three fixed panes, with scrolling confined to categories and channel results. */
@Composable
internal fun NexusLiveScreen(
    categories: List<NexusCatalog.Category>, categoryId: String?,
    onCategory: (String?) -> Unit, query: String, onQuery: (String) -> Unit,
    channels: List<NexusCatalog.Item>, favorites: Set<String>, onFavorite: (NexusCatalog.Item) -> Unit,
    userId: String, session: NexusAuth.Session, catalog: NexusCatalog, adultUnlocked: Boolean, selectedId: String?, title: String?, busy: Boolean,
    error: String?, loading: Boolean, more: Boolean, onMore: () -> Unit,
    onPlay: (NexusCatalog.Item) -> Unit, onBack: () -> Unit,
    sortOrder: String, onSort: (String) -> Unit, onParental: () -> Unit,
    expanded: Boolean, onExpand: () -> Unit, video: @Composable () -> Unit,
    programmes: List<NexusLiveGuide.Programme>, guideLoading: Boolean,
    onReplay: (NexusLiveGuide.Programme) -> Unit,
    multiCount: Int, multiSlots: List<NexusLiveSlot?>, multiBusy: Boolean,
    onStartMulti: (Int) -> Unit, onStopMulti: () -> Unit,
    onPickMulti: (Int, NexusCatalog.Item) -> Unit, inPip: Boolean = false
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val history = remember(userId) { NexusWatchHistory(context, userId) }
    var recentIds by remember(userId) { mutableStateOf(emptyList<String>()) }
    var recentChannels by remember(userId) { mutableStateOf(emptyList<NexusCatalog.Item>()) }
    var recentLoading by remember(userId) { mutableStateOf(false) }
    var recentError by remember(userId) { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("all") }
    var grid by remember { mutableStateOf(true) }
    var sortMenu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var replayMenu by remember { mutableStateOf(false) }
    var clock by remember { mutableStateOf("") }
    LaunchedEffect(userId, selectedId) {
        while (true) {
            recentIds = history.recent().map { it.id }
            clock = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
            kotlinx.coroutines.delay(1000)
        }
    }
    DisposableEffect(session, recentIds, filter) {
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var call: okhttp3.Call? = null
        recentError = null
        recentLoading = false
        if (filter == "recent") {
            recentChannels = emptyList()
            if (recentIds.isNotEmpty()) {
                recentLoading = true
                // Fetch history by identity, independent of the current catalog page or category.
                call = catalog.page(session, contentType = "live", ids = recentIds, pageSize = 100) { result ->
                    handler.post {
                        if (alive.get()) {
                            recentLoading = false
                            result.fold(onSuccess = { recentChannels = it },
                                onFailure = { recentError = "Não foi possível carregar os assistidos recentemente." })
                        }
                    }
                }
            }
        }
        onDispose { alive.set(false); call?.cancel() }
    }
    val nowSeconds = System.currentTimeMillis() / 1000
    val currentProgramme = programmes.firstOrNull { it.start <= nowSeconds && it.end > nowSeconds }
    val pastProgrammes = programmes.filter { it.archive && it.end <= nowSeconds && it.start >= nowSeconds - 7 * 86400 }
    val pipOwner = context.playbackActivity() as? MainActivity
    BackHandler(enabled = multiCount == 0 && !inPip) { if (expanded) onExpand() else onBack() }
    MaterialTheme(colorScheme = darkColorScheme(primary = LiveGold, onPrimary = Color.Black, surface = LivePanel, background = Color.Black)) {
        if (inPip) {
            Box(Modifier.fillMaxSize().background(Color.Black)) { video() }
        } else if (multiCount > 0) {
            NexusMultiScreen(userId, multiSlots, channels, categories, categoryId, onCategory, more, onMore,
                multiBusy, error, onPickMulti, onStopMulti)
        } else if (expanded) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                video()
                IconButton(onClick = onExpand, modifier = Modifier.align(Alignment.TopStart)) {
                    Icon(Icons.Default.ArrowBack, "Voltar ao mini player", tint = LiveGold)
                }
                Row(Modifier.align(Alignment.TopEnd)) {
                    if (pipOwner?.pipSupported() == true) IconButton(onClick = pipOwner::enterPipNow) {
                        Icon(Icons.Default.PictureInPictureAlt, "Janela flutuante", tint = LiveGold)
                    }
                    IconButton(onClick = onExpand) {
                        Icon(Icons.Default.FullscreenExit, "Sair da tela cheia", tint = LiveGold)
                    }
                }
            }
        } else Column(Modifier.fillMaxSize().background(Color(0xFF090909)).safeDrawingPadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                NexusBrandMark(Modifier.size(30.dp))
                Text("AO VIVO", Modifier.padding(start = 10.dp, end = 12.dp), color = LiveGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("/  " + when (filter) {
                    "favorites" -> "Favoritos"
                    "recent" -> "Assistidos recentemente"
                    else -> categories.firstOrNull { it.id == categoryId }?.name?.replace(Regex("(?i)^canais\\s*[^\\p{L}\\p{N}]*"), "") ?: "Todos os canais"
                }, Modifier.weight(1f), color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.ArrowBack, "Voltar", tint = LiveGold) }
            }
            Row(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyColumn(Modifier.weight(0.20f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(LivePanel).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    NexusSearchField(query, onQuery)
                    Box {
                        OutlinedButton(onClick = { sortMenu = true }, modifier = Modifier.fillMaxWidth().height(38.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(Icons.Default.Sort, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(when (sortOrder) { "az" -> "A–Z"; "za" -> "Z–A"; else -> "Ordem da lista" }, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            listOf("default" to "Padrão da lista", "az" to "A–Z", "za" to "Z–A").forEach { (value, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = { onSort(value); sortMenu = false })
                            }
                        }
                    }
                    TextButton(onClick = onParental, contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.height(36.dp)) {
                        Icon(Icons.Default.Lock, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Controle parental", fontSize = 11.sp, maxLines = 1)
                    }
                    }
                    }
                        item { LiveCategory("Favoritos", filter == "favorites") { filter = "favorites"; onCategory(null) } }
                        item { LiveCategory("Recentes", filter == "recent") { filter = "recent"; onCategory(null) } }
                        item { LiveCategory("Todos os canais", filter == "all" && categoryId == null) { filter = "all"; onCategory(null) } }
                        items(categories, key = { it.id }) { category ->
                            LiveCategory(category.name.replace(Regex("(?i)^canais\\s*[^\\p{L}\\p{N}]*"), ""), filter == "all" && categoryId == category.id) { filter = "all"; onCategory(category.id) }
                        }
                }
                Column(Modifier.weight(0.45f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconToggleButton(checked = grid, onCheckedChange = { grid = true }, modifier = Modifier.size(38.dp).background(if (grid) Color(0xFF3B3019) else LivePanel, RoundedCornerShape(8.dp))) {
                            Icon(Icons.Default.GridView, "Exibir em grade", tint = if (grid) LiveGold else Color.LightGray, modifier = Modifier.size(20.dp))
                        }
                        IconToggleButton(checked = !grid, onCheckedChange = { grid = false }, modifier = Modifier.size(38.dp).background(if (!grid) Color(0xFF3B3019) else LivePanel, RoundedCornerShape(8.dp))) {
                            Icon(Icons.Default.ViewList, "Exibir em lista", tint = if (!grid) LiveGold else Color.LightGray, modifier = Modifier.size(20.dp))
                        }
                        TextButton(onClick = { editing = !editing }, modifier = Modifier.background(LivePanel, RoundedCornerShape(8.dp)).height(38.dp), contentPadding = PaddingValues(horizontal = 10.dp)) {
                            Text(if (editing) "Concluir" else "Editar favoritos", color = if (editing) LiveGold else Color.White, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                    val source = if (filter == "recent") recentChannels.filter { item ->
                        (adultUnlocked || !item.adult) && item.title.contains(query.trim(), ignoreCase = true)
                    } else channels
                    val visible = source.filter { when (filter) { "favorites" -> it.id in favorites; "recent" -> it.id in recentIds; else -> true } }
                        .let { list -> if (filter == "recent") list.sortedBy { recentIds.indexOf(it.id) } else list }
                    val resultsLoading = if (filter == "recent") recentLoading else loading
                    if (resultsLoading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = LiveGold)
                    if (grid) {
                        LazyVerticalGrid(columns = GridCells.Adaptive(minSize = 76.dp), modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(visible, key = { it.id }) { channel ->
                                LiveChannel(channel, channel.id == selectedId, channel.id in favorites, false,
                                    { if (editing) onFavorite(channel) else onPlay(channel) }, { onFavorite(channel) })
                            }
                            item { if (filter != "recent" && more && !loading) TextButton(onClick = onMore) { Text("Mais", fontSize = 11.sp) } }
                        }
                    } else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(visible, key = { it.id }) { channel ->
                            LiveChannel(channel, channel.id == selectedId, channel.id in favorites, true,
                                { if (editing) onFavorite(channel) else onPlay(channel) }, { onFavorite(channel) })
                        }
                        item { if (filter != "recent" && more && !loading) TextButton(onClick = onMore) { Text("Carregar mais") } }
                    }
                    if (filter == "recent" && recentError != null) Text(recentError!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    if (visible.isEmpty() && !resultsLoading && recentError == null) Text("Nenhum canal encontrado.", color = Color.LightGray, fontSize = 12.sp)
                }
                Column(Modifier.weight(0.35f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(LivePanel)
                    .verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("AGORA NA TV", color = LiveGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(clock, color = Color.LightGray, fontSize = 12.sp)
                    }
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                        video()
                        if (title == null) Text("Selecione um canal", color = Color.Gray, fontSize = 12.sp)
                        if (title != null) IconButton(onClick = onExpand, modifier = Modifier.align(Alignment.BottomEnd).size(36.dp).background(Color.Black.copy(alpha = .6f), RoundedCornerShape(8.dp))) {
                            Icon(Icons.Default.Fullscreen, "Tela cheia", tint = LiveGold, modifier = Modifier.size(20.dp))
                        }
                        if (busy) CircularProgressIndicator(Modifier.size(24.dp), color = LiveGold)
                    }
                    Text(title ?: "Nenhum canal selecionado", color = if (title == null) Color.LightGray else LiveGold,
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF202020)).padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("● NO AR", color = LiveGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(if (guideLoading) "Carregando programação…" else currentProgramme?.title ?: "Programação indisponível",
                            color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        currentProgramme?.let { programme ->
                            val format = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                            val progress = ((nowSeconds - programme.start).toFloat() / (programme.end - programme.start).coerceAtLeast(1)).coerceIn(0f, 1f)
                            Text("${format.format(java.util.Date(programme.start * 1000))}–${format.format(java.util.Date(programme.end * 1000))}",
                                color = Color.LightGray, fontSize = 10.sp)
                            Box(Modifier.fillMaxWidth().height(3.dp).background(Color.DarkGray, RoundedCornerShape(3.dp))) {
                                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(LiveGold, RoundedCornerShape(3.dp)))
                            }
                        }
                    }
                    programmes.filter { it.start > nowSeconds }.minByOrNull { it.start }?.let { next ->
                        Text("A SEGUIR", color = Color.LightGray, fontSize = 10.sp)
                        Text(next.title, color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { replayMenu = true }, enabled = pastProgrammes.isNotEmpty(), modifier = Modifier.height(36.dp)) {
                            Icon(Icons.Default.Replay, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Replay", fontSize = 11.sp)
                        }
                        if (title != null && pipOwner?.pipSupported() == true) IconButton(onClick = pipOwner::enterPipNow, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.PictureInPictureAlt, "Janela flutuante", tint = LiveGold, modifier = Modifier.size(20.dp))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onStartMulti(2) }, modifier = Modifier.weight(1f).height(36.dp), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("2 telas", fontSize = 11.sp) }
                        OutlinedButton(onClick = { onStartMulti(4) }, modifier = Modifier.weight(1f).height(36.dp), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("4 telas", fontSize = 11.sp) }
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                }
            }
        }
        if (replayMenu) AlertDialog(onDismissRequest = { replayMenu = false },
            title = { Text("Replay • Últimos 7 dias") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(pastProgrammes.reversed()) { programme ->
                        val date = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault()).format(java.util.Date(programme.start * 1000))
                        TextButton(onClick = { replayMenu = false; onReplay(programme) }, modifier = Modifier.fillMaxWidth()) {
                            Text("$date  ${programme.title}", maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { replayMenu = false }) { Text("Fechar") } })
    }
}

@Composable
private fun LiveCategory(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(label, Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (selected) Color(0xFF332A16) else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp), color = if (selected) LiveGold else Color.LightGray,
        fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun LiveChannel(item: NexusCatalog.Item, selected: Boolean, favorite: Boolean, list: Boolean, onPlay: () -> Unit, onFavorite: () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    val modifier = Modifier.fillMaxWidth().clip(shape).background(if (selected) Color(0xFF332A16) else LivePanel)
        .border(1.dp, if (selected) LiveGold else Color(0xFF222222), shape).clickable(onClick = onPlay)
    if (list) Row(modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        LiveLogo(item, Modifier.size(44.dp))
        Text(item.title, Modifier.weight(1f).padding(8.dp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
        LiveFavorite(favorite, onFavorite)
    } else Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.85f).background(Color(0xFF191919))) {
            LiveLogo(item, Modifier.fillMaxSize().padding(8.dp))
            Box(Modifier.align(Alignment.TopEnd)) { LiveFavorite(favorite, onFavorite) }
        }
        Text(item.title, Modifier.fillMaxWidth().height(28.dp).padding(4.dp), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 10.sp)
    }
}

@Composable
private fun LiveFavorite(favorite: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
        Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, if (favorite) "Remover favorito" else "Favoritar", tint = if (favorite) LiveGold else Color.LightGray, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun LiveLogo(item: NexusCatalog.Item, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        if (item.logoUrl.isNullOrBlank()) Icon(Icons.Default.LiveTv, null, tint = LiveGold)
        else coil.compose.AsyncImage(model = item.logoUrl, contentDescription = item.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    }
}
