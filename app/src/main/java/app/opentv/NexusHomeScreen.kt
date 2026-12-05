package app.opentv

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** V1 catalog and playback; each item is authorized by the server before it opens. */
@Composable
fun NexusHomeScreen(
    session: NexusAuth.Session,
    onExit: () -> Unit,
    catalog: NexusCatalog = remember { NexusSupabase.catalog() }
) {
    val gold = NexusTheme.Gold
    val tabs = listOf("Início", "Ao Vivo", "Filmes", "Séries", "Agenda", "Mais")
    var selected by remember { mutableStateOf(0) }
    val handler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    var items by remember(session) { mutableStateOf(emptyList<NexusCatalog.Item>()) }
    var homeItems by remember(session.userId) { mutableStateOf(emptyList<NexusCatalog.Item>()) }
    var homeFailed by remember { mutableStateOf(false) }
    var homeLoading by remember { mutableStateOf(true) }
    var homeRetry by remember { mutableStateOf(0) }
    DisposableEffect(session, homeRetry) {
        homeFailed = false
        homeLoading = true
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        var pending = 2
        listOf("movie", "series").forEach { type ->
            catalog.page(session, contentType = type, recentlyAdded = true, pageSize = 48, seriesShows = type == "series") { result ->
                handler.post {
                    if (alive.get()) {
                        result.onSuccess { page -> homeItems = homeItems.filterNot { it.type == type } + page }
                            .onFailure { homeFailed = true }
                        pending--
                        homeLoading = pending > 0
                    }
                }
            }
        }
        onDispose { alive.set(false) }
    }
    var liveCategories by remember { mutableStateOf(emptyList<NexusCatalog.Category>()) }
    var movieCategories by remember { mutableStateOf(emptyList<NexusCatalog.Category>()) }
    var movieCategory by remember { mutableStateOf<String?>(null) }
    var movieSort by remember { mutableStateOf("recent") }
    var movieFavorites by remember { mutableStateOf(false) }
    DisposableEffect(session, selected) {
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        movieCategory = null
        movieCategories = emptyList()
        if (selected in 2..3) catalog.categories(session, if (selected == 3) "series" else "movie") { result ->
            handler.post { if (alive.get()) result.onSuccess { movieCategories = it } }
        }
        onDispose { alive.set(false) }
    }
    var liveSort by remember { mutableStateOf("default") }
    var liveCategoryId by remember { mutableStateOf<String?>(null) }
    var categoryMenu by remember { mutableStateOf(false) }
    var categoryError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(session) {
        catalog.liveCategories(session) { result ->
            handler.post {
                result.fold(
                    onSuccess = { liveCategories = it; categoryError = null },
                    onFailure = { categoryError = "Não foi possível carregar as categorias de canais." }
                )
            }
        }
    }
    var query by remember { mutableStateOf("") }
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(session.userId) { NexusAgendaReminders.activate(context, session.userId) }
    val parental = remember(session.userId) { NexusParental(context, session.userId) }
    var adultUnlocked by remember(session.userId) { mutableStateOf(false) }
    var parentalDialog by remember { mutableStateOf(false) }
    val prefs = remember(session.userId) { context.getSharedPreferences("nexus_favorites_" + session.userId, android.content.Context.MODE_PRIVATE) }
    var favorites by remember(session.userId) { mutableStateOf(prefs.getStringSet("ids", emptySet())?.toSet() ?: emptySet()) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var seriesDetail by remember(session.userId) { mutableStateOf<NexusCatalog.Item?>(null) }

    // --- Continue assistindo / Minha lista (layout/premium-v3) ---
    // O histórico local guarda só id + positionMs; os favoritos, só ids. Os itens da
    // Home carregam só os 48 recentes de filmes e séries, por isso os ids que não
    // estão na Home são resolvidos pelo catálogo (mesma consulta por ids que a tela
    // Ao Vivo já usa para "Assistidos recentemente"). Nada de lógica nova de dados.
    val historyStore = remember(session.userId) { NexusWatchHistory(context, session.userId) }
    var historyEntries by remember(session.userId) { mutableStateOf(emptyList<NexusWatchHistory.Entry>()) }
    var resolvedItems by remember(session.userId) { mutableStateOf(emptyList<NexusCatalog.Item>()) }
    LaunchedEffect(selected, session.userId) {
        if (selected == 0) historyEntries = historyStore.recent()
    }
    LaunchedEffect(historyEntries, favorites, homeItems) {
        val wanted = (historyEntries.map { it.id } + favorites).distinct().take(40)
        val missing = wanted.filter { id -> homeItems.none { it.id == id } && resolvedItems.none { it.id == id } }
        if (missing.isNotEmpty()) {
            catalog.page(session, contentType = null, ids = missing.take(100), pageSize = 100) { result ->
                handler.post { result.onSuccess { page -> resolvedItems = (resolvedItems + page).distinctBy { it.id } } }
            }
        }
    }
    val homePool = remember(homeItems, resolvedItems) { (homeItems + resolvedItems).distinctBy { it.id } }
    val continueItems = remember(historyEntries, homePool) {
        historyEntries.mapNotNull { entry -> homePool.firstOrNull { it.id == entry.id }?.let { it to entry.positionMs } }
    }
    val myListItems = remember(favorites, homePool) {
        favorites.mapNotNull { id -> homePool.firstOrNull { it.id == id } }
    }
    fun toggleFavorite(item: NexusCatalog.Item) {
        favorites = if (item.id in favorites) favorites - item.id else favorites + item.id
        prefs.edit().putStringSet("ids", favorites.toSet()).apply()
    }

    // --- Orientação por aba (layout/premium-v3) ---
    // A Home gira livre no celular (vertical + horizontal); Ao Vivo, Filmes, Séries,
    // Agenda e Configurações travam em paisagem; TV sempre em paisagem. O NexusEntry
    // já libera a rotação após o login; aqui só se trava nas abas horizontais.
    // Na Home, um pedido explícito de paisagem (por exemplo, feito por um teste)
    // é deixado em paz; só se libera a trava de paisagem deixada por outra aba.
    // (Forçar FULL_SENSOR aqui derrubaria o LANDSCAPE do teste visual e ele
    // travaria no waitUntil — foi o que quebrou a validação V1.)
    val activity = remember(context) {
        var owner = context
        while (owner is android.content.ContextWrapper && owner !is android.app.Activity) owner = owner.baseContext
        owner as? android.app.Activity
    }
    SideEffect {
        val act = activity ?: return@SideEffect
        val target = when {
            isRunningOnTelevision(context) -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            selected != 0 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            act.requestedOrientation == android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE ->
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            else -> return@SideEffect
        }
        if (act.requestedOrientation != target) act.requestedOrientation = target
    }

    val playbackAccess = remember { NexusSupabase.playbackAccess() }
    var playingItem by remember(session.userId) { mutableStateOf<NexusCatalog.Item?>(null) }
    var playbackUrl by remember(session.userId) { mutableStateOf<String?>(null) }
    var playbackBusy by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var playbackCall by remember { mutableStateOf<okhttp3.Call?>(null) }
    var replayCall by remember { mutableStateOf<okhttp3.Call?>(null) }
    val liveGuide = remember { NexusSupabase.liveGuide() }
    var guidePrograms by remember { mutableStateOf(emptyList<NexusLiveGuide.Programme>()) }
    var guideLoading by remember { mutableStateOf(false) }
    var guideRefresh by remember { mutableIntStateOf(0) }
    var replayUrl by remember { mutableStateOf<String?>(null) }
    var replayItem by remember { mutableStateOf<NexusCatalog.Item?>(null) }
    var multiCount by remember { mutableIntStateOf(0) }
    var multiSlots by remember { mutableStateOf<List<NexusLiveSlot?>>(emptyList()) }
    var multiBusy by remember { mutableStateOf(false) }
    var multiCall by remember { mutableStateOf<okhttp3.Call?>(null) }
    var multiGeneration by remember { mutableIntStateOf(0) }

    var loading by remember { mutableStateOf(false) }
    var catalogGeneration by remember { mutableStateOf(0) }
    var more by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val active = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
    DisposableEffect(Unit) {
        active.set(true)
        onDispose { active.set(false); playbackCall?.cancel(); multiCall?.cancel(); replayCall?.cancel() }
    }
    var liveExpanded by remember { mutableStateOf(false) }
    var requestedLiveId by remember { mutableStateOf<String?>(null) }
    var playbackGeneration by remember { mutableStateOf(0) }
    fun allowed(item: NexusCatalog.Item): Boolean = adultUnlocked || !item.adult && !NexusContentPolicy.isAdult(item.title, liveCategories.firstOrNull { it.id == item.categoryId }?.name.orEmpty())
    fun lockAdult() {
        adultUnlocked = false
        liveCategoryId = null
        seriesDetail = null
        playbackGeneration++
        playbackCall?.cancel()
        playbackBusy = false
        playingItem = null
        playbackUrl = null
        replayUrl = null
        replayItem = null
        replayCall?.cancel()
        multiGeneration++
        multiCall?.cancel()
        multiCount = 0
        multiSlots = emptyList()
        requestedLiveId = null
        liveExpanded = false
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, session.userId) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP && !app.opentv.core.PipState.keepsPlayback) {
                if (adultUnlocked) lockAdult()
                parentalDialog = false
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    if (parentalDialog) NexusParentalDialog(parental, adultUnlocked,
        onUnlock = { adultUnlocked = true }, onLock = { lockAdult() }, onDismiss = { parentalDialog = false })
    fun play(item: NexusCatalog.Item) {
        if (!allowed(item)) { parentalDialog = true; return }
        val live = item.type.lowercase() in setOf("live", "channel", "tv")
        if (live) {
            selected = 1
            if (requestedLiveId == item.id) {
                liveExpanded = true
                return
            }
            requestedLiveId = item.id
            liveExpanded = false
        } else {
            requestedLiveId = null
        }
        playbackCall?.cancel()
        val generation = ++playbackGeneration
        playbackBusy = true
        playbackError = null
        try {
            val installation = NexusInstallation.identifier(context)
            playbackCall = playbackAccess.resolve(session, item.id, installation) { result ->
                handler.post {
                    if (active.get() && generation == playbackGeneration) {
                        playbackBusy = false
                        result.fold(onSuccess = { url ->
                            playbackUrl = url
                            playingItem = item
                        }, onFailure = {
                            requestedLiveId = null
                            liveExpanded = false
                            playbackError = it.message ?: "Não foi possível abrir o conteúdo."
                        })
                    }
                }
            }
        } catch (_: Exception) {
            requestedLiveId = null
            liveExpanded = false
            playbackBusy = false
            playbackError = "Não foi possível identificar ou autorizar este aparelho."
        }
    }
    val requestedAgendaChannel by NexusAgendaSignals.requestedChannel.collectAsState()
    DisposableEffect(session, requestedAgendaChannel) {
        val requested = requestedAgendaChannel
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        val call = requested?.let { id ->
            catalog.page(session, contentType = "live", ids = listOf(id), pageSize = 1) { result ->
                handler.post {
                    if (alive.get() && NexusAgendaSignals.requestedChannel.value == id) {
                        NexusAgendaSignals.requestedChannel.value = null
                        val channel = result.getOrNull()?.firstOrNull()
                        if (channel != null) play(channel)
                        else playbackError = "Não foi possível abrir este canal."
                    }
                }
            }
        }
        onDispose { alive.set(false); call?.cancel() }
    }
    val agendaAlert by NexusAgendaSignals.alert.collectAsState()
    val visibleAlert = agendaAlert?.takeIf {
        it.reminder.userId == session.userId &&
            System.currentTimeMillis() - it.arrivedAt < 10 * 60_000 &&
            System.currentTimeMillis() / 1000 < it.reminder.end
    }
    if (visibleAlert != null) AlertDialog(
        onDismissRequest = NexusAgendaSignals::dismissAlert,
        title = { Text("Seu favorito vai começar") },
        text = { Text("${visibleAlert.reminder.title} • ${visibleAlert.reminder.channelName}") },
        confirmButton = { TextButton(onClick = {
            NexusAgendaSignals.dismissAlert()
            NexusAgendaSignals.openChannel(visibleAlert.reminder.channelId)
        }) { Text("Assistir canal") } },
        dismissButton = { TextButton(onClick = NexusAgendaSignals::dismissAlert) { Text("Depois") } },
    )
    fun startMulti(count: Int) {
        multiGeneration++
        multiCall?.cancel()
        multiBusy = false
        multiCount = count
        multiSlots = List(count) { index ->
            if (index == 0 && playingItem?.type == "live" && playbackUrl != null) NexusLiveSlot(playingItem!!, playbackUrl!!) else null
        }
        liveExpanded = false
    }
    fun stopMulti() {
        multiGeneration++
        multiCall?.cancel()
        multiBusy = false
        multiCount = 0
        multiSlots = emptyList()
    }
    fun selectMulti(index: Int, item: NexusCatalog.Item) {
        if (!allowed(item)) { parentalDialog = true; return }
        multiCall?.cancel()
        val generation = ++multiGeneration
        multiBusy = true
        multiCall = playbackAccess.resolve(session, item.id, NexusInstallation.identifier(context)) { result ->
            handler.post {
                if (active.get() && multiCount > index && generation == multiGeneration) {
                    multiBusy = false
                    result.fold(onSuccess = { url ->
                        multiSlots = multiSlots.toMutableList().also { it[index] = NexusLiveSlot(item, url) }
                    }, onFailure = { playbackError = "Não foi possível autorizar este canal na tela dividida." })
                }
            }
        }
    }
    val guideId = playingItem?.takeIf { it.type == "live" && playbackUrl != null && requestedLiveId == it.id }?.id
    LaunchedEffect(guideId) {
        while (guideId != null) {
            kotlinx.coroutines.delay(60_000L)
            guideRefresh++
        }
    }
    DisposableEffect(session, guideId, guideRefresh) {
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        guidePrograms = emptyList()
        guideLoading = guideId != null
        val call = guideId?.let { id ->
            liveGuide.guide(session, id, NexusInstallation.identifier(context)) { result ->
                handler.post {
                    if (alive.get()) {
                        guideLoading = false
                        guidePrograms = result.getOrDefault(emptyList())
                    }
                }
            }
        }
        onDispose { alive.set(false); call?.cancel() }
    }
    fun replay(programme: NexusLiveGuide.Programme) {
        val channel = playingItem ?: return
        replayCall?.cancel()
        playbackError = null
        playbackBusy = true
        replayCall = liveGuide.replay(session, channel.id, NexusInstallation.identifier(context), programme) { result ->
            handler.post {
                if (active.get() && playingItem?.id == channel.id) {
                    playbackBusy = false
                    result.fold(onSuccess = { url ->
                        replayItem = channel.copy(title = programme.title, type = "replay")
                        replayUrl = url
                    }, onFailure = { playbackError = "Este programa não está disponível para replay." })
                }
            }
        }
    }
    var catalogCall by remember { mutableStateOf<okhttp3.Call?>(null) }
    DisposableEffect(Unit) { onDispose { catalogCall?.cancel() } }
    fun loadPage() {
        if (loading || !more) return
        loading = true
        error = null
        val generation = catalogGeneration
        val contentType = when (selected) { 1 -> "live"; 2 -> "movie"; 3 -> "series"; else -> null }
        catalogCall = catalog.page(session, items.size, contentType = contentType, query = query, seriesShows = selected == 3, categoryId = if (selected == 1) liveCategoryId else if (selected in 2..3) movieCategory else null, recentlyAdded = selected in 2..3 && movieSort == "recent", sortOrder = if (selected == 1) liveSort else if (selected in 2..3) movieSort else "az") { result ->
            handler.post {
                if (active.get()) {
                    if (generation != catalogGeneration) return@post
                    loading = false
                    result.fold(onSuccess = { page ->
                        items = items + page
                        more = page.size == 100
                    }, onFailure = { error = "Não foi possível carregar o catálogo." })
                }
            }
        }
    }
    LaunchedEffect(session, selected, query, liveCategoryId, liveSort, movieCategory, movieSort) {
        catalogGeneration++
        catalogCall?.cancel()
        items = emptyList()
        more = true
        loading = false
        error = null
        if (query.isNotBlank()) kotlinx.coroutines.delay(300)
        if (selected in 1..3) loadPage()
    }
    var episodeItems by remember(session.userId) { mutableStateOf(emptyList<NexusCatalog.Item>()) }
    var episodesLoading by remember { mutableStateOf(false) }
    var episodesError by remember { mutableStateOf<String?>(null) }
    var episodesRetry by remember { mutableStateOf(0) }
    DisposableEffect(session, seriesDetail?.id, episodesRetry) {
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        var episodeCall: okhttp3.Call? = null
        episodeItems = emptyList()
        episodesError = null
        val show = seriesDetail
        episodesLoading = show != null
        if (show != null) {
            fun next(offset: Int) {
                if (!alive.get()) return
                episodeCall = catalog.page(session, offset, contentType = "series", query = show.title, sortOrder = "az", seriesTitle = show.title) { result ->
                    handler.post {
                        if (alive.get()) result.fold(onSuccess = { page ->
                            episodeItems = (episodeItems + page.filter { NexusSeries.key(it.title) == NexusSeries.key(show.title) }).distinctBy { it.id }
                            if (page.size == 100) next(offset + page.size) else episodesLoading = false
                        }, onFailure = {
                            episodesLoading = false
                            episodesError = "Não foi possível carregar os episódios. Tente novamente."
                        })
                    }
                }
            }
            next(0)
        }
        onDispose { alive.set(false); episodeCall?.cancel() }
    }
    androidx.activity.compose.BackHandler(enabled = seriesDetail != null) { seriesDetail = null }
    val currentPlayback = playingItem
    val currentUrl = playbackUrl
    val livePlayback = currentPlayback?.type?.lowercase() in setOf("live", "channel", "tv")
    if (replayItem != null && replayUrl != null) {
        NexusPlaybackScreen(session, replayItem!!, replayUrl!!) {
            replayUrl = null
            replayItem = null
        }
        return
    }
    if (currentPlayback != null && currentUrl != null && !livePlayback) {
        androidx.activity.compose.BackHandler { playingItem = null; playbackUrl = null }
        NexusPlaybackScreen(session, currentPlayback, currentUrl) {
            playingItem = null
            playbackUrl = null
        }
        return
    }
    // Move the same player composition between preview and fullscreen without reopening the stream.
    val liveVideo = remember(currentPlayback?.id, currentUrl) {
        movableContentOf {
            if (currentPlayback != null && currentUrl != null && livePlayback) {
                val history = remember(session.userId) { NexusWatchHistory(context, session.userId) }
                NexusPlayer(currentUrl, Modifier.fillMaxSize(), isLive = true,
                    onProgress = { history.record(currentPlayback.id, currentPlayback.title, it) })
            }
        }
    }
    val showLive = selected == 1 && livePlayback && currentUrl != null
    LaunchedEffect(selected) {
        if (selected != 1 && requestedLiveId != null) {
            playbackGeneration++
            playbackCall?.cancel()
            playbackBusy = false
            playingItem = null
            playbackUrl = null
            requestedLiveId = null
            liveExpanded = false
            stopMulti()
        }
    }
    androidx.activity.compose.BackHandler(enabled = showLive && liveExpanded) { liveExpanded = false }
    NexusLiveImmersive(showLive && liveExpanded)
    if (selected == 1) {
        val inPip by app.opentv.core.PipState.inPip.collectAsState()
        NexusLiveScreen(
            categories = liveCategories.filter { adultUnlocked || !NexusContentPolicy.isAdult(it.name) }, categoryId = liveCategoryId,
            onCategory = { liveCategoryId = it }, query = query, onQuery = { query = it },
            channels = items.filter { allowed(it) }, favorites = favorites,
            onFavorite = { toggleFavorite(it) }, userId = session.userId, session = session, catalog = catalog, adultUnlocked = adultUnlocked, selectedId = requestedLiveId,
            title = currentPlayback?.title, busy = playbackBusy,
            error = playbackError ?: error ?: categoryError, loading = loading, more = more,
            onMore = { loadPage() }, onPlay = { play(it) },
            onBack = { selected = 0; query = "" }, expanded = showLive && liveExpanded,
            sortOrder = liveSort, onSort = { liveSort = it }, onParental = { parentalDialog = true },
            onExpand = { liveExpanded = !liveExpanded }, video = { if (multiCount == 0) liveVideo() },
            programmes = guidePrograms, guideLoading = guideLoading, onReplay = { replay(it) },
            multiCount = multiCount, multiSlots = multiSlots, multiBusy = multiBusy,
            onStartMulti = { startMulti(it) }, onStopMulti = { stopMulti() }, onPickMulti = { index, item -> selectMulti(index, item) },
            inPip = inPip && showLive
        )
        return
    }
    if (selected == 3 && seriesDetail != null) {
        NexusSeriesDetailScreen(
            show = seriesDetail!!,
            episodes = NexusSeries.episodes(episodeItems, seriesDetail!!.title).filter { allowed(it.item) },
            loading = episodesLoading, busy = playbackBusy, error = playbackError ?: episodesError,
            onBack = { seriesDetail = null }, onPlay = { play(it) }, onRetry = { playbackError = null; episodesRetry++ }
        )
        return
    }
    if (selected in 2..3) {
        androidx.activity.compose.BackHandler { selected = 0; query = "" }
        NexusMoviesScreen(
            contentLabel = if (selected == 3) "SÉRIES" else "FILMES",
            categories = movieCategories.filter { adultUnlocked || !NexusContentPolicy.isAdult(it.name) },
            categoryId = movieCategory, onCategory = { movieCategory = it; movieFavorites = false },
            items = remember(items, adultUnlocked, favorites, movieFavorites, selected) {
                val visible = items.filter { allowed(it) }
                if (selected == 3) NexusSeries.shows(visible).filter { !movieFavorites || it.id in favorites }
                else visible.filter { !movieFavorites || it.id in favorites }
            },
            query = query, onQuery = { query = it }, sort = movieSort, onSort = { movieSort = it },
            favoritesOnly = movieFavorites, onFavorites = { movieFavorites = !movieFavorites },
            favorites = favorites, onFavorite = { toggleFavorite(it) }, loading = loading, more = more, error = playbackError ?: error,
            busy = playbackBusy, onMore = { loadPage() }, onPlay = { if (selected == 3) seriesDetail = it else play(it) },
            onBack = { selected = 0; query = "" }
        )
        return
    }
    if (selected == 4) {
        NexusAgendaScreen(
            session = session, catalog = catalog, guide = liveGuide,
            categories = liveCategories.filter { adultUnlocked || !NexusContentPolicy.isAdult(it.name) },
            favoriteChannels = favorites, allowed = { allowed(it) },
            onPlay = { play(it) }, onOpenChannel = NexusAgendaSignals::openChannel,
            onBack = { selected = 0 },
        )
        return
    }
    if (selected == 5) {
        androidx.activity.compose.BackHandler { selected = 0 }
        NexusSettingsScreen(session, onParental = { parentalDialog = true }, onExit = onExit, onBack = { selected = 0 })
        return
    }
    // --- Início (Home premium) ---
    // Horizontal: top nav em pílulas + ações (buscar, agenda, perfil). Vertical: marca
    // no topo e bottom nav. Só uma navegação por vez — o teste visual exige que o
    // texto "Ao Vivo" apareça exatamente 1 vez na tela.
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val landscape = configuration.screenWidthDp > configuration.screenHeightDp
    fun goTab(index: Int) { selected = index; seriesDetail = null; favoritesOnly = false; query = "" }
    Row(Modifier.fillMaxSize().background(NexusTheme.Background).safeDrawingPadding()) {
        if (!showLive || !liveExpanded) Box(if (showLive) Modifier.weight(1f).fillMaxHeight() else Modifier.fillMaxSize()) {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = gold, onPrimary = Color.Black,
                background = NexusTheme.Background, surface = NexusTheme.Surface
            )) {
                Scaffold(
                    containerColor = NexusTheme.Background,
                    topBar = {
                        if (landscape) {
                            Row(
                                Modifier.fillMaxWidth().height(68.dp).padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NexusBrandMark(Modifier.size(32.dp))
                                Text("NEXUS PLAY", color = gold, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp, modifier = Modifier.padding(start = 8.dp, end = 12.dp))
                                NexusTopNav(tabs, selected, onSelect = { goTab(it) }, modifier = Modifier.weight(1f))
                                IconButton(onClick = { goTab(2) }, modifier = Modifier.size(38.dp)) {
                                    Icon(Icons.Filled.Search, "Buscar", tint = Color(0xFFE8E5DE), modifier = Modifier.size(20.dp))
                                }
                                Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                                    IconButton(onClick = { goTab(4) }, modifier = Modifier.size(38.dp)) {
                                        Icon(Icons.Filled.Notifications, "Avisos da agenda", tint = Color(0xFFE8E5DE), modifier = Modifier.size(21.dp))
                                    }
                                    Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp).size(8.dp)
                                        .clip(RoundedCornerShape(50)).background(Color(0xFFE5484D)))
                                }
                                Box(
                                    Modifier.padding(start = 4.dp).size(34.dp).clip(RoundedCornerShape(50))
                                        .border(2.dp, NexusTheme.Gold.copy(alpha = 0.65f), RoundedCornerShape(50))
                                        .background(Color(0xFF2B2417)).clickable { goTab(5) },
                                    contentAlignment = Alignment.Center,
                                ) { Text("A", color = NexusTheme.Gold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold) }
                            }
                        }
                    },
                    bottomBar = {
                        if (!landscape) {
                            Column {
                                NexusBottomNav(tabs, selected, onSelect = { goTab(it) })
                            }
                        }
                    },
                ) { padding ->
                    // Na horizontal a Home tem altura limitada (compactHome): o Dashboard
                    // mede essa altura e faz hero + fileiras caberem sem rolar, para a
                    // fileira de Filmes ficar visível (exigência do teste visual).
                    // Na vertical a Home rola normalmente.
                    val compactHome = seriesDetail == null && landscape
                    Column(
                        Modifier.fillMaxSize().padding(padding)
                            .padding(horizontal = if (landscape) 28.dp else 14.dp, vertical = 6.dp)
                            .then(if (compactHome) Modifier else Modifier.verticalScroll(rememberScrollState())),
                        verticalArrangement = Arrangement.spacedBy(if (compactHome) 6.dp else 10.dp),
                    ) {
                        val detail = seriesDetail
                        if (detail != null) {
                            TextButton(onClick = { seriesDetail = null }) { Text("‹ Voltar", color = gold) }
                            Box(Modifier.fillMaxWidth().height(220.dp).background(Brush.verticalGradient(listOf(Color(0xFF332A16), Color(0xFF101010))), RoundedCornerShape(14.dp)).padding(18.dp), contentAlignment = Alignment.BottomStart) {
                                Text(homeTitle(detail), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Text("Série", color = gold)
                            OutlinedButton(onClick = { toggleFavorite(detail) }) { Text(if (detail.id in favorites) "★ Na minha lista" else "☆ Minha lista") }
                            Text("Episódios", color = gold, fontWeight = FontWeight.Bold)
                            Text("Temporadas e episódios ainda não disponíveis no catálogo.", color = Color.LightGray)
                            Text("Sobre", color = gold, fontWeight = FontWeight.Bold)
                            Text(detail.synopsis ?: "Sinopse não disponível no catálogo.", color = Color.LightGray)
                            return@Column
                        }
                        if (!landscape) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                NexusBrandMark(Modifier.size(30.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("NEXUS PLAY", color = gold, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                                IconButton(onClick = { goTab(2) }, modifier = Modifier.size(38.dp)) {
                                    Icon(Icons.Filled.Search, "Buscar", tint = Color(0xFFE8E5DE), modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { goTab(4) }, modifier = Modifier.size(38.dp)) {
                                    Icon(Icons.Filled.Notifications, "Avisos da agenda", tint = Color(0xFFE8E5DE), modifier = Modifier.size(20.dp))
                                }
                                Box(
                                    Modifier.size(34.dp).clip(RoundedCornerShape(50))
                                        .border(2.dp, NexusTheme.Gold.copy(alpha = 0.65f), RoundedCornerShape(50))
                                        .background(Color(0xFF2B2417)).clickable { goTab(5) },
                                    contentAlignment = Alignment.Center,
                                ) { Text("A", color = NexusTheme.Gold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold) }
                            }
                        }
                        if (playbackBusy) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = gold)
                            Text("Autorizando reprodução...", color = Color.LightGray)
                        }
                        playbackError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        NexusHomeDashboard(
                            items = homeItems.filter { it.type != "series" && allowed(it) } + NexusSeries.shows(homeItems.filter { it.type == "series" && allowed(it) }),
                            loading = homeLoading, failed = homeFailed,
                            busy = playbackBusy, onRetry = { homeRetry++ },
                            onOpen = { entry ->
                                if (entry.type == "series") { selected = 3; seriesDetail = entry } else play(entry)
                            },
                            onBrowse = { goTab(it) },
                            modifier = if (compactHome) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth(),
                            continueItems = continueItems,
                            myListItems = myListItems,
                            favorites = favorites,
                            onToggleFavorite = { toggleFavorite(it) },
                            onContinueOpen = { play(it) },
                        )
                    }
                }
            }
        }
        if (showLive) {
            Column(if (liveExpanded) Modifier.fillMaxSize() else Modifier.fillMaxHeight().weight(1f).padding(8.dp)) {
                Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black)) {
                    liveVideo()
                    if (liveExpanded) {
                        Surface(Modifier.align(Alignment.TopStart).padding(8.dp), color = Color.Black.copy(alpha = .7f)) {
                            IconButton(onClick = { liveExpanded = false }) {
                                Icon(androidx.compose.material.icons.Icons.Filled.ArrowBack, "Voltar ao mini player", tint = gold)
                            }
                        }
                    }
                    Surface(Modifier.align(Alignment.TopEnd).padding(8.dp), color = Color.Black.copy(alpha = .7f)) {
                        IconButton(onClick = { liveExpanded = !liveExpanded }) {
                            androidx.compose.material3.Icon(
                                if (liveExpanded) androidx.compose.material.icons.Icons.Filled.FullscreenExit
                                else androidx.compose.material.icons.Icons.Filled.Fullscreen,
                                if (liveExpanded) "Voltar ao mini player" else "Tela cheia", tint = gold)
                        }
                    }
                }
                if (!liveExpanded) {
                    Text(currentPlayback?.let { homeTitle(it) }.orEmpty(), color = gold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp))
                    Text("Toque novamente no canal para tela cheia", color = Color.LightGray, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun NexusLiveImmersive(fullscreen: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) {
        var owner = context
        while (owner is android.content.ContextWrapper && owner !is android.app.Activity) owner = owner.baseContext
        owner as? android.app.Activity
    }
    DisposableEffect(activity, fullscreen) {
        val window = activity?.window
        val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView) }
        val behavior = controller?.systemBarsBehavior
        val insets = window?.decorView?.let { androidx.core.view.ViewCompat.getRootWindowInsets(it) }
        if (fullscreen) {
            controller?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (fullscreen && controller != null) {
                if (behavior != null) controller.systemBarsBehavior = behavior
                for (type in listOf(androidx.core.view.WindowInsetsCompat.Type.statusBars(), androidx.core.view.WindowInsetsCompat.Type.navigationBars())) {
                    if (insets?.isVisible(type) != false) controller.show(type) else controller.hide(type)
                }
            }
        }
    }
}

@Composable
internal fun NexusCatalogArtwork(item: NexusCatalog.Item, modifier: Modifier, contain: Boolean) {
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF202020)), contentAlignment = Alignment.Center) {
        Icon(if (contain) Icons.Filled.LiveTv else Icons.Filled.Movie, contentDescription = null,
            tint = Color(0xFFE5C465), modifier = Modifier.size(28.dp))
        if (!item.logoUrl.isNullOrBlank()) {
            coil.compose.AsyncImage(model = item.logoUrl, contentDescription = item.title,
                contentScale = if (contain) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(if (contain) Modifier.padding(6.dp) else Modifier))
        }
    }
}
