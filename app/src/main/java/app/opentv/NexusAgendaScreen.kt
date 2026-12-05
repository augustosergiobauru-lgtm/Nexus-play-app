package app.opentv

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

private val AgendaGold = Color(0xFFD4B76A)
private val AgendaPanel = Color(0xFF171717)

/** A day's guide per channel, using the same authorized EPG endpoint as the live player. */
@Composable
internal fun NexusAgendaScreen(
    session: NexusAuth.Session,
    catalog: NexusCatalog,
    guide: NexusLiveGuide,
    categories: List<NexusCatalog.Category>,
    favoriteChannels: Set<String>,
    allowed: (NexusCatalog.Item) -> Boolean,
    onPlay: (NexusCatalog.Item) -> Unit,
    onOpenChannel: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    var saved by remember(session.userId) { mutableStateOf(NexusAgendaReminders.forUser(context, session.userId)) }
    var permissionMessage by remember { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionMessage = !granted
    }
    LaunchedEffect(session.userId) {
        NexusAgendaReminders.activate(context, session.userId)
        while (true) {
            now = System.currentTimeMillis() / 1000
            saved = NexusAgendaReminders.forUser(context, session.userId)
            kotlinx.coroutines.delay(30_000)
        }
    }
    val localDay = LocalDate.now(ZoneId.systemDefault())
    val dayStart = localDay.atStartOfDay(ZoneId.systemDefault()).toEpochSecond()
    val dayEnd = localDay.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toEpochSecond()

    var query by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var categoryId by remember { mutableStateOf<String?>(null) }
    var categoryMenu by remember { mutableStateOf(false) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(0) }
    var channels by remember(session.userId) { mutableStateOf(emptyList<NexusCatalog.Item>()) }
    var selectedChannel by remember(session.userId) { mutableStateOf<NexusCatalog.Item?>(null) }
    var loading by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(true) }
    var channelError by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        kotlinx.coroutines.delay(250)
        search = query
    }
    LaunchedEffect(session.userId, search, categoryId, favoritesOnly) {
        page = 0
        channels = emptyList()
        selectedChannel = null
        more = true
    }
    DisposableEffect(session, search, categoryId, favoritesOnly, page, favoriteChannels) {
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        val ids = if (favoritesOnly) favoriteChannels.toList().sorted().drop(page * 100).take(100) else null
        var call: okhttp3.Call? = null
        channelError = false
        loading = ids == null || ids.isNotEmpty()
        if (loading) {
            call = catalog.page(session, offset = if (ids == null) page * 100 else 0,
                contentType = "live", categoryId = categoryId, query = search, pageSize = 100,
                sortOrder = "default", ids = ids) { result ->
                handler.post {
                    if (alive.get()) {
                        loading = false
                        result.fold(onSuccess = { rows ->
                            val visible = rows.filter(allowed)
                            channels = if (page == 0) visible else (channels + visible).distinctBy { it.id }
                            if (selectedChannel == null) selectedChannel = channels.firstOrNull()
                            more = if (ids == null) rows.size == 100 else favoriteChannels.size > (page + 1) * 100
                        }, onFailure = { channelError = true; more = false })
                    }
                }
            }
        } else more = false
        onDispose { alive.set(false); call?.cancel() }
    }

    var programmes by remember { mutableStateOf(emptyList<NexusLiveGuide.Programme>()) }
    var guideLoading by remember { mutableStateOf(false) }
    var guideError by remember { mutableStateOf(false) }
    var guideRefresh by remember { mutableIntStateOf(0) }
    DisposableEffect(session, selectedChannel?.id, dayStart, guideRefresh) {
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        programmes = emptyList()
        guideError = false
        guideLoading = selectedChannel != null
        val call = selectedChannel?.let { channel ->
            guide.guide(session, channel.id, NexusInstallation.identifier(context)) { result ->
                handler.post {
                    if (alive.get()) {
                        guideLoading = false
                        result.fold(onSuccess = { entries ->
                            programmes = entries.filter { it.end > dayStart && it.start < dayEnd }
                                .distinctBy { it.start to it.title }.sortedBy { it.start }
                        }, onFailure = { guideError = true })
                    }
                }
            }
        }
        onDispose { alive.set(false); call?.cancel() }
    }
    BackHandler(onBack = onBack)

    MaterialTheme(colorScheme = darkColorScheme(primary = AgendaGold, onPrimary = Color.Black, background = Color(0xFF080808), surface = AgendaPanel)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF080808)).safeDrawingPadding().padding(12.dp)) {
            Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                NexusBrandMark(Modifier.size(32.dp))
                Text("AGENDA", Modifier.padding(start = 12.dp).weight(1f), color = AgendaGold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(SimpleDateFormat("EEEE, dd/MM", Locale.getDefault()).format(Date(dayStart * 1000)), color = Color.LightGray, fontSize = 12.sp)
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar", tint = AgendaGold) }
            }
            Row(Modifier.fillMaxSize().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(0.30f).fillMaxHeight().background(AgendaPanel, RoundedCornerShape(12.dp)).padding(10.dp)) {
                    NexusSearchField(query, { query = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(selected = !favoritesOnly, onClick = { favoritesOnly = false }, label = { Text("Canais", fontSize = 11.sp) })
                        FilterChip(selected = favoritesOnly, onClick = { favoritesOnly = true }, label = { Text("Favoritos", fontSize = 11.sp) })
                    }
                    Box {
                        OutlinedButton(onClick = { categoryMenu = true }, modifier = Modifier.fillMaxWidth().height(38.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text(categories.firstOrNull { it.id == categoryId }?.name ?: "Todas as categorias", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }, modifier = Modifier.heightIn(max = 360.dp)) {
                            DropdownMenuItem(text = { Text("Todas as categorias") }, onClick = { categoryId = null; categoryMenu = false })
                            categories.forEach { category ->
                                DropdownMenuItem(text = { Text(category.name) }, onClick = { categoryId = category.id; categoryMenu = false })
                            }
                        }
                    }
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = AgendaGold)
                    if (channelError) Text("Não foi possível carregar os canais.", color = MaterialTheme.colorScheme.error)
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(channels, key = { it.id }) { item ->
                            Row(Modifier.fillMaxWidth().background(if (selectedChannel?.id == item.id) Color(0xFF29251C) else Color(0xFF141414), RoundedCornerShape(8.dp))
                                .clickable { selectedChannel = item }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                NexusCatalogArtwork(item, Modifier.size(32.dp), contain = true)
                                Text(item.title, Modifier.padding(start = 8.dp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                            }
                        }
                        if (more && !loading) item {
                            TextButton(onClick = { page++ }) { Text("Carregar mais canais", color = AgendaGold) }
                        }
                    }
                    if (channels.isEmpty() && !loading && !channelError) Text("Nenhum canal encontrado.", color = Color.LightGray, fontSize = 12.sp)
                }
                Column(Modifier.weight(0.70f).fillMaxHeight().background(AgendaPanel, RoundedCornerShape(12.dp)).padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.NotificationsActive, null, tint = AgendaGold, modifier = Modifier.size(18.dp))
                        Text("  Meus programas", Modifier.weight(1f), color = AgendaGold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Aviso 5 min antes", color = Color.LightGray, fontSize = 10.sp)
                    }
                    val upcoming = saved.filter { it.end > now && !NexusContentPolicy.isAdult(it.channelName, it.title) }
                    if (upcoming.isEmpty()) Text("Favoritos aparecerão aqui.", color = Color.Gray, fontSize = 11.sp)
                    else Column(Modifier.heightIn(max = 92.dp).verticalScroll(rememberScrollState())) { upcoming.forEach { reminder ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("${agendaTime(reminder.start)}  ${reminder.title} • ${reminder.channelName}", Modifier.weight(1f),
                                color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { onOpenChannel(reminder.channelId) }) { Text("Assistir", fontSize = 11.sp) }
                            IconButton(onClick = {
                                NexusAgendaReminders.toggle(context, reminder)
                                saved = NexusAgendaReminders.forUser(context, session.userId)
                            }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.Star, "Remover favorito", tint = AgendaGold, modifier = Modifier.size(18.dp)) }
                        }
                    } }
                    HorizontalDivider(color = Color(0xFF292929))
                    val channel = selectedChannel
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(channel?.title ?: "Escolha um canal", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Programação de hoje", color = AgendaGold, fontSize = 11.sp)
                        }
                        if (channel != null) {
                            IconButton(onClick = { guideRefresh++ }) { Icon(Icons.Default.Refresh, "Atualizar programação", tint = AgendaGold) }
                            TextButton(onClick = { onPlay(channel) }) { Icon(Icons.Default.LiveTv, null); Text("Assistir", fontSize = 11.sp) }
                        }
                    }
                    if (guideLoading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = AgendaGold)
                    if (guideError) Text("Não foi possível consultar a programação. Toque em atualizar.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    if (channel != null && !guideLoading && !guideError && programmes.isEmpty()) {
                        Text("Este canal ainda não fornece horários de programação (EPG).", color = Color.LightGray, fontSize = 12.sp)
                    }
                    val restricted = channel != null && NexusContentPolicy.isAdult(channel.title,
                        categories.firstOrNull { it.id == channel.categoryId }?.name.orEmpty())
                    if (restricted) Text("Avisos indisponíveis para conteúdo restrito.", color = Color.LightGray, fontSize = 11.sp)
                    if (permissionMessage) Text("Notificações desativadas. O aviso ainda aparece quando o app está aberto.", color = Color.LightGray, fontSize = 11.sp)
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(programmes, key = { "${it.start}:${it.title}" }) { programme ->
                            val reminder = channel?.let {
                                NexusAgendaReminder(session.userId, it.id, it.title, programme.title, programme.start, programme.end)
                            }
                            val isSaved = reminder != null && saved.any { it.key == reminder.key }
                            Row(Modifier.fillMaxWidth().background(if (programme.start <= now && programme.end > now) Color(0xFF29251C) else Color(0xFF141414), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${agendaTime(programme.start)}\n${agendaTime(programme.end)}", color = AgendaGold, fontSize = 11.sp, lineHeight = 15.sp)
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(programme.title, color = Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (programme.start <= now && programme.end > now) Text("● NO AR", color = AgendaGold, fontSize = 10.sp)
                                }
                                IconButton(onClick = {
                                    if (reminder != null) {
                                        val added = NexusAgendaReminders.toggle(context, reminder)
                                        saved = NexusAgendaReminders.forUser(context, session.userId)
                                        if (added && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                }, enabled = reminder != null && !restricted && (programme.start > now || isSaved)) {
                                    Icon(if (isSaved) Icons.Default.Star else Icons.Default.StarBorder,
                                        if (isSaved) "Remover dos favoritos" else "Favoritar e avisar", tint = if (isSaved) AgendaGold else Color.LightGray)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun agendaTime(seconds: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(seconds * 1000))
