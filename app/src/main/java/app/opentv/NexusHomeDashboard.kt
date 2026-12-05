package app.opentv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

private val HomeGold = NexusTheme.Gold
private val EpisodeSuffix = Regex("\\s+S\\d+E\\d+.*$", RegexOption.IGNORE_CASE)
/** Título limpo só para exibição (não altera os dados): tira sufixo de episódio,
 *  marcador [L] e prefixos "- " / "+ " que vêm no catálogo. */
internal fun cleanTitle(raw: String): String =
    raw.replace(EpisodeSuffix, "").replace(Regex("\\s*\\[L]\\s*"), " ").trim()
        .replace(Regex("^[-+\u2022\u00b7\u2013\u2014]+\\s*"), "").trim()

internal fun homeTitle(item: NexusCatalog.Item): String = cleanTitle(item.title)

/**
 * Home premium (esboço aprovado, layout/premium-v3).
 *
 * Hero em tela cheia com título grande, selos, sinopse e botões Assistir + Minha Lista;
 * fileiras Continue assistindo, Minha lista, Filmes em destaque e Séries em destaque —
 * todas sempre visíveis, com estado vazio quando não há dados (nunca escondidas).
 * O conteúdo do hero continua vindo do catálogo; só o layout mudou.
 *
 * Na horizontal o pai (NexusHomeScreen, compactHome) dá uma altura limitada: o hero
 * e as fileiras são proporcionais a ela para que tudo caiba sem rolar — inclusive a
 * fileira de Filmes (home-rail-2), que o teste visual exige visível. Na vertical a
 * Home rola normalmente, com o hero grande do esboço.
 */
@Composable
internal fun NexusHomeDashboard(
    items: List<NexusCatalog.Item>, loading: Boolean, failed: Boolean, busy: Boolean,
    onRetry: () -> Unit, onOpen: (NexusCatalog.Item) -> Unit, onBrowse: (Int) -> Unit,
    modifier: Modifier = Modifier,
    continueItems: List<Pair<NexusCatalog.Item, Long>> = emptyList(),
    myListItems: List<NexusCatalog.Item> = emptyList(),
    favorites: Set<String> = emptySet(),
    onToggleFavorite: ((NexusCatalog.Item) -> Unit)? = null,
    onContinueOpen: ((NexusCatalog.Item) -> Unit)? = null,
) {
    val movies = items.filter { it.type == "movie" }.distinctBy { homeTitle(it).lowercase() }
    val series = items.filter { it.type == "series" }.distinctBy { homeTitle(it).lowercase() }
    val highlights = (0 until minOf(5, maxOf(movies.size, series.size))).flatMap { i ->
        listOfNotNull(movies.getOrNull(i), series.getOrNull(i))
    }
    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    if (highlights.isEmpty()) {
        if (loading) {
            Box(Modifier.fillMaxWidth().height(if (landscape) 420.dp else 470.dp)
                .clip(RoundedCornerShape(16.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF29251C), Color(0xFF131313)))),
                contentAlignment = Alignment.Center) { CircularProgressIndicator(color = HomeGold, modifier = Modifier.size(26.dp)) }
        } else {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(NexusTheme.Surface).padding(24.dp)) {
                Text(if (failed) "Não foi possível atualizar os destaques" else "Seu catálogo está sendo preparado", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(if (failed) "Tente carregar novamente." else "Os títulos disponíveis aparecerão aqui.", color = NexusTheme.Muted)
                Spacer(Modifier.height(12.dp))
                NexusGoldButton("Tentar novamente", onRetry)
            }
        }
        return
    }
    if (landscape) {
        NexusHomeDashboardLandscape(
            highlights = highlights, movies = movies, series = series,
            continueItems = continueItems, myListItems = myListItems, favorites = favorites,
            busy = busy, failed = failed, onRetry = onRetry, onOpen = onOpen, onBrowse = onBrowse,
            onToggleFavorite = onToggleFavorite, onContinueOpen = onContinueOpen, modifier = modifier,
        )
        return
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(34.dp)) {
        HomeHero(highlights, favorites, busy, onOpen, onToggleFavorite,
            Modifier.fillMaxWidth().height(470.dp), compact = false)
        if (failed) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Alguns títulos não foram atualizados", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onRetry) { Text("Recarregar", color = HomeGold, fontSize = 12.sp) }
            }
        }
        // Continue assistindo — sempre visível.
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            NexusSectionHeader("Continue assistindo")
            if (continueItems.isEmpty()) {
                NexusEmptyRail(
                    "Você ainda não começou nada por aqui. Assista um filme ou série e ele aparece aqui para continuar de onde parou.",
                    "Explorar filmes", onAction = { onBrowse(2) },
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    continueItems.take(4).forEach { (entry, positionMs) ->
                        NexusContinueCard(entry, positionMs, "Retomar de onde parou", onContinueOpen ?: onOpen)
                    }
                }
            }
        }
        // Minha lista — sempre visível.
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            NexusSectionHeader("Minha lista")
            if (myListItems.isEmpty()) {
                NexusEmptyRail(
                    "Sua lista está vazia. Toque no + de um título para guardar aqui.",
                    "Ver filmes em destaque", onAction = { onBrowse(2) },
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    items(myListItems, key = { it.id }) { entry ->
                        Box(Modifier.width(118.dp)) {
                            NexusPosterCard(entry, onOpen, isFavorite = true, onToggleFavorite = onToggleFavorite, showTitle = true)
                        }
                    }
                }
            }
        }
        // Filmes em destaque.
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            NexusSectionHeader("Filmes em destaque", onSeeAll = { onBrowse(2) })
            if (movies.isEmpty()) {
                NexusEmptyRail("Nenhum filme em destaque no momento.", "Ver todos os filmes", onAction = { onBrowse(2) })
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(11.dp), modifier = Modifier.testTag("home-rail-2")) {
                    items(movies.take(24), key = { it.id }) { entry ->
                        Box(Modifier.width(118.dp)) {
                            NexusPosterCard(entry, onOpen, isFavorite = entry.id in favorites, onToggleFavorite = onToggleFavorite)
                        }
                    }
                }
            }
        }
        // Séries em destaque.
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            NexusSectionHeader("Séries em destaque", onSeeAll = { onBrowse(3) })
            if (series.isEmpty()) {
                NexusEmptyRail("Nenhuma série em destaque no momento.", "Ver todas as séries", onAction = { onBrowse(3) })
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    items(series.take(24), key = { it.id }) { entry ->
                        Box(Modifier.width(118.dp)) {
                            NexusPosterCard(entry, onOpen, isFavorite = entry.id in favorites, onToggleFavorite = onToggleFavorite)
                        }
                    }
                }
            }
        }
    }
}

/** Horizontal compacta: hero proporcional + fileiras que cabem na altura disponível. */
@Composable
private fun NexusHomeDashboardLandscape(
    highlights: List<NexusCatalog.Item>,
    movies: List<NexusCatalog.Item>,
    series: List<NexusCatalog.Item>,
    continueItems: List<Pair<NexusCatalog.Item, Long>>,
    myListItems: List<NexusCatalog.Item>,
    favorites: Set<String>,
    busy: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
    onOpen: (NexusCatalog.Item) -> Unit,
    onBrowse: (Int) -> Unit,
    onToggleFavorite: ((NexusCatalog.Item) -> Unit)?,
    onContinueOpen: ((NexusCatalog.Item) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Altura limitada pelo pai (compactHome); se por algum motivo vier infinita,
        // usa 480dp para os cálculos não estourarem.
        val h = if (maxHeight == Dp.Infinity) 480.dp else maxHeight
        val hasExtras = continueItems.isNotEmpty() || myListItems.isNotEmpty()
        // Hero compacto mas sempre visível no topo (nunca some ao rolar: ele é o
        // primeiro item da coluna e a rolagem começa nele). Altura mínima real.
        val heroHeight = (h * if (hasExtras) 0.30f else 0.38f).coerceIn(120.dp, 190.dp)
        // Alturas reservadas às seções extras (cabeçalho + conteúdo). Quando vazias
        // elas viram uma linha fina — continuam visíveis, sem empurrar a fileira
        // de Filmes para fora da tela.
        val continueH: Dp = if (continueItems.isEmpty()) 34.dp else 112.dp
        val listH: Dp = if (myListItems.isEmpty()) 34.dp else 168.dp
        // Altura mínima real da fileira: pôster normal (132dp) + título em 2 linhas.
        // Se não couber na altura disponível, a coluna rola — nunca espreme o
        // pôster até virar pílula minúscula.
        val railHeight = (h - heroHeight - continueH - listH - 24.dp).coerceAtLeast(190.dp)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HomeHero(highlights, favorites, busy, onOpen, onToggleFavorite,
                Modifier.fillMaxWidth().height(heroHeight), compact = true)
            if (failed) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Alguns títulos não foram atualizados", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onRetry) { Text("Recarregar", color = HomeGold, fontSize = 12.sp) }
                }
            }
            // Continue assistindo — sempre visível.
            if (continueItems.isEmpty()) {
                NexusSlimRow("Continue assistindo", "Nada por aqui ainda — assista algo e retome depois.", "Explorar filmes") { onBrowse(2) }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexusSectionHeader("Continue assistindo")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(continueItems.take(8), key = { it.first.id }) { (entry, positionMs) ->
                            Box(Modifier.width(300.dp)) {
                                NexusContinueCard(entry, positionMs, "Retomar de onde parou", onContinueOpen ?: onOpen, thumbHeight = 76.dp)
                            }
                        }
                    }
                }
            }
            // Minha lista — sempre visível.
            if (myListItems.isEmpty()) {
                NexusSlimRow("Minha lista", "Sua lista está vazia — toque no + de um título.", "Ver filmes") { onBrowse(2) }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexusSectionHeader("Minha lista")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(myListItems, key = { it.id }) { entry ->
                            NexusPosterCard(entry, onOpen, modifier = Modifier.width(88.dp), isFavorite = true, onToggleFavorite = onToggleFavorite, showTitle = true)
                        }
                    }
                }
            }
            // Filmes e Séries lado a lado: as duas fileiras cabem na altura restante.
            Row(Modifier.fillMaxWidth().height(railHeight), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                CompactRail("Filmes em destaque", "home-rail-2", movies, favorites, onOpen, onToggleFavorite, { onBrowse(2) }, Modifier.weight(1f))
                CompactRail("Séries em destaque", "home-rail-3", series, favorites, onOpen, onToggleFavorite, { onBrowse(3) }, Modifier.weight(1f))
            }
        }
    }
}

/** Fileira compacta (horizontal): cabeçalho + grade horizontal de capas na altura dada. */
@Composable
private fun CompactRail(
    title: String,
    tag: String,
    items: List<NexusCatalog.Item>,
    favorites: Set<String>,
    onOpen: (NexusCatalog.Item) -> Unit,
    onToggleFavorite: ((NexusCatalog.Item) -> Unit)?,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NexusSectionHeader(title, onSeeAll = onSeeAll)
        if (items.isEmpty()) {
            NexusSlimRow(null, "Nada em destaque no momento.", "Ver tudo", onSeeAll)
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag(tag).weight(1f),
            ) {
                items(items.take(12), key = { it.id }) { entry ->
                    // Cartão normal e proporcional (88dp de largura, pôster 2:3 +
                    // título em 2 linhas abaixo) — nunca pílula minúscula sem título.
                    NexusPosterCard(
                        entry, onOpen,
                        modifier = Modifier.width(80.dp),
                        isFavorite = entry.id in favorites,
                        onToggleFavorite = onToggleFavorite,
                        showTitle = true,
                    )
                }
            }
        }
    }
}

/** Linha fina de seção vazia (horizontal compacta): título + convite + ação, numa linha só. */
@Composable
private fun NexusSlimRow(
    title: String?,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(NexusTheme.Surface)
            .border(1.dp, NexusTheme.Line, RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (title != null) {
            Text(title, color = NexusTheme.Text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(end = 8.dp))
        }
        Text(message, color = NexusTheme.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(actionLabel, color = NexusTheme.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable { onAction() }.padding(start = 8.dp, top = 2.dp, bottom = 2.dp))
    }
}

/** Hero do esboço: arte em tela cheia, título grande, selos, sinopse e ações. */
@Composable
private fun HomeHero(
    highlights: List<NexusCatalog.Item>,
    favorites: Set<String>,
    busy: Boolean,
    onOpen: (NexusCatalog.Item) -> Unit,
    onToggleFavorite: ((NexusCatalog.Item) -> Unit)?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val pager = rememberPagerState(pageCount = { highlights.size })
    val pagerScope = rememberCoroutineScope()
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFF1B1A17)).testTag("home-highlights")) {
        HorizontalPager(state = pager, key = { highlights[it].id }, modifier = Modifier.fillMaxSize()) { index ->
            val item = highlights[index]
            val inList = item.id in favorites
            Box(Modifier.fillMaxSize()) {
                // Fit: a arte aparece inteira, sem o corte ampliado (close do
                // rosto) que o Crop fazia com posters verticais no card largo.
                AsyncImage(model = item.logoUrl, contentDescription = null,
                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(
                    Color(0xFF040405).copy(alpha = .92f), Color(0xFF040405).copy(alpha = .62f),
                    Color(0xFF040405).copy(alpha = .08f), Color.Transparent))))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF040405).copy(alpha = .88f)))))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF040405).copy(alpha = .35f), Color.Transparent), endY = 300f)))
                Column(Modifier.fillMaxHeight().fillMaxWidth(.92f)
                    .padding(horizontal = if (compact) 20.dp else 32.dp)
                    .padding(bottom = if (compact) 34.dp else 52.dp),
                    verticalArrangement = Arrangement.Bottom) {
                    Text(if (item.type == "series") "SÉRIE EM DESTAQUE" else "FILME EM DESTAQUE",
                        color = HomeGold, fontSize = if (compact) 10.sp else 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
                    Text(homeTitle(item), color = Color.White,
                        fontSize = if (compact) 24.sp else 42.sp, lineHeight = if (compact) 27.sp else 44.sp,
                        fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("featured-title-$index"))
                    if (!compact) {
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 14.dp)) {
                            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(HomeGold).padding(horizontal = 10.dp, vertical = 5.dp)) {
                                Text(if (item.type == "series") "SÉRIE" else "FILME", color = Color(0xFF1A1305), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                            }
                            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.13f)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                                Text("EM DESTAQUE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                            }
                        }
                        if (!item.synopsis.isNullOrBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(item.synopsis, color = Color(0xFFE3E0D8), fontSize = 15.sp, lineHeight = 23.sp,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(.85f))
                        }
                    }
                    Spacer(Modifier.height(if (compact) 10.dp else 20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        NexusGoldButton(
                            if (item.type == "series") "Ver série" else "Assistir",
                            onClick = { onOpen(item) }, enabled = !busy,
                            leading = { Icon(Icons.Filled.PlayArrow, null, tint = Color(0xFF1A1305), modifier = Modifier.size(18.dp)) },
                        )
                        if (onToggleFavorite != null) {
                            NexusGhostButton(
                                if (inList) "✓ Na lista" else "+ Minha Lista",
                                onClick = { onToggleFavorite(item) },
                            )
                        }
                    }
                }
                Text("${index + 1} / ${highlights.size}", color = Color.White.copy(alpha = .8f), fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp))
            }
        }
        if (!compact) {
            IconButton(onClick = { pagerScope.launch { pager.animateScrollToPage((pager.currentPage - 1 + highlights.size) % highlights.size) } },
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp).size(44.dp)
                    .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.4f))) {
                Icon(Icons.Filled.ChevronLeft, "Destaque anterior", tint = Color.White, modifier = Modifier.size(24.dp))
            }
            IconButton(onClick = { pagerScope.launch { pager.animateScrollToPage((pager.currentPage + 1) % highlights.size) } },
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(44.dp)
                    .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.4f))) {
                Icon(Icons.Filled.ChevronRight, "Próximo destaque", tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            highlights.indices.forEach { index ->
                Box(Modifier.clickable { pagerScope.launch { pager.animateScrollToPage(index) } }
                    .width(if (pager.currentPage == index) 26.dp else 8.dp).height(8.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (pager.currentPage == index) HomeGold else Color.White.copy(alpha = 0.35f)))
            }
        }
    }
}
