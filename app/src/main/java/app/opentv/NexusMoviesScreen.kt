package app.opentv

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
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
import coil.compose.AsyncImage

private val MovieGold = NexusTheme.Gold

@Composable
fun NexusMoviesScreen(
    contentLabel: String = "FILMES",
    categories: List<NexusCatalog.Category>, categoryId: String?, onCategory: (String?) -> Unit,
    items: List<NexusCatalog.Item>, query: String, onQuery: (String) -> Unit,
    sort: String, onSort: (String) -> Unit, favoritesOnly: Boolean, onFavorites: () -> Unit,
    favorites: Set<String>, onFavorite: (NexusCatalog.Item) -> Unit,
    loading: Boolean, more: Boolean, error: String?, busy: Boolean,
    onMore: () -> Unit, onPlay: (NexusCatalog.Item) -> Unit, onBack: () -> Unit
) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    val selected = items.firstOrNull { it.id == selectedId } ?: items.firstOrNull()
    val grid = rememberLazyGridState()
    LaunchedEffect(categoryId, query, sort, favoritesOnly) { grid.scrollToItem(0); selectedId = null }
    val nearEnd by remember { derivedStateOf { (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) >= grid.layoutInfo.totalItemsCount - 9 } }
    LaunchedEffect(nearEnd, loading, more, items.size) { if (contentLabel != "SÉRIES" && nearEnd && more && !loading && error == null) onMore() }
    val heading = if (favoritesOnly) "Favoritos" else categories.firstOrNull { it.id == categoryId }?.name ?: if (sort == "recent") "Adicionados recentemente" else if (sort == "popular") "Séries populares" else "Tudo"
    MaterialTheme(colorScheme = darkColorScheme(primary = MovieGold, onPrimary = Color.Black, surface = NexusTheme.Surface)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(NexusTheme.Background).safeDrawingPadding()) {
            val landscape = maxWidth > maxHeight
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    NexusBrandMark(Modifier.size(38.dp))
                    Text(contentLabel, color = MovieGold, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, modifier = Modifier.padding(start = 12.dp))
                    Text(" /  $heading", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 24.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(50)).border(1.dp, NexusTheme.LineStrong, RoundedCornerShape(50)).clickable { onBack() }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.ArrowBack, "Voltar", tint = MovieGold)
                    }
                }
                Row(Modifier.weight(1f)) {
                    Column(Modifier.fillMaxHeight().width(if (landscape) 232.dp else 132.dp).clip(RoundedCornerShape(14.dp)).background(NexusTheme.Surface).padding(10.dp)) {
                        NexusSearchField(query, onQuery)
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            Box(Modifier.fillMaxWidth().height(41.dp).clip(RoundedCornerShape(999.dp)).background(NexusTheme.Surface2).border(1.dp, NexusTheme.Line, RoundedCornerShape(999.dp)).clickable { menu = true }, contentAlignment = Alignment.Center) {
                                Text("Ordem: " + when(sort) { "az" -> "A–Z"; "za" -> "Z–A"; "default" -> "Padrão"; "popular" -> "Populares"; else -> "Recentes" }, fontSize = 13.sp, color = MovieGold, fontWeight = FontWeight.Bold)
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                (listOf("default" to "Padrão", "recent" to "Recentes") + (if (contentLabel == "SÉRIES") listOf("popular" to "Populares") else emptyList()) + listOf("az" to "A–Z", "za" to "Z–A")).forEach { (key, label) ->
                                    DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; onSort(key) })
                                }
                            }
                        }
                        LazyColumn(Modifier.weight(1f)) {
                            item { MovieCategory("ADICIONADOS RECENTEMENTE", categoryId == null && sort == "recent" && !favoritesOnly) { onCategory(null); onSort("recent") } }
                            if (contentLabel == "SÉRIES") item { MovieCategory("POPULARES", categoryId == null && sort == "popular" && !favoritesOnly) { onCategory(null); onSort("popular") } }
                            item { MovieCategory("TUDO", categoryId == null && sort !in listOf("recent", "popular") && !favoritesOnly) { onCategory(null); onSort("default") } }
                            item { MovieCategory("FAVORITOS", favoritesOnly, onFavorites) }
                            items(categories, key = { it.id }) { category -> MovieCategory(category.name, category.id == categoryId && !favoritesOnly) { onCategory(category.id) } }
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        if (loading || busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = MovieGold)
                        error?.let { Text(it, color = Color(0xFFFFB4AB), modifier = Modifier.padding(8.dp)); TextButton(onClick = onMore) { Text("Tentar novamente") } }
                        if (items.isEmpty() && !loading && error == null) Text("Nenhum conteúdo encontrado.", color = Color.LightGray, modifier = Modifier.padding(16.dp))
                        LazyVerticalGrid(columns = if (landscape) GridCells.Fixed(3) else GridCells.Adaptive(100.dp), state = grid, contentPadding = PaddingValues(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.weight(1f)) {
                            items(items, key = { it.id }) { movie ->
                                Column(Modifier.clickable { if (contentLabel == "SÉRIES" || selectedId == movie.id) onPlay(movie) else selectedId = movie.id }) {
                                    MoviePoster(movie, Modifier.fillMaxWidth().aspectRatio(2f / 3f), selected?.id == movie.id)
                                    Text(homeTitle(movie), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp))
                                    if (!landscape && selectedId == movie.id) {
                                        TextButton(onClick = { onPlay(movie) }, enabled = !busy) { Text(if (contentLabel == "SÉRIES") "Temporadas e episódios" else "Assistir") }
                                        TextButton(onClick = { onFavorite(movie) }) { Text(if (movie.id in favorites) "★ Favorito" else "☆ Favoritar") }
                                    }
                                }
                            }
                            if (more) item(span = { GridItemSpan(maxLineSpan) }) { TextButton(onClick = onMore, enabled = !loading) { Text(if (loading) "Carregando…" else "Carregar mais") } }
                        }
                    }
                    if (landscape) Column(Modifier.width(232.dp).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        selected?.let { movie ->
                            // Painel compacto para caber inteiro na altura de paisagem
                            // (~260dp): capa pequena ao lado do título, botões de 40dp
                            // e sinopse em 2 linhas. O Assistir/play fica visível sem
                            // precisar rolar (a rolagem fica só como segurança para
                            // telas muito baixas). Antes o pôster tinha 210dp + título
                            // em 3 linhas + 2 botões de 46dp + sinopse em 8 linhas e o
                            // botão Assistir ficava cortado embaixo.
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(NexusTheme.Surface).border(1.dp, NexusTheme.Line, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    MoviePoster(movie, Modifier.width(72.dp).aspectRatio(2f / 3f))
                                    Text(homeTitle(movie), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                }
                                DetailGoldButton(if (contentLabel == "SÉRIES") "Temporadas e episódios" else "Assistir", onClick = { onPlay(movie) }, enabled = !busy, modifier = Modifier.fillMaxWidth())
                                DetailGhostButton(if (movie.id in favorites) "★ Favorito" else "☆ Favoritar", onClick = { onFavorite(movie) }, modifier = Modifier.fillMaxWidth())
                                movie.synopsis?.let { Text(it, color = NexusTheme.Muted, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                            }
                        } ?: Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(NexusTheme.Surface).padding(20.dp)) {
                            Text("Selecione um título", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("Toque em uma capa para ver a sinopse e assistir.", color = NexusTheme.Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MovieCategory(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .then(if (active) Modifier.background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(NexusTheme.GoldLight, NexusTheme.Gold))) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 11.dp),
    ) {
        Text(label, color = if (active) Color(0xFF171106) else Color.LightGray, fontSize = 12.sp,
            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold, lineHeight = 16.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MoviePoster(movie: NexusCatalog.Item, modifier: Modifier, selected: Boolean = false) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF242018)).then(if (selected) Modifier.border(2.dp, MovieGold, RoundedCornerShape(12.dp)) else Modifier.border(1.dp, NexusTheme.Line, RoundedCornerShape(12.dp))), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Movie, null, tint = MovieGold.copy(alpha = 0.4f), modifier = Modifier.size(34.dp))
        AsyncImage(model = movie.logoUrl, contentDescription = movie.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    }
}

/** Botões compactos do painel de detalhe de Filmes/Séries: 40dp e fonte 13sp,
 *  para o rótulo longo ("Temporadas e episódios") caber sem cortar. */
@Composable
private fun DetailGoldButton(text: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(999.dp))
            .background(if (enabled) Brush.horizontalGradient(listOf(NexusTheme.GoldLight, NexusTheme.Gold)) else Brush.linearGradient(listOf(Color(0xFF3A3A3A), Color(0xFF3A3A3A))))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) Color(0xFF1A1305) else Color.Gray, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DetailGhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(999.dp), contentPadding = PaddingValues(horizontal = 12.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
    ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}
