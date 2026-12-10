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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LiveGold = NexusTheme.Gold
private val LivePanel = NexusTheme.Surface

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
    // Preserve the playback session and AndroidView when moving between preview, fullscreen and PiP.
    val currentVideo by rememberUpdatedState(video)
    val persistentVideo = remember { movableContentOf { currentVideo() } }
    val pipOwner = context.playbackActivity() as? MainActivity
    BackHandler(enabled = multiCount == 0 && !inPip) { if (expanded) onExpand() else onBack() }
    MaterialTheme(colorScheme = darkColorScheme(primary = LiveGold, onPrimary = Color.Black, surface = LivePanel, background = Color.Black)) {
        if (inPip) {
            Box(Modifier.fillMaxSize().background(Color.Black)) { persistentVideo() }
        } else if (multiCount > 0) {
            NexusMultiScreen(userId, multiSlots, channels, categories, categoryId, onCategory, more, onMore,
                multiBusy, error, onPickMulti, onStopMulti)
        } else if (expanded) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                persistentVideo()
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
        } else Column(Modifier.fillMaxSize().background(NexusTheme.Background).safeDrawingPadding().padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                NexusBrandMark(Modifier.size(34.dp))
                Text("AO VIVO", Modifier.padding(start = 12.dp, end = 12.dp), color = LiveGold, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                Text("/  " + when (filter) {
                    "favorites" -> "Favoritos"
                    "recent" -> "Assistidos recentemente"
                    else -> categories.firstOrNull { it.id == categoryId }?.name ?: "Todos os canais"
                }, Modifier.weight(1f), color = Color.White, fontSize = 15.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.ArrowBack, "Voltar", tint = LiveGold) }
            }
            Row(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyColumn(Modifier.weight(0.20f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(LivePanel).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                        item { LiveCategory("FAVORITOS", filter == "favorites") { filter = "favorites"; onCategory(null) } }
                        item { LiveCategory("ASSISTIDOS RECENTEMENTE", filter == "recent") { filter = "recent"; onCategory(null) } }
                        item { LiveCategory("TODOS OS CANAIS", filter == "all" && categoryId == null) { filter = "all"; onCategory(null) } }
                        items(categories, key = { it.id }) { category ->
                            LiveCategory(category.name, filter == "all" && categoryId == category.id) { filter = "all"; onCategory(category.id) }
                        }
                }
                Column(Modifier.weight(0.42f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        LazyVerticalGrid(columns = GridCells.Adaptive(minSize = 92.dp), modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                Column(Modifier.weight(0.38f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(LivePanel)
                    .verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0xFFE5484D).copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 4.dp)) {
                            Text("● AGORA NA TV", color = Color(0xFFFF8A8E), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                        }
                        Spacer(Modifier.weight(1f))
                        Text(clock, color = Color.LightGray, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                        persistentVideo()
                        if (title == null) Text("Selecione um canal", color = Color.Gray, fontSize = 12.sp)
                        if (title != null) IconButton(onClick = onExpand, modifier = Modifier.align(Alignment.BottomEnd).size(36.dp).background(Color.Black.copy(alpha = .6f), RoundedCornerShape(8.dp))) {
                            Icon(Icons.Default.Fullscreen, "Tela cheia", tint = LiveGold, modifier = Modifier.size(20.dp))
                        }
                        if (busy) CircularProgressIndicator(Modifier.size(24.dp), color = LiveGold)
                    }
                    Text(if (title == null) "Nenhum canal selecionado" else cleanTitle(title), color = if (title == null) Color.LightGray else LiveGold,
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (title == null) {
                        Text("Toque em um canal na grade para assistir e ver a programação aqui.", color = Color.Gray, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF202020)).padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("NO AR", color = LiveGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(if (guideLoading) "Carregando programação…" else currentProgramme?.title ?: "Programação indisponível",
                            color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        currentProgramme?.let { programme ->
                            val format = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                            val progress = ((nowSeconds - programme.start).toFloat() / (programme.end - programme.start).coerceAtLeast(1)).coerceIn(0f, 1f)
                            Text("${format.format(java.util.Date(programme.start * 1000))}–${format.format(java.util.Date(programme.end * 1000))}",
                                color = Color.LightGray, fontSize = 10.sp)
                            NexusResumeBarFromFraction(progress, Modifier.fillMaxWidth())
                        }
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
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexusPillToggle("2 telas", multiCount == 2, Modifier.weight(1f)) { onStartMulti(2) }
                        NexusPillToggle("4 telas", multiCount == 4, Modifier.weight(1f)) { onStartMulti(4) }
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
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .then(if (selected) Modifier.background(Brush.horizontalGradient(listOf(NexusTheme.GoldLight, NexusTheme.Gold))) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 10.dp),
    ) {
        Text(label, color = if (selected) Color(0xFF171106) else Color.LightGray,
            fontSize = 12.sp, fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Barra de progresso do programa atual (fração 0..1, já calculada). */
@Composable
private fun NexusResumeBarFromFraction(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.height(4.dp).background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(99.dp))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight()
            .background(Brush.horizontalGradient(listOf(NexusTheme.GoldLight, NexusTheme.Gold)), RoundedCornerShape(99.dp)))
    }
}

/** Pílula de alternância (2/4 telas): ativa em dourado, inativa em superfície. */
@Composable
private fun NexusPillToggle(label: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(999.dp))
            .then(if (active) Modifier.background(Brush.horizontalGradient(listOf(NexusTheme.GoldLight, NexusTheme.Gold))) else Modifier.background(NexusTheme.Surface2).border(1.5.dp, NexusTheme.Gold.copy(alpha = 0.55f), RoundedCornerShape(999.dp)))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (active) Color(0xFF171106) else NexusTheme.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
}

private fun channelQuality(title: String): String? = when {
    title.contains("4K", ignoreCase = true) -> "4K"
    title.contains("FHD", ignoreCase = true) -> "FHD"
    title.contains("HD", ignoreCase = true) -> "HD"
    title.contains(" SD", ignoreCase = true) || title.endsWith("SD", ignoreCase = true) -> "SD"
    else -> null
}

@Composable
private fun LiveChannel(item: NexusCatalog.Item, selected: Boolean, favorite: Boolean, list: Boolean, onPlay: () -> Unit, onFavorite: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val modifier = Modifier.fillMaxWidth().clip(shape)
        .background(if (selected) NexusTheme.GoldSoft else LivePanel)
        .border(1.dp, if (selected) LiveGold else NexusTheme.Line, shape).clickable(onClick = onPlay)
    if (list) Row(modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        LiveLogo(item, Modifier.size(44.dp))
        Text(homeTitle(item), Modifier.weight(1f).padding(8.dp), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold)
        LiveFavorite(favorite, onFavorite)
    } else Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.55f).background(NexusTheme.Surface2)) {
            LiveLogo(item, Modifier.fillMaxSize().padding(10.dp))
            channelQuality(item.title)?.let { quality ->
                Box(Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(99.dp))
                    .background(Color.Black.copy(alpha = 0.85f)).padding(horizontal = 7.dp, vertical = 3.dp)) {
                    Text(quality, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Box(Modifier.align(Alignment.TopEnd)) { LiveFavorite(favorite, onFavorite) }
        }
        Text(homeTitle(item), Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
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
