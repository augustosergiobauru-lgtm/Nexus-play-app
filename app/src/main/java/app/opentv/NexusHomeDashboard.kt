package app.opentv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

private val HomeGold = Color(0xFFE5C465)
private val EpisodeSuffix = Regex("\\s+S\\d+E\\d+.*$", RegexOption.IGNORE_CASE)
internal fun homeTitle(item: NexusCatalog.Item): String =
    item.title.replace(EpisodeSuffix, "").replace(Regex("\\s*\\[L]\\s*"), " ").trim().trimStart('-', '–', ' ')

@Composable
internal fun NexusHomeDashboard(
    items: List<NexusCatalog.Item>, loading: Boolean, failed: Boolean, busy: Boolean,
    onRetry: () -> Unit, onOpen: (NexusCatalog.Item) -> Unit, onBrowse: (Int) -> Unit,
    favorites: Set<String> = emptySet(), recentIds: List<String> = emptyList(),
    onFavorite: (NexusCatalog.Item) -> Unit = {}, modifier: Modifier = Modifier
) {
    val config = LocalConfiguration.current
    val wide = config.screenWidthDp > config.screenHeightDp
    val movies = items.filter { it.type == "movie" }.distinctBy { homeTitle(it).lowercase() }
    val series = items.filter { it.type == "series" }.distinctBy { homeTitle(it).lowercase() }
    val highlights = (0 until minOf(4, maxOf(movies.size, series.size))).flatMap { i ->
        listOfNotNull(movies.getOrNull(i), series.getOrNull(i))
    }.sortedBy { it.logoUrl.isNullOrBlank() }.take(4)
    if (highlights.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
            if (loading) CircularProgressIndicator(color = HomeGold)
            else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (failed) "Não foi possível atualizar" else "Catálogo indisponível")
                TextButton(onClick = onRetry) { Text("Tentar novamente") }
            }
        }
        return
    }
    val pager = rememberPagerState(pageCount = { highlights.size })
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (wide) 9.dp else 14.dp)) {
        HorizontalPager(state = pager, key = { highlights[it].id }, modifier = Modifier.fillMaxWidth().testTag("home-highlights")) { index ->
            val item = highlights[index]
            Box(Modifier.fillMaxWidth().height(if (wide) (config.screenHeightDp * .40f).dp.coerceIn(112.dp, 210.dp) else 270.dp).background(Color(0xFF161412))) {
                AsyncImage(model = item.logoUrl, contentDescription = null, contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter, modifier = Modifier.fillMaxHeight().fillMaxWidth(if (wide) .67f else .87f).align(Alignment.CenterEnd))
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black, .28f to Color.Black.copy(alpha = .96f), .53f to Color.Black.copy(alpha = .56f), 1f to Color.Transparent)))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, .7f to Color.Transparent, 1f to Color.Black)))
                Column(Modifier.fillMaxHeight().fillMaxWidth(if (wide) .49f else .80f)
                    .padding(horizontal = if (wide) 24.dp else 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.Center) {
                    Text(if (item.type == "series") "SÉRIE   •   DESTAQUE" else "FILME   •   DESTAQUE", color = HomeGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(homeTitle(item), color = Color.White, fontSize = if (wide) 23.sp else 30.sp, lineHeight = if (wide) 25.sp else 33.sp,
                        fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("featured-title-$index"))
                    item.synopsis?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = Color.LightGray, fontSize = 12.sp, maxLines = if (wide) 1 else 3, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onOpen(item) }, enabled = !busy, shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.height(36.dp), contentPadding = PaddingValues(horizontal = 14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = HomeGold, contentColor = Color.Black)) {
                            Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(17.dp))
                            Text("Assistir", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        OutlinedIconButton(onClick = { onFavorite(item) }, modifier = Modifier.size(36.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, HomeGold)) {
                            Icon(if (item.id in favorites) Icons.Filled.Check else Icons.Filled.Add, "Minha lista", tint = HomeGold)
                        }
                    }
                }
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    highlights.indices.forEach { i -> Box(Modifier.width(if (pager.currentPage == i) 12.dp else 5.dp).height(4.dp).clip(RoundedCornerShape(4.dp)).background(if (pager.currentPage == i) HomeGold else Color.DarkGray)) }
                }
            }
        }
        val recent = recentIds.mapNotNull { id -> items.firstOrNull { it.id == id } }
        val personal = items.filter { it.id in favorites }
        if (recent.isNotEmpty()) {
            Column {
                PremiumHeading("Continue assistindo")
                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recent, key = { it.id }) { entry ->
                        Row(Modifier.width(if (wide) 190.dp else 255.dp).height(if (wide) 58.dp else 78.dp)
                            .clip(RoundedCornerShape(8.dp)).background(Color(0xFF171717)).clickable(enabled = !busy) { onOpen(entry) },
                            verticalAlignment = Alignment.CenterVertically) {
                            NexusCatalogArtwork(entry, Modifier.fillMaxHeight().width(if (wide) 75.dp else 100.dp), false)
                            Text(homeTitle(entry), color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(6.dp))
                            Icon(Icons.Filled.PlayCircleOutline, "Continuar", tint = HomeGold, modifier = Modifier.padding(end = 8.dp).size(21.dp))
                        }
                    }
                }
            }
        }
        if (personal.isNotEmpty()) PremiumRail("Minha lista", personal, wide, busy, onOpen, onFavorite, favorites)
        PremiumRail("Filmes em destaque", movies, wide, busy, onOpen, onFavorite, favorites, { onBrowse(2) }, 2)
        PremiumRail("Séries em destaque", series, wide, busy, onOpen, onFavorite, favorites, { onBrowse(3) }, 3)
        if (failed) TextButton(onClick = onRetry) { Text("Recarregar catálogo") }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PremiumHeading(title: String, onBrowse: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (onBrowse != null) Icon(Icons.Filled.ChevronRight, "Ver todos", tint = HomeGold, modifier = Modifier.size(23.dp).clickable(onClick = onBrowse))
    }
}

@Composable
private fun PremiumRail(title: String, entries: List<NexusCatalog.Item>, wide: Boolean, busy: Boolean,
    onOpen: (NexusCatalog.Item) -> Unit, onFavorite: (NexusCatalog.Item) -> Unit, favorites: Set<String>,
    onBrowse: (() -> Unit)? = null, tab: Int = 0) {
    if (entries.isEmpty()) return
    Column {
        PremiumHeading(title, onBrowse)
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("home-rail-$tab")) {
            items(entries.take(24), key = { it.id }) { entry ->
                Box(Modifier.width(if (wide) 77.dp else 84.dp).aspectRatio(.75f).clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !busy) { onOpen(entry) }) {
                    NexusCatalogArtwork(entry, Modifier.fillMaxSize(), false)
                    if (entry.logoUrl.isNullOrBlank()) Text(homeTitle(entry), color = Color.White, fontSize = 10.sp, maxLines = 2,
                        modifier = Modifier.align(Alignment.BottomCenter).background(Color.Black.copy(alpha = .75f)).padding(4.dp))
                    Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = .65f)).border(1.dp, Color.White.copy(alpha = .7f), RoundedCornerShape(50))
                        .clickable { onFavorite(entry) }, contentAlignment = Alignment.Center) {
                        Icon(if (entry.id in favorites) Icons.Filled.Check else Icons.Filled.Add, "Minha lista: " + homeTitle(entry), tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
