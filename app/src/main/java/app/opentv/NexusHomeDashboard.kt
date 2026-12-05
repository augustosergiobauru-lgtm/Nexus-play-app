package app.opentv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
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
    item.title.replace(EpisodeSuffix, "").replace(Regex("\\s*\\[L]\\s*"), " ").trim()

/** A single artwork-led dashboard. Playback and branding stay in their existing components. */
@Composable
internal fun NexusHomeDashboard(
    items: List<NexusCatalog.Item>, loading: Boolean, failed: Boolean, busy: Boolean,
    onRetry: () -> Unit, onOpen: (NexusCatalog.Item) -> Unit, onBrowse: (Int) -> Unit,
    continueItems: List<NexusCatalog.Item> = emptyList(),
    favoriteItems: List<NexusCatalog.Item> = emptyList(),
    favorites: Set<String> = emptySet(),
    onToggleFavorite: (NexusCatalog.Item) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val movies = items.filter { it.type == "movie" }.distinctBy { homeTitle(it).lowercase() }
    val series = items.filter { it.type == "series" }.distinctBy { homeTitle(it).lowercase() }
    val highlights = (0 until minOf(5, maxOf(movies.size, series.size))).flatMap { i ->
        listOfNotNull(movies.getOrNull(i), series.getOrNull(i))
    }
    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    if (highlights.isEmpty()) {
        if (loading) {
            Box(Modifier.fillMaxWidth().height(if (landscape) 182.dp else 300.dp)
                .clip(RoundedCornerShape(16.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF29251C), Color(0xFF131313)))),
                contentAlignment = Alignment.Center) { CircularProgressIndicator(color = HomeGold, modifier = Modifier.size(26.dp)) }
        } else {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF191713)).padding(24.dp)) {
                Text(if (failed) "Não foi possível atualizar os destaques" else "Seu catálogo está sendo preparado", color = Color.White, fontSize = 20.sp)
                Spacer(Modifier.height(8.dp))
                Text(if (failed) "Tente carregar novamente." else "Os títulos disponíveis aparecerão aqui.", color = Color.LightGray)
                TextButton(onClick = onRetry) { Text("Tentar novamente", color = HomeGold) }
            }
        }
        return
    }
    BoxWithConstraints(modifier) {
    // The parent supplies the remaining height after branding and navigation.
    // The extra rows (Continue assistindo / Minha lista) sit between the hero
    // and the rails in landscape, so the rails shrink to keep everything
    // visible without scrolling; the column also scrolls as a safety net.
    val hasExtraRows = continueItems.isNotEmpty() || favoriteItems.isNotEmpty()
    val heroHeight = if (landscape) maxHeight * (if (hasExtraRows) .36f else .48f) else 340.dp
    val extraRowsHeight = if (landscape && hasExtraRows) 176.dp else 0.dp
    val railHeight = if (landscape) (maxHeight - heroHeight - extraRowsHeight - 28.dp).coerceAtLeast(110.dp) else 230.dp
    Column(Modifier.fillMaxWidth().then(if (landscape) Modifier.verticalScroll(rememberScrollState()) else Modifier),
        verticalArrangement = Arrangement.spacedBy(if (landscape) 2.dp else 10.dp)) {
    val pager = rememberPagerState(pageCount = { highlights.size })
    HorizontalPager(state = pager, key = { highlights[it].id }, modifier = Modifier.fillMaxWidth().testTag("home-highlights")) { index ->
        val item = highlights[index]
        Box(Modifier.fillMaxWidth().height(heroHeight)
            .clip(RoundedCornerShape(16.dp)).background(Color(0xFF1B1A17))) {
            // Fill the banner with atmosphere; keep the actual artwork fully visible.
            AsyncImage(model = item.logoUrl, contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(24.dp))
            var artworkIsWide by remember(item.logoUrl) { mutableStateOf(false) }
            AsyncImage(model = item.logoUrl, contentDescription = null,
                contentScale = ContentScale.Fit, alignment = Alignment.CenterEnd,
                onSuccess = { state ->
                    val size = state.painter.intrinsicSize
                    artworkIsWide = size.width > size.height
                },
                modifier = Modifier.fillMaxHeight()
                    .fillMaxWidth(if (artworkIsWide) .78f else if (landscape) .38f else .58f)
                    .align(Alignment.CenterEnd))
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(
                Color(0xFF0C0C0C).copy(alpha = .98f), Color(0xFF0C0C0C).copy(alpha = .88f),
                Color(0xFF0C0C0C).copy(alpha = .24f), Color.Transparent))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF0C0C0C).copy(alpha = .8f)))))
            Column(Modifier.fillMaxHeight().fillMaxWidth(if (landscape) .60f else .88f).padding(if (landscape) 8.dp else 20.dp),
                verticalArrangement = Arrangement.Center) {
                Text(if (item.type == "series") "SÉRIE EM DESTAQUE" else "FILME EM DESTAQUE",
                    color = HomeGold, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(if (landscape) 2.dp else 8.dp))
                Text(homeTitle(item), color = Color.White, fontSize = if (landscape) 24.sp else 30.sp,
                    lineHeight = if (landscape) 28.sp else 34.sp, fontWeight = FontWeight.Bold,
                    maxLines = if (landscape) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("featured-title-$index"))
                if (!item.synopsis.isNullOrBlank()) {
                    Spacer(Modifier.height(if (landscape) 2.dp else 6.dp))
                    Text(item.synopsis, color = Color(0xFFD0D0D0), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(if (landscape) 2.dp else 12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onOpen(item) }, enabled = !busy, modifier = if (landscape) Modifier.height(30.dp) else Modifier,
                        shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = HomeGold, contentColor = Color.Black)) {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (item.type == "series") "Ver série" else "Assistir", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(onClick = { onToggleFavorite(item) }, enabled = !busy,
                        modifier = if (landscape) Modifier.height(30.dp) else Modifier,
                        shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HomeGold)) {
                        Text(if (item.id in favorites) "✓ Na lista" else "+ Minha Lista", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Text("${index + 1} / ${highlights.size}", color = Color.White.copy(alpha = .8f), fontSize = 10.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp))
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically) {
        highlights.indices.forEach { index ->
            Box(Modifier.padding(horizontal = 3.dp).width(if (pager.currentPage == index) 18.dp else 5.dp).height(4.dp)
                .clip(RoundedCornerShape(50)).background(if (pager.currentPage == index) HomeGold else Color(0xFF444444)))
        }
    }
    if (failed && !landscape) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Alguns títulos não foram atualizados", color = Color.Gray, fontSize = 11.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onRetry) { Text("Recarregar", color = HomeGold, fontSize = 11.sp) }
        }
    }
    // "Continue assistindo" (from watch history) and "Minha lista" (favorites),
    // side by side in landscape and stacked in portrait, like the approved sketch.
    if (hasExtraRows) {
        if (landscape) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                if (continueItems.isNotEmpty()) {
                    Column(Modifier.weight(1f)) { ContinueWatchingRail(continueItems, onOpen) }
                }
                if (favoriteItems.isNotEmpty()) {
                    Column(Modifier.weight(1f)) { MyListRail(favoriteItems, favorites, onOpen, onToggleFavorite) }
                }
            }
        } else {
            if (continueItems.isNotEmpty()) ContinueWatchingRail(continueItems, onOpen)
            if (favoriteItems.isNotEmpty()) MyListRail(favoriteItems, favorites, onOpen, onToggleFavorite)
        }
    }
    val rails: @Composable RowScope.() -> Unit = {
    listOf(Triple("FILMES EM DESTAQUE", movies, 2), Triple("SÉRIES EM DESTAQUE", series, 3)).forEach { (title, entries, tab) ->
        if (entries.isNotEmpty()) {
            Column(if (landscape) Modifier.weight(1f).height(railHeight) else Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(if (tab == 2) Icons.Filled.Movie else Icons.Filled.Tv, contentDescription = null,
                        tint = HomeGold, modifier = Modifier.size(if (landscape) 20.dp else 22.dp))
                    Text(title, color = HomeGold, fontSize = if (landscape) 13.sp else 15.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(onClick = { onBrowse(tab) }, modifier = Modifier.height(32.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text("Ver todos  ›", color = HomeGold, fontSize = 12.sp) }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().testTag("home-rail-$tab")) {
                items(entries.take(24), key = { it.id }) { entry ->
                    Column(Modifier.width(if (landscape) 128.dp else 118.dp).clickable(enabled = !busy) { onOpen(entry) }) {
                        AsyncImage(model = entry.logoUrl, contentDescription = homeTitle(entry), contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(if (landscape) (railHeight - 54.dp).coerceAtLeast(1.dp) else 166.dp)
                                .clip(RoundedCornerShape(9.dp)).background(Color(0xFF202020)))
                        Text(homeTitle(entry), color = Color(0xFFDEDEDE), fontSize = 11.sp, lineHeight = 15.sp,
                            maxLines = if (landscape) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = if (landscape) 2.dp else 6.dp))
                    }
                }
            }
        }
    }
    }
    }
    if (landscape) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), content = rails)
    } else {
        Row(Modifier.fillMaxWidth()) {
            val rowScope = this
            Column { rails(rowScope) }
        }
    }
    }
    }
}

/** "Continue assistindo": titles from the local watch history. Tapping one
 * resumes it through the existing playback flow. The history stores only a
 * position in ms (no duration), so no progress percentage is shown. */
@Composable
private fun ContinueWatchingRail(entries: List<NexusCatalog.Item>, onOpen: (NexusCatalog.Item) -> Unit) {
    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = HomeGold, modifier = Modifier.size(20.dp))
            Text("CONTINUE ASSISTINDO", color = HomeGold, fontSize = if (landscape) 13.sp else 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            items(entries, key = { it.id }) { entry ->
                Column(Modifier.width(if (landscape) 150.dp else 140.dp).clickable { onOpen(entry) }) {
                    AsyncImage(model = entry.logoUrl, contentDescription = homeTitle(entry), contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(if (landscape) 104.dp else 150.dp)
                            .clip(RoundedCornerShape(9.dp)).background(Color(0xFF202020)))
                    Text(homeTitle(entry), color = Color(0xFFDEDEDE), fontSize = 11.sp, lineHeight = 15.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = HomeGold, modifier = Modifier.size(12.dp))
                        Text("Continuar", color = HomeGold, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

/** "Minha lista": the saved favorites. Tapping a poster opens it; the badge
 * on the poster removes it from the list. */
@Composable
private fun MyListRail(
    entries: List<NexusCatalog.Item>, favorites: Set<String>,
    onOpen: (NexusCatalog.Item) -> Unit, onToggleFavorite: (NexusCatalog.Item) -> Unit
) {
    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.Star, contentDescription = null, tint = HomeGold, modifier = Modifier.size(20.dp))
            Text("MINHA LISTA", color = HomeGold, fontSize = if (landscape) 13.sp else 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            items(entries, key = { it.id }) { entry ->
                Box(Modifier.width(if (landscape) 104.dp else 118.dp)) {
                    Column(Modifier.fillMaxWidth()) {
                        AsyncImage(model = entry.logoUrl, contentDescription = homeTitle(entry), contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(if (landscape) 118.dp else 166.dp)
                                .clip(RoundedCornerShape(9.dp)).background(Color(0xFF202020))
                                .clickable { onOpen(entry) })
                        Text(homeTitle(entry), color = Color(0xFFDEDEDE), fontSize = 11.sp, lineHeight = 15.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    }
                    Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp)
                        .clip(CircleShape).background(Color.Black.copy(alpha = .65f))
                        .clickable { onToggleFavorite(entry) },
                        contentAlignment = Alignment.Center) {
                        Text(if (entry.id in favorites) "✓" else "+", color = HomeGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
