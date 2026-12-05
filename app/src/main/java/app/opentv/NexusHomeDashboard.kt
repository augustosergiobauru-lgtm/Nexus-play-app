package app.opentv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

private val HomeGold = NexusTheme.Gold
private val EpisodeSuffix = Regex("\\s+S\\d+E\\d+.*$", RegexOption.IGNORE_CASE)
internal fun homeTitle(item: NexusCatalog.Item): String =
    item.title.replace(EpisodeSuffix, "").replace(Regex("\\s*\\[L]\\s*"), " ").trim()

/**
 * Home premium (esboço aprovado, layout/premium-v3).
 *
 * Hero em tela cheia com título grande, selos, sinopse e botões Assistir + Minha Lista;
 * fileiras Continue assistindo, Minha lista, Filmes em destaque e Séries em destaque —
 * todas sempre visíveis, com estado vazio quando não há dados (nunca escondidas).
 * O conteúdo do hero continua vindo do catálogo; só o layout mudou.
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
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(34.dp)) {
        val pager = rememberPagerState(pageCount = { highlights.size })
        val pagerScope = rememberCoroutineScope()
        Box(Modifier.fillMaxWidth().height(if (landscape) 420.dp else 470.dp)
            .clip(RoundedCornerShape(16.dp)).background(Color(0xFF1B1A17))
            .testTag("home-highlights")) {
            HorizontalPager(state = pager, key = { highlights[it].id }, modifier = Modifier.fillMaxSize()) { index ->
                val item = highlights[index]
                val inList = item.id in favorites
                Box(Modifier.fillMaxSize()) {
                    AsyncImage(model = item.logoUrl, contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(
                        Color(0xFF040405).copy(alpha = .92f), Color(0xFF040405).copy(alpha = .62f),
                        Color(0xFF040405).copy(alpha = .08f), Color.Transparent))))
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF040405).copy(alpha = .88f)))))
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF040405).copy(alpha = .35f), Color.Transparent), endY = 300f)))
                    Column(Modifier.fillMaxHeight().fillMaxWidth(if (landscape) .60f else .92f)
                        .padding(horizontal = if (landscape) 32.dp else 20.dp)
                        .padding(bottom = 52.dp),
                        verticalArrangement = Arrangement.Bottom) {
                        Text(if (item.type == "series") "SÉRIE EM DESTAQUE" else "FILME EM DESTAQUE",
                            color = HomeGold, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(10.dp))
                        Text(homeTitle(item), color = Color.White,
                            fontSize = if (landscape) 52.sp else 42.sp, lineHeight = if (landscape) 54.sp else 44.sp,
                            fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("featured-title-$index"))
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
                                maxLines = if (landscape) 2 else 3, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(if (landscape) .85f else 1f))
                        }
                        Spacer(Modifier.height(20.dp))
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
                                    circular = !landscape,
                                )
                            }
                        }
                    }
                    Text("${index + 1} / ${highlights.size}", color = Color.White.copy(alpha = .8f), fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp))
                }
            }
            if (landscape) {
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
            } else if (landscape) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    continueItems.take(4).forEach { (entry, positionMs) ->
                        Box(Modifier.weight(1f)) {
                            NexusContinueCard(entry, positionMs, "Retomar de onde parou", onContinueOpen ?: onOpen)
                        }
                    }
                }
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
            } else if (landscape) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    myListItems.take(8).forEach { entry ->
                        Box(Modifier.weight(1f)) {
                            NexusPosterCard(entry, onOpen, isFavorite = true, onToggleFavorite = onToggleFavorite, showTitle = true)
                        }
                    }
                }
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
            } else if (landscape) {
                Row(Modifier.fillMaxWidth().testTag("home-rail-2"), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    movies.take(6).forEach { entry ->
                        Box(Modifier.weight(1f)) {
                            NexusPosterCard(entry, onOpen, isFavorite = entry.id in favorites, onToggleFavorite = onToggleFavorite)
                        }
                    }
                }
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
            } else if (landscape) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    series.take(6).forEach { entry ->
                        Box(Modifier.weight(1f)) {
                            NexusPosterCard(entry, onOpen, isFavorite = entry.id in favorites, onToggleFavorite = onToggleFavorite)
                        }
                    }
                }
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
